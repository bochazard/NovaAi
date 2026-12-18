package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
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
import com.example.data.model.NovaAuditLog
import com.example.data.model.NovaProject
import com.example.data.model.ProjectPlatform
import com.example.data.remote.NovaSecurityGuard
import com.example.security.AppCheckDiagnostics
import com.example.ui.UiState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.rounded.History
import com.example.ui.components.DestructiveConfirmationDialog
import com.example.ui.components.NovaEmptyStateCard
import com.example.ui.components.NovaErrorBanner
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

    val targetToDelete = projectPendingDelete
    if (targetToDelete != null) {
        val target = targetToDelete
        DestructiveConfirmationDialog(
            title = "Delete Workspace?",
            description = "Permanently delete '${target.name}' and detach its workspace context?",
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

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(NovaObsidian, NovaAbyss))),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Account & Zero-Trust Session Card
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
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            val initial = userEmail.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "N"
                            Surface(
                                color = NovaVioletDeep,
                                shape = CircleShape,
                                border = BorderStroke(1.5.dp, NovaVioletBright.copy(alpha = 0.5f)),
                                modifier = Modifier.size(44.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = initial,
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = NovaVioletBright,
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Authenticated Operator", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = userEmail.ifBlank { "Google Account" },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = NovaCyanAccent,
                                )
                                Text(
                                    text = "UID: ${userId.take(12)}...",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = onSignOut,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("sign_out_button"),
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Sign Out")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        NovaStatusBadge(
                            label = "App Check: ${if (appCheckDiagnostics.tokenReady) "Verified" else "Attention"}",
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
                            Text("Configure Token")
                        }
                    }
                }
            }
        }

        // Workspaces Selector
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = NovaSurface),
                border = BorderStroke(1.dp, NovaOutline),
                shape = MaterialTheme.shapes.large,
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Project Workspaces", style = MaterialTheme.typography.titleLarge)
                        Button(
                            onClick = { showNewDialog = true },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("new_workspace_button"),
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("New")
                        }
                    }

                    when (projectsState) {
                        is UiState.Loading -> CircularProgressIndicator()
                        is UiState.Error -> Text(projectsState.message, color = NovaRoseError)
                        is UiState.Success -> {
                            val list = projectsState.data
                            list.forEach { proj ->
                                val isActive = proj.id == activeProject?.id
                                Surface(
                                    onClick = { onSelectProject(proj.id) },
                                    color = if (isActive) NovaSurfaceElevated else NovaObsidian,
                                    shape = MaterialTheme.shapes.medium,
                                    border = BorderStroke(1.dp, if (isActive) NovaVioletBright else NovaOutline),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("workspace_item_${proj.id}"),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        if (isActive) {
                                            Icon(
                                                imageVector = Icons.Rounded.CheckCircle,
                                                contentDescription = "Active workspace",
                                                tint = NovaEmerald,
                                                modifier = Modifier.size(20.dp),
                                            )
                                            Spacer(Modifier.width(10.dp))
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(proj.name, style = MaterialTheme.typography.titleMedium)
                                            Text(
                                                text = ProjectPlatform.safeValueOf(proj.platform).label,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = NovaCyanAccent,
                                            )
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
            }
        }

        // Active Project Context Memory Editor
        if (activeProject != null) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = NovaSurface),
                    border = BorderStroke(1.dp, NovaOutline),
                    shape = MaterialTheme.shapes.large,
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text("Persistent Project Memory", style = MaterialTheme.typography.titleLarge)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ProjectPlatform.entries.forEach { p ->
                                FilterChip(
                                    selected = editPlatform == p,
                                    onClick = { editPlatform = p },
                                    label = { Text(p.label) },
                                )
                            }
                        }
                        OutlinedTextField(
                            value = editName,
                            onValueChange = { editName = it },
                            label = { Text("Project Name") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = NovaObsidian,
                                unfocusedContainerColor = NovaObsidian,
                            ),
                        )
                        OutlinedTextField(
                            value = editContext,
                            onValueChange = { editContext = it },
                            label = { Text("Architectural Context & Memory") },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("project_context_input"),
                            minLines = 3,
                            maxLines = 6,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = NovaObsidian,
                                unfocusedContainerColor = NovaObsidian,
                            ),
                        )
                        val backendUrlValidation = remember(editBackendUrl) {
                            runCatching { NovaSecurityGuard.validateBackendUrl(editBackendUrl) }
                        }
                        OutlinedTextField(
                            value = editBackendUrl,
                            onValueChange = { editBackendUrl = it },
                            label = { Text("NOVA Backend HTTPS URL") },
                            isError = backendUrlValidation.isFailure,
                            supportingText = backendUrlValidation.exceptionOrNull()?.message?.let { errMsg ->
                                { Text(errMsg, color = NovaRoseError) }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = NovaObsidian,
                                unfocusedContainerColor = NovaObsidian,
                            ),
                        )
                        Button(
                            onClick = {
                                onUpdateProject(
                                    activeProject,
                                    editName,
                                    editPlatform,
                                    editDesc,
                                    editContext,
                                    editBackendUrl,
                                )
                            },
                            enabled = editName.isNotBlank() && backendUrlValidation.isSuccess,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("save_project_context_button"),
                        ) {
                            Icon(Icons.Rounded.Save, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Save Workspace Memory")
                        }
                    }
                }
            }
        }

        // Security & Execution Audit Trail
        item {
            NovaSectionHeader(
                title = "Audit Trail",
                subtitle = "Verified execution & security events",
                icon = Icons.Rounded.Security,
                accent = NovaVioletBright,
            )
        }

        when (auditLogsState) {
            is UiState.Loading -> item { CircularProgressIndicator(color = NovaVioletBright) }
            is UiState.Error -> item { NovaErrorBanner(message = auditLogsState.message) }
            is UiState.Success -> {
                val logs = auditLogsState.data
                if (logs.isEmpty()) {
                    item {
                        NovaEmptyStateCard(
                            icon = Icons.Rounded.History,
                            title = "No audit events yet",
                            subtitle = "Studio operations, MCP connections, and workspace changes will appear here.",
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
                        Surface(
                            color = NovaSurface,
                            shape = MaterialTheme.shapes.medium,
                            border = BorderStroke(1.dp, NovaOutline),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "${log.channel} • ${log.action}",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = NovaVioletBright,
                                    )
                                    NovaStatusBadge(log.status, color)
                                }
                                if (log.target.isNotBlank()) {
                                    Text(
                                        text = "Target: ${log.target}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = NovaCyanAccent,
                                    )
                                }
                                Text(
                                    text = log.detail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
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
        title = { Text("Create NOVA Workspace", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Workspace Name") },
                    singleLine = true,
                    modifier = Modifier.testTag("dialog_workspace_name_input"),
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ProjectPlatform.entries.forEach { p ->
                        FilterChip(
                            selected = platform == p,
                            onClick = { platform = p },
                            label = { Text(p.label) },
                        )
                    }
                }
                OutlinedTextField(
                    value = desc,
                    onValueChange = { desc = it },
                    label = { Text("Description") },
                    maxLines = 2,
                )
                OutlinedTextField(
                    value = context,
                    onValueChange = { context = it },
                    label = { Text("Initial Architecture Context") },
                    maxLines = 3,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(name.trim(), platform, desc.trim(), context.trim()) },
                enabled = name.isNotBlank(),
                modifier = Modifier.testTag("dialog_create_workspace_confirm"),
            ) {
                Text("Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}
