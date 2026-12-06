package gr.seemsfunny.activitybridge

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.util.Locale
import java.text.Normalizer
import java.net.HttpURLConnection
import java.net.URL

data class WarehouseSyncResult(
    val mode: String,
    val message: String,
    val revision: Int,
    val isAdmin: Boolean,
    val remote: JSONObject?
)

object NativeWarehouseRepository {
    private const val PREFS = "native-warehouse-v1"
    private const val KEY = "snapshot"
    private const val BACKUP = "before-cloud"
    private val aliases = mapOf(
        "16c2cc7d-70b3-4c1e-b8f3-e963cbad351e" to "82478df4-2b00-4ce1-97c9-3eb423a92e02",
        "0c21933f-19ee-4021-abac-8548b498fbe3" to "eb9c9dc4-eb4e-458a-ac00-6015317e2840",
        "6157d020-6724-4ede-8ee7-8b19741263d3" to "19500192-c1b2-4f3f-b8fd-bbce909f71e4",
        "e3f2c937-92ee-4c89-85df-b059c7acfdb8" to "d2d16d73-52fc-449b-9b24-e1ef57be1ad6"
    )
    val categories = listOf(
        "freezer" to "Κατάψυξη", "other" to "Άλλοι χώροι", "dry" to "Ξηρό",
        "chill" to "Συντήρηση", "orders" to "Παραγγελίες", "receiving" to "Παραλαβή",
        "creta" to "Creta Farm", "ioniki" to "Ιονική", "putaway" to "Τακτοποίηση"
    )
    val putawayDefaults = listOf("Ιονική", "Ιονική παρακαταθήκη", "Creta Farm", "Βιοσαλ", "Βικρε", "Θύρα", "Μέγα γύρος", "Magma Carta")
    val baseRoutes = listOf("Α", "Β", "Γ", "Δ")

    fun load(context: Context): JSONObject {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
        val data = runCatching { if (raw.isNullOrBlank()) JSONObject() else JSONObject(raw) }.getOrDefault(JSONObject())
        ensure(data)
        return data
    }

