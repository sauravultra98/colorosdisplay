package com.sauravultra.displaytuner

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.Build
import kotlin.math.roundToInt

/** Extra trigger: a vertical swipe inside the edge zone closes the app straight away. */
enum class VerticalKillMode(val id: String, val label: String) {
    OFF("off", "Off"),
    UP("up", "Swipe up"),
    DOWN("down", "Swipe down"),
    BOTH("both", "Up or down");

    companion object {
        fun fromId(id: String?): VerticalKillMode = entries.firstOrNull { it.id == id } ?: OFF
    }
}

enum class GestureEdgeSide(val id: String, val label: String) {
    LEFT("left", "Left Only"),
    RIGHT("right", "Right Only"),
    BOTH("both", "Both Edges");

    companion object {
        fun fromId(id: String?): GestureEdgeSide = entries.firstOrNull { it.id == id } ?: BOTH
    }
}

enum class GestureKillPreset(
    val id: String,
    val label: String,
    val holdSec: Float,
    val triggerPercent: Int,
    val topPercent: Int,
    val bottomPercent: Int
) {
    QUICK_KILL("quick", "Quick Kill", 0.3f, 40, 15, 85),
    BALANCED("balanced", "Balanced", 0.6f, 50, 15, 85),
    SAFE_HOLD("safe", "Safe Hold", 1.0f, 55, 20, 80)
}

data class GestureKillConfig(
    val enabled: Boolean = false,
    val holdDurationSec: Float = 0.6f,
    val swipeTriggerPercent: Int = 50,
    val verticalTopPercent: Int = 15,
    val verticalBottomPercent: Int = 85,
    val edgeWidthDp: Int = 16,
    val activeEdgeSide: GestureEdgeSide = GestureEdgeSide.BOTH,
    val whitelistPackages: Set<String> = emptySet(),
    val verticalKill: VerticalKillMode = VerticalKillMode.OFF
) {
    val holdDurationMs: Long
        get() = (holdDurationSec * 1000f).roundToInt().toLong().coerceIn(200L, 3000L)

    fun matchesPreset(): GestureKillPreset? {
        return GestureKillPreset.entries.firstOrNull { preset ->
            kotlin.math.abs(holdDurationSec - preset.holdSec) < 0.05f &&
                swipeTriggerPercent == preset.triggerPercent &&
                verticalTopPercent == preset.topPercent &&
                verticalBottomPercent == preset.bottomPercent
        }
    }
}

data class WhitelistAppEntry(
    val packageName: String,
    val label: String,
    val icon: Drawable?,
    val isExcluded: Boolean
)

object GestureKillPrefs {
    private const val PREFS_NAME = "gesture_kill_prefs"
    private const val KEY_ENABLED = "gk_enabled"
    private const val KEY_HOLD_SEC = "gk_hold_sec"
    private const val KEY_TRIGGER_PCT = "gk_trigger_pct"
    private const val KEY_VERT_TOP = "gk_vert_top_pct"
    private const val KEY_VERT_BOTTOM = "gk_vert_bottom_pct"
    private const val KEY_EDGE_WIDTH_DP = "gk_edge_width_dp"
    private const val KEY_EDGE_SIDE = "gk_edge_side"
    private const val KEY_WHITELIST = "gk_whitelist_pkgs"
    private const val KEY_VERTICAL_KILL = "gk_vertical_kill"

    private val ALWAYS_EXCLUDED_PACKAGES = setOf(
        "com.android.systemui",
        "com.android.settings"
    )

    fun load(context: Context): GestureKillConfig {
        val sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val rawTop = sp.getInt(KEY_VERT_TOP, 15).coerceIn(0, 90)
        val rawBottom = sp.getInt(KEY_VERT_BOTTOM, 85).coerceIn((rawTop + 5).coerceAtMost(95), 95)
        val rawHold = ((sp.getFloat(KEY_HOLD_SEC, 0.6f) * 10f).roundToInt() / 10f).coerceIn(0.2f, 3.0f)
        val rawTrigger = (((sp.getInt(KEY_TRIGGER_PCT, 50) / 5f).roundToInt()) * 5).coerceIn(25, 75)
        val rawWidth = (((sp.getInt(KEY_EDGE_WIDTH_DP, 16) / 2f).roundToInt()) * 2).coerceIn(10, 32)
        return GestureKillConfig(
            enabled = sp.getBoolean(KEY_ENABLED, false),
            holdDurationSec = rawHold,
            swipeTriggerPercent = rawTrigger,
            verticalTopPercent = rawTop,
            verticalBottomPercent = rawBottom,
            edgeWidthDp = rawWidth,
            activeEdgeSide = GestureEdgeSide.fromId(sp.getString(KEY_EDGE_SIDE, GestureEdgeSide.BOTH.id)),
            whitelistPackages = sp.getStringSet(KEY_WHITELIST, emptySet())?.toSet() ?: emptySet(),
            verticalKill = VerticalKillMode.fromId(sp.getString(KEY_VERTICAL_KILL, VerticalKillMode.OFF.id))
        )
    }

