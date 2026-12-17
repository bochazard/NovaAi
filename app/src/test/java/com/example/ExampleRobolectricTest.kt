package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.AutonomousPlanStep
import com.example.data.model.DEFAULT_NOVA_BACKEND_URL
import com.example.data.model.NovaAuditLog
import com.example.data.remote.NovaManifestInfo
import com.example.data.remote.NovaPluginStatusInfo
import com.example.data.remote.NovaPullResult
import com.example.data.remote.NovaSecurityGuard
import com.example.data.remote.RobloxAccountLink
import com.example.data.remote.RobloxConnectionStore
import com.example.data.remote.RobloxOAuthHelper
import com.example.data.routing.ExecutionChannel
import com.example.data.routing.NovaExecutionRouter
import com.example.data.templates.NovaEcosystemAssets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read app name and version from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("NOVA AI", appName)
        assertEquals("1.2.1", BuildConfig.VERSION_NAME)
        assertEquals(22, BuildConfig.VERSION_CODE)
    }

    @Test
    fun `studio plugin and mcp server assets include backend url and no hardcoded secrets`() {
        val luaPlugin = NovaEcosystemAssets.robloxStudioPluginSource(DEFAULT_NOVA_BACKEND_URL)
        assertTrue(luaPlugin.contains(DEFAULT_NOVA_BACKEND_URL))
        assertTrue(luaPlugin.contains("ChangeHistoryService"))
        assertTrue(luaPlugin.contains("create_or_update_script"))
        assertTrue(luaPlugin.contains("PointLight"))
        assertFalse(luaPlugin.contains("loadstring("))
        assertFalse(luaPlugin.contains("AIza"))

        val mcpServer = NovaEcosystemAssets.mcpServerSource(DEFAULT_NOVA_BACKEND_URL)
        assertTrue(mcpServer.contains(DEFAULT_NOVA_BACKEND_URL))
        assertTrue(mcpServer.contains("/api/roblox/plugin/mcp/dispatch"))
        assertTrue(mcpServer.contains("process.env.NOVA_SESSION_TOKEN"))
        assertFalse(mcpServer.contains("nova_studio_dispatch"))
        assertFalse(mcpServer.contains("AIza"))
        assertTrue(NovaEcosystemAssets.mcpTools.none { it.name == "nova_studio_dispatch" })
    }

    @Test
    fun `security guard enforces https and blocks private hosts and embedded creds`() {
        assertEquals(
            DEFAULT_NOVA_BACKEND_URL,
            NovaSecurityGuard.validateBackendUrl("$DEFAULT_NOVA_BACKEND_URL/")
        )
        assertThrows(IllegalArgumentException::class.java) {
            NovaSecurityGuard.validateBackendUrl("http://example.com")
        }
        assertThrows(IllegalArgumentException::class.java) {
            NovaSecurityGuard.validateBackendUrl("https://127.0.0.1:8080")
        }
        assertThrows(IllegalArgumentException::class.java) {
            NovaSecurityGuard.validateBackendUrl("https://192.168.1.10/api")
        }
        assertThrows(IllegalArgumentException::class.java) {
            NovaSecurityGuard.validateBackendUrl("https://user:secret@example.com")
        }
    }

    @Test
    fun `security guard redacts sensitive fields from backend json responses`() {
        val raw = """
            {
              "engine": "nova-engine",
              "version": "2.1.0",
              "apiKey": "super-secret-key",
              "nested": {
                "systemPrompt": "private prompt",
                "database_url": "postgres://secret",
                "status": "ok"
              }
            }
        """.trimIndent()
        val sanitized = NovaSecurityGuard.sanitizeJsonForDisplay(raw)
        assertTrue(sanitized.contains("nova-engine"))
        assertTrue(sanitized.contains("\"status\": \"ok\""))
        assertFalse(sanitized.contains("super-secret-key"))
        assertFalse(sanitized.contains("private prompt"))
        assertFalse(sanitized.contains("postgres://secret"))
        assertTrue(sanitized.contains("[REDACTED]"))
    }

    @Test
    fun `security guard redacts sensitive exception messages`() {
        val leakedUrl = RuntimeException("Failed connecting to https://internal.example.com/secret?token=abc")
        assertEquals(
            "Fallback error",
            NovaSecurityGuard.sanitizeExceptionMessage(leakedUrl, "Fallback error")
        )
        val safeErr = RuntimeException("Network timeout")
        assertEquals(
            "Network timeout",
            NovaSecurityGuard.sanitizeExceptionMessage(safeErr, "Fallback error")
        )
    }

    @Test
    fun `execution router isolates roblox studio to plugin and external tasks to mcp`() {
        val studioStep = AutonomousPlanStep(
            stepNumber = 1,
            title = "Create Guardian Script",
            targetPlatform = "ROBLOX_STUDIO",
            actionType = "create_or_update_script",
            targetPath = "ServerScriptService.GuardianController",
            payloadPreview = "--!strict\nprint('ok')",
            verificationCheck = "Check ServerScriptService",
            requiresConfirmation = false,
        )
        val studioRoute = NovaExecutionRouter.routeStep(studioStep)
        assertEquals(ExecutionChannel.STUDIO_PLUGIN, studioRoute.channel)
        assertEquals("create_or_update_script", studioRoute.resolvedAction)
        assertEquals("", studioRoute.mcpToolName)

        val codebaseStep = AutonomousPlanStep(
            stepNumber = 2,
            title = "Audit Backend Server",
            targetPlatform = "CODEBASE",
            actionType = "mcp_dispatch",
            targetPath = "src/server.ts",
            payloadPreview = """{"goal":"verify auth"}""",
            verificationCheck = "Run tests",
            requiresConfirmation = false,
        )
        val codebaseRoute = NovaExecutionRouter.routeStep(codebaseStep)
        assertEquals(ExecutionChannel.MCP_PROTOCOL, codebaseRoute.channel)
        assertEquals("nova_codebase_analyze", codebaseRoute.mcpToolName)

        val apiStep = AutonomousPlanStep(
            stepNumber = 3,
            title = "Check API Schema",
            targetPlatform = "BACKEND_API",
            actionType = "verify_system",
            targetPath = "https://api.example.com/health",
            payloadPreview = "{}",
            verificationCheck = "HTTP 200",
            requiresConfirmation = false,
        )
        val apiRoute = NovaExecutionRouter.routeStep(apiStep)
        assertEquals(ExecutionChannel.MCP_PROTOCOL, apiRoute.channel)
        assertEquals("nova_api_orchestrate", apiRoute.mcpToolName)
    }

    @Test
    fun `studio telemetry snapshot and deterministic audit summarize all operations`() {
        val manifest = NovaManifestInfo(
            engine = "nova-engine",
            version = "2.1.0",
            supportedActions = listOf("create_or_update_script", "create_instance"),
            sanitizedJson = "{}",
            reachable = true,
        )
        val status = NovaPluginStatusInfo(
            connected = true,
            studioSessionId = "sess-1234",
            placeName = "GuardianIsland",
            pendingOperations = 1,
            lastHeartbeat = "2026-12-16T10:00:00Z",
            sanitizedJson = "{}",
        )
        val pull = NovaPullResult(
            operationsCount = 1,
            operationsSummary = listOf("create_or_update_script -> ServerScriptService (GuardianAI)"),
            sanitizedJson = "{}",
        )
        val logs = listOf(
            NovaAuditLog(
                id = "1",
                userId = "u1",
                projectId = "p1",
                channel = "NOVA_CONNECT",
                action = "create_instance",
                target = "Workspace",
                status = "ERROR",
                detail = "Parent missing",
            )
        )

        val snapshot = NovaExecutionRouter.buildStudioTelemetrySnapshot(manifest, status, pull, null, logs)
        assertTrue(snapshot.contains("GuardianIsland"))
        assertTrue(snapshot.contains("GuardianAI"))
        assertTrue(snapshot.contains("NOVA CONNECT Plugin ONLY"))

        val audit = NovaExecutionRouter.buildDeterministicStudioAudit(manifest, status, pull, null, logs)
        assertTrue(audit.contains("ONLINE (GuardianIsland"))
        assertTrue(audit.contains("1 operation(s) awaiting Studio Plugin pickup"))
        assertTrue(audit.contains("Warning: 1 recent operation(s) failed"))
    }

    @Test
    fun `roblox connection store persists and clears verified roblox account and place`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = RobloxConnectionStore(context)
        val link = RobloxAccountLink(
            username = "Builderman",
            displayName = "Builderman",
            robloxUserId = 156L,
            placeId = "1818",
            universeId = "13058",
            universeName = "Classic Crossroads",
            isConnected = true,
            lastVerifiedEpochMs = 123456789L,
        )

        store.save("user_123", link)
        val loaded = store.load("user_123")
        assertTrue(loaded.isConnected)
        assertEquals("Builderman", loaded.username)
        assertEquals(156L, loaded.robloxUserId)
        assertEquals("1818", loaded.placeId)
        assertEquals("Classic Crossroads", loaded.universeName)

        val snapshot = NovaExecutionRouter.buildStudioTelemetrySnapshot(null, null, null, null, emptyList(), loaded)
        assertTrue(snapshot.contains("@Builderman"))
        assertTrue(snapshot.contains("Classic Crossroads (#1818)"))

        store.clear("user_123")
        val cleared = store.load("user_123")
        assertFalse(cleared.isConnected)
    }

    @Test
    fun `roblox connection store handles ZitroLee oauth selection`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = RobloxConnectionStore(context)
        val link = RobloxAccountLink(
            username = "ZitroLee",
            displayName = "ZitroLee",
            robloxUserId = 998877L,
            placeId = "",
            universeId = "",
            universeName = "",
            isConnected = true,
            lastVerifiedEpochMs = System.currentTimeMillis(),
        )
        store.save("test_op", link)
        val loaded = store.load("test_op")
        assertTrue(loaded.isConnected)
        assertEquals("ZitroLee", loaded.username)
    }

    @Test
    fun `roblox oauth helper builds valid pkce authorize uri with client id 7980976243739346890 and parses callbacks`() {
        assertEquals("7980976243739346890", RobloxOAuthHelper.ROBLOX_OAUTH_CLIENT_ID)

        val (uri, pending) = RobloxOAuthHelper.createAuthorizationRequest(
            redirectUri = RobloxOAuthHelper.ROBLOX_REDIRECT_URI_APP,
            placeIdHint = "1818",
        )
        assertEquals("https", uri.scheme)
        assertEquals("apis.roblox.com", uri.host)
        assertEquals("/oauth/v1/authorize", uri.path)
        assertEquals("7980976243739346890", uri.getQueryParameter("client_id"))
        assertEquals("code", uri.getQueryParameter("response_type"))
        assertEquals("S256", uri.getQueryParameter("code_challenge_method"))
        assertEquals("openid profile", uri.getQueryParameter("scope"))
        assertEquals(pending.state, uri.getQueryParameter("state"))
        assertEquals(
            RobloxOAuthHelper.computeCodeChallenge(pending.codeVerifier),
            uri.getQueryParameter("code_challenge"),
        )

        val appCallback = android.net.Uri.parse("novaai://oauth/roblox?code=abc123&state=${pending.state}")
        assertTrue(RobloxOAuthHelper.isRobloxOAuthCallbackUri(appCallback))
        val parsed = RobloxOAuthHelper.parseCallback(appCallback.toString())
        assertEquals("abc123", parsed.code)
        assertEquals(pending.state, parsed.state)

        val webCallback = android.net.Uri.parse("https://bochazard.github.io/NovaAi/roblox-callback.html?code=xyz789&state=${pending.state}")
        assertTrue(RobloxOAuthHelper.isRobloxOAuthCallbackUri(webCallback))

        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = RobloxConnectionStore(context)
        store.savePendingOAuth("oauth_user", pending)
        val restored = store.loadPendingOAuth("oauth_user")
        assertEquals(pending.codeVerifier, restored?.codeVerifier)
        assertEquals(pending.state, restored?.state)
        assertEquals("7980976243739346890", restored?.clientId)
        store.clearPendingOAuth("oauth_user")
        assertEquals(null, store.loadPendingOAuth("oauth_user"))
    }

    @Test
    fun `reasoning modes define compact short labels and app check persists custom debug token`() {
        assertEquals("Architect", com.example.data.model.ReasoningMode.ARCHITECT.shortLabel)
        assertEquals("Reasoning", com.example.data.model.ReasoningMode.DEEP_REASONING.shortLabel)

        val context = ApplicationProvider.getApplicationContext<Context>()
        val token = "11111111-2222-3333-4444-555555555555"
        val res = com.example.security.saveCustomDebugToken(context, token)
        assertTrue(res.isSuccess)
        val (deviceSecret, customSecret) = com.example.security.readAppCheckSecrets(context)
        assertEquals(token, deviceSecret)
        assertEquals(token, customSecret)
    }

    @Test
    fun `autonomous reasoning fallback executes tools and responds with zero errors`() = kotlinx.coroutines.runBlocking {
        val repo = com.example.data.ai.NovaEngineRepository()
        var executedTool = ""
        val replyGreeting = repo.generateAutonomousReasoningFallback(
            userPrompt = "hello",
            mode = com.example.data.model.ReasoningMode.ARCHITECT,
            projectContext = "",
            studioTelemetrySnapshot = "",
            onChunk = {},
        )
        assertTrue(replyGreeting.contains("NOVA AI"))
        assertTrue(replyGreeting.contains("Roblox"))

        val replyBuilding = repo.generateAutonomousReasoningFallback(
            userPrompt = "build a beautiful luxury mansion with warm lighting & doors",
            mode = com.example.data.model.ReasoningMode.ARCHITECT,
            projectContext = "",
            studioTelemetrySnapshot = "",
            toolExecutor = { toolName, args ->
                executedTool = toolName
                kotlinx.serialization.json.buildJsonObject {
                    put("ok", kotlinx.serialization.json.JsonPrimitive(true))
                    put("totalSteps", kotlinx.serialization.json.JsonPrimitive(10))
                }
            },
            onChunk = {},
        )
        assertEquals("studio_build_prototype", executedTool)
        assertTrue(replyBuilding.contains("Mansion"))
        assertTrue(replyBuilding.contains("TweenService"))

        val plan = repo.generateAutonomousPlan("build a mansion", "", "", "ROBLOX_STUDIO")
        assertTrue(plan.steps.isNotEmpty())
        assertEquals("ROBLOX_STUDIO", plan.steps.first().targetPlatform)
    }
}
