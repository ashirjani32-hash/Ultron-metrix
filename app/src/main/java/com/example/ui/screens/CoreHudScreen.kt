package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.FlashlightOff
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.automation.DeviceTelemetry
import com.example.data.prefs.UltronSettings
import com.example.service.AssistantCorePhase
import com.example.service.VoiceLiveState
import com.example.ui.components.GlassCard
import com.example.ui.components.GlowingStatusPill
import com.example.ui.components.UltronAuraCore
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.MatrixEmerald
import com.example.ui.theme.MatrixGlassSurface
import com.example.ui.theme.MatrixVoid
import com.example.ui.theme.ReactorAmber
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun CoreHudScreen(
    settings: UltronSettings,
    voiceState: VoiceLiveState,
    telemetry: DeviceTelemetry,
    torchEnabled: Boolean,
    hasMicPermission: Boolean,
    onRequestMicAndStart: () -> Unit,
    onStopCore: () -> Unit,
    onToggleWakeWordMode: (Boolean) -> Unit,
    onToggleSilentMic: (Boolean) -> Unit,
    onToggleLockScreenReply: (Boolean) -> Unit,
    onToggleTorch: () -> Unit,
    onSilenceVoice: () -> Unit,
    onRunQuickPrompt: (String) -> Unit,
    onRefreshTelemetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Header HUD Status Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${settings.aiName.uppercase()} // MATRIX OS",
                    style = MaterialTheme.typography.titleLarge,
                    color = MatrixEmerald,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${settings.engineMode.displayName} • ${voiceState.statusDetail}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            GlowingStatusPill(
                label = if (voiceState.isServiceRunning) "ACTIVE" else "STANDBY",
                accentColor = if (voiceState.isServiceRunning) MatrixEmerald else ReactorAmber
            )
        }

        // Animated Aura Core Orb
        UltronAuraCore(
            phase = voiceState.phase,
            audioRmsLevel = voiceState.audioRmsLevel,
            aiName = settings.aiName,
            isActiveService = voiceState.isServiceRunning,
            onTapCore = {
                if (voiceState.isServiceRunning) onStopCore() else onRequestMicAndStart()
            },
            modifier = Modifier.testTag("aura_core_button")
        )

        // Master Always-On Power Control ("Active until user explicitly turns it off")
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (!voiceState.isServiceRunning) {
                Button(
                    onClick = onRequestMicAndStart,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MatrixEmerald,
                        contentColor = MatrixVoid
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("activate_core_button")
                ) {
                    Icon(Icons.Filled.PowerSettingsNew, contentDescription = null)
                    Text(
                        text = if (hasMicPermission) " ACTIVATE ALWAYS-ON" else " GRANT MIC & ACTIVATE",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            } else {
                Button(
                    onClick = onStopCore,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AlertCrimson,
                        contentColor = TextPrimary
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("deactivate_core_button")
                ) {
                    Icon(Icons.Filled.PowerSettingsNew, contentDescription = null)
                    Text(
                        text = " TURN OFF CORE",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (voiceState.phase == AssistantCorePhase.SPEAKING) {
                    OutlinedButton(
                        onClick = onSilenceVoice,
                        border = BorderStroke(1.dp, CyberCyan),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .height(52.dp)
                            .testTag("silence_voice_button")
                    ) {
                        Icon(Icons.Filled.VolumeOff, contentDescription = "Silence AI voice", tint = CyberCyan)
                    }
                }
            }
        }

        // Quick Mode Chips (Silent Mic, Wake Word, Lock-Screen Reply, Torch)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = settings.silentMicMode,
                onClick = { onToggleSilentMic(!settings.silentMicMode) },
                label = { Text("Silent Mic", style = MaterialTheme.typography.labelSmall) },
                leadingIcon = {
                    Icon(
                        if (settings.silentMicMode) Icons.Filled.MicOff else Icons.Filled.Mic,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MatrixEmerald.copy(alpha = 0.2f),
                    selectedLabelColor = MatrixEmerald,
                    selectedLeadingIconColor = MatrixEmerald
                ),
                modifier = Modifier.testTag("chip_silent_mic")
            )

            FilterChip(
                selected = settings.lockScreenReplyEnabled,
                onClick = { onToggleLockScreenReply(!settings.lockScreenReplyEnabled) },
                label = { Text("Lock-Screen Reply", style = MaterialTheme.typography.labelSmall) },
                leadingIcon = {
                    Icon(Icons.Filled.LockOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = CyberCyan.copy(alpha = 0.2f),
                    selectedLabelColor = CyberCyan,
                    selectedLeadingIconColor = CyberCyan
                ),
                modifier = Modifier.testTag("chip_lock_screen")
            )

            FilterChip(
                selected = settings.requireWakeWord,
                onClick = { onToggleWakeWordMode(!settings.requireWakeWord) },
                label = {
                    Text(
                        if (settings.requireWakeWord) "Wake: '${settings.wakeWord}'" else "Direct Listen",
                        style = MaterialTheme.typography.labelSmall
                    )
                },
                leadingIcon = {
                    Icon(Icons.Filled.Hearing, contentDescription = null, modifier = Modifier.size(16.dp))
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = ReactorAmber.copy(alpha = 0.2f),
                    selectedLabelColor = ReactorAmber,
                    selectedLeadingIconColor = ReactorAmber
                ),
                modifier = Modifier.testTag("chip_wake_word")
            )

            FilterChip(
                selected = torchEnabled,
                onClick = onToggleTorch,
                label = { Text(if (torchEnabled) "Torch ON" else "Torch", style = MaterialTheme.typography.labelSmall) },
                leadingIcon = {
                    Icon(
                        if (torchEnabled) Icons.Filled.FlashlightOn else Icons.Filled.FlashlightOff,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MatrixEmerald.copy(alpha = 0.2f),
                    selectedLabelColor = MatrixEmerald,
                    selectedLeadingIconColor = MatrixEmerald
                ),
                modifier = Modifier.testTag("chip_torch")
            )
        }

        // Error banner if mic/speech/AI error occurred
        AnimatedVisibility(
            visible = !voiceState.errorBanner.isNullOrBlank(),
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            GlassCard(glowColor = AlertCrimson, modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "NEURAL ALERT",
                    style = MaterialTheme.typography.labelSmall,
                    color = AlertCrimson
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = voiceState.errorBanner.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary
                )
            }
        }

        // Live Voice Transcript & Last Response Glass Card
        GlassCard(
            glowColor = CyberCyan,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "LIVE NEURAL FEED",
                    style = MaterialTheme.typography.labelSmall,
                    color = CyberCyan
                )
                if (voiceState.lastExecutedAction.isNotBlank()) {
                    Text(
                        text = "[${voiceState.lastExecutedAction}]",
                        style = MaterialTheme.typography.labelSmall,
                        color = MatrixEmerald
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = if (voiceState.liveTranscript.isNotBlank()) {
                    "You: ${voiceState.liveTranscript}"
                } else if (voiceState.lastCommand.isNotBlank()) {
                    "You: ${voiceState.lastCommand}"
                } else {
                    "Say anything in English, Urdu, Hindi, or Hinglish — e.g. \"YouTube kholo\", \"Battery kitni hai\", or ask any question."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
            if (voiceState.lastReply.isNotBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "${settings.aiName}: ${voiceState.lastReply}",
                    style = MaterialTheme.typography.bodyLarge,
                    color = TextPrimary
                )
            }
        }

        // Live Device Telemetry Grid
        GlassCard(
            glowColor = MatrixEmerald,
            onClick = onRefreshTelemetry,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "SYSTEM TELEMETRY // ${telemetry.deviceModel.uppercase()}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MatrixEmerald,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "SYNC",
                    style = MaterialTheme.typography.labelSmall,
                    color = CyberCyan
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                TelemetryItem(
                    icon = Icons.Filled.BatteryChargingFull,
                    label = "POWER",
                    value = "${telemetry.batteryPercent}%",
                    modifier = Modifier.weight(1f)
                )
                TelemetryItem(
                    icon = Icons.Filled.Memory,
                    label = "RAM",
                    value = "${telemetry.usedRamMb}/${telemetry.totalRamMb}M",
                    modifier = Modifier.weight(1f)
                )
                TelemetryItem(
                    icon = Icons.Filled.Storage,
                    label = "FREE",
                    value = "${telemetry.freeStorageGb}G",
                    modifier = Modifier.weight(1f)
                )
                TelemetryItem(
                    icon = Icons.Filled.Wifi,
                    label = "LINK",
                    value = telemetry.networkLabel.substringBefore(" "),
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Quick Voice Action Presets
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "QUICK COMMAND PRESETS",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val presets = listOf(
                    "System scan",
                    "YouTube kholo",
                    "Set timer 5 minutes",
                    "What time is it",
                    "Tell me a futuristic fact"
                )
                presets.forEach { preset ->
                    AssistChip(
                        onClick = { onRunQuickPrompt(preset) },
                        label = { Text(preset, style = MaterialTheme.typography.labelSmall) },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = MatrixGlassSurface,
                            labelColor = TextPrimary
                        ),
                        border = BorderStroke(1.dp, MatrixEmerald.copy(alpha = 0.4f)),
                        modifier = Modifier.testTag("quick_preset_${preset.lowercase().replace(" ", "_")}")
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Composable
private fun TelemetryItem(
    icon: ImageVector,
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, contentDescription = label, tint = CyberCyan, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary
        )
    }
}
