package com.example

import com.example.automation.DeviceCommandExecutor
import com.example.data.prefs.AiEngineMode
import com.example.data.prefs.UltronSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun `default settings enable Ultron, silent mic, and lock screen reply`() {
        val defaults = UltronSettings()
        assertEquals("Ultron", defaults.aiName)
        assertEquals("ultron", defaults.wakeWord)
        assertEquals(AiEngineMode.BUILTIN_CLOUD, defaults.engineMode)
        assertTrue(defaults.silentMicMode)
        assertTrue(defaults.lockScreenReplyEnabled)
        assertTrue(defaults.autoSpeakReplies)
    }

    @Test
    fun `math evaluator computes complex expressions accurately`() {
        assertEquals("140", DeviceCommandExecutor.evaluateSimpleMath("20 + 30 * 4"))
        assertEquals("12.5", DeviceCommandExecutor.evaluateSimpleMath("25 / 2"))
        assertEquals("50", DeviceCommandExecutor.evaluateSimpleMath("(5 + 5) * 5"))
        assertNull(DeviceCommandExecutor.evaluateSimpleMath("invalid + text"))
    }

    @Test
    fun `all AI engine modes have non-empty descriptions`() {
        assertEquals(4, AiEngineMode.entries.size)
        AiEngineMode.entries.forEach { mode ->
            assertTrue(mode.displayName.isNotBlank())
            assertTrue(mode.subtitle.isNotBlank())
        }
    }
}
