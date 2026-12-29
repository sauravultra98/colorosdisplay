package com.sauravultra.displaytuner

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo

/**
 * Drives the ColorOS wallpaper picker for the user after "Apply":
 *  1. Effects → Scroll ON, "Enlarge wallpaper" OFF
 *  2. Apply
 *  3. "Home screen and lock screen" (if the picker asks)
 * Words are matched loosely and every screen's labels are written to App logs (tag WALLPAPER_AUTO),
 * so a ColorOS build with different words can be supported quickly.
 *
 * ColorOS hides some picker views from accessibility, so while running we ask for
 * "not important" views too, and taps fall back to a real touch at the node's position.
 */
class WallpaperAutoApplier(private val service: AccessibilityService) {

    private enum class Step { EFFECTS, TOGGLES, HOME_PAGE, APPLY, TARGET, DONE }

    private val handler = Handler(Looper.getMainLooper())
    private var step = Step.DONE
    private var startedAt = 0L
    private var stepAt = 0L
    private var effectsTapped = false
    private var sheetScrolled = false
    private var homePageTried = false
    private var preChoiceDone = false
    private var effectsTries = 0
    private var homePagePhase = 0
    private var applyTaps = 0
    private var chooserTapped = false
    private var lastLoggedSig = ""
    private var savedFlags: Int? = null

    val isActive: Boolean get() = step != Step.DONE

    private val poll = object : Runnable {
        override fun run() {
            if (step == Step.DONE) return
            runCatching { tick() }.onFailure { AppLogger.log(service, TAG, "error: ${it.message}") }
            if (step != Step.DONE) handler.postDelayed(this, 180L)
        }
    }

    fun start() {
        step = Step.EFFECTS
        startedAt = SystemClock.uptimeMillis()
        stepAt = startedAt
        effectsTapped = false
        sheetScrolled = false
        homePageTried = false
        preChoiceDone = false
        effectsTries = 0
        homePagePhase = 0
        applyTaps = 0
        chooserTapped = false
        lastLoggedSig = ""
        includeHiddenViews(true)
        AppLogger.log(service, TAG, "Auto-apply started")
        handler.removeCallbacks(poll)
        handler.postDelayed(poll, 900L) // let the picker open and load the picture
    }

    fun stop(reason: String) {
        if (step == Step.DONE) return
        step = Step.DONE
        handler.removeCallbacks(poll)
        includeHiddenViews(false)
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

    // ---- node helpers ----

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

    /** Visible node whose label equals one of [exact] or contains one of [contains]. */
    private fun find(nodes: List<AccessibilityNodeInfo>, exact: List<String>, contains: List<String> = emptyList()): AccessibilityNodeInfo? =
        nodes.firstOrNull { n ->
            n.isVisibleToUser && label(n).let { t ->
                t.isNotEmpty() && (exact.any { t == it } || contains.any { t.contains(it) })
            }
        }

    private fun clickableAncestor(n: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var cur: AccessibilityNodeInfo? = n
        var d = 0
        while (cur != null && d < 4) {
            if (cur.isClickable) return cur
            cur = cur.parent; d++
        }
        return null
    }

    /** Accessibility click, or a real finger tap at the node's centre when the view ignores it. */
    private fun tap(n: AccessibilityNodeInfo, what: String, touch: Boolean = false) {
        val target = clickableAncestor(n)
        if (touch) {
            // Real finger tap: on the small button around the label if there is one, else on the label.
            val tb = target?.let { t -> Rect().also { t.getBoundsInScreen(it) } }
            val sw = service.resources.displayMetrics.widthPixels
            val b = if (tb != null && !tb.isEmpty && tb.width() < sw / 2) tb else Rect().also { n.getBoundsInScreen(it) }
            if (!b.isEmpty) {
                gesture(b.exactCenterX(), b.exactCenterY(), b.exactCenterX(), b.exactCenterY(), 60L)
                AppLogger.log(service, TAG, "Touched $what at ${b.centerX()},${b.centerY()}")
                return
            }
        }
        val ok = target?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
        if (ok) {
            AppLogger.log(service, TAG, "Clicked $what")
            return
        }
        val b = Rect().also { n.getBoundsInScreen(it) }
        if (b.isEmpty) {
            AppLogger.log(service, TAG, "Couldn't tap $what (no bounds)")
            return
        }
        val path = Path().apply { moveTo(b.exactCenterX(), b.exactCenterY()) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 50L))
            .build()
        service.dispatchGesture(gesture, null, null)
        AppLogger.log(service, TAG, "Touched $what at ${b.centerX()},${b.centerY()}")
    }

