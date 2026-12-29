package com.sauravultra.displaytuner

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.view.WindowManager
import java.io.File
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

object WallpaperBlurRenderer {
    private const val WALLPAPER_FILE_NAME = "dock_wallpaper_source.jpg"

    fun getWallpaperFile(context: Context): File =
        File(context.filesDir, WALLPAPER_FILE_NAME)

    fun hasCustomWallpaper(context: Context): Boolean {
        val f = getWallpaperFile(context)
        return f.exists() && f.length() > 0L
    }

    fun saveWallpaperFromUri(context: Context, uri: Uri): Result<File> = runCatching {
        val dest = getWallpaperFile(context)
        val tmp = File(context.cacheDir, "wallpaper_tmp.img")
        context.contentResolver.openInputStream(uri)?.use { input ->
            tmp.outputStream().use { out -> input.copyTo(out) }
        } ?: error("Could not read selected image.")

        val (screenW, screenH) = readScreenSizePx(context)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(tmp.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            tmp.delete()
            error("Selected file is not a valid image.")
        }

        val sampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, screenW, screenH)
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeFile(tmp.absolutePath, decodeOpts)
            ?: error("Failed to decode wallpaper image.")
        tmp.delete()

        val cropped = centerCropBitmap(decoded, screenW, screenH)
        if (cropped !== decoded) decoded.recycle()

