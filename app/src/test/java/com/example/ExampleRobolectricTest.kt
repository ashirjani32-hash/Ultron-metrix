package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.automation.DeviceCommandExecutor
import com.example.data.prefs.AiEngineMode
import com.example.data.prefs.UltronSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `app name is Ultron`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Ultron", appName)
    }

    @Test
    fun `default settings enable silent mic and lock screen reply`() {
        val defaults = UltronSettings()
        assertEquals("Ultron", defaults.aiName)
        assertEquals(AiEngineMode.BUILTIN_CLOUD, defaults.engineMode)
        assertTrue(defaults.silentMicMode)
        assertTrue(defaults.lockScreenReplyEnabled)
    }

    @Test
    fun `math evaluator computes expressions accurately`() {
        assertEquals("140", DeviceCommandExecutor.evaluateSimpleMath("20 + 30 * 4"))
        assertEquals("12.5", DeviceCommandExecutor.evaluateSimpleMath("25 / 2"))
    }
}
