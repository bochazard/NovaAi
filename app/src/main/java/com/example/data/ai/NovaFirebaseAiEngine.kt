package com.example.data.ai

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.example.data.audio.NovaSongNote
import com.example.data.audio.NovaSongSpec
import com.example.data.mcp.NovaMcpRegistry
import com.example.security.ensureFirebaseInitialized
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.FunctionCallPart
import com.google.firebase.ai.type.FunctionDeclaration
import com.google.firebase.ai.type.FunctionResponsePart
import com.google.firebase.ai.type.GenerativeBackend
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
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

/** Zero-permission audio attachment payload kept comfortably below Firebase AI Logic's 20 MB inline limit. */
data class NovaAudioAttachment(
    val bytes: ByteArray,
    val mimeType: String,
    val displayName: String,
    val sizeBytes: Long = bytes.size.toLong(),
) {
    companion object {
        const val MAX_BYTES = 18 * 1024 * 1024L
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is NovaAudioAttachment) return false
        return displayName == other.displayName &&
            mimeType == other.mimeType &&
            sizeBytes == other.sizeBytes &&
            bytes.contentEquals(other.bytes)
    }

    override fun hashCode(): Int {
        var result = bytes.contentHashCode()
        result = 31 * result + mimeType.hashCode()
        result = 31 * result + displayName.hashCode()
        result = 31 * result + sizeBytes.hashCode()
        return result
    }
}

