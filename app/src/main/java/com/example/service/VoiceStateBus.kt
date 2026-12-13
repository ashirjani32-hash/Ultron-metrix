package com.example.service

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AssistantCorePhase {
    OFFLINE,
    STANDBY,
    LISTENING,
    THINKING,
    SPEAKING
}

data class VoiceLiveState(
    val isServiceRunning: Boolean = false,
    val phase: AssistantCorePhase = AssistantCorePhase.OFFLINE,
    val audioRmsLevel: Float = 0f,
    val liveTranscript: String = "",
    val lastCommand: String = "",
    val lastReply: String = "",
    val lastExecutedAction: String = "",
    val activeWakeWindowUntilMs: Long = 0L,
    val statusDetail: String = "Tap core to activate continuous neural link",
    val errorBanner: String? = null
)

sealed interface ServiceCommand {
    data class ProcessPrompt(val text: String, val speakReply: Boolean = true) : ServiceCommand
    data object StopSpeaking : ServiceCommand
    data object TriggerImmediateListen : ServiceCommand
}

object VoiceStateBus {
    private val _state = MutableStateFlow(VoiceLiveState())
    val state: StateFlow<VoiceLiveState> = _state.asStateFlow()

    private val _commands = MutableSharedFlow<ServiceCommand>(extraBufferCapacity = 16)
    val commands: SharedFlow<ServiceCommand> = _commands.asSharedFlow()

    fun update(transform: (VoiceLiveState) -> VoiceLiveState) {
        _state.value = transform(_state.value)
    }

    fun emitCommand(command: ServiceCommand) {
        _commands.tryEmit(command)
    }
}
