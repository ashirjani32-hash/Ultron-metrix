package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.prefs.AiEngineMode
import com.example.data.prefs.UltronSettings
import com.example.ui.components.GlassCard
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.MatrixEmerald
import com.example.ui.theme.MatrixVoid
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun SettingsScreen(
    settings: UltronSettings,
    isServiceRunning: Boolean,
    onUpdateSettings: ((UltronSettings) -> UltronSettings) -> Unit,
    onStartCore: () -> Unit,
    onStopCore: () -> Unit,
    modifier: Modifier = Modifier
) {
    var aiNameDraft by remember(settings.aiName) { mutableStateOf(settings.aiName) }
    var wakeWordDraft by remember(settings.wakeWord) { mutableStateOf(settings.wakeWord) }
    var userNameDraft by remember(settings.userName) { mutableStateOf(settings.userName) }
    var apiKeyDraft by remember(settings.customApiKey) { mutableStateOf(settings.customApiKey) }
    var geminiModelDraft by remember(settings.customModelId) { mutableStateOf(settings.customModelId) }
    var groqUrlDraft by remember(settings.customBaseUrl) { mutableStateOf(settings.customBaseUrl) }
    var groqModelDraft by remember(settings.groqModelId) { mutableStateOf(settings.groqModelId) }
    var showApiKey by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "${settings.aiName.uppercase()} CONFIG",
            style = MaterialTheme.typography.titleLarge,
            color = MatrixEmerald
        )
        Text(
            text = "Custom AI Identity • Free API Key Engine • Silent Mic • Lock-Screen Control",
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary
        )

        // 1. Custom AI Name & Identity
        GlassCard(glowColor = MatrixEmerald, modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.Person, contentDescription = null, tint = MatrixEmerald)
                Text("AI IDENTITY & NAME", style = MaterialTheme.typography.labelLarge, color = MatrixEmerald)
            }
            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = aiNameDraft,
                onValueChange = { aiNameDraft = it },
                label = { Text("Custom AI Name (e.g. Ultron, Jarvis, Jani)") },
                singleLine = true,
                colors = settingsFieldColors(),
                modifier = Modifier.fillMaxWidth().testTag("settings_ai_name_input")
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = wakeWordDraft,
                onValueChange = { wakeWordDraft = it },
                label = { Text("Wake Word Phrase") },
                singleLine = true,
                colors = settingsFieldColors(),
                modifier = Modifier.fillMaxWidth().testTag("settings_wake_word_input")
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = userNameDraft,
                onValueChange = { userNameDraft = it },
                label = { Text("Your Name (How AI addresses you)") },
                singleLine = true,
                colors = settingsFieldColors(),
                modifier = Modifier.fillMaxWidth().testTag("settings_user_name_input")
            )
            Spacer(modifier = Modifier.height(10.dp))
            Button(
                onClick = {
                    onUpdateSettings {
                        it.copy(
                            aiName = aiNameDraft.trim().ifBlank { "Ultron" },
                            wakeWord = wakeWordDraft.trim().lowercase().ifBlank {
                                aiNameDraft.trim().lowercase().ifBlank { "ultron" }
                            },
                            userName = userNameDraft.trim().ifBlank { "Commander" }
                        )
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = MatrixEmerald, contentColor = MatrixVoid),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("save_identity_button")
            ) {
                Text("APPLY AI IDENTITY", style = MaterialTheme.typography.labelLarge)
            }
        }

        // 2. AI Engine & Free API Key Option
        GlassCard(glowColor = CyberCyan, modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.Key, contentDescription = null, tint = CyberCyan)
                Text("AI ENGINE & FREE API KEY", style = MaterialTheme.typography.labelLarge, color = CyberCyan)
            }
            Spacer(modifier = Modifier.height(8.dp))

            AiEngineMode.entries.forEach { mode ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = settings.engineMode == mode,
                        onClick = { onUpdateSettings { it.copy(engineMode = mode) } },
                        colors = RadioButtonDefaults.colors(selectedColor = CyberCyan),
                        modifier = Modifier.testTag("engine_radio_${mode.name.lowercase()}")
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(mode.displayName, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        Text(mode.subtitle, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                    }
                }
            }

            if (settings.engineMode == AiEngineMode.CUSTOM_GEMINI_KEY || settings.engineMode == AiEngineMode.CUSTOM_GROQ_KEY) {
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = apiKeyDraft,
                    onValueChange = { apiKeyDraft = it },
                    label = {
                        Text(
                            if (settings.engineMode == AiEngineMode.CUSTOM_GEMINI_KEY) {
                                "Free Gemini API Key (Google AI Studio)"
                            } else {
                                "Free Groq / OpenAI-Compatible API Key"
                            }
                        )
                    },
                    visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showApiKey = !showApiKey }) {
                            Icon(
                                if (showApiKey) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = "Toggle key visibility",
                                tint = CyberCyan
                            )
                        }
                    },
                    singleLine = true,
                    colors = settingsFieldColors(),
                    modifier = Modifier.fillMaxWidth().testTag("settings_api_key_input")
                )

                Spacer(modifier = Modifier.height(8.dp))
                if (settings.engineMode == AiEngineMode.CUSTOM_GEMINI_KEY) {
                    OutlinedTextField(
                        value = geminiModelDraft,
                        onValueChange = { geminiModelDraft = it },
                        label = { Text("Gemini Model ID") },
                        singleLine = true,
                        colors = settingsFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("gemini-2.5-flash", "gemini-2.5-flash-lite").forEach { preset ->
                            FilterChip(
                                selected = geminiModelDraft == preset,
                                onClick = { geminiModelDraft = preset },
                                label = { Text(preset, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = groqUrlDraft,
                        onValueChange = { groqUrlDraft = it },
                        label = { Text("Chat Completions URL") },
                        singleLine = true,
                        colors = settingsFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = groqModelDraft,
                        onValueChange = { groqModelDraft = it },
                        label = { Text("Model ID (e.g. llama-3.3-70b-versatile)") },
                        singleLine = true,
                        colors = settingsFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = {
                        onUpdateSettings {
                            it.copy(
                                customApiKey = apiKeyDraft.trim(),
                                customModelId = geminiModelDraft.trim().ifBlank { "gemini-2.5-flash" },
                                customBaseUrl = groqUrlDraft.trim().ifBlank { "https://api.groq.com/openai/v1/chat/completions" },
                                groqModelId = groqModelDraft.trim().ifBlank { "llama-3.3-70b-versatile" }
                            )
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CyberCyan, contentColor = MatrixVoid),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("save_api_key_button")
                ) {
                    Text("SAVE FREE API KEY CONFIG", style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        // 3. Always-On Voice, Silent Mic & Lock Screen Behavior
        GlassCard(glowColor = MatrixEmerald, modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.Security, contentDescription = null, tint = MatrixEmerald)
                Text("ALWAYS-ON & LOCK SCREEN", style = MaterialTheme.typography.labelLarge, color = MatrixEmerald)
            }
            Spacer(modifier = Modifier.height(8.dp))

            SettingSwitchRow(
                title = "Always-On Background Core",
                subtitle = "Stays active listening until you explicitly turn it off",
                checked = isServiceRunning,
                onCheckedChange = { enabled -> if (enabled) onStartCore() else onStopCore() },
                testTag = "switch_always_on"
            )
            SettingSwitchRow(
                title = "Silent Mic Mode (No Beep)",
                subtitle = "Suppresses Android mic start/stop sound effects",
                checked = settings.silentMicMode,
                onCheckedChange = { checked -> onUpdateSettings { it.copy(silentMicMode = checked) } },
                testTag = "switch_silent_mic"
            )
            SettingSwitchRow(
                title = "Lock-Screen Reply HUD",
                subtitle = "Speaks replies & wakes HUD overlay while screen is locked",
                checked = settings.lockScreenReplyEnabled,
                onCheckedChange = { checked -> onUpdateSettings { it.copy(lockScreenReplyEnabled = checked) } },
                testTag = "switch_lock_screen"
            )
            SettingSwitchRow(
                title = "Require Wake Word",
                subtitle = "Only respond after hearing '${settings.wakeWord}'",
                checked = settings.requireWakeWord,
                onCheckedChange = { checked -> onUpdateSettings { it.copy(requireWakeWord = checked) } },
                testTag = "switch_wake_word"
            )
            SettingSwitchRow(
                title = "Auto-Speak Voice Replies",
                subtitle = "Read every AI response aloud via Text-to-Speech",
                checked = settings.autoSpeakReplies,
                onCheckedChange = { checked -> onUpdateSettings { it.copy(autoSpeakReplies = checked) } },
                testTag = "switch_auto_speak"
            )
        }

        // 4. Voice Tone & Matrix Visuals
        GlassCard(glowColor = CyberCyan, modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.Tune, contentDescription = null, tint = CyberCyan)
                Text("VOICE & MATRIX EFFECTS", style = MaterialTheme.typography.labelLarge, color = CyberCyan)
            }
            Spacer(modifier = Modifier.height(10.dp))

            Text(
                "Voice Speed: ${String.format(java.util.Locale.US, "%.2fx", settings.ttsSpeechRate)}",
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary
            )
            Slider(
                value = settings.ttsSpeechRate,
                onValueChange = { rate -> onUpdateSettings { it.copy(ttsSpeechRate = rate) } },
                valueRange = 0.7f..1.5f,
                colors = SliderDefaults.colors(thumbColor = MatrixEmerald, activeTrackColor = MatrixEmerald)
            )

            Text(
                "Voice Pitch: ${String.format(java.util.Locale.US, "%.2f", settings.ttsPitch)}",
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary
            )
            Slider(
                value = settings.ttsPitch,
                onValueChange = { pitch -> onUpdateSettings { it.copy(ttsPitch = pitch) } },
                valueRange = 0.65f..1.35f,
                colors = SliderDefaults.colors(thumbColor = CyberCyan, activeTrackColor = CyberCyan)
            )

            Text(
                "Matrix Rain Density: ${(settings.matrixRainIntensity * 100).toInt()}%",
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary
            )
            Slider(
                value = settings.matrixRainIntensity,
                onValueChange = { rain -> onUpdateSettings { it.copy(matrixRainIntensity = rain) } },
                valueRange = 0f..1f,
                colors = SliderDefaults.colors(thumbColor = MatrixEmerald, activeTrackColor = MatrixEmerald)
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MatrixVoid,
                checkedTrackColor = MatrixEmerald,
                uncheckedThumbColor = TextSecondary
            ),
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun settingsFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = MatrixEmerald,
    unfocusedBorderColor = MatrixEmerald.copy(alpha = 0.4f),
    focusedTextColor = TextPrimary,
    unfocusedTextColor = TextPrimary,
    focusedLabelColor = MatrixEmerald,
    unfocusedLabelColor = TextMuted
)
