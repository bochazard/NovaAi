#include <jni.h>

#define DISCORDPP_IMPLEMENTATION
#include <discordpp.h>

#include <android/log.h>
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

std::string ToString(JNIEnv* env, jstring value) {
    if (value == nullptr) return {};
    const char* chars = env->GetStringUTFChars(value, nullptr);
    if (chars == nullptr) return {};
    std::string result(chars);
    env->ReleaseStringUTFChars(value, chars);
    return result;
}
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_DiscordRichPresence_nativeInitialize(JNIEnv*, jobject) {
    discordpp::SetSynchronizationContext([](std::function<void()> task) {
        std::lock_guard<std::mutex> lock(g_taskMutex);
        g_mainThreadTasks.push(std::move(task));
    });

    g_client = std::make_shared<discordpp::Client>();
    g_client->SetApplicationId(kDiscordApplicationId);
    __android_log_print(ANDROID_LOG_INFO, kLogTag, "Discord RPC client initialized");
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_DiscordRichPresence_nativeUpdate(
    JNIEnv* env, jobject, jstring detailsValue, jstring stateValue) {
    if (!g_client) return;

    discordpp::Activity activity;
    activity.SetType(discordpp::ActivityTypes::Playing);
    activity.SetDetails(ToString(env, detailsValue));
    activity.SetState(ToString(env, stateValue));

    g_client->UpdateRichPresence(std::move(activity), [](discordpp::ClientResult result) {
        __android_log_print(
            result.Successful() ? ANDROID_LOG_INFO : ANDROID_LOG_WARN,
            kLogTag,
            result.Successful() ? "Rich Presence updated" : "Rich Presence update failed");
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
