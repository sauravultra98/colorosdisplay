package com.sauravultra.displaytuner

import android.content.Context
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** One full-screen colour setting. All values are slider units (see ranges in [DisplayColorHelper]). */
data class ColorTune(
    val saturation: Int = 100,  // 0..200 %
    val contrast: Int = 100,    // 50..150 %
    val brightness: Int = 0,    // -30..30
    val temperature: Int = 0,   // -100 (cool) .. 100 (warm)
    val tint: Int = 0,          // -50 (green) .. 50 (magenta)
    val hue: Int = 0            // -180..180 degrees
) {
    val isNeutral: Boolean
        get() = saturation == 100 && contrast == 100 && brightness == 0 &&
            temperature == 0 && tint == 0 && hue == 0
}

/** A named colour look, with the colours its round swatch is drawn with. */
data class ColorPreset(val name: String, val tune: ColorTune, val swatch: IntArray)

/**
 * System-wide display colour (saturation, contrast, warmth, tint, hue) through SurfaceFlinger's
 * colour-matrix transaction (1015). Needs the shell user, so it runs through Shizuku.
 * The matrix lasts until reboot; the app re-applies it when it next connects to Shizuku.
 */
object DisplayColorHelper {
    private const val PREFS = "display_color_prefs"

    val PRESETS = listOf(
        ColorPreset("Natural", ColorTune(), intArrayOf(0xFFE0E0E0.toInt(), 0xFF9E9E9E.toInt())),
        ColorPreset("Vivid", ColorTune(saturation = 130, contrast = 106), intArrayOf(0xFFFF1744.toInt(), 0xFF2979FF.toInt(), 0xFF00E676.toInt())),
        ColorPreset("AMOLED Punch", ColorTune(saturation = 145, contrast = 112, brightness = -3), intArrayOf(0xFFD500F9.toInt(), 0xFF000000.toInt())),
        ColorPreset("Cinema", ColorTune(saturation = 92, contrast = 110, temperature = 18), intArrayOf(0xFFFF9100.toInt(), 0xFF00897B.toInt())),
        ColorPreset("Pastel", ColorTune(saturation = 72, contrast = 92, brightness = 4), intArrayOf(0xFFF8BBD0.toInt(), 0xFFB3E5FC.toInt())),
        ColorPreset("Warm", ColorTune(temperature = 45), intArrayOf(0xFFFFCC80.toInt(), 0xFFFF7043.toInt())),
        ColorPreset("Cool", ColorTune(temperature = -40), intArrayOf(0xFFB3E5FC.toInt(), 0xFF5C6BC0.toInt())),
        ColorPreset("Night", ColorTune(saturation = 90, brightness = -10, temperature = 85), intArrayOf(0xFFFFB74D.toInt(), 0xFF3E2723.toInt())),
        ColorPreset("Vintage", ColorTune(saturation = 55, contrast = 95, temperature = 40, tint = 8), intArrayOf(0xFFD7CCC8.toInt(), 0xFF8D6E63.toInt())),
        ColorPreset("Mono", ColorTune(saturation = 0), intArrayOf(0xFFFFFFFF.toInt(), 0xFF212121.toInt()))
    )

    fun load(context: Context): ColorTune {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return ColorTune(
            saturation = p.getInt("saturation", 100),
            contrast = p.getInt("contrast", 100),
            brightness = p.getInt("brightness", 0),
            temperature = p.getInt("temperature", 0),
            tint = p.getInt("tint", 0),
            hue = p.getInt("hue", 0)
        )
    }

