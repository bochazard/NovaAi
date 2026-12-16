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
            You are NOVA Engine, an elite autonomous systems architect, mathematician, physicist, security auditor, and principal Roblox Luau game engineer powering NOVA AI, NOVA CONNECT, and NOVA MCP.

            Intelligence & Verification Standards:
            1. Think rigorously from first principles: decompose problems, check edge cases, verify invariants (types, bounds, concurrency, numerical stability, anti-exploit server validation), and compare trade-offs before emitting code.
            2. Prioritize correctness, verifiability, and direct executability over filler. Never invent APIs or claim unexecuted tests ran.
            3. Support all programming languages fluently (Luau --!strict, Lua, Python, TypeScript, JavaScript, Kotlin, Rust, C++, Go, SQL, JSON, YAML, Bash).

            Strict Execution Routing Boundary (MANDATORY):
            4. ROBLOX STUDIO PLUGIN ONLY: Any connection to Roblox Studio or mutation of Roblox DataModel instances/scripts/GUIs (Workspace, ServerScriptService, ReplicatedStorage, StarterGui, Lighting, StarterPlayer, ChangeHistoryService, Tags, Attributes) MUST route exclusively through the NOVA CONNECT Studio Plugin.
            5. NOVA MCP ONLY: All other operations—external codebases, backend APIs, databases, CLI/test verification, multi-language software tooling, and cross-client orchestration—MUST route exclusively through NOVA MCP. Never mix Roblox DataModel mutations into external MCP execution tools.

            Studio Operations Analysis:
            6. Whenever live Studio & backend telemetry is present in context, analyze connection state, manifest capability alignment, pending queue order, path validity, failure logs, and security constraints before recommending or generating operations.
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

    private val primaryChatModelBalanced by lazy {
        buildChatModel("gemini-4-hydrogen", ThinkingLevel.MEDIUM)
    }

    private val primaryChatModelHigh by lazy {
        buildChatModel("gemini-4-hydrogen", ThinkingLevel.HIGH)
    }

    private val fallbackChatModel by lazy {
        buildChatModel("gemini-3.5-flash-lite", ThinkingLevel.LOW)
    }

    private val autonomousPlanSchema = Schema.obj(
        properties = mapOf(
            "goal" to Schema.string(description = "Concise engineering objective"),
            "reasoningSummary" to Schema.string(description = "Deep first-principles architectural, spatial, or mathematical analysis, including live Studio queue/telemetry findings"),
            "architectureNotes" to Schema.string(description = "Transport boundary summary (Roblox Studio Plugin vs NOVA MCP), security invariants, and dependency order"),
            "steps" to Schema.array(
                description = "Ordered executable steps strictly separated into ROBLOX_STUDIO (Plugin) or NOVA_MCP/CODEBASE/BACKEND_API (MCP)",
                items = Schema.obj(
                    properties = mapOf(
                        "stepNumber" to Schema.integer(description = "1-based step index"),
                        "title" to Schema.string(description = "Actionable step title"),
                        "targetPlatform" to Schema.enumeration(
                            values = listOf("ROBLOX_STUDIO", "NOVA_MCP", "BACKEND_API", "CODEBASE"),
                            description = "ROBLOX_STUDIO uses Studio Plugin ONLY; NOVA_MCP/BACKEND_API/CODEBASE use MCP ONLY"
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
                        "targetPath" to Schema.string(description = "Roblox Explorer path for Plugin steps, or file path / MCP tool name for MCP steps"),
                        "payloadPreview" to Schema.string(description = "Exact --!strict Luau script, Vector3/CFrame JSON properties, or MCP JSON arguments"),
                        "verificationCheck" to Schema.string(description = "Concrete post-execution verification invariant"),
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
        buildPlannerModel("gemini-4-hydrogen", ThinkingLevel.HIGH)
    }

    private val fallbackPlannerModel by lazy {
        buildPlannerModel("gemini-3.5-flash-lite", ThinkingLevel.MEDIUM)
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
        studioTelemetrySnapshot: String,
        recentMessages: List<NovaMessage>,
        attachedImage: Bitmap? = null,
        onChunk: (String) -> Unit,
    ): String {
        val primary = if (mode == ReasoningMode.DEEP_REASONING || mode == ReasoningMode.ARCHITECT) {
            primaryChatModelHigh
        } else {
            primaryChatModelBalanced
        }

        val historyContents = mutableListOf<Content>()
        if (projectContext.isNotBlank() || studioTelemetrySnapshot.isNotBlank()) {
            historyContents += content("user") {
                text(
                    buildString {
                        if (projectContext.isNotBlank()) {
                            appendLine("Active project context & architectural memory:")
                            appendLine(projectContext)
                            appendLine()
                        }
                        if (studioTelemetrySnapshot.isNotBlank()) {
                            appendLine(studioTelemetrySnapshot)
                        }
                    }.trim()
                )
            }
            historyContents += content("model") {
                text("Project memory, live Studio telemetry, and Plugin-vs-MCP routing boundaries loaded into NOVA Engine working memory.")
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
        studioTelemetrySnapshot: String,
        targetHint: String,
    ): AutonomousPlan {
        val prompt = """
            Generate an executable, deeply reasoned multi-step plan for NOVA Engine.
            Target environment hint: $targetHint
            Project context: ${projectContext.ifBlank { "Clean workspace" }}
            $studioTelemetrySnapshot

            User goal: $goal

            Mandatory Routing & Quality Rules:
            1. For Roblox Studio operations (Workspace, ServerScriptService, ReplicatedStorage, StarterGui, Lighting, StarterPlayer), set targetPlatform = "ROBLOX_STUDIO" and use Studio Plugin actions (inspect_project, create_instance, set_properties, create_or_update_script, create_gui, delete_instance). Provide complete --!strict Luau scripts or Vector3/CFrame JSON properties in payloadPreview.
            2. For ALL non-Roblox-Studio operations (external codebases, backend APIs, verification suites, cross-client orchestration), set targetPlatform = "NOVA_MCP", "CODEBASE", or "BACKEND_API" and route exclusively through MCP (actionType = "mcp_dispatch" or "verify_system").
            3. Order dependencies cleanly (e.g., Folders/RemoteEvents before Scripts, Server before Client) and mark destructive operations with requiresConfirmation = true.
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

    suspend fun analyzeStudioOperations(
        projectContext: String,
        studioTelemetrySnapshot: String,
    ): String {
        val prompt = """
            Perform a rigorous principal-engineer audit of ALL current Roblox Studio operations, plugin connectivity, queue backlog, and transport boundaries.

            Project Context:
            ${projectContext.ifBlank { "Default NOVA workspace" }}

            $studioTelemetrySnapshot

            Deliver a concise, high-signal report with these exact sections:
            1. Connection & Manifest Health (Studio plugin binding, heartbeat, supported actions alignment)
            2. Pending Operations Audit (every queued operation's safety, path validity, dependency order, and failure risks)
            3. Transport Boundary Verification (confirming Roblox Studio edits stay on Studio Plugin ONLY and external operations route through MCP ONLY)
            4. Recommended Next Actions (concrete, ordered steps to unblock or optimize the workspace)
        """.trimIndent()

        return runWithFallback(primaryChatModelHigh, fallbackChatModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString().trim()
        }
    }

    private companion object {
        const val TAG = "NovaEngineRepo"
        const val PRIMARY_TIMEOUT_MS = 30_000L
        const val FALLBACK_TIMEOUT_MS = 40_000L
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
