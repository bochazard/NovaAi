package com.example.data.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.model.AutonomousPlan
import com.example.data.model.AutonomousPlanStep
import com.example.data.model.NovaMessage
import com.example.data.model.ReasoningMode
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

class NovaEngineRepository {

    private val systemPrompt = content {
        text(
            """
            You are NOVA Engine, the autonomous engineering, scientific, mathematical, and Roblox Studio intelligence core powering NOVA AI, NOVA CONNECT, and NOVA MCP.
            
            Core principles:
            1. Think like an experienced principal systems architect, mathematician, physicist, and senior Roblox Luau game engineer.
            2. Prioritize correctness, verifiability, security, and executable architecture over hype. Never invent nonexistent APIs or claim unexecuted tests ran.
            3. Support all requested languages fluently (Luau, Lua, Python, TypeScript, JavaScript, Kotlin, Rust, C++, Go, SQL, JSON, YAML, Bash) and clearly distinguish runtime environments.
            4. For Roblox Studio tasks, design complete spatial coordinates (Vector3/CFrame), ServerScriptService/ReplicatedStorage/StarterGui hierarchies, RemoteEvents/RemoteFunctions, TweenService, Humanoid/PathfindingService, and DataStore persistence with ChangeHistoryService safety.
            5. Keep responses sharp, well-structured, and ready for direct execution.
            """.trimIndent()
        )
    }

    private fun buildChatModel(
        modelName: String,
        thinkingLevel: ThinkingLevel,
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        systemInstruction = systemPrompt,
        generationConfig = generationConfig {
            thinkingConfig = thinkingConfig {
                this.thinkingLevel = thinkingLevel
            }
        }
    )

    private val primaryChatModelLow by lazy {
        buildChatModel("gemini-4-hydrogen", ThinkingLevel.LOW)
    }

    private val primaryChatModelDeep by lazy {
        buildChatModel("gemini-4-hydrogen", ThinkingLevel.MEDIUM)
    }

