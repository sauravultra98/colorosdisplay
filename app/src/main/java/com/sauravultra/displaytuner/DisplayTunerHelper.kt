package com.sauravultra.displaytuner

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.util.DisplayMetrics
import android.view.WindowManager
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.min
import kotlin.math.roundToInt

data class DisplaySnapshot(
    val widthPx: Int,
    val heightPx: Int,
    val currentDpi: Int,
    val smallestWidthDp: Int,
    val fontScale: Float,
    val fontWeightAdjustment: Int,
    val canWriteSettings: Boolean,
    val hasWriteSecureSettings: Boolean
)

data class TunerProfile(
    val id: String,
    val name: String,
    val dpi: Int?,
    val fontScale: Float,
    val fontWeight: Int
)

object DisplayTunerHelper {
    private const val PREFS_NAME = "tuner_profiles_prefs"
    private const val KEY_PROFILES = "saved_profiles"

    const val KEY_DISPLAY_DENSITY_FORCED = "display_density_forced"
    const val KEY_FONT_WEIGHT_ADJUSTMENT = "font_weight_adjustment"

    fun hasWriteSettings(context: Context): Boolean =
        Settings.System.canWrite(context)

    fun hasWriteSecureSettings(context: Context): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_SECURE_SETTINGS
        ) == PackageManager.PERMISSION_GRANTED

    fun readSnapshot(context: Context): DisplaySnapshot {
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val widthPx: Int
        val heightPx: Int
        val currentDpi: Int

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val metrics = wm.currentWindowMetrics
            val bounds = metrics.bounds
            widthPx = bounds.width()
            heightPx = bounds.height()
            currentDpi = context.resources.configuration.densityDpi
        } else {
            @Suppress("DEPRECATION")
            val dm = DisplayMetrics()
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealMetrics(dm)
            widthPx = dm.widthPixels
            heightPx = dm.heightPixels
            currentDpi = dm.densityDpi
        }

        val smallestPx = min(widthPx, heightPx)
        val smallestWidthDp = ((smallestPx * 160f) / currentDpi).roundToInt()

        val fontScale = try {
            Settings.System.getFloat(context.contentResolver, Settings.System.FONT_SCALE, 1.0f)
        } catch (_: Throwable) {
            context.resources.configuration.fontScale
        }

        val fontWeight = try {
            Settings.Secure.getInt(context.contentResolver, KEY_FONT_WEIGHT_ADJUSTMENT, 0)
        } catch (_: Throwable) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.resources.configuration.fontWeightAdjustment
            } else {
                0
            }
        }

        return DisplaySnapshot(
            widthPx = widthPx,
            heightPx = heightPx,
            currentDpi = currentDpi,
            smallestWidthDp = smallestWidthDp,
            fontScale = fontScale,
            fontWeightAdjustment = fontWeight,
            canWriteSettings = hasWriteSettings(context),
            hasWriteSecureSettings = hasWriteSecureSettings(context)
        )
    }

    fun calculateSmallestWidthDp(widthPx: Int, heightPx: Int, dpi: Int): Int {
        if (dpi <= 0) return 0
        return ((min(widthPx, heightPx) * 160f) / dpi).roundToInt()
    }

    fun applyFontScale(
        context: Context,
        scale: Float,
        shellService: IShellService? = null
    ): Result<Unit> {
        val clamped = ((scale.coerceIn(0.65f, 1.60f)) * 100f).roundToInt() / 100f
        if (hasWriteSettings(context)) {
            return runCatching {
                val ok = Settings.System.putFloat(
                    context.contentResolver,
                    Settings.System.FONT_SCALE,
                    clamped
                )
                if (!ok) error("System rejected font_scale update.")
            }
        }
        if (shellService != null) {
            return runCatching {
                val res = shellService.runCommand(
                    arrayOf("settings", "put", "system", Settings.System.FONT_SCALE, clamped.toString())
                )
                if (res.startsWith("ERROR:") || res.startsWith("EXIT:")) {
                    error(res)
                }
            }
        }
        return Result.failure(SecurityException("Grant 'Modify system settings' permission first."))
    }

    fun resetFontScale(
        context: Context,
        shellService: IShellService? = null
    ): Result<Unit> = applyFontScale(context, 1.0f, shellService)

    fun applyFontWeight(
        context: Context,
        weight: Int,
        shellService: IShellService?
    ): Result<Unit> {
        val clamped = weight.coerceIn(-300, 500)
        if (hasWriteSecureSettings(context)) {
            val ok = runCatching {
                Settings.Secure.putInt(
                    context.contentResolver,
                    KEY_FONT_WEIGHT_ADJUSTMENT,
                    clamped
                )
            }.getOrDefault(false)
            if (ok) return Result.success(Unit)
        }

        if (shellService != null) {
            return runCatching {
                val res = shellService.runCommand(
                    arrayOf("settings", "put", "secure", KEY_FONT_WEIGHT_ADJUSTMENT, clamped.toString())
                )
                if (res.startsWith("ERROR:") || res.startsWith("EXIT:")) {
                    error(res)
                }
            }
        }

        return Result.failure(
            SecurityException("Needs Shizuku or ADB WRITE_SECURE_SETTINGS permission.")
        )
    }

    fun applyDpi(
        context: Context,
        dpi: Int,
        shellService: IShellService?
    ): Result<Unit> {
        if (dpi !in 200..800) {
            return Result.failure(IllegalArgumentException("DPI must be between 200 and 800."))
        }

        if (shellService != null) {
            return runCatching {
                val res = shellService.runCommand(arrayOf("wm", "density", dpi.toString()))
                if (res.startsWith("ERROR:") || res.startsWith("EXIT:")) {
                    error(res)
                }
            }
        }

        if (hasWriteSecureSettings(context)) {
            return runCatching {
                val ok = Settings.Secure.putString(
                    context.contentResolver,
                    KEY_DISPLAY_DENSITY_FORCED,
                    dpi.toString()
                )
                if (!ok) error("Failed to write display_density_forced.")
            }
        }

        return Result.failure(
            SecurityException("Needs Shizuku (recommended for live wm density) or ADB WRITE_SECURE_SETTINGS.")
        )
    }

    fun resetDpi(
        context: Context,
        shellService: IShellService?
    ): Result<Unit> {
        if (shellService != null) {
            return runCatching {
                val res = shellService.runCommand(arrayOf("wm", "density", "reset"))
                if (res.startsWith("ERROR:") || res.startsWith("EXIT:")) {
                    error(res)
                }
            }
        }

        if (hasWriteSecureSettings(context)) {
            return runCatching {
                Settings.Secure.putString(context.contentResolver, KEY_DISPLAY_DENSITY_FORCED, null)
                Unit
            }
        }

        return Result.failure(
            SecurityException("Needs Shizuku or ADB WRITE_SECURE_SETTINGS to reset DPI.")
        )
    }

    fun resetAll(
        context: Context,
        shellService: IShellService?
    ): List<String> {
        val snap = readSnapshot(context)
        val notes = mutableListOf<String>()

        val scaleResult = if (snap.fontScale == 1.0f && !snap.canWriteSettings && shellService == null) {
            Result.success(Unit)
        } else {
            resetFontScale(context, shellService)
        }
        notes += if (scaleResult.isSuccess) {
            "Font Size: Reset to 1.00x"
        } else {
            "Font Size: Skipped (${scaleResult.exceptionOrNull()?.message})"
        }

        val weightResult = if (snap.fontWeightAdjustment == 0 && !snap.hasWriteSecureSettings && shellService == null) {
            Result.success(Unit)
        } else {
            applyFontWeight(context, 0, shellService)
        }
        notes += if (weightResult.isSuccess) {
            "Font Weight: Reset to 0"
        } else {
            "Font Weight: Skipped (${weightResult.exceptionOrNull()?.message})"
        }

        val forcedDpi = runCatching {
            Settings.Secure.getString(context.contentResolver, KEY_DISPLAY_DENSITY_FORCED)
        }.getOrNull()
        val dpiResult = if (forcedDpi.isNullOrBlank() && !snap.hasWriteSecureSettings && shellService == null) {
            Result.success(Unit)
        } else {
            resetDpi(context, shellService)
        }
        notes += if (dpiResult.isSuccess) {
            "DPI: Reset to stock"
        } else {
            "DPI: Skipped (${dpiResult.exceptionOrNull()?.message})"
        }

        return notes
    }

    fun loadProfiles(context: Context): List<TunerProfile> {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_PROFILES, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        TunerProfile(
                            id = obj.getString("id"),
                            name = obj.getString("name"),
                            dpi = if (obj.isNull("dpi")) null else obj.getInt("dpi"),
                            fontScale = obj.getDouble("fontScale").toFloat(),
                            fontWeight = obj.getInt("fontWeight")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveProfile(context: Context, profile: TunerProfile): List<TunerProfile> {
        val updated = loadProfiles(context).toMutableList().apply {
            removeAll { it.id == profile.id }
            add(0, profile)
        }
        persistProfiles(context, updated)
        return updated
    }

    fun deleteProfile(context: Context, id: String): List<TunerProfile> {
        val updated = loadProfiles(context).filterNot { it.id == id }
        persistProfiles(context, updated)
        return updated
    }

    private fun persistProfiles(context: Context, profiles: List<TunerProfile>) {
        val arr = JSONArray()
        profiles.forEach { p ->
            arr.put(JSONObject().apply {
                put("id", p.id)
                put("name", p.name)
                if (p.dpi == null) put("dpi", JSONObject.NULL) else put("dpi", p.dpi)
                put("fontScale", p.fontScale.toDouble())
                put("fontWeight", p.fontWeight)
            })
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PROFILES, arr.toString())
            .apply()
    }
}
