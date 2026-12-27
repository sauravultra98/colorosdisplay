package com.sauravultra.displaytuner

import android.content.Context
import android.os.ParcelFileDescriptor
import androidx.annotation.Keep
import java.io.BufferedReader
import java.io.InputStreamReader
import kotlin.system.exitProcess

@Keep
class ShellUserService : IShellService.Stub {

    @Suppress("UNUSED_PARAMETER")
    constructor(context: Context) : super()

    constructor() : super()

    override fun runCommand(args: Array<String>?): String {
        if (args.isNullOrEmpty()) return "ERROR: Empty command"
        val binary = args[0]
        if (binary !in ALLOWED_BINARIES) {
            return "ERROR: Disallowed command '$binary'"
        }
        if (binary == "cmd" && args.getOrNull(1) != "phone") {
            return "ERROR: Only 'cmd phone' is allowed"
        }
        if (binary == "am" && args.getOrNull(1) !in setOf("start", "force-stop")) {
            return "ERROR: Only 'am start' / 'am force-stop' are allowed"
        }
        if (binary == "service" &&
            !(args.getOrNull(1) == "call" && args.getOrNull(2) == "SurfaceFlinger" &&
                args.getOrNull(3) in setOf("1015", "1022"))
        ) {
            return "ERROR: Only SurfaceFlinger colour calls are allowed"
        }
        return try {
            val process = ProcessBuilder(*args)
                .redirectErrorStream(true)
                .start()
            val output = BufferedReader(InputStreamReader(process.inputStream)).use { reader ->
                reader.readText()
            }
            val exitCode = process.waitFor()
            if (exitCode == 0) output.trim() else "EXIT:$exitCode\n${output.trim()}"
        } catch (t: Throwable) {
            "ERROR: ${t.message ?: t.javaClass.simpleName}"
        }
    }

    override fun installApk(pfd: ParcelFileDescriptor?, sizeBytes: Long): String {
        if (pfd == null || sizeBytes <= 0L) return "ERROR: Invalid APK stream"
        return try {
            val process = ProcessBuilder("pm", "install", "-r", "-S", sizeBytes.toString())
                .redirectErrorStream(true)
                .start()
            ParcelFileDescriptor.AutoCloseInputStream(pfd).use { input ->
                process.outputStream.use { out ->
                    input.copyTo(out)
                    out.flush()
                }
            }
            val output = BufferedReader(InputStreamReader(process.inputStream)).use { reader ->
                reader.readText()
            }
            val exitCode = process.waitFor()
            if (exitCode == 0 && output.contains("Success", ignoreCase = true)) {
                "SUCCESS"
            } else {
                "EXIT:$exitCode\n${output.trim()}"
            }
        } catch (t: Throwable) {
            "ERROR: ${t.message ?: t.javaClass.simpleName}"
        }
    }

    override fun destroy() {
        exitProcess(0)
    }

    companion object {
        private val ALLOWED_BINARIES = setOf("wm", "settings", "pm", "getprop", "cmd", "am", "service")
    }
}
