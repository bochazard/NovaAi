package com.example.data.routing

import com.example.data.model.AutonomousPlanStep
import com.example.data.model.NovaAuditLog
import com.example.data.remote.NovaDispatchResult
import com.example.data.remote.NovaManifestInfo
import com.example.data.remote.NovaPluginStatusInfo
import com.example.data.remote.NovaPullResult
import com.example.data.remote.RobloxAccountLink

enum class ExecutionChannel(val label: String) {
    STUDIO_PLUGIN("Roblox Studio Plugin"),
    MCP_PROTOCOL("NOVA MCP"),
}

data class ExecutionRouteDecision(
    val channel: ExecutionChannel,
    val resolvedAction: String,
    val mcpToolName: String,
    val rationale: String,
)

object NovaExecutionRouter {

    private val ROBLOX_SERVICE_ROOTS = setOf(
        "Workspace",
        "ServerScriptService",
        "ReplicatedStorage",
        "StarterGui",
        "StarterPack",
        "StarterPlayer",
        "Lighting",
        "SoundService",
        "ReplicatedFirst",
        "ServerStorage",
        "Teams",
        "game",
    )

    private val STUDIO_PLUGIN_ACTIONS = setOf(
        "create_or_update_script",
        "create_instance",
        "set_properties",
        "delete_instance",
        "create_gui",
        "set_attribute",
        "add_tag",
    )

    fun isRobloxServicePath(path: String): Boolean {
        val root = path.trim().substringBefore('.').substringBefore('/')
        return root in ROBLOX_SERVICE_ROOTS
    }

    fun routeStep(step: AutonomousPlanStep): ExecutionRouteDecision {
        val platform = step.targetPlatform.trim().uppercase()
        val action = step.actionType.trim().lowercase()
        val path = step.targetPath.trim()

        val explicitlyExternal = platform in setOf("NOVA_MCP", "CODEBASE", "BACKEND_API") ||
            action == "mcp_dispatch" ||
            path.startsWith("http://", ignoreCase = true) ||
            path.startsWith("https://", ignoreCase = true) ||
            path.contains(".kt") ||
            path.contains(".ts") ||
            path.contains(".js") ||
            path.contains(".py") ||
            path.startsWith("src/")

        val isRobloxTarget = !explicitlyExternal && (
            platform == "ROBLOX_STUDIO" ||
                isRobloxServicePath(path) ||
                action in STUDIO_PLUGIN_ACTIONS
            )

        if (isRobloxTarget) {
            val mappedAction = when (action) {
                "create_or_update_script" -> "create_or_update_script"
                "set_properties" -> "set_properties"
                "delete_instance" -> "delete_instance"
                "create_gui", "create_instance" -> "create_instance"
                "inspect_project", "verify_system" -> "set_properties"
                else -> "create_instance"
            }
            return ExecutionRouteDecision(
                channel = ExecutionChannel.STUDIO_PLUGIN,
                resolvedAction = mappedAction,
                mcpToolName = "",
                rationale = "Roblox Studio target ($path) routed exclusively through NOVA CONNECT Studio Plugin.",
            )
        }

        val mcpTool = when {
            action == "mcp_dispatch" && path.startsWith("nova_") -> path
            platform == "CODEBASE" -> "nova_codebase_analyze"
            platform == "BACKEND_API" -> "nova_api_orchestrate"
            action == "verify_system" -> "nova_verify_system"
            else -> "nova_prompt"
        }

        return ExecutionRouteDecision(
            channel = ExecutionChannel.MCP_PROTOCOL,
            resolvedAction = action,
            mcpToolName = mcpTool,
            rationale = "Non-Roblox target ($platform) routed exclusively through NOVA MCP ($mcpTool).",
        )
    }

