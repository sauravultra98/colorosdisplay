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
import androidx.core.content.ContextCompat
import com.google.android.material.color.DynamicColors

enum class AppPalette(
    val id: String,
    val label: String,
    val styleRes: Int,
    val orbTopColorRes: Int,
    val orbBottomColorRes: Int
) {
    ULTRAMX_RED(
        id = "ultramx_red",
        label = "UltraMx Red",
        styleRes = R.style.Theme_ColorOSDisplayTuner_Red,
        orbTopColorRes = R.color.red_orb_top,
        orbBottomColorRes = R.color.red_orb_bottom
    ),
    MONET(
        id = "monet",
        label = "Dynamic Monet",
        styleRes = R.style.Theme_ColorOSDisplayTuner_Aqua,
        orbTopColorRes = R.color.aqua_orb_top,
        orbBottomColorRes = R.color.aqua_orb_bottom
    ),
    AQUA(
        id = "aqua",
        label = "ColorOS Aqua",
        styleRes = R.style.Theme_ColorOSDisplayTuner_Aqua,
        orbTopColorRes = R.color.aqua_orb_top,
        orbBottomColorRes = R.color.aqua_orb_bottom
    ),
    EMERALD(
        id = "emerald",
        label = "Oxygen Emerald",
        styleRes = R.style.Theme_ColorOSDisplayTuner_Emerald,
        orbTopColorRes = R.color.emerald_orb_top,
        orbBottomColorRes = R.color.emerald_orb_bottom
    ),
    AMBER(
        id = "amber",
        label = "Sunset Amber",
        styleRes = R.style.Theme_ColorOSDisplayTuner_Amber,
        orbTopColorRes = R.color.amber_orb_top,
        orbBottomColorRes = R.color.amber_orb_bottom
    ),
    VIOLET(
        id = "violet",
        label = "Violet Nebula",
        styleRes = R.style.Theme_ColorOSDisplayTuner_Violet,
        orbTopColorRes = R.color.violet_orb_top,
        orbBottomColorRes = R.color.violet_orb_bottom
    ),
    SLATE(
        id = "slate",
        label = "Monochrome Slate",
        styleRes = R.style.Theme_ColorOSDisplayTuner_Slate,
        orbTopColorRes = R.color.slate_orb_top,
        orbBottomColorRes = R.color.slate_orb_bottom
    );

    companion object {
        fun fromId(id: String?): AppPalette =
            entries.firstOrNull { it.id == id } ?: AQUA
    }
}

enum class NightAppearance(val id: String, val label: String, val mode: Int) {
    SYSTEM("system", "System", AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM),
    LIGHT("light", "Light", AppCompatDelegate.MODE_NIGHT_NO),
    DARK("dark", "Dark", AppCompatDelegate.MODE_NIGHT_YES);

    companion object {
        fun fromId(id: String?): NightAppearance =
            entries.firstOrNull { it.id == id } ?: SYSTEM
    }
}

object ThemePaletteManager {
    private const val PREFS_NAME = "theme_palette_prefs"
    private const val KEY_PALETTE = "selected_palette"
    private const val KEY_APPEARANCE = "selected_appearance"

    fun getSelectedPalette(context: Context): AppPalette {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_PALETTE, AppPalette.AQUA.id)
        return AppPalette.fromId(raw)
    }

    fun setSelectedPalette(context: Context, palette: AppPalette) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PALETTE, palette.id)
            .apply()
    }

    fun getSelectedAppearance(context: Context): NightAppearance {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_APPEARANCE, NightAppearance.SYSTEM.id)
        return NightAppearance.fromId(raw)
    }

    fun setSelectedAppearance(context: Context, appearance: NightAppearance) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_APPEARANCE, appearance.id)
            .apply()
    }

    fun applyThemeBeforeSuper(activity: Activity) {
        val appearance = getSelectedAppearance(activity)
        AppCompatDelegate.setDefaultNightMode(appearance.mode)

        val palette = getSelectedPalette(activity)
        activity.setTheme(palette.styleRes)
        if (palette == AppPalette.MONET && DynamicColors.isDynamicColorAvailable()) {
            DynamicColors.applyToActivityIfAvailable(activity)
        }
    }

    fun applyLiquidGlassBackdrop(
        activity: Activity,
        backdropLayer: View,
        orbTop: View,
        orbBottom: View
    ) {
        val palette = getSelectedPalette(activity)
        val topColor = if (palette == AppPalette.MONET && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            resolveAttrColor(activity, com.google.android.material.R.attr.colorPrimaryContainer)
        } else {
            ContextCompat.getColor(activity, palette.orbTopColorRes)
        }
        val bottomColor = if (palette == AppPalette.MONET && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            resolveAttrColor(activity, com.google.android.material.R.attr.colorTertiaryContainer)
        } else {
            ContextCompat.getColor(activity, palette.orbBottomColorRes)
        }

        orbTop.background = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(topColor, 0x00000000)
        ).apply {
            shape = GradientDrawable.OVAL
        }

        orbBottom.background = GradientDrawable(
            GradientDrawable.Orientation.BR_TL,
            intArrayOf(bottomColor, 0x00000000)
        ).apply {
            shape = GradientDrawable.OVAL
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            backdropLayer.setRenderEffect(
                RenderEffect.createBlurEffect(96f, 96f, Shader.TileMode.CLAMP)
            )
        }
    }

    fun applyDialogGlassBlur(dialog: Dialog) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val win = dialog.window ?: return
            win.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            win.setBackgroundBlurRadius(48)
        }
    }

    private fun resolveAttrColor(context: Context, attr: Int): Int {
        val ta = context.obtainStyledAttributes(intArrayOf(attr))
        val color = ta.getColor(0, ContextCompat.getColor(context, R.color.aqua_orb_top))
        ta.recycle()
        return color
    }
}
