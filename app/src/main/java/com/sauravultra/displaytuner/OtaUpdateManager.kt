package com.sauravultra.displaytuner

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.provider.Settings
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

data class OtaReleaseInfo(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val changelog: String,
    val publishedAt: String,
    val sha256: String? = null
)

object OtaUpdateManager {
    private const val UPDATE_JSON_URL =
        "https://github.com/sauravultra98/colorosdisplay/releases/download/latest/update.json"
    private const val RELEASES_API_URL =
        "https://api.github.com/repos/sauravultra98/colorosdisplay/releases/latest"

    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    fun checkForUpdate(onResult: (Result<OtaReleaseInfo?>) -> Unit) {
        executor.execute {
            val res = runCatching {
                val info = fetchFromUpdateJson() ?: fetchFromGitHubApi()
                if (info != null && info.versionCode > BuildConfig.VERSION_CODE) {
                    info
                } else {
                    null
                }
            }
            mainHandler.post { onResult(res) }
        }
    }

    fun fetchLatestReleaseInfo(onResult: (Result<OtaReleaseInfo>) -> Unit) {
        executor.execute {
            val res = runCatching {
                fetchFromUpdateJson() ?: fetchFromGitHubApi()
                    ?: error("No release metadata found.")
            }
            mainHandler.post { onResult(res) }
        }
    }

