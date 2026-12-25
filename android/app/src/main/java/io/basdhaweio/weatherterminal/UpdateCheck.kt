package io.basdhaweio.weatherterminal

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

// "Update available". Every time the app comes to the front it reads latest.json from the rolling GitHub release
// that CI publishes (.github/workflows/android-build.yml writes it next to the APK, with the build's versionCode)
// and compares that with the installed build — at most once every ten minutes, and not only on a cold start,
// because Android keeps the app alive in the background for days. A newer build offers Install / Later. Install
// downloads the APK into the app's cache and hands it to Android's installer, which asks for confirmation as it
// always does (and, the first time, for permission for this app to install updates). Nothing is installed
// silently. "Later" keeps quiet about that build for a day. "Check for updates" in the app (manual) asks right away
// and always says what it found. The site inside the app updates by itself; this is only for the native shell.
object UpdateCheck {
    private const val LATEST = "https://github.com/basdhaweio/weatherTerminal/releases/download/debug-latest/latest.json"
    private const val APK = "https://github.com/basdhaweio/weatherTerminal/releases/download/debug-latest/weather-terminal.apk"
    private const val APP = "Weather Terminal"
    private const val FILE = "update"
    private const val EVERY_MS = 10 * 60_000L
    @Volatile private var lastCheck = 0L
    @Volatile private var showing = false

    /** Call from onResume. */
    fun onOpen(activity: Activity) {
        if (System.currentTimeMillis() - lastCheck < EVERY_MS) return
        check(activity, false)
    }

    /** "Check for updates": asks now, ignores an earlier "Later", and reports the answer either way. */
    fun manual(activity: Activity) {
        Toast.makeText(activity.applicationContext, "Checking for updates…", Toast.LENGTH_SHORT).show()
        check(activity, true)
    }

    fun build(ctx: Context): Long = installed(ctx)

    private fun check(activity: Activity, manual: Boolean) {
        lastCheck = System.currentTimeMillis()
        val ctx = activity.applicationContext
        Thread {
            try {
                // the query string keeps a cached copy of the file from answering
                val latest = JSONObject(text(LATEST + "?t=" + System.currentTimeMillis()))
                val code = latest.optLong("versionCode")
                val mine = installed(ctx)
                val prefs = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE)
                val later = prefs.getLong("laterCode", 0L) == code && System.currentTimeMillis() - prefs.getLong("laterAt", 0L) < 86_400_000L
                activity.runOnUiThread {
                    if (code > mine && (manual || !later)) offer(activity, code, latest.optString("url", APK))
                    else if (manual) Toast.makeText(ctx, "$APP is up to date (build $mine).", Toast.LENGTH_LONG).show()
                }
            } catch (e: Exception) {
                lastCheck = 0L          // offline or GitHub unreachable: try again at the next open
                if (manual) activity.runOnUiThread { Toast.makeText(ctx, "Couldn't check for updates: ${e.message}", Toast.LENGTH_LONG).show() }
            }
        }.start()
    }

    private fun installed(ctx: Context): Long {
        val info = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
        @Suppress("DEPRECATION")
        return if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()
    }

    private fun offer(activity: Activity, code: Long, url: String) {
        if (activity.isFinishing || activity.isDestroyed || showing) return
        showing = true
        AlertDialog.Builder(activity)
            .setTitle("Update available")
            .setMessage("A newer $APP app is ready (build $code; you have ${installed(activity)}). Your data stays as it is.")
            .setPositiveButton("Install") { _, _ -> install(activity, url) }
            .setNegativeButton("Later") { _, _ ->
                activity.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putLong("laterCode", code).putLong("laterAt", System.currentTimeMillis()).apply()
            }
            .setOnDismissListener { showing = false }
            .show()
    }

    private fun install(activity: Activity, url: String) {
        val ctx = activity.applicationContext
        Toast.makeText(ctx, "Downloading the update…", Toast.LENGTH_SHORT).show()
        Thread {
            try {
                // only ever from this app's own release on GitHub
                val from = if (url.startsWith("https://github.com/basdhaweio/weatherTerminal/releases/download/")) url else APK
                val dir = File(ctx.cacheDir, "updates").apply { mkdirs() }
                val apk = File(dir, "weather-terminal.apk")
                open(from).inputStream.use { input -> apk.outputStream().use { input.copyTo(it) } }
                val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", apk)
                activity.runOnUiThread {
                    activity.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            } catch (e: Exception) {
                activity.runOnUiThread { Toast.makeText(ctx, "Update failed: ${e.message}", Toast.LENGTH_LONG).show() }
            }
        }.start()
    }

    // GitHub answers a release download with a redirect to its file host; follow a few by hand so it works everywhere.
    private fun open(start: String): HttpURLConnection {
        var url = start
        for (i in 0 until 5) {
            val c = URL(url).openConnection() as HttpURLConnection
            c.instanceFollowRedirects = false
            c.connectTimeout = 15_000
            c.readTimeout = 30_000
            val status = c.responseCode
            if (status in 300..399) {
                val next = c.getHeaderField("Location") ?: throw IllegalStateException("redirect without a target")
                c.disconnect()
                if (!next.startsWith("https://")) throw IllegalStateException("insecure redirect")
                url = next
                continue
            }
            if (status != 200) { c.disconnect(); throw IllegalStateException("HTTP $status") }
            return c
        }
        throw IllegalStateException("too many redirects")
    }

    private fun text(url: String): String = open(url).inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
}
