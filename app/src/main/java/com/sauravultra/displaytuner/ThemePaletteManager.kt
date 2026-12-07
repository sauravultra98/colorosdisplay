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

enum class AppPalette(val id: String, val label: String, val styleRes: Int) {
    FLUID_GLASS("fluid_glass", "Fluid Glass · ColorOS 17", R.style.Theme_ColorOSDisplayTuner_FluidGlass),
    MATERIAL_BLACK("material_black", "Material · Pitch Black", R.style.Theme_ColorOSDisplayTuner_MaterialBlack),
    MONOCHROME("monochrome", "Monochrome", R.style.Theme_ColorOSDisplayTuner_Monochrome);
    companion object { fun fromId(id: String?): AppPalette = entries.firstOrNull { it.id == id } ?: FLUID_GLASS }
}

enum class AccentColor(val id: String, val label: String, val styleRes: Int) {
    RED("red", "Red", R.style.ThemeOverlay_ColorOSDisplayTuner_Accent_Red),
    BLUE("blue", "Blue", R.style.ThemeOverlay_ColorOSDisplayTuner_Accent_Blue),
    PURPLE("purple", "Purple", R.style.ThemeOverlay_ColorOSDisplayTuner_Accent_Purple),
    GREEN("green", "Green", R.style.ThemeOverlay_ColorOSDisplayTuner_Accent_Green),
    ORANGE("orange", "Orange", R.style.ThemeOverlay_ColorOSDisplayTuner_Accent_Orange),
    PINK("pink", "Pink", R.style.ThemeOverlay_ColorOSDisplayTuner_Accent_Pink),
    CYAN("cyan", "Cyan", R.style.ThemeOverlay_ColorOSDisplayTuner_Accent_Cyan);
    companion object { fun fromId(id: String?): AccentColor = entries.firstOrNull { it.id == id } ?: RED }
}

object ThemePaletteManager {
    private const val PREFS_NAME = "theme_palette_prefs"
    fun getSelectedPalette(context: Context): AppPalette =
        AppPalette.fromId(context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString("selected_palette", AppPalette.FLUID_GLASS.id))
    fun setSelectedPalette(context: Context, palette: AppPalette) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putString("selected_palette", palette.id).apply()
    }
    fun getSelectedAccent(context: Context): AccentColor =
        AccentColor.fromId(context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString("selected_accent", AccentColor.RED.id))
    fun setSelectedAccent(context: Context, accent: AccentColor) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putString("selected_accent", accent.id).apply()
    }
    fun applyThemeBeforeSuper(activity: Activity) {
        val palette = getSelectedPalette(activity)
        AppCompatDelegate.setDefaultNightMode(if (palette == AppPalette.FLUID_GLASS) AppCompatDelegate.MODE_NIGHT_NO else AppCompatDelegate.MODE_NIGHT_YES)
        activity.setTheme(palette.styleRes)
        activity.theme.applyStyle(getSelectedAccent(activity).styleRes, true)
    }
    fun applyLiquidGlassBackdrop(activity: Activity, backdropLayer: View, orbTop: View, orbBottom: View) {
        when (getSelectedPalette(activity)) {
            AppPalette.MATERIAL_BLACK -> {
                orbTop.visibility = View.GONE
                orbBottom.visibility = View.GONE
                backdropLayer.setBackgroundColor(android.graphics.Color.BLACK)
            }
            AppPalette.MONOCHROME -> {
                orbTop.visibility = View.VISIBLE
                orbBottom.visibility = View.VISIBLE
                orbTop.background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0x223F3F3F) }
                orbBottom.background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0x22303030) }
                backdropLayer.setBackgroundColor(0xFF101010.toInt())
            }
            AppPalette.FLUID_GLASS -> {
                orbTop.visibility = View.VISIBLE
                orbBottom.visibility = View.VISIBLE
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
