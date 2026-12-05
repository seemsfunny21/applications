package gr.seemsfunny.activitybridge

import android.content.Context
import android.util.Xml
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import java.util.zip.GZIPInputStream

data class TVProgram(
    val channelId: String,
    val start: Long,
    val stop: Long,
    val title: String,
    val categories: List<String>,
    val year: String,
    val description: String
)

data class TVSnapshot(
    val source: String,
    val at: Long,
    val channels: Map<String, String>,
    val rows: List<TVProgram>
)

data class TVMovieMetadata(
    val id: Int,
    val rating: Double,
    val votes: Int,
    val trailer: String?
)

object TVGuideRepository {
    private const val PREFS = "native-tvguide-v1"
    private const val CACHE_KEY = "snapshot"
    private const val MOVIES_KEY = "movies"
    private const val LAST_ATTEMPT_KEY = "last_attempt"
    private const val RAW_SCHEDULE = "https://raw.githubusercontent.com/seemsfunny21/tvguide/main/data/schedule.json"
    private const val RAW_MOVIES = "https://raw.githubusercontent.com/seemsfunny21/tvguide/main/data/movies.json"
    private val zone = ZoneId.of("Europe/Athens")

    fun cachedSnapshot(context: Context): TVSnapshot? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val raw = prefs.getString(CACHE_KEY, null)
        if (!raw.isNullOrBlank()) runCatching { parseSnapshot(JSONObject(raw)) }.getOrNull()?.let { return it }
        return runCatching {
            context.assets.open("tvguide/schedule.json").bufferedReader().use { parseSnapshot(JSONObject(it.readText())) }
        }.getOrNull()
    }

    fun cachedMovies(context: Context, snapshot: TVSnapshot): Map<String, TVMovieMetadata> {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val raw = prefs.getString(MOVIES_KEY, null) ?: runCatching {
            context.assets.open("tvguide/movies.json").bufferedReader().use { it.readText() }
        }.getOrNull() ?: return emptyMap()
        return runCatching { parseMovies(JSONObject(raw), snapshot) }.getOrDefault(emptyMap())
    }

    suspend fun refresh(context: Context, force: Boolean = false): TVSnapshot? = withContext(Dispatchers.IO) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val lastAttempt = prefs.getLong(LAST_ATTEMPT_KEY, 0L)
        if (!force && now - lastAttempt < 5 * 60 * 1000L) return@withContext cachedSnapshot(context)
        prefs.edit().putLong(LAST_ATTEMPT_KEY, now).apply()

        var best = cachedSnapshot(context)
        try {
            val remote = parseSnapshot(getJson(RAW_SCHEDULE))
            if (isValid(remote, now) && (best == null || remote.at >= best.at)) best = remote
        } catch (_: Exception) {}
        if (best == null || !isValid(best, now)) {
            val candidates = listOf(
                "https://ext.greektv.app/epg/epg.xml.gz" to "Greek TV EPG",
                "https://iptv-epg.org/files/epg-gr.xml" to "IPTV-EPG",
                "https://www.open-epg.com/files/greece.xml" to "Open-EPG"
            )
            for ((url, source) in candidates) {
                try {
                    val parsed = parseXmlFeed(url, source, now)
                    if (isValid(parsed, now)) { best = parsed; break }
                } catch (_: Exception) {}
            }
        }
        best?.let { snapshot ->
            prefs.edit().putString(CACHE_KEY, snapshotJson(snapshot).toString()).apply()
            runCatching {
                val movies = parseMovies(getJson(RAW_MOVIES), snapshot)
                prefs.edit().putString(MOVIES_KEY, moviesJson(snapshot, movies).toString()).apply()
            }
        }
        best
    }

    fun programsForDate(snapshot: TVSnapshot, date: LocalDate): List<TVProgram> =
        snapshot.rows.filter { dateKey(it.start) == date || dateKey(it.stop - 1) == date }

    fun currentProgram(snapshot: TVSnapshot, channelId: String, now: Long = System.currentTimeMillis()): TVProgram? =
        snapshot.rows.firstOrNull { it.channelId == channelId && it.start <= now && now < it.stop }

    fun nextProgram(snapshot: TVSnapshot, channelId: String, after: Long): TVProgram? =
        snapshot.rows.filter { it.channelId == channelId && it.start > after }.minByOrNull { it.start }

    fun cleanTitle(title: String): String =
        title.replace(Regex("^\\\\s*\\\\[(?:K|Κ)[^\\\\]]*\\\\]\\\\s*", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\\\s*[-–—]\\\\s*(?:Ελληνική|Ξένη)\\\\s+Ταινία\\\\s*$", RegexOption.IGNORE_CASE), "")
            .trim()

    fun isExplicitMovie(program: TVProgram): Boolean =
        program.categories.any { it.contains("ταιν", true) || it.contains("κινηματογρ", true) || it.contains("movie", true) || it.contains("film", true) } ||
            Regex("\\\\b(?:Ελληνική|Ξένη)\\\\s+Ταινία", RegexOption.IGNORE_CASE).containsMatchIn(program.title) ||
            Regex("ταινία\\\\s*$", RegexOption.IGNORE_CASE).containsMatchIn(program.title)

    fun isMovieCandidate(program: TVProgram, metadata: Map<String, TVMovieMetadata>): Boolean =
        isExplicitMovie(program) || metadata.containsKey(movieKey(program)) ||
            (program.stop - program.start >= 75 * 60 * 1000L && Regex("\\\\([A-Za-z][^()]+\\\\)\\\\s*$").containsMatchIn(cleanTitle(program.title)))

    fun movieKey(program: TVProgram) = program.title + "|" + program.year

    fun movieQuery(program: TVProgram): String {
        val title = cleanTitle(program.title)
        val english = Regex("\\\\(([A-Za-z][^()]*[A-Za-z0-9])\\\\)\\\\s*$").find(title)?.groupValues?.getOrNull(1)
        return (english ?: title).replace(Regex("\\\\s*\\\\(\\\\d{4}\\\\)\\\\s*$"), "").trim()
    }

    fun formatClock(timestamp: Long): String = Instant.ofEpochMilli(timestamp).atZone(zone)
        .toLocalTime().let { "%02d:%02d".format(it.hour, it.minute) }

    fun dateKey(timestamp: Long): LocalDate = Instant.ofEpochMilli(timestamp).atZone(zone).toLocalDate()

    fun isValid(snapshot: TVSnapshot?, now: Long = System.currentTimeMillis()): Boolean {
        if (snapshot == null || snapshot.at > now + 5 * 60 * 1000L || now - snapshot.at > 24 * 60 * 60 * 1000L) return false
        val liveChannels = snapshot.rows.filter { it.start <= now && now < it.stop }
            .mapNotNull { snapshot.channels[it.channelId] }.toSet()
        return liveChannels.size >= 4
    }

    private fun parseSnapshot(o: JSONObject): TVSnapshot {
        val channelsObject = o.getJSONObject("channels")
        val channels = linkedMapOf<String, String>()
        channelsObject.keys().forEach { id ->
            val name = channelsObject.optString(id)
            if (id.isNotBlank() && name.isNotBlank()) channels[id] = name
        }
        val rowsJson = o.getJSONArray("rows")
        val rows = buildList {
            for (i in 0 until rowsJson.length()) {
                val row = rowsJson.optJSONObject(i) ?: continue
                val id = row.optString("ch")
                val start = row.optLong("start")
                val stop = row.optLong("stop")
                val title = row.optString("title").trim()
                if (!channels.containsKey(id) || start <= 0 || stop <= start || title.isBlank()) continue
                val categoriesJson = row.optJSONArray("categories") ?: JSONArray()
                val categories = buildList { for (j in 0 until categoriesJson.length()) add(categoriesJson.optString(j)) }
                add(TVProgram(id, start, stop, title, categories, row.optString("year"), row.optString("desc")))
            }
        }.sortedBy { it.start }
        return TVSnapshot(o.optString("source", "EPG"), o.optLong("at"), channels, rows)
    }

    private fun snapshotJson(snapshot: TVSnapshot) = JSONObject().apply {
        put("source", snapshot.source); put("at", snapshot.at)
        put("channels", JSONObject().apply { snapshot.channels.forEach { (k, v) -> put(k, v) } })
        put("rows", JSONArray().apply {
            snapshot.rows.forEach { row ->
                put(JSONObject().apply {
                    put("ch", row.channelId); put("start", row.start); put("stop", row.stop)
                    put("title", row.title); put("year", row.year); put("desc", row.description)
                    put("categories", JSONArray(row.categories))
                })
            }
        })
    }

    private fun parseMovies(o: JSONObject, snapshot: TVSnapshot): Map<String, TVMovieMetadata> {
        val at = o.optLong("at")
        val now = System.currentTimeMillis()
        if (at <= 0 || now - at > 7 * 24 * 60 * 60 * 1000L || at > now + 5 * 60 * 1000L) return emptyMap()
        val validKeys = snapshot.rows.map { movieKey(it) }.toSet()
        val source = o.optJSONObject("movies") ?: return emptyMap()
        val result = linkedMapOf<String, TVMovieMetadata>()
        source.keys().forEach { key ->
            if (key !in validKeys) return@forEach
            val movie = source.optJSONObject(key) ?: return@forEach
            val id = movie.optInt("id")
            val rating = movie.optDouble("vote_average", -1.0)
            val votes = movie.optInt("vote_count", -1)
            if (id <= 0 || rating !in 0.0..10.0 || votes < 0) return@forEach
            val trailer = movie.optString("trailer").takeIf { it.matches(Regex("^[A-Za-z0-9_-]{11}$")) }
            result[key] = TVMovieMetadata(id, rating, votes, trailer)
        }
        return result
    }

    private fun moviesJson(snapshot: TVSnapshot, movies: Map<String, TVMovieMetadata>) = JSONObject().apply {
        put("at", System.currentTimeMillis()); put("schedule_at", snapshot.at)
        put("movies", JSONObject().apply {
            movies.forEach { (key, movie) ->
                put(key, JSONObject().apply {
                    put("id", movie.id); put("vote_average", movie.rating); put("vote_count", movie.votes)
                    put("trailer", movie.trailer ?: JSONObject.NULL)
                })
            }
        })
    }

    private fun parseXmlFeed(address: String, source: String, now: Long): TVSnapshot {
        val bytes = downloadBytes(address, 25_000_000)
        val xmlBytes = if (address.endsWith(".gz")) {
            GZIPInputStream(ByteArrayInputStream(bytes)).use { readLimited(it, 50_000_000) }
        } else bytes
        val parser = Xml.newPullParser()
        parser.setInput(ByteArrayInputStream(xmlBytes), "UTF-8")
        val rawChannels = linkedMapOf<String, String>()
        val rawPrograms = mutableListOf<TVProgram>()
        var event = parser.eventType
        var channelId = ""
        var programChannel = ""
        var programStart = 0L
        var programStop = 0L
        var title = ""
        var year = ""
        var description = ""
        val categories = mutableListOf<String>()
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "channel" -> channelId = parser.getAttributeValue(null, "id").orEmpty()
                    "display-name" -> if (channelId.isNotBlank()) rawChannels[channelId] = parser.nextText().trim()
                    "programme" -> {
                        programChannel = parser.getAttributeValue(null, "channel").orEmpty()
                        programStart = parseXmlTime(parser.getAttributeValue(null, "start"))
                        programStop = parseXmlTime(parser.getAttributeValue(null, "stop"))
                        title = ""; year = ""; description = ""; categories.clear()
                    }
                    "title" -> title = parser.nextText().trim()
                    "category" -> parser.nextText().trim().takeIf { it.isNotBlank() }?.let(categories::add)
                    "desc" -> description = parser.nextText().trim().take(500)
                    "date" -> year = Regex("^(19\\\\d{2}|20\\\\d{2})").find(parser.nextText().trim())?.groupValues?.get(1).orEmpty()
                }
                XmlPullParser.END_TAG -> when (parser.name) {
                    "channel" -> channelId = ""
                    "programme" -> if (programStart > 0 && programStop > programStart && title.isNotBlank() &&
                        programStop >= now - 24 * 60 * 60 * 1000L && programStart <= now + 3 * 24 * 60 * 60 * 1000L) {
                        rawPrograms += TVProgram(programChannel, programStart, programStop, title, categories.toList(), year, description)
                    }
                }
            }
            event = parser.next()
        }
        val labels = rawChannels.mapNotNull { (id, name) -> mapChannel(id, name)?.let { id to it } }.toMap()
        val rows = rawPrograms.filter { labels.containsKey(it.channelId) }
        val selected = linkedMapOf<String, Pair<String, Int>>()
        labels.forEach { (id, label) ->
            val score = rows.count { it.channelId == id } + if (rows.any { it.channelId == id && it.start <= now && now < it.stop }) 10000 else 0
            val previous = selected[label]
            if (previous == null || score > previous.second) selected[label] = id to score
        }
        val keep = selected.values.map { it.first }.toSet()
        val finalChannels = selected.map { (label, pair) -> pair.first to label }.toMap()
        val finalRows = rows.filter { it.channelId in keep }.sortedBy { it.start }
        val liveCount = finalRows.filter { it.start <= now && now < it.stop }.mapNotNull { finalChannels[it.channelId] }.toSet().size
        if (liveCount < 4) error("Δεν υπάρχουν αρκετά τρέχοντα κανάλια.")
        return TVSnapshot(source, now, finalChannels, finalRows)
    }

    private fun mapChannel(id: String, name: String): String? {
        val key = (id + " " + name).lowercase(Locale.ROOT).replace(Regex("[^a-z0-9α-ω]"), "")
        return when {
            "ertnews" in key -> "ΕΡΤ News"
            "ert1" in key || key.contains("ertone") -> "ΕΡΤ1"
            "ert2" in key -> "ΕΡΤ2"
            "ert3" in key -> "ΕΡΤ3"
            "mega" in key -> "MEGA"
            "ant1" in key || "antenna" in key -> "ANT1"
            "alpha" in key -> "ALPHA"
            "star" in key -> "STAR"
            "skai" in key -> "ΣΚΑΪ"
            "open" in key -> "OPEN"
            else -> null
        }
    }

    private fun parseXmlTime(raw: String?): Long {
        if (raw.isNullOrBlank()) return 0L
        val formats = listOf("yyyyMMddHHmmss Z", "yyyyMMddHHmm Z", "yyyyMMddHHmmss")
        for (pattern in formats) {
            try {
                val formatter = SimpleDateFormat(pattern, Locale.US).apply { isLenient = false }
                if (!pattern.contains("Z")) formatter.timeZone = java.util.TimeZone.getTimeZone("Europe/Athens")
                return formatter.parse(raw.trim())?.time ?: 0L
            } catch (_: Exception) {}
        }
        return 0L
    }

    private fun getJson(address: String): JSONObject {
        val bytes = downloadBytes(address, 5_000_000)
        return JSONObject(String(bytes, Charsets.UTF_8))
    }

    private fun downloadBytes(address: String, limit: Int): ByteArray {
        val connection = (URL(address).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10000
            readTimeout = 35000
            setRequestProperty("Accept", "application/json,application/xml,text/xml,application/gzip,*/*")
            setRequestProperty("User-Agent", "SeemsFunnyApplications-TVGuide/1.0")
        }
        try {
            if (connection.responseCode !in 200..299) error("HTTP ${connection.responseCode}")
            return connection.inputStream.use { readLimited(it, limit) }
        } finally {
            connection.disconnect()
        }
    }

    private fun readLimited(input: java.io.InputStream, limit: Int): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        var total = 0
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            total += count
            if (total > limit) error("Το αρχείο προγράμματος είναι υπερβολικά μεγάλο.")
            output.write(buffer, 0, count)
        }
        return output.toByteArray()
    }
}
