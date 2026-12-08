package com.sauravultra.displaytuner

import android.Manifest
import android.app.WallpaperManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.res.Configuration
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.RenderEffect
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Bundle
import android.os.CountDownTimer
import android.os.IBinder
import android.provider.OpenableColumns
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.Spinner
import android.widget.ArrayAdapter
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.TextView
import android.widget.TextClock
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.core.widget.NestedScrollView
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.slider.Slider
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.textfield.TextInputEditText
import rikka.shizuku.Shizuku
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.math.roundToInt

class MainActivity : AppCompatActivity() {
    override fun attachBaseContext(newBase: Context) {
        val prefs = newBase.getSharedPreferences("app_ui_preferences", Context.MODE_PRIVATE)
        val densityPercent = prefs.getInt("density_percent", 100).coerceIn(85, 115)
        val fontPercent = prefs.getInt("font_percent", 100).coerceIn(80, 130)
        val config = Configuration(newBase.resources.configuration).apply {
            densityDpi = (newBase.resources.configuration.densityDpi * densityPercent / 100f).roundToInt().coerceAtLeast(120)
            fontScale = fontPercent / 100f
        }
        super.attachBaseContext(newBase.createConfigurationContext(config))
    }

    private lateinit var bottomNavigation: BottomNavigationView
    private lateinit var featureNavigationBar: LinearLayout
    private lateinit var featureNavigationTitle: TextView
    private lateinit var featureNavigationSpinner: Spinner
    private lateinit var featurePreviousButton: MaterialButton
    private lateinit var featureNextButton: MaterialButton
    private var selectedFeaturePage: Int = 0
    private data class OptionSelector(
        val group: ChipGroup,
        val wrapper: LinearLayout,
        val selectorRow: LinearLayout,
        val spinner: Spinner,
        val title: TextView,
        val previous: MaterialButton,
        val next: MaterialButton,
        var selectedIndex: Int
    )
    private val optionSelectors = mutableListOf<OptionSelector>()
    private lateinit var scrollView: NestedScrollView
    private lateinit var tabWithoutShizuku: LinearLayout
    private lateinit var tabWithShizuku: LinearLayout
    private lateinit var pageStatusBar: LinearLayout
    private lateinit var pageDock: LinearLayout
    private lateinit var pageDisplay: LinearLayout
    private lateinit var pageAbout: LinearLayout
    private lateinit var btnMasterReset: MaterialButton

    private var dockPreviewCard: View? = null
    private var dockPreviewWallpaper: FrameLayout? = null
    private var dockPreviewPill: View? = null
    private var dockPreviewIcons: LinearLayout? = null
    private var dockPreviewStatus: TextView? = null
    private var statusPreviewWallpaper: FrameLayout? = null
    private var statusPreviewScrim: FrameLayout? = null
    private var statusPreviewText: TextView? = null
    private var statusPreviewClock: TextClock? = null
    private var statusPreviewIndicators: TextView? = null
    private var statusPreviewDivider: View? = null
    private var displayPreviewSample: TextView? = null
    private var displayPreviewMeta: TextView? = null

    private lateinit var tvHeaderVersion: TextView
    private lateinit var btnThemePalette: MaterialButton
    private lateinit var btnCheckUpdate: MaterialButton
    private lateinit var btnMoreTools: MaterialButton
    private lateinit var tvOtaStatus: TextView
    private lateinit var btnCheckOtaCard: MaterialButton
    private lateinit var btnViewChangelog: MaterialButton

    private lateinit var tvSnapshot: TextView
    private lateinit var tvPermWriteSettings: TextView
    private lateinit var tvPermShizuku: TextView
    private lateinit var btnGrantWriteSettings: MaterialButton
    private lateinit var btnConnectShizuku: MaterialButton
    private lateinit var btnGrantSecureViaShizuku: MaterialButton
    private lateinit var btnCopyAdb: MaterialButton

    private lateinit var tvDockOverlayState: TextView
    private lateinit var tvDockWallpaperStatus: TextView
    private lateinit var switchDockEnabled: MaterialSwitch
    private lateinit var chipsDockRenderMode: ChipGroup
    private lateinit var chipsDockStyle: ChipGroup
    private lateinit var tvDockOpacity: TextView
    private lateinit var sliderDockOpacity: Slider
    private lateinit var tvDockBlur: TextView
    private lateinit var sliderDockBlur: Slider
    private lateinit var tvDockHeight: TextView
    private lateinit var sliderDockHeight: Slider
    private lateinit var tvDockBottomOffset: TextView
    private lateinit var sliderDockBottomOffset: Slider
    private lateinit var tvDockMargin: TextView
    private lateinit var sliderDockMargin: Slider
    private lateinit var tvDockCornerRadius: TextView
    private lateinit var sliderDockCornerRadius: Slider
    private lateinit var switchDockBorder: MaterialSwitch
    private lateinit var switchDockHomeOnly: MaterialSwitch
    private lateinit var switchDockIconsForeground: MaterialSwitch
    private lateinit var switchDockHideInAppDrawer: MaterialSwitch
    private lateinit var switchDockAutoHideLandscape: MaterialSwitch

    private lateinit var tvStatusBarOverlayState: TextView
    private lateinit var switchStatusBarEnabled: MaterialSwitch
    private lateinit var chipsStatusBarStyle: ChipGroup
    private lateinit var tvStatusBarOpacity: TextView
    private lateinit var sliderStatusBarOpacity: Slider
    private lateinit var tvStatusBarBlur: TextView
    private lateinit var sliderStatusBarBlur: Slider
    private lateinit var tvStatusBarHeightOffset: TextView
    private lateinit var sliderStatusBarHeightOffset: Slider
    private lateinit var tvStatusBarCornerRadius: TextView
    private lateinit var sliderStatusBarCornerRadius: Slider
    private lateinit var switchStatusBarDivider: MaterialSwitch
    private lateinit var switchStatusBarAutoHide: MaterialSwitch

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

    private lateinit var tvAnimScaleStatus: TextView
    private lateinit var sliderAnimScale: Slider
    private lateinit var chipsAnimScale: ChipGroup

    private lateinit var tvFontPreviewName: TextView
    private lateinit var tvFontPreviewSample: TextView
    private lateinit var layoutProfiles: LinearLayout
    private lateinit var tvNoProfiles: TextView

    private lateinit var tvNetworkStatus: TextView
    private lateinit var chipsSimSlot: ChipGroup
    private lateinit var chipSim1: Chip
    private lateinit var chipSim2: Chip
    private lateinit var chipsNetworkMode: ChipGroup
    private var selectedNetworkMode: NetworkForceMode = NetworkForceMode.NR_LTE

    private var shellService: IShellService? = null
    private var shizukuBound = false
    private val shizukuFeatureCards = mutableListOf<View>()
    private var lastSnapshot: DisplaySnapshot? = null
    private var suppressDpiTextWatcher = false
    private var suppressStatusBarEvents = false
    private var suppressDockEvents = false
    private var previewFontFile: File? = null
    private var pendingOtaApkFile: File? = null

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

