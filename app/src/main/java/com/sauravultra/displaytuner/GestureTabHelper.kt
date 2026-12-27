package com.sauravultra.displaytuner

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.core.graphics.ColorUtils
import androidx.core.widget.NestedScrollView
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.slider.LabelFormatter
import com.google.android.material.slider.RangeSlider
import com.google.android.material.slider.Slider
import java.util.Locale
import kotlin.math.roundToInt

class GestureTabController(
    private val activity: Activity,
    private val pageGestures: LinearLayout,
    private val themedCards: MutableList<View>,
    private val themedInnerBoxes: MutableList<View>
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var suppressEvents = false

    private lateinit var tvStatusSummary: TextView
    private lateinit var switchEnabled: MaterialSwitch
    private lateinit var chipGroupPresets: ChipGroup
    private lateinit var chipQuickKill: Chip
    private lateinit var chipBalanced: Chip
    private lateinit var chipSafeHold: Chip

    private lateinit var tvHoldDuration: TextView
    private lateinit var sliderHoldDuration: Slider
    private lateinit var tvTriggerDistance: TextView
    private lateinit var sliderTriggerDistance: Slider
    private lateinit var tvVerticalArea: TextView
    private lateinit var rangeVerticalArea: RangeSlider
    private lateinit var tvEdgeWidth: TextView
    private lateinit var sliderEdgeWidth: Slider

    private lateinit var segLeft: TextView
    private lateinit var segRight: TextView
    private lateinit var segBoth: TextView

    private lateinit var tvWhitelistCount: TextView
    private lateinit var etSearchApps: EditText
    private lateinit var btnFilterWhitelisted: TextView
    private lateinit var appListContainer: LinearLayout
    private lateinit var whitelistInnerBox: LinearLayout

    private var showOnlyWhitelisted = false
    private var currentSearchQuery = ""
    private var allCandidateApps: List<WhitelistAppEntry> = emptyList()
    private var appsLoaded = false
    private var lastFlashAtMs = 0L

    fun build() {
        pageGestures.removeAllViews()
        buildStatusCard()
        buildControlsCard()
        buildWhitelistCard()
        buildUpiAutoDisableCard()
        syncFromPrefs()
        loadWhitelistAppsAsync()
    }

    fun refreshStatus() {
        val cfg = GestureKillPrefs.load(activity)
        val accOk = StatusBarOverlayPrefs.isAccessibilityEnabled(activity)
        val svcRunning = StatusBarOverlayService.isRunning()
        tvStatusSummary.text = buildString {
            append("• Accessibility: ")
            append(
                when {
                    !accOk -> "NOT ENABLED"
                    svcRunning && cfg.enabled -> "ACTIVE (${cfg.activeEdgeSide.label})"
                    svcRunning -> "READY (Switch OFF)"
                    else -> "CONNECTING..."
                }
            )
            append("\n• Trigger: Hold ")
            append(String.format(Locale.US, "%.1fs", cfg.holdDurationSec))
            append(" @ ${cfg.swipeTriggerPercent}% width | Slice ${cfg.verticalTopPercent}%–${cfg.verticalBottomPercent}%")
        }
    }

    fun syncFromPrefs() {
        val cfg = GestureKillPrefs.load(activity)
        suppressEvents = true
        try {
            switchEnabled.isChecked = cfg.enabled

            val holdTenths = (cfg.holdDurationSec * 10f).roundToInt().coerceIn(2, 30)
            sliderHoldDuration.value = holdTenths.toFloat()
            tvHoldDuration.text = String.format(Locale.US, "Hold Duration: %.1fs", holdTenths / 10f)

            val trigger = cfg.swipeTriggerPercent.coerceIn(25, 75)
            sliderTriggerDistance.value = trigger.toFloat()
            tvTriggerDistance.text = "Horizontal Swipe Trigger Distance: $trigger% of width"

            val top = cfg.verticalTopPercent.coerceIn(0, 90)
            val bot = cfg.verticalBottomPercent.coerceIn((top + 5).coerceAtMost(95), 95)
            rangeVerticalArea.setValues(top.toFloat(), bot.toFloat())
            tvVerticalArea.text = "Vertical Active Screen Area: $top% – $bot% of height"

            val width = cfg.edgeWidthDp.coerceIn(10, 32)
            sliderEdgeWidth.value = width.toFloat()
            tvEdgeWidth.text = "Edge Touch Width: $width dp"

            when (cfg.matchesPreset()) {
                GestureKillPreset.QUICK_KILL -> chipGroupPresets.check(chipQuickKill.id)
                GestureKillPreset.BALANCED -> chipGroupPresets.check(chipBalanced.id)
                GestureKillPreset.SAFE_HOLD -> chipGroupPresets.check(chipSafeHold.id)
                null -> chipGroupPresets.clearCheck()
            }

            styleEdgeSegmentButtons(cfg.activeEdgeSide)
        } finally {
            suppressEvents = false
        }
        refreshStatus()
        updateWhitelistCountLabel()
    }

    fun refreshThemeChrome() {
        val palette = ThemeEngine.resolvePalette(activity)
        val cfg = GestureKillPrefs.load(activity)
        styleEdgeSegmentButtons(cfg.activeEdgeSide)
        ThemeEngine.applyPillSurface(
            btnFilterWhitelisted,
            if (showOnlyWhitelisted) palette.primary else palette.primaryContainer,
            ColorUtils.setAlphaComponent(palette.accentText, 85),
            999f,
            palette.primary
        )
        btnFilterWhitelisted.setTextColor(if (showOnlyWhitelisted) palette.onPrimary else palette.accentText)
        etSearchApps.setTextColor(palette.textPrimary)
        etSearchApps.setHintTextColor(palette.textSecondary)
        ThemeEngine.applyInnerSurface(etSearchApps, palette)
        renderFilteredAppRows()
    }

    private fun buildStatusCard() {
        val card = createCard().apply {
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(14) }
        }
        card.addView(TextView(activity).apply {
            text = "Long-Swipe to Force Stop (Rootless)"
            textSize = 16.5f
            setTypeface(typeface, Typeface.BOLD)
        })
        card.addView(TextView(activity).apply {
            text = "Swipe inward halfway from an invisible edge and hold to Force Stop the active app without root or Shizuku. Short swipes trigger normal Back navigation cleanly."
            textSize = 12f
            alpha = 0.82f
            setPadding(0, dp(4), 0, dp(8))
        })

        tvStatusSummary = TextView(activity).apply {
            textSize = 12f
            setPadding(dp(10), dp(8), dp(10), dp(8))
        }
        themedInnerBoxes += tvStatusSummary
        card.addView(tvStatusSummary, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) })

        val btnRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        btnRow.addView(
            MaterialButton(activity).apply {
                text = "Accessibility"
                tag = "tonal_btn"
                setOnClickListener {
                    runCatching { activity.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                        .onFailure { toast("Could not open Accessibility Settings.") }
                }
            },
            LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(6) }
        )
        btnRow.addView(
            MaterialButton(activity).apply {
                text = "Allow Restricted"
                strokeWidth = dp(1)
                setOnClickListener {
                    val intent = Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:${activity.packageName}")
                    )
                    runCatching { activity.startActivity(intent) }
                        .onFailure { toast("Could not open App Info.") }
                }
            },
            LinearLayout.LayoutParams(0, -2, 1f)
        )
        card.addView(btnRow)

        switchEnabled = MaterialSwitch(activity).apply {
            text = "Enable Long-Swipe to Force Stop"
            setOnCheckedChangeListener { _, isChecked ->
                if (suppressEvents) return@setOnCheckedChangeListener
                val cur = GestureKillPrefs.load(activity)
                GestureKillPrefs.save(activity, cur.copy(enabled = isChecked))
                if (isChecked && !StatusBarOverlayPrefs.isAccessibilityEnabled(activity)) {
                    toast("Enable Accessibility Service for ColorOS Display & Font Tuner first.")
                }
                refreshStatus()
            }
        }
        card.addView(switchEnabled, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })

        pageGestures.addView(card)
    }

    private fun buildControlsCard() {
        val card = createCard().apply {
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(14) }
        }
        val hdrRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        hdrRow.addView(
            TextView(activity).apply {
                text = "Presets & Sensitivity"
                textSize = 16f
                setTypeface(typeface, Typeface.BOLD)
            },
            LinearLayout.LayoutParams(0, -2, 1f)
        )
        val btnReset = MaterialButton(activity).apply {
            text = "Reset to Defaults"
            strokeWidth = dp(1)
            setOnClickListener {
                GestureKillPrefs.resetThresholdsToDefault(activity)
                syncFromPrefs()
                flashZonesThrottled(force = true)
                toast("Reset gesture thresholds to Balanced defaults.")
            }
        }
        hdrRow.addView(btnReset)
        card.addView(hdrRow)

        chipGroupPresets = ChipGroup(activity).apply {
            isSingleSelection = true
            isSingleLine = true
        }
        fun makePresetChip(preset: GestureKillPreset): Chip = Chip(activity).apply {
            id = View.generateViewId()
            text = preset.label
            isCheckable = true
            setOnClickListener {
                if (suppressEvents) return@setOnClickListener
                val cur = GestureKillPrefs.load(activity)
                GestureKillPrefs.save(
                    activity,
                    cur.copy(
                        holdDurationSec = preset.holdSec,
                        swipeTriggerPercent = preset.triggerPercent,
                        verticalTopPercent = preset.topPercent,
                        verticalBottomPercent = preset.bottomPercent
                    )
                )
                syncFromPrefs()
                flashZonesThrottled(force = true)
                toast("Applied '${preset.label}' preset.")
            }
        }
        chipQuickKill = makePresetChip(GestureKillPreset.QUICK_KILL)
        chipBalanced = makePresetChip(GestureKillPreset.BALANCED)
        chipSafeHold = makePresetChip(GestureKillPreset.SAFE_HOLD)
        chipGroupPresets.addView(chipQuickKill)
        chipGroupPresets.addView(chipBalanced)
        chipGroupPresets.addView(chipSafeHold)
        card.addView(chipGroupPresets, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })

        // 1. Hold Duration (0.2s - 3.0s, step 0.1s)
        tvHoldDuration = TextView(activity).apply {
            textSize = 13.5f
            setPadding(0, dp(10), 0, 0)
        }
        sliderHoldDuration = Slider(activity).apply {
            valueFrom = 2f
            valueTo = 30f
            stepSize = 1f
            value = 6f
            labelBehavior = LabelFormatter.LABEL_WITHIN_BOUNDS
            setLabelFormatter { v -> String.format(Locale.US, "%.1fs", v / 10f) }
            addOnChangeListener { _, value, fromUser ->
                val tenths = value.roundToInt().coerceIn(2, 30)
                val sec = tenths / 10f
                tvHoldDuration.text = String.format(Locale.US, "Hold Duration: %.1fs", sec)
                if (fromUser && !suppressEvents) {
                    val cur = GestureKillPrefs.load(activity)
                    GestureKillPrefs.save(activity, cur.copy(holdDurationSec = sec))
                    updatePresetCheckOnly(GestureKillPrefs.load(activity))
                    refreshStatus()
                }
            }
        }
        card.addView(tvHoldDuration)
        card.addView(sliderHoldDuration)

        // 2. Horizontal Swipe Trigger Distance (25% - 75%, step 5%)
        tvTriggerDistance = TextView(activity).apply {
            textSize = 13.5f
            setPadding(0, dp(8), 0, 0)
        }
        sliderTriggerDistance = Slider(activity).apply {
            valueFrom = 25f
            valueTo = 75f
            stepSize = 5f
            value = 50f
            setLabelFormatter { v -> "${v.roundToInt()}%" }
            addOnChangeListener { _, value, fromUser ->
                val pct = value.roundToInt().coerceIn(25, 75)
                tvTriggerDistance.text = "Horizontal Swipe Trigger Distance: $pct% of width"
                if (fromUser && !suppressEvents) {
                    val cur = GestureKillPrefs.load(activity)
                    GestureKillPrefs.save(activity, cur.copy(swipeTriggerPercent = pct))
                    updatePresetCheckOnly(GestureKillPrefs.load(activity))
                    refreshStatus()
                }
            }
        }
        card.addView(tvTriggerDistance)
        card.addView(sliderTriggerDistance)

        // 3. Vertical Active Screen Area RangeSlider (0% - 95%, default 15% - 85%)
        tvVerticalArea = TextView(activity).apply {
            textSize = 13.5f
            setPadding(0, dp(8), 0, 0)
        }
        rangeVerticalArea = RangeSlider(activity).apply {
            valueFrom = 0f
            valueTo = 95f
            stepSize = 5f
            setMinSeparationValue(10f)
            setValues(15f, 85f)
            setLabelFormatter { v -> "${v.roundToInt()}%" }
            addOnChangeListener { slider, _, fromUser ->
                val vals = slider.values
                if (vals.size >= 2) {
                    val top = vals[0].roundToInt().coerceIn(0, 90)
                    val bottom = vals[1].roundToInt().coerceIn((top + 5).coerceAtMost(95), 95)
                    tvVerticalArea.text = "Vertical Active Screen Area: $top% – $bottom% of height"
                    if (fromUser && !suppressEvents) {
                        val cur = GestureKillPrefs.load(activity)
                        GestureKillPrefs.save(
                            activity,
                            cur.copy(verticalTopPercent = top, verticalBottomPercent = bottom)
                        )
                        updatePresetCheckOnly(GestureKillPrefs.load(activity))
                        refreshStatus()
                        flashZonesThrottled(force = false)
                    }
                }
            }
            addOnSliderTouchListener(object : RangeSlider.OnSliderTouchListener {
                override fun onStartTrackingTouch(slider: RangeSlider) {
                    flashZonesThrottled(force = true)
                }

                override fun onStopTrackingTouch(slider: RangeSlider) {
                    flashZonesThrottled(force = true)
                }
            })
        }
        card.addView(tvVerticalArea)
        card.addView(rangeVerticalArea)

        // 4. Edge Touch Width (10dp - 32dp, step 2dp)
        tvEdgeWidth = TextView(activity).apply {
            textSize = 13.5f
            setPadding(0, dp(8), 0, 0)
        }
        sliderEdgeWidth = Slider(activity).apply {
            valueFrom = 10f
            valueTo = 32f
            stepSize = 2f
            value = 16f
            setLabelFormatter { v -> "${v.roundToInt()}dp" }
            addOnChangeListener { _, value, fromUser ->
                val w = value.roundToInt().coerceIn(10, 32)
                tvEdgeWidth.text = "Edge Touch Width: $w dp"
                if (fromUser && !suppressEvents) {
                    val cur = GestureKillPrefs.load(activity)
                    GestureKillPrefs.save(activity, cur.copy(edgeWidthDp = w))
                    flashZonesThrottled(force = false)
                }
            }
            addOnSliderTouchListener(object : Slider.OnSliderTouchListener {
                override fun onStartTrackingTouch(slider: Slider) {
                    flashZonesThrottled(force = true)
                }

                override fun onStopTrackingTouch(slider: Slider) {
                    flashZonesThrottled(force = true)
                }
            })
        }
        card.addView(tvEdgeWidth)
        card.addView(sliderEdgeWidth)

        // 5. Active Edge Side Segmented Control (Left Only | Right Only | Both Edges)
        card.addView(TextView(activity).apply {
            text = "Active Edge Side"
            textSize = 13.5f
            setPadding(0, dp(10), 0, dp(6))
        })
        val segRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        fun makeSegment(side: GestureEdgeSide, marginRight: Int): TextView = TextView(activity).apply {
            text = side.label
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            tag = "keep_text_color"
            setPadding(dp(8), dp(10), dp(8), dp(10))
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = marginRight }
            setOnClickListener {
                val cur = GestureKillPrefs.load(activity)
                GestureKillPrefs.save(activity, cur.copy(activeEdgeSide = side))
                styleEdgeSegmentButtons(side)
                refreshStatus()
                flashZonesThrottled(force = true)
            }
        }
        segLeft = makeSegment(GestureEdgeSide.LEFT, dp(6))
        segRight = makeSegment(GestureEdgeSide.RIGHT, dp(6))
        segBoth = makeSegment(GestureEdgeSide.BOTH, 0)
        segRow.addView(segLeft)
        segRow.addView(segRight)
        segRow.addView(segBoth)
        card.addView(segRow)

        // 6. Extra trigger: swipe up / down inside the edge zone closes the app at once.
        card.addView(TextView(activity).apply {
            text = "Swipe up / down in the edge zone to close"
            textSize = 13.5f
            setPadding(0, dp(14), 0, dp(2))
        })
        card.addView(TextView(activity).apply {
            text = "Closes the app as soon as you lift your finger, with no hold. Scrolling that starts in the edge zone stops passing through in the chosen direction."
            textSize = 11.5f
            alpha = 0.75f
            setPadding(0, 0, 0, dp(6))
        })
        val vRow = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
        VerticalKillMode.entries.forEachIndexed { i, mode ->
            val seg = TextView(activity).apply {
                text = mode.label
                textSize = 12f
                setTypeface(null, Typeface.BOLD)
                gravity = Gravity.CENTER
                maxLines = 1
                tag = "keep_text_color"
                setPadding(dp(4), dp(10), dp(4), dp(10))
                layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply {
                    marginEnd = if (i < VerticalKillMode.entries.size - 1) dp(6) else 0
                }
                setOnClickListener {
                    val cur = GestureKillPrefs.load(activity)
                    GestureKillPrefs.save(activity, cur.copy(verticalKill = mode))
                    styleVerticalSegments()
                }
            }
            verticalSegs += mode to seg
            vRow.addView(seg)
        }
        card.addView(vRow)
        styleVerticalSegments()

        card.addView(
            MaterialButton(activity).apply {
                text = "Flash Active Zones (1.5s)"
                tag = "tonal_btn"
                setOnClickListener {
                    if (!StatusBarOverlayService.flashEdgeGestureZones(1500L)) {
                        toast("Enable Accessibility Service first to flash screen edge zones.")
                    }
                }
            },
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) }
        )

        pageGestures.addView(card)
    }

    private fun buildWhitelistCard() {
        val card = createCard().apply {
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(16) }
        }
        val titleRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        titleRow.addView(
            TextView(activity).apply {
                text = "Excluded Apps (Whitelist)"
                textSize = 16f
                setTypeface(typeface, Typeface.BOLD)
            },
            LinearLayout.LayoutParams(0, -2, 1f)
        )
        tvWhitelistCount = TextView(activity).apply {
            textSize = 12f
            alpha = 0.85f
            setTypeface(typeface, Typeface.BOLD)
        }
        titleRow.addView(tvWhitelistCount)
        card.addView(titleRow)

        val defaultHome = LauncherDockPrefs.resolveDefaultLauncherPackage(activity) ?: "Default Home Launcher"
        card.addView(TextView(activity).apply {
            text = "Protected & always auto-excluded: SystemUI, Settings, this tuner app, and $defaultHome. Swiping on a whitelisted app cancels the kill safely with a subtle toast."
            textSize = 11.5f
            alpha = 0.8f
            setPadding(0, dp(4), 0, dp(10))
        })

        val filterRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        etSearchApps = EditText(activity).apply {
            hint = "Search user or media apps..."
            textSize = 13.5f
            isSingleLine = true
            setPadding(dp(12), dp(9), dp(12), dp(9))
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                override fun afterTextChanged(s: Editable?) {
                    currentSearchQuery = s?.toString().orEmpty().trim()
                    renderFilteredAppRows()
                }
            })
        }
        themedInnerBoxes += etSearchApps
        filterRow.addView(etSearchApps, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(8) })

        btnFilterWhitelisted = TextView(activity).apply {
            text = "All Apps"
            textSize = 11.5f
            setTypeface(null, Typeface.BOLD)
            tag = "keep_text_color"
            setPadding(dp(12), dp(9), dp(12), dp(9))
            setOnClickListener {
                showOnlyWhitelisted = !showOnlyWhitelisted
                btnFilterWhitelisted.text = if (showOnlyWhitelisted) "Whitelisted" else "All Apps"
                refreshThemeChrome()
            }
        }
        filterRow.addView(btnFilterWhitelisted)
        card.addView(filterRow, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })

        whitelistInnerBox = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), dp(6), dp(8), dp(6))
        }
        themedInnerBoxes += whitelistInnerBox

        appListContainer = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
        }
        appListContainer.addView(TextView(activity).apply {
            text = "Loading installed user & media apps..."
            textSize = 12.5f
            alpha = 0.78f
            setPadding(dp(8), dp(14), dp(8), dp(14))
        })

        val nestedListScroll = NestedScrollView(activity).apply {
            isNestedScrollingEnabled = true
            addView(appListContainer, ViewGroup.LayoutParams(-1, -2))
        }
        whitelistInnerBox.addView(nestedListScroll, LinearLayout.LayoutParams(-1, dp(290)))
        card.addView(whitelistInnerBox)

        card.addView(
            MaterialButton(activity).apply {
                text = "Open Full-Screen App Whitelist"
                strokeWidth = dp(1)
                setOnClickListener { showFullScreenWhitelistDialog() }
            },
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) }
        )

        pageGestures.addView(card)
    }

    private fun loadWhitelistAppsAsync() {
        Thread {
            val loaded = GestureKillPrefs.loadCandidateWhitelistApps(activity)
            mainHandler.post {
                if (activity.isDestroyed || activity.isFinishing) return@post
                allCandidateApps = loaded
                appsLoaded = true
                updateWhitelistCountLabel()
                renderFilteredAppRows()
            }
        }.start()
    }

    private fun renderFilteredAppRows() {
        if (!::appListContainer.isInitialized) return
        if (!appsLoaded) return
        populateAppRowsInto(appListContainer, currentSearchQuery, showOnlyWhitelisted)
    }

    private fun populateAppRowsInto(
        container: LinearLayout,
        query: String,
        whitelistedOnly: Boolean
    ) {
        container.removeAllViews()
        val whitelistSet = GestureKillPrefs.load(activity).whitelistPackages
        val q = query.lowercase(Locale.ROOT)
        val filtered = allCandidateApps.filter { app ->
            val excluded = app.packageName in whitelistSet
            val matchesFilter = !whitelistedOnly || excluded
            val matchesQuery = q.isEmpty() ||
                app.label.lowercase(Locale.ROOT).contains(q) ||
                app.packageName.lowercase(Locale.ROOT).contains(q)
            matchesFilter && matchesQuery
        }

        if (filtered.isEmpty()) {
            val palette = ThemeEngine.resolvePalette(activity)
            container.addView(TextView(activity).apply {
                text = if (whitelistedOnly) "No apps whitelisted yet." else "No matching apps found."
                textSize = 12.5f
                setTextColor(palette.textSecondary)
                setPadding(dp(10), dp(16), dp(10), dp(16))
            })
            return
        }

        val palette = ThemeEngine.resolvePalette(activity)
        filtered.forEach { entry ->
            val row = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(6), dp(7), dp(6), dp(7))
            }
            val iconView = ImageView(activity).apply {
                if (entry.icon != null) setImageDrawable(entry.icon)
                else setImageResource(android.R.drawable.sym_def_app_icon)
                scaleType = ImageView.ScaleType.FIT_CENTER
            }
            row.addView(iconView, LinearLayout.LayoutParams(dp(34), dp(34)).apply { marginEnd = dp(10) })

            val textCol = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
            }
            textCol.addView(TextView(activity).apply {
                text = entry.label
                textSize = 13.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(palette.textPrimary)
                maxLines = 1
            })
            textCol.addView(TextView(activity).apply {
                text = entry.packageName
                textSize = 11f
                setTextColor(palette.textSecondary)
                maxLines = 1
            })
            row.addView(textCol, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(8) })

            val sw = MaterialSwitch(activity).apply {
                isChecked = entry.packageName in whitelistSet
                thumbTintList = ColorStateList(
                    arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                    intArrayOf(palette.onPrimary, palette.textSecondary)
                )
                trackTintList = ColorStateList(
                    arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                    intArrayOf(palette.primary, ColorUtils.setAlphaComponent(palette.surfaceElevated, 220))
                )
                setOnCheckedChangeListener { _, checked ->
                    GestureKillPrefs.setPackageWhitelisted(activity, entry.packageName, checked)
                    updateWhitelistCountLabel()
                }
            }
            row.addView(sw)
            row.setOnClickListener { sw.toggle() }
            container.addView(row)
        }
    }

    private fun showFullScreenWhitelistDialog() {
        val palette = ThemeEngine.resolvePalette(activity)
        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(10), dp(16), dp(6))
        }
        val searchBox = EditText(activity).apply {
            hint = "Search user or media apps..."
            textSize = 13.5f
            isSingleLine = true
            setTextColor(palette.textPrimary)
            setHintTextColor(palette.textSecondary)
            setPadding(dp(12), dp(9), dp(12), dp(9))
        }
        ThemeEngine.applyInnerSurface(searchBox, palette)
        root.addView(searchBox, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })

        val modalList = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
        }
        populateAppRowsInto(modalList, "", whitelistedOnly = false)
        searchBox.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                populateAppRowsInto(modalList, s?.toString().orEmpty().trim(), whitelistedOnly = false)
            }
        })
        root.addView(ScrollView(activity).apply {
            addView(modalList)
        }, LinearLayout.LayoutParams(-1, dp(420)))

        val dialog = MaterialAlertDialogBuilder(activity)
            .setTitle("Excluded Apps (Whitelist)")
            .setView(root)
            .setPositiveButton("Done") { _, _ ->
                renderFilteredAppRows()
                updateWhitelistCountLabel()
            }
            .create()
        dialog.show()
        ThemePaletteManager.applyDialogGlassBlur(dialog)
    }

    private fun updateWhitelistCountLabel() {
        if (!::tvWhitelistCount.isInitialized) return
        val count = GestureKillPrefs.load(activity).whitelistPackages.size
        tvWhitelistCount.text = "$count whitelisted"
    }

    private fun updatePresetCheckOnly(cfg: GestureKillConfig) {
        suppressEvents = true
        try {
            when (cfg.matchesPreset()) {
                GestureKillPreset.QUICK_KILL -> chipGroupPresets.check(chipQuickKill.id)
                GestureKillPreset.BALANCED -> chipGroupPresets.check(chipBalanced.id)
                GestureKillPreset.SAFE_HOLD -> chipGroupPresets.check(chipSafeHold.id)
                null -> chipGroupPresets.clearCheck()
            }
        } finally {
            suppressEvents = false
        }
    }

    private val verticalSegs = mutableListOf<Pair<VerticalKillMode, TextView>>()

    private fun styleVerticalSegments() {
        val palette = ThemeEngine.resolvePalette(activity)
        val active = GestureKillPrefs.load(activity).verticalKill
        verticalSegs.forEach { (mode, btn) ->
            val selected = mode == active
            val fill = if (selected) palette.primary else palette.surfaceElevated
            val stroke = if (selected) palette.primary else palette.strokeColor
            ThemeEngine.applyPillSurface(btn, fill, stroke, cornerDp = 14f, rippleTint = palette.primary)
            btn.setTextColor(if (selected) palette.onPrimary else palette.textPrimary)
        }
    }

    private fun styleEdgeSegmentButtons(activeSide: GestureEdgeSide) {
        styleVerticalSegments()
        if (!::segLeft.isInitialized) return
        val palette = ThemeEngine.resolvePalette(activity)
        listOf(
            segLeft to GestureEdgeSide.LEFT,
            segRight to GestureEdgeSide.RIGHT,
            segBoth to GestureEdgeSide.BOTH
        ).forEach { (btn, side) ->
            val selected = side == activeSide
            val fill = if (selected) palette.primary else palette.surfaceElevated
            val stroke = if (selected) palette.primary else palette.strokeColor
            ThemeEngine.applyPillSurface(btn, fill, stroke, cornerDp = 14f, rippleTint = palette.primary)
            btn.setTextColor(if (selected) palette.onPrimary else palette.textPrimary)
        }
    }

    private fun flashZonesThrottled(force: Boolean) {
        val now = System.currentTimeMillis()
        if (!force && now - lastFlashAtMs < 140L) return
        lastFlashAtMs = now
        StatusBarOverlayService.flashEdgeGestureZones(1500L)
    }

    private fun buildUpiAutoDisableCard() {
        val card = createCard().apply {
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(16) }
        }
        card.addView(TextView(activity).apply {
            text = "UPI / Banking Auto-Disable"
            textSize = 16f
            setTypeface(typeface, Typeface.BOLD)
        })
        card.addView(TextView(activity).apply {
            text = "Automatically turns off AccessibilityService (disableSelf) when a selected UPI or banking app opens so it doesn't block you. Re-enable Accessibility in Settings after finishing."
            textSize = 11.5f
            alpha = 0.8f
            setPadding(0, dp(4), 0, dp(10))
        })

        val switchUpi = MaterialSwitch(activity).apply {
            text = "Auto-disable Accessibility on UPI apps"
            isChecked = GestureKillPrefs.isAutoDisableOnUpiEnabled(activity)
            setOnCheckedChangeListener { _, checked ->
                GestureKillPrefs.setAutoDisableOnUpiEnabled(activity, checked)
                toast(if (checked) "UPI auto-disable enabled" else "UPI auto-disable off")
            }
        }
        card.addView(switchUpi, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })

        val btnSelectUpiApps = MaterialButton(activity).apply {
            text = "Select UPI / Banking Apps (${GestureKillPrefs.getUpiAutoDisablePackages(activity).size})"
            tag = "tonal_btn"
            setOnClickListener {
                showUpiAppsDialog { count ->
                    text = "Select UPI / Banking Apps ($count)"
                }
            }
        }
        card.addView(btnSelectUpiApps, LinearLayout.LayoutParams(-1, dp(42)))
        pageGestures.addView(card)
    }

    private fun showUpiAppsDialog(onUpdated: (Int) -> Unit) {
        toast("Loading installed apps...")
        Thread {
            val apps = GestureKillPrefs.loadCandidateUpiApps(activity)
            val selected = GestureKillPrefs.getUpiAutoDisablePackages(activity).toMutableSet()
            activity.runOnUiThread {
                if (activity.isFinishing || activity.isDestroyed) return@runOnUiThread
                val labels = apps.map { "${it.label} (${it.packageName})" }.toTypedArray()
                val checked = BooleanArray(apps.size) { i -> apps[i].packageName in selected }
                val dialog = MaterialAlertDialogBuilder(activity)
                    .setTitle("UPI / Banking Auto-Disable Apps")
                    .setMultiChoiceItems(labels, checked) { _, which, isChecked ->
                        val pkg = apps[which].packageName
                        if (isChecked) selected.add(pkg) else selected.remove(pkg)
                    }
                    .setPositiveButton("Save") { _, _ ->
                        GestureKillPrefs.setUpiAutoDisablePackages(activity, selected)
                        onUpdated(selected.size)
                        toast("Saved ${selected.size} UPI/banking apps")
                    }
                    .setNegativeButton("Cancel", null)
                    .create()
                dialog.show()
                ThemePaletteManager.applyDialogGlassBlur(dialog)
            }
        }.start()
    }

    private fun createCard(): LinearLayout {
        val card = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(15), dp(16), dp(15))
        }
        themedCards += card
        return card
    }

    private fun dp(value: Int): Int =
        (value * activity.resources.displayMetrics.density).roundToInt()

    private fun toast(msg: String) {
        Toast.makeText(activity, msg, Toast.LENGTH_SHORT).show()
    }
}