    fun save(context: Context, data: JSONObject) {
        ensure(data)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, data.toString()).apply()
    }

    fun ensure(data: JSONObject) {
        data.put("version", 1)
        if (!data.has("staff")) data.put("staff", JSONArray())
        if (!data.has("plans")) data.put("plans", JSONObject().put("winter", JSONObject()).put("summer", JSONObject()))
        if (!data.has("days")) data.put("days", JSONObject())
        if (!data.has("season")) data.put("season", "winter")
        if (!data.has("weeklyHistory")) data.put("weeklyHistory", JSONArray())
        if (!data.has("leaveRanges")) data.put("leaveRanges", JSONArray())
        if (!data.has("cloudRevision")) data.put("cloudRevision", 0)
    }

    fun refreshRoster(context: Context, data: JSONObject): Int {
        val directory = NativeWorkRepository.refresh(context)
        val sourceRows = directory.staff.filter { it.role in setOf("driver", "warehouse", "other") }
        require(sourceRows.isNotEmpty() && sourceRows.size <= 1000)
        val staff = data.optJSONArray("staff") ?: JSONArray()
        val used = mutableSetOf<String>()
        val roster = sourceRows
        for (i in 0 until staff.length()) {
            staff.optJSONObject(i)?.put("active", false)
        }
        roster.forEach { source ->
            val aliasId = aliases[source.id].orEmpty()
            var match: JSONObject? = null
            for (i in 0 until staff.length()) {
                val old = staff.optJSONObject(i) ?: continue
                val oldId = old.optString("id")
                val oldSource = old.optString("sourceId")
                if (oldId !in used && (oldSource == source.id || oldId == source.id || (aliasId.isNotBlank() && (oldSource == aliasId || oldId == aliasId)))) {
                    match = old; break
                }
            }
            if (match == null) {
                val matches = (0 until staff.length()).mapNotNull { staff.optJSONObject(it) }
                    .filter { it.optString("id") !in used && it.optString("sourceId").isBlank() && normalizeName(it.optString("name")) == normalizeName(source.name) }
                if (matches.size == 1) match = matches.first()
            }
            val row = match ?: JSONObject().put("id", source.id).also { staff.put(it) }
            val localId = row.optString("id").ifBlank { source.id }
            row.put("id", localId).put("sourceId", source.id).put("name", source.name)
                .put("role", source.role).put("active", source.active)
            used += localId
        }
        data.put("staff", staff)
        data.put("staffLinked", true)
        data.put("staffSyncedAt", java.time.Instant.now().toString())
        val leaves = JSONArray()
        directory.leaves.forEach { leave ->
            leaves.put(JSONObject().put("staffId", leave.staffId).put("start", leave.startDate).put("end", leave.endDate))
        }
        data.put("leaveRanges", leaves)
        data.put("leaveSyncedAt", java.time.Instant.now().toString())
        save(context, data)
        return sourceRows.size
    }

    fun staff(data: JSONObject): List<JSONObject> = buildList {
        val rows = data.optJSONArray("staff") ?: return@buildList
        for (i in 0 until rows.length()) rows.optJSONObject(i)?.let { add(it) }
    }

    fun canSelect(data: JSONObject, staffId: String, date: String): Boolean {
        val person = staff(data).firstOrNull { it.optString("id") == staffId } ?: return false
        if (!person.optBoolean("active")) return false
        val sourceId = person.optString("sourceId").ifBlank { staffId }
        val leaves = data.optJSONArray("leaveRanges") ?: JSONArray()
        for (i in 0 until leaves.length()) {
            val leave = leaves.optJSONObject(i) ?: continue
            if (leave.optString("staffId") == sourceId && leave.optString("start") <= date && leave.optString("end") >= date) return false
        }
        return true
    }

    fun getDay(data: JSONObject, date: String): JSONObject {
        val days = data.optJSONObject("days") ?: JSONObject().also { data.put("days", it) }
        val existing = days.optJSONObject(date)
        if (existing != null) {
            if (!existing.has("skipped")) existing.put("skipped", JSONObject())
            if (!existing.has("entries")) existing.put("entries", JSONObject())
            return existing
        }
        val routes = defaultRoutes(data, date)
        val created = JSONObject().put("season", data.optString("season", "winter"))
            .put("routes", JSONArray(routes)).put("entries", JSONObject()).put("skipped", JSONObject())
        days.put(date, created)
        return created
    }

    fun defaultRoutes(data: JSONObject, date: String): List<String> {
        val weekday = runCatching { LocalDate.parse(date).dayOfWeek.value }.getOrDefault(6)
        if (weekday !in 1..5) return emptyList()
        val week = weeklyAt(data, date)
        val rows = week.optJSONArray(weekday.toString()) ?: return baseRoutes
        val result = mutableListOf<String>()
        for (i in 0 until rows.length()) {
            val row = rows.optJSONObject(i) ?: continue
            if (row.optBoolean("enabled") || row.optString("name") in baseRoutes) result += row.optString("name")
        }
        return result.ifEmpty { baseRoutes }
    }

    fun weeklyAt(data: JSONObject, date: String): JSONObject {
        val revisions = data.optJSONArray("weeklyHistory") ?: JSONArray()
        var best: JSONObject? = null
        var bestDate = ""
        for (i in 0 until revisions.length()) {
            val row = revisions.optJSONObject(i) ?: continue
            val from = row.optString("from")
            if (from <= date && from >= bestDate) { bestDate = from; best = row.optJSONObject("week") }
        }
        if (best != null) return best
        return data.optJSONObject("plans")?.optJSONObject(data.optString("season", "winter")) ?: JSONObject()
    }

    fun cloudSnapshot(data: JSONObject): JSONObject {
        val days = JSONObject(data.optJSONObject("days")?.toString() ?: "{}")
        val people = JSONObject()
        val staffById = staff(data).associateBy { it.optString("id") }
        val dayKeys = days.keys()
        while (dayKeys.hasNext()) {
            val day = days.optJSONObject(dayKeys.next()) ?: continue
            val entries = day.optJSONObject("entries") ?: continue
            val categories = entries.keys()
            while (categories.hasNext()) {
                val category = categories.next()
                val byRoute = entries.optJSONObject(category) ?: continue
                val routes = byRoute.keys()
                while (routes.hasNext()) {
                    val route = routes.next()
                    val ids = byRoute.optJSONArray(route) ?: continue
                    val mapped = JSONArray()
                    for (i in 0 until ids.length()) {
                        val id = ids.optString(i)
                        val person = staffById[id]
                        val canonical = person?.optString("sourceId")?.takeIf { it.isNotBlank() } ?: id
                        people.put(canonical, person?.optString("name") ?: "Παλαιά εγγραφή")
                        mapped.put(canonical)
                    }
                    byRoute.put(route, mapped)
                }
            }
        }
        return JSONObject().put("version", 1).put("days", days).put("people", people)
            .put("plans", JSONObject(data.optJSONObject("plans")?.toString() ?: "{}"))
            .put("weeklyHistory", JSONArray(data.optJSONArray("weeklyHistory")?.toString() ?: "[]"))
            .put("season", data.optString("season", "winter"))
    }

    fun sameCloudSnapshot(first: JSONObject, second: JSONObject): Boolean = comparable(first) == comparable(second)

    fun cloudDirty(data: JSONObject): Boolean {
        val base = data.optJSONObject("cloudBase") ?: return hasLocalWork(data)
        return comparable(cloudSnapshot(data)) != comparable(base)
    }

    fun hasLocalWork(data: JSONObject): Boolean {
        val days = data.optJSONObject("days") ?: JSONObject()
        val dayKeys = days.keys()
        while (dayKeys.hasNext()) {
            val day = days.optJSONObject(dayKeys.next()) ?: continue
            if ((day.optJSONObject("startedAt")?.length() ?: 0) > 0) return true
            if ((day.optJSONObject("taskStartedAt")?.length() ?: 0) > 0) return true
            if (day.optBoolean("manualRoutes")) return true
            val entries = day.optJSONObject("entries") ?: JSONObject()
            val categories = entries.keys()
            while (categories.hasNext()) {
                val byRoute = entries.optJSONObject(categories.next()) ?: continue
                val routes = byRoute.keys()
                while (routes.hasNext()) if ((byRoute.optJSONArray(routes.next())?.length() ?: 0) > 0) return true
            }
            val skipped = day.optJSONObject("skipped") ?: JSONObject()
            val skipCategories = skipped.keys()
            while (skipCategories.hasNext()) {
                val byRoute = skipped.optJSONObject(skipCategories.next()) ?: continue
                val routes = byRoute.keys()
                while (routes.hasNext()) if (byRoute.optBoolean(routes.next())) return true
            }
        }
        if ((data.optJSONArray("weeklyHistory")?.length() ?: 0) > 0) return true
        val plans = data.optJSONObject("plans") ?: return false
        return listOf("winter", "summer").any { (plans.optJSONObject(it)?.length() ?: 0) > 0 }
    }

    fun pushSettings(context: Context): JSONObject =
        pushRequest(context, JSONObject().put("action", "settings"))

    fun savePushSettings(context: Context, enabled: Boolean, times: List<String>): JSONObject {
        val values = JSONArray().apply { times.forEach { put(it) } }
        return pushRequest(
            context,
            JSONObject().put("action", "save_settings").put("enabled", enabled).put("times", values)
        )
    }

    private fun pushRequest(context: Context, body: JSONObject): JSONObject {
        val session = NativeAuthRepository.sessionToken(context)?.takeIf { it.isNotBlank() }
            ?: error("Χρειάζεται εγκεκριμένη σύνδεση εργασίας.")
        val connection = (URL("https://oikcdjnxkmgrpyedxera.supabase.co/functions/v1/apothiki-push").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 10000
            readTimeout = 15000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "application/json")
            setRequestProperty("x-predictions-session", session)
        }
        try {
            connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val raw = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            val json = JSONObject(raw.ifBlank { "{}" })
            if (status !in 200..299 || !json.optBoolean("ok")) {
                throw IllegalStateException(json.optString("error").ifBlank { "Η υπηρεσία ειδοποιήσεων απέτυχε ($status)." })
            }
            return json
        } finally { connection.disconnect() }
    }

    fun readCloud(context: Context): JSONObject = NativeAuthRepository.workDirectory(context, "warehouse_read")

    fun writeCloud(context: Context, revision: Int, snapshot: JSONObject): JSONObject =
        NativeAuthRepository.workDirectory(
            context, "warehouse_write",
            JSONObject().put("revision", revision).put("snapshot", snapshot)
        )

    fun applyCloud(context: Context, data: JSONObject, snapshot: JSONObject, revision: Int) {
        require(snapshot.optInt("version") == 1)
        val people = snapshot.optJSONObject("people") ?: error("Missing people")
        val staff = data.optJSONArray("staff") ?: JSONArray()
        val bySource = mutableMapOf<String, JSONObject>()
        val byId = mutableMapOf<String, JSONObject>()
        for (i in 0 until staff.length()) {
            val row = staff.optJSONObject(i) ?: continue
            byId[row.optString("id")] = row
            row.optString("sourceId").takeIf { it.isNotBlank() }?.let { bySource[it] = row }
        }
        val idMap = mutableMapOf<String, String>()
        val keys = people.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val name = people.optString(key)
            val row = bySource[key] ?: byId[key] ?: JSONObject().put("id", key).put("role", "warehouse").put("active", false).also { staff.put(it) }
            row.put("sourceId", key).put("name", name)
            idMap[key] = row.optString("id", key)
        }
        val days = JSONObject(snapshot.optJSONObject("days")?.toString() ?: "{}")
        val dayKeys = days.keys()
        while (dayKeys.hasNext()) {
            val day = days.optJSONObject(dayKeys.next()) ?: continue
            val entries = day.optJSONObject("entries") ?: continue
            val categories = entries.keys()
            while (categories.hasNext()) {
                val byRoute = entries.optJSONObject(categories.next()) ?: continue
                val routes = byRoute.keys()
                while (routes.hasNext()) {
                    val route = routes.next()
                    val ids = byRoute.optJSONArray(route) ?: continue
                    val mapped = JSONArray()
                    for (i in 0 until ids.length()) mapped.put(idMap[ids.optString(i)] ?: ids.optString(i))
                    byRoute.put(route, mapped)
                }
            }
        }
        data.put("staff", staff).put("days", days)
            .put("plans", JSONObject(snapshot.optJSONObject("plans")?.toString() ?: "{}"))
            .put("weeklyHistory", JSONArray(snapshot.optJSONArray("weeklyHistory")?.toString() ?: "[]"))
            .put("season", snapshot.optString("season", "winter"))
            .put("cloudRevision", revision)
            .put("cloudBase", snapshot)
        save(context, data)
    }

    fun setCloudBase(context: Context, data: JSONObject, snapshot: JSONObject, revision: Int) {
        data.put("cloudRevision", revision).put("cloudBase", snapshot)
        save(context, data)
    }

    fun backup(data: JSONObject): String =
        JSONObject().put("format", "apothiki-local-backup").put("version", 1)
            .put("exportedAt", java.time.Instant.now().toString())
            .put("data", JSONObject(data.toString())).toString(2)

    fun importBackup(raw: String): JSONObject {
        require(raw.length <= 25 * 1024 * 1024)
        val root = JSONObject(raw)
        require(root.optString("format") == "apothiki-local-backup" && root.optInt("version") == 1)
        val data = root.optJSONObject("data") ?: error("Λείπουν δεδομένα backup.")
        ensure(data)
        require(data.optJSONObject("days") != null && data.optJSONArray("staff") != null)
        return data
    }

    fun saveSafetyBackup(context: Context, data: JSONObject) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(BACKUP, data.toString()).apply()
    }

    fun safetyBackup(context: Context): String? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(BACKUP, null)

    private fun comparable(snapshot: JSONObject): String {
        val copy = JSONObject(snapshot.toString())
        copy.remove("people")
        return stable(copy)
    }

    private fun stable(value: Any?): String = when (value) {
        null, JSONObject.NULL -> "null"
        is JSONObject -> value.keys().asSequence().toList().sorted().joinToString(prefix = "{", postfix = "}") { key ->
            JSONObject.quote(key) + ":" + stable(value.opt(key))
        }
        is JSONArray -> (0 until value.length()).joinToString(prefix = "[", postfix = "]") { stable(value.opt(it)) }
        is String -> JSONObject.quote(value)
        is Number, is Boolean -> value.toString()
        else -> JSONObject.quote(value.toString())
    }

    private fun normalizeName(value: String): String =
        Normalizer.normalize(value.trim(), Normalizer.Form.NFD).replace(Regex("\\\\p{M}"), "")
            .lowercase(Locale("el", "GR")).replace('ς', 'σ')
}
