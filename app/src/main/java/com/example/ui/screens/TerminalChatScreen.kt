package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.local.ChatMessageEntity
import com.example.data.prefs.UltronSettings
import com.example.ui.ChatStreamState
import com.example.ui.components.GlassCard
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.MatrixEmerald
import com.example.ui.theme.MatrixGlassElevated
import com.example.ui.theme.MatrixGlassSurface
import com.example.ui.theme.MatrixVoid
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun TerminalChatScreen(
    settings: UltronSettings,
    messages: List<ChatMessageEntity>,
    chatState: ChatStreamState,
    onSendPrompt: (String, Uri?) -> Unit,
    onTriggerMic: () -> Unit,
    onClearHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    var inputText by remember { mutableStateOf("") }
    var selectedImageUri by remember { mutableStateOf<Uri?>(null) }
    val listState = rememberLazyListState()

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri -> selectedImageUri = uri }
    )

    LaunchedEffect(messages.size, chatState) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "${settings.aiName.uppercase()} TERMINAL",
                    style = MaterialTheme.typography.titleLarge,
                    color = MatrixEmerald
                )
                Text(
                    text = "Multimodal Matrix Stream • ${settings.engineMode.displayName}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }
            IconButton(
                onClick = onClearHistory,
                modifier = Modifier.testTag("clear_chat_button")
            ) {
                Icon(Icons.Filled.DeleteSweep, contentDescription = "Clear terminal history", tint = TextSecondary)
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (messages.isEmpty()) {
                item {
                    GlassCard(glowColor = CyberCyan, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "TERMINAL READY",
                            style = MaterialTheme.typography.labelLarge,
                            color = CyberCyan
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Ask ${settings.aiName} anything by typing, tapping the mic, or attaching an image with the photo button. You can also command phone actions like opening apps, toggling flashlight, setting timers, or saving memories.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                }
            }

            items(messages, key = { it.id }) { msg ->
                val isUser = msg.role == "user"
                val displayText = if (!isUser && msg.id == messages.lastOrNull()?.id && chatState is ChatStreamState.Streaming) {
                    chatState.partialText.ifBlank { "..." }
                } else {
                    msg.content
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
                ) {
                    GlassCard(
                        glowColor = if (isUser) CyberCyan else MatrixEmerald,
                        cornerRadius = 18.dp,
                        modifier = Modifier.fillMaxWidth(0.90f)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isUser) settings.userName.uppercase() else settings.aiName.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isUser) CyberCyan else MatrixEmerald
                            )
                            if (!msg.executedAction.isNullOrBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = MatrixEmerald.copy(alpha = 0.16f),
                                    border = BorderStroke(1.dp, MatrixEmerald.copy(alpha = 0.5f))
                                ) {
                                    Text(
                                        text = msg.executedAction,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MatrixEmerald,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }

                        if (!msg.imageUri.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            AsyncImage(
                                model = Uri.parse(msg.imageUri),
                                contentDescription = "Attached visual input",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(160.dp)
                                    .clip(RoundedCornerShape(12.dp))
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = displayText,
                            style = MaterialTheme.typography.bodyLarge,
                            color = TextPrimary
                        )
                    }
                }
            }

            if (chatState is ChatStreamState.Loading) {
                item {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(vertical = 6.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = MatrixEmerald,
                            strokeWidth = 2.dp
                        )
                        Text(
                            text = "${settings.aiName} synthesizing...",
                            style = MaterialTheme.typography.labelSmall,
                            color = MatrixEmerald
                        )
                    }
                }
            }

            if (chatState is ChatStreamState.Error) {
                item {
                    GlassCard(glowColor = AlertCrimson, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "ERROR // ${chatState.message}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = AlertCrimson
                        )
                    }
                }
            }
        }

        // Attached image preview before sending
        if (selectedImageUri != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MatrixGlassSurface)
                    .padding(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AsyncImage(
                            model = selectedImageUri,
                            contentDescription = "Selected image preview",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(52.dp)
                                .clip(RoundedCornerShape(10.dp))
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Visual payload attached",
                            style = MaterialTheme.typography.labelLarge,
                            color = CyberCyan
                        )
                    }
                    IconButton(onClick = { selectedImageUri = null }) {
                        Icon(Icons.Filled.Close, contentDescription = "Remove image", tint = AlertCrimson)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Input Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            IconButton(
                onClick = {
                    photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                modifier = Modifier
                    .size(48.dp)
                    .testTag("attach_image_button")
            ) {
                Icon(Icons.Filled.AddPhotoAlternate, contentDescription = "Attach image", tint = CyberCyan)
            }

            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                placeholder = {
                    Text(
                        "Command ${settings.aiName}...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextMuted
                    )
                },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MatrixEmerald,
                    unfocusedBorderColor = MatrixEmerald.copy(alpha = 0.4f),
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary,
                    focusedContainerColor = MatrixGlassElevated,
                    unfocusedContainerColor = MatrixGlassSurface
                ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("terminal_input_field")
            )

            IconButton(
                onClick = onTriggerMic,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("terminal_mic_button")
            ) {
                Icon(Icons.Filled.Mic, contentDescription = "Listen by voice", tint = MatrixEmerald)
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MatrixEmerald,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("terminal_send_button")
            ) {
                IconButton(
                    onClick = {
                        val txt = inputText
                        val img = selectedImageUri
                        if (txt.isNotBlank() || img != null) {
                            inputText = ""
                            selectedImageUri = null
                            onSendPrompt(txt, img)
                        }
                    }
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Send prompt",
                        tint = MatrixVoid
                    )
                }
            }
        }
    }
}
