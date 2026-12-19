package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.NearMe
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.mcp.NovaMcpClient
import com.example.data.mcp.NovaMcpRegistry
import com.example.data.model.DEFAULT_NOVA_BACKEND_URL
import com.example.data.model.NovaProject
import com.example.data.remote.RobloxAccountLink
import com.example.ui.BackendState
import com.example.ui.UiState
import com.example.ui.components.NovaDeckPanel
import com.example.ui.components.NovaErrorBanner
import com.example.ui.components.NovaRichMarkdownContent
import com.example.ui.components.NovaSectionHeader
import com.example.ui.components.NovaSegmentedBar
import com.example.ui.components.NovaStatusBadge
import com.example.ui.components.novaBlueprintGrid
import com.example.ui.theme.NovaAbyss
import com.example.ui.theme.NovaAmber
import com.example.ui.theme.NovaCyanAccent
import com.example.ui.theme.NovaEmerald
import com.example.ui.theme.NovaObsidian
import com.example.ui.theme.NovaOnViolet
import com.example.ui.theme.NovaOutline
import com.example.ui.theme.NovaOutlineSubtle
import com.example.ui.theme.NovaRoseError
import com.example.ui.theme.NovaSurface
import com.example.ui.theme.NovaSurfaceElevated
import com.example.ui.theme.NovaTextPrimary
import com.example.ui.theme.NovaTextSecondary
import com.example.ui.theme.NovaVioletBright
import com.example.ui.theme.NovaVioletDeep
import com.example.ui.theme.NovaVioletPrimary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun McpHubScreen(
    activeProject: NovaProject?,
    backendState: BackendState,
    robloxLink: RobloxAccountLink = RobloxAccountLink(),
    studioAnalysisState: UiState<String>?,
    onConnectPlugin: (endpointUrl: String) -> Unit,
    onAnalyzeOperations: () -> Unit,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    val savedUrl = activeProject?.backendUrl?.ifBlank { DEFAULT_NOVA_BACKEND_URL } ?: DEFAULT_NOVA_BACKEND_URL
    var endpointInput by remember(activeProject?.id, savedUrl) { mutableStateOf(savedUrl) }
    var universalEndpoint by remember { mutableStateOf("https://web.rustudio.org/__mcp/02da3b8deb1ae6da") }
    var showAddServerSheet by remember { mutableStateOf(false) }
    var showBridgeDiagnostics by remember { mutableStateOf(false) }
    var mcpConnecting by remember { mutableStateOf(false) }
    var mcpError by remember { mutableStateOf<String?>(null) }
    var selectedEndpoint by remember { mutableStateOf<String?>(null) }
    var permissionRevision by remember { mutableIntStateOf(0) }
    var statusBanner by remember { mutableStateOf<String?>(null) }

    val registryRevision by NovaMcpRegistry.revision.collectAsStateWithLifecycle()
    val discoveryEnabled by NovaMcpRegistry.connectorDiscoveryEnabled.collectAsStateWithLifecycle()
    val mcpServers = remember(registryRevision, permissionRevision) { NovaMcpRegistry.allServers() }
    val allToolsCount = remember(registryRevision, permissionRevision) { NovaMcpRegistry.allTools().size }

    LaunchedEffect(Unit) {
        NovaMcpRegistry.savedEndpoints(context).forEach { endpoint ->
            if (NovaMcpRegistry.serverFor(endpoint) == null) {
                try {
                    val client = NovaMcpClient(endpoint)
                    val connection = client.connect()
                    NovaMcpRegistry.register(endpoint, client, connection)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    mcpError = "A saved MCP server needs re-authorization."
                }
            }
        }
    }

    if (selectedEndpoint != null) {
        BackHandler { selectedEndpoint = null }
    }

    fun openSystemAppSettings() {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null),
        )
        runCatching { context.startActivity(intent) }
            .onFailure { mcpError = "Unable to open system settings on this device." }
    }

    fun connectOrReconnectExternal(endpointRaw: String, closeSheetOnSuccess: Boolean) {
        scope.launch {
            mcpConnecting = true
            mcpError = null
            try {
                val endpoint = endpointRaw.trim()
                val parsed = runCatching { Uri.parse(endpoint) }.getOrNull()
                if (parsed == null || parsed.scheme !in setOf("https", "http") || parsed.host.isNullOrBlank()) {
                    mcpError = "Enter a valid http:// or https:// MCP endpoint."
                    return@launch
                }
                val client = NovaMcpRegistry.clientFor(endpoint) ?: NovaMcpClient(endpoint)
                try {
                    val connection = client.connect()
                    NovaMcpRegistry.register(endpoint, client, connection)
                    NovaMcpRegistry.persistEndpoint(endpoint, true, context)
                    permissionRevision++
                    if (closeSheetOnSuccess) {
                        showAddServerSheet = false
                        selectedEndpoint = endpoint
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (first: Throwable) {
                    val msg = first.message.orEmpty()
                    if (msg.contains("authentication", true) || msg.contains("HTTP 401") || msg.contains("HTTP 403")) {
                        NovaMcpRegistry.persistEndpoint(endpoint, true, context)
                        val authUrl = client.beginOAuth()
                        val authUri = runCatching { Uri.parse(authUrl) }.getOrNull()
                        if (authUri != null && authUri.scheme.equals("https", ignoreCase = true)) {
                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, authUri)) }
                                .onFailure { mcpError = "No browser app found for OAuth sign-in." }
                                .onSuccess { mcpError = "Complete OAuth sign-in in your browser to link this server." }
                        } else {
                            mcpError = "Server returned an invalid OAuth URL."
                        }
                    } else {
                        throw first
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (error: Throwable) {
                mcpError = error.message ?: "Failed to link MCP server."
            } finally {
                mcpConnecting = false
            }
        }
    }

    val selectedServer = selectedEndpoint?.let { ep -> mcpServers.firstOrNull { it.endpoint == ep } }

    if (selectedServer != null) {
        val serverTools = remember(selectedServer.endpoint, registryRevision, permissionRevision) {
            NovaMcpRegistry.allTools().filter { it.serverLabel == selectedServer.endpoint }
        }
        val aggregatePolicy = remember(selectedServer.endpoint, registryRevision, permissionRevision) {
            NovaMcpRegistry.aggregateServerPermissionLabel(selectedServer.endpoint)
        }
        ToolServerInspectorView(
            server = selectedServer,
            tools = serverTools,
            aggregatePolicy = aggregatePolicy,
            isBusy = mcpConnecting || backendState.isRefreshing,
            statusMessage = statusBanner ?: mcpError,
            onBack = {
                statusBanner = null
                selectedEndpoint = null
            },
            onRefresh = {
                if (selectedServer.isBuiltIn) onAnalyzeOperations()
                else connectOrReconnectExternal(selectedServer.endpoint, closeSheetOnSuccess = false)
            },
            onCopyUrl = {
                runCatching { clipboard.setText(AnnotatedString(selectedServer.endpoint)) }
                    .onSuccess { statusBanner = "ENDPOINT COPIED" }
            },
            onSetAllPolicy = { policy ->
                NovaMcpRegistry.setServerPermission(selectedServer.endpoint, policy, context)
                permissionRevision++
                statusBanner = "POLICY UPDATED"
            },
            onCycleToolPolicy = { tool ->
                val next = when (NovaMcpRegistry.permission(tool.exposedName)) {
                    NovaMcpRegistry.Permission.ALWAYS_ALLOW -> NovaMcpRegistry.Permission.NEEDS_APPROVAL
                    NovaMcpRegistry.Permission.NEEDS_APPROVAL -> NovaMcpRegistry.Permission.BLOCKED
                    NovaMcpRegistry.Permission.BLOCKED -> NovaMcpRegistry.Permission.ALWAYS_ALLOW
                }
                NovaMcpRegistry.setPermission(tool.exposedName, next, context)
                permissionRevision++
            },
            onDisconnect = if (!selectedServer.isBuiltIn) {
                {
                    NovaMcpRegistry.disconnect(selectedServer.endpoint)
                    permissionRevision++
                    selectedEndpoint = null
                }
            } else null,
        )
    } else {
        val isBusy = backendState.isRefreshing || studioAnalysisState is UiState.Loading
        val manifestReachable = backendState.manifest?.reachable == true

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(NovaAbyss)
                .novaBlueprintGrid(),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                NovaSectionHeader(
                    eyebrow = "MCP PROTOCOL",
                    title = "Tool Matrix",
                    icon = Icons.Rounded.Hub,
                    accent = NovaCyanAccent,
                    trailing = {
                        Button(
                            onClick = {
                                mcpError = null
                                showAddServerSheet = true
                            },
                            shape = RoundedCornerShape(6.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = NovaVioletPrimary,
                                contentColor = NovaOnViolet,
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("add_connector_button"),
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Add MCP Server", modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("ADD", style = MaterialTheme.typography.labelLarge)
                        }
                    },
                )
            }

            // 3-KPI Telemetry Matrix Strip
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MatrixKpiTile("SERVERS", mcpServers.size.toString(), NovaVioletBright, Modifier.weight(1f))
                    MatrixKpiTile("TOOLS", allToolsCount.toString(), NovaCyanAccent, Modifier.weight(1f))
                    Surface(
                        color = NovaSurface,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, NovaOutlineSubtle),
                        modifier = Modifier.weight(1.3f),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column {
                                Text("AUTO-SCAN", style = MaterialTheme.typography.labelSmall, color = NovaTextSecondary)
                                Text(
                                    text = if (discoveryEnabled) "ON" else "OFF",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (discoveryEnabled) NovaEmerald else NovaTextSecondary,
                                )
                            }
                            Switch(
                                checked = discoveryEnabled,
                                onCheckedChange = { NovaMcpRegistry.setConnectorDiscoveryEnabled(it, context) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = NovaObsidian,
                                    checkedTrackColor = NovaEmerald,
                                ),
                                modifier = Modifier.testTag("connector_discovery_switch"),
                            )
                        }
                    }
                }
            }

            if (mcpError != null) {
                item {
                    NovaErrorBanner(
                        message = mcpError.orEmpty(),
                        onDismiss = { mcpError = null },
                    )
                }
            }

            // Registered MCP Server Cards
            item {
                Text("// REGISTERED NODES", style = MaterialTheme.typography.labelSmall, color = NovaCyanAccent)
            }

            items(mcpServers, key = { it.endpoint }) { server ->
                val count = remember(server.endpoint, registryRevision, permissionRevision) {
                    NovaMcpRegistry.allTools().count { it.serverLabel == server.endpoint }
                }
                val safeTag = server.name.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')
                val accent = if (server.isBuiltIn) NovaVioletPrimary else NovaCyanAccent
                NovaDeckPanel(
                    accentColor = accent,
                    borderColor = NovaOutline,
                    onClick = {
                        statusBanner = null
                        selectedEndpoint = server.endpoint
                    },
                    modifier = Modifier.testTag("connector_card_$safeTag"),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Surface(
                            color = accent.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(6.dp),
                            border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
                            modifier = Modifier.size(34.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (server.isBuiltIn) Icons.Rounded.AutoAwesome else Icons.Rounded.Hub,
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = server.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = NovaTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (server.verified) {
                                    Icon(Icons.Rounded.VerifiedUser, contentDescription = "Verified", tint = NovaEmerald, modifier = Modifier.size(14.dp))
                                }
                            }
                            Text(
                                text = if (server.isBuiltIn) "INTERNAL · NOVA & STUDIO" else "EXT · MCP ${server.protocolVersion}",
                                style = MaterialTheme.typography.labelSmall,
                                color = NovaTextSecondary,
                            )
                        }
                        Surface(
                            color = NovaObsidian,
                            shape = RoundedCornerShape(5.dp),
                            border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
                        ) {
                            Text(
                                text = "${count}T",
                                style = MaterialTheme.typography.labelLarge,
                                color = accent,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            )
                        }
                    }
                }
            }

            // Compact 2-Column Hardware Permission Bridges (NOT Claude's vertical list!)
            item {
                Text("// DEVICE BRIDGES", style = MaterialTheme.typography.labelSmall, color = NovaCyanAccent)
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    HardwareBridgeTile(
                        icon = Icons.Outlined.NearMe,
                        title = "LOCATION",
                        subtitle = "System Settings",
                        testTag = "device_location_settings",
                        onClick = ::openSystemAppSettings,
                        modifier = Modifier.weight(1f),
                    )
                    HardwareBridgeTile(
                        icon = Icons.Outlined.CalendarToday,
                        title = "CALENDAR",
                        subtitle = "System Settings",
                        testTag = "device_calendar_settings",
                        onClick = ::openSystemAppSettings,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            // Collapsible Bridge Endpoint Binder
            item {
                NovaDeckPanel(
                    accentColor = if (manifestReachable) NovaEmerald else NovaAmber,
                    borderColor = if (manifestReachable) NovaEmerald.copy(alpha = 0.45f) else NovaOutlineSubtle,
                    onClick = { showBridgeDiagnostics = !showBridgeDiagnostics },
                    modifier = Modifier.testTag("toggle_bridge_diagnostics"),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("// ENDPOINT BINDER", style = MaterialTheme.typography.labelSmall, color = if (manifestReachable) NovaEmerald else NovaAmber)
                            Text(
                                text = if (manifestReachable) "Bridge Verified · Inspect Telemetry" else "Bind Endpoint & Run Ops Audit",
                                style = MaterialTheme.typography.titleSmall,
                                color = NovaTextPrimary,
                            )
                        }
                        Icon(
                            imageVector = if (showBridgeDiagnostics) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = "Toggle endpoint binder",
                            tint = NovaTextSecondary,
                        )
                    }
                }
            }

            if (showBridgeDiagnostics) {
                item {
                    NovaDeckPanel(accentColor = NovaCyanAccent, borderColor = NovaOutline) {
                        OutlinedTextField(
                            value = endpointInput,
                            onValueChange = { endpointInput = it },
                            label = { Text("MCP / Bridge Endpoint URL") },
                            placeholder = { Text(DEFAULT_NOVA_BACKEND_URL) },
                            singleLine = true,
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("mcp_endpoint_input"),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = NovaObsidian,
                                unfocusedContainerColor = NovaObsidian,
                            ),
                        )
                        Button(
                            onClick = { onConnectPlugin(endpointInput.trim()) },
                            enabled = endpointInput.isNotBlank() && !isBusy,
                            shape = RoundedCornerShape(6.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = NovaVioletPrimary, contentColor = NovaOnViolet),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("connect_mcp_plugin_button"),
                        ) {
                            if (isBusy) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), color = NovaOnViolet, strokeWidth = 2.dp)
                                Spacer(Modifier.width(8.dp))
                                Text("BINDING...", style = MaterialTheme.typography.labelLarge)
                            } else {
                                Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("BIND & ANALYZE", style = MaterialTheme.typography.labelLarge)
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            NovaStatusBadge(
                                label = if (manifestReachable) "ONLINE" else "UNVERIFIED",
                                dotColor = if (manifestReachable) NovaEmerald else NovaAmber,
                            )
                            NovaStatusBadge(
                                label = "QUEUE ${backendState.pullResult?.operationsCount ?: 0}",
                                dotColor = NovaVioletBright,
                            )
                            if (robloxLink.isConnected) {
                                NovaStatusBadge(label = "@${robloxLink.username}", dotColor = NovaEmerald)
                            }
                        }

                        when (studioAnalysisState) {
                            is UiState.Loading -> CircularProgressIndicator(modifier = Modifier.size(18.dp), color = NovaCyanAccent, strokeWidth = 2.dp)
                            is UiState.Success -> {
                                Surface(
                                    color = NovaObsidian,
                                    shape = RoundedCornerShape(6.dp),
                                    border = BorderStroke(1.dp, NovaOutlineSubtle),
                                    modifier = Modifier.testTag("mcp_ai_analysis_card"),
                                ) {
                                    Box(modifier = Modifier.padding(12.dp)) {
                                        NovaRichMarkdownContent(content = studioAnalysisState.data)
                                    }
                                }
                            }
                            is UiState.Error -> NovaErrorBanner(message = studioAnalysisState.message)
                            null -> OutlinedButton(
                                onClick = onAnalyzeOperations,
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("analyze_current_ops_button"),
                            ) {
                                Text("ANALYZE OPERATIONS", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddServerSheet) {
        ModalBottomSheet(
            onDismissRequest = { if (!mcpConnecting) showAddServerSheet = false },
            containerColor = NovaSurface,
            shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("// ADD MCP SERVER", style = MaterialTheme.typography.labelSmall, color = NovaCyanAccent)
                Text("Mount External Tool Node", style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(
                    value = universalEndpoint,
                    onValueChange = { universalEndpoint = it },
                    label = { Text("Streamable HTTP MCP URL") },
                    placeholder = { Text("https://server.example/mcp") },
                    singleLine = true,
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("universal_mcp_endpoint"),
                )
                mcpError?.let { NovaErrorBanner(message = it) }
                Button(
                    onClick = { connectOrReconnectExternal(universalEndpoint, closeSheetOnSuccess = true) },
                    enabled = (universalEndpoint.startsWith("https://") || universalEndpoint.startsWith("http://")) && !mcpConnecting,
                    shape = RoundedCornerShape(6.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = NovaVioletPrimary, contentColor = NovaOnViolet),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("confirm_add_connector_button"),
                ) {
                    if (mcpConnecting) CircularProgressIndicator(modifier = Modifier.size(18.dp), color = NovaOnViolet, strokeWidth = 2.dp)
                    else Text("CONNECT NODE", style = MaterialTheme.typography.labelLarge)
                }
                Spacer(Modifier.height(14.dp))
            }
        }
    }
}

@Composable
private fun MatrixKpiTile(label: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        color = NovaSurface,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, NovaOutlineSubtle),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = NovaTextSecondary)
            Text(text = value, style = MaterialTheme.typography.headlineSmall, color = accent, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun HardwareBridgeTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        color = NovaSurface,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, NovaOutlineSubtle),
        modifier = modifier.testTag(testTag),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(imageVector = icon, contentDescription = title, tint = NovaCyanAccent, modifier = Modifier.size(18.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = "Open settings",
                    tint = NovaTextSecondary,
                    modifier = Modifier.size(14.dp),
                )
            }
            Text(text = title, style = MaterialTheme.typography.labelLarge, color = NovaTextPrimary)
            Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = NovaTextSecondary)
        }
    }
}

