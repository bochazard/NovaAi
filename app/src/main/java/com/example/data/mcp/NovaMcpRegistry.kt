package com.example.data.mcp

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import java.net.URI
import java.util.concurrent.ConcurrentHashMap

/** Runtime registry for built-in and external MCP connectors and per-tool permissions. */
object NovaMcpRegistry {
    const val BUILTIN_ENDPOINT = "nova://mcp/nova-ai"
    private const val PREFS_NAME = "nova_mcp_connectors"
    private const val KEY_DISCOVERY = "connector_discovery"
    private const val KEY_ENDPOINTS = "endpoints"

    enum class Permission { ALWAYS_ALLOW, NEEDS_APPROVAL, BLOCKED }

    data class BuiltInToolDefinition(
        val name: String,
        val displayTitle: String,
        val category: String,
        val description: String,
        val inputSchema: JsonObject = buildJsonObject {},
        val readOnly: Boolean = false,
        val defaultPermission: Permission = Permission.ALWAYS_ALLOW,
    )

    data class Server(
        val endpoint: String,
        val name: String,
        val version: String,
        val protocolVersion: String,
        val sessionId: String?,
        val toolCount: Int,
        val connected: Boolean = true,
        val isBuiltIn: Boolean = false,
        val verified: Boolean = false,
    )

    data class RegisteredTool(
        val exposedName: String,
        val serverLabel: String,
        val client: NovaMcpClient? = null,
        val localExecutor: (suspend (JsonObject) -> JsonElement)? = null,
        val remoteName: String,
        val displayTitle: String = remoteName,
        val category: String = "",
        val description: String,
        val inputSchema: JsonObject,
        val readOnly: Boolean,
    )

    private val tools = ConcurrentHashMap<String, RegisteredTool>()
    private val permissions = ConcurrentHashMap<String, Permission>()
    private val servers = ConcurrentHashMap<String, Server>()
    private val clients = ConcurrentHashMap<String, NovaMcpClient>()
    @Volatile private var prefs: SharedPreferences? = null

    private val _revision = MutableStateFlow(0L)
    val revision: StateFlow<Long> = _revision.asStateFlow()

    private val _connectorDiscoveryEnabled = MutableStateFlow(true)
    val connectorDiscoveryEnabled: StateFlow<Boolean> = _connectorDiscoveryEnabled.asStateFlow()

    private fun changed() {
        _revision.value = _revision.value + 1L
    }

    fun initialize(context: Context) {
        val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs = sp
        _connectorDiscoveryEnabled.value = sp.getBoolean(KEY_DISCOVERY, true)
        tools.keys.forEach { exposed ->
            val saved = sp.getString("permission:$exposed", null)
            val restored = saved?.let { runCatching { Permission.valueOf(it) }.getOrNull() }
            if (restored != null) {
                permissions[exposed] = restored
            }
        }
        changed()
    }

