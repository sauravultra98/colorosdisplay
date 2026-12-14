package com.sauravultra.displaytuner

import android.content.Context
import java.io.File

data class SpatialDepthConfig(
    val enabled: Boolean = true,
    val parallaxIntensity: Float = 1.0f,
    val depthSeparation: Float = 1.4f,
    val clockEnabled: Boolean = true,
    val clockVerticalOffsetPct: Int = 22,
    val backgroundBlurRadius: Int = 0,
    val wallpaperScrollingEnabled: Boolean = true
)

object SpatialDepthPrefs {
    private const val PREFS_NAME = "spatial_depth_prefs"
    private const val KEY_ENABLED = "sd_enabled"
    private const val KEY_PARALLAX = "sd_parallax"
    private const val KEY_SEPARATION = "sd_separation"
    private const val KEY_CLOCK_ENABLED = "sd_clock_enabled"
    private const val KEY_CLOCK_OFFSET = "sd_clock_offset"
    private const val KEY_BG_BLUR = "sd_bg_blur"
    private const val KEY_SCROLLING = "sd_scrolling"

    fun load(context: Context): SpatialDepthConfig {
        val sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return SpatialDepthConfig(
            enabled = sp.getBoolean(KEY_ENABLED, true),
            parallaxIntensity = sp.getFloat(KEY_PARALLAX, 1.0f).coerceIn(0.2f, 2.5f),
            depthSeparation = sp.getFloat(KEY_SEPARATION, 1.4f).coerceIn(0.5f, 2.5f),
            clockEnabled = sp.getBoolean(KEY_CLOCK_ENABLED, true),
            clockVerticalOffsetPct = sp.getInt(KEY_CLOCK_OFFSET, 22).coerceIn(5, 65),
            backgroundBlurRadius = sp.getInt(KEY_BG_BLUR, 0).coerceIn(0, 40),
            wallpaperScrollingEnabled = sp.getBoolean(KEY_SCROLLING, true)
        )
    }

    fun save(context: Context, config: SpatialDepthConfig) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_ENABLED, config.enabled)
            .putFloat(KEY_PARALLAX, config.parallaxIntensity.coerceIn(0.2f, 2.5f))
            .putFloat(KEY_SEPARATION, config.depthSeparation.coerceIn(0.5f, 2.5f))
            .putBoolean(KEY_CLOCK_ENABLED, config.clockEnabled)
            .putInt(KEY_CLOCK_OFFSET, config.clockVerticalOffsetPct.coerceIn(5, 65))
            .putInt(KEY_BG_BLUR, config.backgroundBlurRadius.coerceIn(0, 40))
            .putBoolean(KEY_SCROLLING, config.wallpaperScrollingEnabled)
            .apply()
    }

    fun layerDir(context: Context): File =
        File(context.filesDir, "spatial_wallpaper").apply { if (!exists()) mkdirs() }

    fun foregroundFile(context: Context): File = File(layerDir(context), "foreground_cutout.png")

    fun backgroundFile(context: Context): File = File(layerDir(context), "background_clean.png")

    fun hasCachedLayers(context: Context): Boolean =
        foregroundFile(context).exists() && backgroundFile(context).exists()
}
