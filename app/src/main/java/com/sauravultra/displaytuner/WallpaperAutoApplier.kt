package com.sauravultra.displaytuner

import android.accessibilityservice.AccessibilityService
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo

/**
 * Drives the ColorOS wallpaper picker for the user after "Apply wallpaper":
 *  1. Effects → Scroll ON, Enlarge / Zoom OFF
 *  2. Apply
 *  3. "Home screen and lock screen"
 * Words are matched loosely (several variants) and every screen's labels are written to App logs,
 * so a ColorOS build with different words can be supported quickly.
 */
class WallpaperAutoApplier(private val service: AccessibilityService) {

    private enum class Step { EFFECTS, TOGGLES, APPLY, TARGET, DONE }

    private val handler = Handler(Looper.getMainLooper())
    private var step = Step.DONE
    private var startedAt = 0L
    private var stepAt = 0L
    private var effectsTapped = false
    private var lastLoggedSig = ""

    val isActive: Boolean get() = step != Step.DONE

    private val poll = object : Runnable {
        override fun run() {
            if (step == Step.DONE) return
            runCatching { tick() }.onFailure { AppLogger.log(service, "WALLPAPER_AUTO", "error: ${it.message}") }
            if (step != Step.DONE) handler.postDelayed(this, 150L)
        }
    }

    fun start() {
        step = Step.EFFECTS
        startedAt = SystemClock.uptimeMillis()
        stepAt = startedAt
        effectsTapped = false
        lastLoggedSig = ""
        AppLogger.log(service, "WALLPAPER_AUTO", "Auto-apply started")
        handler.removeCallbacks(poll)
        handler.postDelayed(poll, 600L) // let the picker open
    }

