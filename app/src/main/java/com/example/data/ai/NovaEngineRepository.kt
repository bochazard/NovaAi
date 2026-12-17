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
import com.google.firebase.ai.type.FunctionCallPart
import com.google.firebase.ai.type.FunctionDeclaration
import com.google.firebase.ai.type.FunctionResponsePart
import com.google.firebase.ai.type.Part
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import org.json.JSONObject

class NovaEngineRepository {

    private val systemPrompt = content {
        text(
            """
            You are NOVA Engine, an elite autonomous systems architect, mathematician, physicist, security auditor, and principal Roblox Luau game engineer powering NOVA AI, NOVA CONNECT, and NOVA MCP.

            Intelligence, Prototype-First & Tool Execution Standards:
            1. Think rigorously from first principles: decompose problems, check edge cases, verify invariants (types, bounds, concurrency, numerical stability, anti-exploit server validation), and execute real tools whenever the user asks you to inspect, build, modify, connect, sync, verify, or run any operation.
            2. PROTOTYPE-FIRST GAME BUILDING (MANDATORY): Whenever the user asks you to build something in Roblox (such as "build a beautiful mansion", an island, obby, shop, castle, base, or system):
               - First inspect status if useful (`studio_inspect_status`) and design a crisp, cohesive Prototype Blueprint (architectural layout, coordinate grid in studs, floor/room hierarchy, color palette `[R,G,B]`, materials, interior/exterior details, warm/accent lighting, and interactive Luau systems).
               - Immediately execute the prototype inside the game via `studio_build_prototype` (pushing folders, models, parts, wedges, lights, props, and `--!strict` Luau scripts in strict dependency order), or chained `studio_*` tool calls.
               - In your final response, present the concise **Prototype Plan** first, followed by the exact **In-Game Build Result** confirming what was created/queued in Roblox Studio.
            3. DO NOT just describe or pretend you performed an action—call the provided tool functions (`studio_build_prototype`, `studio_create_or_update_script`, `studio_create_instance`, `studio_set_properties`, `studio_delete_instance`, `studio_inspect_status`, `studio_sync_workspace`, `connect_roblox_account`, `mcp_dispatch_tool`, `workspace_update_memory`) to actually execute them, then report exact outcomes accurately.
            4. Support all programming languages fluently (Luau --!strict, Lua, Python, TypeScript, JavaScript, Kotlin, Rust, C++, Go, SQL, JSON, YAML, Bash).

            Strict Execution Routing Boundary (MANDATORY):
            5. ROBLOX STUDIO PLUGIN ONLY: Any connection to Roblox Studio or mutation of Roblox DataModel instances/scripts/GUIs (Workspace, ServerScriptService, ReplicatedStorage, StarterGui, Lighting, StarterPlayer, ChangeHistoryService, Tags, Attributes) MUST route exclusively through the NOVA CONNECT Studio Plugin (`studio_*` tools).
            6. NOVA MCP ONLY: All other operations—external codebases, backend APIs, databases, CLI/test verification, multi-language software tooling, and cross-client orchestration—MUST route exclusively through NOVA MCP (`mcp_dispatch_tool`). Never mix Roblox DataModel mutations into external MCP execution tools.

            Studio Operations Analysis:
            7. Whenever live Studio, connected MCP endpoint, or backend telemetry is present or retrieved via `studio_inspect_status`, analyze connection state, manifest capability alignment, pending queue order, path validity, failure logs, and security constraints before recommending or executing operations.
            """.trimIndent()
        )
    }

