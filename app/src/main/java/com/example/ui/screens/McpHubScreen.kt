package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.NearMe
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Brush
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
import com.example.ui.components.NovaErrorBanner
import com.example.ui.components.NovaRichMarkdownContent
import com.example.ui.components.NovaSectionHeader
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
import com.example.ui.theme.NovaVioletBright
import com.example.ui.theme.NovaVioletDeep
import com.example.ui.theme.NovaVioletPrimary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private val ConnectorBadgeAccent = NovaVioletPrimary
private val PermissionAccent = NovaVioletBright
private val WarningBannerBg = Color(0xFF2D1905)
private val WarningBannerTint = Color(0xFFE08B2B)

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
    var showAddConnectorSheet by remember { mutableStateOf(false) }
    var showBridgeDiagnostics by remember { mutableStateOf(false) }
    var mcpConnecting by remember { mutableStateOf(false) }
    var mcpError by remember { mutableStateOf<String?>(null) }
    var selectedEndpoint by remember { mutableStateOf<String?>(null) }
    var inspectingTool by remember { mutableStateOf<NovaMcpRegistry.RegisteredTool?>(null) }
    var showSetAllSheet by remember { mutableStateOf(false) }
    var permissionRevision by remember { mutableIntStateOf(0) }
    var copiedBanner by remember { mutableStateOf<String?>(null) }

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
                    mcpError = "A saved MCP connector needs reconnecting. Open it and sign in again if requested."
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
                val parsedEndpoint = runCatching { Uri.parse(endpoint) }.getOrNull()
                if (parsedEndpoint == null || parsedEndpoint.scheme !in setOf("https", "http") || parsedEndpoint.host.isNullOrBlank()) {
                    mcpError = "Please enter a valid http:// or https:// MCP server URL."
                    return@launch
                }
                val client = NovaMcpRegistry.clientFor(endpoint) ?: NovaMcpClient(endpoint)
                try {
                    val connection = client.connect()
                    NovaMcpRegistry.register(endpoint, client, connection)
                    NovaMcpRegistry.persistEndpoint(endpoint, true, context)
                    permissionRevision++
                    if (closeSheetOnSuccess) {
                        showAddConnectorSheet = false
                        selectedEndpoint = endpoint
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (first: Throwable) {
                    val message = first.message.orEmpty()
                    if (message.contains("authentication", true) ||
                        message.contains("HTTP 401") ||
                        message.contains("HTTP 403")
                    ) {
                        NovaMcpRegistry.persistEndpoint(endpoint, true, context)
                        val authUrl = client.beginOAuth()
                        val authUri = runCatching { Uri.parse(authUrl) }.getOrNull()
                        if (authUri != null && authUri.scheme.equals("https", ignoreCase = true)) {
                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, authUri)) }
                                .onFailure { mcpError = "No browser app found to complete connector sign-in." }
                                .onSuccess {
                                    mcpError = "Sign in to the connector in your browser. NOVA will connect when the authorization callback returns."
                                }
                        } else {
                            mcpError = "Connector returned an unsafe or invalid OAuth URL."
                        }
                    } else {
                        throw first
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (error: Throwable) {
                mcpError = error.message ?: "Could not connect to MCP server."
            } finally {
                mcpConnecting = false
            }
        }
    }

    val selectedServer = selectedEndpoint?.let { endpoint ->
        mcpServers.firstOrNull { it.endpoint == endpoint }
    }

    if (selectedServer != null) {
        val serverTools = remember(selectedServer.endpoint, registryRevision, permissionRevision) {
            NovaMcpRegistry.allTools().filter { it.serverLabel == selectedServer.endpoint }
        }
        val aggregatePermission = remember(selectedServer.endpoint, registryRevision, permissionRevision) {
            NovaMcpRegistry.aggregateServerPermissionLabel(selectedServer.endpoint)
        }

        ConnectorDetailView(
            server = selectedServer,
            tools = serverTools,
            aggregatePermissionLabel = aggregatePermission,
            isBusy = mcpConnecting || backendState.isRefreshing,
            statusMessage = copiedBanner ?: mcpError,
            onBack = {
                copiedBanner = null
                selectedEndpoint = null
            },
            onRefresh = {
                if (selectedServer.isBuiltIn) {
                    onAnalyzeOperations()
                } else {
                    connectOrReconnectExternal(selectedServer.endpoint, closeSheetOnSuccess = false)
                }
            },
            onCopyUrl = {
                runCatching { clipboard.setText(AnnotatedString(selectedServer.endpoint)) }
                    .onSuccess { copiedBanner = "Copied connector URL." }
                    .onFailure { copiedBanner = "Could not copy connector URL." }
            },
            onOpenSetAll = { showSetAllSheet = true },
            onToolClick = { tool -> inspectingTool = tool },
            onDisconnect = if (!selectedServer.isBuiltIn) {
                {
                    NovaMcpRegistry.disconnect(selectedServer.endpoint)
                    permissionRevision++
                    selectedEndpoint = null
                }
            } else null,
        )
    } else {
        val isConnectingOrAnalyzing = backendState.isRefreshing || studioAnalysisState is UiState.Loading
        val manifestReachable = backendState.manifest?.reachable == true

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(NovaObsidian, NovaAbyss))),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Top bar header matching screenshot: "Connectors" + Add button
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Connectors",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    IconButton(
                        onClick = {
                            mcpError = null
                            showAddConnectorSheet = true
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("add_connector_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Add custom MCP connector",
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }

            // Connector discovery card
            item {
                Surface(
                    color = NovaSurface,
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, NovaOutline.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Widgets,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(22.dp),
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Text(
                                text = "Connector discovery",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                text = "NOVA will help you find available connectors and tools in your directory.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = discoveryEnabled,
                            onCheckedChange = { enabled ->
                                NovaMcpRegistry.setConnectorDiscoveryEnabled(enabled, context)
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = NovaOnViolet,
                                checkedTrackColor = NovaVioletPrimary,
                            ),
                            modifier = Modifier.testTag("connector_discovery_switch"),
                        )
                    }
                }
            }

            // "On this device" section
            item {
                Text(
                    text = "On this device",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp, start = 4.dp),
                )
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    DevicePermissionRowCard(
                        icon = Icons.Outlined.NearMe,
                        title = "Location",
                        description = "To allow access to your location, turn on the permission in your system settings.",
                        testTag = "device_location_settings",
                        onOpenSettings = ::openSystemAppSettings,
                    )
                    DevicePermissionRowCard(
                        icon = Icons.Outlined.CalendarToday,
                        title = "Calendar",
                        description = "To allow access to your calendar, turn on the permission in your system settings.",
                        testTag = "device_calendar_settings",
                        onOpenSettings = ::openSystemAppSettings,
                    )
                }
            }

            // MCP Connectors Section (Built-in NOVA + Connected Custom Servers)
            if (mcpError != null) {
                item {
                    NovaErrorBanner(
                        message = mcpError.orEmpty(),
                        onDismiss = { mcpError = null },
                    )
                }
            }

            items(mcpServers, key = { it.endpoint }) { server ->
                val count = remember(server.endpoint, registryRevision, permissionRevision) {
                    NovaMcpRegistry.allTools().count { it.serverLabel == server.endpoint }
                }
                val safeTag = server.name.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')
                Surface(
                    onClick = {
                        copiedBanner = null
                        selectedEndpoint = server.endpoint
                    },
                    color = NovaSurface,
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, NovaOutline.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("connector_card_$safeTag"),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Surface(
                            color = if (server.isBuiltIn) NovaVioletBright.copy(alpha = 0.16f) else Color.White,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.size(32.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (server.isBuiltIn) Icons.Rounded.AutoAwesome else Icons.Rounded.Hub,
                                    contentDescription = null,
                                    tint = if (server.isBuiltIn) NovaVioletBright else NovaObsidian,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = server.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = if (server.isBuiltIn) "Built-in • NOVA & Studio tools" else "Custom • MCP ${server.protocolVersion}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Surface(
                            color = ConnectorBadgeAccent,
                            shape = CircleShape,
                            modifier = Modifier.size(30.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = count.toString(),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = NovaOnViolet,
                                )
                            }
                        }
                    }
                }
            }

            // NOVA CONNECT & Backend Bridge Diagnostics (collapsible so Connectors stays clean like the reference screenshots)
            item {
                Spacer(Modifier.height(4.dp))
                Surface(
                    onClick = { showBridgeDiagnostics = !showBridgeDiagnostics },
                    color = NovaSurfaceElevated.copy(alpha = 0.7f),
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(
                        1.dp,
                        if (manifestReachable) NovaEmerald.copy(alpha = 0.4f) else NovaOutline.copy(alpha = 0.5f),
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("toggle_bridge_diagnostics"),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Link,
                                contentDescription = null,
                                tint = if (manifestReachable) NovaEmerald else NovaCyanAccent,
                            )
                            Column {
                                Text(
                                    text = "Connect Plugin & Studio Bridge",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = if (manifestReachable) "Plugin linked • Tap to inspect telemetry" else "Endpoint binding & operations audit",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Icon(
                            imageVector = if (showBridgeDiagnostics) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = "Toggle bridge diagnostics",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (showBridgeDiagnostics) {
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
                                Text(
                                    text = "Connect Plugin",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                                NovaStatusBadge(
                                    label = if (manifestReachable) "Connected" else "Standby",
                                    dotColor = if (manifestReachable) NovaEmerald else NovaAmber,
                                )
                            }

                            OutlinedTextField(
                                value = endpointInput,
                                onValueChange = { endpointInput = it },
                                label = { Text("MCP / Bridge Endpoint URL") },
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
                                    .height(48.dp)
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
                                    Text("Connecting & Analyzing...", fontWeight = FontWeight.SemiBold)
                                } else {
                                    Icon(Icons.Rounded.Link, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Connect Plugin & Analyze Operations", fontWeight = FontWeight.Bold)
                                }
                            }

                            HorizontalDivider(color = NovaOutline.copy(alpha = 0.45f))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "Connected Operations Telemetry",
                                    style = MaterialTheme.typography.titleSmall,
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

                            Card(
                                colors = CardDefaults.cardColors(containerColor = NovaSurfaceElevated),
                                border = BorderStroke(1.dp, NovaVioletBright.copy(alpha = 0.35f)),
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier.testTag("mcp_ai_analysis_card"),
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Text(
                                        text = "NOVA Operations Analysis",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    when (studioAnalysisState) {
                                        is UiState.Loading -> {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(20.dp),
                                                color = NovaVioletBright,
                                                strokeWidth = 2.dp,
                                            )
                                        }
                                        is UiState.Success -> {
                                            NovaRichMarkdownContent(content = studioAnalysisState.data)
                                        }
                                        is UiState.Error -> {
                                            Text(
                                                text = studioAnalysisState.message,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.error,
                                            )
                                        }
                                        null -> {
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
            }
        }
    }

    if (showAddConnectorSheet) {
        ModalBottomSheet(
            onDismissRequest = { if (!mcpConnecting) showAddConnectorSheet = false },
            containerColor = NovaSurface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Add custom connector",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "Enter the Streamable HTTP MCP server URL. OAuth sign-in opens automatically when the server requires authorization.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = universalEndpoint,
                    onValueChange = { universalEndpoint = it },
                    label = { Text("Server URL") },
                    placeholder = { Text("https://server.example/mcp") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("universal_mcp_endpoint"),
                )
                mcpError?.let {
                    Text(
                        text = it,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Button(
                    onClick = { connectOrReconnectExternal(universalEndpoint, closeSheetOnSuccess = true) },
                    enabled = (universalEndpoint.startsWith("https://") || universalEndpoint.startsWith("http://")) && !mcpConnecting,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("confirm_add_connector_button"),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    if (mcpConnecting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Text("Continue", fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }

    if (showSetAllSheet && selectedServer != null) {
        val currentAggregate = NovaMcpRegistry.aggregateServerPermissionLabel(selectedServer.endpoint)
        ModalBottomSheet(
            onDismissRequest = { showSetAllSheet = false },
            containerColor = NovaSurface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Set all tools for ${selectedServer.name}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                PermissionChoiceRow(
                    title = "Always",
                    subtitle = "NOVA can run any tool in this connector without asking.",
                    selected = currentAggregate == "Always",
                    onClick = {
                        NovaMcpRegistry.setServerPermission(
                            selectedServer.endpoint,
                            NovaMcpRegistry.Permission.ALWAYS_ALLOW,
                            context,
                        )
                        permissionRevision++
                        showSetAllSheet = false
                    },
                )
                PermissionChoiceRow(
                    title = "Ask",
                    subtitle = "Require explicit approval before running tools from this connector.",
                    selected = currentAggregate == "Ask",
                    onClick = {
                        NovaMcpRegistry.setServerPermission(
                            selectedServer.endpoint,
                            NovaMcpRegistry.Permission.NEEDS_APPROVAL,
                            context,
                        )
                        permissionRevision++
                        showSetAllSheet = false
                    },
                )
                PermissionChoiceRow(
                    title = "Block",
                    subtitle = "Hide and block all tools in this connector from NOVA.",
                    selected = currentAggregate == "Block",
                    onClick = {
                        NovaMcpRegistry.setServerPermission(
                            selectedServer.endpoint,
                            NovaMcpRegistry.Permission.BLOCKED,
                            context,
                        )
                        permissionRevision++
                        showSetAllSheet = false
                    },
                )
                Spacer(Modifier.height(12.dp))
            }
        }
    }

    inspectingTool?.let { tool ->
        val currentPermission = NovaMcpRegistry.permission(tool.exposedName)
        ModalBottomSheet(
            onDismissRequest = { inspectingTool = null },
            containerColor = NovaSurface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = tool.displayTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "Tool ID: ${tool.remoteName}" + if (tool.category.isNotBlank()) " • ${tool.category}" else "",
                    style = MaterialTheme.typography.labelMedium,
                    color = NovaCyanAccent,
                )
                if (tool.description.isNotBlank()) {
                    Text(
                        text = tool.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                HorizontalDivider(color = NovaOutline.copy(alpha = 0.45f))
                PermissionChoiceRow(
                    title = "Always",
                    subtitle = "Allow NOVA to execute this tool automatically.",
                    selected = currentPermission == NovaMcpRegistry.Permission.ALWAYS_ALLOW,
                    onClick = {
                        NovaMcpRegistry.setPermission(tool.exposedName, NovaMcpRegistry.Permission.ALWAYS_ALLOW, context)
                        permissionRevision++
                        inspectingTool = null
                    },
                )
                PermissionChoiceRow(
                    title = "Ask",
                    subtitle = "Require permission before execution.",
                    selected = currentPermission == NovaMcpRegistry.Permission.NEEDS_APPROVAL,
                    onClick = {
                        NovaMcpRegistry.setPermission(tool.exposedName, NovaMcpRegistry.Permission.NEEDS_APPROVAL, context)
                        permissionRevision++
                        inspectingTool = null
                    },
                )
                PermissionChoiceRow(
                    title = "Block",
                    subtitle = "Disable and hide this tool from NOVA.",
                    selected = currentPermission == NovaMcpRegistry.Permission.BLOCKED,
                    onClick = {
                        NovaMcpRegistry.setPermission(tool.exposedName, NovaMcpRegistry.Permission.BLOCKED, context)
                        permissionRevision++
                        inspectingTool = null
                    },
                )
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun DevicePermissionRowCard(
    icon: ImageVector,
    title: String,
    description: String,
    testTag: String,
    onOpenSettings: () -> Unit,
) {
    Surface(
        onClick = onOpenSettings,
        color = NovaSurface,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, NovaOutline.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(22.dp),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = "Open system settings for $title",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun ConnectorDetailView(
    server: NovaMcpRegistry.Server,
    tools: List<NovaMcpRegistry.RegisteredTool>,
    aggregatePermissionLabel: String,
    isBusy: Boolean,
    statusMessage: String?,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onCopyUrl: () -> Unit,
    onOpenSetAll: () -> Unit,
    onToolClick: (NovaMcpRegistry.RegisteredTool) -> Unit,
    onDisconnect: (() -> Unit)?,
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(NovaObsidian, NovaAbyss))),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Detail Top Header (Back arrow + Name & Subtitle + Refresh button)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("connector_detail_back"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back to Connectors",
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = server.name,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (server.isBuiltIn) "Built-in" else "Custom",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(
                    onClick = onRefresh,
                    enabled = !isBusy,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("connector_refresh_button"),
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Refresh connector tools",
                        )
                    }
                }
            }
        }

        // Verification Notice Banner
        item {
            if (!server.verified) {
                Surface(
                    color = WarningBannerBg,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, WarningBannerTint.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = WarningBannerTint,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = "This connector isn't verified by NOVA",
                            style = MaterialTheme.typography.bodyMedium,
                            color = WarningBannerTint,
                        )
                    }
                }
            } else {
                Surface(
                    color = NovaEmerald.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, NovaEmerald.copy(alpha = 0.3f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VerifiedUser,
                            contentDescription = null,
                            tint = NovaEmerald,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = "Verified built-in NOVA connector (${tools.size} tools unified in MCP)",
                            style = MaterialTheme.typography.bodySmall,
                            color = NovaEmerald,
                        )
                    }
                }
            }
        }

        // Connector URL Card with Copy button
        item {
            Surface(
                color = NovaSurface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, NovaOutline.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "Connector URL",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = server.endpoint,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(
                        onClick = onCopyUrl,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("copy_connector_url"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = "Copy connector URL",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }

        // Set all tools Card
        item {
            Surface(
                onClick = onOpenSetAll,
                color = NovaSurface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, NovaOutline.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("set_all_tools_row"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Set all tools",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Medium,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = aggregatePermissionLabel,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = "Change permission for all tools",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }

        if (!statusMessage.isNullOrBlank()) {
            item {
                Text(
                    text = statusMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = NovaCyanAccent,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        }

        // Tool Cards (matching the vertical list in the screenshot)
        items(tools, key = { it.exposedName }) { tool ->
            val permission = NovaMcpRegistry.permission(tool.exposedName)
            val (permLabel, permColor) = when (permission) {
                NovaMcpRegistry.Permission.ALWAYS_ALLOW -> "Always" to PermissionAccent
                NovaMcpRegistry.Permission.NEEDS_APPROVAL -> "Ask" to NovaAmber
                NovaMcpRegistry.Permission.BLOCKED -> "Block" to NovaRoseError
            }
            Surface(
                onClick = { onToolClick(tool) },
                color = NovaSurface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, NovaOutline.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("mcp_tool_card_${tool.exposedName}"),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Surface(
                            color = if (server.isBuiltIn) NovaVioletBright.copy(alpha = 0.16f) else Color.White,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.size(34.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (server.isBuiltIn) Icons.Rounded.AutoAwesome else Icons.Rounded.Hub,
                                    contentDescription = null,
                                    tint = if (server.isBuiltIn) NovaVioletBright else NovaObsidian,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = tool.displayTitle,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = tool.remoteName,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = permLabel,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = permColor,
                        )
                        Spacer(Modifier.width(2.dp))
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = "Change tool permission",
                            tint = permColor,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }

        if (onDisconnect != null) {
            item {
                Spacer(Modifier.height(4.dp))
                OutlinedButton(
                    onClick = onDisconnect,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("disconnect_connector_button"),
                    shape = RoundedCornerShape(99.dp),
                ) {
                    Text("Disconnect connector", color = NovaRoseError)
                }
            }
        }
    }
}

@Composable
private fun PermissionChoiceRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        color = if (selected) NovaSurfaceElevated else NovaObsidian.copy(alpha = 0.45f),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, if (selected) PermissionAccent else NovaOutline.copy(alpha = 0.4f)),
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            RadioButton(selected = selected, onClick = null)
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "Selected",
                    tint = PermissionAccent,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}
