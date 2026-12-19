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
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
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
                    mcpError = "A saved tool connection needs to sign in again."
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
                    mcpError = "Enter a valid http:// or https:// URL."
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
                                .onFailure { mcpError = "No browser app found to sign in." }
                                .onSuccess { mcpError = "Finish signing in inside your browser to link this tool." }
                        } else {
                            mcpError = "That server returned an invalid sign-in link."
                        }
                    } else {
                        throw first
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (error: Throwable) {
                mcpError = error.message ?: "Couldn't connect that tool."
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
                    .onSuccess { statusBanner = "Link copied" }
            },
            onSetAllPolicy = { policy ->
                NovaMcpRegistry.setServerPermission(selectedServer.endpoint, policy, context)
                permissionRevision++
                statusBanner = "Updated for all tools"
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
                .background(NovaAbyss),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                NovaSectionHeader(
                    title = "Tools & connectors",
                    subtitle = "Choose what NOVA can access and run for you.",
                    trailing = {
                        Button(
                            onClick = {
                                mcpError = null
                                showAddServerSheet = true
                            },
                            shape = RoundedCornerShape(99.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = NovaCyanAccent,
                                contentColor = NovaObsidian,
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("add_connector_button"),
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Add connector", modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Add", style = MaterialTheme.typography.labelLarge)
                        }
                    },
                )
            }

            if (mcpError != null) {
                item {
                    NovaErrorBanner(
                        message = mcpError.orEmpty(),
                        onDismiss = { mcpError = null },
                    )
                }
            }

            item {
                Text(
                    text = "Connected",
                    style = MaterialTheme.typography.labelLarge,
                    color = NovaTextSecondary,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }

            items(mcpServers, key = { it.endpoint }) { server ->
                val count = remember(server.endpoint, registryRevision, permissionRevision) {
                    NovaMcpRegistry.allTools().count { it.serverLabel == server.endpoint }
                }
                val safeTag = server.name.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')
                NovaDeckPanel(
                    onClick = {
                        statusBanner = null
                        selectedEndpoint = server.endpoint
                    },
                    modifier = Modifier.testTag("connector_card_$safeTag"),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Surface(
                            color = NovaSurfaceElevated,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.size(40.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (server.isBuiltIn) Icons.Rounded.AutoAwesome else Icons.Rounded.Extension,
                                    contentDescription = null,
                                    tint = if (server.isBuiltIn) NovaVioletPrimary else NovaTextPrimary,
                                    modifier = Modifier.size(20.dp),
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
                                    Icon(
                                        imageVector = Icons.Rounded.VerifiedUser,
                                        contentDescription = "Verified",
                                        tint = NovaEmerald,
                                        modifier = Modifier.size(15.dp),
                                    )
                                }
                            }
                            Text(
                                text = if (server.isBuiltIn) "Built-in · NOVA & Studio" else "External connector",
                                style = MaterialTheme.typography.bodySmall,
                                color = NovaTextSecondary,
                            )
                        }
                        Surface(
                            color = NovaSurfaceElevated,
                            shape = RoundedCornerShape(99.dp),
                        ) {
                            Text(
                                text = "$count tools",
                                style = MaterialTheme.typography.labelSmall,
                                color = NovaTextPrimary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                        }
                    }
                }
            }

            item {
                NovaDeckPanel {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Auto-discover tools",
                                style = MaterialTheme.typography.titleSmall,
                                color = NovaTextPrimary,
                            )
                            Text(
                                text = "Suggest available tools automatically when chatting.",
                                style = MaterialTheme.typography.bodySmall,
                                color = NovaTextSecondary,
                            )
                        }
                        Switch(
                            checked = discoveryEnabled,
                            onCheckedChange = { NovaMcpRegistry.setConnectorDiscoveryEnabled(it, context) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = NovaOnViolet,
                                checkedTrackColor = NovaVioletPrimary,
                            ),
                            modifier = Modifier.testTag("connector_discovery_switch"),
                        )
                    }
                }
            }

            item {
                Text(
                    text = "Device access",
                    style = MaterialTheme.typography.labelLarge,
                    color = NovaTextSecondary,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    DeviceAccessTile(
                        icon = Icons.Outlined.NearMe,
                        title = "Location",
                        subtitle = "Manage in settings",
                        testTag = "device_location_settings",
                        onClick = ::openSystemAppSettings,
                        modifier = Modifier.weight(1f),
                    )
                    DeviceAccessTile(
                        icon = Icons.Outlined.CalendarToday,
                        title = "Calendar",
                        subtitle = "Manage in settings",
                        testTag = "device_calendar_settings",
                        onClick = ::openSystemAppSettings,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            item {
                NovaDeckPanel(
                    onClick = { showBridgeDiagnostics = !showBridgeDiagnostics },
                    modifier = Modifier.testTag("toggle_bridge_diagnostics"),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Custom bridge endpoint",
                                style = MaterialTheme.typography.titleSmall,
                                color = NovaTextPrimary,
                            )
                            Text(
                                text = if (manifestReachable) "Connected and verified" else "Check or update your bridge URL",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (manifestReachable) NovaEmerald else NovaTextSecondary,
                            )
                        }
                        Icon(
                            imageVector = if (showBridgeDiagnostics) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = "Toggle endpoint settings",
                            tint = NovaTextSecondary,
                        )
                    }
                }
            }

            if (showBridgeDiagnostics) {
                item {
                    NovaDeckPanel {
                        OutlinedTextField(
                            value = endpointInput,
                            onValueChange = { endpointInput = it },
                            label = { Text("Endpoint URL") },
                            placeholder = { Text(DEFAULT_NOVA_BACKEND_URL) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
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
                            shape = RoundedCornerShape(99.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = NovaVioletPrimary,
                                contentColor = NovaOnViolet,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("connect_mcp_plugin_button"),
                        ) {
                            if (isBusy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    color = NovaOnViolet,
                                    strokeWidth = 2.dp,
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Connecting...", style = MaterialTheme.typography.labelLarge)
                            } else {
                                Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Connect & check", style = MaterialTheme.typography.labelLarge)
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            NovaStatusBadge(
                                label = if (manifestReachable) "Online" else "Unchecked",
                                dotColor = if (manifestReachable) NovaEmerald else NovaAmber,
                            )
                            NovaStatusBadge(
                                label = "${backendState.pullResult?.operationsCount ?: 0} queued",
                                dotColor = NovaVioletPrimary,
                            )
                            if (robloxLink.isConnected) {
                                NovaStatusBadge(label = "@${robloxLink.username}", dotColor = NovaEmerald)
                            }
                        }

                        when (studioAnalysisState) {
                            is UiState.Loading -> CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = NovaVioletPrimary,
                                strokeWidth = 2.dp,
                            )
                            is UiState.Success -> {
                                Surface(
                                    color = NovaObsidian,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, NovaOutlineSubtle),
                                    modifier = Modifier.testTag("mcp_ai_analysis_card"),
                                ) {
                                    Box(modifier = Modifier.padding(14.dp)) {
                                        NovaRichMarkdownContent(content = studioAnalysisState.data)
                                    }
                                }
                            }
                            is UiState.Error -> NovaErrorBanner(message = studioAnalysisState.message)
                            null -> OutlinedButton(
                                onClick = onAnalyzeOperations,
                                shape = RoundedCornerShape(99.dp),
                                border = BorderStroke(1.dp, NovaOutline),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("analyze_current_ops_button"),
                            ) {
                                Text("Review activity", style = MaterialTheme.typography.labelLarge)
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
            containerColor = NovaSurfaceElevated,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text("Add a connector", style = MaterialTheme.typography.headlineSmall, color = NovaTextPrimary)
                Text(
                    text = "Paste the HTTPS link for any compatible tool server.",
                    style = MaterialTheme.typography.bodySmall,
                    color = NovaTextSecondary,
                )
                OutlinedTextField(
                    value = universalEndpoint,
                    onValueChange = { universalEndpoint = it },
                    label = { Text("Server URL") },
                    placeholder = { Text("https://server.example/mcp") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("universal_mcp_endpoint"),
                )
                mcpError?.let { NovaErrorBanner(message = it) }
                Button(
                    onClick = { connectOrReconnectExternal(universalEndpoint, closeSheetOnSuccess = true) },
                    enabled = (universalEndpoint.startsWith("https://") || universalEndpoint.startsWith("http://")) && !mcpConnecting,
                    shape = RoundedCornerShape(99.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = NovaVioletPrimary,
                        contentColor = NovaOnViolet,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("confirm_add_connector_button"),
                ) {
                    if (mcpConnecting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = NovaOnViolet,
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Text("Connect", style = MaterialTheme.typography.labelLarge)
                    }
                }
                Spacer(Modifier.height(14.dp))
            }
        }
    }
}

@Composable
private fun DeviceAccessTile(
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
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, NovaOutlineSubtle),
        modifier = modifier.testTag(testTag),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(imageVector = icon, contentDescription = title, tint = NovaVioletBright, modifier = Modifier.size(20.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = "Open settings",
                    tint = NovaTextSecondary,
                    modifier = Modifier.size(14.dp),
                )
            }
            Text(text = title, style = MaterialTheme.typography.titleSmall, color = NovaTextPrimary)
            Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = NovaTextSecondary)
        }
    }
}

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
            .background(NovaAbyss),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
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
                    Text(
                        text = server.name,
                        style = MaterialTheme.typography.headlineSmall,
                        color = NovaTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${tools.size} available tools",
                        style = MaterialTheme.typography.bodySmall,
                        color = NovaTextSecondary,
                    )
                }
                IconButton(
                    onClick = onRefresh,
                    enabled = !isBusy,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("connector_refresh_button"),
                ) {
                    if (isBusy) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = NovaVioletPrimary)
                    else Icon(Icons.Rounded.Refresh, contentDescription = "Refresh", tint = NovaTextPrimary)
                }
            }
        }

        item {
            NovaDeckPanel {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = if (server.verified) Icons.Rounded.VerifiedUser else Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = if (server.verified) NovaEmerald else NovaAmber,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = if (server.verified) "Verified connector" else "Unverified external server",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (server.verified) NovaEmerald else NovaAmber,
                    )
                }
                Surface(
                    color = NovaObsidian,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, NovaOutlineSubtle),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = server.endpoint,
                            style = MaterialTheme.typography.bodySmall,
                            color = NovaTextSecondary,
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
                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy URL", tint = NovaTextSecondary, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Permission for all tools",
                    style = MaterialTheme.typography.labelLarge,
                    color = NovaTextSecondary,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
                NovaSegmentedBar(
                    tabs = listOf("Allow", "Ask", "Block"),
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
                Text(
                    text = statusMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = NovaVioletBright,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        }

        items(tools, key = { it.exposedName }) { tool ->
            val perm = NovaMcpRegistry.permission(tool.exposedName)
            val (badgeLabel, badgeColor) = when (perm) {
                NovaMcpRegistry.Permission.ALWAYS_ALLOW -> "Allow" to NovaEmerald
                NovaMcpRegistry.Permission.NEEDS_APPROVAL -> "Ask" to NovaAmber
                NovaMcpRegistry.Permission.BLOCKED -> "Block" to NovaRoseError
            }
            NovaDeckPanel(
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
                        Text(tool.remoteName, style = MaterialTheme.typography.bodySmall, color = NovaTextSecondary)
                    }
                    NovaStatusBadge(label = badgeLabel, dotColor = badgeColor)
                }
            }
        }

        if (onDisconnect != null) {
            item {
                OutlinedButton(
                    onClick = onDisconnect,
                    shape = RoundedCornerShape(99.dp),
                    border = BorderStroke(1.dp, NovaRoseError.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("disconnect_connector_button"),
                ) {
                    Text("Disconnect", style = MaterialTheme.typography.labelLarge, color = NovaRoseError)
                }
            }
        }
    }
}
