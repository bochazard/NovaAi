package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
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
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import com.example.ui.components.NovaSparkleEmblem
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.DEFAULT_NOVA_BACKEND_URL
import com.example.data.model.NovaProject
import com.example.data.remote.RobloxAccountLink
import com.example.data.templates.NovaEcosystemAssets
import com.example.ui.BackendState
import com.example.ui.UiState
import kotlinx.coroutines.delay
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudioConnectScreen(
    activeProject: NovaProject?,
    backendState: BackendState,
    robloxLink: RobloxAccountLink = RobloxAccountLink(),
    isConnectingRoblox: Boolean = false,
    studioAnalysisState: UiState<String>? = null,
    onRefreshTelemetry: () -> Unit,
    onSyncWorkspace: () -> Unit,
    onAnalyzeStudioOps: () -> Unit = {},
    onConnectRoblox: (username: String, placeId: String) -> Unit = { _, _ -> },
    onDisconnectRoblox: () -> Unit = {},
    onTestStudioConnection: () -> Unit = {},
    onToggleAutoReconnect: (Boolean) -> Unit,
    onExecuteOperation: (action: String, targetPath: String, name: String, className: String, payload: String) -> Unit,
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
    var showRobloxOAuthDialog by remember { mutableStateOf(false) }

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

    var robloxUsernameInput by remember(robloxLink.username) {
        mutableStateOf(if (robloxLink.username.isNotBlank()) robloxLink.username else "ZitroLee")
    }
    var robloxPlaceIdInput by remember(robloxLink.placeId) { mutableStateOf(robloxLink.placeId) }
    var filterAccountText by remember { mutableStateOf("") }
    var isAccordionExpanded by remember { mutableStateOf(true) }

    val baseAccounts = remember { listOf("ZitroLee", "Builderman", "NovaCreator") }
    val displayedAccounts = remember(filterAccountText, robloxUsernameInput) {
        val list = if (robloxUsernameInput.isNotBlank() && robloxUsernameInput !in baseAccounts) {
            listOf(robloxUsernameInput) + baseAccounts
        } else {
            baseAccounts
        }
        if (filterAccountText.isBlank()) list else list.filter { it.contains(filterAccountText, ignoreCase = true) }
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
        // 1. Roblox OAuth Authorization Header (Exact match to screenshot)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppConnectorBadge(
                    appName = "NOVA AI",
                    subLabel = "By NOVA Studios",
                    sizeDp = 64.dp,
                )
                LockConnectorLine()
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    RobloxAvatarBadge(
                        username = robloxUsernameInput.ifBlank { "ZitroLee" },
                        sizeDp = 64.dp,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = robloxUsernameInput.ifBlank { "ZitroLee" },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = if (robloxLink.isConnected) "Connected" else "Roblox Creator",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (robloxLink.isConnected) NovaEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // 2. Roblox OAuth Accounts & Permissions Card (Exact match to user's screenshot)
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = NovaSurface),
                border = BorderStroke(1.dp, if (robloxLink.isConnected) NovaEmerald.copy(alpha = 0.5f) else NovaOutline),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().testTag("roblox_oauth_card"),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    // Header with Number 1 and Accordion Toggle
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(24.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "1",
                                        color = NovaObsidian,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                            Text(
                                text = "Your Accounts",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        IconButton(
                            onClick = { isAccordionExpanded = !isAccordionExpanded },
                            modifier = Modifier.testTag("toggle_accounts_accordion_button"),
                        ) {
                            Icon(
                                imageVector = if (isAccordionExpanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                                contentDescription = if (isAccordionExpanded) "Collapse" else "Expand",
                                tint = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }

                    if (isAccordionExpanded) {
                        // Permissions Table
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Permission",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1.1f),
                                )
                                Text(
                                    text = "Description",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(2f),
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.End,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text(
                                        text = "Risk Level",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Icon(
                                        imageVector = Icons.Rounded.HelpOutline,
                                        contentDescription = "Help",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(15.dp),
                                    )
                                }
                            }

                            HorizontalDivider(color = NovaOutline.copy(alpha = 0.4f))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Read Assets",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1.1f),
                                )
                                Text(
                                    text = "Get information about your account assets",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(2f),
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.End,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFF22C55E))
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "Low",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFF22C55E),
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Studio Control",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1.1f),
                                )
                                Text(
                                    text = "Automated DataModel script & instance operations",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(2f),
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.End,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFF22C55E))
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "Low",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFF22C55E),
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = NovaOutline.copy(alpha = 0.4f))

                        // Accounts Selection Section
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Public,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = "Accounts",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            Text(
                                text = "Select which accounts you want to grant the above permissions to:",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )

                            // Search Filter Box
                            OutlinedTextField(
                                value = filterAccountText,
                                onValueChange = { filterAccountText = it },
                                placeholder = { Text("Filter by account name") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Search,
                                        contentDescription = "Search",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("filter_account_input"),
                                singleLine = true,
                                shape = RoundedCornerShape(10.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = NovaObsidian,
                                    unfocusedContainerColor = NovaObsidian,
                                    focusedBorderColor = NovaCyanAccent,
                                    unfocusedBorderColor = NovaOutline,
                                ),
                            )

                            Text(
                                text = "Accounts",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )

                            // Accounts List
                            displayedAccounts.forEach { accountName ->
                                val isSelected = robloxLink.isConnected && robloxLink.username.equals(accountName, ignoreCase = true)
                                Surface(
                                    color = NovaObsidian,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, if (isSelected) NovaEmerald.copy(alpha = 0.7f) else NovaOutline.copy(alpha = 0.5f)),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        ) {
                                            RobloxAvatarBadge(username = accountName, sizeDp = 38.dp)
                                            Column {
                                                Text(
                                                    text = accountName,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                )
                                                if (isSelected && robloxLink.placeId.isNotBlank()) {
                                                    Text(
                                                        text = "Place #${robloxLink.placeId}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = NovaEmerald,
                                                    )
                                                }
                                            }
                                        }

                                        // The Select Button (matches user's red box in screenshot)
                                        Surface(
                                            onClick = {
                                                if (isSelected) {
                                                    onDisconnectRoblox()
                                                } else {
                                                    robloxUsernameInput = accountName
                                                    onConnectRoblox(accountName, robloxPlaceIdInput)
                                                }
                                            },
                                            color = if (isSelected) NovaEmerald else Color.White,
                                            contentColor = if (isSelected) Color.White else Color(0xFF141418),
                                            shape = RoundedCornerShape(8.dp),
                                            border = BorderStroke(1.5.dp, if (isSelected) NovaEmerald else Color(0xFFD4D4E0)),
                                            modifier = Modifier
                                                .height(38.dp)
                                                .widthIn(min = 96.dp)
                                                .testTag("roblox_select_${accountName}"),
                                        ) {
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier.padding(horizontal = 16.dp),
                                            ) {
                                                if (isSelected) {
                                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                                        Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                                        Spacer(Modifier.width(4.dp))
                                                        Text("Selected", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                                                    }
                                                } else {
                                                    Text("Select", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // Footer (0 Selected / 1 Selected, Rows per page: 5, < 1 >)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                val selectedCount = if (robloxLink.isConnected) 1 else 0
                                Text(
                                    text = "$selectedCount Selected",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                                ) {
                                    Surface(
                                        color = NovaObsidian,
                                        shape = RoundedCornerShape(6.dp),
                                        border = BorderStroke(1.dp, NovaOutline.copy(alpha = 0.5f)),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = "Rows per page:  5 ▾",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ChevronLeft,
                                            contentDescription = "Previous page",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Text(
                                            text = "1",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        Icon(
                                            imageVector = Icons.Rounded.ChevronRight,
                                            contentDescription = "Next page",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Experience Place ID & Studio Plugin Pairing Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = NovaSurface),
                border = BorderStroke(1.dp, NovaOutline),
                shape = RoundedCornerShape(14.dp),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "Roblox Experience & Studio Plugin Bridge",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "Link your Experience Place ID to direct script mutations to your active Roblox Studio session.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = robloxUsernameInput,
                            onValueChange = { robloxUsernameInput = it },
                            label = { Text("Account Name") },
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
                        OutlinedTextField(
                            value = robloxPlaceIdInput,
                            onValueChange = { robloxPlaceIdInput = it },
                            label = { Text("Place ID (Optional)") },
                            placeholder = { Text("1818") },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("roblox_place_id_input"),
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = NovaObsidian,
                                unfocusedContainerColor = NovaObsidian,
                            ),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = { onConnectRoblox(robloxUsernameInput, robloxPlaceIdInput) },
                            enabled = robloxUsernameInput.isNotBlank() && !isConnectingRoblox,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("connect_roblox_button"),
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
                                Icon(Icons.Rounded.Link, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text(if (robloxLink.isConnected) "Update Link" else "Link Account")
                            }
                        }

                        if (robloxLink.isConnected) {
                            OutlinedButton(
                                onClick = onDisconnectRoblox,
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("disconnect_roblox_button"),
                            ) {
                                Icon(Icons.Rounded.LinkOff, contentDescription = "Disconnect Roblox account")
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

@Composable
fun RobloxAvatarBadge(
    username: String,
    modifier: Modifier = Modifier,
    sizeDp: Dp = 64.dp,
) {
    Box(
        modifier = modifier
            .size(sizeDp)
            .clip(CircleShape)
            .background(Color(0xFF222228)),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(sizeDp * 0.10f)) {
            val w = size.width
            val h = size.height

            // Hair top/body (dark brown)
            drawRoundRect(
                color = Color(0xFF2C1911),
                topLeft = Offset(w * 0.12f, h * 0.05f),
                size = Size(w * 0.76f, h * 0.52f),
                cornerRadius = CornerRadius(w * 0.20f, w * 0.20f),
            )
            // Blocky head face (peach skin)
            drawRoundRect(
                color = Color(0xFFFFD5AC),
                topLeft = Offset(w * 0.18f, h * 0.25f),
                size = Size(w * 0.64f, h * 0.62f),
                cornerRadius = CornerRadius(w * 0.12f, w * 0.12f),
            )
            // Hair bangs overlap
            drawRoundRect(
                color = Color(0xFF2C1911),
                topLeft = Offset(w * 0.14f, h * 0.12f),
                size = Size(w * 0.72f, h * 0.26f),
                cornerRadius = CornerRadius(w * 0.12f, w * 0.12f),
            )
            // Left eye
            drawOval(
                color = Color(0xFF1A1A1A),
                topLeft = Offset(w * 0.30f, h * 0.44f),
                size = Size(w * 0.09f, h * 0.13f),
            )
            // Right eye
            drawOval(
                color = Color(0xFF1A1A1A),
                topLeft = Offset(w * 0.61f, h * 0.44f),
                size = Size(w * 0.09f, h * 0.13f),
            )
            // Classic friendly Roblox smile
            drawArc(
                color = Color(0xFF1A1A1A),
                startAngle = 15f,
                sweepAngle = 150f,
                useCenter = false,
                topLeft = Offset(w * 0.36f, h * 0.58f),
                size = Size(w * 0.28f, h * 0.18f),
                style = androidx.compose.ui.graphics.drawscope.Stroke(
                    width = w * 0.05f,
                    cap = androidx.compose.ui.graphics.StrokeCap.Round,
                ),
            )
        }
    }
}

@Composable
fun AppConnectorBadge(
    appName: String = "NOVA AI",
    subLabel: String = "By NOVA Studios",
    modifier: Modifier = Modifier,
    sizeDp: Dp = 64.dp,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(sizeDp)
                .clip(CircleShape)
                .background(Brush.radialGradient(listOf(Color(0xFF3B1E63), Color(0xFF180F2A))))
                .border(2.dp, Brush.linearGradient(listOf(NovaVioletBright, NovaCyanAccent)), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            NovaSparkleEmblem(sizeDp = (sizeDp.value * 0.52f).toInt())
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = appName,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = subLabel,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = NovaCyanAccent,
        )
    }
}

@Composable
fun LockConnectorLine(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .width(36.dp)
                .height(2.dp)
                .background(
                    Brush.horizontalGradient(
                        listOf(Color.Transparent, Color(0xFFB0B0C4), Color.White)
                    )
                )
        )
        Surface(
            color = Color(0xFF1E1E26),
            shape = CircleShape,
            border = BorderStroke(1.5.dp, Color(0xFFD6D6E8)),
            modifier = Modifier.size(36.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = "Secured link",
                    tint = Color(0xFFEDEDF8),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        Box(
            modifier = Modifier
                .width(36.dp)
                .height(2.dp)
                .background(
                    Brush.horizontalGradient(
                        listOf(Color.White, Color(0xFFB0B0C4), Color.Transparent)
                    )
                )
        )
    }
}

