package com.sauravultra.displaytuner

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.accessibilityservice.GestureDescription
import android.graphics.Bitmap
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo

/**
 * Drives the ColorOS 16 wallpaper picker after "Apply to home + lock (auto)":
 *  1. "Choose where to apply this wallpaper" → Lock screen and Home screen
 *  2. On each page (Lock screen / Home screen): Effects → "Enlarge wallpaper" OFF, "Wallpaper scrolling" ON
 *     (Lock page has Enlarge, Home page has Scrolling, so it visits both pages)
 *  3. Apply
 *
 * ColorOS doesn't report the switches' on/off state, so the state is read from a screenshot
 * (blue switch = on). Labels and actions go to App logs under WALLPAPER_AUTO.
 */
class WallpaperAutoApplier(private val service: AccessibilityService) {

    private enum class Step { OPEN_FX, FX, CLOSE_FX, SWIPE, APPLY, TARGET, DONE }

    private val handler = Handler(Looper.getMainLooper())
    private var step = Step.DONE
    private var startedAt = 0L
    private var stepAt = 0L
    private var lastTapAt = 0L
    private var lastLoggedSig = ""
    private var savedFlags: Int? = null

    private var preChoiceDone = false
    private var chooserTapped = false
    private var fxTries = 0
    private var swipes = 0
    private var applyTaps = 0
    private var closePhase = 0
    private var scrollDone = false
    private var enlargeDone = false
    private var scrollTaps = 0
    private var enlargeTaps = 0
    private var pageForSwipe = ""

    // screenshot used to read switch colours
    private var shot: Bitmap? = null
    private var shotAt = 0L
    private var shotPending = false
    private var shotFailures = 0
    private var swipeUps = 0

    val isActive: Boolean get() = step != Step.DONE

    private val poll = object : Runnable {
        override fun run() {
            if (step == Step.DONE) return
            runCatching { tick() }.onFailure { AppLogger.log(service, TAG, "error: ${it.message}") }
            if (step != Step.DONE) handler.postDelayed(this, POLL_MS)
        }
    }

    fun start() {
        startedAt = SystemClock.uptimeMillis()
        go(Step.OPEN_FX)
        lastTapAt = 0L
        lastLoggedSig = ""
        preChoiceDone = false
        chooserTapped = false
        fxTries = 0
        swipes = 0
        applyTaps = 0
        closePhase = 0
        scrollDone = false
        enlargeDone = false
        scrollTaps = 0
        enlargeTaps = 0
        dropShot()
        shotFailures = 0
        swipeUps = 0
        includeHiddenViews(true)
        AppLogger.log(service, TAG, "Auto-apply started")
        handler.removeCallbacks(poll)
        handler.postDelayed(poll, 350L)
    }

    fun stop(reason: String) {
        if (step == Step.DONE) return
        step = Step.DONE
        handler.removeCallbacks(poll)
        includeHiddenViews(false)
        dropShot()
        AppLogger.log(service, TAG, "Auto-apply finished: $reason")
        // Remove the short-lived picture once ColorOS has copied it (success: 10 s, otherwise 2 min).
        val delay = if (reason.startsWith("applied")) 10_000L else 120_000L
        handler.postDelayed({
            if (step == Step.DONE) Thread { WallpaperBlurStudio.clearTemp(service) }.start()
        }, delay)
    }

    private fun includeHiddenViews(on: Boolean) {
        runCatching {
            val info = service.serviceInfo ?: return
            if (on) {
                if (savedFlags == null) savedFlags = info.flags
                info.flags = info.flags or AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS or
                    AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS
            } else {
                info.flags = savedFlags ?: return
                savedFlags = null
            }
            service.serviceInfo = info
        }
    }

    private fun go(next: Step) {
        step = next
        stepAt = SystemClock.uptimeMillis()
    }

    // ---------------- nodes ----------------

