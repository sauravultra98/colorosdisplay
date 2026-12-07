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

    // Foreground app tracking (ignoring transient/self-overlay events)
    private var lastForegroundPackage: String? = null
    private var lastForegroundClass: String? = null
    private var dockPreviewUntilMs: Long = 0L
    private var lastDockDecisionLog: String? = null
    private var lastStatusDecisionLog: String? = null

    private val endPreviewRunnable = Runnable {
        dockPreviewUntilMs = 0L
        AppLogger.log(this, "DOCK", "Preview timer ended")
        applyDockConfig()
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        val blurOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { windowManager?.isCrossWindowBlurEnabled }.getOrNull()
        } else {
            null
        }
        AppLogger.log(
            this,
            "ACC",
            "Service connected | launcher=${LauncherDockPrefs.resolveDefaultLauncherPackage(this)} | crossWindowBlur=$blurOk"
        )
        applyAllConfigs()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val pkg = event.packageName?.toString()
            val cls = event.className?.toString().orEmpty()
            val isOurNonActivityOverlay = (pkg == packageName) && !cls.contains("Activity", ignoreCase = true)
            val isTransientSystem = pkg.isNullOrBlank() ||
                pkg == PKG_SYSTEMUI ||
                pkg == "android" ||
                cls == "android.widget.Toast" ||
                cls.contains("PopupWindow", ignoreCase = true) ||
                cls.contains("InputMethod", ignoreCase = true)

            if (!isOurNonActivityOverlay && !isTransientSystem) {
                if (pkg != lastForegroundPackage || cls != lastForegroundClass) {
                    AppLogger.log(this, "ACC", "WindowState: pkg=$pkg cls=$cls")
                }
                lastForegroundPackage = pkg
                lastForegroundClass = cls
            } else if (pkg == packageName && !cls.contains("Activity", ignoreCase = true)) {
                AppLogger.log(this, "ACC", "Ignored self-overlay WindowState: cls=$cls")
            }
        }
        updateDynamicVisibility()
    }

    override fun onInterrupt() {
        AppLogger.log(this, "ACC", "Service interrupted")
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        AppLogger.log(this, "ACC", "Configuration changed: orientation=${newConfig.orientation}")
        applyAllConfigs()
    }

    override fun onDestroy() {
        mainHandler.removeCallbacks(endPreviewRunnable)
        AppLogger.log(this, "ACC", "Service destroyed")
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
        AppLogger.log(this, "DOCK", "Preview triggered for ${durationMs}ms")
        applyDockConfig()
        mainHandler.postDelayed(endPreviewRunnable, durationMs + 50L)
    }

    private fun applyStatusBarConfig() {
        val cfg = StatusBarOverlayPrefs.load(this)
        if (!cfg.enabled) {
            statusRootContainer?.visibility = View.GONE
            logStatusDecision("HIDDEN: disabled")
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
            .onFailure { AppLogger.log(this, "SB", "updateViewLayout failed: ${it.message}") }
        updateStatusBarVisibility(cfg)
    }

    private fun applyDockConfig() {
        val cfg = LauncherDockPrefs.load(this)
        val previewing = isPreviewActive()
        if (!cfg.enabled && !previewing) {
            dockRootContainer?.visibility = View.GONE
            logDockDecision("HIDDEN: disabled")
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
            .onFailure { AppLogger.log(this, "DOCK", "updateViewLayout failed: ${it.message}") }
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
            logStatusDecision("HIDDEN: disabled")
            return
        }
        if (cfg.autoHideLandscape &&
            resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        ) {
            root.visibility = View.GONE
            logStatusDecision("HIDDEN: landscape")
            return
        }
        if (cfg.autoHideFullscreen && isFullscreenImmersiveActive()) {
            root.visibility = View.GONE
            logStatusDecision("HIDDEN: fullscreen")
            return
        }
        root.visibility = View.VISIBLE
        logStatusDecision("VISIBLE: h=${statusLayoutParams?.height}px blur=${cfg.blurRadius}px")
    }

    private fun updateDockVisibility(cfg: LauncherDockConfig) {
        val root = dockRootContainer ?: return
        if (isPreviewActive()) {
            root.visibility = View.VISIBLE
            logDockDecision("VISIBLE: previewActive (${dockLayoutParams?.width}x${dockLayoutParams?.height} y=${dockLayoutParams?.y})")
            return
        }
        if (!cfg.enabled) {
            root.visibility = View.GONE
            logDockDecision("HIDDEN: disabled")
            return
        }
        val km = getSystemService(KEYGUARD_SERVICE) as? KeyguardManager
        if (km?.isKeyguardLocked == true) {
            root.visibility = View.GONE
            logDockDecision("HIDDEN: keyguardLocked")
            return
        }
        if (cfg.autoHideLandscape &&
            resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        ) {
            root.visibility = View.GONE
            logDockDecision("HIDDEN: landscape")
            return
        }
        val blockingOverlayReason = findBlockingSystemWindowReason()
        if (blockingOverlayReason != null) {
            root.visibility = View.GONE
            logDockDecision("HIDDEN: $blockingOverlayReason")
            return
        }
        if (cfg.homeScreenOnly) {
            val nonHomeReason = checkHomeLauncherReason()
            if (nonHomeReason != null) {
                root.visibility = View.GONE
                logDockDecision("HIDDEN: $nonHomeReason")
                return
            }
        }
        root.visibility = View.VISIBLE
        logDockDecision(
            "VISIBLE: pkg=$lastForegroundPackage cls=$lastForegroundClass size=${dockLayoutParams?.width}x${dockLayoutParams?.height} y=${dockLayoutParams?.y} blur=${cfg.blurRadius}"
        )
    }

    private fun isPreviewActive(): Boolean =
        dockPreviewUntilMs > SystemClock.elapsedRealtime()

    private fun checkHomeLauncherReason(): String? {
        val pkg = lastForegroundPackage ?: return "noForegroundPkgYet"
        val candidates = LauncherDockPrefs.getCandidateLauncherPackages(this)
        if (pkg !in candidates) {
            return "notLauncher(pkg=$pkg,cls=$lastForegroundClass)"
        }
        val cls = lastForegroundClass.orEmpty()
        if (cls.contains("Setting", ignoreCase = true) ||
            cls.contains("Preference", ignoreCase = true) ||
            cls.contains("Wallpaper", ignoreCase = true) ||
            cls.contains("Theme", ignoreCase = true) ||
            cls.contains("About", ignoreCase = true)
        ) {
            return "launcherSubscreen(cls=$cls)"
        }
        return null
    }

    private fun findBlockingSystemWindowReason(): String? {
        val wins = runCatching { windows }.getOrNull() ?: return null
        if (wins.isEmpty()) return null
        val (screenW, screenH) = readScreenSizePx()
        val rect = Rect()

        for (w in wins) {
            if (w.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD) {
                w.getBoundsInScreen(rect)
                if (rect.height() > dpToPx(80)) {
                    return "IME(${rect.width()}x${rect.height()})"
                }
            }
            if (w.type == AccessibilityWindowInfo.TYPE_SYSTEM) {
                w.getBoundsInScreen(rect)
                val fullWidth = rect.width() > (screenW * 0.5f)
                val tallOverlay = rect.height() > (screenH * 0.35f)
                // Only block when the system window (shade/control center/power dialog) is actually focused/active
                if (fullWidth && tallOverlay && (w.isActive || w.isFocused)) {
                    return "SystemShade(active=${w.isActive},focused=${w.isFocused},${rect.width()}x${rect.height()},title=${w.title})"
                }
            }
        }
        return null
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

        val container = FrameLayout(this).apply {
            visibility = View.GONE
        }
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
            AppLogger.log(this, "SB", "StatusBar overlay view attached")
        }.onFailure {
            AppLogger.log(this, "SB", "addView failed: ${it.message}")
        }
    }

    private fun ensureDockAttached() {
        if (dockRootContainer != null) return
        val wm = windowManager ?: return

        val container = FrameLayout(this).apply {
            visibility = View.GONE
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
            AppLogger.log(this, "DOCK", "Dock overlay view attached")
        }.onFailure {
            AppLogger.log(this, "DOCK", "addView failed: ${it.message}")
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

    private fun buildDebugSnapshot(): String {
        val winsText = runCatching {
            val rect = Rect()
            windows.joinToString("\n") { w ->
                w.getBoundsInScreen(rect)
                "  win type=${w.type} active=${w.isActive} focused=${w.isFocused} bounds=$rect title=${w.title}"
            }
        }.getOrElse { "  windows_error=${it.message}" }

        return buildString {
            appendLine("lastForegroundPkg=$lastForegroundPackage, lastForegroundCls=$lastForegroundClass")
            appendLine("lastDockState=${lastDockDecisionLog ?: "none"}")
            appendLine("lastStatusState=${lastStatusDecisionLog ?: "none"}")
            appendLine("dockAttached=${dockRootContainer != null}, dockVis=${dockRootContainer?.visibility}")
            appendLine("statusAttached=${statusRootContainer != null}, statusVis=${statusRootContainer?.visibility}")
            appendLine("Windows:")
            append(winsText.ifBlank { "  (none)" })
        }
    }

    private fun logDockDecision(msg: String) {
        if (msg != lastDockDecisionLog) {
            lastDockDecisionLog = msg
            AppLogger.log(this, "DOCK", msg)
        }
    }

    private fun logStatusDecision(msg: String) {
        if (msg != lastStatusDecisionLog) {
            lastStatusDecisionLog = msg
            AppLogger.log(this, "SB", msg)
        }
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

        fun debugSnapshot(): String = instance?.buildDebugSnapshot().orEmpty()
    }
}
