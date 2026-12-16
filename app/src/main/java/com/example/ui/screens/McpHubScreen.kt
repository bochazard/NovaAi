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
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.example.data.model.McpToolSpec
import com.example.data.model.NovaProject
import com.example.data.remote.NovaDispatchResult
import com.example.data.templates.NovaEcosystemAssets
import com.example.ui.UiState
import com.example.ui.components.DestructiveConfirmationDialog
import com.example.ui.components.NovaCodeViewer
import com.example.ui.components.NovaStatusBadge
import com.example.ui.theme.NovaAbyss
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
fun McpHubScreen(
    activeProject: NovaProject?,
    mcpDispatchState: UiState<NovaDispatchResult>?,
    onDispatchTool: (toolName: String, argsJson: String) -> Unit,
) {
    val tools = NovaEcosystemAssets.mcpTools
    var selectedTool by remember { mutableStateOf(tools.first()) }
    var argsJson by remember { mutableStateOf(tools.first().samplePayloadJson) }
    var showDestructiveConfirm by remember { mutableStateOf(false) }

    val backendUrl = activeProject?.backendUrl?.ifBlank { DEFAULT_NOVA_BACKEND_URL } ?: DEFAULT_NOVA_BACKEND_URL
    val mcpServerCode = remember(backendUrl) { NovaEcosystemAssets.mcpServerSource(backendUrl) }
    val mcpClientJson = remember(backendUrl) { NovaEcosystemAssets.mcpClientConfigJson(backendUrl) }

    if (showDestructiveConfirm) {
        DestructiveConfirmationDialog(
            title = "Confirm Destructive MCP Call",
            description = "The MCP tool '${selectedTool.name}' modifies or deletes project instances. Proceed with dispatch to NOVA Engine?",
            confirmLabel = "Dispatch MCP Tool",
            onConfirm = {
                showDestructiveConfirm = false
                onDispatchTool(selectedTool.name, argsJson)
            },
            onDismiss = { showDestructiveConfirm = false },
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(NovaObsidian, NovaAbyss))),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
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
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Hub, contentDescription = null, tint = NovaEmerald)
                            Spacer(Modifier.width(8.dp))
                            Text("NOVA MCP Hub", style = MaterialTheme.typography.headlineSmall)
                        }
                        NovaStatusBadge("mcp/2025-03", NovaEmerald)
                    }
                    Text(
                        text = "Official Model Context Protocol bridge for non-Roblox tasks (codebases, APIs, verification, and read-only telemetry). Roblox Studio connections & edits run exclusively via NOVA CONNECT Plugin.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // Tool Registry & Interactive Dispatcher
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
                    Text("Authorized MCP Tool Dispatcher", style = MaterialTheme.typography.titleLarge)

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        tools.forEach { tool ->
                            FilterChip(
                                selected = selectedTool.name == tool.name,
                                onClick = {
                                    selectedTool = tool
                                    argsJson = tool.samplePayloadJson
                                },
                                label = { Text(tool.name) },
                                modifier = Modifier.testTag("mcp_tool_${tool.name}"),
                            )
                        }
                    }

                    McpToolDetailBanner(selectedTool)

                    OutlinedTextField(
                        value = argsJson,
                        onValueChange = { argsJson = it },
                        label = { Text("JSON Arguments") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("mcp_args_input"),
                        minLines = 3,
                        maxLines = 7,
                        textStyle = MaterialTheme.typography.labelMedium,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = NovaObsidian,
                            unfocusedContainerColor = NovaObsidian,
                        ),
                    )

                    Button(
                        onClick = {
                            if (selectedTool.destructive) {
                                showDestructiveConfirm = true
                            } else {
                                onDispatchTool(selectedTool.name, argsJson)
                            }
                        },
                        enabled = mcpDispatchState !is UiState.Loading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("execute_mcp_tool_button"),
                    ) {
                        if (mcpDispatchState is UiState.Loading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Dispatching MCP Call...")
                        } else {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Execute MCP Tool")
                        }
                    }

                    when (mcpDispatchState) {
                        is UiState.Success -> {
                            val res = mcpDispatchState.data
                            NovaCodeViewer(
                                title = "MCP Response (HTTP ${res.httpCode})",
                                language = "json",
                                code = res.rawJson,
                                copyTag = "copy_mcp_response",
                            )
                        }
                        is UiState.Error -> {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = MaterialTheme.shapes.small,
                            ) {
                                Text(
                                    text = mcpDispatchState.message,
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

        // Client Setup & Server Source
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = NovaSurfaceElevated),
                border = BorderStroke(1.dp, NovaCyanAccent.copy(alpha = 0.35f)),
                shape = MaterialTheme.shapes.large,
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Terminal, contentDescription = null, tint = NovaCyanAccent)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "External Client Setup (Claude / Cursor / VS Code)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Text(
                        text = "Install '@modelcontextprotocol/sdk', save nova-mcp-server.mjs locally, and add this configuration block to your MCP client settings:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    NovaCodeViewer(
                        title = "mcp-client-config.json",
                        language = "json",
                        code = mcpClientJson,
                        copyTag = "copy_mcp_config",
                    )
                    NovaCodeViewer(
                        title = "nova-mcp-server.mjs",
                        language = "javascript",
                        code = mcpServerCode,
                        copyTag = "copy_mcp_server_js",
                    )
                }
            }
        }
    }
}

@Composable
private fun McpToolDetailBanner(tool: McpToolSpec) {
    Surface(
        color = NovaSurfaceElevated,
        shape = MaterialTheme.shapes.small,
        border = BorderStroke(1.dp, NovaOutline),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(tool.category, style = MaterialTheme.typography.labelSmall, color = NovaVioletBright)
                if (tool.destructive) {
                    NovaStatusBadge("Requires Confirmation", NovaRoseError)
                }
            }
            Text(tool.description, style = MaterialTheme.typography.bodySmall)
            Text(
                text = "Params: ${tool.requiredParams.joinToString(", ")}",
                style = MaterialTheme.typography.labelSmall,
                color = NovaCyanAccent,
            )
        }
    }
}
