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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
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
import com.example.ui.components.NovaStatusBadge
import com.example.ui.theme.NovaAbyss
import com.example.ui.theme.NovaAmber
import com.example.ui.theme.NovaCyanAccent
import com.example.ui.theme.NovaEmerald
import com.example.ui.theme.NovaObsidian
import com.example.ui.theme.NovaOutline
import com.example.ui.theme.NovaRoseError
import com.example.ui.theme.NovaSurface
import com.example.ui.theme.NovaSurfaceElevated
import com.example.ui.theme.NovaVioletBright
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
            description = "This dispatches 'delete_instance' for '$targetPath.$instanceName' through NOVA CONNECT. Only confirmed operations execute via ChangeHistoryService.",
            confirmLabel = "Confirm Delete",
            onConfirm = {
                showDeleteConfirm = false
                onExecuteOperation(selectedAction, targetPath, instanceName, className, payloadText)
            },
            onDismiss = { showDeleteConfirm = false },
        )
    }

    val clipboard = LocalClipboardManager.current
    var robloxUsernameInput by remember(robloxLink.username) {
        mutableStateOf(robloxLink.username)
    }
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

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(NovaObsidian, NovaAbyss))),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // 1. Official Roblox OAuth 2.0 PKCE + Studio Bridge
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = NovaSurface),
                border = BorderStroke(1.dp, if (robloxLink.isConnected) NovaEmerald.copy(alpha = 0.55f) else NovaOutline),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("roblox_bridge_card"),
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = if (robloxLink.isConnected) NovaEmerald else NovaVioletBright,
                                modifier = Modifier.size(38.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (robloxLink.isConnected) Icons.Rounded.VerifiedUser else Icons.Rounded.Link,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(19.dp),
                                    )
                                }
                            }
                            Column {
                                Text(
                                    text = "Roblox OAuth Connection",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = if (robloxLink.isConnected) {
                                        "Connected as @${robloxLink.username} (ID ${robloxLink.robloxUserId})"
                                    } else {
                                        "OAuth 2.0 PKCE • Client ID ${RobloxOAuthHelper.ROBLOX_OAUTH_CLIENT_ID}"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (robloxLink.isConnected) NovaEmerald else NovaCyanAccent,
                                )
                            }
                        }

                        if (robloxLink.isConnected) {
                            NovaStatusBadge(
                                label = if (robloxLink.authMethod == "ROBLOX_OAUTH_PKCE") "OAuth Verified" else "Linked",
                                dotColor = NovaEmerald,
                            )
                        }
                    }

                    Text(
                        text = "Authorize directly on Roblox using official OAuth 2.0 PKCE (Client ID ${RobloxOAuthHelper.ROBLOX_OAUTH_CLIENT_ID}) to bind your creator identity and Studio workspace.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FilterChip(
                            selected = selectedRedirectUri == RobloxOAuthHelper.ROBLOX_REDIRECT_URI_APP,
                            onClick = { selectedRedirectUri = RobloxOAuthHelper.ROBLOX_REDIRECT_URI_APP },
                            label = { Text("App Link (novaai://)") },
                            modifier = Modifier.testTag("roblox_redirect_app_chip"),
                        )
                        FilterChip(
                            selected = selectedRedirectUri == RobloxOAuthHelper.ROBLOX_REDIRECT_URI_WEB,
                            onClick = { selectedRedirectUri = RobloxOAuthHelper.ROBLOX_REDIRECT_URI_WEB },
                            label = { Text("Web Callback (GitHub Pages)") },
                            modifier = Modifier.testTag("roblox_redirect_web_chip"),
                        )
                    }

                    Surface(
                        color = NovaObsidian,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, NovaOutline.copy(alpha = 0.6f)),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Redirect URI (register in Roblox Creator Dashboard)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = selectedRedirectUri,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = NovaCyanAccent,
                                )
                            }
                            IconButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(selectedRedirectUri))
                                    copiedRedirectUri = true
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("copy_roblox_redirect_uri"),
                            ) {
                                Icon(
                                    imageVector = if (copiedRedirectUri) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                                    contentDescription = "Copy Roblox OAuth redirect URI",
                                    tint = if (copiedRedirectUri) NovaEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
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
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("roblox_place_id_input"),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = NovaObsidian,
                            unfocusedContainerColor = NovaObsidian,
                        ),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = { onStartRobloxOAuth(selectedRedirectUri, robloxPlaceIdInput) },
                            enabled = !isConnectingRoblox,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("authorize_roblox_oauth_button"),
                            shape = RoundedCornerShape(99.dp),
                        ) {
                            if (isConnectingRoblox) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp,
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Connecting...")
                            } else {
                                Icon(Icons.Rounded.OpenInNew, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text(if (robloxLink.isConnected) "Re-Authorize Roblox" else "Authorize with Roblox")
                            }
                        }

                        if (robloxLink.isConnected) {
                            OutlinedButton(
                                onClick = onDisconnectRoblox,
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("disconnect_roblox_button"),
                                shape = RoundedCornerShape(99.dp),
                            ) {
                                Icon(Icons.Rounded.LinkOff, contentDescription = "Disconnect Roblox account")
                            }
                        }
                    }

                    if (robloxLink.isConnected && robloxLink.universeName.isNotBlank()) {
                        Text(
                            text = "Linked Experience: ${robloxLink.universeName} (Place #${robloxLink.placeId})",
                            style = MaterialTheme.typography.labelMedium,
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
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Paste Callback URL or Quick Username Lookup")
                    }

                    if (showAdvancedRobloxOptions) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = manualCallbackInput,
                                onValueChange = { manualCallbackInput = it },
                                label = { Text("Paste Redirect Callback URL or Code") },
                                placeholder = { Text("novaai://oauth/roblox?code=...") },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("roblox_manual_callback_input"),
                                singleLine = true,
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
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("submit_manual_callback_button"),
                                shape = RoundedCornerShape(99.dp),
                            ) {
                                Text("Complete OAuth from Callback")
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = robloxUsernameInput,
                                    onValueChange = { robloxUsernameInput = it },
                                    label = { Text("Username Lookup Fallback") },
                                    placeholder = { Text("e.g. ZitroLee") },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("roblox_username_input"),
                                    singleLine = true,
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = NovaObsidian,
                                        unfocusedContainerColor = NovaObsidian,
                                    ),
                                )
                                OutlinedButton(
                                    onClick = { onConnectRoblox(robloxUsernameInput, robloxPlaceIdInput) },
                                    enabled = robloxUsernameInput.isNotBlank() && !isConnectingRoblox,
                                    modifier = Modifier
                                        .height(56.dp)
                                        .testTag("connect_roblox_button"),
                                ) {
                                    Text("Verify")
                                }
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = onTestStudioConnection,
                        enabled = !backendState.isRefreshing,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("test_studio_connection_button"),
                        shape = RoundedCornerShape(99.dp),
                    ) {
                        Icon(Icons.Rounded.Sync, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Test & Pair Studio Plugin Connection")
                    }
                }
            }
        }

        // Live Backend & Studio Status Card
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
                        Column(modifier = Modifier.weight(1f)) {
                            Text("NOVA CONNECT", style = MaterialTheme.typography.headlineSmall)
                            Text(
                                text = "Exclusive Roblox Studio Plugin Bridge (non-Studio uses MCP)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(
                            onClick = onRefreshTelemetry,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("refresh_studio_status_button"),
                        ) {
                            if (backendState.isRefreshing) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Rounded.Refresh, contentDescription = "Refresh backend manifest and status")
                            }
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
                                "Backend Checking..."
                            },
                            dotColor = if (manifest?.reachable == true) NovaEmerald else NovaAmber,
                        )
                        val studioStatus = backendState.status
                        val studioConnected = studioStatus?.connected == true
                        NovaStatusBadge(
                            label = if (studioConnected) {
                                "Studio: ${studioStatus.placeName}"
                            } else {
                                "Studio Polling Idle"
                            },
                            dotColor = if (studioConnected) NovaCyanAccent else NovaAmber,
                        )
                        NovaStatusBadge(
                            label = "Queue: ${backendState.pullResult?.operationsCount ?: 0}",
                            dotColor = NovaVioletBright,
                        )
                    }

                    val manifestActions = backendState.manifest?.supportedActions.orEmpty()
                    if (manifestActions.isNotEmpty()) {
                        Text(
                            text = "Manifest Actions: ${manifestActions.joinToString(", ")}",
                            style = MaterialTheme.typography.labelSmall,
                            color = NovaCyanAccent,
                        )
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
                                modifier = Modifier.padding(10.dp),
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Automatic Reconnection", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Keep Studio plugin heartbeats & pull loop resilient",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = backendState.autoReconnect,
                            onCheckedChange = onToggleAutoReconnect,
                            modifier = Modifier.testTag("auto_reconnect_switch"),
                        )
                    }

                    OutlinedButton(
                        onClick = onSyncWorkspace,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("sync_workspace_button"),
                    ) {
                        Icon(Icons.Rounded.Sync, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Sync Project Context to Backend")
                    }

                    Button(
                        onClick = onAnalyzeStudioOps,
                        enabled = studioAnalysisState !is UiState.Loading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("analyze_studio_ops_button"),
                    ) {
                        if (studioAnalysisState is UiState.Loading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Analyzing Studio Operations...")
                        } else {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Analyze All Studio Operations")
                        }
                    }

                    when (studioAnalysisState) {
                        is UiState.Success -> {
                            Surface(
                                color = NovaSurfaceElevated,
                                shape = MaterialTheme.shapes.medium,
                                border = BorderStroke(1.dp, NovaCyanAccent.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("studio_analysis_result_card"),
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = "NOVA Engine Studio Audit",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = NovaCyanAccent,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = studioAnalysisState.data,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }
                        is UiState.Error -> {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = studioAnalysisState.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(12.dp),
                                )
                            }
                        }
                        else -> Unit
                    }
                }
            }
        }

        // Studio Operation Composer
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
                    Text("Direct Studio Operation", style = MaterialTheme.typography.titleLarge)

                    // Presets
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AssistChip(
                            onClick = {
                                selectedAction = "create_instance"
                                targetPath = "Workspace"
                                instanceName = "GuardianIsland"
                                className = "Part"
                                payloadText = """{"Size":[160,10,160],"Position":[0,5,0],"Anchored":true,"Material":"Grass"}"""
                            },
                            label = { Text("Island Platform") },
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
                            label = { Text("Egg Spawn Script") },
                        )
                        AssistChip(
                            onClick = {
                                selectedAction = "create_instance"
                                targetPath = "StarterGui"
                                instanceName = "NovaShopGui"
                                className = "ScreenGui"
                                payloadText = """{"ResetOnSpawn":false,"Enabled":true}"""
                            },
                            label = { Text("Shop ScreenGui") },
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        actions.forEach { action ->
                            FilterChip(
                                selected = selectedAction == action,
                                onClick = { selectedAction = action },
                                label = { Text(action) },
                                modifier = Modifier.testTag("studio_action_$action"),
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = targetPath,
                            onValueChange = { targetPath = it },
                            label = { Text("Target Path") },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("studio_target_path_input"),
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = NovaObsidian,
                                unfocusedContainerColor = NovaObsidian,
                            ),
                        )
                        OutlinedTextField(
                            value = instanceName,
                            onValueChange = { instanceName = it },
                            label = { Text("Name") },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("studio_instance_name_input"),
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = NovaObsidian,
                                unfocusedContainerColor = NovaObsidian,
                            ),
                        )
                    }

                    OutlinedTextField(
                        value = className,
                        onValueChange = { className = it },
                        label = { Text("Roblox ClassName (Script, Part, Model, ScreenGui, RemoteEvent)") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("studio_class_name_input"),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = NovaObsidian,
                            unfocusedContainerColor = NovaObsidian,
                        ),
                    )

                    OutlinedTextField(
                        value = payloadText,
                        onValueChange = { payloadText = it },
                        label = { Text("Luau Source or JSON Properties") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("studio_payload_input"),
                        minLines = 4,
                        maxLines = 8,
                        textStyle = MaterialTheme.typography.labelMedium,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = NovaObsidian,
                            unfocusedContainerColor = NovaObsidian,
                        ),
                    )

                    Button(
                        onClick = {
                            if (selectedAction == "delete_instance") {
                                showDeleteConfirm = true
                            } else {
                                onExecuteOperation(selectedAction, targetPath, instanceName, className, payloadText)
                            }
                        },
                        enabled = targetPath.isNotBlank() && instanceName.isNotBlank() && !backendState.isRefreshing,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("dispatch_studio_operation_button"),
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Push Artifact to NOVA CONNECT")
                    }

                    backendState.lastDispatch?.let { dispatch ->
                        NovaCodeViewer(
                            title = "Backend Response (HTTP ${dispatch.httpCode})",
                            language = "json",
                            code = dispatch.rawJson,
                            copyTag = "copy_studio_response",
                        )
                    }
                }
            }
        }

        // Interactive Purple & Violet Studio Plugin UI Preview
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

        // Official Plugin Installation & Luau Source
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = NovaSurfaceElevated),
                border = BorderStroke(1.dp, NovaVioletBright.copy(alpha = 0.35f)),
                shape = MaterialTheme.shapes.large,
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Code, contentDescription = null, tint = NovaCyanAccent)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "NOVA_CONNECT.server.lua (Official Studio Plugin)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Text(
                        text = "1. Open Roblox Studio → Plugins → Plugins Folder.\n2. Save this script as NOVA_CONNECT.server.lua.\n3. Enable HttpService in Game Settings → Security.\n4. Click 'One-Click Connect' inside the NOVA CONNECT widget.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    NovaCodeViewer(
                        title = "NOVA_CONNECT.server.lua",
                        language = "luau",
                        code = pluginSource,
                        copyTag = "copy_studio_plugin_source",
                    )
                }
            }
        }
    }
}

