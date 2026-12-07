package com.sauravultra.displaytuner

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build

enum class DockGlassStyle(val id: String, val label: String) {
    LIQUID_GLASS("liquid", "Liquid Glass"),
    FROSTED_DARK("dark", "Frosted Dark"),
    FROSTED_LIGHT("light", "Frosted Light"),
    ACCENT_GLASS("accent", "Accent Glass");

    companion object {
        fun fromId(id: String?): DockGlassStyle =
            entries.firstOrNull { it.id == id } ?: LIQUID_GLASS
    }
}

data class LauncherDockConfig(
    val enabled: Boolean = false,
    val style: DockGlassStyle = DockGlassStyle.LIQUID_GLASS,
    val opacityPercent: Int = 28,
    val blurRadius: Int = 12,
    val heightDp: Int = 84,
    val bottomOffsetDp: Int = 18,
    val horizontalMarginDp: Int = 14,
    val cornerRadiusDp: Int = 28,
    val glassBorder: Boolean = true,
    val homeScreenOnly: Boolean = true,
    val autoHideLandscape: Boolean = true
)

object LauncherDockPrefs {
    private const val PREFS_NAME = "launcher_dock_prefs"
    private const val KEY_ENABLED = "dock_enabled"
    private const val KEY_STYLE = "dock_style"
    private const val KEY_OPACITY = "dock_opacity"
    private const val KEY_BLUR = "dock_blur"
    private const val KEY_HEIGHT = "dock_height_dp"
    private const val KEY_BOTTOM_OFFSET = "dock_bottom_offset_dp"
    private const val KEY_HORIZONTAL_MARGIN = "dock_horizontal_margin_dp"
    private const val KEY_CORNER_RADIUS = "dock_corner_radius_dp"
    private const val KEY_GLASS_BORDER = "dock_glass_border"
    private const val KEY_HOME_ONLY = "dock_home_only"
    private const val KEY_AUTO_HIDE_LANDSCAPE = "dock_auto_hide_landscape"

    private val KNOWN_COLOROS_LAUNCHERS = setOf(
        "com.android.launcher",
        "com.oppo.launcher",
        "com.oneplus.launcher",
        "com.realme.launcher"
    )

    fun load(context: Context): LauncherDockConfig {
        val sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return LauncherDockConfig(
            enabled = sp.getBoolean(KEY_ENABLED, false),
            style = DockGlassStyle.fromId(sp.getString(KEY_STYLE, DockGlassStyle.LIQUID_GLASS.id)),
            opacityPercent = sp.getInt(KEY_OPACITY, 28).coerceIn(0, 85),
            blurRadius = sp.getInt(KEY_BLUR, 12).coerceIn(0, 36),
            heightDp = sp.getInt(KEY_HEIGHT, 84).coerceIn(56, 112),
            bottomOffsetDp = sp.getInt(KEY_BOTTOM_OFFSET, 18).coerceIn(0, 160),
            horizontalMarginDp = sp.getInt(KEY_HORIZONTAL_MARGIN, 14).coerceIn(0, 40),
            cornerRadiusDp = sp.getInt(KEY_CORNER_RADIUS, 28).coerceIn(8, 40),
            glassBorder = sp.getBoolean(KEY_GLASS_BORDER, true),
            homeScreenOnly = sp.getBoolean(KEY_HOME_ONLY, true),
            autoHideLandscape = sp.getBoolean(KEY_AUTO_HIDE_LANDSCAPE, true)
        )
    }

    fun save(context: Context, config: LauncherDockConfig) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ENABLED, config.enabled)
            .putString(KEY_STYLE, config.style.id)
            .putInt(KEY_OPACITY, config.opacityPercent.coerceIn(0, 85))
            .putInt(KEY_BLUR, config.blurRadius.coerceIn(0, 36))
            .putInt(KEY_HEIGHT, config.heightDp.coerceIn(56, 112))
            .putInt(KEY_BOTTOM_OFFSET, config.bottomOffsetDp.coerceIn(0, 160))
            .putInt(KEY_HORIZONTAL_MARGIN, config.horizontalMarginDp.coerceIn(0, 40))
            .putInt(KEY_CORNER_RADIUS, config.cornerRadiusDp.coerceIn(8, 40))
            .putBoolean(KEY_GLASS_BORDER, config.glassBorder)
            .putBoolean(KEY_HOME_ONLY, config.homeScreenOnly)
            .putBoolean(KEY_AUTO_HIDE_LANDSCAPE, config.autoHideLandscape)
            .apply()
        StatusBarOverlayService.refreshIfRunning()
    }

    fun reset(context: Context) {
        save(context, LauncherDockConfig())
    }

    fun resolveDefaultLauncherPackage(context: Context): String? {
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.resolveActivity(
                homeIntent,
                PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong())
            )
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.resolveActivity(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
        }
        val pkg = info?.activityInfo?.packageName
        return if (!pkg.isNullOrBlank() && pkg != "android") pkg else null
    }

    fun getCandidateLauncherPackages(context: Context): Set<String> {
        val resolved = resolveDefaultLauncherPackage(context)
        return if (resolved != null) {
            KNOWN_COLOROS_LAUNCHERS + resolved
        } else {
            KNOWN_COLOROS_LAUNCHERS
        }
    }

    fun resolveGradientColors(
        context: Context,
        style: DockGlassStyle,
        opacityPercent: Int
    ): IntArray {
        val baseAlpha = ((opacityPercent / 100f) * 255f).toInt().coerceIn(0, 220)
        val topAlpha = (baseAlpha + 16).coerceIn(0, 230)
        val bottomAlpha = (baseAlpha * 0.78f).toInt().coerceIn(0, 220)

        return when (style) {
            DockGlassStyle.LIQUID_GLASS -> intArrayOf(
                Color.argb(topAlpha, 255, 255, 255),
                Color.argb(bottomAlpha, 226, 236, 248)
            )
            DockGlassStyle.FROSTED_DARK -> intArrayOf(
                Color.argb(topAlpha, 28, 32, 42),
                Color.argb(bottomAlpha, 12, 16, 24)
            )
            DockGlassStyle.FROSTED_LIGHT -> intArrayOf(
                Color.argb(topAlpha, 248, 251, 255),
                Color.argb(bottomAlpha, 235, 242, 250)
            )
            DockGlassStyle.ACCENT_GLASS -> {
                val base = when (ThemePaletteManager.getSelectedPalette(context)) {
                    AppPalette.EMERALD -> Color.rgb(13, 148, 136)
                    AppPalette.AMBER -> Color.rgb(217, 119, 6)
                    AppPalette.VIOLET -> Color.rgb(109, 40, 217)
                    AppPalette.SLATE -> Color.rgb(51, 65, 85)
                    AppPalette.AQUA, AppPalette.MONET -> Color.rgb(10, 132, 255)
                }
                intArrayOf(
                    Color.argb(topAlpha, Color.red(base), Color.green(base), Color.blue(base)),
                    Color.argb(bottomAlpha, Color.red(base), Color.green(base), Color.blue(base))
                )
            }
        }
    }

    fun resolveBorderColor(style: DockGlassStyle): Int {
        return when (style) {
            DockGlassStyle.FROSTED_DARK -> Color.argb(82, 255, 255, 255)
            DockGlassStyle.LIQUID_GLASS, DockGlassStyle.FROSTED_LIGHT -> Color.argb(135, 255, 255, 255)
            DockGlassStyle.ACCENT_GLASS -> Color.argb(115, 255, 255, 255)
        }
    }
}
