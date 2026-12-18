package com.example.data.mcp

import kotlinx.serialization.json.JsonObject
import java.net.URI
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Runtime registry for MCP sessions and per-tool user permissions. */
object NovaMcpRegistry {
    enum class Permission { ALWAYS_ALLOW, NEEDS_APPROVAL, BLOCKED }

    data class Server(
        val endpoint: String,
        val name: String,
        val version: String,
        val protocolVersion: String,
        val sessionId: String?,
        val toolCount: Int,
        val connected: Boolean = true,
    )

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
    private val servers = ConcurrentHashMap<String, Server>()
    private val clients = ConcurrentHashMap<String, NovaMcpClient>()
    private val _revision = MutableStateFlow(0L)
    val revision: StateFlow<Long> = _revision.asStateFlow()
    private fun changed() { _revision.value = _revision.value + 1L }

    fun register(label: String, client: NovaMcpClient, connection: NovaMcpClient.Connection) {
        val previousNames = tools.values.filter { it.serverLabel == label }.map { it.exposedName }
        previousNames.forEach { tools.remove(it) }
        val uri = runCatching { URI(label) }.getOrNull()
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
        clients[label] = client
        val info = connection.serverInfo
        servers[label] = Server(
            endpoint = label,
            name = info?.get("name")?.toString()?.trim('"')?.takeIf { it.isNotBlank() } ?: uri?.host ?: "MCP server",
            version = info?.get("version")?.toString()?.trim('"').orEmpty(),
            protocolVersion = connection.protocolVersion,
            sessionId = connection.sessionId,
            toolCount = connection.tools.size,
        )
        changed()
    }

    fun disconnect(endpoint: String) {
        tools.values.filter { it.serverLabel == endpoint }.map { it.exposedName }.forEach {
            tools.remove(it); permissions.remove(it)
        }
        servers.remove(endpoint)
        clients.remove(endpoint)
        changed()
    }

    fun setPermission(exposedName: String, permission: Permission) {
        if (tools.containsKey(exposedName)) { permissions[exposedName] = permission; changed() }
    }

    fun setServerPermission(endpoint: String, permission: Permission) {
        tools.values.filter { it.serverLabel == endpoint }.forEach { permissions[it.exposedName] = permission }; changed()
    }

    fun permission(exposedName: String): Permission =
        permissions[exposedName] ?: Permission.NEEDS_APPROVAL

    fun clientFor(endpoint: String): NovaMcpClient? = clients[endpoint]
    fun allTools(): List<RegisteredTool> = tools.values.sortedBy { it.exposedName }
    fun allServers(): List<Server> = servers.values.sortedBy { it.name }

    /** All session facts are included in chat context, even when no tools are allowed. */
    fun assistantContext(): String {
        val activeServers = allServers()
        if (activeServers.isEmpty()) return "MCP STATUS: No MCP servers are currently connected in this app session."
        return buildString {
            appendLine("LIVE MCP CONNECTION STATUS:")
            activeServers.forEach { server ->
                appendLine("- CONNECTED: ${server.name} (${server.endpoint}); protocol ${server.protocolVersion}; session ID ${server.sessionId ?: "not supplied"}; ${server.toolCount} discovered tools.")
                val serverTools = allTools().filter { it.serverLabel == server.endpoint }
                serverTools.forEach { tool ->
                    appendLine("  • ${tool.remoteName}: permission=${permission(tool.exposedName)}, readOnly=${tool.readOnly}.")
                }
            }
            appendLine("IMPORTANT: These are live connections owned by NOVA. Never claim MCP is disconnected when this status says CONNECTED. Only invoke tools exposed to you; if permission is NEEDS_APPROVAL or BLOCKED, explain that the user must change its permission in Connectors.")
        }
    }

    /** Tools visible to Gemini; blocked tools are omitted. Execution still checks permission. */
    fun availableTools(): List<RegisteredTool> = allTools().filter {
        permissions[it.exposedName] != Permission.BLOCKED
    }

    /** Only explicitly Always-allowed tools may execute without asking. */
    fun snapshot(): List<RegisteredTool> = allTools().filter {
        permissions[it.exposedName] == Permission.ALWAYS_ALLOW
    }
}