    fun save(context: Context, config: GestureKillConfig, notifyService: Boolean = true) {
        val clampedHold = ((config.holdDurationSec * 10f).roundToInt() / 10f).coerceIn(0.2f, 3.0f)
        val clampedTop = config.verticalTopPercent.coerceIn(0, 90)
        val clampedBottom = config.verticalBottomPercent.coerceIn((clampedTop + 5).coerceAtMost(95), 95)
        val clampedTrigger = (((config.swipeTriggerPercent / 5f).roundToInt()) * 5).coerceIn(25, 75)
        val clampedWidth = (((config.edgeWidthDp / 2f).roundToInt()) * 2).coerceIn(10, 32)

        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ENABLED, config.enabled)
            .putFloat(KEY_HOLD_SEC, clampedHold)
            .putInt(KEY_TRIGGER_PCT, clampedTrigger)
            .putInt(KEY_VERT_TOP, clampedTop)
            .putInt(KEY_VERT_BOTTOM, clampedBottom)
            .putInt(KEY_EDGE_WIDTH_DP, clampedWidth)
            .putString(KEY_EDGE_SIDE, config.activeEdgeSide.id)
            .putStringSet(KEY_WHITELIST, HashSet(config.whitelistPackages))
            .putString(KEY_VERTICAL_KILL, config.verticalKill.id)
            .apply()

