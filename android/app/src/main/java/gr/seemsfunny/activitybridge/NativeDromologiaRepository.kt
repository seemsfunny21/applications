package gr.seemsfunny.activitybridge

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

private const val DROMOLOGIA_URL = "https://oikcdjnxkmgrpyedxera.supabase.co/functions/v1/dromologia"

data class DromologiaRoute(val code: String, val name: String, val sortOrder: Int)
data class DromologiaDriver(val id: String, val name: String, val active: Boolean)
data class DromologiaRun(
    val id: String,
    val serviceDate: String,
    val routeCode: String,
    val driverId: String,
    val departureAt: String,
    val arrivalAt: String?,
    val estimatedReturnAt: String?,
    val estimationSamples: Int
)
data class DromologiaDriverStat(
    val driverId: String,
    val routeCode: String,
    val trips: Int,
    val averageSeconds: Double,
    val lastSeconds: Int?
)
data class DromologiaRouteStat(val routeCode: String, val trips: Int, val averageSeconds: Double)

data class DromologiaState(
    val todayDate: String,
    val routes: List<DromologiaRoute>,
    val drivers: List<DromologiaDriver>,
    val today: List<DromologiaRun>,
    val stats: List<DromologiaDriverStat>,
    val routeStats: List<DromologiaRouteStat>
)

object NativeDromologiaRepository {
    fun state(): DromologiaState {
        val o = getJson("$DROMOLOGIA_URL?api=state")
        return DromologiaState(
            o.optString("todayDate"),
            parseRoutes(o.optJSONArray("routes")),
            parseDrivers(o.optJSONArray("drivers")),
            parseRuns(o.optJSONArray("today")),
            parseDriverStats(o.optJSONArray("stats")),
            parseRouteStats(o.optJSONArray("routeStats"))
        )
    }

    fun history(from: String, to: String, offset: Int = 0, limit: Int = 500): List<DromologiaRun> {
        val url = "$DROMOLOGIA_URL?api=history&from=$from&to=$to&offset=$offset&limit=$limit"
        return parseRuns(getJson(url).optJSONArray("rows"))
    }

    fun routeBaselines(): JSONObject =
        getJson("https://oikcdjnxkmgrpyedxera.supabase.co/functions/v1/douleia-route-baselines")

    fun action(action: String, fields: JSONObject): JSONObject = post("$DROMOLOGIA_URL?api=$action", fields)

    private fun parseRoutes(rows: JSONArray?): List<DromologiaRoute> = buildList {
        val data = rows ?: return@buildList
        for (i in 0 until data.length()) {
            val row = data.optJSONObject(i) ?: continue
            add(DromologiaRoute(row.optString("code"), row.optString("name"), row.optInt("sort_order")))
        }
    }

    private fun parseDrivers(rows: JSONArray?): List<DromologiaDriver> = buildList {
        val data = rows ?: return@buildList
        for (i in 0 until data.length()) {
            val row = data.optJSONObject(i) ?: continue
            add(DromologiaDriver(row.optString("id"), row.optString("name"), row.optBoolean("is_active")))
        }
    }

    private fun parseRuns(rows: JSONArray?): List<DromologiaRun> = buildList {
        val data = rows ?: return@buildList
        for (i in 0 until data.length()) {
            val row = data.optJSONObject(i) ?: continue
            add(
                DromologiaRun(
                    row.optString("id"), row.optString("service_date"), row.optString("route_code"),
                    row.optString("driver_id"), row.optString("departure_at"),
                    row.optString("arrival_at").takeIf { it.isNotBlank() && it != "null" },
                    row.optString("estimated_return_at").takeIf { it.isNotBlank() && it != "null" },
                    row.optInt("estimation_samples")
                )
            )
        }
    }

    private fun parseDriverStats(rows: JSONArray?): List<DromologiaDriverStat> = buildList {
        val data = rows ?: return@buildList
        for (i in 0 until data.length()) {
            val row = data.optJSONObject(i) ?: continue
            add(
                DromologiaDriverStat(
                    row.optString("driver_id"), row.optString("route_code"), row.optInt("trips"),
                    row.optDouble("avg_seconds"), if (row.isNull("last_seconds")) null else row.optInt("last_seconds")
                )
            )
        }
    }

    private fun parseRouteStats(rows: JSONArray?): List<DromologiaRouteStat> = buildList {
        val data = rows ?: return@buildList
        for (i in 0 until data.length()) {
            val row = data.optJSONObject(i) ?: continue
            add(DromologiaRouteStat(row.optString("route_code"), row.optInt("trips"), row.optDouble("avg_seconds")))
        }
    }

    private fun getJson(address: String): JSONObject {
        val connection = (URL(address).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10000
            readTimeout = 15000
            setRequestProperty("Accept", "application/json")
        }
        try {
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val raw = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            val json = JSONObject(raw.ifBlank { "{}" })
            if (status !in 200..299) throw IllegalStateException(json.optString("error").ifBlank { "Η υπηρεσία Δρομολογίων δεν απάντησε ($status)." })
            return json
        } finally { connection.disconnect() }
    }

    private fun post(address: String, body: JSONObject): JSONObject {
        val connection = (URL(address).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 10000
            readTimeout = 15000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "application/json")
        }
        try {
            connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val raw = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            val json = JSONObject(raw.ifBlank { "{}" })
            if (status !in 200..299) throw IllegalStateException(json.optString("error").ifBlank { "Η ενέργεια απέτυχε ($status)." })
            if (json.has("error")) throw IllegalStateException(json.optString("error"))
            return json
        } finally { connection.disconnect() }
    }
}
