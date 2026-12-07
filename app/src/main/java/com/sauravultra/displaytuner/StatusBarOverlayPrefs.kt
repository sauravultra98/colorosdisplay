package com.sauravultra.displaytuner

import android.content.Context
import android.graphics.Color
import android.provider.Settings
import android.text.TextUtils

enum class StatusBarStyle(val id: String, val label: String) {
    COLOROS_GLASS("glass", "ColorOS 17 Glass"),
    DARK_SCRIM("dark", "Dark Scrim"),
    GRADIENT_FADE("gradient", "Gradient Fade"),
    ACCENT_TINT("accent", "Accent Tint"),
    FROSTED_LIGHT("light", "Frosted Light");

    companion object {
        fun fromId(id: String?): StatusBarStyle =
            entries.firstOrNull { it.id == id } ?: COLOROS_GLASS
    }
}

data class StatusBarOverlayConfig(
    val enabled: Boolean = false,
    val style: StatusBarStyle = StatusBarStyle.COLOROS_GLASS,
    val opacityPercent: Int = 32,
    val blurRadius: Int = 48,
    val heightOffsetDp: Int = 0,
    val bottomCornerRadiusDp: Int = 0,
    val bottomDivider: Boolean = true,
    val autoHideFullscreen: Boolean = true,
    val autoHideLandscape: Boolean = true
)

object StatusBarOverlayPrefs {
    private const val PREFS_NAME = "status_bar_overlay_prefs"
    private const val KEY_ENABLED = "sb_enabled"
    private const val KEY_STYLE = "sb_style"
    private const val KEY_OPACITY = "sb_opacity"
    private const val KEY_BLUR = "sb_blur"
    private const val KEY_HEIGHT_OFFSET = "sb_height_offset_dp"
    private const val KEY_BOTTOM_CORNER_RADIUS = "sb_bottom_corner_radius_dp"
    private const val KEY_BOTTOM_DIVIDER = "sb_bottom_divider"
    private const val KEY_AUTO_HIDE_FULLSCREEN = "sb_auto_hide_fullscreen"
    private const val KEY_AUTO_HIDE_LANDSCAPE = "sb_auto_hide_landscape"

    fun load(context: Context): StatusBarOverlayConfig {
        val sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return StatusBarOverlayConfig(
            enabled = sp.getBoolean(KEY_ENABLED, false),
            style = StatusBarStyle.fromId(sp.getString(KEY_STYLE, StatusBarStyle.COLOROS_GLASS.id)),
            opacityPercent = sp.getInt(KEY_OPACITY, 32).coerceIn(0, 90),
            blurRadius = sp.getInt(KEY_BLUR, 48).coerceIn(0, 150),
            heightOffsetDp = sp.getInt(KEY_HEIGHT_OFFSET, 0).coerceIn(-24, 250),
            bottomCornerRadiusDp = sp.getInt(KEY_BOTTOM_CORNER_RADIUS, 0).coerceIn(0, 48),
            bottomDivider = sp.getBoolean(KEY_BOTTOM_DIVIDER, true),
            autoHideFullscreen = sp.getBoolean(KEY_AUTO_HIDE_FULLSCREEN, true),
            autoHideLandscape = sp.getBoolean(KEY_AUTO_HIDE_LANDSCAPE, true)
        )
    }

    fun save(context: Context, config: StatusBarOverlayConfig) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ENABLED, config.enabled)
            .putString(KEY_STYLE, config.style.id)
            .putInt(KEY_OPACITY, config.opacityPercent.coerceIn(0, 90))
            .putInt(KEY_BLUR, config.blurRadius.coerceIn(0, 150))
            .putInt(KEY_HEIGHT_OFFSET, config.heightOffsetDp.coerceIn(-24, 250))
            .putInt(KEY_BOTTOM_CORNER_RADIUS, config.bottomCornerRadiusDp.coerceIn(0, 48))
            .putBoolean(KEY_BOTTOM_DIVIDER, config.bottomDivider)
            .putBoolean(KEY_AUTO_HIDE_FULLSCREEN, config.autoHideFullscreen)
            .putBoolean(KEY_AUTO_HIDE_LANDSCAPE, config.autoHideLandscape)
            .apply()
        StatusBarOverlayService.refreshIfRunning()
    }

    fun reset(context: Context) {
        save(context, StatusBarOverlayConfig())
    }

    fun isAccessibilityEnabled(context: Context): Boolean {
        val enabledServices = runCatching {
            Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            )
        }.getOrNull() ?: return false
        val target = "${context.packageName}/${StatusBarOverlayService::class.java.name}"
        val shortTarget = "${context.packageName}/.${StatusBarOverlayService::class.java.simpleName}"
        val splitter = TextUtils.SimpleStringSplitter(':')
        splitter.setString(enabledServices)
        while (splitter.hasNext()) {
            val s = splitter.next()
            if (s.equals(target, ignoreCase = true) || s.equals(shortTarget, ignoreCase = true)) {
                return true
            }
        }
        return false
    }

    fun resolveBaseColor(context: Context, style: StatusBarStyle): Int {
        return when (style) {
            StatusBarStyle.COLOROS_GLASS -> Color.rgb(68, 74, 88)
            StatusBarStyle.DARK_SCRIM, StatusBarStyle.GRADIENT_FADE -> Color.BLACK
            StatusBarStyle.FROSTED_LIGHT -> Color.WHITE
            StatusBarStyle.ACCENT_TINT -> when (ThemePaletteManager.getSelectedAccent(context)) {
                AccentColor.RED -> Color.rgb(120, 18, 28)
                AccentColor.BLUE -> Color.rgb(7, 45, 110)
                AccentColor.PURPLE -> Color.rgb(59, 7, 100)
                AccentColor.GREEN -> Color.rgb(6, 78, 59)
                AccentColor.ORANGE -> Color.rgb(120, 53, 15)
                AccentColor.PINK -> Color.rgb(120, 15, 65)
                AccentColor.CYAN -> Color.rgb(0, 75, 88)
            }
        }
    }
}
