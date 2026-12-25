package com.sauravultra.displaytuner

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.graphics.ColorUtils
import com.google.android.material.materialswitch.MaterialSwitch

/**
 * Full UltraMx-Player inspired Theme Studio & Custom HSV Multi-Color Picker.
 */
object ThemeStudioHelper {

    private data class DraftThemeState(
        var palette: AppPalette,
        var brightness: AppThemeMode,
        var pitchBlack: Boolean,
        var accent: AccentColor,
        var customHex: Int,
        var dualToneHeader: Boolean,
        var dualToneBlur: Int,
        var dualToneLiquid: Int,
        var cardShape: CardShape,
        var cardSurface: CardSurfaceStyle,
        var cardBorder: Boolean,
        var bottomBarStyle: BottomBarStyle,
        var bottomBarSurface: CardSurfaceStyle,
        var bottomBarBlur: Boolean,
        var bottomBarBlurIntensity: Int,
        var bottomBarLiquidIntensity: Int,
        var sliderStyle: SliderStyle,
        var progressThicknessDp: Int,
        var fontStyle: AppFontStyle,
        var navMode: String,
        var optionMode: String
    ) {
        fun resolvePreviewPalette(context: Context): ResolvedThemePalette {
            val systemDark = (context.resources.configuration.uiMode and
                android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES
            val isDark = when (brightness) {
                AppThemeMode.SYSTEM -> systemDark
                AppThemeMode.LIGHT -> false
                AppThemeMode.DARK, AppThemeMode.AMOLED -> true
            }
            val isAmoled = brightness == AppThemeMode.AMOLED || (isDark && pitchBlack)
            val isMono = palette == AppPalette.MONOCHROME
            val primary = when {
                isMono && customHex == 0 -> if (isDark) Color.parseColor("#E4E4E7") else Color.parseColor("#27272A")
                customHex != 0 -> customHex
                else -> accent.primaryHex
            }
            val secondary = if (isMono && customHex == 0) {
                if (isDark) Color.parseColor("#A1A1AA") else Color.parseColor("#52525B")
            } else if (customHex != 0) {
                ColorUtils.blendARGB(customHex, Color.WHITE, 0.28f)
            } else {
                accent.secondaryHex
            }
            val accentText = if (isDark && !isMono) ColorUtils.blendARGB(primary, Color.WHITE, 0.28f) else primary
            val primaryContainer = if (isMono && customHex == 0) {
                if (isDark) Color.parseColor("#27272A") else Color.parseColor("#E4E4E7")
            } else if (customHex != 0) {
                if (isDark) ColorUtils.blendARGB(customHex, Color.BLACK, 0.65f)
                else ColorUtils.blendARGB(customHex, Color.WHITE, 0.80f)
            } else {
                if (isDark) accent.containerDarkHex else accent.containerLightHex
            }
            val onPrimary = if (ColorUtils.calculateLuminance(primary) > 0.45) Color.parseColor("#111827") else Color.WHITE
            val bg = when {
                isAmoled -> Color.BLACK
                isMono && isDark -> Color.parseColor("#0B0B0E")
                isMono -> Color.parseColor("#F5F5F7")
                isDark && palette == AppPalette.FLUID_GLASS -> Color.parseColor("#080D16")
                isDark -> Color.parseColor("#0F131A")
                palette == AppPalette.FLUID_GLASS || palette == AppPalette.COLORFUL -> Color.parseColor("#ECF3FB")
                else -> Color.parseColor("#F1F5FA")
            }
            val surface = when {
                isAmoled -> Color.parseColor("#0D1017")
                isMono && isDark -> Color.parseColor("#141418")
                isMono -> Color.WHITE
                isDark -> Color.parseColor("#131B2B")
                else -> Color.WHITE
            }
            val surfaceElevated = when {
                isAmoled -> Color.parseColor("#151A24")
                isMono && isDark -> Color.parseColor("#1D1D23")
                isMono -> Color.parseColor("#EAEAEF")
                isDark -> Color.parseColor("#1C273D")
                else -> Color.parseColor("#F4F8FF")
            }
            val surfaceGlass = if (palette == AppPalette.FLUID_GLASS || palette == AppPalette.COLORFUL) {
                ColorUtils.setAlphaComponent(if (isDark) surfaceElevated else Color.WHITE, if (isDark) 212 else 224)
            } else surface
            val stroke = if (isDark) Color.parseColor("#38FFFFFF") else Color.parseColor("#2A0F172A")
            val tp = if (isDark) Color.parseColor("#F8FAFC") else Color.parseColor("#0F172A")
            val ts = if (isDark) Color.parseColor("#94A3B8") else Color.parseColor("#475569")

            return ResolvedThemePalette(
                designStyle = palette,
                isDark = isDark,
                isAmoled = isAmoled,
                background = bg,
                backgroundAccentTop = ColorUtils.blendARGB(bg, primary, if (isDark) 0.16f else 0.12f),
                surface = surface,
                surfaceElevated = surfaceElevated,
                surfaceGlass = surfaceGlass,
                strokeColor = stroke,
                primary = primary,
                secondary = secondary,
                accentText = accentText,
                primaryContainer = primaryContainer,
                onPrimary = onPrimary,
                textPrimary = tp,
                textSecondary = ts,
                cornerRadiusDp = cardShape.cornerDp,
                cardShape = cardShape,
                cardSurfaceStyle = cardSurface,
                cardBorderEnabled = cardBorder
            )
        }
    }

    fun showThemeStudioDialog(
        context: Context,
        currentNavMode: String,
        currentOptionMode: String,
        onApplied: (navMode: String, optionMode: String) -> Unit
    ) {
        val d = context.resources.displayMetrics.density
        val state = DraftThemeState(
            palette = ThemePaletteManager.getSelectedPalette(context),
            brightness = ThemePaletteManager.getThemeMode(context),
            pitchBlack = ThemePaletteManager.isPitchBlackEnabled(context),
            accent = ThemePaletteManager.getSelectedAccent(context),
            customHex = ThemePaletteManager.getCustomAccentHex(context),
            dualToneHeader = ThemePaletteManager.isDualToneHeaderEnabled(context),
            dualToneBlur = ThemePaletteManager.getDualToneBlurIntensity(context),
            dualToneLiquid = ThemePaletteManager.getDualToneLiquidIntensity(context),
            cardShape = ThemePaletteManager.getCardShape(context),
            cardSurface = ThemePaletteManager.getCardSurfaceStyle(context),
            cardBorder = ThemePaletteManager.isCardBorderEnabled(context),
            bottomBarStyle = ThemePaletteManager.getBottomBarStyle(context),
            bottomBarSurface = ThemePaletteManager.getBottomBarSurfaceStyle(context),
            bottomBarBlur = ThemePaletteManager.isBottomBarBlurEnabled(context),
            bottomBarBlurIntensity = ThemePaletteManager.getBottomBarBlurIntensity(context),
            bottomBarLiquidIntensity = ThemePaletteManager.getBottomBarLiquidIntensity(context),
            sliderStyle = ThemePaletteManager.getSliderStyle(context),
            progressThicknessDp = ThemePaletteManager.getProgressThicknessDp(context),
            fontStyle = ThemePaletteManager.getAppFontStyle(context),
            navMode = currentNavMode,
            optionMode = currentOptionMode
        )

        val dialogShell = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * d).toInt(), (16 * d).toInt(), (16 * d).toInt(), (12 * d).toInt())
        }

        val headerRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, (10 * d).toInt())
        }
        val titleTv = TextView(context).apply {
            text = "Theme Studio"
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        }
        val subtitleBadge = TextView(context).apply {
            text = "ColorOS 17"
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            setPadding((10 * d).toInt(), (4 * d).toInt(), (10 * d).toInt(), (4 * d).toInt())
        }
        headerRow.addView(titleTv)
        headerRow.addView(subtitleBadge)
        dialogShell.addView(headerRow)

        val body = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((2 * d).toInt(), 0, (2 * d).toInt(), (8 * d).toInt())
        }

        val scroll = ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(-1, 0, 1f)
            addView(body)
        }
        dialogShell.addView(scroll)

        val btnRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            setPadding(0, (10 * d).toInt(), 0, 0)
        }
        dialogShell.addView(btnRow)

        val dialog = AlertDialog.Builder(context)
            .setView(dialogShell)
            .create()
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        lateinit var rebuildBody: () -> Unit

        rebuildBody = {
            val previewPalette = state.resolvePreviewPalette(context)
            ThemeEngine.applyCardSurface(dialogShell, previewPalette, cornerDp = 24f, elevated = true, showBorder = true)
            titleTv.setTextColor(previewPalette.textPrimary)
            subtitleBadge.text = state.palette.label
            subtitleBadge.setTextColor(previewPalette.accentText)
            ThemeEngine.applyPillSurface(
                subtitleBadge,
                previewPalette.primaryContainer,
                ColorUtils.setAlphaComponent(previewPalette.accentText, 80)
            )

            body.removeAllViews()

            // Live Preview Card (UltraMx Studio style)
            val previewStage = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding((12 * d).toInt(), (12 * d).toInt(), (12 * d).toInt(), (12 * d).toInt())
                layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = (12 * d).toInt() }
            }
            previewStage.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 18f * d
                setColor(previewPalette.background)
                setStroke((1 * d).toInt().coerceAtLeast(1), previewPalette.strokeColor)
            }

            val miniHeader = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding((12 * d).toInt(), (8 * d).toInt(), (12 * d).toInt(), (8 * d).toInt())
                layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = (8 * d).toInt() }
            }
            ThemeEngine.applyDualToneGlassHeader(
                miniHeader, previewPalette, state.dualToneHeader, null, state.dualToneBlur, state.dualToneLiquid
            )
            miniHeader.addView(TextView(context).apply {
                text = "Dual-Tone Glass Header Preview"
                textSize = 12f
                setTypeface(null, Typeface.BOLD)
                setTextColor(previewPalette.textPrimary)
            })
            previewStage.addView(miniHeader)

            val miniCard = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding((12 * d).toInt(), (10 * d).toInt(), (12 * d).toInt(), (10 * d).toInt())
            }
            val customCardTint = if (state.palette == AppPalette.COLORFUL) previewPalette.primary else null
            ThemeEngine.applyCardSurface(
                miniCard, previewPalette,
                cornerDp = state.cardShape.cornerDp,
                showBorder = state.cardBorder,
                customTint = customCardTint
            )
            miniCard.addView(TextView(context).apply {
                text = "${state.cardShape.label} • ${state.cardSurface.label} • ${if (state.customHex != 0) "Custom HSV" else state.accent.label}"
                textSize = 13f
                setTypeface(null, Typeface.BOLD)
                setTextColor(previewPalette.textPrimary)
            })
            miniCard.addView(TextView(context).apply {
                text = "Font: ${state.fontStyle.label} • Nav: ${state.bottomBarStyle.label}"
                textSize = 11.5f
                setTextColor(previewPalette.textSecondary)
                setPadding(0, (2 * d).toInt(), 0, (8 * d).toInt())
            })
            val miniProgress = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
                max = 100
                progress = 68
                layoutParams = LinearLayout.LayoutParams(-1, (state.progressThicknessDp * d).toInt().coerceAtLeast(4))
                progressDrawable = ThemeEngine.createProgressDrawable(
                    d,
                    state.progressThicknessDp,
                    previewPalette.primary,
                    ColorUtils.setAlphaComponent(previewPalette.textSecondary, 48)
                )
            }
            miniCard.addView(miniProgress)
            previewStage.addView(miniCard)
            body.addView(previewStage)

            fun addHeading(text: String) {
                body.addView(TextView(context).apply {
                    this.text = text
                    textSize = 12.5f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(previewPalette.accentText)
                    setPadding(0, (12 * d).toInt(), 0, (6 * d).toInt())
                })
            }

            fun makeChip(label: String, selected: Boolean, matchWeight: Boolean = false, onClick: () -> Unit): TextView {
                return TextView(context).apply {
                    text = label
                    textSize = 12f
                    setTypeface(null, if (selected) Typeface.BOLD else Typeface.NORMAL)
                    gravity = Gravity.CENTER
                    setPadding((12 * d).toInt(), (8 * d).toInt(), (12 * d).toInt(), (8 * d).toInt())
                    layoutParams = (if (matchWeight) LinearLayout.LayoutParams(0, -2, 1f) else LinearLayout.LayoutParams(-2, -2)).apply {
                        marginEnd = (7 * d).toInt()
                    }
                    val fill = if (selected) previewPalette.primary else ColorUtils.setAlphaComponent(previewPalette.surfaceElevated, 230)
                    val stroke = if (selected) previewPalette.primary else previewPalette.strokeColor
                    ThemeEngine.applyPillSurface(this, fill, stroke, 999f, previewPalette.primary)
                    ThemeEngine.attachSpringTouch(this, previewPalette.isFluid)
                    setTextColor(if (selected) previewPalette.onPrimary else previewPalette.textPrimary)
                    setOnClickListener { onClick() }
                }
            }

            fun <T> addChipRow(items: List<Pair<T, String>>, current: T, matchWeight: Boolean = false, onSelect: (T) -> Unit) {
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                items.forEach { (value, label) ->
                    row.addView(makeChip(label, current == value, matchWeight) {
                        onSelect(value)
                        rebuildBody()
                    })
                }
                if (matchWeight) {
                    body.addView(row)
                } else {
                    body.addView(HorizontalScrollView(context).apply {
                        isHorizontalScrollBarEnabled = false
                        addView(row)
                    })
                }
            }

            fun addSwitch(label: String, checked: Boolean, onToggle: (Boolean) -> Unit) {
                body.addView(MaterialSwitch(context).apply {
                    text = label
                    isChecked = checked
                    setTextColor(previewPalette.textPrimary)
                    thumbTintList = ColorStateList(
                        arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                        intArrayOf(previewPalette.onPrimary, previewPalette.textSecondary)
                    )
                    trackTintList = ColorStateList(
                        arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                        intArrayOf(previewPalette.primary, ColorUtils.setAlphaComponent(previewPalette.surfaceElevated, 220))
                    )
                    setOnCheckedChangeListener { _, isChecked ->
                        onToggle(isChecked)
                        rebuildBody()
                    }
                })
            }

            fun addSlider(label: String, minVal: Int, maxVal: Int, current: Int, unit: String, onStop: (Int) -> Unit) {
                val hdr = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(0, (8 * d).toInt(), 0, (2 * d).toInt())
                }
                val lbl = TextView(context).apply {
                    text = label
                    textSize = 12.5f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(previewPalette.textPrimary)
                    layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
                }
                val valTv = TextView(context).apply {
                    text = "$current$unit"
                    textSize = 12f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(previewPalette.accentText)
                }
                hdr.addView(lbl)
                hdr.addView(valTv)
                body.addView(hdr)
                body.addView(SeekBar(context).apply {
                    max = (maxVal - minVal).coerceAtLeast(1)
                    progress = (current - minVal).coerceIn(0, max)
                    ThemeEngine.styleThemedSeekBar(this, previewPalette)
                    setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                        override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                            valTv.text = "${minVal + p}$unit"
                        }
                        override fun onStartTrackingTouch(s: SeekBar?) = Unit
                        override fun onStopTrackingTouch(s: SeekBar?) {
                            onStop(minVal + (s?.progress ?: 0))
                            rebuildBody()
                        }
                    })
                })
            }

            // 1. Design Style Cards (UltraMx Studio)
            addHeading("DESIGN STYLE")
            AppPalette.entries.forEach { p ->
                val sel = state.palette == p
                val optCard = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding((14 * d).toInt(), (10 * d).toInt(), (14 * d).toInt(), (10 * d).toInt())
                    layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = (7 * d).toInt() }
                }
                ThemeEngine.applyPillSurface(
                    optCard,
                    if (sel) previewPalette.primaryContainer else previewPalette.surfaceElevated,
                    if (sel) previewPalette.primary else previewPalette.strokeColor,
                    cornerDp = 16f,
                    rippleTint = previewPalette.primary
                )
                ThemeEngine.attachSpringTouch(optCard, previewPalette.isFluid)
                optCard.addView(TextView(context).apply {
                    text = p.label
                    textSize = 13.5f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(if (sel) previewPalette.accentText else previewPalette.textPrimary)
                })
                optCard.addView(TextView(context).apply {
                    text = p.subtitle
                    textSize = 11.5f
                    setTextColor(previewPalette.textSecondary)
                })
                optCard.setOnClickListener {
                    state.palette = p
                    rebuildBody()
                }
                body.addView(optCard)
            }

            // 2. Brightness & AMOLED
            addHeading("BRIGHTNESS & AMOLED")
            addChipRow(AppThemeMode.entries.map { it to it.label }, state.brightness) { state.brightness = it }
            addSwitch("Pitch-Black AMOLED When System Dark", state.pitchBlack) { state.pitchBlack = it }

            // 3. Accent Swatches + Custom HSV Picker
            addHeading("ACCENT COLOR")
            val swatchRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            AccentColor.entries.forEach { preset ->
                val sel = state.customHex == 0 && state.accent == preset
                swatchRow.addView(TextView(context).apply {
                    val size = (38 * d).toInt()
                    layoutParams = LinearLayout.LayoutParams(size, size).apply { marginEnd = (9 * d).toInt() }
                    gravity = Gravity.CENTER
                    text = if (sel) "✓" else ""
                    textSize = 14f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.WHITE)
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(preset.primaryHex)
                        setStroke(
                            if (sel) (2.5f * d).toInt() else (1f * d).toInt(),
                            if (sel) previewPalette.textPrimary else ColorUtils.setAlphaComponent(Color.WHITE, 110)
                        )
                    }
                    setOnClickListener {
                        state.accent = preset
                        state.customHex = 0
                        rebuildBody()
                    }
                })
            }
            body.addView(HorizontalScrollView(context).apply {
                isHorizontalScrollBarEnabled = false
                addView(swatchRow)
            })
            val customColorBtn = TextView(context).apply {
                text = if (state.customHex != 0) {
                    String.format("🎨 Custom HSV Color (#%06X) — Edit", 0xFFFFFF and state.customHex)
                } else {
                    "🎨 Open Multi-Color Custom HSV Picker"
                }
                textSize = 12.5f
                setTypeface(null, Typeface.BOLD)
                gravity = Gravity.CENTER
                setPadding((14 * d).toInt(), (9 * d).toInt(), (14 * d).toInt(), (9 * d).toInt())
                layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = (8 * d).toInt() }
                ThemeEngine.applyPillSurface(
                    this,
                    previewPalette.primaryContainer,
                    ColorUtils.setAlphaComponent(previewPalette.accentText, 90),
                    cornerDp = 999f,
                    rippleTint = previewPalette.primary
                )
                setTextColor(previewPalette.accentText)
                setOnClickListener {
                    showCustomHsvPickerDialog(context, state.customHex.takeIf { it != 0 } ?: state.accent.primaryHex, previewPalette) { chosenHex ->
                        state.customHex = chosenHex
                        rebuildBody()
                    }
                }
            }
            body.addView(customColorBtn)

            // 4. Dual-Tone Header Studio
            addHeading("DUAL-TONE HEADER GLASS")
            addSwitch("Dual-Tone Glass Header Card", state.dualToneHeader) { state.dualToneHeader = it }
            if (state.dualToneHeader) {
                addSlider("Header Blur Intensity", 0, 100, state.dualToneBlur, "%") { state.dualToneBlur = it }
                addSlider("Header Liquid Intensity", 0, 100, state.dualToneLiquid, "%") { state.dualToneLiquid = it }
            }

            // 5. Card Shape, Surface & Borders
            addHeading("CARD SHAPE & SURFACE")
            addChipRow(CardShape.entries.map { it to it.label }, state.cardShape, matchWeight = true) { state.cardShape = it }
            body.addView(View(context).apply { layoutParams = LinearLayout.LayoutParams(-1, (6 * d).toInt()) })
            addChipRow(CardSurfaceStyle.entries.map { it to it.label }, state.cardSurface, matchWeight = true) { state.cardSurface = it }
            addSwitch("Show Card Borders", state.cardBorder) { state.cardBorder = it }

            // 6. Bottom Navigation Bar Studio
            addHeading("BOTTOM NAVIGATION BAR")
            addChipRow(BottomBarStyle.entries.map { it to it.label }, state.bottomBarStyle, matchWeight = true) { state.bottomBarStyle = it }
            body.addView(View(context).apply { layoutParams = LinearLayout.LayoutParams(-1, (6 * d).toInt()) })
            addChipRow(CardSurfaceStyle.entries.map { it to it.label }, state.bottomBarSurface, matchWeight = true) { state.bottomBarSurface = it }
            addSwitch("Translucent Bottom Bar Blur", state.bottomBarBlur) { state.bottomBarBlur = it }
            addSlider("Bottom Bar Blur Intensity", 0, 100, state.bottomBarBlurIntensity, "%") { state.bottomBarBlurIntensity = it }
            addSlider("Bottom Bar Liquid Intensity", 0, 100, state.bottomBarLiquidIntensity, "%") { state.bottomBarLiquidIntensity = it }

            // 7. Sliders, Progress & Font Style
            addHeading("SLIDERS, PROGRESS & TYPOGRAPHY")
            addChipRow(SliderStyle.entries.map { it to it.label }, state.sliderStyle, matchWeight = true) { state.sliderStyle = it }
            addSlider("Progress Bar Thickness", 4, 14, state.progressThicknessDp, "dp") { state.progressThicknessDp = it }
            addHeading("APP FONT STYLE")
            addChipRow(AppFontStyle.entries.map { it to it.label }, state.fontStyle) { state.fontStyle = it }

            // 8. Navigation & Dropdown Mode
            addHeading("NAVIGATION & DROPDOWNS")
            addChipRow(
                listOf("tabs" to "Bottom Tabs", "dropdown" to "Dropdown", "page" to "Pager"),
                state.navMode,
                matchWeight = true
            ) { state.navMode = it }
            body.addView(View(context).apply { layoutParams = LinearLayout.LayoutParams(-1, (6 * d).toInt()) })
            addChipRow(
                listOf("dropdown" to "Dropdowns", "chips" to "Chips", "page" to "Stepper"),
                state.optionMode,
                matchWeight = true
            ) { state.optionMode = it }

            ThemeEngine.applyFontRecursively(dialogShell, state.fontStyle)
        }

        fun addDialogButton(label: String, isPrimary: Boolean, onClick: () -> Unit): TextView {
            return TextView(context).apply {
                text = label
                textSize = 13f
                setTypeface(null, Typeface.BOLD)
                gravity = Gravity.CENTER
                setPadding((16 * d).toInt(), (9 * d).toInt(), (16 * d).toInt(), (9 * d).toInt())
                layoutParams = LinearLayout.LayoutParams(-2, -2).apply { marginStart = (8 * d).toInt() }
                val p = state.resolvePreviewPalette(context)
                if (isPrimary) {
                    setTextColor(p.onPrimary)
                    ThemeEngine.applyPillSurface(this, p.primary, p.primary, 999f)
                } else {
                    setTextColor(p.accentText)
                    ThemeEngine.applyPillSurface(
                        this,
                        ColorUtils.setAlphaComponent(p.primary, 28),
                        ColorUtils.setAlphaComponent(p.accentText, 70),
                        999f,
                        p.primary
                    )
                }
                setOnClickListener { onClick() }
            }
        }

        val resetBtn = addDialogButton("Reset Default", false) {
            state.palette = AppPalette.MATERIAL_BLACK
            state.brightness = AppThemeMode.SYSTEM
            state.pitchBlack = false
            state.accent = AccentColor.COBALT_BLUE
            state.customHex = 0
            state.dualToneHeader = false
            state.dualToneBlur = 60
            state.dualToneLiquid = 55
            state.cardShape = CardShape.SQUARE
            state.cardSurface = CardSurfaceStyle.SOLID
            state.cardBorder = true
            state.bottomBarStyle = BottomBarStyle.DOCKED_EDGE
            state.bottomBarSurface = CardSurfaceStyle.SOLID
            state.bottomBarBlur = false
            state.bottomBarBlurIntensity = 70
            state.bottomBarLiquidIntensity = 50
            state.sliderStyle = SliderStyle.MATERIAL
            state.progressThicknessDp = 8
            state.fontStyle = AppFontStyle.DEFAULT
            rebuildBody()
        }
        val cancelBtn = addDialogButton("Cancel", false) { dialog.dismiss() }
        val applyBtn = addDialogButton("Apply Theme", true) {
            ThemePaletteManager.setSelectedPalette(context, state.palette)
            ThemePaletteManager.setThemeMode(context, state.brightness)
            ThemePaletteManager.setPitchBlackEnabled(context, state.pitchBlack)
            ThemePaletteManager.setSelectedAccent(context, state.accent)
            ThemePaletteManager.setCustomAccentHex(context, state.customHex)
            ThemePaletteManager.setDualToneHeaderEnabled(context, state.dualToneHeader)
            ThemePaletteManager.setDualToneBlurIntensity(context, state.dualToneBlur)
            ThemePaletteManager.setDualToneLiquidIntensity(context, state.dualToneLiquid)
            ThemePaletteManager.setCardShape(context, state.cardShape)
            ThemePaletteManager.setCardSurfaceStyle(context, state.cardSurface)
            ThemePaletteManager.setCardBorderEnabled(context, state.cardBorder)
            ThemePaletteManager.setBottomBarStyle(context, state.bottomBarStyle)
            ThemePaletteManager.setBottomBarSurfaceStyle(context, state.bottomBarSurface)
            ThemePaletteManager.setBottomBarBlurEnabled(context, state.bottomBarBlur)
            ThemePaletteManager.setBottomBarBlurIntensity(context, state.bottomBarBlurIntensity)
            ThemePaletteManager.setBottomBarLiquidIntensity(context, state.bottomBarLiquidIntensity)
            ThemePaletteManager.setSliderStyle(context, state.sliderStyle)
            ThemePaletteManager.setProgressThicknessDp(context, state.progressThicknessDp)
            ThemePaletteManager.setAppFontStyle(context, state.fontStyle)
            dialog.dismiss()
            onApplied(state.navMode, state.optionMode)
        }
        btnRow.addView(resetBtn)
        btnRow.addView(cancelBtn)
        btnRow.addView(applyBtn)

        rebuildBody()
        dialog.show()
        ThemePaletteManager.applyDialogGlassBlur(dialog)
    }

    fun showCustomHsvPickerDialog(
        context: Context,
        initialColor: Int,
        palette: ResolvedThemePalette,
        onPicked: (Int) -> Unit
    ) {
        val d = context.resources.displayMetrics.density
        var selectedColor = initialColor
        val hsv = FloatArray(3)
        Color.colorToHSV(selectedColor, hsv)
        hsv[1] = hsv[1].coerceAtLeast(0.30f)
        hsv[2] = hsv[2].coerceAtLeast(0.40f)

        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((18 * d).toInt(), (18 * d).toInt(), (18 * d).toInt(), (14 * d).toInt())
        }
        ThemeEngine.applyCardSurface(container, palette, cornerDp = 24f, elevated = true)

        container.addView(TextView(context).apply {
            text = "Multi-Color HSV Studio"
            textSize = 17f
            setTypeface(null, Typeface.BOLD)
            setTextColor(palette.textPrimary)
            setPadding(0, 0, 0, (10 * d).toInt())
        })

        val preview = View(context).apply {
            layoutParams = LinearLayout.LayoutParams(-1, (44 * d).toInt())
        }
        val hexLabel = TextView(context).apply {
            textSize = 12f
            setTypeface(Typeface.MONOSPACE, Typeface.BOLD)
            setTextColor(palette.textSecondary)
            gravity = Gravity.CENTER
            setPadding(0, (6 * d).toInt(), 0, (6 * d).toInt())
        }
        fun refreshPreview(c: Int) {
            selectedColor = c
            preview.background = GradientDrawable().apply {
                cornerRadius = 14f * d
                setColor(c)
                setStroke((1.5f * d).toInt(), Color.WHITE)
            }
            hexLabel.text = String.format("#%06X", 0xFFFFFF and c)
        }
        refreshPreview(selectedColor)
        container.addView(preview)
        container.addView(hexLabel)

        val swatchRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, (4 * d).toInt(), 0, (6 * d).toInt())
        }
        lateinit var seekHue: SeekBar
        lateinit var seekSat: SeekBar
        lateinit var seekVal: SeekBar

        AccentColor.entries.forEach { preset ->
            swatchRow.addView(View(context).apply {
                val size = (30 * d).toInt()
                layoutParams = LinearLayout.LayoutParams(size, size).apply { marginEnd = (8 * d).toInt() }
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(preset.primaryHex)
                    setStroke((2 * d).toInt(), Color.WHITE)
                }
                setOnClickListener {
                    Color.colorToHSV(preset.primaryHex, hsv)
                    seekHue.progress = hsv[0].toInt()
                    seekSat.progress = (hsv[1] * 100).toInt()
                    seekVal.progress = (hsv[2] * 100).toInt()
                    refreshPreview(preset.primaryHex)
                }
            })
        }
        container.addView(HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            addView(swatchRow)
        })

        fun addHsvSlider(label: String, maxVal: Int, init: Int, onChange: (Int) -> Unit): SeekBar {
            container.addView(TextView(context).apply {
                text = label
                textSize = 12f
                setTextColor(palette.textPrimary)
                setPadding(0, (8 * d).toInt(), 0, (2 * d).toInt())
            })
            return SeekBar(context).apply {
                max = maxVal
                progress = init.coerceIn(0, maxVal)
                ThemeEngine.styleThemedSeekBar(this, palette)
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                        if (fromUser) onChange(p)
                    }
                    override fun onStartTrackingTouch(s: SeekBar?) = Unit
                    override fun onStopTrackingTouch(s: SeekBar?) = Unit
                })
                container.addView(this)
            }
        }

        seekHue = addHsvSlider("Hue", 360, hsv[0].toInt()) { h ->
            hsv[0] = h.toFloat()
            refreshPreview(Color.HSVToColor(hsv))
        }
        seekSat = addHsvSlider("Color Intensity", 100, (hsv[1] * 100).toInt()) { s ->
            hsv[1] = (s / 100f).coerceIn(0.25f, 1f)
            refreshPreview(Color.HSVToColor(hsv))
        }
        seekVal = addHsvSlider("Brightness", 100, (hsv[2] * 100).toInt()) { v ->
            hsv[2] = (v / 100f).coerceIn(0.35f, 1f)
            refreshPreview(Color.HSVToColor(hsv))
        }

        val dlg = AlertDialog.Builder(context).setView(container).create()
        dlg.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        val actions = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            setPadding(0, (12 * d).toInt(), 0, 0)
        }
        fun btn(txt: String, primary: Boolean, fn: () -> Unit) = TextView(context).apply {
            text = txt
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setPadding((16 * d).toInt(), (9 * d).toInt(), (16 * d).toInt(), (9 * d).toInt())
            layoutParams = LinearLayout.LayoutParams(-2, -2).apply { marginStart = (8 * d).toInt() }
            if (primary) {
                setTextColor(palette.onPrimary)
                ThemeEngine.applyPillSurface(this, palette.primary, palette.primary, 999f)
            } else {
                setTextColor(palette.accentText)
                ThemeEngine.applyPillSurface(
                    this,
                    ColorUtils.setAlphaComponent(palette.primary, 28),
                    ColorUtils.setAlphaComponent(palette.accentText, 70),
                    999f
                )
            }
            setOnClickListener { fn() }
        }
        actions.addView(btn("Cancel", false) { dlg.dismiss() })
        actions.addView(btn("Use Color", true) {
            dlg.dismiss()
            onPicked(selectedColor)
        })
        container.addView(actions)
        dlg.show()
        ThemePaletteManager.applyDialogGlassBlur(dlg)
    }
}
