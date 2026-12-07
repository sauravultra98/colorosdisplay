package com.sauravultra.displaytuner

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build

enum class DockGlassStyle(val id: String, val label: String) {
    COLOROS_FOLDER("folder", "ColorOS 17 Glass"),
    LIQUID_GLASS("liquid", "Liquid Glass"),
    FROSTED_DARK("dark", "Frosted Dark"),
    FROSTED_LIGHT("light", "Frosted Light"),
    ACCENT_GLASS("accent", "Accent Glass");

    companion object {
        fun fromId(id: String?): DockGlassStyle =
            entries.firstOrNull { it.id == id } ?: COLOROS_FOLDER
    }
}

enum class DockRenderMode(val id: String, val label: String) {
    WALLPAPER("wallpaper", "Live Wallpaper (May Show Behind Apps)"),
    OVERLAY("overlay", "Accessibility Overlay");

    companion object {
        fun fromId(id: String?): DockRenderMode =
            entries.firstOrNull { it.id == id } ?: WALLPAPER
    }
}

data class LauncherDockConfig(
    val enabled: Boolean = false,
    val renderMode: DockRenderMode = DockRenderMode.OVERLAY,
    val style: DockGlassStyle = DockGlassStyle.COLOROS_FOLDER,
    val opacityPercent: Int = 26,
    val blurRadius: Int = 72,
    val heightDp: Int = 84,
    val bottomOffsetDp: Int = 18,
    val horizontalMarginDp: Int = 14,
    val cornerRadiusDp: Int = 28,
    val glassBorder: Boolean = true,
    val homeScreenOnly: Boolean = true,
    val iconsForeground: Boolean = false,
    val hideInAppDrawer: Boolean = true,
    val autoHideLandscape: Boolean = true
)

object LauncherDockPrefs {
    private const val PREFS_NAME = "launcher_dock_prefs"
    private const val KEY_ENABLED = "dock_enabled"
    private const val KEY_RENDER_MODE = "dock_render_mode"
    private const val KEY_STYLE = "dock_style"
    private const val KEY_OPACITY = "dock_opacity"
    private const val KEY_BLUR = "dock_blur"
    private const val KEY_HEIGHT = "dock_height_dp"
    private const val KEY_BOTTOM_OFFSET = "dock_bottom_offset_dp"
    private const val KEY_HORIZONTAL_MARGIN = "dock_horizontal_margin_dp"
    private const val KEY_CORNER_RADIUS = "dock_corner_radius_dp"
    private const val KEY_GLASS_BORDER = "dock_glass_border"
    private const val KEY_HOME_ONLY = "dock_home_only"
    private const val KEY_ICONS_FOREGROUND = "dock_icons_foreground"
    private const val KEY_HIDE_APP_DRAWER = "dock_hide_app_drawer"
    private const val KEY_AUTO_HIDE_LANDSCAPE = "dock_auto_hide_landscape"
    private const val KEY_HOME_VISIBLE = "dock_home_visible"

    private val KNOWN_COLOROS_LAUNCHERS = setOf(
        "com.android.launcher",
        "com.oppo.launcher",
        "com.oneplus.launcher",
        "com.realme.launcher"
    )

    fun load(context: Context): LauncherDockConfig {
        val sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val homeScreenOnly = sp.getBoolean(KEY_HOME_ONLY, true)
        val iconsForeground = sp.getBoolean(KEY_ICONS_FOREGROUND, false)
        val storedRenderMode = DockRenderMode.fromId(
            sp.getString(KEY_RENDER_MODE, DockRenderMode.OVERLAY.id)
        )
        // Wallpaper rendering places the glass beneath launcher icons. The wallpaper engine
        // gates drawing on launcher visibility, so home-only mode remains supported.
        val safeRenderMode = when {
            iconsForeground -> DockRenderMode.WALLPAPER
            homeScreenOnly -> DockRenderMode.OVERLAY
            else -> storedRenderMode
        }
        return LauncherDockConfig(
            enabled = sp.getBoolean(KEY_ENABLED, false),
            renderMode = safeRenderMode,
            style = DockGlassStyle.fromId(sp.getString(KEY_STYLE, DockGlassStyle.COLOROS_FOLDER.id)),
            opacityPercent = sp.getInt(KEY_OPACITY, 26).coerceIn(0, 90),
            blurRadius = sp.getInt(KEY_BLUR, 72).coerceIn(0, 150),
            heightDp = sp.getInt(KEY_HEIGHT, 84).coerceIn(20, 250),
            bottomOffsetDp = sp.getInt(KEY_BOTTOM_OFFSET, 18).coerceIn(-250, 250),
            horizontalMarginDp = sp.getInt(KEY_HORIZONTAL_MARGIN, 14).coerceIn(-40, 250),
            cornerRadiusDp = sp.getInt(KEY_CORNER_RADIUS, 28).coerceIn(0, 100),
            glassBorder = sp.getBoolean(KEY_GLASS_BORDER, true),
            homeScreenOnly = homeScreenOnly,
            iconsForeground = iconsForeground,
            hideInAppDrawer = sp.getBoolean(KEY_HIDE_APP_DRAWER, true),
            autoHideLandscape = sp.getBoolean(KEY_AUTO_HIDE_LANDSCAPE, true)
        )
    }

