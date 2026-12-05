package gr.seemsfunny.activitybridge

import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.concurrent.Callable
import java.util.concurrent.Executors

data class NativeAppHealth(
    val title: String,
    val path: String,
    val statusCode: Int?,
    val checkedAt: String,
    val error: String? = null
)

data class NativeRepoVersion(
    val name: String,
    val pushedAt: String,
    val htmlUrl: String
)

object NativeAdminRepository {
    private val appPaths = listOf(
        "Admin" to "admin",
        "Αποθήκη" to "Apothiki",
        "Άδειες" to "adeies",
        "Προσωπικό" to "staff",
        "Δραστηριότητα" to "activity",
        "Ποδηλασία" to "voltes",
        "Δρομολόγια" to "douleia",
        "Υπενθυμίσεις" to "reminder",
        "Πάρκινγκ" to "Parking",
        "Πρόγραμμα τηλεόρασης" to "tvguide",
        "Προβλέψεις" to "predictions",
        "Καιρός" to "applications/kairos",
        "Sudoku" to "games/sudokufunny",
        "Reversi" to "games/reversifunny"
    )

    fun checkPublishedApps(): List<NativeAppHealth> {
        val executor = Executors.newFixedThreadPool(5)
        return try {
            executor.invokeAll(appPaths.map { (title, path) ->
                Callable { checkOne(title, path) }
            }).map { it.get() }
        } finally {
            executor.shutdownNow()
        }
    }

    private fun checkOne(title: String, path: String): NativeAppHealth {
        val checked = DateTimeFormatter.ofPattern("HH:mm:ss")
            .withZone(ZoneId.systemDefault()).format(Instant.now())
        return try {
            val connection = (URL("https://seemsfunny21.github.io/$path/?nativecheck=" + System.currentTimeMillis())
                .openConnection() as HttpURLConnection).apply {
                requestMethod = "HEAD"
                connectTimeout = 8000
                readTimeout = 8000
                instanceFollowRedirects = true
                setRequestProperty("Cache-Control", "no-cache")
            }
            try {
                val status = connection.responseCode
                NativeAppHealth(title, path, status, checked, if (status in 200..299) null else "HTTP $status")
            } finally {
                connection.disconnect()
            }
        } catch (e: Exception) {
            NativeAppHealth(title, path, null, checked, e.message ?: "Μη διαθέσιμη")
        }
    }

    fun latestVersions(): List<NativeRepoVersion> {
        val connection = (URL("https://api.github.com/users/seemsfunny21/repos?per_page=100&sort=pushed")
            .openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10000
            readTimeout = 15000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            setRequestProperty("User-Agent", "seemsfunny-android")
        }
        try {
            val status = connection.responseCode
            if (status !in 200..299) error("GitHub HTTP $status")
            val raw = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val rows = JSONArray(raw)
            val included = setOf("applications", "admin", "voltes", "activity", "douleia", "reminder", "Parking", "tvguide", "predictions", "Apothiki", "adeies", "staff", "games")
            return buildList {
                for (i in 0 until rows.length()) {
                    val row = rows.optJSONObject(i) ?: continue
                    if (row.optBoolean("archived")) continue
                    val name = row.optString("name")
                    if (name !in included) continue
                    add(NativeRepoVersion(name, row.optString("pushed_at"), row.optString("html_url")))
                }
            }
        } finally {
            connection.disconnect()
        }
    }
}
