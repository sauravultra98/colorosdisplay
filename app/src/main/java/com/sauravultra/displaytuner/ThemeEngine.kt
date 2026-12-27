package com.sauravultra.displaytuner

import android.annotation.SuppressLint
import android.app.Dialog
import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.RenderEffect
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.ClipDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.view.animation.OvershootInterpolator
import android.widget.ArrayAdapter
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextClock
import android.widget.TextView
import androidx.appcompat.widget.ListPopupWindow
import androidx.core.graphics.ColorUtils
import androidx.core.view.WindowCompat
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.slider.RangeSlider
import com.google.android.material.slider.Slider
import com.google.android.material.textfield.TextInputEditText

data class ResolvedThemePalette(
    val designStyle: AppPalette,
    val isDark: Boolean,
    val isAmoled: Boolean,
    val background: Int,
    val backgroundAccentTop: Int,
    val surface: Int,
    val surfaceElevated: Int,
    val surfaceGlass: Int,
    val strokeColor: Int,
    val primary: Int,
    val secondary: Int,
    val accentText: Int,
    val primaryContainer: Int,
    val onPrimary: Int,
    val textPrimary: Int,
    val textSecondary: Int,
    val cornerRadiusDp: Float,
    val cardShape: CardShape,
    val cardSurfaceStyle: CardSurfaceStyle,
    val cardBorderEnabled: Boolean,
    /** Glass Keyboard skin on top of the Clean layout. */
    val glassSkin: Boolean = false
) {
    val isFluid: Boolean
        get() = designStyle == AppPalette.FLUID_GLASS || designStyle == AppPalette.COLORFUL
}

object ThemeEngine {

    fun resolvePalette(context: Context): ResolvedThemePalette {
        val style = ThemePaletteManager.getSelectedPalette(context)
        val brightness = ThemePaletteManager.getThemeMode(context)
        val accent = ThemePaletteManager.getSelectedAccent(context)
        val customHex = ThemePaletteManager.getCustomAccentHex(context)
        val shape = ThemePaletteManager.getCardShape(context)
        val cardSurface = ThemePaletteManager.getCardSurfaceStyle(context)
        val cardBorder = ThemePaletteManager.isCardBorderEnabled(context)

        val systemDark = (context.resources.configuration.uiMode and
            Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

        val isDark = when (brightness) {
            AppThemeMode.SYSTEM -> systemDark
            AppThemeMode.LIGHT -> false
            AppThemeMode.DARK, AppThemeMode.AMOLED -> true
        }
        val isAmoled = brightness == AppThemeMode.AMOLED ||
            (brightness == AppThemeMode.SYSTEM && isDark && ThemePaletteManager.isPitchBlackEnabled(context)) ||
            (brightness == AppThemeMode.DARK && ThemePaletteManager.isPitchBlackEnabled(context))

        val isMono = style == AppPalette.MONOCHROME
        val primary: Int
        val secondary: Int
        val accentText: Int
        val primaryContainer: Int

        if (isMono && customHex == 0) {
            primary = if (isDark) Color.parseColor("#E4E4E7") else Color.parseColor("#27272A")
            secondary = if (isDark) Color.parseColor("#A1A1AA") else Color.parseColor("#52525B")
            accentText = primary
            primaryContainer = if (isDark) Color.parseColor("#27272A") else Color.parseColor("#E4E4E7")
        } else {
            primary = if (customHex != 0) customHex else accent.primaryHex
            secondary = if (customHex != 0) {
                ColorUtils.blendARGB(customHex, Color.WHITE, 0.28f)
            } else {
                accent.secondaryHex
            }
            accentText = if (isDark) ColorUtils.blendARGB(primary, Color.WHITE, 0.28f) else primary
            primaryContainer = if (customHex != 0) {
                if (isDark) ColorUtils.blendARGB(customHex, Color.BLACK, 0.65f)
                else ColorUtils.blendARGB(customHex, Color.WHITE, 0.80f)
            } else {
                if (isDark) accent.containerDarkHex else accent.containerLightHex
            }
        }

        val onPrimary = if (ColorUtils.calculateLuminance(primary) > 0.45) {
            Color.parseColor("#111827")
        } else {
            Color.WHITE
        }

        val isFlat = style == AppPalette.MATERIAL_BLACK

        val bg = when {
            isAmoled -> Color.BLACK
            isFlat && isDark -> Color.parseColor("#111113")
            isFlat -> Color.parseColor("#F4F4F6")
            isMono && isDark -> Color.parseColor("#0B0B0E")
            isMono -> Color.parseColor("#F5F5F7")
            isDark && style == AppPalette.FLUID_GLASS -> Color.parseColor("#080D16")
            isDark && style == AppPalette.COLORFUL -> Color.parseColor("#0B101C")
            isDark -> Color.parseColor("#0F131A")
            style == AppPalette.FLUID_GLASS -> Color.parseColor("#ECF3FB")
            style == AppPalette.COLORFUL -> Color.parseColor("#EDF2FC")
            else -> Color.parseColor("#F1F5FA")
        }

        val bgTop = if (style == AppPalette.FLUID_GLASS || style == AppPalette.COLORFUL) {
            ColorUtils.blendARGB(bg, primary, if (isDark) 0.16f else 0.12f)
        } else {
            bg
        }

        val surface = when {
            isFlat && isAmoled -> Color.parseColor("#121214")
            isFlat && isDark -> Color.parseColor("#1C1C1F")
            isFlat -> Color.WHITE
            isAmoled -> Color.parseColor("#0D1017")
            isMono && isDark -> Color.parseColor("#141418")
            isMono -> Color.parseColor("#FFFFFF")
            isDark && style == AppPalette.FLUID_GLASS -> Color.parseColor("#131B2B")
            isDark && style == AppPalette.COLORFUL -> Color.parseColor("#171E30")
            isDark -> Color.parseColor("#181E28")
            else -> Color.parseColor("#FFFFFF")
        }

        val surfaceElevated = when {
            isFlat && isAmoled -> Color.parseColor("#1C1C1F")
            isFlat && isDark -> Color.parseColor("#26262A")
            isFlat -> Color.parseColor("#EDEDF0")
            isAmoled -> Color.parseColor("#151A24")
            isMono && isDark -> Color.parseColor("#1D1D23")
            isMono -> Color.parseColor("#EAEAEF")
            isDark && style == AppPalette.FLUID_GLASS -> Color.parseColor("#1C273D")
            isDark && style == AppPalette.COLORFUL -> Color.parseColor("#212B44")
            isDark -> Color.parseColor("#222A38")
            style == AppPalette.FLUID_GLASS || style == AppPalette.COLORFUL -> Color.parseColor("#F4F8FF")
            else -> Color.parseColor("#E6ECF5")
        }

        val surfaceGlass = if (style == AppPalette.FLUID_GLASS || style == AppPalette.COLORFUL) {
            if (isDark) {
                ColorUtils.setAlphaComponent(surfaceElevated, 212)
            } else {
                ColorUtils.setAlphaComponent(Color.WHITE, 224)
            }
        } else {
            surface
        }

        val strokeColor = when {
            isFlat && isDark -> Color.parseColor("#1FFFFFFF")
            isFlat -> Color.parseColor("#E2E2E7")
            style == AppPalette.FLUID_GLASS || style == AppPalette.COLORFUL -> {
                if (isDark) Color.parseColor("#38FFFFFF") else Color.parseColor("#B8FFFFFF")
            }
            isDark -> Color.parseColor("#22FFFFFF")
            else -> Color.parseColor("#1E0F172A")
        }

        val textPrimary = when {
            isFlat && isDark -> Color.parseColor("#E6E6EA")
            isFlat -> Color.parseColor("#1B1B1F")
            isDark -> Color.parseColor("#F8FAFC")
            else -> Color.parseColor("#0F172A")
        }
        val textSecondary = when {
            isFlat && isDark -> Color.parseColor("#A0A0A8")
            isFlat -> Color.parseColor("#5F5F66")
            isDark -> Color.parseColor("#94A3B8")
            else -> Color.parseColor("#475569")
        }

        val glass = isFlat && GlassSkin.isEnabled(context)
        return ResolvedThemePalette(
            designStyle = style,
            isDark = isDark,
            isAmoled = isAmoled,
            background = if (glass) (if (isAmoled) Color.BLACK else if (isDark) GlassSkin.DARK_TOP else GlassSkin.LIGHT_TOP) else bg,
            backgroundAccentTop = bgTop,
            surface = if (glass) GlassSkin.keyFill(isDark, isAmoled) else surface,
            surfaceElevated = if (glass) GlassSkin.floatColor(isDark, isAmoled) else surfaceElevated,
            surfaceGlass = surfaceGlass,
            strokeColor = if (glass) (if (isDark) 0x33FFFFFF else 0xD9FFFFFF.toInt()) else strokeColor,
            primary = primary,
            secondary = secondary,
            accentText = accentText,
            primaryContainer = primaryContainer,
            onPrimary = onPrimary,
            textPrimary = if (glass) (if (isDark) GlassSkin.TEXT_DARK else GlassSkin.TEXT_LIGHT) else textPrimary,
            textSecondary = if (glass) ColorUtils.setAlphaComponent(if (isDark) GlassSkin.TEXT_DARK else GlassSkin.TEXT_LIGHT, if (isDark) 170 else 190) else textSecondary,
            cornerRadiusDp = shape.cornerDp,
            cardShape = shape,
            cardSurfaceStyle = cardSurface,
            cardBorderEnabled = cardBorder,
            glassSkin = glass
        )
    }

    fun applyRootBackdrop(
        rootContainer: View,
        backdropLayer: View,
        orbTop: View,
        orbBottom: View,
        palette: ResolvedThemePalette
    ) {
        // v1.9.2 flat redesign: plain solid background, no glow orbs, no blur.
        if (palette.glassSkin) {
            rootContainer.background = GlassSkin.backdrop(palette.isDark, palette.isAmoled)
        } else {
            rootContainer.setBackgroundColor(palette.background)
        }
        orbTop.visibility = View.GONE
        orbBottom.visibility = View.GONE
        backdropLayer.setBackgroundColor(Color.TRANSPARENT)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) backdropLayer.setRenderEffect(null)
    }