    private fun gesture(x1: Float, y1: Float, x2: Float, y2: Float, ms: Long) {
        val path = Path().apply { moveTo(x1, y1); if (x1 != x2 || y1 != y2) lineTo(x2, y2) }
        service.dispatchGesture(
            GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(path, 0L, ms)).build(),
            null, null
        )
    }

    /** The switch that belongs to a label: the checkable node in its row closest vertically to the label. */
    private fun toggleFor(labelNode: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        if (labelNode.isCheckable) return labelNode
        val lb = Rect().also { labelNode.getBoundsInScreen(it) }
        var row: AccessibilityNodeInfo? = labelNode.parent
        repeat(4) {
            val r = row ?: return null
            val best = allNodes(r, 80).filter { it.isCheckable && it.isVisibleToUser }
                .map { n -> n to Rect().also { n.getBoundsInScreen(it) } }
                .filter { (_, b) -> kotlin.math.abs(b.centerY() - lb.centerY()) < maxOf(lb.height(), 48) * 2 }
                .minByOrNull { (_, b) -> kotlin.math.abs(b.centerY() - lb.centerY()) }
            if (best != null) return best.first
            row = r.parent
        }
        return null
    }

    private fun logScreen(rs: List<AccessibilityNodeInfo>, nodes: List<AccessibilityNodeInfo>) {
        val texts = nodes.filter { it.isVisibleToUser }.map { n ->
            val t = label(n)
            if (t.isEmpty()) "" else if (n.isCheckable) "$t{${if (n.isChecked) "on" else "off"}}" else t
        }.filter { it.isNotEmpty() }.distinct().take(50)
        val pkgs = rs.mapNotNull { it.packageName?.toString() }.distinct()
        val sig = "$step|$pkgs|" + texts.joinToString("|")
        if (sig != lastLoggedSig) {
            lastLoggedSig = sig
            val checkables = nodes.count { it.isCheckable }
            AppLogger.log(service, TAG, "step=$step pkgs=$pkgs nodes=${nodes.size} switches=$checkables texts=[${texts.joinToString(", ")}]")
        }
    }

    // ---- word lists (English ColorOS; extend from App logs if a build differs) ----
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

    private fun tick() {
        val now = SystemClock.uptimeMillis()
        if (now - startedAt > 30_000L) { stop("timeout"); return }
        val rs = roots()
        if (rs.isEmpty()) {
            if (now - startedAt > 4000L && lastLoggedSig != "none") {
                lastLoggedSig = "none"
                AppLogger.log(service, TAG, "No readable picker window yet")
            }
            return
        }
        val nodes = rs.flatMap { allNodes(it) }
        logScreen(rs, nodes)

        // An app chooser came up instead of the picker: pick the ColorOS wallpaper app, never Photos.
        val pkgs = rs.mapNotNull { it.packageName?.toString() }
        if (pkgs.any { it == "android" || it.contains("resolver") || it.contains("chooser") }) {
            val entry = nodes.firstOrNull { n ->
                val t = label(n)
                n.isVisibleToUser && t.contains("wallpaper") &&
                    listOf("photos", "whatsapp", "contact", "gallery").none { t.contains(it) }
            }
            if (entry != null && !chooserTapped) {
                chooserTapped = true
                tap(entry, "chooser entry '${label(entry)}'")
                startedAt = now; stepAt = now
                return
            }
        }

        // ColorOS first asks "Choose where to apply this wallpaper": pick Lock screen and Home screen.
        if (!preChoiceDone && (step == Step.EFFECTS || step == Step.TOGGLES)) {
            findBoth(nodes)?.let { both ->
                preChoiceDone = true
                tap(both, "'${label(both)}' (where to apply)")
                go(Step.EFFECTS)
                effectsTapped = false
                return
            }
        }

        when (step) {
            Step.EFFECTS -> {
                // Effects sheet already open (Enlarge / Scroll visible)? Go straight to the toggles.
                if (find(nodes, emptyList(), scrollContains + enlargeContains) != null) { go(Step.TOGGLES); return }
                val fx = find(nodes, effectsExact)
                if (fx != null && !effectsTapped && now - stepAt > 700L) {
                    tap(fx, "Effects", touch = true)
                    effectsTapped = true
                    effectsTries++
                    go(Step.TOGGLES)
                } else if (now - stepAt > 3500L && find(nodes, applyExact) != null) {
                    AppLogger.log(service, TAG, "No Effects button found; applying directly")
                    go(Step.APPLY)
                }
            }
            Step.TOGGLES -> {
                if (now - stepAt < 450L) return // let the sheet slide up
                var acted = false
                val scrollLbl = find(nodes, emptyList(), scrollContains)
                scrollLbl?.let { lbl ->
                    val sw = toggleFor(lbl)
                    if (sw != null && !sw.isChecked) { tap(sw, "Scroll switch (turn on)"); acted = true }
                }
                find(nodes, emptyList(), enlargeContains)?.let { lbl ->
                    val sw = toggleFor(lbl)
                    if (sw != null && sw.isChecked) { tap(sw, "Enlarge switch (turn off)"); acted = true }
                }
                if (acted) { stepAt = now; return }
                val sheetOpen = scrollLbl != null || find(nodes, emptyList(), enlargeContains) != null
                if (!sheetOpen) {
                    // The Effects tap didn't open the sheet yet: wait, then tap Effects again (max 3 times).
                    if (now - stepAt > 1400L) {
                        if (effectsTries < 3) { effectsTapped = false; go(Step.EFFECTS) }
                        else { AppLogger.log(service, TAG, "Effects sheet never opened"); go(Step.APPLY) }
                    }
                    return
                }
                // Scroll switch may sit lower in the sheet: scroll it once.
                if (scrollLbl == null && !sheetScrolled) {
                    sheetScrolled = true
                    // drag the sheet up (never touches the preview pages above it)
                    val dm = service.resources.displayMetrics
                    gesture(dm.widthPixels * 0.5f, dm.heightPixels * 0.93f, dm.widthPixels * 0.5f, dm.heightPixels * 0.60f, 300L)
                    AppLogger.log(service, TAG, "Dragged the Effects sheet up looking for Scroll")
                    stepAt = now
                    return
                }
                if (now - stepAt > 900L) {
                    if (scrollLbl == null && !homePageTried && ENABLE_HOME_PAGE_SWIPE) {
                        // Lock-screen page has no Scroll switch: go to the Home screen page and open Effects there.
                        AppLogger.log(service, TAG, "No Scroll switch here; switching to the Home screen page")
                        homePageTried = true
                        homePagePhase = 0
                        go(Step.HOME_PAGE)
                        return
                    }
                    if (scrollLbl == null) AppLogger.log(service, TAG, "No Scroll switch on the Home screen page either")
                    go(Step.APPLY)
                }
            }
            Step.HOME_PAGE -> {
                val dm = service.resources.displayMetrics
                val w = dm.widthPixels.toFloat()
                val h = dm.heightPixels.toFloat()
                when (homePagePhase) {
                    0 -> {
                        // close the Effects sheet by tapping the title area above it
                        gesture(w * 0.5f, h * 0.06f, w * 0.5f, h * 0.06f, 50L)
                        homePagePhase = 1; stepAt = now
                    }
                    1 -> if (now - stepAt > 600L) {
                        // swipe the previews from the Lock screen page to the Home screen page
                        gesture(w * 0.85f, h * 0.35f, w * 0.12f, h * 0.35f, 260L)
                        AppLogger.log(service, TAG, "Swiped to the next preview page")
                        homePagePhase = 2; stepAt = now
                    }
                    else -> if (now - stepAt > 900L) {
                        effectsTapped = false
                        sheetScrolled = false
                        go(Step.EFFECTS)
                    }
                }
            }
            Step.APPLY -> {
                // Choice dialog already up (some builds ask right away)?
                if (findBoth(nodes) != null) { go(Step.TARGET); return }
                val btn = find(nodes, applyExact)
                if (btn != null && now - stepAt > 300L) {
                    tap(btn, "'${label(btn)}'")
                    applyTaps++
                    go(Step.TARGET)
                } else if (now - stepAt > 5000L) stop("no Apply button")
            }
            Step.TARGET -> {
                val both = findBoth(nodes)
                if (both != null) {
                    tap(both, "'${label(both)}'")
                    stop("applied to home + lock")
                } else if (find(nodes, applyExact) == null && now - stepAt > 1500L) {
                    // Picker closed without asking: ColorOS applied straight away.
                    stop("applied (picker closed, no choice asked)")
                } else if (now - stepAt > 2200L && applyTaps < 3) {
                    // Apply still on screen: the first tap only closed a sheet. Tap it again.
                    go(Step.APPLY)
                } else if (now - stepAt > 6000L) stop("no home+lock choice shown")
            }
            Step.DONE -> Unit
        }
    }

    private companion object {
        const val TAG = "WALLPAPER_AUTO"
        /** The Home screen page has no Effects button on ColorOS 16, so don't swipe there. */
        const val ENABLE_HOME_PAGE_SWIPE = false
    }
}
