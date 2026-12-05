package gr.seemsfunny.activitybridge

import android.app.AlertDialog
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.CancellationException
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
    private const val PENDING_SHA256 = "pending_sha256"
    private const val MAX_DOWNLOAD_ATTEMPTS = 3

    private data class UpdateInfo(
        val versionCode: Long,
        val versionName: String,
        val apkUrl: String,
        val sha256: String
    )

    suspend fun check(context: ComponentActivity) = withContext(Dispatchers.IO) {
        runCatching {
            val update = fetchUpdateInfo()
            val installedCode = installedVersionCode(context)
            if (update.versionCode <= installedCode) return@runCatching

            withContext(Dispatchers.Main) {
                if (!context.isFinishing && !context.isDestroyed) {
                    AlertDialog.Builder(context)
                        .setTitle("Αναβάθμιση Applications")
                        .setMessage("Υπάρχει διαθέσιμη η έκδοση ${update.versionName}. Θέλεις να ενημερώσεις το Applications;")
                        .setNegativeButton("Αργότερα", null)
                        .setPositiveButton("Ενημέρωση") { _, _ ->
                            context.lifecycleScope.launch { downloadAndInstall(context) }
                        }
                        .show()
                }
            }
        }
    }

    private fun installedVersionCode(context: Context): Long {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        return if (android.os.Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()
    }

    /**
     * Always read the current release metadata again. GitHub updates the APK and
     * metadata assets separately, so a client can briefly observe a new checksum
     * alongside the previous APK (or vice versa) while a release is publishing.
     */
    private fun fetchUpdateInfo(): UpdateInfo {
        val release = getJson(API)
        val assets = release.getJSONArray("assets")
        val metadataAsset = (0 until assets.length()).map { assets.getJSONObject(it) }
            .firstOrNull { it.optString("name") == "app-update.json" }
            ?: error("Δεν βρέθηκαν στοιχεία ενημέρωσης στο GitHub Release.")

        val metadataUrl = metadataAsset.getString("browser_download_url")
        val metadata = getJson(cacheBusted(metadataUrl))
        val versionCode = metadata.optLong("versionCode", 0L)
        val versionName = metadata.optString("versionName", "")
        val apkUrl = metadata.optString("apkUrl")
        val sha256 = metadata.optString("sha256").lowercase()

        require(versionCode > 0L) { "Μη έγκυρος αριθμός έκδοσης ενημέρωσης." }
        require(apkUrl.startsWith("https://github.com/$OWNER/$REPO/releases/download/")) {
            "Μη έγκυρη διεύθυνση αρχείου ενημέρωσης."
        }
        require(sha256.matches(Regex("[a-f0-9]{64}"))) {
            "Μη έγκυρο αποτύπωμα SHA-256 ενημέρωσης."
        }
        return UpdateInfo(versionCode, versionName, apkUrl, sha256)
    }

    private fun cacheBusted(url: String): String {
        val separator = if (url.contains("?")) "&" else "?"
        return url + separator + "sf_cache=" + System.currentTimeMillis()
    }

    private fun getJson(url: String): JSONObject {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 15000
        connection.readTimeout = 20000
        connection.setRequestProperty("Accept", "application/vnd.github+json")
        connection.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
        connection.setRequestProperty("Cache-Control", "no-cache, no-store")
        connection.setRequestProperty("Pragma", "no-cache")
        return try {
            val code = connection.responseCode
            if (code !in 200..299) error("GitHub HTTP $code κατά την ανάγνωση στοιχείων ενημέρωσης.")
            JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
        } finally {
            connection.disconnect()
        }
    }

    private fun apkFile(context: Context) =
        File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), APK_NAME)

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered(64 * 1024).use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private suspend fun downloadVerified(
        context: Context,
        manager: DownloadManager,
        update: UpdateInfo,
        attempt: Int
    ): File {
        val directory = File(
            context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS),
            ""
        )
        if (!directory.exists() && !directory.mkdirs()) error("Δεν ήταν δυνατή η δημιουργία φακέλου ενημέρωσης.")

        val tempName = "applications-update-$attempt-${System.currentTimeMillis()}.apk"
        val tempFile = File(directory, tempName)
        tempFile.delete()

        val request = DownloadManager.Request(Uri.parse(cacheBusted(update.apkUrl)))
            .setTitle("Applications – ενημέρωση")
            .setDescription("Λήψη νέας έκδοσης (δοκιμή $attempt/$MAX_DOWNLOAD_ATTEMPTS)")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, tempName)
            .setMimeType("application/vnd.android.package-archive")
            .addRequestHeader("Cache-Control", "no-cache")

        val id = manager.enqueue(request)
        var completed = false
        try {
            for (second in 0 until 600) {
                delay(1000)
                var status = -1
                var reason = -1
                manager.query(DownloadManager.Query().setFilterById(id)).use { cursor ->
                    if (cursor != null && cursor.moveToFirst()) {
                        status = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                        reason = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON))
                    }
                }
                if (status == DownloadManager.STATUS_SUCCESSFUL) {
                    completed = true
                    break
                }
                if (status == DownloadManager.STATUS_FAILED) {
                    error("Η λήψη απέτυχε (κωδικός $reason).")
                }
            }
            if (!completed) error("Η λήψη της ενημέρωσης καθυστέρησε.")
            if (!tempFile.isFile || tempFile.length() <= 0L) error("Το αρχείο ενημέρωσης είναι κενό ή δεν αποθηκεύτηκε.")

            val actual = sha256(tempFile)
            if (!actual.equals(update.sha256, ignoreCase = true)) {
                error("Το SHA-256 του APK δεν συμφωνεί με τα στοιχεία της έκδοσης.")
            }
            return tempFile
        } catch (e: Exception) {
            manager.remove(id)
            tempFile.delete()
            throw e
        }
    }

    private suspend fun downloadAndInstall(context: ComponentActivity) = withContext(Dispatchers.IO) {
        var lastError: Exception? = null
        val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager

        for (attempt in 1..MAX_DOWNLOAD_ATTEMPTS) {
            var downloaded: File? = null
            try {
                // Refresh both version metadata and checksum on every attempt.
                val update = fetchUpdateInfo()
                if (update.versionCode <= installedVersionCode(context)) {
                    withContext(Dispatchers.Main) {
                        if (!context.isFinishing && !context.isDestroyed) {
                            AlertDialog.Builder(context)
                                .setTitle("Το Applications είναι ενημερωμένο")
                                .setMessage("Δεν υπάρχει νεότερη έκδοση για εγκατάσταση.")
                                .setPositiveButton("OK", null).show()
                        }
                    }
                    return@withContext
                }

                downloaded = downloadVerified(context, manager, update, attempt)
                val destination = apkFile(context)
                if (destination.exists() && !destination.delete()) {
                    error("Δεν ήταν δυνατή η αντικατάσταση του παλιού αρχείου ενημέρωσης.")
                }
                if (!downloaded.renameTo(destination)) {
                    downloaded.copyTo(destination, overwrite = true)
                    downloaded.delete()
                }
                // Verify the final install path too, before handing it to Android.
                if (!sha256(destination).equals(update.sha256, ignoreCase = true)) {
                    destination.delete()
                    error("Απέτυχε ο τελικός έλεγχος ακεραιότητας του APK.")
                }

                withContext(Dispatchers.Main) {
                    if (context.isFinishing || context.isDestroyed) return@withContext
                    if (!context.packageManager.canRequestPackageInstalls()) {
                        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                            .putBoolean(PENDING, true)
                            .putString(PENDING_SHA256, update.sha256)
                            .apply()
                        context.startActivity(
                            Intent(
                                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                Uri.parse("package:${context.packageName}")
                            )
                        )
                    } else {
                        launchInstaller(context)
                    }
                }
                return@withContext
            } catch (e: CancellationException) {
                downloaded?.delete()
                throw e
            } catch (e: Exception) {
                lastError = e
                downloaded?.delete()
                apkFile(context).delete()
                if (attempt < MAX_DOWNLOAD_ATTEMPTS) delay(1500L * attempt)
            }
        }

        withContext(Dispatchers.Main) {
            if (!context.isFinishing && !context.isDestroyed) {
                AlertDialog.Builder(context)
                    .setTitle("Δεν ολοκληρώθηκε η ενημέρωση")
                    .setMessage(
                        "Η επαλήθευση απέτυχε μετά από $MAX_DOWNLOAD_ATTEMPTS προσπάθειες. " +
                            "Η εφαρμογή δεν εγκατέστησε μη επαληθευμένο αρχείο. " +
                            (lastError?.message ?: "Δοκίμασε ξανά αργότερα.")
                    )
                    .setPositiveButton("OK", null).show()
            }
        }
    }

    fun installPending(context: ComponentActivity) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(PENDING, false)) return
        if (!context.packageManager.canRequestPackageInstalls()) return

        val file = apkFile(context)
        val expected = prefs.getString(PENDING_SHA256, null)
        if (!file.isFile || expected.isNullOrBlank() ||
            !expected.matches(Regex("[a-f0-9]{64}")) ||
            !runCatching { sha256(file).equals(expected, ignoreCase = true) }.getOrDefault(false)
        ) {
            file.delete()
            prefs.edit().remove(PENDING).remove(PENDING_SHA256).apply()
            return
        }

        prefs.edit().remove(PENDING).remove(PENDING_SHA256).apply()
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
