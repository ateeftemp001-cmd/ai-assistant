package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.AssistantPreferences
import com.example.data.SafetyMode
import com.example.engine.CommandProcessor
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ExampleRobolectricTest {

    @Test
    fun `read app name from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("NovaVoice", appName)
    }

    @Test
    fun `preferences persist custom name wake phrase and safety mode`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = AssistantPreferences(context)
        prefs.updateAssistantName("Atlas")
        prefs.updateWakePhrase("Hey Atlas")
        prefs.updateSafetyMode(SafetyMode.FULL_PERMISSION)
        prefs.updateGeminiApiKey("test-key-123")

        val reloaded = AssistantPreferences(context)
        assertEquals("Atlas", reloaded.settings.value.assistantName)
        assertEquals("Hey Atlas", reloaded.settings.value.wakePhrase)
        assertEquals(SafetyMode.FULL_PERMISSION, reloaded.settings.value.safetyMode)
        assertEquals("test-key-123", reloaded.settings.value.geminiApiKey)
    }

    @Test
    fun `safe mode gates web search action for confirmation`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = AssistantPreferences(context)
        prefs.updateSafetyMode(SafetyMode.WITH_MY_PERMISSION)
        val processor = CommandProcessor(context, prefs)

        val outcome = processor.processCommand("Hey Nova search Jetpack Compose")
        assertNotNull(outcome.pendingConfirmation)
        assertTrue(outcome.displayResponse.contains("Confirm", ignoreCase = true))
    }
}