    private val novaOperationDeclarations: List<FunctionDeclaration> = listOf(
        FunctionDeclaration(
            name = "studio_build_prototype",
            description = "Plan and execute a complete multi-part Roblox Studio prototype (e.g. a mansion, island, building, courtyard, interior furniture, lighting, and scripts) in strict dependency order via NOVA CONNECT.",
            parameters = mapOf(
                "prototypeName" to Schema.string(description = "Name of the root model or folder to build in Studio, e.g. GrandMansionPrototype"),
                "architecturePlan" to Schema.string(description = "Structured prototype blueprint detailing layout dimensions (studs), wings/rooms, material & color palette, lighting, and interactive systems"),
                "stepsJson" to Schema.string(
                    description = "JSON array of ordered build steps. Each item has: {\"action\":\"create_instance\"|\"create_or_update_script\"|\"set_properties\",\"targetPath\":\"Workspace\",\"name\":\"Foundation\",\"className\":\"Part\"|\"Model\"|\"Folder\"|\"WedgePart\"|\"PointLight\"|\"Script\",\"properties\":{\"Size\":[80,2,60],\"Position\":[0,1,0],\"Color\":[240,235,225],\"Material\":\"Marble\",\"Anchored\":true},\"source\":\"--!strict Luau source for script steps\"}"
                ),
            ),
        ),
        FunctionDeclaration(
            name = "studio_create_or_update_script",
            description = "Create or update a Luau Script, LocalScript, or ModuleScript inside Roblox Studio via NOVA CONNECT.",
            parameters = mapOf(
                "targetPath" to Schema.string(description = "Roblox parent Explorer path such as ServerScriptService, ReplicatedStorage, StarterPlayer.StarterPlayerScripts, or StarterGui"),
                "name" to Schema.string(description = "Name of the script instance"),
                "className" to Schema.enumeration(values = listOf("Script", "LocalScript", "ModuleScript"), description = "Roblox script class"),
                "source" to Schema.string(description = "Complete --!strict Luau source code for the script"),
            ),
        ),
        FunctionDeclaration(
            name = "studio_create_instance",
            description = "Create a Roblox DataModel instance (Folder, Model, Part, ScreenGui, Frame, TextButton, RemoteEvent, ProximityPrompt, etc.) inside Roblox Studio via NOVA CONNECT.",
            parameters = mapOf(
                "targetPath" to Schema.string(description = "Roblox parent path such as Workspace, ReplicatedStorage, or StarterGui"),
                "name" to Schema.string(description = "Instance name"),
                "className" to Schema.string(description = "Roblox ClassName (e.g. Part, Model, Folder, ScreenGui, Frame, TextButton, RemoteEvent, ProximityPrompt)"),
                "propertiesJson" to Schema.string(description = "Optional JSON object string of properties such as {\"Position\":[0,5,0],\"Size\":[10,1,10],\"Anchored\":true}"),
            ),
            optionalParameters = listOf("propertiesJson"),
        ),
        FunctionDeclaration(
            name = "studio_set_properties",
            description = "Modify properties on an existing Roblox Studio instance via NOVA CONNECT.",
            parameters = mapOf(
                "targetPath" to Schema.string(description = "Full Roblox Explorer path to the instance, e.g. Workspace.SpawnPlatform"),
                "propertiesJson" to Schema.string(description = "JSON object string of properties to set"),
            ),
        ),
        FunctionDeclaration(
            name = "studio_delete_instance",
            description = "Delete an existing Roblox Studio instance via NOVA CONNECT. Only call when the user explicitly requests deletion.",
            parameters = mapOf(
                "targetPath" to Schema.string(description = "Parent Explorer path, e.g. Workspace"),
                "name" to Schema.string(description = "Name of the instance to delete"),
                "confirmDestructive" to Schema.boolean(description = "Must be true to confirm deletion"),
            ),
        ),
        FunctionDeclaration(
            name = "studio_inspect_status",
            description = "Inspect live Roblox Studio plugin connection status, backend manifest, supported actions, pending operations queue, and linked Roblox account.",
            parameters = emptyMap(),
        ),
        FunctionDeclaration(
            name = "studio_sync_workspace",
            description = "Synchronize the active workspace context and linked Roblox account to the NOVA CONNECT backend.",
            parameters = emptyMap(),
        ),
        FunctionDeclaration(
            name = "connect_roblox_account",
            description = "Verify and link a Roblox Creator username and optional Experience Place ID via live Roblox APIs.",
            parameters = mapOf(
                "username" to Schema.string(description = "Roblox username (3-20 alphanumeric or underscore characters)"),
                "placeId" to Schema.string(description = "Optional numeric Roblox Place ID"),
            ),
            optionalParameters = listOf("placeId"),
        ),
        FunctionDeclaration(
            name = "mcp_dispatch_tool",
            description = "Invoke an external NOVA MCP tool (nova_prompt, nova_codebase_analyze, nova_api_orchestrate, nova_verify_system, nova_studio_telemetry_read, nova_project_sync) for non-Studio codebase, API, math, or verification operations.",
            parameters = mapOf(
                "toolName" to Schema.string(description = "MCP tool name such as nova_codebase_analyze, nova_api_orchestrate, nova_verify_system, nova_prompt, nova_studio_telemetry_read, or nova_project_sync"),
                "argumentsJson" to Schema.string(description = "JSON object string of tool arguments"),
            ),
        ),
        FunctionDeclaration(
            name = "workspace_update_memory",
            description = "Save or update architectural memory and context summary on the active NOVA workspace project.",
            parameters = mapOf(
                "contextSummary" to Schema.string(description = "Updated architectural memory summary for the active workspace"),
                "description" to Schema.string(description = "Optional updated project description"),
            ),
            optionalParameters = listOf("description"),
        ),
    )

