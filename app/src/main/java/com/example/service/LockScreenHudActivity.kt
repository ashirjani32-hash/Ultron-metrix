package com.example.service

import android.app.KeyguardManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.GlassCard
import com.example.ui.components.GlowingStatusPill
import com.example.ui.components.MatrixRainBackground
import com.example.ui.components.UltronAuraCore
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.MatrixEmerald
import com.example.ui.theme.MatrixVoid
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.UltronTheme

class LockScreenHudActivity : ComponentActivity() {

    companion object {
        const val EXTRA_COMMAND = "extra_command"
        const val EXTRA_REPLY = "extra_reply"
        const val EXTRA_AI_NAME = "extra_ai_name"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        configureLockScreenFlags()

        val initialCommand = intent?.getStringExtra(EXTRA_COMMAND).orEmpty()
        val initialReply = intent?.getStringExtra(EXTRA_REPLY).orEmpty()
        val aiName = intent?.getStringExtra(EXTRA_AI_NAME) ?: "Ultron"

        setContent {
            UltronTheme {
                val liveState by VoiceStateBus.state.collectAsStateWithLifecycle()
                val shownCommand = liveState.lastCommand.ifBlank { initialCommand }
                val shownReply = liveState.lastReply.ifBlank { initialReply }

                Box(modifier = Modifier.fillMaxSize()) {
                    MatrixRainBackground(intensity = 0.5f)
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .navigationBarsPadding()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            GlowingStatusPill(
                                label = "LOCK-SCREEN NEURAL LINK",
                                accentColor = CyberCyan
                            )
                            OutlinedButton(
                                onClick = { finish() },
                                modifier = Modifier.testTag("lockscreen_close_button")
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = "Close lock screen overlay")
                            }
                        }

                        UltronAuraCore(
                            phase = liveState.phase,
                            audioRmsLevel = liveState.audioRmsLevel,
                            aiName = aiName,
                            isActiveService = liveState.isServiceRunning,
                            onTapCore = { VoiceStateBus.emitCommand(ServiceCommand.TriggerImmediateListen) }
                        )

                        GlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            glowColor = MatrixEmerald
                        ) {
                            if (shownCommand.isNotBlank()) {
                                Text(
                                    text = "COMMAND // $shownCommand",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = CyberCyan
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                            }
                            Text(
                                text = shownReply.ifBlank { "Awaiting voice input..." },
                                style = MaterialTheme.typography.bodyLarge,
                                color = TextPrimary,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .verticalScroll(rememberScrollState())
                            )
                            if (liveState.lastExecutedAction.isNotBlank()) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = "[ACTION: ${liveState.lastExecutedAction}]",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Button(
                                onClick = { VoiceStateBus.emitCommand(ServiceCommand.TriggerImmediateListen) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MatrixEmerald,
                                    contentColor = MatrixVoid
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp)
                                    .testTag("lockscreen_listen_button")
                            ) {
                                Icon(Icons.Filled.Mic, contentDescription = null)
                                Text(" Speak", style = MaterialTheme.typography.labelLarge)
                            }
                            Button(
                                onClick = { VoiceStateBus.emitCommand(ServiceCommand.StopSpeaking) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = AlertCrimson.copy(alpha = 0.85f),
                                    contentColor = TextPrimary
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp)
                                    .testTag("lockscreen_mute_button")
                            ) {
                                Icon(Icons.Filled.VolumeOff, contentDescription = null)
                                Text(" Silence", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }
        }
    }

    private fun configureLockScreenFlags() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            val km = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
            km.requestDismissKeyguard(this, null)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
}
