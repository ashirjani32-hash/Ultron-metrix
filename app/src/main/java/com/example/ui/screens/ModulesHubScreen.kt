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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults.SecondaryIndicator
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.automation.DeviceTelemetry
import com.example.automation.InstalledAppInfo
import com.example.data.local.CustomMacroEntity
import com.example.data.local.MemoryNoteEntity
import com.example.data.prefs.UltronSettings
import com.example.ui.components.GlassCard
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.MatrixEmerald
import com.example.ui.theme.MatrixGlassSurface
import com.example.ui.theme.MatrixVoid
import com.example.ui.theme.ReactorAmber
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun ModulesHubScreen(
    settings: UltronSettings,
    memories: List<MemoryNoteEntity>,
    macros: List<CustomMacroEntity>,
    installedApps: List<InstalledAppInfo>,
    telemetry: DeviceTelemetry,
    onAddMemory: (String, String, String) -> Unit,
    onDeleteMemory: (Long) -> Unit,
    onAddMacro: (String, String, String, String) -> Unit,
    onDeleteMacro: (Long) -> Unit,
    onLaunchApp: (InstalledAppInfo) -> Unit,
    onRefreshTelemetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("MACROS", "VAULT", "APPS", "SYSTEM")

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Text(
            text = "${settings.aiName.uppercase()} MODULES",
            style = MaterialTheme.typography.titleLarge,
            color = MatrixEmerald
        )
        Text(
            text = "Voice Macros • Neural Memory Vault • App Matrix • Diagnostics",
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary
        )
        Spacer(modifier = Modifier.height(10.dp))

        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = MatrixGlassSurface,
            contentColor = MatrixEmerald,
            indicator = { tabPositions ->
                SecondaryIndicator(
                    modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                    color = MatrixEmerald
                )
            }
        ) {
            tabs.forEachIndexed { index, title ->
                Tab(
                    selected = selectedTab == index,
                    onClick = { selectedTab = index },
                    text = {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selectedTab == index) MatrixEmerald else TextSecondary
                        )
                    },
                    modifier = Modifier.testTag("module_tab_${title.lowercase()}")
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        when (selectedTab) {
            0 -> MacrosTab(macros = macros, onAddMacro = onAddMacro, onDeleteMacro = onDeleteMacro)
            1 -> VaultTab(memories = memories, onAddMemory = onAddMemory, onDeleteMemory = onDeleteMemory)
            2 -> AppsTab(apps = installedApps, onLaunchApp = onLaunchApp)
            3 -> SystemTab(telemetry = telemetry, onRefreshTelemetry = onRefreshTelemetry)
        }
    }
}

@Composable
private fun MacrosTab(
    macros: List<CustomMacroEntity>,
    onAddMacro: (String, String, String, String) -> Unit,
    onDeleteMacro: (Long) -> Unit
) {
    var trigger by remember { mutableStateOf("") }
    var actionType by remember { mutableStateOf("OPEN_APP") }
    var payload by remember { mutableStateOf("") }
    var reply by remember { mutableStateOf("") }

    val actionTypes = listOf(
        "OPEN_APP" to "Open App",
        "TORCH_ON" to "Torch On",
        "TORCH_OFF" to "Torch Off",
        "WEB_SEARCH" to "Web Search"
    )

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            GlassCard(glowColor = CyberCyan, modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.Bolt, contentDescription = null, tint = CyberCyan)
                    Text("CREATE VOICE MACRO", style = MaterialTheme.typography.labelLarge, color = CyberCyan)
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = trigger,
                    onValueChange = { trigger = it },
                    label = { Text("Voice Trigger Phrase (e.g. 'gaming mode')") },
                    singleLine = true,
                    colors = matrixFieldColors(),
                    modifier = Modifier.fillMaxWidth().testTag("macro_trigger_input")
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    actionTypes.forEach { (code, label) ->
                        FilterChip(
                            selected = actionType == code,
                            onClick = { actionType = code },
                            label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MatrixEmerald.copy(alpha = 0.2f),
                                selectedLabelColor = MatrixEmerald
                            )
                        )
                    }
                }
                if (actionType == "OPEN_APP" || actionType == "WEB_SEARCH") {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = payload,
                        onValueChange = { payload = it },
                        label = {
                            Text(if (actionType == "OPEN_APP") "Target App Name (e.g. YouTube)" else "Search Query")
                        },
                        singleLine = true,
                        colors = matrixFieldColors(),
                        modifier = Modifier.fillMaxWidth().testTag("macro_payload_input")
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = reply,
                    onValueChange = { reply = it },
                    label = { Text("Spoken Reply Confirmation") },
                    singleLine = true,
                    colors = matrixFieldColors(),
                    modifier = Modifier.fillMaxWidth().testTag("macro_reply_input")
                )
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = {
                        if (trigger.isNotBlank()) {
                            onAddMacro(trigger, actionType, payload, reply)
                            trigger = ""
                            payload = ""
                            reply = ""
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MatrixEmerald, contentColor = MatrixVoid),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("save_macro_button")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Text(" SAVE VOICE MACRO", style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        if (macros.isEmpty()) {
            item {
                GlassCard(glowColor = MatrixEmerald, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "No custom macros yet. Add a phrase above to trigger instant hands-free actions.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
            }
        }

        items(macros, key = { it.id }) { macro ->
            GlassCard(glowColor = MatrixEmerald, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "\"${macro.triggerPhrase}\"",
                            style = MaterialTheme.typography.titleMedium,
                            color = MatrixEmerald
                        )
                        Text(
                            text = "${macro.actionType} ${macro.actionPayload}".trim(),
                            style = MaterialTheme.typography.labelSmall,
                            color = CyberCyan
                        )
                        Text(
                            text = "Reply: ${macro.spokenConfirmation}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                    IconButton(onClick = { onDeleteMacro(macro.id) }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Delete macro", tint = AlertCrimson)
                    }
                }
            }
        }
    }
}

