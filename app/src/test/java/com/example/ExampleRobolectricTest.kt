package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.mcp.NovaMcpRegistry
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
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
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
        assertEquals("1.0.0", BuildConfig.VERSION_NAME)
        assertEquals(30, BuildConfig.VERSION_CODE)
    }

    @Test
    fun `studio plugin and mcp server assets include backend url and no hardcoded secrets`() {
        val luaPlugin = NovaEcosystemAssets.robloxStudioPluginSource(DEFAULT_NOVA_BACKEND_URL)
        assertTrue(luaPlugin.contains(DEFAULT_NOVA_BACKEND_URL))
        assertTrue(luaPlugin.contains("ChangeHistoryService"))
        assertTrue(luaPlugin.contains("create_or_update_script"))
        assertTrue(luaPlugin.contains("PointLight"))
        assertTrue(luaPlugin.contains("NovaChatHistoryJson"))
        assertTrue(luaPlugin.contains("/api/roblox/plugin/chat"))
        assertTrue(luaPlugin.contains("addQuickTool"))
        assertTrue(luaPlugin.contains("runAndLogQuickTool"))
        assertTrue(luaPlugin.contains("One-Click Connect"))
        assertTrue(luaPlugin.contains("NovaHudGui"))
        assertTrue(luaPlugin.contains("NovaBeacon"))
        assertTrue(luaPlugin.contains("NovaSessionToken"))
        assertTrue(luaPlugin.contains("NovaAutoReconnect"))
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
    fun `reasoning modes define compact short labels and model priority routing`() {
        assertEquals("General", com.example.data.model.ReasoningMode.ARCHITECT.shortLabel)
        assertEquals("Reasoning", com.example.data.model.ReasoningMode.DEEP_REASONING.shortLabel)
        assertEquals("gemini-helium", com.example.data.ai.NovaFirebaseAiEngine.modelForMode("ARCHITECT"))
        assertEquals("gemini-helium", com.example.data.ai.NovaFirebaseAiEngine.modelForMode("MCP_ORCHESTRATOR"))
        assertEquals("gemini-helium", com.example.data.ai.NovaFirebaseAiEngine.modelForMode("STUDIO_BUILDER"))
        assertEquals("gemini-helium", com.example.data.ai.NovaFirebaseAiEngine.modelForMode("DEEP_REASONING"))
        assertTrue(com.example.data.model.ReasoningMode.entries.all { it.modelId == "gemini-helium" && it.modelDisplayName == "Gemini Helium" })
        assertEquals(com.google.firebase.ai.type.ThinkingLevel.MINIMAL, com.example.data.ai.NovaFirebaseAiEngine.thinkingLevelForMode("ARCHITECT"))
        assertEquals(com.google.firebase.ai.type.ThinkingLevel.MINIMAL, com.example.data.ai.NovaFirebaseAiEngine.thinkingLevelForMode("MCP_ORCHESTRATOR"))
        assertEquals(com.google.firebase.ai.type.ThinkingLevel.LOW, com.example.data.ai.NovaFirebaseAiEngine.thinkingLevelForMode("STUDIO_BUILDER"))
        assertEquals(com.google.firebase.ai.type.ThinkingLevel.LOW, com.example.data.ai.NovaFirebaseAiEngine.thinkingLevelForMode("DEEP_REASONING"))

        val context = ApplicationProvider.getApplicationContext<Context>()
        val token = "11111111-2222-3333-4444-555555555555"
        val res = com.example.security.saveCustomDebugToken(context, token)
        assertTrue(res.isSuccess)
        val (deviceSecret, customSecret) = com.example.security.readAppCheckSecrets(context)
        assertEquals(token, deviceSecret)
        assertEquals(token, customSecret)
    }

    @Test
    fun `mcp registry unifies built in tools persists permissions and supports batch updates`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        NovaMcpRegistry.initialize(context)
        NovaMcpRegistry.setConnectorDiscoveryEnabled(false, context)
        assertFalse(NovaMcpRegistry.connectorDiscoveryEnabled.value)
        NovaMcpRegistry.setConnectorDiscoveryEnabled(true, context)
        assertTrue(NovaMcpRegistry.connectorDiscoveryEnabled.value)

        NovaMcpRegistry.registerBuiltIn(
            definitions = listOf(
                NovaMcpRegistry.BuiltInToolDefinition(
                    name = "studio_inspect_status",
                    displayTitle = "Inspect Studio",
                    category = "Roblox Studio",
                    description = "Read Studio telemetry",
                    readOnly = true,
                    defaultPermission = NovaMcpRegistry.Permission.ALWAYS_ALLOW,
                ),
                NovaMcpRegistry.BuiltInToolDefinition(
                    name = "studio_delete_instance",
                    displayTitle = "Delete Instance",
                    category = "Roblox Studio",
                    description = "Delete an instance",
                    defaultPermission = NovaMcpRegistry.Permission.NEEDS_APPROVAL,
                ),
            ),
            executor = { toolName, _ ->
                buildJsonObject { put("tool", JsonPrimitive(toolName)) }
            },
        )

        val builtIn = NovaMcpRegistry.serverFor(NovaMcpRegistry.BUILTIN_ENDPOINT)
        assertTrue(builtIn?.isBuiltIn == true)
        assertTrue(builtIn?.verified == true)
        assertEquals("Custom", NovaMcpRegistry.aggregateServerPermissionLabel(NovaMcpRegistry.BUILTIN_ENDPOINT))

        NovaMcpRegistry.setPermission("studio_delete_instance", NovaMcpRegistry.Permission.BLOCKED, context)
        assertEquals(1, NovaMcpRegistry.availableTools().count { it.serverLabel == NovaMcpRegistry.BUILTIN_ENDPOINT })

        NovaMcpRegistry.setServerPermission(NovaMcpRegistry.BUILTIN_ENDPOINT, NovaMcpRegistry.Permission.ALWAYS_ALLOW, context)
        assertEquals("Always", NovaMcpRegistry.aggregateServerPermissionLabel(NovaMcpRegistry.BUILTIN_ENDPOINT))
        assertTrue(NovaMcpRegistry.assistantContext().contains("NOVA AI MCP"))
    }

    @Test
    fun `firebase app initializes cleanly with project config or fallback options`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val firebaseApp = com.example.security.ensureFirebaseInitialized(context)
        assertTrue(firebaseApp != null)
        assertEquals("gen-lang-client-0694901727", firebaseApp?.options?.projectId)
        assertEquals("1:479900078060:android:90ba4b39a067386539fac9", firebaseApp?.options?.applicationId)
        assertEquals("1.0.0", BuildConfig.VERSION_NAME)
    }

    @Test
    fun `configureAppCheck immediately provisions persistent device debug token on first launch`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        com.example.security.configureAppCheck(context, android.content.Intent())
        val (firstSecret, customSecret) = com.example.security.readAppCheckSecrets(context)
        assertTrue(firstSecret.isNotBlank())
        assertEquals("", customSecret)

        // Subsequent launch without intent preserves the exact same persistent device token
        com.example.security.configureAppCheck(context, android.content.Intent())
        val (secondSecret, _) = com.example.security.readAppCheckSecrets(context)
        assertEquals(firstSecret, secondSecret)
    }

    @Test
    fun `auto rename new chat titles and song synthesis work cleanly`() {
        assertEquals("hello", com.example.ui.NovaEcosystemViewModel.deriveChatTitle("hello"))
        assertEquals("hello world", com.example.ui.NovaEcosystemViewModel.deriveChatTitle("hello world"))
        assertEquals("New Chat", com.example.ui.NovaEcosystemViewModel.deriveChatTitle(""))
        assertEquals("New Chat", com.example.ui.NovaEcosystemViewModel.deriveChatTitle("   "))
        val longPrompt = "Build a futuristic cyberpunk skyscraper in Roblox Studio with neon point lights and elevators"
        val derived = com.example.ui.NovaEcosystemViewModel.deriveChatTitle(longPrompt)
        assertTrue(derived.length <= 42)
        assertTrue(derived.startsWith("Build a futuristic"))

        val sampleSong = com.example.data.audio.NovaSongSpec.defaultSample()
        assertEquals("Nova Stellar Drift", sampleSong.title)
        assertEquals("Chill Lo-Fi", sampleSong.genre)
        assertEquals(84, sampleSong.tempoBpm)
        assertTrue(sampleSong.melodyNotes.isNotEmpty())
        assertTrue(sampleSong.toWebPreviewUri().toString().startsWith("https://bochazard.github.io/NovaAi/#song="))

        val pcm = com.example.data.audio.NovaSongAudioPlayer.synthesizePcmSamples(sampleSong)
        assertTrue(pcm.isNotEmpty())
        assertEquals(0, pcm.size % 2) // 16-bit PCM bytes are even

        val parsed = com.example.data.audio.NovaSongSpec.fromJson(sampleSong.toJsonString())
        assertEquals(sampleSong.title, parsed?.title)
        assertEquals(sampleSong.genre, parsed?.genre)
        assertEquals(sampleSong.tempoBpm, parsed?.tempoBpm)
    }

    @Test
    fun `website analyzer validates public https urls extracts clean text and strips scripts`() {
        assertEquals(
            "https://example.com/docs",
            com.example.data.ai.NovaWebsiteAnalyzer.extractFirstHttpsUrl("Check out https://example.com/docs!"),
        )
        assertEquals(
            null,
            com.example.data.ai.NovaWebsiteAnalyzer.extractFirstHttpsUrl("No link here"),
        )
        assertThrows(IllegalArgumentException::class.java) {
            com.example.data.ai.NovaWebsiteAnalyzer.validateSafePublicHttpsUrl("http://example.com", resolveDns = false)
        }
        assertThrows(IllegalArgumentException::class.java) {
            com.example.data.ai.NovaWebsiteAnalyzer.validateSafePublicHttpsUrl("https://127.0.0.1/secret", resolveDns = false)
        }
        assertThrows(IllegalArgumentException::class.java) {
            com.example.data.ai.NovaWebsiteAnalyzer.validateSafePublicHttpsUrl("https://192.168.0.1/admin", resolveDns = false)
        }
        assertEquals(
            "https://example.com/page",
            com.example.data.ai.NovaWebsiteAnalyzer.validateSafePublicHttpsUrl("https://example.com/page", resolveDns = false),
        )

        val html = """
            <html>
              <head>
                <title>NOVA Web Test</title>
                <meta name="description" content="Multimodal page analysis demo" />
                <script>var hidden = "secret-script";</script>
                <style>.x { color: #7C3AED; }</style>
              </head>
              <body>
                <h1>Heading One</h1>
                <p>Hello from the analyzed page.</p>
              </body>
            </html>
        """.trimIndent()
        val snap = com.example.data.ai.NovaWebsiteAnalyzer.parseHtmlSnapshot(html, "https://example.com/demo")
        assertEquals("NOVA Web Test", snap.title)
        assertEquals("Multimodal page analysis demo", snap.description)
        assertEquals(listOf("Heading One"), snap.headings)
        assertFalse(snap.textExcerpt.contains("secret-script"))
        assertTrue(snap.textExcerpt.contains("Hello from the analyzed page"))
        assertTrue(snap.toPromptContext().contains("NOVA Web Test"))
        assertEquals(18L * 1024L * 1024L, com.example.data.ai.NovaAudioAttachment.MAX_BYTES)
    }

    @Test
    fun `nova server mode token state error messages and json parsers work cleanly`() {
        val repo = com.example.data.remote.NovaBackendRepository()
        assertFalse(repo.hasCustomSessionToken())
        repo.setCustomSessionToken("  sample-token-123  ")
        assertTrue(repo.hasCustomSessionToken())
        repo.setCustomSessionToken("   ")
        assertFalse(repo.hasCustomSessionToken())

        val authErr = com.example.data.remote.NovaBackendRepository.parseServerErrorMessage(
            com.example.data.remote.NovaDispatchResult(
                ok = false,
                httpCode = 401,
                summary = "Unauthorized",
                rawJson = "{}",
            )
        )
        assertTrue(authErr.contains("NOVA_SESSION_TOKEN"))
        assertTrue(authErr.contains("Google"))

        val notFoundErr = com.example.data.remote.NovaBackendRepository.parseServerErrorMessage(
            com.example.data.remote.NovaDispatchResult(
                ok = false,
                httpCode = 404,
                summary = "Not Found",
                rawJson = "{}",
            )
        )
        assertTrue(notFoundErr.contains("nova-engine"))

        val serverSongJson = """
            {
              "ok": true,
              "song": {
                "title": "Nova Server Beat",
                "genre": "Synthwave",
                "mood": "Bright",
                "key": "A Minor",
                "bpm": 120,
                "chords": ["Am", "F", "C", "G"],
                "notes": [
                  { "note": "A", "octave": 4, "durationSeconds": 0.5, "voice": "melody", "velocity": 0.9 },
                  { "note": "C", "octave": 5, "durationSeconds": 0.5, "voice": "melody", "velocity": 0.85 },
                  { "note": "A", "octave": 2, "durationSeconds": 1.0, "voice": "bass", "velocity": 0.8 }
                ],
                "lyrics": "[Chorus]\nPowered by Nova Inc."
              }
            }
        """.trimIndent()
        val parsedSong = com.example.ui.NovaEcosystemViewModel.parseServerSongJson(serverSongJson)
        assertEquals("Nova Server Beat", parsedSong?.title)
        assertEquals("Synthwave", parsedSong?.genre)
        assertEquals(120, parsedSong?.tempoBpm)
        assertEquals(2, parsedSong?.melodyNotes?.size)
        assertEquals(1, parsedSong?.bassNotes?.size)
        assertEquals("A4", parsedSong?.melodyNotes?.first()?.pitch)
        assertEquals("A2", parsedSong?.bassNotes?.first()?.pitch)

        val serverPlanJson = """
            {
              "ok": true,
              "plan": {
                "goal": "Build neon lobby",
                "reasoningSummary": "Decomposed into 2 steps",
                "architectureNotes": "Prototype-first",
                "steps": [
                  {
                    "stepNumber": 1,
                    "title": "Capture Snapshot",
                    "targetPlatform": "ROBLOX_STUDIO",
                    "actionType": "sync_snapshot",
                    "targetPath": "game",
                    "payloadPreview": "{}",
                    "verificationCheck": "Verify HTTP 200",
                    "requiresConfirmation": false
                  }
                ]
              }
            }
        """.trimIndent()
        val parsedPlan = com.example.ui.NovaEcosystemViewModel.parseServerPlanJson(
            rawJson = serverPlanJson,
            fallbackGoal = "Fallback",
            targetHint = "ROBLOX_STUDIO",
        )
        assertEquals("Build neon lobby", parsedPlan.goal)
        assertEquals(1, parsedPlan.steps.size)
        assertEquals("sync_snapshot", parsedPlan.steps.first().actionType)
        assertEquals(4L * 1024L * 1024L, com.example.data.remote.NovaBackendRepository.MAX_SERVER_AUDIO_BYTES)
    }
}
