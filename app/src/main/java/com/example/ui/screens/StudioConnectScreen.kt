package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.VideogameAsset
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.DEFAULT_NOVA_BACKEND_URL
import com.example.data.model.NovaAuditLog
import com.example.data.model.NovaMessage
import com.example.data.model.NovaProject
import com.example.data.remote.RobloxAccountLink
import com.example.data.remote.RobloxOAuthHelper
import com.example.data.templates.NovaEcosystemAssets
import com.example.ui.BackendState
import com.example.ui.UiState
import com.example.ui.components.DestructiveConfirmationDialog
import com.example.ui.components.NovaCodeViewer
import com.example.ui.components.NovaDeckPanel
import com.example.ui.components.NovaErrorBanner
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
import com.example.ui.theme.NovaSurface
import com.example.ui.theme.NovaSurfaceElevated
import com.example.ui.theme.NovaTextPrimary
import com.example.ui.theme.NovaTextSecondary
import com.example.ui.theme.NovaVioletBright
import com.example.ui.theme.NovaVioletDeep
import com.example.ui.theme.NovaVioletPrimary
import kotlinx.coroutines.delay

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudioConnectScreen(
    activeProject: NovaProject?,
    backendState: BackendState,
    robloxLink: RobloxAccountLink = RobloxAccountLink(),
    isConnectingRoblox: Boolean = false,
    studioAnalysisState: UiState<String>? = null,
    chatHistory: List<NovaMessage> = emptyList(),
    auditLogs: List<NovaAuditLog> = emptyList(),
    onRefreshTelemetry: () -> Unit,
    onSyncWorkspace: () -> Unit,
    onAnalyzeStudioOps: () -> Unit = {},
    onStartRobloxOAuth: (redirectUri: String, placeIdHint: String) -> Unit = { _, _ -> },
    onCompleteRobloxOAuthCallback: (String) -> Unit = {},
    onConnectRoblox: (username: String, placeId: String) -> Unit = { _, _ -> },
    onDisconnectRoblox: () -> Unit = {},
    onTestStudioConnection: () -> Unit = {},
    onToggleAutoReconnect: (Boolean) -> Unit,
    onExecuteOperation: (action: String, targetPath: String, name: String, className: String, payload: String) -> Unit,
    onSendChatPrompt: ((String) -> Unit)? = null,
) {
    var activeTab by remember { mutableIntStateOf(0) } // 0=LINK, 1=DISPATCH, 2=PLUGIN, 3=LUA
    val actions = listOf(
        "create_or_update_script",
        "create_instance",
        "set_properties",
        "delete_instance",
    )
    var selectedAction by remember { mutableStateOf("create_or_update_script") }
    var targetPath by remember { mutableStateOf("ServerScriptService") }
    var instanceName by remember { mutableStateOf("GuardianEggController") }
    var className by remember { mutableStateOf("Script") }
    var payloadText by remember {
        mutableStateOf(
            """
            -- NOVA CONNECT generated Luau server system
            local ReplicatedStorage = game:GetService("ReplicatedStorage")
            local Workspace = game:GetService("Workspace")
            print("Guardian & Egg Spawn Controller active")
            """.trimIndent()
        )
    }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    if (showDeleteConfirm) {
        DestructiveConfirmationDialog(
            title = "Confirm Studio Deletion",
            description = "This dispatches 'delete_instance' for '$targetPath.$instanceName' through NOVA CONNECT.",
            confirmLabel = "Confirm Delete",
            onConfirm = {
                showDeleteConfirm = false
                onExecuteOperation(selectedAction, targetPath, instanceName, className, payloadText)
            },
            onDismiss = { showDeleteConfirm = false },
        )
    }

    val clipboard = LocalClipboardManager.current
    var robloxUsernameInput by remember(robloxLink.username) { mutableStateOf(robloxLink.username) }
    var robloxPlaceIdInput by remember(robloxLink.placeId) { mutableStateOf(robloxLink.placeId) }
    var selectedRedirectUri by remember { mutableStateOf(RobloxOAuthHelper.ROBLOX_DEFAULT_REDIRECT_URI) }
    var showAdvancedRobloxOptions by remember { mutableStateOf(false) }
    var manualCallbackInput by remember { mutableStateOf("") }
    var copiedRedirectUri by remember { mutableStateOf(false) }

    LaunchedEffect(copiedRedirectUri) {
        if (copiedRedirectUri) {
            delay(1800)
            copiedRedirectUri = false
        }
    }

    LaunchedEffect(backendState.autoReconnect, activeProject?.backendUrl) {
        if (backendState.autoReconnect) {
            while (true) {
                delay(10_000L)
                onRefreshTelemetry()
            }
        }
    }

    val backendUrl = activeProject?.backendUrl?.ifBlank { DEFAULT_NOVA_BACKEND_URL } ?: DEFAULT_NOVA_BACKEND_URL
    val pluginSource = remember(backendUrl) {
        NovaEcosystemAssets.robloxStudioPluginSource(backendUrl)
    }
    val bridgeOnline = backendState.manifest?.reachable == true
    val studioOnline = backendState.status?.connected == true
    val queueCount = backendState.pullResult?.operationsCount ?: 0

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NovaAbyss)
            .novaBlueprintGrid(),
    ) {
        // 3-Node Live Pipeline Schematic + Sub-Tab Switcher
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(NovaObsidian.copy(alpha = 0.94f))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Surface(
                color = NovaSurface,
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, NovaOutline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    PipelineNode(Icons.Rounded.PhoneAndroid, "CLIENT", "OK", NovaEmerald)
                    PipelineConnector(active = bridgeOnline)
                    PipelineNode(
                        Icons.Rounded.Router,
                        "BRIDGE",
                        if (bridgeOnline) "Q:$queueCount" else "IDLE",
                        if (bridgeOnline) NovaCyanAccent else NovaAmber,
                    )
                    PipelineConnector(active = studioOnline)
                    PipelineNode(
                        Icons.Rounded.VideogameAsset,
                        "STUDIO",
                        if (studioOnline) "LIVE" else "WAIT",
                        if (studioOnline) NovaEmerald else NovaAmber,
                    )
                }
            }

            NovaSegmentedBar(
                tabs = listOf("LINK", "DISPATCH", "PLUGIN", "LUA"),
                selectedIndex = activeTab,
                onSelect = { activeTab = it },
                tagPrefix = "studio_tab",
            )
        }
        HorizontalDivider(color = NovaOutlineSubtle)

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (activeTab) {
                0 -> {
                    item {
                        NovaDeckPanel(
                            accentColor = if (robloxLink.isConnected) NovaEmerald else NovaVioletPrimary,
                            borderColor = if (robloxLink.isConnected) NovaEmerald.copy(alpha = 0.5f) else NovaOutline,
                            modifier = Modifier.testTag("roblox_bridge_card"),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("// ROBLOX OAUTH 2.0 PKCE", style = MaterialTheme.typography.labelSmall, color = NovaCyanAccent)
                                    Text(
                                        text = if (robloxLink.isConnected) "@${robloxLink.username}" else "Connect Creator Account",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = NovaTextPrimary,
                                    )
                                    Text(
                                        text = "CLIENT ${RobloxOAuthHelper.ROBLOX_OAUTH_CLIENT_ID}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = NovaTextSecondary,
                                    )
                                }
                                NovaStatusBadge(
                                    label = if (robloxLink.isConnected) "LINKED" else "OFFLINE",
                                    dotColor = if (robloxLink.isConnected) NovaEmerald else NovaAmber,
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                FilterChip(
                                    selected = selectedRedirectUri == RobloxOAuthHelper.ROBLOX_REDIRECT_URI_APP,
                                    onClick = { selectedRedirectUri = RobloxOAuthHelper.ROBLOX_REDIRECT_URI_APP },
                                    label = { Text("novaai://", style = MaterialTheme.typography.labelSmall) },
                                    shape = RoundedCornerShape(5.dp),
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = NovaVioletDeep,
                                        selectedLabelColor = NovaCyanAccent,
                                    ),
                                    modifier = Modifier.testTag("roblox_redirect_app_chip"),
                                )
                                FilterChip(
                                    selected = selectedRedirectUri == RobloxOAuthHelper.ROBLOX_REDIRECT_URI_WEB,
                                    onClick = { selectedRedirectUri = RobloxOAuthHelper.ROBLOX_REDIRECT_URI_WEB },
                                    label = { Text("WEB CALLBACK", style = MaterialTheme.typography.labelSmall) },
                                    shape = RoundedCornerShape(5.dp),
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = NovaVioletDeep,
                                        selectedLabelColor = NovaCyanAccent,
                                    ),
                                    modifier = Modifier.testTag("roblox_redirect_web_chip"),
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
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("REDIRECT URI", style = MaterialTheme.typography.labelSmall, color = NovaTextSecondary)
                                        Text(
                                            text = selectedRedirectUri,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = NovaCyanAccent,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            runCatching { clipboard.setText(AnnotatedString(selectedRedirectUri)) }
                                                .onSuccess { copiedRedirectUri = true }
                                        },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("copy_roblox_redirect_uri"),
                                    ) {
                                        Icon(
                                            imageVector = if (copiedRedirectUri) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                                            contentDescription = "Copy redirect URI",
                                            tint = if (copiedRedirectUri) NovaEmerald else NovaTextSecondary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = robloxPlaceIdInput,
                                onValueChange = { robloxPlaceIdInput = it },
                                label = { Text("Target Place ID (Optional)") },
                                placeholder = { Text("e.g. 1818") },
                                singleLine = true,
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("roblox_place_id_input"),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = NovaObsidian,
                                    unfocusedContainerColor = NovaObsidian,
                                    focusedBorderColor = NovaCyanAccent,
                                ),
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Button(
                                    onClick = { onStartRobloxOAuth(selectedRedirectUri, robloxPlaceIdInput) },
                                    enabled = !isConnectingRoblox,
                                    shape = RoundedCornerShape(6.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = NovaVioletPrimary, contentColor = NovaOnViolet),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("authorize_roblox_oauth_button"),
                                ) {
                                    if (isConnectingRoblox) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), color = NovaOnViolet, strokeWidth = 2.dp)
                                        Spacer(Modifier.width(8.dp))
                                        Text("LINKING...", style = MaterialTheme.typography.labelLarge)
                                    } else {
                                        Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            if (robloxLink.isConnected) "RE-AUTHORIZE" else "AUTHORIZE ROBLOX",
                                            style = MaterialTheme.typography.labelLarge,
                                        )
                                    }
                                }
                                if (robloxLink.isConnected) {
                                    OutlinedButton(
                                        onClick = onDisconnectRoblox,
                                        shape = RoundedCornerShape(6.dp),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("disconnect_roblox_button"),
                                    ) {
                                        Icon(Icons.Rounded.LinkOff, contentDescription = "Disconnect Roblox")
                                    }
                                }
                            }

                            if (robloxLink.isConnected && robloxLink.universeName.isNotBlank()) {
                                Text(
                                    text = "PLACE: ${robloxLink.universeName} (#${robloxLink.placeId})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = NovaEmerald,
                                )
                            }

                            TextButton(
                                onClick = { showAdvancedRobloxOptions = !showAdvancedRobloxOptions },
                                modifier = Modifier.testTag("toggle_roblox_fallback_button"),
                            ) {
                                Icon(
                                    imageVector = if (showAdvancedRobloxOptions) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("MANUAL CALLBACK / USERNAME", style = MaterialTheme.typography.labelSmall, color = NovaCyanAccent)
                            }

                            if (showAdvancedRobloxOptions) {
                                OutlinedTextField(
                                    value = manualCallbackInput,
                                    onValueChange = { manualCallbackInput = it },
                                    label = { Text("Callback URL or Code") },
                                    placeholder = { Text("novaai://oauth/roblox?code=...") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(6.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("roblox_manual_callback_input"),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = NovaObsidian,
                                        unfocusedContainerColor = NovaObsidian,
                                    ),
                                )
                                OutlinedButton(
                                    onClick = {
                                        val value = manualCallbackInput.trim()
                                        if (value.isNotEmpty()) {
                                            onCompleteRobloxOAuthCallback(value)
                                            manualCallbackInput = ""
                                        }
                                    },
                                    enabled = manualCallbackInput.isNotBlank() && !isConnectingRoblox,
                                    shape = RoundedCornerShape(6.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("submit_manual_callback_button"),
                                ) {
                                    Text("COMPLETE CALLBACK", style = MaterialTheme.typography.labelLarge)
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = robloxUsernameInput,
                                        onValueChange = { robloxUsernameInput = it },
                                        label = { Text("Username") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(6.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("roblox_username_input"),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedContainerColor = NovaObsidian,
                                            unfocusedContainerColor = NovaObsidian,
                                        ),
                                    )
                                    OutlinedButton(
                                        onClick = { onConnectRoblox(robloxUsernameInput, robloxPlaceIdInput) },
                                        enabled = robloxUsernameInput.isNotBlank() && !isConnectingRoblox,
                                        shape = RoundedCornerShape(6.dp),
                                        modifier = Modifier
                                            .height(56.dp)
                                            .testTag("connect_roblox_button"),
                                    ) {
                                        Text("VERIFY", style = MaterialTheme.typography.labelLarge)
                                    }
                                }
                            }

                            OutlinedButton(
                                onClick = onTestStudioConnection,
                                enabled = !backendState.isRefreshing,
                                shape = RoundedCornerShape(6.dp),
                                border = BorderStroke(1.dp, NovaCyanAccent.copy(alpha = 0.5f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("test_studio_connection_button"),
                            ) {
                                Icon(Icons.Rounded.Link, contentDescription = null, tint = NovaCyanAccent, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("TEST & PAIR BRIDGE", style = MaterialTheme.typography.labelLarge, color = NovaCyanAccent)
                            }
                        }
                    }

                    item {
                        NovaDeckPanel(accentColor = NovaCyanAccent, borderColor = NovaOutline) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("// BRIDGE TELEMETRY", style = MaterialTheme.typography.labelSmall, color = NovaCyanAccent)
                                    Text("NOVA CONNECT Status", style = MaterialTheme.typography.titleMedium)
                                }
                                IconButton(
                                    onClick = onRefreshTelemetry,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("refresh_studio_status_button"),
                                ) {
                                    if (backendState.isRefreshing) {
                                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = NovaCyanAccent)
                                    } else {
                                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh telemetry", tint = NovaTextPrimary)
                                    }
                                }
                            }

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                val manifest = backendState.manifest
                                NovaStatusBadge(
                                    label = if (manifest?.reachable == true) "${manifest.engine} v${manifest.version}" else "CHECKING",
                                    dotColor = if (manifest?.reachable == true) NovaEmerald else NovaAmber,
                                )
                                NovaStatusBadge(
                                    label = if (studioOnline) "STUDIO: ${backendState.status?.placeName}" else "POLLING IDLE",
                                    dotColor = if (studioOnline) NovaCyanAccent else NovaAmber,
                                )
                                NovaStatusBadge(label = "QUEUE: $queueCount", dotColor = NovaVioletBright)
                            }

                            backendState.error?.let { NovaErrorBanner(message = it) }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("AUTO-RECONNECT", style = MaterialTheme.typography.labelMedium, color = NovaTextPrimary)
                                    Text("Poll plugin heartbeat every 10s", style = MaterialTheme.typography.bodySmall, color = NovaTextSecondary)
                                }
                                Switch(
                                    checked = backendState.autoReconnect,
                                    onCheckedChange = onToggleAutoReconnect,
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = NovaObsidian,
                                        checkedTrackColor = NovaCyanAccent,
                                    ),
                                    modifier = Modifier.testTag("auto_reconnect_switch"),
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                OutlinedButton(
                                    onClick = onSyncWorkspace,
                                    shape = RoundedCornerShape(6.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("sync_workspace_button"),
                                ) {
                                    Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("SYNC", style = MaterialTheme.typography.labelLarge)
                                }
                                Button(
                                    onClick = onAnalyzeStudioOps,
                                    enabled = studioAnalysisState !is UiState.Loading,
                                    shape = RoundedCornerShape(6.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = NovaVioletPrimary, contentColor = NovaOnViolet),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("analyze_studio_ops_button"),
                                ) {
                                    if (studioAnalysisState is UiState.Loading) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), color = NovaOnViolet, strokeWidth = 2.dp)
                                    } else {
                                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("AUDIT OPS", style = MaterialTheme.typography.labelLarge)
                                    }
                                }
                            }

                            when (studioAnalysisState) {
                                is UiState.Success -> {
                                    Surface(
                                        color = NovaObsidian,
                                        shape = RoundedCornerShape(6.dp),
                                        border = BorderStroke(1.dp, NovaCyanAccent.copy(alpha = 0.4f)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("studio_analysis_result_card"),
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Text("// STUDIO AUDIT", style = MaterialTheme.typography.labelSmall, color = NovaCyanAccent)
                                            Text(studioAnalysisState.data, style = MaterialTheme.typography.bodySmall, color = NovaTextPrimary)
                                        }
                                    }
                                }
                                is UiState.Error -> NovaErrorBanner(message = studioAnalysisState.message)
                                else -> Unit
                            }
                        }
                    }
                }

                1 -> {
                    item {
                        NovaDeckPanel(accentColor = NovaVioletPrimary, borderColor = NovaOutline) {
                            Text("// DIRECT OPERATION DISPATCH", style = MaterialTheme.typography.labelSmall, color = NovaVioletBright)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                AssistChip(
                                    onClick = {
                                        selectedAction = "create_instance"
                                        targetPath = "Workspace"
                                        instanceName = "GuardianIsland"
                                        className = "Part"
                                        payloadText = """{"Size":[160,10,160],"Position":[0,5,0],"Anchored":true,"Material":"Grass"}"""
                                    },
                                    label = { Text("ISLAND", style = MaterialTheme.typography.labelSmall) },
                                    shape = RoundedCornerShape(5.dp),
                                )
                                AssistChip(
                                    onClick = {
                                        selectedAction = "create_or_update_script"
                                        targetPath = "ServerScriptService"
                                        instanceName = "EggSpawnSystem"
                                        className = "Script"
                                        payloadText = """
                                            -- NOVA CONNECT Egg Spawn System
                                            local Workspace = game:GetService("Workspace")
                                            local eggFolder = Workspace:FindFirstChild("EggSpawns") or Instance.new("Folder", Workspace)
                                            eggFolder.Name = "EggSpawns"
                                        """.trimIndent()
                                    },
                                    label = { Text("EGG SPAWN", style = MaterialTheme.typography.labelSmall) },
                                    shape = RoundedCornerShape(5.dp),
                                )
                                AssistChip(
                                    onClick = {
                                        selectedAction = "create_instance"
                                        targetPath = "StarterGui"
                                        instanceName = "NovaShopGui"
                                        className = "ScreenGui"
                                        payloadText = """{"ResetOnSpawn":false,"Enabled":true}"""
                                    },
                                    label = { Text("SHOP GUI", style = MaterialTheme.typography.labelSmall) },
                                    shape = RoundedCornerShape(5.dp),
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                actions.forEach { action ->
                                    FilterChip(
                                        selected = selectedAction == action,
                                        onClick = { selectedAction = action },
                                        label = { Text(action, style = MaterialTheme.typography.labelSmall) },
                                        shape = RoundedCornerShape(5.dp),
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = NovaVioletDeep,
                                            selectedLabelColor = NovaCyanAccent,
                                        ),
                                        modifier = Modifier.testTag("studio_action_$action"),
                                    )
                                }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = targetPath,
                                    onValueChange = { targetPath = it },
                                    label = { Text("Target Path") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(6.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("studio_target_path_input"),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = NovaObsidian,
                                        unfocusedContainerColor = NovaObsidian,
                                    ),
                                )
                                OutlinedTextField(
                                    value = instanceName,
                                    onValueChange = { instanceName = it },
                                    label = { Text("Name") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(6.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("studio_instance_name_input"),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = NovaObsidian,
                                        unfocusedContainerColor = NovaObsidian,
                                    ),
                                )
                            }

                            OutlinedTextField(
                                value = className,
                                onValueChange = { className = it },
                                label = { Text("Roblox ClassName") },
                                singleLine = true,
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("studio_class_name_input"),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = NovaObsidian,
                                    unfocusedContainerColor = NovaObsidian,
                                ),
                            )

                            OutlinedTextField(
                                value = payloadText,
                                onValueChange = { payloadText = it },
                                label = { Text("Luau Source or JSON Properties") },
                                minLines = 5,
                                maxLines = 10,
                                shape = RoundedCornerShape(6.dp),
                                textStyle = MaterialTheme.typography.labelMedium,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("studio_payload_input"),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = NovaObsidian,
                                    unfocusedContainerColor = NovaObsidian,
                                ),
                            )

                            Button(
                                onClick = {
                                    if (selectedAction == "delete_instance") showDeleteConfirm = true
                                    else onExecuteOperation(selectedAction, targetPath, instanceName, className, payloadText)
                                },
                                enabled = targetPath.isNotBlank() && instanceName.isNotBlank() && !backendState.isRefreshing,
                                shape = RoundedCornerShape(6.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = NovaVioletPrimary, contentColor = NovaOnViolet),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("dispatch_studio_operation_button"),
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("DISPATCH OPERATION", style = MaterialTheme.typography.labelLarge)
                            }

                            backendState.lastDispatch?.let { dispatch ->
                                NovaCodeViewer(
                                    title = "Response HTTP ${dispatch.httpCode}",
                                    language = "json",
                                    code = dispatch.rawJson,
                                    copyTag = "copy_studio_response",
                                )
                            }
                        }
                    }
                }

                2 -> {
                    item {
                        NovaStudioPluginPreviewCard(
                            activeProject = activeProject,
                            backendState = backendState,
                            chatHistory = chatHistory,
                            auditLogs = auditLogs,
                            onTestStudioConnection = onTestStudioConnection,
                            onRefreshTelemetry = onRefreshTelemetry,
                            onSyncWorkspace = onSyncWorkspace,
                            onToggleAutoReconnect = onToggleAutoReconnect,
                            onExecuteOperation = onExecuteOperation,
                            onSendChatPrompt = onSendChatPrompt,
                        )
                    }
                }

                3 -> {
                    item {
                        NovaDeckPanel(accentColor = NovaCyanAccent, borderColor = NovaOutline) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Rounded.Code, contentDescription = null, tint = NovaCyanAccent, modifier = Modifier.size(18.dp))
                                Text("NOVA_CONNECT.server.lua (v2.0.0)", style = MaterialTheme.typography.labelLarge, color = NovaTextPrimary)
                            }
                            Text(
                                text = "01  Roblox Studio → Plugins → Plugins Folder\n02  Save script as NOVA_CONNECT.server.lua (or build roblox-plugin/ with Rojo)\n03  Enable Allow HTTP Requests in Game Settings → Security\n04  Open CFG, enter HTTPS endpoint & Bearer token, then Save & Verify",
                                style = MaterialTheme.typography.labelSmall,
                                color = NovaTextSecondary,
                            )
                            NovaCodeViewer(
                                title = "NOVA_CONNECT.server.lua • v2.0.0",
                                language = "luau",
                                code = pluginSource,
                                copyTag = "copy_studio_plugin_source",
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PipelineNode(
    icon: ImageVector,
    label: String,
    state: String,
    accent: Color,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Surface(
            color = accent.copy(alpha = 0.12f),
            shape = RoundedCornerShape(6.dp),
            border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
            modifier = Modifier.size(32.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(imageVector = icon, contentDescription = label, tint = accent, modifier = Modifier.size(17.dp))
            }
        }
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = NovaTextPrimary)
        Text(text = state, style = MaterialTheme.typography.labelSmall, color = accent)
    }
}

@Composable
private fun PipelineConnector(active: Boolean) {
    Box(
        modifier = Modifier
            .width(34.dp)
            .height(2.dp)
            .background(if (active) NovaEmerald else NovaOutline),
    )
}
