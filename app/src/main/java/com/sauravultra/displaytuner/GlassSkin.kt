package com.sauravultra.displaytuner

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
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

/** One piece of glass, ported from GlassKeyboard's Look.glass() with depth/shine/border/shadow defaults. */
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

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val path = Path()
    private val r = RectF()

    private fun white(a: Float) = ColorUtils.setAlphaComponent(Color.WHITE, (255 * a).toInt().coerceIn(0, 255))
    private fun shade(a: Float) = ColorUtils.setAlphaComponent(Color.BLACK, (255 * a).toInt().coerceIn(0, 255))

    override fun onBoundsChange(bounds: Rect) {
        super.onBoundsChange(bounds)
        // Leave room inside the bounds for the soft shadow (views clip what's drawn outside).
        val side = if (shadowOn) 1.5f * density else 0f
        val below = if (shadowOn) 4.5f * density else 0f
        r.set(bounds.left + side, bounds.top + if (shadowOn) 0.5f * density else 0f, bounds.right - side, bounds.bottom - below)
        val most = min(r.width(), r.height()) / 2f
        val rad = if (pill) most else min(cornerPx, most)
        path.reset()
        if (topCornersOnly) {
            path.addRoundRect(r, floatArrayOf(rad, rad, rad, rad, 0f, 0f, 0f, 0f), Path.Direction.CW)
        } else {
            path.addRoundRect(r, rad, rad, Path.Direction.CW)
        }
    }

    override fun draw(c: Canvas) {
        if (r.isEmpty) return
        if (shadowOn) {
            // Three faint, growing outlines below the glass: a soft shadow.
            c.save(); c.translate(0f, (1.6f + 1.6f * raised) * density)
            for (i in 1..3) {
                line.shader = null
                line.strokeWidth = i * (1.7f + .5f * raised) * density
                line.color = ColorUtils.setAlphaComponent(
                    if (dark) Color.BLACK else 0xFF6E7B86.toInt(),
                    (shadow * (if (dark) 70 else 34) * (1f + .35f * raised)).toInt().coerceAtMost(255)
                )
                c.drawPath(path, line)
            }
            c.restore()
        }
        if (!solid) {
            // Frost haze
            fillPaint.shader = null
            fillPaint.color = white(0.5f * (if (dark) .055f else .16f))
            c.drawPath(path, fillPaint)
        }
        fillPaint.shader = null
        fillPaint.color = fill ?: GlassSkin.keyFill(dark, black)
        c.drawPath(path, fillPaint)

        if (raised > 0f) {
            // Thick glass: light from above, a darker belly, a gloss over the top half and a dark lower rim.
            c.save(); c.clipPath(path)
            val hi = raised * (if (solid) .30f else if (dark) .16f else .42f)
            val lo = raised * (if (solid) .22f else if (dark) .30f else .10f)
            fillPaint.shader = LinearGradient(0f, r.top, 0f, r.bottom, intArrayOf(white(hi), white(0f), shade(0f), shade(lo)), floatArrayOf(0f, .45f, .6f, 1f), Shader.TileMode.CLAMP)
            c.drawRect(r, fillPaint)
            val g = RectF(r.left + r.width() * .08f, r.top + 1.5f * density, r.right - r.width() * .08f, r.top + r.height() * .5f)
            fillPaint.shader = LinearGradient(0f, g.top, 0f, g.bottom, white(raised * (if (dark && !solid) .10f else .28f)), white(0f), Shader.TileMode.CLAMP)
            c.drawRoundRect(g, g.height() / 2, g.height() / 2, fillPaint)
            fillPaint.shader = null
            line.shader = null
            line.strokeWidth = 2.5f * density
            line.color = shade(raised * (if (dark) .45f else .16f))
            c.save(); c.clipRect(r.left, r.centerY(), r.right, r.bottom + 2 * density)
            c.drawPath(path, line)
            c.restore()
            c.restore()
        }

        // Light caught on the inside of the edge
        c.save(); c.clipPath(path)
        line.strokeWidth = 5f * density
        val a = shine * (if (dark) .10f else .55f) * (if (solid) .35f else 1f)
        line.shader = LinearGradient(0f, r.top, 0f, r.bottom, intArrayOf(white(a), white(a * .15f), white(a * (if (dark) .5f else .7f))), floatArrayOf(0f, .5f, 1f), Shader.TileMode.CLAMP)
        c.drawPath(path, line)
        c.restore()

        // Bright border, fading from top to bottom
        val k = (if (solid) .4f else 1f) * (if (dark) 1f + .7f * raised else 1f)
        line.strokeWidth = borderW
        line.shader = if (dark) {
            LinearGradient(0f, r.top, 0f, r.bottom, intArrayOf(white(.27f * k), white(.10f * k), white(.21f * k)), floatArrayOf(0f, .45f, 1f), Shader.TileMode.CLAMP)
        } else {
            LinearGradient(0f, r.top, 0f, r.bottom, white(.95f * k), white(.7f * k), Shader.TileMode.CLAMP)
        }
        c.drawPath(path, line)
        line.shader = null
    }

    override fun setAlpha(alpha: Int) {
        fillPaint.alpha = alpha
        line.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        fillPaint.colorFilter = colorFilter
        line.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    override fun getOutline(outline: android.graphics.Outline) {
        val rad = if (pill) min(r.width(), r.height()) / 2f else min(cornerPx, min(r.width(), r.height()) / 2f)
        outline.setRoundRect(Rect(r.left.toInt(), r.top.toInt(), r.right.toInt(), r.bottom.toInt()), rad)
    }
}
