package com.sauravultra.displaytuner

import android.content.ClipDescription
import android.content.Intent
import android.inputmethodservice.InputMethodService
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.Toast
import androidx.core.view.inputmethod.EditorInfoCompat
import androidx.core.view.inputmethod.InputConnectionCompat
import androidx.core.view.inputmethod.InputContentInfoCompat

class GlassKeyboardService : InputMethodService() {

    private var keyboardView: GlassKeyboardView? = null
    private lateinit var clipboardManager: KeyboardClipboardManager

    override fun onCreate() {
        super.onCreate()
        clipboardManager = KeyboardClipboardManager(this)
        clipboardManager.startListening {
            keyboardView?.refreshClipboardGrid()
        }
    }

    override fun onDestroy() {
        clipboardManager.stopListening()
        super.onDestroy()
    }

    override fun onCreateInputView(): View {
        val view = GlassKeyboardView(this, isPreviewOnly = false).apply {
            this.clipboardManager = this@GlassKeyboardService.clipboardManager
            this.listener = object : GlassKeyboardView.Listener {
                override fun onKeyText(text: String) {
                    currentInputConnection?.commitText(text, 1)
                }

                override fun onBackspace() {
                    currentInputConnection?.deleteSurroundingText(1, 0)
                }

                override fun onEnter() {
                    val ic = currentInputConnection ?: return
                    val action = currentInputEditorInfo?.imeOptions?.and(EditorInfo.IME_MASK_ACTION) ?: EditorInfo.IME_ACTION_NONE
                    if (action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED) {
                        ic.performEditorAction(action)
                    } else {
                        ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
                        ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
                    }
                }

                override fun onOpenSettings() {
                    val intent = Intent(this@GlassKeyboardService, GlassKeyboardActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    runCatching { startActivity(intent) }
                }

                override fun onPasteClipboard(entry: ClipboardEntry) {
                    val ic = currentInputConnection ?: return
                    if (!entry.isImage) {
                        ic.commitText(entry.text, 1)
                        return
                    }
                    val uri = this@GlassKeyboardService.clipboardManager.getFileProviderUri(entry) ?: return
                    val info = currentInputEditorInfo ?: return
                    val mimeTypes = EditorInfoCompat.getContentMimeTypes(info)
                    val supportsImage = mimeTypes.any { ClipDescription.compareMimeTypes(it, "image/png") }
                    if (!supportsImage) {
                        Toast.makeText(this@GlassKeyboardService, "App does not support image paste", Toast.LENGTH_SHORT).show()
                        return
                    }
                    val contentInfo = InputContentInfoCompat(
                        uri,
                        ClipDescription("Clipboard Image", arrayOf("image/png")),
                        null
                    )
                    InputConnectionCompat.commitContent(
                        ic,
                        info,
                        contentInfo,
                        InputConnectionCompat.INPUT_CONTENT_GRANT_READ_URI_PERMISSION,
                        null
                    )
                }

                override fun onConfigChanged(newConfig: GlassKeyboardConfig) {
                    // Saved by GlassKeyboardView
                }
            }
        }
        keyboardView = view
        return view
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        keyboardView?.applyConfig(GlassKeyboardPrefs.load(this))
    }
}
