package com.sauravultra.displaytuner

import android.content.Context
import android.os.Build
import android.view.WindowManager
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object AppLogger {
    private const val LOG_FILE_NAME = "coloros_tuner_logs.txt"
    private const val MAX_MEM_LINES = 250
    private const val MAX_FILE_BYTES = 160_000L

    private val lock = Any()
    private val memoryLines = ArrayDeque<String>(MAX_MEM_LINES + 10)
    private val timeFormat = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)

    fun log(context: Context?, tag: String, message: String) {
        val ts = synchronized(lock) { timeFormat.format(Date()) }
        val line = "$ts [$tag] $message"
        synchronized(lock) {
            if (memoryLines.size >= MAX_MEM_LINES) {
                memoryLines.removeFirst()
            }
            memoryLines.addLast(line)
            if (context != null) {
                appendToFileLocked(context.applicationContext, line)
            }
        }
    }

    fun readRecentLogs(context: Context): String {
        synchronized(lock) {
            val file = File(context.filesDir, LOG_FILE_NAME)
            val diskText = if (file.exists()) {
                runCatching { file.readLines().takeLast(220).joinToString("\n") }.getOrNull()
            } else {
                null
            }
            val memText = memoryLines.joinToString("\n")
            return when {
                !diskText.isNullOrBlank() -> diskText
                memText.isNotBlank() -> memText
                else -> "(no log entries yet)"
            }
        }
    }

    fun buildFullReport(context: Context): String {
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        val crossWindowBlur = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { wm?.isCrossWindowBlurEnabled }.getOrNull()?.toString() ?: "unknown"
        } else {
            "unsupported (SDK ${Build.VERSION.SDK_INT})"
        }
        val accEnabled = StatusBarOverlayPrefs.isAccessibilityEnabled(context)
        val svcRunning = StatusBarOverlayService.isRunning()
        val dockCfg = LauncherDockPrefs.load(context)
        val sbCfg = StatusBarOverlayPrefs.load(context)
        val launcherPkg = LauncherDockPrefs.resolveDefaultLauncherPackage(context) ?: "null"
        val svcSnapshot = StatusBarOverlayService.debugSnapshot()
        val logs = readRecentLogs(context)

        return buildString {
            appendLine("=== ColorOS Display & Font Tuner Diagnostic Log ===")
            appendLine("App Version     : ${BuildConfig.VERSION_NAME} (code ${BuildConfig.VERSION_CODE})")
            appendLine("Device          : ${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE})")
            appendLine("Android         : ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
            appendLine("CrossWindowBlur : $crossWindowBlur")
            appendLine("Accessibility   : enabled=$accEnabled | serviceRunning=$svcRunning")
            appendLine("DefaultLauncher : $launcherPkg")
            appendLine("Dock Config     : enabled=${dockCfg.enabled}, style=${dockCfg.style.id}, opacity=${dockCfg.opacityPercent}%, blur=${dockCfg.blurRadius}px, h=${dockCfg.heightDp}dp, bottom=${dockCfg.bottomOffsetDp}dp, margin=${dockCfg.horizontalMarginDp}dp, corner=${dockCfg.cornerRadiusDp}dp, homeOnly=${dockCfg.homeScreenOnly}, border=${dockCfg.glassBorder}")
            appendLine("StatusBar Config: enabled=${sbCfg.enabled}, style=${sbCfg.style.id}, opacity=${sbCfg.opacityPercent}%, blur=${sbCfg.blurRadius}px, offset=${sbCfg.heightOffsetDp}dp")
            if (svcSnapshot.isNotBlank()) {
                appendLine()
                appendLine("--- Overlay Service State ---")
                appendLine(svcSnapshot)
            }
            appendLine()
            appendLine("--- Recent Event Logs ---")
            appendLine(logs)
        }
    }

    fun clear(context: Context) {
        synchronized(lock) {
            memoryLines.clear()
            runCatching { File(context.filesDir, LOG_FILE_NAME).delete() }
        }
    }

    private fun appendToFileLocked(appContext: Context, line: String) {
        runCatching {
            val file = File(appContext.filesDir, LOG_FILE_NAME)
            if (file.exists() && file.length() > MAX_FILE_BYTES) {
                val tail = file.readLines().takeLast(160)
                file.writeText(tail.joinToString("\n") + "\n")
            }
            file.appendText(line + "\n")
        }
    }
}