    private val saveLogLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri: Uri? ->
            if (uri != null) saveLogsToUri(uri)
        }

    private val wallpaperPickerLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            if (uri != null) {
                WallpaperBlurRenderer.saveWallpaperFromUri(this, uri)
                    .onSuccess {
                        val cur = LauncherDockPrefs.load(this)
                        if (!cur.enabled) {
                            LauncherDockPrefs.save(this, cur.copy(enabled = true))
                            syncDockOverlayUi()
                        }
                        refreshStatusUi()
                        val msg = if (DockWallpaperService.isActive()) {
                            "Wallpaper updated behind your blurred dock!"
                        } else {
                            "Photo saved! Now tap 'Set Wallpaper' to place blur behind your real icons."
                        }
                        toast(msg)
                    }
                    .onFailure { err ->
                        toast("Failed to load wallpaper photo: ${err.message}")
                    }
            }
        }

    private val liveWallpaperLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            refreshStatusUi()
        }

    private val unknownAppsLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            val pending = pendingOtaApkFile ?: return@registerForActivityResult
            if (OtaUpdateManager.canRequestPackageInstalls(this)) {
                pendingOtaApkFile = null
                OtaUpdateManager.installViaPackageInstallerSession(this, pending) { msg ->
                    toast(msg)
                }
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemePaletteManager.applyThemeBeforeSuper(this)
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        AppLogger.log(this, "APP", "MainActivity onCreate v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")

        ThemePaletteManager.applyLiquidGlassBackdrop(
            this,
            findViewById(R.id.backdropLayer),
            findViewById(R.id.orbTop),
            findViewById(R.id.orbBottom)
        )

        setupInsets()
        bindViews()
        setupPresets()
        setupListeners()
        setupFeaturePages()
        applySliderStyle(findViewById(R.id.rootContainer))
        styleBottomNavigation()

        Shizuku.addRequestPermissionResultListener(shizukuPermissionListener)
        Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
        Shizuku.addBinderDeadListener(binderDeadListener)

        syncUiFromSystem()
        renderProfiles()
        checkOtaSilently()
    }

    override fun onResume() {
        super.onResume()
        bindShizukuServiceIfReady()
        refreshDockPreviewWallpaperAndIcons()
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
        val headerBar = findViewById<LinearLayout>(R.id.headerBar)
        val contentContainer = findViewById<LinearLayout>(R.id.contentContainer)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.rootContainer)) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            headerBar.updatePadding(top = bars.top + dpToPx(10))
            contentContainer.updatePadding(bottom = dpToPx(20))
            findViewById<BottomNavigationView>(R.id.bottomNavigation)
                .updatePadding(bottom = bars.bottom + dpToPx(4))
            insets
        }
    }

    private fun bindViews() {
        tvHeaderVersion = findViewById(R.id.tvHeaderVersion)
        btnThemePalette = findViewById(R.id.btnThemePalette)
        btnCheckUpdate = findViewById(R.id.btnCheckUpdate)
        btnMoreTools = findViewById(R.id.btnMoreTools)
        tvOtaStatus = findViewById(R.id.tvOtaStatus)
        btnCheckOtaCard = findViewById(R.id.btnCheckOtaCard)
        btnViewChangelog = findViewById(R.id.btnViewChangelog)

        tvHeaderVersion.text = "v${BuildConfig.VERSION_NAME} • ColorOS 17 Non-Root"
        tvOtaStatus.text = "Installed: v${BuildConfig.VERSION_NAME} (code ${BuildConfig.VERSION_CODE})"

        bottomNavigation = findViewById(R.id.bottomNavigation)
        scrollView = findViewById(R.id.scrollView)
        tabWithoutShizuku = findViewById(R.id.tabWithoutShizuku)
        tabWithShizuku = findViewById(R.id.tabWithShizuku)
        pageStatusBar = findViewById(R.id.pageStatusBar)
        pageDock = findViewById(R.id.pageDock)
        pageDisplay = findViewById(R.id.pageDisplay)
        pageAbout = findViewById(R.id.pageAbout)
        btnMasterReset = findViewById(R.id.btnMasterReset)

        tvSnapshot = findViewById(R.id.tvSnapshot)
        tvPermWriteSettings = findViewById(R.id.tvPermWriteSettings)
        tvPermShizuku = findViewById(R.id.tvPermShizuku)
        btnGrantWriteSettings = findViewById(R.id.btnGrantWriteSettings)
        btnConnectShizuku = findViewById(R.id.btnConnectShizuku)
        btnGrantSecureViaShizuku = findViewById(R.id.btnGrantSecureViaShizuku)
        btnCopyAdb = findViewById(R.id.btnCopyAdb)

        tvDockOverlayState = findViewById(R.id.tvDockOverlayState)
        tvDockWallpaperStatus = findViewById(R.id.tvDockWallpaperStatus)
        switchDockEnabled = findViewById(R.id.switchDockEnabled)
        chipsDockRenderMode = findViewById(R.id.chipsDockRenderMode)
        chipsDockStyle = findViewById(R.id.chipsDockStyle)
        tvDockOpacity = findViewById(R.id.tvDockOpacity)
        sliderDockOpacity = findViewById(R.id.sliderDockOpacity)
        tvDockBlur = findViewById(R.id.tvDockBlur)
        sliderDockBlur = findViewById(R.id.sliderDockBlur)
        tvDockHeight = findViewById(R.id.tvDockHeight)
        sliderDockHeight = findViewById(R.id.sliderDockHeight)
        tvDockBottomOffset = findViewById(R.id.tvDockBottomOffset)
        sliderDockBottomOffset = findViewById(R.id.sliderDockBottomOffset)
        tvDockMargin = findViewById(R.id.tvDockMargin)
        sliderDockMargin = findViewById(R.id.sliderDockMargin)
        tvDockCornerRadius = findViewById(R.id.tvDockCornerRadius)
        sliderDockCornerRadius = findViewById(R.id.sliderDockCornerRadius)
        switchDockBorder = findViewById(R.id.switchDockBorder)
        switchDockHomeOnly = findViewById(R.id.switchDockHomeOnly)
        switchDockIconsForeground = findViewById(R.id.switchDockIconsForeground)
        switchDockHideInAppDrawer = findViewById(R.id.switchDockHideInAppDrawer)
        switchDockAutoHideLandscape = findViewById(R.id.switchDockAutoHideLandscape)

        tvStatusBarOverlayState = findViewById(R.id.tvStatusBarOverlayState)
        switchStatusBarEnabled = findViewById(R.id.switchStatusBarEnabled)
        chipsStatusBarStyle = findViewById(R.id.chipsStatusBarStyle)
        tvStatusBarOpacity = findViewById(R.id.tvStatusBarOpacity)
        sliderStatusBarOpacity = findViewById(R.id.sliderStatusBarOpacity)
        tvStatusBarBlur = findViewById(R.id.tvStatusBarBlur)
        sliderStatusBarBlur = findViewById(R.id.sliderStatusBarBlur)
        tvStatusBarHeightOffset = findViewById(R.id.tvStatusBarHeightOffset)
        sliderStatusBarHeightOffset = findViewById(R.id.sliderStatusBarHeightOffset)
        tvStatusBarCornerRadius = findViewById(R.id.tvStatusBarCornerRadius)
        sliderStatusBarCornerRadius = findViewById(R.id.sliderStatusBarCornerRadius)
        switchStatusBarDivider = findViewById(R.id.switchStatusBarDivider)
        switchStatusBarAutoHide = findViewById(R.id.switchStatusBarAutoHide)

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

        tvAnimScaleStatus = findViewById(R.id.tvAnimScaleStatus)
        sliderAnimScale = findViewById(R.id.sliderAnimScale)
        chipsAnimScale = findViewById(R.id.chipsAnimScale)

        tvFontPreviewName = findViewById(R.id.tvFontPreviewName)
        tvFontPreviewSample = findViewById(R.id.tvFontPreviewSample)
        layoutProfiles = findViewById(R.id.layoutProfiles)
        tvNoProfiles = findViewById(R.id.tvNoProfiles)

        tvNetworkStatus = findViewById(R.id.tvNetworkStatus)
        chipsSimSlot = findViewById(R.id.chipsSimSlot)
        chipSim1 = findViewById(R.id.chipSim1)
        chipSim2 = findViewById(R.id.chipSim2)
        chipsNetworkMode = findViewById(R.id.chipsNetworkMode)
    }

    private fun setupPresets() {
        NetworkForceMode.entries.forEach { mode ->
            chipsNetworkMode.addView(Chip(this).apply {
                id = View.generateViewId()
                tag = mode.id
                text = mode.label
                isCheckable = true
                isChecked = mode == selectedNetworkMode
                setOnClickListener { selectedNetworkMode = mode }
            })
        }

        DockRenderMode.entries.forEach { mode ->
            chipsDockRenderMode.addView(Chip(this).apply {
                id = View.generateViewId()
                tag = mode.id
                text = mode.label
                isCheckable = true
                setOnClickListener {
                    if (!suppressDockEvents) {
                        val cur = LauncherDockPrefs.load(this@MainActivity)
                        LauncherDockPrefs.save(this@MainActivity, cur.copy(renderMode = mode))
                        refreshStatusUi()
                    }
                }
            })
        }

        DockGlassStyle.entries.forEach { style ->
            chipsDockStyle.addView(Chip(this).apply {
                id = View.generateViewId()
                tag = style.id
                text = style.label
                isCheckable = true
                setOnClickListener {
                    if (!suppressDockEvents) {
                        val cur = LauncherDockPrefs.load(this@MainActivity)
                        updateDockConfig { it.copy(style = style) }
                    }
                }
            })
        }

        StatusBarStyle.entries.forEach { style ->
            chipsStatusBarStyle.addView(Chip(this).apply {
                id = View.generateViewId()
                tag = style.id
                text = style.label
                isCheckable = true
                setOnClickListener {
                    if (!suppressStatusBarEvents) {
                        val cur = StatusBarOverlayPrefs.load(this@MainActivity)
                        StatusBarOverlayPrefs.save(this@MainActivity, cur.copy(style = style))
                        syncStatusBarPreview()
                    }
                }
            })
        }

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

        listOf(0.0f, 0.50f, 0.65f, 0.75f, 0.85f, 1.00f, 1.25f).forEach { scale ->
            chipsAnimScale.addView(Chip(this).apply {
                text = if (scale == 0f) "Off" else String.format(Locale.US, "%.2fx", scale)
                setOnClickListener {
                    val pct = (((scale * 100f) / 5f).roundToInt() * 5).coerceIn(0, 150)
                    sliderAnimScale.value = pct.toFloat()
                    tvAnimScaleStatus.text = String.format(
                        Locale.US,
                        "Target Speed: %.2fx (tap Apply Speed)",
                        pct / 100f
                    )
                }
            })
        }
    }

    private fun setupListeners() {
        btnThemePalette.setOnClickListener { showThemePaletteDialog() }
        btnMoreTools.setOnClickListener { showMoreToolsDialog() }
        btnCheckUpdate.setOnClickListener { checkOtaInteractive() }
        btnCheckOtaCard.setOnClickListener { checkOtaInteractive() }
        btnViewChangelog.setOnClickListener { showLatestChangelogDialog() }

        bottomNavigation.setOnItemSelectedListener { item ->
            val page = when (item.itemId) {
                R.id.nav_status_bar -> 0
                R.id.nav_dock -> 1
                R.id.nav_display -> 2
                R.id.nav_about -> 3
                else -> return@setOnItemSelectedListener false
            }
            showFeaturePage(page)
            true
        }
        bottomNavigation.setOnItemReselectedListener {
            scrollView.smoothScrollTo(0, 0)
        }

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
            syncDisplayPreview()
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
            syncDisplayPreview()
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
            syncDisplayPreview()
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

        findViewById<MaterialButton>(R.id.btnEnableAccessibility).setOnClickListener {
            runCatching { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                .onFailure { toast("Could not open Accessibility Settings.") }
        }
        findViewById<MaterialButton>(R.id.btnOpenAppInfoRestricted).setOnClickListener {
            val intent = Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:$packageName")
            )
            runCatching { startActivity(intent) }
                .onFailure { toast("Could not open App Info.") }
        }
        switchStatusBarEnabled.setOnCheckedChangeListener { _, isChecked ->
            if (suppressStatusBarEvents) return@setOnCheckedChangeListener
            val cur = StatusBarOverlayPrefs.load(this)
            StatusBarOverlayPrefs.save(this, cur.copy(enabled = isChecked))
            syncStatusBarPreview()
            if (isChecked && !StatusBarOverlayPrefs.isAccessibilityEnabled(this)) {
                toast("Enable 'Status Bar Background Overlay' in Accessibility Settings.")
            }
            refreshStatusUi()
        }
        sliderStatusBarOpacity.addOnChangeListener { _, value, fromUser ->
            val pct = value.roundToInt()
            tvStatusBarOpacity.text = "Scrim Opacity: $pct%"
            if (fromUser && !suppressStatusBarEvents) {
                val cur = StatusBarOverlayPrefs.load(this)
                StatusBarOverlayPrefs.save(this, cur.copy(opacityPercent = pct))
                syncStatusBarPreview()
            }
        }
        sliderStatusBarBlur.addOnChangeListener { _, value, fromUser ->
            val blur = value.roundToInt()
            tvStatusBarBlur.text = "Glass Blur Behind: $blur px (Android 12+)"
            if (fromUser && !suppressStatusBarEvents) {
                val cur = StatusBarOverlayPrefs.load(this)
                StatusBarOverlayPrefs.save(this, cur.copy(blurRadius = blur))
                syncStatusBarPreview()
            }
        }
        sliderStatusBarHeightOffset.addOnChangeListener { _, value, fromUser ->
            val offset = value.roundToInt()
            val sign = if (offset > 0) "+" else ""
            tvStatusBarHeightOffset.text = "Height Offset: ${sign}${offset} dp"
            if (fromUser && !suppressStatusBarEvents) {
                val cur = StatusBarOverlayPrefs.load(this)
                StatusBarOverlayPrefs.save(this, cur.copy(heightOffsetDp = offset))
                syncStatusBarPreview()
            }
        }
        sliderStatusBarCornerRadius.addOnChangeListener { _, value, fromUser ->
            val radius = value.roundToInt()
            tvStatusBarCornerRadius.text = "Bottom Corner Radius: $radius dp"
            if (fromUser && !suppressStatusBarEvents) {
                val cur = StatusBarOverlayPrefs.load(this)
                StatusBarOverlayPrefs.save(this, cur.copy(bottomCornerRadiusDp = radius))
                syncStatusBarPreview()
            }
        }
        switchStatusBarDivider.setOnCheckedChangeListener { _, isChecked ->
            if (suppressStatusBarEvents) return@setOnCheckedChangeListener
            val cur = StatusBarOverlayPrefs.load(this)
            StatusBarOverlayPrefs.save(this, cur.copy(bottomDivider = isChecked))
            syncStatusBarPreview()
        }
        switchStatusBarAutoHide.setOnCheckedChangeListener { _, isChecked ->
            if (suppressStatusBarEvents) return@setOnCheckedChangeListener
            val cur = StatusBarOverlayPrefs.load(this)
            StatusBarOverlayPrefs.save(
                this,
                cur.copy(autoHideFullscreen = isChecked, autoHideLandscape = isChecked)
            )
            syncStatusBarPreview()
        }
        findViewById<MaterialButton>(R.id.btnResetStatusBar).setOnClickListener {
            StatusBarOverlayPrefs.reset(this)
            syncStatusBarOverlayUi()
            refreshStatusUi()
            toast("Reset status bar background.")
        }

        findViewById<MaterialButton>(R.id.btnOpenRadioInfoNoShizuku).setOnClickListener {
            if (!NetworkModeHelper.openRadioInfoWithoutShizuku(this)) {
                if (NetworkModeHelper.openDialer4636(this)) {
                    toast("ColorOS blocks direct RadioInfo; press call or use With Shizuku tab.")
                } else {
                    toast("Use the 'With Shizuku' tab for 1-tap 3G/4G/5G switching.")
                }
            }
        }
        findViewById<MaterialButton>(R.id.btnOpenMobileNetSettings).setOnClickListener {
            if (!NetworkModeHelper.openMobileNetworkSettings(this)) {
                toast("Could not open Mobile Network Settings.")
            }
        }
        chipsSimSlot.setOnCheckedStateChangeListener { _, _ ->
            refreshNetworkStatus()
        }
        findViewById<MaterialButton>(R.id.btnApplyNetworkMode).setOnClickListener {
            val slot = selectedSimSlot()
            val mode = selectedNetworkMode
            if (mode == NetworkForceMode.WCDMA_ONLY) {
                val warnDialog = MaterialAlertDialogBuilder(this)
                    .setTitle("Force 3G Only on SIM ${slot + 1}?")
                    .setMessage(
                        "Jio has no 3G towers — forcing 3G Only on a Jio SIM will cause 'No Service' until you tap Reset Auto. Continue?"
                    )
                    .setPositiveButton("Force 3G") { _, _ -> applyNetworkModeNow(slot, mode) }
                    .setNegativeButton("Cancel", null)
                    .create()
                warnDialog.show()
                ThemePaletteManager.applyDialogGlassBlur(warnDialog)
            } else {
                applyNetworkModeNow(slot, mode)
            }
        }
        findViewById<MaterialButton>(R.id.btnResetNetworkMode).setOnClickListener {
            applyNetworkModeNow(selectedSimSlot(), NetworkForceMode.AUTO_DEFAULT)
        }
        findViewById<MaterialButton>(R.id.btnOpenRadioInfoShizuku).setOnClickListener {
            NetworkModeHelper.openRadioInfoWithShizuku(shellService)
                .onFailure { toast(it.message ?: "Could not open RadioInfo.") }
        }

        findViewById<MaterialButton>(R.id.btnSaveProfile).setOnClickListener {
            promptSaveProfile()
        }

        findViewById<MaterialButton>(R.id.btnInspectColorOsKeys).setOnClickListener {
            inspectColorOsSettings()
        }

        findViewById<MaterialButton>(R.id.btnDockAccessibility).setOnClickListener {
            runCatching { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                .onFailure { toast("Could not open Accessibility Settings.") }
        }
        findViewById<MaterialButton>(R.id.btnOpenLauncherPrefs).setOnClickListener {
            if (!LauncherExtrasHelper.openLauncherPreferences(this)) {
                toast("Could not open Launcher Settings.")
            }
        }
        findViewById<MaterialButton>(R.id.btnOpenDefaultHome).setOnClickListener {
            if (!LauncherExtrasHelper.openDefaultHomeSettings(this)) {
                toast("Could not open Default Home Settings.")
            }
        }
        switchDockEnabled.setOnCheckedChangeListener { _, isChecked ->
            if (suppressDockEvents) return@setOnCheckedChangeListener
            val updated = LauncherDockPrefs.load(this).copy(enabled = isChecked)
            LauncherDockPrefs.save(this, updated)
            if (isChecked) {
                if (updated.renderMode == DockRenderMode.WALLPAPER && !DockWallpaperService.isActive()) {
                    toast("Dock enabled! Tap 'Set Wallpaper' to put blur behind your real icons.")
                } else if (updated.renderMode == DockRenderMode.OVERLAY && !StatusBarOverlayPrefs.isAccessibilityEnabled(this)) {
                    toast("Enable 'ColorOS Status Bar & Dock Overlay' in Accessibility Settings.")
                }
            }
            refreshStatusUi()
        }
        sliderDockOpacity.addOnChangeListener { _, value, fromUser ->
            val pct = value.roundToInt()
            tvDockOpacity.text = "Dock Tint Opacity: $pct%"
            if (fromUser && !suppressDockEvents) updateDockConfig { it.copy(opacityPercent = pct) }
        }
        sliderDockBlur.addOnChangeListener { _, value, fromUser ->
            val blur = value.roundToInt()
            tvDockBlur.text = "Dock Glass Blur (ColorOS 17): $blur px (Android 12+)"
            if (fromUser && !suppressDockEvents) updateDockConfig { it.copy(blurRadius = blur) }
        }
        sliderDockHeight.addOnChangeListener { _, value, fromUser ->
            val h = value.roundToInt()
            tvDockHeight.text = "Dock Pill Height: $h dp"
            if (fromUser && !suppressDockEvents) updateDockConfig { it.copy(heightDp = h) }
        }
        sliderDockBottomOffset.addOnChangeListener { _, value, fromUser ->
            val off = value.roundToInt()
            val sign = if (off > 0) "+" else ""
            tvDockBottomOffset.text = "Bottom Offset (-250 to +250 dp): ${sign}${off} dp"
            if (fromUser && !suppressDockEvents) updateDockConfig { it.copy(bottomOffsetDp = off) }
        }
        sliderDockMargin.addOnChangeListener { _, value, fromUser ->
            val margin = value.roundToInt()
            tvDockMargin.text = "Side Margin (-40 to +250 dp): $margin dp"
            if (fromUser && !suppressDockEvents) updateDockConfig { it.copy(horizontalMarginDp = margin) }
        }
        sliderDockCornerRadius.addOnChangeListener { _, value, fromUser ->
            val radius = value.roundToInt()
            tvDockCornerRadius.text = "Corner Radius: $radius dp"
            if (fromUser && !suppressDockEvents) updateDockConfig { it.copy(cornerRadiusDp = radius) }
        }
        switchDockBorder.setOnCheckedChangeListener { _, isChecked ->
            if (!suppressDockEvents) updateDockConfig { it.copy(glassBorder = isChecked) }
        }
        switchDockHomeOnly.setOnCheckedChangeListener { _, isChecked ->
            if (!suppressDockEvents) updateDockConfig { it.copy(homeScreenOnly = isChecked) }
        }
        switchDockIconsForeground.setOnCheckedChangeListener { _, isChecked ->
            if (!suppressDockEvents) {
                updateDockConfig {
                    it.copy(
                        iconsForeground = isChecked,
                        renderMode = if (isChecked) DockRenderMode.WALLPAPER else DockRenderMode.OVERLAY,
                        homeScreenOnly = if (isChecked) true else it.homeScreenOnly
                    )
                }
                if (isChecked) {
                    toast("Original launcher icons will render above the dock. Tap Apply Live Wallpaper to activate this mode.")
                }
                syncDockOverlayUi()
            }
        }
        switchDockHideInAppDrawer.setOnCheckedChangeListener { _, isChecked ->
            if (!suppressDockEvents) updateDockConfig { it.copy(hideInAppDrawer = isChecked) }
        }
        switchDockAutoHideLandscape.setOnCheckedChangeListener { _, isChecked ->
            if (!suppressDockEvents) updateDockConfig { it.copy(autoHideLandscape = isChecked) }
        }
        findViewById<MaterialButton>(R.id.btnPickDockWallpaper).setOnClickListener {
            wallpaperPickerLauncher.launch(arrayOf("image/*"))
        }
        findViewById<MaterialButton>(R.id.btnApplyLiveWallpaper).setOnClickListener {
            val cur = LauncherDockPrefs.load(this)
            if (!cur.enabled || cur.renderMode != DockRenderMode.WALLPAPER) {
                LauncherDockPrefs.save(this, cur.copy(enabled = true, renderMode = DockRenderMode.WALLPAPER))
                syncDockOverlayUi()
            }
            val directIntent = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).apply {
                putExtra(
                    WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
                    ComponentName(this@MainActivity, DockWallpaperService::class.java)
                )
            }
            runCatching { liveWallpaperLauncher.launch(directIntent) }
                .onFailure {
                    runCatching {
                        liveWallpaperLauncher.launch(Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER))
                    }.onFailure { err ->
                        toast("Could not open Live Wallpaper picker: ${err.message}")
                    }
                }
        }
        findViewById<MaterialButton>(R.id.btnClearDockWallpaper).setOnClickListener {
            WallpaperBlurRenderer.clearCustomWallpaper(this)
            refreshStatusUi()
            toast("Cleared custom wallpaper photo (using ambient gradient fallback).")
        }
        findViewById<MaterialButton>(R.id.btnPreviewDock).setOnClickListener {
            scrollView.smoothScrollTo(0, dockPreviewCard?.top ?: 0)
        }
        findViewById<MaterialButton>(R.id.btnResetDock).setOnClickListener {
            LauncherDockPrefs.reset(this)
            syncDockOverlayUi()
            refreshStatusUi()
            toast("Reset launcher blur dock.")
        }

        sliderAnimScale.addOnChangeListener { _, value, fromUser ->
            if (fromUser) {
                tvAnimScaleStatus.text = String.format(
                    Locale.US,
                    "Target Speed: %.2fx (tap Apply Speed)",
                    value.roundToInt() / 100f
                )
            }
        }
        findViewById<MaterialButton>(R.id.btnApplyAnimScale).setOnClickListener {
            val scale = sliderAnimScale.value.roundToInt() / 100f
            LauncherExtrasHelper.applyAnimationScale(this, scale, shellService)
                .onSuccess {
                    toast(String.format(Locale.US, "Applied animation speed %.2fx", scale))
                    syncAnimationScaleUi()
                }
                .onFailure { toast(it.message ?: "Failed to update animation speed.") }
        }
        findViewById<MaterialButton>(R.id.btnResetAnimScale).setOnClickListener {
            LauncherExtrasHelper.applyAnimationScale(this, 1.0f, shellService)
                .onSuccess {
                    toast("Reset launcher animation speed to 1.00x.")
                    syncAnimationScaleUi()
                }
                .onFailure { toast(it.message ?: "Failed to reset animation speed.") }
        }
        findViewById<MaterialButton>(R.id.btnRestartLauncher).setOnClickListener {
            LauncherExtrasHelper.restartLauncher(this, shellService)
                .onSuccess { pkg -> toast("Restarted $pkg") }
                .onFailure { toast(it.message ?: "Could not restart launcher.") }
        }
        findViewById<MaterialButton>(R.id.btnInspectLauncherKeys).setOnClickListener {
            inspectLauncherSettings()
        }

        findViewById<MaterialButton>(R.id.btnViewAppLogs).setOnClickListener {
            showDiagnosticsDialog(
                "App Diagnostic Logs",
                "ColorOS Tuner Logs",
                AppLogger.buildFullReport(this)
            )
        }
        findViewById<MaterialButton>(R.id.btnSaveAppLogs).setOnClickListener {
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            saveLogLauncher.launch("coloros_tuner_log_$stamp.txt")
        }
        findViewById<MaterialButton>(R.id.btnShareAppLogs).setOnClickListener {
            shareLogsFile()
        }
        findViewById<MaterialButton>(R.id.btnCopyAppLogs).setOnClickListener {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("ColorOS Tuner Logs", AppLogger.buildFullReport(this)))
            toast("Copied full logs to clipboard.")
        }
        findViewById<MaterialButton>(R.id.btnClearAppLogs).setOnClickListener {
            AppLogger.clear(this)
            toast("Cleared saved logs.")
        }
    }

    private fun showThemePaletteDialog() {
        val currentTheme = ThemePaletteManager.getSelectedPalette(this)
        val currentAccent = ThemePaletteManager.getSelectedAccent(this)
        val currentMode = ThemePaletteManager.getThemeMode(this)
        val currentPitchBlack = ThemePaletteManager.isPitchBlackEnabled(this)
        val currentSlider = ThemePaletteManager.getSliderStyle(this)
        val currentProgressBar = ThemePaletteManager.getProgressBarStyle(this)
        val currentNavigationMode = getFeatureNavigationMode()
        val currentOptionMode = getFeatureOptionMode()
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpToPx(18), dpToPx(8), dpToPx(18), dpToPx(8))
        }
        fun heading(label: String) {
            container.addView(TextView(this).apply {
                text = label
                textSize = 13f
                setTypeface(typeface, Typeface.BOLD)
                setPadding(0, dpToPx(12), 0, dpToPx(7))
            })
        }
        heading("THEME")
        val themeGroup = ChipGroup(this).apply { isSingleSelection = true; isSelectionRequired = true }
        var selectedTheme = currentTheme
        AppPalette.entries.forEach { theme ->
            themeGroup.addView(Chip(this).apply {
                text = theme.label; isCheckable = true; isChecked = theme == currentTheme
                setOnClickListener { selectedTheme = theme }
            })
        }
        container.addView(themeGroup)
        heading("APPEARANCE")
        val modeGroup = ChipGroup(this).apply { isSingleSelection = true; isSelectionRequired = true }
        var selectedMode = currentMode
        AppThemeMode.entries.forEach { mode ->
            modeGroup.addView(Chip(this).apply {
                text = mode.label; isCheckable = true; isChecked = mode == currentMode
                setOnClickListener { selectedMode = mode }
            })
        }
        container.addView(modeGroup)
        heading("FEATURE NAVIGATION")
        val navigationModeGroup = ChipGroup(this).apply { isSingleSelection = true; isSelectionRequired = true }
        var selectedNavigationMode = currentNavigationMode
        listOf("tabs" to "Bottom tabs (original)", "dropdown" to "Dropdown-based", "page" to "Page-based").forEach { (mode, label) ->
            navigationModeGroup.addView(Chip(this).apply {
                text = label
                isCheckable = true
                isChecked = mode == currentNavigationMode
                setOnClickListener { selectedNavigationMode = mode }
            })
        }
        container.addView(navigationModeGroup)
        heading("FEATURE OPTION STYLE")
        val optionModeGroup = ChipGroup(this).apply { isSingleSelection = true; isSelectionRequired = true }
        var selectedOptionMode = currentOptionMode
        listOf("chips" to "Chips", "dropdown" to "Dropdown", "page" to "Page").forEach { (mode, label) ->
            optionModeGroup.addView(Chip(this).apply {
                text = label
                isCheckable = true
                isChecked = mode == currentOptionMode
                setOnClickListener { selectedOptionMode = mode }
            })
        }
        container.addView(optionModeGroup)
        val pitchBlackSwitch = androidx.appcompat.widget.SwitchCompat(this).apply {
            text = "Pitch-black surfaces (AMOLED)"
            isChecked = currentPitchBlack
            setTextColor(com.google.android.material.color.MaterialColors.getColor(this@MainActivity, com.google.android.material.R.attr.colorOnSurface, Color.WHITE))
        }
        container.addView(pitchBlackSwitch)
        container.addView(TextView(this).apply {
            text = "Applies when Dark mode is active, including when following Android's system theme."
            textSize = 12f
            setTextColor(com.google.android.material.color.MaterialColors.getColor(this@MainActivity, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY))
            setPadding(0, dpToPx(2), 0, dpToPx(4))
        })
        heading("ACCENT COLOUR")
        val accentRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
        }
        var selectedAccent = currentAccent
        val accentButtons = mutableListOf<Pair<AccentColor, MaterialButton>>()
        AccentColor.entries.forEach { accent ->
            val button = MaterialButton(this).apply {
                text = if (accent == currentAccent) "✓" else ""
                contentDescription = accent.label
                minWidth = 0; minimumWidth = 0
                setPadding(0, 0, 0, 0)
                cornerRadius = dpToPx(22)
                backgroundTintList = android.content.res.ColorStateList.valueOf(accent.color)
                strokeWidth = dpToPx(if (accent == currentAccent) 3 else 1)
                strokeColor = android.content.res.ColorStateList.valueOf(
                    if (accent == currentAccent) com.google.android.material.color.MaterialColors.getColor(this@MainActivity, com.google.android.material.R.attr.colorOnSurface, Color.WHITE)
                    else com.google.android.material.color.MaterialColors.getColor(this@MainActivity, com.google.android.material.R.attr.colorOutline, Color.GRAY)
                )
                layoutParams = LinearLayout.LayoutParams(dpToPx(38), dpToPx(38)).apply {
                    marginEnd = dpToPx(8)
                }
                setOnClickListener {
                    selectedAccent = accent
                    accentButtons.forEach { (choice, view) ->
                        view.text = if (choice == accent) "✓" else ""
                        view.strokeWidth = dpToPx(if (choice == accent) 3 else 1)
                    }
                }
            }
            accentButtons.add(accent to button)
            accentRow.addView(button)
        }
        container.addView(accentRow)
        heading("SLIDER STYLE")
        val sliderGroup = ChipGroup(this).apply { isSingleSelection = true; isSelectionRequired = true }
        var selectedSlider = currentSlider
        SliderStyle.entries.forEach { style ->
            sliderGroup.addView(Chip(this).apply {
                text = style.label; isCheckable = true; isChecked = style == currentSlider
                setOnClickListener { selectedSlider = style }
            })
        }
        container.addView(sliderGroup)
        heading("PROGRESS BAR STYLE")
        val progressGroup = ChipGroup(this).apply { isSingleSelection = true; isSelectionRequired = true }
        var selectedProgressBar = currentProgressBar
        ProgressBarStyle.entries.forEach { style ->
            progressGroup.addView(Chip(this).apply {
                text = style.label
                isCheckable = true
                isChecked = style == currentProgressBar
                setOnClickListener { selectedProgressBar = style }
            })
        }
        container.addView(progressGroup)
        val dialog = MaterialAlertDialogBuilder(this).setTitle("App appearance").setView(ScrollView(this).apply { addView(container) })
            .setPositiveButton("Apply") { _, _ ->
                ThemePaletteManager.setSelectedPalette(this, selectedTheme)
                ThemePaletteManager.setThemeMode(this, selectedMode)
                ThemePaletteManager.setPitchBlackEnabled(this, pitchBlackSwitch.isChecked)
                ThemePaletteManager.setSelectedAccent(this, selectedAccent)
                ThemePaletteManager.setSliderStyle(this, selectedSlider)
                ThemePaletteManager.setProgressBarStyle(this, selectedProgressBar)
                getSharedPreferences("app_ui_preferences", Context.MODE_PRIVATE).edit().putString("feature_navigation_mode", selectedNavigationMode).apply()
                getSharedPreferences("app_ui_preferences", Context.MODE_PRIVATE).edit().putString("feature_option_mode_v2", selectedOptionMode).apply()
                recreate()
            }
            .setNegativeButton("Cancel", null).create()
        dialog.show()
        ThemePaletteManager.applyDialogGlassBlur(dialog)
    }

    private fun applySliderStyle(root: ViewGroup) {
        val style = ThemePaletteManager.getSliderStyle(this)
        val (track, thumb) = when (style) {
            SliderStyle.MATERIAL -> dpToPx(4) to dpToPx(10)
            SliderStyle.THICK -> dpToPx(9) to dpToPx(12)
            SliderStyle.SLIM -> dpToPx(2) to dpToPx(8)
        }
        for (i in 0 until root.childCount) {
            val child = root.getChildAt(i)
            if (child is Slider) {
                child.trackHeight = track
                child.thumbRadius = thumb
                child.thumbStrokeWidth = dpToPx(if (style == SliderStyle.SLIM) 1 else 2).toFloat()
            }
            if (child is ViewGroup) applySliderStyle(child)
        }
    }

    private fun styleBottomNavigation() {
        bottomNavigation.apply {
            labelVisibilityMode = com.google.android.material.bottomnavigation.LabelVisibilityMode.LABEL_VISIBILITY_LABELED
            itemIconSize = dpToPx(23)
            itemPaddingTop = dpToPx(8)
            itemPaddingBottom = dpToPx(8)
            itemActiveIndicatorColor = android.content.res.ColorStateList.valueOf(
                com.google.android.material.color.MaterialColors.getColor(this@MainActivity, com.google.android.material.R.attr.colorPrimaryContainer, 0x33FFFFFF)
            )
            elevation = dpToPx(10).toFloat()
        }
    }

    private fun buildAppSettingsCard() {
        val prefs = getSharedPreferences("app_ui_preferences", MODE_PRIVATE)
        val card = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dpToPx(16), dpToPx(16), dpToPx(16), dpToPx(16)); layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dpToPx(14) }; background = GradientDrawable().apply { setColor(com.google.android.material.color.MaterialColors.getColor(this@MainActivity, com.google.android.material.R.attr.colorSurfaceContainer, Color.DKGRAY)); cornerRadius = dpToPx(20).toFloat(); setStroke(dpToPx(1), com.google.android.material.color.MaterialColors.getColor(this@MainActivity, com.google.android.material.R.attr.colorOutlineVariant, Color.GRAY)) } }
        card.addView(TextView(this).apply { text = "App appearance & behaviour"; textSize = 16f; setTypeface(typeface, Typeface.BOLD) })
        card.addView(TextView(this).apply { text = "These controls affect this app only. Your phone's system DPI and font size are not changed."; textSize = 12f; setPadding(0, dpToPx(4), 0, dpToPx(12)) })
        card.addView(MaterialButton(this).apply { text = "Theme & accent"; setOnClickListener { showThemePaletteDialog() } }, LinearLayout.LayoutParams(-1, dpToPx(40)).apply { bottomMargin = dpToPx(6) })
        card.addView(MaterialButton(this).apply { text = "App tools & information"; setOnClickListener { showMoreToolsDialog() } }, LinearLayout.LayoutParams(-1, dpToPx(40)).apply { bottomMargin = dpToPx(12) })
        card.addView(TextView(this).apply {
            text = "Advanced controls"
            textSize = 14f
            setTypeface(typeface, Typeface.BOLD)
            setPadding(0, dpToPx(4), 0, dpToPx(2))
        })
        card.addView(TextView(this).apply {
            text = "Show Shizuku-only controls in the Display tab. Keep this off to show only features that work without Shizuku."
            textSize = 12f
            setPadding(0, 0, 0, dpToPx(4))
        })
        card.addView(MaterialSwitch(this).apply {
            text = "Show Shizuku features"
            isChecked = getSharedPreferences("ui_preferences", MODE_PRIVATE)
                .getBoolean("show_shizuku_features", false)
            setOnCheckedChangeListener { _, checked ->
                getSharedPreferences("ui_preferences", MODE_PRIVATE)
                    .edit().putBoolean("show_shizuku_features", checked).apply()
                applyShizukuTabVisibility()
            }
        }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dpToPx(10) })
        val densityLabel = TextView(this).apply { textSize = 13f }
        val densitySlider = Slider(this).apply { valueFrom = 85f; valueTo = 115f; stepSize = 1f; value = prefs.getInt("density_percent", 100).coerceIn(85, 115).toFloat() }
        val fontLabel = TextView(this).apply { textSize = 13f }
        val fontSlider = Slider(this).apply { valueFrom = 80f; valueTo = 130f; stepSize = 1f; value = prefs.getInt("font_percent", 100).coerceIn(80, 130).toFloat() }
        fun updateLabels() { densityLabel.text = "App UI size  •  " + densitySlider.value.roundToInt() + "%"; fontLabel.text = "App font size  •  " + fontSlider.value.roundToInt() + "%" }
        densitySlider.addOnChangeListener { _, _, _ -> updateLabels() }; fontSlider.addOnChangeListener { _, _, _ -> updateLabels() }; updateLabels()
        card.addView(densityLabel); card.addView(densitySlider); card.addView(fontLabel); card.addView(fontSlider)
        card.addView(MaterialButton(this).apply { text = "Apply app sizing"; setOnClickListener { prefs.edit().putInt("density_percent", densitySlider.value.roundToInt()).putInt("font_percent", fontSlider.value.roundToInt()).apply(); recreate() } }, LinearLayout.LayoutParams(-1, dpToPx(40)).apply { topMargin = dpToPx(8) })
        pageAbout.addView(card, 0)
    }

    private fun normalizeButtonSizes(root: ViewGroup) {
        for (index in 0 until root.childCount) { val child = root.getChildAt(index); if (child is MaterialButton) { child.minWidth = 0; child.minimumHeight = dpToPx(40); child.minHeight = dpToPx(40); child.insetTop = 0; child.insetBottom = 0; child.cornerRadius = dpToPx(12); child.textSize = 12f; child.setPadding(dpToPx(12), 0, dpToPx(12), 0) }; if (child is ViewGroup) normalizeButtonSizes(child) }
    }

    private fun showMoreToolsDialog() {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpToPx(20), dpToPx(8), dpToPx(20), dpToPx(4))
        }
        val previewButton = MaterialButton(this).apply {
            text = "Preview screen"
            setOnClickListener {
                (tag as? android.app.Dialog)?.dismiss()
                showPreviewDialog()
            }
        }
        val aboutButton = MaterialButton(this).apply {
            text = "About this app"
            setOnClickListener {
                (tag as? android.app.Dialog)?.dismiss()
                showAboutDialog()
            }
        }
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle("More tools")
            .setView(container)
            .setNegativeButton("Close", null)
            .create()
        previewButton.tag = dialog
        aboutButton.tag = dialog
        dialog.show()
        ThemePaletteManager.applyDialogGlassBlur(dialog)
    }

    /**
     * Build four real feature pages and move every existing settings card into exactly one page.
     * The navigation bar stays at the bottom; the scroll container only hosts the selected page.
     */
    private fun setupFeaturePages() {
        val content = findViewById<LinearLayout>(R.id.contentContainer)
        listOf(tabWithoutShizuku, tabWithShizuku).forEach { source ->
            val cards = (0 until source.childCount).map { source.getChildAt(it) }
            cards.forEach { card ->
                source.removeView(card)
                if (source === tabWithShizuku) shizukuFeatureCards.add(card)
                val destination = when {
                    card.findViewById<View>(R.id.switchDockEnabled) != null -> pageDock
                    card.findViewById<View>(R.id.switchStatusBarEnabled) != null -> pageStatusBar
                    else -> pageDisplay
                }
                destination.addView(card)
            }
            content.removeView(source)
        }

        moveContainingCard(pageDisplay, tvPermWriteSettings, pageAbout)
        moveContainingCard(pageDisplay, tvPermShizuku, pageAbout)
        moveContainingCard(content, tvSnapshot, pageAbout)
        moveContainingCard(content, layoutProfiles, pageAbout)
        moveContainingCard(content, findViewById(R.id.btnViewAppLogs), pageAbout)
        moveContainingCard(content, btnCheckOtaCard, pageAbout)

        addStatusBarPreviewCard(pageStatusBar)
        dockPreviewCard = addDockPreviewCard(pageDock)
        addDisplayPreviewCard(pageDisplay)
        listOf(pageStatusBar, pageDock, pageDisplay, pageAbout).forEach { addCommonQuickActionsDropdown(it) }
        btnThemePalette.visibility = View.GONE
        btnMoreTools.visibility = View.GONE
        btnCheckUpdate.visibility = View.GONE
        buildAppSettingsCard()
        setupFeatureOptionSelectors()
        applyShizukuTabVisibility()
        normalizeButtonSizes(findViewById(R.id.rootContainer))

        bottomNavigation.selectedItemId = R.id.nav_status_bar
        setupFeatureNavigation()
        showFeaturePage(0)
        syncStatusBarPreview()
        syncDockPreview()
        syncDisplayPreview()
    }


    private fun addCommonQuickActionsDropdown(page: LinearLayout) {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpToPx(14), dpToPx(12), dpToPx(14), dpToPx(12))
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dpToPx(12) }
            background = GradientDrawable().apply {
                setColor(com.google.android.material.color.MaterialColors.getColor(
                    this@MainActivity, com.google.android.material.R.attr.colorSurfaceContainer, Color.DKGRAY
                ))
                cornerRadius = dpToPx(18).toFloat()
                setStroke(dpToPx(1), com.google.android.material.color.MaterialColors.getColor(
                    this@MainActivity, com.google.android.material.R.attr.colorOutlineVariant, Color.GRAY
                ))
            }
        }
        card.addView(TextView(this).apply {
            text = "Quick actions"
            textSize = 14f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(com.google.android.material.color.MaterialColors.getColor(
                this@MainActivity, com.google.android.material.R.attr.colorOnSurface, Color.WHITE
            ))
            setPadding(dpToPx(2), 0, 0, dpToPx(6))
        })
        val actions = listOf("Choose an action", "Accessibility settings", "Default home app")
        val spinner = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, actions)
            setSelection(0, false)
        }
        spinner.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: android.widget.AdapterView<*>?) = Unit
            override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: View?, position: Int, id: Long) {
                when (position) {
                    1 -> runCatching { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                        .onFailure { toast("Could not open Accessibility Settings.") }
                    2 -> if (!LauncherExtrasHelper.openDefaultHomeSettings(this@MainActivity)) {
                        toast("Could not open Default Home Settings.")
                    }
                }
                if (position != 0) spinner.post { spinner.setSelection(0, false) }
            }
        }
        card.addView(spinner, LinearLayout.LayoutParams(-1, dpToPx(48)))
        page.addView(card, 0)
    }

    private fun moveContainingCard(content: LinearLayout, target: View, destination: LinearLayout) {
        var card: View = target
        while (card.parent is ViewGroup && card.parent !== content) {
            card = card.parent as View
        }
        val parent = card.parent as? ViewGroup ?: return
        if (parent === content) {
            parent.removeView(card)
            destination.addView(card)
        }
    }

    private fun newPreviewCard(page: LinearLayout, title: String, description: String): LinearLayout {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpToPx(16), dpToPx(14), dpToPx(16), dpToPx(14))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dpToPx(14) }
            background = GradientDrawable().apply {
                setColor(com.google.android.material.color.MaterialColors.getColor(
                    this@MainActivity, com.google.android.material.R.attr.colorSurfaceContainer, Color.DKGRAY
                ))
                cornerRadius = dpToPx(22).toFloat()
                setStroke(dpToPx(1), com.google.android.material.color.MaterialColors.getColor(
                    this@MainActivity, com.google.android.material.R.attr.colorOutlineVariant, Color.GRAY
                ))
            }
        }
        card.addView(TextView(this).apply {
            text = title
            textSize = 16f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(com.google.android.material.color.MaterialColors.getColor(
                this@MainActivity, com.google.android.material.R.attr.colorOnSurface, Color.WHITE
            ))
        })
        card.addView(TextView(this).apply {
            text = description
            textSize = 12f
            setPadding(0, dpToPx(4), 0, dpToPx(12))
            setTextColor(com.google.android.material.color.MaterialColors.getColor(
                this@MainActivity, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.LTGRAY
            ))
        })
        page.addView(card, 0)
        return card
    }

    private fun addStatusBarPreviewCard(page: LinearLayout) {
        val card = newPreviewCard(
            page, "Live status bar preview",
            "Style, opacity, blur, height and divider changes appear here instantly."
        )
        val stage = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(-1, dpToPx(94))
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(34, 53, 79), Color.rgb(82, 55, 89), Color.rgb(35, 78, 79))
            ).apply { cornerRadius = dpToPx(16).toFloat() }
            clipToOutline = true
        }
        val wallpaper = FrameLayout(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(38, 86, 115), Color.rgb(109, 67, 116), Color.rgb(38, 106, 101))
            )
        }
        val scrim = FrameLayout(this)
        val statusContent = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding(dpToPx(12), 0, dpToPx(12), 0)
        }
        val statusClock = TextClock(this).apply {
            format12Hour = "h:mm"
            format24Hour = "HH:mm"
            textSize = 12f
            gravity = android.view.Gravity.CENTER_VERTICAL
            setTypeface(typeface, Typeface.BOLD)
        }
        val statusIndicators = TextView(this).apply {
            textSize = 10f
            gravity = android.view.Gravity.CENTER_VERTICAL
            setTypeface(typeface, Typeface.BOLD)
            maxLines = 1
        }
        statusContent.addView(statusClock, LinearLayout.LayoutParams(0, -1, 1f))
        statusContent.addView(statusIndicators, LinearLayout.LayoutParams(-2, -1))
        val divider = View(this).apply {
            layoutParams = FrameLayout.LayoutParams(-1, dpToPx(1), android.view.Gravity.BOTTOM)
        }
        scrim.addView(statusContent, FrameLayout.LayoutParams(-1, -1))
        scrim.addView(divider)
        stage.addView(wallpaper, FrameLayout.LayoutParams(-1, -1))
        stage.addView(scrim, FrameLayout.LayoutParams(-1, dpToPx(46), android.view.Gravity.TOP))
        card.addView(stage)
        statusPreviewWallpaper = wallpaper
        statusPreviewScrim = scrim
        statusPreviewText = statusIndicators
        statusPreviewClock = statusClock
        statusPreviewIndicators = statusIndicators
        statusPreviewDivider = divider
    }

    private fun addDockPreviewCard(page: LinearLayout): View {
        val card = newPreviewCard(
            page, "Live home-screen dock preview",
            "Dock shape, tint, blur, spacing and icon layering update while you adjust the controls."
        )
        val stage = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(-1, dpToPx(94))
            clipChildren = true
            clipToPadding = true
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(25, 43, 67), Color.rgb(74, 49, 82), Color.rgb(28, 77, 76))
            ).apply { cornerRadius = dpToPx(18).toFloat() }
            clipToOutline = true
        }
        val wallpaper = FrameLayout(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(25, 87, 122), Color.rgb(117, 64, 112), Color.rgb(36, 105, 94))
            )
        }
        fun orb(size: Int, color: Int, gravity: Int, x: Int, y: Int): View =
            View(this).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(color)
                }
                layoutParams = FrameLayout.LayoutParams(dpToPx(size), dpToPx(size), gravity).apply {
                    leftMargin = dpToPx(x)
                    topMargin = dpToPx(y)
                    rightMargin = dpToPx(x)
                    bottomMargin = dpToPx(y)
                }
            }
        wallpaper.addView(orb(108, 0x8874C7FF.toInt(), android.view.Gravity.TOP or android.view.Gravity.START, 18, 18))
        wallpaper.addView(orb(132, 0x887C5AC7.toInt(), android.view.Gravity.BOTTOM or android.view.Gravity.END, 24, 10))
        wallpaper.addView(orb(70, 0x8870D8B5.toInt(), android.view.Gravity.CENTER, 20, 0))
        val topLabel = TextView(this).apply {
            text = "CURRENT HOME WALLPAPER  •  APP ICONS"
            textSize = 10f
            setTextColor(Color.WHITE)
            setPadding(dpToPx(14), dpToPx(12), dpToPx(14), 0)
        }
        val pill = View(this)
        val icons = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER
        }

        stage.addView(wallpaper, FrameLayout.LayoutParams(-1, -1))
        stage.addView(topLabel, FrameLayout.LayoutParams(-1, dpToPx(32), android.view.Gravity.TOP))
        stage.addView(pill)
        stage.addView(icons)
        card.addView(stage)
        dockPreviewWallpaper = wallpaper
        dockPreviewPill = pill
        dockPreviewIcons = icons
        dockPreviewStatus = topLabel
        refreshDockPreviewWallpaperAndIcons()
        return card
    }

    /** Uses the current system wallpaper and real installed launcher app icons.
     * Android does not expose the launcher's private dock order/positions to ordinary apps.
     */
    private fun refreshDockPreviewWallpaperAndIcons() {
        val wallpaper = dockPreviewWallpaper ?: return
        runCatching { WallpaperManager.getInstance(this).drawable }.onSuccess { drawable ->
            if (drawable != null) {
                val current = drawable.constantState?.newDrawable(resources)?.mutate() ?: drawable
                wallpaper.background = current
                statusPreviewWallpaper?.background =
                    drawable.constantState?.newDrawable(resources)?.mutate() ?: drawable
            }
        }
        updateStatusBarPreviewIndicators()
        val row = dockPreviewIcons ?: return
        row.removeAllViews()
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = runCatching { packageManager.queryIntentActivities(intent, 0) }
            .getOrDefault(emptyList())
            .filter { it.activityInfo?.packageName != packageName }
            .distinctBy { it.activityInfo?.packageName }
        val preferred = listOf(
            "com.google.android.dialer", "com.oneplus.dialer", "com.android.dialer",
            "com.google.android.apps.messaging", "com.android.messaging",
            "com.oneplus.camera", "com.android.camera", "com.google.android.apps.photos",
            "com.android.chrome"
        )
        val sorted = apps.sortedWith(
            compareBy<android.content.pm.ResolveInfo> {
                val index = preferred.indexOf(it.activityInfo?.packageName)
                if (index < 0) preferred.size else index
            }.thenBy { it.loadLabel(packageManager).toString().lowercase(Locale.ROOT) }
        ).take(5)
        sorted.forEach { info ->
            val icon = runCatching { info.loadIcon(packageManager) }.getOrNull() ?: return@forEach
            row.addView(ImageView(this).apply {
                setImageDrawable(icon)
                scaleType = ImageView.ScaleType.FIT_CENTER
                contentDescription = info.loadLabel(packageManager).toString()
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(0x22FFFFFF)
                    setStroke(dpToPx(1), 0x44FFFFFF)
                }
                setPadding(dpToPx(4), dpToPx(4), dpToPx(4), dpToPx(4))
                elevation = dpToPx(3).toFloat()
            }, LinearLayout.LayoutParams(dpToPx(38), dpToPx(38)).apply {
                marginStart = dpToPx(5)
                marginEnd = dpToPx(5)
            })
        }
    }

    /** Mirrors live device time, active network transport and battery level in the preview. */
    private fun updateStatusBarPreviewIndicators() {
        val indicators = statusPreviewIndicators ?: return
        val connectivity = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val capabilities = runCatching {
            connectivity?.getNetworkCapabilities(connectivity.activeNetwork)
        }.getOrNull()
        val networkLabel = when {
            capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true -> "Wi-Fi"
            capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true -> "Cell"
            capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true -> "Ethernet"
            else -> "Offline"
        }
        val battery = runCatching {
            registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()
        val level = battery?.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = battery?.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, 100) ?: 100
        val percent = if (level >= 0 && scale > 0) (level * 100 / scale).coerceIn(0, 100) else null
        val charging = (battery?.getIntExtra(android.os.BatteryManager.EXTRA_STATUS, -1) ?: -1) in listOf(
            android.os.BatteryManager.BATTERY_STATUS_CHARGING,
            android.os.BatteryManager.BATTERY_STATUS_FULL
        )
        indicators.text = buildString {
            append(if (networkLabel == "Wi-Fi") "◉ " else if (networkLabel == "Cell") "▮ " else "○ ")
            append(networkLabel)
            append("   ")
            append(if (charging) "⚡ " else "▰ ")
            append(percent?.let { "$it%" } ?: "—")
        }
    }

    private fun addDisplayPreviewCard(page: LinearLayout) {
        val card = newPreviewCard(
            page, "Live display & typography preview",
            "Font scale and weight update this sample as you move their sliders. DPI is shown below."
        )
        val sample = TextView(this).apply {
            text = "Aa  Bb  123\nThe quick brown fox jumps over the lazy dog"
            textSize = 18f
            setPadding(dpToPx(16), dpToPx(18), dpToPx(16), dpToPx(18))
            setTextColor(com.google.android.material.color.MaterialColors.getColor(
                this@MainActivity, com.google.android.material.R.attr.colorOnSurface, Color.WHITE
            ))
            background = GradientDrawable().apply {
                setColor(com.google.android.material.color.MaterialColors.getColor(
                    this@MainActivity, com.google.android.material.R.attr.colorSurfaceVariant, Color.DKGRAY
                ))
                cornerRadius = dpToPx(16).toFloat()
            }
        }
        val meta = TextView(this).apply {
            textSize = 11f
            setPadding(0, dpToPx(8), 0, 0)
            setTextColor(com.google.android.material.color.MaterialColors.getColor(
                this@MainActivity, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.LTGRAY
            ))
        }
        card.addView(sample)
        card.addView(meta)
        displayPreviewSample = sample
        displayPreviewMeta = meta
    }

    private fun applyPreviewBlur(view: View?, radius: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            view?.setRenderEffect(
                if (radius <= 0) null else RenderEffect.createBlurEffect(
                    (radius / 8f).coerceIn(0.5f, 18f),
                    (radius / 8f).coerceIn(0.5f, 18f),
                    Shader.TileMode.CLAMP
                )
            )
        }
    }

    private fun syncStatusBarPreview() {
        val scrim = statusPreviewScrim ?: return
        val cfg = StatusBarOverlayPrefs.load(this)
        val base = StatusBarOverlayPrefs.resolveBaseColor(this, cfg.style)
        val alpha = (cfg.opacityPercent / 90f * 255f).roundToInt().coerceIn(0, 255)
        val top = Color.argb(alpha, Color.red(base), Color.green(base), Color.blue(base))
        val bottomAlpha = (alpha * 0.78f).roundToInt()
        val bottom = Color.argb(bottomAlpha, Color.red(base), Color.green(base), Color.blue(base))
        val radius = dpToPx(cfg.bottomCornerRadiusDp).toFloat()
        scrim.background = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(top, bottom)
        ).apply {
            cornerRadii = floatArrayOf(0f, 0f, 0f, 0f, radius, radius, radius, radius)
        }
        scrim.layoutParams = (scrim.layoutParams ?: FrameLayout.LayoutParams(-1, dpToPx(46))).apply {
            height = dpToPx((46 + cfg.heightOffsetDp).coerceIn(30, 100))
        }
        statusPreviewClock?.setTextColor(
            if (cfg.style == StatusBarStyle.FROSTED_LIGHT) Color.DKGRAY else Color.WHITE
        )
        statusPreviewText?.setTextColor(
            if (cfg.style == StatusBarStyle.FROSTED_LIGHT) Color.DKGRAY else Color.WHITE
        )
        statusPreviewDivider?.apply {
            visibility = if (cfg.bottomDivider) View.VISIBLE else View.GONE
            setBackgroundColor(Color.argb(100, 255, 255, 255))
        }
        scrim.alpha = if (cfg.enabled) 1f else 0.72f
        applyPreviewBlur(statusPreviewWallpaper, cfg.blurRadius)
    }

    private fun syncDockPreview() {
        val pill = dockPreviewPill ?: return
        val cfg = LauncherDockPrefs.load(this)
        val colors = LauncherDockPrefs.resolveGradientColors(this, cfg.style, cfg.opacityPercent)
        pill.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, colors).apply {
            cornerRadius = dpToPx(cfg.cornerRadiusDp).toFloat()
            if (cfg.glassBorder) setStroke(dpToPx(1), LauncherDockPrefs.resolveBorderColor(cfg.style))
        }
        val margin = dpToPx((12 + cfg.horizontalMarginDp).coerceIn(0, 84))
        // Keep the dock preview compact like the status-bar preview while still
        // reflecting the user's configured dock size and offset proportionally.
        val height = dpToPx((cfg.heightDp * 0.5f).roundToInt().coerceIn(40, 46))
        val bottom = dpToPx(((10 + cfg.bottomOffsetDp / 3) * 0.2f).roundToInt().coerceIn(2, 9))
        pill.layoutParams = FrameLayout.LayoutParams(-1, height, android.view.Gravity.BOTTOM or android.view.Gravity.CENTER_HORIZONTAL).apply {
            leftMargin = margin
            rightMargin = margin
            bottomMargin = bottom
        }
        pill.alpha = if (cfg.enabled) 1f else 0.86f
        val icons = dockPreviewIcons
        icons?.layoutParams = FrameLayout.LayoutParams(-1, height, android.view.Gravity.BOTTOM or android.view.Gravity.CENTER_HORIZONTAL).apply {
            leftMargin = margin
            rightMargin = margin
            bottomMargin = bottom
        }
        icons?.translationZ = dpToPx(if (cfg.iconsForeground) 12 else 0).toFloat()
        pill.translationZ = dpToPx(if (cfg.iconsForeground) 2 else 6).toFloat()
        dockPreviewWallpaper?.clipToOutline = true
        dockPreviewStatus?.text = "${cfg.style.label}  •  ${cfg.blurRadius}px blur  •  ${cfg.opacityPercent}% tint"
        applyPreviewBlur(dockPreviewWallpaper, cfg.blurRadius)
    }

    private fun syncDisplayPreview() {
        val sample = displayPreviewSample ?: return
        val scale = if (::sliderFontScale.isInitialized) sliderFontScale.value / 100f else 1f
        val weight = if (::sliderFontWeight.isInitialized) sliderFontWeight.value.roundToInt() else 0
        val dpi = if (::sliderDpi.isInitialized) sliderDpi.value.roundToInt() else resources.displayMetrics.densityDpi
        sample.textSize = (18f * scale).coerceIn(12f, 34f)
        sample.typeface = Typeface.create(
            tvFontPreviewSample.typeface ?: Typeface.DEFAULT,
            if (weight > 100) Typeface.BOLD else Typeface.NORMAL
        )
        displayPreviewMeta?.text = "Preview settings  •  DPI $dpi  •  Font scale ${String.format(Locale.US, "%.2fx", scale)}  •  Weight $weight"
    }

    private fun getFeatureOptionMode(): String =
        getSharedPreferences("app_ui_preferences", Context.MODE_PRIVATE).getString("feature_option_mode_v2", "dropdown") ?: "dropdown"

    /**
     * Adds a per-setting selector presentation without replacing the original ChipGroups.
     * Existing chip click listeners and selection logic remain the single source of truth.
     */
    private fun setupFeatureOptionSelectors() {
        optionSelectors.clear()
        val groups = listOf(
            chipsDockRenderMode, chipsDockStyle, chipsStatusBarStyle,
            chipsDpi, chipsFontScale, chipsFontWeight, chipsAnimScale,
            chipsSimSlot, chipsNetworkMode
        )
        groups.forEach { group ->
            val options = (0 until group.childCount).mapNotNull { group.getChildAt(it) as? Chip }
            if (options.size < 2) return@forEach
            val parent = group.parent as? ViewGroup ?: return@forEach
            val originalIndex = parent.indexOfChild(group)
            val wrapper = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = ViewGroup.LayoutParams(-1, -2)
            }
            val selectorRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
                setPadding(dpToPx(8), dpToPx(4), dpToPx(8), dpToPx(4))
                background = GradientDrawable().apply {
                    setColor(com.google.android.material.color.MaterialColors.getColor(this@MainActivity, com.google.android.material.R.attr.colorSurfaceContainer, Color.DKGRAY))
                    cornerRadius = dpToPx(14).toFloat()
                    setStroke(dpToPx(1), com.google.android.material.color.MaterialColors.getColor(this@MainActivity, com.google.android.material.R.attr.colorOutlineVariant, Color.GRAY))
                }
                visibility = View.GONE
            }
            val spinner = Spinner(this).apply {
                adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, options.map { it.text.toString() })
                layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
            }
            val title = TextView(this).apply {
                textSize = 14f
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(com.google.android.material.color.MaterialColors.getColor(this@MainActivity, com.google.android.material.R.attr.colorOnSurface, Color.WHITE))
                layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
                maxLines = 1
            }
            fun navButton(symbol: String, description: String) = MaterialButton(this).apply {
                text = symbol
                textSize = 21f
                minWidth = dpToPx(42); minimumWidth = dpToPx(42)
                setPadding(0, 0, 0, 0)
                cornerRadius = dpToPx(12)
                contentDescription = description
            }
            val previous = navButton("‹", "Previous option")
            val next = navButton("›", "Next option")
            val checkedIndex = options.indexOfFirst { it.id == group.checkedChipId }.takeIf { it >= 0 } ?: 0
            val selector = OptionSelector(group, wrapper, selectorRow, spinner, title, previous, next, checkedIndex)
            fun choose(index: Int) {
                val safe = index.coerceIn(0, options.lastIndex)
                selector.selectedIndex = safe
                options[safe].performClick()
                title.text = options[safe].text
                previous.isEnabled = safe > 0
                next.isEnabled = safe < options.lastIndex
                if (spinner.selectedItemPosition != safe) spinner.setSelection(safe, false)
            }
            previous.setOnClickListener { choose(selector.selectedIndex - 1) }
            next.setOnClickListener { choose(selector.selectedIndex + 1) }
            selectorRow.addView(spinner)
            selectorRow.addView(title)
            selectorRow.addView(previous, LinearLayout.LayoutParams(dpToPx(42), dpToPx(42)).apply { marginStart = dpToPx(6) })
            selectorRow.addView(next, LinearLayout.LayoutParams(dpToPx(42), dpToPx(42)).apply { marginStart = dpToPx(6) })
            parent.removeView(group)
            wrapper.addView(group, LinearLayout.LayoutParams(-1, -2))
            wrapper.addView(selectorRow, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dpToPx(4) })
            parent.addView(wrapper, originalIndex, ViewGroup.LayoutParams(-1, -2))
            optionSelectors += selector
            spinner.setSelection(checkedIndex, false)
            spinner.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
                override fun onNothingSelected(parent: android.widget.AdapterView<*>?) = Unit
                override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: View?, position: Int, id: Long) {
                    if (getFeatureOptionMode() == "dropdown" && selector.selectedIndex != position) choose(position)
                }
            }
            // Initialize the displayed value without triggering a feature action.
            title.text = options[checkedIndex].text
            previous.isEnabled = checkedIndex > 0
            next.isEnabled = checkedIndex < options.lastIndex
        }
        updateFeatureOptionMode()
    }

    private fun updateFeatureOptionMode() {
        when (getFeatureOptionMode()) {
            "dropdown" -> optionSelectors.forEach { selector ->
                selector.group.visibility = View.GONE
                selector.wrapper.visibility = View.VISIBLE
                selector.selectorRow.visibility = View.VISIBLE
                selector.spinner.visibility = View.VISIBLE
                selector.title.visibility = View.GONE
                selector.previous.visibility = View.GONE
                selector.next.visibility = View.GONE
            }
            "page" -> optionSelectors.forEach { selector ->
                selector.group.visibility = View.GONE
                selector.wrapper.visibility = View.VISIBLE
                selector.selectorRow.visibility = View.VISIBLE
                selector.spinner.visibility = View.GONE
                selector.title.visibility = View.VISIBLE
                selector.previous.visibility = View.VISIBLE
                selector.next.visibility = View.VISIBLE
            }
            else -> optionSelectors.forEach { selector ->
                selector.wrapper.visibility = View.VISIBLE
                selector.selectorRow.visibility = View.GONE
                selector.group.visibility = View.VISIBLE
            }
        }
    }

    private fun getFeatureNavigationMode(): String =
        getSharedPreferences("app_ui_preferences", Context.MODE_PRIVATE).getString("feature_navigation_mode", "tabs") ?: "tabs"

    private fun setupFeatureNavigation() {
        // Restore the original bottom tabs for users who were on the old default page mode.
        val navigationPrefs = getSharedPreferences("app_ui_preferences", Context.MODE_PRIVATE)
        if (!navigationPrefs.getBoolean("feature_navigation_tabs_restored", false)) {
            if (navigationPrefs.getString("feature_navigation_mode", "page") == "page") {
                navigationPrefs.edit().putString("feature_navigation_mode", "tabs").apply()
            }
            navigationPrefs.edit().putBoolean("feature_navigation_tabs_restored", true).apply()
        }
        val host = scrollView.parent as? LinearLayout ?: return
        featureNavigationBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding(dpToPx(12), dpToPx(6), dpToPx(12), dpToPx(6))
            background = GradientDrawable().apply {
                setColor(com.google.android.material.color.MaterialColors.getColor(this@MainActivity, com.google.android.material.R.attr.colorSurfaceContainer, Color.DKGRAY))
                cornerRadius = dpToPx(18).toFloat()
                setStroke(dpToPx(1), com.google.android.material.color.MaterialColors.getColor(this@MainActivity, com.google.android.material.R.attr.colorOutlineVariant, Color.GRAY))
            }
            layoutParams = LinearLayout.LayoutParams(-1, dpToPx(58)).apply {
                leftMargin = dpToPx(16); rightMargin = dpToPx(16); topMargin = dpToPx(4); bottomMargin = dpToPx(8)
            }
        }
        featureNavigationTitle = TextView(this).apply {
            textSize = 15f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(com.google.android.material.color.MaterialColors.getColor(this@MainActivity, com.google.android.material.R.attr.colorOnSurface, Color.WHITE))
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        }
        featureNavigationSpinner = Spinner(this).apply {
            val labels = listOf("Status bar", "Dock", "Display", "About")
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, labels)
            setSelection(0, false)
            onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
                override fun onNothingSelected(parent: android.widget.AdapterView<*>?) = Unit
                override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: View?, position: Int, id: Long) {
                    if (getFeatureNavigationMode() == "dropdown") showFeaturePage(position)
                }
            }
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        }
        featurePreviousButton = MaterialButton(this).apply {
            cornerRadius = dpToPx(14)
            strokeWidth = dpToPx(1)
            strokeColor = android.content.res.ColorStateList.valueOf(com.google.android.material.color.MaterialColors.getColor(this@MainActivity, com.google.android.material.R.attr.colorOutline, Color.GRAY))
            backgroundTintList = android.content.res.ColorStateList.valueOf(com.google.android.material.color.MaterialColors.getColor(this@MainActivity, com.google.android.material.R.attr.colorSurface, Color.DKGRAY))
            setTextColor(com.google.android.material.color.MaterialColors.getColor(this@MainActivity, com.google.android.material.R.attr.colorOnSurface, Color.WHITE))
            text = "‹"
            textSize = 24f
            minWidth = dpToPx(44); minimumWidth = dpToPx(44)
            setPadding(0, 0, 0, 0)
            contentDescription = "Previous section"
            setOnClickListener { showFeaturePage((selectedFeaturePage - 1).coerceAtLeast(0)) }
        }
        featureNextButton = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = "›"
            textSize = 24f
            minWidth = dpToPx(44); minimumWidth = dpToPx(44)
            setPadding(0, 0, 0, 0)
            contentDescription = "Next section"
            setOnClickListener { showFeaturePage((selectedFeaturePage + 1).coerceAtMost(3)) }
        }
        featureNavigationBar.addView(featureNavigationTitle)
        featureNavigationBar.addView(featureNavigationSpinner)
        featureNavigationBar.addView(featurePreviousButton)
        featureNavigationBar.addView(featureNextButton)
        host.addView(featureNavigationBar, host.indexOfChild(scrollView))
        bottomNavigation.visibility = View.GONE
        updateFeatureNavigationMode()
    }

    private fun updateFeatureNavigationMode() {
        val mode = getFeatureNavigationMode()
        val tabs = mode == "tabs"
        featureNavigationBar.visibility = if (tabs) View.GONE else View.VISIBLE
        bottomNavigation.visibility = if (tabs) View.VISIBLE else View.GONE
        val dropdown = mode == "dropdown"
        featureNavigationTitle.visibility = if (dropdown) View.GONE else View.VISIBLE
        featureNavigationSpinner.visibility = if (dropdown) View.VISIBLE else View.GONE
        featurePreviousButton.visibility = if (dropdown) View.GONE else View.VISIBLE
        featureNextButton.visibility = if (dropdown) View.GONE else View.VISIBLE
        featurePreviousButton.isEnabled = selectedFeaturePage > 0
        featureNextButton.isEnabled = selectedFeaturePage < 3
        featureNavigationTitle.text = listOf("Status bar", "Dock", "Display", "About")[selectedFeaturePage]
    }

    private fun showFeaturePage(position: Int) {
        selectedFeaturePage = position.coerceIn(0, 3)
        pageStatusBar.visibility = if (selectedFeaturePage == 0) View.VISIBLE else View.GONE
        pageDock.visibility = if (selectedFeaturePage == 1) View.VISIBLE else View.GONE
        pageDisplay.visibility = if (selectedFeaturePage == 2) View.VISIBLE else View.GONE
        pageAbout.visibility = if (selectedFeaturePage == 3) View.VISIBLE else View.GONE
        if (::featureNavigationBar.isInitialized) {
            updateFeatureNavigationMode()
            if (getFeatureNavigationMode() == "dropdown" && featureNavigationSpinner.selectedItemPosition != selectedFeaturePage) {
                featureNavigationSpinner.setSelection(selectedFeaturePage, false)
            }
        }
        scrollView.smoothScrollTo(0, 0)
    }

    private fun applyShizukuTabVisibility() {
        val show = getSharedPreferences("ui_preferences", MODE_PRIVATE)
            .getBoolean("show_shizuku_features", false)
        shizukuFeatureCards.forEach { card ->
            card.visibility = if (show) View.VISIBLE else View.GONE
        }
    }

    private fun showPreviewDialog() {
        val dock = LauncherDockPrefs.load(this)
        val status = StatusBarOverlayPrefs.load(this)
        val density = resources.displayMetrics.density
        val previewRoot = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpToPx(18), dpToPx(12), dpToPx(18), dpToPx(12))
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(android.graphics.Color.rgb(24, 29, 40))
                cornerRadius = dpToPx(24).toFloat()
            }
        }
        val statusPreview = TextView(this).apply {
            text = "9:41     ● ● ●                              5G  100%"
            textSize = 11f
            setTextColor(android.graphics.Color.WHITE)
            setPadding(dpToPx(10), dpToPx(12), dpToPx(10), dpToPx(12))
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(StatusBarOverlayPrefs.resolveBaseColor(this@MainActivity, status.style))
                cornerRadius = dpToPx(12).toFloat()
            }
        }
        val wallpaperArea = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = android.view.Gravity.CENTER
            minimumHeight = dpToPx(250)
            setPadding(dpToPx(12), dpToPx(20), dpToPx(12), dpToPx(20))
            background = android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                intArrayOf(
                    android.graphics.Color.rgb(35, 53, 82),
                    android.graphics.Color.rgb(76, 49, 83),
                    android.graphics.Color.rgb(30, 65, 78)
                )
            ).apply { cornerRadius = dpToPx(18).toFloat() }
        }
        val previewLabel = TextView(this).apply {
            text = "Launcher preview\n\nYour icons and widgets appear here"
            gravity = android.view.Gravity.CENTER
            textSize = 14f
            setTextColor(android.graphics.Color.WHITE)
        }
        val dockPreview = TextView(this).apply {
            text = "●       ●       ●       ●       ●"
            gravity = android.view.Gravity.CENTER
            textSize = 18f
            setTextColor(android.graphics.Color.WHITE)
            setPadding(dpToPx(12), dpToPx(14), dpToPx(12), dpToPx(14))
            background = android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                LauncherDockPrefs.resolveGradientColors(this@MainActivity, dock.style, dock.opacityPercent)
            ).apply {
                cornerRadius = dock.cornerRadiusDp * density
                if (dock.glassBorder) setStroke(dpToPx(1), LauncherDockPrefs.resolveBorderColor(dock.style))
            }
        }
        wallpaperArea.addView(previewLabel, LinearLayout.LayoutParams(-1, 0, 1f))
        wallpaperArea.addView(dockPreview, LinearLayout.LayoutParams(-1, dpToPx(dock.heightDp.coerceIn(44, 110))))
        val details = TextView(this).apply {
            text = "Dock: ${dock.style.label} • ${dock.heightDp}dp • ${dock.opacityPercent}% opacity\n" +
                "Status bar: ${status.style.label} • ${status.heightOffsetDp}dp offset\n" +
                "DPI: ${resources.displayMetrics.densityDpi} • sw${resources.configuration.smallestScreenWidthDp}dp"
            textSize = 12f
            setTextColor(android.graphics.Color.WHITE)
            setPadding(0, dpToPx(14), 0, 0)
        }
        previewRoot.addView(statusPreview)
        previewRoot.addView(wallpaperArea, LinearLayout.LayoutParams(-1, dpToPx(330)).apply {
            topMargin = dpToPx(10)
        })
        previewRoot.addView(details)
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle("Live settings preview")
            .setView(ScrollView(this).apply { addView(previewRoot) })
            .setPositiveButton("Done", null)
            .create()
        dialog.show()
        ThemePaletteManager.applyDialogGlassBlur(dialog)
    }

    private fun showAboutDialog() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpToPx(20), dpToPx(8), dpToPx(20), dpToPx(8))
        }
        fun addAboutCard(title: String, body: String) {
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dpToPx(16), dpToPx(14), dpToPx(16), dpToPx(14))
                background = android.graphics.drawable.GradientDrawable().apply {
                    setColor(com.google.android.material.color.MaterialColors.getColor(this@MainActivity, com.google.android.material.R.attr.colorSurfaceContainer, android.graphics.Color.DKGRAY))
                    cornerRadius = dpToPx(18).toFloat()
                    setStroke(dpToPx(1), com.google.android.material.color.MaterialColors.getColor(this@MainActivity, com.google.android.material.R.attr.colorOutlineVariant, android.graphics.Color.GRAY))
                }
            }
            card.addView(TextView(this).apply {
                text = title
                textSize = 15f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setTextColor(com.google.android.material.color.MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurface, android.graphics.Color.WHITE))
            })
            card.addView(TextView(this).apply {
                text = body
                textSize = 13f
                setPadding(0, dpToPx(6), 0, 0)
                setTextColor(com.google.android.material.color.MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurfaceVariant, android.graphics.Color.LTGRAY))
            })
            root.addView(card, LinearLayout.LayoutParams(-1, -2).apply {
                bottomMargin = dpToPx(10)
            })
        }
        root.addView(TextView(this).apply {
            text = "ColorOS Display & Font Tuner"
            textSize = 21f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(com.google.android.material.color.MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurface, android.graphics.Color.WHITE))
            gravity = android.view.Gravity.CENTER
            setPadding(0, dpToPx(10), 0, dpToPx(4))
        })
        root.addView(TextView(this).apply {
            text = "Version ${BuildConfig.VERSION_NAME} • Non-root display customization"
            textSize = 12f
            gravity = android.view.Gravity.CENTER
            setTextColor(com.google.android.material.color.MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurfaceVariant, android.graphics.Color.LTGRAY))
            setPadding(0, 0, 0, dpToPx(14))
        })
        addAboutCard("About", "Tune display density (DPI), font scale, font weight, animation speed, launcher dock glass and status-bar appearance from one place.")
        addAboutCard("What's included", "DPI checker and editor • Live dock preview • ColorOS / Liquid Glass themes • Optional Shizuku tools • Safe DPI reset.")
        addAboutCard("Credits", "Created by Saurav Sonkar. Inspired by the visual design and theme presentation in UltraMx Player.")
        addAboutCard("Build information", "Application ID: ${BuildConfig.APPLICATION_ID}\nVersion code: ${BuildConfig.VERSION_CODE}\nAndroid API: ${Build.VERSION.SDK_INT}")
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle("About")
            .setView(ScrollView(this).apply { addView(root) })
            .setPositiveButton("Close", null)
            .create()
        dialog.show()
        ThemePaletteManager.applyDialogGlassBlur(dialog)
    }

    private fun checkOtaSilently() {
        OtaUpdateManager.checkForUpdate { result ->
            result.onSuccess { info ->
                if (info != null) {
                    btnCheckUpdate.text = "v${info.versionName}!"
                    tvOtaStatus.text =
                        "Update available: v${info.versionName} (Installed: v${BuildConfig.VERSION_NAME})"
                }
            }
        }
    }

    private fun checkOtaInteractive() {
        tvOtaStatus.text = "Checking GitHub Releases..."
        OtaUpdateManager.checkForUpdate { result ->
            result.onSuccess { info ->
                if (info == null) {
                    tvOtaStatus.text =
                        "Up to date: v${BuildConfig.VERSION_NAME} (code ${BuildConfig.VERSION_CODE})"
                    toast("You are on the latest version (v${BuildConfig.VERSION_NAME}).")
                } else {
                    btnCheckUpdate.text = "v${info.versionName}!"
                    tvOtaStatus.text =
                        "Update available: v${info.versionName} (Installed: v${BuildConfig.VERSION_NAME})"
                    showOtaUpdateDialog(info)
                }
            }.onFailure { err ->
                tvOtaStatus.text = "Update check failed: ${err.message}"
                toast("OTA check failed: ${err.message}")
            }
        }
    }

    private fun showLatestChangelogDialog() {
        tvOtaStatus.text = "Fetching changelog..."
        OtaUpdateManager.fetchLatestReleaseInfo { result ->
            result.onSuccess { info ->
                tvOtaStatus.text =
                    "Latest: v${info.versionName} | Installed: v${BuildConfig.VERSION_NAME}"
                val isNewer = info.versionCode > BuildConfig.VERSION_CODE
                val builder = MaterialAlertDialogBuilder(this)
                    .setTitle("Changelog • v${info.versionName}")
                    .setMessage(info.changelog)
                    .setNegativeButton("Close", null)
                if (isNewer) {
                    builder.setPositiveButton("Download & Install") { _, _ ->
                        startOtaDownload(info)
                    }
                }
                val dialog = builder.create()
                dialog.show()
                ThemePaletteManager.applyDialogGlassBlur(dialog)
            }.onFailure { err ->
                tvOtaStatus.text = "Installed: v${BuildConfig.VERSION_NAME}"
                toast("Could not load changelog: ${err.message}")
            }
        }
    }

    private fun showOtaUpdateDialog(info: OtaReleaseInfo) {
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle("OTA Update Available • v${info.versionName}")
            .setMessage(
                "Installed: v${BuildConfig.VERSION_NAME}\n" +
                    "Latest: v${info.versionName}\n\n" +
                    "Changelog:\n${info.changelog}"
            )
            .setPositiveButton("Download & Install") { _, _ ->
                startOtaDownload(info)
            }
            .setNegativeButton("Later", null)
            .create()
        dialog.show()
        ThemePaletteManager.applyDialogGlassBlur(dialog)
    }

    private fun startOtaDownload(info: OtaReleaseInfo) {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpToPx(22), dpToPx(16), dpToPx(22), dpToPx(12))
        }
        val statusText = TextView(this).apply {
            text = "Connecting to GitHub..."
            textSize = 12f
        }
        val progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            isIndeterminate = false
            max = 100
            progress = 0
            val track = GradientDrawable().apply { setColor(com.google.android.material.color.MaterialColors.getColor(this@MainActivity, com.google.android.material.R.attr.colorSurfaceVariant, 0x44777777)); cornerRadius = dpToPx(5).toFloat() }
            val fill = GradientDrawable().apply { setColor(com.google.android.material.color.MaterialColors.getColor(this@MainActivity, com.google.android.material.R.attr.colorPrimary, Color.WHITE)); cornerRadius = dpToPx(5).toFloat() }
            progressDrawable = android.graphics.drawable.LayerDrawable(arrayOf(track, android.graphics.drawable.ClipDrawable(fill, android.view.Gravity.START, android.graphics.drawable.ClipDrawable.HORIZONTAL))).apply { setId(0, android.R.id.background); setId(1, android.R.id.progress) }
        }
        box.addView(statusText)
        val progressBarHeight = if (ThemePaletteManager.getProgressBarStyle(this) == ProgressBarStyle.THICK) 16 else 8
        val progressCornerRadius = dpToPx(if (progressBarHeight > 8) 8 else 5).toFloat()
        (progressBar.progressDrawable as? android.graphics.drawable.LayerDrawable)?.let { drawable ->
            (drawable.getDrawable(0) as? GradientDrawable)?.cornerRadius = progressCornerRadius
            (drawable.getDrawable(1) as? android.graphics.drawable.ClipDrawable)?.drawable?.let { fill ->
                (fill as? GradientDrawable)?.cornerRadius = progressCornerRadius
            }
        }
        box.addView(progressBar, LinearLayout.LayoutParams(-1, dpToPx(progressBarHeight)).apply { topMargin = dpToPx(12) })

        val progressDialog = MaterialAlertDialogBuilder(this)
            .setTitle("Downloading v${info.versionName}")
            .setView(box)
            .setCancelable(false)
            .create()
        progressDialog.show()
        ThemePaletteManager.applyDialogGlassBlur(progressDialog)

        OtaUpdateManager.downloadApk(
            context = this,
            apkUrl = info.apkUrl,
            expectedSha256 = info.sha256,
            onProgress = { pct, down, total ->
                if (pct >= 0) {
                    progressBar.isIndeterminate = false
                    progressBar.progress = pct
                    val downMb = down / (1024f * 1024f)
                    val totalMb = total / (1024f * 1024f)
                    statusText.text = String.format(Locale.US, "%d%% (%.2f / %.2f MB)", pct, downMb, totalMb)
                } else {
                    progressBar.isIndeterminate = true
                    statusText.text = String.format(Locale.US, "Downloaded %.2f MB...", down / (1024f * 1024f))
                }
            },
            onComplete = { result ->
                if (progressDialog.isShowing) progressDialog.dismiss()
                result.onSuccess { apkFile ->
                    promptInstallDownloadedApk(apkFile, info.versionName)
                }.onFailure { err ->
                    toast("Download failed: ${err.message}")
                }
            }
        )
    }

    private fun promptInstallDownloadedApk(apkFile: File, versionName: String) {
        val service = shellService
        if (service != null) {
            val dialog = MaterialAlertDialogBuilder(this)
                .setTitle("Ready to Install v$versionName")
                .setMessage("Choose how to install the downloaded OTA update:")
                .setPositiveButton("Shizuku 1-Tap Install") { _, _ ->
                    toast("Installing v$versionName via Shizuku...")
                    OtaUpdateManager.installViaShizuku(apkFile, service) { res ->
                        res.onSuccess { toast("Updated to v$versionName.") }
                            .onFailure { err ->
                                toast("Shizuku install failed (${err.message}); opening system installer...")
                                launchPackageInstallerWithPermissionCheck(apkFile)
                            }
                    }
                }
                .setNeutralButton("System Installer") { _, _ ->
                    launchPackageInstallerWithPermissionCheck(apkFile)
                }
                .setNegativeButton("Cancel", null)
                .create()
            dialog.show()
            ThemePaletteManager.applyDialogGlassBlur(dialog)
        } else {
            launchPackageInstallerWithPermissionCheck(apkFile)
        }
    }

    private fun launchPackageInstallerWithPermissionCheck(apkFile: File) {
        if (!OtaUpdateManager.canRequestPackageInstalls(this)) {
            pendingOtaApkFile = apkFile
            val dialog = MaterialAlertDialogBuilder(this)
                .setTitle("Allow App Installs")
                .setMessage("Enable 'Install unknown apps' for this app so OTA updates can install automatically.")
                .setPositiveButton("Open Settings") { _, _ ->
                    unknownAppsLauncher.launch(OtaUpdateManager.buildInstallUnknownAppsIntent(this))
                }
                .setNegativeButton("Cancel", null)
                .create()
            dialog.show()
            ThemePaletteManager.applyDialogGlassBlur(dialog)
            return
        }
        OtaUpdateManager.installViaPackageInstallerSession(this, apkFile) { msg ->
            toast(msg)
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

        syncDockOverlayUi()
        syncStatusBarOverlayUi()
        syncAnimationScaleUi()
        StatusBarOverlayService.refreshIfRunning()
        refreshStatusUi()
    }

    private fun syncDockOverlayUi() {
        val cfg = LauncherDockPrefs.load(this)
        suppressDockEvents = true
        try {
            switchDockEnabled.isChecked = cfg.enabled

            val snappedOpacity = ((cfg.opacityPercent / 2f).roundToInt() * 2).coerceIn(0, 90)
            sliderDockOpacity.value = snappedOpacity.toFloat()
            tvDockOpacity.text = "Dock Tint Opacity: $snappedOpacity%"

            val snappedBlur = ((cfg.blurRadius / 2f).roundToInt() * 2).coerceIn(0, 150)
            sliderDockBlur.value = snappedBlur.toFloat()
            tvDockBlur.text = "Dock Glass Blur (ColorOS 17): $snappedBlur px (Android 12+)"

            val snappedHeight = ((cfg.heightDp / 2f).roundToInt() * 2).coerceIn(20, 250)
            sliderDockHeight.value = snappedHeight.toFloat()
            tvDockHeight.text = "Dock Pill Height: $snappedHeight dp"

            val snappedOffset = ((cfg.bottomOffsetDp / 2f).roundToInt() * 2).coerceIn(-250, 250)
            sliderDockBottomOffset.value = snappedOffset.toFloat()
            val sign = if (snappedOffset > 0) "+" else ""
            tvDockBottomOffset.text = "Bottom Offset (-250 to +250 dp): ${sign}${snappedOffset} dp"

            val snappedMargin = ((cfg.horizontalMarginDp / 2f).roundToInt() * 2).coerceIn(-40, 250)
            sliderDockMargin.value = snappedMargin.toFloat()
            tvDockMargin.text = "Side Margin (-40 to +250 dp): $snappedMargin dp"

            val snappedCorner = ((cfg.cornerRadiusDp / 2f).roundToInt() * 2).coerceIn(0, 100)
            sliderDockCornerRadius.value = snappedCorner.toFloat()
            tvDockCornerRadius.text = "Corner Radius: $snappedCorner dp"

            switchDockBorder.isChecked = cfg.glassBorder
            switchDockHomeOnly.isChecked = cfg.homeScreenOnly
            switchDockIconsForeground.isChecked = cfg.iconsForeground
            switchDockHideInAppDrawer.isChecked = cfg.hideInAppDrawer
            switchDockAutoHideLandscape.isChecked = cfg.autoHideLandscape

            for (i in 0 until chipsDockRenderMode.childCount) {
                val chip = chipsDockRenderMode.getChildAt(i) as? Chip ?: continue
                if (chip.tag == cfg.renderMode.id) {
                    chipsDockRenderMode.check(chip.id)
                    break
                }
            }

            for (i in 0 until chipsDockStyle.childCount) {
                val chip = chipsDockStyle.getChildAt(i) as? Chip ?: continue
                if (chip.tag == cfg.style.id) {
                    chipsDockStyle.check(chip.id)
                    break
                }
            }
        } finally {
            suppressDockEvents = false
        }
        syncDockPreview()
    }

    private fun syncAnimationScaleUi() {
        val anim = LauncherExtrasHelper.readAnimationScales(this)
        val pct = (((anim.transitionScale * 100f) / 5f).roundToInt() * 5).coerceIn(0, 150)
        sliderAnimScale.value = pct.toFloat()
        tvAnimScaleStatus.text = String.format(
            Locale.US,
            "Win: %.2fx | Trans: %.2fx | Anim: %.2fx",
            anim.windowScale,
            anim.transitionScale,
            anim.animatorScale
        )
    }

    private fun syncStatusBarOverlayUi() {
        val cfg = StatusBarOverlayPrefs.load(this)
        suppressStatusBarEvents = true
        try {
            switchStatusBarEnabled.isChecked = cfg.enabled
            val snappedOpacity = ((cfg.opacityPercent / 2f).roundToInt() * 2).coerceIn(0, 90)
            sliderStatusBarOpacity.value = snappedOpacity.toFloat()
            tvStatusBarOpacity.text = "Scrim Opacity: $snappedOpacity%"

            val snappedBlur = ((cfg.blurRadius / 2f).roundToInt() * 2).coerceIn(0, 150)
            sliderStatusBarBlur.value = snappedBlur.toFloat()
            tvStatusBarBlur.text = "Glass Blur Behind: $snappedBlur px (Android 12+)"

            val offset = ((cfg.heightOffsetDp / 2f).roundToInt() * 2).coerceIn(-24, 250)
            sliderStatusBarHeightOffset.value = offset.toFloat()
            val sign = if (offset > 0) "+" else ""
            tvStatusBarHeightOffset.text = "Height Offset: ${sign}${offset} dp"

            val snappedCorner = ((cfg.bottomCornerRadiusDp / 2f).roundToInt() * 2).coerceIn(0, 48)
            sliderStatusBarCornerRadius.value = snappedCorner.toFloat()
            tvStatusBarCornerRadius.text = "Bottom Corner Radius: $snappedCorner dp"

            switchStatusBarDivider.isChecked = cfg.bottomDivider
            switchStatusBarAutoHide.isChecked = cfg.autoHideFullscreen || cfg.autoHideLandscape

            for (i in 0 until chipsStatusBarStyle.childCount) {
                val chip = chipsStatusBarStyle.getChildAt(i) as? Chip ?: continue
                if (chip.tag == cfg.style.id) {
                    chipsStatusBarStyle.check(chip.id)
                    break
                }
            }
        } finally {
            suppressStatusBarEvents = false
        }
        syncStatusBarPreview()
    }

    private fun refreshStatusUi() {
        val snap = DisplayTunerHelper.readSnapshot(this)
        lastSnapshot = snap

        tvSnapshot.text = buildString {
            val dm = resources.displayMetrics
            val widthDp = (snap.widthPx / dm.density).roundToInt()
            val heightDp = (snap.heightPx / dm.density).roundToInt()
            appendLine("Resolution       ${snap.widthPx} × ${snap.heightPx} px")
            appendLine("Current density  ${snap.currentDpi} DPI • ${String.format(Locale.US, "%.2f", dm.density)}x")
            appendLine("Screen size      ${widthDp} × ${heightDp} dp")
            appendLine("Smallest width   sw${snap.smallestWidthDp}dp")
            appendLine("Font scale       ${String.format(Locale.US, "%.2fx", snap.fontScale)}")
            append("Font weight      ${snap.fontWeightAdjustment}")
        }

        tvPermWriteSettings.text = if (snap.canWriteSettings) {
            "• Modify system settings (Font Size): GRANTED"
        } else {
            "• Modify system settings (Font Size): NOT GRANTED"
        }

        val accEnabled = StatusBarOverlayPrefs.isAccessibilityEnabled(this)
        val sbEnabled = StatusBarOverlayPrefs.load(this).enabled
        val dockCfg = LauncherDockPrefs.load(this)
        val dockEnabled = dockCfg.enabled
        val hasCustomWp = WallpaperBlurRenderer.hasCustomWallpaper(this)
        val wpActive = DockWallpaperService.isActive()
        val launcherSummary = LauncherExtrasHelper.getLauncherDisplaySummary(this)

        tvDockOverlayState.text = buildString {
            append("• Dock (")
            append(if (dockCfg.renderMode == DockRenderMode.WALLPAPER) "Live Wallpaper" else "Overlay")
            append("): ")
            append(
                when {
                    !dockEnabled -> "OFF"
                    dockCfg.renderMode == DockRenderMode.WALLPAPER && wpActive -> "ACTIVE (Behind Real Icons)"
                    dockCfg.renderMode == DockRenderMode.WALLPAPER -> "ENABLED (tap Set Wallpaper)"
                    !accEnabled -> "WAITING FOR ACCESSIBILITY"
                    StatusBarOverlayService.isRunning() -> "ACTIVE (Home Screen)"
                    else -> "ENABLED (connecting...)"
                }
            )
            append("\n• Home: $launcherSummary")
        }

        tvDockWallpaperStatus.text = buildString {
            append("Photo: ")
            append(if (hasCustomWp) "Custom saved" else "Ambient fallback (tap Pick Photo)")
            append(" | Live Wallpaper: ")
            append(if (wpActive) "ACTIVE (Behind Icons)" else "Not active (tap Set Wallpaper)")
        }

        tvStatusBarOverlayState.text = buildString {
            append("• Accessibility Service: ")
            append(if (accEnabled) "ENABLED" else "NOT ENABLED")
            append(" | Overlay: ")
            append(
                when {
                    !accEnabled -> "WAITING FOR ACCESSIBILITY"
                    sbEnabled && StatusBarOverlayService.isRunning() -> "ACTIVE"
                    sbEnabled -> "ENABLED (connecting...)"
                    else -> "OFF"
                }
            )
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

        refreshNetworkStatus()
    }

    private fun selectedSimSlot(): Int =
        if (chipsSimSlot.checkedChipId == R.id.chipSim2) 1 else 0

    private fun refreshNetworkStatus() {
        val service = shellService
        val carriers = NetworkModeHelper.readCarrierNames(service)
        chipSim1.text = "SIM 1 (${carriers[0]})"
        chipSim2.text = "SIM 2 (${carriers[1]})"

        if (service == null) {
            tvNetworkStatus.text = "SIM 1: ${carriers[0]} | SIM 2: ${carriers[1]}\nConnect Shizuku to read/switch 3G/4G/5G."
            return
        }

        val slot = selectedSimSlot()
        NetworkModeHelper.getCurrentBitmask(slot, service)
            .onSuccess { mask ->
                val matched = NetworkForceMode.fromBitmask(mask)
                val modeLabel = matched?.label ?: "Custom"
                tvNetworkStatus.text = "SIM ${slot + 1} (${carriers[slot]}): $modeLabel\nBitmask: $mask"
                if (matched != null) {
                    selectedNetworkMode = matched
                    for (i in 0 until chipsNetworkMode.childCount) {
                        val chip = chipsNetworkMode.getChildAt(i) as? Chip ?: continue
                        if (chip.tag == matched.id) {
                            chipsNetworkMode.check(chip.id)
                            break
                        }
                    }
                }
            }
            .onFailure { err ->
                tvNetworkStatus.text = "SIM ${slot + 1} (${carriers[slot]})\nRead failed: ${err.message}"
            }
    }

    private fun applyNetworkModeNow(slot: Int, mode: NetworkForceMode) {
        NetworkModeHelper.setNetworkMode(this, slot, mode, shellService)
            .onSuccess {
                toast("SIM ${slot + 1}: Set ${mode.label}")
                refreshNetworkStatus()
            }
            .onFailure { err ->
                toast(err.message ?: "Failed to switch network mode.")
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
        syncDisplayPreview()
    }

    private fun updateFontScaleLabel(percent: Int) {
        val scale = percent / 100f
        tvFontScaleValue.text = String.format(Locale.US, "Scale: %.2fx (%d%%)", scale, percent)
        tvFontPreviewSample.textSize = 16f * scale
        syncDisplayPreview()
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
        syncDisplayPreview()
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
        val dialog = MaterialAlertDialogBuilder(this)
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
        ThemePaletteManager.applyDialogGlassBlur(dialog)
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
        val dialog = MaterialAlertDialogBuilder(this)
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
            .create()
        dialog.show()
        ThemePaletteManager.applyDialogGlassBlur(dialog)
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

    private inline fun updateDockConfig(transform: (LauncherDockConfig) -> LauncherDockConfig) {
        LauncherDockPrefs.save(this, transform(LauncherDockPrefs.load(this)))
        syncDockPreview()
    }

    private fun confirmMasterReset() {
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle("Master Reset All Changes?")
            .setMessage(
                "This will revert:\n" +
                    "• Font Size → 1.00x\n" +
                    "• Font Weight → 0 (Default)\n" +
                    "• Display DPI → Stock\n" +
                    "• Home Blur Dock → Off & Default\n" +
                    "• Status Bar Background → Off & Default\n" +
                    "• Launcher Animation Speed → 1.00x\n" +
                    "• Network Mode → Auto (if Shizuku connected)\n" +
                    "• Preview Font → System Default"
            )
            .setPositiveButton("Reset All") { _, _ ->
                resetPreviewFont()
                LauncherDockPrefs.reset(this)
                StatusBarOverlayPrefs.reset(this)
                val animNote = if (shellService != null || DisplayTunerHelper.hasWriteSecureSettings(this)) {
                    LauncherExtrasHelper.applyAnimationScale(this, 1.0f, shellService).fold(
                        onSuccess = { "Animation Speed: Reset to 1.00x" },
                        onFailure = { "Animation Speed: Skipped (${it.message})" }
                    )
                } else {
                    "Animation Speed: Skipped (Shizuku not connected)"
                }
                val netNote = if (shellService != null) {
                    NetworkModeHelper.resetBothSlotsIfPossible(this, shellService).fold(
                        onSuccess = { "Network Mode: Reset to Auto" },
                        onFailure = { "Network Mode: Skipped (${it.message})" }
                    )
                } else {
                    "Network Mode: Skipped (Shizuku not connected)"
                }
                val report = DisplayTunerHelper.resetAll(this, shellService) +
                    listOf(
                        "Home Blur Dock: Off & Default",
                        "Status Bar Background: Off & Default",
                        animNote,
                        netNote,
                        "Preview Font: Reset to System Default"
                    )
                syncUiFromSystem()
                val resultDialog = MaterialAlertDialogBuilder(this)
                    .setTitle("Master Reset Result")
                    .setMessage(report.joinToString("\n• ", prefix = "• "))
                    .setPositiveButton("OK", null)
                    .create()
                resultDialog.show()
                ThemePaletteManager.applyDialogGlassBlur(resultDialog)
            }
            .setNegativeButton("Cancel", null)
            .create()
        dialog.show()
        ThemePaletteManager.applyDialogGlassBlur(dialog)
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

        showDiagnosticsDialog("ColorOS 17 Keys", "ColorOS Keys", report)
    }

    private fun inspectLauncherSettings() {
        LauncherExtrasHelper.inspectLauncherDiagnostics(this, shellService)
            .onSuccess { report ->
                showDiagnosticsDialog("ColorOS 17 Launcher Keys", "Launcher Keys", report)
            }
            .onFailure { err ->
                toast(err.message ?: "Connect & authorize Shizuku first.")
            }
    }

    private fun showDiagnosticsDialog(title: String, clipLabel: String, report: String) {
        val tv = TextView(this).apply {
            text = report
            typeface = Typeface.MONOSPACE
            textSize = 11.5f
            setTextIsSelectable(true)
            setPadding(dpToPx(20), dpToPx(12), dpToPx(20), dpToPx(8))
        }
        val scroll = ScrollView(this).apply { addView(tv) }
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(title)
            .setView(scroll)
            .setPositiveButton("Copy") { _, _ ->
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText(clipLabel, report))
                toast("Copied to clipboard.")
            }
            .setNeutralButton("Save .txt") { _, _ ->
                val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                saveLogLauncher.launch("coloros_tuner_log_$stamp.txt")
            }
            .setNegativeButton("Close", null)
            .create()
        dialog.show()
        ThemePaletteManager.applyDialogGlassBlur(dialog)
    }

    private fun saveLogsToUri(uri: Uri) {
        val report = AppLogger.buildFullReport(this)
        runCatching {
            contentResolver.openOutputStream(uri)?.use { out ->
                out.write(report.toByteArray(Charsets.UTF_8))
            } ?: error("Cannot open output stream.")
        }.onSuccess {
            toast("Saved diagnostic log file.")
        }.onFailure { err ->
            toast("Failed to save log: ${err.message}")
        }
    }

    private fun shareLogsFile() {
        val report = AppLogger.buildFullReport(this)
        runCatching {
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val outFile = File(cacheDir, "coloros_tuner_log_$stamp.txt")
            outFile.writeText(report, Charsets.UTF_8)
            val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", outFile)
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "ColorOS Display Tuner Diagnostic Log")
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(shareIntent, "Share Diagnostic Logs"))
        }.onFailure { err ->
            toast("Could not share logs: ${err.message}")
        }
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
