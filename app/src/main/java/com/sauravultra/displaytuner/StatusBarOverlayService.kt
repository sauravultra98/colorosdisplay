package com.sauravultra.displaytuner

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Outline
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.Drawable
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
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.widget.FrameLayout
import kotlin.math.roundToInt

class StatusBarOverlayService : AccessibilityService() {

    private var windowManager: WindowManager? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    // Status Bar Overlay Views
    private var statusRootContainer: FrameLayout? = null
    private var statusScrimView: View? = null
    private var statusBlurView: View? = null
    private var statusBlurDrawable: Drawable? = null
    private var statusDividerView: View? = null
    private var statusLayoutParams: WindowManager.LayoutParams? = null
    private var statusBottomRadiusPx: Float = 0f

    // Home Screen Blur Dock Overlay Views (used only when DockRenderMode.OVERLAY is selected)
    private var dockRootContainer: FrameLayout? = null
    private var dockBlurView: View? = null
    private var dockGlassBgView: View? = null
    private var dockLayoutParams: WindowManager.LayoutParams? = null
    private var dockOutlineRadiusPx: Float = 0f
    private var dockBlurDrawable: Drawable? = null
    private var backgroundBlurDrawableSupported: Boolean? = null

    private var lastForegroundPackage: String? = null
    private var lastForegroundClass: String? = null
    private var lastDrawerOpenSticky: Boolean = false
    private var dockPreviewUntilMs: Long = 0L
    private var lastDockDecisionLog: String? = null
    private var lastStatusDecisionLog: String? = null
    private var lastHierarchySampleLog: String? = null
    private var edgeKillController: EdgeKillController? = null

    private val endPreviewRunnable = Runnable {
        dockPreviewUntilMs = 0L
        AppLogger.log(this, "DOCK", "Preview timer ended")
        applyDockConfig()
    }

    // OnePlus/ColorOS launchers briefly report stale active-window data during home transitions.
    // Debounce only ambiguous launcher handoffs; real apps, drawers, Recents, IME and shade hide now.
    private val transientDockHideRunnable = Runnable {
        updateDockVisibility(LauncherDockPrefs.load(this), allowTransientHide = true)
    }

    private var dockLaunchHideUntilMs = 0L
    private var noisyUpdatePending = false
    private val noisyUpdateRunnable = Runnable {
        noisyUpdatePending = false
        edgeKillController?.onAccessibilityEvent(
            runCatching { rootInActiveWindow }.getOrNull(),
            runCatching { windows }.getOrNull()
        )
        updateDynamicVisibility()
    }
    /** Only rely on "no dock icons" once we've actually seen this launcher expose its dock icons. */
    private var dockIconsSeen = false
    private val dockWatchdogRunnable = Runnable { updateDynamicVisibility() }
    private val launchHideEndRunnable = Runnable { updateDynamicVisibility() }

