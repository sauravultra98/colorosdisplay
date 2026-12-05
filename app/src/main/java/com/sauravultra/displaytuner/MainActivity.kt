package com.sauravultra.displaytuner

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.os.CountDownTimer
import android.os.IBinder
import android.provider.OpenableColumns
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.core.widget.NestedScrollView
import com.google.android.material.appbar.AppBarLayout
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.slider.Slider
import com.google.android.material.tabs.TabLayout
import com.google.android.material.textfield.TextInputEditText
import rikka.shizuku.Shizuku
import java.io.File
import java.util.Locale
import java.util.UUID
import kotlin.math.roundToInt

class MainActivity : AppCompatActivity() {

    private lateinit var tabLayout: TabLayout
    private lateinit var scrollView: NestedScrollView
    private lateinit var tabWithoutShizuku: LinearLayout
    private lateinit var tabWithShizuku: LinearLayout
    private lateinit var btnMasterReset: MaterialButton

    private lateinit var tvSnapshot: TextView
    private lateinit var tvPermWriteSettings: TextView
    private lateinit var tvPermShizuku: TextView
    private lateinit var btnGrantWriteSettings: MaterialButton
    private lateinit var btnConnectShizuku: MaterialButton
    private lateinit var btnGrantSecureViaShizuku: MaterialButton
    private lateinit var btnCopyAdb: MaterialButton

    private lateinit var tvDpiValue: TextView
    private lateinit var sliderDpi: Slider
    private lateinit var etDpiInput: TextInputEditText
    private lateinit var chipsDpi: ChipGroup

    private lateinit var tvFontScaleValue: TextView
    private lateinit var sliderFontScale: Slider
    private lateinit var chipsFontScale: ChipGroup

    private lateinit var tvFontWeightValue: TextView
    private lateinit var sliderFontWeight: Slider
    private lateinit var chipsFontWeight: ChipGroup

    private lateinit var tvFontPreviewName: TextView
    private lateinit var tvFontPreviewSample: TextView
    private lateinit var layoutProfiles: LinearLayout
    private lateinit var tvNoProfiles: TextView

    private var shellService: IShellService? = null
    private var shizukuBound = false
    private var lastSnapshot: DisplaySnapshot? = null
    private var suppressDpiTextWatcher = false
    private var previewFontFile: File? = null

