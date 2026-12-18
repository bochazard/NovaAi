#include <jni.h>
#define DISCORDPP_IMPLEMENTATION
#include <discordpp.h>
#include <android/log.h>
#include <ctime>
#include <functional>
#include <memory>
#include <mutex>
#include <queue>
#include <string>
#include <utility>

namespace {
constexpr uint64_t kDiscordApplicationId = 1583361401370452030ULL;
constexpr char kLogTag[] = "NovaDiscord";

std::shared_ptr<discordpp::Client> g_client;
std::mutex g_taskMutex;
std::queue<std::function<void()>> g_mainThreadTasks;
uint64_t g_sessionStartEpoch = 0;

std::string ToString(JNIEnv* env, jstring value) {
    if (value == nullptr) return {};
    const char* chars = env->GetStringUTFChars(value, nullptr);
    if (chars == nullptr) return {};
    std::string result(chars);
    env->ReleaseStringUTFChars(value, chars);
    return result;
}
}  // namespace

extern "C" JNIEXPORT void JNICALL
Java_com_example_DiscordRichPresence_nativeInitialize(JNIEnv*, jobject) {
    discordpp::SetSynchronizationContext([](std::function<void()> task) {
        std::lock_guard<std::mutex> lock(g_taskMutex);
        g_mainThreadTasks.push(std::move(task));
    });
    g_sessionStartEpoch = static_cast<uint64_t>(std::time(nullptr));
    g_client = std::make_shared<discordpp::Client>();
    g_client->SetApplicationId(kDiscordApplicationId);
    __android_log_print(
        ANDROID_LOG_INFO,
        kLogTag,
        "Discord RPC client initialized for application %llu",
        static_cast<unsigned long long>(kDiscordApplicationId));
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_DiscordRichPresence_nativeUpdate(
    JNIEnv* env,
    jobject,
    jstring detailsValue,
    jstring stateValue) {
    if (!g_client) return;

    discordpp::Activity activity;
    activity.SetType(discordpp::ActivityTypes::Playing);
    activity.SetDetails(ToString(env, detailsValue));
    activity.SetState(ToString(env, stateValue));
    activity.SetSupportedPlatforms(
        static_cast<discordpp::ActivityGamePlatforms>(
            static_cast<int>(discordpp::ActivityGamePlatforms::Desktop) |
            static_cast<int>(discordpp::ActivityGamePlatforms::IOS) |
            static_cast<int>(discordpp::ActivityGamePlatforms::Android)));

    if (g_sessionStartEpoch > 0) {
        discordpp::ActivityTimestamps timestamps;
        timestamps.SetStart(g_sessionStartEpoch);
        activity.SetTimestamps(timestamps);
    }

    g_client->UpdateRichPresence(std::move(activity), [](discordpp::ClientResult result) {
        if (result.Successful()) {
            __android_log_print(ANDROID_LOG_INFO, kLogTag, "Rich Presence updated");
        } else {
            __android_log_print(
                ANDROID_LOG_WARN,
                kLogTag,
                "Rich Presence update failed (type=%d): %s",
                static_cast<int>(result.Type()),
                result.Error().c_str());
        }
    });
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_DiscordRichPresence_nativeRunCallbacks(JNIEnv*, jobject) {
    for (;;) {
        std::function<void()> task;
        {
            std::lock_guard<std::mutex> lock(g_taskMutex);
            if (g_mainThreadTasks.empty()) break;
            task = std::move(g_mainThreadTasks.front());
            g_mainThreadTasks.pop();
        }
        if (task) task();
    }
    discordpp::RunCallbacks();
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_DiscordRichPresence_nativeShutdown(JNIEnv*, jobject) {
    if (g_client) {
        g_client->ClearRichPresence();
        g_client.reset();
    }
    __android_log_print(ANDROID_LOG_INFO, kLogTag, "Discord RPC client stopped");
}
