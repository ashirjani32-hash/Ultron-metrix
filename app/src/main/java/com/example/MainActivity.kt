package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ai.configureAppCheck
import com.example.ui.UltronViewModel
import com.example.ui.components.MatrixRainBackground
import com.example.ui.screens.CoreHudScreen
import com.example.ui.screens.ModulesHubScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TerminalChatScreen
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.MatrixDeepBg
import com.example.ui.theme.MatrixEmerald
import com.example.ui.theme.MatrixGlassElevated
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.UltronTheme

enum class UltronDestination(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    CORE("Core", Icons.Filled.Hub, Icons.Outlined.Hub),
    TERMINAL("Terminal", Icons.Filled.Terminal, Icons.Outlined.Terminal),
    MODULES("Modules", Icons.Filled.Extension, Icons.Outlined.Extension),
    CONFIG("Config", Icons.Filled.Settings, Icons.Outlined.Settings)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure App Check with launch intent before any UI or Firebase operations
        configureAppCheck(this, intent)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        enableEdgeToEdge()

        setContent {
            UltronTheme {
                UltronAppShell()
            }
        }
    }
}

@Composable
fun UltronAppShell(
    viewModel: UltronViewModel = viewModel()
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val voiceState by viewModel.voiceState.collectAsStateWithLifecycle()
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val memories by viewModel.memories.collectAsStateWithLifecycle()
    val macros by viewModel.macros.collectAsStateWithLifecycle()
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val installedApps by viewModel.installedApps.collectAsStateWithLifecycle()
    val chatState by viewModel.chatState.collectAsStateWithLifecycle()
    val torchEnabled by viewModel.torchEnabled.collectAsStateWithLifecycle()

    var currentDest by remember { mutableStateOf(UltronDestination.CORE) }
    BackHandler(enabled = currentDest != UltronDestination.CORE) {
        currentDest = UltronDestination.CORE
    }
    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val micGranted = results[Manifest.permission.RECORD_AUDIO]
            ?: (ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED)
        hasMicPermission = micGranted
        if (micGranted) {
            viewModel.startAlwaysOnCore()
        }
    }

    fun requestPermissionsAndStartCore() {
        val needed = buildList {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                add(Manifest.permission.RECORD_AUDIO)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        if (needed.isEmpty()) {
            hasMicPermission = true
            viewModel.startAlwaysOnCore()
        } else {
            permissionLauncher.launch(needed.toTypedArray())
        }
    }

    LaunchedEffect(settings.alwaysOnDesired, hasMicPermission) {
        if (settings.alwaysOnDesired && hasMicPermission && !voiceState.isServiceRunning) {
            viewModel.startAlwaysOnCore()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        MatrixRainBackground(intensity = settings.matrixRainIntensity)

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 680.dp

            Scaffold(
                containerColor = Color.Transparent,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                bottomBar = {
                    if (!useRail) {
                        NavigationBar(
                            containerColor = MatrixGlassElevated.copy(alpha = 0.92f),
                            modifier = Modifier.navigationBarsPadding()
                        ) {
                            UltronDestination.entries.forEach { dest ->
                                val selected = currentDest == dest
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { currentDest = dest },
                                    icon = {
                                        Icon(
                                            if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = dest.label
                                        )
                                    },
                                    label = {
                                        Text(dest.label, style = MaterialTheme.typography.labelSmall)
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = MatrixEmerald,
                                        selectedTextColor = MatrixEmerald,
                                        indicatorColor = MatrixEmerald.copy(alpha = 0.16f),
                                        unselectedIconColor = TextSecondary,
                                        unselectedTextColor = TextSecondary
                                    ),
                                    modifier = Modifier.testTag("nav_${dest.name.lowercase()}")
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .padding(innerPadding)
                ) {
                    if (useRail) {
                        NavigationRail(
                            containerColor = MatrixDeepBg.copy(alpha = 0.88f)
                        ) {
                            UltronDestination.entries.forEach { dest ->
                                val selected = currentDest == dest
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { currentDest = dest },
                                    icon = {
                                        Icon(
                                            if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = dest.label
                                        )
                                    },
                                    label = { Text(dest.label, style = MaterialTheme.typography.labelSmall) },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = MatrixEmerald,
                                        selectedTextColor = MatrixEmerald,
                                        indicatorColor = CyberCyan.copy(alpha = 0.16f),
                                        unselectedIconColor = TextSecondary,
                                        unselectedTextColor = TextSecondary
                                    )
                                )
                            }
                        }
                    }

                    AnimatedContent(
                        targetState = currentDest,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        modifier = Modifier.weight(1f),
                        label = "destinationTransition"
                    ) { dest ->
                        when (dest) {
                            UltronDestination.CORE -> CoreHudScreen(
                                settings = settings,
                                voiceState = voiceState,
                                telemetry = telemetry,
                                torchEnabled = torchEnabled,
                                hasMicPermission = hasMicPermission,
                                onRequestMicAndStart = { requestPermissionsAndStartCore() },
                                onStopCore = { viewModel.stopAlwaysOnCore() },
                                onToggleWakeWordMode = { req ->
                                    viewModel.updateSettings { it.copy(requireWakeWord = req) }
                                },
                                onToggleSilentMic = { silent ->
                                    viewModel.updateSettings { it.copy(silentMicMode = silent) }
                                },
                                onToggleLockScreenReply = { lock ->
                                    viewModel.updateSettings { it.copy(lockScreenReplyEnabled = lock) }
                                },
                                onToggleTorch = { viewModel.toggleTorch() },
                                onSilenceVoice = { viewModel.silenceVoice() },
                                onRunQuickPrompt = { prompt ->
                                    viewModel.sendChatPrompt(prompt)
                                },
                                onRefreshTelemetry = { viewModel.refreshTelemetry() }
                            )

                            UltronDestination.TERMINAL -> TerminalChatScreen(
                                settings = settings,
                                messages = messages,
                                chatState = chatState,
                                onSendPrompt = { txt, uri -> viewModel.sendChatPrompt(txt, uri) },
                                onTriggerMic = {
                                    if (hasMicPermission) {
                                        viewModel.triggerVoiceListenNow()
                                    } else {
                                        requestPermissionsAndStartCore()
                                    }
                                },
                                onClearHistory = { viewModel.clearChatHistory() }
                            )

                            UltronDestination.MODULES -> ModulesHubScreen(
                                settings = settings,
                                memories = memories,
                                macros = macros,
                                installedApps = installedApps,
                                telemetry = telemetry,
                                onAddMemory = { t, c, cat -> viewModel.addMemory(t, c, cat) },
                                onDeleteMemory = { id -> viewModel.deleteMemory(id) },
                                onAddMacro = { trig, act, pay, rep -> viewModel.addMacro(trig, act, pay, rep) },
                                onDeleteMacro = { id -> viewModel.deleteMacro(id) },
                                onLaunchApp = { app -> viewModel.launchApp(app.packageName, app.label) },
                                onRefreshTelemetry = { viewModel.refreshTelemetry() }
                            )

                            UltronDestination.CONFIG -> SettingsScreen(
                                settings = settings,
                                isServiceRunning = voiceState.isServiceRunning,
                                onUpdateSettings = { viewModel.updateSettings(it) },
                                onStartCore = { requestPermissionsAndStartCore() },
                                onStopCore = { viewModel.stopAlwaysOnCore() }
                            )
                        }
                    }
                }
            }
        }
    }
}
