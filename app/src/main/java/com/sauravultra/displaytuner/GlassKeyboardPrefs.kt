package com.sauravultra.displaytuner

import android.content.Context

data class GlassKeyboardConfig(
    val darkMode: Boolean = true,
    val pitchBlack: Boolean = true,
    val gestureTyping: Boolean = true,
    val cornerRadiusDp: Int = 14,
    val replaceGoogleWithEmoji: Boolean = false,
    val spacebarEmoji: String = "🚀",
    val language: String = "en", // "en" or "hinglish"
    val clipboardHistoryEnabled: Boolean = true
)

object GlassKeyboardPrefs {
    private const val PREFS_NAME = "glass_keyboard_prefs"
    private const val KEY_DARK_MODE = "kb_dark_mode"
    private const val KEY_PITCH_BLACK = "kb_pitch_black"
    private const val KEY_GESTURE_TYPING = "kb_gesture_typing"
    private const val KEY_CORNER_RADIUS = "kb_corner_radius"
    private const val KEY_REPLACE_G_EMOJI = "kb_replace_g_emoji"
    private const val KEY_SPACEBAR_EMOJI = "kb_spacebar_emoji"
    private const val KEY_LANGUAGE = "kb_language"
    private const val KEY_CLIPBOARD_ENABLED = "kb_clipboard_enabled"

    fun load(context: Context): GlassKeyboardConfig {
        val sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return GlassKeyboardConfig(
            darkMode = sp.getBoolean(KEY_DARK_MODE, true),
            pitchBlack = sp.getBoolean(KEY_PITCH_BLACK, true),
            gestureTyping = sp.getBoolean(KEY_GESTURE_TYPING, true),
            cornerRadiusDp = sp.getInt(KEY_CORNER_RADIUS, 14).coerceIn(4, 24),
            replaceGoogleWithEmoji = sp.getBoolean(KEY_REPLACE_G_EMOJI, false),
            spacebarEmoji = sp.getString(KEY_SPACEBAR_EMOJI, "🚀") ?: "🚀",
            language = sp.getString(KEY_LANGUAGE, "en") ?: "en",
            clipboardHistoryEnabled = sp.getBoolean(KEY_CLIPBOARD_ENABLED, true)
        )
    }

    fun save(context: Context, config: GlassKeyboardConfig) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_DARK_MODE, config.darkMode)
            .putBoolean(KEY_PITCH_BLACK, config.pitchBlack)
            .putBoolean(KEY_GESTURE_TYPING, config.gestureTyping)
            .putInt(KEY_CORNER_RADIUS, config.cornerRadiusDp.coerceIn(4, 24))
            .putBoolean(KEY_REPLACE_G_EMOJI, config.replaceGoogleWithEmoji)
            .putString(KEY_SPACEBAR_EMOJI, config.spacebarEmoji)
            .putString(KEY_LANGUAGE, config.language)
            .putBoolean(KEY_CLIPBOARD_ENABLED, config.clipboardHistoryEnabled)
            .apply()
    }
}
