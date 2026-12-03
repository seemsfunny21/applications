package gr.seemsfunny.activitybridge

import android.app.AlertDialog
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

internal object AppUpdater {
    private const val OWNER = "seemsfunny21"
    private const val REPO = "applications"
    private const val API = "https://api.github.com/repos/$OWNER/$REPO/releases/tags/latest"
    private const val APK_NAME = "applications-update.apk"
    private const val PREFS = "app_updater"
    private const val PENDING = "pending_install"

    suspend fun check(context: HomeActivity) = withContext(Dispatchers.IO) {
        runCatching {
            val release = getJson(API)
            val assets = release.getJSONArray("assets")
            val metadataAsset = (0 until assets.length()).map { assets.getJSONObject(it) }
                .firstOrNull { it.optString("name") == "app-update.json" } ?: return@runCatching
            val metadata = getJson(metadataAsset.getString("browser_download_url"))
            val versionCode = metadata.optInt("versionCode", 0)
            val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
            val installedCode = if (android.os.Build.VERSION.SDK_INT >= 28) packageInfo.longVersionCode else packageInfo.versionCode.toLong()
            if (versionCode <= installedCode) return@runCatching
            val versionName = metadata.optString("versionName", "")
            val apkUrl = metadata.optString("apkUrl")
            val sha256 = metadata.optString("sha256").lowercase()
            if (!apkUrl.startsWith("https://github.com/$OWNER/$REPO/releases/download/") ||
                !sha256.matches(Regex("[a-f0-9]{64}"))) return@runCatching
            withContext(Dispatchers.Main) {
                if (!context.isFinishing && !context.isDestroyed) {
                    AlertDialog.Builder(context)
                        .setTitle("Αναβάθμιση Applications")
                        .setMessage("Υπάρχει διαθέσιμη η έκδοση $versionName. Θέλεις να ενημερώσεις το Applications;")
                        .setNegativeButton("Αργότερα", null)
                        .setPositiveButton("Ενημέρωση") { _, _ ->
                            context.lifecycleScope.launch { downloadAndInstall(context, apkUrl, sha256) }
                        }
                        .show()
                }
            }
        }
    }

    private fun getJson(url: String): JSONObject {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 12000
        connection.readTimeout = 12000
        connection.setRequestProperty("Accept", "application/vnd.github+json")
        connection.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
        return try {
            JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
        } finally {
            connection.disconnect()
        }
    }

    private fun apkFile(context: Context) =
        File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), APK_NAME)

    private suspend fun downloadAndInstall(context: HomeActivity, url: String, expectedSha256: String) =
        withContext(Dispatchers.IO) {
            runCatching {
                val request = DownloadManager.Request(Uri.parse(url))
                    .setTitle("Applications – ενημέρωση")
                    .setDescription("Λήψη νέας έκδοσης")
                    .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    .setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, APK_NAME)
                    .setMimeType("application/vnd.android.package-archive")
                val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                val id = manager.enqueue(request)
                var completed = false
                for (attempt in 0 until 600) {
                    delay(1000)
                    var status = -1
                    manager.query(DownloadManager.Query().setFilterById(id)).use { cursor ->
                        if (cursor != null && cursor.moveToFirst()) {
                            status = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                        }
                    }
                    if (status == DownloadManager.STATUS_SUCCESSFUL) {
                        completed = true
                        break
                    }
                    if (status == DownloadManager.STATUS_FAILED) error("Η λήψη της ενημέρωσης απέτυχε")
                }
                if (!completed) error("Η λήψη της ενημέρωσης καθυστέρησε")
                val actual = MessageDigest.getInstance("SHA-256").digest(apkFile(context).readBytes())
                    .joinToString("") { "%02x".format(it) }
                if (!actual.equals(expectedSha256, ignoreCase = true)) error("Αποτυχία επαλήθευσης του αρχείου ενημέρωσης")
                withContext(Dispatchers.Main) {
                    if (!context.packageManager.canRequestPackageInstalls()) {
                        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(PENDING, true).apply()
                        context.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.parse("package:${context.packageName}")))
                    } else {
                        launchInstaller(context)
                    }
                }
            }.onFailure {
                withContext(Dispatchers.Main) {
                    if (!context.isFinishing && !context.isDestroyed) {
                        AlertDialog.Builder(context).setTitle("Δεν ολοκληρώθηκε η ενημέρωση")
                            .setMessage(it.message ?: "Δοκίμασε ξανά αργότερα.")
                            .setPositiveButton("OK", null).show()
                    }
                }
            }
        }

    fun installPending(context: HomeActivity) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(PENDING, false)) return
        if (!context.packageManager.canRequestPackageInstalls()) return
        if (!apkFile(context).isFile) {
            prefs.edit().remove(PENDING).apply()
            return
        }
        prefs.edit().remove(PENDING).apply()
        launchInstaller(context)
    }

    private fun launchInstaller(context: Context) {
        val file = apkFile(context)
        if (!file.isFile) return
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
