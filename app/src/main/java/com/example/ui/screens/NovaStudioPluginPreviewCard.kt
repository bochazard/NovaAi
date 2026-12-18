package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material.icons.rounded.WebAsset
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.NovaAuditLog
import com.example.data.model.NovaMessage
import com.example.data.model.NovaProject
import com.example.ui.BackendState

// Scoped Obsidian-Purple & Luminous Violet palette matching NovaStudioPluginTemplate.kt
private val PluginBgDeep = Color(0xFF0B0816)
private val PluginBgBase = Color(0xFF100B20)
private val PluginSurface = Color(0xFF18112E)
private val PluginSurfaceAlt = Color(0xFF21183E)
private val PluginStroke = Color(0xFF5C3FA8)
private val PluginStrokeSubtle = Color(0xFF382766)
private val PluginVioletPrimary = Color(0xFF9333EA)
private val PluginVioletBright = Color(0xFFC084FC)
private val PluginVioletSoft = Color(0xFFA855F7)
private val PluginVioletDark = Color(0xFF441D80)
private val PluginCyan = Color(0xFF8BD3FF)
private val PluginEmerald = Color(0xFF4ADE80)
private val PluginAmber = Color(0xFFFBBF24)
private val PluginRose = Color(0xFFFB7185)
private val PluginTextPrimary = Color(0xFFF4F0FF)
private val PluginTextSecondary = Color(0xFFBAAEDC)
private val PluginTextMuted = Color(0xFF8678AC)

private enum class PluginPreviewTab(val label: String, val tag: String) {
    CHAT("Chat", "plugin_preview_tab_chat"),
    TOOLS("Tools", "plugin_preview_tab_tools"),
    HISTORY("History", "plugin_preview_tab_history"),
}

private data class QuickToolTrigger(
    val id: String,
    val title: String,
    val subtitle: String,
    val accent: Color,
    val icon: ImageVector,
    val onClick: () -> Unit,
)

