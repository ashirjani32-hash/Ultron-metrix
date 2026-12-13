package com.example.automation

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.AlarmClock
import android.provider.Settings
import com.example.data.local.CustomMacroEntity
import com.example.data.local.MacroDao
import com.example.data.local.MemoryDao
import com.example.data.local.MemoryNoteEntity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

data class InstalledAppInfo(
    val label: String,
    val packageName: String
)

data class DeviceTelemetry(
    val batteryPercent: Int,
    val isCharging: Boolean,
    val usedRamMb: Long,
    val totalRamMb: Long,
    val freeStorageGb: Double,
    val totalStorageGb: Double,
    val networkLabel: String,
    val deviceModel: String
)

data class CommandExecutionResult(
    val handledLocally: Boolean,
    val replyText: String = "",
    val actionBadge: String? = null,
    val shouldStopService: Boolean = false
)

class DeviceCommandExecutor(
    private val context: Context,
    private val memoryDao: MemoryDao,
    private val macroDao: MacroDao
) {
    private var cachedApps: List<InstalledAppInfo>? = null

    fun getInstalledApps(forceRefresh: Boolean = false): List<InstalledAppInfo> {
        if (!forceRefresh && cachedApps != null) return cachedApps!!
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0)
        }
        val list = resolved
            .map { info ->
                InstalledAppInfo(
                    label = info.loadLabel(pm)?.toString().orEmpty(),
                    packageName = info.activityInfo.packageName
                )
            }
            .filter { it.label.isNotBlank() && it.packageName != context.packageName }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }
        cachedApps = list
        return list
    }

    fun readTelemetry(): DeviceTelemetry {
        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val batteryPct = if (level >= 0 && scale > 0) (level * 100f / scale).roundToInt() else 100
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)
        val totalMb = memInfo.totalMem / (1024L * 1024L)
        val availMb = memInfo.availMem / (1024L * 1024L)
        val usedMb = (totalMb - availMb).coerceAtLeast(0L)

        val stat = StatFs(Environment.getDataDirectory().path)
        val totalGb = (stat.blockCountLong * stat.blockSizeLong) / (1024.0 * 1024.0 * 1024.0)
        val freeGb = (stat.availableBlocksLong * stat.blockSizeLong) / (1024.0 * 1024.0 * 1024.0)

        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = cm.getNetworkCapabilities(cm.activeNetwork)
        val netLabel = when {
            caps == null -> "Offline"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi Linked"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular 5G/4G"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            else -> "Connected"
        }

        return DeviceTelemetry(
            batteryPercent = batteryPct,
            isCharging = isCharging,
            usedRamMb = usedMb,
            totalRamMb = totalMb,
            freeStorageGb = (freeGb * 10).roundToInt() / 10.0,
            totalStorageGb = (totalGb * 10).roundToInt() / 10.0,
            networkLabel = netLabel,
            deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}"
        )
    }

    suspend fun tryExecuteFastLocalCommand(
        rawInput: String,
        aiName: String
    ): CommandExecutionResult {
        val text = rawInput.trim()
        val lower = text.lowercase(Locale.ROOT)

        // 1. Explicit shutdown command (stays active until user explicitly turns it off)
        if (lower in listOf(
                "stop listening", "shut down", "shutdown", "turn off $aiName".lowercase(),
                "$aiName band karo".lowercase(), "$aiName off ho jao".lowercase(),
                "band ho jao", "deactivate $aiName".lowercase(), "power off core"
            )
        ) {
            return CommandExecutionResult(
                handledLocally = true,
                replyText = "$aiName core shutting down on your command.",
                actionBadge = "CORE_DEACTIVATED",
                shouldStopService = true
            )
        }

        // 2. Check user-created custom macros first
        val macros = macroDao.getEnabledMacros()
        val matchedMacro = macros.firstOrNull { macro ->
            lower.contains(macro.triggerPhrase.trim().lowercase(Locale.ROOT))
        }
        if (matchedMacro != null) {
            return executeMacro(matchedMacro)
        }

        // 3. Flashlight / Torch control
        if ((lower.contains("flashlight") || lower.contains("torch") || lower.contains("flash light") || lower.contains("light")) &&
            (lower.contains("on") || lower.contains("jalao") || lower.contains("chalu") || lower.contains("kholo"))
        ) {
            val ok = setTorch(true)
            return CommandExecutionResult(
                handledLocally = true,
                replyText = if (ok) "Flashlight activated." else "Flashlight hardware unavailable on this device.",
                actionBadge = if (ok) "TORCH_ON" else "TORCH_UNAVAILABLE"
            )
        }
        if ((lower.contains("flashlight") || lower.contains("torch") || lower.contains("flash light") || lower.contains("light")) &&
            (lower.contains("off") || lower.contains("band") || lower.contains("bujhao"))
        ) {
            val ok = setTorch(false)
            return CommandExecutionResult(
                handledLocally = true,
                replyText = if (ok) "Flashlight deactivated." else "Flashlight hardware unavailable on this device.",
                actionBadge = if (ok) "TORCH_OFF" else "TORCH_UNAVAILABLE"
            )
        }

        // 4. Time & Date
        if (lower.contains("what time") || lower.contains("current time") || lower.contains("time kya") || lower == "time") {
            val now = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date())
            return CommandExecutionResult(
                handledLocally = true,
                replyText = "The current time is $now.",
                actionBadge = "CLOCK_QUERY"
            )
        }
        if (lower.contains("what date") || lower.contains("today's date") || lower.contains("aaj ki tarikh") || lower.contains("date kya")) {
            val today = SimpleDateFormat("EEEE, MMMM d, yyyy", Locale.getDefault()).format(Date())
            return CommandExecutionResult(
                handledLocally = true,
                replyText = "Today is $today.",
                actionBadge = "DATE_QUERY"
            )
        }

        // 5. System Diagnostics / Battery / RAM
        if (lower.contains("battery") || lower.contains("system scan") || lower.contains("diagnostics") || lower.contains("ram status")) {
            val t = readTelemetry()
            val chargeText = if (t.isCharging) "charging" else "on battery"
            return CommandExecutionResult(
                handledLocally = true,
                replyText = "Diagnostics complete: Battery at ${t.batteryPercent}% ($chargeText), memory ${t.usedRamMb} of ${t.totalRamMb} MB active, ${t.freeStorageGb} GB storage free, network ${t.networkLabel}.",
                actionBadge = "SYSTEM_SCAN"
            )
        }

        // 6. Save Memory / Note directly
        val rememberMatch = Regex("^(?:remember(?: that)?|yaad rakhna(?: ke)?|save note|note save karo)\\s+(.+)$", RegexOption.IGNORE_CASE)
            .find(text)
        if (rememberMatch != null) {
            val body = rememberMatch.groupValues[1].trim()
            if (body.isNotBlank()) {
                memoryDao.insert(
                    MemoryNoteEntity(
                        title = body.take(36),
                        content = body,
                        category = "MEMORY"
                    )
                )
                return CommandExecutionResult(
                    handledLocally = true,
                    replyText = "Stored in neural memory vault: $body",
                    actionBadge = "MEMORY_SAVED"
                )
            }
        }

        // 7. Volume controls
        if (lower.contains("volume up") || lower.contains("awaz badhao") || lower.contains("awaz tez")) {
            adjustVolume(AudioManager.ADJUST_RAISE)
            return CommandExecutionResult(true, "Media volume increased.", "VOLUME_UP")
        }
        if (lower.contains("volume down") || lower.contains("awaz kam")) {
            adjustVolume(AudioManager.ADJUST_LOWER)
            return CommandExecutionResult(true, "Media volume decreased.", "VOLUME_DOWN")
        }

        // 8. Alarm & Timer
        val timerMatch = Regex("(?:timer|set timer).*?(\\d+)\\s*(?:min|minute|minutes|sec|second|seconds)", RegexOption.IGNORE_CASE)
            .find(lower)
        if (timerMatch != null) {
            val amount = timerMatch.groupValues[1].toIntOrNull() ?: 1
            val isSeconds = lower.contains("sec")
            val seconds = if (isSeconds) amount else amount * 60
            launchTimer(seconds, "$aiName Timer")
            return CommandExecutionResult(
                handledLocally = true,
                replyText = "Setting a timer for $amount ${if (isSeconds) "seconds" else "minutes"}.",
                actionBadge = "TIMER_SET"
            )
        }

        val alarmMatch = Regex("(?:alarm|set alarm).*?(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)?", RegexOption.IGNORE_CASE)
            .find(lower)
        if (alarmMatch != null) {
            var hour = alarmMatch.groupValues[1].toIntOrNull() ?: 7
            val minute = alarmMatch.groupValues[2].toIntOrNull() ?: 0
            val amPm = alarmMatch.groupValues[3].lowercase()
            if (amPm == "pm" && hour < 12) hour += 12
            if (amPm == "am" && hour == 12) hour = 0
            launchAlarm(hour.coerceIn(0, 23), minute.coerceIn(0, 59), "$aiName Alarm")
            return CommandExecutionResult(
                handledLocally = true,
                replyText = "Setting an alarm for ${String.format(Locale.getDefault(), "%02d:%02d", hour, minute)}.",
                actionBadge = "ALARM_SET"
            )
        }

        // 9. Quick Calculator
        val calcMatch = Regex("^(?:calculate|compute|calc|hisab)\\s+([0-9+\\-*/().\\s]+)$", RegexOption.IGNORE_CASE)
            .find(text)
        if (calcMatch != null) {
            val expr = calcMatch.groupValues[1].trim()
            val result = evaluateSimpleMath(expr)
            if (result != null) {
                return CommandExecutionResult(
                    handledLocally = true,
                    replyText = "The result of $expr is $result.",
                    actionBadge = "MATH_SOLVED"
                )
            }
        }

        // 10. Open Settings shortcuts
        if (lower.contains("wifi settings") || lower.contains("open wifi")) {
            launchSettings(Settings.ACTION_WIFI_SETTINGS)
            return CommandExecutionResult(true, "Opening Wi-Fi settings.", "OPEN_WIFI_SETTINGS")
        }
        if (lower.contains("bluetooth settings") || lower.contains("open bluetooth")) {
            launchSettings(Settings.ACTION_BLUETOOTH_SETTINGS)
            return CommandExecutionResult(true, "Opening Bluetooth settings.", "OPEN_BT_SETTINGS")
        }

        // 11. YouTube / Google Search
        val ytSearch = Regex("^(?:search youtube for|youtube search|youtube par|play on youtube)\\s+(.+?)(?:\\s+chalao|\\s+play)?$", RegexOption.IGNORE_CASE)
            .find(text)
        if (ytSearch != null && ytSearch.groupValues[1].isNotBlank()) {
            val query = ytSearch.groupValues[1].trim()
            openWebSearch("https://www.youtube.com/results?search_query=${Uri.encode(query)}")
            return CommandExecutionResult(true, "Searching YouTube for $query.", "YOUTUBE_SEARCH")
        }

        val webSearch = Regex("^(?:google search|search google for|search for|google karo)\\s+(.+)$", RegexOption.IGNORE_CASE)
            .find(text)
        if (webSearch != null && webSearch.groupValues[1].isNotBlank()) {
            val query = webSearch.groupValues[1].trim()
            openWebSearch("https://www.google.com/search?q=${Uri.encode(query)}")
            return CommandExecutionResult(true, "Searching the web for $query.", "WEB_SEARCH")
        }

        // 12. Dial phone number
        val dialMatch = Regex("^(?:call|dial|phone lagao)\\s+([+0-9\\s-]{4,})$", RegexOption.IGNORE_CASE)
            .find(text)
        if (dialMatch != null) {
            val num = dialMatch.groupValues[1].trim()
            dialPhone(num)
            return CommandExecutionResult(true, "Opening dialer for $num.", "DIAL_INTENT")
        }

        // 13. Open installed app (supports English + Roman Urdu "YouTube kholo" / "open YouTube")
        val openPrefix = Regex("^(?:open|launch|start|kholo|chalao)\\s+(.+)$", RegexOption.IGNORE_CASE).find(text)
        val openSuffix = Regex("^(.+?)\\s+(?:kholo|open karo|chala do|chalao)$", RegexOption.IGNORE_CASE).find(text)
        val appCandidate = (openPrefix?.groupValues?.get(1) ?: openSuffix?.groupValues?.get(1))?.trim()
        if (!appCandidate.isNullOrBlank()) {
            val launched = launchAppByName(appCandidate)
            if (launched != null) {
                return CommandExecutionResult(
                    handledLocally = true,
                    replyText = "Opening ${launched.label}.",
                    actionBadge = "LAUNCHED_${launched.label.uppercase(Locale.ROOT)}"
                )
            }
        }

        return CommandExecutionResult(handledLocally = false)
    }

    suspend fun executeAiDirectives(aiResponse: String): Pair<String, String?> {
        val actionRegex = Regex("\\[ACTION:([A-Z_]+)\\|([^\\]]*)\\]")
        val match = actionRegex.find(aiResponse) ?: return aiResponse.trim() to null
        val type = match.groupValues[1].trim()
        val payload = match.groupValues[2].trim()
        val cleanedText = aiResponse.replace(actionRegex, "").trim()

        val executedBadge = when (type) {
            "OPEN_APP" -> {
                val app = launchAppByName(payload)
                if (app != null) "OPEN_${app.label.uppercase(Locale.ROOT)}" else null
            }
            "TORCH_ON" -> if (setTorch(true)) "TORCH_ON" else null
            "TORCH_OFF" -> if (setTorch(false)) "TORCH_OFF" else null
            "WEB_SEARCH" -> {
                openWebSearch("https://www.google.com/search?q=${Uri.encode(payload)}")
                "WEB_SEARCH"
            }
            "YOUTUBE_SEARCH" -> {
                openWebSearch("https://www.youtube.com/results?search_query=${Uri.encode(payload)}")
                "YOUTUBE_SEARCH"
            }
            "MAPS_SEARCH" -> {
                openWebSearch("https://maps.google.com/?q=${Uri.encode(payload)}")
                "MAPS_SEARCH"
            }
            "DIAL" -> {
                dialPhone(payload)
                "DIAL_INTENT"
            }
            "SAVE_MEMORY" -> {
                if (payload.isNotBlank()) {
                    memoryDao.insert(MemoryNoteEntity(title = payload.take(36), content = payload, category = "MEMORY"))
                    "MEMORY_SAVED"
                } else null
            }
            "SET_TIMER" -> {
                val secs = payload.toIntOrNull()?.coerceAtLeast(1) ?: 60
                launchTimer(secs, "Ultron Timer")
                "TIMER_SET"
            }
            else -> null
        }

        return cleanedText to executedBadge
    }

    private suspend fun executeMacro(macro: CustomMacroEntity): CommandExecutionResult {
        val badge = when (macro.actionType) {
            "OPEN_APP" -> {
                val launched = launchAppByName(macro.actionPayload)
                if (launched != null) "MACRO_${launched.label.uppercase(Locale.ROOT)}" else "MACRO_APP_MISSING"
            }
            "TORCH_ON" -> {
                setTorch(true)
                "MACRO_TORCH_ON"
            }
            "TORCH_OFF" -> {
                setTorch(false)
                "MACRO_TORCH_OFF"
            }
            "WEB_SEARCH" -> {
                openWebSearch("https://www.google.com/search?q=${Uri.encode(macro.actionPayload)}")
                "MACRO_WEB_SEARCH"
            }
            else -> "MACRO_TRIGGERED"
        }
        return CommandExecutionResult(
            handledLocally = true,
            replyText = macro.spokenConfirmation.ifBlank { "Macro ${macro.triggerPhrase} executed." },
            actionBadge = badge
        )
    }

    fun launchAppByName(query: String): InstalledAppInfo? {
        val q = query.trim().lowercase(Locale.ROOT)
        val apps = getInstalledApps()
        val exact = apps.firstOrNull { it.label.lowercase(Locale.ROOT) == q }
        val starts = apps.firstOrNull { it.label.lowercase(Locale.ROOT).startsWith(q) }
        val contains = apps.firstOrNull {
            it.label.lowercase(Locale.ROOT).contains(q) || q.contains(it.label.lowercase(Locale.ROOT))
        }
        val target = exact ?: starts ?: contains ?: return null
        val launchIntent = context.packageManager.getLaunchIntentForPackage(target.packageName) ?: return null
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(launchIntent) }
        return target
    }

    fun setTorch(enable: Boolean): Boolean {
        return runCatching {
            val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val cameraId = cm.cameraIdList.firstOrNull { id ->
                cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return false
            cm.setTorchMode(cameraId, enable)
            true
        }.getOrDefault(false)
    }

    private fun adjustVolume(direction: Int) {
        runCatching {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI)
        }
    }

    private fun launchTimer(seconds: Int, label: String) {
        val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_LENGTH, seconds)
            putExtra(AlarmClock.EXTRA_MESSAGE, label)
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    private fun launchAlarm(hour: Int, minute: Int, label: String) {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour)
            putExtra(AlarmClock.EXTRA_MINUTES, minute)
            putExtra(AlarmClock.EXTRA_MESSAGE, label)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    private fun launchSettings(action: String) {
        val intent = Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    private fun openWebSearch(url: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    private fun dialPhone(number: String) {
        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    companion object {
        fun evaluateSimpleMath(expression: String): String? {
            return runCatching {
                val tokens = expression.replace(" ", "")
                val parser = object {
                    var pos = -1
                    var ch = 0
                    fun nextChar() {
                        ch = if (++pos < tokens.length) tokens[pos].code else -1
                    }
                    fun eat(charToEat: Int): Boolean {
                        while (ch == ' '.code) nextChar()
                        if (ch == charToEat) {
                            nextChar()
                            return true
                        }
                        return false
                    }
                    fun parse(): Double {
                        nextChar()
                        val x = parseExpression()
                        if (pos < tokens.length) throw IllegalArgumentException("Unexpected char")
                        return x
                    }
                    fun parseExpression(): Double {
                        var x = parseTerm()
                        while (true) {
                            x = when {
                                eat('+'.code) -> x + parseTerm()
                                eat('-'.code) -> x - parseTerm()
                                else -> return x
                            }
                        }
                    }
                    fun parseTerm(): Double {
                        var x = parseFactor()
                        while (true) {
                            x = when {
                                eat('*'.code) -> x * parseFactor()
                                eat('/'.code) -> x / parseFactor()
                                else -> return x
                            }
                        }
                    }
                    fun parseFactor(): Double {
                        if (eat('+'.code)) return parseFactor()
                        if (eat('-'.code)) return -parseFactor()
                        var x: Double
                        val startPos = pos
                        if (eat('('.code)) {
                            x = parseExpression()
                            eat(')'.code)
                        } else if ((ch in '0'.code..'9'.code) || ch == '.'.code) {
                            while ((ch in '0'.code..'9'.code) || ch == '.'.code) nextChar()
                            x = tokens.substring(startPos, pos).toDouble()
                        } else {
                            throw IllegalArgumentException("Unexpected char")
                        }
                        return x
                    }
                }
                val res = parser.parse()
                if (res % 1.0 == 0.0) res.toLong().toString() else String.format(Locale.US, "%.4f", res).trimEnd('0').trimEnd('.')
            }.getOrNull()
        }
    }
}
