package com.sauravultra.displaytuner

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import android.media.ExifInterface
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.FileOutputStream
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

object SpatialLayerProcessor {

    suspend fun processAndCacheImage(context: Context, uri: Uri): Result<Unit> = withContext(Dispatchers.Default) {
        runCatching {
            val source = decodeScaledBitmap(context, uri, maxDim = 2400)
                ?: error("Unable to decode selected image")

            val options = SubjectSegmenterOptions.Builder()
                .enableForegroundBitmap()
                .build()
            val segmenter = SubjectSegmentation.getClient(options)
            val inputImage = InputImage.fromBitmap(source, 0)

            val result = suspendCancellableCoroutine { cont ->
                segmenter.process(inputImage)
                    .addOnSuccessListener { segResult ->
                        if (cont.isActive) cont.resume(segResult)
                    }
                    .addOnFailureListener { err ->
                        if (cont.isActive) cont.resumeWithException(err)
                    }
            }

            val fgBitmap = result.foregroundBitmap
                ?: error("No foreground subject detected in this photo")

            // Build clean background with subtle edge dilation/blur behind cutout region
            val bgClean = buildCleanBackground(source, fgBitmap)

            val fgFile = SpatialDepthPrefs.foregroundFile(context)
            val bgFile = SpatialDepthPrefs.backgroundFile(context)

            FileOutputStream(fgFile).use { out ->
                fgBitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            FileOutputStream(bgFile).use { out ->
                bgClean.compress(Bitmap.CompressFormat.PNG, 100, out)
            }

            if (bgClean !== source) bgClean.recycle()
            source.recycle()
            Unit
        }
    }

    private fun buildCleanBackground(source: Bitmap, fg: Bitmap): Bitmap {
        val out = source.copy(Bitmap.Config.ARGB_8888, true)
        // Subtle 18px blur behind the foreground silhouette so parallax tilt doesn't reveal sharp duplicate edges
        val blurred = fastBlur(source, 18)
        val canvas = Canvas(out)
        val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        // Draw blurred pixels only where foreground subject exists
        val maskedBlur = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val maskCanvas = Canvas(maskedBlur)
        maskCanvas.drawBitmap(fg, 0f, 0f, null)
        maskPaint.xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.SRC_IN)
        maskCanvas.drawBitmap(blurred, 0f, 0f, maskPaint)
        canvas.drawBitmap(maskedBlur, 0f, 0f, null)
        maskedBlur.recycle()
        if (blurred !== source) blurred.recycle()
        return out
    }

    private fun decodeScaledBitmap(context: Context, uri: Uri, maxDim: Int): Bitmap? {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, boundsOpts)
        }
        val w = boundsOpts.outWidth
        val h = boundsOpts.outHeight
        if (w <= 0 || h <= 0) return null

        var sampleSize = 1
        while (w / sampleSize > maxDim || h / sampleSize > maxDim) {
            sampleSize *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val raw = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, decodeOpts)
        } ?: return null

        val orientation = context.contentResolver.openInputStream(uri)?.use {
            ExifInterface(it).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        } ?: ExifInterface.ORIENTATION_NORMAL

        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
        }
        return if (!matrix.isIdentity) {
            Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true).also {
                if (it !== raw) raw.recycle()
            }
        } else {
            raw
        }
    }

    fun fastBlur(source: Bitmap, radius: Int): Bitmap {
        if (radius <= 0) return source
        val scale = (1f / (1f + radius * 0.25f)).coerceIn(0.08f, 0.5f)
        val sw = (source.width * scale).toInt().coerceAtLeast(1)
        val sh = (source.height * scale).toInt().coerceAtLeast(1)
        val small = Bitmap.createScaledBitmap(source, sw, sh, true)
        return Bitmap.createScaledBitmap(small, source.width, source.height, true).also {
            if (small !== it) small.recycle()
        }
    }
}
