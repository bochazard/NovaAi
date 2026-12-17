package com.example.data.ai

import android.content.Context
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.Executors

private class NovaLocalArithmeticParser(private val source: String) {
    private var index = 0

    fun parse(): Double? = runCatching {
        require(source.isNotBlank() && source.length <= 256)
        val value = expression()
        spaces()
        require(index == source.length && value.isFinite())
        value
    }.getOrNull()

    private fun expression(): Double {
        var value = term()
        while (true) {
            spaces()
            value = when {
                consume('+') -> value + term()
                consume('-') -> value - term()
                else -> return value
            }
        }
    }

    private fun term(): Double {
        var value = unary()
        while (true) {
            spaces()
            value = when {
                consume('*') -> value * unary()
                consume('/') -> {
                    val divisor = unary()
                    require(divisor != 0.0)
                    value / divisor
                }
                consume('%') -> {
                    val divisor = unary()
                    require(divisor != 0.0)
                    value % divisor
                }
                else -> return value
            }
        }
    }

    private fun unary(): Double {
        spaces()
        return when {
            consume('+') -> unary()
            consume('-') -> -unary()
            else -> primary()
        }
    }

    private fun primary(): Double {
        spaces()
        if (consume('(')) {
            val value = expression()
            spaces()
            require(consume(')'))
            return value
        }
        val start = index
        var decimal = false
        while (index < source.length) {
            val ch = source[index]
            when {
                ch.isDigit() -> index++
                ch == '.' && !decimal -> { decimal = true; index++ }
                else -> break
            }
        }
        require(index > start)
        return source.substring(start, index).toDouble().also { require(it.isFinite()) }
    }

    private fun consume(char: Char): Boolean {
        if (index < source.length && source[index] == char) { index++; return true }
        return false
    }

    private fun spaces() {
        while (index < source.length && source[index].isWhitespace()) index++
    }
}

/**
 * Fully on-device NOVA text inference. The model is downloaded once from its
 * public model distribution, stored in app-private storage, then inference
 * runs locally without sending prompts to a remote AI service.
 */
class NovaLocalEngine(context: Context) : AutoCloseable {
    companion object {
        const val MODEL_FILE_NAME = "Qwen3-0.6B.litertlm"
        const val MODEL_BYTES = 613_722_264L
        const val MODEL_URL =
            "https://huggingface.co/litert-community/Qwen3-0.6B/resolve/e6687177e00897731e7716267eebd4eba0dde7c2/Qwen3-0.6B.litertlm"
        const val MODEL_SHA256 =
            "c5f39b4191926786c3e6668b62af4d6eb15248dfc7a5348252a9b406f33f2108"
    }

