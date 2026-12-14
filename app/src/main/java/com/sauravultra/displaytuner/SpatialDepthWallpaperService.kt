package com.sauravultra.displaytuner

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Typeface
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.service.wallpaper.WallpaperService
import android.view.Choreographer
import android.view.SurfaceHolder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max

class SpatialDepthWallpaperService : WallpaperService() {

    override fun onCreateEngine(): Engine = SpatialEngine()

    inner class SpatialEngine : Engine(), SensorEventListener, Choreographer.FrameCallback {
        private val sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        private val rotationSensor: Sensor? =
            sensorManager.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
                ?: sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)

        private val rotationMatrix = FloatArray(9)
        private val orientationAngles = FloatArray(3)
        private var basePitch = 0f
        private var baseRoll = 0f
        private var needsRecalibration = true

        private var targetTiltX = 0f
        private var targetTiltY = 0f
        private var currentTiltX = 0f
        private var currentTiltY = 0f
        private var pageOffsetX = 0.5f

        private var bgBitmap: Bitmap? = null
        private var bgBlurredBitmap: Bitmap? = null
        private var fgBitmap: Bitmap? = null
        private var cachedBlurRadius = -1
        private var lastLoadedTimestamp = -1L
        private var config = SpatialDepthConfig()

        private var surfaceWidth = 0
        private var surfaceHeight = 0
        private var visible = false

