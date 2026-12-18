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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import android.content.Intent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.mcp.NovaMcpClient
import com.example.data.mcp.NovaMcpRegistry
import kotlinx.coroutines.launch
import com.example.data.model.DEFAULT_NOVA_BACKEND_URL
import com.example.data.model.NovaProject
import com.example.data.remote.RobloxAccountLink
import com.example.ui.BackendState
import com.example.ui.UiState
import com.example.ui.components.NovaRichMarkdownContent
import com.example.ui.components.NovaStatusBadge
import com.example.ui.theme.NovaAbyss
import com.example.ui.theme.NovaAmber
import com.example.ui.theme.NovaCyanAccent
import com.example.ui.theme.NovaEmerald
import com.example.ui.theme.NovaObsidian
import com.example.ui.theme.NovaOutline
import com.example.ui.theme.NovaSurface
import com.example.ui.theme.NovaSurfaceElevated
import com.example.ui.theme.NovaVioletBright

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun McpHubScreen(
    activeProject: NovaProject?,
    backendState: BackendState,
    robloxLink: RobloxAccountLink = RobloxAccountLink(),
    studioAnalysisState: UiState<String>?,
    onConnectPlugin: (endpointUrl: String) -> Unit,
    onAnalyzeOperations: () -> Unit,
) {
    val savedUrl = activeProject?.backendUrl?.ifBlank { DEFAULT_NOVA_BACKEND_URL } ?: DEFAULT_NOVA_BACKEND_URL
    var endpointInput by remember(activeProject?.id, savedUrl) {
        mutableStateOf(savedUrl)
    }
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var universalEndpoint by remember { mutableStateOf("") }
    var mcpConnection by remember { mutableStateOf<NovaMcpClient.Connection?>(null) }
    var mcpConnecting by remember { mutableStateOf(false) }
    var mcpError by remember { mutableStateOf<String?>(null) }
    var permissionRevision by remember { mutableStateOf(0) }
    val isConnectingOrAnalyzing = backendState.isRefreshing || studioAnalysisState is UiState.Loading
    val manifestReachable = backendState.manifest?.reachable == true

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(NovaObsidian, NovaAbyss))),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Universal MCP server connection (separate from NOVA CONNECT plugin)
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = NovaSurface),
                border = BorderStroke(1.dp, if (mcpConnection != null) NovaEmerald.copy(alpha = 0.5f) else NovaVioletBright.copy(alpha = 0.35f)),
                shape = MaterialTheme.shapes.large,
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("Universal MCP Servers", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(
                        "Connect any MCP server that exposes a Streamable HTTP endpoint. This connection is independent of the Roblox plugin.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = universalEndpoint,
                        onValueChange = { universalEndpoint = it },
                        label = { Text("MCP server URL") },
                        placeholder = { Text("https://server.example/mcp") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("universal_mcp_endpoint"),
                    )
                    Button(
                        onClick = {
                            scope.launch {
                                mcpConnecting = true
                                mcpError = null
                                mcpConnection = null
                                try {
                                    val client = NovaMcpClient(universalEndpoint.trim())
                                    try {
                                        val connection = client.connect()
                                        NovaMcpRegistry.register(universalEndpoint.trim(), client, connection)
                                        mcpConnection = connection
                                    } catch (first: Throwable) {
                                        if (first.message.orEmpty().contains("authentication", ignoreCase = true) ||
                                            first.message.orEmpty().contains("HTTP 401") ||
                                            first.message.orEmpty().contains("HTTP 403")) {
                                            val authorizationUrl = client.beginOAuth()
                                            context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(authorizationUrl)))
                                            mcpError = "Complete sign-in in your browser. Return to NOVA when authorized, then tap Reconnect."
                                        } else throw first
                                    }
                                } catch (error: Throwable) {
                                    mcpError = error.message ?: "Could not connect to MCP server."
                                } finally {
                                    mcpConnecting = false
                                }
                            }
                        },
                        enabled = universalEndpoint.startsWith("http") && !mcpConnecting,
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    ) {
                        if (mcpConnecting) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        else Text("Connect & Discover Tools")
                    }
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                mcpConnecting = true
                                mcpError = null
                                try {
                                    val client = NovaMcpClient(universalEndpoint.trim())
                                    val connection = client.connect()
                                    NovaMcpRegistry.register(universalEndpoint.trim(), client, connection)
                                    mcpConnection = connection
                                } catch (error: Throwable) {
                                    mcpError = error.message ?: "Reconnect failed."
                                } finally { mcpConnecting = false }
                            }
                        },
                        enabled = universalEndpoint.startsWith("http") && !mcpConnecting,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Reconnect") }
                    mcpError?.let {
                        Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                    mcpConnection?.let { connection ->
                        Text("Connected • ${connection.tools.size} tools discovered", color = NovaEmerald, fontWeight = FontWeight.SemiBold)
                        Text("Tool permissions", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("Always allow runs tools automatically. Ask and Block keep them out of automatic execution.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        permissionRevision
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(onClick = {
                                NovaMcpRegistry.allTools().filter { it.serverLabel == universalEndpoint.trim() }.forEach {
                                    NovaMcpRegistry.setPermission(it.exposedName, NovaMcpRegistry.Permission.ALWAYS_ALLOW)
                                }
                                permissionRevision++
                            }) { Text("Always allow all") }
                            OutlinedButton(onClick = {
                                NovaMcpRegistry.allTools().filter { it.serverLabel == universalEndpoint.trim() }.forEach {
                                    NovaMcpRegistry.setPermission(it.exposedName, NovaMcpRegistry.Permission.NEEDS_APPROVAL)
                                }
                                permissionRevision++
                            }) { Text("Ask each time") }
                        }
                        connection.tools.forEach { tool ->
                            val exposed = NovaMcpRegistry.allTools().firstOrNull {
                                it.serverLabel == universalEndpoint.trim() && it.remoteName == tool.name
                            }?.exposedName
                            val permission = exposed?.let(NovaMcpRegistry::permission) ?: NovaMcpRegistry.Permission.NEEDS_APPROVAL
                            Column(verticalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                                Text(tool.name, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                                if (tool.description.isNotBlank()) Text(tool.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("Permission: " + permission.name.replace('_', ' '), color = NovaVioletBright, style = MaterialTheme.typography.labelSmall)
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    OutlinedButton(onClick = { exposed?.let { NovaMcpRegistry.setPermission(it, NovaMcpRegistry.Permission.ALWAYS_ALLOW) }; permissionRevision++ }) { Text("Always") }
                                    OutlinedButton(onClick = { exposed?.let { NovaMcpRegistry.setPermission(it, NovaMcpRegistry.Permission.NEEDS_APPROVAL) }; permissionRevision++ }) { Text("Ask") }
                                    OutlinedButton(onClick = { exposed?.let { NovaMcpRegistry.setPermission(it, NovaMcpRegistry.Permission.BLOCKED) }; permissionRevision++ }) { Text("Block") }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Connect Plugin Header + MCP Endpoint Binding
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = if (manifestReachable) NovaEmerald.copy(alpha = 0.18f) else NovaSurfaceElevated,
                                border = BorderStroke(
                                    1.dp,
                                    if (manifestReachable) NovaEmerald else NovaVioletBright.copy(alpha = 0.4f),
                                ),
                                modifier = Modifier.size(40.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Hub,
                                        contentDescription = "Connect MCP Plugin",
                                        tint = if (manifestReachable) NovaEmerald else NovaVioletBright,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                            Column {
                                Text(
                                    text = "Connect Plugin",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = if (manifestReachable) "Plugin Linked • AI Operations Ready" else "Place an MCP Endpoint to Connect",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (manifestReachable) NovaEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        NovaStatusBadge(
                            label = if (manifestReachable) "Connected" else "Standby",
                            dotColor = if (manifestReachable) NovaEmerald else NovaAmber,
                        )
                    }

                    Text(
                        text = "MCP is the primary connection for exposed tools and services (including GitHub when your MCP server provides GitHub tools). If the MCP endpoint is unavailable, use the NOVA CONNECT Roblox Studio plugin as the alternate Studio connection, then reconnect and retry. NOVA verifies the bridge before showing operations.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    OutlinedTextField(
                        value = endpointInput,
                        onValueChange = { endpointInput = it },
                        label = { Text("MCP Endpoint URL") },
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
                            .height(50.dp)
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
                            Text("Connecting & Analyzing Operations...", fontWeight = FontWeight.SemiBold)
                        } else {
                            Icon(Icons.Rounded.Link, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Connect Plugin & Analyze Operations", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Live Connected Plugin & Queue Snapshot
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
                        Text(
                            text = "Connected Operations Telemetry",
                            style = MaterialTheme.typography.titleMedium,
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

                    val pendingOps = backendState.pullResult?.operationsSummary.orEmpty()
                    if (pendingOps.isNotEmpty()) {
                        Surface(
                            color = NovaObsidian,
                            shape = MaterialTheme.shapes.medium,
                            border = BorderStroke(1.dp, NovaOutline),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = "Pending Studio Operations (${pendingOps.size})",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = NovaCyanAccent,
                                )
                                pendingOps.forEachIndexed { idx, summary ->
                                    Text(
                                        text = "${idx + 1}. $summary",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }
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
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                    }
                }
            }
        }

        // AI Operations Analysis Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = NovaSurfaceElevated),
                border = BorderStroke(1.dp, NovaVioletBright.copy(alpha = 0.35f)),
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.testTag("mcp_ai_analysis_card"),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = NovaVioletBright,
                            )
                            Text(
                                text = "NOVA AI Operations Analysis",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        if (studioAnalysisState is UiState.Success) {
                            IconButton(
                                onClick = { clipboard.setText(AnnotatedString(studioAnalysisState.data)) },
                                modifier = Modifier.minimumInteractiveComponentSize(),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = "Copy AI analysis report",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }

                    when (studioAnalysisState) {
                        is UiState.Loading -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.padding(vertical = 8.dp),
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = NovaVioletBright,
                                    strokeWidth = 2.dp,
                                )
                                Text(
                                    text = "Inspecting endpoint, Studio bridge health, queued operations, and routing invariants...",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        is UiState.Success -> {
                            NovaRichMarkdownContent(content = studioAnalysisState.data)
                        }
                        is UiState.Error -> {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = MaterialTheme.shapes.small,
                            ) {
                                Text(
                                    text = studioAnalysisState.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(12.dp),
                                )
                            }
                        }
                        null -> {
                            Text(
                                text = "Connect an MCP endpoint above to automatically inspect and analyze all operations across NOVA CONNECT and Roblox Studio.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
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
