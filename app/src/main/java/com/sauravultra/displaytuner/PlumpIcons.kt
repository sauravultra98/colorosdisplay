package com.sauravultra.displaytuner

import android.content.res.ColorStateList
import android.view.View
import android.view.ViewGroup
import com.google.android.material.button.MaterialButton

/**
 * The app's own "plump" duotone icon set (thick rounded outline + soft 32% fill),
 * mapped to card titles and button labels so the whole UI shares one icon language.
 */
object PlumpIcons {

    fun forTitle(title: String): Int {
        val t = title.lowercase()
        return when {
            "master control" in t -> R.drawable.ic_nav_display
            "status" in t -> R.drawable.ic_nav_status
            "spatial" in t || "wallpaper" in t -> R.drawable.ic_pl_wallpaper
            "launcher extras" in t -> R.drawable.ic_pl_grid
            "dock" in t -> R.drawable.ic_nav_dock
            "font" in t -> R.drawable.ic_pl_font
            "dpi" in t || "display" in t || "density" in t -> R.drawable.ic_nav_display
            "network" in t || "3g" in t || "5g" in t -> R.drawable.ic_pl_network
            "diagnostic" in t -> R.drawable.ic_pl_pulse
            "upi" in t || "whitelist" in t || "permission" in t -> R.drawable.ic_pl_shield
            "gesture" in t || "swipe" in t || "kill" in t -> R.drawable.ic_nav_gestures
            "theme" in t || "appearance" in t || "colour" in t || "color" in t -> R.drawable.ic_pl_palette
            "ota" in t || "update" in t -> R.drawable.ic_pl_update
            "profile" in t -> R.drawable.ic_pl_profiles
            "log" in t -> R.drawable.ic_pl_logs
            "quick" in t -> R.drawable.ic_pl_bolt
            "without shizuku" in t -> R.drawable.ic_pl_shield
            "shizuku" in t || "adb" in t -> R.drawable.ic_pl_bolt
            "setting" in t || "animation" in t -> R.drawable.ic_pl_settings
            "reset" in t || "master" in t -> R.drawable.ic_pl_reset
            else -> R.drawable.ic_nav_about
        }
    }

    fun forButton(label: String): Int? {
        val t = label.lowercase()
        return when {
            t.isBlank() || t.length <= 2 -> null
            t.startsWith("apply live wallpaper") -> R.drawable.ic_pl_wallpaper
            t.startsWith("apply") || t.startsWith("save current") -> R.drawable.ic_pl_check
            t.startsWith("reset") || t.startsWith("master reset") || t == "clear" -> R.drawable.ic_pl_reset
            t.startsWith("preview") -> R.drawable.ic_pl_eye
            t.startsWith("pick photo") -> R.drawable.ic_pl_wallpaper
            t.startsWith("pick") -> R.drawable.ic_pl_font
            t.startsWith("open") -> R.drawable.ic_pl_open
            t.startsWith("view logs") || t.startsWith("save .txt") || t.startsWith("copy") -> R.drawable.ic_pl_logs
            "ota" in t || "update" in t -> R.drawable.ic_pl_update
            "grant" in t -> R.drawable.ic_pl_shield
            "restart" in t -> R.drawable.ic_pl_reset
            else -> null
        }
    }

    /** Adds a leading plump icon to every labelled MaterialButton under [root], tinted like its text. */
    fun decorateButtons(root: View, skip: Set<View> = emptySet()) {
        if (root in skip) return
        if (root is MaterialButton) {
            val label = root.text?.toString().orEmpty()
            val parentRow = root.parent as? android.widget.LinearLayout
            val crowded = parentRow != null && parentRow.orientation == android.widget.LinearLayout.HORIZONTAL &&
                parentRow.childCount >= 3
            val icon = if (crowded) null else forButton(label)
            if (icon != null && (root.icon == null || root.getTag(R.id.plump_icon_tag) == "plump")) {
                val d = root.resources.displayMetrics.density
                root.setIconResource(icon)
                root.iconSize = (18 * d).toInt()
                root.iconPadding = (8 * d).toInt()
                root.iconGravity = MaterialButton.ICON_GRAVITY_TEXT_START
                root.iconTint = ColorStateList.valueOf(root.currentTextColor)
                root.setTag(R.id.plump_icon_tag, "plump")
            } else if (root.getTag(R.id.plump_icon_tag) == "plump") {
                root.iconTint = ColorStateList.valueOf(root.currentTextColor)
            }
            return
        }
        if (root is ViewGroup) {
            for (i in 0 until root.childCount) decorateButtons(root.getChildAt(i), skip)
        }
    }
}