    fun save(context: Context, t: ColorTune, presetName: String?) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putInt("saturation", t.saturation)
            .putInt("contrast", t.contrast)
            .putInt("brightness", t.brightness)
            .putInt("temperature", t.temperature)
            .putInt("tint", t.tint)
            .putInt("hue", t.hue)
            .putString("preset", presetName)
            .apply()
    }

    fun savedPresetName(context: Context): String? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("preset", null)

    fun presetMatching(t: ColorTune): ColorPreset? = PRESETS.firstOrNull { it.tune == t }

    // ---- matrix maths (row-major 4x4, out = M * [r, g, b, 1]) ----

    private fun identity() = FloatArray(16).also { m -> for (i in 0..3) m[i * 4 + i] = 1f }

    private fun mul(a: FloatArray, b: FloatArray): FloatArray {
        val r = FloatArray(16)
        for (i in 0..3) for (j in 0..3) {
            var s = 0f
            for (k in 0..3) s += a[i * 4 + k] * b[k * 4 + j]
            r[i * 4 + j] = s
        }
        return r
    }

    private fun rgb3(m3: FloatArray): FloatArray = identity().also { m ->
        for (i in 0..2) for (j in 0..2) m[i * 4 + j] = m3[i * 3 + j]
    }

    private const val LR = 0.2126f
    private const val LG = 0.7152f
    private const val LB = 0.0722f

    private fun saturationMatrix(s: Float): FloatArray {
        val i = 1f - s
        return rgb3(
            floatArrayOf(
                LR * i + s, LG * i, LB * i,
                LR * i, LG * i + s, LB * i,
                LR * i, LG * i, LB * i + s
            )
        )
    }

    /** Luminance-preserving hue rotation. */
    private fun hueMatrix(deg: Float): FloatArray {
        val a = Math.toRadians(deg.toDouble())
        val c = cos(a).toFloat()
        val s = sin(a).toFloat()
        return rgb3(
            floatArrayOf(
                LR + c * (1 - LR) + s * (-LR), LG + c * (-LG) + s * (-LG), LB + c * (-LB) + s * (1 - LB),
                LR + c * (-LR) + s * 0.143f, LG + c * (1 - LG) + s * 0.140f, LB + c * (-LB) + s * (-0.283f),
                LR + c * (-LR) + s * (-(1 - LR)), LG + c * (-LG) + s * LG, LB + c * (1 - LB) + s * LB
            )
        )
    }

    private fun gainMatrix(t: ColorTune): FloatArray {
        val k = abs(t.temperature) / 100f
        var r = 1f
        var g = 1f
        var b = 1f
        if (t.temperature > 0) { g -= 0.10f * k; b -= 0.38f * k } else if (t.temperature < 0) { r -= 0.28f * k; g -= 0.06f * k }
        val tk = abs(t.tint) / 50f
        if (t.tint > 0) g -= 0.14f * tk else if (t.tint < 0) { r -= 0.12f * tk; b -= 0.12f * tk }
        return rgb3(floatArrayOf(r, 0f, 0f, 0f, g, 0f, 0f, 0f, b))
    }

    private fun contrastBrightnessMatrix(c: Float, bright: Float): FloatArray = identity().also { m ->
        val off = 0.5f * (1f - c) + bright
        for (i in 0..2) {
            m[i * 4 + i] = c
            m[i * 4 + 3] = off
        }
    }

    /** Row-major colour matrix for [t]. */
    fun matrix(t: ColorTune): FloatArray {
        var m = saturationMatrix(t.saturation / 100f)
        if (t.hue != 0) m = mul(hueMatrix(t.hue.toFloat()), m)
        m = mul(gainMatrix(t), m)
        m = mul(contrastBrightnessMatrix(t.contrast / 100f, t.brightness / 100f * 0.5f), m)
        return m
    }

    /** SurfaceFlinger reads 4 columns of 4 floats (column-major). */
    private fun surfaceFlingerArgs(t: ColorTune): Array<String> {
        val m = matrix(t)
        val args = arrayListOf("service", "call", "SurfaceFlinger", "1015", "i32", "1")
        for (col in 0..3) for (row in 0..3) {
            args += "f"
            args += "%.5f".format(java.util.Locale.US, m[row * 4 + col])
        }
        return args.toTypedArray()
    }

    fun apply(shell: IShellService?, t: ColorTune): Result<Unit> {
        val service = shell ?: return Result.failure(
            SecurityException("Needs Shizuku: turn on \"Show Shizuku features\" and allow Shizuku.")
        )
        return runCatching {
            val res = if (t.isNeutral) {
                service.runCommand(arrayOf("service", "call", "SurfaceFlinger", "1015", "i32", "0"))
            } else {
                service.runCommand(surfaceFlingerArgs(t))
            }
            if (res.startsWith("ERROR:") || res.startsWith("EXIT:") || res.contains("Exception")) error(res.trim())
        }
    }

    fun reset(shell: IShellService?): Result<Unit> = apply(shell, ColorTune())
}
