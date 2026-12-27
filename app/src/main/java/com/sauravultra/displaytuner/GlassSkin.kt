package com.sauravultra.displaytuner

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.View
import androidx.core.graphics.ColorUtils
import kotlin.math.min

/**
 * The Glass Keyboard look (sauravultra98/GlassKeyboard, "Glass" theme with its default
 * settings) applied to this app: a soft two-colour background with blurred colour glows, and
 * every card / button drawn as a piece of glass. Glass means a clear white (or dark grey) fill,
 * a frosted haze, light caught inside the edge, a bright border fading top to bottom, a
 * three-layer soft shadow and, on small pieces, raised thick-glass depth.
 */
object GlassSkin {
    private const val KEY = "glass_skin"

    fun isEnabled(context: Context): Boolean =
        context.getSharedPreferences("theme_palette_prefs", Context.MODE_PRIVATE).getBoolean(KEY, true)

    fun setEnabled(context: Context, on: Boolean) {
        context.getSharedPreferences("theme_palette_prefs", Context.MODE_PRIVATE).edit().putBoolean(KEY, on).apply()
    }

    // Glass preset colours (light / dark) from the keyboard.
    const val LIGHT_TOP = 0xFFD2D8DF.toInt()
    const val LIGHT_BOTTOM = 0xFFC9D3D5.toInt()
    const val DARK_TOP = 0xFF171716.toInt()
    const val DARK_BOTTOM = 0xFF121211.toInt()
    const val TEXT_LIGHT = 0xFF1D2629.toInt()
    const val TEXT_DARK = 0xFFE9E9E8.toInt()

    /** Key fill: glass 45, frost 50, key_light 0 / key_dark 19 (pitch black: grey 0x5A, more solid). */
    fun keyFill(dark: Boolean, black: Boolean): Int = when {
        black -> ColorUtils.setAlphaComponent(Color.rgb(0x5A, 0x5A, 0x5A), (255 * (1f - 0.45f * 0.6f)).toInt())
        dark -> ColorUtils.setAlphaComponent(Color.rgb(60, 60, 60), (255 * (1f - 0.45f * 0.92f)).toInt())
        else -> ColorUtils.setAlphaComponent(0xFFFBFFFF.toInt(), (255 * (1f - 0.45f * 0.95f)).toInt())
    }

    /** The same glass made opaque over the background: for pop-ups that must cover content. */
    fun floatColor(dark: Boolean, black: Boolean): Int {
        val base = if (black) Color.rgb(0x5A, 0x5A, 0x5A) else if (dark) Color.rgb(60, 60, 60) else 0xFFFBFFFF.toInt()
        val top = if (black) Color.BLACK else if (dark) DARK_TOP else LIGHT_TOP
        return ColorUtils.compositeColors(ColorUtils.setAlphaComponent(base, if (dark) 235 else 245), top)
    }

    fun backdrop(dark: Boolean, black: Boolean): Drawable = GlassBackdropDrawable(dark, black)

    /** Vivid tints for the round icon bubbles, one per card (cycled). */
    val ORB_COLORS = intArrayOf(
        0xFFF43F5E.toInt(), // rose
        0xFF3B82F6.toInt(), // blue
        0xFF8B5CF6.toInt(), // violet
        0xFF14B8A6.toInt(), // teal
        0xFFF59E0B.toInt(), // amber
        0xFFEC4899.toInt()  // pink
    )

    /** A round, coloured glass bubble for row icons: tinted glass, glossy top, white rim, soft shadow. */
    fun orb(context: Context, tint: Int, dark: Boolean): Drawable =
        GlassOrbDrawable(context.resources.displayMetrics.density, tint, dark)

    fun surface(
        context: Context,
        palette: ResolvedThemePalette,
        cornerDp: Float,
        fill: Int? = null,
        raised: Float = 0f,
        shadow: Boolean = true,
        pill: Boolean = false,
        topCornersOnly: Boolean = false
    ): Drawable = GlassSurfaceDrawable(
        density = context.resources.displayMetrics.density,
        dark = palette.isDark,
        black = palette.isAmoled,
        cornerPx = cornerDp * context.resources.displayMetrics.density,
        fill = fill,
        raised = raised,
        shadowOn = shadow,
        pill = pill,
        topCornersOnly = topCornersOnly
    )