/** Cloud-backed NOVA inference through Firebase AI Logic. */
class NovaFirebaseAiEngine(
    private val appContext: Context? = null,
) {
    companion object {
        private const val TAG = "NovaFirebaseAiEngine"
        const val MODEL_NAME = "gemini-helium"
        const val FAST_MODEL_NAME = "gemini-3.5-flash-lite"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L
        private const val MAX_MCP_TOOL_ROUNDS = 12

        fun modelForMode(assistantMode: String): String = MODEL_NAME

        // Gemini Helium currently supports MINIMAL thinking only in Firebase AI Logic.
        // Sending LOW causes a non-retryable 400 response, which surfaced as the generic
        // "NOVA cloud AI could not generate a response" error in Studio Builder mode.
        fun thinkingLevelForMode(assistantMode: String): ThinkingLevel = ThinkingLevel.MINIMAL

        private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_PHRASES = listOf(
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

    private fun buildModel(
        modelName: String,
        level: ThinkingLevel,
        systemInstruction: String,
        tools: List<FunctionDeclaration>,
    ): GenerativeModel = Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        },
        systemInstruction = content { text(systemInstruction) },
        tools = if (tools.isEmpty()) emptyList() else listOf(Tool.functionDeclarations(tools)),
    )

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    suspend fun generate(
        prompt: String,
        projectId: String,
        assistantMode: String = "GENERAL",
        projectContext: String,
        recentHistory: List<Pair<String, String>>,
        attachedImage: Bitmap? = null,
        attachedAudio: NovaAudioAttachment? = null,
        websiteContext: String = "",
        onStatus: (String) -> Unit,
        onChunk: (String) -> Unit,
    ): String {
        require(prompt.isNotBlank() || attachedImage != null || attachedAudio != null) {
            "Enter a message or attach an image/audio file before sending."
        }
        if (attachedAudio != null) {
            require(attachedAudio.bytes.size <= NovaAudioAttachment.MAX_BYTES) {
                "Audio file exceeds the 18 MB limit. Please choose a shorter clip."
            }
        }

        val initialized = runCatching {
            appContext?.let { ensureFirebaseInitialized(it) } ?: FirebaseApp.getInstance()
        }.getOrNull()
        check(initialized != null) {
            "Firebase is not initialized in this process. Verify google-services.json and restart NOVA AI."
        }

        val profileInstructions = when (assistantMode.uppercase()) {
            "STUDIO_BUILDER" -> """
                You are NOVA Studio Builder, an expert Roblox game-development architect.
                Always start Luau scripts with `--!strict`, use `task.wait`/`task.spawn`/`task.delay`
                (never deprecated `wait`/`spawn`/`delay`), configure `Instance.new` properties before
                assigning `.Parent`, wrap DataStore calls in `pcall` with retry backoff and `BindToClose`,
                validate all RemoteEvent/RemoteFunction inputs on the server, never emit `loadstring`,
                and provide exact Explorer locations plus concise Play Solo verification steps.
                Separate server and client responsibilities and never invent object names or test results.
            """.trimIndent()
            "DEEP_REASONING" -> """
                Solve carefully. Check assumptions, edge cases, complexity, and failure modes, then give
                a clear verified conclusion. Never fabricate calculations, benchmarks, or test results.
            """.trimIndent()
            "MCP_ORCHESTRATOR" -> """
                Plan safe, surgical engineering operations across connected NOVA tools. Specify target file,
                inputs, dependencies, minimal diffs, security checks (auth, input validation, parameterized
                queries, zero hardcoded secrets), and verification commands. Never claim a tool ran unless
                a tool result confirms it. Require confirmation for destructive or externally modifying actions.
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
            append("\nTreat the MCP status above as authoritative live application state. When the user asks whether Rustudio, Roblox Studio, GitHub, or another MCP service is connected, answer from the listed connected server names and tool inventory. Do not confuse the NOVA CONNECT Roblox plugin bridge with an MCP server. If a server is connected but its tools require approval, say it is connected and explain the permission state; never say it is disconnected.")
            append("\nWhen asked to compose, write, or generate a song, music track, or soundtrack, write complete lyrics and musical chords, and emit the complete song as a fenced code block with language ```nova-song containing valid JSON with title, genre, mood, tempoBpm, key, chords, melodyNotes, bassNotes, and lyrics so the interactive audio player and web preview can render it.")
            append("\nMultimodal recognition: You can analyze attached images (objects, UI layouts, text/OCR, colors, defects), attached music/audio clips (genre, mood, estimated tempo, instruments, vocals/lyrics, structure, sound quality), and verified website snapshots supplied in the prompt. Never fabricate details about media or websites that were not provided or failed to load.")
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

        val primaryModelName = modelForMode(assistantMode)
        val primaryLevel = thinkingLevelForMode(assistantMode)

        onStatus("Connecting to NOVA…")

        suspend fun runSessionOn(
            modelName: String,
            level: ThinkingLevel,
        ): Pair<String, Int> {
            val model = buildModel(modelName, level, systemInstruction, tools)
            val chat = model.startChat(history = history)
            val promptWithWeb = buildString {
                append(prompt)
                if (websiteContext.isNotBlank()) {
                    append("\n\n---\n")
                    append(websiteContext.take(4000))
                }
            }
            var nextMessage = content {
                attachedImage?.let { image(it) }
                attachedAudio?.let { inlineData(it.bytes, it.mimeType) }
                text(promptWithWeb)
            }
            var toolRounds = 0
            val finalAccumulator = StringBuilder()

            while (true) {
                val roundText = StringBuilder()
                val calls = mutableListOf<FunctionCallPart>()
                chat.sendMessageStream(nextMessage).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        roundText.append(delta)
                        if (finalAccumulator.isEmpty()) {
                            onChunk(roundText.toString())
                        } else {
                            onChunk("$finalAccumulator\n$roundText")
                        }
                    }
                    if (chunk.functionCalls.isNotEmpty()) {
                        calls += chunk.functionCalls
                    }
                }
                if (roundText.isNotEmpty()) {
                    if (finalAccumulator.isNotEmpty()) finalAccumulator.append('\n')
                    finalAccumulator.append(roundText)
                }
                if (calls.isEmpty()) {
                    break
                }
                if (toolRounds >= MAX_MCP_TOOL_ROUNDS) {
                    val limitNotice = "I completed $toolRounds MCP tool rounds. The remaining work was not executed. Ask me to continue and I will resume from the latest confirmed results."
                    if (finalAccumulator.isNotEmpty()) finalAccumulator.append('\n')
                    finalAccumulator.append(limitNotice)
                    onStatus("MCP batch limit reached; returning progress safely…")
                    break
                }
                toolRounds++
                val functionResponses = calls.map { call ->
                    val target = connectedTools.firstOrNull { it.exposedName == call.name }
                    val result = if (target == null) {
                        buildJsonObject { put("error", JsonPrimitive("Unknown or blocked MCP tool.")) }
                    } else if (NovaMcpRegistry.permission(target.exposedName) != NovaMcpRegistry.Permission.ALWAYS_ALLOW) {
                        buildJsonObject {
                            put("error", JsonPrimitive("Approval required. This tool was NOT executed. Ask the user to set '${target.displayTitle}' to Always in Connectors, or cancel the action."))
                            put("permission", JsonPrimitive(NovaMcpRegistry.permission(target.exposedName).name))
                        }
                    } else {
                        val callArgs = JsonObject(call.args)
                        onStatus("Running MCP tool: ${target.displayTitle}…")
                        runCatching {
                            val localExec = target.localExecutor
                            when {
                                localExec != null -> localExec.invoke(callArgs)
                                target.client != null -> target.client.callTool(target.remoteName, callArgs)
                                else -> error("Connector transport is unavailable for ${target.remoteName}.")
                            }
                        }.fold(
                            onSuccess = { value -> buildJsonObject { put("result", value) } },
                            onFailure = { error ->
                                buildJsonObject { put("error", JsonPrimitive(error.message ?: "MCP tool failed.")) }
                            },
                        )
                    }
                    FunctionResponsePart(call.name, result, call.id)
                }
                nextMessage = content(role = "user") {
                    functionResponses.forEach { part(it) }
                }
            }
            return finalAccumulator.toString().trim() to toolRounds
        }

        val (finalText, toolRounds) = try {
            withTimeout(PRIMARY_TIMEOUT_MS) {
                runSessionOn(primaryModelName, primaryLevel)
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model ($primaryModelName) timed out after ${PRIMARY_TIMEOUT_MS}ms; failing over to $FAST_MODEL_NAME", e)
            onStatus("Switching to fast NOVA engine…")
            withTimeout(FALLBACK_TIMEOUT_MS) {
                runSessionOn(FAST_MODEL_NAME, ThinkingLevel.MINIMAL)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model ($primaryModelName) hit transient error; failing over to $FAST_MODEL_NAME", e)
            onStatus("Retrying on fast NOVA engine…")
            withTimeout(FALLBACK_TIMEOUT_MS) {
                runSessionOn(FAST_MODEL_NAME, ThinkingLevel.MINIMAL)
            }
        }

        onChunk(finalText)
        return finalText.also {
            check(it.isNotBlank()) {
                if (toolRounds >= MAX_MCP_TOOL_ROUNDS) "NOVA completed the current MCP batch. Ask it to continue with the remaining work."
                else "Firebase AI returned an empty response. Check Firebase AI Logic and App Check setup."
            }
        }
    }

    suspend fun generateSong(
        prompt: String,
        genreHint: String = "",
    ): NovaSongSpec {
        val initialized = runCatching {
            appContext?.let { ensureFirebaseInitialized(it) } ?: FirebaseApp.getInstance()
        }.getOrNull()
        check(initialized != null) {
            "Firebase is not initialized in this process."
        }

        val songNoteSchema = Schema.obj(
            properties = mapOf(
                "pitch" to Schema.string("Note pitch e.g. C4, E4, G4, A4, B4, C5, D5, E5"),
                "startBeat" to Schema.double("Start beat offset in beats from 0.0 to 16.0"),
                "durationBeats" to Schema.double("Duration in beats e.g. 0.5, 1.0, 1.5, 2.0"),
            ),
            description = "Musical note specification with pitch and timing",
        )

        val songSchema = Schema.obj(
            properties = mapOf(
                "title" to Schema.string("Catchy creative song title"),
                "genre" to Schema.string("Musical genre, e.g. Chill Lo-Fi, Synthwave, Cyberpunk, Acoustic Pop, Roblox Obby Jam"),
                "mood" to Schema.string("Atmosphere or mood, e.g. Dreamy, Energetic, Uplifting, Nostalgic"),
                "tempoBpm" to Schema.integer("Tempo in BPM from 60 to 180"),
                "key" to Schema.string("Musical key signature e.g. A Minor, C Major, F Major, E Minor"),
                "timeSignature" to Schema.string("Time signature, e.g. 4/4"),
                "chords" to Schema.array(Schema.string("Chord name e.g. Am, F, C, G, Em, Dm"), "Sequence of 4 to 8 chords"),
                "melodyNotes" to Schema.array(songNoteSchema, "Sequence of 8 to 20 melody lead notes"),
                "bassNotes" to Schema.array(songNoteSchema, "Sequence of 4 to 8 bass notes in lower octave"),
                "lyrics" to Schema.string("Complete poetic song lyrics formatted with [Verse 1], [Chorus], [Verse 2]"),
                "description" to Schema.string("Short description of instruments and mood"),
            ),
            description = "Complete structured song composition",
        )

        val systemInstruction = """
            You are NOVA Song Studio, an AI music composer. Compose a complete, beautiful musical track
            matching the user's idea. Pick cohesive chords (e.g. Am - F - C - G or C - G - Am - F),
            a melodic note sequence that harmonizes with those chords, smooth basslines, and creative poetic lyrics.
            Always output clean structured JSON conforming to the schema.
        """.trimIndent()

        suspend fun runSongGeneration(modelName: String, level: ThinkingLevel): String {
            val model = Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
                modelName = modelName,
                generationConfig = generationConfig {
                    responseMimeType = "application/json"
                    responseSchema = songSchema
                    maxOutputTokens = 4096
                    thinkingConfig = thinkingConfig {
                        thinkingLevel = level
                    }
                },
                systemInstruction = content { text(systemInstruction) },
            )
            val fullPrompt = buildString {
                append("Compose a full song based on: $prompt")
                if (genreHint.isNotBlank()) append(" (Genre style: $genreHint)")
            }
            val builder = StringBuilder()
            model.generateContentStream(content { text(fullPrompt) }).collect { chunk ->
                chunk.text?.let { builder.append(it) }
            }
            return builder.toString().trim()
        }

        val rawJson = try {
            withTimeout(PRIMARY_TIMEOUT_MS) {
                runSongGeneration(MODEL_NAME, ThinkingLevel.MINIMAL)
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Song generation timed out on $MODEL_NAME; falling over to $FAST_MODEL_NAME", e)
            withTimeout(FALLBACK_TIMEOUT_MS) {
                runSongGeneration(FAST_MODEL_NAME, ThinkingLevel.MINIMAL)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Song generation transient failure on $MODEL_NAME; falling over to $FAST_MODEL_NAME", e)
            withTimeout(FALLBACK_TIMEOUT_MS) {
                runSongGeneration(FAST_MODEL_NAME, ThinkingLevel.MINIMAL)
            }
        }

        return NovaSongSpec.fromJson(rawJson) ?: NovaSongSpec.defaultSample().copy(
            title = prompt.take(30).ifBlank { "Nova Stellar Jam" },
            description = "Composed by NOVA AI based on '$prompt'.",
        )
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
