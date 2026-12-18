package com.example.ui.screens

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import android.content.Intent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.mcp.NovaMcpClient
import com.example.data.mcp.NovaMcpRegistry
import kotlinx.coroutines.launch
import com.example.data.model.DEFAULT_NOVA_BACKEND_URL
import com.example.data.model.NovaProject
import com.example.data.remote.RobloxAccountLink
import com.example.ui.BackendState
import com.example.ui.UiState
import com.example.ui.components.NovaRichMarkdownContent
import com.example.ui.components.NovaStatusBadge
import com.example.ui.theme.NovaAbyss
import com.example.ui.theme.NovaAmber
import com.example.ui.theme.NovaCyanAccent
import com.example.ui.theme.NovaEmerald
import com.example.ui.theme.NovaObsidian
import com.example.ui.theme.NovaOutline
import com.example.ui.theme.NovaSurface
import com.example.ui.theme.NovaSurfaceElevated
import com.example.ui.theme.NovaVioletBright

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun McpHubScreen(
    activeProject: NovaProject?,
    backendState: BackendState,
    robloxLink: RobloxAccountLink = RobloxAccountLink(),
    studioAnalysisState: UiState<String>?,
    onConnectPlugin: (endpointUrl: String) -> Unit,
    onAnalyzeOperations: () -> Unit,
) {
    val savedUrl = activeProject?.backendUrl?.ifBlank { DEFAULT_NOVA_BACKEND_URL } ?: DEFAULT_NOVA_BACKEND_URL
    var endpointInput by remember(activeProject?.id, savedUrl) {
        mutableStateOf(savedUrl)
    }
    val context = LocalContext.current
    val savedConnectors = remember(context) { context.getSharedPreferences("nova_mcp_connectors", 0) }
    fun persistConnector(endpoint: String, enabled: Boolean) {
        val endpoints = savedConnectors.getStringSet("endpoints", emptySet()).orEmpty().toMutableSet()
        if (enabled) endpoints.add(endpoint) else endpoints.remove(endpoint)
        savedConnectors.edit().putStringSet("endpoints", endpoints).apply()
    }
    fun restoreConnectorPermissions(endpoint: String) {
        NovaMcpRegistry.allTools().filter { it.serverLabel == endpoint }.forEach { tool ->
            val saved = savedConnectors.getString("permission:${tool.exposedName}", null)
            val permission = saved?.let { runCatching { NovaMcpRegistry.Permission.valueOf(it) }.getOrNull() }
            if (permission != null) NovaMcpRegistry.setPermission(tool.exposedName, permission)
        }
    }
    fun saveToolPermission(exposedName: String, permission: NovaMcpRegistry.Permission) {
        NovaMcpRegistry.setPermission(exposedName, permission)
        savedConnectors.edit().putString("permission:${exposedName}", permission.name).apply()
    }
    fun saveServerPermission(endpoint: String, permission: NovaMcpRegistry.Permission) {
        NovaMcpRegistry.setServerPermission(endpoint, permission)
        NovaMcpRegistry.allTools().filter { it.serverLabel == endpoint }.forEach {
            savedConnectors.edit().putString("permission:${it.exposedName}", permission.name).apply()
        }
    }
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var universalEndpoint by remember { mutableStateOf("https://web.rustudio.org/__mcp/02da3b8deb1ae6da") }
    var showAddConnector by remember { mutableStateOf(false) }
    var mcpConnection by remember { mutableStateOf<NovaMcpClient.Connection?>(null) }
    var mcpConnecting by remember { mutableStateOf(false) }
    var mcpError by remember { mutableStateOf<String?>(null) }
    var permissionRevision by remember { mutableStateOf(0) }
    val registryRevision by NovaMcpRegistry.revision.collectAsStateWithLifecycle()
    val mcpServers = remember(registryRevision, permissionRevision) { NovaMcpRegistry.allServers() }
    LaunchedEffect(Unit) {
        savedConnectors.getStringSet("endpoints", emptySet()).orEmpty().toList().forEach { endpoint ->
            runCatching {
                val client = NovaMcpClient(endpoint)
                val connection = client.connect()
                NovaMcpRegistry.register(endpoint, client, connection)
                restoreConnectorPermissions(endpoint)
            }.onFailure { mcpError = "A saved MCP connector needs reconnecting. Open it and sign in again if requested." }
        }
    }
    val isConnectingOrAnalyzing = backendState.isRefreshing || studioAnalysisState is UiState.Loading
    val manifestReachable = backendState.manifest?.reachable == true

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(NovaObsidian, NovaAbyss))),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Claude-style connector manager: saved in the live app registry, separate from NOVA CONNECT.
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Connectors", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        Text("Manage MCP servers and tool access", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    OutlinedButton(onClick = { showAddConnector = !showAddConnector }) {
                        Icon(Icons.Rounded.Link, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (showAddConnector) "Close" else "Add")
                    }
                }
                Card(
                    colors = CardDefaults.cardColors(containerColor = NovaSurface),
                    shape = RoundedCornerShape(22.dp),
                    border = BorderStroke(1.dp, NovaOutline),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = NovaCyanAccent)
                            Column(Modifier.weight(1f)) {
                                Text("Connector discovery", fontWeight = FontWeight.SemiBold)
                                Text("NOVA discovers tools exposed by connected MCP servers.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            NovaStatusBadge(label = if (mcpServers.isNotEmpty()) "Active" else "Ready", dotColor = if (mcpServers.isNotEmpty()) NovaEmerald else NovaAmber)
                        }
                    }
                }

                if (showAddConnector) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = NovaSurface),
                        shape = RoundedCornerShape(22.dp),
                        border = BorderStroke(1.dp, NovaVioletBright.copy(alpha = 0.35f)),
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Add custom connector", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("Enter the MCP server URL. OAuth sign-in opens automatically when the server requires it.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            OutlinedTextField(
                                value = universalEndpoint,
                                onValueChange = { universalEndpoint = it },
                                label = { Text("Server URL") },
                                placeholder = { Text("https://server.example/mcp") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("universal_mcp_endpoint"),
                            )
                            Button(
                                onClick = {
                                    scope.launch {
                                        mcpConnecting = true
                                        mcpError = null
                                        try {
                                            val endpoint = universalEndpoint.trim()
                                            val client = NovaMcpClient(endpoint)
                                            try {
                                                val connection = client.connect()
                                                NovaMcpRegistry.register(endpoint, client, connection)
                                                restoreConnectorPermissions(endpoint)
                                                persistConnector(endpoint, true)
                                                permissionRevision++
                                                mcpConnection = connection
                                                showAddConnector = false
                                            } catch (first: Throwable) {
                                                val message = first.message.orEmpty()
                                                if (message.contains("authentication", true) || message.contains("HTTP 401") || message.contains("HTTP 403")) {
                                                    persistConnector(endpoint, true)
                                                    val authUrl = client.beginOAuth()
                                                    context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(authUrl)))
                                                    mcpError = "Sign in to the connector in your browser. NOVA will connect when the authorization callback returns."
                                                } else throw first
                                            }
                                        } catch (error: Throwable) {
                                            mcpError = error.message ?: "Could not connect to MCP server."
                                        } finally { mcpConnecting = false }
                                    }
                                },
                                enabled = universalEndpoint.startsWith("https://") && !mcpConnecting,
                                modifier = Modifier.fillMaxWidth().height(48.dp),
                                shape = RoundedCornerShape(14.dp),
                            ) {
                                if (mcpConnecting) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                                else Text("Continue")
                            }
                            mcpError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                        }
                    }
                }

                if (mcpServers.isEmpty()) {
                    Card(colors = CardDefaults.cardColors(containerColor = NovaSurface), shape = RoundedCornerShape(20.dp)) {
                        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("No MCP connectors connected", fontWeight = FontWeight.SemiBold)
                            Text("Add Rustudio or another MCP-compatible server to discover its tools.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }

                mcpServers.forEach { server ->
                    val serverTools = NovaMcpRegistry.allTools().filter { it.serverLabel == server.endpoint }
                    Card(
                        colors = CardDefaults.cardColors(containerColor = NovaSurface),
                        shape = RoundedCornerShape(22.dp),
                        border = BorderStroke(1.dp, NovaEmerald.copy(alpha = 0.35f)),
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Surface(shape = RoundedCornerShape(12.dp), color = NovaSurfaceElevated) {
                                    Icon(Icons.Rounded.Hub, contentDescription = null, modifier = Modifier.padding(10.dp), tint = NovaCyanAccent)
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(server.name, fontWeight = FontWeight.SemiBold)
                                    Text("Custom connector", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                NovaStatusBadge(label = "Connected", dotColor = NovaEmerald)
                            }
                            Text("Connector URL", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(server.endpoint, style = MaterialTheme.typography.bodySmall)
                            Text("${server.toolCount} tools • MCP ${server.protocolVersion}", style = MaterialTheme.typography.bodySmall, color = NovaEmerald)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = {
                                    scope.launch {
                                        mcpConnecting = true
                                        mcpError = null
                                        try {
                                            val client = NovaMcpRegistry.clientFor(server.endpoint) ?: NovaMcpClient(server.endpoint)
                                            val connection = client.connect()
                                            NovaMcpRegistry.register(server.endpoint, client, connection)
                                            restoreConnectorPermissions(server.endpoint)
                                            mcpConnection = connection
                                            permissionRevision++
                                        } catch (error: Throwable) {
                                            val message = error.message.orEmpty()
                                            if (message.contains("authentication", true) || message.contains("HTTP 401") || message.contains("HTTP 403")) {
                                                runCatching {
                                                    val authUrl = (NovaMcpRegistry.clientFor(server.endpoint) ?: NovaMcpClient(server.endpoint)).beginOAuth()
                                                    context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(authUrl)))
                                                    mcpError = "Connector authorization expired. Sign in again to reconnect."
                                                }.onFailure { mcpError = it.message ?: "Could not restart connector authorization." }
                                            } else mcpError = message.ifBlank { "Reconnect failed." }
                                        } finally { mcpConnecting = false }
                                    }
                                }, enabled = !mcpConnecting) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null)
                                    Spacer(Modifier.width(5.dp))
                                    Text("Reconnect")
                                }
                                OutlinedButton(onClick = {
                                    NovaMcpRegistry.disconnect(server.endpoint)
                                    persistConnector(server.endpoint, false)
                                    permissionRevision++
                                }) { Text("Disconnect") }
                            }
                            Text("Set all tools", fontWeight = FontWeight.SemiBold)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedButton(onClick = { saveServerPermission(server.endpoint, NovaMcpRegistry.Permission.ALWAYS_ALLOW); permissionRevision++ }) { Text("Always allow") }
                                OutlinedButton(onClick = { saveServerPermission(server.endpoint, NovaMcpRegistry.Permission.NEEDS_APPROVAL); permissionRevision++ }) { Text("Ask") }
                                OutlinedButton(onClick = { saveServerPermission(server.endpoint, NovaMcpRegistry.Permission.BLOCKED); permissionRevision++ }) { Text("Block all") }
                            }
                            serverTools.forEach { tool ->
                                val permission = NovaMcpRegistry.permission(tool.exposedName)
                                Surface(color = NovaSurfaceElevated, shape = RoundedCornerShape(14.dp)) {
                                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(tool.remoteName, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                                        if (tool.description.isNotBlank()) Text(tool.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(permission.name.replace('_', ' '), style = MaterialTheme.typography.labelSmall, color = when (permission) {
                                            NovaMcpRegistry.Permission.ALWAYS_ALLOW -> NovaEmerald
                                            NovaMcpRegistry.Permission.NEEDS_APPROVAL -> NovaAmber
                                            NovaMcpRegistry.Permission.BLOCKED -> MaterialTheme.colorScheme.error
                                        })
                                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                            OutlinedButton(onClick = { saveToolPermission(tool.exposedName, NovaMcpRegistry.Permission.ALWAYS_ALLOW); permissionRevision++ }) { Text("Always") }
                                            OutlinedButton(onClick = { saveToolPermission(tool.exposedName, NovaMcpRegistry.Permission.NEEDS_APPROVAL); permissionRevision++ }) { Text("Ask") }
                                            OutlinedButton(onClick = { saveToolPermission(tool.exposedName, NovaMcpRegistry.Permission.BLOCKED); permissionRevision++ }) { Text("Block") }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                mcpError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        }

        // Connect Plugin Header + MCP Endpoint Binding
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = NovaSurface),
                border = BorderStroke(
                    1.dp,
                    if (manifestReachable) NovaEmerald.copy(alpha = 0.5f) else NovaOutline,
                ),
                shape = MaterialTheme.shapes.large,
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = if (manifestReachable) NovaEmerald.copy(alpha = 0.18f) else NovaSurfaceElevated,
                                border = BorderStroke(
                                    1.dp,
                                    if (manifestReachable) NovaEmerald else NovaVioletBright.copy(alpha = 0.4f),
                                ),
                                modifier = Modifier.size(40.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Hub,
                                        contentDescription = "Connect MCP Plugin",
                                        tint = if (manifestReachable) NovaEmerald else NovaVioletBright,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                            Column {
                                Text(
                                    text = "Connect Plugin",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = if (manifestReachable) "Plugin Linked • AI Operations Ready" else "Place an MCP Endpoint to Connect",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (manifestReachable) NovaEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        NovaStatusBadge(
                            label = if (manifestReachable) "Connected" else "Standby",
                            dotColor = if (manifestReachable) NovaEmerald else NovaAmber,
                        )
                    }

                    Text(
                        text = "MCP is the primary connection for exposed tools and services (including GitHub when your MCP server provides GitHub tools). If the MCP endpoint is unavailable, use the NOVA CONNECT Roblox Studio plugin as the alternate Studio connection, then reconnect and retry. NOVA verifies the bridge before showing operations.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    OutlinedTextField(
                        value = endpointInput,
                        onValueChange = { endpointInput = it },
                        label = { Text("MCP Endpoint URL") },
                        placeholder = { Text(DEFAULT_NOVA_BACKEND_URL) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("mcp_endpoint_input"),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = NovaVioletBright,
                            unfocusedBorderColor = NovaOutline,
                            focusedContainerColor = NovaObsidian,
                            unfocusedContainerColor = NovaObsidian,
                        ),
                    )

                    Button(
                        onClick = { onConnectPlugin(endpointInput.trim()) },
                        enabled = endpointInput.isNotBlank() && !isConnectingOrAnalyzing,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("connect_mcp_plugin_button"),
                        shape = RoundedCornerShape(99.dp),
                    ) {
                        if (isConnectingOrAnalyzing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp,
                            )
                            Spacer(Modifier.width(10.dp))
                            Text("Connecting & Analyzing Operations...", fontWeight = FontWeight.SemiBold)
                        } else {
                            Icon(Icons.Rounded.Link, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Connect Plugin & Analyze Operations", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Live Connected Plugin & Queue Snapshot
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = NovaSurface),
                border = BorderStroke(1.dp, NovaOutline),
                shape = MaterialTheme.shapes.large,
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Connected Operations Telemetry",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        IconButton(
                            onClick = onAnalyzeOperations,
                            enabled = !isConnectingOrAnalyzing,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("reanalyze_mcp_operations_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Re-analyze connected operations",
                            )
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val manifest = backendState.manifest
                        NovaStatusBadge(
                            label = if (manifest?.reachable == true) {
                                "${manifest.engine} v${manifest.version}"
                            } else {
                                "Endpoint Unverified"
                            },
                            dotColor = if (manifest?.reachable == true) NovaEmerald else NovaAmber,
                        )
                        val studioStatus = backendState.status
                        NovaStatusBadge(
                            label = if (studioStatus?.connected == true) {
                                "Studio: ${studioStatus.placeName}"
                            } else {
                                "Studio Polling Idle"
                            },
                            dotColor = if (studioStatus?.connected == true) NovaCyanAccent else NovaAmber,
                        )
                        NovaStatusBadge(
                            label = "Queue: ${backendState.pullResult?.operationsCount ?: 0}",
                            dotColor = NovaVioletBright,
                        )
                        if (robloxLink.isConnected) {
                            NovaStatusBadge(
                                label = "Roblox: @${robloxLink.username}",
                                dotColor = NovaEmerald,
                            )
                        }
                    }

                    val pendingOps = backendState.pullResult?.operationsSummary.orEmpty()
                    if (pendingOps.isNotEmpty()) {
                        Surface(
                            color = NovaObsidian,
                            shape = MaterialTheme.shapes.medium,
                            border = BorderStroke(1.dp, NovaOutline),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = "Pending Studio Operations (${pendingOps.size})",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = NovaCyanAccent,
                                )
                                pendingOps.forEachIndexed { idx, summary ->
                                    Text(
                                        text = "${idx + 1}. $summary",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }
                    }

                    if (backendState.error != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = MaterialTheme.shapes.small,
                        ) {
                            Text(
                                text = backendState.error,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                    }
                }
            }
        }

        // AI Operations Analysis Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = NovaSurfaceElevated),
                border = BorderStroke(1.dp, NovaVioletBright.copy(alpha = 0.35f)),
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.testTag("mcp_ai_analysis_card"),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = NovaVioletBright,
                            )
                            Text(
                                text = "NOVA AI Operations Analysis",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        if (studioAnalysisState is UiState.Success) {
                            IconButton(
                                onClick = { clipboard.setText(AnnotatedString(studioAnalysisState.data)) },
                                modifier = Modifier.minimumInteractiveComponentSize(),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = "Copy AI analysis report",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }

                    when (studioAnalysisState) {
                        is UiState.Loading -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.padding(vertical = 8.dp),
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = NovaVioletBright,
                                    strokeWidth = 2.dp,
                                )
                                Text(
                                    text = "Inspecting endpoint, Studio bridge health, queued operations, and routing invariants...",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        is UiState.Success -> {
                            NovaRichMarkdownContent(content = studioAnalysisState.data)
                        }
                        is UiState.Error -> {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = MaterialTheme.shapes.small,
                            ) {
                                Text(
                                    text = studioAnalysisState.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(12.dp),
                                )
                            }
                        }
                        null -> {
                            Text(
                                text = "Connect an MCP endpoint above to automatically inspect and analyze all operations across NOVA CONNECT and Roblox Studio.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            OutlinedButton(
                                onClick = onAnalyzeOperations,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("analyze_current_ops_button"),
                                shape = RoundedCornerShape(99.dp),
                            ) {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Analyze Connected Operations")
                            }
                        }
                    }
                }
            }
        }
    }
}