    private fun cancelTransientDockHide() {
        mainHandler.removeCallbacks(transientDockHideRunnable)
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching { org.lsposed.hiddenapibypass.HiddenApiBypass.addHiddenApiExemptions("L") }
                .onFailure { AppLogger.log(this, "BLUR", "Hidden API exemption failed: ${it.message}") }
        }
        instance = this
        val wm = getSystemService(WINDOW_SERVICE) as WindowManager
        windowManager = wm
        edgeKillController = EdgeKillController(this, wm) { resolveActiveForegroundPackage() }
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
        if (event?.eventType == AccessibilityEvent.TYPE_VIEW_CLICKED) {
            val clickPkg = event.packageName?.toString()
            if (clickPkg != null && clickPkg in LauncherDockPrefs.getCandidateLauncherPackages(this)) {
                // A tap on the home screen usually launches an app: hide the dock right away so it
                // never shows over the app-open animation. Re-checked once the launch settles.
                dockLaunchHideUntilMs = SystemClock.elapsedRealtime() + LAUNCH_HIDE_MS
                dockRootContainer?.visibility = View.GONE
                mainHandler.removeCallbacks(launchHideEndRunnable)
                mainHandler.postDelayed(launchHideEndRunnable, LAUNCH_HIDE_MS + 30L)
            }
            return
        }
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
                if (pkg !in LauncherDockPrefs.getCandidateLauncherPackages(this)) {
                    lastDrawerOpenSticky = false
                }
                if (!pkg.isNullOrBlank() && GestureKillPrefs.shouldAutoDisableForPackage(this, pkg)) {
                    val label = GestureKillPrefs.resolveAppLabel(this, pkg)
                    AppLogger.log(this, "UPI", "Auto-disabling AccessibilityService for $pkg ($label)")
                    android.widget.Toast.makeText(
                        this,
                        "Accessibility auto-disabled for $label",
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                    disableSelf()
                    return
                }
            }
        }
        val noisy = event?.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED ||
            event?.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED
        val killing = edgeKillController?.isAutoKilling == true
        if (noisy && !killing) {
            // Content/scroll events arrive dozens of times a second while the launcher animates.
            // Every check reads the launcher's UI over IPC (served on its main thread), so batch
            // them: at most one check per NOISY_EVENT_BATCH_MS. This keeps the launcher smooth.
            if (!noisyUpdatePending) {
                noisyUpdatePending = true
                mainHandler.postDelayed(noisyUpdateRunnable, NOISY_EVENT_BATCH_MS)
            }
            return
        }
        edgeKillController?.onAccessibilityEvent(
            runCatching { rootInActiveWindow }.getOrNull(),
            runCatching { windows }.getOrNull()
        )
        if (GestureKillPrefs.isAutoDisableOnUpiEnabled(this)) {
            val activePkg = runCatching { rootInActiveWindow?.packageName?.toString() }.getOrNull()
            val matchedPkg = when {
                GestureKillPrefs.shouldAutoDisableForPackage(this, activePkg) -> activePkg
                else -> runCatching { windows }.getOrNull()
                    ?.firstOrNull { w ->
                        w.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION &&
                            GestureKillPrefs.shouldAutoDisableForPackage(
                                this,
                                runCatching { w.root?.packageName?.toString() }.getOrNull()
                            )
                    }
                    ?.let { runCatching { it.root?.packageName?.toString() }.getOrNull() }
            }
            if (!matchedPkg.isNullOrBlank()) {
                val label = GestureKillPrefs.resolveAppLabel(this, matchedPkg)
                AppLogger.log(this, "UPI", "Auto-disabling AccessibilityService (window) for $matchedPkg ($label)")
                android.widget.Toast.makeText(
                    this,
                    "Accessibility auto-disabled for $label",
                    android.widget.Toast.LENGTH_SHORT
                ).show()
                disableSelf()
                return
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

    private var wallpaperAutoApplier: WallpaperAutoApplier? = null

    override fun onDestroy() {
        wallpaperAutoApplier?.stop("service destroyed")
        mainHandler.removeCallbacks(launchHideEndRunnable)
        mainHandler.removeCallbacks(dockWatchdogRunnable)
        mainHandler.removeCallbacks(noisyUpdateRunnable)
        mainHandler.removeCallbacks(endPreviewRunnable)
        mainHandler.removeCallbacks(launchHideEndRunnable)
        cancelTransientDockHide()
        AppLogger.log(this, "ACC", "Service destroyed")
        if (instance === this) instance = null
        detachAllOverlays()
        edgeKillController = null
        super.onDestroy()
    }

    fun applyAllConfigs() {
        applyStatusBarConfig()
        applyDockConfig()
        val (w, h) = readScreenSizePx()
        edgeKillController?.syncConfig(w, h)
    }

    private fun resolveActiveForegroundPackage(): String? {
        val winPkg = runCatching {
            val wins = windows
            val focused = wins.lastOrNull { w ->
                w.type == AccessibilityWindowInfo.TYPE_APPLICATION &&
                    (w.isActive || w.isFocused) &&
                    runCatching { w.root?.packageName?.toString() }.getOrNull() != packageName
            }
            focused?.root?.packageName?.toString()
        }.getOrNull()
        if (!winPkg.isNullOrBlank()) return winPkg

        val rootPkg = runCatching { rootInActiveWindow?.packageName?.toString() }.getOrNull()
        if (!rootPkg.isNullOrBlank() && rootPkg != packageName) return rootPkg

        return lastForegroundPackage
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
        applyWindowBlurParams(params, cfg.blurRadius)
        statusBlurView?.let { bv ->
            applyStatusRegionBlur(bv, cfg.blurRadius)
            bv.post { applyStatusRegionBlur(bv, cfg.blurRadius) }
        }

        val bottomRadiusPx = dpToPx(cfg.bottomCornerRadiusDp).toFloat()
        statusBottomRadiusPx = bottomRadiusPx
        root.invalidateOutline()

        val alpha = ((cfg.opacityPercent / 100f) * 255f).roundToInt().coerceIn(0, 240)
        val baseColor = StatusBarOverlayPrefs.resolveBaseColor(this, cfg.style)
        val radii = floatArrayOf(0f, 0f, 0f, 0f, bottomRadiusPx, bottomRadiusPx, bottomRadiusPx, bottomRadiusPx)

        val bgDrawable = when (cfg.style) {
            StatusBarStyle.COLOROS_GLASS -> {
                val topAlpha = (alpha + 14).coerceIn(0, 240)
                val botAlpha = (alpha * 0.78f).roundToInt().coerceIn(0, 235)
                GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM,
                    intArrayOf(
                        Color.argb(topAlpha, 84, 90, 104),
                        Color.argb(botAlpha, 38, 44, 56)
                    )
                )
            }
            StatusBarStyle.GRADIENT_FADE -> {
                val bottomAlpha = (alpha * 0.45f).roundToInt().coerceIn(0, 240)
                GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM,
                    intArrayOf(
                        Color.argb(alpha, Color.red(baseColor), Color.green(baseColor), Color.blue(baseColor)),
                        Color.argb(bottomAlpha, Color.red(baseColor), Color.green(baseColor), Color.blue(baseColor))
                    )
                )
            }
            else -> GradientDrawable().apply {
                setColor(Color.argb(alpha, Color.red(baseColor), Color.green(baseColor), Color.blue(baseColor)))
            }
        }.apply {
            cornerRadii = radii
        }
        val rim = StatusBarOverlayPrefs.buildRimDrawable(cfg, bottomRadiusPx, resources.displayMetrics.density)
        scrim.background = if (rim != null) android.graphics.drawable.LayerDrawable(arrayOf(bgDrawable, rim)) else bgDrawable

        divider.visibility = if (cfg.bottomDivider) View.VISIBLE else View.GONE
        divider.setBackgroundColor(
            when (cfg.style) {
                StatusBarStyle.FROSTED_LIGHT -> Color.argb(45, 0, 0, 0)
                StatusBarStyle.COLOROS_GLASS -> Color.argb(66, 255, 255, 255)
                else -> Color.argb(48, 255, 255, 255)
            }
        )
        val dividerLp = (divider.layoutParams as? FrameLayout.LayoutParams)
        if (dividerLp != null) {
            val inset = (bottomRadiusPx * 0.65f).roundToInt()
            dividerLp.leftMargin = inset
            dividerLp.rightMargin = inset
            divider.layoutParams = dividerLp
        }

        runCatching { wm.updateViewLayout(root, params) }
            .onFailure { AppLogger.log(this, "SB", "updateViewLayout failed: ${it.message}") }
        updateStatusBarVisibility(cfg)
    }

    private fun applyDockConfig() {
        val cfg = LauncherDockPrefs.load(this)
        val previewing = isPreviewActive()
        // Only attach/show Accessibility Overlay when OVERLAY mode is active (or previewing)
        if ((!cfg.enabled || cfg.renderMode != DockRenderMode.OVERLAY) && !previewing) {
            dockRootContainer?.visibility = View.GONE
            logDockDecision(
                if (!cfg.enabled) "HIDDEN: disabled" else "HIDDEN: wallpaperModeActive"
            )
            return
        }

        ensureDockAttached()
        val wm = windowManager ?: return
        val root = dockRootContainer ?: return
        val params = dockLayoutParams ?: return
        val glassBg = dockGlassBgView ?: return
        val blurView = dockBlurView ?: return

        val screenWidth = readScreenSizePx().first
        val horizontalMarginPx = dpToPx(cfg.horizontalMarginDp)
        val targetWidth = (screenWidth - horizontalMarginPx * 2)
            .coerceIn(dpToPx(72), screenWidth + dpToPx(120))

        params.width = targetWidth
        params.height = dpToPx(cfg.heightDp).coerceAtLeast(dpToPx(20))
        params.y = dpToPx(cfg.bottomOffsetDp)
        params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE

        val radiusPx = dpToPx(cfg.cornerRadiusDp).toFloat()
        dockOutlineRadiusPx = radiusPx
        root.invalidateOutline()

        val blurActive = applyDockBlurDrawable(blurView, cfg, radiusPx)
        if (blurActive) {
            applyWindowBlurParams(params, 0)
        } else {
            applyWindowBlurParams(params, cfg.blurRadius)
        }

        val effectiveOpacity = if (blurActive) (cfg.opacityPercent * 0.55f).roundToInt() else cfg.opacityPercent
        val gradientColors = LauncherDockPrefs.resolveGradientColors(this, cfg.style, effectiveOpacity)
        val strokeWidthPx = LauncherDockPrefs.borderWidthPx(cfg, resources.displayMetrics.density)
        val strokeColor = if (cfg.glassBorder) LauncherDockPrefs.resolveBorderColor(cfg) else Color.TRANSPARENT

        glassBg.background = GradientDrawable(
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
        blurView.post {
            if (applyDockBlurDrawable(blurView, cfg, radiusPx)) {
                applyWindowBlurParams(params, 0)
                runCatching { wm.updateViewLayout(root, params) }
            }
        }
        updateDockVisibility(cfg)
    }

    private fun applyDockBlurDrawable(
        blurView: View,
        cfg: LauncherDockConfig,
        radiusPx: Float
    ): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || cfg.blurRadius <= 0) {
            blurView.background = null
            dockBlurDrawable = null
            return false
        }
        if (backgroundBlurDrawableSupported == false) {
            return false
        }

        val result = runCatching {
            val viewRootImpl = View::class.java.getMethod("getViewRootImpl").invoke(blurView)
                ?: return@runCatching false

            val drawable = dockBlurDrawable ?: run {
                val created = viewRootImpl.javaClass
                    .getMethod("createBackgroundBlurDrawable")
                    .invoke(viewRootImpl) as? Drawable
                    ?: error("createBackgroundBlurDrawable returned null")
                dockBlurDrawable = created
                blurView.background = created
                created
            }

            val cls = drawable.javaClass
            cls.getMethod("setBlurRadius", Int::class.javaPrimitiveType).invoke(drawable, cfg.blurRadius)
            cls.getMethod("setCornerRadius", Float::class.javaPrimitiveType).invoke(drawable, radiusPx)
            val tint = LauncherDockPrefs.resolveBlurTintColor(this, cfg.style, cfg.opacityPercent)
            cls.getMethod("setColor", Int::class.javaPrimitiveType).invoke(drawable, tint)
            drawable.invalidateSelf()
            true
        }

        return result.fold(
            onSuccess = { ok ->
                if (ok && backgroundBlurDrawableSupported != true) {
                    backgroundBlurDrawableSupported = true
                    AppLogger.log(this, "BLUR", "BackgroundBlurDrawable ACTIVE (radius=${cfg.blurRadius}px)")
                }
                ok
            },
            onFailure = { err ->
                if (backgroundBlurDrawableSupported == null) {
                    backgroundBlurDrawableSupported = false
                    AppLogger.log(
                        this,
                        "BLUR",
                        "BackgroundBlurDrawable unavailable (${err.cause?.message ?: err.message}); dock uses tint only"
                    )
                }
                false
            }
        )
    }

    private fun updateDynamicVisibility() {
        updateStatusBarVisibility(StatusBarOverlayPrefs.load(this))
        val dockConfig = LauncherDockPrefs.load(this)
        if (dockConfig.homeScreenOnly) {
            val homeVisible = checkStrictHomeScreenOnlyReason(dockConfig) == null
            if (LauncherDockPrefs.setHomeVisible(this, homeVisible)) {
                AppLogger.log(this, "WALLPAPER", "Launcher visibility changed: $homeVisible")
                DockWallpaperService.refreshIfRunning()
            }
        } else if (LauncherDockPrefs.setHomeVisible(this, true)) {
            DockWallpaperService.refreshIfRunning()
        }
        updateDockVisibility(dockConfig)
        // Behind-icons (wallpaper) dock: keep re-checking while it's shown, same as the overlay.
        if (dockConfig.enabled && dockConfig.homeScreenOnly &&
            dockConfig.renderMode == DockRenderMode.WALLPAPER && LauncherDockPrefs.isHomeVisible(this)
        ) {
            mainHandler.removeCallbacks(dockWatchdogRunnable)
            mainHandler.postDelayed(dockWatchdogRunnable, DOCK_WATCHDOG_MS)
        }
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
        logStatusDecision("VISIBLE: h=${statusLayoutParams?.height}px blur=${cfg.blurRadius}px r=${cfg.bottomCornerRadiusDp}dp")
    }

    private fun updateDockVisibility(
        cfg: LauncherDockConfig,
        allowTransientHide: Boolean = false
    ) {
        val root = dockRootContainer ?: return
        if (isPreviewActive()) {
            cancelTransientDockHide()
            root.visibility = View.VISIBLE
            logDockDecision("VISIBLE: previewActive (${dockLayoutParams?.width}x${dockLayoutParams?.height} y=${dockLayoutParams?.y})")
            return
        }
        if (!cfg.enabled || cfg.renderMode != DockRenderMode.OVERLAY) {
            cancelTransientDockHide()
            root.visibility = View.GONE
            logDockDecision(if (!cfg.enabled) "HIDDEN: disabled" else "HIDDEN: wallpaperModeActive")
            return
        }
        val km = getSystemService(KEYGUARD_SERVICE) as? KeyguardManager
        if (km?.isKeyguardLocked == true) {
            cancelTransientDockHide()
            root.visibility = View.GONE
            logDockDecision("HIDDEN: keyguardLocked")
            return
        }
        if (cfg.autoHideLandscape &&
            resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        ) {
            cancelTransientDockHide()
            root.visibility = View.GONE
            logDockDecision("HIDDEN: landscape")
            return
        }
        val blockingOverlayReason = findBlockingSystemWindowReason()
        if (blockingOverlayReason != null) {
            cancelTransientDockHide()
            root.visibility = View.GONE
            logDockDecision("HIDDEN: $blockingOverlayReason")
            return
        }
        if (cfg.homeScreenOnly && dockLaunchHideUntilMs > SystemClock.elapsedRealtime()) {
            cancelTransientDockHide()
            root.visibility = View.GONE
            logDockDecision("HIDDEN: appLaunching")
            return
        }
        if (cfg.homeScreenOnly) {
            val nonHomeReason = checkStrictHomeScreenOnlyReason(cfg)
            if (nonHomeReason != null) {
                val fgPkg = lastForegroundPackage
                val realAppInFront = !fgPkg.isNullOrBlank() &&
                    fgPkg != packageName &&
                    fgPkg !in LauncherDockPrefs.getCandidateLauncherPackages(this)
                val isTransientLauncherHandoff = !realAppInFront && (
                    nonHomeReason.startsWith("noFocusedFullLauncherWindow") ||
                        nonHomeReason.startsWith("activeRootNotLauncher"))
                if (isTransientLauncherHandoff && !allowTransientHide) {
                    mainHandler.removeCallbacks(transientDockHideRunnable)
                    mainHandler.postDelayed(transientDockHideRunnable, TRANSIENT_DOCK_HIDE_DELAY_MS)
                    logDockDecision("HOLD: launcherWindowHandoff ($nonHomeReason)")
                    return
                }
                cancelTransientDockHide()
                root.visibility = View.GONE
                logDockDecision("HIDDEN: $nonHomeReason")
                return
            }
        }
        cancelTransientDockHide()
        root.visibility = View.VISIBLE
        if (cfg.homeScreenOnly) {
            // Some apps open without sending a window event; re-check while the dock is up so it
            // never stays on top of an app until the next random event.
            mainHandler.removeCallbacks(dockWatchdogRunnable)
            mainHandler.postDelayed(dockWatchdogRunnable, DOCK_WATCHDOG_MS)
        }
        logDockDecision(
            "VISIBLE: strictHome size=${dockLayoutParams?.width}x${dockLayoutParams?.height} y=${dockLayoutParams?.y} blur=${cfg.blurRadius}"
        )
    }

    private fun isPreviewActive(): Boolean =
        dockPreviewUntilMs > SystemClock.elapsedRealtime()

    /**
     * Positive-proof strict Home Screen check:
     * Requires an ACTIVE or FOCUSED TYPE_APPLICATION window belonging directly to the Home Launcher,
     * with NO non-launcher active window, NO launcher subscreen/drawer/recents/folder/edit mode.
     */
    private fun checkStrictHomeScreenOnlyReason(cfg: LauncherDockConfig): String? {
        val candidates = LauncherDockPrefs.getCandidateLauncherPackages(this)
        val wins = runCatching { windows }.getOrNull().orEmpty()
        val (screenW, screenH) = readScreenSizePx()
        val rect = Rect()

        // Any active/focused non-launcher app window immediately hides dock
        for (w in wins) {
            if (w.type == AccessibilityWindowInfo.TYPE_APPLICATION && (w.isActive || w.isFocused)) {
                val pkg = runCatching { w.root?.packageName?.toString() }.getOrNull()
                if (!pkg.isNullOrBlank() && pkg !in candidates) {
                    lastDrawerOpenSticky = false
                    return "activeOtherApp(pkg=$pkg)"
                }
            }
        }

        // Must positively find an active/focused Launcher TYPE_APPLICATION window covering full screen
        val activeLauncherWin = wins.firstOrNull { w ->
            w.type == AccessibilityWindowInfo.TYPE_APPLICATION &&
                (w.isActive || w.isFocused) &&
                run {
                    val pkg = runCatching { w.root?.packageName?.toString() }.getOrNull()
                    w.getBoundsInScreen(rect)
                    pkg in candidates && rect.width() > (screenW * 0.85f) && rect.height() > (screenH * 0.85f)
                }
        }
        if (activeLauncherWin == null) {
            val rootPkg = runCatching { rootInActiveWindow?.packageName?.toString() }.getOrNull()
            return "noFocusedFullLauncherWindow(rootPkg=$rootPkg)"
        }
        // Windows are listed top-most first: a large window from another app above the launcher
        // (ColorOS Shelf, a feed, a floating panel) means the dock row isn't what's on screen.
        for (w in wins) {
            if (w === activeLauncherWin) break
            if (w.type != AccessibilityWindowInfo.TYPE_APPLICATION) continue
            val pkg = runCatching { w.root?.packageName?.toString() }.getOrNull() ?: continue
            if (pkg == packageName || pkg in candidates) continue
            w.getBoundsInScreen(rect)
            if (rect.width() > screenW * 0.6f && rect.height() > screenH * 0.35f) {
                return "overLauncherPanel(pkg=$pkg)"
            }
        }

        val activeRootPkg = runCatching { rootInActiveWindow?.packageName?.toString() }.getOrNull()
        if (activeRootPkg != null && activeRootPkg !in candidates) {
            lastDrawerOpenSticky = false
            return "activeRootNotLauncher(pkg=$activeRootPkg)"
        }

        if (cfg.hideInAppDrawer) {
            val subscreenReason = detectLauncherDrawerOrOverlay(candidates)
            if (subscreenReason != null) {
                lastDrawerOpenSticky = true
                return subscreenReason
            }
        }
        return null
    }

    private fun detectLauncherDrawerOrOverlay(candidates: Set<String>): String? {
        val root = runCatching { rootInActiveWindow }.getOrNull()
            ?: return if (lastDrawerOpenSticky) "appDrawerSticky(nullRoot)" else null

        val rootPkg = root.packageName?.toString()
        if (rootPkg != null && rootPkg !in candidates) {
            lastDrawerOpenSticky = false
            return "notRootLauncher(rootPkg=$rootPkg)"
        }

        val (screenW, screenH) = readScreenSizePx()
        val rect = Rect()

        // Check ColorOS App Drawer top tabs ("All" + "Categories") & Recents ("Close all" / "Clear all")
        val hasAllTab = hasVisibleTextInBounds(root, "All", 0, (screenH * 0.35f).toInt())
        val hasCatTab = hasVisibleTextInBounds(root, "Categories", 0, (screenH * 0.35f).toInt())
        if (hasAllTab && hasCatTab) {
            return "appDrawerTabs(All+Categories)"
        }
        if (hasVisibleTextInBounds(root, "Close all", (screenH * 0.65f).toInt(), screenH) ||
            hasVisibleTextInBounds(root, "Clear all", (screenH * 0.65f).toInt(), screenH)
        ) {
            return "recentsOverview"
        }

        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var visited = 0
        var hint: String? = null
        // Where our dock glass sits (bottom-anchored), widened a bit: dock icons live in here.
        val dockCfg = LauncherDockPrefs.load(this)
        val dockBottom = screenH - dpToPx(dockCfg.bottomOffsetDp) + dpToPx(12)
        val dockTop = dockBottom - dpToPx(dockCfg.heightDp) - dpToPx(24)
        var dockIcons = 0
        val sampleIds = mutableListOf<String>()

        while (queue.isNotEmpty() && visited < 420) {
            val node = queue.removeFirst()
            visited++
            val isRootNode = (node === root)

            if (node.isVisibleToUser) {
                node.getBoundsInScreen(rect)
                val visibleOnScreen = rect.width() > 0 && rect.height() > 0 &&
                    rect.bottom > 0 && rect.top < screenH &&
                    rect.right > 0 && rect.left < screenW

                if (visibleOnScreen) {
                    val resId = node.viewIdResourceName?.substringAfterLast('/').orEmpty()
                    val clsName = node.className?.toString()?.substringAfterLast('.').orEmpty()

                    val cy = rect.centerY()
                    if (cy in dockTop..dockBottom &&
                        rect.height() in dpToPx(28)..dpToPx(120) && rect.width() in dpToPx(28)..dpToPx(140) &&
                        (node.isClickable || !node.contentDescription.isNullOrBlank() || !node.text.isNullOrBlank())
                    ) {
                        dockIcons++
                    }

                    if (sampleIds.size < 10 && resId.isNotEmpty()) {
                        sampleIds += "$resId(${rect.top}..${rect.bottom})"
                    }

                    if (resId.isNotEmpty()) {
                        val lowerId = resId.lowercase()
                        val matchesSubsurface = lowerId.contains("all_apps") ||
                            lowerId.contains("app_drawer") ||
                            lowerId.contains("apps_list") ||
                            lowerId.contains("az_index") ||
                            lowerId.contains("alphabet") ||
                            lowerId.contains("fast_scroll") ||
                            lowerId.contains("category_tab") ||
                            lowerId.contains("drawer_search") ||
                            lowerId.contains("global_search") ||
                            lowerId.contains("overview") ||
                            lowerId.contains("recents") ||
                            lowerId.contains("task_view") ||
                            lowerId.contains("folder_content")

                        if (matchesSubsurface && rect.height() > dpToPx(48) && rect.top < screenH - dpToPx(64)) {
                            hint = "launcherSubsurfaceId($resId)"
                            break
                        }
                    }

                    if (node.isScrollable &&
                        (clsName.contains("RecyclerView") || clsName.contains("GridView") || clsName.contains("ListView")) &&
                        rect.height() > (screenH * 0.42f) &&
                        rect.width() > (screenW * 0.60f)
                    ) {
                        hint = "appDrawerList($clsName ${rect.width()}x${rect.height()})"
                        break
                    }
                }
            }

            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.addLast(it) }
            }
            if (!isRootNode && Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                @Suppress("DEPRECATION")
                runCatching { node.recycle() }
            }
        }

        while (queue.isNotEmpty()) {
            val rem = queue.removeFirst()
            if (rem !== root && Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                @Suppress("DEPRECATION")
                runCatching { rem.recycle() }
            }
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            @Suppress("DEPRECATION")
            runCatching { root.recycle() }
        }

        if (hint == null) {
            lastDrawerOpenSticky = false
            if (dockIcons > 0) {
                dockIconsSeen = true
            } else if (dockIconsSeen) {
                // Dock icons have moved away (Shelf pulled down, widget/edit screen, etc.).
                hint = "noDockIcons"
            }
        }

        val sampleJoined = sampleIds.joinToString(", ")
        if (sampleJoined.isNotEmpty() && sampleJoined != lastHierarchySampleLog) {
            lastHierarchySampleLog = sampleJoined
            AppLogger.log(this, "LAUNCHER_UI", "hint=${hint ?: "home"} | ids=[$sampleJoined]")
        }
        return hint
    }

    private fun hasVisibleTextInBounds(
        root: AccessibilityNodeInfo,
        text: String,
        minTop: Int,
        maxTop: Int
    ): Boolean {
        val rect = Rect()
        return runCatching {
            root.findAccessibilityNodeInfosByText(text).any { node ->
                node.isVisibleToUser && run {
                    node.getBoundsInScreen(rect)
                    rect.top in minTop..maxTop && rect.height() > 0
                }
            }
        }.getOrDefault(false)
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
                val tallOverlay = rect.height() > (screenH * 0.25f)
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
            clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    val r = statusBottomRadiusPx
                    if (r > 0f) {
                        outline.setRoundRect(0, -r.roundToInt(), view.width, view.height, r)
                    } else {
                        outline.setRect(0, 0, view.width, view.height)
                    }
                }
            }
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
        val statusBlur = View(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        container.addView(statusBlur)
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
            statusBlurView = statusBlur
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
        val blurView = View(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        val glassBg = View(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        container.addView(blurView)
        container.addView(glassBg)

        container.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                val cfg = LauncherDockPrefs.load(this@StatusBarOverlayService)
                val radiusPx = dpToPx(cfg.cornerRadiusDp).toFloat()
                if (applyDockBlurDrawable(blurView, cfg, radiusPx)) {
                    dockLayoutParams?.let { lp ->
                        applyWindowBlurParams(lp, 0)
                        runCatching { wm.updateViewLayout(container, lp) }
                    }
                }
            }

            override fun onViewDetachedFromWindow(v: View) {
                dockBlurDrawable = null
            }
        })

        val params = createBaseOverlayParams(
            width = readScreenSizePx().first,
            height = dpToPx(84),
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        )

        runCatching {
            wm.addView(container, params)
            dockRootContainer = container
            dockBlurView = blurView
            dockGlassBgView = glassBg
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

    /**
     * FLAG_BLUR_BEHIND blurs the WHOLE screen behind an overlay, not just its bounds, which
     * made the home screen look blurred. Overlays now only use BackgroundBlurDrawable, which
     * blurs exactly the dock / status-bar shape; this just clears any old blur-behind flag.
     */
    @Suppress("UNUSED_PARAMETER")
    private fun applyWindowBlurParams(params: WindowManager.LayoutParams, blurRadius: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            params.flags = params.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND.inv()
            params.blurBehindRadius = 0
        }
    }

    /** Region-only blur for the status bar overlay (same mechanism as the dock). */
    private fun applyStatusRegionBlur(blurView: View, radius: Int) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || radius <= 0 || backgroundBlurDrawableSupported == false) {
            blurView.background = null
            statusBlurDrawable = null
            return
        }
        runCatching {
            val viewRootImpl = View::class.java.getMethod("getViewRootImpl").invoke(blurView) ?: return
            val drawable = statusBlurDrawable ?: (viewRootImpl.javaClass
                .getMethod("createBackgroundBlurDrawable")
                .invoke(viewRootImpl) as Drawable).also {
                statusBlurDrawable = it
                blurView.background = it
            }
            drawable.javaClass.getMethod("setBlurRadius", Int::class.javaPrimitiveType).invoke(drawable, radius)
            drawable.invalidateSelf()
        }.onFailure { AppLogger.log(this, "BLUR", "Status bar blur unavailable: ${it.cause?.message ?: it.message}") }
    }

    private fun detachAllOverlays() {
        edgeKillController?.detach()
        val wm = windowManager
        if (wm != null) {
            statusRootContainer?.let { runCatching { wm.removeViewImmediate(it) } }
            dockRootContainer?.let { runCatching { wm.removeViewImmediate(it) } }
        }
        statusRootContainer = null
        statusBlurView = null
        statusBlurDrawable = null
        statusScrimView = null
        statusDividerView = null
        statusLayoutParams = null

        dockRootContainer = null
        dockBlurView = null
        dockGlassBgView = null
        dockBlurDrawable = null
        dockLayoutParams = null
    }

    private fun buildDebugSnapshot(): String {
        val winsText = runCatching {
            val rect = Rect()
            windows.joinToString("\n") { w ->
                w.getBoundsInScreen(rect)
                val wPkg = runCatching { w.root?.packageName }.getOrNull()
                "  win type=${w.type} pkg=$wPkg active=${w.isActive} focused=${w.isFocused} bounds=$rect title=${w.title}"
            }
        }.getOrElse { "  windows_error=${it.message}" }

        return buildString {
            appendLine("wallpaperActive=${DockWallpaperService.isActive()}, lastForegroundPkg=$lastForegroundPackage, lastForegroundCls=$lastForegroundClass")
            appendLine("lastDrawerOpenSticky=$lastDrawerOpenSticky, bgBlurDrawableSupported=$backgroundBlurDrawableSupported, autoKilling=${edgeKillController?.isAutoKilling == true}")
            appendLine("lastDockState=${lastDockDecisionLog ?: "none"}")
            appendLine("lastStatusState=${lastStatusDecisionLog ?: "none"}")
            appendLine("lastLauncherSample=${lastHierarchySampleLog ?: "none"}")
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
        private const val TRANSIENT_DOCK_HIDE_DELAY_MS = 180L
        private const val LAUNCH_HIDE_MS = 650L
        private const val DOCK_WATCHDOG_MS = 900L
        private const val NOISY_EVENT_BATCH_MS = 220L

        @Volatile
        private var instance: StatusBarOverlayService? = null

        fun isRunning(): Boolean = instance != null

        fun refreshIfRunning() {
            val svc = instance ?: return
            svc.mainHandler.post { svc.applyAllConfigs() }
        }

        fun flashEdgeGestureZones(durationMs: Long = 1500L): Boolean {
            val svc = instance ?: return false
            svc.mainHandler.post {
                val (w, h) = svc.readScreenSizePx()
                svc.edgeKillController?.flashZones(durationMs, w, h)
            }
            return true
        }

        fun previewDockTemporarily(durationMs: Long = 6000L): Boolean {
            val svc = instance ?: return false
            svc.mainHandler.post { svc.triggerDockPreview(durationMs) }
            return true
        }

        fun debugSnapshot(): String = instance?.buildDebugSnapshot().orEmpty()

        /** Auto-drive the ColorOS wallpaper picker (Effects → Scroll on, Enlarge off → Apply → Home + lock). */
        fun startWallpaperAutoApply(): Boolean {
            val svc = instance ?: return false
            svc.mainHandler.post {
                val a = svc.wallpaperAutoApplier ?: WallpaperAutoApplier(svc).also { svc.wallpaperAutoApplier = it }
                a.start()
            }
            return true
        }
    }
}