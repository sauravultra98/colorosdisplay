package com.sauravultra.displaytuner

import android.app.Activity
import android.content.Context
import androidx.annotation.ColorRes
import androidx.appcompat.app.AppCompatDelegate
import com.google.android.material.color.DynamicColors

enum class AppPalette(
    val id: String,
    val label: String,
    val styleRes: Int,
    @ColorRes val swatchColorRes: Int
) {
    BLUE("blue", "Blue", R.style.Theme_ColorOSDisplayTuner_Blue, R.color.blue_primary),
    MONET("monet", "Wallpaper (Monet)", R.style.Theme_ColorOSDisplayTuner_Blue, R.color.blue_primary),
    AQUA("aqua", "Aqua", R.style.Theme_ColorOSDisplayTuner_Aqua, R.color.aqua_primary),
    EMERALD("emerald", "Emerald", R.style.Theme_ColorOSDisplayTuner_Emerald, R.color.emerald_primary),
    AMBER("amber", "Amber", R.style.Theme_ColorOSDisplayTuner_Amber, R.color.amber_primary),
    VIOLET("violet", "Violet", R.style.Theme_ColorOSDisplayTuner_Violet, R.color.violet_primary),
    SLATE("slate", "Slate", R.style.Theme_ColorOSDisplayTuner_Slate, R.color.slate_primary);

    companion object {
        fun fromId(id: String?): AppPalette =
            entries.firstOrNull { it.id == id } ?: BLUE
    }
}

enum class NightAppearance(val id: String, val label: String, val mode: Int) {
    SYSTEM("system", "Auto", AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM),
    LIGHT("light", "Light", AppCompatDelegate.MODE_NIGHT_NO),
    DARK("dark", "Dark", AppCompatDelegate.MODE_NIGHT_YES),
    BLACK("black", "Pitch Black", AppCompatDelegate.MODE_NIGHT_YES);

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
            .getString(KEY_PALETTE, AppPalette.BLUE.id)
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

    /** Must run before super.onCreate(). */
    fun applyThemeBeforeSuper(activity: Activity) {
        val appearance = getSelectedAppearance(activity)
        AppCompatDelegate.setDefaultNightMode(appearance.mode)

        val palette = getSelectedPalette(activity)
        activity.setTheme(palette.styleRes)
        if (palette == AppPalette.MONET && DynamicColors.isDynamicColorAvailable()) {
            DynamicColors.applyToActivityIfAvailable(activity)
        }
        // Pitch Black goes last so it wins over Monet's surface colours too.
        if (appearance == NightAppearance.BLACK) {
            activity.theme.applyStyle(R.style.ThemeOverlay_ColorOSDisplayTuner_PitchBlack, true)
        }
    }
}
