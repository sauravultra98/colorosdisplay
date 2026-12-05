package com.sauravultra.displaytuner

import android.content.Context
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

    override fun destroy() {
        exitProcess(0)
    }

    companion object {
        private val ALLOWED_BINARIES = setOf("wm", "settings", "pm", "getprop")
    }
}