    /** Glass with a press ripple clipped to the same rounded shape. */
    fun pressable(view: View, palette: ResolvedThemePalette, cornerDp: Float, fill: Int? = null, raised: Float = 0f, pill: Boolean = false): Drawable {
        val d = view.resources.displayMetrics.density
        val mask = GradientDrawable().apply {
            setColor(Color.WHITE)
            cornerRadius = if (pill) 999f * d else cornerDp * d
        }
        return RippleDrawable(
            ColorStateList.valueOf(if (palette.isDark) 0x33FFFFFF else 0x22000000),
            surface(view.context, palette, cornerDp, fill, raised, shadow = true, pill = pill),
            mask
        )
    }
}

private class GlassBackdropDrawable(private val dark: Boolean, private val black: Boolean) : Drawable() {
    private class Glow(val color: Int, val x: Float, val y: Float, val r: Float)

    private val top = if (black) Color.BLACK else if (dark) GlassSkin.DARK_TOP else GlassSkin.LIGHT_TOP
    private val bottom = if (black) Color.BLACK else if (dark) GlassSkin.DARK_BOTTOM else GlassSkin.LIGHT_BOTTOM

    // The keyboard's glows, spread over a tall screen (x/r are parts of the width, y of the height).
    private val glows = when {
        black -> emptyList()
        dark -> listOf(
            Glow(0x40353A52, .30f, .06f, .70f), Glow(0x33304038, .85f, .30f, .70f),
            Glow(0x40353A52, .70f, .62f, .75f), Glow(0x33304038, .15f, .90f, .70f)
        )
        else -> listOf(
            Glow(0xCCB5CBDD.toInt(), .28f, .05f, .62f), Glow(0xE6A4DCCB.toInt(), .62f, .16f, .58f),
            Glow(0xB3E3B9C4.toInt(), .96f, .08f, .55f), Glow(0x80B9D6D4.toInt(), .10f, .46f, .66f),
            Glow(0xE6A4DCCB.toInt(), .82f, .62f, .66f), Glow(0xB3E3B9C4.toInt(), .20f, .86f, .62f),
            Glow(0xCCB5CBDD.toInt(), .90f, .98f, .58f)
        )
    }

    private var cache: Bitmap? = null
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)

    override fun draw(canvas: Canvas) {
        val b = bounds
        if (b.width() <= 0 || b.height() <= 0) return
        val scale = 4
        val bw = (b.width() / scale).coerceAtLeast(1)
        val bh = (b.height() / scale).coerceAtLeast(1)
        val bmp = cache?.takeIf { it.width == bw && it.height == bh } ?: render(bw, bh).also { cache?.recycle(); cache = it }
        canvas.drawBitmap(bmp, null, b, paint)
    }

    private fun render(w: Int, h: Int): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
        p.shader = LinearGradient(0f, 0f, 0f, h.toFloat(), top, bottom, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
        for (g in glows) {
            p.shader = RadialGradient(g.x * w, g.y * h, g.r * w, g.color, ColorUtils.setAlphaComponent(g.color, 0), Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
        }
        return bmp
    }

    override fun setAlpha(alpha: Int) { paint.alpha = alpha }
    override fun setColorFilter(colorFilter: ColorFilter?) { paint.colorFilter = colorFilter }
    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.OPAQUE
}

/**
 * One piece of glass, ported from GlassKeyboard's Look.glass() (depth/shine/border/shadow
 * defaults). Drawn only with rounded rects and rect clips, and gradients built once per
 * size, so long cards stay smooth while scrolling.
 */