        dest.outputStream().use { out ->
            cropped.compress(Bitmap.CompressFormat.JPEG, 94, out)
        }
        cropped.recycle()
        DockWallpaperService.refreshIfRunning()
        dest
    }

    /**
     * Copies the current system (static) wallpaper into the dock's source photo so the live
     * wallpaper looks identical to the user's home screen. Returns false when Android does not
     * let us read it (newer versions need extra storage permission); the caller then asks the
     * user to pick the photo instead.
     */
    fun captureSystemWallpaper(context: Context): Boolean = runCatching {
        val wm = WallpaperManager.getInstance(context)
        if (wm.wallpaperInfo != null) return false // a live wallpaper is active, nothing static to copy
        @Suppress("MissingPermission")
        val drawable = wm.drawable ?: return false
        val (screenW, screenH) = readScreenSizePx(context)
        val bmp = drawableToScaledBitmap(drawable, screenW, screenH) ?: return false
        getWallpaperFile(context).outputStream().use { out ->
            bmp.compress(Bitmap.CompressFormat.JPEG, 94, out)
        }
        bmp.recycle()
        DockWallpaperService.refreshIfRunning()
        true
    }.getOrDefault(false)

    fun clearCustomWallpaper(context: Context) {
        runCatching { getWallpaperFile(context).delete() }
        DockWallpaperService.refreshIfRunning()
    }

    fun loadScaledWallpaperBitmap(context: Context, targetW: Int, targetH: Int): Bitmap? {
        val file = getWallpaperFile(context)
        if (!file.exists()) return null
        val decoded = BitmapFactory.decodeFile(file.absolutePath) ?: return null
        if (decoded.width == targetW && decoded.height == targetH) return decoded
        val cropped = centerCropBitmap(decoded, targetW, targetH)
        if (cropped !== decoded) decoded.recycle()
        return cropped
    }

    /**
     * Loads a crisp preview bitmap using (1) user's custom picked dock photo, (2) live system
     * wallpaper when readable, or (3) a vibrant ColorOS-inspired multi-orb ambient artwork.
     */
    fun loadPreviewWallpaperBitmap(
        context: Context,
        targetW: Int = 540,
        targetH: Int = 280
    ): Bitmap {
        loadScaledWallpaperBitmap(context, targetW, targetH)?.let { return it }

        val sysDrawable = runCatching {
            @Suppress("MissingPermission")
            WallpaperManager.getInstance(context).drawable
        }.getOrNull()
        if (sysDrawable != null) {
            drawableToScaledBitmap(sysDrawable, targetW, targetH)?.let { return it }
        }

        // No permission to read the image: paint a soft gradient from the real wallpaper's colours.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            val wc = runCatching {
                WallpaperManager.getInstance(context).getWallpaperColors(WallpaperManager.FLAG_SYSTEM)
            }.getOrNull()
            if (wc != null && WallpaperManager.getInstance(context).wallpaperInfo?.packageName != context.packageName) {
                val p = wc.primaryColor.toArgb()
                val s = wc.secondaryColor?.toArgb() ?: p
                val t = wc.tertiaryColor?.toArgb() ?: s
                val out = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                val c = Canvas(out)
                c.drawRect(0f, 0f, targetW.toFloat(), targetH.toFloat(), Paint().apply {
                    shader = LinearGradient(
                        0f, 0f, targetW.toFloat(), targetH.toFloat(),
                        intArrayOf(p, s, t), null, Shader.TileMode.CLAMP
                    )
                })
                val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(
                        targetW * 0.7f, targetH * 0.3f, targetW * 0.45f,
                        intArrayOf(Color.argb(110, Color.red(t), Color.green(t), Color.blue(t)), Color.TRANSPARENT),
                        floatArrayOf(0f, 1f), Shader.TileMode.CLAMP
                    )
                }
                c.drawCircle(targetW * 0.7f, targetH * 0.3f, targetW * 0.45f, glow)
                return out
            }
        }

        val bmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, targetW.toFloat(), targetH.toFloat(),
                intArrayOf(
                    Color.rgb(18, 34, 68),
                    Color.rgb(66, 36, 94),
                    Color.rgb(20, 68, 86)
                ),
                null,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, targetW.toFloat(), targetH.toFloat(), bgPaint)

        fun drawGlow(cx: Float, cy: Float, r: Float, centerColor: Int) {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    cx, cy, r,
                    intArrayOf(centerColor, Color.TRANSPARENT),
                    floatArrayOf(0f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawCircle(cx, cy, r, paint)
        }
        drawGlow(targetW * 0.22f, targetH * 0.28f, targetW * 0.34f, Color.argb(195, 56, 189, 248))
        drawGlow(targetW * 0.78f, targetH * 0.34f, targetW * 0.30f, Color.argb(180, 232, 121, 249))
        drawGlow(targetW * 0.50f, targetH * 0.78f, targetW * 0.38f, Color.argb(185, 20, 184, 166))

        // Crisp subtle diagonal shimmer lines so blur changes are immediately obvious
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(42, 255, 255, 255)
            strokeWidth = max(2f, targetW / 180f)
        }
        for (i in -2..6) {
            val x = targetW * 0.16f * i
            canvas.drawLine(x, 0f, x + targetH * 0.65f, targetH.toFloat(), linePaint)
        }
        return bmp
    }

    /** Produces a downsampled StackBlurred bitmap for crisp real-time glass preview pills. */
    fun createBlurredPreviewBitmap(source: Bitmap, blurRadius: Int): Bitmap {
        if (blurRadius <= 0) {
            return source.copy(Bitmap.Config.ARGB_8888, false)
        }
        val downScale = 2
        val smallW = (source.width / downScale).coerceAtLeast(32)
        val smallH = (source.height / downScale).coerceAtLeast(24)
        val small = Bitmap.createScaledBitmap(source, smallW, smallH, true)
        val stackR = (blurRadius / 3.2f).roundToInt().coerceIn(1, 42)
        stackBlurInPlace(small, stackR)
        return small
    }

    private fun drawableToScaledBitmap(drawable: Drawable, targetW: Int, targetH: Int): Bitmap? {
        if (drawable is BitmapDrawable && drawable.bitmap != null && !drawable.bitmap.isRecycled) {
            return centerCropBitmap(drawable.bitmap, targetW, targetH)
        }
        val w = drawable.intrinsicWidth.takeIf { it > 0 } ?: targetW
        val h = drawable.intrinsicHeight.takeIf { it > 0 } ?: targetH
        val raw = Bitmap.createBitmap(min(w, targetW * 2), min(h, targetH * 2), Bitmap.Config.ARGB_8888)
        val c = Canvas(raw)
        drawable.setBounds(0, 0, raw.width, raw.height)
        drawable.draw(c)
        val cropped = centerCropBitmap(raw, targetW, targetH)
        if (cropped !== raw) raw.recycle()
        return cropped
    }

    fun drawDockGlassOnCanvas(
        context: Context,
        canvas: Canvas,
        width: Int,
        height: Int,
        wallpaperBitmap: Bitmap?,
        cfg: LauncherDockConfig
    ) {
        if (wallpaperBitmap != null) {
            val destRect = Rect(0, 0, width, height)
            canvas.drawBitmap(wallpaperBitmap, null, destRect, Paint(Paint.FILTER_BITMAP_FLAG))
        } else {
            // Subtle ColorOS-inspired ambient wallpaper fallback until user picks their photo
            val fallbackPaint = Paint().apply {
                shader = LinearGradient(
                    0f, 0f, width.toFloat(), height.toFloat(),
                    intArrayOf(
                        Color.rgb(24, 34, 58),
                        Color.rgb(54, 34, 62),
                        Color.rgb(28, 44, 64)
                    ),
                    null,
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), fallbackPaint)
        }

        if (!cfg.enabled) return

        val density = context.resources.displayMetrics.density
        val marginPx = (cfg.horizontalMarginDp * density).roundToInt()
        val dockWidth = (width - marginPx * 2)
            .coerceIn((72 * density).roundToInt(), width + (120 * density).roundToInt())
        val dockHeight = (cfg.heightDp * density).roundToInt().coerceAtLeast((20 * density).roundToInt())
        val bottomOffsetPx = (cfg.bottomOffsetDp * density).roundToInt()
        val cornerPx = (cfg.cornerRadiusDp * density)

        val left = (width - dockWidth) / 2f
        val right = left + dockWidth
        val bottom = (height - bottomOffsetPx).toFloat()
        val top = bottom - dockHeight
        val dockRect = RectF(left, top, right, bottom)
        val clipPath = Path().apply {
            addRoundRect(dockRect, cornerPx, cornerPx, Path.Direction.CW)
        }

        canvas.save()
        canvas.clipPath(clipPath)

        // Real Gaussian-like frosted blur sampled from the wallpaper area behind the dock pill
        if (cfg.blurRadius > 0 && wallpaperBitmap != null) {
            val pad = (cfg.blurRadius * 1.2f).roundToInt().coerceAtLeast(16)
            val srcL = (left.toInt() - pad).coerceIn(0, wallpaperBitmap.width - 1)
            val srcT = (top.toInt() - pad).coerceIn(0, wallpaperBitmap.height - 1)
            val srcR = (right.toInt() + pad).coerceIn(srcL + 1, wallpaperBitmap.width)
            val srcB = (bottom.toInt() + pad).coerceIn(srcT + 1, wallpaperBitmap.height)
            val cropW = srcR - srcL
            val cropH = srcB - srcT

            if (cropW > 4 && cropH > 4) {
                val crop = Bitmap.createBitmap(wallpaperBitmap, srcL, srcT, cropW, cropH)
                val downScale = 4
                val smallW = (cropW / downScale).coerceAtLeast(8)
                val smallH = (cropH / downScale).coerceAtLeast(8)
                val small = Bitmap.createScaledBitmap(crop, smallW, smallH, true)
                crop.recycle()

                val blurR = (cfg.blurRadius / 3.5f).roundToInt().coerceIn(1, 45)
                stackBlurInPlace(small, blurR)

                val drawDst = RectF(srcL.toFloat(), srcT.toFloat(), srcR.toFloat(), srcB.toFloat())
                canvas.drawBitmap(small, null, drawDst, Paint(Paint.FILTER_BITMAP_FLAG))
                small.recycle()
            }
        }

        // Frosted glass tint gradient
        val gradColors = LauncherDockPrefs.resolveGradientColors(context, cfg.style, cfg.opacityPercent)
        val glassPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, dockRect.top, 0f, dockRect.bottom,
                gradColors[0], gradColors[1],
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(dockRect, glassPaint)
        canvas.restore()

        // Delicate specular glass rim
        if (cfg.glassBorder) {
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = max(1f, density * cfg.borderWidthDp)
                color = LauncherDockPrefs.resolveBorderColor(cfg)
            }
            canvas.drawRoundRect(dockRect, cornerPx, cornerPx, borderPaint)
        }
    }

    private fun readScreenSizePx(context: Context): Pair<Int, Int> {
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        if (wm != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val b = wm.currentWindowMetrics.bounds
            return b.width() to b.height()
        }
        val dm = context.resources.displayMetrics
        return dm.widthPixels to dm.heightPixels
    }

    private fun calculateInSampleSize(srcW: Int, srcH: Int, reqW: Int, reqH: Int): Int {
        var inSampleSize = 1
        while ((srcW / inSampleSize) > reqW * 2 && (srcH / inSampleSize) > reqH * 2) {
            inSampleSize *= 2
        }
        return inSampleSize.coerceAtLeast(1)
    }

    private fun centerCropBitmap(src: Bitmap, targetW: Int, targetH: Int): Bitmap {
        val scale = max(targetW.toFloat() / src.width, targetH.toFloat() / src.height)
        val scaledW = (src.width * scale).roundToInt().coerceAtLeast(targetW)
        val scaledH = (src.height * scale).roundToInt().coerceAtLeast(targetH)
        val scaled = Bitmap.createScaledBitmap(src, scaledW, scaledH, true)
        val x = ((scaledW - targetW) / 2).coerceAtLeast(0)
        val y = ((scaledH - targetH) / 2).coerceAtLeast(0)
        val out = Bitmap.createBitmap(scaled, x, y, targetW, targetH)
        if (scaled !== out && scaled !== src) scaled.recycle()
        return out
    }

    /**
     * Fast in-place StackBlur (Mario Klingemann algorithm) for silky frosted glass without GPU/hidden-API issues.
     */
    internal fun stackBlurInPlace(bitmap: Bitmap, radius: Int) {
        if (radius < 1) return
        val w = bitmap.width
        val h = bitmap.height
        val pix = IntArray(w * h)
        bitmap.getPixels(pix, 0, w, 0, 0, w, h)

        val wm = w - 1
        val hm = h - 1
        val wh = w * h
        val div = radius + radius + 1

        val r = IntArray(wh)
        val g = IntArray(wh)
        val b = IntArray(wh)
        val vmin = IntArray(max(w, h))

        var divsum = (div + 1) shr 1
        divsum *= divsum
        val dv = IntArray(256 * divsum)
        for (i in dv.indices) dv[i] = i / divsum

        val stack = Array(div) { IntArray(3) }
        val r1 = radius + 1

        var yw = 0
        var yi = 0
        for (y in 0 until h) {
            var rsum = 0; var gsum = 0; var bsum = 0
            var routsum = 0; var goutsum = 0; var boutsum = 0
            var rinsum = 0; var ginsum = 0; var binsum = 0

            for (i in -radius..radius) {
                val p = pix[yi + i.coerceIn(0, wm)]
                val sir = stack[i + radius]
                sir[0] = (p and 0xff0000) shr 16
                sir[1] = (p and 0x00ff00) shr 8
                sir[2] = p and 0x0000ff
                val rbs = r1 - abs(i)
                rsum += sir[0] * rbs; gsum += sir[1] * rbs; bsum += sir[2] * rbs
                if (i > 0) {
                    rinsum += sir[0]; ginsum += sir[1]; binsum += sir[2]
                } else {
                    routsum += sir[0]; goutsum += sir[1]; boutsum += sir[2]
                }
            }
            var stackpointer = radius
            for (x in 0 until w) {
                r[yi] = dv[rsum]; g[yi] = dv[gsum]; b[yi] = dv[bsum]
                rsum -= routsum; gsum -= goutsum; bsum -= boutsum

                val stackstart = stackpointer - radius + div
                val sir = stack[stackstart % div]
                routsum -= sir[0]; goutsum -= sir[1]; boutsum -= sir[2]

                if (y == 0) vmin[x] = (x + radius + 1).coerceAtMost(wm)
                val p = pix[yw + vmin[x]]
                sir[0] = (p and 0xff0000) shr 16
                sir[1] = (p and 0x00ff00) shr 8
                sir[2] = p and 0x0000ff
                rinsum += sir[0]; ginsum += sir[1]; binsum += sir[2]
                rsum += rinsum; gsum += ginsum; bsum += binsum

                stackpointer = (stackpointer + 1) % div
                val sirNext = stack[stackpointer]
                routsum += sirNext[0]; goutsum += sirNext[1]; boutsum += sirNext[2]
                rinsum -= sirNext[0]; ginsum -= sirNext[1]; binsum -= sirNext[2]
                yi++
            }
            yw += w
        }

        for (x in 0 until w) {
            var rsum = 0; var gsum = 0; var bsum = 0
            var routsum = 0; var goutsum = 0; var boutsum = 0
            var rinsum = 0; var ginsum = 0; var binsum = 0
            var yp = -radius * w
            for (i in -radius..radius) {
                yi = max(0, yp) + x
                val sir = stack[i + radius]
                sir[0] = r[yi]; sir[1] = g[yi]; sir[2] = b[yi]
                val rbs = r1 - abs(i)
                rsum += r[yi] * rbs; gsum += g[yi] * rbs; bsum += b[yi] * rbs
                if (i > 0) {
                    rinsum += sir[0]; ginsum += sir[1]; binsum += sir[2]
                } else {
                    routsum += sir[0]; goutsum += sir[1]; boutsum += sir[2]
                }
                if (i < hm) yp += w
            }
            yi = x
            var stackpointer = radius
            for (y in 0 until h) {
                pix[yi] = (0xff shl 24) or (dv[rsum] shl 16) or (dv[gsum] shl 8) or dv[bsum]
                rsum -= routsum; gsum -= goutsum; bsum -= boutsum

                val stackstart = stackpointer - radius + div
                val sir = stack[stackstart % div]
                routsum -= sir[0]; goutsum -= sir[1]; boutsum -= sir[2]

                if (x == 0) vmin[y] = (y + r1).coerceAtMost(hm) * w
                val p = x + vmin[y]
                sir[0] = r[p]; sir[1] = g[p]; sir[2] = b[p]
                rinsum += sir[0]; ginsum += sir[1]; binsum += sir[2]
                rsum += rinsum; gsum += ginsum; bsum += binsum

                stackpointer = (stackpointer + 1) % div
                val sirNext = stack[stackpointer]
                routsum += sirNext[0]; goutsum += sirNext[1]; boutsum += sirNext[2]
                rinsum -= sirNext[0]; ginsum -= sirNext[1]; binsum -= sirNext[2]
                yi += w
            }
        }
        bitmap.setPixels(pix, 0, w, 0, 0, w, h)
    }
}
