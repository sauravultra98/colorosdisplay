package com.sauravultra.displaytuner

import android.Manifest
import android.app.WallpaperManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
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
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.TextClock
import android.widget.TextView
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
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.slider.Slider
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
    private var featureNavigationDropdown: ThemeEngine.ThemedDropdownHandle? = null
    private lateinit var featurePreviousButton: MaterialButton
    private lateinit var featureNextButton: MaterialButton
    private var selectedFeaturePage: Int = 0
    private data class OptionSelector(
        val group: ChipGroup,
        val options: List<Chip>,
        val wrapper: LinearLayout,
        val selectorRow: LinearLayout,
        val dropdown: ThemeEngine.ThemedDropdownHandle,
        val title: TextView,
        val previous: MaterialButton,
        val next: MaterialButton,
        var selectedIndex: Int
    )
    private val optionSelectors = mutableListOf<OptionSelector>()
    private val quickActionDropdowns = mutableListOf<ThemeEngine.ThemedDropdownHandle>()
    private val themedCards = mutableListOf<View>()
    private val themedInnerBoxes = mutableListOf<View>()
    private lateinit var livePreviewHost: FrameLayout
    private var livePreviewExpanded: Boolean = true
    private lateinit var scrollView: NestedScrollView
    private lateinit var tabWithoutShizuku: LinearLayout
    private lateinit var tabWithShizuku: LinearLayout
    private lateinit var pageStatusBar: LinearLayout
    private lateinit var pageDock: LinearLayout
    private lateinit var pageDisplay: LinearLayout
    private lateinit var pageGestures: LinearLayout
    private lateinit var pageAbout: LinearLayout
    private lateinit var gestureTabController: GestureTabController
    private lateinit var btnMasterReset: MaterialButton

    private var dockPreviewCard: View? = null
    private var statusPreviewCard: View? = null
    private var displayPreviewCard: View? = null
    private var statusPreviewStage: FrameLayout? = null
    private var dockPreviewStage: FrameLayout? = null
    private var dockPreviewWallpaper: ImageView? = null
    private var dockPreviewBlurClip: FrameLayout? = null
    private var dockPreviewBlurImage: ImageView? = null
    private var dockPreviewPill: View? = null
    private var dockPreviewIcons: LinearLayout? = null
    private var dockPreviewStatus: TextView? = null
    private var statusPreviewWallpaper: ImageView? = null
    private var statusPreviewBlurClip: FrameLayout? = null
    private var statusPreviewBlurImage: ImageView? = null
    private var statusPreviewScrim: FrameLayout? = null
    private var statusPreviewTint: View? = null
    private var statusPreviewText: TextView? = null
    private var statusPreviewClock: TextClock? = null
    private var statusPreviewIndicators: TextView? = null
    private var statusPreviewDivider: View? = null
    private var statusPreviewBadge: TextView? = null
    private var displayPreviewSample: TextView? = null
    private var displayPreviewMeta: TextView? = null
    private var cachedPreviewWallpaper: Bitmap? = null
    private var cachedDockBlurBitmap: Bitmap? = null
    private var cachedDockBlurRadius: Int = -1
    private var cachedStatusBlurBitmap: Bitmap? = null
    private var cachedStatusBlurRadius: Int = -1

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
    private lateinit var tvDockBorderOpacity: TextView
    private lateinit var sliderDockBorderOpacity: Slider
    private lateinit var tvDockBorderWidth: TextView
    private lateinit var sliderDockBorderWidth: Slider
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
    private lateinit var switchStatusBarRim: MaterialSwitch
    private lateinit var tvStatusBarRimOpacity: TextView
    private lateinit var sliderStatusBarRimOpacity: Slider
    private lateinit var tvStatusBarRimWidth: TextView
    private lateinit var sliderStatusBarRimWidth: Slider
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
            // SurfaceFlinger forgets the colour matrix on reboot: put the saved look back.
            val savedColor = DisplayColorHelper.load(this@MainActivity)
            if (!savedColor.isNeutral) Thread { DisplayColorHelper.apply(shellService, savedColor) }.start()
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

    private var onBlurWallpaperPicked: ((Uri) -> Unit)? = null
    private val blurWallpaperPicker =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            if (uri != null) onBlurWallpaperPicked?.invoke(uri)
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
                        invalidatePreviewBitmaps()
                        refreshDockPreviewWallpaperAndIcons()
                        syncDockPreview()
                        syncStatusBarPreview()
                        refreshStatusUi()
                        if (applyLiveWallpaperAfterPick) {
                            applyLiveWallpaperAfterPick = false
                            launchDockLiveWallpaperPicker()
                        } else {
                            val msg = if (isDockLiveWallpaperActive()) {
                                "Wallpaper updated behind your dock."
                            } else {
                                "Photo saved. Turn on 'Dock behind icons' to draw the dock behind your real icons."
                            }
                            toast(msg)
                        }
                    }
                    .onFailure { err ->
                        applyLiveWallpaperAfterPick = false
                        toast("Failed to load wallpaper photo: ${err.message}")
                    }
            } else {
                applyLiveWallpaperAfterPick = false
            }
        }

    private var applyLiveWallpaperAfterPick = false

    private val liveWallpaperLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            syncDockOverlayUi()
            if (isDockLiveWallpaperActive()) {
                toast("Dock is now drawn behind your icons.")
            }
            invalidatePreviewBitmaps()
            refreshDockPreviewWallpaperAndIcons()
            syncDockPreview()
            syncStatusBarPreview()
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

        setupInsets()
        bindViews()
        setupPresets()
        setupListeners()
        setupFeaturePages()
        applyFullAppTheme()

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
        if (::switchDockIconsForeground.isInitialized) syncDockOverlayUi()
        refreshDockPreviewWallpaperAndIcons()
        syncDockPreview()
        syncStatusBarPreview()
        refreshStatusUi()
    }

    override fun onDestroy() {
        Shizuku.removeRequestPermissionResultListener(shizukuPermissionListener)
        Shizuku.removeBinderReceivedListener(binderReceivedListener)
        Shizuku.removeBinderDeadListener(binderDeadListener)
        if (shizukuBound) {
            runCatching { Shizuku.unbindUserService(userServiceArgs, serviceConnection, true) }
        }
        invalidatePreviewBitmaps()
        super.onDestroy()
    }

    private fun setupInsets() {
        val headerBar = findViewById<LinearLayout>(R.id.headerBar)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.rootContainer)) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            headerBar.updatePadding(top = bars.top + dpToPx(10))
            applyHeaderTheme(ThemeEngine.resolvePalette(this))
            navBarInsetPx = bars.bottom
            layoutBottomBar()
            insets
        }
        // Stop BottomNavigationView from adding its own inset padding on top of ours.
        ViewCompat.setOnApplyWindowInsetsListener(findViewById<BottomNavigationView>(R.id.bottomNavigation)) { _, insets -> insets }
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
        pageGestures = findViewById(R.id.pageGestures)
        pageAbout = findViewById(R.id.pageAbout)
        gestureTabController = GestureTabController(this, pageGestures, themedCards, themedInnerBoxes)
        btnMasterReset = findViewById(R.id.btnMasterReset)

        tvSnapshot = findViewById(R.id.tvSnapshot)
        tvPermWriteSettings = findViewById(R.id.tvPermWriteSettings)
        tvPermShizuku = findViewById(R.id.tvPermShizuku)
        btnGrantWriteSettings = findViewById(R.id.btnGrantWriteSettings)
        btnConnectShizuku = findViewById(R.id.btnConnectShizuku)
        btnGrantSecureViaShizuku = findViewById(R.id.btnGrantSecureViaShizuku)
        btnCopyAdb = findViewById(R.id.btnCopyAdb)

        dockPreviewStage = findViewById(R.id.dockPreviewStage)
        dockPreviewPill = findViewById(R.id.dockPreviewPill)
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
        tvDockBorderOpacity = findViewById(R.id.tvDockBorderOpacity)
        sliderDockBorderOpacity = findViewById(R.id.sliderDockBorderOpacity)
        tvDockBorderWidth = findViewById(R.id.tvDockBorderWidth)
        sliderDockBorderWidth = findViewById(R.id.sliderDockBorderWidth)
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
        switchStatusBarRim = findViewById(R.id.switchStatusBarRim)
        tvStatusBarRimOpacity = findViewById(R.id.tvStatusBarRimOpacity)
        sliderStatusBarRimOpacity = findViewById(R.id.sliderStatusBarRimOpacity)
        tvStatusBarRimWidth = findViewById(R.id.tvStatusBarRimWidth)
        sliderStatusBarRimWidth = findViewById(R.id.sliderStatusBarRimWidth)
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
                        LauncherDockPrefs.save(
                            this@MainActivity,
                            cur.copy(
                                renderMode = mode,
                                iconsForeground = mode == DockRenderMode.WALLPAPER
                            )
                        )
                        syncDockOverlayUi()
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
                R.id.nav_gestures -> 3
                R.id.nav_about -> 4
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
            tvStatusBarOpacity.text = "Opacity · $pct%"
            if (fromUser && !suppressStatusBarEvents) {
                val cur = StatusBarOverlayPrefs.load(this)
                StatusBarOverlayPrefs.save(this, cur.copy(opacityPercent = pct))
                syncStatusBarPreview()
            }
        }
        sliderStatusBarBlur.addOnChangeListener { _, value, fromUser ->
            val blur = value.roundToInt()
            tvStatusBarBlur.text = "Blur · $blur px"
            if (fromUser && !suppressStatusBarEvents) {
                val cur = StatusBarOverlayPrefs.load(this)
                StatusBarOverlayPrefs.save(this, cur.copy(blurRadius = blur))
                syncStatusBarPreview()
            }
        }
        sliderStatusBarHeightOffset.addOnChangeListener { _, value, fromUser ->
            val offset = value.roundToInt()
            val sign = if (offset > 0) "+" else ""
            tvStatusBarHeightOffset.text = "Height offset · ${sign}${offset} dp"
            if (fromUser && !suppressStatusBarEvents) {
                val cur = StatusBarOverlayPrefs.load(this)
                StatusBarOverlayPrefs.save(this, cur.copy(heightOffsetDp = offset))
                syncStatusBarPreview()
            }
        }
        sliderStatusBarCornerRadius.addOnChangeListener { _, value, fromUser ->
            val radius = value.roundToInt()
            tvStatusBarCornerRadius.text = "Bottom corners · $radius dp"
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
        switchStatusBarRim.setOnCheckedChangeListener { _, isChecked ->
            (if (isChecked) View.VISIBLE else View.GONE).let { sliderStatusBarRimOpacity.visibility = it; tvStatusBarRimOpacity.visibility = it }
            (if (isChecked) View.VISIBLE else View.GONE).let { sliderStatusBarRimWidth.visibility = it; tvStatusBarRimWidth.visibility = it }
            if (suppressStatusBarEvents) return@setOnCheckedChangeListener
            val cur = StatusBarOverlayPrefs.load(this)
            StatusBarOverlayPrefs.save(this, cur.copy(borderRim = isChecked))
            syncStatusBarPreview()
        }
        sliderStatusBarRimOpacity.addOnChangeListener { _, value, fromUser ->
            val pct = value.roundToInt()
            tvStatusBarRimOpacity.text = "Rim opacity · $pct%"
            if (fromUser && !suppressStatusBarEvents) {
                StatusBarOverlayPrefs.save(this, StatusBarOverlayPrefs.load(this).copy(borderOpacityPercent = pct))
                syncStatusBarPreview()
            }
        }
        sliderStatusBarRimWidth.addOnChangeListener { _, value, fromUser ->
            tvStatusBarRimWidth.text = "Rim width · ${"%.1f".format(value)} dp"
            if (fromUser && !suppressStatusBarEvents) {
                StatusBarOverlayPrefs.save(this, StatusBarOverlayPrefs.load(this).copy(borderWidthDp = value))
                syncStatusBarPreview()
            }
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
                    toast("ColorOS blocks direct RadioInfo; press call to open it.")
                } else {
                    toast("Could not open the network info screen.")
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
            tvDockOpacity.text = "Tint opacity · $pct%"
            if (fromUser && !suppressDockEvents) updateDockConfig { it.copy(opacityPercent = pct) }
        }
        sliderDockBlur.addOnChangeListener { _, value, fromUser ->
            val blur = value.roundToInt()
            tvDockBlur.text = "Blur · $blur px"
            if (fromUser && !suppressDockEvents) updateDockConfig { it.copy(blurRadius = blur) }
        }
        sliderDockHeight.addOnChangeListener { _, value, fromUser ->
            val h = value.roundToInt()
            tvDockHeight.text = "Height · $h dp"
            if (fromUser && !suppressDockEvents) updateDockConfig { it.copy(heightDp = h) }
        }
        sliderDockBottomOffset.addOnChangeListener { _, value, fromUser ->
            val off = value.roundToInt()
            val sign = if (off > 0) "+" else ""
            tvDockBottomOffset.text = "Bottom offset · ${sign}${off} dp"
            if (fromUser && !suppressDockEvents) updateDockConfig { it.copy(bottomOffsetDp = off) }
        }
        sliderDockMargin.addOnChangeListener { _, value, fromUser ->
            val margin = value.roundToInt()
            tvDockMargin.text = "Side margin · $margin dp"
            if (fromUser && !suppressDockEvents) updateDockConfig { it.copy(horizontalMarginDp = margin) }
        }
        sliderDockCornerRadius.addOnChangeListener { _, value, fromUser ->
            val radius = value.roundToInt()
            tvDockCornerRadius.text = "Corner radius · $radius dp"
            if (fromUser && !suppressDockEvents) updateDockConfig { it.copy(cornerRadiusDp = radius) }
        }
        switchDockBorder.setOnCheckedChangeListener { _, isChecked ->
            if (!suppressDockEvents) updateDockConfig { it.copy(glassBorder = isChecked) }
            (if (isChecked) View.VISIBLE else View.GONE).let { sliderDockBorderOpacity.visibility = it; tvDockBorderOpacity.visibility = it }
            (if (isChecked) View.VISIBLE else View.GONE).let { sliderDockBorderWidth.visibility = it; tvDockBorderWidth.visibility = it }
        }
        sliderDockBorderOpacity.addOnChangeListener { _, value, fromUser ->
            val pct = value.roundToInt()
            tvDockBorderOpacity.text = "Rim opacity · $pct%"
            if (fromUser && !suppressDockEvents) updateDockConfig { it.copy(borderOpacityPercent = pct) }
        }
        sliderDockBorderWidth.addOnChangeListener { _, value, fromUser ->
            tvDockBorderWidth.text = "Rim width · ${"%.1f".format(value)} dp"
            if (fromUser && !suppressDockEvents) updateDockConfig { it.copy(borderWidthDp = value) }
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
                syncDockOverlayUi()
                if (isChecked && !isDockLiveWallpaperActive()) startDockBehindIconsFlow()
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
            startDockBehindIconsFlow()
        }
        findViewById<MaterialButton>(R.id.btnClearDockWallpaper).setOnClickListener {
            WallpaperBlurRenderer.clearCustomWallpaper(this)
            invalidatePreviewBitmaps()
            refreshDockPreviewWallpaperAndIcons()
            syncDockPreview()
            syncStatusBarPreview()
            refreshStatusUi()
            toast("Cleared custom wallpaper photo (using ambient gradient fallback).")
        }
        findViewById<MaterialButton>(R.id.btnPreviewDock).setOnClickListener {
            val behindIcons = LauncherDockPrefs.load(this).renderMode == DockRenderMode.WALLPAPER
            if (!behindIcons && StatusBarOverlayPrefs.isAccessibilityEnabled(this) &&
                StatusBarOverlayService.previewDockTemporarily(6000L)
            ) {
                toast("Showing live Dock overlay on screen for 6 seconds...")
            } else {
                livePreviewExpanded = true
                showFeaturePage(selectedFeaturePage)
                showPreviewDialog()
            }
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
        ThemeStudioHelper.showThemeStudioDialog(
            context = this,
            currentNavMode = getFeatureNavigationMode(),
            currentOptionMode = getFeatureOptionMode()
        ) { nextNavMode, nextOptionMode ->
            getSharedPreferences("app_ui_preferences", Context.MODE_PRIVATE).edit()
                .putString("feature_navigation_mode", nextNavMode)
                .putString("feature_option_mode_v2", nextOptionMode)
                .apply()
            recreate()
        }
    }

    private fun applyHeaderTheme(palette: ResolvedThemePalette) {
        val headerBar = findViewById<LinearLayout>(R.id.headerBar) ?: return
        ThemeEngine.applyDualToneGlassHeader(
            view = headerBar,
            palette = palette,
            enabled = palette.designStyle != AppPalette.MATERIAL_BLACK && ThemePaletteManager.isDualToneHeaderEnabled(this),
            window = window,
            blurIntensity = ThemePaletteManager.getDualToneBlurIntensity(this),
            liquidIntensity = ThemePaletteManager.getDualToneLiquidIntensity(this)
        )
        val headerSub = findViewById<TextView>(R.id.tvHeaderVersion)
        headerSub?.setTextColor(palette.textSecondary)
        if (palette.designStyle == AppPalette.MATERIAL_BLACK) {
            applyUltraHeader(palette)
            return
        }
        val btnFill = if (palette.isDark) {
            androidx.core.graphics.ColorUtils.setAlphaComponent(palette.primaryContainer, 225)
        } else {
            androidx.core.graphics.ColorUtils.setAlphaComponent(palette.surfaceGlass, 225)
        }
        val btnStroke = androidx.core.graphics.ColorUtils.setAlphaComponent(palette.accentText, 90)
        listOf(btnThemePalette, btnMoreTools, btnCheckUpdate).forEach { btn ->
            btn.backgroundTintList = android.content.res.ColorStateList.valueOf(btnFill)
            btn.setTextColor(palette.accentText)
            btn.strokeWidth = dpToPx(1)
            btn.strokeColor = android.content.res.ColorStateList.valueOf(btnStroke)
        }
    }

    private fun applyFullAppTheme() {
        val palette = ThemeEngine.resolvePalette(this)
        val root = findViewById<ViewGroup>(R.id.rootContainer)
        ThemeEngine.applyRootBackdrop(
            rootContainer = root,
            backdropLayer = findViewById(R.id.backdropLayer),
            orbTop = findViewById(R.id.orbTop),
            orbBottom = findViewById(R.id.orbBottom),
            palette = palette
        )
        applyHeaderTheme(palette)

        val customColorfulTint = if (palette.designStyle == AppPalette.COLORFUL) palette.primary else null
        themedCards.forEach { card ->
            ThemeEngine.applyCardSurface(
                view = card,
                palette = palette,
                cornerDp = palette.cornerRadiusDp,
                showBorder = palette.cardBorderEnabled,
                customTint = customColorfulTint
            )
        }
        themedInnerBoxes.forEach { box ->
            ThemeEngine.applyInnerSurface(box, palette)
        }

        val excluded = setOfNotNull<View>(statusPreviewStage, dockPreviewStage)
        ThemeEngine.applyControlsRecursively(
            root = root,
            palette = palette,
            sliderStyle = ThemePaletteManager.getSliderStyle(this),
            fontStyle = ThemePaletteManager.getAppFontStyle(this),
            excludedTreeRoots = excluded,
            dangerViewIds = setOf(R.id.btnMasterReset)
        )

        quickActionDropdowns.forEach { it.refresh(palette) }
        optionSelectors.forEach { selector ->
            selector.dropdown.refresh(palette)
            selector.title.setTextColor(palette.textPrimary)
            selector.selectorRow.background = null
        }
        featureNavigationDropdown?.refresh(palette)
        if (::featureNavigationBar.isInitialized) {
            ThemeEngine.applyCardSurface(featureNavigationBar, palette, cornerDp = 18f, elevated = true)
            featureNavigationTitle.setTextColor(palette.textPrimary)
        }

        styleBottomNavigation(palette)
        ThemeEngine.applyFontRecursively(root, ThemePaletteManager.getAppFontStyle(this))
        if (palette.designStyle == AppPalette.MATERIAL_BLACK) {
            // Re-apply after the recursive control pass, which repaints buttons and text.
            applyUltraHeader(palette)
        }
        PlumpIcons.decorateButtons(root, skip = setOf(btnMoreTools, btnCheckUpdate, btnThemePalette))
        if (::gestureTabController.isInitialized) {
            gestureTabController.refreshThemeChrome()
        }
        syncStatusBarPreview()
        syncDockPreview()
        syncDisplayPreview()
    }

    private fun styleBottomNavigation(palette: ResolvedThemePalette = ThemeEngine.resolvePalette(this)) {
        bottomNavigation.labelVisibilityMode =
            com.google.android.material.bottomnavigation.LabelVisibilityMode.LABEL_VISIBILITY_LABELED
        bottomNavigation.itemIconSize = dpToPx(23)
        bottomNavigation.itemPaddingTop = dpToPx(6)
        bottomNavigation.itemPaddingBottom = dpToPx(6)
        ThemeEngine.applyBottomNavigationStyle(
            bar = bottomNavigation,
            palette = palette,
            style = ThemePaletteManager.getBottomBarStyle(this),
            surfaceStyle = ThemePaletteManager.getBottomBarSurfaceStyle(this),
            blurEnabled = ThemePaletteManager.isBottomBarBlurEnabled(this),
            blurIntensity = ThemePaletteManager.getBottomBarBlurIntensity(this),
            liquidIntensity = ThemePaletteManager.getBottomBarLiquidIntensity(this)
        )
        layoutBottomBar()
    }

    /** System gesture/nav-bar height, captured from window insets. */
    private var navBarInsetPx = 0

    /**
     * Single source of truth for the tab bar's spacing (Material's own inset padding is
     * disabled so it can't stack on top of ours):
     * - Docked: flush to the screen edge, equal space above the icons and below the labels,
     *   plus the system gesture bar height.
     * - Floating pill: lifted above the gesture bar with even inner padding.
     */
    private fun layoutBottomBar() {
        if (!::bottomNavigation.isInitialized) return
        val nav = bottomNavigation
        val docked = ThemePaletteManager.getBottomBarStyle(this) == BottomBarStyle.DOCKED_EDGE
        (nav.layoutParams as? ViewGroup.MarginLayoutParams)?.let { lp ->
            if (docked) {
                lp.leftMargin = 0; lp.rightMargin = 0; lp.bottomMargin = 0
            } else {
                lp.leftMargin = dpToPx(14); lp.rightMargin = dpToPx(14)
                lp.bottomMargin = navBarInsetPx + dpToPx(10)
            }
            lp.topMargin = 0
            nav.layoutParams = lp
        }
        nav.minimumHeight = dpToPx(64)
        val vPad = dpToPx(6)
        nav.setPadding(dpToPx(6), vPad, dpToPx(6), if (docked) navBarInsetPx + vPad else vPad)
        findViewById<LinearLayout>(R.id.contentContainer)?.updatePadding(
            bottom = navBarInsetPx + dpToPx(if (docked) 96 else 104)
        )
    }

    private fun buildAppSettingsCard() {
        val prefs = getSharedPreferences("app_ui_preferences", MODE_PRIVATE)
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpToPx(16), dpToPx(16), dpToPx(16), dpToPx(16))
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dpToPx(14) }
        }
        themedCards += card
        card.addView(TextView(this).apply {
            text = "Theme & Appearance"
            textSize = 16f
            setTypeface(typeface, Typeface.BOLD)
        })
        card.addView(TextView(this).apply {
            text = "Pick a style, then System, Light, Dark or Pitch Black."
            textSize = 12f
            alpha = 0.8f
            setPadding(0, dpToPx(4), 0, dpToPx(10))
        })

        val themeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dpToPx(8) }
        }
        val currentPalette = ThemePaletteManager.getSelectedPalette(this)
        val glassOn = currentPalette == AppPalette.MATERIAL_BLACK && GlassSkin.isEnabled(this)
        val btnGlass = MaterialButton(this).apply {
            text = "Glass"
            if (!glassOn) tag = "tonal_btn"
            setOnClickListener {
                ThemePaletteManager.setSelectedPalette(this@MainActivity, AppPalette.MATERIAL_BLACK)
                GlassSkin.setEnabled(this@MainActivity, true)
                recreate()
            }
        }
        val btnMaterial = MaterialButton(this).apply {
            text = "Material"
            if (glassOn || currentPalette != AppPalette.MATERIAL_BLACK) tag = "tonal_btn"
            setOnClickListener {
                ThemePaletteManager.setSelectedPalette(this@MainActivity, AppPalette.MATERIAL_BLACK)
                GlassSkin.setEnabled(this@MainActivity, false)
                recreate()
            }
        }
        themeRow.addView(btnGlass, LinearLayout.LayoutParams(0, dpToPx(48), 1f).apply { marginEnd = dpToPx(6) })
        themeRow.addView(btnMaterial, LinearLayout.LayoutParams(0, dpToPx(48), 1f))
        card.addView(themeRow)

        val modeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dpToPx(10) }
        }
        val storedMode = ThemePaletteManager.getThemeMode(this)
        val pitch = ThemePaletteManager.isPitchBlackEnabled(this)
        // Effective selection: Dark + pitch flag (or AMOLED) shows as Pitch Black.
        val curMode = when {
            storedMode == AppThemeMode.AMOLED -> AppThemeMode.AMOLED
            storedMode == AppThemeMode.DARK && pitch -> AppThemeMode.AMOLED
            else -> storedMode
        }
        listOf(
            "System" to AppThemeMode.SYSTEM,
            "Light" to AppThemeMode.LIGHT,
            "Dark" to AppThemeMode.DARK,
            "Black" to AppThemeMode.AMOLED
        ).forEachIndexed { idx, (label, mode) ->
            val btn = MaterialButton(this).apply {
                text = label
                textSize = 12f
                if (curMode != mode) tag = "tonal_btn"
                setOnClickListener {
                    ThemePaletteManager.setPitchBlackEnabled(this@MainActivity, mode == AppThemeMode.AMOLED)
                    ThemePaletteManager.setThemeMode(this@MainActivity, mode)
                    recreate()
                }
            }
            modeRow.addView(btn, LinearLayout.LayoutParams(0, dpToPx(46), 1f).apply {
                if (idx < 3) marginEnd = dpToPx(6)
            })
        }
        card.addView(modeRow)

        card.addView(
            MaterialButton(this).apply {
                text = "Open Theme Studio (UltraMx Edition)"
                setOnClickListener { showThemePaletteDialog() }
            },
            LinearLayout.LayoutParams(-1, dpToPx(42)).apply { bottomMargin = dpToPx(6) }
        )

        card.addView(
            MaterialButton(this).apply {
                text = "App tools & information"
                tag = "tonal_btn"
                setOnClickListener { showMoreToolsDialog() }
            },
            LinearLayout.LayoutParams(-1, dpToPx(42)).apply { bottomMargin = dpToPx(12) }
        )
        card.addView(TextView(this).apply {
            text = "Advanced controls"
            textSize = 14f
            setTypeface(typeface, Typeface.BOLD)
            setPadding(0, dpToPx(4), 0, dpToPx(2))
        })
        card.addView(TextView(this).apply {
            text = "Off: every Shizuku tool, button and message is hidden and Shizuku is never contacted. On: shows DPI, font weight, launcher extras, network mode and Shizuku status."
            textSize = 12f
            alpha = 0.8f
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
                if (checked) bindShizukuServiceIfReady()
                syncUiFromSystem()
            }
        }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dpToPx(10) })
        val densityLabel = TextView(this).apply { textSize = 13f }
        val densitySlider = Slider(this).apply {
            valueFrom = 85f
            valueTo = 115f
            stepSize = 1f
            value = prefs.getInt("density_percent", 100).coerceIn(85, 115).toFloat()
        }
        val fontLabel = TextView(this).apply { textSize = 13f }
        val fontSlider = Slider(this).apply {
            valueFrom = 80f
            valueTo = 130f
            stepSize = 1f
            value = prefs.getInt("font_percent", 100).coerceIn(80, 130).toFloat()
        }
        fun updateLabels() {
            densityLabel.text = "App UI size  •  " + densitySlider.value.roundToInt() + "%"
            fontLabel.text = "App font size  •  " + fontSlider.value.roundToInt() + "%"
        }
        densitySlider.addOnChangeListener { _, _, _ -> updateLabels() }
        fontSlider.addOnChangeListener { _, _, _ -> updateLabels() }
        updateLabels()
        card.addView(densityLabel)
        card.addView(densitySlider)
        card.addView(fontLabel)
        card.addView(fontSlider)
        card.addView(
            MaterialButton(this).apply {
                text = "Apply app sizing"
                setOnClickListener {
                    prefs.edit()
                        .putInt("density_percent", densitySlider.value.roundToInt())
                        .putInt("font_percent", fontSlider.value.roundToInt())
                        .apply()
                    recreate()
                }
            },
            LinearLayout.LayoutParams(-1, dpToPx(42)).apply { topMargin = dpToPx(8) }
        )
        pageAbout.addView(card, 0)
    }

    private fun normalizeButtonSizes(root: ViewGroup) {
        for (index in 0 until root.childCount) {
            val child = root.getChildAt(index)
            if (child is MaterialButton && child.id !in setOf(R.id.btnThemePalette, R.id.btnMoreTools, R.id.btnCheckUpdate)) {
                child.minWidth = 0
                child.minimumHeight = dpToPx(40)
                child.minHeight = dpToPx(40)
                child.insetTop = 0
                child.insetBottom = 0
                child.cornerRadius = dpToPx(14)
                child.textSize = 12f
                child.setPadding(dpToPx(12), 0, dpToPx(12), 0)
            }
            if (child is ViewGroup) normalizeButtonSizes(child)
        }
    }

    private fun showMoreToolsDialog() {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpToPx(20), dpToPx(10), dpToPx(20), dpToPx(6))
        }
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle("App tools & information")
            .setView(container)
            .setNegativeButton("Close", null)
            .create()

        fun addToolBtn(label: String, isTonal: Boolean = true, action: () -> Unit) {
            container.addView(
                MaterialButton(this).apply {
                    text = label
                    if (isTonal) tag = "tonal_btn"
                    setOnClickListener {
                        dialog.dismiss()
                        action()
                    }
                },
                LinearLayout.LayoutParams(-1, dpToPx(44)).apply { bottomMargin = dpToPx(8) }
            )
        }
        addToolBtn("Open Theme Studio (UltraMx Edition)", isTonal = false) { showThemePaletteDialog() }
        addToolBtn("Live full-screen preview") { showPreviewDialog() }
        addToolBtn("Check OTA updates") { checkOtaInteractive() }
        addToolBtn("About this app") { showAboutDialog() }

        val palette = ThemeEngine.resolvePalette(this)
        ThemeEngine.applyControlsRecursively(
            container,
            palette,
            ThemePaletteManager.getSliderStyle(this),
            ThemePaletteManager.getAppFontStyle(this)
        )
        dialog.show()
        ThemePaletteManager.applyDialogGlassBlur(dialog)
    }

    /**
     * Compact layout: every two "label + slider" pairs that follow each other share one row.
     * A column hides itself when both its views are hidden (e.g. rim sliders with the rim off).
     */
    private fun compactSliderPairs(group: ViewGroup) {
        for (i in 0 until group.childCount) {
            (group.getChildAt(i) as? ViewGroup)?.let { if (it !is SliderPairRow) compactSliderPairs(it) }
        }
        if (group !is LinearLayout || group.orientation != LinearLayout.VERTICAL) return
        fun isLabel(v: View) = v is TextView && v !is android.widget.Button &&
            v !is android.widget.EditText && v !is android.widget.CompoundButton
        var i = 0
        while (i + 3 < group.childCount) {
            val l1 = group.getChildAt(i); val s1 = group.getChildAt(i + 1)
            val l2 = group.getChildAt(i + 2); val s2 = group.getChildAt(i + 3)
            if (isLabel(l1) && s1 is Slider && isLabel(l2) && s2 is Slider) {
                listOf(l1, s1, l2, s2).forEach { group.removeView(it) }
                val row = SliderPairRow(this).apply { orientation = LinearLayout.HORIZONTAL }
                listOf(l1 to s1, l2 to s2).forEachIndexed { idx, (label, slider) ->
                    val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                    (label as TextView).apply {
                        maxLines = 1
                        ellipsize = android.text.TextUtils.TruncateAt.END
                        textSize = 12.5f
                    }
                    col.addView(label, LinearLayout.LayoutParams(-1, -2))
                    col.addView(slider, LinearLayout.LayoutParams(-1, -2))
                    row.addView(col, LinearLayout.LayoutParams(0, -2, 1f).apply {
                        if (idx == 0) marginEnd = dpToPx(10)
                    })
                }
                group.addView(row, i, LinearLayout.LayoutParams(-1, -2))
                i += 1
            } else {
                i += 1
            }
        }
    }

    /** Row of two slider columns; hides a column whose label and slider are both hidden. */
    private class SliderPairRow(context: android.content.Context) : LinearLayout(context) {
        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            for (c in 0 until childCount) {
                val col = getChildAt(c) as? ViewGroup ?: continue
                val any = (0 until col.childCount).any { col.getChildAt(it).visibility != View.GONE }
                val want = if (any) View.VISIBLE else View.GONE
                if (col.visibility != want) col.visibility = want
            }
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        }
    }

    /** The custom-font preview card wasn't useful: drop it, keep its ColorOS settings shortcut. */
    private fun removeFontPreviewCard() {
        val previewCard = tvFontPreviewName.parent as? ViewGroup ?: return
        val openBtn = findViewById<View>(R.id.btnOpenColorOsDisplay)
        val fontCard = findViewById<View>(R.id.btnApplyFontScale)?.parent?.parent as? ViewGroup
        if (openBtn != null && fontCard != null && openBtn.parent === previewCard) {
            previewCard.removeView(openBtn)
            fontCard.addView(openBtn)
        }
        (previewCard.parent as? ViewGroup)?.removeView(previewCard)
    }

    /**
     * Build four real feature pages, pin the active Live Preview stage above the scroll view
     * so previews remain visible while adjusting sliders, and apply the UltraMx Theme Engine.
     */
    private fun setupFeaturePages() {
        removeFontPreviewCard()
        themedCards.clear()
        themedInnerBoxes.clear()
        quickActionDropdowns.clear()

        val content = findViewById<LinearLayout>(R.id.contentContainer)
        // Collect top-level static cards from contentContainer (Display snapshot, Profiles, Logs, OTA)
        for (i in 0 until content.childCount) {
            val child = content.getChildAt(i)
            if (child !== tabWithoutShizuku && child !== tabWithShizuku && child is LinearLayout) {
                if (child.findViewById<View>(R.id.tvSnapshot) != null ||
                    child.findViewById<View>(R.id.layoutProfiles) != null ||
                    child.findViewById<View>(R.id.btnViewAppLogs) != null ||
                    child.findViewById<View>(R.id.btnCheckOtaCard) != null
                ) {
                    themedCards += child
                }
            }
        }
        themedInnerBoxes += findViewById<View>(R.id.tvSnapshot)

        listOf(tabWithoutShizuku, tabWithShizuku).forEach { source ->
            val cards = (0 until source.childCount).map { source.getChildAt(it) }
            cards.forEach { card ->
                source.removeView(card)
                themedCards += card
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

        val hostParent = scrollView.parent as LinearLayout
        livePreviewHost = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply {
                leftMargin = dpToPx(16)
                rightMargin = dpToPx(16)
                topMargin = dpToPx(2)
                bottomMargin = dpToPx(6)
            }
        }
        hostParent.addView(livePreviewHost, hostParent.indexOfChild(scrollView))

        statusPreviewCard = addStatusBarPreviewCard(livePreviewHost)
        dockPreviewCard = addDockPreviewCard(livePreviewHost)
        displayPreviewCard = addDisplayPreviewCard(livePreviewHost)
        gestureTabController.build()

        btnThemePalette.visibility = View.GONE
        btnMoreTools.visibility = View.VISIBLE
        btnCheckUpdate.visibility = View.VISIBLE
        buildAppSettingsCard()
        buildSpatialWallpaperEntryCard()
        buildWallpaperBlurCard()
        buildDisplayColorCard()
        setupFeatureOptionSelectors()
        applyShizukuTabVisibility()
        applyIconifyLayoutPolish()
        listOf(pageStatusBar, pageDock, pageDisplay, pageGestures, pageAbout).forEach { compactSliderPairs(it) }
        normalizeButtonSizes(findViewById(R.id.rootContainer))

        bottomNavigation.selectedItemId = R.id.nav_status_bar
        setupFeatureNavigation()
        showFeaturePage(0)
        syncStatusBarPreview()
        syncDockPreview()
        syncDisplayPreview()
    }

    private fun buildSpatialWallpaperEntryCard() {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpToPx(16), dpToPx(16), dpToPx(16), dpToPx(16))
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dpToPx(12) }
        }
        themedCards += card
        card.addView(TextView(this).apply {
            text = "3D Spatial Depth Wallpaper"
            textSize = 16f
            setTypeface(typeface, Typeface.BOLD)
        })
        card.addView(TextView(this).apply {
            text = "Rootless 120Hz gyroscope parallax live wallpaper with on-device ML Kit subject segmentation and iOS-style Depth Effect clock."
            textSize = 12f
            alpha = 0.8f
            setPadding(0, dpToPx(4), 0, dpToPx(10))
        })
        card.addView(
            MaterialButton(this).apply {
                text = "Open Spatial Depth Studio"
                setOnClickListener {
                    startActivity(Intent(this@MainActivity, SpatialWallpaperActivity::class.java))
                }
            },
            LinearLayout.LayoutParams(-1, dpToPx(42))
        )
        pageDock.addView(card)
    }

    private fun buildDisplayColorCard() {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpToPx(16), dpToPx(16), dpToPx(16), dpToPx(16))
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dpToPx(12) }
        }
        themedCards += card
        card.addView(TextView(this).apply {
            text = "Colour & saturation"
            textSize = 16f
            setTypeface(typeface, Typeface.BOLD)
        })
        val summary = TextView(this).apply { textSize = 12f }
        card.addView(summary)

        var tune = DisplayColorHelper.load(this)
        var presetName: String? = DisplayColorHelper.savedPresetName(this)
            ?: DisplayColorHelper.presetMatching(tune)?.name

        fun updateSummary() {
            val name = presetName ?: if (tune.isNeutral) "Natural" else "Custom"
            summary.text = if (tune.isNeutral) "Natural · Off" else "$name · saturation ${tune.saturation}%"
        }

        // --- Modern palettes: round gradient swatches ---
        card.addView(TextView(this).apply {
            text = "Palettes"
            textSize = 13f
            setPadding(0, dpToPx(10), 0, dpToPx(6))
        })
        val swatchRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dpToPx(2), 0, dpToPx(6))
        }
        val swatchViews = mutableListOf<Pair<ColorPreset, View>>()
        val sliders = mutableListOf<() -> Unit>()

        fun swatchBg(p: ColorPreset, selected: Boolean): android.graphics.drawable.Drawable {
            val pal = ThemeEngine.resolvePalette(this)
            val colors = if (p.swatch.size == 1) intArrayOf(p.swatch[0], p.swatch[0]) else p.swatch
            return android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR, colors
            ).apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                if (selected) setStroke(dpToPx(3), pal.primary)
                else setStroke(dpToPx(1), androidx.core.graphics.ColorUtils.setAlphaComponent(Color.WHITE, 200))
            }
        }
        fun refreshSwatches() {
            swatchViews.forEach { (p, v) ->
                val sel = p.name == presetName
                v.background = swatchBg(p, sel)
                v.animate().scaleX(if (sel) 1.08f else 1f).scaleY(if (sel) 1.08f else 1f).setDuration(150).start()
            }
        }

        fun applyNow(showToast: Boolean) {
            val t = tune
            DisplayColorHelper.save(this, t, presetName)
            updateSummary()
            val shell = shellService
            Thread {
                val res = DisplayColorHelper.apply(shell, t)
                runOnUiThread {
                    res.onFailure { e -> if (showToast) toast(e.message ?: "Could not change display colour") }
                    res.onSuccess { if (showToast) toast(if (t.isNeutral) "Display colour reset" else "Display colour applied") }
                }
            }.start()
        }

        DisplayColorHelper.PRESETS.forEach { p ->
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = android.view.Gravity.CENTER_HORIZONTAL
                setPadding(dpToPx(4), 0, dpToPx(4), 0)
            }
            val dot = View(this).apply {
                background = swatchBg(p, p.name == presetName)
                contentDescription = p.name
            }
            item.addView(dot, LinearLayout.LayoutParams(dpToPx(46), dpToPx(46)).apply {
                topMargin = dpToPx(3); bottomMargin = dpToPx(5)
            })
            item.addView(TextView(this).apply {
                text = p.name
                textSize = 11f
                gravity = android.view.Gravity.CENTER
                maxLines = 1
            }, LinearLayout.LayoutParams(dpToPx(68), -2))
            item.setOnClickListener {
                presetName = p.name
                tune = p.tune
                sliders.forEach { it() }
                refreshSwatches()
                applyNow(showToast = true)
            }
            swatchViews += p to dot
            swatchRow.addView(item)
        }
        card.addView(android.widget.HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(swatchRow)
        }, LinearLayout.LayoutParams(-1, -2))

        // --- Fine-tune sliders ---
        fun addTuneSlider(
            label: String, from: Float, to: Float, step: Float, unit: String,
            get: (ColorTune) -> Int, set: (ColorTune, Int) -> ColorTune
        ) {
            val tv = TextView(this).apply { textSize = 13f; setPadding(0, dpToPx(8), 0, 0) }
            val slider = Slider(this).apply {
                valueFrom = from; valueTo = to; stepSize = step
                value = get(tune).toFloat().coerceIn(from, to)
            }
            fun setLabel(v: Int) {
                val sign = if (from < 0 && v > 0) "+" else ""
                tv.text = "$label · $sign$v$unit"
            }
            setLabel(get(tune))
            slider.addOnChangeListener { _, v, fromUser ->
                setLabel(v.toInt())
                if (fromUser) {
                    tune = set(tune, v.toInt())
                    presetName = DisplayColorHelper.presetMatching(tune)?.name
                }
            }
            slider.addOnSliderTouchListener(object : Slider.OnSliderTouchListener {
                override fun onStartTrackingTouch(s: Slider) {}
                override fun onStopTrackingTouch(s: Slider) {
                    refreshSwatches()
                    applyNow(showToast = shellService == null)
                }
            })
            sliders += {
                val v = get(tune).toFloat().coerceIn(from, to)
                slider.value = v
                setLabel(v.toInt())
            }
            card.addView(tv)
            card.addView(slider)
        }
        addTuneSlider("Saturation", 0f, 200f, 1f, "%", { it.saturation }) { t, v -> t.copy(saturation = v) }
        addTuneSlider("Contrast", 50f, 150f, 1f, "%", { it.contrast }) { t, v -> t.copy(contrast = v) }
        addTuneSlider("Brightness", -30f, 30f, 1f, "", { it.brightness }) { t, v -> t.copy(brightness = v) }
        addTuneSlider("Warmth", -100f, 100f, 1f, "", { it.temperature }) { t, v -> t.copy(temperature = v) }
        addTuneSlider("Tint", -50f, 50f, 1f, "", { it.tint }) { t, v -> t.copy(tint = v) }
        addTuneSlider("Hue shift", -180f, 180f, 1f, "°", { it.hue }) { t, v -> t.copy(hue = v) }

        card.addView(TextView(this).apply {
            text = "Changes the whole screen through Shizuku. Android clears it on reboot; opening the app puts it back."
            textSize = 11.5f
            alpha = 0.75f
            setPadding(0, dpToPx(8), 0, dpToPx(4))
        })
        card.addView(MaterialButton(this).apply {
            text = "Reset colours"
            setOnClickListener {
                presetName = "Natural"
                tune = ColorTune()
                sliders.forEach { it() }
                refreshSwatches()
                applyNow(showToast = true)
            }
        }, LinearLayout.LayoutParams(-1, dpToPx(44)).apply { topMargin = dpToPx(6) })

        updateSummary()
        shizukuFeatureCards += card // whole-screen colour needs Shizuku: only shown in Shizuku mode
        pageDisplay.addView(card, 0)
    }

    private fun buildWallpaperBlurCard() {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpToPx(16), dpToPx(16), dpToPx(16), dpToPx(16))
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dpToPx(12) }
        }
        themedCards += card
        card.addView(TextView(this).apply {
            text = "Wallpaper blur"
            textSize = 16f
            setTypeface(typeface, Typeface.BOLD)
        })
        val summary = TextView(this).apply { textSize = 12f }
        card.addView(summary)

        var blur = WallpaperBlurStudio.loadBlur(this)
        var dim = WallpaperBlurStudio.loadDim(this)
        var effect = WallpaperBlurStudio.loadEffect(this)
        var strength = WallpaperBlurStudio.loadStrength(this)
        var previewSrc: android.graphics.Bitmap? = null
        var refreshEffectThumbs: () -> Unit = {}
        var renderGen = 0
        val worker = java.util.concurrent.Executors.newSingleThreadExecutor()

        fun updateSummary() {
            summary.text = if (WallpaperBlurStudio.hasSource(this)) (if (effect == WallpaperEffect.ORIGINAL) "" else "${effect.label} $strength% · ") + "Blur $blur · Dim $dim%"
            else "Blur and dim your wallpaper, no root needed"
        }

        val preview = android.widget.ImageView(this).apply {
            scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
            outlineProvider = object : android.view.ViewOutlineProvider() {
                override fun getOutline(view: View, outline: android.graphics.Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, dpToPx(18).toFloat())
                }
            }
            clipToOutline = true
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = dpToPx(18).toFloat()
                setColor(androidx.core.graphics.ColorUtils.setAlphaComponent(Color.GRAY, 60))
            }
        }
        val emptyHint = TextView(this).apply {
            text = "No wallpaper loaded yet"
            textSize = 12f
            gravity = android.view.Gravity.CENTER
            alpha = 0.7f
        }
        val previewFrame = FrameLayout(this).apply {
            addView(preview, FrameLayout.LayoutParams(-1, -1))
            addView(emptyHint, FrameLayout.LayoutParams(-1, -1))
        }
        card.addView(previewFrame, LinearLayout.LayoutParams(dpToPx(118), dpToPx(250)).apply {
            gravity = android.view.Gravity.CENTER_HORIZONTAL
            topMargin = dpToPx(12); bottomMargin = dpToPx(10)
        })

        fun refreshPreview() {
            val src = previewSrc
            emptyHint.visibility = if (src == null) View.VISIBLE else View.GONE
            if (src == null) { preview.setImageDrawable(null); return }
            val gen = ++renderGen
            val b = blur; val dm = dim; val fx = effect; val st = strength
            worker.execute {
                val bmp = runCatching { WallpaperBlurStudio.render(src, b, dm, src.width, src.height, fx, st) }.getOrNull()
                runOnUiThread { if (gen == renderGen && bmp != null) preview.setImageBitmap(bmp) }
            }
        }
        fun reloadSource() {
            worker.execute {
                val full = WallpaperBlurStudio.loadSource(this)
                val small = full?.let {
                    val h = 600 // preview works on height so wide pictures blur exactly like the result
                    val w = (it.width * h.toFloat() / it.height).toInt().coerceAtLeast(1)
                    android.graphics.Bitmap.createScaledBitmap(it, w, h, true).also { s -> if (s !== it) it.recycle() }
                }
                runOnUiThread {
                    previewSrc = small
                    updateSummary()
                    refreshPreview()
                    refreshEffectThumbs()
                }
            }
        }

        onBlurWallpaperPicked = { uri ->
            worker.execute {
                val res = WallpaperBlurStudio.importFromUri(this, uri)
                runOnUiThread {
                    res.onFailure { toast(it.message ?: "Couldn't load that picture") }
                    reloadSource()
                }
            }
        }

        val sourceRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        sourceRow.addView(MaterialButton(this).apply {
            text = "Use current"
            setOnClickListener {
                worker.execute {
                    val res = WallpaperBlurStudio.importCurrentWallpaper(this@MainActivity)
                    runOnUiThread {
                        res.onSuccess { toast("Loaded your current wallpaper"); reloadSource() }
                        res.onFailure {
                            if (!WallpaperBlurStudio.hasAllFilesAccess()) {
                                MaterialAlertDialogBuilder(this@MainActivity)
                                    .setTitle("Allow reading your wallpaper")
                                    .setMessage("Android only lets apps read the wallpaper that's applied when \"All files access\" is on. Turn it on for ColorOS Tuner, come back, then tap Use current again.\n\nIt's used only to read the wallpaper.")
                                    .setPositiveButton("Open settings") { _, _ ->
                                        runCatching { startActivity(WallpaperBlurStudio.allFilesAccessIntent(this@MainActivity)) }
                                    }
                                    .setNeutralButton("Pick photo instead") { _, _ -> blurWallpaperPicker.launch(arrayOf("image/*")) }
                                    .setNegativeButton("Cancel", null)
                                    .show()
                            } else {
                                toast("${it.message} Pick the same photo from your gallery.")
                                blurWallpaperPicker.launch(arrayOf("image/*"))
                            }
                        }
                    }
                }
            }
        }, LinearLayout.LayoutParams(0, dpToPx(44), 1f).apply { marginEnd = dpToPx(8) })
        sourceRow.addView(MaterialButton(this).apply {
            text = "Pick photo"
            setOnClickListener { blurWallpaperPicker.launch(arrayOf("image/*")) }
        }, LinearLayout.LayoutParams(0, dpToPx(44), 1f))
        card.addView(sourceRow)

        fun addSlider(label: String, max: Float, unit: String, get: () -> Int, set: (Int) -> Unit) {
            val tv = TextView(this).apply { textSize = 13f; setPadding(0, dpToPx(10), 0, 0) }
            fun setLabel(v: Int) { tv.text = "$label · $v$unit" }
            setLabel(get())
            val slider = Slider(this).apply {
                valueFrom = 0f; valueTo = max; stepSize = 1f
                value = get().toFloat().coerceIn(0f, max)
                addOnChangeListener { _, v, fromUser ->
                    setLabel(v.toInt())
                    if (fromUser) { set(v.toInt()); updateSummary(); refreshPreview() }
                }
            }
            card.addView(tv)
            card.addView(slider)
        }
        addSlider("Blur", 100f, "", { blur }) { blur = it }
        addSlider("Dim", 70f, "%", { dim }) { dim = it }

        // ---- Effects row (thumbnails rendered from your wallpaper) ----
        card.addView(TextView(this).apply {
            text = "Effect"
            textSize = 13f
            setPadding(0, dpToPx(12), 0, dpToPx(6))
        })
        val fxRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val fxThumbs = HashMap<WallpaperEffect, android.widget.ImageView>()
        val fxFrames = HashMap<WallpaperEffect, FrameLayout>()
        val accent = com.google.android.material.color.MaterialColors.getColor(this, com.google.android.material.R.attr.colorPrimary, Color.parseColor("#3D7BF5"))
        fun styleFx() {
            fxFrames.forEach { (e, f) ->
                f.background = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = dpToPx(16).toFloat()
                    setColor(Color.TRANSPARENT)
                    if (e == effect) setStroke(dpToPx(2), accent)
                }
            }
        }
        WallpaperEffect.values().forEach { e ->
            val img = android.widget.ImageView(this).apply {
                scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
                outlineProvider = object : android.view.ViewOutlineProvider() {
                    override fun getOutline(view: View, outline: android.graphics.Outline) {
                        outline.setRoundRect(0, 0, view.width, view.height, dpToPx(13).toFloat())
                    }
                }
                clipToOutline = true
                background = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = dpToPx(13).toFloat()
                    setColor(androidx.core.graphics.ColorUtils.setAlphaComponent(Color.GRAY, 60))
                }
            }
            val frame = FrameLayout(this).apply {
                setPadding(dpToPx(3), dpToPx(3), dpToPx(3), dpToPx(3))
                addView(img, FrameLayout.LayoutParams(-1, -1))
            }
            fxThumbs[e] = img
            fxFrames[e] = frame
            val col = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = android.view.Gravity.CENTER_HORIZONTAL
                setPadding(dpToPx(4), 0, dpToPx(4), 0)
                addView(frame, LinearLayout.LayoutParams(dpToPx(68), dpToPx(68)))
                addView(TextView(context).apply {
                    text = e.label
                    textSize = 11f
                    maxLines = 1
                    ellipsize = android.text.TextUtils.TruncateAt.END
                    gravity = android.view.Gravity.CENTER
                    setPadding(0, dpToPx(4), 0, 0)
                }, LinearLayout.LayoutParams(dpToPx(74), -2))
                setOnClickListener {
                    effect = e
                    styleFx()
                    updateSummary()
                    refreshPreview()
                }
            }
            fxRow.addView(col)
        }
        styleFx()
        card.addView(android.widget.HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(fxRow)
        }, LinearLayout.LayoutParams(-1, -2))
        addSlider("Effect strength", 100f, "%", { strength }) { strength = it }
        refreshEffectThumbs = {
            val src = previewSrc
            if (src != null) worker.execute {
                // square crop from the middle, small, so all thumbnails render quickly
                val side = minOf(src.width, src.height)
                val sq = android.graphics.Bitmap.createBitmap(src, (src.width - side) / 2, (src.height - side) / 2, side, side)
                val small = android.graphics.Bitmap.createScaledBitmap(sq, 200, 200, true)
                WallpaperEffect.values().forEach { e ->
                    val t = runCatching { WallpaperBlurStudio.render(small, 0, 0, 200, 200, e) }.getOrNull()
                    runOnUiThread { if (t != null) fxThumbs[e]?.setImageBitmap(t) }
                }
            }
        }

        card.addView(MaterialButton(this).apply {
            text = "Apply to home + lock (auto)"
            setOnClickListener {
                if (!WallpaperBlurStudio.hasSource(this@MainActivity)) {
                    toast("Load a wallpaper first: Use current or Pick photo.")
                    return@setOnClickListener
                }
                toast("Preparing…")
                val b = blur; val d = dim; val fx = effect; val st = strength
                worker.execute {
                    WallpaperBlurStudio.deleteOldGalleryCopies(this@MainActivity)
                    val res = WallpaperBlurStudio.renderToTemp(this@MainActivity, b, d, fx, st)
                    runOnUiThread {
                        res.onSuccess { uri ->
                            val opened = WallpaperBlurStudio.setWithSystemPicker(this@MainActivity, uri)
                            opened.onFailure { toast("Couldn't open the ColorOS wallpaper picker.") }
                            if (opened.isSuccess) {
                                if (StatusBarOverlayService.startWallpaperAutoApply()) {
                                    toast("Applying automatically… don't touch the screen")
                                } else {
                                    toast("Turn on the Accessibility service to auto-apply. Choose Home and lock screen yourself.")
                                }
                            }
                        }
                        res.onFailure { toast(it.message ?: "Couldn't prepare the picture") }
                        updateSummary()
                    }
                }
            }
        }, LinearLayout.LayoutParams(-1, dpToPx(46)).apply { topMargin = dpToPx(12) })
        card.addView(TextView(this).apply {
            text = "Nothing stays in your gallery: the picture is handed to ColorOS's own wallpaper picker, so your lock-screen clock and widgets stay. With the Accessibility service on, the app taps through the picker for you: Scroll on, Enlarge off, applied to home and lock screen. The temporary copy is deleted right after."
            textSize = 11.5f
            alpha = 0.75f
            setPadding(0, dpToPx(8), 0, 0)
        })

        updateSummary()
        reloadSource()
        pageDock.addView(card)
    }

    /** Iconify-style header: large plain title on the page background, round tonal action buttons. */
    private fun applyUltraHeader(palette: ResolvedThemePalette) {
        val d = resources.displayMetrics.density
        findViewById<TextView>(R.id.tvHeaderVersion)?.visibility = View.GONE
        findViewById<TextView>(R.id.tvAppTitle)?.let { title ->
            title.tag = "keep_text_color"
            title.text = "ColorOS Tuner"
            title.textSize = 26f
            title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL))
            title.setTextColor(palette.textPrimary)
            title.setPadding((4 * d).toInt(), 0, 0, 0)
            title.background = null
            title.elevation = 0f
        }
        listOf(btnThemePalette, btnMoreTools, btnCheckUpdate).forEach { btn ->
            if (palette.glassSkin) {
                btn.backgroundTintList = null
                btn.background = GlassSkin.pressable(btn, palette, 24f, raised = 0.6f, pill = true)
            } else btn.backgroundTintList = android.content.res.ColorStateList.valueOf(palette.surfaceElevated)
            btn.setTextColor(palette.textPrimary)
            btn.strokeWidth = 0
            btn.cornerRadius = (999 * d).toInt()
            val size = if (palette.glassSkin) 50 else 44
            btn.minHeight = (size * d).toInt()
            btn.minimumHeight = (size * d).toInt()
            btn.insetTop = 0
            btn.insetBottom = 0
            btn.isAllCaps = false
        }
        btnMoreTools.minWidth = ((if (palette.glassSkin) 50 else 44) * d).toInt()
        btnMoreTools.minimumWidth = ((if (palette.glassSkin) 50 else 44) * d).toInt()
        btnMoreTools.text = ""
        btnMoreTools.contentDescription = "More tools"
        btnMoreTools.setIconResource(R.drawable.ic_pl_more)
        btnMoreTools.iconGravity = MaterialButton.ICON_GRAVITY_TEXT_START
        btnMoreTools.iconPadding = 0
        btnMoreTools.iconSize = (22 * d).toInt()
        btnMoreTools.setPadding((11 * d).toInt(), 0, (11 * d).toInt(), 0)
        btnMoreTools.iconTint = android.content.res.ColorStateList.valueOf(palette.textPrimary)
        btnCheckUpdate.setIconResource(R.drawable.ic_pl_update)
        btnCheckUpdate.iconGravity = MaterialButton.ICON_GRAVITY_TEXT_START
        btnCheckUpdate.iconSize = (20 * d).toInt()
        btnCheckUpdate.iconPadding = (6 * d).toInt()
        btnCheckUpdate.iconTint = android.content.res.ColorStateList.valueOf(palette.textPrimary)
    }

    /**
     * Iconify-style collapsible card header: accent icon, title with a grey live-status
     * summary, and a plain chevron that rotates when the card opens.
     */
    private fun buildUltraCardRow(
        card: LinearLayout,
        title: TextView,
        bodyViews: List<View>,
        cardIndex: Int,
        @Suppress("UNUSED_PARAMETER") statusLabel: String,
        iconRes: Int,
        palette: ResolvedThemePalette
    ) {
        val d = resources.displayMetrics.density
        card.setPadding((14 * d).toInt(), (14 * d).toInt(), (14 * d).toInt(), (14 * d).toInt())

        // Round glass bubble behind each row icon, a different vivid tint per card.
        val orbTint = GlassSkin.ORB_COLORS[cardIndex % GlassSkin.ORB_COLORS.size]
        val icon = android.widget.ImageView(this).apply {
            setImageResource(iconRes)
            val pad = (11 * d).toInt()
            setPadding(pad, pad, pad, pad)
            if (palette.glassSkin) {
                background = GlassSkin.orb(this@MainActivity, orbTint, palette.isDark)
                setColorFilter(
                    if (palette.isDark) Color.WHITE
                    else androidx.core.graphics.ColorUtils.blendARGB(orbTint, Color.BLACK, 0.28f)
                )
            } else {
                background = android.graphics.drawable.GradientDrawable().apply {
                    shape = android.graphics.drawable.GradientDrawable.OVAL
                    setColor(androidx.core.graphics.ColorUtils.setAlphaComponent(orbTint, if (palette.isDark) 52 else 34))
                }
                setColorFilter(
                    if (palette.isDark) androidx.core.graphics.ColorUtils.blendARGB(orbTint, Color.WHITE, 0.35f)
                    else androidx.core.graphics.ColorUtils.blendARGB(orbTint, Color.BLACK, 0.15f)
                )
            }
        }

        val textCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        title.setPadding(0, 0, 0, 0)
        title.alpha = 1f
        title.textSize = 16f
        title.tag = "keep_text_color"
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL))
        title.setTextColor(palette.textPrimary)
        textCol.addView(title)

        // The card's first short status line (e.g. "Accessibility Service: ENABLED") becomes the summary.
        var remaining = bodyViews
        val first = bodyViews.firstOrNull()
        if (first is TextView && first !is android.widget.Button && first !is android.widget.EditText &&
            first !is android.widget.CompoundButton && (first.text?.length ?: 0) in 1..140 &&
            first.id != R.id.tvSnapshot && first.text?.contains('\n') != true
        ) {
            remaining = bodyViews.drop(1)
            first.tag = "keep_text_color"
            first.alpha = 1f
            first.textSize = 13.5f
            first.setTextColor(palette.textSecondary)
            first.maxLines = 2
            first.ellipsize = android.text.TextUtils.TruncateAt.END
            first.background = null
            first.setPadding(0, (2 * d).toInt(), 0, 0)
            first.typeface = Typeface.DEFAULT
            (first.layoutParams as? ViewGroup.MarginLayoutParams)?.setMargins(0, 0, 0, 0)
            textCol.addView(first)
        }

        val chevron = android.widget.ImageView(this).apply {
            setImageResource(R.drawable.ic_chevron_right_m3)
            setColorFilter(palette.textSecondary)
            val pad = (5 * d).toInt()
            setPadding(pad, pad, pad, pad)
            background = if (palette.glassSkin) {
                GlassSkin.surface(this@MainActivity, palette, 15f, raised = 0.35f, shadow = false, pill = true)
            } else {
                android.graphics.drawable.GradientDrawable().apply {
                    shape = android.graphics.drawable.GradientDrawable.OVAL
                    setColor(palette.surfaceElevated)
                }
            }
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            minimumHeight = (52 * d).toInt()
            addView(icon, LinearLayout.LayoutParams((46 * d).toInt(), (46 * d).toInt()).apply {
                marginEnd = (14 * d).toInt()
            })
            addView(textCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = (8 * d).toInt()
            })
            addView(chevron, LinearLayout.LayoutParams((30 * d).toInt(), (30 * d).toInt()))
        }
        header.foreground = android.graphics.drawable.RippleDrawable(
            android.content.res.ColorStateList.valueOf(
                androidx.core.graphics.ColorUtils.setAlphaComponent(palette.primary, 40)
            ),
            null,
            android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.WHITE)
                cornerRadius = 18f * d
            }
        )
        card.addView(header)

        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((4 * d).toInt(), (14 * d).toInt(), (4 * d).toInt(), 0)
            visibility = View.GONE
        }
        remaining.forEach { body.addView(it) }
        card.addView(body)

        header.setOnClickListener {
            (card.parent as? ViewGroup)?.let { android.transition.TransitionManager.beginDelayedTransition(it) }
            val expanded = body.visibility == View.VISIBLE
            body.visibility = if (expanded) View.GONE else View.VISIBLE
            chevron.animate().rotation(if (expanded) 0f else 90f).setDuration(180).start()
        }
    }

    private fun applyIconifyLayoutPolish() {
        val sections = listOf(
            pageStatusBar to "STATUS BAR",
            pageDock to "HOME DOCK",
            pageDisplay to "DISPLAY & FONT",
            pageGestures to "GESTURES",
            pageAbout to "SYSTEM & ABOUT"
        )
        val cleanStyle = ThemeEngine.resolvePalette(this).designStyle == AppPalette.MATERIAL_BLACK
        sections.forEach { (page, title) ->
            val header = TextView(this).apply {
                if (cleanStyle) {
                    text = title
                    textSize = 12f
                    letterSpacing = 0.12f
                    tag = "keep_text_color"
                    val pal = ThemeEngine.resolvePalette(this@MainActivity)
                    setTextColor(if (pal.glassSkin) pal.textSecondary else pal.accentText)
                    setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD))
                    setPadding(dpToPx(10), dpToPx(10), dpToPx(8), dpToPx(10))
                } else {
                    text = title
                    textSize = 11.5f
                    letterSpacing = 0.08f
                    alpha = 0.65f
                    setTypeface(typeface, Typeface.BOLD)
                    setPadding(dpToPx(6), dpToPx(2), dpToPx(6), dpToPx(8))
                }
            }
            page.addView(header, 0)
        }

        val palette = ThemeEngine.resolvePalette(this)
        val flat = palette.designStyle == AppPalette.MATERIAL_BLACK
        val badgeColors = listOf(
            Color.parseColor("#F43F5E"), // Ruby Red
            Color.parseColor("#3B82F6"), // Cobalt Blue
            Color.parseColor("#A855F7"), // Purple
            Color.parseColor("#EC4899"), // Magenta Pink
            Color.parseColor("#F59E0B")  // Amber
        )

        themedCards.forEachIndexed { cardIndex, card ->
            (card.layoutParams as? ViewGroup.MarginLayoutParams)?.let { lp ->
                lp.bottomMargin = dpToPx(12)
                card.layoutParams = lp
            }
            if (card !is LinearLayout || card.childCount < 2) return@forEachIndexed
            val firstChild = card.getChildAt(0)
            if (firstChild is TextView && firstChild.textSize >= 15f) {
                val titleText = firstChild.text?.toString().orEmpty()
                val iconRes = PlumpIcons.forTitle(titleText)
                val badgeColor = badgeColors[cardIndex % badgeColors.size]
                val statusLabel = when {
                    titleText.contains("Theme", true) -> if (ThemePaletteManager.getThemeMode(this) == AppThemeMode.LIGHT) "Light" else "Dark"
                    titleText.contains("Status", true) -> "Glass"
                    titleText.contains("Dock", true) -> "Blur"
                    titleText.contains("Spatial", true) -> "3D"
                    titleText.contains("Display", true) || titleText.contains("DPI", true) -> "DPI"
                    titleText.contains("Gesture", true) -> "Swipe"
                    else -> "Active"
                }

                val bodyViews = (1 until card.childCount).map { card.getChildAt(it) }
                card.removeViews(1, card.childCount - 1)
                card.removeViewAt(0)

                if (flat) {
                    buildUltraCardRow(card as LinearLayout, firstChild, bodyViews, cardIndex, statusLabel, iconRes, palette)
                    return@forEachIndexed
                }

                val rowHeader = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = android.view.Gravity.CENTER_VERTICAL
                    setPadding(0, dpToPx(2), 0, dpToPx(2))
                }
                // Colorful frosted glass circular badge
                val glassTop = androidx.core.graphics.ColorUtils.setAlphaComponent(
                    androidx.core.graphics.ColorUtils.blendARGB(badgeColor, Color.WHITE, 0.22f),
                    if (palette.isDark) 178 else 210
                )
                val glassBottom = androidx.core.graphics.ColorUtils.setAlphaComponent(
                    badgeColor,
                    if (palette.isDark) 120 else 165
                )
                val iconBadge = if (flat) android.widget.ImageView(this).apply {
                    // Flat: neutral rounded tile, accent-coloured icon, no gradient/glass.
                    setImageResource(iconRes)
                    setColorFilter(palette.accentText)
                    setPadding(dpToPx(10), dpToPx(10), dpToPx(10), dpToPx(10))
                    background = android.graphics.drawable.GradientDrawable().apply {
                        cornerRadius = dpToPx(12).toFloat()
                        setColor(palette.surfaceElevated)
                    }
                } else android.widget.ImageView(this).apply {
                    setImageResource(iconRes)
                    setColorFilter(Color.WHITE)
                    setPadding(dpToPx(10), dpToPx(10), dpToPx(10), dpToPx(10))
                    background = android.graphics.drawable.GradientDrawable(
                        android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                        intArrayOf(glassTop, glassBottom)
                    ).apply {
                        shape = android.graphics.drawable.GradientDrawable.OVAL
                        setStroke(
                            (1.3f * resources.displayMetrics.density).toInt().coerceAtLeast(1),
                            androidx.core.graphics.ColorUtils.setAlphaComponent(Color.WHITE, if (palette.isDark) 110 else 165)
                        )
                    }
                }
                val badgeSize = if (flat) dpToPx(40) else dpToPx(44)
                rowHeader.addView(iconBadge, LinearLayout.LayoutParams(badgeSize, badgeSize).apply {
                    marginEnd = dpToPx(if (flat) 14 else 12)
                })
                firstChild.setPadding(0, 0, 0, 0)
                firstChild.setTextColor(palette.textPrimary)
                if (flat) {
                    firstChild.textSize = 16f
                    firstChild.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL))
                }
                rowHeader.addView(firstChild, LinearLayout.LayoutParams(0, -2, 1f))

                val statusPill = if (flat) TextView(this).apply {
                    // Flat: plain secondary text instead of a coloured pill.
                    text = statusLabel
                    textSize = 13f
                    setTextColor(palette.textSecondary)
                } else TextView(this).apply {
                    text = statusLabel
                    textSize = 11f
                    setTypeface(typeface, Typeface.BOLD)
                    setTextColor(badgeColor)
                    setPadding(dpToPx(10), dpToPx(4), dpToPx(10), dpToPx(4))
                    background = android.graphics.drawable.GradientDrawable().apply {
                        setColor(androidx.core.graphics.ColorUtils.setAlphaComponent(badgeColor, if (palette.isDark) 34 else 24))
                        cornerRadius = dpToPx(12).toFloat()
                        setStroke(dpToPx(1), androidx.core.graphics.ColorUtils.setAlphaComponent(badgeColor, 82))
                    }
                }
                rowHeader.addView(statusPill, LinearLayout.LayoutParams(-2, -2).apply {
                    marginEnd = dpToPx(8)
                })

                val chevron = if (flat) TextView(this).apply {
                    text = "›"
                    textSize = 22f
                    gravity = android.view.Gravity.CENTER
                    setTextColor(palette.textSecondary)
                } else TextView(this).apply {
                    text = "›"
                    textSize = 15f
                    gravity = android.view.Gravity.CENTER
                    setTextColor(badgeColor)
                    background = android.graphics.drawable.GradientDrawable().apply {
                        shape = android.graphics.drawable.GradientDrawable.OVAL
                        setColor(androidx.core.graphics.ColorUtils.setAlphaComponent(badgeColor, if (palette.isDark) 30 else 22))
                        setStroke(dpToPx(1), androidx.core.graphics.ColorUtils.setAlphaComponent(badgeColor, 72))
                    }
                }
                rowHeader.addView(chevron, LinearLayout.LayoutParams(dpToPx(32), dpToPx(32)))
                card.addView(rowHeader)

                val bodyContainer = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(0, dpToPx(10), 0, 0)
                    visibility = View.GONE
                }
                bodyViews.forEach { bodyContainer.addView(it) }
                card.addView(bodyContainer)

                rowHeader.setOnClickListener {
                    (card.parent as? ViewGroup)?.let { parent ->
                        android.transition.TransitionManager.beginDelayedTransition(parent)
                    }
                    val expanded = bodyContainer.visibility == View.VISIBLE
                    bodyContainer.visibility = if (expanded) View.GONE else View.VISIBLE
                    if (flat) {
                        chevron.animate().rotation(if (expanded) 0f else 90f).setDuration(160).start()
                    } else {
                        chevron.text = if (expanded) "›" else "▾"
                    }
                }
            }
        }
    }

    private fun addCommonQuickActionsDropdown(page: LinearLayout) {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpToPx(14), dpToPx(11), dpToPx(14), dpToPx(11))
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dpToPx(12) }
        }
        themedCards += card
        val header = TextView(this).apply {
            text = "Quick actions"
            textSize = 12.5f
            alpha = 0.8f
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dpToPx(2), 0, 0, dpToPx(6))
        }
        card.addView(header)
        val actions = listOf(
            "Accessibility settings",
            "Default home app",
            "App info (Allow restricted)",
            "Theme Studio (UltraMx)",
            "Live full-screen preview",
            "Check OTA update"
        )
        val dropdown = ThemeEngine.createThemedDropdownButton(
            context = this,
            items = actions,
            initialIndex = 0,
            fixedTitle = "Quick Actions",
            showCheckmarkInPopup = false
        ) { position ->
            when (position) {
                0 -> runCatching { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                    .onFailure { toast("Could not open Accessibility Settings.") }
                1 -> if (!LauncherExtrasHelper.openDefaultHomeSettings(this@MainActivity)) {
                    toast("Could not open Default Home Settings.")
                }
                2 -> runCatching {
                    startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
                    )
                }.onFailure { toast("Could not open App Info.") }
                3 -> showThemePaletteDialog()
                4 -> showPreviewDialog()
                5 -> checkOtaInteractive()
            }
        }
        quickActionDropdowns += dropdown
        card.addView(dropdown.root, LinearLayout.LayoutParams(-1, -2))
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

    private fun newPreviewCard(
        container: ViewGroup,
        title: String,
        description: String,
        onStageCreated: (LinearLayout) -> Unit
    ): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpToPx(18), dpToPx(14), dpToPx(18), dpToPx(16))
            layoutParams = FrameLayout.LayoutParams(-1, -2)
        }
        themedCards += card

        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
        }
        val titleTv = TextView(this).apply {
            text = title
            textSize = 15f
            setTypeface(typeface, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        }
        val btnToggle = TextView(this).apply {
            text = if (livePreviewExpanded) "Hide" else "Show"
            textSize = 11.5f
            setTypeface(typeface, Typeface.BOLD)
            tag = "keep_text_color"
            setPadding(dpToPx(10), dpToPx(4), dpToPx(10), dpToPx(4))
            layoutParams = LinearLayout.LayoutParams(-2, -2).apply { marginStart = dpToPx(6) }
        }
        val btnExpand = TextView(this).apply {
            text = "Expand"
            textSize = 11.5f
            setTypeface(typeface, Typeface.BOLD)
            tag = "keep_text_color"
            setPadding(dpToPx(10), dpToPx(4), dpToPx(10), dpToPx(4))
            layoutParams = LinearLayout.LayoutParams(-2, -2).apply { marginStart = dpToPx(6) }
            setOnClickListener { showPreviewDialog() }
        }
        topRow.addView(titleTv)
        topRow.addView(btnToggle)
        topRow.addView(btnExpand)
        card.addView(topRow)

        val descTv = TextView(this).apply {
            text = description
            textSize = 11.5f
            alpha = 0.8f
            setPadding(0, dpToPx(2), 0, dpToPx(8))
        }
        card.addView(descTv)

        val bodyHolder = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = if (livePreviewExpanded) View.VISIBLE else View.GONE
        }
        onStageCreated(bodyHolder)
        card.addView(bodyHolder)

        fun syncToggleChrome() {
            val palette = ThemeEngine.resolvePalette(this)
            btnToggle.text = if (livePreviewExpanded) "Hide" else "Show"
            descTv.visibility = View.GONE
            bodyHolder.visibility = if (livePreviewExpanded) View.VISIBLE else View.GONE
            val clean = palette.designStyle == AppPalette.MATERIAL_BLACK
            listOf(btnToggle, btnExpand).forEach { pill ->
                pill.setTextColor(if (clean) palette.textPrimary else palette.accentText)
                if (clean) pill.setPadding(dpToPx(14), dpToPx(6), dpToPx(14), dpToPx(6))
                ThemeEngine.applyPillSurface(
                    pill,
                    if (clean) palette.surfaceElevated else palette.primaryContainer,
                    if (clean) palette.surfaceElevated else androidx.core.graphics.ColorUtils.setAlphaComponent(palette.accentText, 75),
                    999f,
                    palette.primary
                )
            }
        }
        card.setTag(R.id.rootContainer, Runnable { syncToggleChrome() })
        btnToggle.setOnClickListener {
            livePreviewExpanded = !livePreviewExpanded
            showFeaturePage(selectedFeaturePage)
        }
        syncToggleChrome()
        container.addView(card)
        return card
    }

    private fun invalidatePreviewBitmaps() {
        statusPreviewWallpaper?.setImageDrawable(null)
        dockPreviewWallpaper?.setImageDrawable(null)
        statusPreviewBlurImage?.setImageDrawable(null)
        dockPreviewBlurImage?.setImageDrawable(null)
        cachedPreviewWallpaper?.let { if (!it.isRecycled) it.recycle() }
        cachedPreviewWallpaper = null
        cachedDockBlurBitmap?.let { if (!it.isRecycled) it.recycle() }
        cachedDockBlurBitmap = null
        cachedDockBlurRadius = -1
        cachedStatusBlurBitmap?.let { if (!it.isRecycled) it.recycle() }
        cachedStatusBlurBitmap = null
        cachedStatusBlurRadius = -1
    }

    private fun getOrLoadPreviewWallpaperBitmap(): Bitmap {
        val existing = cachedPreviewWallpaper
        if (existing != null && !existing.isRecycled) return existing
        val loaded = WallpaperBlurRenderer.loadPreviewWallpaperBitmap(this, 560, 280)
        cachedPreviewWallpaper = loaded
        return loaded
    }

    private fun addStatusBarPreviewCard(container: ViewGroup): View {
        return newPreviewCard(
            container,
            "Live status bar preview",
            "Style, opacity, blur, height offset, bottom corners and divider update here live."
        ) { bodyHolder ->
            val stage = FrameLayout(this).apply {
                layoutParams = LinearLayout.LayoutParams(-1, dpToPx(88))
                clipToOutline = true
                outlineProvider = object : ViewOutlineProvider() {
                    override fun getOutline(view: View, outline: Outline) {
                        outline.setRoundRect(0, 0, view.width, view.height, dpToPx(16).toFloat())
                    }
                }
            }
            val wallpaper = ImageView(this).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
            }
            var scrimCornerPx = 0f
            val blurClip = FrameLayout(this).apply {
                clipToOutline = true
                outlineProvider = object : ViewOutlineProvider() {
                    override fun getOutline(view: View, outline: Outline) {
                        val scrim = statusPreviewScrim
                        val h = scrim?.height ?: dpToPx(36)
                        val r = scrimCornerPx.coerceAtLeast(0f)
                        outline.setRoundRect(0, -r.roundToInt(), view.width, h, r)
                    }
                }
            }
            val blurImage = ImageView(this).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
            }
            blurClip.addView(blurImage, FrameLayout.LayoutParams(-1, -1))

            val scrim = FrameLayout(this).apply {
                addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
                    blurClip.invalidateOutline()
                }
            }
            val tintView = View(this)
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
                tag = "keep_text_color"
            }
            val statusIndicators = TextView(this).apply {
                textSize = 10.5f
                gravity = android.view.Gravity.CENTER_VERTICAL
                setTypeface(typeface, Typeface.BOLD)
                maxLines = 1
                tag = "keep_text_color"
            }
            statusContent.addView(statusClock, LinearLayout.LayoutParams(0, -1, 1f))
            statusContent.addView(statusIndicators, LinearLayout.LayoutParams(-2, -1))
            val divider = View(this).apply {
                layoutParams = FrameLayout.LayoutParams(-1, dpToPx(1), android.view.Gravity.BOTTOM)
            }
            scrim.addView(tintView, FrameLayout.LayoutParams(-1, -1))
            scrim.addView(statusContent, FrameLayout.LayoutParams(-1, -1))
            scrim.addView(divider)

            val badge = TextView(this).apply {
                textSize = 10.5f
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(Color.WHITE)
                tag = "keep_text_color"
                setPadding(dpToPx(8), dpToPx(3), dpToPx(8), dpToPx(3))
                background = GradientDrawable().apply {
                    cornerRadius = dpToPx(99).toFloat()
                    setColor(0x78000000)
                }
            }

            stage.addView(wallpaper, FrameLayout.LayoutParams(-1, -1))
            stage.addView(blurClip, FrameLayout.LayoutParams(-1, -1))
            stage.addView(scrim, FrameLayout.LayoutParams(-1, dpToPx(36), android.view.Gravity.TOP))
            stage.addView(
                badge,
                FrameLayout.LayoutParams(-2, -2, android.view.Gravity.BOTTOM or android.view.Gravity.START).apply {
                    leftMargin = dpToPx(10)
                    bottomMargin = dpToPx(8)
                }
            )
            stage.setTag(R.id.tvStatusBarOverlayState, { r: Float ->
                scrimCornerPx = r
                blurClip.invalidateOutline()
            })

            bodyHolder.addView(stage)
            statusPreviewStage = stage
            statusPreviewWallpaper = wallpaper
            statusPreviewBlurClip = blurClip
            statusPreviewBlurImage = blurImage
            statusPreviewScrim = scrim
            statusPreviewTint = tintView
            statusPreviewText = statusIndicators
            statusPreviewClock = statusClock
            statusPreviewIndicators = statusIndicators
            statusPreviewDivider = divider
            statusPreviewBadge = badge
        }
    }

    private fun addDockPreviewCard(container: ViewGroup): View {
        return newPreviewCard(
            container,
            "Live home-screen dock preview",
            "Blur, tint, height, offset, margins, corners and icon layering update live as you slide."
        ) { bodyHolder ->
            val stage = FrameLayout(this).apply {
                layoutParams = LinearLayout.LayoutParams(-1, dpToPx(126))
                clipChildren = true
                clipToPadding = true
                clipToOutline = true
                outlineProvider = object : ViewOutlineProvider() {
                    override fun getOutline(view: View, outline: Outline) {
                        outline.setRoundRect(0, 0, view.width, view.height, dpToPx(18).toFloat())
                    }
                }
            }
            val wallpaper = ImageView(this).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
            }
            var dockCornerPx = dpToPx(20).toFloat()
            val pill = View(this)
            val blurClip = FrameLayout(this).apply {
                clipToOutline = true
                outlineProvider = object : ViewOutlineProvider() {
                    override fun getOutline(view: View, outline: Outline) {
                        if (pill.width > 0 && pill.height > 0) {
                            outline.setRoundRect(
                                pill.left,
                                pill.top,
                                pill.right,
                                pill.bottom,
                                dockCornerPx.coerceIn(0f, minOf(pill.width, pill.height) / 2f)
                            )
                        } else {
                            outline.setEmpty()
                        }
                    }
                }
            }
            pill.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
                blurClip.invalidateOutline()
            }
            val blurImage = ImageView(this).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
            }
            blurClip.addView(blurImage, FrameLayout.LayoutParams(-1, -1))

            val topLabel = TextView(this).apply {
                text = "HOME WALLPAPER"
                textSize = 10.5f
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(Color.WHITE)
                tag = "keep_text_color"
                setPadding(dpToPx(9), dpToPx(3), dpToPx(9), dpToPx(3))
                background = GradientDrawable().apply {
                    cornerRadius = dpToPx(99).toFloat()
                    setColor(0x78000000)
                }
            }
            val icons = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER
            }

            stage.addView(wallpaper, FrameLayout.LayoutParams(-1, -1))
            stage.addView(blurClip, FrameLayout.LayoutParams(-1, -1))
            stage.addView(pill)
            stage.addView(icons)
            stage.addView(
                topLabel,
                FrameLayout.LayoutParams(-2, -2, android.view.Gravity.TOP or android.view.Gravity.START).apply {
                    leftMargin = dpToPx(10)
                    topMargin = dpToPx(8)
                }
            )
            stage.setTag(R.id.tvDockOverlayState, { r: Float ->
                dockCornerPx = r
                blurClip.invalidateOutline()
            })

            bodyHolder.addView(stage)
            dockPreviewStage = stage
            dockPreviewWallpaper = wallpaper
            dockPreviewBlurClip = blurClip
            dockPreviewBlurImage = blurImage
            dockPreviewPill = pill
            dockPreviewIcons = icons
            dockPreviewStatus = topLabel
            refreshDockPreviewWallpaperAndIcons()
        }
    }

    /** Loads the user's picked wallpaper (or system/ambient artwork) plus real installed app icons. */
    private fun refreshDockPreviewWallpaperAndIcons() {
        val bmp = getOrLoadPreviewWallpaperBitmap()
        dockPreviewWallpaper?.setImageBitmap(bmp)
        statusPreviewWallpaper?.setImageBitmap(bmp)
        // Force blur cache refresh if source bitmap changed
        cachedDockBlurRadius = -1
        cachedStatusBlurRadius = -1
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
                elevation = dpToPx(3).toFloat()
            }, LinearLayout.LayoutParams(dpToPx(34), dpToPx(34)).apply {
                marginStart = dpToPx(6)
                marginEnd = dpToPx(6)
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
            capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true -> "5G"
            capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true -> "LAN"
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
            append(if (networkLabel == "Wi-Fi") "◉ " else if (networkLabel == "5G") "▮ " else "○ ")
            append(networkLabel)
            append("   ")
            append(if (charging) "⚡ " else "▰ ")
            append(percent?.let { "$it%" } ?: "—")
        }
    }

    private fun addDisplayPreviewCard(container: ViewGroup): View {
        return newPreviewCard(
            container,
            "Live display & typography preview",
            "Font scale and weight update this sample as you move their sliders."
        ) { bodyHolder ->
            val sample = TextView(this).apply {
                text = "Aa  Bb  123 • ColorOS 17\nThe quick brown fox jumps over the lazy dog"
                textSize = 17f
                setPadding(dpToPx(14), dpToPx(14), dpToPx(14), dpToPx(14))
            }
            themedInnerBoxes += sample
            val meta = TextView(this).apply {
                textSize = 11.5f
                alpha = 0.8f
                setPadding(0, dpToPx(6), 0, 0)
            }
            bodyHolder.addView(sample)
            bodyHolder.addView(meta)
            displayPreviewSample = sample
            displayPreviewMeta = meta
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun syncStatusBarPreview() {
        val scrim = statusPreviewScrim ?: return
        val cfg = StatusBarOverlayPrefs.load(this)
        val base = StatusBarOverlayPrefs.resolveBaseColor(this, cfg.style)
        val alpha = (cfg.opacityPercent / 90f * 255f).roundToInt().coerceIn(0, 255)
        val top = Color.argb(alpha, Color.red(base), Color.green(base), Color.blue(base))
        val bottomAlpha = if (cfg.style == StatusBarStyle.GRADIENT_FADE) 0 else (alpha * 0.78f).roundToInt()
        val bottom = Color.argb(bottomAlpha, Color.red(base), Color.green(base), Color.blue(base))
        val radius = dpToPx((cfg.bottomCornerRadiusDp * 0.75f).roundToInt()).toFloat()

        val previewBg = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(top, bottom)
        ).apply {
            cornerRadii = floatArrayOf(0f, 0f, 0f, 0f, radius, radius, radius, radius)
        }
        val previewRim = StatusBarOverlayPrefs.buildRimDrawable(cfg, radius, resources.displayMetrics.density)
        statusPreviewTint?.background =
            if (previewRim != null) android.graphics.drawable.LayerDrawable(arrayOf(previewBg, previewRim)) else previewBg
        val heightDp = (34f + cfg.heightOffsetDp * 0.22f).roundToInt().coerceIn(22, 82)
        scrim.layoutParams = FrameLayout.LayoutParams(-1, dpToPx(heightDp), android.view.Gravity.TOP)

        val src = getOrLoadPreviewWallpaperBitmap()
        if (cfg.blurRadius != cachedStatusBlurRadius) {
            statusPreviewBlurImage?.setImageDrawable(null)
            cachedStatusBlurBitmap?.let { if (!it.isRecycled) it.recycle() }
            cachedStatusBlurBitmap = WallpaperBlurRenderer.createBlurredPreviewBitmap(src, cfg.blurRadius)
            cachedStatusBlurRadius = cfg.blurRadius
        }
        statusPreviewBlurImage?.setImageBitmap(cachedStatusBlurBitmap)
        statusPreviewBlurClip?.visibility = if (cfg.blurRadius > 0) View.VISIBLE else View.GONE

        (statusPreviewStage?.getTag(R.id.tvStatusBarOverlayState) as? (Float) -> Unit)?.invoke(radius)
        statusPreviewBlurClip?.invalidateOutline()

        val textColor = if (cfg.style == StatusBarStyle.FROSTED_LIGHT) Color.DKGRAY else Color.WHITE
        statusPreviewClock?.setTextColor(textColor)
        statusPreviewText?.setTextColor(textColor)
        statusPreviewDivider?.apply {
            visibility = if (cfg.bottomDivider) View.VISIBLE else View.GONE
            setBackgroundColor(if (cfg.style == StatusBarStyle.FROSTED_LIGHT) Color.argb(85, 0, 0, 0) else Color.argb(110, 255, 255, 255))
        }
        val statePrefix = if (cfg.enabled) "ON" else "OFF (Preview)"
        statusPreviewBadge?.text = "$statePrefix  •  ${cfg.style.label}  •  ${cfg.blurRadius}px  •  ${cfg.opacityPercent}%"
        scrim.alpha = if (cfg.enabled) 1f else 0.78f
    }

    @Suppress("UNCHECKED_CAST")
    private fun syncDockPreview() {
        val pill = dockPreviewPill ?: return
        val cfg = LauncherDockPrefs.load(this)
        val colors = LauncherDockPrefs.resolveGradientColors(this, cfg.style, cfg.opacityPercent)
        val cornerPx = dpToPx((cfg.cornerRadiusDp * 0.65f).roundToInt().coerceIn(0, 44)).toFloat()
        pill.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, colors).apply {
            cornerRadius = cornerPx
            if (cfg.glassBorder) setStroke(LauncherDockPrefs.borderWidthPx(cfg, resources.displayMetrics.density), LauncherDockPrefs.resolveBorderColor(cfg))
        }
        val margin = dpToPx((cfg.horizontalMarginDp * 0.40f).roundToInt().coerceIn(0, 72))
        val height = dpToPx((cfg.heightDp * 0.48f).roundToInt().coerceIn(22, 92))
        val bottom = dpToPx((10f + cfg.bottomOffsetDp * 0.18f).roundToInt().coerceIn(0, 48))

        pill.layoutParams = FrameLayout.LayoutParams(
            -1,
            height,
            android.view.Gravity.BOTTOM or android.view.Gravity.CENTER_HORIZONTAL
        ).apply {
            leftMargin = margin
            rightMargin = margin
            bottomMargin = bottom
        }
        pill.alpha = if (cfg.enabled) 1f else 0.72f

        val src = getOrLoadPreviewWallpaperBitmap()
        if (cfg.blurRadius != cachedDockBlurRadius) {
            dockPreviewBlurImage?.setImageDrawable(null)
            cachedDockBlurBitmap?.let { if (!it.isRecycled) it.recycle() }
            cachedDockBlurBitmap = WallpaperBlurRenderer.createBlurredPreviewBitmap(src, cfg.blurRadius)
            cachedDockBlurRadius = cfg.blurRadius
        }
        dockPreviewBlurImage?.setImageBitmap(cachedDockBlurBitmap)
        dockPreviewBlurClip?.visibility = if (cfg.blurRadius > 0) View.VISIBLE else View.GONE
        dockPreviewBlurClip?.alpha = if (cfg.enabled) 1f else 0.72f

        val icons = dockPreviewIcons
        icons?.layoutParams = FrameLayout.LayoutParams(
            -1,
            height,
            android.view.Gravity.BOTTOM or android.view.Gravity.CENTER_HORIZONTAL
        ).apply {
            leftMargin = margin
            rightMargin = margin
            bottomMargin = bottom
        }
        val iconsAbove = cfg.iconsForeground || cfg.renderMode == DockRenderMode.WALLPAPER
        dockPreviewBlurClip?.translationZ = dpToPx(1).toFloat()
        pill.translationZ = dpToPx(if (iconsAbove) 2 else 6).toFloat()
        icons?.translationZ = dpToPx(if (iconsAbove) 8 else 3).toFloat()
        icons?.alpha = if (iconsAbove) 1f else 0.85f

        (dockPreviewStage?.getTag(R.id.tvDockOverlayState) as? (Float) -> Unit)?.invoke(cornerPx)
        dockPreviewBlurClip?.invalidateOutline()
        val statePrefix = if (cfg.enabled) "ON" else "OFF (Preview)"
        val modeLabel = if (iconsAbove) "Behind icons" else "Overlay (tints icons)"
        dockPreviewStatus?.text = "$statePrefix  •  $modeLabel  •  ${cfg.blurRadius}px  •  ${cfg.opacityPercent}%"
    }

    private fun syncDisplayPreview() {
        val sample = displayPreviewSample ?: return
        val scale = if (::sliderFontScale.isInitialized) sliderFontScale.value / 100f else 1f
        val weight = if (::sliderFontWeight.isInitialized) sliderFontWeight.value.roundToInt() else 0
        val dpi = if (::sliderDpi.isInitialized) sliderDpi.value.roundToInt() else resources.displayMetrics.densityDpi
        sample.textSize = (17f * scale).coerceIn(11f, 32f)
        sample.typeface = Typeface.create(
            tvFontPreviewSample.typeface ?: Typeface.DEFAULT,
            if (weight > 100) Typeface.BOLD else Typeface.NORMAL
        )
        displayPreviewMeta?.text = "Preview settings  •  DPI $dpi  •  Font scale ${String.format(Locale.US, "%.2fx", scale)}  •  Weight $weight"
    }

    private fun getFeatureOptionMode(): String =
        getSharedPreferences("app_ui_preferences", Context.MODE_PRIVATE).getString("feature_option_mode_v2", "dropdown") ?: "dropdown"

    /**
     * Adds a per-setting UltraMx themed dropdown / stepper presentation without replacing the original ChipGroups.
     */
    private fun setupFeatureOptionSelectors() {
        optionSelectors.clear()
        val groups = listOf(
            chipsDockStyle, chipsStatusBarStyle,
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
                visibility = View.GONE
            }
            val checkedIndex = options.indexOfFirst { it.id == group.checkedChipId }.takeIf { it >= 0 } ?: 0
            val title = TextView(this).apply {
                textSize = 14f
                setTypeface(typeface, Typeface.BOLD)
                layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
                maxLines = 1
            }
            fun navButton(symbol: String, description: String) = MaterialButton(this).apply {
                text = symbol
                textSize = 21f
                minWidth = dpToPx(42)
                minimumWidth = dpToPx(42)
                setPadding(0, 0, 0, 0)
                cornerRadius = dpToPx(12)
                contentDescription = description
            }
            val previous = navButton("‹", "Previous option")
            val next = navButton("›", "Next option")

            lateinit var selector: OptionSelector
            fun choose(index: Int) {
                val safe = index.coerceIn(0, options.lastIndex)
                selector.selectedIndex = safe
                options[safe].performClick()
                title.text = options[safe].text
                previous.isEnabled = safe > 0
                next.isEnabled = safe < options.lastIndex
                selector.dropdown.setSelectedIndex(safe)
            }

            val dropdown = ThemeEngine.createThemedDropdownButton(
                context = this,
                items = options.map { it.text.toString() },
                initialIndex = checkedIndex
            ) { position ->
                if (selector.selectedIndex != position) choose(position)
            }
            selector = OptionSelector(group, options, wrapper, selectorRow, dropdown, title, previous, next, checkedIndex)

            previous.setOnClickListener { choose(selector.selectedIndex - 1) }
            next.setOnClickListener { choose(selector.selectedIndex + 1) }

            selectorRow.addView(dropdown.root, LinearLayout.LayoutParams(-1, -2))
            selectorRow.addView(title)
            selectorRow.addView(previous, LinearLayout.LayoutParams(dpToPx(42), dpToPx(42)).apply { marginStart = dpToPx(6) })
            selectorRow.addView(next, LinearLayout.LayoutParams(dpToPx(42), dpToPx(42)).apply { marginStart = dpToPx(6) })
            parent.removeView(group)
            wrapper.addView(group, LinearLayout.LayoutParams(-1, -2))
            wrapper.addView(selectorRow, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dpToPx(4) })
            parent.addView(wrapper, originalIndex, ViewGroup.LayoutParams(-1, -2))
            optionSelectors += selector

            title.text = options[checkedIndex].text
            previous.isEnabled = checkedIndex > 0
            next.isEnabled = checkedIndex < options.lastIndex
        }
        updateFeatureOptionMode()
    }

    private fun syncOptionSelectorsFromChips() {
        optionSelectors.forEach { selector ->
            val idx = selector.options.indexOfFirst { it.id == selector.group.checkedChipId }
            if (idx >= 0) {
                selector.selectedIndex = idx
                selector.dropdown.setSelectedIndex(idx)
                selector.title.text = selector.options[idx].text
                selector.previous.isEnabled = idx > 0
                selector.next.isEnabled = idx < selector.options.lastIndex
            }
        }
    }

    private fun updateFeatureOptionMode() {
        when (getFeatureOptionMode()) {
            "dropdown" -> optionSelectors.forEach { selector ->
                selector.group.visibility = View.GONE
                selector.wrapper.visibility = View.VISIBLE
                selector.selectorRow.visibility = View.VISIBLE
                selector.dropdown.root.visibility = View.VISIBLE
                selector.title.visibility = View.GONE
                selector.previous.visibility = View.GONE
                selector.next.visibility = View.GONE
            }
            "page" -> optionSelectors.forEach { selector ->
                selector.group.visibility = View.GONE
                selector.wrapper.visibility = View.VISIBLE
                selector.selectorRow.visibility = View.VISIBLE
                selector.dropdown.root.visibility = View.GONE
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
            setPadding(dpToPx(12), dpToPx(8), dpToPx(12), dpToPx(8))
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply {
                leftMargin = dpToPx(16)
                rightMargin = dpToPx(16)
                topMargin = dpToPx(4)
                bottomMargin = dpToPx(8)
            }
        }
        featureNavigationTitle = TextView(this).apply {
            textSize = 15f
            setTypeface(typeface, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        }
        val sectionLabels = listOf("Status bar", "Dock", "Display", "Gestures", "About")
        val navDropdown = ThemeEngine.createThemedDropdownButton(
            context = this,
            items = sectionLabels,
            initialIndex = selectedFeaturePage
        ) { position ->
            if (getFeatureNavigationMode() == "dropdown") showFeaturePage(position)
        }
        featureNavigationDropdown = navDropdown

        featurePreviousButton = MaterialButton(this).apply {
            cornerRadius = dpToPx(14)
            strokeWidth = dpToPx(1)
            text = "‹"
            textSize = 22f
            minWidth = dpToPx(44)
            minimumWidth = dpToPx(44)
            setPadding(0, 0, 0, 0)
            contentDescription = "Previous section"
            setOnClickListener { showFeaturePage((selectedFeaturePage - 1).coerceAtLeast(0)) }
        }
        featureNextButton = MaterialButton(this).apply {
            cornerRadius = dpToPx(14)
            strokeWidth = dpToPx(1)
            text = "›"
            textSize = 22f
            minWidth = dpToPx(44)
            minimumWidth = dpToPx(44)
            setPadding(0, 0, 0, 0)
            contentDescription = "Next section"
            setOnClickListener { showFeaturePage((selectedFeaturePage + 1).coerceAtMost(4)) }
        }
        featureNavigationBar.addView(featureNavigationTitle)
        featureNavigationBar.addView(navDropdown.root, LinearLayout.LayoutParams(0, -2, 1f))
        featureNavigationBar.addView(featurePreviousButton, LinearLayout.LayoutParams(dpToPx(44), dpToPx(42)).apply { marginStart = dpToPx(6) })
        featureNavigationBar.addView(featureNextButton, LinearLayout.LayoutParams(dpToPx(44), dpToPx(42)).apply { marginStart = dpToPx(6) })
        val insertIndex = if (::livePreviewHost.isInitialized) host.indexOfChild(livePreviewHost) else host.indexOfChild(scrollView)
        host.addView(featureNavigationBar, insertIndex.coerceAtLeast(0))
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
        featureNavigationDropdown?.root?.visibility = if (dropdown) View.VISIBLE else View.GONE
        featurePreviousButton.visibility = if (dropdown) View.GONE else View.VISIBLE
        featureNextButton.visibility = if (dropdown) View.GONE else View.VISIBLE
        featurePreviousButton.isEnabled = selectedFeaturePage > 0
        featureNextButton.isEnabled = selectedFeaturePage < 4
        featureNavigationTitle.text = listOf("Status bar", "Dock", "Display", "Gestures", "About")[selectedFeaturePage]
    }

    private fun showFeaturePage(position: Int) {
        selectedFeaturePage = position.coerceIn(0, 4)
        pageStatusBar.visibility = if (selectedFeaturePage == 0) View.VISIBLE else View.GONE
        pageDock.visibility = if (selectedFeaturePage == 1) View.VISIBLE else View.GONE
        pageDisplay.visibility = if (selectedFeaturePage == 2) View.VISIBLE else View.GONE
        pageGestures.visibility = if (selectedFeaturePage == 3) View.VISIBLE else View.GONE
        pageAbout.visibility = if (selectedFeaturePage == 4) View.VISIBLE else View.GONE

        if (::livePreviewHost.isInitialized) {
            livePreviewHost.visibility = if (selectedFeaturePage <= 2) View.VISIBLE else View.GONE
            statusPreviewCard?.visibility = if (selectedFeaturePage == 0) View.VISIBLE else View.GONE
            dockPreviewCard?.visibility = if (selectedFeaturePage == 1) View.VISIBLE else View.GONE
            displayPreviewCard?.visibility = if (selectedFeaturePage == 2) View.VISIBLE else View.GONE
            listOfNotNull(statusPreviewCard, dockPreviewCard, displayPreviewCard).forEach { card ->
                (card.getTag(R.id.rootContainer) as? Runnable)?.run()
            }
        }
        when (selectedFeaturePage) {
            0 -> syncStatusBarPreview()
            1 -> syncDockPreview()
            2 -> syncDisplayPreview()
            3 -> if (::gestureTabController.isInitialized) gestureTabController.refreshStatus()
        }

        if (::featureNavigationBar.isInitialized) {
            updateFeatureNavigationMode()
            featureNavigationDropdown?.setSelectedIndex(selectedFeaturePage)
        }
        scrollView.smoothScrollTo(0, 0)
        animatePageIn(listOf(pageStatusBar, pageDock, pageDisplay, pageGestures, pageAbout)[selectedFeaturePage])
    }

    private var lastAnimatedPage: View? = null

    /** Cards glide up and fade in one after another when a tab opens. */
    private fun animatePageIn(page: ViewGroup) {
        if (lastAnimatedPage === page) return
        lastAnimatedPage = page
        val shift = dpToPx(18).toFloat()
        var delay = 0L
        for (i in 0 until page.childCount) {
            val child = page.getChildAt(i)
            if (child.visibility != View.VISIBLE) continue
            child.animate().cancel()
            child.alpha = 0f
            child.translationY = shift
            child.animate()
                .alpha(1f).translationY(0f)
                .setStartDelay(delay).setDuration(260L)
                .setInterpolator(android.view.animation.DecelerateInterpolator(1.6f))
                .start()
            delay = (delay + 35L).coerceAtMost(210L)
        }
    }

    private fun applyShizukuTabVisibility() {
        val show = getSharedPreferences("ui_preferences", MODE_PRIVATE)
            .getBoolean("show_shizuku_features", false)
        shizukuFeatureCards.forEach { card ->
            card.visibility = if (show) View.VISIBLE else View.GONE
        }
        val shizukuIds = listOf(
            R.id.tvPermShizuku,
            R.id.btnConnectShizuku,
            R.id.btnGrantSecureViaShizuku,
            R.id.chipsNetworkMode,
            R.id.chipsSimSlot
        )
        themedCards.forEach { card ->
            if (shizukuIds.any { id -> card.findViewById<View>(id) != null }) {
                card.visibility = if (show) View.VISIBLE else View.GONE
            }
        }
    }

    private fun showPreviewDialog() {
        val dock = LauncherDockPrefs.load(this)
        val status = StatusBarOverlayPrefs.load(this)
        val palette = ThemeEngine.resolvePalette(this)
        val previewRoot = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpToPx(16), dpToPx(12), dpToPx(16), dpToPx(12))
        }
        val phoneStage = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(-1, dpToPx(360))
            clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, dpToPx(22).toFloat())
                }
            }
        }
        val wpBitmap = getOrLoadPreviewWallpaperBitmap()
        val wpImage = ImageView(this).apply {
            setImageBitmap(wpBitmap)
            scaleType = ImageView.ScaleType.CENTER_CROP
        }
        phoneStage.addView(wpImage, FrameLayout.LayoutParams(-1, -1))

        // Top Status Bar Blur + Tint preview
        val sbHeight = dpToPx((38f + status.heightOffsetDp * 0.25f).roundToInt().coerceIn(24, 90))
        val sbCorner = dpToPx((status.bottomCornerRadiusDp * 0.8f).roundToInt()).toFloat()
        val sbClip = FrameLayout(this).apply {
            clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setRoundRect(0, -sbCorner.roundToInt(), view.width, sbHeight, sbCorner)
                }
            }
        }
        if (status.blurRadius > 0) {
            sbClip.addView(ImageView(this).apply {
                setImageBitmap(WallpaperBlurRenderer.createBlurredPreviewBitmap(wpBitmap, status.blurRadius))
                scaleType = ImageView.ScaleType.CENTER_CROP
            }, FrameLayout.LayoutParams(-1, -1))
        }
        val sbBase = StatusBarOverlayPrefs.resolveBaseColor(this, status.style)
        val sbAlpha = (status.opacityPercent / 90f * 255f).roundToInt().coerceIn(0, 255)
        val sbTop = Color.argb(sbAlpha, Color.red(sbBase), Color.green(sbBase), Color.blue(sbBase))
        val sbBot = Color.argb(if (status.style == StatusBarStyle.GRADIENT_FADE) 0 else (sbAlpha * 0.78f).roundToInt(), Color.red(sbBase), Color.green(sbBase), Color.blue(sbBase))
        val sbTint = FrameLayout(this).apply {
            val sbBg = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(sbTop, sbBot)).apply {
                cornerRadii = floatArrayOf(0f, 0f, 0f, 0f, sbCorner, sbCorner, sbCorner, sbCorner)
            }
            val sbRim = StatusBarOverlayPrefs.buildRimDrawable(status, sbCorner, resources.displayMetrics.density)
            background = if (sbRim != null) android.graphics.drawable.LayerDrawable(arrayOf(sbBg, sbRim)) else sbBg
            setPadding(dpToPx(14), dpToPx(6), dpToPx(14), dpToPx(6))
        }
        val sbTextColor = if (status.style == StatusBarStyle.FROSTED_LIGHT) Color.DKGRAY else Color.WHITE
        val sbRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER_VERTICAL }
        sbRow.addView(TextClock(this).apply {
            format12Hour = "h:mm"; format24Hour = "HH:mm"; textSize = 12f; setTextColor(sbTextColor); setTypeface(typeface, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        })
        sbRow.addView(TextView(this).apply {
            text = statusPreviewIndicators?.text ?: "5G • 100%"
            textSize = 10.5f; setTextColor(sbTextColor); setTypeface(typeface, Typeface.BOLD)
        })
        sbTint.addView(sbRow, FrameLayout.LayoutParams(-1, -1))
        if (status.bottomDivider) {
            sbTint.addView(View(this).apply {
                setBackgroundColor(if (status.style == StatusBarStyle.FROSTED_LIGHT) Color.argb(90, 0, 0, 0) else Color.argb(115, 255, 255, 255))
            }, FrameLayout.LayoutParams(-1, dpToPx(1), android.view.Gravity.BOTTOM))
        }
        phoneStage.addView(sbClip, FrameLayout.LayoutParams(-1, -1))
        phoneStage.addView(sbTint, FrameLayout.LayoutParams(-1, sbHeight, android.view.Gravity.TOP))

        // Center home hint
        phoneStage.addView(TextView(this).apply {
            text = "Home Screen Mockup\n(Your real ColorOS icons sit above the blurred dock)"
            gravity = android.view.Gravity.CENTER
            textSize = 12.5f
            setTextColor(Color.WHITE)
            setShadowLayer(4f, 0f, 1f, Color.BLACK)
        }, FrameLayout.LayoutParams(-2, -2, android.view.Gravity.CENTER))

        // Bottom Dock Blur + Tint + Icons preview
        val dockH = dpToPx((dock.heightDp * 0.65f).roundToInt().coerceIn(28, 120))
        val dockMargin = dpToPx((dock.horizontalMarginDp * 0.45f).roundToInt().coerceIn(0, 76))
        val dockBottom = dpToPx((12f + dock.bottomOffsetDp * 0.25f).roundToInt().coerceIn(0, 64))
        val dockCorner = dpToPx((dock.cornerRadiusDp * 0.72f).roundToInt().coerceIn(0, 48)).toFloat()

        val dockPill = View(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                LauncherDockPrefs.resolveGradientColors(this@MainActivity, dock.style, dock.opacityPercent)
            ).apply {
                cornerRadius = dockCorner
                if (dock.glassBorder) setStroke(LauncherDockPrefs.borderWidthPx(dock, resources.displayMetrics.density), LauncherDockPrefs.resolveBorderColor(dock))
            }
        }
        val dockBlurClip = FrameLayout(this).apply {
            clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    if (dockPill.width > 0 && dockPill.height > 0) {
                        outline.setRoundRect(
                            dockPill.left, dockPill.top, dockPill.right, dockPill.bottom,
                            dockCorner.coerceIn(0f, minOf(dockPill.width, dockPill.height) / 2f)
                        )
                    } else outline.setEmpty()
                }
            }
        }
        dockPill.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> dockBlurClip.invalidateOutline() }
        if (dock.blurRadius > 0) {
            dockBlurClip.addView(ImageView(this).apply {
                setImageBitmap(WallpaperBlurRenderer.createBlurredPreviewBitmap(wpBitmap, dock.blurRadius))
                scaleType = ImageView.ScaleType.CENTER_CROP
            }, FrameLayout.LayoutParams(-1, -1))
        }
        phoneStage.addView(dockBlurClip, FrameLayout.LayoutParams(-1, -1))
        phoneStage.addView(
            dockPill,
            FrameLayout.LayoutParams(-1, dockH, android.view.Gravity.BOTTOM or android.view.Gravity.CENTER_HORIZONTAL).apply {
                leftMargin = dockMargin; rightMargin = dockMargin; bottomMargin = dockBottom
            }
        )
        // Mirror dock icons
        val modalIcons = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER
            translationZ = dpToPx(8).toFloat()
        }
        dockPreviewIcons?.let { srcRow ->
            for (i in 0 until srcRow.childCount) {
                val srcImg = srcRow.getChildAt(i) as? ImageView ?: continue
                modalIcons.addView(ImageView(this).apply {
                    setImageDrawable(srcImg.drawable?.constantState?.newDrawable(resources)?.mutate() ?: srcImg.drawable)
                    scaleType = ImageView.ScaleType.FIT_CENTER
                }, LinearLayout.LayoutParams(dpToPx(36), dpToPx(36)).apply {
                    marginStart = dpToPx(7); marginEnd = dpToPx(7)
                })
            }
        }
        phoneStage.addView(
            modalIcons,
            FrameLayout.LayoutParams(-1, dockH, android.view.Gravity.BOTTOM or android.view.Gravity.CENTER_HORIZONTAL).apply {
                leftMargin = dockMargin; rightMargin = dockMargin; bottomMargin = dockBottom
            }
        )

        val details = TextView(this).apply {
            text = "Dock (${dock.renderMode.label}): ${dock.style.label} • ${dock.blurRadius}px blur • ${dock.opacityPercent}% • h=${dock.heightDp}dp\n" +
                "Status bar: ${status.style.label} • ${status.blurRadius}px blur • ${status.opacityPercent}% • offset=${status.heightOffsetDp}dp\n" +
                "DPI: ${resources.displayMetrics.densityDpi} • sw${resources.configuration.smallestScreenWidthDp}dp"
            textSize = 12f
            setTextColor(palette.textSecondary)
            setPadding(0, dpToPx(12), 0, 0)
        }
        previewRoot.addView(phoneStage)
        previewRoot.addView(details)
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle("Live full-screen preview")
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
        addAboutCard("What's included", "DPI checker and editor • Live dock preview • ColorOS / Liquid Glass themes • Safe DPI reset.")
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
        val palette = ThemeEngine.resolvePalette(this)
        val progressBarHeight = ThemePaletteManager.getProgressThicknessDp(this)
        val progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            isIndeterminate = false
            max = 100
            progress = 0
            progressDrawable = ThemeEngine.createProgressDrawable(
                resources.displayMetrics.density,
                progressBarHeight,
                palette.primary,
                androidx.core.graphics.ColorUtils.setAlphaComponent(palette.textSecondary, 56)
            )
        }
        box.addView(statusText)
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
        if (service != null && isShizukuModeOn()) {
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

    /** Shizuku tools, wording and connections only exist when the user turns this on. */
    private fun isShizukuModeOn(): Boolean =
        getSharedPreferences("ui_preferences", MODE_PRIVATE).getBoolean("show_shizuku_features", false)

    private fun bindShizukuServiceIfReady() {
        if (!isShizukuModeOn()) return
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
        if (::gestureTabController.isInitialized) {
            gestureTabController.syncFromPrefs()
        }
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
            tvDockOpacity.text = "Tint opacity · $snappedOpacity%"

            val snappedBlur = ((cfg.blurRadius / 2f).roundToInt() * 2).coerceIn(0, 150)
            sliderDockBlur.value = snappedBlur.toFloat()
            tvDockBlur.text = "Blur · $snappedBlur px"

            val snappedHeight = ((cfg.heightDp / 2f).roundToInt() * 2).coerceIn(20, 250)
            sliderDockHeight.value = snappedHeight.toFloat()
            tvDockHeight.text = "Height · $snappedHeight dp"

            val snappedOffset = ((cfg.bottomOffsetDp / 2f).roundToInt() * 2).coerceIn(-250, 250)
            sliderDockBottomOffset.value = snappedOffset.toFloat()
            val sign = if (snappedOffset > 0) "+" else ""
            tvDockBottomOffset.text = "Bottom offset · ${sign}${snappedOffset} dp"

            val snappedMargin = ((cfg.horizontalMarginDp / 2f).roundToInt() * 2).coerceIn(-40, 250)
            sliderDockMargin.value = snappedMargin.toFloat()
            tvDockMargin.text = "Side margin · $snappedMargin dp"

            val snappedCorner = ((cfg.cornerRadiusDp / 2f).roundToInt() * 2).coerceIn(0, 100)
            sliderDockCornerRadius.value = snappedCorner.toFloat()
            tvDockCornerRadius.text = "Corner radius · $snappedCorner dp"

            switchDockBorder.isChecked = cfg.glassBorder
            val snappedRimOpacity = ((cfg.borderOpacityPercent / 5f).roundToInt() * 5).coerceIn(0, 100)
            sliderDockBorderOpacity.value = snappedRimOpacity.toFloat()
            tvDockBorderOpacity.text = "Rim opacity · $snappedRimOpacity%"
            val snappedRimWidth = ((cfg.borderWidthDp * 10f).roundToInt() / 10f).coerceIn(0.1f, 6f)
            sliderDockBorderWidth.value = snappedRimWidth
            tvDockBorderWidth.text = "Rim width · ${"%.1f".format(snappedRimWidth)} dp"
            (if (cfg.glassBorder) View.VISIBLE else View.GONE).let { sliderDockBorderOpacity.visibility = it; tvDockBorderOpacity.visibility = it }
            (if (cfg.glassBorder) View.VISIBLE else View.GONE).let { sliderDockBorderWidth.visibility = it; tvDockBorderWidth.visibility = it }
            switchDockHomeOnly.isChecked = cfg.homeScreenOnly
            switchDockIconsForeground.isChecked = cfg.iconsForeground
            updateDockModeStatus(cfg)
            switchDockHideInAppDrawer.isChecked = cfg.hideInAppDrawer
            switchDockAutoHideLandscape.isChecked = cfg.autoHideLandscape
            syncDockPreview()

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
        syncOptionSelectorsFromChips()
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
            tvStatusBarOpacity.text = "Opacity · $snappedOpacity%"

            val snappedBlur = ((cfg.blurRadius / 2f).roundToInt() * 2).coerceIn(0, 150)
            sliderStatusBarBlur.value = snappedBlur.toFloat()
            tvStatusBarBlur.text = "Blur · $snappedBlur px"

            val offset = ((cfg.heightOffsetDp / 2f).roundToInt() * 2).coerceIn(-24, 250)
            sliderStatusBarHeightOffset.value = offset.toFloat()
            val sign = if (offset > 0) "+" else ""
            tvStatusBarHeightOffset.text = "Height offset · ${sign}${offset} dp"

            val snappedCorner = ((cfg.bottomCornerRadiusDp / 2f).roundToInt() * 2).coerceIn(0, 48)
            sliderStatusBarCornerRadius.value = snappedCorner.toFloat()
            tvStatusBarCornerRadius.text = "Bottom corners · $snappedCorner dp"

            switchStatusBarDivider.isChecked = cfg.bottomDivider
            switchStatusBarRim.isChecked = cfg.borderRim
            val sbRimOpacity = ((cfg.borderOpacityPercent / 5f).roundToInt() * 5).coerceIn(0, 100)
            sliderStatusBarRimOpacity.value = sbRimOpacity.toFloat()
            tvStatusBarRimOpacity.text = "Rim opacity · $sbRimOpacity%"
            val sbRimWidth = ((cfg.borderWidthDp * 10f).roundToInt() / 10f).coerceIn(0.1f, 6f)
            sliderStatusBarRimWidth.value = sbRimWidth
            tvStatusBarRimWidth.text = "Rim width · ${"%.1f".format(sbRimWidth)} dp"
            (if (cfg.borderRim) View.VISIBLE else View.GONE).let { sliderStatusBarRimOpacity.visibility = it; tvStatusBarRimOpacity.visibility = it }
            (if (cfg.borderRim) View.VISIBLE else View.GONE).let { sliderStatusBarRimWidth.visibility = it; tvStatusBarRimWidth.visibility = it }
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
        syncOptionSelectorsFromChips()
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

        val behindIcons = dockCfg.renderMode == DockRenderMode.WALLPAPER
        tvDockOverlayState.text = when {
            !dockEnabled -> "Off"
            behindIcons && isDockLiveWallpaperActive() -> "On · behind icons"
            behindIcons -> "Needs the live wallpaper (tap Set Wallpaper)"
            !accEnabled -> "Turn on the accessibility service to show it"
            StatusBarOverlayService.isRunning() -> "On · home screen"
            else -> "Starting…"
        }

        tvDockWallpaperStatus.text = buildString {
            append(if (hasCustomWp) "Photo saved" else "No photo yet (tap Pick Photo)")
            append(" · Live wallpaper ")
            append(if (isDockLiveWallpaperActive()) "on" else "off")
        }

        tvStatusBarOverlayState.text = when {
            !accEnabled -> "Turn on the accessibility service to show it"
            sbEnabled && StatusBarOverlayService.isRunning() -> "On"
            sbEnabled -> "Starting…"
            else -> "Off"
        }

        val shizukuRunning = isShizukuModeOn() && Shizuku.pingBinder()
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
        if (::gestureTabController.isInitialized) {
            gestureTabController.refreshStatus()
        }
    }

    private fun selectedSimSlot(): Int =
        if (chipsSimSlot.checkedChipId == R.id.chipSim2) 1 else 0

    private fun refreshNetworkStatus() {
        val service = shellService
        val carriers = NetworkModeHelper.readCarrierNames(service)
        chipSim1.text = "SIM 1 (${carriers[0]})"
        chipSim2.text = "SIM 2 (${carriers[1]})"

        if (service == null) {
            tvNetworkStatus.text = "SIM 1: ${carriers[0]} | SIM 2: ${carriers[1]}" +
                if (isShizukuModeOn()) "\nConnect Shizuku to read/switch 3G/4G/5G." else ""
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
                    syncOptionSelectorsFromChips()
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

    private fun isDockLiveWallpaperActive(): Boolean = runCatching {
        WallpaperManager.getInstance(this).wallpaperInfo?.serviceName == DockWallpaperService::class.java.name
    }.getOrDefault(false)

    /**
     * Behind-icons dock: the dock is painted by our live wallpaper, underneath the launcher's
     * icons, so the icons are never tinted. The live wallpaper needs the home photo to draw on,
     * so capture the current wallpaper (or ask for it) before opening the system picker.
     */
    private fun startDockBehindIconsFlow() {
        val cur = LauncherDockPrefs.load(this)
        if (!cur.enabled || !cur.iconsForeground || cur.renderMode != DockRenderMode.WALLPAPER) {
            LauncherDockPrefs.save(
                this,
                cur.copy(enabled = true, iconsForeground = true, renderMode = DockRenderMode.WALLPAPER)
            )
            syncDockOverlayUi()
        }
        if (!WallpaperBlurRenderer.hasCustomWallpaper(this) && !isDockLiveWallpaperActive()) {
            WallpaperBlurRenderer.captureSystemWallpaper(this)
        }
        if (!WallpaperBlurRenderer.hasCustomWallpaper(this)) {
            toast("Pick your home-screen wallpaper photo. The dock is drawn on top of it, behind your icons.")
            applyLiveWallpaperAfterPick = true
            runCatching { wallpaperPickerLauncher.launch(arrayOf("image/*")) }
                .onFailure { applyLiveWallpaperAfterPick = false; launchDockLiveWallpaperPicker() }
            return
        }
        launchDockLiveWallpaperPicker()
    }

    private fun launchDockLiveWallpaperPicker() {
        if (isDockLiveWallpaperActive()) {
            DockWallpaperService.refreshIfRunning()
            syncDockOverlayUi()
            toast("Dock is drawn behind your icons.")
            return
        }
        val directIntent = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).apply {
            putExtra(
                WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
                ComponentName(this@MainActivity, DockWallpaperService::class.java)
            )
        }
        toast("Tap 'Set wallpaper' (Home screen, or Home and lock screen).")
        runCatching { liveWallpaperLauncher.launch(directIntent) }
            .onFailure {
                runCatching {
                    liveWallpaperLauncher.launch(Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER))
                }.onFailure { err ->
                    toast("Could not open Live Wallpaper picker: ${err.message}")
                }
            }
    }

    private var dockModeStatusView: TextView? = null

    private fun updateDockModeStatus(cfg: LauncherDockConfig) {
        val anchor = switchDockIconsForeground
        val tv = dockModeStatusView ?: TextView(this).apply {
            textSize = 13f
            tag = "keep_text_color"
            setPadding(dpToPx(4), dpToPx(2), dpToPx(4), dpToPx(10))
            val parent = anchor.parent as? ViewGroup ?: return
            parent.addView(this, parent.indexOfChild(anchor) + 1)
            dockModeStatusView = this
        }
        val palette = ThemeEngine.resolvePalette(this)
        val (msg, ok) = when {
            !cfg.enabled -> "Dock is off." to true
            cfg.renderMode != DockRenderMode.WALLPAPER ->
                "Overlay mode: the dock sits on top of the launcher, so your icons get tinted. Turn on 'Dock behind icons' to keep them clean." to false
            !isDockLiveWallpaperActive() ->
                "Not active yet: tap Apply Live Wallpaper and choose 'Set wallpaper'. Until then no dock is drawn." to false
            !WallpaperBlurRenderer.hasCustomWallpaper(this) ->
                "Active, but no wallpaper photo: tap Pick Photo and choose your home-screen wallpaper." to false
            else -> "✓ Active: the dock is drawn behind your icons, so they keep their colours." to true
        }
        tv.text = msg
        tv.setTextColor(if (ok) palette.textSecondary else palette.accentText)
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
                    "• Long-Swipe Force Stop Gesture → Off & Defaults\n" +
                    (if (isShizukuModeOn()) "• Launcher Animation Speed → 1.00x\n• Network Mode → Auto (if Shizuku connected)\n" else "") +
                    "• Preview Font → System Default"
            )
            .setPositiveButton("Reset All") { _, _ ->
                resetPreviewFont()
                LauncherDockPrefs.reset(this)
                StatusBarOverlayPrefs.reset(this)
                GestureKillPrefs.resetAll(this)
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
                        "Long-Swipe Force Stop Gesture: Off & Defaults",
                    ) + (if (isShizukuModeOn()) listOf(animNote, netNote) else emptyList()) + listOf(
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
