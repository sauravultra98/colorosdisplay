package com.sauravultra.displaytuner

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import rikka.shizuku.Shizuku

/**
 * Shizuku shell connection for background parts of the app (the accessibility service), so
 * they can run instant shell commands like `am force-stop` without the app being open.
 * Only used when "Show Shizuku features" is on and Shizuku is running and allowed.
 */
object ShizukuBridge {
    @Volatile var shell: IShellService? = null
        private set
    private var binding = false

    private val args by lazy {
        Shizuku.UserServiceArgs(
            ComponentName(BuildConfig.APPLICATION_ID, ShellUserService::class.java.name)
        )
            .daemon(false)
            .processNameSuffix("shell")
            .version(BuildConfig.VERSION_CODE)
    }

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            shell = IShellService.Stub.asInterface(service)
            binding = false
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            shell = null
            binding = false
        }
    }

    fun isModeOn(context: Context): Boolean =
        context.getSharedPreferences("ui_preferences", Context.MODE_PRIVATE)
            .getBoolean("show_shizuku_features", false)

    /** True when Shizuku can be used right now (mode on, running, permission granted). */
    fun isUsable(context: Context): Boolean = runCatching {
        isModeOn(context) && Shizuku.pingBinder() &&
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)

    /** Starts binding if possible; returns the shell if it's already connected. */
    fun ensure(context: Context): IShellService? {
        shell?.let { if (it.asBinder().isBinderAlive) return it }
        shell = null
        if (!binding && isUsable(context)) {
            binding = true
            runCatching { Shizuku.bindUserService(args, connection) }.onFailure { binding = false }
        }
        return null
    }

    /** Instant force stop through the shell. Returns false if Shizuku isn't available. */
    fun forceStop(context: Context, pkg: String): Boolean {
        val sh = ensure(context) ?: return false
        return runCatching {
            val res = sh.runCommand(arrayOf("am", "force-stop", pkg))
            !(res.startsWith("ERROR:") || res.startsWith("EXIT:"))
        }.getOrDefault(false)
    }
}