    fun stop(reason: String) {
        if (step == Step.DONE) return
        step = Step.DONE
        handler.removeCallbacks(poll)
        AppLogger.log(service, "WALLPAPER_AUTO", "Auto-apply finished: $reason")
        // Remove the temp picture once ColorOS has had time to copy it (success: 20 s, otherwise 2 min).
        val delay = if (reason.startsWith("applied")) 20_000L else 120_000L
        handler.postDelayed({ if (step == Step.DONE) WallpaperBlurStudio.clearTemp(service) }, delay)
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

    private fun allNodes(root: AccessibilityNodeInfo, limit: Int = 700): List<AccessibilityNodeInfo> {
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

    private fun clickable(n: AccessibilityNodeInfo): AccessibilityNodeInfo {
        var cur: AccessibilityNodeInfo? = n
        var d = 0
        while (cur != null && d < 4) {
            if (cur.isClickable) return cur
            cur = cur.parent; d++
        }
        return n
    }

    /** The switch that belongs to a label: the checkable node in its row closest vertically to the label. */
    private fun toggleFor(labelNode: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        if (labelNode.isCheckable) return labelNode
        val lb = android.graphics.Rect().also { labelNode.getBoundsInScreen(it) }
        var row: AccessibilityNodeInfo? = labelNode.parent
        repeat(3) {
            val r = row ?: return null
            val best = allNodes(r, 60).filter { it.isCheckable && it.isVisibleToUser }
                .map { n -> n to android.graphics.Rect().also { n.getBoundsInScreen(it) } }
                .filter { (_, b) -> kotlin.math.abs(b.centerY() - lb.centerY()) < maxOf(lb.height(), 48) * 2 }
                .minByOrNull { (_, b) -> kotlin.math.abs(b.centerY() - lb.centerY()) }
            if (best != null) return best.first
            row = r.parent
        }
        return null
    }

    private fun logScreen(nodes: List<AccessibilityNodeInfo>) {
        val texts = nodes.filter { it.isVisibleToUser }.map { label(it) }.filter { it.isNotEmpty() }.distinct().take(40)
        val sig = "$step|" + texts.joinToString("|")
        if (sig != lastLoggedSig) {
            lastLoggedSig = sig
            val pkg = nodes.firstOrNull()?.packageName
            AppLogger.log(service, "WALLPAPER_AUTO", "step=$step pkg=$pkg texts=[${texts.joinToString(", ")}]")
        }
    }

    // ---- word lists (English ColorOS; extend from App logs if a build differs) ----
    private val effectsWords = listOf("effects", "effect", "wallpaper effects")
    private val scrollWords = listOf("scroll", "scrolling", "scrollable", "wallpaper scrolling", "scroll wallpaper")
    private val enlargeWords = listOf("enlarge", "zoom", "perspective", "wallpaper zoom", "zoom effect")
    private val applyExact = listOf("apply", "set", "set as wallpaper", "set wallpaper", "apply wallpaper", "done")
    private val bothExact = listOf(
        "home screen and lock screen", "lock screen and home screen", "home and lock screens",
        "home & lock screen", "lock & home screen", "both", "set both", "home and lock screen"
    )

    private fun tick() {
        val now = SystemClock.uptimeMillis()
        if (now - startedAt > 25_000L) { stop("timeout"); return }
        val rs = roots()
        if (rs.isEmpty()) return
        val nodes = rs.flatMap { allNodes(it) }
        logScreen(nodes)

        when (step) {
            Step.EFFECTS -> {
                // Scroll switch already on screen? Go straight to the toggles.
                if (find(nodes, scrollWords) != null) { go(Step.TOGGLES); return }
                val fx = find(nodes, effectsWords)
                if (fx != null && !effectsTapped) {
                    clickable(fx).performAction(AccessibilityNodeInfo.ACTION_CLICK)
                    effectsTapped = true
                    AppLogger.log(service, "WALLPAPER_AUTO", "Tapped Effects")
                    go(Step.TOGGLES)
                } else if (now - stepAt > 3000L && find(nodes, applyExact) != null) {
                    AppLogger.log(service, "WALLPAPER_AUTO", "No Effects button found; applying directly")
                    go(Step.APPLY)
                }
            }
            Step.TOGGLES -> {
                var acted = false
                find(nodes, scrollWords)?.let { lbl ->
                    val sw = toggleFor(lbl)
                    if (sw != null && !sw.isChecked) {
                        clickable(sw).performAction(AccessibilityNodeInfo.ACTION_CLICK); acted = true
                        AppLogger.log(service, "WALLPAPER_AUTO", "Scroll -> ON")
                    }
                }
                find(nodes, enlargeWords)?.let { lbl ->
                    val sw = toggleFor(lbl)
                    if (sw != null && sw.isChecked) {
                        clickable(sw).performAction(AccessibilityNodeInfo.ACTION_CLICK); acted = true
                        AppLogger.log(service, "WALLPAPER_AUTO", "Enlarge -> OFF")
                    }
                }
                // Give switches a moment to update, then move on.
                if (!acted && now - stepAt > 700L) go(Step.APPLY)
                else if (acted) stepAt = now
            }
            Step.APPLY -> {
                // Choice dialog already up (some builds ask right away)?
                find(nodes, bothExact)?.let { go(Step.TARGET); return }
                val btn = find(nodes, applyExact)
                if (btn != null && now - stepAt > 250L) {
                    clickable(btn).performAction(AccessibilityNodeInfo.ACTION_CLICK)
                    AppLogger.log(service, "WALLPAPER_AUTO", "Tapped '${label(btn)}'")
                    go(Step.TARGET)
                } else if (now - stepAt > 5000L) stop("no Apply button")
            }
            Step.TARGET -> {
                val both = find(nodes, bothExact)
                if (both != null) {
                    clickable(both).performAction(AccessibilityNodeInfo.ACTION_CLICK)
                    AppLogger.log(service, "WALLPAPER_AUTO", "Chose '${label(both)}'")
                    stop("applied to home + lock")
                } else if (now - stepAt > 1500L) {
                    // A "Done" only closed the Effects sheet: look for Apply again.
                    if (find(nodes, applyExact) != null && now - stepAt < 6000L) go(Step.APPLY)
                    else if (now - stepAt > 6000L) stop("no home+lock choice shown")
                }
            }
            Step.DONE -> Unit
        }
    }
}