    private fun roots(): List<AccessibilityNodeInfo> {
        val own = service.packageName
        return runCatching { service.windows }.getOrNull().orEmpty()
            .filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION || it.type == AccessibilityWindowInfo.TYPE_SYSTEM }
            .mapNotNull { w -> runCatching { w.root }.getOrNull() }
            .filter { r ->
                val p = r.packageName?.toString()
                p != own && p != "com.android.systemui"
            }
    }

    private fun allNodes(root: AccessibilityNodeInfo, limit: Int = 900): List<AccessibilityNodeInfo> {
        val out = ArrayList<AccessibilityNodeInfo>()
        val q = ArrayDeque<AccessibilityNodeInfo>()
        q.add(root)
        while (q.isNotEmpty() && out.size < limit) {
            val n = q.removeFirst()
            out += n
            for (i in 0 until n.childCount) n.getChild(i)?.let { q.addLast(it) }
        }
        return out
    }

    private fun label(n: AccessibilityNodeInfo): String =
        (n.text ?: n.contentDescription)?.toString()?.trim()?.lowercase().orEmpty()

    private fun find(nodes: List<AccessibilityNodeInfo>, exact: List<String>, contains: List<String> = emptyList()): AccessibilityNodeInfo? =
        nodes.firstOrNull { n ->
            n.isVisibleToUser && label(n).let { t ->
                t.isNotEmpty() && (exact.any { t == it } || contains.any { t.contains(it) })
            }
        }

    private fun bounds(n: AccessibilityNodeInfo) = Rect().also { n.getBoundsInScreen(it) }

    private fun clickableAncestor(n: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var cur: AccessibilityNodeInfo? = n
        var d = 0
        while (cur != null && d < 4) {
            if (cur.isClickable) return cur
            cur = cur.parent; d++
        }
        return null
    }

    private fun gesture(x1: Float, y1: Float, x2: Float, y2: Float, ms: Long) {
        val path = Path().apply { moveTo(x1, y1); if (x1 != x2 || y1 != y2) lineTo(x2, y2) }
        service.dispatchGesture(
            GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(path, 0L, ms)).build(),
            null, null
        )
        lastTapAt = SystemClock.uptimeMillis()
    }

    private fun touch(x: Float, y: Float, what: String) {
        gesture(x, y, x, y, 50L)
        AppLogger.log(service, TAG, "Touched $what at ${x.toInt()},${y.toInt()}")
    }

    /** Accessibility click, or a real finger tap when the view ignores it. */
    private fun click(n: AccessibilityNodeInfo, what: String) {
        lastTapAt = SystemClock.uptimeMillis()
        if (clickableAncestor(n)?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true) {
            AppLogger.log(service, TAG, "Clicked $what")
            return
        }
        val b = bounds(n)
        if (!b.isEmpty) touch(b.exactCenterX(), b.exactCenterY(), what)
    }

    /** The switch in the same row as a label (closest vertically), if ColorOS exposes it. */
    private fun switchFor(labelNode: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        if (labelNode.isCheckable) return labelNode
        val lb = bounds(labelNode)
        var row: AccessibilityNodeInfo? = labelNode.parent
        repeat(4) {
            val r = row ?: return null
            val best = allNodes(r, 80).filter { it.isCheckable && it.isVisibleToUser }
                .map { n -> n to bounds(n) }
                .filter { (_, b) -> kotlin.math.abs(b.centerY() - lb.centerY()) < maxOf(lb.height(), 48) * 2 }
                .minByOrNull { (_, b) -> kotlin.math.abs(b.centerY() - lb.centerY()) }
            if (best != null) return best.first
            row = r.parent
        }
        return null
    }

    /** Where the switch for [labelNode] sits on screen: its own bounds, or the right end of the row. */
    private fun switchRect(labelNode: AccessibilityNodeInfo): Rect {
        val sw = switchFor(labelNode)?.let { bounds(it) }
        val w = screenW()
        if (sw != null && !sw.isEmpty && sw.width() < w / 3) return sw
        val lb = bounds(labelNode)
        val half = (w * 0.035f).toInt()
        return Rect((w * 0.80f).toInt(), lb.centerY() - half, (w * 0.95f).toInt(), lb.centerY() + half)
    }

    // ---------------- screenshot colour check ----------------

    private fun screenW(): Int = shot?.width ?: service.resources.displayMetrics.widthPixels
    private fun screenH(): Int = shot?.height ?: service.resources.displayMetrics.heightPixels

    private fun dropShot() {
        shot?.recycle()
        shot = null
        shotAt = 0L
    }

    /** Asks for a fresh screenshot; returns true when one newer than [after] is ready. */
    private fun freshShot(after: Long): Boolean {
        if (shot != null && shotAt >= after) return true
        if (!canShoot() || shotPending) return false
        shotPending = true
        val requestedAt = SystemClock.uptimeMillis()
        runCatching {
            service.takeScreenshot(
                android.view.Display.DEFAULT_DISPLAY,
                service.mainExecutor,
                object : AccessibilityService.TakeScreenshotCallback {
                    override fun onSuccess(result: AccessibilityService.ScreenshotResult) {
                        val sw = runCatching {
                            Bitmap.wrapHardwareBuffer(result.hardwareBuffer, result.colorSpace)
                                ?.copy(Bitmap.Config.ARGB_8888, false)
                        }.getOrNull()
                        runCatching { result.hardwareBuffer.close() }
                        shotPending = false
                        if (sw != null) {
                            shot?.recycle()
                            shot = sw
                            shotAt = requestedAt
                        }
                    }

                    override fun onFailure(errorCode: Int) {
                        shotPending = false
                        shotFailures++
                        AppLogger.log(service, TAG, "Screenshot failed ($errorCode)")
                    }
                }
            )
        }.onFailure { shotPending = false; shotFailures = 99 }
        return false
    }

    /** Screenshots work (Android 11+, and not failing repeatedly). */
    private fun canShoot() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && shotFailures < 3

    /** true = switch is blue (on), false = grey (off), null = can't tell. */
    private fun switchOn(r: Rect): Boolean? {
        val bmp = shot ?: return null
        val x0 = r.left.coerceIn(0, bmp.width - 1)
        val x1 = r.right.coerceIn(0, bmp.width - 1)
        val y0 = r.top.coerceIn(0, bmp.height - 1)
        val y1 = r.bottom.coerceIn(0, bmp.height - 1)
        if (x1 <= x0 || y1 <= y0) return null
        var total = 0
        var blue = 0
        var y = y0
        while (y <= y1) {
            var x = x0
            while (x <= x1) {
                val c = bmp.getPixel(x, y)
                val rr = (c shr 16) and 0xFF
                val gg = (c shr 8) and 0xFF
                val bb = c and 0xFF
                if (bb > 150 && bb - rr > 60 && bb - gg > 15) blue++
                total++
                x += 3
            }
            y += 3
        }
        return total > 0 && blue * 100 / total >= 10
    }

    // ---------------- word lists (English ColorOS 16) ----------------
    private val effectsExact = listOf("effects", "effect", "wallpaper effects")
    private val scrollContains = listOf("scroll")
    private val enlargeContains = listOf("enlarge", "zoom", "perspective")
    private val applyExact = listOf("apply", "set", "set as wallpaper", "set wallpaper", "apply wallpaper", "done")
    private val bothExact = listOf("both", "set both")
    private val bothContains = listOf(
        "home screen and lock screen", "lock screen and home screen", "home and lock", "lock and home",
        "home & lock", "lock & home", "home screen & lock screen"
    )

    private fun findBoth(nodes: List<AccessibilityNodeInfo>) = find(nodes, bothExact, bothContains)

    private fun pageTitle(nodes: List<AccessibilityNodeInfo>): String {
        val top = screenH() * 0.12f
        return nodes.firstOrNull { n ->
            val t = label(n)
            (t == "lock screen" || t == "home screen") && bounds(n).centerY() < top
        }?.let { label(it) }.orEmpty()
    }

    private fun logScreen(rs: List<AccessibilityNodeInfo>, nodes: List<AccessibilityNodeInfo>) {
        val texts = nodes.filter { it.isVisibleToUser }.map { label(it) }.filter { it.isNotEmpty() }.distinct().take(40)
        val pkgs = rs.mapNotNull { it.packageName?.toString() }.distinct()
        val sig = "$step|$pkgs|" + texts.joinToString("|")
        if (sig != lastLoggedSig) {
            lastLoggedSig = sig
            AppLogger.log(service, TAG, "step=$step pkgs=$pkgs texts=[${texts.joinToString(", ")}]")
        }
    }

    // ---------------- main loop ----------------

    private fun tick() {
        val now = SystemClock.uptimeMillis()
        if (now - startedAt > 35_000L) { stop("timeout"); return }
        val rs = roots()
        if (rs.isEmpty()) return
        val nodes = rs.flatMap { allNodes(it) }
        logScreen(rs, nodes)

        // An app chooser came up instead of the picker: pick the ColorOS wallpaper app, never Photos.
        val pkgs = rs.mapNotNull { it.packageName?.toString() }
        if (!chooserTapped && pkgs.any { it == "android" || it.contains("resolver") || it.contains("chooser") }) {
            val entry = nodes.firstOrNull { n ->
                val t = label(n)
                n.isVisibleToUser && t.contains("wallpaper") &&
                    listOf("photos", "whatsapp", "contact", "gallery").none { t.contains(it) }
            }
            if (entry != null) {
                chooserTapped = true
                click(entry, "chooser entry '${label(entry)}'")
                startedAt = now; stepAt = now
                return
            }
        }

        // "Choose where to apply this wallpaper" (shown before the picker): Lock screen and Home screen.
        if (!preChoiceDone && step != Step.TARGET) {
            findBoth(nodes)?.let { both ->
                preChoiceDone = true
                click(both, "'${label(both)}' (where to apply)")
                go(Step.OPEN_FX)
                return
            }
        }

        val sinceTap = now - lastTapAt
        val scrollLbl = find(nodes, emptyList(), scrollContains)
        val enlargeLbl = find(nodes, emptyList(), enlargeContains)
        val sheetOpen = scrollLbl != null || enlargeLbl != null

        when (step) {
            Step.OPEN_FX -> {
                if (sheetOpen) { go(Step.FX); return }
                if (sinceTap < 550L) return
                val fx = find(nodes, effectsExact)
                if (fx != null && fxTries < 4) {
                    fxTries++
                    val target = clickableAncestor(fx)?.let { bounds(it) }?.takeIf { !it.isEmpty && it.width() < screenW() / 2 }
                        ?: bounds(fx)
                    touch(target.exactCenterX(), target.exactCenterY(), "Effects")
                } else if (fx == null && now - stepAt > 500L && swipeUps < 2) {
                    // Home screen page has no Effects button: swipe up on the preview to open the sheet.
                    swipeUps++
                    val w = screenW().toFloat()
                    val h = screenH().toFloat()
                    gesture(w * 0.5f, h * 0.80f, w * 0.5f, h * 0.40f, 220L)
                    AppLogger.log(service, TAG, "Swiped up to open Effects")
                } else if (fx == null && now - stepAt > 2500L) {
                    AppLogger.log(service, TAG, "Effects sheet didn't open on this page")
                    nextAfterPage(nodes)
                } else if (fxTries >= 4) {
                    AppLogger.log(service, TAG, "Effects sheet didn't open")
                    nextAfterPage(nodes)
                }
            }
            Step.FX -> {
                if (!sheetOpen) { if (now - stepAt > 1500L) go(Step.OPEN_FX); return }
                if (now - stepAt > 4000L) { AppLogger.log(service, TAG, "Effects: time limit, moving on"); nextAfterPage(nodes); return }
                if (now - stepAt < 260L || sinceTap < 380L) return // sheet sliding / switch animating
                // Need a screenshot taken after the last change to read switch colours.
                val after = maxOf(stepAt + 260L, lastTapAt + 380L)
                val haveShot = freshShot(after)
                if (!haveShot && canShoot()) return

                if (scrollLbl != null && !scrollDone) {
                    val on = if (haveShot) switchOn(switchRect(scrollLbl)) else switchFor(scrollLbl)?.isChecked
                    when {
                        on == true -> { scrollDone = true; AppLogger.log(service, TAG, "Wallpaper scrolling is ON") }
                        !haveShot && scrollTaps >= 1 -> scrollDone = true // can't verify: one tap only
                        scrollTaps >= 2 -> { scrollDone = true; AppLogger.log(service, TAG, "Scrolling: gave up after 2 taps") }
                        else -> {
                            scrollTaps++
                            val r = switchRect(scrollLbl)
                            touch(r.exactCenterX(), r.exactCenterY(), "Scrolling switch (turn on)")
                        }
                    }
                    return
                }
                if (enlargeLbl != null && !enlargeDone) {
                    val on = if (haveShot) switchOn(switchRect(enlargeLbl)) else switchFor(enlargeLbl)?.isChecked
                    when {
                        on == false -> { enlargeDone = true; AppLogger.log(service, TAG, "Enlarge wallpaper is OFF") }
                        !haveShot && enlargeTaps >= 1 -> enlargeDone = true // can't verify: one tap only
                        on == null && !haveShot && switchFor(enlargeLbl) == null -> enlargeDone = true // unknown: leave it
                        enlargeTaps >= 2 -> { enlargeDone = true; AppLogger.log(service, TAG, "Enlarge: gave up after 2 taps") }
                        else -> {
                            enlargeTaps++
                            val r = switchRect(enlargeLbl)
                            touch(r.exactCenterX(), r.exactCenterY(), "Enlarge switch (turn off)")
                        }
                    }
                    return
                }
                nextAfterPage(nodes)
            }
            Step.CLOSE_FX -> {
                if (now - stepAt > 2500L) { go(Step.SWIPE); return }
                if (!sheetOpen) {
                    if (sinceTap > 250L) go(Step.SWIPE)
                    return
                }
                if (sinceTap < 380L) return
                val w = screenW().toFloat()
                val h = screenH().toFloat()
                if (closePhase == 0) {
                    touch(w * 0.5f, h * 0.06f, "title (close Effects)")
                    closePhase = 1
                } else {
                    // drag the sheet down by its top edge
                    val title = find(nodes, effectsExact)?.let { bounds(it) }
                    val y = (title?.top ?: (h * 0.58f).toInt()).toFloat() - h * 0.02f
                    gesture(w * 0.5f, y, w * 0.5f, h * 0.99f, 180L)
                    AppLogger.log(service, TAG, "Dragged Effects sheet down")
                    closePhase = 0
                }
            }
            Step.SWIPE -> {
                if (sinceTap < 250L) return
                val w = screenW().toFloat()
                val h = screenH().toFloat()
                swipes++
                if (pageForSwipe == "home screen") gesture(w * 0.15f, h * 0.35f, w * 0.88f, h * 0.35f, 220L)
                else gesture(w * 0.85f, h * 0.35f, w * 0.12f, h * 0.35f, 220L)
                AppLogger.log(service, TAG, "Swiped from '$pageForSwipe' to the other page")
                fxTries = 0
                swipeUps = 0
                go(Step.OPEN_FX)
                lastTapAt = SystemClock.uptimeMillis() + 150L // let the page settle
            }
            Step.APPLY -> {
                if (findBoth(nodes) != null) { go(Step.TARGET); return }
                if (sinceTap < 250L) return
                val btn = find(nodes, applyExact)
                if (btn != null) {
                    click(btn, "'${label(btn)}'")
                    applyTaps++
                    go(Step.TARGET)
                } else if (now - stepAt > 4000L) stop("no Apply button")
            }
            Step.TARGET -> {
                val both = findBoth(nodes)
                if (both != null) {
                    if (sinceTap > 200L) { click(both, "'${label(both)}'"); stop("applied to home + lock") }
                } else if (find(nodes, applyExact) == null && now - stepAt > 700L) {
                    stop("applied")
                } else if (now - stepAt > 1500L && applyTaps < 3) {
                    go(Step.APPLY)
                } else if (now - stepAt > 5000L) stop("no home+lock choice shown")
            }
            Step.DONE -> Unit
        }
    }

    /** After a page's Effects are handled: visit the other page if something is missing, else Apply. */
    private fun nextAfterPage(nodes: List<AccessibilityNodeInfo>) {
        val missing = !scrollDone || !enlargeDone
        if (missing && swipes < 1) {
            pageForSwipe = pageTitle(nodes)
            closePhase = 0
            go(Step.CLOSE_FX)
        } else {
            dropShot()
            go(Step.APPLY)
        }
    }

    private companion object {
        const val TAG = "WALLPAPER_AUTO"
        const val POLL_MS = 110L
    }
}
