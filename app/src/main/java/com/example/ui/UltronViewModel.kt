package com.example.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.UltronAiEngine
import com.example.automation.DeviceCommandExecutor
import com.example.automation.DeviceTelemetry
import com.example.automation.InstalledAppInfo
import com.example.data.local.ChatMessageEntity
import com.example.data.local.CustomMacroEntity
import com.example.data.local.MemoryNoteEntity
import com.example.data.local.UltronDatabase
import com.example.data.prefs.UltronSettings
import com.example.data.prefs.UltronSettingsStore
import com.example.service.ServiceCommand
import com.example.service.UltronVoiceService
import com.example.service.VoiceLiveState
import com.example.service.VoiceStateBus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "UltronViewModel"

sealed interface ChatStreamState {
    data object Idle : ChatStreamState
    data object Loading : ChatStreamState
    data class Streaming(val partialText: String) : ChatStreamState
    data class Error(val message: String) : ChatStreamState
}

class UltronViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val database = UltronDatabase.getInstance(appContext)
    private val settingsStore = UltronSettingsStore(appContext)
    private val commandExecutor = DeviceCommandExecutor(
        appContext,
        database.memoryDao(),
        database.macroDao()
    )
    private val aiEngine = UltronAiEngine()

    val settings: StateFlow<UltronSettings> = settingsStore.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = UltronSettings()
    )

    val voiceState: StateFlow<VoiceLiveState> = VoiceStateBus.state

    val messages: StateFlow<List<ChatMessageEntity>> = database.chatDao().observeAll().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val memories: StateFlow<List<MemoryNoteEntity>> = database.memoryDao().observeAll().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val macros: StateFlow<List<CustomMacroEntity>> = database.macroDao().observeAll().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    private val _telemetry = MutableStateFlow(commandExecutor.readTelemetry())
    val telemetry: StateFlow<DeviceTelemetry> = _telemetry.asStateFlow()

    private val _installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    val installedApps: StateFlow<List<InstalledAppInfo>> = _installedApps.asStateFlow()

    private val _chatState = MutableStateFlow<ChatStreamState>(ChatStreamState.Idle)
    val chatState: StateFlow<ChatStreamState> = _chatState.asStateFlow()

    private val _torchEnabled = MutableStateFlow(false)
    val torchEnabled: StateFlow<Boolean> = _torchEnabled.asStateFlow()

    init {
        viewModelScope.launch(Dispatchers.IO) {
            _installedApps.value = commandExecutor.getInstalledApps()
        }
    }

    fun refreshTelemetry() {
        viewModelScope.launch(Dispatchers.IO) {
            _telemetry.value = commandExecutor.readTelemetry()
            _installedApps.value = commandExecutor.getInstalledApps(forceRefresh = true)
        }
    }

    fun startAlwaysOnCore() {
        UltronVoiceService.startService(appContext)
    }

    fun stopAlwaysOnCore() {
        UltronVoiceService.stopService(appContext)
    }

    fun toggleTorch() {
        val next = !_torchEnabled.value
        val ok = commandExecutor.setTorch(next)
        if (ok) {
            _torchEnabled.value = next
        }
    }

    fun silenceVoice() {
        VoiceStateBus.emitCommand(ServiceCommand.StopSpeaking)
    }

    fun triggerVoiceListenNow() {
        if (!voiceState.value.isServiceRunning) {
            UltronVoiceService.startService(appContext)
        } else {
            VoiceStateBus.emitCommand(ServiceCommand.TriggerImmediateListen)
        }
    }

    fun launchApp(packageName: String, label: String) {
        commandExecutor.launchAppByName(label)
    }

    fun sendChatPrompt(text: String, imageUri: Uri? = null) {
        val trimmed = text.trim()
        if (trimmed.isBlank() && imageUri == null) return
        val effectivePrompt = trimmed.ifBlank { "Analyze this image." }

        if (imageUri == null && voiceState.value.isServiceRunning) {
            VoiceStateBus.emitCommand(
                ServiceCommand.ProcessPrompt(
                    text = effectivePrompt,
                    speakReply = settings.value.autoSpeakReplies
                )
            )
            return
        }

        viewModelScope.launch {
            _chatState.value = ChatStreamState.Loading
            val chatDao = database.chatDao()
            chatDao.insert(
                ChatMessageEntity(
                    role = "user",
                    content = effectivePrompt,
                    imageUri = imageUri?.toString()
                )
            )

            try {
                val currentSettings = settingsStore.current()
                if (imageUri == null) {
                    val localRes = commandExecutor.tryExecuteFastLocalCommand(
                        effectivePrompt,
                        currentSettings.aiName
                    )
                    if (localRes.handledLocally) {
                        chatDao.insert(
                            ChatMessageEntity(
                                role = "model",
                                content = localRes.replyText,
                                executedAction = localRes.actionBadge
                            )
                        )
                        VoiceStateBus.update {
                            it.copy(
                                lastCommand = effectivePrompt,
                                lastReply = localRes.replyText,
                                lastExecutedAction = localRes.actionBadge.orEmpty()
                            )
                        }
                        if (localRes.shouldStopService) {
                            UltronVoiceService.stopService(appContext)
                        }
                        _chatState.value = ChatStreamState.Idle
                        return@launch
                    }
                }

                val bitmap = imageUri?.let { decodeScaledBitmap(it) }
                val history = chatDao.getRecent(14).reversed()
                val memorySnapshot = database.memoryDao().getSnapshot()
                val appNames = _installedApps.value.ifEmpty {
                    withContext(Dispatchers.IO) { commandExecutor.getInstalledApps() }
                }.map { it.label }

                val botMsgId = chatDao.insert(ChatMessageEntity(role = "model", content = "..."))
                val rawReply = aiEngine.generateReplyStream(
                    prompt = effectivePrompt,
                    settings = currentSettings,
                    history = history,
                    memories = memorySnapshot,
                    installedAppNames = appNames,
                    imageBitmap = bitmap
                ) { partial ->
                    val cleanPartial = partial.replace(Regex("\\[ACTION:[^\\]]*\\]"), "").trim()
                    _chatState.value = ChatStreamState.Streaming(cleanPartial)
                }

                val (cleanReply, actionBadge) = commandExecutor.executeAiDirectives(rawReply)
                val finalReply = cleanReply.ifBlank { "Completed." }
                chatDao.updateMessage(botMsgId, finalReply, actionBadge)
                VoiceStateBus.update {
                    it.copy(
                        lastCommand = effectivePrompt,
                        lastReply = finalReply,
                        lastExecutedAction = actionBadge.orEmpty()
                    )
                }
                _chatState.value = ChatStreamState.Idle
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Chat prompt failed", e)
                val msg = e.localizedMessage ?: "Failed to get AI response."
                _chatState.value = ChatStreamState.Error(msg)
            }
        }
    }

    private suspend fun decodeScaledBitmap(uri: Uri): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            appContext.contentResolver.openInputStream(uri)?.use { stream ->
                val raw = BitmapFactory.decodeStream(stream) ?: return@withContext null
                val maxDim = 1280
                if (raw.width <= maxDim && raw.height <= maxDim) return@withContext raw
                val scale = maxDim.toFloat() / maxOf(raw.width, raw.height).toFloat()
                Bitmap.createScaledBitmap(
                    raw,
                    (raw.width * scale).toInt().coerceAtLeast(1),
                    (raw.height * scale).toInt().coerceAtLeast(1),
                    true
                )
            }
        }.getOrNull()
    }

    fun clearChatHistory() {
        viewModelScope.launch {
            database.chatDao().clearAll()
            _chatState.value = ChatStreamState.Idle
        }
    }

    fun addMemory(title: String, content: String, category: String = "MEMORY") {
        if (content.isBlank()) return
        viewModelScope.launch {
            database.memoryDao().insert(
                MemoryNoteEntity(
                    title = title.ifBlank { content.take(36) },
                    content = content.trim(),
                    category = category
                )
            )
        }
    }

    fun deleteMemory(id: Long) {
        viewModelScope.launch {
            database.memoryDao().deleteById(id)
        }
    }

    fun addMacro(
        triggerPhrase: String,
        actionType: String,
        actionPayload: String,
        spokenConfirmation: String
    ) {
        if (triggerPhrase.isBlank()) return
        viewModelScope.launch {
            database.macroDao().insert(
                CustomMacroEntity(
                    triggerPhrase = triggerPhrase.trim(),
                    actionType = actionType,
                    actionPayload = actionPayload.trim(),
                    spokenConfirmation = spokenConfirmation.trim()
                        .ifBlank { "Executed $triggerPhrase." }
                )
            )
        }
    }

    fun deleteMacro(id: Long) {
        viewModelScope.launch {
            database.macroDao().deleteById(id)
        }
    }

    fun updateSettings(transform: (UltronSettings) -> UltronSettings) {
        viewModelScope.launch {
            settingsStore.update(transform)
        }
    }
}
