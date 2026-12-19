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
import androidx.compose.material.icons.rounded.ArrowUpward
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.NovaAuditLog
import com.example.data.model.NovaMessage
import com.example.data.model.NovaProject
import com.example.ui.BackendState
import com.example.ui.components.NovaBrandMark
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
import com.example.ui.theme.NovaSurfaceBright
import com.example.ui.theme.NovaSurfaceElevated
import com.example.ui.theme.NovaTextPrimary
import com.example.ui.theme.NovaTextSecondary
import com.example.ui.theme.NovaVioletBright
import com.example.ui.theme.NovaVioletPrimary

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
        backendState.isRefreshing -> NovaAmber
        isConnected -> NovaEmerald
        backendState.error != null -> NovaRoseError
        else -> NovaAmber
    }
    val statusText = when {
        backendState.isRefreshing -> "Connecting to Studio..."
        isConnected -> "Connected · ${studioStatus?.placeName?.ifBlank { "Studio" } ?: "Studio"}"
        backendState.error != null -> "Offline · Tap Connect to retry"
        else -> "Ready to connect"
    }

    val quickTools = remember(onExecuteOperation, onSyncWorkspace, onRefreshTelemetry) {
        listOf(
            QuickToolTrigger(
                id = "server_script",
                title = "Server script",
                subtitle = "ServerScriptService",
                accent = NovaVioletBright,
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
                title = "Local script",
                subtitle = "StarterPlayerScripts",
                accent = NovaVioletPrimary,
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
                title = "Remote event",
                subtitle = "ReplicatedStorage",
                accent = NovaCyanAccent,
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
                title = "Beacon part",
                subtitle = "Workspace anchor",
                accent = NovaVioletPrimary,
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
                title = "ScreenGui HUD",
                subtitle = "StarterGui",
                accent = NovaVioletBright,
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
                title = "Point light",
                subtitle = "Workspace",
                accent = NovaAmber,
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
                title = "Sync explorer",
                subtitle = "Push snapshot",
                accent = NovaEmerald,
                icon = Icons.Rounded.Sync,
                onClick = onSyncWorkspace,
            ),
            QuickToolTrigger(
                id = "pull_queue",
                title = "Check queue",
                subtitle = "Fetch pending",
                accent = NovaTextPrimary,
                icon = Icons.Rounded.Download,
                onClick = onRefreshTelemetry,
            ),
        )
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("studio_plugin_preview_card"),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, NovaOutlineSubtle),
        color = NovaSurface,
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Header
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
                    NovaBrandMark(sizeDp = 34)
                    Column {
                        Text(
                            text = "NOVA Connect preview",
                            style = MaterialTheme.typography.titleMedium,
                            color = NovaTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "How the Studio plugin looks & works",
                            style = MaterialTheme.typography.bodySmall,
                            color = NovaTextSecondary,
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
                        contentDescription = "Plugin settings",
                        tint = if (showSettings) NovaVioletBright else NovaTextSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            // Status strip
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = NovaObsidian,
                border = BorderStroke(1.dp, NovaOutlineSubtle),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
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
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(statusDotColor),
                        )
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.bodySmall,
                            color = NovaTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(99.dp),
                        color = NovaSurfaceElevated,
                    ) {
                        Text(
                            text = "$pendingQueue queued",
                            style = MaterialTheme.typography.labelSmall,
                            color = NovaTextSecondary,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                        )
                    }
                }
            }

            // Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = onTestStudioConnection,
                    enabled = !backendState.isRefreshing,
                    shape = RoundedCornerShape(99.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = NovaVioletPrimary,
                        contentColor = NovaOnViolet,
                        disabledContainerColor = NovaSurfaceBright,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("plugin_preview_one_click_connect"),
                ) {
                    if (backendState.isRefreshing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            color = NovaOnViolet,
                            strokeWidth = 2.dp,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Connecting...")
                    } else {
                        Icon(
                            imageVector = if (isConnected) Icons.Rounded.CloudDone else Icons.Rounded.CloudOff,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (isConnected) "Reconnect" else "Connect",
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }

                OutlinedButton(
                    onClick = onSyncWorkspace,
                    enabled = !backendState.isRefreshing,
                    shape = RoundedCornerShape(99.dp),
                    border = BorderStroke(1.dp, NovaOutline),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = NovaTextPrimary),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("plugin_preview_sync_button"),
                ) {
                    Icon(Icons.Rounded.Sync, contentDescription = "Sync snapshot", modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Sync", style = MaterialTheme.typography.labelLarge)
                }
            }

            AnimatedVisibility(visible = showSettings) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = NovaSurfaceElevated,
                ) {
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
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Auto-reconnect",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = NovaTextPrimary,
                                )
                                Text(
                                    text = activeProject?.name?.ifBlank { "Default project" } ?: "Default project",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = NovaTextSecondary,
                                )
                            }
                            Switch(
                                checked = backendState.autoReconnect,
                                onCheckedChange = onToggleAutoReconnect,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = NovaOnViolet,
                                    checkedTrackColor = NovaVioletPrimary,
                                ),
                                modifier = Modifier.testTag("plugin_preview_auto_reconnect_switch"),
                            )
                        }
                        Text(
                            text = "Your session token and chat history stay saved inside Roblox Studio.",
                            style = MaterialTheme.typography.bodySmall,
                            color = NovaTextSecondary,
                        )
                    }
                }
            }

            // Segmented Tabs
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = NovaObsidian,
                border = BorderStroke(1.dp, NovaOutlineSubtle),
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
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) NovaSurfaceElevated else Color.Transparent)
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
                                    tint = if (active) NovaTextPrimary else NovaTextSecondary,
                                    modifier = Modifier.size(15.dp),
                                )
                                Text(
                                    text = tab.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (active) NovaTextPrimary else NovaTextSecondary,
                                )
                            }
                        }
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = NovaAbyss,
                border = BorderStroke(1.dp, NovaOutlineSubtle),
            ) {
                AnimatedContent(
                    targetState = selectedTab,
                    transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
                    label = "plugin_preview_tab_content",
                ) { tab ->
                    when (tab) {
                        PluginPreviewTab.CHAT -> PluginChatHistoryPanel(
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
                            } else null,
                        )

                        PluginPreviewTab.TOOLS -> PluginQuickToolsGrid(quickTools = quickTools)

                        PluginPreviewTab.HISTORY -> PluginAuditHistoryPanel(auditLogs = auditLogs)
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
        "Review place" to "Audit my current Roblox Studio Explorer structure and suggest clean script improvements.",
        "Luau helper" to "Write a strict Luau utility module for safe RemoteEvent rate limiting.",
        "HUD idea" to "Design a clean Roblox ScreenGui HUD layout with soft rounded cards.",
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
                text = "Recent chat",
                style = MaterialTheme.typography.labelLarge,
                color = NovaTextPrimary,
            )
            Text(
                text = "${chatHistory.size} messages",
                style = MaterialTheme.typography.labelSmall,
                color = NovaTextSecondary,
            )
        }

        if (recentMessages.isEmpty()) {
            Text(
                text = "Messages from your main chat show up here too.",
                style = MaterialTheme.typography.bodySmall,
                color = NovaTextSecondary,
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 210.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                recentMessages.forEach { msg ->
                    val isUser = msg.role.equals("USER", ignoreCase = true)
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isUser) NovaSurfaceElevated else Color.Transparent,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = if (isUser) "You" else "NOVA",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isUser) NovaTextSecondary else NovaVioletBright,
                            )
                            Text(
                                text = msg.content.ifBlank { msg.planSummary.ifBlank { "Action message" } },
                                style = MaterialTheme.typography.bodySmall,
                                color = NovaTextPrimary,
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
                        color = NovaSurface,
                        border = BorderStroke(1.dp, NovaOutlineSubtle),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clickable { onSend(prompt) }
                            .testTag("plugin_quick_prompt_${chipLabel.lowercase().replace(" ", "_")}"),
                    ) {
                        Text(
                            text = chipLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = NovaTextPrimary,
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
                    placeholder = { Text("Ask from Studio...", color = NovaTextSecondary) },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("plugin_preview_chat_input"),
                    shape = RoundedCornerShape(24.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = NovaObsidian,
                        unfocusedContainerColor = NovaObsidian,
                        focusedBorderColor = NovaOutline,
                        unfocusedBorderColor = NovaOutlineSubtle,
                        focusedTextColor = NovaTextPrimary,
                        unfocusedTextColor = NovaTextPrimary,
                        cursorColor = NovaVioletPrimary,
                    ),
                )
                Surface(
                    shape = CircleShape,
                    color = if (draft.isNotBlank()) NovaCyanAccent else NovaSurfaceBright,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(enabled = draft.isNotBlank()) { onSend(draft) }
                        .testTag("plugin_preview_chat_send"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.ArrowUpward,
                            contentDescription = "Send prompt",
                            tint = if (draft.isNotBlank()) NovaObsidian else NovaTextSecondary,
                            modifier = Modifier.size(19.dp),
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
            text = "Quick actions",
            style = MaterialTheme.typography.labelLarge,
            color = NovaTextPrimary,
        )
        quickTools.chunked(2).forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                pair.forEach { tool ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = NovaSurface,
                        border = BorderStroke(1.dp, NovaOutlineSubtle),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 56.dp)
                            .clip(RoundedCornerShape(14.dp))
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
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(NovaSurfaceElevated),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = tool.icon,
                                    contentDescription = tool.title,
                                    tint = tool.accent,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = tool.title,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = NovaTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = tool.subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = NovaTextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
                if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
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
                text = "Recent activity",
                style = MaterialTheme.typography.labelLarge,
                color = NovaTextPrimary,
            )
            Text(
                text = "${auditLogs.size} events",
                style = MaterialTheme.typography.labelSmall,
                color = NovaTextSecondary,
            )
        }

        if (recentLogs.isEmpty()) {
            Text(
                text = "Actions you run in Studio will show up here.",
                style = MaterialTheme.typography.bodySmall,
                color = NovaTextSecondary,
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 230.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                recentLogs.forEach { log ->
                    val statusColor = when (log.status.uppercase()) {
                        "SUCCESS", "OK" -> NovaEmerald
                        "ERROR", "ERR", "FAILED" -> NovaRoseError
                        "BLOCKED" -> NovaAmber
                        else -> NovaTextSecondary
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = NovaSurface,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .background(statusColor, CircleShape),
                                )
                                Text(
                                    text = log.action.ifBlank { log.channel },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = NovaTextPrimary,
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
                                    color = NovaTextSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
