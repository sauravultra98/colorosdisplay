package com.sauravultra.displaytuner

import android.accessibilityservice.AccessibilityService
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo
import android.widget.FrameLayout
import kotlin.math.roundToInt

class StatusBarOverlayService : AccessibilityService() {

    private var windowManager: WindowManager? = null
    private var rootContainer: FrameLayout? = null
    private var scrimView: View? = null
    private var dividerView: View? = null
    private var layoutParams: WindowManager.LayoutParams? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        ensureOverlayAttached()
        applyCurrentConfig()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        updateFullscreenVisibility()
    }

    override fun onInterrupt() = Unit

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        applyCurrentConfig()
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        detachOverlay()
        super.onDestroy()
    }

    fun applyCurrentConfig() {
        val cfg = StatusBarOverlayPrefs.load(this)
        if (!cfg.enabled) {
            rootContainer?.visibility = View.GONE
            return
        }

        ensureOverlayAttached()
        val wm = windowManager ?: return
        val root = rootContainer ?: return
        val params = layoutParams ?: return
        val scrim = scrimView ?: return
        val divider = dividerView ?: return

        val baseHeightPx = readStatusBarHeightPx()
        val offsetPx = (cfg.heightOffsetDp * resources.displayMetrics.density).roundToInt()
        val targetHeight = (baseHeightPx + offsetPx).coerceAtLeast(dpToPx(12))

        params.height = targetHeight
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (cfg.blurRadius > 0) {
                params.flags = params.flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
                params.blurBehindRadius = cfg.blurRadius
            } else {
                params.flags = params.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND.inv()
                params.blurBehindRadius = 0
            }
        }

        val alpha = ((cfg.opacityPercent / 100f) * 255f).roundToInt().coerceIn(0, 240)
        val baseColor = StatusBarOverlayPrefs.resolveBaseColor(this, cfg.style)
        val topColor = Color.argb(
            alpha,
            Color.red(baseColor),
            Color.green(baseColor),
            Color.blue(baseColor)
        )

        if (cfg.style == StatusBarStyle.GRADIENT_FADE) {
            val bottomAlpha = (alpha * 0.45f).roundToInt().coerceIn(0, 240)
            val bottomColor = Color.argb(
                bottomAlpha,
                Color.red(baseColor),
                Color.green(baseColor),
                Color.blue(baseColor)
            )
            scrim.background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(topColor, bottomColor)
            )
        } else {
            scrim.setBackgroundColor(topColor)
        }

        divider.visibility = if (cfg.bottomDivider) View.VISIBLE else View.GONE
        divider.setBackgroundColor(
            if (cfg.style == StatusBarStyle.FROSTED_LIGHT) {
                Color.argb(45, 0, 0, 0)
            } else {
                Color.argb(48, 255, 255, 255)
            }
        )

        runCatching { wm.updateViewLayout(root, params) }
        updateFullscreenVisibility()
    }

    private fun updateFullscreenVisibility() {
        val root = rootContainer ?: return
        val cfg = StatusBarOverlayPrefs.load(this)
        if (!cfg.enabled) {
            root.visibility = View.GONE
            return
        }

        if (cfg.autoHideLandscape &&
            resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        ) {
            root.visibility = View.GONE
            return
        }

        if (cfg.autoHideFullscreen && isFullscreenImmersiveActive()) {
            root.visibility = View.GONE
            return
        }

        root.visibility = View.VISIBLE
    }

    private fun isFullscreenImmersiveActive(): Boolean {
        val wins = runCatching { windows }.getOrNull() ?: return false
        if (wins.isEmpty()) return false
        val statusHeight = readStatusBarHeightPx()
        val rect = Rect()
        var hasTopSystemBar = false
        var hasAppWindow = false

        for (w in wins) {
            w.getBoundsInScreen(rect)
            if (w.type == AccessibilityWindowInfo.TYPE_APPLICATION) {
                hasAppWindow = true
            }
            if (w.type == AccessibilityWindowInfo.TYPE_SYSTEM &&
                rect.top <= 4 &&
                rect.height() in 1..(statusHeight * 2)
            ) {
                hasTopSystemBar = true
            }
        }
        return hasAppWindow && !hasTopSystemBar
    }

    private fun ensureOverlayAttached() {
        if (rootContainer != null) return
        val wm = windowManager ?: return

        val container = FrameLayout(this)
        val scrim = View(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        val divider = View(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                1,
                Gravity.BOTTOM
            )
        }
        container.addView(scrim)
        container.addView(divider)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            readStatusBarHeightPx(),
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 0
            y = 0
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        runCatching {
            wm.addView(container, params)
            rootContainer = container
            scrimView = scrim
            dividerView = divider
            layoutParams = params
        }
    }

    private fun detachOverlay() {
        val wm = windowManager
        val root = rootContainer
        if (wm != null && root != null) {
            runCatching { wm.removeViewImmediate(root) }
        }
        rootContainer = null
        scrimView = null
        dividerView = null
        layoutParams = null
    }

    private fun readStatusBarHeightPx(): Int {
        val resId = resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (resId > 0) resources.getDimensionPixelSize(resId) else dpToPx(28)
    }

    private fun dpToPx(dp: Int): Int =
        (dp * resources.displayMetrics.density).roundToInt()

    companion object {
        @Volatile
        private var instance: StatusBarOverlayService? = null

        fun isRunning(): Boolean = instance != null

        fun refreshIfRunning() {
            val svc = instance ?: return
            svc.rootContainer?.post { svc.applyCurrentConfig() } ?: svc.applyCurrentConfig()
        }
    }
}