    fun applyDualToneGlassHeader(
        view: View,
        palette: ResolvedThemePalette,
        enabled: Boolean,
        window: Window? = null,
        blurIntensity: Int = 60,
        liquidIntensity: Int = 55
    ) {
        val d = view.resources.displayMetrics.density
        if (window != null) {
            WindowCompat.getInsetsController(window, window.decorView).apply {
                isAppearanceLightStatusBars = !palette.isDark
                isAppearanceLightNavigationBars = !palette.isDark
            }
            @Suppress("DEPRECATION")
            window.navigationBarColor = Color.TRANSPARENT
        }

        val hPad = (18 * d).toInt()
        val topPad = view.paddingTop.coerceAtLeast((12 * d).toInt())
        if (!enabled) {
            view.background = null
            view.setPadding(hPad, topPad, hPad, (10 * d).toInt())
            view.elevation = 0f
            @Suppress("DEPRECATION")
            window?.statusBarColor = Color.TRANSPARENT
            return
        }

        val liq = liquidIntensity.coerceIn(0, 100) / 100f
        val blurAlpha = (245 - (blurIntensity.coerceIn(0, 100) * 0.65f)).toInt().coerceIn(165, 250)
        val baseToneA: Int
        val baseToneB: Int
        val stroke: Int

        if (palette.isDark) {
            val blendA = when (palette.designStyle) {
                AppPalette.COLORFUL -> 0.44f + (0.22f * liq)
                AppPalette.FLUID_GLASS -> 0.34f + (0.18f * liq)
                AppPalette.MATERIAL_BLACK -> 0.24f + (0.14f * liq)
                AppPalette.MONOCHROME -> 0.14f + (0.08f * liq)
            }
            val blendB = when (palette.designStyle) {
                AppPalette.COLORFUL -> 0.36f + (0.18f * liq)
                AppPalette.FLUID_GLASS -> 0.24f + (0.14f * liq)
                AppPalette.MATERIAL_BLACK -> 0.16f + (0.10f * liq)
                AppPalette.MONOCHROME -> 0.08f + (0.06f * liq)
            }
            baseToneA = ColorUtils.blendARGB(palette.surfaceElevated, palette.primary, blendA.coerceIn(0.05f, 0.75f))
            baseToneB = ColorUtils.blendARGB(palette.surface, palette.secondary, blendB.coerceIn(0.05f, 0.65f))
            stroke = ColorUtils.setAlphaComponent(palette.secondary, (70 + (110 * liq)).toInt().coerceIn(40, 210))
        } else {
            val blendA = when (palette.designStyle) {
                AppPalette.COLORFUL -> 0.40f + (0.20f * liq)
                AppPalette.FLUID_GLASS -> 0.28f + (0.16f * liq)
                AppPalette.MATERIAL_BLACK -> 0.20f + (0.12f * liq)
                AppPalette.MONOCHROME -> 0.10f + (0.06f * liq)
            }
            val blendB = when (palette.designStyle) {
                AppPalette.COLORFUL -> 0.34f + (0.18f * liq)
                AppPalette.FLUID_GLASS -> 0.24f + (0.14f * liq)
                AppPalette.MATERIAL_BLACK -> 0.14f + (0.10f * liq)
                AppPalette.MONOCHROME -> 0.06f + (0.05f * liq)
            }
            baseToneA = ColorUtils.blendARGB(palette.primaryContainer, palette.primary, blendA.coerceIn(0.05f, 0.70f))
            baseToneB = ColorUtils.blendARGB(Color.parseColor("#E2E8F0"), palette.secondary, blendB.coerceIn(0.05f, 0.60f))
            stroke = ColorUtils.setAlphaComponent(palette.primary, (65 + (100 * liq)).toInt().coerceIn(40, 200))
        }

        val toneA = ColorUtils.setAlphaComponent(baseToneA, blurAlpha)
        val toneB = ColorUtils.setAlphaComponent(baseToneB, blurAlpha)

        @Suppress("DEPRECATION")
        window?.statusBarColor = Color.TRANSPARENT

        val radiusPx = (if (palette.isFluid) 24f else 18f) * d
        view.background = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(toneA, toneB)
        ).apply {
            cornerRadii = floatArrayOf(0f, 0f, 0f, 0f, radiusPx, radiusPx, radiusPx, radiusPx)
            setStroke(((1.0f + liq * 0.8f) * d).toInt().coerceAtLeast(1), stroke)
        }
        view.setPadding(hPad, topPad, hPad, (12 * d).toInt())
        view.elevation = if (palette.isFluid) 0f else 3f * d
    }

    fun applyCardSurface(
        view: View,
        palette: ResolvedThemePalette,
        cornerDp: Float = palette.cornerRadiusDp,
        elevated: Boolean = false,
        clickableRipple: Boolean = false,
        showBorder: Boolean = palette.cardBorderEnabled,
        customTint: Int? = null
    ) {
        val density = view.resources.displayMetrics.density
        if (palette.glassSkin) {
            view.background = if (clickableRipple) {
                GlassSkin.pressable(view, palette, 24f)
            } else {
                GlassSkin.surface(view.context, palette, 24f)
            }
            view.elevation = 0f
            return
        }
        if (palette.designStyle == AppPalette.MATERIAL_BLACK) {
            // Iconify-style container: solid surface, 24dp corners, no gradient, border or shadow.
            val r = 24f * density
            val bg = GradientDrawable().apply {
                cornerRadius = r
                setColor(if (elevated) palette.surfaceElevated else palette.surface)
            }
            view.background = if (clickableRipple) {
                RippleDrawable(
                    ColorStateList.valueOf(ColorUtils.setAlphaComponent(palette.textPrimary, 28)),
                    bg,
                    GradientDrawable().apply { cornerRadius = r; setColor(Color.WHITE) }
                )
            } else bg
            view.elevation = 0f
            return
        }
        val radiusPx = cornerDp * density
        val surfaceMode = palette.cardSurfaceStyle

        val bgDrawable = when (surfaceMode) {
            CardSurfaceStyle.SOLID -> GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = radiusPx
                val base = if (elevated) palette.surfaceElevated else palette.surface
                setColor(
                    if (customTint != null) {
                        ColorUtils.blendARGB(base, customTint, if (palette.isDark) 0.22f else 0.14f)
                    } else {
                        base
                    }
                )
                if (showBorder) {
                    val stroke = customTint?.let { ColorUtils.setAlphaComponent(it, 130) } ?: palette.strokeColor
                    setStroke((1.0f * density).toInt().coerceAtLeast(1), stroke)
                }
            }
            CardSurfaceStyle.GLASS -> {
                val baseTop = customTint?.let { ColorUtils.blendARGB(palette.surfaceElevated, it, 0.22f) }
                    ?: palette.surfaceGlass
                val baseBottom = customTint?.let { ColorUtils.blendARGB(palette.surface, it, 0.12f) }
                    ?: palette.surface
                val top = ColorUtils.setAlphaComponent(baseTop, if (palette.isDark) 142 else 172)
                val bottom = ColorUtils.setAlphaComponent(baseBottom, if (palette.isDark) 118 else 148)
                GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(top, bottom)).apply {
                    cornerRadius = radiusPx
                    if (showBorder) {
                        val stroke = customTint?.let { ColorUtils.setAlphaComponent(it, 130) }
                            ?: ColorUtils.setAlphaComponent(
                                if (palette.isDark) Color.WHITE else palette.primary,
                                if (palette.isDark) 46 else 54
                            )
                        setStroke((1.15f * density).toInt().coerceAtLeast(1), stroke)
                    }
                }
            }
            CardSurfaceStyle.NEUMORPH -> {
                val hi = if (palette.isDark) {
                    ColorUtils.blendARGB(palette.surfaceElevated, customTint ?: Color.WHITE, 0.09f)
                } else {
                    ColorUtils.blendARGB(Color.WHITE, customTint ?: palette.primaryContainer, 0.14f)
                }
                val lo = if (palette.isDark) {
                    ColorUtils.blendARGB(palette.background, customTint ?: palette.surface, 0.28f)
                } else {
                    ColorUtils.blendARGB(Color.parseColor("#DDE4EE"), customTint ?: palette.surface, 0.35f)
                }
                GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(hi, lo)).apply {
                    cornerRadius = radiusPx
                    if (showBorder) {
                        val stroke = if (palette.isDark) ColorUtils.setAlphaComponent(Color.WHITE, 38)
                        else ColorUtils.setAlphaComponent(Color.WHITE, 195)
                        setStroke((1.3f * density).toInt().coerceAtLeast(1), stroke)
                    }
                }
            }
        }

        if (clickableRipple) {
            val rippleColor = ColorUtils.setAlphaComponent(customTint ?: palette.primary, 42)
            val mask = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = radiusPx
                setColor(Color.WHITE)
            }
            view.background = RippleDrawable(ColorStateList.valueOf(rippleColor), bgDrawable, mask)
        } else {
            view.background = bgDrawable
        }

        view.elevation = when (surfaceMode) {
            CardSurfaceStyle.NEUMORPH -> 6f * density
            CardSurfaceStyle.GLASS -> 0f
            CardSurfaceStyle.SOLID -> 0f
        }
    }

    fun applyInnerSurface(view: View, palette: ResolvedThemePalette) {
        if (palette.glassSkin) {
            view.background = GlassSkin.surface(view.context, palette, 16f, shadow = false)
            return
        }
        val d = view.resources.displayMetrics.density
        val radiusPx = (palette.cornerRadiusDp * 0.68f).coerceAtLeast(6f) * d
        val fill = if (palette.isDark) {
            ColorUtils.setAlphaComponent(palette.surfaceElevated, 200)
        } else {
            ColorUtils.blendARGB(palette.surfaceElevated, palette.primaryContainer, 0.12f)
        }
        view.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx
            setColor(fill)
            setStroke((1f * d).toInt().coerceAtLeast(1), palette.strokeColor)
        }
    }

    /** Material 1.12 draws a dot at the track end; hide it where the API exists. */
    private fun hideTrackStopIndicator(slider: View) {
        runCatching {
            slider.javaClass.getMethod("setTrackStopIndicatorSize", Int::class.javaPrimitiveType).invoke(slider, 0)
        }
    }

    fun applyPillSurface(
        view: View,
        fillColor: Int,
        strokeColor: Int,
        cornerDp: Float = 999f,
        rippleTint: Int = Color.WHITE
    ) {
        val density = view.resources.displayMetrics.density
        val radiusPx = cornerDp * density
        val bgDrawable = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx
            setColor(fillColor)
            setStroke((1f * density).toInt().coerceAtLeast(1), strokeColor)
        }
        val mask = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx
            setColor(Color.WHITE)
        }
        view.background = RippleDrawable(
            ColorStateList.valueOf(ColorUtils.setAlphaComponent(rippleTint, 50)),
            bgDrawable,
            mask
        )
    }

    @SuppressLint("ClickableViewAccessibility")
    fun attachSpringTouch(view: View, enabled: Boolean) {
        if (!enabled) {
            view.setOnTouchListener(null)
            view.scaleX = 1f
            view.scaleY = 1f
            return
        }
        view.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    v.animate().scaleX(0.97f).scaleY(0.97f).setDuration(90).setInterpolator(null).start()
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.animate().scaleX(1f).scaleY(1f).setDuration(220)
                        .setInterpolator(OvershootInterpolator(1.6f)).start()
                }
            }
            false
        }
    }

    fun applyBottomNavigationStyle(
        bar: BottomNavigationView,
        palette: ResolvedThemePalette,
        style: BottomBarStyle,
        surfaceStyle: CardSurfaceStyle,
        blurEnabled: Boolean,
        blurIntensity: Int,
        liquidIntensity: Int
    ) {
        val d = bar.resources.displayMetrics.density
        val lp = bar.layoutParams as? ViewGroup.MarginLayoutParams
        val liq = liquidIntensity.coerceIn(0, 100) / 100f
        val alpha = if (blurEnabled) {
            (212 - (blurIntensity.coerceIn(0, 100) * 0.85f)).toInt().coerceIn(128, 212)
        } else {
            255
        }
        val radiusPx = if (style == BottomBarStyle.FLOATING_PILL) 34f * d else 0f

        if (style == BottomBarStyle.FLOATING_PILL) {
            lp?.leftMargin = (14 * d).toInt()
            lp?.rightMargin = (14 * d).toInt()
            lp?.topMargin = (6 * d).toInt()
            // Preserve inset bottomMargin set by setupInsets()
            if ((lp?.bottomMargin ?: 0) < (10 * d).toInt()) {
                lp?.bottomMargin = (10 * d).toInt()
            }
            bar.layoutParams = lp
        } else {
            lp?.leftMargin = 0
            lp?.rightMargin = 0
            lp?.topMargin = (4 * d).toInt()
            bar.layoutParams = lp
        }
        // Docked bars keep the gesture-bar inset padding applied by the activity.
        val keepBottom = if (style == BottomBarStyle.DOCKED_EDGE) bar.paddingBottom.coerceAtLeast((4 * d).toInt()) else (4 * d).toInt()
        bar.setPadding((6 * d).toInt(), (4 * d).toInt(), (6 * d).toInt(), keepBottom)
        bar.itemPaddingTop = (8 * d).toInt()
        bar.itemPaddingBottom = (8 * d).toInt()

        bar.background = if (palette.glassSkin) {
            // Glass bar, a little more solid than cards so scrolled content doesn't show through.
            GlassSkin.surface(
                bar.context, palette,
                cornerDp = if (style == BottomBarStyle.FLOATING_PILL) 34f else 24f,
                fill = GlassSkin.floatColor(palette.isDark, palette.isAmoled),
                shadow = style == BottomBarStyle.FLOATING_PILL,
                pill = style == BottomBarStyle.FLOATING_PILL,
                topCornersOnly = style == BottomBarStyle.DOCKED_EDGE
            )
        } else if (palette.designStyle == AppPalette.MATERIAL_BLACK) {
            GradientDrawable().apply {
                cornerRadius = radiusPx
                setColor(palette.surface)
            }
        } else when (surfaceStyle) {
            CardSurfaceStyle.SOLID -> GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = radiusPx
                setColor(ColorUtils.setAlphaComponent(palette.surfaceElevated, alpha))
                setStroke((1.1f * d).toInt().coerceAtLeast(1), palette.strokeColor)
            }
            CardSurfaceStyle.GLASS -> {
                val top = ColorUtils.setAlphaComponent(
                    ColorUtils.blendARGB(palette.surfaceElevated, palette.primary, 0.10f + 0.16f * liq),
                    alpha
                )
                val bottom = ColorUtils.setAlphaComponent(
                    ColorUtils.blendARGB(palette.surface, palette.secondary, 0.05f + 0.10f * liq),
                    (alpha - 16).coerceAtLeast(110)
                )
                GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(top, bottom)).apply {
                    cornerRadius = radiusPx
                    val stroke = ColorUtils.setAlphaComponent(
                        if (palette.isDark) Color.WHITE else palette.primary,
                        (54 + 78 * liq).toInt().coerceIn(40, 165)
                    )
                    setStroke(((1.1f + 0.4f * liq) * d).toInt().coerceAtLeast(1), stroke)
                }
            }
            CardSurfaceStyle.NEUMORPH -> {
                val hi = ColorUtils.setAlphaComponent(
                    if (palette.isDark) ColorUtils.blendARGB(palette.surfaceElevated, Color.WHITE, 0.08f)
                    else Color.WHITE,
                    alpha
                )
                val lo = ColorUtils.setAlphaComponent(
                    if (palette.isDark) palette.background else Color.parseColor("#DDE4EE"),
                    alpha
                )
                GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(hi, lo)).apply {
                    cornerRadius = radiusPx
                    setStroke((1.3f * d).toInt().coerceAtLeast(1), palette.strokeColor)
                }
            }
        }

        val itemTint = ColorStateList(
            arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
            intArrayOf(palette.accentText, ColorUtils.setAlphaComponent(palette.textSecondary, 210))
        )
        bar.itemIconTintList = itemTint
        bar.itemTextColor = itemTint
        if (palette.designStyle == AppPalette.MATERIAL_BLACK) {
            // ULTRA Player: neutral raised capsule behind the selected tab, accent icon + label.
            bar.itemActiveIndicatorColor = ColorStateList.valueOf(
                ColorUtils.setAlphaComponent(palette.primary, if (palette.isDark) 56 else 36)
            )
            bar.itemActiveIndicatorWidth = (64 * d).toInt()
            bar.itemActiveIndicatorHeight = (32 * d).toInt()
            val ultraTint = ColorStateList(
                arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                intArrayOf(palette.accentText, palette.textSecondary)
            )
            bar.itemIconTintList = ultraTint
            bar.itemTextColor = ultraTint
        } else {
            bar.itemActiveIndicatorColor = ColorStateList.valueOf(
                ColorUtils.setAlphaComponent(palette.primary, if (palette.isDark) 58 else 42)
            )
        }
        bar.elevation = if (palette.designStyle == AppPalette.MATERIAL_BLACK) 0f else when (surfaceStyle) {
            CardSurfaceStyle.NEUMORPH -> 12f * d
            CardSurfaceStyle.GLASS -> 10f * d
            CardSurfaceStyle.SOLID -> 0f
        }
    }

    fun applyControlsRecursively(
        root: View,
        palette: ResolvedThemePalette,
        sliderStyle: SliderStyle,
        fontStyle: AppFontStyle,
        excludedTreeRoots: Set<View> = emptySet(),
        dangerViewIds: Set<Int> = emptySet()
    ) {
        if (root in excludedTreeRoots) return
        val baseTypeface = when (fontStyle) {
            AppFontStyle.DEFAULT -> Typeface.DEFAULT
            AppFontStyle.SANS_MEDIUM -> Typeface.SANS_SERIF
            AppFontStyle.SERIF -> Typeface.SERIF
            AppFontStyle.MONOSPACE -> Typeface.MONOSPACE
        }
        val d = root.resources.displayMetrics.density

        when (root) {
            is Slider -> {
                val (trackH, thumbR) = when (sliderStyle) {
                    SliderStyle.MATERIAL -> (7 * d).toInt() to (10 * d).toInt()
                    SliderStyle.THICK -> (11 * d).toInt() to (12 * d).toInt()
                    SliderStyle.SLIM -> (4 * d).toInt() to (8 * d).toInt()
                }
                root.trackHeight = trackH
                root.thumbRadius = thumbR
                root.thumbStrokeWidth = (if (sliderStyle == SliderStyle.SLIM) 1.5f else 2.2f) * d
                root.trackActiveTintList = ColorStateList.valueOf(palette.primary)
                root.trackInactiveTintList = ColorStateList.valueOf(
                    ColorUtils.setAlphaComponent(if (palette.isDark) Color.WHITE else palette.textSecondary, if (palette.isDark) 38 else 48)
                )
                root.thumbTintList = ColorStateList.valueOf(Color.WHITE)
                root.thumbStrokeColor = ColorStateList.valueOf(palette.primary)
                root.haloTintList = ColorStateList.valueOf(
                    ColorUtils.setAlphaComponent(palette.primary, 68)
                )
                root.isTickVisible = false
                hideTrackStopIndicator(root)
                if (palette.designStyle == AppPalette.MATERIAL_BLACK) {
                    root.trackHeight = (6 * d).toInt()
                    root.thumbRadius = (10 * d).toInt()
                    root.thumbStrokeWidth = 0f
                    root.thumbTintList = ColorStateList.valueOf(palette.primary)
                    root.trackInactiveTintList = ColorStateList.valueOf(palette.surfaceElevated)
                    root.haloRadius = (18 * d).toInt()
                    root.haloTintList = ColorStateList.valueOf(ColorUtils.setAlphaComponent(palette.primary, 40))
                    if (palette.glassSkin) {
                        // Glass slider: thick frosted track and a raised white glass knob.
                        root.trackHeight = (8 * d).toInt()
                        root.thumbRadius = (11 * d).toInt()
                        root.thumbTintList = ColorStateList.valueOf(Color.WHITE)
                        root.thumbStrokeWidth = 2.5f * d
                        root.thumbStrokeColor = ColorStateList.valueOf(palette.primary)
                        root.thumbElevation = 3f * d
                        root.trackInactiveTintList = ColorStateList.valueOf(
                            if (palette.isDark) ColorUtils.setAlphaComponent(Color.WHITE, 30)
                            else ColorUtils.setAlphaComponent(Color.WHITE, 150)
                        )
                    }
                }
            }
            is RangeSlider -> {
                val (trackH, thumbR) = when (sliderStyle) {
                    SliderStyle.MATERIAL -> (7 * d).toInt() to (10 * d).toInt()
                    SliderStyle.THICK -> (11 * d).toInt() to (12 * d).toInt()
                    SliderStyle.SLIM -> (4 * d).toInt() to (8 * d).toInt()
                }
                root.trackHeight = trackH
                root.thumbRadius = thumbR
                root.thumbStrokeWidth = (if (sliderStyle == SliderStyle.SLIM) 1.5f else 2.2f) * d
                root.trackActiveTintList = ColorStateList.valueOf(palette.primary)
                root.trackInactiveTintList = ColorStateList.valueOf(
                    ColorUtils.setAlphaComponent(if (palette.isDark) Color.WHITE else palette.textSecondary, if (palette.isDark) 38 else 48)
                )
                root.thumbTintList = ColorStateList.valueOf(Color.WHITE)
                root.thumbStrokeColor = ColorStateList.valueOf(palette.primary)
                root.haloTintList = ColorStateList.valueOf(
                    ColorUtils.setAlphaComponent(palette.primary, 68)
                )
                root.isTickVisible = false
                hideTrackStopIndicator(root)
                if (palette.designStyle == AppPalette.MATERIAL_BLACK) {
                    root.trackHeight = (6 * d).toInt()
                    root.thumbRadius = (10 * d).toInt()
                    root.thumbStrokeWidth = 0f
                    root.thumbTintList = ColorStateList.valueOf(palette.primary)
                    root.trackInactiveTintList = ColorStateList.valueOf(palette.surfaceElevated)
                    root.haloRadius = (18 * d).toInt()
                    root.haloTintList = ColorStateList.valueOf(ColorUtils.setAlphaComponent(palette.primary, 40))
                    if (palette.glassSkin) {
                        // Glass slider: thick frosted track and a raised white glass knob.
                        root.trackHeight = (8 * d).toInt()
                        root.thumbRadius = (11 * d).toInt()
                        root.thumbTintList = ColorStateList.valueOf(Color.WHITE)
                        root.thumbStrokeWidth = 2.5f * d
                        root.thumbStrokeColor = ColorStateList.valueOf(palette.primary)
                        root.thumbElevation = 3f * d
                        root.trackInactiveTintList = ColorStateList.valueOf(
                            if (palette.isDark) ColorUtils.setAlphaComponent(Color.WHITE, 30)
                            else ColorUtils.setAlphaComponent(Color.WHITE, 150)
                        )
                    }
                }
            }
            is ProgressBar -> {
                root.progressTintList = ColorStateList.valueOf(palette.primary)
                root.progressBackgroundTintList = ColorStateList.valueOf(
                    ColorUtils.setAlphaComponent(if (palette.isDark) Color.WHITE else palette.textSecondary, 40)
                )
                root.indeterminateTintList = ColorStateList.valueOf(palette.primary)
            }
            is MaterialSwitch -> {
                root.setTextColor(palette.textPrimary)
                root.setTypeface(baseTypeface, root.typeface?.style ?: Typeface.NORMAL)
                root.thumbTintList = ColorStateList(
                    arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                    intArrayOf(Color.WHITE, ColorUtils.setAlphaComponent(if (palette.isDark) Color.WHITE else palette.textSecondary, 210))
                )
                root.trackTintList = ColorStateList(
                    arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                    intArrayOf(
                        palette.primary,
                        ColorUtils.setAlphaComponent(if (palette.isDark) Color.WHITE else palette.surfaceElevated, if (palette.isDark) 32 else 190)
                    )
                )
                root.trackDecorationTintList = ColorStateList(
                    arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                    intArrayOf(
                        ColorUtils.setAlphaComponent(Color.WHITE, 90),
                        ColorUtils.setAlphaComponent(if (palette.isDark) Color.WHITE else palette.strokeColor, if (palette.isDark) 68 else 140)
                    )
                )
            }
            is Chip -> {
                root.setTypeface(baseTypeface, root.typeface?.style ?: Typeface.NORMAL)
                val bgStates = ColorStateList(
                    arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                    intArrayOf(palette.primary, ColorUtils.setAlphaComponent(palette.surfaceElevated, 225))
                )
                val strokeStates = ColorStateList(
                    arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                    intArrayOf(palette.primary, palette.strokeColor)
                )
                val textStates = ColorStateList(
                    arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                    intArrayOf(palette.onPrimary, palette.textPrimary)
                )
                root.chipBackgroundColor = bgStates
                root.chipStrokeColor = strokeStates
                root.chipStrokeWidth = 1f * d
                root.setTextColor(textStates)
            }
            is MaterialButton -> {
                root.setTypeface(baseTypeface, root.typeface?.style ?: Typeface.BOLD)
                val isDanger = root.id in dangerViewIds
                val isOutlined = root.strokeWidth > 0 && root.tag != "dropdown_pill"
                val clean = palette.designStyle == AppPalette.MATERIAL_BLACK
                if (clean && root.tag != "dropdown_pill") {
                    root.cornerRadius = (20 * d).toInt()
                    root.insetTop = 0
                    root.insetBottom = 0
                    root.minHeight = (48 * d).toInt()
                    root.minimumHeight = (48 * d).toInt()
                    root.isAllCaps = false
                }
                if (clean && palette.glassSkin && root.tag != "dropdown_pill") {
                    // Glass keys: crimson solid "accent keys" for main actions, clear glass for the rest.
                    val wasOutlined = root.getTag(R.id.glass_btn_outlined) as? Boolean ?: (isOutlined || root.tag == "tonal_btn")
                    root.setTag(R.id.glass_btn_outlined, wasOutlined)
                    root.backgroundTintList = null
                    root.strokeWidth = 0
                    when {
                        isDanger -> {
                            root.background = GlassSkin.pressable(root, palette, 16f, fill = ColorUtils.setAlphaComponent(Color.parseColor("#EF4444"), if (palette.isDark) 70 else 46), raised = 0.6f)
                            root.setTextColor(if (palette.isDark) Color.parseColor("#FCA5A5") else Color.parseColor("#B91C1C"))
                        }
                        wasOutlined || root.id == R.id.btnThemePalette || root.id == R.id.btnCheckUpdate -> {
                            root.background = GlassSkin.pressable(root, palette, 16f, raised = 0.6f)
                            root.setTextColor(palette.textPrimary)
                        }
                        else -> {
                            root.background = GlassSkin.pressable(root, palette, 16f, fill = palette.primary, raised = 0.6f)
                            root.setTextColor(palette.onPrimary)
                        }
                    }
                } else when {
                    clean && isDanger -> {
                        root.backgroundTintList = ColorStateList.valueOf(ColorUtils.setAlphaComponent(Color.parseColor("#EF4444"), if (palette.isDark) 46 else 30))
                        root.strokeWidth = 0
                        root.setTextColor(if (palette.isDark) Color.parseColor("#FCA5A5") else Color.parseColor("#B91C1C"))
                    }
                    clean && (root.tag == "tonal_btn" || root.id == R.id.btnThemePalette || root.id == R.id.btnCheckUpdate) -> {
                        root.backgroundTintList = ColorStateList.valueOf(palette.surfaceElevated)
                        root.strokeWidth = 0
                        root.setTextColor(palette.textPrimary)
                    }
                    clean && isOutlined -> {
                        root.backgroundTintList = ColorStateList.valueOf(Color.TRANSPARENT)
                        root.strokeColor = ColorStateList.valueOf(palette.strokeColor)
                        root.setTextColor(palette.textPrimary)
                    }
                    isDanger -> {
                        val dangerFill = Color.parseColor("#DC2626")
                        root.backgroundTintList = ColorStateList.valueOf(dangerFill)
                        root.setTextColor(Color.WHITE)
                    }
                    root.tag == "tonal_btn" || root.id == R.id.btnThemePalette || root.id == R.id.btnCheckUpdate -> {
                        root.backgroundTintList = ColorStateList.valueOf(palette.primaryContainer)
                        root.setTextColor(palette.accentText)
                    }
                    isOutlined -> {
                        root.backgroundTintList = ColorStateList.valueOf(Color.TRANSPARENT)
                        root.strokeColor = ColorStateList.valueOf(
                            ColorUtils.setAlphaComponent(palette.accentText, 120)
                        )
                        root.setTextColor(palette.accentText)
                    }
                    root.tag != "dropdown_pill" -> {
                        root.backgroundTintList = ColorStateList.valueOf(palette.primary)
                        root.setTextColor(palette.onPrimary)
                    }
                }
            }
            is TextInputEditText -> {
                root.setTextColor(palette.textPrimary)
                root.setHintTextColor(palette.textSecondary)
                root.setTypeface(baseTypeface, root.typeface?.style ?: Typeface.NORMAL)
            }
            is TextView -> {
                if (root !is TextClock) {
                    val existingStyle = root.typeface?.style ?: Typeface.NORMAL
                    if (root.typeface !== Typeface.MONOSPACE) {
                        root.setTypeface(baseTypeface, existingStyle)
                    }
                }
                if (root.tag != "keep_text_color") {
                    root.setTextColor(
                        if (root.alpha < 0.9f) palette.textSecondary else palette.textPrimary
                    )
                }
            }
        }

        if (root is ViewGroup) {
            for (i in 0 until root.childCount) {
                applyControlsRecursively(root.getChildAt(i), palette, sliderStyle, fontStyle, excludedTreeRoots, dangerViewIds)
            }
        }
    }

    fun applyFontRecursively(root: View, fontStyle: AppFontStyle) {
        val baseTypeface = when (fontStyle) {
            AppFontStyle.DEFAULT -> Typeface.DEFAULT
            AppFontStyle.SANS_MEDIUM -> Typeface.SANS_SERIF
            AppFontStyle.SERIF -> Typeface.SERIF
            AppFontStyle.MONOSPACE -> Typeface.MONOSPACE
        }
        fun walk(v: View) {
            if (v is TextView && v.typeface !== Typeface.MONOSPACE) {
                val style = v.typeface?.style ?: Typeface.NORMAL
                v.setTypeface(baseTypeface, style)
            } else if (v is ViewGroup) {
                for (i in 0 until v.childCount) walk(v.getChildAt(i))
            }
        }
        walk(root)
    }

    fun createProgressDrawable(
        density: Float,
        thicknessDp: Int,
        primaryColor: Int,
        trackColor: Int
    ): LayerDrawable {
        val radiusPx = (thicknessDp * density) / 2f
        val bg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx
            setColor(trackColor)
        }
        val fg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx
            setColor(primaryColor)
        }
        val clip = ClipDrawable(fg, Gravity.START, ClipDrawable.HORIZONTAL)
        return LayerDrawable(arrayOf(bg, clip)).apply {
            setId(0, android.R.id.background)
            setId(1, android.R.id.progress)
        }
    }

    fun styleThemedSeekBar(sb: SeekBar, palette: ResolvedThemePalette, thicknessDp: Int = 6) {
        val d = sb.resources.displayMetrics.density
        val trackHeightPx = (thicknessDp.coerceIn(4, 10) * d).toInt().coerceAtLeast(4)
        val layer = createProgressDrawable(
            d,
            thicknessDp.coerceIn(4, 10),
            palette.primary,
            ColorUtils.setAlphaComponent(palette.textSecondary, 48)
        )
        layer.setLayerHeight(0, trackHeightPx)
        layer.setLayerHeight(1, trackHeightPx)
        layer.setLayerGravity(0, Gravity.CENTER_VERTICAL)
        layer.setLayerGravity(1, Gravity.CENTER_VERTICAL)

        val thumbSize = (18 * d).toInt()
        val thumbDrawable = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setSize(thumbSize, thumbSize)
            setColor(palette.primary)
            setStroke((2 * d).toInt().coerceAtLeast(2), Color.WHITE)
        }
        sb.splitTrack = false
        sb.progressDrawable = layer
        sb.thumb = thumbDrawable
        sb.setPadding((10 * d).toInt(), (8 * d).toInt(), (10 * d).toInt(), (8 * d).toInt())
    }

    class ThemedDropdownHandle(
        val root: LinearLayout,
        private val labelView: TextView,
        private val badgeView: TextView,
        private val chevronView: ImageView,
        private var items: List<String>,
        private var selectedIndex: Int,
        private val fixedTitle: String? = null,
        private val showCheckmarkInPopup: Boolean = true,
        private val onSelect: (Int) -> Unit
    ) {
        private var currentPalette: ResolvedThemePalette = resolvePalette(root.context)

        init {
            root.setOnClickListener { showPopup() }
            refresh(currentPalette)
        }

        fun setSelectedIndex(index: Int) {
            if (items.isEmpty()) return
            selectedIndex = index.coerceIn(0, items.lastIndex)
            labelView.text = fixedTitle ?: items[selectedIndex]
            badgeView.text = if (fixedTitle != null) "${items.size} tools" else "${selectedIndex + 1}/${items.size}"
        }

        fun setItems(newItems: List<String>, newIndex: Int = selectedIndex) {
            items = newItems
            setSelectedIndex(newIndex)
        }

        fun refresh(palette: ResolvedThemePalette) {
            currentPalette = palette
            val d = root.resources.displayMetrics.density
            val fill = when (palette.cardSurfaceStyle) {
                CardSurfaceStyle.GLASS -> ColorUtils.setAlphaComponent(palette.surfaceElevated, if (palette.isDark) 216 else 235)
                CardSurfaceStyle.SOLID -> palette.surfaceElevated
                CardSurfaceStyle.NEUMORPH -> ColorUtils.blendARGB(palette.surfaceElevated, palette.primaryContainer, 0.14f)
            }
            val stroke = ColorUtils.setAlphaComponent(palette.accentText, if (palette.isDark) 96 else 72)
            if (palette.designStyle == AppPalette.MATERIAL_BLACK) {
                // Clean Material field: neutral fill, thin outline, label + chevron, no badge.
                if (palette.glassSkin) {
                    root.background = GlassSkin.pressable(root, palette, 14f, raised = 0.6f)
                } else {
                    applyPillSurface(root, palette.surfaceElevated, palette.strokeColor, cornerDp = 14f, rippleTint = palette.textPrimary)
                }
                attachSpringTouch(root, false)
                labelView.setTextColor(palette.textPrimary)
                labelView.textSize = 15f
                labelView.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL))
                badgeView.visibility = View.GONE
                chevronView.setImageResource(R.drawable.ic_chevron_down)
                chevronView.clearColorFilter()
                chevronView.setColorFilter(palette.textSecondary)
                root.setPadding((16 * d).toInt(), (12 * d).toInt(), (12 * d).toInt(), (12 * d).toInt())
                setSelectedIndex(selectedIndex)
                root.minimumHeight = (50 * d).toInt()
                return
            }
            applyPillSurface(root, fill, stroke, cornerDp = (palette.cornerRadiusDp * 0.72f).coerceIn(10f, 22f), rippleTint = palette.primary)
            attachSpringTouch(root, palette.isFluid)
            labelView.setTextColor(palette.textPrimary)
            badgeView.setTextColor(palette.accentText)
            applyPillSurface(
                badgeView,
                ColorUtils.setAlphaComponent(palette.primary, if (palette.isDark) 36 else 24),
                ColorUtils.setAlphaComponent(palette.accentText, 64),
                cornerDp = 999f,
                rippleTint = palette.primary
            )
            chevronView.setColorFilter(palette.accentText)
            setSelectedIndex(selectedIndex)
            root.minimumHeight = (44 * d).toInt()
        }

        private fun showPopup() {
            if (items.isEmpty()) return
            val ctx = root.context
            val d = ctx.resources.displayMetrics.density
            val palette = resolvePalette(ctx)

            val dialog = Dialog(ctx)
            dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)

            val card = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                setPadding((10 * d).toInt(), (10 * d).toInt(), (10 * d).toInt(), (10 * d).toInt())
                val topBg = ColorUtils.setAlphaComponent(
                    ColorUtils.blendARGB(palette.surfaceElevated, palette.primary, if (palette.isDark) 0.10f else 0.06f),
                    255
                )
                val bottomBg = ColorUtils.setAlphaComponent(
                    palette.surface,
                    255
                )
                background = if (palette.designStyle == AppPalette.MATERIAL_BLACK) {
                    GradientDrawable().apply {
                        cornerRadius = 20f * d
                        setColor(palette.surfaceElevated)
                        setStroke((1f * d).toInt().coerceAtLeast(1), palette.strokeColor)
                    }
                } else GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(topBg, bottomBg)).apply {
                    cornerRadius = 24f * d
                    setStroke(
                        (1.25f * d).toInt().coerceAtLeast(1),
                        ColorUtils.setAlphaComponent(if (palette.isDark) Color.WHITE else palette.primary, if (palette.isDark) 62 else 74)
                    )
                }
            }

            if (!fixedTitle.isNullOrBlank()) {
                card.addView(TextView(ctx).apply {
                    text = fixedTitle
                    textSize = 12f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(palette.textSecondary)
                    setPadding((12 * d).toInt(), (4 * d).toInt(), (12 * d).toInt(), (8 * d).toInt())
                })
            }

            val listColumn = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
            }
            items.forEachIndexed { position, label ->
                val isSel = showCheckmarkInPopup && position == selectedIndex
                val row = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding((14 * d).toInt(), (12 * d).toInt(), (12 * d).toInt(), (12 * d).toInt())
                    layoutParams = LinearLayout.LayoutParams(-1, -2).apply {
                        if (position < items.lastIndex) bottomMargin = (4 * d).toInt()
                    }
                    background = if (isSel && palette.designStyle == AppPalette.MATERIAL_BLACK) {
                        GradientDrawable().apply {
                            cornerRadius = 12f * d
                            setColor(ColorUtils.setAlphaComponent(palette.primary, if (palette.isDark) 40 else 26))
                        }
                    } else if (isSel) {
                        GradientDrawable().apply {
                            cornerRadius = 16f * d
                            setColor(ColorUtils.setAlphaComponent(palette.primary, if (palette.isDark) 62 else 34))
                            setStroke((1f * d).toInt().coerceAtLeast(1), ColorUtils.setAlphaComponent(palette.primary, 130))
                        }
                    } else {
                        RippleDrawable(
                            ColorStateList.valueOf(ColorUtils.setAlphaComponent(palette.primary, 40)),
                            null,
                            GradientDrawable().apply {
                                cornerRadius = 16f * d
                                setColor(Color.WHITE)
                            }
                        )
                    }
                    setOnClickListener {
                        dialog.dismiss()
                        if (fixedTitle == null) setSelectedIndex(position)
                        onSelect(position)
                    }
                }
                row.addView(TextView(ctx).apply {
                    text = label
                    textSize = if (palette.designStyle == AppPalette.MATERIAL_BLACK) 15f else 14f
                    setTypeface(null, if (isSel) Typeface.BOLD else Typeface.NORMAL)
                    setTextColor(if (isSel) palette.accentText else palette.textPrimary)
                }, LinearLayout.LayoutParams(0, -2, 1f))
                if (isSel && palette.designStyle == AppPalette.MATERIAL_BLACK) {
                    row.addView(TextView(ctx).apply {
                        text = "✓"
                        textSize = 16f
                        setTypeface(null, Typeface.BOLD)
                        setTextColor(palette.accentText)
                    })
                } else if (isSel) {
                    val checkBadge = TextView(ctx).apply {
                        text = "✓"
                        textSize = 12f
                        setTypeface(null, Typeface.BOLD)
                        gravity = Gravity.CENTER
                        setTextColor(Color.WHITE)
                        background = GradientDrawable().apply {
                            shape = GradientDrawable.OVAL
                            setColor(palette.primary)
                        }
                    }
                    row.addView(checkBadge, LinearLayout.LayoutParams((22 * d).toInt(), (22 * d).toInt()))
                }
                listColumn.addView(row)
            }

            if (items.size > 6) {
                val scroll = ScrollView(ctx).apply {
                    addView(listColumn)
                }
                card.addView(scroll, LinearLayout.LayoutParams(-1, (320 * d).toInt()))
            } else {
                card.addView(listColumn)
            }

            dialog.setContentView(card)
            dialog.window?.let { win ->
                win.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
                win.setDimAmount(if (palette.designStyle == AppPalette.MATERIAL_BLACK) 0.32f else if (palette.isDark) 0.28f else 0.16f)
                val loc = IntArray(2)
                root.getLocationOnScreen(loc)
                val targetWidth = root.width.coerceAtLeast((256 * d).toInt())
                val screenW = ctx.resources.displayMetrics.widthPixels
                val lp = win.attributes
                lp.gravity = Gravity.TOP or Gravity.START
                lp.width = targetWidth.coerceAtMost(screenW - (28 * d).toInt())
                lp.height = WindowManager.LayoutParams.WRAP_CONTENT
                lp.x = loc[0].coerceIn((14 * d).toInt(), (screenW - lp.width - (14 * d).toInt()).coerceAtLeast((14 * d).toInt()))
                val screenH = ctx.resources.displayMetrics.heightPixels
                card.measure(
                    View.MeasureSpec.makeMeasureSpec(lp.width, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
                )
                val popupH = card.measuredHeight
                val below = loc[1] + root.height + (6 * d).toInt()
                val bottomLimit = screenH - (96 * d).toInt() // keep clear of the bottom tab bar
                lp.y = if (below + popupH > bottomLimit) {
                    (loc[1] - popupH - (6 * d).toInt()).coerceAtLeast((48 * d).toInt())
                } else {
                    below.coerceAtLeast((48 * d).toInt())
                }
                win.attributes = lp
            }
            dialog.setCanceledOnTouchOutside(true)
            dialog.show()
        }
    }

    fun createThemedDropdownButton(
        context: Context,
        items: List<String>,
        initialIndex: Int = 0,
        fixedTitle: String? = null,
        showCheckmarkInPopup: Boolean = true,
        onSelect: (Int) -> Unit
    ): ThemedDropdownHandle {
        val d = context.resources.displayMetrics.density
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            isFocusable = true
            tag = "dropdown_pill"
            setPadding((14 * d).toInt(), (8 * d).toInt(), (12 * d).toInt(), (8 * d).toInt())
        }
        val labelView = TextView(context).apply {
            textSize = 14f
            setTypeface(typeface, Typeface.BOLD)
            maxLines = 1
            tag = "keep_text_color"
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        }
        val badgeView = TextView(context).apply {
            textSize = 11f
            setTypeface(typeface, Typeface.BOLD)
            tag = "keep_text_color"
            setPadding((9 * d).toInt(), (3 * d).toInt(), (9 * d).toInt(), (3 * d).toInt())
            layoutParams = LinearLayout.LayoutParams(-2, -2).apply {
                marginStart = (8 * d).toInt()
                marginEnd = (6 * d).toInt()
            }
        }
        val chevron = ImageView(context).apply {
            setImageResource(android.R.drawable.arrow_down_float)
            layoutParams = LinearLayout.LayoutParams((16 * d).toInt(), (16 * d).toInt())
        }
        root.addView(labelView)
        root.addView(badgeView)
        root.addView(chevron)
        return ThemedDropdownHandle(
            root = root,
            labelView = labelView,
            badgeView = badgeView,
            chevronView = chevron,
            items = items,
            selectedIndex = initialIndex,
            fixedTitle = fixedTitle,
            showCheckmarkInPopup = showCheckmarkInPopup,
            onSelect = onSelect
        )
    }
}
