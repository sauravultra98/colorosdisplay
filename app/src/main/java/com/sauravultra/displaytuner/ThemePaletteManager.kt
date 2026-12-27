package com.sauravultra.displaytuner

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.RenderEffect
import android.graphics.Shader
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.View
import android.view.WindowManager
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.graphics.ColorUtils

enum class AppPalette(
    val id: String,
    val label: String,
    val subtitle: String,
    val styleRes: Int,
    val darkStyleRes: Int
) {
    FLUID_GLASS(
        "fluid_glass",
        "ColorOS 17 Fluid",
        "Luminous glass, floating capsules & spring physics",
        R.style.Theme_ColorOSDisplayTuner_FluidGlass,
        R.style.Theme_ColorOSDisplayTuner_FluidGlass_Dark
    ),
    MATERIAL_BLACK(
        "material_black",
        "Clean",
        "Iconify-style Material You: solid rounded containers, no blur",
        R.style.Theme_ColorOSDisplayTuner_MaterialBlack,
        R.style.Theme_ColorOSDisplayTuner_MaterialBlack_Dark
    ),
    COLORFUL(
        "colorful",
        "Colorful",
        "Vibrant dual-tone capsules, rich headers & accents",
        R.style.Theme_ColorOSDisplayTuner_FluidGlass,
        R.style.Theme_ColorOSDisplayTuner_FluidGlass_Dark
    ),
    MONOCHROME(
        "monochrome",
        "Monochrome",
        "Minimalist neutral grayscale surface & accents",
        R.style.Theme_ColorOSDisplayTuner_Monochrome,
        R.style.Theme_ColorOSDisplayTuner_Monochrome_Dark
    );

    companion object {
        fun fromId(id: String?): AppPalette = entries.firstOrNull { it.id == id } ?: MATERIAL_BLACK
    }
}

enum class AccentColor(
    val id: String,
    val label: String,
    val primaryHex: Int,
    val secondaryHex: Int,
    val containerLightHex: Int,
    val containerDarkHex: Int,
    val styleRes: Int,
    val darkStyleRes: Int
) {
    COBALT_BLUE(
        "blue",
        "Cobalt Blue",
        0xFF2563EB.toInt(),
        0xFF60A5FA.toInt(),
        0xFFDBEAFE.toInt(),
        0xFF1E3A8A.toInt(),
        R.style.AccentColorBlue,
        R.style.AccentColorBlueDark
    ),
    AQUA_SKY(
        "cyan",
        "Aqua Sky",
        0xFF0EA5E9.toInt(),
        0xFF38BDF8.toInt(),
        0xFFE0F2FE.toInt(),
        0xFF0C4A6E.toInt(),
        R.style.AccentColorCyan,
        R.style.AccentColorCyanDark
    ),
    EMERALD_SILK(
        "green",
        "Emerald Silk",
        0xFF10B981.toInt(),
        0xFF34D399.toInt(),
        0xFFD1FAE5.toInt(),
        0xFF064E3B.toInt(),
        R.style.AccentColorGreen,
        R.style.AccentColorGreenDark
    ),
    TEAL_MINT(
        "teal",
        "Teal Mint",
        0xFF14B8A6.toInt(),
        0xFF2DD4BF.toInt(),
        0xFFCCFBF1.toInt(),
        0xFF134E4A.toInt(),
        R.style.AccentColorCyan,
        R.style.AccentColorCyanDark
    ),
    VIOLET_MIST(
        "purple",
        "Violet Mist",
        0xFF8B5CF6.toInt(),
        0xFFA78BFA.toInt(),
        0xFFEDE9FE.toInt(),
        0xFF3B0764.toInt(),
        R.style.AccentColorPurple,
        R.style.AccentColorPurpleDark
    ),
    ORCHID(
        "pink",
        "Orchid",
        0xFFD946EF.toInt(),
        0xFFE879F9.toInt(),
        0xFFFAE8FF.toInt(),
        0xFF701A75.toInt(),
        R.style.AccentColorPink,
        R.style.AccentColorPinkDark
    ),
    CRIMSON_ROSE(
        "red",
        "Crimson Rose",
        0xFFF43F5E.toInt(),
        0xFFFB7185.toInt(),
        0xFFFFE4E6.toInt(),
        0xFF881337.toInt(),
        R.style.AccentColorRed,
        R.style.AccentColorRedDark
    ),
    SUNSET_AMBER(
        "orange",
        "Sunset Amber",
        0xFFF59E0B.toInt(),
        0xFFFBBF24.toInt(),
        0xFFFEF3C7.toInt(),
        0xFF78350F.toInt(),
        R.style.AccentColorOrange,
        R.style.AccentColorOrangeDark
    );

    val color: Int get() = primaryHex

    companion object {
        fun fromId(id: String?): AccentColor = entries.firstOrNull { it.id == id } ?: COBALT_BLUE
    }
}