    fun setConnectorDiscoveryEnabled(enabled: Boolean, context: Context? = null) {
        val sp = prefs ?: context?.applicationContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)?.also {
            prefs = it
        }
        sp?.edit()?.putBoolean(KEY_DISCOVERY, enabled)?.apply()
        _connectorDiscoveryEnabled.value = enabled
        changed()
    }

    fun savedEndpoints(context: Context): Set<String> {
        val sp = prefs ?: context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).also {
            prefs = it
        }
        return sp.getStringSet(KEY_ENDPOINTS, emptySet()).orEmpty().toSet()
    }

    fun persistEndpoint(endpoint: String, enabled: Boolean, context: Context? = null) {
        if (endpoint == BUILTIN_ENDPOINT) return
        val sp = prefs ?: context?.applicationContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)?.also {
            prefs = it
        } ?: return
        val current = sp.getStringSet(KEY_ENDPOINTS, emptySet()).orEmpty().toMutableSet()
        if (enabled) current.add(endpoint) else current.remove(endpoint)
        sp.edit().putStringSet(KEY_ENDPOINTS, current).apply()
    }

    fun registerBuiltIn(
        endpoint: String = BUILTIN_ENDPOINT,
        name: String = "NOVA AI MCP",
        version: String = "2.1.0",
        definitions: List<BuiltInToolDefinition>,
        executor: suspend (toolName: String, args: JsonObject) -> JsonElement,
    ) {
        val previousNames = tools.values.filter { it.serverLabel == endpoint }.map { it.exposedName }
        previousNames.forEach { tools.remove(it) }
        definitions.forEach { def ->
            val exposed = def.name
            tools[exposed] = RegisteredTool(
                exposedName = exposed,
                serverLabel = endpoint,
                client = null,
                localExecutor = { args -> executor(def.name, args) },
                remoteName = def.name,
                displayTitle = def.displayTitle,
                category = def.category,
                description = def.description,
                inputSchema = def.inputSchema,
                readOnly = def.readOnly,
            )
            val saved = prefs?.getString("permission:$exposed", null)
                ?.let { runCatching { Permission.valueOf(it) }.getOrNull() }
            if (saved != null) {
                permissions[exposed] = saved
            } else {
                permissions.putIfAbsent(exposed, def.defaultPermission)
            }
        }
        servers[endpoint] = Server(
            endpoint = endpoint,
            name = name,
            version = version,
            protocolVersion = "2025-11-25",
            sessionId = "builtin-local",
            toolCount = definitions.size,
            connected = true,
            isBuiltIn = true,
            verified = true,
        )
        changed()
    }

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
                localExecutor = null,
                remoteName = tool.name,
                displayTitle = humanizeToolName(tool.name),
                category = uri?.host ?: "External MCP",
                description = tool.description.ifBlank { "MCP tool ${tool.name} from $label." },
                inputSchema = tool.inputSchema,
                readOnly = tool.readOnly,
            )
            val saved = prefs?.getString("permission:$exposed", null)
                ?.let { runCatching { Permission.valueOf(it) }.getOrNull() }
            if (saved != null) {
                permissions[exposed] = saved
            } else {
                permissions.putIfAbsent(exposed, Permission.NEEDS_APPROVAL)
            }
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
            connected = true,
            isBuiltIn = false,
            verified = false,
        )
        changed()
    }

    fun disconnect(endpoint: String) {
        if (servers[endpoint]?.isBuiltIn == true) return
        tools.values.filter { it.serverLabel == endpoint }.map { it.exposedName }.forEach {
            tools.remove(it)
            permissions.remove(it)
        }
        servers.remove(endpoint)
        clients.remove(endpoint)
        persistEndpoint(endpoint, false)
        changed()
    }

    fun setPermission(exposedName: String, permission: Permission, context: Context? = null) {
        if (!tools.containsKey(exposedName)) return
        permissions[exposedName] = permission
        val sp = prefs ?: context?.applicationContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)?.also {
            prefs = it
        }
        sp?.edit()?.putString("permission:$exposedName", permission.name)?.apply()
        changed()
    }

    fun setServerPermission(endpoint: String, permission: Permission, context: Context? = null) {
        val sp = prefs ?: context?.applicationContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)?.also {
            prefs = it
        }
        val editor = sp?.edit()
        tools.values.filter { it.serverLabel == endpoint }.forEach { tool ->
            permissions[tool.exposedName] = permission
            editor?.putString("permission:${tool.exposedName}", permission.name)
        }
        editor?.apply()
        changed()
    }

    fun aggregateServerPermissionLabel(endpoint: String): String {
        val perms = tools.values
            .filter { it.serverLabel == endpoint }
            .map { permission(it.exposedName) }
            .distinct()
        return when {
            perms.isEmpty() -> "None"
            perms.size == 1 -> when (perms.first()) {
                Permission.ALWAYS_ALLOW -> "Always"
                Permission.NEEDS_APPROVAL -> "Ask"
                Permission.BLOCKED -> "Block"
            }
            else -> "Custom"
        }
    }

    fun permission(exposedName: String): Permission =
        permissions[exposedName] ?: Permission.NEEDS_APPROVAL

    fun clientFor(endpoint: String): NovaMcpClient? = clients[endpoint]
    fun serverFor(endpoint: String): Server? = servers[endpoint]
    fun allTools(): List<RegisteredTool> = tools.values.sortedWith(
        compareBy<RegisteredTool> { servers[it.serverLabel]?.isBuiltIn != true }
            .thenBy { it.displayTitle.lowercase() }
    )

    fun allServers(): List<Server> = servers.values.sortedWith(
        compareByDescending<Server> { it.isBuiltIn }.thenBy { it.name.lowercase() }
    )

    /** All session facts are included in chat context, even when no tools are allowed. */
    fun assistantContext(): String {
        val activeServers = allServers()
        if (activeServers.isEmpty()) {
            return "MCP STATUS: No MCP servers are currently connected in this app session."
        }
        return buildString {
            appendLine("LIVE MCP CONNECTORS & UNIFIED TOOL INVENTORY:")
            activeServers.forEach { server ->
                val kind = if (server.isBuiltIn) "BUILT-IN VERIFIED" else "EXTERNAL CUSTOM"
                appendLine("- CONNECTED [$kind]: ${server.name} (${server.endpoint}); protocol ${server.protocolVersion}; ${server.toolCount} tools.")
                val serverTools = allTools().filter { it.serverLabel == server.endpoint }
                serverTools.forEach { tool ->
                    appendLine("  • ${tool.remoteName} (${tool.displayTitle}): permission=${permission(tool.exposedName)}, readOnly=${tool.readOnly}.")
                }
            }
            appendLine("IMPORTANT: All NOVA Studio and MCP tools are managed inside Connectors. Never claim MCP is disconnected when this status says CONNECTED. Only invoke tools exposed to you; if permission is NEEDS_APPROVAL or BLOCKED, explain that the user can allow it in Connectors.")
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

    private fun humanizeToolName(rawName: String): String {
        return rawName
            .replace('_', ' ')
            .replace('-', ' ')
            .trim()
            .replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
    }
}
