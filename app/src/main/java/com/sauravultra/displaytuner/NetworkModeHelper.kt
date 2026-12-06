package com.sauravultra.displaytuner

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings

enum class NetworkForceMode(
    val id: String,
    val label: String,
    val bitmask: String,
    val description: String
) {
    NR_ONLY(
        id = "nr_only",
        label = "5G Only (NR)",
        bitmask = "10000000000000000000",
        description = "Locks to 5G NR only (Jio True 5G SA/VoNR)."
    ),
    NR_LTE(
        id = "nr_lte",
        label = "5G + 4G",
        bitmask = "11000001000000000000",
        description = "Allows 5G NR and 4G LTE/4G+ (disables 2G/3G)."
    ),
    LTE_ONLY(
        id = "lte_only",
        label = "4G Only (LTE)",
        bitmask = "01000001000000000000",
        description = "Locks to 4G LTE / 4G+ (stops 5G fallback & battery drain)."
    ),
    WCDMA_ONLY(
        id = "wcdma_only",
        label = "3G Only",
        bitmask = "00000100001110000100",
        description = "Forces 3G WCDMA/HSPA. Note: Jio has no 3G towers (No Service on Jio)."
    ),
    AUTO_DEFAULT(
        id = "auto",
        label = "Auto (Default)",
        bitmask = "11001111001111001111",
        description = "Restores standard 5G/4G/3G/2G auto selection."
    );

    companion object {
        fun fromBitmask(raw: String?): NetworkForceMode? {
            if (raw.isNullOrBlank()) return null
            val cleaned = raw.trim()
            return entries.firstOrNull { it.bitmask == cleaned }
        }
    }
}

object NetworkModeHelper {
    private const val PREFS_NAME = "network_mode_prefs"
    private const val KEY_BACKUP_PREFIX = "orig_bitmask_slot_"

    fun readCarrierNames(shellService: IShellService?): List<String> {
        val raw = runCatching {
            shellService?.runCommand(arrayOf("getprop", "gsm.operator.alpha"))
        }.getOrNull().orEmpty()
        if (raw.isBlank() || raw.startsWith("ERROR:") || raw.startsWith("EXIT:")) {
            return listOf("SIM 1", "SIM 2")
        }
        val parts = raw.split(",").map { it.trim() }
        val sim1 = parts.getOrNull(0)?.takeIf { it.isNotEmpty() } ?: "SIM 1"
        val sim2 = parts.getOrNull(1)?.takeIf { it.isNotEmpty() } ?: "SIM 2"
        return listOf(sim1, sim2)
    }

    fun getCurrentBitmask(slotIndex: Int, shellService: IShellService?): Result<String> {
        val service = shellService
            ?: return Result.failure(SecurityException("Connect & authorize Shizuku first."))
        return runCatching {
            val res = service.runCommand(
                arrayOf("cmd", "phone", "get-allowed-network-types-for-users", "-s", slotIndex.toString())
            )
            if (res.startsWith("ERROR:") || res.startsWith("EXIT:")) {
                error(res)
            }
            val binaryMatch = Regex("""[01]{10,}""").find(res)?.value
            binaryMatch ?: res.trim()
        }
    }

    fun setNetworkMode(
        context: Context,
        slotIndex: Int,
        mode: NetworkForceMode,
        shellService: IShellService?
    ): Result<Unit> {
        val service = shellService
            ?: return Result.failure(SecurityException("Connect & authorize Shizuku first."))

        if (mode != NetworkForceMode.AUTO_DEFAULT) {
            saveOriginalBitmaskIfMissing(context, slotIndex, service)
        }

        val targetMask = if (mode == NetworkForceMode.AUTO_DEFAULT) {
            getSavedOriginalBitmask(context, slotIndex) ?: mode.bitmask
        } else {
            mode.bitmask
        }

        return runCatching {
            val res = service.runCommand(
                arrayOf(
                    "cmd",
                    "phone",
                    "set-allowed-network-types-for-users",
                    "-s",
                    slotIndex.toString(),
                    targetMask
                )
            )
            if (res.startsWith("ERROR:") || res.startsWith("EXIT:")) {
                error(res)
            }
        }
    }

    fun resetBothSlotsIfPossible(context: Context, shellService: IShellService?): Result<Unit> {
        val service = shellService
            ?: return Result.failure(SecurityException("Needs Shizuku to reset network mode."))
        var firstError: Throwable? = null
        for (slot in 0..1) {
            setNetworkMode(context, slot, NetworkForceMode.AUTO_DEFAULT, service)
                .onFailure { if (firstError == null) firstError = it }
        }
        return if (firstError == null) Result.success(Unit) else Result.failure(firstError!!)
    }

    fun openRadioInfoWithShizuku(shellService: IShellService?): Result<Unit> {
        val service = shellService
            ?: return Result.failure(SecurityException("Connect & authorize Shizuku first."))
        return runCatching {
            val res1 = service.runCommand(
                arrayOf("am", "start", "-n", "com.android.phone/.settings.RadioInfo")
            )
            if (!res1.startsWith("ERROR:") && !res1.startsWith("EXIT:")) return@runCatching
            val res2 = service.runCommand(
                arrayOf("am", "start", "-n", "com.android.settings/.RadioInfo")
            )
            if (res2.startsWith("ERROR:") || res2.startsWith("EXIT:")) {
                error(res2)
            }
        }
    }

    fun openRadioInfoWithoutShizuku(context: Context): Boolean {
        val candidates = listOf(
            ComponentName("com.android.phone", "com.android.phone.settings.RadioInfo"),
            ComponentName("com.android.settings", "com.android.settings.RadioInfo"),
            ComponentName("com.android.settings", "com.android.settings.TestingSettings")
        )
        for (cn in candidates) {
            val ok = runCatching {
                context.startActivity(Intent().setComponent(cn))
                true
            }.getOrDefault(false)
            if (ok) return true
        }
        return false
    }

    fun openDialer4636(context: Context): Boolean {
        return runCatching {
            val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:*#*#4636#*#*"))
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun openMobileNetworkSettings(context: Context): Boolean {
        return runCatching {
            context.startActivity(Intent(Settings.ACTION_NETWORK_OPERATOR_SETTINGS))
            true
        }.getOrElse {
            runCatching {
                context.startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS))
                true
            }.getOrDefault(false)
        }
    }

    private fun saveOriginalBitmaskIfMissing(
        context: Context,
        slotIndex: Int,
        shellService: IShellService
    ) {
        val sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val key = "$KEY_BACKUP_PREFIX$slotIndex"
        if (!sp.getString(key, null).isNullOrBlank()) return
        getCurrentBitmask(slotIndex, shellService).onSuccess { mask ->
            if (mask.matches(Regex("""[01]{10,}"""))) {
                sp.edit().putString(key, mask).apply()
            }
        }
    }

    private fun getSavedOriginalBitmask(context: Context, slotIndex: Int): String? {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString("$KEY_BACKUP_PREFIX$slotIndex", null)
    }
}