enum class AppThemeMode(val id: String, val label: String) {
    SYSTEM("system", "Follow System"),
    LIGHT("light", "Light"),
    DARK("dark", "Dark"),
    AMOLED("amoled", "Pitch Black");

    companion object {
        fun fromId(id: String?): AppThemeMode = entries.firstOrNull { it.id == id } ?: SYSTEM
    }
}

enum class CardShape(val id: String, val label: String, val cornerDp: Float) {
    SQUIRCLE("squircle", "Squircle", 22f),
    ROUND("round", "Round", 28f),
    SQUARE("square", "Square", 6f);

    companion object {
        fun fromId(id: String?): CardShape = entries.firstOrNull { it.id == id } ?: SQUIRCLE
    }
}

enum class CardSurfaceStyle(val id: String, val label: String) {
    GLASS("glass", "Glass"),
    SOLID("solid", "Solid"),
    NEUMORPH("neumorph", "Neumorph");

    companion object {
        fun fromId(id: String?): CardSurfaceStyle = entries.firstOrNull { it.id == id } ?: GLASS
    }
}

enum class BottomBarStyle(val id: String, val label: String) {
    FLOATING_PILL("floating_pill", "Floating Pill"),
    DOCKED_EDGE("docked_edge", "Bottom Edge");

    companion object {
        fun fromId(id: String?): BottomBarStyle = entries.firstOrNull { it.id == id } ?: FLOATING_PILL
    }
}

enum class AppFontStyle(val id: String, val label: String) {
    DEFAULT("default", "System"),
    SANS_MEDIUM("sans_medium", "Modern Sans"),
    SERIF("serif", "Editorial Serif"),
    MONOSPACE("monospace", "Tech Mono");

    companion object {
        fun fromId(id: String?): AppFontStyle = entries.firstOrNull { it.id == id } ?: DEFAULT
    }
}

enum class ProgressBarStyle(val id: String, val label: String) {
    STANDARD("standard", "Standard"),
    THICK("thick", "Thick");

    companion object {
        fun fromId(id: String?): ProgressBarStyle = entries.firstOrNull { it.id == id } ?: STANDARD
    }
}

enum class SliderStyle(val id: String, val label: String) {
    MATERIAL("material", "Material"),
    THICK("thick", "Thick"),
    SLIM("slim", "Slim");

    companion object {
        fun fromId(id: String?): SliderStyle = entries.firstOrNull { it.id == id } ?: MATERIAL
    }
}

object ThemePaletteManager {
    private const val PREFS_NAME = "theme_palette_prefs"
    private fun prefs(context: Context) = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getSelectedPalette(context: Context): AppPalette =
        AppPalette.fromId(prefs(context).getString("selected_palette", AppPalette.MATERIAL_BLACK.id))

    fun setSelectedPalette(context: Context, palette: AppPalette) {
        prefs(context).edit().putString("selected_palette", palette.id).apply()
    }

