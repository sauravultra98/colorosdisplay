package com.sauravultra.displaytuner

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import java.util.Locale
import kotlin.math.roundToInt

data class AnimationScaleSnapshot(
    val windowScale: Float,
    val transitionScale: Float,
    val animatorScale: Float
)

object LauncherExtrasHelper {

    fun getLauncherDisplaySummary(context: Context): String {
        val pkg = LauncherDockPrefs.resolveDefaultLauncherPackage(context) ?: "System Default"
        val label = runCatching {
            val ai = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getApplicationInfo(
                    pkg,
                    PackageManager.ApplicationInfoFlags.of(0L)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getApplicationInfo(pkg, 0)
            }
            context.packageManager.getApplicationLabel(ai).toString()
        }.getOrNull()
        return if (!label.isNullOrBlank()) "$label ($pkg)" else pkg
    }

    fun openDefaultHomeSettings(context: Context): Boolean {
        return runCatching {
            val intent = Intent(Settings.ACTION_HOME_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        }.getOrElse {
            runCatching {
                context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                true
            }.getOrDefault(false)
        }
    }

    fun openLauncherPreferences(context: Context): Boolean {
        val pkg = LauncherDockPrefs.resolveDefaultLauncherPackage(context)
        if (!pkg.isNullOrBlank()) {
            val prefIntent = Intent(Intent.ACTION_APPLICATION_PREFERENCES).setPackage(pkg)
            val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.resolveActivity(
                    prefIntent,
                    PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong())
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.resolveActivity(prefIntent, PackageManager.MATCH_DEFAULT_ONLY)
            }
            if (resolved != null) {
                val started = runCatching {
                    context.startActivity(prefIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    true
                }.getOrDefault(false)
                if (started) return true
            }
        }
        return openDefaultHomeSettings(context)
    }

    fun readAnimationScales(context: Context): AnimationScaleSnapshot {
        val cr = context.contentResolver
        val win = runCatching {
            Settings.Global.getFloat(cr, Settings.Global.WINDOW_ANIMATION_SCALE, 1.0f)
        }.getOrDefault(1.0f)
        val trans = runCatching {
            Settings.Global.getFloat(cr, Settings.Global.TRANSITION_ANIMATION_SCALE, 1.0f)
        }.getOrDefault(1.0f)
        val anim = runCatching {
            Settings.Global.getFloat(cr, Settings.Global.ANIMATOR_DURATION_SCALE, 1.0f)
        }.getOrDefault(1.0f)
        return AnimationScaleSnapshot(win, trans, anim)
    }

    fun applyAnimationScale(
        context: Context,
        scale: Float,
        shellService: IShellService?
    ): Result<Unit> {
        val clamped = ((scale.coerceIn(0f, 1.5f)) * 100f).roundToInt() / 100f
        val formatted = String.format(Locale.US, "%.2f", clamped)

        if (shellService != null) {
            return runCatching {
                val keys = listOf(
                    Settings.Global.WINDOW_ANIMATION_SCALE,
                    Settings.Global.TRANSITION_ANIMATION_SCALE,
                    Settings.Global.ANIMATOR_DURATION_SCALE
                )
                for (key in keys) {
                    val res = shellService.runCommand(
                        arrayOf("settings", "put", "global", key, formatted)
                    )
                    if (res.startsWith("ERROR:") || res.startsWith("EXIT:")) {
                        error(res)
                    }
                }
            }
        }

        if (DisplayTunerHelper.hasWriteSecureSettings(context)) {
            return runCatching {
                val cr = context.contentResolver
                val ok1 = Settings.Global.putFloat(cr, Settings.Global.WINDOW_ANIMATION_SCALE, clamped)
                val ok2 = Settings.Global.putFloat(cr, Settings.Global.TRANSITION_ANIMATION_SCALE, clamped)
                val ok3 = Settings.Global.putFloat(cr, Settings.Global.ANIMATOR_DURATION_SCALE, clamped)
                if (!ok1 || !ok2 || !ok3) {
                    error("System rejected global animation scale update.")
                }
            }
        }

        return Result.failure(
            SecurityException("Needs Shizuku or ADB WRITE_SECURE_SETTINGS permission.")
        )
    }

    fun restartLauncher(context: Context, shellService: IShellService?): Result<String> {
        val service = shellService
            ?: return Result.failure(SecurityException("Connect & authorize Shizuku first."))
        val pkg = LauncherDockPrefs.resolveDefaultLauncherPackage(context)
            ?: "com.android.launcher"
        return runCatching {
            val res = service.runCommand(arrayOf("am", "force-stop", pkg))
            if (res.startsWith("ERROR:") || res.startsWith("EXIT:")) {
                error(res)
            }
            pkg
        }
    }

    fun inspectLauncherDiagnostics(context: Context, shellService: IShellService?): Result<String> {
        val service = shellService
            ?: return Result.failure(SecurityException("Connect & authorize Shizuku first."))
        val pkg = LauncherDockPrefs.resolveDefaultLauncherPackage(context) ?: "com.android.launcher"
        return runCatching {
            val dumpVer = service.runCommand(arrayOf("dumpsys", "package", pkg))
                .lineSequence()
                .filter {
                    it.contains("versionName", true) ||
                        it.contains("versionCode", true) ||
                        it.contains("firstInstallTime", true)
                }
                .take(8)
                .joinToString("\n")

            val anim = readAnimationScales(context)
            val pattern = Regex("launcher|dock|blur|desktop|folder|icon|recents", RegexOption.IGNORE_CASE)

            val sysKeys = service.runCommand(arrayOf("settings", "list", "system"))
                .lineSequence()
                .filter { pattern.containsMatchIn(it) }
                .take(40)
                .joinToString("\n")

            val secKeys = service.runCommand(arrayOf("settings", "list", "secure"))
                .lineSequence()
                .filter { pattern.containsMatchIn(it) }
                .take(40)
                .joinToString("\n")

            val globKeys = service.runCommand(arrayOf("settings", "list", "global"))
                .lineSequence()
                .filter { pattern.containsMatchIn(it) }
                .take(40)
                .joinToString("\n")

            buildString {
                appendLine("Active Home Launcher: $pkg")
                appendLine("Animations: win=${anim.windowScale}x, trans=${anim.transitionScale}x, anim=${anim.animatorScale}x")
                if (dumpVer.isNotBlank()) {
                    appendLine("\n--- PACKAGE INFO ---")
                    appendLine(dumpVer.trim())
                }
                appendLine("\n--- SYSTEM ---")
                appendLine(sysKeys.ifBlank { "(no matching keys)" })
                appendLine("\n--- SECURE ---")
                appendLine(secKeys.ifBlank { "(no matching keys)" })
                appendLine("\n--- GLOBAL ---")
                appendLine(globKeys.ifBlank { "(no matching keys)" })
            }
        }
    }
}
