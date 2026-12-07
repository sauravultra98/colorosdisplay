package com.sauravultra.displaytuner

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Outline
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo
import android.widget.FrameLayout
import kotlin.math.roundToInt

class StatusBarOverlayService : AccessibilityService() {

    private var windowManager: WindowManager? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    // Status Bar Overlay Views
    private var statusRootContainer: FrameLayout? = null
    private var statusScrimView: View? = null
    private var statusDividerView: View? = null
    private var statusLayoutParams: WindowManager.LayoutParams? = null

    // Home Screen Blur Dock Overlay Views
    private var dockRootContainer: FrameLayout? = null
    private var dockPillView: View? = null
    private var dockLayoutParams: WindowManager.LayoutParams? = null
    private var dockOutlineRadiusPx: Float = 0f

    // Track foreground app without requiring canRetrieveWindowContent
    private var lastForegroundPackage: String? = null
    private var lastForegroundClass: String? = null
    private var dockPreviewUntilMs: Long = 0L

    private val endPreviewRunnable = Runnable {
        dockPreviewUntilMs = 0L
        applyDockConfig()
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        applyAllConfigs()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val pkg = event.packageName?.toString()
            if (!pkg.isNullOrBlank() && pkg != PKG_SYSTEMUI) {
                lastForegroundPackage = pkg
                lastForegroundClass = event.className?.toString()
            }
        }
        updateDynamicVisibility()
    }

    override fun onInterrupt() = Unit

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        applyAllConfigs()
    }

    override fun onDestroy() {
        mainHandler.removeCallbacks(endPreviewRunnable)
        if (instance === this) instance = null
        detachAllOverlays()
        super.onDestroy()
    }

    fun applyAllConfigs() {
        applyStatusBarConfig()
        applyDockConfig()
    }

    fun triggerDockPreview(durationMs: Long = 6000L) {
        mainHandler.removeCallbacks(endPreviewRunnable)
        dockPreviewUntilMs = SystemClock.elapsedRealtime() + durationMs
        applyDockConfig()
        mainHandler.postDelayed(endPreviewRunnable, durationMs + 50L)
    }

    private fun applyStatusBarConfig() {
        val cfg = StatusBarOverlayPrefs.load(this)
        if (!cfg.enabled) {
            statusRootContainer?.visibility = View.GONE
            return
        }

        ensureStatusBarAttached()
        val wm = windowManager ?: return
        val root = statusRootContainer ?: return
        val params = statusLayoutParams ?: return
        val scrim = statusScrimView ?: return
        val divider = statusDividerView ?: return

        val baseHeightPx = readStatusBarHeightPx()
        val targetHeight = (baseHeightPx + dpToPx(cfg.heightOffsetDp)).coerceAtLeast(dpToPx(12))
        params.height = targetHeight
        applyBlurParams(params, cfg.blurRadius)

        val alpha = ((cfg.opacityPercent / 100f) * 255f).roundToInt().coerceIn(0, 240)
        val baseColor = StatusBarOverlayPrefs.resolveBaseColor(this, cfg.style)
        val topColor = Color.argb(alpha, Color.red(baseColor), Color.green(baseColor), Color.blue(baseColor))

        if (cfg.style == StatusBarStyle.GRADIENT_FADE) {
            val bottomAlpha = (alpha * 0.45f).roundToInt().coerceIn(0, 240)
            val bottomColor = Color.argb(bottomAlpha, Color.red(baseColor), Color.green(baseColor), Color.blue(baseColor))
            scrim.background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(topColor, bottomColor)
            )
        } else {
            scrim.setBackgroundColor(topColor)
        }

        divider.visibility = if (cfg.bottomDivider) View.VISIBLE else View.GONE
        divider.setBackgroundColor(
            if (cfg.style == StatusBarStyle.FROSTED_LIGHT) Color.argb(45, 0, 0, 0)
            else Color.argb(48, 255, 255, 255)
        )

        runCatching { wm.updateViewLayout(root, params) }
        updateStatusBarVisibility(cfg)
    }

    private fun applyDockConfig() {
        val cfg = LauncherDockPrefs.load(this)
        val previewing = isPreviewActive()
        if (!cfg.enabled && !previewing) {
            dockRootContainer?.visibility = View.GONE
            return
        }

        ensureDockAttached()
        val wm = windowManager ?: return
        val root = dockRootContainer ?: return
        val params = dockLayoutParams ?: return
        val pill = dockPillView ?: return

        val screenWidth = readScreenSizePx().first
        val horizontalMarginPx = dpToPx(cfg.horizontalMarginDp)
        val targetWidth = (screenWidth - horizontalMarginPx * 2).coerceAtLeast(dpToPx(180))

        params.width = targetWidth
        params.height = dpToPx(cfg.heightDp)
        params.y = dpToPx(cfg.bottomOffsetDp)
        applyBlurParams(params, cfg.blurRadius)

        val radiusPx = dpToPx(cfg.cornerRadiusDp).toFloat()
        dockOutlineRadiusPx = radiusPx
        root.invalidateOutline()

        val gradientColors = LauncherDockPrefs.resolveGradientColors(this, cfg.style, cfg.opacityPercent)
        val strokeWidthPx = if (cfg.glassBorder) dpToPx(1).coerceAtLeast(1) else 0
        val strokeColor = if (cfg.glassBorder) LauncherDockPrefs.resolveBorderColor(cfg.style) else Color.TRANSPARENT

        pill.background = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            gradientColors
        ).apply {
            cornerRadius = radiusPx
            if (strokeWidthPx > 0) {
                setStroke(strokeWidthPx, strokeColor)
            }
        }

        runCatching { wm.updateViewLayout(root, params) }
        updateDockVisibility(cfg)
    }

    private fun updateDynamicVisibility() {
        updateStatusBarVisibility(StatusBarOverlayPrefs.load(this))
        updateDockVisibility(LauncherDockPrefs.load(this))
    }

    private fun updateStatusBarVisibility(cfg: StatusBarOverlayConfig) {
        val root = statusRootContainer ?: return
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

    private fun updateDockVisibility(cfg: LauncherDockConfig) {
        val root = dockRootContainer ?: return
        if (isPreviewActive()) {
            root.visibility = View.VISIBLE
            return
        }
        if (!cfg.enabled) {
            root.visibility = View.GONE
            return
        }
        val km = getSystemService(KEYGUARD_SERVICE) as? KeyguardManager
        if (km?.isKeyguardLocked == true) {
            root.visibility = View.GONE
            return
        }
        if (cfg.autoHideLandscape &&
            resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        ) {
            root.visibility = View.GONE
            return
        }
        if (hasImeOrLargeSystemShadeOpen()) {
            root.visibility = View.GONE
            return
        }
        if (cfg.homeScreenOnly && !isForegroundHomeLauncher()) {
            root.visibility = View.GONE
            return
        }
        root.visibility = View.VISIBLE
    }

    private fun isPreviewActive(): Boolean =
        dockPreviewUntilMs > SystemClock.elapsedRealtime()

    private fun isForegroundHomeLauncher(): Boolean {
        val pkg = lastForegroundPackage ?: return false
        val candidates = LauncherDockPrefs.getCandidateLauncherPackages(this)
        if (pkg !in candidates) return false

        val cls = lastForegroundClass.orEmpty()
        if (cls.contains("Setting", ignoreCase = true) ||
            cls.contains("Preference", ignoreCase = true) ||
            cls.contains("Wallpaper", ignoreCase = true) ||
            cls.contains("Theme", ignoreCase = true) ||
            cls.contains("About", ignoreCase = true)
        ) {
            return false
        }
        return true
    }

    private fun hasImeOrLargeSystemShadeOpen(): Boolean {
        val wins = runCatching { windows }.getOrNull() ?: return false
        if (wins.isEmpty()) return false
        val (screenW, screenH) = readScreenSizePx()
        val statusHeight = readStatusBarHeightPx()
        val rect = Rect()

        for (w in wins) {
            if (w.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD) {
                return true
            }
            if (w.type == AccessibilityWindowInfo.TYPE_SYSTEM) {
                w.getBoundsInScreen(rect)
                val coversShadeArea =
                    rect.height() > (statusHeight * 4) && rect.width() > (screenW * 0.5f)
                val fullHeightOverlay = rect.height() > (screenH * 0.35f) && rect.width() > (screenW * 0.5f)
                if (coversShadeArea && fullHeightOverlay) {
                    return true
                }
            }
        }
        return false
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

    private fun ensureStatusBarAttached() {
        if (statusRootContainer != null) return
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

        val params = createBaseOverlayParams(
            width = WindowManager.LayoutParams.MATCH_PARENT,
            height = readStatusBarHeightPx(),
            gravity = Gravity.TOP or Gravity.START
        )

        runCatching {
            wm.addView(container, params)
            statusRootContainer = container
            statusScrimView = scrim
            statusDividerView = divider
            statusLayoutParams = params
        }
    }

    private fun ensureDockAttached() {
        if (dockRootContainer != null) return
        val wm = windowManager ?: return

        val container = FrameLayout(this).apply {
            clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, dockOutlineRadiusPx)
                }
            }
        }
        val pill = View(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        container.addView(pill)

        val params = createBaseOverlayParams(
            width = readScreenSizePx().first,
            height = dpToPx(84),
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        )

        runCatching {
            wm.addView(container, params)
            dockRootContainer = container
            dockPillView = pill
            dockLayoutParams = params
        }
    }

    private fun createBaseOverlayParams(
        width: Int,
        height: Int,
        gravity: Int
    ): WindowManager.LayoutParams {
        return WindowManager.LayoutParams(
            width,
            height,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            this.gravity = gravity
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
    }

    private fun applyBlurParams(params: WindowManager.LayoutParams, blurRadius: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (blurRadius > 0) {
                params.flags = params.flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
                params.blurBehindRadius = blurRadius
            } else {
                params.flags = params.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND.inv()
                params.blurBehindRadius = 0
            }
        }
    }

    private fun detachAllOverlays() {
        val wm = windowManager
        if (wm != null) {
            statusRootContainer?.let { runCatching { wm.removeViewImmediate(it) } }
            dockRootContainer?.let { runCatching { wm.removeViewImmediate(it) } }
        }
        statusRootContainer = null
        statusScrimView = null
        statusDividerView = null
        statusLayoutParams = null

        dockRootContainer = null
        dockPillView = null
        dockLayoutParams = null
    }

    private fun readScreenSizePx(): Pair<Int, Int> {
        val wm = windowManager
        if (wm != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = wm.currentWindowMetrics.bounds
            return bounds.width() to bounds.height()
        }
        val dm = resources.displayMetrics
        return dm.widthPixels to dm.heightPixels
    }

    private fun readStatusBarHeightPx(): Int {
        val resId = resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (resId > 0) resources.getDimensionPixelSize(resId) else dpToPx(28)
    }

    private fun dpToPx(dp: Int): Int =
        (dp * resources.displayMetrics.density).roundToInt()

    companion object {
        private const val PKG_SYSTEMUI = "com.android.systemui"

        @Volatile
        private var instance: StatusBarOverlayService? = null

        fun isRunning(): Boolean = instance != null

        fun refreshIfRunning() {
            val svc = instance ?: return
            val target = svc.statusRootContainer ?: svc.dockRootContainer
            if (target != null) {
                target.post { svc.applyAllConfigs() }
            } else {
                svc.applyAllConfigs()
            }
        }

        fun previewDockTemporarily(durationMs: Long = 6000L): Boolean {
            val svc = instance ?: return false
            svc.mainHandler.post { svc.triggerDockPreview(durationMs) }
            return true
        }
    }
}
