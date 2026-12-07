package com.sauravultra.displaytuner

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.graphics.RenderEffect
import android.graphics.Shader
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.View
import android.view.WindowManager
import androidx.appcompat.app.AppCompatDelegate

enum class AppPalette(val id: String, val label: String, val styleRes: Int, val darkStyleRes: Int) {
    FLUID_GLASS("fluid_glass", "Fluid Glass · ColorOS 17", R.style.Theme_ColorOSDisplayTuner_FluidGlass, R.style.Theme_ColorOSDisplayTuner_FluidGlass_Dark),
    MATERIAL_BLACK("material_black", "Material", R.style.Theme_ColorOSDisplayTuner_MaterialBlack, R.style.Theme_ColorOSDisplayTuner_MaterialBlack_Dark),
    MONOCHROME("monochrome", "Monochrome", R.style.Theme_ColorOSDisplayTuner_Monochrome, R.style.Theme_ColorOSDisplayTuner_Monochrome_Dark);
    companion object { fun fromId(id: String?): AppPalette = entries.firstOrNull { it.id == id } ?: FLUID_GLASS }
}

enum class AccentColor(val id: String, val label: String, val styleRes: Int, val darkStyleRes: Int, val color: Int) {
    RED("red", "Red", R.style.AccentColorRed, R.style.AccentColorRedDark, 0xFFD62839.toInt()),
    BLUE("blue", "Blue", R.style.AccentColorBlue, R.style.AccentColorBlueDark, 0xFF2979FF.toInt()),
    PURPLE("purple", "Purple", R.style.AccentColorPurple, R.style.AccentColorPurpleDark, 0xFF9C5CFF.toInt()),
    GREEN("green", "Green", R.style.AccentColorGreen, R.style.AccentColorGreenDark, 0xFF008F62.toInt()),
    ORANGE("orange", "Orange", R.style.AccentColorOrange, R.style.AccentColorOrangeDark, 0xFFC65D00.toInt()),
    PINK("pink", "Pink", R.style.AccentColorPink, R.style.AccentColorPinkDark, 0xFFC2185B.toInt()),
    CYAN("cyan", "Cyan", R.style.AccentColorCyan, R.style.AccentColorCyanDark, 0xFF007C91.toInt());
    companion object { fun fromId(id: String?): AccentColor = entries.firstOrNull { it.id == id } ?: RED }
}

enum class AppThemeMode(val id: String, val label: String) {
    SYSTEM("system", "Follow system"), LIGHT("light", "Light"), DARK("dark", "Dark");
    companion object { fun fromId(id: String?): AppThemeMode = entries.firstOrNull { it.id == id } ?: SYSTEM }
}

enum class ProgressBarStyle(val id: String, val label: String) { STANDARD("standard", "Standard"), THICK("thick", "Thick"); companion object { fun fromId(id: String?): ProgressBarStyle = entries.firstOrNull { it.id == id } ?: STANDARD } }\n\nenum class SliderStyle(val id: String, val label: String) {
    MATERIAL("material", "Material"), THICK("thick", "Thick"), SLIM("slim", "Slim");
    companion object { fun fromId(id: String?): SliderStyle = entries.firstOrNull { it.id == id } ?: MATERIAL }
}

object ThemePaletteManager {
    private const val PREFS_NAME = "theme_palette_prefs"
    private fun prefs(context: Context) = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getSelectedPalette(context: Context): AppPalette = AppPalette.fromId(prefs(context).getString("selected_palette", AppPalette.FLUID_GLASS.id))
    fun setSelectedPalette(context: Context, palette: AppPalette) { prefs(context).edit().putString("selected_palette", palette.id).apply() }
    fun getSelectedAccent(context: Context): AccentColor = AccentColor.fromId(prefs(context).getString("selected_accent", AccentColor.RED.id))
    fun setSelectedAccent(context: Context, accent: AccentColor) { prefs(context).edit().putString("selected_accent", accent.id).apply() }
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
    fun setThemeMode(context: Context, mode: AppThemeMode) { prefs(context).edit().putString("theme_mode", mode.id).apply() }
    fun isPitchBlackEnabled(context: Context): Boolean = prefs(context).getBoolean("pitch_black", false)
    fun setPitchBlackEnabled(context: Context, enabled: Boolean) { prefs(context).edit().putBoolean("pitch_black", enabled).apply() }
    fun getSliderStyle(context: Context): SliderStyle = SliderStyle.fromId(prefs(context).getString("slider_style", SliderStyle.MATERIAL.id))
    fun setSliderStyle(context: Context, style: SliderStyle) { prefs(context).edit().putString("slider_style", style.id).apply() }\n    fun getProgressBarStyle(context: Context): ProgressBarStyle = ProgressBarStyle.fromId(prefs(context).getString("progress_bar_style", ProgressBarStyle.STANDARD.id))\n    fun setProgressBarStyle(context: Context, style: ProgressBarStyle) { prefs(context).edit().putString("progress_bar_style", style.id).apply() }