    private val appContext = context.applicationContext
    private val modelFile = File(appContext.filesDir, MODEL_FILE_NAME)
    private val cacheDirectory = File(appContext.cacheDir, "nova-litert-cache")
    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "nova-local-inference").apply { isDaemon = true }
    }
    private val dispatcher = executor.asCoroutineDispatcher()
    private val mutex = Mutex()

    private var engine: Engine? = null
    private var conversation: Conversation? = null
    private var activeProjectId: String? = null
    private var activeAssistantMode: String? = null

    suspend fun generate(
        prompt: String,
        projectId: String,
        assistantMode: String = "GENERAL",
        projectContext: String,
        recentHistory: List<Pair<String, String>>,
        hasAttachedImage: Boolean,
        onStatus: (String) -> Unit,
        onChunk: (String) -> Unit,
    ): String = mutex.withLock {
        require(prompt.isNotBlank()) { "Enter a message before sending." }
        evaluateArithmetic(prompt)?.let { answer ->
            onChunk(answer)
            return@withLock answer
        }
        require(!hasAttachedImage) {
            "The installed NOVA local model currently supports text only. Image understanding is not enabled in offline mode."
        }

        ensureModelInstalled(onStatus)

        onStatus("Loading NOVA's local model into memory…")
        withContext(dispatcher) {
            ensureEngine(projectId, assistantMode, projectContext, recentHistory)
            val output = StringBuilder()
            checkNotNull(conversation).sendMessageAsync(prompt).collect { chunk ->
                val text = chunk.toString()
                if (text.isNotEmpty()) {
                    output.append(text)
                    onChunk(output.toString())
                }
            }
            output.toString().trim().also {
                check(it.isNotBlank()) { "The local model returned an empty response. Try a shorter prompt." }
            }
        }
    }

    private fun evaluateArithmetic(raw: String): String? {
        var expression = raw.trim()
            .replace('×', '*')
            .replace('÷', '/')
            .replace('−', '-')
        expression = expression.removePrefix("what is ")
            .removePrefix("what's ")
            .removePrefix("calculate ")
            .trim()
            .removeSuffix("=?")
            .removeSuffix("?")
            .removeSuffix("=")
            .trim()
        if (expression.isBlank() || !expression.any { it.isDigit() }) return null
        val value = NovaLocalArithmeticParser(expression).parse() ?: return null
        return if (value == value.toLong().toDouble()) value.toLong().toString()
        else java.math.BigDecimal.valueOf(value).stripTrailingZeros().toPlainString()
    }

    private suspend fun ensureModelInstalled(onStatus: (String) -> Unit) {
        if (modelFile.exists() && modelFile.length() == MODEL_BYTES) return
        withContext(Dispatchers.IO) {
            modelFile.parentFile?.mkdirs()
            val partial = File(modelFile.parentFile, "${MODEL_FILE_NAME}.download")
            var connection: HttpURLConnection? = null
            try {
                onStatus("Downloading NOVA's on-device model (614 MB)…")
                connection = (URL(MODEL_URL).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 30_000
                    readTimeout = 60_000
                    instanceFollowRedirects = true
                    requestMethod = "GET"
                }
                connection.connect()
                check(connection.responseCode in 200..299) {
                    "Model download failed (HTTP ${connection.responseCode}). Connect to the internet and retry."
                }
                val announcedLength = connection.contentLengthLong
                connection.inputStream.use { input ->
                    partial.outputStream().buffered().use { output ->
                        val buffer = ByteArray(1024 * 1024)
                        var total = 0L
                        var lastPercent = -1
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            output.write(buffer, 0, count)
                            total += count
                            val percent = ((total * 100) / MODEL_BYTES).toInt().coerceIn(0, 100)
                            if (percent != lastPercent) {
                                lastPercent = percent
                                onStatus("Downloading NOVA local model… $percent%")
                            }
                        }
                        output.flush()
                        check(total == MODEL_BYTES && (announcedLength <= 0L || announcedLength == MODEL_BYTES)) {
                            "Model download was incomplete. Expected 614 MB; downloaded ${total / 1_000_000} MB. Retry the download."
                        }
                    }
                }
                onStatus("Verifying local model integrity…")
                val digest = MessageDigest.getInstance("SHA-256")
                partial.inputStream().buffered().use { input ->
                    val buffer = ByteArray(1024 * 1024)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        digest.update(buffer, 0, count)
                    }
                }
                val actualHash = digest.digest().joinToString("") { "%02x".format(it) }
                check(actualHash == MODEL_SHA256) {
                    "Model integrity check failed. The downloaded file was rejected; please retry."
                }
                check(partial.renameTo(modelFile)) { "Could not save the verified NOVA model to app storage." }
            } finally {
                connection?.disconnect()
                if (partial.exists()) partial.delete()
            }
        }
    }

    private fun ensureEngine(
        projectId: String,
        assistantMode: String,
        projectContext: String,
        recentHistory: List<Pair<String, String>>,
    ) {
        if (engine == null) {
            check(modelFile.exists() && modelFile.length() == MODEL_BYTES) {
                "NOVA's local model is not installed. Send a message while connected once to download it."
            }
            cacheDirectory.mkdirs()
            val candidate = Engine(
                EngineConfig(
                    modelPath = modelFile.absolutePath,
                    backend = Backend.CPU(),
                    cacheDir = cacheDirectory.absolutePath,
                )
            )
            try {
                candidate.initialize()
                engine = candidate
            } catch (error: Exception) {
                // Do not close an Engine whose initialize() failed.
                throw IllegalStateException(
                    "NOVA could not initialize its on-device model: ${error.message ?: "unknown runtime error"}",
                    error,
                )
            }
        }

        if (conversation == null || activeProjectId != projectId || activeAssistantMode != assistantMode) {
            conversation?.close()
            val historyContext = recentHistory.takeLast(8).joinToString("\n") { (role, text) ->
                "${role.uppercase()}: ${text.take(1200)}"
            }
            val profileInstructions = when (assistantMode.uppercase()) {
                "STUDIO_BUILDER" -> """
                    You are NOVA Studio Builder, an expert Roblox game-development assistant.
                    Focus on Luau, Roblox Studio, game architecture, gameplay systems, UI, performance,
                    replication, security, and mobile controls. For code requests, provide complete,
                    syntactically valid Luau and state the exact script type and Explorer location
                    (Script, LocalScript, or ModuleScript). Separate server and client responsibilities.
                    Validate all client requests on the server; never trust client-supplied currency,
                    ownership, damage, rewards, or purchase results. Use RemoteEvents/RemoteFunctions
                    deliberately, avoid yielding inside critical state mutations, and handle DataStore
                    failures with pcall and sensible retries. Preserve existing project systems:
                    inspect the supplied workspace context before proposing replacements. Do not invent
                    object names, APIs, plugin capabilities, or successful test results. For a build
                    request, give an ordered implementation plan, dependencies, code, and verification
                    steps. Distinguish code generation from actually applying changes in Studio.
                """.trimIndent()
                "DEEP_REASONING" -> """
                    Be a careful technical problem solver. State assumptions, break complex problems
                    into verifiable steps, check edge cases, and give the conclusion with a concise
                    explanation. Do not fabricate calculations, benchmarks, sources, or execution.
                """.trimIndent()
                "MCP_ORCHESTRATOR" -> """
                    Help plan safe operations across connected NOVA tools. Identify the intended target,
                    required inputs, dependencies, risk, and verification. Never claim a tool was run
                    unless an external tool result confirms it. Require explicit confirmation for
                    destructive or externally modifying operations.
                """.trimIndent()
                else -> """
                    You are NOVA, a helpful general-purpose AI assistant. Answer the user's actual
                    question directly. Do not assume every question is about Roblox or programming.
                    Help with everyday questions, writing, mathematics, coding, and technical design.
                    Be accurate, explain uncertainty, and never claim to have performed actions you
                    did not perform. You are running locally and cannot browse the internet or execute
                    external tools unless the app explicitly provides a connected tool for that action.
                """.trimIndent()
            }
            val instructions = buildString {
                append("You are NOVA.\n")
                append(profileInstructions)
                if (projectContext.isNotBlank()) append("\n\nRelevant workspace context:\n").append(projectContext.take(3000))
                if (historyContext.isNotBlank()) append("\n\nRecent conversation context:\n").append(historyContext)
            }
            conversation = checkNotNull(engine).createConversation(
                ConversationConfig(systemInstruction = Contents.of(instructions))
            )
            activeProjectId = projectId
            activeAssistantMode = assistantMode
        }
    }

    override fun close() {
        executor.execute {
            runCatching { conversation?.close() }
            conversation = null
            runCatching { engine?.close() }
            engine = null
            dispatcher.close()
        }
        executor.shutdown()
    }
}
