package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.DEFAULT_NOVA_BACKEND_URL
import com.example.data.remote.NovaSecurityGuard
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
    fun `read app name from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("NOVA AI", appName)
    }

    @Test
    fun `studio plugin and mcp server assets include backend url and no hardcoded secrets`() {
        val luaPlugin = NovaEcosystemAssets.robloxStudioPluginSource(DEFAULT_NOVA_BACKEND_URL)
        assertTrue(luaPlugin.contains(DEFAULT_NOVA_BACKEND_URL))
        assertTrue(luaPlugin.contains("ChangeHistoryService"))
        assertTrue(luaPlugin.contains("create_or_update_script"))
        assertFalse(luaPlugin.contains("loadstring("))
        assertFalse(luaPlugin.contains("AIza"))

        val mcpServer = NovaEcosystemAssets.mcpServerSource(DEFAULT_NOVA_BACKEND_URL)
        assertTrue(mcpServer.contains(DEFAULT_NOVA_BACKEND_URL))
        assertTrue(mcpServer.contains("/api/roblox/plugin/mcp/dispatch"))
        assertTrue(mcpServer.contains("process.env.NOVA_SESSION_TOKEN"))
        assertFalse(mcpServer.contains("AIza"))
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
}
