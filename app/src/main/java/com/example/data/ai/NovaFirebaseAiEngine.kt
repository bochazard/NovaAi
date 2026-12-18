package com.example.data.ai

import android.graphics.Bitmap
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.FunctionDeclaration
import com.google.firebase.ai.type.FunctionResponsePart
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.Tool
import com.example.data.mcp.NovaMcpRegistry
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import com.google.firebase.ai.type.content

/** Cloud-backed NOVA inference through Firebase AI Logic. */
class NovaFirebaseAiEngine {
    companion object {
        const val MODEL_NAME = "gemini-4-hydrogen"
        const val FAST_MODEL_NAME = "gemini-3.5-flash-lite"
    }

    suspend fun generate(
        prompt: String,
        projectId: String,
        assistantMode: String = "GENERAL",
        projectContext: String,
        recentHistory: List<Pair<String, String>>,
        attachedImage: Bitmap? = null,
        onStatus: (String) -> Unit,
        onChunk: (String) -> Unit,
    ): String {
        require(prompt.isNotBlank()) { "Enter a message before sending." }

        val profileInstructions = when (assistantMode.uppercase()) {
            "STUDIO_BUILDER" -> """
                You are NOVA Studio Builder, an expert Roblox game-development assistant.
                Focus on Luau, Roblox Studio, architecture, gameplay systems, UI, performance,
                replication, security, and mobile controls. Give complete, syntactically valid
                Luau and exact Explorer locations when code is requested. Separate server and
                client responsibilities. Validate client requests on the server. Never invent
                object names, APIs, plugin capabilities, or successful test results.
            """.trimIndent()
            "DEEP_REASONING" -> """
                Solve carefully. Check assumptions and edge cases, then give a clear conclusion.
                Never fabricate calculations, benchmarks, sources, or execution results.
            """.trimIndent()
            "MCP_ORCHESTRATOR" -> """
                Help plan safe operations across connected NOVA tools. Identify target, inputs,
                dependencies, risk, and verification. Never claim a tool ran unless a tool result
                confirms it. Require confirmation for destructive or externally modifying actions.
            """.trimIndent()
            else -> """
                You are NOVA, a helpful general-purpose AI assistant. Answer the user's actual
                question directly. Do not assume every question is about Roblox or programming.
                Help with everyday questions, writing, mathematics, coding, and technical design.
                Be accurate, explain uncertainty, and never claim actions you did not perform.
            """.trimIndent()
        }

        val history = recentHistory.takeLast(8)
            .filter { it.second.isNotBlank() }
            .mapNotNull { (role, message) ->
                val firebaseRole = when (role.uppercase()) {
                    "USER" -> "user"
                    "NOVA", "MODEL", "ASSISTANT" -> "model"
                    else -> null
                } ?: return@mapNotNull null
                content(role = firebaseRole) { text(message.take(1800)) }
            }
        val systemInstruction = buildString {
            append("You are NOVA.\n")
            append(profileInstructions)
            if (projectContext.isNotBlank()) {
                append("\n\nRelevant workspace context:\n")
                append(projectContext.take(3000))
            }
            append("\n\n")
            append(NovaMcpRegistry.assistantContext())
            append("\nTreat the MCP status above as authoritative live application state. When the user asks whether Rustudio, Roblox Studio, GitHub, or another MCP service is connected, answer from the listed connected server names and tool inventory. Do not confuse the NOVA CONNECT Roblox plugin bridge with an MCP server. If a server is connected but its tools require approval, say it is connected and explain the permission state; never say it is disconnected.")
        }

        val connectedTools = NovaMcpRegistry.availableTools().take(128)
        val tools = connectedTools.map { registered ->
            val root = registered.inputSchema
            val properties = root["properties"]?.jsonObject.orEmpty()
            val required = root["required"]?.jsonArray?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.orEmpty()
            FunctionDeclaration(
                name = registered.exposedName,
                description = registered.description.take(800),
                parameters = properties.mapValues { (_, schema) -> schemaToFirebase(schema) },
                optionalParameters = properties.keys.filterNot { it in required },
            )
        }
        val model = Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = when (assistantMode.uppercase()) {
                "ARCHITECT", "MCP_ORCHESTRATOR" -> FAST_MODEL_NAME
                "STUDIO_BUILDER", "DEEP_REASONING" -> MODEL_NAME
                else -> FAST_MODEL_NAME
            },
            systemInstruction = content { text(systemInstruction) },
            tools = if (tools.isEmpty()) emptyList() else listOf(Tool.functionDeclarations(tools)),
        )
        onStatus("Connecting to NOVA…")
        val chat = model.startChat(history = history)
        val request = content {
            attachedImage?.let { image(it) }
            text(prompt)
        }
        var response = chat.sendMessage(request)
        var toolRounds = 0
        while (response.functionCalls.isNotEmpty() && toolRounds < 4) {
            toolRounds++
            val functionResponses = response.functionCalls.map { call ->
                val target = connectedTools.firstOrNull { it.exposedName == call.name }
                val result = if (target == null) {
                    buildJsonObject { put("error", JsonPrimitive("Unknown or blocked MCP tool.")) }
                } else if (NovaMcpRegistry.permission(target.exposedName) != NovaMcpRegistry.Permission.ALWAYS_ALLOW) {
                    buildJsonObject {
                        put("error", JsonPrimitive("Approval required. This tool was NOT executed. Ask the user to set '${target.displayTitle}' to Always in Connectors, or cancel the action."))
                        put("permission", JsonPrimitive(NovaMcpRegistry.permission(target.exposedName).name))
                    }
                } else {
                    val callArgs = kotlinx.serialization.json.JsonObject(call.args)
                    onStatus("Running MCP tool: ${target.displayTitle}…")
                    runCatching {
                        val localExec = target.localExecutor
                        when {
                            localExec != null -> localExec.invoke(callArgs)
                            target.client != null -> target.client.callTool(target.remoteName, callArgs)
                            else -> error("Connector transport is unavailable for ${target.remoteName}.")
                        }
                    }.fold(
                        onSuccess = { value ->
                            buildJsonObject { put("result", value) }
                        },
                        onFailure = { error ->
                            buildJsonObject { put("error", JsonPrimitive(error.message ?: "MCP tool failed.")) }
                        },
                    )
                }
                FunctionResponsePart(call.name, result, call.id)
            }
            response = chat.sendMessage(content(role = "user") {
                functionResponses.forEach { part(it) }
            })
        }
        val finalText = response.text.orEmpty().trim()
        onChunk(finalText)
        return finalText.also {
            check(it.isNotBlank()) {
                if (toolRounds >= 4) "NOVA reached the MCP tool-call limit. Ask it to continue."
                else "Firebase AI returned an empty response. Check Firebase AI Logic and App Check setup."
            }
        }
    }

    private fun schemaToFirebase(element: kotlinx.serialization.json.JsonElement): Schema {
        val schema = element as? kotlinx.serialization.json.JsonObject ?: return Schema.string()
        val description = (schema["description"] as? JsonPrimitive)?.contentOrNull
        return when ((schema["type"] as? JsonPrimitive)?.contentOrNull?.lowercase()) {
            "string" -> {
                val values = schema["enum"]?.jsonArray?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.orEmpty()
                if (values.isNotEmpty()) Schema.enumeration(values, description) else Schema.string(description)
            }
            "integer" -> Schema.integer(description)
            "number" -> Schema.double(description)
            "boolean" -> Schema.boolean(description)
            "array" -> Schema.array(
                items = schema["items"]?.let(::schemaToFirebase) ?: Schema.string(),
                description = description,
            )
            "object" -> {
                val properties = schema["properties"]?.jsonObject.orEmpty()
                val required = schema["required"]?.jsonArray?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.orEmpty()
                Schema.obj(
                    properties = properties.mapValues { (_, child) -> schemaToFirebase(child) },
                    optionalProperties = properties.keys.filterNot { it in required },
                    description = description,
                )
            }
            else -> Schema.string(description)
        }
    }
}