    fun downloadApk(
        context: Context,
        apkUrl: String,
        expectedSha256: String? = null,
        onProgress: (percent: Int, downloadedBytes: Long, totalBytes: Long) -> Unit,
        onComplete: (Result<File>) -> Unit
    ) {
        executor.execute {
            val res = runCatching {
                val dest = File(context.cacheDir, "ota_update.apk")
                if (dest.exists()) dest.delete()

                val conn = openFollowedConnection(apkUrl)
                val status = conn.responseCode
                if (status !in 200..299) {
                    error("Download failed (HTTP $status)")
                }

                val total = conn.contentLengthLong
                var downloaded = 0L
                var lastPct = -1

                BufferedInputStream(conn.inputStream).use { input ->
                    FileOutputStream(dest).use { output ->
                        val buf = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buf)
                            if (read <= 0) break
                            output.write(buf, 0, read)
                            downloaded += read
                            val pct = if (total > 0L) ((downloaded * 100L) / total).toInt().coerceIn(0, 100) else -1
                            if (pct != lastPct || downloaded == total) {
                                lastPct = pct
                                val snapDown = downloaded
                                mainHandler.post { onProgress(pct, snapDown, total) }
                            }
                        }
                        output.flush()
                    }
                }
                conn.disconnect()
                if (!dest.exists() || dest.length() < 10_000L) {
                    dest.delete()
                    error("Downloaded APK file is incomplete.")
                }
                if (!expectedSha256.isNullOrBlank()) {
                    require(expectedSha256.matches(Regex("^[A-Fa-f0-9]{64}$"))) { "Invalid SHA-256 value in update metadata." }
                    if (!sha256Of(dest).equals(expectedSha256, ignoreCase = true)) {
                        dest.delete()
                        error("APK integrity check failed (SHA-256 mismatch).")
                    }
                }
                dest
            }
            mainHandler.post { onComplete(res) }
        }
    }

    fun installViaShizuku(
        apkFile: File,
        shellService: IShellService,
        onResult: (Result<Unit>) -> Unit
    ) {
        executor.execute {
            val res = runCatching {
                val pfd = ParcelFileDescriptor.open(apkFile, ParcelFileDescriptor.MODE_READ_ONLY)
                val out = pfd.use {
                    shellService.installApk(it, apkFile.length())
                }
                if (out != "SUCCESS") {
                    error(out)
                }
            }
            mainHandler.post { onResult(res) }
        }
    }

    fun installViaPackageInstallerSession(
        context: Context,
        apkFile: File,
        onError: (String) -> Unit
    ) {
        executor.execute {
            val res = runCatching {
                val packageInstaller = context.packageManager.packageInstaller
                val params = PackageInstaller.SessionParams(
                    PackageInstaller.SessionParams.MODE_FULL_INSTALL
                ).apply {
                    setAppPackageName(BuildConfig.APPLICATION_ID)
                    setInstallReason(PackageManager.INSTALL_REASON_USER)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
                    }
                }
                val sessionId = packageInstaller.createSession(params)
                val session = packageInstaller.openSession(sessionId)
                try {
                    val length = apkFile.length()
                    session.openWrite("base.apk", 0L, length).use { out ->
                        FileInputStream(apkFile).use { input ->
                            input.copyTo(out)
                            session.fsync(out)
                        }
                    }

                    val callbackIntent = Intent(context, OtaInstallReceiver::class.java).apply {
                        action = OtaInstallReceiver.ACTION_INSTALL_RESULT
                    }
                    val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
                    val pendingIntent = PendingIntent.getBroadcast(
                        context,
                        sessionId,
                        callbackIntent,
                        flags
                    )
                    session.commit(pendingIntent.intentSender)
                } catch (t: Throwable) {
                    session.abandon()
                    throw t
                } finally {
                    session.close()
                }
            }
            res.onFailure { err ->
                mainHandler.post {
                    runCatching { launchLegacySystemInstaller(context, apkFile) }
                        .onFailure { onError(err.message ?: "PackageInstaller session failed") }
                }
            }
        }
    }

    fun canRequestPackageInstalls(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun buildInstallUnknownAppsIntent(context: Context): Intent {
        return Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}")
        )
    }

    private fun launchLegacySystemInstaller(context: Context, apkFile: File) {
        val uri = FileProvider.getUriForFile(
            context,
            "${BuildConfig.APPLICATION_ID}.fileprovider",
            apkFile
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(intent)
    }

    private fun fetchFromUpdateJson(): OtaReleaseInfo? {
        return runCatching {
            val body = httpGetText(UPDATE_JSON_URL)
            val obj = JSONObject(body)
            OtaReleaseInfo(
                versionCode = obj.getInt("versionCode"),
                versionName = obj.getString("versionName"),
                apkUrl = obj.getString("apkUrl"),
                changelog = obj.optString("changelog", "").ifBlank { "Bug fixes and improvements." },
                publishedAt = obj.optString("publishedAt", ""),
                sha256 = obj.optString("sha256").takeIf { it.isNotBlank() }
            )
        }.getOrNull()
    }

    private fun fetchFromGitHubApi(): OtaReleaseInfo? {
        val body = httpGetText(RELEASES_API_URL)
        val obj = JSONObject(body)
        val assets = obj.optJSONArray("assets") ?: return null
        var bestApkUrl: String? = null
        var bestVersion = ""
        for (i in 0 until assets.length()) {
            val asset = assets.getJSONObject(i)
            val name = asset.optString("name", "")
            if (name.endsWith(".apk", ignoreCase = true)) {
                bestApkUrl = asset.optString("browser_download_url", "")
                val verMatch = Regex("""v(\d+\.\d+\.\d+)""").find(name)
                if (verMatch != null) {
                    bestVersion = verMatch.groupValues[1]
                }
            }
        }
        if (bestApkUrl.isNullOrBlank()) return null
        val versionName = bestVersion.ifBlank { BuildConfig.VERSION_NAME }
        val inferredCode = if (isNewerVersionName(versionName, BuildConfig.VERSION_NAME)) {
            BuildConfig.VERSION_CODE + 1
        } else {
            BuildConfig.VERSION_CODE
        }
        return OtaReleaseInfo(
            versionCode = inferredCode,
            versionName = versionName,
            apkUrl = bestApkUrl,
            changelog = obj.optString("body", "Latest GitHub Release"),
            publishedAt = obj.optString("published_at", "")
        )
    }

    private fun sha256Of(file: File): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buffer = ByteArray(16 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
    }

    private fun isNewerVersionName(remote: String, local: String): Boolean {
        val r = remote.split('.').mapNotNull { it.toIntOrNull() }
        val l = local.split('.').mapNotNull { it.toIntOrNull() }
        val maxLen = maxOf(r.size, l.size)
        for (i in 0 until maxLen) {
            val rv = r.getOrElse(i) { 0 }
            val lv = l.getOrElse(i) { 0 }
            if (rv != lv) return rv > lv
        }
        return false
    }

    private fun httpGetText(urlStr: String): String {
        val conn = openFollowedConnection(urlStr)
        val code = conn.responseCode
        if (code !in 200..299) {
            conn.disconnect()
            error("HTTP $code")
        }
        return conn.inputStream.bufferedReader().use { it.readText() }.also {
            conn.disconnect()
        }
    }

    private fun openFollowedConnection(urlStr: String): HttpURLConnection {
        var currentUrl = urlStr
        repeat(5) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 15_000
                readTimeout = 30_000
                setRequestProperty("User-Agent", "ColorOSDisplayTuner/${BuildConfig.VERSION_NAME}")
                setRequestProperty("Accept", "application/json, application/vnd.github+json, */*")
            }
            val code = conn.responseCode
            if (code in listOf(301, 302, 303, 307, 308)) {
                val next = conn.getHeaderField("Location")
                conn.disconnect()
                if (next.isNullOrBlank()) error("Empty redirect location")
                currentUrl = URL(URL(currentUrl), next).toString()
            } else {
                return conn
            }
        }
        error("Too many redirects")
    }
}
