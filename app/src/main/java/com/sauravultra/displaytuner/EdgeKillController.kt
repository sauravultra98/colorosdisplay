package com.sauravultra.displaytuner

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.SystemClock
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.widget.FrameLayout
import android.widget.TextView
import android.app.WallpaperManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.widget.ImageView
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.view.animation.LinearInterpolator
import android.widget.Toast
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Rootless Accessibility edge long-swipe to Force Stop foreground apps cleanly:
 * - Zero visible strip when idle (`Color.TRANSPARENT`).
 * - Dynamic WindowManager positioning per Left / Right / Both edge side + vertical % slice + dp width.
 * - Live Zone Flash (`1.5s`) while adjusting vertical slice or edge width sliders.
 * - Floating circular indicator near finger with progress arc -> `#E53935` red X when armed.
 * - Falls back smoothly to `GLOBAL_ACTION_BACK` when released early or short-swiped (`> 24dp`).
 * - Settings App Info `"Force stop" -> "OK"` auto-clicker with 3000ms safety timeout.
 */
class EdgeKillController(
    private val service: AccessibilityService,
    private val windowManager: WindowManager,
    private val foregroundPackageProvider: () -> String?
) {
    private val handler = Handler(Looper.getMainLooper())

    private var leftEdgeView: View? = null
    private var leftEdgeParams: WindowManager.LayoutParams? = null
    private var rightEdgeView: View? = null
    private var rightEdgeParams: WindowManager.LayoutParams? = null

    private var indicatorView: FloatingKillIndicatorView? = null
    private var indicatorParams: WindowManager.LayoutParams? = null

    private var isFlashingZones = false
    private val endFlashRunnable = Runnable { fadeOutZoneFlash() }

    // Active drag gesture state
    private var startRawX = 0f
    private var startRawY = 0f
    private var holdStarted = false
    private var isKillArmed = false
    private var activeConfig = GestureKillConfig()
    private var activeScreenW = 1080
    private var activeScreenH = 2400
    private var activeTouchView: View? = null
    private var downForegroundPkg: String? = null
    private var isKeyboardVisible: Boolean = false

    private val holdCompleteRunnable = Runnable {
        if (!holdStarted) return@Runnable
        isKillArmed = true
        activeTouchView?.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        indicatorView?.setArmed(true)
        AppLogger.log(service, "GESTURE", "Kill armed for pkg=$downForegroundPkg")
    }

    // Accessibility Force-Stop auto-clicker state
    @Volatile
    var isAutoKilling: Boolean = false
        private set
    private var killingTargetPackage: String? = null
    private var killingTargetLabel: String? = null
    private var forceStopClicked: Boolean = false
    private var forceStopSourceWindowId: Int = -1
    private val forceStopSourceBounds = Rect()
    private var dialogRetryCount: Int = 0
    private var maskView: FrameLayout? = null

    private val maskFailsafeRunnable = Runnable {
        AppLogger.log(service, "GESTURE", "Kill mask failsafe triggered")
        hideKillMask(0L)
        if (isAutoKilling) {
            resetAutoKillState()
        }
    }

    private val hideMaskRunnable = Runnable {
        val view = maskView ?: return@Runnable
        maskView = null
        awaitingHomeReveal = false
        view.animate().cancel()
        view.animate().alpha(0f).setDuration(90L).withEndAction {
            runCatching { windowManager.removeViewImmediate(view) }
        }.start()
    }

    private val autoKillTimeoutRunnable = Runnable {
        if (isAutoKilling) {
            AppLogger.log(service, "GESTURE", "Auto-kill timeout for $killingTargetPackage after ${SystemClock.uptimeMillis() - killStartedAt}ms")
            finishAutoKill(killed = false, goBack = false)
        }
    }

    /** Polls Settings every frame while a kill runs, so we never wait on slow accessibility events. */
    private val dialogFollowUpRunnable = object : Runnable {
        override fun run() {
            if (!isAutoKilling) return
            val root = runCatching { service.rootInActiveWindow }.getOrNull()
            val wins = runCatching { service.windows }.getOrNull()
            val settingsUp = root?.packageName?.toString() == PKG_SETTINGS ||
                wins?.any { w -> runCatching { w.root?.packageName?.toString() }.getOrNull() == PKG_SETTINGS } == true
            if (settingsUp) processSettingsNodes(root, wins)
            if (isAutoKilling) handler.postDelayed(this, POLL_MS)
        }
    }
    private var killStartedAt = 0L
    private var forceStopDisabledSince = 0L

    // Cached screenshot of the idle home screen: lets the kill cover appear instantly, with no
    // need to go home and wait for the launcher animation first.
    private var cachedHomeShot: Bitmap? = null
    private var cachedHomeShotAt = 0L
    private var homeShotScheduled = false
    private val captureHomeShotRunnable = Runnable { captureHomeShot() }

    @SuppressLint("NewApi")
    private fun captureHomeShot() {
        homeShotScheduled = false
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        if (isAutoKilling || maskView != null) return
        val pkg = runCatching { service.rootInActiveWindow?.packageName?.toString() }.getOrNull()
        if (pkg == null || pkg !in LauncherDockPrefs.getCandidateLauncherPackages(service)) return
        if (!LauncherDockPrefs.isHomeVisible(service)) return
        runCatching {
            service.takeScreenshot(
                android.view.Display.DEFAULT_DISPLAY,
                service.mainExecutor,
                object : AccessibilityService.TakeScreenshotCallback {
                    override fun onSuccess(result: AccessibilityService.ScreenshotResult) {
                        val bmp = runCatching {
                            Bitmap.wrapHardwareBuffer(result.hardwareBuffer, result.colorSpace)
                        }.getOrNull()
                        runCatching { result.hardwareBuffer.close() }
                        if (bmp != null && maskView == null && !isAutoKilling) {
                            cachedHomeShot = bmp
                            cachedHomeShotAt = SystemClock.uptimeMillis()
                        }
                    }

                    override fun onFailure(errorCode: Int) {}
                }
            )
        }
    }

    private fun maybeScheduleHomeShot(rootPkg: String?) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R || homeShotScheduled) return
        if (isAutoKilling || maskView != null || rootPkg == null) return
        if (SystemClock.uptimeMillis() - cachedHomeShotAt < HOME_SHOT_MIN_INTERVAL_MS) return
        if (rootPkg !in LauncherDockPrefs.getCandidateLauncherPackages(service)) return
        homeShotScheduled = true
        handler.postDelayed(captureHomeShotRunnable, 2500L) // well after any launcher animation
    }

    fun syncConfig(screenWidth: Int, screenHeight: Int) {
        activeScreenW = screenWidth.coerceAtLeast(320)
        activeScreenH = screenHeight.coerceAtLeast(480)
        val cfg = GestureKillPrefs.load(service)
        activeConfig = cfg

        val allowTouchZones = (cfg.enabled && !isKeyboardVisible) || isFlashingZones
        val showLeft = allowTouchZones &&
            (cfg.activeEdgeSide == GestureEdgeSide.LEFT || cfg.activeEdgeSide == GestureEdgeSide.BOTH)
        val showRight = allowTouchZones &&
            (cfg.activeEdgeSide == GestureEdgeSide.RIGHT || cfg.activeEdgeSide == GestureEdgeSide.BOTH)

        updateSingleEdge(isLeft = true, visible = showLeft, cfg = cfg)
        updateSingleEdge(isLeft = false, visible = showRight, cfg = cfg)
    }

    fun flashZones(durationMs: Long = 1500L, screenWidth: Int, screenHeight: Int) {
        handler.removeCallbacks(endFlashRunnable)
        isFlashingZones = true
        syncConfig(screenWidth, screenHeight)

        val flashDrawable = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(Color.argb(128, 56, 189, 248))
            setStroke(dpToPx(2), Color.argb(235, 125, 211, 252))
            cornerRadius = dpToPx(8).toFloat()
        }
        listOfNotNull(leftEdgeView, rightEdgeView).forEach { v ->
            v.animate().cancel()
            v.alpha = 1f
            v.background = flashDrawable.constantState?.newDrawable()?.mutate() ?: flashDrawable
        }
        handler.postDelayed(endFlashRunnable, durationMs)
    }

    private fun fadeOutZoneFlash() {
        val views = listOfNotNull(leftEdgeView, rightEdgeView)
        if (views.isEmpty()) {
            isFlashingZones = false
            return
        }
        views.forEach { v ->
            v.animate().alpha(0f).setDuration(220L).withEndAction {
                v.setBackgroundColor(Color.TRANSPARENT)
                v.alpha = 1f
                if (isFlashingZones) {
                    isFlashingZones = false
                    syncConfig(activeScreenW, activeScreenH)
                }
            }.start()
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun updateSingleEdge(isLeft: Boolean, visible: Boolean, cfg: GestureKillConfig) {
        var view = if (isLeft) leftEdgeView else rightEdgeView
        var params = if (isLeft) leftEdgeParams else rightEdgeParams

        if (!visible) {
            view?.visibility = View.GONE
            return
        }

        val widthPx = dpToPx(cfg.edgeWidthDp).coerceAtLeast(dpToPx(10))
        val topPx = (activeScreenH * (cfg.verticalTopPercent / 100f)).roundToInt().coerceIn(0, activeScreenH - dpToPx(48))
        val bottomPx = (activeScreenH * (cfg.verticalBottomPercent / 100f)).roundToInt()
            .coerceIn(topPx + dpToPx(32), activeScreenH)
        val heightPx = (bottomPx - topPx).coerceAtLeast(dpToPx(32))

        if (view == null || params == null) {
            val edge = View(service).apply {
                setBackgroundColor(Color.TRANSPARENT)
                addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && v.width > 0 && v.height > 0) {
                        v.systemGestureExclusionRects = listOf(Rect(0, 0, v.width, v.height))
                    }
                }
            }
            val lp = WindowManager.LayoutParams(
                widthPx,
                heightPx,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or if (isLeft) Gravity.START else Gravity.END
                x = 0
                y = topPx
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }
            edge.setOnTouchListener { v, event -> handleEdgeTouch(v, event, isLeft) }
            runCatching {
                windowManager.addView(edge, lp)
                if (isLeft) {
                    leftEdgeView = edge
                    leftEdgeParams = lp
                } else {
                    rightEdgeView = edge
                    rightEdgeParams = lp
                }
                view = edge
                params = lp
            }.onFailure {
                AppLogger.log(service, "GESTURE", "Failed to add edge view (left=$isLeft): ${it.message}")
            }
        }

        val attachedView = view ?: return
        val attachedLp = params ?: return
        attachedLp.width = widthPx
        attachedLp.height = heightPx
        attachedLp.y = topPx
        attachedLp.gravity = Gravity.TOP or if (isLeft) Gravity.START else Gravity.END
        attachedView.visibility = View.VISIBLE
        if (!isFlashingZones) {
            attachedView.setBackgroundColor(Color.TRANSPARENT)
        }
        runCatching { windowManager.updateViewLayout(attachedView, attachedLp) }
    }

    private fun handleEdgeTouch(v: View, event: MotionEvent, isLeft: Boolean): Boolean {
        val cfg = GestureKillPrefs.load(service)
        if (!cfg.enabled) return false

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                activeConfig = cfg
                activeTouchView = v
                startRawX = event.rawX
                startRawY = event.rawY
                holdStarted = false
                isKillArmed = false
                downForegroundPkg = foregroundPackageProvider()
                handler.removeCallbacks(holdCompleteRunnable)
                hideFloatingIndicator()
                touchTrail.clear()
                touchTrail += floatArrayOf(event.rawX, event.rawY)
                touchDownAt = SystemClock.uptimeMillis()
                verticalArmed = false
                ShizukuBridge.ensure(service) // warm up the instant force-stop path
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (touchTrail.size < 64) touchTrail += floatArrayOf(event.rawX, event.rawY)
                if (activeConfig.verticalKill != VerticalKillMode.OFF && !holdStarted) {
                    val dy = event.rawY - startRawY
                    val dx = abs(event.rawX - startRawX)
                    val needed = maxOf(dpToPx(72).toFloat(), activeScreenH * 0.08f)
                    val dirOk = when (activeConfig.verticalKill) {
                        VerticalKillMode.UP -> dy < 0
                        VerticalKillMode.DOWN -> dy > 0
                        else -> true
                    }
                    val vertical = dirOk && abs(dy) >= needed && abs(dy) > dx * 1.2f
                    if (vertical && !verticalArmed) {
                        verticalArmed = true
                        v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        showOrMoveFloatingIndicator(event.rawX, event.rawY, isLeft)
                        indicatorView?.setArmed(true)
                    } else if (!vertical && verticalArmed) {
                        verticalArmed = false
                        hideFloatingIndicator()
                    } else if (verticalArmed) {
                        showOrMoveFloatingIndicator(event.rawX, event.rawY, isLeft)
                    }
                    if (verticalArmed) return true
                }
                val dragDistance = abs(event.rawX - startRawX)
                val triggerThresholdPx = activeScreenW * (activeConfig.swipeTriggerPercent / 100f)

                if (dragDistance >= triggerThresholdPx) {
                    showOrMoveFloatingIndicator(event.rawX, event.rawY, isLeft)
                    if (!holdStarted) {
                        holdStarted = true
                        isKillArmed = false
                        indicatorView?.startCharging(activeConfig.holdDurationMs)
                        handler.removeCallbacks(holdCompleteRunnable)
                        handler.postDelayed(holdCompleteRunnable, activeConfig.holdDurationMs)
                    }
                } else {
                    if (holdStarted || isKillArmed) {
                        handler.removeCallbacks(holdCompleteRunnable)
                        holdStarted = false
                        isKillArmed = false
                        hideFloatingIndicator()
                    }
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                val armed = isKillArmed || verticalArmed
                verticalArmed = false
                val totalDrag = abs(event.rawX - startRawX)
                val vertDrag = abs(event.rawY - startRawY)
                val wasHolding = holdStarted
                touchTrail += floatArrayOf(event.rawX, event.rawY)
                cancelActiveTouchState()

                if (armed) {
                    val targetPkg = foregroundPackageProvider() ?: downForegroundPkg
                    handleArmedKillTrigger(targetPkg)
                } else if (wasHolding || (totalDrag > dpToPx(24) && totalDrag >= vertDrag)) {
                    service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
                } else {
                    // Not our gesture (tap, long-press or vertical scroll): hand it to the app below.
                    replayTouchToAppBelow(SystemClock.uptimeMillis() - touchDownAt)
                }
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                cancelActiveTouchState()
                return true
            }
        }
        return false
    }

    private val touchTrail = ArrayList<FloatArray>()
    private var touchDownAt = 0L
    private var passThroughActive = false
    private val restoreTouchableRunnable = Runnable { setEdgesTouchable(true) }

    /** Temporarily lets touches fall through the edge strips (so injected taps reach the app). */
    private fun setEdgesTouchable(touchable: Boolean) {
        passThroughActive = !touchable
        listOf(leftEdgeView to leftEdgeParams, rightEdgeView to rightEdgeParams).forEach { (v, lp) ->
            if (v == null || lp == null) return@forEach
            lp.flags = if (touchable) {
                lp.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
            } else {
                lp.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            }
            runCatching { windowManager.updateViewLayout(v, lp) }
        }
    }

    private fun replayTouchToAppBelow(heldMs: Long) {
        if (touchTrail.isEmpty()) return
        val pts = touchTrail.map { it.copyOf() }
        val first = pts.first()
        val last = pts.last()
        val moved = abs(last[0] - first[0]) > dpToPx(8) || abs(last[1] - first[1]) > dpToPx(8)
        val path = Path().apply {
            moveTo(first[0].coerceAtLeast(0f), first[1].coerceAtLeast(0f))
            if (moved) pts.drop(1).forEach { lineTo(it[0].coerceAtLeast(0f), it[1].coerceAtLeast(0f)) }
        }
        val duration = if (moved) heldMs.coerceIn(40L, 900L) else heldMs.coerceIn(30L, 1200L)
        setEdgesTouchable(false)
        handler.removeCallbacks(restoreTouchableRunnable)
        // Give WindowManager a frame to apply NOT_TOUCHABLE before injecting.
        handler.postDelayed({
            val ok = runCatching {
                val gesture = GestureDescription.Builder()
                    .addStroke(GestureDescription.StrokeDescription(path, 0L, duration))
                    .build()
                service.dispatchGesture(gesture, object : AccessibilityService.GestureResultCallback() {
                    override fun onCompleted(gestureDescription: GestureDescription?) {
                        handler.removeCallbacks(restoreTouchableRunnable)
                        handler.postDelayed(restoreTouchableRunnable, 40L)
                    }

                    override fun onCancelled(gestureDescription: GestureDescription?) {
                        handler.removeCallbacks(restoreTouchableRunnable)
                        handler.post(restoreTouchableRunnable)
                    }
                }, handler)
            }.getOrDefault(false)
            if (!ok) handler.post(restoreTouchableRunnable)
        }, 24L)
        handler.postDelayed(restoreTouchableRunnable, duration + 800L)
    }

    private var verticalArmed = false

    private fun cancelActiveTouchState() {
        handler.removeCallbacks(holdCompleteRunnable)
        holdStarted = false
        isKillArmed = false
        activeTouchView = null
        hideFloatingIndicator()
    }

    private fun ensureFloatingIndicatorAttached(): FloatingKillIndicatorView? {
        indicatorView?.let { return it }
        val sizePx = dpToPx(58)
        val view = FloatingKillIndicatorView(service).apply {
            visibility = View.GONE
        }
        val lp = WindowManager.LayoutParams(
            sizePx,
            sizePx,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = activeScreenW / 2
            y = activeScreenH / 2
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            }
        }
        runCatching {
            windowManager.addView(view, lp)
            indicatorView = view
            indicatorParams = lp
        }.onFailure {
            AppLogger.log(service, "GESTURE", "Failed to add indicator view: ${it.message}")
        }
        return indicatorView
    }

    private fun showOrMoveFloatingIndicator(rawX: Float, rawY: Float, startedFromLeft: Boolean) {
        val view = ensureFloatingIndicatorAttached() ?: return
        val lp = indicatorParams ?: return
        val sizePx = lp.width
        val xOffset = if (startedFromLeft) dpToPx(18) else -sizePx - dpToPx(18)
        val targetX = (rawX + xOffset).roundToInt().coerceIn(dpToPx(8), (activeScreenW - sizePx - dpToPx(8)).coerceAtLeast(dpToPx(8)))
        val targetY = (rawY - dpToPx(82)).roundToInt().coerceIn(dpToPx(32), (activeScreenH - sizePx - dpToPx(16)).coerceAtLeast(dpToPx(32)))
        lp.x = targetX
        lp.y = targetY
        if (view.visibility != View.VISIBLE) {
            view.visibility = View.VISIBLE
        }
        runCatching { windowManager.updateViewLayout(view, lp) }
    }

    private fun hideFloatingIndicator() {
        indicatorView?.stop()
        indicatorView?.visibility = View.GONE
    }

    private fun handleArmedKillTrigger(targetPkg: String?) {
        if (targetPkg.isNullOrBlank()) {
            AppLogger.log(service, "GESTURE", "Kill skipped: no active foreground package")
            return
        }
        val label = GestureKillPrefs.resolveAppLabel(service, targetPkg)
        if (GestureKillPrefs.isPackageExcluded(service, targetPkg)) {
            AppLogger.log(service, "GESTURE", "Skipped excluded/whitelisted app: $targetPkg ($label)")
            Toast.makeText(service, "$label is whitelisted", Toast.LENGTH_SHORT).show()
            return
        }
        startForceStopKill(targetPkg, label)
    }

    private fun startForceStopKill(targetPkg: String, targetLabel: String) {
        handler.removeCallbacks(autoKillTimeoutRunnable)
        handler.removeCallbacks(dialogFollowUpRunnable)
        isAutoKilling = true
        killingTargetPackage = targetPkg
        killingTargetLabel = targetLabel
        forceStopClicked = false
        forceStopSourceWindowId = -1
        forceStopSourceBounds.setEmpty()

        if (ShizukuBridge.ensure(service) != null) {
            // Instant: go home and force-stop through the Shizuku shell. No Settings, no cover.
            isAutoKilling = false
            killingTargetPackage = null
            val t0 = SystemClock.uptimeMillis()
            service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
            // Killing the app while ColorOS animates it back into its icon leaves the launcher
            // stuck on a frozen, blurred half-animation. Wait until the launcher is in front and
            // the animation has settled, then stop the app quietly in the background.
            waitForHomeThen(t0) {
                Thread {
                    val ok = ShizukuBridge.forceStop(service, targetPkg)
                    handler.post {
                        AppLogger.log(service, "GESTURE", "Shizuku force-stop $targetPkg ok=$ok after ${SystemClock.uptimeMillis() - t0}ms")
                        if (!ok) startSettingsForceStop(targetPkg, targetLabel)
                    }
                }.start()
            }
            return
        }
        startSettingsForceStop(targetPkg, targetLabel)
    }

    /** Runs [action] once the launcher is in front plus the close animation time (capped). */
    private fun waitForHomeThen(t0: Long, action: () -> Unit) {
        val launchers = LauncherDockPrefs.getCandidateLauncherPackages(service)
        var homeSeenAt = 0L
        val poll = object : Runnable {
            override fun run() {
                val now = SystemClock.uptimeMillis()
                if (homeSeenAt == 0L) {
                    val pkg = runCatching { service.rootInActiveWindow?.packageName?.toString() }.getOrNull()
                    if (pkg != null && pkg in launchers) homeSeenAt = now
                }
                val settled = homeSeenAt != 0L && now - homeSeenAt >= HOME_ANIM_SETTLE_MS
                if (settled || now - t0 >= HOME_WAIT_MAX_MS) action() else handler.postDelayed(this, 50L)
            }
        }
        handler.postDelayed(poll, 50L)
    }

    private fun startSettingsForceStop(targetPkg: String, targetLabel: String) {
        handler.removeCallbacks(autoKillTimeoutRunnable)
        handler.removeCallbacks(dialogFollowUpRunnable)
        isAutoKilling = true
        killingTargetPackage = targetPkg
        killingTargetLabel = targetLabel
        forceStopClicked = false
        forceStopSourceWindowId = -1
        forceStopSourceBounds.setEmpty()
        AppLogger.log(service, "GESTURE", "Launching Force Stop flow for $targetPkg ($targetLabel)")
        killStartedAt = SystemClock.uptimeMillis()
        forceStopDisabledSince = 0L
        handler.postDelayed(autoKillTimeoutRunnable, KILL_TIMEOUT_MS)
        handler.removeCallbacks(captureHomeShotRunnable)
        homeShotScheduled = false

        val cached = cachedHomeShot
        if (cached != null && SystemClock.uptimeMillis() - cachedHomeShotAt < HOME_SHOT_MAX_AGE_MS) {
            // Instant: cover with the recent home-screen image and start the force stop right away.
            showKillMask(targetLabel, cached)
            launchAppInfo(targetPkg)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            // Go home first, then freeze a screenshot of the real home screen over everything.
            // Settings opens and force-stops the app underneath it, so nothing blank is ever seen.
            service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
            handler.postDelayed({ snapshotHomeThenKill(targetPkg, targetLabel) }, HOME_SETTLE_MS)
        } else {
            showKillMask(targetLabel, null)
            launchAppInfo(targetPkg)
        }
    }

    @SuppressLint("NewApi")
    private fun snapshotHomeThenKill(targetPkg: String, targetLabel: String) {
        if (!isAutoKilling || killingTargetPackage != targetPkg) return
        val proceed: (Bitmap?) -> Unit = { shot ->
            if (isAutoKilling && killingTargetPackage == targetPkg) {
                showKillMask(targetLabel, shot)
                launchAppInfo(targetPkg)
            }
        }
        runCatching {
            service.takeScreenshot(
                android.view.Display.DEFAULT_DISPLAY,
                service.mainExecutor,
                object : AccessibilityService.TakeScreenshotCallback {
                    override fun onSuccess(result: AccessibilityService.ScreenshotResult) {
                        val bmp = runCatching {
                            Bitmap.wrapHardwareBuffer(result.hardwareBuffer, result.colorSpace)
                        }.getOrNull()
                        runCatching { result.hardwareBuffer.close() }
                        proceed(bmp)
                    }

                    override fun onFailure(errorCode: Int) {
                        AppLogger.log(service, "GESTURE", "Home snapshot failed ($errorCode), using wallpaper cover")
                        proceed(null)
                    }
                }
            )
        }.onFailure { proceed(null) }
    }

    private fun launchAppInfo(targetPkg: String) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$targetPkg")).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_NO_ANIMATION or
                    Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
            )
        }
        val noAnimOpts = ActivityOptions.makeCustomAnimation(service, 0, 0).toBundle()
        handler.removeCallbacks(dialogFollowUpRunnable)
        handler.postDelayed(dialogFollowUpRunnable, POLL_MS)
        runCatching { service.startActivity(intent, noAnimOpts) }.onFailure { err ->
            AppLogger.log(service, "GESTURE", "Failed to open App Info for $targetPkg: ${err.message}")
            hideKillMask(0L)
            resetAutoKillState()
        }
    }

    // Backdrop for the kill mask: a downscaled copy of the home wallpaper, so the force-stop
    // flow looks like an instant jump to the home screen instead of a black screen.
    @Volatile private var maskBackdrop: Bitmap? = null
    private var awaitingHomeReveal = false
    @Volatile private var backdropLoading = false

    init {
        refreshMaskBackdrop()
    }

    private fun refreshMaskBackdrop() {
        if (backdropLoading) return
        backdropLoading = true
        Thread {
            val bmp = runCatching { loadHomeBackdrop() }.getOrNull()
            if (bmp != null) maskBackdrop = bmp
            backdropLoading = false
        }.apply { priority = Thread.MIN_PRIORITY }.start()
    }

    private fun loadHomeBackdrop(): Bitmap? {
        val dm = service.resources.displayMetrics
        val w = (dm.widthPixels / 2).coerceAtLeast(1)
        val h = (dm.heightPixels / 2).coerceAtLeast(1)
        val wm = WallpaperManager.getInstance(service)
        if (wm.wallpaperInfo != null) {
            // Live wallpaper (e.g. our dock wallpaper) - use the photo it draws, if any.
            WallpaperBlurRenderer.loadScaledWallpaperBitmap(service, w, h)?.let { return it }
        }
        @Suppress("MissingPermission")
        val d = runCatching { wm.drawable }.getOrNull() ?: return null
        val iw = d.intrinsicWidth.takeIf { it > 0 } ?: w
        val ih = d.intrinsicHeight.takeIf { it > 0 } ?: h
        val scale = maxOf(w.toFloat() / iw, h.toFloat() / ih)
        val dw = (iw * scale).roundToInt()
        val dh = (ih * scale).roundToInt()
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val left = (w - dw) / 2
        val top = (h - dh) / 2
        d.setBounds(left, top, left + dw, top + dh)
        d.draw(c)
        return out
    }

    private fun fallbackBackdrop(): GradientDrawable {
        val colors = runCatching {
            WallpaperManager.getInstance(service).getWallpaperColors(WallpaperManager.FLAG_SYSTEM)
        }.getOrNull()
        val a = colors?.primaryColor?.toArgb() ?: Color.parseColor("#2B3A4A")
        val b = colors?.secondaryColor?.toArgb() ?: colors?.tertiaryColor?.toArgb() ?: Color.parseColor("#151B22")
        return GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(a, b))
    }

    private fun showKillMask(appLabel: String, homeShot: Bitmap?) {
        handler.removeCallbacks(hideMaskRunnable)
        handler.removeCallbacks(maskFailsafeRunnable)
        maskView?.let { existing ->
            existing.animate().cancel()
            existing.alpha = 1f
        }
        if (maskView == null) {
            val d = service.resources.displayMetrics.density
            val container = FrameLayout(service).apply {
                val bmp = homeShot ?: maskBackdrop
                if (homeShot != null) {
                    // Exact copy of the home screen: pixel-for-pixel, no label.
                    addView(
                        ImageView(service).apply {
                            scaleType = ImageView.ScaleType.FIT_XY
                            setImageBitmap(homeShot)
                        },
                        FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.MATCH_PARENT,
                            FrameLayout.LayoutParams.MATCH_PARENT
                        )
                    )
                } else if (bmp != null && !bmp.isRecycled) {
                    addView(
                        ImageView(service).apply {
                            scaleType = ImageView.ScaleType.CENTER_CROP
                            setImageBitmap(bmp)
                        },
                        FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.MATCH_PARENT,
                            FrameLayout.LayoutParams.MATCH_PARENT
                        )
                    )
                } else {
                    background = fallbackBackdrop()
                }
                val pill = TextView(service).apply {
                    text = "Closing $appLabel"
                    setTextColor(Color.WHITE)
                    textSize = 13f
                    setPadding((18 * d).toInt(), (9 * d).toInt(), (18 * d).toInt(), (9 * d).toInt())
                    background = GradientDrawable().apply {
                        setColor(Color.parseColor("#99000000"))
                        cornerRadius = 22f * d
                    }
                }
                if (homeShot == null) addView(
                    pill,
                    FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.WRAP_CONTENT,
                        FrameLayout.LayoutParams.WRAP_CONTENT,
                        Gravity.CENTER_HORIZONTAL or Gravity.BOTTOM
                    ).apply { bottomMargin = (120 * d).toInt() }
                )
            }
            val lp = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
            ).apply {
                windowAnimations = 0
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    fitInsetsTypes = 0
                    layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }
            runCatching {
                windowManager.addView(container, lp)
                maskView = container
            }
        }
        handler.postDelayed(maskFailsafeRunnable, KILL_TIMEOUT_MS + 400L)
    }

    private fun hideKillMask(delayMs: Long) {
        handler.removeCallbacks(maskFailsafeRunnable)
        handler.removeCallbacks(hideMaskRunnable)
        if (delayMs <= 0L) {
            hideMaskRunnable.run()
        } else {
            handler.postDelayed(hideMaskRunnable, delayMs)
        }
    }

    fun onAccessibilityEvent(root: AccessibilityNodeInfo?, windows: List<AccessibilityWindowInfo>?) {
        val imeVisible = windows?.any { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD } == true
        if (imeVisible != isKeyboardVisible) {
            isKeyboardVisible = imeVisible
            syncConfig(activeScreenW, activeScreenH)
        }
        if (awaitingHomeReveal && maskView != null) {
            val pkg = root?.packageName?.toString()
            if (pkg != null && pkg in LauncherDockPrefs.getCandidateLauncherPackages(service)) {
                // Launcher is back in front: reveal almost immediately instead of waiting the full delay.
                awaitingHomeReveal = false
                hideKillMask(70L)
            }
        }
        if (!isAutoKilling) {
            maybeScheduleHomeShot(root?.packageName?.toString())
            return
        }
        val activePkg = root?.packageName?.toString()
        val hasSettingsWindow = activePkg == PKG_SETTINGS ||
            windows?.any { w -> runCatching { w.root?.packageName?.toString() }.getOrNull() == PKG_SETTINGS } == true
        if (!hasSettingsWindow) return
        processSettingsNodes(root, windows)
    }

    private fun processSettingsNodes(
        activeRoot: AccessibilityNodeInfo?,
        windows: List<AccessibilityWindowInfo>?
    ) {
        if (!isAutoKilling) return

        val candidateRoots = ArrayList<Pair<Int, AccessibilityNodeInfo>>()
        windows?.forEach { win ->
            val r = runCatching { win.root }.getOrNull() ?: return@forEach
            val rPkg = r.packageName?.toString()
            if (rPkg == PKG_SETTINGS || win.type == AccessibilityWindowInfo.TYPE_APPLICATION) {
                candidateRoots += win.id to r
            }
        }
        if (activeRoot != null && candidateRoots.none { it.second == activeRoot }) {
            candidateRoots += (activeRoot.windowId) to activeRoot
        }

        if (!forceStopClicked) {
            val forceNode = findForceStopNode(candidateRoots)
            if (forceNode != null) {
                val (winId, node) = forceNode
                val target = findClickableOrSelf(node)
                if (!target.isEnabled) {
                    val now = SystemClock.uptimeMillis()
                    if (forceStopDisabledSince == 0L) forceStopDisabledSince = now
                    if (now - forceStopDisabledSince < 700L) return // may still be loading
                    AppLogger.log(service, "GESTURE", "Force stop button disabled for $killingTargetPackage (already stopped)")
                    finishAutoKill(killed = false, goBack = false)
                    return
                }
                forceStopSourceWindowId = winId
                target.getBoundsInScreen(forceStopSourceBounds)
                forceStopClicked = true
                dialogRetryCount = 0
                target.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                AppLogger.log(service, "GESTURE", "Clicked Force stop after ${SystemClock.uptimeMillis() - killStartedAt}ms")
            }
            return
        }

        // Step 2: Confirm dialog ("OK" / "Force stop" / android:id/button1)
        val confirmNode = findConfirmDialogButton(candidateRoots)
        if (confirmNode != null && confirmNode.isEnabled) {
            handler.removeCallbacks(dialogFollowUpRunnable)
            confirmNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            AppLogger.log(service, "GESTURE", "Confirmed -> killed $killingTargetPackage in ${SystemClock.uptimeMillis() - killStartedAt}ms")
            finishAutoKill(killed = true, goBack = false)
        }
    }

    private fun finishAutoKill(killed: Boolean, goBack: Boolean) {
        val label = killingTargetLabel ?: killingTargetPackage ?: "App"
        resetAutoKillState()
        handler.postDelayed({ refreshMaskBackdrop() }, 1500L)
        if (goBack) {
            service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
            hideKillMask(MASK_REVEAL_DELAY_MS)
        } else {
            // Killed or gave up: either way leave Settings and hand the real home screen back fast.
            service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
            awaitingHomeReveal = true
            hideKillMask(MASK_REVEAL_DELAY_MS)
            if (killed) AppLogger.log(service, "GESTURE", "Killed $label")
        }
    }

    private fun resetAutoKillState() {
        handler.removeCallbacks(autoKillTimeoutRunnable)
        handler.removeCallbacks(dialogFollowUpRunnable)
        isAutoKilling = false
        killingTargetPackage = null
        killingTargetLabel = null
        forceStopClicked = false
        dialogRetryCount = 0
        forceStopSourceWindowId = -1
        forceStopSourceBounds.setEmpty()
    }

    private fun findForceStopNode(roots: List<Pair<Int, AccessibilityNodeInfo>>): Pair<Int, AccessibilityNodeInfo>? {
        val viewIds = listOf(
            "com.android.settings:id/right_button",
            "com.android.settings:id/middle_button",
            "com.android.settings:id/button2",
            "com.android.settings:id/force_stop_button"
        )
        for ((winId, root) in roots) {
            for (id in viewIds) {
                val found = runCatching { root.findAccessibilityNodeInfosByViewId(id) }.getOrNull().orEmpty()
                for (n in found) {
                    val text = n.text?.toString().orEmpty()
                    val desc = n.contentDescription?.toString().orEmpty()
                    if (text.contains("force", ignoreCase = true) || desc.contains("force", ignoreCase = true) || id != "com.android.settings:id/right_button") {
                        return winId to n
                    }
                }
            }
            for (query in listOf("Force stop", "Force Stop")) {
                val found = runCatching { root.findAccessibilityNodeInfosByText(query) }.getOrNull().orEmpty()
                for (n in found) {
                    val txt = n.text?.toString()?.trim().orEmpty()
                    if (txt.equals("Force stop", ignoreCase = true) || txt.contains("Force stop", ignoreCase = true)) {
                        return winId to n
                    }
                }
            }
        }
        return null
    }

    private fun findConfirmDialogButton(roots: List<Pair<Int, AccessibilityNodeInfo>>): AccessibilityNodeInfo? {
        for ((_, root) in roots) {
            for (id in listOf("android:id/button1", "com.android.settings:id/button1")) {
                val byId = runCatching { root.findAccessibilityNodeInfosByViewId(id) }.getOrNull().orEmpty()
                for (n in byId) {
                    val target = findClickableOrSelf(n)
                    if (target.isEnabled && target.isClickable) return target
                }
            }
        }
        val bounds = Rect()
        for ((winId, root) in roots) {
            for (query in listOf("OK", "Force stop", "Force Stop")) {
                val found = runCatching { root.findAccessibilityNodeInfosByText(query) }.getOrNull().orEmpty()
                for (n in found) {
                    val txt = n.text?.toString()?.trim().orEmpty()
                    val isOk = txt.equals("OK", ignoreCase = true)
                    val isForce = txt.equals("Force stop", ignoreCase = true)
                    if (!isOk && !isForce) continue

                    val target = findClickableOrSelf(n)
                    if (!target.isEnabled || !target.isClickable) continue

                    if (isForce && winId == forceStopSourceWindowId) {
                        target.getBoundsInScreen(bounds)
                        if (bounds == forceStopSourceBounds) continue
                    }
                    return target
                }
            }
        }
        return null
    }

    private fun findClickableOrSelf(node: AccessibilityNodeInfo): AccessibilityNodeInfo {
        var cur: AccessibilityNodeInfo? = node
        var depth = 0
        while (cur != null && depth < 3) {
            if (cur.isClickable) return cur
            cur = cur.parent
            depth++
        }
        return node
    }

    fun detach() {
        handler.removeCallbacks(endFlashRunnable)
        handler.removeCallbacks(holdCompleteRunnable)
        handler.removeCallbacks(restoreTouchableRunnable)
        handler.removeCallbacks(captureHomeShotRunnable)
        resetAutoKillState()
        listOfNotNull(leftEdgeView, rightEdgeView, indicatorView).forEach { v ->
            runCatching { windowManager.removeViewImmediate(v) }
        }
        leftEdgeView = null
        leftEdgeParams = null
        rightEdgeView = null
        rightEdgeParams = null
        indicatorView?.stop()
        indicatorView = null
        indicatorParams = null
    }

    private fun dpToPx(dp: Int): Int =
        (dp * service.resources.displayMetrics.density).roundToInt()

    private class FloatingKillIndicatorView(context: Context) : View(context) {
        private var progress = 0f
        private var armed = false
        private var animator: ValueAnimator? = null

        private val circlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
        }
        private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        private val crossPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            color = Color.WHITE
        }
        private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        private val arcBounds = RectF()

        fun startCharging(durationMs: Long) {
            armed = false
            progress = 0f
            animator?.cancel()
            animator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = durationMs.coerceAtLeast(100L)
                interpolator = LinearInterpolator()
                addUpdateListener { anim ->
                    progress = anim.animatedValue as Float
                    invalidate()
                }
                start()
            }
            invalidate()
        }

        fun setArmed(isArmed: Boolean) {
            armed = isArmed
            if (isArmed) {
                progress = 1f
                animator?.cancel()
            }
            invalidate()
        }

        fun stop() {
            animator?.cancel()
            animator = null
            armed = false
            progress = 0f
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val d = resources.displayMetrics.density
            val cx = width / 2f
            val cy = height / 2f
            val radius = (minOf(width, height) / 2f) - 4f * d
            if (radius <= 0f) return

            circlePaint.color = if (armed) Color.parseColor("#E53935") else Color.argb(215, 16, 22, 34)
            canvas.drawCircle(cx, cy, radius, circlePaint)

            borderPaint.strokeWidth = 1.4f * d
            borderPaint.color = if (armed) Color.argb(220, 255, 255, 255) else Color.argb(95, 255, 255, 255)
            canvas.drawCircle(cx, cy, radius, borderPaint)

            val pad = 6f * d
            arcBounds.set(cx - radius + pad, cy - radius + pad, cx + radius - pad, cy + radius - pad)
            arcPaint.strokeWidth = 4f * d
            arcPaint.color = if (armed) Color.WHITE else ThemePaletteManager.resolvePrimaryAccentColor(context)
            canvas.drawArc(arcBounds, -90f, 360f * progress, false, arcPaint)

            if (armed) {
                val crossR = 7.5f * d
                crossPaint.strokeWidth = 2.6f * d
                canvas.drawLine(cx - crossR, cy - crossR, cx + crossR, cy + crossR, crossPaint)
                canvas.drawLine(cx - crossR, cy + crossR, cx + crossR, cy - crossR, crossPaint)
            } else {
                dotPaint.color = Color.WHITE
                canvas.drawCircle(cx, cy, 4f * d, dotPaint)
            }
        }
    }

    companion object {
        private const val PKG_SETTINGS = "com.android.settings"
        /** Time for the launcher's go-home animation to finish before the screenshot. */
        private const val HOME_SETTLE_MS = 300L
        private const val POLL_MS = 24L
        private const val HOME_ANIM_SETTLE_MS = 900L
        private const val HOME_WAIT_MAX_MS = 2000L
        private const val KILL_TIMEOUT_MS = 3000L
        private const val HOME_SHOT_MIN_INTERVAL_MS = 30_000L
        private const val HOME_SHOT_MAX_AGE_MS = 120_000L
        /** Keep the frozen home cover briefly after force stop while the launcher settles. */
        private const val MASK_REVEAL_DELAY_MS = 180L
    }
}
