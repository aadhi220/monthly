package app.monthly.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import app.monthly.BuildConfig
import app.monthly.domain.Versions
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** A GitHub release that has an APK attached. */
data class Release(val tag: String, val notes: String, val apkUrl: String, val apkSize: Long)

/**
 * Checks the project's GitHub releases for a newer version and installs it. This is the
 * app's only network use: one request when the user asks, or at most once a day on open.
 */
object Updater {
    const val LATEST = "https://api.github.com/repos/aadhi220/monthly/releases/latest"
    private const val DAY_MS = 24 * 60 * 60 * 1000L

    val currentVersion: String get() = BuildConfig.VERSION_NAME

    fun isDue(lastCheck: Long, now: Long = System.currentTimeMillis()) = now - lastCheck >= DAY_MS

    /** The latest release, or null when it has no APK. Throws on network errors. */
    fun fetchLatest(): Release? {
        val conn = (URL(LATEST).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 15_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "Monthly-Android")
        }
        try {
            if (conn.responseCode == 404) return null // no release published yet
            if (conn.responseCode != 200) error("GitHub answered ${conn.responseCode}")
            val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            val assets = json.optJSONArray("assets") ?: return null
            for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                if (a.optString("name").endsWith(".apk")) {
                    return Release(json.getString("tag_name"), json.optString("body"), a.getString("browser_download_url"), a.optLong("size"))
                }
            }
            return null
        } finally {
            conn.disconnect()
        }
    }

    fun isNewer(r: Release) = Versions.isNewer(r.tag, currentVersion)

    /** Downloads the APK into the app's cache, reporting progress 0..1. Reuses a finished download. */
    fun download(context: Context, r: Release, progress: (Float) -> Unit): File {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        val file = File(dir, "monthly-${r.tag}.apk")
        if (file.exists() && r.apkSize > 0 && file.length() == r.apkSize) return file
        dir.listFiles()?.forEach { it.delete() } // only old update APKs live here
        val conn = (URL(r.apkUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 30_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Monthly-Android")
        }
        try {
            if (conn.responseCode != 200) error("Download failed (${conn.responseCode})")
            val total = conn.contentLengthLong.takeIf { it > 0 } ?: r.apkSize
            val part = File(dir, file.name + ".part")
            conn.inputStream.use { input ->
                part.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var done = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        if (total > 0) progress((done.toFloat() / total).coerceIn(0f, 1f))
                    }
                }
            }
            if (!part.renameTo(file)) error("Couldn't save the download")
            return file
        } finally {
            conn.disconnect()
        }
    }

    /** False until the user allows this app to install apps ("Install unknown apps"). */
    fun canInstall(context: Context) = Build.VERSION.SDK_INT < 26 || context.packageManager.canRequestPackageInstalls()

    fun openInstallPermission(context: Context) {
        context.startActivity(
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    /** Hands the APK to the system package installer. */
    fun install(context: Context, apk: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", apk)
        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}
