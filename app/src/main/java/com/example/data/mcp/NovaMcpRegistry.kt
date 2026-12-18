package com.example.data.mcp

import kotlinx.serialization.json.JsonObject
import java.util.concurrent.ConcurrentHashMap

/** Runtime connector registry. Only tools explicitly set to ALWAYS_ALLOW reach the AI. */
object NovaMcpRegistry {
    enum class Permission { ALWAYS_ALLOW, NEEDS_APPROVAL, BLOCKED }

    data class RegisteredTool(
        val exposedName: String,
        val serverLabel: String,
        val client: NovaMcpClient,
        val remoteName: String,
        val description: String,
        val inputSchema: JsonObject,
        val readOnly: Boolean,
    )

    private val tools = ConcurrentHashMap<String, RegisteredTool>()
    private val permissions = ConcurrentHashMap<String, Permission>()

    fun register(label: String, client: NovaMcpClient, connection: NovaMcpClient.Connection) {
        tools.entries.removeAll { it.value.serverLabel == label }
        val uri = runCatching { java.net.URI(label) }.getOrNull()
        val identity = (uri?.host.orEmpty() + "_" + uri?.path.orEmpty()).ifBlank { label }
        val safeLabel = identity.replace(Regex("[^A-Za-z0-9_]"), "_").take(32).ifBlank { "server" }
        connection.tools.forEach { tool ->
            val safeTool = tool.name.replace(Regex("[^A-Za-z0-9_]"), "_").take(48)
            val exposed = "mcp_${safeLabel}_${safeTool}"
            tools[exposed] = RegisteredTool(
                exposedName = exposed,
                serverLabel = label,
                client = client,
                remoteName = tool.name,
                description = tool.description.ifBlank { "MCP tool ${tool.name} from ${label}." },
                inputSchema = tool.inputSchema,
                readOnly = tool.readOnly,
            )
            permissions.putIfAbsent(exposed, Permission.NEEDS_APPROVAL)
        }
    }

    fun setPermission(exposedName: String, permission: Permission) {
        if (tools.containsKey(exposedName)) permissions[exposedName] = permission
    }

    fun permission(exposedName: String): Permission =
        permissions[exposedName] ?: Permission.NEEDS_APPROVAL

    fun allTools(): List<RegisteredTool> = tools.values.sortedBy { it.exposedName }

    /** AI can only execute tools the user explicitly marked Always allow. */
    fun snapshot(): List<RegisteredTool> = allTools().filter {
        permissions[it.exposedName] == Permission.ALWAYS_ALLOW && it.readOnly
    }
}
