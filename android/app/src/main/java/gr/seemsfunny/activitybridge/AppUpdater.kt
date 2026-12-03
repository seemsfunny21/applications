package gr.seemsfunny.activitybridge

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.Settings
import android.app.AlertDialog
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

internal object AppUpdater {
    private const val OWNER = "seemsfunny21"
    private const val REPO = "applications"
    private const val CURRENT_VERSION_CODE = 4
    private const val API = "https://api.github.com/repos/$OWNER/$REPO/releases/tags/latest"

    suspend fun check(context: HomeActivity) = withContext(Dispatchers.IO) {
        runCatching {
            val release = getJson(API)
            val metadataAsset = release.getJSONArray("assets").let { assets ->
                (0 until assets.length()).map { assets.getJSONObject(it) }
                    .firstOrNull { it.optString("name") == "app-update.json" }
            } ?: return@runCatching
            val metadata = getJson(metadataAsset.getString("browser_download_url"))
            val latestCode = metadata.optInt("versionCode", 0)
            if (latestCode <= CURRENT_VERSION_CODE) return@runCatching
            val apkUrl = metadata.optString("apkUrl")
            val expectedSha256 = metadata.optString("sha256").lowercase()
            if (!apkUrl.startsWith("https://github.com/$OWNER/$REPO/releases/download/") || !expectedSha256.matches(Regex("[a-f0-9]{64}"))) return@runCatching
            withContext(Dispatchers.Main) {
                if (!context.isFinishing && !context.isDestroyed) {
                    AlertDialog.Builder(context)
                        .setTitle("Νέα έκδοση διαθέσιμη")
                        .setMessage("Υπάρχει διαθέσιμη η έκδοση ${metadata.optString("versionName", "")}. Θέλεις να ενημερώσεις το Applications;")
                        .setNegativeButton("Αργότερα", null)
                        .setPositiveButton("Ενημέρωση") { _, _ ->
                            context.lifecycleScope.launch {
                                downloadAndInstall(context, apkUrl)
                            }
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

    private suspend fun downloadAndInstall(context: HomeActivity, url: String) = withContext(Dispatchers.IO) {
        runCatching {
            val request = DownloadManager.Request(Uri.parse(url))
                .setTitle("Applications – ενημέρωση")
                .setDescription("Λήψη νέας έκδοσης")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, "applications-update.apk")
                .setMimeType("application/vnd.android.package-archive")
            val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            val id = manager.enqueue(request)
            var fileUri: Uri? = null
            for (attempt in 0 until 600) {
                delay(1000)
                val cursor = manager.query(DownloadManager.Query().setFilterById(id))
                cursor.use {
                    if (it != null && it.moveToFirst()) {
                        when (it.getInt(it.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))) {
                            DownloadManager.STATUS_SUCCESSFUL -> {
                                val file = java.io.File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "applications-update.apk")
                                fileUri = FileProvider.getUriForFile(context, "${context.packageName}.provider", file)
                                break
                            }
                            DownloadManager.STATUS_FAILED -> error("Η λήψη της ενημέρωσης απέτυχε")
                        }
                    }
                }
                if (fileUri != null) return@repeat
            }
            val uri = fileUri ?: error("Η λήψη της ενημέρωσης καθυστέρησε")
            withContext(Dispatchers.Main) {
                if (!context.packageManager.canRequestPackageInstalls()) {
                    val settings = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                    context.startActivity(settings)
                } else {
                    val install = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(uri, "application/vnd.android.package-archive")
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(install)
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
}