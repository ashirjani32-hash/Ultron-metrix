package com.example.service

import android.Manifest
import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.ai.UltronAiEngine
import com.example.automation.DeviceCommandExecutor
import com.example.data.local.ChatMessageEntity
import com.example.data.local.UltronDatabase
import com.example.data.prefs.UltronSettings
import com.example.data.prefs.UltronSettingsStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID

private const val TAG = "UltronVoiceService"
private const val CHANNEL_SERVICE = "ultron_core_channel"
private const val CHANNEL_LOCKSCREEN = "ultron_lockscreen_channel"
private const val NOTIF_ID_SERVICE = 1001
private const val NOTIF_ID_LOCKSCREEN = 1002

class UltronVoiceService : Service(), TextToSpeech.OnInitListener {

    companion object {
        const val ACTION_START = "com.example.action.ULTRON_START"
        const val ACTION_STOP = "com.example.action.ULTRON_STOP"
        const val ACTION_LISTEN_NOW = "com.example.action.ULTRON_LISTEN_NOW"

        fun startService(context: Context) {
            val intent = Intent(context, UltronVoiceService::class.java).apply {
                action = ACTION_START
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stopService(context: Context) {
            val intent = Intent(context, UltronVoiceService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())

    private lateinit var database: UltronDatabase
    private lateinit var settingsStore: UltronSettingsStore
    private lateinit var commandExecutor: DeviceCommandExecutor
    private val aiEngine = UltronAiEngine()
    private lateinit var beepSuppressor: SilentBeepSuppressor

    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var isSpeaking = false
    private var isListening = false
    private var userExplicitlyStopped = false
    private var wakeLock: PowerManager.WakeLock? = null
    private var restartJob: Job? = null
    private var processingJob: Job? = null
    private var currentSettings = UltronSettings()

    override fun onCreate() {
        super.onCreate()
        database = UltronDatabase.getInstance(this)
        settingsStore = UltronSettingsStore(this)
        commandExecutor = DeviceCommandExecutor(this, database.memoryDao(), database.macroDao())
        beepSuppressor = SilentBeepSuppressor(this)

        createNotificationChannels()
        tts = TextToSpeech(this, this)

        serviceScope.launch {
            settingsStore.settingsFlow.collect { latest ->
                currentSettings = latest
                applyTtsSettings(latest)
                if (VoiceStateBus.state.value.isServiceRunning) {
                    updateForegroundNotification(VoiceStateBus.state.value.statusDetail)
                }
            }
        }

        serviceScope.launch {
            VoiceStateBus.commands.collect { cmd ->
                when (cmd) {
                    is ServiceCommand.ProcessPrompt -> handleUserQuery(cmd.text, cmd.speakReply)
                    ServiceCommand.StopSpeaking -> stopTtsAndResume()
                    ServiceCommand.TriggerImmediateListen -> restartListening(delayMs = 50L)
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                shutdownExplicitly()
                return START_NOT_STICKY
            }

            ACTION_LISTEN_NOW -> {
                ensureForegroundStarted()
                restartListening(delayMs = 80L)
                return START_STICKY
            }

            else -> {
                userExplicitlyStopped = false
                ensureForegroundStarted()
                acquireWakeLock()
                serviceScope.launch {
                    currentSettings = settingsStore.current()
                    settingsStore.update { it.copy(alwaysOnDesired = true) }
                    VoiceStateBus.update {
                        it.copy(
                            isServiceRunning = true,
                            phase = AssistantCorePhase.STANDBY,
                            errorBanner = null,
                            statusDetail = "${currentSettings.aiName} Core Active"
                        )
                    }
                    restartListening(delayMs = 150L)
                }
                return START_STICKY
            }
        }
    }

    private fun ensureForegroundStarted() {
        val notification = buildServiceNotification("Listening silently in background")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val hasMicPerm = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            val fgType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && hasMicPerm) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            } else {
                0
            }
            if (fgType != 0) {
                startForeground(NOTIF_ID_SERVICE, notification, fgType)
            } else {
                startForeground(NOTIF_ID_SERVICE, notification)
            }
        } else {
            startForeground(NOTIF_ID_SERVICE, notification)
        }
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Ultron:NeuralVoiceWakeLock").apply {
            setReferenceCounted(false)
            acquire(6 * 60 * 60 * 1000L) // Refreshed while service stays active until user turns it off
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        wakeLock = null
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            ttsReady = true
            val usage = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                AudioAttributes.USAGE_ASSISTANT
            } else {
                AudioAttributes.USAGE_MEDIA
            }
            tts?.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(usage)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    isSpeaking = true
                    beepSuppressor.restoreAudioStreams()
                    VoiceStateBus.update {
                        it.copy(
                            phase = AssistantCorePhase.SPEAKING,
                            statusDetail = "${currentSettings.aiName} speaking..."
                        )
                    }
                }

                override fun onDone(utteranceId: String?) {
                    onTtsFinished()
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    onTtsFinished()
                }
            })
            applyTtsSettings(currentSettings)
        } else {
            Log.e(TAG, "TextToSpeech initialization failed with status $status")
        }
    }

    private fun onTtsFinished() {
        mainHandler.post {
            isSpeaking = false
            if (!userExplicitlyStopped && currentSettings.alwaysOnDesired) {
                VoiceStateBus.update {
                    it.copy(
                        phase = AssistantCorePhase.STANDBY,
                        statusDetail = "Listening silently..."
                    )
                }
                restartListening(delayMs = 240L)
            } else {
                VoiceStateBus.update {
                    it.copy(
                        phase = if (it.isServiceRunning) AssistantCorePhase.STANDBY else AssistantCorePhase.OFFLINE
                    )
                }
            }
        }
    }

    private fun applyTtsSettings(settings: UltronSettings) {
        if (!ttsReady) return
        runCatching {
            tts?.language = Locale.getDefault()
            tts?.setSpeechRate(settings.ttsSpeechRate)
            tts?.setPitch(settings.ttsPitch)
        }
    }

    private fun stopTtsAndResume() {
        runCatching { tts?.stop() }
        isSpeaking = false
        if (!userExplicitlyStopped) {
            restartListening(delayMs = 150L)
        }
    }

    private fun speakReply(text: String) {
        if (!ttsReady || text.isBlank()) {
            onTtsFinished()
            return
        }
        stopSpeechRecognizerNow()
        beepSuppressor.restoreAudioStreams()
        isSpeaking = true
        val cleanForSpeech = text
            .replace(Regex("\\*+"), "")
            .replace("`", "")
            .trim()
        val utteranceId = UUID.randomUUID().toString()
        tts?.speak(cleanForSpeech, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
    }

    private fun restartListening(delayMs: Long) {
        restartJob?.cancel()
        if (userExplicitlyStopped || isSpeaking) return

        val hasMic = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasMic) {
            VoiceStateBus.update {
                it.copy(
                    phase = AssistantCorePhase.STANDBY,
                    errorBanner = "Microphone permission is required for voice listening.",
                    statusDetail = "Mic permission required"
                )
            }
            return
        }

        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            VoiceStateBus.update {
                it.copy(
                    phase = AssistantCorePhase.STANDBY,
                    errorBanner = "On-device Speech Recognition service is not available on this device. Text Terminal remains active.",
                    statusDetail = "Speech service unavailable"
                )
            }
            return
        }

        restartJob = serviceScope.launch {
            delay(delayMs)
            if (userExplicitlyStopped || isSpeaking) return@launch
            startRecognizerInternal()
        }
    }

    private fun startRecognizerInternal() {
        mainHandler.post {
            if (userExplicitlyStopped || isSpeaking) return@post
            stopSpeechRecognizerNow()

            if (currentSettings.silentMicMode) {
                beepSuppressor.enableSilentMicWindow()
            } else {
                beepSuppressor.restoreAudioStreams()
            }

            val recognizer = SpeechRecognizer.createSpeechRecognizer(this)
            speechRecognizer = recognizer
            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    isListening = true
                    VoiceStateBus.update {
                        it.copy(
                            phase = AssistantCorePhase.LISTENING,
                            errorBanner = null,
                            statusDetail = if (currentSettings.requireWakeWord) {
                                "Listening for '${currentSettings.wakeWord}'"
                            } else {
                                "Silent mic active"
                            }
                        )
                    }
                    if (currentSettings.silentMicMode) {
                        mainHandler.postDelayed({ beepSuppressor.restoreMusicStreamOnly() }, 180L)
                    }
                }

                override fun onBeginningOfSpeech() {
                    VoiceStateBus.update {
                        it.copy(phase = AssistantCorePhase.LISTENING)
                    }
                }

                override fun onRmsChanged(rmsdB: Float) {
                    val norm = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                    VoiceStateBus.update { it.copy(audioRmsLevel = norm) }
                }

                override fun onBufferReceived(buffer: ByteArray?) = Unit

                override fun onEndOfSpeech() {
                    isListening = false
                    VoiceStateBus.update { it.copy(audioRmsLevel = 0f) }
                }

                override fun onError(error: Int) {
                    isListening = false
                    VoiceStateBus.update { it.copy(audioRmsLevel = 0f) }
                    if (userExplicitlyStopped || isSpeaking) return

                    val backoff = when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH,
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> 140L
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> 450L
                        SpeechRecognizer.ERROR_AUDIO,
                        SpeechRecognizer.ERROR_CLIENT -> 650L
                        SpeechRecognizer.ERROR_NETWORK,
                        SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
                        SpeechRecognizer.ERROR_SERVER -> 1200L
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                            VoiceStateBus.update {
                                it.copy(
                                    errorBanner = "Microphone permission required.",
                                    phase = AssistantCorePhase.STANDBY
                                )
                            }
                            return
                        }
                        else -> 600L
                    }
                    restartListening(delayMs = backoff)
                }

                override fun onResults(results: Bundle?) {
                    isListening = false
                    VoiceStateBus.update { it.copy(audioRmsLevel = 0f) }
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val heard = matches?.firstOrNull()?.trim().orEmpty()
                    if (heard.isNotBlank()) {
                        processSpokenTranscript(heard)
                    } else if (!userExplicitlyStopped && !isSpeaking) {
                        restartListening(delayMs = 140L)
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val partial = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                        .orEmpty()
                    if (partial.isNotBlank()) {
                        VoiceStateBus.update { it.copy(liveTranscript = partial) }
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                )
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, packageName)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1300L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1000L)
            }
            runCatching {
                recognizer.startListening(intent)
            }.onFailure { err ->
                Log.e(TAG, "startListening failed", err)
                restartListening(delayMs = 800L)
            }
        }
    }

    private fun stopSpeechRecognizerNow() {
        runCatching {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        }
        speechRecognizer = null
        isListening = false
    }

    private fun processSpokenTranscript(heard: String) {
        val settings = currentSettings
        val lower = heard.lowercase(Locale.ROOT)
        val wakeTokens = listOf(
            settings.wakeWord.lowercase(Locale.ROOT),
            settings.aiName.lowercase(Locale.ROOT)
        ).distinct().filter { it.isNotBlank() }

        val now = System.currentTimeMillis()
        val inActiveWindow = now <= VoiceStateBus.state.value.activeWakeWindowUntilMs

        if (settings.requireWakeWord && !inActiveWindow) {
            val matchedWake = wakeTokens.firstOrNull { lower.contains(it) }
            if (matchedWake == null) {
                VoiceStateBus.update {
                    it.copy(
                        liveTranscript = "",
                        statusDetail = "Heard background audio (waiting for '${settings.wakeWord}')"
                    )
                }
                restartListening(delayMs = 120L)
                return
            }

            val stripped = heard.replace(Regex("\\b(?:hey\\s+|ok\\s+|hi\\s+)?${Regex.escape(matchedWake)}\\b[,:]?\\s*", RegexOption.IGNORE_CASE), "")
                .trim()
            VoiceStateBus.update {
                it.copy(activeWakeWindowUntilMs = now + 22_000L)
            }
            if (stripped.isBlank()) {
                val ack = "Yes ${settings.userName}, I am listening."
                VoiceStateBus.update {
                    it.copy(liveTranscript = heard, lastReply = ack)
                }
                if (settings.autoSpeakReplies) {
                    speakReply(ack)
                } else {
                    restartListening(delayMs = 150L)
                }
                return
            }
            handleUserQuery(stripped, speakReply = settings.autoSpeakReplies)
        } else {
            val matchedWake = wakeTokens.firstOrNull { lower.startsWith(it) || lower.startsWith("hey $it") }
            val cleaned = if (matchedWake != null) {
                heard.replace(Regex("^(?:hey\\s+|ok\\s+|hi\\s+)?${Regex.escape(matchedWake)}\\b[,:]?\\s*", RegexOption.IGNORE_CASE), "")
                    .trim()
                    .ifBlank { heard }
            } else {
                heard
            }
            VoiceStateBus.update {
                it.copy(activeWakeWindowUntilMs = now + 22_000L)
            }
            handleUserQuery(cleaned, speakReply = settings.autoSpeakReplies)
        }
    }

    private fun handleUserQuery(query: String, speakReply: Boolean) {
        if (query.isBlank()) return
        processingJob?.cancel()
        processingJob = serviceScope.launch {
            stopSpeechRecognizerNow()
            VoiceStateBus.update {
                it.copy(
                    phase = AssistantCorePhase.THINKING,
                    liveTranscript = query,
                    lastCommand = query,
                    errorBanner = null,
                    statusDetail = "${currentSettings.aiName} processing..."
                )
            }
            updateForegroundNotification("Processing: ${query.take(40)}")

            val chatDao = database.chatDao()
            chatDao.insert(ChatMessageEntity(role = "user", content = query))

            try {
                // 1. Check fast local device commands & explicit shutdown
                val localResult = commandExecutor.tryExecuteFastLocalCommand(query, currentSettings.aiName)
                if (localResult.handledLocally) {
                    chatDao.insert(
                        ChatMessageEntity(
                            role = "model",
                            content = localResult.replyText,
                            executedAction = localResult.actionBadge
                        )
                    )
                    VoiceStateBus.update {
                        it.copy(
                            lastReply = localResult.replyText,
                            lastExecutedAction = localResult.actionBadge.orEmpty(),
                            statusDetail = localResult.actionBadge ?: "Executed"
                        )
                    }
                    maybeShowLockScreenHud(query, localResult.replyText)
                    if (localResult.shouldStopService) {
                        if (speakReply) {
                            speakAndStopAfter(localResult.replyText)
                        } else {
                            shutdownExplicitly()
                        }
                        return@launch
                    }
                    if (speakReply) {
                        speakReply(localResult.replyText)
                    } else {
                        restartListening(delayMs = 180L)
                    }
                    return@launch
                }

                // 2. Cloud / Custom Key AI generation
                val settings = settingsStore.current()
                val history = chatDao.getRecent(14).reversed()
                val memories = database.memoryDao().getSnapshot()
                val installedApps = commandExecutor.getInstalledApps().map { it.label }

                val botMsgId = chatDao.insert(
                    ChatMessageEntity(role = "model", content = "...")
                )
                val rawResponse = aiEngine.generateReplyStream(
                    prompt = query,
                    settings = settings,
                    history = history,
                    memories = memories,
                    installedAppNames = installedApps
                ) { partial ->
                    VoiceStateBus.update {
                        it.copy(lastReply = partial.replace(Regex("\\[ACTION:[^\\]]*\\]"), "").trim())
                    }
                }

                val (cleanReply, actionBadge) = commandExecutor.executeAiDirectives(rawResponse)
                val finalReply = cleanReply.ifBlank { "Done." }
                chatDao.updateMessage(botMsgId, finalReply, actionBadge)

                VoiceStateBus.update {
                    it.copy(
                        lastReply = finalReply,
                        lastExecutedAction = actionBadge.orEmpty(),
                        statusDetail = actionBadge ?: "${settings.aiName} Ready"
                    )
                }
                maybeShowLockScreenHud(query, finalReply)

                if (speakReply) {
                    speakReply(finalReply)
                } else {
                    VoiceStateBus.update { it.copy(phase = AssistantCorePhase.STANDBY) }
                    restartListening(delayMs = 200L)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Error handling query", e)
                val errText = e.localizedMessage ?: "Unable to reach AI core."
                VoiceStateBus.update {
                    it.copy(
                        phase = AssistantCorePhase.STANDBY,
                        errorBanner = errText,
                        statusDetail = "Core error — retrying listener"
                    )
                }
                chatDao.insert(
                    ChatMessageEntity(
                        role = "model",
                        content = "System Alert: $errText",
                        executedAction = "ERROR"
                    )
                )
                if (speakReply) {
                    speakReply("Alert: $errText")
                } else {
                    restartListening(delayMs = 600L)
                }
            }
        }
    }

    private fun speakAndStopAfter(text: String) {
        if (!ttsReady) {
            shutdownExplicitly()
            return
        }
        beepSuppressor.restoreAudioStreams()
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit
            override fun onDone(utteranceId: String?) {
                mainHandler.post { shutdownExplicitly() }
            }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                mainHandler.post { shutdownExplicitly() }
            }
        })
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "shutdown_utterance")
    }

    private fun maybeShowLockScreenHud(command: String, reply: String) {
        if (!currentSettings.lockScreenReplyEnabled) return
        val km = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        val isLockedOrScreenOff = km.isKeyguardLocked || !pm.isInteractive
        if (!isLockedOrScreenOff) return

        val hudIntent = Intent(this, LockScreenHudActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(LockScreenHudActivity.EXTRA_COMMAND, command)
            putExtra(LockScreenHudActivity.EXTRA_REPLY, reply)
            putExtra(LockScreenHudActivity.EXTRA_AI_NAME, currentSettings.aiName)
        }
        val fullScreenPending = PendingIntent.getActivity(
            this,
            2001,
            hudIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val lockNotif = NotificationCompat.Builder(this, CHANNEL_LOCKSCREEN)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("${currentSettings.aiName} Lock-Screen Reply")
            .setContentText(reply.take(120))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setFullScreenIntent(fullScreenPending, true)
            .setAutoCancel(true)
            .build()

        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIF_ID_LOCKSCREEN, lockNotif)
        runCatching { startActivity(hudIntent) }
    }

    private fun shutdownExplicitly() {
        userExplicitlyStopped = true
        restartJob?.cancel()
        processingJob?.cancel()
        stopSpeechRecognizerNow()
        runCatching { tts?.stop() }
        beepSuppressor.restoreAudioStreams()
        releaseWakeLock()

        serviceScope.launch {
            settingsStore.update { it.copy(alwaysOnDesired = false) }
        }
        VoiceStateBus.update {
            it.copy(
                isServiceRunning = false,
                phase = AssistantCorePhase.OFFLINE,
                audioRmsLevel = 0f,
                statusDetail = "Core offline — tap to activate"
            )
        }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val serviceChannel = NotificationChannel(
                CHANNEL_SERVICE,
                getString(R.string.notification_channel_service),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                setShowBadge(false)
                setSound(null, null)
            }
            val lockChannel = NotificationChannel(
                CHANNEL_LOCKSCREEN,
                getString(R.string.notification_channel_lockscreen),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setSound(null, null)
            }
            nm.createNotificationChannel(serviceChannel)
            nm.createNotificationChannel(lockChannel)
        }
    }

    private fun updateForegroundNotification(detail: String) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIF_ID_SERVICE, buildServiceNotification(detail))
    }

    private fun buildServiceNotification(detail: String): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            101,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this,
            102,
            Intent(this, UltronVoiceService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_SERVICE)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("${currentSettings.aiName} Core Online")
            .setContentText(detail)
            .setOngoing(true)
            .setSilent(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openAppIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Turn Off", stopIntent)
            .build()
    }

    override fun onDestroy() {
        stopSpeechRecognizerNow()
        beepSuppressor.restoreAudioStreams()
        releaseWakeLock()
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