@Composable
private fun VaultTab(
    memories: List<MemoryNoteEntity>,
    onAddMemory: (String, String, String) -> Unit,
    onDeleteMemory: (Long) -> Unit
) {
    var noteInput by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("MEMORY") }

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            GlassCard(glowColor = MatrixEmerald, modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.Psychology, contentDescription = null, tint = MatrixEmerald)
                    Text("NEURAL MEMORY VAULT", style = MaterialTheme.typography.labelLarge, color = MatrixEmerald)
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Memories saved here are automatically recalled by the AI in every conversation.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("MEMORY", "NOTE", "REMINDER").forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = noteInput,
                    onValueChange = { noteInput = it },
                    label = { Text("Add fact, note, or reminder...") },
                    colors = matrixFieldColors(),
                    modifier = Modifier.fillMaxWidth().testTag("vault_note_input")
                )
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = {
                        if (noteInput.isNotBlank()) {
                            onAddMemory(noteInput.take(36), noteInput, category)
                            noteInput = ""
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MatrixEmerald, contentColor = MatrixVoid),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("save_memory_button")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Text(" STORE IN VAULT", style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        items(memories, key = { it.id }) { mem ->
            GlassCard(glowColor = CyberCyan, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(mem.category, style = MaterialTheme.typography.labelSmall, color = ReactorAmber)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(mem.content, style = MaterialTheme.typography.bodyLarge, color = TextPrimary)
                    }
                    IconButton(onClick = { onDeleteMemory(mem.id) }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Delete memory", tint = AlertCrimson)
                    }
                }
            }
        }
    }
}

@Composable
private fun AppsTab(
    apps: List<InstalledAppInfo>,
    onLaunchApp: (InstalledAppInfo) -> Unit
) {
    var search by remember { mutableStateOf("") }
    val filtered = remember(apps, search) {
        if (search.isBlank()) apps else apps.filter {
            it.label.contains(search, ignoreCase = true)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            label = { Text("Filter installed apps (say \"Open <App>\" or \"<App> kholo\")") },
            singleLine = true,
            colors = matrixFieldColors(),
            modifier = Modifier.fillMaxWidth().testTag("apps_search_field")
        )
        Spacer(modifier = Modifier.height(10.dp))
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            items(filtered, key = { it.packageName }) { app ->
                GlassCard(
                    glowColor = CyberCyan,
                    onClick = { onLaunchApp(app) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.Apps, contentDescription = null, tint = MatrixEmerald, modifier = Modifier.size(20.dp))
                            Column {
                                Text(
                                    text = app.label,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Voice: \"Open ${app.label}\" / \"${app.label} kholo\"",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Text("LAUNCH", style = MaterialTheme.typography.labelSmall, color = CyberCyan)
                    }
                }
            }
        }
    }
}

@Composable
private fun SystemTab(
    telemetry: DeviceTelemetry,
    onRefreshTelemetry: () -> Unit
) {
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            GlassCard(glowColor = MatrixEmerald, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.Memory, contentDescription = null, tint = MatrixEmerald)
                        Text("HARDWARE DIAGNOSTICS", style = MaterialTheme.typography.labelLarge, color = MatrixEmerald)
                    }
                    OutlinedButton(
                        onClick = onRefreshTelemetry,
                        border = BorderStroke(1.dp, CyberCyan),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Refresh telemetry", tint = CyberCyan)
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                DiagnosticRow("Device Node", telemetry.deviceModel)
                DiagnosticRow("Power Level", "${telemetry.batteryPercent}% (${if (telemetry.isCharging) "Charging" else "Discharging"})")
                DiagnosticRow("Memory Usage", "${telemetry.usedRamMb} MB / ${telemetry.totalRamMb} MB")
                DiagnosticRow("Internal Storage", "${telemetry.freeStorageGb} GB free of ${telemetry.totalStorageGb} GB")
                DiagnosticRow("Network Link", telemetry.networkLabel)
            }
        }
    }
}

@Composable
private fun DiagnosticRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        Text(value, style = MaterialTheme.typography.labelLarge, color = TextPrimary)
    }
}

@Composable
private fun matrixFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = MatrixEmerald,
    unfocusedBorderColor = MatrixEmerald.copy(alpha = 0.4f),
    focusedTextColor = TextPrimary,
    unfocusedTextColor = TextPrimary,
    focusedLabelColor = MatrixEmerald,
    unfocusedLabelColor = TextMuted
)