    private val userServiceArgs by lazy {
        Shizuku.UserServiceArgs(
            ComponentName(BuildConfig.APPLICATION_ID, ShellUserService::class.java.name)
        )
            .daemon(false)
            .processNameSuffix("shell")
            .version(BuildConfig.VERSION_CODE)
    }

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            shellService = IShellService.Stub.asInterface(service)
            shizukuBound = shellService != null
            runOnUiThread { refreshStatusUi() }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            shellService = null
            shizukuBound = false
            runOnUiThread { refreshStatusUi() }
        }
    }

    private val shizukuPermissionListener =
        Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
            if (requestCode == REQ_SHIZUKU_PERMISSION) {
                if (grantResult == PackageManager.PERMISSION_GRANTED) {
                    bindShizukuServiceIfReady()
                }
                refreshStatusUi()
            }
        }

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        bindShizukuServiceIfReady()
        runOnUiThread { refreshStatusUi() }
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        shellService = null
        shizukuBound = false
        runOnUiThread { refreshStatusUi() }
    }

    private val fontPickerLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            if (uri != null) loadPreviewFont(uri)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        setupInsets()
        bindViews()
        setupPresets()
        setupListeners()

        Shizuku.addRequestPermissionResultListener(shizukuPermissionListener)
        Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
        Shizuku.addBinderDeadListener(binderDeadListener)

        syncUiFromSystem()
        renderProfiles()
    }

    override fun onResume() {
        super.onResume()
        bindShizukuServiceIfReady()
        refreshStatusUi()
    }

    override fun onDestroy() {
        Shizuku.removeRequestPermissionResultListener(shizukuPermissionListener)
        Shizuku.removeBinderReceivedListener(binderReceivedListener)
        Shizuku.removeBinderDeadListener(binderDeadListener)
        if (shizukuBound) {
            runCatching { Shizuku.unbindUserService(userServiceArgs, serviceConnection, true) }
        }
        super.onDestroy()
    }

    private fun setupInsets() {
        val appBar = findViewById<AppBarLayout>(R.id.appBar)
        val contentContainer = findViewById<LinearLayout>(R.id.contentContainer)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.rootCoordinator)) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            appBar.updatePadding(top = bars.top)
            contentContainer.updatePadding(bottom = bars.bottom + dpToPx(24))
            insets
        }
    }

    private fun bindViews() {
        tabLayout = findViewById(R.id.tabLayout)
        scrollView = findViewById(R.id.scrollView)
        tabWithoutShizuku = findViewById(R.id.tabWithoutShizuku)
        tabWithShizuku = findViewById(R.id.tabWithShizuku)
        btnMasterReset = findViewById(R.id.btnMasterReset)

        tvSnapshot = findViewById(R.id.tvSnapshot)
        tvPermWriteSettings = findViewById(R.id.tvPermWriteSettings)
        tvPermShizuku = findViewById(R.id.tvPermShizuku)
        btnGrantWriteSettings = findViewById(R.id.btnGrantWriteSettings)
        btnConnectShizuku = findViewById(R.id.btnConnectShizuku)
        btnGrantSecureViaShizuku = findViewById(R.id.btnGrantSecureViaShizuku)
        btnCopyAdb = findViewById(R.id.btnCopyAdb)

        tvDpiValue = findViewById(R.id.tvDpiValue)
        sliderDpi = findViewById(R.id.sliderDpi)
        etDpiInput = findViewById(R.id.etDpiInput)
        chipsDpi = findViewById(R.id.chipsDpi)

        tvFontScaleValue = findViewById(R.id.tvFontScaleValue)
        sliderFontScale = findViewById(R.id.sliderFontScale)
        chipsFontScale = findViewById(R.id.chipsFontScale)

        tvFontWeightValue = findViewById(R.id.tvFontWeightValue)
        sliderFontWeight = findViewById(R.id.sliderFontWeight)
        chipsFontWeight = findViewById(R.id.chipsFontWeight)

        tvFontPreviewName = findViewById(R.id.tvFontPreviewName)
        tvFontPreviewSample = findViewById(R.id.tvFontPreviewSample)
        layoutProfiles = findViewById(R.id.layoutProfiles)
        tvNoProfiles = findViewById(R.id.tvNoProfiles)
    }

    private fun setupPresets() {
        listOf(360, 400, 420, 440, 480, 520, 560).forEach { dpi ->
            chipsDpi.addView(Chip(this).apply {
                text = "$dpi"
                setOnClickListener { updateDpiSelection(dpi) }
            })
        }

        listOf(0.80f, 0.90f, 0.95f, 1.00f, 1.05f, 1.10f, 1.20f, 1.35f).forEach { scale ->
            chipsFontScale.addView(Chip(this).apply {
                text = String.format(Locale.US, "%.2fx", scale)
                setOnClickListener {
                    val pct = (scale * 100f).roundToInt().coerceIn(70, 150)
                    sliderFontScale.value = pct.toFloat()
                    updateFontScaleLabel(pct)
                }
            })
        }

        val weightPresets = listOf(
            -200 to "Thin",
            -100 to "Light",
            0 to "Normal",
            100 to "Medium",
            200 to "SemiBold",
            300 to "Bold",
            400 to "Heavy"
        )
        weightPresets.forEach { (weight, label) ->
            chipsFontWeight.addView(Chip(this).apply {
                text = "$label ($weight)"
                setOnClickListener {
                    sliderFontWeight.value = weight.toFloat()
                    updateFontWeightLabel(weight)
                }
            })
        }
    }

    private fun setupListeners() {
        tabLayout.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) {
                val showShizuku = tab.position == 1
                tabWithoutShizuku.visibility = if (showShizuku) View.GONE else View.VISIBLE
                tabWithShizuku.visibility = if (showShizuku) View.VISIBLE else View.GONE
                scrollView.smoothScrollTo(0, 0)
            }

            override fun onTabUnselected(tab: TabLayout.Tab) = Unit
            override fun onTabReselected(tab: TabLayout.Tab) = Unit
        })

        btnMasterReset.setOnClickListener {
            confirmMasterReset()
        }

        btnGrantWriteSettings.setOnClickListener {
            val intent = Intent(
                Settings.ACTION_MANAGE_WRITE_SETTINGS,
                Uri.parse("package:$packageName")
            )
            startActivity(intent)
        }

        btnConnectShizuku.setOnClickListener {
            if (!Shizuku.pingBinder()) {
                toast("Shizuku service is not running. Start Shizuku first.")
                return@setOnClickListener
            }
            if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                bindShizukuServiceIfReady()
                toast("Shizuku already authorized.")
            } else {
                Shizuku.requestPermission(REQ_SHIZUKU_PERMISSION)
            }
        }

        btnGrantSecureViaShizuku.setOnClickListener {
            val service = shellService
            if (service == null) {
                toast("Connect & authorize Shizuku first.")
                return@setOnClickListener
            }
            val res = runCatching {
                service.runCommand(
                    arrayOf("pm", "grant", packageName, Manifest.permission.WRITE_SECURE_SETTINGS)
                )
            }.getOrElse { "ERROR: ${it.message ?: "Shizuku IPC failed"}" }
            if (res.startsWith("ERROR:") || res.startsWith("EXIT:")) {
                toast("Grant failed: $res")
            } else {
                toast("WRITE_SECURE_SETTINGS granted.")
            }
            refreshStatusUi()
        }

        btnCopyAdb.setOnClickListener {
            val cmd = "adb shell pm grant $packageName ${Manifest.permission.WRITE_SECURE_SETTINGS}"
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("ADB Command", cmd))
            toast("Copied ADB command to clipboard.")
        }

        sliderDpi.addOnChangeListener { _, value, fromUser ->
            if (fromUser) updateDpiSelection(value.roundToInt(), updateSlider = false)
        }

        etDpiInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                if (suppressDpiTextWatcher) return
                val parsed = s?.toString()?.toIntOrNull() ?: return
                if (parsed in 200..800) {
                    updateDpiSelection(parsed, updateInput = false)
                }
            }
        })

        findViewById<MaterialButton>(R.id.btnDpiMinus10).setOnClickListener {
            updateDpiSelection((currentSelectedDpi() - 10).coerceIn(200, 800))
        }
        findViewById<MaterialButton>(R.id.btnDpiMinus1).setOnClickListener {
            updateDpiSelection((currentSelectedDpi() - 1).coerceIn(200, 800))
        }
        findViewById<MaterialButton>(R.id.btnDpiPlus1).setOnClickListener {
            updateDpiSelection((currentSelectedDpi() + 1).coerceIn(200, 800))
        }
        findViewById<MaterialButton>(R.id.btnDpiPlus10).setOnClickListener {
            updateDpiSelection((currentSelectedDpi() + 10).coerceIn(200, 800))
        }

        findViewById<MaterialButton>(R.id.btnApplyDpi).setOnClickListener {
            applyDpiWithSafetyTimer(currentSelectedDpi())
        }
        findViewById<MaterialButton>(R.id.btnResetDpi).setOnClickListener {
            DisplayTunerHelper.resetDpi(this, shellService)
                .onSuccess {
                    toast("Reset DPI to stock.")
                    syncUiFromSystem()
                }
                .onFailure { toast(it.message ?: "Failed to reset DPI.") }
        }

        sliderFontScale.addOnChangeListener { _, value, _ ->
            updateFontScaleLabel(value.roundToInt())
        }
        findViewById<MaterialButton>(R.id.btnScaleMinus).setOnClickListener {
            val next = (sliderFontScale.value.roundToInt() - 1).coerceIn(70, 150)
            sliderFontScale.value = next.toFloat()
            updateFontScaleLabel(next)
        }
        findViewById<MaterialButton>(R.id.btnScalePlus).setOnClickListener {
            val next = (sliderFontScale.value.roundToInt() + 1).coerceIn(70, 150)
            sliderFontScale.value = next.toFloat()
            updateFontScaleLabel(next)
        }
        findViewById<MaterialButton>(R.id.btnApplyFontScale).setOnClickListener {
            val scale = sliderFontScale.value.roundToInt() / 100f
            DisplayTunerHelper.applyFontScale(this, scale, shellService)
                .onSuccess {
                    toast(String.format(Locale.US, "Applied font scale %.2fx", scale))
                    refreshStatusUi()
                }
                .onFailure { toast(it.message ?: "Failed to apply font scale.") }
        }
        findViewById<MaterialButton>(R.id.btnResetFontScale).setOnClickListener {
            sliderFontScale.value = 100f
            updateFontScaleLabel(100)
            DisplayTunerHelper.resetFontScale(this, shellService)
                .onSuccess {
                    toast("Reset font size to 1.00x.")
                    refreshStatusUi()
                }
                .onFailure { toast(it.message ?: "Failed to reset font size.") }
        }

        sliderFontWeight.addOnChangeListener { _, value, _ ->
            updateFontWeightLabel(value.roundToInt())
        }
        findViewById<MaterialButton>(R.id.btnApplyFontWeight).setOnClickListener {
            val weight = sliderFontWeight.value.roundToInt()
            DisplayTunerHelper.applyFontWeight(this, weight, shellService)
                .onSuccess {
                    toast("Applied font weight adjustment: $weight")
                    refreshStatusUi()
                }
                .onFailure { toast(it.message ?: "Failed to apply font weight.") }
        }
        findViewById<MaterialButton>(R.id.btnResetFontWeight).setOnClickListener {
            sliderFontWeight.value = 0f
            updateFontWeightLabel(0)
            DisplayTunerHelper.applyFontWeight(this, 0, shellService)
                .onSuccess {
                    toast("Reset font weight to 0.")
                    refreshStatusUi()
                }
                .onFailure { toast(it.message ?: "Failed to reset font weight.") }
        }

        findViewById<MaterialButton>(R.id.btnPickFont).setOnClickListener {
            fontPickerLauncher.launch(
                arrayOf("font/ttf", "font/otf", "application/x-font-ttf", "application/x-font-opentype", "*/*")
            )
        }
        findViewById<MaterialButton>(R.id.btnResetPreviewFont).setOnClickListener {
            resetPreviewFont()
            toast("Reset preview font.")
        }
        findViewById<MaterialButton>(R.id.btnOpenColorOsDisplay).setOnClickListener {
            runCatching { startActivity(Intent(Settings.ACTION_DISPLAY_SETTINGS)) }
                .onFailure { toast("Could not open Display Settings.") }
        }

        findViewById<MaterialButton>(R.id.btnSaveProfile).setOnClickListener {
            promptSaveProfile()
        }

        findViewById<MaterialButton>(R.id.btnInspectColorOsKeys).setOnClickListener {
            inspectColorOsSettings()
        }
    }

    private fun bindShizukuServiceIfReady() {
        if (shizukuBound) return
        if (!Shizuku.pingBinder()) return
        if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) return
        runCatching { Shizuku.bindUserService(userServiceArgs, serviceConnection) }
    }

    private fun syncUiFromSystem() {
        val snap = DisplayTunerHelper.readSnapshot(this)
        lastSnapshot = snap
        updateDpiSelection(snap.currentDpi)

        val scalePct = (snap.fontScale * 100f).roundToInt().coerceIn(70, 150)
        sliderFontScale.value = scalePct.toFloat()
        updateFontScaleLabel(scalePct)

        val snappedWeight = (((snap.fontWeightAdjustment + 200) / 25f).roundToInt() * 25 - 200)
            .coerceIn(-200, 400)
        sliderFontWeight.value = snappedWeight.toFloat()
        updateFontWeightLabel(snappedWeight)

        refreshStatusUi()
    }

    private fun refreshStatusUi() {
        val snap = DisplayTunerHelper.readSnapshot(this)
        lastSnapshot = snap

        tvSnapshot.text = buildString {
            appendLine("Resolution : ${snap.widthPx} x ${snap.heightPx} px")
            appendLine("Current DPI: ${snap.currentDpi} dpi (sw${snap.smallestWidthDp}dp)")
            appendLine("Font Scale : ${String.format(Locale.US, "%.2fx", snap.fontScale)}")
            append("Font Weight: ${snap.fontWeightAdjustment}")
        }

        tvPermWriteSettings.text = if (snap.canWriteSettings) {
            "• Modify system settings (Font Size): GRANTED"
        } else {
            "• Modify system settings (Font Size): NOT GRANTED"
        }

        val shizukuRunning = Shizuku.pingBinder()
        val shizukuGranted = shizukuRunning && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        tvPermShizuku.text = buildString {
            append("• Shizuku: ")
            when {
                shizukuBound -> append("CONNECTED")
                shizukuGranted -> append("AUTHORIZED (binding...)")
                shizukuRunning -> append("RUNNING (tap Shizuku Auth)")
                else -> append("NOT RUNNING")
            }
            append(" | WRITE_SECURE_SETTINGS: ")
            append(if (snap.hasWriteSecureSettings) "GRANTED" else "NOT GRANTED")
        }
    }

    private fun currentSelectedDpi(): Int {
        return etDpiInput.text?.toString()?.toIntOrNull()?.coerceIn(200, 800)
            ?: sliderDpi.value.roundToInt()
    }

    private fun updateDpiSelection(
        dpi: Int,
        updateSlider: Boolean = true,
        updateInput: Boolean = true
    ) {
        val clamped = dpi.coerceIn(200, 800)
        if (updateSlider) {
            sliderDpi.value = clamped.coerceIn(280, 680).toFloat()
        }
        if (updateInput) {
            suppressDpiTextWatcher = true
            etDpiInput.setText(clamped.toString())
            etDpiInput.setSelection(etDpiInput.text?.length ?: 0)
            suppressDpiTextWatcher = false
        }
        val snap = lastSnapshot ?: DisplayTunerHelper.readSnapshot(this)
        val sw = DisplayTunerHelper.calculateSmallestWidthDp(snap.widthPx, snap.heightPx, clamped)
        tvDpiValue.text = "Target: $clamped DPI (sw${sw}dp)"
    }

    private fun updateFontScaleLabel(percent: Int) {
        val scale = percent / 100f
        tvFontScaleValue.text = String.format(Locale.US, "Scale: %.2fx (%d%%)", scale, percent)
        tvFontPreviewSample.textSize = 16f * scale
    }

    private fun updateFontWeightLabel(weight: Int) {
        val tag = when {
            weight <= -150 -> "Thin"
            weight <= -50 -> "Light"
            weight < 50 -> "Default"
            weight < 150 -> "Medium"
            weight < 250 -> "SemiBold"
            weight < 350 -> "Bold"
            else -> "Heavy"
        }
        tvFontWeightValue.text = "Weight adjustment: $weight ($tag)"
        applyPreviewVariation(weight)
    }

    private fun applyPreviewVariation(weightOffset: Int) {
        val file = previewFontFile ?: return
        val effectiveWght = (400 + weightOffset).coerceIn(100, 900)
        val built = runCatching {
            Typeface.Builder(file)
                .setFontVariationSettings("'wght' $effectiveWght")
                .build()
        }.getOrNull()
        tvFontPreviewSample.typeface = built ?: Typeface.createFromFile(file)
    }

    private fun loadPreviewFont(uri: Uri) {
        val fileName = queryDisplayName(uri) ?: "custom_font.ttf"
        val dest = File(cacheDir, "preview_font.ttf")
        val copied = runCatching {
            contentResolver.openInputStream(uri)?.use { input ->
                dest.outputStream().use { output -> input.copyTo(output) }
            }
            dest.exists() && dest.length() > 0
        }.getOrDefault(false)

        if (!copied) {
            toast("Could not read font file.")
            return
        }
        previewFontFile = dest
        tvFontPreviewName.text = "Preview font: $fileName"
        applyPreviewVariation(sliderFontWeight.value.roundToInt())
    }

    private fun queryDisplayName(uri: Uri): String? {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) return cursor.getString(idx)
                }
            }
        return uri.lastPathSegment
    }

    private fun applyDpiWithSafetyTimer(targetDpi: Int) {
        val prevSnap = DisplayTunerHelper.readSnapshot(this)
        val previousForced = runCatching {
            shellService?.runCommand(
                arrayOf("settings", "get", "secure", DisplayTunerHelper.KEY_DISPLAY_DENSITY_FORCED)
            )
        }.getOrNull()
        val wasUnset = previousForced == null || previousForced == "null" || previousForced.isBlank()

        val result = DisplayTunerHelper.applyDpi(this, targetDpi, shellService)
        if (result.isFailure) {
            toast(result.exceptionOrNull()?.message ?: "Failed to apply DPI.")
            return
        }

        refreshStatusUi()

        var timer: CountDownTimer? = null
        val dialog = AlertDialog.Builder(this)
            .setTitle("Keep $targetDpi DPI?")
            .setMessage("Reverting to previous DPI in 15s...")
            .setCancelable(false)
            .setPositiveButton("Keep") { d, _ ->
                timer?.cancel()
                d.dismiss()
                syncUiFromSystem()
            }
            .setNegativeButton("Revert Now") { d, _ ->
                timer?.cancel()
                revertDpi(wasUnset, prevSnap.currentDpi)
                d.dismiss()
            }
            .create()

        dialog.show()
        timer = object : CountDownTimer(15_000L, 1_000L) {
            override fun onTick(millisUntilFinished: Long) {
                val secs = (millisUntilFinished / 1000L) + 1L
                dialog.setMessage("Reverting to previous DPI in ${secs}s...")
            }

            override fun onFinish() {
                if (dialog.isShowing) {
                    dialog.dismiss()
                }
                revertDpi(wasUnset, prevSnap.currentDpi)
                toast("DPI reverted for safety.")
            }
        }.start()
    }

    private fun revertDpi(wasUnset: Boolean, previousDpi: Int) {
        if (wasUnset) {
            DisplayTunerHelper.resetDpi(this, shellService)
        } else {
            DisplayTunerHelper.applyDpi(this, previousDpi, shellService)
        }
        syncUiFromSystem()
    }

    private fun promptSaveProfile() {
        val input = TextInputEditText(this).apply {
            hint = "Profile name (e.g. Crisp 460)"
        }
        val container = FrameLayout(this).apply {
            setPadding(dpToPx(20), dpToPx(8), dpToPx(20), 0)
            addView(input)
        }
        AlertDialog.Builder(this)
            .setTitle("Save Display Profile")
            .setView(container)
            .setPositiveButton("Save") { _, _ ->
                val name = input.text?.toString()?.trim().orEmpty()
                if (name.isEmpty()) {
                    toast("Enter a profile name.")
                    return@setPositiveButton
                }
                val profile = TunerProfile(
                    id = UUID.randomUUID().toString(),
                    name = name,
                    dpi = currentSelectedDpi(),
                    fontScale = sliderFontScale.value.roundToInt() / 100f,
                    fontWeight = sliderFontWeight.value.roundToInt()
                )
                DisplayTunerHelper.saveProfile(this, profile)
                renderProfiles()
                toast("Saved '$name'.")
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun renderProfiles() {
        layoutProfiles.removeAllViews()
        val profiles = DisplayTunerHelper.loadProfiles(this)
        tvNoProfiles.visibility = if (profiles.isEmpty()) View.VISIBLE else View.GONE

        val inflater = LayoutInflater.from(this)
        profiles.forEach { profile ->
            val row = inflater.inflate(R.layout.item_profile, layoutProfiles, false)
            val label = row.findViewById<TextView>(R.id.tvProfileSummary)
            val btnApply = row.findViewById<MaterialButton>(R.id.btnProfileApply)
            val btnDelete = row.findViewById<MaterialButton>(R.id.btnProfileDelete)

            label.text = "${profile.name}\nDPI ${profile.dpi ?: "Stock"} • ${
                String.format(Locale.US, "%.2fx", profile.fontScale)
            } • Weight ${profile.fontWeight}"

            btnApply.setOnClickListener { applyProfile(profile) }
            btnDelete.setOnClickListener {
                DisplayTunerHelper.deleteProfile(this@MainActivity, profile.id)
                renderProfiles()
            }
            layoutProfiles.addView(row)
        }
    }

    private fun applyProfile(profile: TunerProfile) {
        val errors = mutableListOf<String>()
        DisplayTunerHelper.applyFontScale(this, profile.fontScale, shellService)
            .onFailure { errors += (it.message ?: "Font scale failed") }
        DisplayTunerHelper.applyFontWeight(this, profile.fontWeight, shellService)
            .onFailure { errors += (it.message ?: "Font weight failed") }
        profile.dpi?.let { dpi ->
            DisplayTunerHelper.applyDpi(this, dpi, shellService)
                .onFailure { errors += (it.message ?: "DPI failed") }
        }
        syncUiFromSystem()
        if (errors.isEmpty()) {
            toast("Applied profile '${profile.name}'.")
        } else {
            toast(errors.joinToString(" | "))
        }
    }

    private fun resetPreviewFont() {
        previewFontFile = null
        tvFontPreviewName.text = "Preview font: System Default"
        tvFontPreviewSample.typeface = Typeface.DEFAULT
    }

    private fun confirmMasterReset() {
        AlertDialog.Builder(this)
            .setTitle("Master Reset All Changes?")
            .setMessage(
                "This will revert:\n" +
                    "• Font Size → 1.00x\n" +
                    "• Font Weight → 0 (Default)\n" +
                    "• Display DPI → Stock\n" +
                    "• Preview Font → System Default"
            )
            .setPositiveButton("Reset All") { _, _ ->
                resetPreviewFont()
                val report = DisplayTunerHelper.resetAll(this, shellService) +
                    "Preview Font: Reset to System Default"
                syncUiFromSystem()
                AlertDialog.Builder(this)
                    .setTitle("Master Reset Result")
                    .setMessage(report.joinToString("\n• ", prefix = "• "))
                    .setPositiveButton("OK", null)
                    .show()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun inspectColorOsSettings() {
        val service = shellService
        if (service == null) {
            toast("Connect & authorize Shizuku first.")
            return
        }
        val sys = runCatching { service.runCommand(arrayOf("settings", "list", "system")) }
            .getOrElse { "ERROR: ${it.message}" }
            .lineSequence()
            .filter { it.contains("font", true) || it.contains("dpi", true) || it.contains("density", true) || it.contains("oplus", true) }
            .take(80)
            .joinToString("\n")
        val sec = runCatching { service.runCommand(arrayOf("settings", "list", "secure")) }
            .getOrElse { "ERROR: ${it.message}" }
            .lineSequence()
            .filter { it.contains("font", true) || it.contains("dpi", true) || it.contains("density", true) || it.contains("oplus", true) }
            .take(80)
            .joinToString("\n")
        val wmDensity = runCatching { service.runCommand(arrayOf("wm", "density")) }
            .getOrElse { "ERROR: ${it.message}" }
        val oplusVer = runCatching { service.runCommand(arrayOf("getprop", "ro.build.version.oplusrom")) }
            .getOrElse { "ERROR: ${it.message}" }

        val report = buildString {
            appendLine("ColorOS: $oplusVer")
            appendLine("wm density:\n$wmDensity")
            appendLine("\n--- SYSTEM ---")
            appendLine(sys.ifBlank { "(no matching keys)" })
            appendLine("\n--- SECURE ---")
            appendLine(sec.ifBlank { "(no matching keys)" })
        }

        AlertDialog.Builder(this)
            .setTitle("ColorOS 17 Keys")
            .setMessage(report)
            .setPositiveButton("Copy") { _, _ ->
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("ColorOS Keys", report))
                toast("Copied diagnostics.")
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun dpToPx(dp: Int): Int =
        (dp * resources.displayMetrics.density).roundToInt()

    private fun toast(msg: String) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }

    companion object {
        private const val REQ_SHIZUKU_PERMISSION = 1001
    }
}