        if (notifyService) {
            StatusBarOverlayService.refreshIfRunning()
        }
    }

    fun resetThresholdsToDefault(context: Context): GestureKillConfig {
        val cur = load(context)
        val reset = cur.copy(
            holdDurationSec = 0.6f,
            swipeTriggerPercent = 50,
            verticalTopPercent = 15,
            verticalBottomPercent = 85,
            edgeWidthDp = 16,
            activeEdgeSide = GestureEdgeSide.BOTH
        )
        save(context, reset)
        return reset
    }

    fun resetAll(context: Context) {
        save(context, GestureKillConfig())
    }

    fun getAutoExcludedPackages(context: Context): Set<String> {
        val launcherPkgs = LauncherDockPrefs.getCandidateLauncherPackages(context)
        val activeHome = LauncherDockPrefs.resolveDefaultLauncherPackage(context)
        val set = HashSet<String>(ALWAYS_EXCLUDED_PACKAGES.size + launcherPkgs.size + 2)
        set.addAll(ALWAYS_EXCLUDED_PACKAGES)
        set.add(context.packageName)
        set.addAll(launcherPkgs)
        if (!activeHome.isNullOrBlank()) set.add(activeHome)
        return set
    }

    fun isPackageExcluded(context: Context, packageName: String?): Boolean {
        if (packageName.isNullOrBlank()) return true
        if (packageName in getAutoExcludedPackages(context)) return true
        return packageName in load(context).whitelistPackages
    }

    fun setPackageWhitelisted(context: Context, packageName: String, whitelisted: Boolean) {
        val cur = load(context)
        val next = cur.whitelistPackages.toMutableSet()
        if (whitelisted) next.add(packageName) else next.remove(packageName)
        save(context, cur.copy(whitelistPackages = next), notifyService = false)
    }

    fun resolveAppLabel(context: Context, packageName: String): String {
        return runCatching {
            val pm = context.packageManager
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.getApplicationInfo(packageName, 0)
            }
            pm.getApplicationLabel(info).toString()
        }.getOrDefault(packageName)
    }

    /**
     * Loads user-installed and common media/launchable apps for the Whitelist screen,
     * excluding protected system packages that are always auto-excluded.
     */
    fun loadCandidateWhitelistApps(context: Context): List<WhitelistAppEntry> {
        val pm = context.packageManager
        val autoExcluded = getAutoExcludedPackages(context)
        val whitelist = load(context).whitelistPackages

        val launchIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val launchablePkgs = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(launchIntent, PackageManager.ResolveInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(launchIntent, 0)
            }
        }.getOrDefault(emptyList())
            .mapNotNull { it.activityInfo?.packageName }
            .toSet()

        val allApps = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.getInstalledApplications(0)
            }
        }.getOrDefault(emptyList())

        return allApps.asSequence()
            .filter { info ->
                if (info.packageName in autoExcluded) return@filter false
                val isUserOrUpdated = (info.flags and ApplicationInfo.FLAG_SYSTEM) == 0 ||
                    (info.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
                val isLaunchable = info.packageName in launchablePkgs
                val isMediaCategory = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    info.category == ApplicationInfo.CATEGORY_VIDEO ||
                        info.category == ApplicationInfo.CATEGORY_AUDIO ||
                        info.category == ApplicationInfo.CATEGORY_IMAGE ||
                        info.category == ApplicationInfo.CATEGORY_SOCIAL ||
                        info.category == ApplicationInfo.CATEGORY_GAME
                } else false
                isUserOrUpdated || (isLaunchable && isMediaCategory) || info.packageName in whitelist
            }
            .distinctBy { it.packageName }
            .map { info ->
                val label = runCatching { pm.getApplicationLabel(info).toString() }.getOrDefault(info.packageName)
                val icon = runCatching { pm.getApplicationIcon(info) }.getOrNull()
                WhitelistAppEntry(
                    packageName = info.packageName,
                    label = label,
                    icon = icon,
                    isExcluded = info.packageName in whitelist
                )
            }
            .sortedWith(compareByDescending<WhitelistAppEntry> { it.isExcluded }.thenBy { it.label.lowercase() })
            .toList()
    }

    private const val KEY_UPI_AUTO_DISABLE_ENABLED = "upi_auto_disable_enabled"
    private const val KEY_UPI_AUTO_DISABLE_PACKAGES = "upi_auto_disable_packages"

    private val DEFAULT_UPI_PACKAGES = setOf(
        "com.google.android.apps.nbu.paisa.user", // Google Pay
        "com.phonepe.app",                        // PhonePe
        "net.one97.paytm",                        // Paytm
        "in.org.npci.upiapp",                     // BHIM
        "com.dreamplug.androidapp",               // CRED
        "com.csam.icici.bank.imobile",            // iMobile Pay
        "com.sbi.lotusintouch",                   // YONO SBI
        "com.axis.mobile",                        // Axis Mobile
        "com.hdfcbank.payzapp",                   // PayZapp
        "com.snapwork.hdfc",                      // HDFC Bank
        "com.msf.kbank.mobile"                    // Kotak811
    )

    fun isAutoDisableOnUpiEnabled(context: Context): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getBoolean(KEY_UPI_AUTO_DISABLE_ENABLED, false)
    }

    fun setAutoDisableOnUpiEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putBoolean(KEY_UPI_AUTO_DISABLE_ENABLED, enabled).apply()
    }

    fun getUpiAutoDisablePackages(context: Context): Set<String> {
        val sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return if (sp.contains(KEY_UPI_AUTO_DISABLE_PACKAGES)) {
            sp.getStringSet(KEY_UPI_AUTO_DISABLE_PACKAGES, emptySet())?.toSet() ?: emptySet()
        } else {
            DEFAULT_UPI_PACKAGES
        }
    }

    fun setUpiAutoDisablePackages(context: Context, packages: Set<String>) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putStringSet(KEY_UPI_AUTO_DISABLE_PACKAGES, packages).apply()
    }

    fun shouldAutoDisableForPackage(context: Context, packageName: String?): Boolean {
        if (packageName.isNullOrBlank()) return false
        if (!isAutoDisableOnUpiEnabled(context)) return false
        return packageName in getUpiAutoDisablePackages(context)
    }

    fun loadCandidateUpiApps(context: Context): List<WhitelistAppEntry> {
        val pm = context.packageManager
        val selected = getUpiAutoDisablePackages(context)
        val autoExcluded = getAutoExcludedPackages(context)
        val allApps = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.getInstalledApplications(0)
            }
        }.getOrDefault(emptyList())

        return allApps.asSequence()
            .filter { info ->
                if (info.packageName in autoExcluded) return@filter false
                val isUserOrUpdated = (info.flags and ApplicationInfo.FLAG_SYSTEM) == 0 ||
                    (info.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
                isUserOrUpdated || info.packageName in selected
            }
            .distinctBy { it.packageName }
            .map { info ->
                val label = runCatching { pm.getApplicationLabel(info).toString() }.getOrDefault(info.packageName)
                val icon = runCatching { pm.getApplicationIcon(info) }.getOrNull()
                WhitelistAppEntry(
                    packageName = info.packageName,
                    label = label,
                    icon = icon,
                    isExcluded = info.packageName in selected
                )
            }
            .sortedWith(compareByDescending<WhitelistAppEntry> { it.isExcluded }.thenBy { it.label.lowercase() })
            .toList()
    }
}