    fun getSelectedAccent(context: Context): AccentColor =
        AccentColor.fromId(prefs(context).getString("selected_accent", AccentColor.COBALT_BLUE.id))

    fun setSelectedAccent(context: Context, accent: AccentColor) {
        prefs(context).edit().putString("selected_accent", accent.id).apply()
    }

    fun getCustomAccentHex(context: Context): Int = prefs(context).getInt("custom_accent_hex", 0)

    fun setCustomAccentHex(context: Context, color: Int) {
        prefs(context).edit().putInt("custom_accent_hex", color).apply()
    }

    fun getThemeMode(context: Context): AppThemeMode {
        val preferences = prefs(context)
        if (!preferences.getBoolean("theme_mode_migrated", false)) {
            preferences.edit()
                .putString("theme_mode", AppThemeMode.SYSTEM.id)
                .putBoolean("theme_mode_migrated", true)
                .apply()
            return AppThemeMode.SYSTEM
        }
        return AppThemeMode.fromId(preferences.getString("theme_mode", AppThemeMode.SYSTEM.id))
    }

    fun setThemeMode(context: Context, mode: AppThemeMode) {
        prefs(context).edit().putString("theme_mode", mode.id).apply()
    }

    fun isPitchBlackEnabled(context: Context): Boolean = prefs(context).getBoolean("pitch_black", false)
    fun setPitchBlackEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean("pitch_black", enabled).apply()
    }

    fun isDualToneHeaderEnabled(context: Context): Boolean = prefs(context).getBoolean("dual_tone_header", false)
    fun setDualToneHeaderEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean("dual_tone_header", enabled).apply()
    }

    fun getDualToneBlurIntensity(context: Context): Int =
        prefs(context).getInt("dual_tone_blur", 60).coerceIn(0, 100)
    fun setDualToneBlurIntensity(context: Context, value: Int) {
        prefs(context).edit().putInt("dual_tone_blur", value.coerceIn(0, 100)).apply()
    }

    fun getDualToneLiquidIntensity(context: Context): Int =
        prefs(context).getInt("dual_tone_liquid", 55).coerceIn(0, 100)
    fun setDualToneLiquidIntensity(context: Context, value: Int) {
        prefs(context).edit().putInt("dual_tone_liquid", value.coerceIn(0, 100)).apply()
    }

    fun getCardShape(context: Context): CardShape =
        CardShape.fromId(prefs(context).getString("card_shape", CardShape.SQUARE.id))
    fun setCardShape(context: Context, shape: CardShape) {
        prefs(context).edit().putString("card_shape", shape.id).apply()
    }

    fun getCardSurfaceStyle(context: Context): CardSurfaceStyle =
        CardSurfaceStyle.fromId(prefs(context).getString("card_surface", CardSurfaceStyle.SOLID.id))
    fun setCardSurfaceStyle(context: Context, style: CardSurfaceStyle) {
        prefs(context).edit().putString("card_surface", style.id).apply()
    }

    fun isCardBorderEnabled(context: Context): Boolean = prefs(context).getBoolean("card_border", true)
    fun setCardBorderEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean("card_border", enabled).apply()
    }

    fun getBottomBarStyle(context: Context): BottomBarStyle =
        if (GlassSkin.isEnabled(context)) BottomBarStyle.FLOATING_PILL // glass: floating pill tab bar
        else BottomBarStyle.fromId(prefs(context).getString("bottom_bar_style", BottomBarStyle.DOCKED_EDGE.id))
    fun setBottomBarStyle(context: Context, style: BottomBarStyle) {
        prefs(context).edit().putString("bottom_bar_style", style.id).apply()
    }

    fun getBottomBarSurfaceStyle(context: Context): CardSurfaceStyle =
        CardSurfaceStyle.fromId(prefs(context).getString("bottom_bar_surface", CardSurfaceStyle.SOLID.id))
    fun setBottomBarSurfaceStyle(context: Context, style: CardSurfaceStyle) {
        prefs(context).edit().putString("bottom_bar_surface", style.id).apply()
    }

    fun isBottomBarBlurEnabled(context: Context): Boolean = prefs(context).getBoolean("bottom_bar_blur", false)
    fun setBottomBarBlurEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean("bottom_bar_blur", enabled).apply()
    }

    fun getBottomBarBlurIntensity(context: Context): Int =
        prefs(context).getInt("bottom_bar_blur_intensity", 70).coerceIn(0, 100)
    fun setBottomBarBlurIntensity(context: Context, value: Int) {
        prefs(context).edit().putInt("bottom_bar_blur_intensity", value.coerceIn(0, 100)).apply()
    }

    fun getBottomBarLiquidIntensity(context: Context): Int =
        prefs(context).getInt("bottom_bar_liquid_intensity", 50).coerceIn(0, 100)
    fun setBottomBarLiquidIntensity(context: Context, value: Int) {
        prefs(context).edit().putInt("bottom_bar_liquid_intensity", value.coerceIn(0, 100)).apply()
    }

    fun getAppFontStyle(context: Context): AppFontStyle =
        AppFontStyle.fromId(prefs(context).getString("app_font_style", AppFontStyle.DEFAULT.id))
    fun setAppFontStyle(context: Context, style: AppFontStyle) {
        prefs(context).edit().putString("app_font_style", style.id).apply()
    }

    fun getSliderStyle(context: Context): SliderStyle =
        SliderStyle.fromId(prefs(context).getString("slider_style", SliderStyle.MATERIAL.id))
    fun setSliderStyle(context: Context, style: SliderStyle) {
        prefs(context).edit().putString("slider_style", style.id).apply()
    }

    fun getProgressBarStyle(context: Context): ProgressBarStyle =
        ProgressBarStyle.fromId(prefs(context).getString("progress_bar_style", ProgressBarStyle.STANDARD.id))
    fun setProgressBarStyle(context: Context, style: ProgressBarStyle) {
        prefs(context).edit().putString("progress_bar_style", style.id).apply()
    }

    fun getProgressThicknessDp(context: Context): Int {
        val defaultDp = if (getProgressBarStyle(context) == ProgressBarStyle.THICK) 12 else 6
        return prefs(context).getInt("progress_thickness_dp", defaultDp).coerceIn(4, 14)
    }
    fun setProgressThicknessDp(context: Context, dp: Int) {
        val clamped = dp.coerceIn(4, 14)
        prefs(context).edit()
            .putInt("progress_thickness_dp", clamped)
            .putString(
                "progress_bar_style",
                if (clamped >= 10) ProgressBarStyle.THICK.id else ProgressBarStyle.STANDARD.id
            )
            .apply()
    }

    /** Returns the resolved vibrant accent primary color (honoring Monochrome and custom HSV color). */
    fun resolvePrimaryAccentColor(context: Context): Int = ThemeEngine.resolvePalette(context).primary

    /** Returns a deep translucent base tint derived from the active accent for status bar & dock scrims. */
    fun resolveAccentScrimBaseColor(context: Context): Int {
        val p = resolvePrimaryAccentColor(context)
        return ColorUtils.blendARGB(p, Color.BLACK, 0.45f)
    }

    /**
     * v1.9.2 flat redesign: switch existing installs to the Flat style once.
     * Keeps the user's Light/Dark/Pitch Black choice and accent colour.
     */
    private fun migrateToFlatOnce(context: Context) {
        val p = prefs(context)
        if (p.getBoolean("flat_v192_applied", false)) return
        p.edit()
            .putString("selected_palette", AppPalette.MATERIAL_BLACK.id)
            .putString("card_surface", CardSurfaceStyle.SOLID.id)
            .putString("card_shape", CardShape.SQUARE.id)
            .putString("bottom_bar_style", BottomBarStyle.DOCKED_EDGE.id)
            .putString("bottom_bar_surface", CardSurfaceStyle.SOLID.id)
            .putBoolean("bottom_bar_blur", false)
            .putBoolean("dual_tone_header", false)
            .putBoolean("pitch_black", false)
            .putBoolean("flat_v192_applied", true)
            .apply()
    }

    /** v1.9.4: move everyone to the ULTRA Player look once (keeps Light/Dark/Pitch Black choice). */
    private fun migrateToUltraOnce(context: Context) {
        val p = prefs(context)
        if (p.getBoolean("ultra_v194_applied", false)) return
        p.edit()
            .putString("selected_palette", AppPalette.MATERIAL_BLACK.id)
            .putString("selected_accent", AccentColor.CRIMSON_ROSE.id)
            .putInt("custom_accent_hex", 0)
            .putString("card_shape", CardShape.SQUIRCLE.id)
            .putBoolean("card_border", true)
            .putString("bottom_bar_style", BottomBarStyle.FLOATING_PILL.id)
            .putString("bottom_bar_surface", CardSurfaceStyle.GLASS.id)
            .putBoolean("bottom_bar_blur", false)
            .putBoolean("dual_tone_header", true)
            .putBoolean("ultra_v194_applied", true)
            .apply()
    }

    /** v1.9.5: Iconify-style clean look; removes the dual-tone header box, docks the tab bar. */
    private fun migrateToCleanOnce(context: Context) {
        val p = prefs(context)
        if (p.getBoolean("clean_v195_applied", false)) return
        p.edit()
            .putString("selected_palette", AppPalette.MATERIAL_BLACK.id)
            .putBoolean("dual_tone_header", false)
            .putString("bottom_bar_style", BottomBarStyle.DOCKED_EDGE.id)
            .putString("bottom_bar_surface", CardSurfaceStyle.SOLID.id)
            .putBoolean("bottom_bar_blur", false)
            .putString("slider_style", SliderStyle.MATERIAL.id)
            .putBoolean("clean_v195_applied", true)
            .apply()
    }

    fun applyThemeBeforeSuper(activity: Activity) {
        migrateToFlatOnce(activity)
        migrateToUltraOnce(activity)
        migrateToCleanOnce(activity)
        val mode = getThemeMode(activity)
        AppCompatDelegate.setDefaultNightMode(
            when (mode) {
                AppThemeMode.SYSTEM -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
                AppThemeMode.LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
                AppThemeMode.DARK, AppThemeMode.AMOLED -> AppCompatDelegate.MODE_NIGHT_YES
            }
        )
        val systemNight = (activity.resources.configuration.uiMode and
            Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val dark = when (mode) {
            AppThemeMode.SYSTEM -> systemNight
            AppThemeMode.LIGHT -> false
            AppThemeMode.DARK, AppThemeMode.AMOLED -> true
        }
        val palette = getSelectedPalette(activity)
        activity.setTheme(if (dark) palette.darkStyleRes else palette.styleRes)
        if (palette != AppPalette.MONOCHROME) {
            val accent = getSelectedAccent(activity)
            activity.theme.applyStyle(if (dark) accent.darkStyleRes else accent.styleRes, true)
        }
        if (dark && (isPitchBlackEnabled(activity) || mode == AppThemeMode.AMOLED)) {
            activity.theme.applyStyle(R.style.ThemeOverlay_ColorOSDisplayTuner_PitchBlack, true)
        }
    }

    fun applyLiquidGlassBackdrop(activity: Activity, backdropLayer: View, orbTop: View, orbBottom: View) {
        val resolved = ThemeEngine.resolvePalette(activity)
        ThemeEngine.applyRootBackdrop(activity.findViewById(R.id.rootContainer) ?: backdropLayer, backdropLayer, orbTop, orbBottom, resolved)
    }

    /** Blur behind dialogs was removed in v1.9.2 (flat redesign); kept as a no-op for existing callers. */
    @Suppress("UNUSED_PARAMETER")
    fun applyDialogGlassBlur(dialog: Dialog) = Unit
}
