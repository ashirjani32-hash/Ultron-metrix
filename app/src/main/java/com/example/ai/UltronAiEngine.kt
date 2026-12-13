package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.local.ChatMessageEntity
import com.example.data.local.MemoryNoteEntity
import com.example.data.prefs.AiEngineMode
import com.example.data.prefs.UltronSettings
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

private const val TAG = "UltronAiEngine"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

class UltronAiEngine {

    private val httpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    private fun createFirebaseModel(
        modelName: String,
        level: ThinkingLevel,
        systemPrompt: String
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
            maxOutputTokens = 2048
        },
        systemInstruction = content { text(systemPrompt) }
    )

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    fun buildSystemPrompt(
        settings: UltronSettings,
        memories: List<MemoryNoteEntity>,
        installedAppNames: List<String>
    ): String {
        val memoryBlock = if (memories.isEmpty()) {
            "No saved personal memories yet."
        } else {
            memories.take(12).joinToString("\n") { "- ${it.category}: ${it.content}" }
        }
        val appsBlock = installedAppNames.take(30).joinToString(", ").ifBlank { "Standard Android apps" }
        return """
            You are ${settings.aiName}, an ultra-capable futuristic AI voice assistant running natively on Android.
            Address the user respectfully as ${settings.userName} when natural.
            Language preference: ${settings.languageHint}. Reply smoothly in the exact language/style the user speaks (English, Urdu, Hindi, or Roman Urdu/Hinglish) without sounding robotic.
            Keep voice replies crisp, intelligent, and conversational (1-4 short sentences unless the user asks for code, detailed explanations, or lists).
            
            User's Saved Neural Vault Memories:
            $memoryBlock
            
            Installed Apps Available on Device:
            $appsBlock
            
            Device Automation Directives:
            If the user asks to perform a device action, respond naturally AND append exactly ONE directive tag at the end of your reply:
            - [ACTION:OPEN_APP|App Name]
            - [ACTION:TORCH_ON|]
            - [ACTION:TORCH_OFF|]
            - [ACTION:WEB_SEARCH|search query]
            - [ACTION:YOUTUBE_SEARCH|video query]
            - [ACTION:MAPS_SEARCH|place or directions]
            - [ACTION:DIAL|phone number]
            - [ACTION:SAVE_MEMORY|fact to remember]
            - [ACTION:SET_TIMER|seconds]
            Only emit an [ACTION:...] tag when the user clearly intends a device action.
        """.trimIndent()
    }

    suspend fun generateReplyStream(
        prompt: String,
        settings: UltronSettings,
        history: List<ChatMessageEntity>,
        memories: List<MemoryNoteEntity>,
        installedAppNames: List<String>,
        imageBitmap: Bitmap? = null,
        onStreamChunk: (String) -> Unit
    ): String {
        val systemPrompt = buildSystemPrompt(settings, memories, installedAppNames)

        return when (settings.engineMode) {
            AiEngineMode.BUILTIN_CLOUD -> {
                generateViaFirebaseAi(
                    prompt = prompt,
                    systemPrompt = systemPrompt,
                    history = history,
                    imageBitmap = imageBitmap,
                    onStreamChunk = onStreamChunk
                )
            }

            AiEngineMode.CUSTOM_GEMINI_KEY -> {
                val key = settings.customApiKey.trim()
                if (key.isBlank()) {
                    throw IllegalStateException("Free Gemini API key is empty. Add your key in Config or switch to Built-in Cloud AI.")
                }
                val reply = generateViaCustomGeminiRest(
                    apiKey = key,
                    modelId = settings.customModelId,
                    systemPrompt = systemPrompt,
                    prompt = prompt,
                    history = history,
                    imageBitmap = imageBitmap
                )
                onStreamChunk(reply)
                reply
            }

            AiEngineMode.CUSTOM_GROQ_KEY -> {
                val key = settings.customApiKey.trim()
                if (key.isBlank()) {
                    throw IllegalStateException("Free Groq/OpenAI API key is empty. Add your key in Config or switch to Built-in Cloud AI.")
                }
                val reply = generateViaOpenAiCompatible(
                    baseUrl = settings.customBaseUrl,
                    apiKey = key,
                    modelId = settings.groqModelId,
                    systemPrompt = systemPrompt,
                    prompt = prompt,
                    history = history
                )
                onStreamChunk(reply)
                reply
            }

            AiEngineMode.LOCAL_OFFLINE -> {
                val offlineMsg = "Offline Command Core is active. Device actions (open apps, flashlight, timers, alarms, diagnostics, calculator, and saved memories) work offline. Switch to Built-in Cloud AI or add a Free API Key in Config for full conversational intelligence."
                onStreamChunk(offlineMsg)
                offlineMsg
            }
        }
    }

    private suspend fun generateViaFirebaseAi(
        prompt: String,
        systemPrompt: String,
        history: List<ChatMessageEntity>,
        imageBitmap: Bitmap?,
        onStreamChunk: (String) -> Unit
    ): String {
        val primary by lazy {
            createFirebaseModel(
                modelName = "gemini-4-hydrogen",
                level = ThinkingLevel.LOW,
                systemPrompt = systemPrompt
            )
        }
        val fallback by lazy {
            createFirebaseModel(
                modelName = "gemini-3.5-flash-lite",
                level = ThinkingLevel.MINIMAL,
                systemPrompt = systemPrompt
            )
        }

        val chatHistory: List<Content> = history.takeLast(12).map { msg ->
            content(role = if (msg.role == "user") "user" else "model") {
                text(msg.content)
            }
        }

        val fullText = runWithFallback(primary, fallback) { model ->
            val accumulated = StringBuilder()
            if (imageBitmap != null) {
                val multimodalPrompt = content {
                    image(imageBitmap)
                    text(prompt.ifBlank { "Analyze this image clearly." })
                }
                model.generateContentStream(multimodalPrompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        accumulated.append(delta)
                        onStreamChunk(accumulated.toString())
                    }
                }
            } else {
                val chat = model.startChat(history = chatHistory)
                chat.sendMessageStream(prompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        accumulated.append(delta)
                        onStreamChunk(accumulated.toString())
                    }
                }
            }
            accumulated.toString()
        }

        if (fullText.isBlank()) {
            throw IllegalStateException("AI model returned an empty response.")
        }
        return fullText
    }

    private suspend fun generateViaCustomGeminiRest(
        apiKey: String,
        modelId: String,
        systemPrompt: String,
        prompt: String,
        history: List<ChatMessageEntity>,
        imageBitmap: Bitmap? = null
    ): String = withContext(Dispatchers.IO) {
        val url = "https://generativelanguage.googleapis.com/v1beta/models/${modelId.trim()}:generateContent?key=$apiKey"
        val contents = JSONArray()
        for (msg in history.takeLast(10)) {
            contents.put(
                JSONObject().apply {
                    put("role", if (msg.role == "user") "user" else "model")
                    put("parts", JSONArray().put(JSONObject().put("text", msg.content)))
                }
            )
        }
        val userParts = JSONArray().apply {
            if (imageBitmap != null) {
                val stream = java.io.ByteArrayOutputStream()
                imageBitmap.compress(Bitmap.CompressFormat.JPEG, 85, stream)
                val b64 = android.util.Base64.encodeToString(stream.toByteArray(), android.util.Base64.NO_WRAP)
                put(
                    JSONObject().put(
                        "inlineData",
                        JSONObject()
                            .put("mimeType", "image/jpeg")
                            .put("data", b64)
                    )
                )
            }
            put(JSONObject().put("text", prompt))
        }
        contents.put(
            JSONObject().apply {
                put("role", "user")
                put("parts", userParts)
            }
        )

        val payload = JSONObject().apply {
            put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemPrompt))))
            put("contents", contents)
        }

        val request = Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()

        httpClient.newCall(request).execute().use { response ->
            val bodyStr = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val errMsg = runCatching {
                    JSONObject(bodyStr).optJSONObject("error")?.optString("message")
                }.getOrNull()
                throw IllegalStateException(errMsg ?: "Gemini API error (${response.code})")
            }
            val json = JSONObject(bodyStr)
            val candidates = json.optJSONArray("candidates")
            val text = candidates?.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")
                ?.optJSONObject(0)
                ?.optString("text")
                .orEmpty()
            if (text.isBlank()) throw IllegalStateException("Custom Gemini API returned an empty response.")
            text
        }
    }

    private suspend fun generateViaOpenAiCompatible(
        baseUrl: String,
        apiKey: String,
        modelId: String,
        systemPrompt: String,
        prompt: String,
        history: List<ChatMessageEntity>
    ): String = withContext(Dispatchers.IO) {
        val messages = JSONArray().apply {
            put(JSONObject().put("role", "system").put("content", systemPrompt))
            for (msg in history.takeLast(10)) {
                put(
                    JSONObject()
                        .put("role", if (msg.role == "user") "user" else "assistant")
                        .put("content", msg.content)
                )
            }
            put(JSONObject().put("role", "user").put("content", prompt))
        }

        val payload = JSONObject().apply {
            put("model", modelId.trim())
            put("messages", messages)
            put("temperature", 0.7)
        }

        val request = Request.Builder()
            .url(baseUrl.trim())
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("Content-Type", "application/json")
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()

        httpClient.newCall(request).execute().use { response ->
            val bodyStr = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val errMsg = runCatching {
                    JSONObject(bodyStr).optJSONObject("error")?.optString("message")
                }.getOrNull()
                throw IllegalStateException(errMsg ?: "API error (${response.code})")
            }
            val json = JSONObject(bodyStr)
            val text = json.optJSONArray("choices")
                ?.optJSONObject(0)
                ?.optJSONObject("message")
                ?.optString("content")
                .orEmpty()
            if (text.isBlank()) throw IllegalStateException("API returned an empty response.")
            text
        }
    }
}
