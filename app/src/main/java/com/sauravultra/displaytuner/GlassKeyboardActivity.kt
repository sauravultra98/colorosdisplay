package com.sauravultra.displaytuner

import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.inputmethod.InputMethodManager
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.slider.Slider
import kotlin.math.roundToInt

class GlassKeyboardActivity : AppCompatActivity() {

    private var config = GlassKeyboardConfig()
    private lateinit var livePreview: GlassKeyboardView
    private lateinit var clipboardManager: KeyboardClipboardManager

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemePaletteManager.applyThemeBeforeSuper(this)
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        config = GlassKeyboardPrefs.load(this)
        clipboardManager = KeyboardClipboardManager(this)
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

        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(8), dp(16), dp(8))
        }
        topBar.addView(MaterialButton(this).apply {
            text = "‹ Back"
            tag = "tonal_btn"
            setOnClickListener { finish() }
        })
        topBar.addView(TextView(this).apply {
            text = "Glass Keyboard Studio"
            textSize = 18f
            setTextColor(palette.textPrimary)
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(12), 0, 0, 0)
        })
        root.addView(topBar)

        // Top half: Interactive Live Keyboard Preview
        livePreview = GlassKeyboardView(this, isPreviewOnly = true).apply {
            this.clipboardManager = this@GlassKeyboardActivity.clipboardManager
            applyConfig(config)
            listener = object : GlassKeyboardView.Listener {
                override fun onKeyText(text: String) = Unit
                override fun onBackspace() = Unit
                override fun onEnter() = Unit
                override fun onOpenSettings() = Unit
                override fun onPasteClipboard(entry: ClipboardEntry) = Unit
                override fun onConfigChanged(newConfig: GlassKeyboardConfig) {
                    config = newConfig
                }
            }
        }
        root.addView(livePreview, LinearLayout.LayoutParams(-1, -2))

        // Bottom half: Clean Settings Controls
        val scroll = ScrollView(this)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(20))
        }
        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        // Enable / Select IME buttons
        val imeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) }
        }
        imeRow.addView(MaterialButton(this).apply {
            text = "1. Enable Keyboard"
            tag = "tonal_btn"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
            }
        }, LinearLayout.LayoutParams(0, dp(42), 1f).apply { marginEnd = dp(8) })
        imeRow.addView(MaterialButton(this).apply {
            text = "2. Select Keyboard"
            setOnClickListener {
                val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
                imm.showInputMethodPicker()
            }
        }, LinearLayout.LayoutParams(0, dp(42), 1f))
        content.addView(imeRow)

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            ThemeEngine.applyCardSurface(this, palette, palette.cornerRadiusDp, palette.cardBorderEnabled)
        }

        fun update(newCfg: GlassKeyboardConfig) {
            config = newCfg
            GlassKeyboardPrefs.save(this, config)
            livePreview.applyConfig(config)
        }

        // Theme Mode (Light / Dark) + Pitch Black (AMOLED)
        val themeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) }
        }
        themeRow.addView(MaterialButton(this).apply {
            text = "Light Mode"
            tag = "tonal_btn"
            setOnClickListener { update(config.copy(darkMode = false)) }
        }, LinearLayout.LayoutParams(0, dp(38), 1f).apply { marginEnd = dp(6) })
        themeRow.addView(MaterialButton(this).apply {
            text = "Dark Mode"
            setOnClickListener { update(config.copy(darkMode = true)) }
        }, LinearLayout.LayoutParams(0, dp(38), 1f))
        card.addView(themeRow)

        card.addView(MaterialSwitch(this).apply {
            text = "Pitch Black (AMOLED)"
            setTextColor(palette.textPrimary)
            isChecked = config.pitchBlack
            setOnCheckedChangeListener { _, c -> update(config.copy(pitchBlack = c)) }
        })

        card.addView(MaterialSwitch(this).apply {
            text = "Gesture Typing"
            setTextColor(palette.textPrimary)
            isChecked = config.gestureTyping
            setOnCheckedChangeListener { _, c -> update(config.copy(gestureTyping = c)) }
        })

        card.addView(MaterialSwitch(this).apply {
            text = "Clipboard History"
            setTextColor(palette.textPrimary)
            isChecked = config.clipboardHistoryEnabled
            setOnCheckedChangeListener { _, c -> update(config.copy(clipboardHistoryEnabled = c)) }
        })

        // Corner Radius Slider + Presets
        val tvRadius = TextView(this).apply {
            text = "Key Corner Radius: ${config.cornerRadiusDp}dp"
            textSize = 13f
            setTextColor(palette.textPrimary)
            setPadding(0, dp(8), 0, 0)
        }
        val radiusSlider = Slider(this).apply {
            valueFrom = 4f
            valueTo = 24f
            stepSize = 1f
            value = config.cornerRadiusDp.toFloat()
            addOnChangeListener { _, v, _ ->
                val r = v.roundToInt()
                tvRadius.text = "Key Corner Radius: ${r}dp"
                update(config.copy(cornerRadiusDp = r))
            }
        }
        card.addView(tvRadius)
        card.addView(radiusSlider)

        val presetRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) }
        }
        listOf("Sharp" to 4, "Rounded" to 8, "Medium" to 12, "Pill" to 18).forEachIndexed { i, (label, r) ->
            presetRow.addView(MaterialButton(this).apply {
                text = label
                textSize = 11f
                tag = "tonal_btn"
                setOnClickListener {
                    radiusSlider.value = r.toFloat()
                    tvRadius.text = "Key Corner Radius: ${r}dp"
                    update(config.copy(cornerRadiusDp = r))
                }
            }, LinearLayout.LayoutParams(0, dp(36), 1f).apply { if (i < 3) marginEnd = dp(4) })
        }
        card.addView(presetRow)

        // Replace Google Button with Emoji
        card.addView(MaterialSwitch(this).apply {
            text = "Replace Google Button with Emoji"
            setTextColor(palette.textPrimary)
            isChecked = config.replaceGoogleWithEmoji
            setOnCheckedChangeListener { _, c -> update(config.copy(replaceGoogleWithEmoji = c)) }
        })

        card.addView(MaterialButton(this).apply {
            text = "Pick Spacebar Emoji (${config.spacebarEmoji})"
            tag = "tonal_btn"
            setOnClickListener {
                val emojis = arrayOf("🚀", "😄", "🔥", "✨", "❤️", "⚡", "😎", "🌟", "🎯", "🦋")
                MaterialAlertDialogBuilder(this@GlassKeyboardActivity)
                    .setTitle("Choose Spacebar Emoji")
                    .setItems(emojis) { _, which ->
                        val chosen = emojis[which]
                        text = "Pick Spacebar Emoji ($chosen)"
                        update(config.copy(replaceGoogleWithEmoji = true, spacebarEmoji = chosen))
                        Toast.makeText(this@GlassKeyboardActivity, "Spacebar set to $chosen", Toast.LENGTH_SHORT).show()
                    }
                    .show()
            }
        }, LinearLayout.LayoutParams(-1, dp(40)).apply { bottomMargin = dp(8) })

        // Language Mode: [ English ] [ Hinglish ]
        val langRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        langRow.addView(MaterialButton(this).apply {
            text = "English"
            tag = "tonal_btn"
            setOnClickListener { update(config.copy(language = "en")) }
        }, LinearLayout.LayoutParams(0, dp(38), 1f).apply { marginEnd = dp(6) })
        langRow.addView(MaterialButton(this).apply {
            text = "Hinglish"
            setOnClickListener { update(config.copy(language = "hinglish")) }
        }, LinearLayout.LayoutParams(0, dp(38), 1f))
        card.addView(langRow)

        content.addView(card)
        ThemeEngine.applyControlsRecursively(root, palette, ThemePaletteManager.getSliderStyle(this), ThemePaletteManager.getAppFontStyle(this))
        setContentView(root)
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).roundToInt()
}