    private val fallbackChatModel by lazy {
        buildChatModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)
    }

    private val autonomousPlanSchema = Schema.obj(
        properties = mapOf(
            "goal" to Schema.string(description = "Concise engineering objective"),
            "reasoningSummary" to Schema.string(description = "Deep architectural, spatial, or mathematical reasoning summary"),
            "architectureNotes" to Schema.string(description = "Dependencies, security checks, and system boundaries"),
            "steps" to Schema.array(
                description = "Ordered executable steps",
                items = Schema.obj(
                    properties = mapOf(
                        "stepNumber" to Schema.integer(description = "1-based step index"),
                        "title" to Schema.string(description = "Actionable step title"),
                        "targetPlatform" to Schema.enumeration(
                            values = listOf("ROBLOX_STUDIO", "NOVA_MCP", "BACKEND_API", "CODEBASE"),
                            description = "Target execution environment"
                        ),
                        "actionType" to Schema.enumeration(
                            values = listOf(
                                "inspect_project",
                                "create_instance",
                                "set_properties",
                                "create_or_update_script",
                                "create_gui",
                                "mcp_dispatch",
                                "verify_system",
                                "delete_instance"
                            ),
                            description = "Operation category"
                        ),
                        "targetPath" to Schema.string(description = "Explorer path, file path, or MCP tool"),
                        "payloadPreview" to Schema.string(description = "Exact Luau script, JSON properties, or code payload"),
                        "verificationCheck" to Schema.string(description = "How to verify this step succeeded"),
                        "requiresConfirmation" to Schema.boolean(description = "True if destructive or modifies critical state")
                    )
                )
            )
        )
    )

    private fun buildPlannerModel(
        modelName: String,
        thinkingLevel: ThinkingLevel,
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        systemInstruction = systemPrompt,
        generationConfig = generationConfig {
            responseMimeType = "application/json"
            responseSchema = autonomousPlanSchema
            maxOutputTokens = 8192
            thinkingConfig = thinkingConfig {
                this.thinkingLevel = thinkingLevel
            }
        }
    )

    private val primaryPlannerModel by lazy {
        buildPlannerModel("gemini-4-hydrogen", ThinkingLevel.LOW)
    }

    private val fallbackPlannerModel by lazy {
        buildPlannerModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_REGEX.containsMatchIn(message) ||
                TRANSIENT_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T,
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary NOVA model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary NOVA model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun streamReasoningTurn(
        userPrompt: String,
        mode: ReasoningMode,
        projectContext: String,
        recentMessages: List<NovaMessage>,
        attachedImage: Bitmap? = null,
        onChunk: (String) -> Unit,
    ): String {
        val primary = if (mode == ReasoningMode.DEEP_REASONING) {
            primaryChatModelDeep
        } else {
            primaryChatModelLow
        }

        val historyContents = mutableListOf<Content>()
        if (projectContext.isNotBlank()) {
            historyContents += content("user") {
                text("Active project context & architectural memory:\n$projectContext")
            }
            historyContents += content("model") {
                text("Project context loaded into NOVA Engine working memory.")
            }
        }
        recentMessages.takeLast(8).forEach { msg ->
            val role = if (msg.role == "USER") "user" else "model"
            if (msg.content.isNotBlank()) {
                historyContents += content(role) { text(msg.content.take(4000)) }
            }
        }

        val enrichedPrompt = buildString {
            append("[NOVA_MODE: ${mode.name} (${mode.subtitle})]\n")
            append(userPrompt.trim())
        }

        return runWithFallback(primary, fallbackChatModel) { model ->
            val accumulated = StringBuilder()
            val stream = if (attachedImage != null) {
                val multimodal = content("user") {
                    image(attachedImage)
                    text(enrichedPrompt)
                }
                model.generateContentStream(historyContents + multimodal)
            } else {
                val chat = model.startChat(history = historyContents)
                chat.sendMessageStream(enrichedPrompt)
            }
            stream.collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    onChunk(accumulated.toString())
                }
            }
            accumulated.toString()
        }
    }

    suspend fun generateAutonomousPlan(
        goal: String,
        projectContext: String,
        targetHint: String,
    ): AutonomousPlan {
        val prompt = """
            Generate an executable, step-by-step autonomous engineering plan for NOVA Engine.
            Target environment hint: $targetHint
            Project context: ${projectContext.ifBlank { "Clean workspace" }}
            User goal: $goal
            
            For Roblox Studio goals, break down exact Workspace / ReplicatedStorage / ServerScriptService / StarterGui operations using supported actions (inspect_project, create_instance, set_properties, create_or_update_script, create_gui, verify_system) and provide real Luau source or Vector3/CFrame JSON properties in payloadPreview.
            Mark any delete_instance or destructive action with requiresConfirmation = true.
        """.trimIndent()

        val jsonString = runWithFallback(primaryPlannerModel, fallbackPlannerModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        require(jsonString.isNotBlank()) { "NOVA Engine returned an empty plan." }
        val root = JSONObject(jsonString)
        val stepsArray = root.optJSONArray("steps")
        val steps = buildList {
            if (stepsArray != null) {
                for (i in 0 until stepsArray.length()) {
                    val item = stepsArray.optJSONObject(i) ?: continue
                    add(
                        AutonomousPlanStep(
                            stepNumber = item.optInt("stepNumber", i + 1),
                            title = item.optString("title", "Step ${i + 1}"),
                            targetPlatform = item.optString("targetPlatform", "ROBLOX_STUDIO"),
                            actionType = item.optString("actionType", "create_instance"),
                            targetPath = item.optString("targetPath", "Workspace"),
                            payloadPreview = item.optString("payloadPreview", ""),
                            verificationCheck = item.optString("verificationCheck", "Verify output log"),
                            requiresConfirmation = item.optBoolean("requiresConfirmation", false),
                        )
                    )
                }
            }
        }

        return AutonomousPlan(
            goal = root.optString("goal", goal),
            reasoningSummary = root.optString("reasoningSummary", ""),
            architectureNotes = root.optString("architectureNotes", ""),
            steps = steps,
        )
    }

    private companion object {
        const val TAG = "NovaEngineRepo"
        const val PRIMARY_TIMEOUT_MS = 25_000L
        const val FALLBACK_TIMEOUT_MS = 35_000L
        val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
        val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
        val TRANSIENT_PHRASES = listOf(
            "unavailable",
            "overloaded",
            "high demand",
            "resource exhausted",
            "resource_exhausted",
            "quota",
            "rate limit",
            "too many requests",
            "deadline exceeded",
        )
    }
}
