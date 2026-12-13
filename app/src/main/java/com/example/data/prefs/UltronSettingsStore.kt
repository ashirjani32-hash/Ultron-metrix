package com.example.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.ultronDataStore: DataStore<Preferences> by preferencesDataStore(name = "ultron_config")

enum class AiEngineMode(val displayName: String, val subtitle: String) {
    BUILTIN_CLOUD("Built-in Cloud AI", "Powered by Firebase AI Logic (No API key needed)"),
    CUSTOM_GEMINI_KEY("Free Gemini API Key", "Use your own Google AI Studio free tier key"),
    CUSTOM_GROQ_KEY("Free Groq / OpenAI Key", "Use Groq or any OpenAI-compatible free key"),
    LOCAL_OFFLINE("Offline Command Core", "On-device automation, macros & diagnostics only")
}

data class UltronSettings(
    val aiName: String = "Ultron",
    val wakeWord: String = "ultron",
    val userName: String = "Commander",
    val alwaysOnDesired: Boolean = false,
    val requireWakeWord: Boolean = false,
    val silentMicMode: Boolean = true,
    val lockScreenReplyEnabled: Boolean = true,
    val autoSpeakReplies: Boolean = true,
    val engineMode: AiEngineMode = AiEngineMode.BUILTIN_CLOUD,
    val customApiKey: String = "",
    val customModelId: String = "gemini-2.5-flash",
    val customBaseUrl: String = "https://api.groq.com/openai/v1/chat/completions",
    val groqModelId: String = "llama-3.3-70b-versatile",
    val ttsSpeechRate: Float = 1.04f,
    val ttsPitch: Float = 0.92f,
    val matrixRainIntensity: Float = 0.65f,
    val languageHint: String = "Auto (English / Urdu / Hindi / Hinglish)"
)

class UltronSettingsStore(private val context: Context) {

    private object Keys {
        val AI_NAME = stringPreferencesKey("ai_name")
        val WAKE_WORD = stringPreferencesKey("wake_word")
        val USER_NAME = stringPreferencesKey("user_name")
        val ALWAYS_ON_DESIRED = booleanPreferencesKey("always_on_desired")
        val REQUIRE_WAKE_WORD = booleanPreferencesKey("require_wake_word")
        val SILENT_MIC_MODE = booleanPreferencesKey("silent_mic_mode")
        val LOCK_SCREEN_REPLY = booleanPreferencesKey("lock_screen_reply")
        val AUTO_SPEAK_REPLIES = booleanPreferencesKey("auto_speak_replies")
        val ENGINE_MODE = stringPreferencesKey("engine_mode")
        val CUSTOM_API_KEY = stringPreferencesKey("custom_api_key")
        val CUSTOM_MODEL_ID = stringPreferencesKey("custom_model_id")
        val CUSTOM_BASE_URL = stringPreferencesKey("custom_base_url")
        val GROQ_MODEL_ID = stringPreferencesKey("groq_model_id")
        val TTS_RATE = floatPreferencesKey("tts_rate")
        val TTS_PITCH = floatPreferencesKey("tts_pitch")
        val MATRIX_RAIN = floatPreferencesKey("matrix_rain")
        val LANGUAGE_HINT = stringPreferencesKey("language_hint")
    }

    val settingsFlow: Flow<UltronSettings> = context.ultronDataStore.data.map { prefs ->
        val modeName = prefs[Keys.ENGINE_MODE] ?: AiEngineMode.BUILTIN_CLOUD.name
        val mode = runCatching { AiEngineMode.valueOf(modeName) }.getOrDefault(AiEngineMode.BUILTIN_CLOUD)
        UltronSettings(
            aiName = prefs[Keys.AI_NAME]?.takeIf { it.isNotBlank() } ?: "Ultron",
            wakeWord = prefs[Keys.WAKE_WORD]?.takeIf { it.isNotBlank() } ?: "ultron",
            userName = prefs[Keys.USER_NAME]?.takeIf { it.isNotBlank() } ?: "Commander",
            alwaysOnDesired = prefs[Keys.ALWAYS_ON_DESIRED] ?: false,
            requireWakeWord = prefs[Keys.REQUIRE_WAKE_WORD] ?: false,
            silentMicMode = prefs[Keys.SILENT_MIC_MODE] ?: true,
            lockScreenReplyEnabled = prefs[Keys.LOCK_SCREEN_REPLY] ?: true,
            autoSpeakReplies = prefs[Keys.AUTO_SPEAK_REPLIES] ?: true,
            engineMode = mode,
            customApiKey = prefs[Keys.CUSTOM_API_KEY] ?: "",
            customModelId = prefs[Keys.CUSTOM_MODEL_ID]?.takeIf { it.isNotBlank() } ?: "gemini-2.5-flash",
            customBaseUrl = prefs[Keys.CUSTOM_BASE_URL]?.takeIf { it.isNotBlank() }
                ?: "https://api.groq.com/openai/v1/chat/completions",
            groqModelId = prefs[Keys.GROQ_MODEL_ID]?.takeIf { it.isNotBlank() } ?: "llama-3.3-70b-versatile",
            ttsSpeechRate = prefs[Keys.TTS_RATE] ?: 1.04f,
            ttsPitch = prefs[Keys.TTS_PITCH] ?: 0.92f,
            matrixRainIntensity = prefs[Keys.MATRIX_RAIN] ?: 0.65f,
            languageHint = prefs[Keys.LANGUAGE_HINT] ?: "Auto (English / Urdu / Hindi / Hinglish)"
        )
    }

