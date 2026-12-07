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

data class LauncherDockConfig(
    val enabled: Boolean = false,
    val style: DockGlassStyle = DockGlassStyle.COLOROS_FOLDER,
    val opacityPercent: Int = 26,
    val blurRadius: Int = 72,
    val heightDp: Int = 84,
    val bottomOffsetDp: Int = 18,
    val horizontalMarginDp: Int = 14,
    val cornerRadiusDp: Int = 28,
    val glassBorder: Boolean = true,
    val homeScreenOnly: Boolean = true,
    val hideInAppDrawer: Boolean = true,
    val autoHideLandscape: Boolean = true,
    val showTopApps: Boolean = false,
    val showMiniWidget: Boolean = false,
    val topIconSizeDp: Int = 46,
    val topAppPackages: List<String> = emptyList()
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
    private const val KEY_HIDE_APP_DRAWER = "dock_hide_app_drawer"
    private const val KEY_AUTO_HIDE_LANDSCAPE = "dock_auto_hide_landscape"
    private const val KEY_SHOW_TOP_APPS = "dock_show_top_apps"
    private const val KEY_SHOW_MINI_WIDGET = "dock_show_mini_widget"
    private const val KEY_TOP_ICON_SIZE = "dock_top_icon_size_dp"
    private const val KEY_TOP_APP_PACKAGES = "dock_top_app_packages"

    private val KNOWN_COLOROS_LAUNCHERS = setOf(
        "com.android.launcher",
        "com.oppo.launcher",
        "com.oneplus.launcher",
        "com.realme.launcher"
    )

    fun load(context: Context): LauncherDockConfig {
        val sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val rawPkgs = sp.getString(KEY_TOP_APP_PACKAGES, "").orEmpty()
        val parsedPkgs = if (rawPkgs.isBlank()) {
            emptyList()
        } else {
            rawPkgs.split(",").map { it.trim() }.filter { it.isNotEmpty() }.take(6)
        }
        return LauncherDockConfig(
            enabled = sp.getBoolean(KEY_ENABLED, false),
            style = DockGlassStyle.fromId(sp.getString(KEY_STYLE, DockGlassStyle.COLOROS_FOLDER.id)),
            opacityPercent = sp.getInt(KEY_OPACITY, 26).coerceIn(0, 90),
            blurRadius = sp.getInt(KEY_BLUR, 72).coerceIn(0, 150),
            heightDp = sp.getInt(KEY_HEIGHT, 84).coerceIn(20, 250),
            bottomOffsetDp = sp.getInt(KEY_BOTTOM_OFFSET, 18).coerceIn(-250, 250),
            horizontalMarginDp = sp.getInt(KEY_HORIZONTAL_MARGIN, 14).coerceIn(-40, 250),
            cornerRadiusDp = sp.getInt(KEY_CORNER_RADIUS, 28).coerceIn(0, 100),
            glassBorder = sp.getBoolean(KEY_GLASS_BORDER, true),
            homeScreenOnly = sp.getBoolean(KEY_HOME_ONLY, true),
            hideInAppDrawer = sp.getBoolean(KEY_HIDE_APP_DRAWER, true),
            autoHideLandscape = sp.getBoolean(KEY_AUTO_HIDE_LANDSCAPE, true),
            showTopApps = sp.getBoolean(KEY_SHOW_TOP_APPS, false),
            showMiniWidget = sp.getBoolean(KEY_SHOW_MINI_WIDGET, false),
            topIconSizeDp = sp.getInt(KEY_TOP_ICON_SIZE, 46).coerceIn(30, 64),
            topAppPackages = parsedPkgs
        )
    }

    fun save(context: Context, config: LauncherDockConfig) {
        val joinedPkgs = config.topAppPackages.distinct().take(6).joinToString(",")
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ENABLED, config.enabled)
            .putString(KEY_STYLE, config.style.id)
            .putInt(KEY_OPACITY, config.opacityPercent.coerceIn(0, 90))
            .putInt(KEY_BLUR, config.blurRadius.coerceIn(0, 150))
            .putInt(KEY_HEIGHT, config.heightDp.coerceIn(20, 250))
            .putInt(KEY_BOTTOM_OFFSET, config.bottomOffsetDp.coerceIn(-250, 250))
            .putInt(KEY_HORIZONTAL_MARGIN, config.horizontalMarginDp.coerceIn(-40, 250))
            .putInt(KEY_CORNER_RADIUS, config.cornerRadiusDp.coerceIn(0, 100))
            .putBoolean(KEY_GLASS_BORDER, config.glassBorder)
            .putBoolean(KEY_HOME_ONLY, config.homeScreenOnly)
            .putBoolean(KEY_HIDE_APP_DRAWER, config.hideInAppDrawer)
            .putBoolean(KEY_AUTO_HIDE_LANDSCAPE, config.autoHideLandscape)
            .putBoolean(KEY_SHOW_TOP_APPS, config.showTopApps)
            .putBoolean(KEY_SHOW_MINI_WIDGET, config.showMiniWidget)
            .putInt(KEY_TOP_ICON_SIZE, config.topIconSizeDp.coerceIn(30, 64))
            .putString(KEY_TOP_APP_PACKAGES, joinedPkgs)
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