@Composable
fun NovaStudioPluginPreviewCard(
    activeProject: NovaProject?,
    backendState: BackendState,
    chatHistory: List<NovaMessage> = emptyList(),
    auditLogs: List<NovaAuditLog> = emptyList(),
    onTestStudioConnection: () -> Unit,
    onRefreshTelemetry: () -> Unit,
    onSyncWorkspace: () -> Unit,
    onToggleAutoReconnect: (Boolean) -> Unit,
    onExecuteOperation: (action: String, targetPath: String, name: String, className: String, payload: String) -> Unit,
    onSendChatPrompt: ((String) -> Unit)? = null,
) {
    var selectedTab by remember { mutableStateOf(PluginPreviewTab.CHAT) }
    var showSettings by remember { mutableStateOf(false) }
    var chatDraft by remember { mutableStateOf("") }

    val studioStatus = backendState.status
    val isConnected = studioStatus?.connected == true
    val pendingQueue = backendState.pullResult?.operationsCount ?: studioStatus?.pendingOperations ?: 0
    val statusDotColor = when {
        backendState.isRefreshing -> PluginAmber
        isConnected -> PluginEmerald
        backendState.error != null -> PluginRose
        else -> PluginAmber
    }
    val statusText = when {
        backendState.isRefreshing -> "Connecting to NOVA backend..."
        isConnected -> "Connected • ${studioStatus?.placeName?.ifBlank { "Studio" } ?: "Studio"}"
        backendState.error != null -> "Bridge offline • Tap to retry"
        else -> "Standby • Ready for One-Click Connect"
    }

    val quickTools = remember(onExecuteOperation, onSyncWorkspace, onRefreshTelemetry) {
        listOf(
            QuickToolTrigger(
                id = "server_script",
                title = "Server Script",
                subtitle = "ServerScriptService",
                accent = PluginVioletBright,
                icon = Icons.Rounded.Code,
                onClick = {
                    onExecuteOperation(
                        "create_or_update_script",
                        "ServerScriptService",
                        "NovaServerSystem",
                        "Script",
                        "-- NOVA CONNECT Server System\nprint(\"NOVA Server System active\")\n",
                    )
                },
            ),
            QuickToolTrigger(
                id = "local_script",
                title = "Local Script",
                subtitle = "StarterPlayerScripts",
                accent = PluginVioletSoft,
                icon = Icons.Rounded.Terminal,
                onClick = {
                    onExecuteOperation(
                        "create_or_update_script",
                        "StarterPlayer.StarterPlayerScripts",
                        "NovaClientController",
                        "LocalScript",
                        "-- NOVA CONNECT Client Controller\nprint(\"NOVA Client ready\")\n",
                    )
                },
            ),
            QuickToolTrigger(
                id = "remote_event",
                title = "Remote Event",
                subtitle = "ReplicatedStorage",
                accent = PluginCyan,
                icon = Icons.Rounded.Bolt,
                onClick = {
                    onExecuteOperation(
                        "create_instance",
                        "ReplicatedStorage",
                        "NovaActionEvent",
                        "RemoteEvent",
                        """{}""",
                    )
                },
            ),
            QuickToolTrigger(
                id = "violet_part",
                title = "Violet Part",
                subtitle = "Workspace Anchor",
                accent = PluginVioletPrimary,
                icon = Icons.Rounded.ViewInAr,
                onClick = {
                    onExecuteOperation(
                        "create_instance",
                        "Workspace",
                        "NovaBeacon",
                        "Part",
                        """{"Size":[6,6,6],"Position":[0,8,0],"Anchored":true,"Color":[147,51,234],"Material":"Neon"}""",
                    )
                },
            ),
            QuickToolTrigger(
                id = "screengui_shell",
                title = "ScreenGui Shell",
                subtitle = "StarterGui HUD",
                accent = PluginVioletBright,
                icon = Icons.Rounded.WebAsset,
                onClick = {
                    onExecuteOperation(
                        "create_instance",
                        "StarterGui",
                        "NovaHudGui",
                        "ScreenGui",
                        """{"ResetOnSpawn":false,"Enabled":true}""",
                    )
                },
            ),
            QuickToolTrigger(
                id = "point_light",
                title = "PointLight",
                subtitle = "On selection / WS",
                accent = PluginAmber,
                icon = Icons.Rounded.Lightbulb,
                onClick = {
                    onExecuteOperation(
                        "create_instance",
                        "Workspace",
                        "NovaPointLight",
                        "PointLight",
                        """{"Color":[192,132,252],"Brightness":2,"Range":18}""",
                    )
                },
            ),
            QuickToolTrigger(
                id = "sync_snapshot",
                title = "Sync Snapshot",
                subtitle = "Push Explorer tree",
                accent = PluginEmerald,
                icon = Icons.Rounded.Sync,
                onClick = onSyncWorkspace,
            ),
            QuickToolTrigger(
                id = "pull_queue",
                title = "Pull Queue",
                subtitle = "Fetch backend ops",
                accent = PluginCyan,
                icon = Icons.Rounded.Download,
                onClick = onRefreshTelemetry,
            ),
        )
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("studio_plugin_preview_card"),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.2.dp, PluginStroke.copy(alpha = 0.75f)),
        color = PluginBgDeep,
        shadowElevation = 6.dp,
    ) {
        Column(
            modifier = Modifier
                .background(Brush.linearGradient(listOf(PluginBgBase, PluginBgDeep)))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Window Header & Brand Bar
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = PluginSurface,
                border = BorderStroke(1.dp, PluginStroke.copy(alpha = 0.5f)),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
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
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Brush.linearGradient(listOf(PluginVioletBright, PluginVioletPrimary))),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "N",
                                    color = PluginTextPrimary,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                )
                            }
                            Column {
                                Text(
                                    text = "NOVA CONNECT • Studio Plugin",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = PluginTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "DockWidget Preview • v1.0.0 • Purple/Violet Theme",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = PluginVioletBright,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        IconButton(
                            onClick = { showSettings = !showSettings },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("plugin_preview_cfg_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = "Toggle plugin preview settings",
                                tint = if (showSettings) PluginVioletBright else PluginTextSecondary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }

                    // One-Click Connection Status Bar
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = PluginBgDeep,
                        border = BorderStroke(1.dp, statusDotColor.copy(alpha = 0.4f)),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(9.dp)
                                        .clip(CircleShape)
                                        .background(statusDotColor),
                                )
                                Text(
                                    text = statusText,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = PluginTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(99.dp),
                                color = PluginVioletDark,
                                border = BorderStroke(1.dp, PluginStroke.copy(alpha = 0.6f)),
                            ) {
                                Text(
                                    text = "Q:$pendingQueue",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = PluginVioletBright,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                )
                            }
                        }
                    }

                    // One-Click Connect CTA Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = onTestStudioConnection,
                            enabled = !backendState.isRefreshing,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = PluginVioletPrimary,
                                contentColor = PluginTextPrimary,
                                disabledContainerColor = PluginVioletDark,
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("plugin_preview_one_click_connect"),
                        ) {
                            if (backendState.isRefreshing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    color = PluginTextPrimary,
                                    strokeWidth = 2.dp,
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Pairing...")
                            } else {
                                Icon(
                                    imageVector = if (isConnected) Icons.Rounded.CloudDone else Icons.Rounded.CloudOff,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (isConnected) "Reconnect Bridge" else "One-Click Connect",
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = onSyncWorkspace,
                            enabled = !backendState.isRefreshing,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, PluginStroke),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = PluginVioletBright),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("plugin_preview_sync_button"),
                        ) {
                            Icon(Icons.Rounded.Sync, contentDescription = "Sync Studio snapshot", modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Sync")
                        }
                    }

                    // Collapsible Settings Panel
                    AnimatedVisibility(visible = showSettings) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = PluginSurfaceAlt,
                            border = BorderStroke(1.dp, PluginStrokeSubtle),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Auto-Reconnect Heartbeat",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = PluginTextPrimary,
                                        )
                                        Text(
                                            text = activeProject?.name?.ifBlank { "Default Project" } ?: "Default Project",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = PluginTextMuted,
                                        )
                                    }
                                    Switch(
                                        checked = backendState.autoReconnect,
                                        onCheckedChange = onToggleAutoReconnect,
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = PluginTextPrimary,
                                            checkedTrackColor = PluginVioletPrimary,
                                            uncheckedTrackColor = PluginBgDeep,
                                            uncheckedBorderColor = PluginStroke,
                                        ),
                                        modifier = Modifier.testTag("plugin_preview_auto_reconnect_switch"),
                                    )
                                }
                                Text(
                                    text = "Session token & chat history persist locally inside Roblox Studio via plugin:SetSetting().",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = PluginTextSecondary,
                                )
                            }
                        }
                    }
                }
            }

            // Segmented Tab Bar (Chat / Tools / History)
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = PluginSurface,
                border = BorderStroke(1.dp, PluginStrokeSubtle),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    PluginPreviewTab.entries.forEach { tab ->
                        val active = tab == selectedTab
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(
                                    if (active) Brush.horizontalGradient(listOf(PluginVioletPrimary, PluginVioletSoft))
                                    else Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
                                )
                                .clickable { selectedTab = tab }
                                .testTag(tab.tag),
                            contentAlignment = Alignment.Center,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                val icon = when (tab) {
                                    PluginPreviewTab.CHAT -> Icons.Rounded.ChatBubbleOutline
                                    PluginPreviewTab.TOOLS -> Icons.Rounded.Bolt
                                    PluginPreviewTab.HISTORY -> Icons.Rounded.History
                                }
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = if (active) PluginTextPrimary else PluginTextSecondary,
                                    modifier = Modifier.size(15.dp),
                                )
                                Text(
                                    text = tab.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    color = if (active) PluginTextPrimary else PluginTextSecondary,
                                )
                            }
                        }
                    }
                }
            }

            // Tab Body
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = PluginSurface,
                border = BorderStroke(1.dp, PluginStrokeSubtle),
            ) {
                AnimatedContent(
                    targetState = selectedTab,
                    transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
                    label = "plugin_preview_tab_content",
                ) { tab ->
                    when (tab) {
                        PluginPreviewTab.CHAT -> {
                            PluginChatHistoryPanel(
                                chatHistory = chatHistory,
                                draft = chatDraft,
                                onDraftChange = { chatDraft = it },
                                onSend = if (onSendChatPrompt != null) {
                                    { text ->
                                        val clean = text.trim()
                                        if (clean.isNotEmpty()) {
                                            onSendChatPrompt(clean)
                                            chatDraft = ""
                                        }
                                    }
                                } else {
                                    null
                                },
                            )
                        }

                        PluginPreviewTab.TOOLS -> {
                            PluginQuickToolsGrid(quickTools = quickTools)
                        }

                        PluginPreviewTab.HISTORY -> {
                            PluginAuditHistoryPanel(auditLogs = auditLogs)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PluginChatHistoryPanel(
    chatHistory: List<NovaMessage>,
    draft: String,
    onDraftChange: (String) -> Unit,
    onSend: ((String) -> Unit)?,
) {
    val recentMessages = remember(chatHistory) { chatHistory.takeLast(10) }
    val quickPrompts = listOf(
        "Audit Place" to "Audit my current Roblox Studio Explorer structure and suggest clean script improvements.",
        "Luau Helper" to "Write a strict Luau utility module for safe RemoteEvent rate limiting.",
        "UI Idea" to "Design a sleek purple and violet Roblox ScreenGui HUD layout with rounded cards.",
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "CHAT HISTORY PANEL",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = PluginVioletBright,
            )
            Text(
                text = "${chatHistory.size} saved",
                style = MaterialTheme.typography.labelSmall,
                color = PluginTextMuted,
            )
        }

        if (recentMessages.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = PluginBgDeep,
                border = BorderStroke(1.dp, PluginStrokeSubtle),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ChatBubbleOutline,
                        contentDescription = null,
                        tint = PluginVioletBright,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = "No Studio chat entries yet. Send a quick prompt below or talk in NOVA Engine to populate history.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PluginTextSecondary,
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 220.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                recentMessages.forEach { msg ->
                    val isUser = msg.role.equals("USER", ignoreCase = true)
                    val bubbleBg = if (isUser) PluginVioletDark else PluginBgDeep
                    val bubbleStroke = if (isUser) PluginVioletSoft.copy(alpha = 0.7f) else PluginStrokeSubtle
                    val badgeColor = if (isUser) PluginVioletBright else PluginCyan
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = bubbleBg,
                        border = BorderStroke(1.dp, bubbleStroke),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = if (isUser) "YOU" else "NOVA",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = badgeColor,
                            )
                            Text(
                                text = msg.content.ifBlank { msg.planSummary.ifBlank { "Action message" } },
                                style = MaterialTheme.typography.bodySmall,
                                color = PluginTextPrimary,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        if (onSend != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                quickPrompts.forEach { (chipLabel, prompt) ->
                    Surface(
                        shape = RoundedCornerShape(99.dp),
                        color = PluginSurfaceAlt,
                        border = BorderStroke(1.dp, PluginStroke.copy(alpha = 0.7f)),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clickable { onSend(prompt) }
                            .testTag("plugin_quick_prompt_${chipLabel.lowercase().replace(" ", "_")}"),
                    ) {
                        Text(
                            text = chipLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = PluginVioletBright,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = onDraftChange,
                    placeholder = { Text("Ask NOVA Studio...", color = PluginTextMuted) },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("plugin_preview_chat_input"),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = PluginBgDeep,
                        unfocusedContainerColor = PluginBgDeep,
                        focusedBorderColor = PluginVioletBright,
                        unfocusedBorderColor = PluginStrokeSubtle,
                        focusedTextColor = PluginTextPrimary,
                        unfocusedTextColor = PluginTextPrimary,
                        cursorColor = PluginVioletBright,
                    ),
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (draft.isNotBlank()) PluginVioletPrimary else PluginSurfaceAlt,
                    border = BorderStroke(1.dp, if (draft.isNotBlank()) PluginVioletBright else PluginStrokeSubtle),
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(enabled = draft.isNotBlank()) { onSend(draft) }
                        .testTag("plugin_preview_chat_send"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "Send prompt to NOVA chat",
                            tint = if (draft.isNotBlank()) PluginTextPrimary else PluginTextMuted,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PluginQuickToolsGrid(quickTools: List<QuickToolTrigger>) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "DIRECT TOOL DISPATCH TRIGGERS",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = PluginVioletBright,
        )
        quickTools.chunked(2).forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                pair.forEach { tool ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = PluginBgDeep,
                        border = BorderStroke(1.dp, tool.accent.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 58.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = tool.onClick)
                            .testTag("plugin_tool_${tool.id}"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(tool.accent.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = tool.icon,
                                    contentDescription = tool.title,
                                    tint = tool.accent,
                                    modifier = Modifier.size(17.dp),
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = tool.title,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = PluginTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = tool.subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = PluginTextMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
                if (pair.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun PluginAuditHistoryPanel(auditLogs: List<NovaAuditLog>) {
    val recentLogs = remember(auditLogs) { auditLogs.take(10) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "OPERATION & AUDIT LOG",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = PluginVioletBright,
            )
            Text(
                text = "${auditLogs.size} events",
                style = MaterialTheme.typography.labelSmall,
                color = PluginTextMuted,
            )
        }

        if (recentLogs.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = PluginBgDeep,
                border = BorderStroke(1.dp, PluginStrokeSubtle),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.History,
                        contentDescription = null,
                        tint = PluginVioletBright,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = "No Studio operations recorded yet. Trigger a tool or run One-Click Connect to see live telemetry.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PluginTextSecondary,
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 240.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                recentLogs.forEachIndexed { idx, log ->
                    val statusColor = when (log.status.uppercase()) {
                        "SUCCESS", "OK" -> PluginEmerald
                        "ERROR", "ERR", "FAILED" -> PluginRose
                        "BLOCKED" -> PluginAmber
                        else -> PluginCyan
                    }
                    val statusBadge = when (log.status.uppercase()) {
                        "SUCCESS" -> "OK"
                        "ERROR" -> "ERR"
                        "PENDING" -> "SYNC"
                        else -> log.status.uppercase().take(4)
                    }

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = PluginBgDeep,
                        border = BorderStroke(1.dp, PluginStrokeSubtle),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = statusColor.copy(alpha = 0.16f),
                                    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.55f)),
                                ) {
                                    Text(
                                        text = statusBadge,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = statusColor,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    )
                                }
                                Text(
                                    text = log.action.ifBlank { log.channel },
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = PluginTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (log.detail.isNotBlank() || log.target.isNotBlank()) {
                                Text(
                                    text = buildString {
                                        if (log.target.isNotBlank()) append("${log.target}: ")
                                        append(log.detail)
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = PluginTextSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    if (idx < recentLogs.lastIndex) {
                        HorizontalDivider(color = PluginStrokeSubtle.copy(alpha = 0.3f))
                    }
                }
            }
        }
    }
}
