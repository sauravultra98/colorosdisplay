package com.sauravultra.displaytuner

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.BatteryManager
import android.os.Build
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class LaunchableAppEntry(
    val packageName: String,
    val label: String,
    val icon: Drawable
)

object DockAppsHelper {

    fun loadLaunchableApps(context: Context): List<LaunchableAppEntry> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0)
        }

        val seen = HashSet<String>()
        val items = ArrayList<LaunchableAppEntry>()
        for (ri in resolved) {
            val pkg = ri.activityInfo?.packageName ?: continue
            if (!seen.add(pkg)) continue
            val label = ri.loadLabel(pm)?.toString()?.trim().takeIf { !it.isNullOrEmpty() } ?: pkg
            val icon = runCatching { ri.loadIcon(pm) }.getOrNull() ?: continue
            items.add(LaunchableAppEntry(pkg, label, icon))
        }
        return items.sortedBy { it.label.lowercase(Locale.getDefault()) }
    }

    fun pickDefaultDockPackages(context: Context): List<String> {
        val installed = loadLaunchableApps(context)
        val preferred = listOf(
            "com.android.dialer",
            "com.google.android.dialer",
            "com.oplus.dialer",
            "com.android.mms",
            "com.google.android.apps.messaging",
            "com.android.chrome",
            "com.whatsapp",
            "com.oppo.camera",
            "com.oneplus.camera",
            "com.android.camera",
            "com.google.android.youtube"
        )
        val byPkg = installed.associateBy { it.packageName }
        val result = ArrayList<String>()
        for (pkg in preferred) {
            if (pkg in byPkg && pkg !in result) {
                result += pkg
                if (result.size >= 5) return result
            }
        }
        for (entry in installed) {
            if (entry.packageName !in result && entry.packageName != context.packageName) {
                result += entry.packageName
                if (result.size >= 5) break
            }
        }
        return result
    }

    fun loadAppEntry(context: Context, packageName: String): LaunchableAppEntry? {
        val pm = context.packageManager
        return runCatching {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.getApplicationInfo(packageName, 0)
            }
            val label = pm.getApplicationLabel(info)?.toString() ?: packageName
            val icon = pm.getApplicationIcon(info)
            LaunchableAppEntry(packageName, label, icon)
        }.getOrNull()
    }

    fun launchApp(context: Context, packageName: String): Boolean {
        val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun formatMiniWidgetText(context: Context): String {
        val timeText = SimpleDateFormat("h:mm", Locale.getDefault()).format(Date())
        val dateText = SimpleDateFormat("EEE, d MMM", Locale.getDefault()).format(Date())
        val batteryIntent = runCatching {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0 && scale > 0) ((level * 100f) / scale).toInt() else -1
        return if (pct >= 0) "$timeText • $dateText • $pct%" else "$timeText • $dateText"
    }
}
