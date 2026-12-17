package io.github.ailnard.bikecomputer

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Over-the-air updates from GitHub Releases.
 *
 * CI tags every release "v1.0.<versionCode>" and attaches the signed APK,
 * so the newest release can be compared with the installed versionCode.
 */
object Updater {
    private const val REPO = "Ailnard/ailnard-bc-op9-app"
    private const val LATEST_URL = "https://api.github.com/repos/$REPO/releases/latest"
    const val ACTION_INSTALL_STATUS = "io.github.ailnard.bikecomputer.INSTALL_STATUS"

    /** The non-exported activity-alias the installer reports back to. */
    fun installStatusComponent(context: Context) =
        ComponentName(context, "io.github.ailnard.bikecomputer.InstallStatus")

    data class Release(
        val versionCode: Int,
        val versionName: String,
        val notes: String,
        val apkUrl: String,
    )

    /** "v1.0.12" -> 12 */
    fun versionCodeFromTag(tag: String): Int? = tag.takeLastWhile { it.isDigit() }.toIntOrNull()

    suspend fun fetchLatest(): Release = withContext(Dispatchers.IO) {
        val conn = (URL(LATEST_URL).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 15_000
            setRequestProperty("Accept", "application/vnd.github+json")
        }
        try {
            if (conn.responseCode != 200) {
                throw IOException("GitHub antwortet mit HTTP ${conn.responseCode}")
            }
            val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            val tag = json.getString("tag_name")
            val code = versionCodeFromTag(tag) ?: throw IOException("Unbekanntes Release-Tag: $tag")
            val assets = json.getJSONArray("assets")
            val apkUrl = (0 until assets.length())
                .map { assets.getJSONObject(it) }
                .firstOrNull { it.getString("name").endsWith(".apk") }
                ?.getString("browser_download_url")
                ?: throw IOException("Release $tag enthält keine APK")
            Release(
                versionCode = code,
                versionName = tag.removePrefix("v"),
                notes = json.optString("body").trim(),
                apkUrl = apkUrl,
            )
        } finally {
            conn.disconnect()
        }
    }

    suspend fun download(context: Context, url: String, onProgress: (Float) -> Unit): File =
        withContext(Dispatchers.IO) {
            val target = File(context.cacheDir, "update.apk")
            target.delete()
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = true
            }
            try {
                if (conn.responseCode != 200) {
                    throw IOException("Download fehlgeschlagen: HTTP ${conn.responseCode}")
                }
                val total = conn.contentLengthLong
                conn.inputStream.use { input ->
                    target.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        var done = 0L
                        while (true) {
                            val n = input.read(buffer)
                            if (n < 0) break
                            output.write(buffer, 0, n)
                            done += n
                            if (total > 0) onProgress(done.toFloat() / total)
                        }
                    }
                }
            } finally {
                conn.disconnect()
            }
            target
        }

    /**
     * Hands the APK to the system installer. The result comes back to
     * MainActivity as an intent with [ACTION_INSTALL_STATUS].
     */
    suspend fun install(context: Context, apk: File) = withContext(Dispatchers.IO) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
        }
        val sessionId = installer.createSession(params)
        installer.openSession(sessionId).use { session ->
            session.openWrite("base.apk", 0, apk.length()).use { out ->
                apk.inputStream().use { it.copyTo(out) }
                session.fsync(out)
            }
            val intent = Intent(ACTION_INSTALL_STATUS)
                .setComponent(installStatusComponent(context))
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            var flags = PendingIntent.FLAG_UPDATE_CURRENT
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) flags = flags or PendingIntent.FLAG_MUTABLE
            val pending = PendingIntent.getActivity(context, sessionId, intent, flags)
            session.commit(pending.intentSender)
        }
    }
}
