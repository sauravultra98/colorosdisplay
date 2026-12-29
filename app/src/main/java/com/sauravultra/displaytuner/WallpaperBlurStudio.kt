package com.sauravultra.displaytuner

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import java.io.File
import kotlin.math.roundToInt

enum class WallpaperTarget(val label: String, val flags: Int) {
    HOME("Home", WallpaperManager.FLAG_SYSTEM),
    LOCK("Lock", WallpaperManager.FLAG_LOCK),
    BOTH("Both", WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK)
}

/**
 * Blur / dim a wallpaper and apply it. Setting a wallpaper needs only the normal SET_WALLPAPER
 * permission (no root, ADB or Shizuku). The original photo is kept so the blur can be changed
 * or removed later.
 */
object WallpaperBlurStudio {
    private const val PREFS = "wallpaper_blur_prefs"
    private const val WORK_W = 540

    private fun sourceFile(context: Context) = File(context.filesDir, "wp_blur_source.jpg")

    fun hasSource(context: Context): Boolean = sourceFile(context).let { it.exists() && it.length() > 0 }

    fun loadBlur(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt("blur", 40)
    fun loadDim(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt("dim", 0)
    fun loadTarget(context: Context): WallpaperTarget = runCatching {
        WallpaperTarget.valueOf(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("target", "HOME")!!)
    }.getOrDefault(WallpaperTarget.HOME)

    fun saveSettings(context: Context, blur: Int, dim: Int, target: WallpaperTarget) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putInt("blur", blur).putInt("dim", dim).putString("target", target.name).apply()
    }

    private fun screenSize(context: Context): Pair<Int, Int> {
        val dm = context.resources.displayMetrics
        val w = minOf(dm.widthPixels, dm.heightPixels)
        val h = maxOf(dm.widthPixels, dm.heightPixels)
        return w to h
    }

    private fun centerCrop(src: Bitmap, w: Int, h: Int): Bitmap {
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val scale = maxOf(w.toFloat() / src.width, h.toFloat() / src.height)
        val sw = (w / scale).roundToInt().coerceAtMost(src.width)
        val sh = (h / scale).roundToInt().coerceAtMost(src.height)
        val sx = (src.width - sw) / 2
        val sy = (src.height - sh) / 2
        Canvas(out).drawBitmap(src, Rect(sx, sy, sx + sw, sy + sh), Rect(0, 0, w, h), Paint(Paint.FILTER_BITMAP_FLAG))
        return out
    }

    private fun storeSource(context: Context, bmp: Bitmap) {
        val (w, h) = screenSize(context)
        val cropped = centerCrop(bmp, w, h)
        sourceFile(context).outputStream().use { cropped.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        cropped.recycle()
    }

    /**
     * Copies the wallpaper that's applied now. Android 13+ usually refuses this to normal apps;
     * then this fails and the user picks the photo from the gallery instead.
     */
    fun importCurrentWallpaper(context: Context): Result<Unit> = runCatching {
        val wm = WallpaperManager.getInstance(context)
        if (wm.wallpaperInfo != null) error("A live wallpaper is on, so there's no picture to copy.")
        @Suppress("MissingPermission")
        val d: Drawable = wm.drawable ?: error("Android doesn't let apps read the current wallpaper.")
        val bmp = if (d is BitmapDrawable && d.bitmap != null) d.bitmap else {
            val w = d.intrinsicWidth.coerceAtLeast(1); val h = d.intrinsicHeight.coerceAtLeast(1)
            Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { b ->
                d.setBounds(0, 0, w, h); d.draw(Canvas(b))
            }
        }
        storeSource(context, bmp)
    }

    fun importFromUri(context: Context, uri: Uri): Result<Unit> = runCatching {
        val (w, h) = screenSize(context)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0) error("That file isn't a picture.")
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= w && bounds.outHeight / (sample * 2) >= h) sample *= 2
        val bmp = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: error("Couldn't read that picture.")
        storeSource(context, bmp)
        bmp.recycle()
    }

    fun loadSource(context: Context): Bitmap? =
        if (hasSource(context)) BitmapFactory.decodeFile(sourceFile(context).absolutePath) else null

    /**
     * Blurred + dimmed copy of [src] at [outW] x [outH]. Blur always runs at the same working
     * width, so the small preview and the full-size result look identical.
     */
    fun render(src: Bitmap, blur: Int, dim: Int, outW: Int, outH: Int): Bitmap {
        val out: Bitmap
        if (blur <= 0) {
            out = Bitmap.createScaledBitmap(src, outW, outH, true).copy(Bitmap.Config.ARGB_8888, true)
        } else {
            val workW = minOf(WORK_W, src.width)
            val workH = (src.height * workW.toFloat() / src.width).roundToInt().coerceAtLeast(1)
            val work = Bitmap.createScaledBitmap(src, workW, workH, true).copy(Bitmap.Config.ARGB_8888, true)
            val radius = (blur * 0.32f * workW / WORK_W).roundToInt().coerceIn(1, 60)
            WallpaperBlurRenderer.stackBlurInPlace(work, radius)
            out = Bitmap.createScaledBitmap(work, outW, outH, true).copy(Bitmap.Config.ARGB_8888, true)
            work.recycle()
        }
        if (dim > 0) Canvas(out).drawColor(Color.argb((dim * 255 / 100).coerceIn(0, 255), 0, 0, 0))
        return out
    }

    /** Renders at full screen size and sets it as the wallpaper for [target]. */
    fun apply(context: Context, blur: Int, dim: Int, target: WallpaperTarget): Result<Unit> = runCatching {
        val src = loadSource(context) ?: error("Pick a wallpaper first.")
        val result = render(src, blur, dim, src.width, src.height)
        WallpaperManager.getInstance(context).setBitmap(result, null, true, target.flags)
        result.recycle()
        src.recycle()
        saveSettings(context, blur, dim, target)
    }
}