    fun buildStudioTelemetrySnapshot(
        manifest: NovaManifestInfo?,
        status: NovaPluginStatusInfo?,
        pullResult: NovaPullResult?,
        lastDispatch: NovaDispatchResult?,
        recentAuditLogs: List<NovaAuditLog>,
        robloxLink: RobloxAccountLink? = null,
    ): String = buildString {
        appendLine("=== LIVE NOVA STUDIO & BACKEND TELEMETRY ===")
        if (robloxLink != null && robloxLink.isConnected) {
            val placeDetail = if (robloxLink.placeId.isNotBlank()) {
                val exp = robloxLink.universeName.ifBlank { "Place" }
                ", linkedPlace=$exp (#${robloxLink.placeId})"
            } else {
                ""
            }
            appendLine("Linked Roblox Account: @${robloxLink.username} (${robloxLink.displayName}, userId=${robloxLink.robloxUserId}$placeDetail)")
        } else {
            appendLine("Linked Roblox Account: Not linked yet")
        }
        if (manifest != null) {
            appendLine("Manifest: engine=${manifest.engine}, version=${manifest.version}, reachable=${manifest.reachable}")
            appendLine("Supported Plugin Actions: ${manifest.supportedActions.ifEmpty { listOf("none reported") }.joinToString(", ")}")
        } else {
            appendLine("Manifest: Not fetched yet")
        }

        if (status != null) {
            appendLine(
                "Studio Plugin Connection: connected=${status.connected}, session=${status.studioSessionId}, " +
                    "place=${status.placeName}, pending=${status.pendingOperations}, lastHeartbeat=${status.lastHeartbeat}"
            )
        } else {
            appendLine("Studio Plugin Connection: Unknown (status unavailable)")
        }

        if (pullResult != null) {
            appendLine("Queued Studio Operations (${pullResult.operationsCount}):")
            if (pullResult.operationsSummary.isEmpty()) {
                appendLine("  - Queue is currently empty.")
            } else {
                pullResult.operationsSummary.forEachIndexed { idx, op ->
                    appendLine("  ${idx + 1}. $op")
                }
            }
        } else {
            appendLine("Queued Studio Operations: Not pulled yet")
        }

        if (lastDispatch != null) {
            appendLine("Last Dispatch Result: ok=${lastDispatch.ok}, http=${lastDispatch.httpCode}, summary=${lastDispatch.summary}")
        }

        val studioLogs = recentAuditLogs.take(8)
        if (studioLogs.isNotEmpty()) {
            appendLine("Recent Execution Audit Trail:")
            studioLogs.forEach { log ->
                appendLine("  - [${log.channel}/${log.status}] ${log.action} -> ${log.target}: ${log.detail}")
            }
        }
        appendLine("Transport Policy: Roblox Studio DataModel changes use NOVA CONNECT Plugin ONLY; all non-Roblox operations use NOVA MCP ONLY.")
    }

    fun buildDeterministicStudioAudit(
        manifest: NovaManifestInfo?,
        status: NovaPluginStatusInfo?,
        pullResult: NovaPullResult?,
        lastDispatch: NovaDispatchResult?,
        recentAuditLogs: List<NovaAuditLog>,
        robloxLink: RobloxAccountLink? = null,
    ): String = buildString {
        appendLine("Studio Operations Diagnostic")
        appendLine()
        if (robloxLink != null && robloxLink.isConnected) {
            val placeText = if (robloxLink.placeId.isNotBlank()) {
                " • ${robloxLink.universeName.ifBlank { "Place" }} (#${robloxLink.placeId})"
            } else {
                ""
            }
            appendLine("• Roblox Account: CONNECTED (@${robloxLink.username}, ID ${robloxLink.robloxUserId}$placeText).")
        } else {
            appendLine("• Roblox Account: Not linked — enter your Roblox username in NOVA CONNECT to bind your creator identity.")
        }
        appendLine(
            if (status?.connected == true) {
                "• Studio Connection: ONLINE (${status.placeName}, session ${status.studioSessionId})."
            } else {
                "• Studio Connection: OFFLINE/IDLE — Open Roblox Studio and click 'One-Click Connect' inside NOVA_CONNECT.server.lua to begin pulling operations."
            }
        )

        val queueCount = pullResult?.operationsCount ?: status?.pendingOperations ?: 0
        appendLine("• Pending Queue: $queueCount operation(s) awaiting Studio Plugin pickup.")
        pullResult?.operationsSummary?.forEachIndexed { index, op ->
            appendLine("   ${index + 1}. $op")
        }

        val actions = manifest?.supportedActions.orEmpty()
        if (actions.isNotEmpty()) {
            appendLine("• Backend Manifest Actions: ${actions.joinToString(", ")}")
        }

        val failedCount = recentAuditLogs.count { it.status == "ERROR" || it.status == "BLOCKED" }
        if (failedCount > 0) {
            appendLine("• Warning: $failedCount recent operation(s) failed or were blocked—inspect audit details before retrying.")
        }
        if (lastDispatch != null && !lastDispatch.ok) {
            appendLine("• Last Dispatch Issue: HTTP ${lastDispatch.httpCode} — ${lastDispatch.summary}")
        }
        appendLine("• Routing Boundary: Active — Roblox Studio actions route through NOVA CONNECT Plugin only; all external tools route through NOVA MCP only.")
    }
}