    suspend fun current(): UltronSettings = settingsFlow.first()

    suspend fun update(transform: (UltronSettings) -> UltronSettings) {
        context.ultronDataStore.edit { prefs ->
            val current = UltronSettings(
                aiName = prefs[Keys.AI_NAME]?.takeIf { it.isNotBlank() } ?: "Ultron",
                wakeWord = prefs[Keys.WAKE_WORD]?.takeIf { it.isNotBlank() } ?: "ultron",
                userName = prefs[Keys.USER_NAME]?.takeIf { it.isNotBlank() } ?: "Commander",
                alwaysOnDesired = prefs[Keys.ALWAYS_ON_DESIRED] ?: false,
                requireWakeWord = prefs[Keys.REQUIRE_WAKE_WORD] ?: false,
                silentMicMode = prefs[Keys.SILENT_MIC_MODE] ?: true,
                lockScreenReplyEnabled = prefs[Keys.LOCK_SCREEN_REPLY] ?: true,
                autoSpeakReplies = prefs[Keys.AUTO_SPEAK_REPLIES] ?: true,
                engineMode = runCatching {
                    AiEngineMode.valueOf(prefs[Keys.ENGINE_MODE] ?: AiEngineMode.BUILTIN_CLOUD.name)
                }.getOrDefault(AiEngineMode.BUILTIN_CLOUD),
                customApiKey = prefs[Keys.CUSTOM_API_KEY] ?: "",
                customModelId = prefs[Keys.CUSTOM_MODEL_ID] ?: "gemini-2.5-flash",
                customBaseUrl = prefs[Keys.CUSTOM_BASE_URL] ?: "https://api.groq.com/openai/v1/chat/completions",
                groqModelId = prefs[Keys.GROQ_MODEL_ID] ?: "llama-3.3-70b-versatile",
                ttsSpeechRate = prefs[Keys.TTS_RATE] ?: 1.04f,
                ttsPitch = prefs[Keys.TTS_PITCH] ?: 0.92f,
                matrixRainIntensity = prefs[Keys.MATRIX_RAIN] ?: 0.65f,
                languageHint = prefs[Keys.LANGUAGE_HINT] ?: "Auto (English / Urdu / Hindi / Hinglish)"
            )
            val updated = transform(current)
            prefs[Keys.AI_NAME] = updated.aiName.trim().ifBlank { "Ultron" }
            prefs[Keys.WAKE_WORD] = updated.wakeWord.trim().lowercase().ifBlank {
                updated.aiName.trim().lowercase().ifBlank { "ultron" }
            }
            prefs[Keys.USER_NAME] = updated.userName.trim().ifBlank { "Commander" }
            prefs[Keys.ALWAYS_ON_DESIRED] = updated.alwaysOnDesired
            prefs[Keys.REQUIRE_WAKE_WORD] = updated.requireWakeWord
            prefs[Keys.SILENT_MIC_MODE] = updated.silentMicMode
            prefs[Keys.LOCK_SCREEN_REPLY] = updated.lockScreenReplyEnabled
            prefs[Keys.AUTO_SPEAK_REPLIES] = updated.autoSpeakReplies
            prefs[Keys.ENGINE_MODE] = updated.engineMode.name
            prefs[Keys.CUSTOM_API_KEY] = updated.customApiKey.trim()
            prefs[Keys.CUSTOM_MODEL_ID] = updated.customModelId.trim().ifBlank { "gemini-2.5-flash" }
            prefs[Keys.CUSTOM_BASE_URL] = updated.customBaseUrl.trim()
                .ifBlank { "https://api.groq.com/openai/v1/chat/completions" }
            prefs[Keys.GROQ_MODEL_ID] = updated.groqModelId.trim().ifBlank { "llama-3.3-70b-versatile" }
            prefs[Keys.TTS_RATE] = updated.ttsSpeechRate.coerceIn(0.6f, 1.8f)
            prefs[Keys.TTS_PITCH] = updated.ttsPitch.coerceIn(0.6f, 1.5f)
            prefs[Keys.MATRIX_RAIN] = updated.matrixRainIntensity.coerceIn(0f, 1f)
            prefs[Keys.LANGUAGE_HINT] = updated.languageHint
        }
    }
}
