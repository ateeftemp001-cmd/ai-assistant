package com.example.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class AssistantPreferences(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<AssistantSettings> = _settings.asStateFlow()

    private fun loadSettings(): AssistantSettings {
        val safetyName = prefs.getString(KEY_SAFETY_MODE, SafetyMode.WITH_MY_PERMISSION.name)
        val safetyMode = runCatching { SafetyMode.valueOf(safetyName ?: "") }
            .getOrDefault(SafetyMode.WITH_MY_PERMISSION)

        return AssistantSettings(
            assistantName = prefs.getString(KEY_ASSISTANT_NAME, "Nova")?.takeIf { it.isNotBlank() } ?: "Nova",
            wakePhrase = prefs.getString(KEY_WAKE_PHRASE, "Hey Nova")?.takeIf { it.isNotBlank() } ?: "Hey Nova",
            safetyMode = safetyMode,
            geminiApiKey = prefs.getString(KEY_GEMINI_API_KEY, "") ?: "",
            ttsEnabled = prefs.getBoolean(KEY_TTS_ENABLED, true),
            continuousListeningEnabled = prefs.getBoolean(KEY_CONTINUOUS_LISTENING, false),
            overlayBubbleEnabled = prefs.getBoolean(KEY_OVERLAY_BUBBLE, true)
        )
    }

    fun updateAssistantName(name: String) {
        val clean = name.trim().ifEmpty { "Nova" }
        prefs.edit().putString(KEY_ASSISTANT_NAME, clean).apply()
        _settings.value = _settings.value.copy(assistantName = clean)
    }

    fun updateWakePhrase(phrase: String) {
        val clean = phrase.trim().ifEmpty { "Hey Nova" }
        prefs.edit().putString(KEY_WAKE_PHRASE, clean).apply()
        _settings.value = _settings.value.copy(wakePhrase = clean)
    }

    fun updateSafetyMode(mode: SafetyMode) {
        prefs.edit().putString(KEY_SAFETY_MODE, mode.name).apply()
        _settings.value = _settings.value.copy(safetyMode = mode)
    }

    fun updateGeminiApiKey(apiKey: String) {
        val clean = apiKey.trim()
        prefs.edit().putString(KEY_GEMINI_API_KEY, clean).apply()
        _settings.value = _settings.value.copy(geminiApiKey = clean)
    }

    fun updateTtsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_TTS_ENABLED, enabled).apply()
        _settings.value = _settings.value.copy(ttsEnabled = enabled)
    }

    fun updateContinuousListening(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_CONTINUOUS_LISTENING, enabled).apply()
        _settings.value = _settings.value.copy(continuousListeningEnabled = enabled)
    }

    fun updateOverlayBubbleEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_OVERLAY_BUBBLE, enabled).apply()
        _settings.value = _settings.value.copy(overlayBubbleEnabled = enabled)
    }

    companion object {
        private const val PREFS_NAME = "nova_voice_prefs"
        private const val KEY_ASSISTANT_NAME = "assistant_name"
        private const val KEY_WAKE_PHRASE = "wake_phrase"
        private const val KEY_SAFETY_MODE = "safety_mode"
        private const val KEY_GEMINI_API_KEY = "gemini_api_key"
        private const val KEY_TTS_ENABLED = "tts_enabled"
        private const val KEY_CONTINUOUS_LISTENING = "continuous_listening"
        private const val KEY_OVERLAY_BUBBLE = "overlay_bubble"
    }
}