private class GlassSurfaceDrawable(
    private val density: Float,
    private val dark: Boolean,
    private val black: Boolean,
    private val cornerPx: Float,
    private val fill: Int?,
    private val raised: Float,
    private val shadowOn: Boolean,
    private val pill: Boolean,
    private val topCornersOnly: Boolean
) : Drawable() {
    private val shine = 0.60f
    private val shadow = 0.40f
    private val borderW = 0.25f * 4f * density
    private val solid = fill != null && Color.alpha(fill) > 250

    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val hazePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val depthPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glossPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val shinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

    private val r = RectF()          // the glass
    private val shapeR = RectF()     // r, extended below the bounds when only the top corners are round
    private val inner = RectF()
    private val gloss = RectF()
    private var rad = 0f
    private val clip = RectF()

    private fun white(a: Float) = ColorUtils.setAlphaComponent(Color.WHITE, (255 * a).toInt().coerceIn(0, 255))
    private fun shade(a: Float) = ColorUtils.setAlphaComponent(Color.BLACK, (255 * a).toInt().coerceIn(0, 255))

    init {
        hazePaint.color = white(0.5f * (if (dark) .055f else .16f))
        fillPaint.color = fill ?: GlassSkin.keyFill(dark, black)
        shinePaint.strokeWidth = 2.5f * density
        borderPaint.strokeWidth = borderW
        rimPaint.strokeWidth = 2.5f * density
        rimPaint.color = shade(raised * (if (dark) .45f else .16f))
    }

    override fun onBoundsChange(bounds: Rect) {
        super.onBoundsChange(bounds)
        // Leave room inside the bounds for the soft shadow (views clip what's drawn outside).
        val side = if (shadowOn) 1.5f * density else 0f
        val below = if (shadowOn) 4.5f * density else 0f
        r.set(bounds.left + side, bounds.top + if (shadowOn) 0.5f * density else 0f, bounds.right - side, bounds.bottom - below)
        clip.set(bounds)
        val most = min(r.width(), r.height()) / 2f
        rad = if (pill) most else min(cornerPx, most)
        shapeR.set(r)
        if (topCornersOnly) shapeR.bottom = r.bottom + rad + 4f * density
        inner.set(shapeR); inner.inset(1.25f * density, 1.25f * density)
        if (r.isEmpty) return

        val a = shine * (if (dark) .10f else .55f) * (if (solid) .35f else 1f)
        shinePaint.shader = LinearGradient(0f, r.top, 0f, r.bottom, intArrayOf(white(a), white(a * .15f), white(a * (if (dark) .5f else .7f))), floatArrayOf(0f, .5f, 1f), Shader.TileMode.CLAMP)
        val k = (if (solid) .4f else 1f) * (if (dark) 1f + .7f * raised else 1f)
        borderPaint.shader = if (dark) {
            LinearGradient(0f, r.top, 0f, r.bottom, intArrayOf(white(.27f * k), white(.10f * k), white(.21f * k)), floatArrayOf(0f, .45f, 1f), Shader.TileMode.CLAMP)
        } else {
            LinearGradient(0f, r.top, 0f, r.bottom, white(.95f * k), white(.7f * k), Shader.TileMode.CLAMP)
        }
        if (raised > 0f) {
            val hi = raised * (if (solid) .30f else if (dark) .16f else .42f)
            val lo = raised * (if (solid) .22f else if (dark) .30f else .10f)
            depthPaint.shader = LinearGradient(0f, r.top, 0f, r.bottom, intArrayOf(white(hi), white(0f), shade(0f), shade(lo)), floatArrayOf(0f, .45f, .6f, 1f), Shader.TileMode.CLAMP)
            gloss.set(r.left + r.width() * .08f, r.top + 1.5f * density, r.right - r.width() * .08f, r.top + r.height() * .5f)
            glossPaint.shader = LinearGradient(0f, gloss.top, 0f, gloss.bottom, white(raised * (if (dark && !solid) .10f else .28f)), white(0f), Shader.TileMode.CLAMP)
        }
    }

    override fun draw(c: Canvas) {
        if (r.isEmpty) return
        val save = c.save()
        c.clipRect(clip)
        if (shadowOn) {
            // Three faint, growing outlines below the glass: a soft shadow.
            c.save(); c.translate(0f, (1.6f + 1.6f * raised) * density)
            val col = ColorUtils.setAlphaComponent(
                if (dark) Color.BLACK else 0xFF6E7B86.toInt(),
                (shadow * (if (dark) 70 else 34) * (1f + .35f * raised)).toInt().coerceAtMost(255)
            )
            shadowPaint.color = col
            for (i in 1..3) {
                shadowPaint.strokeWidth = i * (1.7f + .5f * raised) * density
                c.drawRoundRect(shapeR, rad, rad, shadowPaint)
            }
            c.restore()
        }
        if (!solid) c.drawRoundRect(shapeR, rad, rad, hazePaint)
        c.drawRoundRect(shapeR, rad, rad, fillPaint)
        if (raised > 0f) {
            // Thick glass: light from above, a darker belly, a gloss over the top half, a dark lower rim.
            c.drawRoundRect(shapeR, rad, rad, depthPaint)
            c.drawRoundRect(gloss, gloss.height() / 2, gloss.height() / 2, glossPaint)
            c.save(); c.clipRect(r.left - 2 * density, r.centerY(), r.right + 2 * density, r.bottom + 2 * density)
            c.drawRoundRect(inner, (rad - 1.25f * density).coerceAtLeast(0f), (rad - 1.25f * density).coerceAtLeast(0f), rimPaint)
            c.restore()
        }
        // Light caught on the inside of the edge, then the bright border.
        c.drawRoundRect(inner, (rad - 1.25f * density).coerceAtLeast(0f), (rad - 1.25f * density).coerceAtLeast(0f), shinePaint)
        c.drawRoundRect(shapeR, rad, rad, borderPaint)
        c.restoreToCount(save)
    }

    override fun setAlpha(alpha: Int) {
        listOf(hazePaint, fillPaint, shinePaint, borderPaint).forEach { it.alpha = alpha }
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        listOf(shadowPaint, hazePaint, fillPaint, depthPaint, glossPaint, rimPaint, shinePaint, borderPaint).forEach { it.colorFilter = colorFilter }
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    override fun getOutline(outline: android.graphics.Outline) {
        outline.setRoundRect(Rect(r.left.toInt(), r.top.toInt(), r.right.toInt(), r.bottom.toInt()), rad)
    }
}


/** Round coloured glass bubble (row icons). Gradients are built once per size. */
private class GlassOrbDrawable(
    private val density: Float,
    private val tint: Int,
    private val dark: Boolean
) : Drawable() {
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glossPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val gloss = RectF()
    private var cx = 0f
    private var cy = 0f
    private var radius = 0f

    override fun onBoundsChange(bounds: Rect) {
        val inset = 2f * density
        radius = (min(bounds.width(), bounds.height()) / 2f - inset).coerceAtLeast(1f)
        cx = bounds.exactCenterX()
        cy = bounds.exactCenterY() - 0.5f * density
        val light = ColorUtils.blendARGB(tint, Color.WHITE, if (dark) 0.25f else 0.45f)
        fillPaint.shader = LinearGradient(
            cx - radius, cy - radius, cx + radius, cy + radius,
            ColorUtils.setAlphaComponent(light, if (dark) 120 else 150),
            ColorUtils.setAlphaComponent(tint, if (dark) 70 else 85),
            Shader.TileMode.CLAMP
        )
        shadowPaint.shader = RadialGradient(
            cx, cy + 1.8f * density, radius + 2f * density,
            intArrayOf(ColorUtils.setAlphaComponent(tint, if (dark) 70 else 60), Color.TRANSPARENT),
            floatArrayOf(0.78f, 1f), Shader.TileMode.CLAMP
        )
        gloss.set(cx - radius * 0.62f, cy - radius * 0.90f, cx + radius * 0.62f, cy - radius * 0.05f)
        glossPaint.shader = LinearGradient(
            0f, gloss.top, 0f, gloss.bottom,
            ColorUtils.setAlphaComponent(Color.WHITE, if (dark) 70 else 120), Color.TRANSPARENT,
            Shader.TileMode.CLAMP
        )
        rimPaint.strokeWidth = 1.1f * density
        rimPaint.shader = LinearGradient(
            0f, cy - radius, 0f, cy + radius,
            ColorUtils.setAlphaComponent(Color.WHITE, if (dark) 140 else 230),
            ColorUtils.setAlphaComponent(Color.WHITE, if (dark) 25 else 60),
            Shader.TileMode.CLAMP
        )
    }

    override fun draw(canvas: Canvas) {
        if (radius <= 1f) return
        canvas.drawCircle(cx, cy + 1.8f * density, radius + 2f * density, shadowPaint)
        canvas.drawCircle(cx, cy, radius, fillPaint)
        canvas.drawOval(gloss, glossPaint)
        canvas.drawCircle(cx, cy, radius - rimPaint.strokeWidth / 2f, rimPaint)
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