        private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val clockPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setShadowLayer(18f, 0f, 6f, Color.argb(110, 0, 0, 0))
        }
        private val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            surfaceWidth = width
            surfaceHeight = height
            reloadAssets()
            drawFrame()
        }

        override fun onVisibilityChanged(visible: Boolean) {
            this.visible = visible
            if (visible) {
                config = SpatialDepthPrefs.load(this@SpatialDepthWallpaperService)
                reloadAssets()
                if (config.enabled) {
                    needsRecalibration = true
                    rotationSensor?.let {
                        sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
                    }
                    Choreographer.getInstance().postFrameCallback(this)
                } else {
                    sensorManager.unregisterListener(this)
                    Choreographer.getInstance().removeFrameCallback(this)
                    currentTiltX = 0f
                    currentTiltY = 0f
                    drawFrame()
                }
            } else {
                sensorManager.unregisterListener(this)
                Choreographer.getInstance().removeFrameCallback(this)
            }
        }

        override fun onOffsetsChanged(
            xOffset: Float,
            yOffset: Float,
            xOffsetStep: Float,
            yOffsetStep: Float,
            xPixelOffset: Int,
            yPixelOffset: Int
        ) {
            pageOffsetX = xOffset.coerceIn(0f, 1f)
            if (!visible) drawFrame()
        }

        override fun onDestroy() {
            sensorManager.unregisterListener(this)
            Choreographer.getInstance().removeFrameCallback(this)
            recycleBitmaps()
            super.onDestroy()
        }

        override fun onSensorChanged(event: SensorEvent) {
            SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
            SensorManager.getOrientation(rotationMatrix, orientationAngles)
            val pitch = orientationAngles[1]
            val roll = orientationAngles[2]
            if (needsRecalibration) {
                basePitch = pitch
                baseRoll = roll
                needsRecalibration = false
            }
            targetTiltX = ((roll - baseRoll) * 2.2f).coerceIn(-1f, 1f)
            targetTiltY = ((pitch - basePitch) * 2.2f).coerceIn(-1f, 1f)
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

        override fun doFrame(frameTimeNanos: Long) {
            if (!visible) return
            // Smooth low-pass lerp filter for 120Hz fluidity
            currentTiltX += (targetTiltX - currentTiltX) * 0.14f
            currentTiltY += (targetTiltY - currentTiltY) * 0.14f
            drawFrame()
            Choreographer.getInstance().postFrameCallback(this)
        }

        private fun reloadAssets() {
            val fgFile = SpatialDepthPrefs.foregroundFile(this@SpatialDepthWallpaperService)
            val bgFile = SpatialDepthPrefs.backgroundFile(this@SpatialDepthWallpaperService)
            if (fgFile.exists() && bgFile.exists()) {
                val ts = fgFile.lastModified()
                if (ts != lastLoadedTimestamp || bgBitmap == null || fgBitmap == null) {
                    recycleBitmaps()
                    bgBitmap = BitmapFactory.decodeFile(bgFile.absolutePath)
                    fgBitmap = BitmapFactory.decodeFile(fgFile.absolutePath)
                    lastLoadedTimestamp = ts
                    cachedBlurRadius = -1
                }
                val blur = config.backgroundBlurRadius
                if (blur != cachedBlurRadius) {
                    cachedBlurRadius = blur
                    bgBlurredBitmap?.recycle()
                    bgBlurredBitmap = if (blur > 0 && bgBitmap != null) {
                        SpatialLayerProcessor.fastBlur(bgBitmap!!, blur)
                    } else {
                        null
                    }
                }
            }
        }

        private fun recycleBitmaps() {
            bgBlurredBitmap?.recycle()
            bgBlurredBitmap = null
            bgBitmap?.recycle()
            bgBitmap = null
            fgBitmap?.recycle()
            fgBitmap = null
        }

        private fun drawFrame() {
            val holder = surfaceHolder
            if (surfaceWidth <= 0 || surfaceHeight <= 0) return
            val canvas: Canvas = runCatching { holder.lockCanvas() }.getOrNull() ?: return
            try {
                canvas.drawColor(Color.BLACK)
                val bg = bgBlurredBitmap ?: bgBitmap
                val fg = fgBitmap
                if (bg == null || fg == null) {
                    drawPlaceholder(canvas)
                    return
                }

                val maxShiftPx = surfaceWidth * 0.045f * config.parallaxIntensity
                val pageShift = if (config.wallpaperScrollingEnabled) {
                    (pageOffsetX - 0.5f) * maxShiftPx * 0.6f
                } else {
                    0f
                }
                val bgShiftX = (currentTiltX * maxShiftPx) + pageShift
                val bgShiftY = currentTiltY * maxShiftPx

                // 1. Background Layer (1.10x scale)
                drawScaledLayer(canvas, bg, scaleMultiplier = 1.10f, shiftX = bgShiftX, shiftY = bgShiftY)

                // 2. Middle Clock Layer (iOS Depth Effect style)
                if (config.clockEnabled) {
                    clockPaint.textSize = surfaceWidth * 0.24f
                    val clockY = surfaceHeight * (config.clockVerticalOffsetPct / 100f) + (bgShiftY * 0.35f)
                    val clockX = (surfaceWidth * 0.5f) + (bgShiftX * 0.35f)
                    canvas.drawText(timeFormat.format(Date()), clockX, clockY, clockPaint)
                }

                // 3. Foreground Cutout Layer (counter-parallax)
                val fgShiftX = -bgShiftX * (config.depthSeparation * 0.75f)
                val fgShiftY = -bgShiftY * (config.depthSeparation * 0.75f)
                drawScaledLayer(canvas, fg, scaleMultiplier = 1.12f, shiftX = fgShiftX, shiftY = fgShiftY)
            } finally {
                runCatching { holder.unlockCanvasAndPost(canvas) }
            }
        }

        private fun drawScaledLayer(
            canvas: Canvas,
            bitmap: Bitmap,
            scaleMultiplier: Float,
            shiftX: Float,
            shiftY: Float
        ) {
            val baseScale = max(
                surfaceWidth.toFloat() / bitmap.width.toFloat(),
                surfaceHeight.toFloat() / bitmap.height.toFloat()
            ) * scaleMultiplier
            val drawW = bitmap.width * baseScale
            val drawH = bitmap.height * baseScale
            val dx = (surfaceWidth - drawW) * 0.5f + shiftX
            val dy = (surfaceHeight - drawH) * 0.5f + shiftY
            val matrix = Matrix().apply {
                postScale(baseScale, baseScale)
                postTranslate(dx, dy)
            }
            canvas.drawBitmap(bitmap, matrix, bitmapPaint)
        }

        private fun drawPlaceholder(canvas: Canvas) {
            clockPaint.textSize = surfaceWidth * 0.05f
            canvas.drawText(
                "Pick a photo in ColorOS Display Tuner",
                surfaceWidth * 0.5f,
                surfaceHeight * 0.5f,
                clockPaint
            )
        }
    }
}