    fun save(context: Context, config: LauncherDockConfig) {
        val safeRenderMode = when {
            config.iconsForeground -> DockRenderMode.WALLPAPER
            config.homeScreenOnly -> DockRenderMode.OVERLAY
            else -> config.renderMode
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ENABLED, config.enabled)
            .putString(KEY_RENDER_MODE, safeRenderMode.id)
            .putString(KEY_STYLE, config.style.id)
            .putInt(KEY_OPACITY, config.opacityPercent.coerceIn(0, 90))
            .putInt(KEY_BLUR, config.blurRadius.coerceIn(0, 150))
            .putInt(KEY_HEIGHT, config.heightDp.coerceIn(20, 250))
            .putInt(KEY_BOTTOM_OFFSET, config.bottomOffsetDp.coerceIn(-250, 250))
            .putInt(KEY_HORIZONTAL_MARGIN, config.horizontalMarginDp.coerceIn(-40, 250))
            .putInt(KEY_CORNER_RADIUS, config.cornerRadiusDp.coerceIn(0, 100))
            .putBoolean(KEY_GLASS_BORDER, config.glassBorder)
            .putBoolean(KEY_HOME_ONLY, config.homeScreenOnly)
            .putBoolean(KEY_ICONS_FOREGROUND, config.iconsForeground)
            .putBoolean(KEY_HIDE_APP_DRAWER, config.hideInAppDrawer)
            .putBoolean(KEY_AUTO_HIDE_LANDSCAPE, config.autoHideLandscape)
            .apply()
        DockWallpaperService.refreshIfRunning()
        StatusBarOverlayService.refreshIfRunning()
    }

    fun isHomeVisible(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_HOME_VISIBLE, true)

    fun setHomeVisible(context: Context, visible: Boolean): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_HOME_VISIBLE, true) == visible) return false
        prefs.edit().putBoolean(KEY_HOME_VISIBLE, visible).apply()
        return true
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
        val baseAlpha = ((opacityPercent / 100f) * 255f).toInt().coerceIn(0, 230)
        val topAlpha = (baseAlpha + 12).coerceIn(0, 235)
        val bottomAlpha = (baseAlpha * 0.82f).toInt().coerceIn(0, 230)

        return when (style) {
            DockGlassStyle.COLOROS_FOLDER -> intArrayOf(
                Color.argb(topAlpha, 96, 102, 114),
                Color.argb(bottomAlpha, 56, 62, 74)
            )
            DockGlassStyle.LIQUID_GLASS -> intArrayOf(
                Color.argb(topAlpha, 255, 255, 255),
                Color.argb(bottomAlpha, 226, 236, 248)
            )
            DockGlassStyle.FROSTED_DARK -> intArrayOf(
                Color.argb(topAlpha, 24, 28, 38),
                Color.argb(bottomAlpha, 12, 16, 24)
            )
            DockGlassStyle.FROSTED_LIGHT -> intArrayOf(
                Color.argb(topAlpha, 248, 251, 255),
                Color.argb(bottomAlpha, 235, 242, 250)
            )
            DockGlassStyle.ACCENT_GLASS -> {
                val base = when (ThemePaletteManager.getSelectedAccent(context)) {
                    AccentColor.RED -> Color.rgb(120, 18, 28)
                    AccentColor.BLUE -> Color.rgb(10, 70, 170)
                    AccentColor.PURPLE -> Color.rgb(109, 40, 217)
                    AccentColor.GREEN -> Color.rgb(13, 148, 100)
                    AccentColor.ORANGE -> Color.rgb(217, 119, 6)
                    AccentColor.PINK -> Color.rgb(194, 24, 91)
                    AccentColor.CYAN -> Color.rgb(0, 124, 145)
                }
                }
                intArrayOf(
                    Color.argb(topAlpha, Color.red(base), Color.green(base), Color.blue(base)),
                    Color.argb(bottomAlpha, Color.red(base), Color.green(base), Color.blue(base))
                )
            }
        }
    }

    fun resolveBlurTintColor(context: Context, style: DockGlassStyle, opacityPercent: Int): Int {
        val alpha = ((opacityPercent / 100f) * 140f).toInt().coerceIn(0, 150)
        return when (style) {
            DockGlassStyle.COLOROS_FOLDER -> Color.argb(alpha, 72, 78, 92)
            DockGlassStyle.FROSTED_DARK -> Color.argb(alpha, 16, 20, 28)
            DockGlassStyle.LIQUID_GLASS, DockGlassStyle.FROSTED_LIGHT -> Color.argb(alpha, 242, 246, 252)
            DockGlassStyle.ACCENT_GLASS -> {
                val c = resolveGradientColors(context, style, opacityPercent).first()
                Color.argb(alpha, Color.red(c), Color.green(c), Color.blue(c))
            }
        }
    }

    fun resolveBorderColor(style: DockGlassStyle): Int {
        return when (style) {
            DockGlassStyle.COLOROS_FOLDER -> Color.argb(68, 255, 255, 255)
            DockGlassStyle.FROSTED_DARK -> Color.argb(60, 255, 255, 255)
            DockGlassStyle.LIQUID_GLASS, DockGlassStyle.FROSTED_LIGHT -> Color.argb(95, 255, 255, 255)
            DockGlassStyle.ACCENT_GLASS -> Color.argb(82, 255, 255, 255)
        }
    }
}
