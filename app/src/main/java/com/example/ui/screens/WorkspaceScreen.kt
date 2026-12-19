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
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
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
import com.example.ui.theme.NovaAbyss
import com.example.ui.theme.NovaAmber
import com.example.ui.theme.NovaCyanAccent
import com.example.ui.theme.NovaEmerald
import com.example.ui.theme.NovaObsidian
import com.example.ui.theme.NovaOnViolet
import com.example.ui.theme.NovaOutline
import com.example.ui.theme.NovaRoseError
import com.example.ui.theme.NovaSurfaceElevated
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
    isStandaloneMode: Boolean = false,
    serverTokenConfigured: Boolean = false,
    projectsState: UiState<List<NovaProject>>,
    activeProject: NovaProject?,
    auditLogsState: UiState<List<NovaAuditLog>>,
    appCheckDiagnostics: AppCheckDiagnostics = AppCheckDiagnostics(),
    onSelectProject: (String) -> Unit,
    onCreateProject: (String, ProjectPlatform, String, String) -> Unit,
    onUpdateProject: (NovaProject, String, ProjectPlatform, String, String, String) -> Unit,
    onDeleteProject: (String) -> Unit,
    onSaveServerToken: (String) -> Unit = {},
    onRefreshAppCheck: () -> Unit = {},
    onApplyDebugToken: (String) -> Unit = {},
    onGenerateDeviceDebugToken: () -> Unit = {},
    onSwitchAppCheckToRecaptcha: () -> Unit = {},
    onSignOut: () -> Unit,
) {
    var activeTab by remember { mutableIntStateOf(0) } // 0=Workspaces, 1=Memory, 2=Activity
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
            title = "Delete workspace?",
            description = "This permanently removes “${target.name}” and its saved memory.",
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
            .background(NovaAbyss),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            NovaDeckPanel {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        val initial = userEmail.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "N"
                        Surface(
                            color = NovaVioletDeep,
                            shape = CircleShape,
                            modifier = Modifier.size(44.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(initial, style = MaterialTheme.typography.titleLarge, color = NovaVioletBright)
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = userEmail.ifBlank { "Account" },
                                style = MaterialTheme.typography.titleSmall,
                                color = NovaTextPrimary,
                                maxLines = 1,
                            )
                            Text(
                                text = "ID ${userId.take(10)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = NovaTextSecondary,
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = onSignOut,
                        shape = RoundedCornerShape(99.dp),
                        border = BorderStroke(1.dp, NovaOutline),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("sign_out_button"),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Sign out", style = MaterialTheme.typography.labelMedium)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    NovaStatusBadge(
                        label = if (isStandaloneMode) "NOVA Server Engine" else "Firebase AI · Google",
                        dotColor = if (isStandaloneMode) NovaVioletPrimary else NovaEmerald,
                        modifier = Modifier.testTag("active_ai_engine_badge"),
                    )
                    if (!isStandaloneMode) {
                        TextButton(
                            onClick = {
                                onRefreshAppCheck()
                                showAppCheckDialog = true
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("workspace_app_check_button"),
                        ) {
                            Text(
                                text = if (appCheckDiagnostics.tokenReady) "App Check OK" else "App Check",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (appCheckDiagnostics.tokenReady) NovaEmerald else NovaAmber,
                            )
                        }
                    } else {
                        NovaStatusBadge(
                            label = if (serverTokenConfigured) "Token set" else "No token",
                            dotColor = if (serverTokenConfigured) NovaEmerald else NovaAmber,
                        )
                    }
                }
            }

            NovaSegmentedBar(
                tabs = listOf("Workspaces", "Memory", "Activity"),
                selectedIndex = activeTab,
                onSelect = { activeTab = it },
                tagPrefix = "vault_tab",
            )
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (activeTab) {
                0 -> {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "Your workspaces",
                                style = MaterialTheme.typography.titleMedium,
                                color = NovaTextPrimary,
                            )
                            Button(
                                onClick = { showNewDialog = true },
                                shape = RoundedCornerShape(99.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = NovaCyanAccent,
                                    contentColor = NovaObsidian,
                                ),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("new_workspace_button"),
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("New", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }

                    when (projectsState) {
                        is UiState.Loading -> item {
                            CircularProgressIndicator(color = NovaVioletPrimary, strokeWidth = 2.dp)
                        }
                        is UiState.Error -> item {
                            NovaErrorBanner(message = projectsState.message)
                        }
                        is UiState.Success -> {
                            val list = projectsState.data
                            items(list, key = { it.id }) { proj ->
                                val isActive = proj.id == activeProject?.id
                                NovaDeckPanel(
                                    containerColor = if (isActive) NovaSurfaceElevated else com.example.ui.theme.NovaSurface,
                                    borderColor = if (isActive) NovaOutline else com.example.ui.theme.NovaOutlineSubtle,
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
                                                text = ProjectPlatform.safeValueOf(proj.platform).label,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = NovaTextSecondary,
                                            )
                                        }
                                        if (isActive) {
                                            NovaStatusBadge(label = "Current", dotColor = NovaEmerald)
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
                                title = "No workspace selected",
                                subtitle = "Pick or create a workspace to save notes and instructions for NOVA.",
                            )
                        }
                    } else {
                        item {
                            val backendUrlValidation = remember(editBackendUrl) {
                                runCatching { NovaSecurityGuard.validateBackendUrl(editBackendUrl) }
                            }
                            NovaDeckPanel {
                                Text(
                                    text = "Workspace memory",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = NovaTextPrimary,
                                )
                                Text(
                                    text = "Give NOVA helpful context it should keep in mind for this project.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = NovaTextSecondary,
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    ProjectPlatform.entries.forEach { p ->
                                        FilterChip(
                                            selected = editPlatform == p,
                                            onClick = { editPlatform = p },
                                            label = { Text(p.label, style = MaterialTheme.typography.labelMedium) },
                                            shape = RoundedCornerShape(99.dp),
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = NovaVioletDeep,
                                                selectedLabelColor = NovaVioletBright,
                                            ),
                                        )
                                    }
                                }
                                OutlinedTextField(
                                    value = editName,
                                    onValueChange = { editName = it },
                                    label = { Text("Name") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = NovaObsidian,
                                        unfocusedContainerColor = NovaObsidian,
                                    ),
                                )
                                OutlinedTextField(
                                    value = editContext,
                                    onValueChange = { editContext = it },
                                    label = { Text("Instructions & memory") },
                                    minLines = 4,
                                    maxLines = 7,
                                    shape = RoundedCornerShape(12.dp),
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
                                    label = { Text("Server URL (HTTPS)") },
                                    isError = backendUrlValidation.isFailure,
                                    supportingText = backendUrlValidation.exceptionOrNull()?.message?.let { err ->
                                        { Text(err, color = NovaRoseError) }
                                    },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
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
                                    shape = RoundedCornerShape(99.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = NovaVioletPrimary,
                                        contentColor = NovaOnViolet,
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("save_project_context_button"),
                                ) {
                                    Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Save changes", style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                        if (isStandaloneMode) {
                            item {
                                var serverTokenInput by remember { mutableStateOf("") }
                                NovaDeckPanel {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = "NOVA Server token",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = NovaTextPrimary,
                                        )
                                        NovaStatusBadge(
                                            label = if (serverTokenConfigured) "Saved" else "Optional",
                                            dotColor = if (serverTokenConfigured) NovaEmerald else NovaAmber,
                                        )
                                    }
                                    Text(
                                        text = "Used only in NOVA Server Engine mode (no Google login). Stored locally on this device to authenticate Bearer requests with your server.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = NovaTextSecondary,
                                    )
                                    OutlinedTextField(
                                        value = serverTokenInput,
                                        onValueChange = { serverTokenInput = it },
                                        label = { Text("NOVA_SESSION_TOKEN") },
                                        singleLine = true,
                                        visualTransformation = PasswordVisualTransformation(),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("nova_server_token_input"),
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
                                            onClick = {
                                                onSaveServerToken(serverTokenInput)
                                                serverTokenInput = ""
                                            },
                                            enabled = serverTokenInput.isNotBlank(),
                                            shape = RoundedCornerShape(99.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = NovaVioletPrimary,
                                                contentColor = NovaOnViolet,
                                            ),
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .testTag("save_nova_server_token_button"),
                                        ) {
                                            Text("Save token", style = MaterialTheme.typography.labelLarge)
                                        }
                                        if (serverTokenConfigured) {
                                            OutlinedButton(
                                                onClick = {
                                                    onSaveServerToken("")
                                                    serverTokenInput = ""
                                                },
                                                shape = RoundedCornerShape(99.dp),
                                                border = BorderStroke(1.dp, NovaOutline),
                                                modifier = Modifier
                                                    .height(48.dp)
                                                    .testTag("clear_nova_server_token_button"),
                                            ) {
                                                Text("Clear", style = MaterialTheme.typography.labelLarge)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                2 -> {
                    when (auditLogsState) {
                        is UiState.Loading -> item {
                            CircularProgressIndicator(color = NovaVioletPrimary, strokeWidth = 2.dp)
                        }
                        is UiState.Error -> item {
                            NovaErrorBanner(message = auditLogsState.message)
                        }
                        is UiState.Success -> {
                            val logs = auditLogsState.data
                            if (logs.isEmpty()) {
                                item {
                                    NovaEmptyStateCard(
                                        icon = Icons.Rounded.History,
                                        title = "No activity yet",
                                        subtitle = "Studio actions, tool calls, and workspace edits will appear here.",
                                        accent = NovaVioletPrimary,
                                    )
                                }
                            } else {
                                items(logs, key = { it.id }) { log ->
                                    val color = when (log.status) {
                                        "SUCCESS" -> NovaEmerald
                                        "ERROR", "BLOCKED" -> NovaRoseError
                                        else -> NovaAmber
                                    }
                                    NovaDeckPanel {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = log.action.ifBlank { log.channel },
                                                style = MaterialTheme.typography.titleSmall,
                                                color = NovaTextPrimary,
                                                modifier = Modifier.weight(1f),
                                            )
                                            NovaStatusBadge(
                                                label = log.status.lowercase().replaceFirstChar { it.uppercase() },
                                                dotColor = color,
                                            )
                                        }
                                        if (log.target.isNotBlank()) {
                                            Text(
                                                text = log.target,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = NovaVioletBright,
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
        containerColor = NovaSurfaceElevated,
        shape = RoundedCornerShape(22.dp),
        title = { Text("New workspace", style = MaterialTheme.typography.headlineSmall) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("dialog_workspace_name_input"),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ProjectPlatform.entries.forEach { p ->
                        FilterChip(
                            selected = platform == p,
                            onClick = { platform = p },
                            label = { Text(p.label, style = MaterialTheme.typography.labelMedium) },
                            shape = RoundedCornerShape(99.dp),
                        )
                    }
                }
                OutlinedTextField(
                    value = desc,
                    onValueChange = { desc = it },
                    label = { Text("Short description") },
                    maxLines = 2,
                    shape = RoundedCornerShape(12.dp),
                )
                OutlinedTextField(
                    value = context,
                    onValueChange = { context = it },
                    label = { Text("Notes for NOVA (optional)") },
                    maxLines = 3,
                    shape = RoundedCornerShape(12.dp),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(name.trim(), platform, desc.trim(), context.trim()) },
                enabled = name.isNotBlank(),
                shape = RoundedCornerShape(99.dp),
                colors = ButtonDefaults.buttonColors(containerColor = NovaVioletPrimary, contentColor = NovaOnViolet),
                modifier = Modifier.testTag("dialog_create_workspace_confirm"),
            ) {
                Text("Create", style = MaterialTheme.typography.labelLarge)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", style = MaterialTheme.typography.labelLarge, color = NovaTextSecondary)
            }
        },
    )
}
