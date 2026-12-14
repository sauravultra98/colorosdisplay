package com.sauravultra.displaytuner

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlin.math.abs
import kotlin.math.roundToInt

class GlassKeyboardView(
    context: Context,
    private val isPreviewOnly: Boolean = false
) : FrameLayout(context) {

    interface Listener {
        fun onKeyText(text: String)
        fun onBackspace()
        fun onEnter()
        fun onOpenSettings()
        fun onPasteClipboard(entry: ClipboardEntry)
        fun onConfigChanged(newConfig: GlassKeyboardConfig)
    }

    var listener: Listener? = null
    var clipboardManager: KeyboardClipboardManager? = null

    private var config = GlassKeyboardPrefs.load(context)
    private var isShift = false
    private var isSymbols = false
    private var activePanel = Panel.KEYS // KEYS, CLIPBOARD, EMOJI
    private var currentWord = StringBuilder()

    private val rootColumn = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(4), dp(6), dp(4), dp(8))
    }
    private val toolbarRow = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(6), dp(2), dp(6), dp(4))
    }
    private val suggestionRow = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(6), dp(2), dp(6), dp(6))
    }
    private val keysContainer = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
    }
    private val clipboardPanel = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        visibility = View.GONE
    }
    private val emojiPanel = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        visibility = View.GONE
    }
    private val swipeTrailOverlay = SwipeTrailOverlay(context)

    private val keyViews = mutableListOf<Pair<TextView, Boolean>>() // view to isAccent
    private val letterKeyBounds = mutableListOf<Pair<Rect, String>>()

    enum class Panel { KEYS, CLIPBOARD, EMOJI }

    init {
        addView(rootColumn, LayoutParams(-1, -2))
        addView(swipeTrailOverlay, LayoutParams(-1, -1))
        rootColumn.addView(toolbarRow, LinearLayout.LayoutParams(-1, dp(36)))
        rootColumn.addView(suggestionRow, LinearLayout.LayoutParams(-1, dp(32)))
        rootColumn.addView(keysContainer, LinearLayout.LayoutParams(-1, -2))
        rootColumn.addView(clipboardPanel, LinearLayout.LayoutParams(-1, dp(220)))
        rootColumn.addView(emojiPanel, LinearLayout.LayoutParams(-1, dp(220)))
        rebuildAll()
    }

    fun applyConfig(newConfig: GlassKeyboardConfig) {
        config = newConfig
        rebuildAll()
    }

    fun refreshClipboardGrid() {
        if (activePanel == Panel.CLIPBOARD) buildClipboardPanel()
    }

    private fun rebuildAll() {
        applyThemeBackground()
        buildToolbar()
        updateSuggestions()
        buildKeys()
        if (activePanel == Panel.CLIPBOARD) buildClipboardPanel()
        if (activePanel == Panel.EMOJI) buildEmojiPanel()
    }

    private fun applyThemeBackground() {
        val bg = when {
            !config.darkMode -> Color.parseColor("#EEF3F8")
            config.pitchBlack -> Color.BLACK
            else -> Color.parseColor("#14161D")
        }
        setBackgroundColor(bg)
        swipeTrailOverlay.setDarkMode(config.darkMode)
    }

    private fun buildToolbar() {
        toolbarRow.removeAllViews()
        val fg = if (config.darkMode) Color.WHITE else Color.parseColor("#1E293B")
        val pillBg = if (config.darkMode) Color.parseColor("#24FFFFFF") else Color.parseColor("#18000000")

        fun addToolIcon(label: String, active: Boolean = false, onClick: () -> Unit) {
            val tv = TextView(context).apply {
                text = label
                textSize = 13f
                setTextColor(if (active) Color.parseColor("#F43F5E") else fg)
                gravity = Gravity.CENTER
                setPadding(dp(8), dp(4), dp(8), dp(4))
                if (active) {
                    background = GradientDrawable().apply {
                        setColor(pillBg)
                        cornerRadius = dp(10).toFloat()
                    }
                }
                setOnClickListener { onClick() }
            }
            toolbarRow.addView(tv, LinearLayout.LayoutParams(-2, dp(30)).apply { marginEnd = dp(4) })
        }

        addToolIcon("🎨") {
            config = config.copy(darkMode = !config.darkMode)
            GlassKeyboardPrefs.save(context, config)
            listener?.onConfigChanged(config)
            rebuildAll()
        }
        addToolIcon("📋", active = activePanel == Panel.CLIPBOARD) {
            activePanel = if (activePanel == Panel.CLIPBOARD) Panel.KEYS else Panel.CLIPBOARD
            syncPanelVisibility()
        }
        addToolIcon("😊", active = activePanel == Panel.EMOJI) {
            activePanel = if (activePanel == Panel.EMOJI) Panel.KEYS else Panel.EMOJI
            syncPanelVisibility()
        }

        // Language pill [ English ] [ Hinglish ]
        val langLabel = if (config.language == "hinglish") "Hinglish" else "English"
        val langPill = TextView(context).apply {
            text = langLabel
            textSize = 11.5f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(fg)
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(4), dp(10), dp(4))
            background = GradientDrawable().apply {
                setColor(pillBg)
                cornerRadius = dp(12).toFloat()
            }
            setOnClickListener {
                val next = if (config.language == "hinglish") "en" else "hinglish"
                config = config.copy(language = next)
                GlassKeyboardPrefs.save(context, config)
                listener?.onConfigChanged(config)
                rebuildAll()
            }
        }
        toolbarRow.addView(langPill, LinearLayout.LayoutParams(-2, dp(28)).apply { marginStart = dp(4) })

        val spacer = View(context)
        toolbarRow.addView(spacer, LinearLayout.LayoutParams(0, 1, 1f))

        addToolIcon("⚙") {
            listener?.onOpenSettings()
        }
    }

    private fun syncPanelVisibility() {
        keysContainer.visibility = if (activePanel == Panel.KEYS) View.VISIBLE else View.GONE
        clipboardPanel.visibility = if (activePanel == Panel.CLIPBOARD) View.VISIBLE else View.GONE
        emojiPanel.visibility = if (activePanel == Panel.EMOJI) View.VISIBLE else View.GONE
        buildToolbar()
        if (activePanel == Panel.CLIPBOARD) buildClipboardPanel()
        if (activePanel == Panel.EMOJI) buildEmojiPanel()
    }

    private fun updateSuggestions() {
        suggestionRow.removeAllViews()
        val fg = if (config.darkMode) Color.parseColor("#E2E8F0") else Color.parseColor("#1E293B")
        val chipBg = if (config.darkMode) Color.parseColor("#18FFFFFF") else Color.parseColor("#14000000")
        val words = HinglishDictionary.suggest(currentWord.toString(), config.language)
        words.forEach { word ->
            val tv = TextView(context).apply {
                text = word
                textSize = 12.5f
                setTextColor(fg)
                gravity = Gravity.CENTER
                maxLines = 1
                setPadding(dp(10), dp(4), dp(10), dp(4))
                background = GradientDrawable().apply {
                    setColor(chipBg)
                    cornerRadius = dp(10).toFloat()
                }
                setOnClickListener {
                    val commit = word.substringAfter(" / ").ifBlank { word }
                    if (currentWord.isNotEmpty()) {
                        repeat(currentWord.length) { listener?.onBackspace() }
                        currentWord.clear()
                    }
                    listener?.onKeyText("$commit ")
                    updateSuggestions()
                }
            }
            suggestionRow.addView(tv, LinearLayout.LayoutParams(0, dp(26), 1f).apply {
                marginStart = dp(3)
                marginEnd = dp(3)
            })
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun buildKeys() {
        keysContainer.removeAllViews()
        keyViews.clear()
        letterKeyBounds.clear()

        val row1 = if (isSymbols) listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")
        else listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p")
        val row2 = if (isSymbols) listOf("@", "#", "$", "_", "&", "-", "+", "(", ")", "/")
        else listOf("a", "s", "d", "f", "g", "h", "j", "k", "l")
        val row3 = if (isSymbols) listOf("⇧", "*", "\"", "'", ":", ";", "!", "?", "⌫")
        else listOf("⇧", "z", "x", "c", "v", "b", "n", "m", "⌫")

        addKeyRow(row1, isLetterRow = !isSymbols)
        addKeyRow(row2, isLetterRow = !isSymbols, horizontalPaddingDp = 14)
        addKeyRow(row3, isLetterRow = !isSymbols)

        // Bottom row: ?123, comma, emoji, spacebar (G or emoji), period, enter
        val bottomRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(3), 0, dp(3))
        }
        bottomRow.addView(makeKeyView(if (isSymbols) "ABC" else "?123", isAccent = true) {
            isSymbols = !isSymbols
            buildKeys()
        }, LinearLayout.LayoutParams(0, dp(44), 1.3f).apply { marginStart = dp(3); marginEnd = dp(3) })

        bottomRow.addView(makeKeyView(",", isAccent = true) {
            currentWord.clear()
            listener?.onKeyText(",")
            updateSuggestions()
        }, LinearLayout.LayoutParams(0, dp(44), 0.9f).apply { marginStart = dp(3); marginEnd = dp(3) })

        bottomRow.addView(makeKeyView("☺", isAccent = false) {
            activePanel = Panel.EMOJI
            syncPanelVisibility()
        }, LinearLayout.LayoutParams(0, dp(44), 0.9f).apply { marginStart = dp(3); marginEnd = dp(3) })

        val spaceLabel = if (config.replaceGoogleWithEmoji) config.spacebarEmoji else "G"
        bottomRow.addView(makeKeyView(spaceLabel, isAccent = false, isSpacebar = true) {
            currentWord.clear()
            listener?.onKeyText(" ")
            updateSuggestions()
        }, LinearLayout.LayoutParams(0, dp(44), 3.6f).apply { marginStart = dp(3); marginEnd = dp(3) })

        bottomRow.addView(makeKeyView(".", isAccent = true) {
            currentWord.clear()
            listener?.onKeyText(".")
            updateSuggestions()
        }, LinearLayout.LayoutParams(0, dp(44), 0.9f).apply { marginStart = dp(3); marginEnd = dp(3) })

        bottomRow.addView(makeKeyView("↵", isAccent = true) {
            currentWord.clear()
            listener?.onEnter()
            updateSuggestions()
        }, LinearLayout.LayoutParams(0, dp(44), 1.4f).apply { marginStart = dp(3); marginEnd = dp(3) })

        keysContainer.addView(bottomRow)

        // Attach swipe-to-type touch interceptor on keysContainer
        keysContainer.setOnTouchListener { _, event ->
            handleSwipeTouch(event)
        }
    }

    private fun addKeyRow(keys: List<String>, isLetterRow: Boolean, horizontalPaddingDp: Int = 0) {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(horizontalPaddingDp), dp(3), dp(horizontalPaddingDp), dp(3))
        }
        keys.forEach { raw ->
            val isAccent = raw == "⇧" || raw == "⌫"
            val display = when {
                raw == "⇧" || raw == "⌫" -> raw
                isShift && !isSymbols -> raw.uppercase()
                else -> raw
            }
            val weight = if (isAccent) 1.35f else 1f
            val keyView = makeKeyView(display, isAccent = isAccent) {
                when (raw) {
                    "⇧" -> {
                        isShift = !isShift
                        buildKeys()
                    }
                    "⌫" -> {
                        if (currentWord.isNotEmpty()) currentWord.deleteCharAt(currentWord.length - 1)
                        listener?.onBackspace()
                        updateSuggestions()
                    }
                    else -> {
                        val out = if (isShift && !isSymbols) raw.uppercase() else raw
                        if (out[0].isLetter()) currentWord.append(out) else currentWord.clear()
                        listener?.onKeyText(out)
                        updateSuggestions()
                    }
                }
            }
            if (isLetterRow && !isAccent) {
                keyView.post {
                    val r = Rect()
                    keyView.getHitRect(r)
                    (keyView.parent as? View)?.let { p ->
                        r.offset(p.left, p.top)
                    }
                    letterKeyBounds += r to raw
                }
            }
            row.addView(keyView, LinearLayout.LayoutParams(0, dp(44), weight).apply {
                marginStart = dp(2.5f)
                marginEnd = dp(2.5f)
            })
        }
        keysContainer.addView(row)
    }

    private fun makeKeyView(
        label: String,
        isAccent: Boolean,
        isSpacebar: Boolean = false,
        onClick: () -> Unit
    ): TextView {
        val tv = TextView(context).apply {
            text = label
            textSize = if (isSpacebar && !config.replaceGoogleWithEmoji) 16f else if (label.length > 1) 13f else 18f
            gravity = Gravity.CENTER
            setTypeface(typeface, if (isSpacebar || isAccent) Typeface.BOLD else Typeface.NORMAL)
            setTextColor(
                when {
                    isAccent -> Color.WHITE
                    config.darkMode -> Color.WHITE
                    else -> Color.parseColor("#1E293B")
                }
            )
            background = createKeyDrawable(isAccent)
            setOnClickListener { onClick() }
        }
        keyViews += tv to isAccent
        return tv
    }

    private fun createKeyDrawable(isAccent: Boolean): GradientDrawable {
        val radiusPx = dp(config.cornerRadiusDp).toFloat()
        return GradientDrawable().apply {
            cornerRadius = radiusPx
            if (isAccent) {
                setColor(Color.parseColor("#E11D48"))
                setStroke(dp(1), Color.parseColor("#40FFFFFF"))
            } else if (config.darkMode) {
                setColor(if (config.pitchBlack) Color.parseColor("#1F2128") else Color.parseColor("#2A2D38"))
                setStroke(dp(1), Color.parseColor("#30FFFFFF"))
            } else {
                setColor(Color.parseColor("#E8FFFFFF"))
                setStroke(dp(1), Color.parseColor("#1F000000"))
            }
        }
    }

    private val swipedChars = StringBuilder()
    private var isSwiping = false
    private var downX = 0f
    private var downY = 0f

    private fun handleSwipeTouch(event: MotionEvent): Boolean {
        if (!config.gestureTyping || activePanel != Panel.KEYS) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                isSwiping = false
                swipedChars.clear()
                swipeTrailOverlay.startTrail(event.x, event.y)
            }
            MotionEvent.ACTION_MOVE -> {
                val dist = abs(event.x - downX) + abs(event.y - downY)
                if (dist > dp(18)) {
                    isSwiping = true
                    swipeTrailOverlay.addPoint(event.x, event.y)
                    val hit = letterKeyBounds.firstOrNull { it.first.contains(event.x.toInt(), event.y.toInt()) }?.second
                    if (hit != null && (swipedChars.isEmpty() || swipedChars.last().toString() != hit)) {
                        swipedChars.append(hit)
                    }
                    return true
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                swipeTrailOverlay.clearTrail()
                if (isSwiping && swipedChars.length >= 2) {
                    val word = HinglishDictionary.matchSwipeWord(swipedChars.toString(), config.language)
                    listener?.onKeyText("$word ")
                    currentWord.clear()
                    updateSuggestions()
                    isSwiping = false
                    return true
                }
                isSwiping = false
            }
        }
        return false
    }

    private fun buildClipboardPanel() {
        clipboardPanel.removeAllViews()
        val mgr = clipboardManager
        val fg = if (config.darkMode) Color.WHITE else Color.parseColor("#1E293B")
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(4), dp(10), dp(6))
        }
        header.addView(TextView(context).apply {
            text = "Clipboard History"
            textSize = 13.5f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(fg)
        }, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(TextView(context).apply {
            text = "Clear Unpinned"
            textSize = 12f
            setTextColor(Color.parseColor("#F43F5E"))
            setOnClickListener {
                mgr?.clearUnpinned()
                buildClipboardPanel()
            }
        })
        clipboardPanel.addView(header)

        val entries = mgr?.loadEntries().orEmpty()
        if (entries.isEmpty()) {
            clipboardPanel.addView(TextView(context).apply {
                text = if (isPreviewOnly) "Clipboard preview (copy text or images to see them here)" else "No copied items yet"
                textSize = 12.5f
                setTextColor(fg)
                alpha = 0.7f
                gravity = Gravity.CENTER
                setPadding(dp(16), dp(40), dp(16), dp(40))
            })
            return
        }

        val scroll = ScrollView(context)
        val grid = GridLayout(context).apply {
            columnCount = 2
            setPadding(dp(6), 0, dp(6), dp(8))
        }
        val cardBg = if (config.darkMode) Color.parseColor("#22FFFFFF") else Color.parseColor("#D9FFFFFF")
        entries.forEach { entry ->
            val card = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(10), dp(8), dp(10), dp(8))
                background = GradientDrawable().apply {
                    setColor(cardBg)
                    cornerRadius = dp(12).toFloat()
                    setStroke(dp(1), if (entry.pinned) Color.parseColor("#F43F5E") else Color.parseColor("#22FFFFFF"))
                }
                setOnClickListener {
                    listener?.onPasteClipboard(entry)
                    activePanel = Panel.KEYS
                    syncPanelVisibility()
                }
            }
            if (entry.isImage) {
                val bmp = BitmapFactory.decodeFile(entry.imagePath)
                if (bmp != null) {
                    card.addView(ImageView(context).apply {
                        setImageBitmap(bmp)
                        scaleType = ImageView.ScaleType.CENTER_CROP
                    }, LinearLayout.LayoutParams(-1, dp(72)))
                }
            } else {
                card.addView(TextView(context).apply {
                    text = entry.text
                    textSize = 12f
                    maxLines = 3
                    setTextColor(fg)
                })
            }
            val actions = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.END
                setPadding(0, dp(4), 0, 0)
            }
            actions.addView(TextView(context).apply {
                text = if (entry.pinned) "📌" else "📍"
                textSize = 12f
                setPadding(dp(6), 0, dp(6), 0)
                setOnClickListener {
                    mgr?.togglePin(entry.id)
                    buildClipboardPanel()
                }
            })
            actions.addView(TextView(context).apply {
                text = "🗑"
                textSize = 12f
                setPadding(dp(6), 0, 0, 0)
                setOnClickListener {
                    mgr?.delete(entry.id)
                    buildClipboardPanel()
                }
            })
            card.addView(actions)
            val lp = GridLayout.LayoutParams().apply {
                width = 0
                columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                setMargins(dp(4), dp(4), dp(4), dp(4))
            }
            grid.addView(card, lp)
        }
        scroll.addView(grid)
        clipboardPanel.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
    }

    private fun buildEmojiPanel() {
        emojiPanel.removeAllViews()
        val emojis = listOf(
            "😀", "😂", "🥰", "😎", "🤩", "😭", "😡", "🤔",
            "👍", "👎", "👏", "🙏", "🔥", "✨", "🚀", "💯",
            "❤️", "💔", "🎉", "🥳", "🤝", "⚡", "🌟", "🎶"
        )
        val grid = GridLayout(context).apply {
            columnCount = 8
            setPadding(dp(8), dp(8), dp(8), dp(8))
        }
        emojis.forEach { e ->
            val tv = TextView(context).apply {
                text = e
                textSize = 22f
                gravity = Gravity.CENTER
                setPadding(dp(4), dp(8), dp(4), dp(8))
                setOnClickListener {
                    listener?.onKeyText(e)
                }
            }
            grid.addView(tv, GridLayout.LayoutParams().apply {
                width = 0
                columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
            })
        }
        emojiPanel.addView(grid)
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).roundToInt()
    private fun dp(v: Float): Int = (v * resources.displayMetrics.density).roundToInt()

    private class SwipeTrailOverlay(context: Context) : View(context) {
        private val path = Path()
        private var active = false
        private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            strokeWidth = 14f
            maskFilter = BlurMaskFilter(14f, BlurMaskFilter.Blur.NORMAL)
        }
        private val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            strokeWidth = 5f
            color = Color.WHITE
        }

        init {
            setLayerType(LAYER_TYPE_SOFTWARE, null)
        }

        fun setDarkMode(dark: Boolean) {
            glowPaint.color = if (dark) Color.parseColor("#FF2E93") else Color.parseColor("#00E5FF")
        }

        fun startTrail(x: Float, y: Float) {
            path.reset()
            path.moveTo(x, y)
            active = true
            invalidate()
        }

        fun addPoint(x: Float, y: Float) {
            path.lineTo(x, y)
            invalidate()
        }

        fun clearTrail() {
            active = false
            path.reset()
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            if (!active) return
            canvas.drawPath(path, glowPaint)
            canvas.drawPath(path, corePaint)
        }
    }
}
