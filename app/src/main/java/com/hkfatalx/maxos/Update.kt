package com.hkfatalx.maxos

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

private const val LATEST = "https://api.github.com/repos/HkfatalX/Launcher-Max-Os-27/releases/latest"

data class Release(val code: Int, val name: String, val url: String)

fun Context.versionCode(): Int {
    @Suppress("DEPRECATION")
    return packageManager.getPackageInfo(packageName, 0).versionCode
}

fun Context.versionName(): String = packageManager.getPackageInfo(packageName, 0).versionName.orEmpty()

/** Blocking network read. Call off the main thread. */
fun httpText(url: String): String {
    val connection = URL(url).openConnection() as HttpURLConnection
    connection.connectTimeout = 10_000
    connection.readTimeout = 10_000
    return try {
        connection.inputStream.bufferedReader().use { it.readText() }
    } finally {
        connection.disconnect()
    }
}

/** Newer release than the installed one, or null. Throws when there is no network. */
fun Context.findUpdate(): Release? {
    val json = JSONObject(httpText(LATEST))
    val tag = json.getString("tag_name")
    val code = tag.substringAfterLast('.').toIntOrNull() ?: return null
    if (code <= versionCode()) return null
    val assets = json.getJSONArray("assets")
    for (i in 0 until assets.length()) {
        val asset = assets.getJSONObject(i)
        if (asset.getString("name").endsWith(".apk")) {
            return Release(code, tag.removePrefix("v"), asset.getString("browser_download_url"))
        }
    }
    return null
}

/** Downloads into an install session. Android then asks the user to confirm. Blocking. */
fun Context.installUpdate(release: Release, progress: (Int) -> Unit) {
    val installer = packageManager.packageInstaller
    val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
    params.setAppPackageName(packageName)
    val id = installer.createSession(params)
    try {
        installer.openSession(id).use { session ->
            val connection = URL(release.url).openConnection() as HttpURLConnection
            connection.connectTimeout = 15_000
            connection.readTimeout = 30_000
            val total = connection.contentLength
            connection.inputStream.use { input ->
                session.openWrite("app.apk", 0, -1).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var done = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        done += read
                        if (total > 0) progress((done * 100 / total).toInt())
                    }
                    session.fsync(output)
                }
            }
            val flags = if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
            val result = PendingIntent.getBroadcast(
                this, id, Intent(this, InstallReceiver::class.java),
                flags or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            session.commit(result.intentSender)
        }
    } catch (e: Exception) {
        runCatching { installer.abandonSession(id) }
        throw e
    }
}

class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT) ?: return
                context.open(confirm)
            }
            PackageInstaller.STATUS_SUCCESS, PackageInstaller.STATUS_FAILURE_ABORTED -> {}
            else -> context.toast(R.string.update_failed)
        }
    }
}
