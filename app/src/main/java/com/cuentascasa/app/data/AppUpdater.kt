package com.cuentascasa.app.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

@Serializable
data class RemoteVersionInfo(
    val versionCode: Long,
    val versionName: String,
    val apkUrl: String,
    val notes: String = "",
)

sealed interface UpdateCheckResult {
    data class UpToDate(val currentName: String) : UpdateCheckResult
    data class Available(val remote: RemoteVersionInfo) : UpdateCheckResult
    data class Error(val message: String) : UpdateCheckResult
}

/**
 * Checks [VERSION_URL] for a newer Android APK and launches the system installer.
 */
object AppUpdater {

    private const val VERSION_URL = "https://nest-cuentas.web.app/android/version.json"
    private val json = Json { ignoreUnknownKeys = true }

    /** Returns `(versionCode, versionName)` of the installed package. */
    fun currentVersion(context: Context): Pair<Long, String> {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            info.versionCode.toLong()
        }
        return code to (info.versionName ?: "0.0.0")
    }

    /** Fetches remote version metadata and compares against the installed versionCode. */
    suspend fun checkForUpdate(context: Context): UpdateCheckResult = withContext(Dispatchers.IO) {
        runCatching {
            val conn = (URL(VERSION_URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8_000
                readTimeout = 8_000
                useCaches = false
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val remote = json.decodeFromString<RemoteVersionInfo>(body)
            val (localCode, localName) = currentVersion(context)
            if (remote.versionCode > localCode) {
                UpdateCheckResult.Available(remote)
            } else {
                UpdateCheckResult.UpToDate(localName)
            }
        }.getOrElse { err ->
            UpdateCheckResult.Error(err.localizedMessage ?: "Network error")
        }
    }

    /** Downloads [apkUrl] to app cache and opens the Android package installer, or opens the release page in browser. */
    suspend fun downloadAndInstall(context: Context, apkUrl: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            if (!apkUrl.substringBefore("?").endsWith(".apk", ignoreCase = true)) {
                val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse(apkUrl)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(browserIntent)
                return@runCatching
            }
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            val apkFile = File(dir, "Nest.apk")
            val conn = (URL(apkUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 60_000
                instanceFollowRedirects = true
            }
            conn.inputStream.use { input ->
                apkFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }
}
