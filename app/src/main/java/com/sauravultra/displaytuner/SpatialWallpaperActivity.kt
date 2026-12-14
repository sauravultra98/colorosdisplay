package com.sauravultra.displaytuner

import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import com.google.android.material.button.MaterialButton
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.slider.Slider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

class SpatialWallpaperActivity : AppCompatActivity() {

    private var config = SpatialDepthConfig()
    private lateinit var previewView: SpatialPreviewView
    private lateinit var progressOverlay: LinearLayout
    private lateinit var tvStatus: TextView
    private val scope = CoroutineScope(Dispatchers.Main + Job())

    private val pickPhotoLauncher =
        registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri == null) return@registerForActivityResult
            progressOverlay.visibility = View.VISIBLE
            tvStatus.text = "Extracting subject & depth layers with ML Kit..."
            scope.launch {
                val res = SpatialLayerProcessor.processAndCacheImage(this@SpatialWallpaperActivity, uri)
                progressOverlay.visibility = View.GONE
                res.onSuccess {
                    previewView.reloadLayers()
                    tvStatus.text = "Layers ready! Drag the preview box to test 3D parallax."
                    Toast.makeText(this@SpatialWallpaperActivity, "3D layers extracted!", Toast.LENGTH_SHORT).show()
                }.onFailure { err ->
                    tvStatus.text = "Extraction failed: ${err.message}"
                    Toast.makeText(this@SpatialWallpaperActivity, "Failed: ${err.message}", Toast.LENGTH_LONG).show()
                }
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemePaletteManager.applyThemeBeforeSuper(this)
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        config = SpatialDepthPrefs.load(this)
        val palette = ThemeEngine.resolvePalette(this)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(palette.background)
        }
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.updatePadding(top = bars.top + dp(8), bottom = bars.bottom + dp(12))
            insets
        }

        // Top bar
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(8), dp(16), dp(8))
        }
        val btnBack = MaterialButton(this).apply {
            text = "‹ Back"
            tag = "tonal_btn"
            setOnClickListener { finish() }
        }
        val tvTitle = TextView(this).apply {
            text = "3D Spatial Depth Wallpaper"
            textSize = 18f
            setTextColor(palette.textPrimary)
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(12), 0, 0, 0)
        }
        topBar.addView(btnBack)
        topBar.addView(tvTitle)
        root.addView(topBar)

        val scroll = ScrollView(this)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(4), dp(16), dp(20))
        }
        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        // Live Interactive Preview Box
        val previewFrame = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(-1, dp(280)).apply { bottomMargin = dp(12) }
        }
        previewView = SpatialPreviewView(this).also {
            it.updateConfig(config)
            it.reloadLayers()
        }
        previewFrame.addView(previewView, FrameLayout.LayoutParams(-1, -1))

        progressOverlay = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#B3000000"))
            visibility = View.GONE
            addView(ProgressBar(this@SpatialWallpaperActivity))
            addView(TextView(this@SpatialWallpaperActivity).apply {
                text = "Segmenting subject..."
                setTextColor(Color.WHITE)
                textSize = 13f
                setPadding(0, dp(8), 0, 0)
            })
        }
        previewFrame.addView(progressOverlay, FrameLayout.LayoutParams(-1, -1))
        content.addView(previewFrame)

        tvStatus = TextView(this).apply {
            text = if (SpatialDepthPrefs.hasCachedLayers(this@SpatialWallpaperActivity)) {
                "Cached 3D layers loaded. Drag preview to test tilt."
            } else {
                "Pick a portrait/subject photo to generate 3D depth layers."
            }
            textSize = 12f
            setTextColor(palette.textSecondary)
            setPadding(dp(4), 0, dp(4), dp(10))
        }
        content.addView(tvStatus)

        // Pick & Apply buttons
        val actionRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) }
        }
        val btnPick = MaterialButton(this).apply {
            text = "Pick Photo"
            tag = "tonal_btn"
            setOnClickListener {
                pickPhotoLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
        }
        val btnApply = MaterialButton(this).apply {
            text = "Apply Wallpaper"
            setOnClickListener {
                if (!SpatialDepthPrefs.hasCachedLayers(this@SpatialWallpaperActivity)) {
                    Toast.makeText(this@SpatialWallpaperActivity, "Pick a photo first!", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                val intent = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).apply {
                    putExtra(
                        WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
                        ComponentName(this@SpatialWallpaperActivity, SpatialDepthWallpaperService::class.java)
                    )
                }
                runCatching { startActivity(intent) }.onFailure {
                    Toast.makeText(this@SpatialWallpaperActivity, "Unable to open wallpaper picker: ${it.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
        actionRow.addView(btnPick, LinearLayout.LayoutParams(0, dp(44), 1f).apply { marginEnd = dp(8) })
        actionRow.addView(btnApply, LinearLayout.LayoutParams(0, dp(44), 1f))
        content.addView(actionRow)

        val btnFullScreen = MaterialButton(this).apply {
            text = "Full Screen Preview"
            tag = "tonal_btn"
            setOnClickListener { showFullScreenPreview() }
        }
        content.addView(btnFullScreen, LinearLayout.LayoutParams(-1, dp(42)).apply { bottomMargin = dp(12) })

        // Controls card
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            ThemeEngine.applyCardSurface(this, palette, palette.cornerRadiusDp, palette.cardBorderEnabled)
        }

        val switchEnabled = MaterialSwitch(this).apply {
            text = "Enable 3D Spatial Depth"
            setTextColor(palette.textPrimary)
            isChecked = config.enabled
            setOnCheckedChangeListener { _, checked ->
                config = config.copy(enabled = checked)
                SpatialDepthPrefs.save(this@SpatialWallpaperActivity, config)
            }
        }
        card.addView(switchEnabled, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })

        fun addSlider(labelPrefix: String, from: Float, to: Float, step: Float, initial: Float, format: (Float) -> String, onChange: (Float) -> Unit) {
            val tv = TextView(this).apply {
                text = "$labelPrefix: ${format(initial)}"
                textSize = 13f
                setTextColor(palette.textPrimary)
            }
            val slider = Slider(this).apply {
                valueFrom = from
                valueTo = to
                stepSize = step
                value = initial.coerceIn(from, to)
                addOnChangeListener { _, v, _ ->
                    tv.text = "$labelPrefix: ${format(v)}"
                    onChange(v)
                    SpatialDepthPrefs.save(this@SpatialWallpaperActivity, config)
                    previewView.updateConfig(config)
                }
            }
            card.addView(tv)
            card.addView(slider)
        }

        addSlider("Parallax Intensity", 2f, 25f, 1f, (config.parallaxIntensity * 10f).roundToInt().toFloat(), { "${it.roundToInt() / 10f}x" }) {
            config = config.copy(parallaxIntensity = it.roundToInt() / 10f)
        }
        addSlider("Depth Separation", 5f, 25f, 1f, (config.depthSeparation * 10f).roundToInt().toFloat(), { "${it.roundToInt() / 10f}x" }) {
            config = config.copy(depthSeparation = it.roundToInt() / 10f)
        }
        val switchClock = MaterialSwitch(this).apply {
            text = "Depth Effect Clock Overlay"
            setTextColor(palette.textPrimary)
            isChecked = config.clockEnabled
            setOnCheckedChangeListener { _, checked ->
                config = config.copy(clockEnabled = checked)
                SpatialDepthPrefs.save(this@SpatialWallpaperActivity, config)
                previewView.updateConfig(config)
            }
        }
        card.addView(switchClock, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4); bottomMargin = dp(6) })

        val switchScrolling = MaterialSwitch(this).apply {
            text = "Wallpaper Scrolling (Page Swipe)"
            setTextColor(palette.textPrimary)
            isChecked = config.wallpaperScrollingEnabled
            setOnCheckedChangeListener { _, checked ->
                config = config.copy(wallpaperScrollingEnabled = checked)
                SpatialDepthPrefs.save(this@SpatialWallpaperActivity, config)
            }
        }
        card.addView(switchScrolling, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })

        addSlider("Clock Vertical Offset", 5f, 65f, 1f, config.clockVerticalOffsetPct.toFloat(), { "${it.roundToInt()}%" }) {
            config = config.copy(clockVerticalOffsetPct = it.roundToInt())
        }
        addSlider("Background Blur", 0f, 40f, 2f, config.backgroundBlurRadius.toFloat(), { "${it.roundToInt()} px" }) {
            config = config.copy(backgroundBlurRadius = it.roundToInt())
        }

        content.addView(card)
        ThemeEngine.applyControlsRecursively(root, palette, ThemePaletteManager.getSliderStyle(this), ThemePaletteManager.getAppFontStyle(this))
        setContentView(root)
    }

    private fun showFullScreenPreview() {
        if (!SpatialDepthPrefs.hasCachedLayers(this)) {
            Toast.makeText(this, "Pick a photo first!", Toast.LENGTH_SHORT).show()
            return
        }
        val dialog = android.app.Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        val container = FrameLayout(this)
        val fullPreview = SpatialPreviewView(this).apply {
            updateConfig(config)
            reloadLayers()
        }
        container.addView(fullPreview, FrameLayout.LayoutParams(-1, -1))
        val btnClose = MaterialButton(this).apply {
            text = "Close"
            setOnClickListener { dialog.dismiss() }
        }
        container.addView(
            btnClose,
            FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.END).apply {
                topMargin = dp(40)
                marginEnd = dp(16)
            }
        )
        dialog.setContentView(container)
        dialog.show()
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).roundToInt()

    private class SpatialPreviewView(context: Context) : View(context) {
        private var bgBitmap: Bitmap? = null
        private var fgBitmap: Bitmap? = null
        private var cfg = SpatialDepthConfig()
        private var tiltX = 0f
        private var tiltY = 0f
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val clockPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setShadowLayer(12f, 0f, 4f, Color.argb(110, 0, 0, 0))
        }
        private val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())

        fun updateConfig(c: SpatialDepthConfig) {
            cfg = c
            invalidate()
        }

        fun reloadLayers() {
            val fgFile = SpatialDepthPrefs.foregroundFile(context)
            val bgFile = SpatialDepthPrefs.backgroundFile(context)
            if (fgFile.exists() && bgFile.exists()) {
                bgBitmap = BitmapFactory.decodeFile(bgFile.absolutePath)
                fgBitmap = BitmapFactory.decodeFile(fgFile.absolutePath)
            }
            invalidate()
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                    tiltX = ((event.x / width.coerceAtLeast(1)) - 0.5f) * 2f
                    tiltY = ((event.y / height.coerceAtLeast(1)) - 0.5f) * 2f
                    invalidate()
                    return true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    tiltX = 0f
                    tiltY = 0f
                    invalidate()
                    return true
                }
            }
            return super.onTouchEvent(event)
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            canvas.drawColor(Color.parseColor("#12141A"))
            val bg = bgBitmap ?: return
            val fg = fgBitmap ?: return
            val maxShift = width * 0.045f * cfg.parallaxIntensity
            val bgShiftX = tiltX * maxShift
            val bgShiftY = tiltY * maxShift

            drawScaled(canvas, bg, 1.10f, bgShiftX, bgShiftY)
            if (cfg.clockEnabled) {
                clockPaint.textSize = width * 0.18f
                val cy = height * (cfg.clockVerticalOffsetPct / 100f) + bgShiftY * 0.35f
                canvas.drawText(timeFormat.format(Date()), width * 0.5f + bgShiftX * 0.35f, cy, clockPaint)
            }
            drawScaled(canvas, fg, 1.12f, -bgShiftX * (cfg.depthSeparation * 0.75f), -bgShiftY * (cfg.depthSeparation * 0.75f))
        }

        private fun drawScaled(canvas: Canvas, bmp: Bitmap, mult: Float, sx: Float, sy: Float) {
            val scale = max(width.toFloat() / bmp.width, height.toFloat() / bmp.height) * mult
            val dw = bmp.width * scale
            val dh = bmp.height * scale
            val m = Matrix().apply {
                postScale(scale, scale)
                postTranslate((width - dw) * 0.5f + sx, (height - dh) * 0.5f + sy)
            }
            canvas.drawBitmap(bmp, m, paint)
        }
    }
}
