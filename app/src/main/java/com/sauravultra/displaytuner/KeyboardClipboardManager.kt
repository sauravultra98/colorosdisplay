package com.sauravultra.displaytuner

import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.core.content.FileProvider
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

data class ClipboardEntry(
    val id: String,
    val isImage: Boolean,
    val text: String,
    val imagePath: String,
    val pinned: Boolean,
    val timestamp: Long
)

class KeyboardClipboardManager(private val context: Context) {
    private val sp = context.getSharedPreferences("glass_keyboard_clipboard", Context.MODE_PRIVATE)
    private val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    private val imgDir = File(context.filesDir, "keyboard_clipboard").apply { if (!exists()) mkdirs() }
    private var listener: ClipboardManager.OnPrimaryClipChangedListener? = null

    fun startListening(onUpdated: () -> Unit) {
        if (listener != null) return
        val l = ClipboardManager.OnPrimaryClipChangedListener {
            if (!GlassKeyboardPrefs.load(context).clipboardHistoryEnabled) return@OnPrimaryClipChangedListener
            captureCurrentClip()
            onUpdated()
        }
        listener = l
        runCatching { clipboard.addPrimaryClipChangedListener(l) }
    }

    fun stopListening() {
        listener?.let { l -> runCatching { clipboard.removePrimaryClipChangedListener(l) } }
        listener = null
    }

    private fun captureCurrentClip() {
        val clip = runCatching { clipboard.primaryClip }.getOrNull() ?: return
        if (clip.itemCount <= 0) return
        val item = clip.getItemAt(0)
        val desc = clip.description

        // Check image URI first
        val uri = item.uri
        if (uri != null && (desc?.hasMimeType("image/*") == true || desc?.hasMimeType(ClipDescription.MIMETYPE_TEXT_URILIST) == true)) {
            val savedFile = saveImageFromUri(uri)
            if (savedFile != null) {
                addEntry(
                    ClipboardEntry(
                        id = System.currentTimeMillis().toString(),
                        isImage = true,
                        text = "",
                        imagePath = savedFile.absolutePath,
                        pinned = false,
                        timestamp = System.currentTimeMillis()
                    )
                )
                return
            }
        }

        val text = item.coerceToText(context)?.toString()?.trim().orEmpty()
        if (text.isNotEmpty()) {
            val existing = loadEntries()
            if (existing.firstOrNull()?.let { !it.isImage && it.text == text } == true) return
            addEntry(
                ClipboardEntry(
                    id = System.currentTimeMillis().toString(),
                    isImage = false,
                    text = text,
                    imagePath = "",
                    pinned = false,
                    timestamp = System.currentTimeMillis()
                )
            )
        }
    }

    private fun saveImageFromUri(uri: Uri): File? {
        return runCatching {
            val bmp = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it)
            } ?: return null
            val out = File(imgDir, "clip_${System.currentTimeMillis()}.png")
            FileOutputStream(out).use { fos ->
                bmp.compress(Bitmap.CompressFormat.PNG, 95, fos)
            }
            bmp.recycle()
            out
        }.getOrNull()
    }

    fun loadEntries(): List<ClipboardEntry> {
        val raw = sp.getString("entries", "[]") ?: "[]"
        val arr = runCatching { JSONArray(raw) }.getOrDefault(JSONArray())
        val list = ArrayList<ClipboardEntry>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            list += ClipboardEntry(
                id = o.optString("id"),
                isImage = o.optBoolean("isImage", false),
                text = o.optString("text"),
                imagePath = o.optString("imagePath"),
                pinned = o.optBoolean("pinned", false),
                timestamp = o.optLong("timestamp", 0L)
            )
        }
        return list.sortedWith(compareByDescending<ClipboardEntry> { it.pinned }.thenByDescending { it.timestamp })
    }

    private fun saveEntries(list: List<ClipboardEntry>) {
        val arr = JSONArray()
        list.take(40).forEach { e ->
            arr.put(JSONObject().apply {
                put("id", e.id)
                put("isImage", e.isImage)
                put("text", e.text)
                put("imagePath", e.imagePath)
                put("pinned", e.pinned)
                put("timestamp", e.timestamp)
            })
        }
        sp.edit().putString("entries", arr.toString()).apply()
    }

    private fun addEntry(entry: ClipboardEntry) {
        val current = loadEntries().toMutableList()
        current.add(0, entry)
        saveEntries(current)
    }

    fun togglePin(id: String) {
        val updated = loadEntries().map { if (it.id == id) it.copy(pinned = !it.pinned) else it }
        saveEntries(updated)
    }

    fun delete(id: String) {
        val current = loadEntries()
        current.firstOrNull { it.id == id }?.let { entry ->
            if (entry.isImage && entry.imagePath.isNotEmpty()) {
                runCatching { File(entry.imagePath).delete() }
            }
        }
        saveEntries(current.filterNot { it.id == id })
    }

    fun clearUnpinned() {
        val current = loadEntries()
        current.filter { !it.pinned && it.isImage && it.imagePath.isNotEmpty() }.forEach {
            runCatching { File(it.imagePath).delete() }
        }
        saveEntries(current.filter { it.pinned })
    }

    fun getFileProviderUri(entry: ClipboardEntry): Uri? {
        if (!entry.isImage || entry.imagePath.isEmpty()) return null
        val file = File(entry.imagePath)
        if (!file.exists()) return null
        return runCatching {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }.getOrNull()
    }
}
