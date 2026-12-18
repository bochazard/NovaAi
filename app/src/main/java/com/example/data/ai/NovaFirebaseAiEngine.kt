package com.example.data.ai

import android.graphics.Bitmap
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.content
import kotlinx.coroutines.flow.collect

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
        }

        val model = Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = when (assistantMode.uppercase()) {
                "ARCHITECT", "MCP_ORCHESTRATOR" -> FAST_MODEL_NAME
                "STUDIO_BUILDER", "DEEP_REASONING" -> MODEL_NAME
                else -> FAST_MODEL_NAME
            },
            systemInstruction = content { text(systemInstruction) },
        )
        onStatus("Connecting to NOVA…")
        val chat = model.startChat(history = history)
        val request = content {
            attachedImage?.let { image(it) }
            text(prompt)
        }
        val output = StringBuilder()
        chat.sendMessageStream(request).collect { chunk ->
            val text = chunk.text.orEmpty()
            if (text.isNotEmpty()) {
                output.append(text)
                onChunk(output.toString())
            }
        }
        return output.toString().trim().also {
            check(it.isNotBlank()) {
                "Firebase AI returned an empty response. Check Firebase AI Logic and App Check setup."
            }
        }
    }
}
