package com.example.data.mcp

import kotlinx.serialization.json.JsonObject
import java.util.concurrent.ConcurrentHashMap

/** In-memory registry for currently connected MCP servers. Credentials are never persisted here. */
object NovaMcpRegistry {
    data class RegisteredTool(
        val exposedName: String,
        val serverLabel: String,
        val client: NovaMcpClient,
        val remoteName: String,
        val description: String,
        val inputSchema: JsonObject,
    )

    private val tools = ConcurrentHashMap<String, RegisteredTool>()

    fun register(label: String, client: NovaMcpClient, connection: NovaMcpClient.Connection) {
        tools.entries.removeAll { it.value.serverLabel == label }
        val uri = runCatching { java.net.URI(label) }.getOrNull()
        val identity = (uri?.host.orEmpty() + "_" + uri?.path.orEmpty()).ifBlank { label }
        val safeLabel = identity.replace(Regex("[^A-Za-z0-9_]"), "_")
            .take(32).ifBlank { "server" }
        connection.tools.filter { it.readOnly }.forEach { tool ->
            val safeTool = tool.name.replace(Regex("[^A-Za-z0-9_]"), "_").take(48)
            val exposed = "mcp_${safeLabel}_${safeTool}"
            tools[exposed] = RegisteredTool(
                exposedName = exposed,
                serverLabel = label,
                client = client,
                remoteName = tool.name,
                description = tool.description.ifBlank { "Read-only MCP tool ${tool.name} from ${label}." },
                inputSchema = tool.inputSchema,
            )
        }
    }

    fun snapshot(): List<RegisteredTool> = tools.values.sortedBy { it.exposedName }
}
