package com.example

import org.junit.Assert.*
import org.junit.Test
import com.example.data.ai.NovaFirebaseAiEngine
import com.google.firebase.ai.type.ThinkingLevel

/**
 * Example local unit test, which will execute on the development machine (host).
 *
 * See [testing documentation](http://d.android.com/tools/testing).
 */
class ExampleUnitTest {
  @Test
  fun addition_isCorrect() {
    assertEquals(4, 2 + 2)
  }

  @Test
  fun geminiHeliumUsesOnlySupportedMinimalThinkingLevel() {
    listOf("GENERAL", "ARCHITECT", "STUDIO_BUILDER", "DEEP_REASONING", "MCP_ORCHESTRATOR")
      .forEach { mode ->
        assertEquals(ThinkingLevel.MINIMAL, NovaFirebaseAiEngine.thinkingLevelForMode(mode))
      }
  }
}