/**
 * Technical Server Inspector View with direct 3-segment global policy bar (no Claude "Set all tools >" clone!).
 */
@Composable
private fun ToolServerInspectorView(
    server: NovaMcpRegistry.Server,
    tools: List<NovaMcpRegistry.RegisteredTool>,
    aggregatePolicy: String,
    isBusy: Boolean,
    statusMessage: String?,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onCopyUrl: () -> Unit,
    onSetAllPolicy: (NovaMcpRegistry.Permission) -> Unit,
    onCycleToolPolicy: (NovaMcpRegistry.RegisteredTool) -> Unit,
    onDisconnect: (() -> Unit)?,
) {
    val selectedGlobalIdx = when (aggregatePolicy) {
        "Always" -> 0
        "Ask" -> 1
        "Block" -> 2
        else -> -1
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(NovaAbyss)
            .novaBlueprintGrid(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("connector_detail_back"),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = NovaTextPrimary)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("// ${if (server.isBuiltIn) "INTERNAL NODE" else "EXTERNAL NODE"}", style = MaterialTheme.typography.labelSmall, color = NovaCyanAccent)
                    Text(server.name, style = MaterialTheme.typography.titleLarge, color = NovaTextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton(
                    onClick = onRefresh,
                    enabled = !isBusy,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("connector_refresh_button"),
                ) {
                    if (isBusy) CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = NovaCyanAccent)
                    else Icon(Icons.Rounded.Refresh, contentDescription = "Refresh", tint = NovaTextPrimary)
                }
            }
        }

        item {
            NovaDeckPanel(
                accentColor = if (server.verified) NovaEmerald else NovaAmber,
                borderColor = NovaOutline,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = if (server.verified) Icons.Rounded.VerifiedUser else Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = if (server.verified) NovaEmerald else NovaAmber,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = if (server.verified) "VERIFIED NODE · ${tools.size} CAPABILITIES" else "UNVERIFIED EXTERNAL NODE",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (server.verified) NovaEmerald else NovaAmber,
                    )
                }
                Surface(
                    color = NovaObsidian,
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, NovaOutlineSubtle),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = server.endpoint,
                            style = MaterialTheme.typography.labelSmall,
                            color = NovaCyanAccent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = onCopyUrl,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("copy_connector_url"),
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy endpoint", tint = NovaTextSecondary, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Rounded.Shield, contentDescription = null, tint = NovaVioletBright, modifier = Modifier.size(14.dp))
                    Text("// BATCH POLICY (TAP TOOL TO CYCLE)", style = MaterialTheme.typography.labelSmall, color = NovaVioletBright)
                }
                NovaSegmentedBar(
                    tabs = listOf("ALLOW ALL", "ASK ALL", "BLOCK ALL"),
                    selectedIndex = selectedGlobalIdx,
                    onSelect = { idx ->
                        val p = when (idx) {
                            0 -> NovaMcpRegistry.Permission.ALWAYS_ALLOW
                            1 -> NovaMcpRegistry.Permission.NEEDS_APPROVAL
                            else -> NovaMcpRegistry.Permission.BLOCKED
                        }
                        onSetAllPolicy(p)
                    },
                    tagPrefix = "set_all_policy",
                )
            }
        }

        if (!statusMessage.isNullOrBlank()) {
            item {
                Text(statusMessage, style = MaterialTheme.typography.labelSmall, color = NovaCyanAccent)
            }
        }

        items(tools, key = { it.exposedName }) { tool ->
            val perm = NovaMcpRegistry.permission(tool.exposedName)
            val (badgeLabel, badgeColor) = when (perm) {
                NovaMcpRegistry.Permission.ALWAYS_ALLOW -> "ALLOW" to NovaEmerald
                NovaMcpRegistry.Permission.NEEDS_APPROVAL -> "ASK" to NovaAmber
                NovaMcpRegistry.Permission.BLOCKED -> "BLOCK" to NovaRoseError
            }
            NovaDeckPanel(
                accentColor = badgeColor,
                borderColor = NovaOutlineSubtle,
                onClick = { onCycleToolPolicy(tool) },
                modifier = Modifier.testTag("mcp_tool_card_${tool.exposedName}"),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(tool.displayTitle, style = MaterialTheme.typography.titleSmall, color = NovaTextPrimary)
                        Text(tool.remoteName, style = MaterialTheme.typography.labelSmall, color = NovaTextSecondary)
                    }
                    NovaStatusBadge(label = badgeLabel, dotColor = badgeColor)
                }
            }
        }

        if (onDisconnect != null) {
            item {
                OutlinedButton(
                    onClick = onDisconnect,
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, NovaRoseError.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("disconnect_connector_button"),
                ) {
                    Text("DISCONNECT NODE", style = MaterialTheme.typography.labelLarge, color = NovaRoseError)
                }
            }
        }
    }
}
