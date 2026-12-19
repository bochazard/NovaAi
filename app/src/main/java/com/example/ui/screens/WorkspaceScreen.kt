package com.example.ui.screens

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
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.DEFAULT_NOVA_BACKEND_URL
import com.example.data.model.NovaAuditLog
import com.example.data.model.NovaProject
import com.example.data.model.ProjectPlatform
import com.example.data.remote.NovaSecurityGuard
import com.example.security.AppCheckDiagnostics
import com.example.ui.UiState
import com.example.ui.components.DestructiveConfirmationDialog
import com.example.ui.components.NovaDeckPanel
import com.example.ui.components.NovaEmptyStateCard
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
import com.example.ui.theme.NovaRoseError
import com.example.ui.theme.NovaSurface
import com.example.ui.theme.NovaTextPrimary
import com.example.ui.theme.NovaTextSecondary
import com.example.ui.theme.NovaVioletBright
import com.example.ui.theme.NovaVioletDeep
import com.example.ui.theme.NovaVioletPrimary

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WorkspaceScreen(
    userEmail: String,
    userId: String,
    projectsState: UiState<List<NovaProject>>,
    activeProject: NovaProject?,
    auditLogsState: UiState<List<NovaAuditLog>>,
    appCheckDiagnostics: AppCheckDiagnostics = AppCheckDiagnostics(),
    onSelectProject: (String) -> Unit,
    onCreateProject: (String, ProjectPlatform, String, String) -> Unit,
    onUpdateProject: (NovaProject, String, ProjectPlatform, String, String, String) -> Unit,
    onDeleteProject: (String) -> Unit,
    onRefreshAppCheck: () -> Unit = {},
    onApplyDebugToken: (String) -> Unit = {},
    onGenerateDeviceDebugToken: () -> Unit = {},
    onSwitchAppCheckToRecaptcha: () -> Unit = {},
    onSignOut: () -> Unit,
) {
    var activeTab by remember { mutableIntStateOf(0) } // 0=SPACES, 1=MEMORY, 2=AUDIT
    var showNewDialog by remember { mutableStateOf(false) }
    var projectPendingDelete by remember { mutableStateOf<NovaProject?>(null) }
    var showAppCheckDialog by remember { mutableStateOf(false) }

    var editName by remember(activeProject?.id) { mutableStateOf(activeProject?.name.orEmpty()) }
    var editDesc by remember(activeProject?.id) { mutableStateOf(activeProject?.description.orEmpty()) }
    var editContext by remember(activeProject?.id) { mutableStateOf(activeProject?.contextSummary.orEmpty()) }
    var editBackendUrl by remember(activeProject?.id) {
        mutableStateOf(activeProject?.backendUrl?.ifBlank { DEFAULT_NOVA_BACKEND_URL } ?: DEFAULT_NOVA_BACKEND_URL)
    }
    var editPlatform by remember(activeProject?.id) {
        mutableStateOf(ProjectPlatform.safeValueOf(activeProject?.platform.orEmpty()))
    }

    LaunchedEffect(activeProject) {
        if (activeProject != null) {
            editName = activeProject.name
            editDesc = activeProject.description
            editContext = activeProject.contextSummary
            editBackendUrl = activeProject.backendUrl.ifBlank { DEFAULT_NOVA_BACKEND_URL }
            editPlatform = ProjectPlatform.safeValueOf(activeProject.platform)
        }
    }

    if (showNewDialog) {
        CreateWorkspaceDialog(
            onDismiss = { showNewDialog = false },
            onCreate = { name, platform, desc, context ->
                showNewDialog = false
                onCreateProject(name, platform, desc, context)
            },
        )
    }

    projectPendingDelete?.let { target ->
        DestructiveConfirmationDialog(
            title = "Delete Workspace?",
            description = "Permanently delete '${target.name}' and detach its workspace memory?",
            confirmLabel = "Delete",
            onConfirm = {
                projectPendingDelete = null
                onDeleteProject(target.id)
            },
            onDismiss = { projectPendingDelete = null },
        )
    }

    if (showAppCheckDialog) {
        AppCheckRecoveryDialog(
            diagnostics = appCheckDiagnostics,
            onDismiss = { showAppCheckDialog = false },
            onRefresh = onRefreshAppCheck,
            onApplyDebugToken = onApplyDebugToken,
            onGenerateDeviceDebugToken = onGenerateDeviceDebugToken,
            onSwitchToRecaptcha = onSwitchAppCheckToRecaptcha,
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NovaAbyss)
            .novaBlueprintGrid(),
    ) {
        // Operator ID Header + Segmented Tabs
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(NovaObsidian.copy(alpha = 0.94f))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            NovaDeckPanel(accentColor = NovaVioletPrimary, borderColor = NovaOutline) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        val initial = userEmail.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "N"
                        Surface(
                            color = NovaVioletDeep,
                            shape = RoundedCornerShape(6.dp),
                            border = BorderStroke(1.dp, NovaVioletPrimary.copy(alpha = 0.65f)),
                            modifier = Modifier.size(38.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(initial, style = MaterialTheme.typography.titleLarge, color = NovaCyanAccent)
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = userEmail.ifBlank { "Operator" },
                                style = MaterialTheme.typography.titleSmall,
                                color = NovaTextPrimary,
                                maxLines = 1,
                            )
                            Text(
                                text = "UID // ${userId.take(12)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = NovaTextSecondary,
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = onSignOut,
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, NovaOutline),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("sign_out_button"),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("EXIT", style = MaterialTheme.typography.labelSmall)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    NovaStatusBadge(
                        label = "APP CHECK: ${if (appCheckDiagnostics.tokenReady) "OK" else "PENDING"}",
                        dotColor = if (appCheckDiagnostics.tokenReady) NovaEmerald else NovaAmber,
                    )
                    TextButton(
                        onClick = {
                            onRefreshAppCheck()
                            showAppCheckDialog = true
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("workspace_app_check_button"),
                    ) {
                        Text("TOKEN", style = MaterialTheme.typography.labelSmall, color = NovaCyanAccent)
                    }
                }
            }

            NovaSegmentedBar(
                tabs = listOf("SPACES", "MEMORY", "AUDIT"),
                selectedIndex = activeTab,
                onSelect = { activeTab = it },
                tagPrefix = "vault_tab",
            )
        }
        HorizontalDivider(color = NovaOutlineSubtle)

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            when (activeTab) {
                0 -> {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("// WORKSPACES", style = MaterialTheme.typography.labelSmall, color = NovaCyanAccent)
                            Button(
                                onClick = { showNewDialog = true },
                                shape = RoundedCornerShape(6.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = NovaVioletPrimary, contentColor = NovaOnViolet),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("new_workspace_button"),
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("NEW", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }

                    when (projectsState) {
                        is UiState.Loading -> item { CircularProgressIndicator(color = NovaCyanAccent, strokeWidth = 2.dp) }
                        is UiState.Error -> item { NovaErrorBanner(message = projectsState.message) }
                        is UiState.Success -> {
                            val list = projectsState.data
                            items(list, key = { it.id }) { proj ->
                                val isActive = proj.id == activeProject?.id
                                NovaDeckPanel(
                                    accentColor = if (isActive) NovaEmerald else NovaOutline,
                                    containerColor = if (isActive) NovaVioletDeep else NovaSurface,
                                    borderColor = if (isActive) NovaEmerald.copy(alpha = 0.55f) else NovaOutlineSubtle,
                                    onClick = { onSelectProject(proj.id) },
                                    modifier = Modifier.testTag("workspace_item_${proj.id}"),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(proj.name, style = MaterialTheme.typography.titleMedium, color = NovaTextPrimary)
                                            Text(
                                                text = ProjectPlatform.safeValueOf(proj.platform).label.uppercase(),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (isActive) NovaEmerald else NovaCyanAccent,
                                            )
                                        }
                                        if (isActive) {
                                            NovaStatusBadge(label = "ACTIVE", dotColor = NovaEmerald)
                                        }
                                        if (list.size > 1) {
                                            IconButton(
                                                onClick = { projectPendingDelete = proj },
                                                modifier = Modifier.minimumInteractiveComponentSize(),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.DeleteOutline,
                                                    contentDescription = "Delete ${proj.name}",
                                                    tint = NovaRoseError,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    if (activeProject == null) {
                        item {
                            NovaEmptyStateCard(
                                icon = Icons.Rounded.Save,
                                title = "No active workspace",
                                subtitle = "Create or select a workspace in the SPACES tab to configure persistent memory.",
                            )
                        }
                    } else {
                        item {
                            val backendUrlValidation = remember(editBackendUrl) {
                                runCatching { NovaSecurityGuard.validateBackendUrl(editBackendUrl) }
                            }
                            NovaDeckPanel(accentColor = NovaCyanAccent, borderColor = NovaOutline) {
                                Text("// PERSISTENT MEMORY", style = MaterialTheme.typography.labelSmall, color = NovaCyanAccent)
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    ProjectPlatform.entries.forEach { p ->
                                        FilterChip(
                                            selected = editPlatform == p,
                                            onClick = { editPlatform = p },
                                            label = { Text(p.label, style = MaterialTheme.typography.labelSmall) },
                                            shape = RoundedCornerShape(5.dp),
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = NovaVioletDeep,
                                                selectedLabelColor = NovaCyanAccent,
                                            ),
                                        )
                                    }
                                }
                                OutlinedTextField(
                                    value = editName,
                                    onValueChange = { editName = it },
                                    label = { Text("Workspace Name") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(6.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = NovaObsidian,
                                        unfocusedContainerColor = NovaObsidian,
                                    ),
                                )
                                OutlinedTextField(
                                    value = editContext,
                                    onValueChange = { editContext = it },
                                    label = { Text("Architecture Context & Memory") },
                                    minLines = 4,
                                    maxLines = 7,
                                    shape = RoundedCornerShape(6.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("project_context_input"),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = NovaObsidian,
                                        unfocusedContainerColor = NovaObsidian,
                                    ),
                                )
                                OutlinedTextField(
                                    value = editBackendUrl,
                                    onValueChange = { editBackendUrl = it },
                                    label = { Text("Backend HTTPS URL") },
                                    isError = backendUrlValidation.isFailure,
                                    supportingText = backendUrlValidation.exceptionOrNull()?.message?.let { err ->
                                        { Text(err, color = NovaRoseError) }
                                    },
                                    singleLine = true,
                                    shape = RoundedCornerShape(6.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = NovaObsidian,
                                        unfocusedContainerColor = NovaObsidian,
                                    ),
                                )
                                Button(
                                    onClick = {
                                        onUpdateProject(activeProject, editName, editPlatform, editDesc, editContext, editBackendUrl)
                                    },
                                    enabled = editName.isNotBlank() && backendUrlValidation.isSuccess,
                                    shape = RoundedCornerShape(6.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = NovaVioletPrimary, contentColor = NovaOnViolet),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("save_project_context_button"),
                                ) {
                                    Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("SAVE MEMORY", style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                }

                2 -> {
                    when (auditLogsState) {
                        is UiState.Loading -> item { CircularProgressIndicator(color = NovaCyanAccent, strokeWidth = 2.dp) }
                        is UiState.Error -> item { NovaErrorBanner(message = auditLogsState.message) }
                        is UiState.Success -> {
                            val logs = auditLogsState.data
                            if (logs.isEmpty()) {
                                item {
                                    NovaEmptyStateCard(
                                        icon = Icons.Rounded.History,
                                        title = "Audit Stream Empty",
                                        subtitle = "Studio operations, MCP tool calls, and workspace mutations appear here.",
                                        accent = NovaCyanAccent,
                                    )
                                }
                            } else {
                                items(logs, key = { it.id }) { log ->
                                    val color = when (log.status) {
                                        "SUCCESS" -> NovaEmerald
                                        "ERROR", "BLOCKED" -> NovaRoseError
                                        else -> NovaAmber
                                    }
                                    NovaDeckPanel(accentColor = color, borderColor = NovaOutlineSubtle) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = "${log.channel} // ${log.action}".uppercase(),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = NovaVioletBright,
                                                modifier = Modifier.weight(1f),
                                            )
                                            NovaStatusBadge(log.status, color)
                                        }
                                        if (log.target.isNotBlank()) {
                                            Text(
                                                text = "TARGET: ${log.target}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = NovaCyanAccent,
                                            )
                                        }
                                        Text(
                                            text = log.detail,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = NovaTextSecondary,
                                        )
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CreateWorkspaceDialog(
    onDismiss: () -> Unit,
    onCreate: (String, ProjectPlatform, String, String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    var context by remember { mutableStateOf("") }
    var platform by remember { mutableStateOf(ProjectPlatform.ROBLOX_STUDIO) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NovaSurface,
        shape = RoundedCornerShape(12.dp),
        title = { Text("NEW WORKSPACE", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Workspace Name") },
                    singleLine = true,
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier.testTag("dialog_workspace_name_input"),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ProjectPlatform.entries.forEach { p ->
                        FilterChip(
                            selected = platform == p,
                            onClick = { platform = p },
                            label = { Text(p.label, style = MaterialTheme.typography.labelSmall) },
                            shape = RoundedCornerShape(5.dp),
                        )
                    }
                }
                OutlinedTextField(
                    value = desc,
                    onValueChange = { desc = it },
                    label = { Text("Description") },
                    maxLines = 2,
                    shape = RoundedCornerShape(6.dp),
                )
                OutlinedTextField(
                    value = context,
                    onValueChange = { context = it },
                    label = { Text("Initial Architecture Context") },
                    maxLines = 3,
                    shape = RoundedCornerShape(6.dp),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(name.trim(), platform, desc.trim(), context.trim()) },
                enabled = name.isNotBlank(),
                shape = RoundedCornerShape(6.dp),
                colors = ButtonDefaults.buttonColors(containerColor = NovaVioletPrimary, contentColor = NovaOnViolet),
                modifier = Modifier.testTag("dialog_create_workspace_confirm"),
            ) {
                Text("CREATE", style = MaterialTheme.typography.labelLarge)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("CANCEL", style = MaterialTheme.typography.labelLarge, color = NovaTextSecondary)
            }
        },
    )
}
