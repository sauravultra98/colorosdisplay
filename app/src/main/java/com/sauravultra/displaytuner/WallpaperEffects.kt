package com.sauravultra.displaytuner

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt

/**
 * Glass effects drawn on the working-size bitmap (height ~1200 px), so sizes scale with the picture.
 *  - Reeded: vertical glass ribs. Each rib squeezes a wider slice of the picture (like a cylinder
 *    lens) with a soft highlight on one edge and shadow on the other.
 *  - Glass Grid: the same lens in both directions (square glass blocks).
 *  - Lumina: soft glow (bloom) plus a diagonal sheet of light.
 *  - Frosted: fine grain over a gentle blur, like etched glass.
 */
object WallpaperEffects {

    fun apply(src: Bitmap, effect: WallpaperEffect): Bitmap = when (effect) {
        WallpaperEffect.ORIGINAL -> src
        WallpaperEffect.NARROW_REEDED -> reeded(src, rib = src.height / 64f, gridRows = 0f)
        WallpaperEffect.WIDE_REEDED -> reeded(src, rib = src.height / 24f, gridRows = 0f)
        WallpaperEffect.GLASS_GRID -> reeded(src, rib = src.height / 16f, gridRows = src.height / 16f)
        WallpaperEffect.LUMINA -> lumina(src)
        WallpaperEffect.FROSTED -> frosted(src)
    }

    /** Per-position lens: where to sample (offset within the cell) and how bright. */
    private fun lens(n: Int, cell: Float, squeeze: Float): Pair<IntArray, FloatArray> {
        val map = IntArray(n)
        val shade = FloatArray(n)
        for (i in 0 until n) {
            val c = (i / cell).toInt()
            val u = (i - c * cell + 0.5f) / cell // 0..1 across the rib
            val center = c * cell + cell / 2f
            map[i] = (center + (u - 0.5f) * cell * squeeze).roundToInt().coerceIn(0, n - 1)
            // highlight near the left edge, shadow near the right edge, thin dark seam
            val light = 0.5f + 0.5f * cos(2f * PI.toFloat() * (u - 0.22f))
            var sh = 0.90f + 0.18f * light
            if (u > 0.94f) sh -= 0.10f
            shade[i] = sh
        }
        return map to shade
    }

    private fun reeded(src: Bitmap, rib: Float, gridRows: Float): Bitmap {
        val w = src.width
        val h = src.height
        val inPx = IntArray(w * h)
        src.getPixels(inPx, 0, w, 0, 0, w, h)
        val outPx = IntArray(w * h)
        val (mapX, shadeX) = lens(w, rib.coerceAtLeast(4f), 2.4f)
        val (mapY, shadeY) = if (gridRows > 0f) lens(h, gridRows.coerceAtLeast(4f), 2.4f)
        else IntArray(h) { it } to FloatArray(h) { 1f }
        for (y in 0 until h) {
            val sy = mapY[y] * w
            val shY = shadeY[y]
            val row = y * w
            for (x in 0 until w) {
                val c = inPx[sy + mapX[x]]
                val k = shadeX[x] * shY
                val r = (((c shr 16) and 0xFF) * k).toInt().coerceIn(0, 255)
                val g = (((c shr 8) and 0xFF) * k).toInt().coerceIn(0, 255)
                val b = ((c and 0xFF) * k).toInt().coerceIn(0, 255)
                outPx[row + x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(outPx, 0, w, 0, 0, w, h)
        return out
    }

    private fun lumina(src: Bitmap): Bitmap {
        val w = src.width
        val h = src.height
        val glow = src.copy(Bitmap.Config.ARGB_8888, true)
        WallpaperBlurRenderer.stackBlurInPlace(glow, (h / 30).coerceIn(8, 60))
        val a = IntArray(w * h)
        val g = IntArray(w * h)
        src.getPixels(a, 0, w, 0, 0, w, h)
        glow.getPixels(g, 0, w, 0, 0, w, h)
        glow.recycle()
        for (i in a.indices) {
            val p = a[i]
            val q = g[i]
            // screen blend of the glow at 55 %
            val r = screen((p shr 16) and 0xFF, (q shr 16) and 0xFF)
            val gg = screen((p shr 8) and 0xFF, (q shr 8) and 0xFF)
            val b = screen(p and 0xFF, q and 0xFF)
            a[i] = (0xFF shl 24) or (r shl 16) or (gg shl 8) or b
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(a, 0, w, 0, 0, w, h)
        // diagonal light sheet
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, w.toFloat(), h.toFloat(),
                intArrayOf(0x38FFFFFF, 0x00FFFFFF, 0x1AFFFFFF, 0x00FFFFFF),
                floatArrayOf(0f, 0.38f, 0.55f, 1f), Shader.TileMode.CLAMP
            )
        }
        Canvas(out).drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
        return out
    }

    private fun screen(x: Int, glow: Int): Int {
        val y = glow * 140 / 255 // ~55 %
        return 255 - (255 - x) * (255 - y) / 255
    }

    private fun frosted(src: Bitmap): Bitmap {
        val w = src.width
        val h = src.height
        val out = src.copy(Bitmap.Config.ARGB_8888, true)
        WallpaperBlurRenderer.stackBlurInPlace(out, (h / 90).coerceIn(3, 20))
        val px = IntArray(w * h)
        out.getPixels(px, 0, w, 0, 0, w, h)
        val rnd = java.util.Random(7L) // fixed seed: preview and result get the same grain
        for (i in px.indices) {
            val n = rnd.nextInt(29) - 14 + 6 // grain, slightly brightening
            val p = px[i]
            val r = (((p shr 16) and 0xFF) + n).coerceIn(0, 255)
            val g = (((p shr 8) and 0xFF) + n).coerceIn(0, 255)
            val b = ((p and 0xFF) + n).coerceIn(0, 255)
            px[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
        out.setPixels(px, 0, w, 0, 0, w, h)
        return out
    }
}
