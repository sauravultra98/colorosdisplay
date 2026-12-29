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

/** Glass effects, similar in spirit to the ColorOS picker's Effects row. */
enum class WallpaperEffect(val label: String) {
    ORIGINAL("Original"),
    NARROW_REEDED("Narrow Reeded"),
    WIDE_REEDED("Wide Reeded"),
    LUMINA("Lumina"),
    GLASS_GRID("Glass Grid"),
    FROSTED("Frosted")
}

/**
 * Blur / dim a wallpaper and apply it. Setting a wallpaper needs only the normal SET_WALLPAPER
 * permission (no root, ADB or Shizuku). The original photo is kept so the blur can be changed
 * or removed later.
 */
object WallpaperBlurStudio {
    private const val PREFS = "wallpaper_blur_prefs"
    private const val WORK_H = 1200

    private fun sourceFile(context: Context) = File(context.filesDir, "wp_blur_source.jpg")

    fun hasSource(context: Context): Boolean = sourceFile(context).let { it.exists() && it.length() > 0 }

    fun loadBlur(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt("blur", 40)
    fun loadDim(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt("dim", 0)
    fun loadTarget(context: Context): WallpaperTarget = runCatching {
        WallpaperTarget.valueOf(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("target", "HOME")!!)
    }.getOrDefault(WallpaperTarget.HOME)

    fun loadEffect(context: Context): WallpaperEffect = runCatching {
        WallpaperEffect.valueOf(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("effect", "ORIGINAL")!!)
    }.getOrDefault(WallpaperEffect.ORIGINAL)

    fun saveEffect(context: Context, effect: WallpaperEffect) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("effect", effect.name).apply()
    }

    fun loadStrength(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt("effect_strength", 35)
    fun saveStrength(context: Context, v: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt("effect_strength", v).apply()
    }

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

    /**
     * Keeps the whole picture (no crop to screen size), so a wide photo stays wide and ColorOS's
     * "Scroll" wallpaper effect still has room to scroll. Only very large photos are scaled down.
     */
    private fun storeSource(context: Context, bmp: Bitmap) {
        val (_, screenH) = screenSize(context)
        val maxH = (screenH * 1.25f).roundToInt()
        val scale = minOf(1f, maxH.toFloat() / bmp.height, 4096f / bmp.width)
        val out = if (scale < 1f) {
            Bitmap.createScaledBitmap(bmp, (bmp.width * scale).roundToInt().coerceAtLeast(1),
                (bmp.height * scale).roundToInt().coerceAtLeast(1), true)
        } else bmp
        sourceFile(context).outputStream().use { out.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        if (out !== bmp) out.recycle()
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
        val (w0, h) = screenSize(context)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0) error("That file isn't a picture.")
        var sample = 1
        while (bounds.outHeight / (sample * 2) >= h && bounds.outWidth / (sample * 2) >= w0) sample *= 2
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
     * height, so the small preview and the full-size result look identical.
     */
    fun render(
        src: Bitmap, blur: Int, dim: Int, outW: Int, outH: Int,
        effect: WallpaperEffect = WallpaperEffect.ORIGINAL,
        strength: Int = 100
    ): Bitmap {
        val out: Bitmap
        val fxOn = effect != WallpaperEffect.ORIGINAL && strength > 0
        if (blur <= 0 && !fxOn) {
            out = Bitmap.createScaledBitmap(src, outW, outH, true).copy(Bitmap.Config.ARGB_8888, true)
        } else {
            // Everything runs at the same working height, so preview and result look identical.
            val workH = minOf(WORK_H, src.height)
            val workW = (src.width * workH.toFloat() / src.height).roundToInt().coerceAtLeast(1)
            var work = Bitmap.createScaledBitmap(src, workW, workH, true).copy(Bitmap.Config.ARGB_8888, true)
            if (blur > 0) {
                val radius = (blur * 0.32f * workH / WORK_H).roundToInt().coerceIn(1, 60)
                WallpaperBlurRenderer.stackBlurInPlace(work, radius)
            }
            if (fxOn) {
                val fx = WallpaperEffects.apply(work, effect)
                if (fx !== work) {
                    if (strength >= 100) { work.recycle(); work = fx }
                    else {
                        // Effect strength = how opaque the effect is over the picture.
                        val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply { alpha = strength.coerceIn(0, 100) * 255 / 100 }
                        Canvas(work).drawBitmap(fx, 0f, 0f, paint)
                        fx.recycle()
                    }
                }
            }
            out = Bitmap.createScaledBitmap(work, outW, outH, true).copy(Bitmap.Config.ARGB_8888, true)
            work.recycle()
        }
        if (dim > 0) Canvas(out).drawColor(Color.argb((dim * 255 / 100).coerceIn(0, 255), 0, 0, 0))
        return out
    }

    /** Android 13+ lets apps read the applied wallpaper only with "All files access". */
    fun hasAllFilesAccess(): Boolean =
        android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.R ||
            android.os.Environment.isExternalStorageManager()

    fun allFilesAccessIntent(context: Context): android.content.Intent =
        android.content.Intent(
            android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
            Uri.parse("package:${context.packageName}")
        )

    private const val TEMP_DIR = "wp_apply"

    /**
     * Renders the picture and returns a uri the ColorOS picker accepts. ColorOS's wallpaper setter
     * only takes gallery (MediaStore) pictures, so a short-lived copy is added and deleted again
     * by [clearTemp] as soon as the wallpaper is applied. Older Android: private FileProvider file.
     */
    fun renderToTemp(context: Context, blur: Int, dim: Int, effect: WallpaperEffect, strength: Int): Result<Uri> = runCatching {
        clearTemp(context)
        val src = loadSource(context) ?: error("Load a wallpaper first.")
        val result = render(src, blur, dim, src.width, src.height, effect, strength)
        src.recycle()
        val name = "$TEMP_PREFIX${System.currentTimeMillis()}.jpg"
        val uri: Uri = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            val values = android.content.ContentValues().apply {
                put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, name)
                put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(android.provider.MediaStore.Images.Media.RELATIVE_PATH, "Pictures/ColorOS Tuner")
                put(android.provider.MediaStore.Images.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val u = resolver.insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("Couldn't prepare the picture.")
            resolver.openOutputStream(u)?.use { result.compress(Bitmap.CompressFormat.JPEG, 96, it) }
            values.clear()
            values.put(android.provider.MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(u, values, null, null)
            u
        } else {
            val dir = File(context.cacheDir, TEMP_DIR).apply { mkdirs() }
            val f = File(dir, name)
            f.outputStream().use { result.compress(Bitmap.CompressFormat.JPEG, 96, it) }
            androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f)
        }
        result.recycle()
        saveSettings(context, blur, dim, loadTarget(context))
        saveEffect(context, effect)
        saveStrength(context, strength)
        uri
    }

    private const val TEMP_PREFIX = "tuner_tmp_"

    /** Deletes the short-lived copy handed to the picker (and any older saved copies). */
    fun clearTemp(context: Context) {
        File(context.cacheDir, TEMP_DIR).listFiles()?.forEach { it.delete() }
        deleteOldGalleryCopies(context)
    }

    /** Removes pictures this app put in Pictures/ColorOS Tuner. Returns how many were removed. */
    fun deleteOldGalleryCopies(context: Context): Int = runCatching {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.Q) return 0
        val m = android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val path = android.provider.MediaStore.Images.Media.RELATIVE_PATH
        val dn = android.provider.MediaStore.Images.Media.DISPLAY_NAME
        context.contentResolver.delete(
            m, "$path LIKE ? AND ($dn LIKE ? OR $dn LIKE ?)",
            arrayOf("Pictures/ColorOS Tuner%", "blurred_wallpaper_%", "$TEMP_PREFIX%")
        )
    }.getOrDefault(0)

    /** Opens the phone's own wallpaper setter (ColorOS picker) for [uri]. */
    private val SYSTEM_WALLPAPER_PKGS = listOf("com.oplus.wallpapers", "com.coloros.wallpapers", "com.heytap.wallpapers")

    /** The ColorOS wallpaper app's own "set as wallpaper" screen for [uri], or null if not found. */
    private fun colorOsPickerIntent(context: Context, uri: Uri): android.content.Intent? {
        val pm = context.packageManager
        val actions = listOf(
            android.content.Intent.ACTION_ATTACH_DATA,
            WallpaperManager.ACTION_CROP_AND_SET_WALLPAPER
        )
        val seen = ArrayList<String>()
        for (action in actions) {
            val probe = android.content.Intent(action).apply { setDataAndType(uri, "image/jpeg") }
            val list = runCatching { pm.queryIntentActivities(probe, 0) }.getOrNull().orEmpty()
            list.forEach { seen += "${it.activityInfo.packageName}/${it.activityInfo.name}" }
            val hit = list.firstOrNull { it.activityInfo.packageName in SYSTEM_WALLPAPER_PKGS }
                ?: list.firstOrNull {
                    val p = it.activityInfo.packageName
                    (p.startsWith("com.oplus") || p.startsWith("com.coloros") || p.startsWith("com.heytap")) &&
                        (p.contains("wallpaper") || it.activityInfo.name.contains("wallpaper", ignoreCase = true))
                }
            if (hit != null) {
                AppLogger.log(context, "WALLPAPER_AUTO", "Opening ${hit.activityInfo.packageName}/${hit.activityInfo.name} ($action)")
                return probe.apply {
                    component = android.content.ComponentName(hit.activityInfo.packageName, hit.activityInfo.name)
                    putExtra("mimeType", "image/jpeg")
                }
            }
        }
        AppLogger.log(context, "WALLPAPER_AUTO", "No ColorOS wallpaper app found. Handlers: ${seen.distinct().joinToString()}")
        return null
    }

    /** Opens the phone's own wallpaper setter (ColorOS picker) for [uri]. */
    fun setWithSystemPicker(context: Context, uri: Uri): Result<Unit> = runCatching {
        val wm = WallpaperManager.getInstance(context)
        val intent = colorOsPickerIntent(context, uri)
            ?: runCatching { wm.getCropAndSetWallpaperIntent(uri) }.getOrNull()
            ?: android.content.Intent.createChooser(
                android.content.Intent(android.content.Intent.ACTION_ATTACH_DATA).apply {
                    setDataAndType(uri, "image/jpeg")
                    putExtra("mimeType", "image/jpeg")
                    addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                },
                "Set as wallpaper with"
            )
        intent.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        SYSTEM_WALLPAPER_PKGS.forEach { p ->
            runCatching { context.grantUriPermission(p, uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        }
        runCatching {
            context.packageManager.queryIntentActivities(intent, 0).forEach {
                context.grantUriPermission(it.activityInfo.packageName, uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
        context.startActivity(intent)
    }
}