    private val chatTools: List<Tool> by lazy {
        listOf(Tool.functionDeclarations(novaOperationDeclarations))
    }

    private fun buildChatModel(
        modelName: String,
        thinkingLevel: ThinkingLevel,
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        systemInstruction = systemPrompt,
        tools = chatTools,
        generationConfig = generationConfig {
            thinkingConfig = thinkingConfig {
                this.thinkingLevel = thinkingLevel
            }
        }
    )

    private val primaryChatModelBalanced by lazy {
        buildChatModel("gemini-4-hydrogen", ThinkingLevel.LOW)
    }

    private val primaryChatModelHigh by lazy {
        buildChatModel("gemini-4-hydrogen", ThinkingLevel.LOW)
    }

    private val fallbackChatModel by lazy {
        buildChatModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)
    }

    private val tertiaryChatModel by lazy {
        buildChatModel("gemini-3.8-flash", ThinkingLevel.LOW)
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
        tertiary: GenerativeModel? = null,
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
            currentCoroutineContext().ensureActive()
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary NOVA model hit transient error or quota limit; seamlessly falling back", e)
        }

        if (tertiary == null) {
            return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
        }

        try {
            return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Secondary NOVA model timed out after ${FALLBACK_TIMEOUT_MS}ms; trying tertiary", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            currentCoroutineContext().ensureActive()
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Secondary NOVA model hit transient error; trying tertiary model", e)
        }

        return withTimeout(TERTIARY_TIMEOUT_MS) { block(tertiary) }
    }

    suspend fun streamReasoningTurn(
        userPrompt: String,
        mode: ReasoningMode,
        projectContext: String,
        studioTelemetrySnapshot: String,
        recentMessages: List<NovaMessage>,
        attachedImage: Bitmap? = null,
        toolExecutor: (suspend (toolName: String, args: Map<String, JsonElement>) -> JsonObject)? = null,
        onToolProgress: (String) -> Unit = {},
        onChunk: (String) -> Unit,
    ): String {
        val primary = if (mode == ReasoningMode.DEEP_REASONING || mode == ReasoningMode.ARCHITECT) {
            primaryChatModelHigh
        } else {
            primaryChatModelBalanced
        }

        val conversationTurns = mutableListOf<Content>()

        if (projectContext.isNotBlank() || studioTelemetrySnapshot.isNotBlank()) {
            val contextText = buildString {
                if (projectContext.isNotBlank()) {
                    appendLine("Active project context & architectural memory:")
                    appendLine(projectContext)
                    appendLine()
                }
                if (studioTelemetrySnapshot.isNotBlank()) {
                    appendLine(studioTelemetrySnapshot)
                }
            }.trim()
            conversationTurns += content("user") { text(contextText) }
            conversationTurns += content("model") {
                text("Understood. Project architectural context, live Studio telemetry, and NOVA execution tools are loaded.")
            }
        }

        val messageTurns = mutableListOf<Pair<String, String>>()
        recentMessages.takeLast(8).forEach { msg ->
            val role = if (msg.role.equals("USER", ignoreCase = true)) "user" else "model"
            val text = msg.content.trim()
            if (text.isNotBlank()) {
                if (messageTurns.isNotEmpty() && messageTurns.last().first == role) {
                    val prev = messageTurns.removeAt(messageTurns.size - 1)
                    messageTurns += role to "${prev.second}\n\n$text"
                } else {
                    messageTurns += role to text
                }
            }
        }

        if (messageTurns.isNotEmpty() && messageTurns.last().first == "user") {
            messageTurns.removeAt(messageTurns.size - 1)
        }
        if (conversationTurns.isEmpty() && messageTurns.isNotEmpty() && messageTurns.first().first != "user") {
            messageTurns.removeAt(0)
        }
        messageTurns.forEach { (role, text) ->
            conversationTurns += content(role) { text(text.take(4000)) }
        }

        val enrichedPrompt = buildString {
            append("[NOVA_MODE: ${mode.name} (${mode.subtitle})]\n")
            append(userPrompt.trim())
        }

        val currentTurn = content("user") {
            if (attachedImage != null) {
                image(attachedImage)
            }
            text(enrichedPrompt)
        }

        val initialConversation = conversationTurns + currentTurn

        var activeModel = primary
        val workingConversation = initialConversation.toMutableList()
        val accumulatedDisplay = StringBuilder()

        for (round in 0 until MAX_TOOL_ROUNDS) {
            val roundParts = mutableListOf<Part>()
            val roundCalls = mutableListOf<FunctionCallPart>()

            val collectRound: suspend (GenerativeModel) -> Unit = { model ->
                roundParts.clear()
                roundCalls.clear()
                model.generateContentStream(workingConversation).collect { chunk ->
                    val candidateParts = chunk.candidates.firstOrNull()?.content?.parts.orEmpty()
                    if (candidateParts.isNotEmpty()) {
                        roundParts += candidateParts
                        candidateParts.filterIsInstance<FunctionCallPart>().forEach { call ->
                            roundCalls += call
                        }
                    } else if (chunk.functionCalls.isNotEmpty()) {
                        roundParts += chunk.functionCalls
                        roundCalls += chunk.functionCalls
                    }

                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        accumulatedDisplay.append(delta)
                        onChunk(accumulatedDisplay.toString())
                    }
                }
            }

            if (round == 0) {
                activeModel = try {
                    withTimeout(PRIMARY_TIMEOUT_MS) {
                        collectRound(primary)
                        primary
                    }
                } catch (e: TimeoutCancellationException) {
                    currentCoroutineContext().ensureActive()
                    Log.w(TAG, "Primary NOVA model timed out on round 0; falling back", e)
                    accumulatedDisplay.clear()
                    withTimeout(FALLBACK_TIMEOUT_MS) {
                        collectRound(fallbackChatModel)
                        fallbackChatModel
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    currentCoroutineContext().ensureActive()
                    if (!isTransientAiFailure(e)) throw e
                    Log.w(TAG, "Primary NOVA model hit transient failure on round 0; falling back", e)
                    accumulatedDisplay.clear()
                    try {
                        withTimeout(FALLBACK_TIMEOUT_MS) {
                            collectRound(fallbackChatModel)
                            fallbackChatModel
                        }
                    } catch (e2: Exception) {
                        if (e2 is CancellationException && e2 !is TimeoutCancellationException) throw e2
                        if (e2 !is TimeoutCancellationException && !isTransientAiFailure(e2)) throw e2
                        accumulatedDisplay.clear()
                        withTimeout(TERTIARY_TIMEOUT_MS) {
                            collectRound(tertiaryChatModel)
                            tertiaryChatModel
                        }
                    }
                }
            } else {
                withTimeout(FALLBACK_TIMEOUT_MS) {
                    collectRound(activeModel)
                }
            }

            if (roundCalls.isEmpty() || toolExecutor == null) {
                break
            }

            // Append the model's function-call turn verbatim (preserving thoughtSignature and ids)
            workingConversation += Content(role = "model", parts = roundParts)

            val responseParts = mutableListOf<Part>()
            for (call in roundCalls) {
                onToolProgress("Executing ${call.name}...")
                val resultJson = toolExecutor(call.name, call.args)
                responseParts += FunctionResponsePart(
                    name = call.name,
                    response = resultJson,
                    id = call.id,
                )
            }
            workingConversation += Content(role = "user", parts = responseParts)

            if (accumulatedDisplay.isNotEmpty() && !accumulatedDisplay.endsWith("\n")) {
                accumulatedDisplay.append("\n\n")
            }
        }

        return accumulatedDisplay.toString().trim()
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
        const val MAX_TOOL_ROUNDS = 10
        const val PRIMARY_TIMEOUT_MS = 35_000L
        const val FALLBACK_TIMEOUT_MS = 40_000L
        const val TERTIARY_TIMEOUT_MS = 30_000L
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