    fun applyThemeBeforeSuper(activity: Activity) {
        val mode = getThemeMode(activity)
        AppCompatDelegate.setDefaultNightMode(
            when (mode) {
                AppThemeMode.SYSTEM -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
                AppThemeMode.LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
                AppThemeMode.DARK -> AppCompatDelegate.MODE_NIGHT_YES
            }
        )
        val systemNight = (activity.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES
        val dark = when (mode) {
            AppThemeMode.SYSTEM -> systemNight
            AppThemeMode.LIGHT -> false
            AppThemeMode.DARK -> true
        }
        val palette = getSelectedPalette(activity)
        activity.setTheme(if (dark) palette.darkStyleRes else palette.styleRes)
        val accent = getSelectedAccent(activity)
        activity.theme.applyStyle(if (dark) accent.darkStyleRes else accent.styleRes, true)
        if (dark && isPitchBlackEnabled(activity)) {
            activity.theme.applyStyle(R.style.ThemeOverlay_ColorOSDisplayTuner_PitchBlack, true)
        }
    }

    fun applyLiquidGlassBackdrop(activity: Activity, backdropLayer: View, orbTop: View, orbBottom: View) {
        val mode = getThemeMode(activity)
        val systemNight = (activity.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES
        val dark = when (mode) {
            AppThemeMode.SYSTEM -> systemNight
            AppThemeMode.LIGHT -> false
            AppThemeMode.DARK -> true
        }
        if (dark && isPitchBlackEnabled(activity)) {
            orbTop.visibility = View.GONE
            orbBottom.visibility = View.GONE
            backdropLayer.setBackgroundColor(android.graphics.Color.BLACK)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) backdropLayer.setRenderEffect(null)
            return
        }
        when (getSelectedPalette(activity)) {
            AppPalette.MATERIAL_BLACK -> {
                orbTop.visibility = View.GONE
                orbBottom.visibility = View.GONE
                backdropLayer.setBackgroundColor(resolveColor(activity, com.google.android.material.R.attr.colorSurface))
            }
            AppPalette.MONOCHROME -> {
                orbTop.visibility = View.VISIBLE
                orbBottom.visibility = View.VISIBLE
                orbTop.background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0x223F3F3F) }
                orbBottom.background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0x22303030) }
                backdropLayer.setBackgroundColor(resolveColor(activity, com.google.android.material.R.attr.colorSurface))
            }
            AppPalette.FLUID_GLASS -> {
                orbTop.visibility = View.VISIBLE
                orbBottom.visibility = View.VISIBLE
                backdropLayer.setBackgroundColor(resolveColor(activity, com.google.android.material.R.attr.colorSurface))
                val top = resolveColor(activity, com.google.android.material.R.attr.colorPrimaryContainer)
                val bottom = resolveColor(activity, com.google.android.material.R.attr.colorSecondaryContainer)
                orbTop.background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(top, 0x00000000)).apply { shape = GradientDrawable.OVAL }
                orbBottom.background = GradientDrawable(GradientDrawable.Orientation.BR_TL, intArrayOf(bottom, 0x00000000)).apply { shape = GradientDrawable.OVAL }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) backdropLayer.setRenderEffect(RenderEffect.createBlurEffect(96f, 96f, Shader.TileMode.CLAMP))
            }
        }
    }

    fun applyDialogGlassBlur(dialog: Dialog) {
        if (getSelectedPalette(dialog.context) != AppPalette.FLUID_GLASS || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val window = dialog.window ?: return
        window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
        window.setBackgroundBlurRadius(48)
    }

    private fun resolveColor(context: Context, attr: Int): Int {
        val array = context.obtainStyledAttributes(intArrayOf(attr))
        val color = array.getColor(0, 0xFF777777.toInt())
        array.recycle()
        return color
    }
}
