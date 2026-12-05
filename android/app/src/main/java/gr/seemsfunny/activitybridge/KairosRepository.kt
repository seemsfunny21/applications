package gr.seemsfunny.activitybridge

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.Instant
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class WeatherPlace(
    val name: String,
    val region: String,
    val country: String,
    val latitude: Double,
    val longitude: Double
) {
    val label: String get() = listOf(name, region, country).filter { it.isNotBlank() }.joinToString(" · ")
}

data class WeatherCurrent(
    val time: String,
    val temperature: Double,
    val feelsLike: Double,
    val humidity: Int,
    val code: Int,
    val wind: Double,
    val gust: Double,
    val isDay: Boolean,
    val precipitation: Double,
    val cloudCover: Int
)

data class WeatherHour(
    val time: String,
    val temperature: Double,
    val code: Int,
    val rainProbability: Int,
    val precipitation: Double,
    val wind: Double,
    val gust: Double,
    val uv: Double,
    val isDay: Boolean,
    val humidity: Int
)

data class WeatherDay(
    val date: String,
    val code: Int,
    val maximum: Double,
    val minimum: Double,
    val rainProbability: Int,
    val wind: Double,
    val sunrise: String,
    val sunset: String
)

data class CyclingWindow(val start: String, val end: String, val date: String, val score: Int)

data class WeatherForecast(
    val current: WeatherCurrent,
    val hourly: List<WeatherHour>,
    val daily: List<WeatherDay>,
    val updatedAt: Long
)

object KairosRepository {
    private const val PREFS = "native-kairos-v1"
    private const val PLACE_KEY = "place"
    private const val CACHE_MAX_AGE = 15 * 60 * 1000L
    private val defaultPlace = WeatherPlace("Ιωάννινα", "Ήπειρος", "Ελλάδα", 39.665, 20.8537)

    fun loadPlace(context: Context): WeatherPlace {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(PLACE_KEY, null)
            ?: return defaultPlace
        return runCatching {
            val o = JSONObject(raw)
            WeatherPlace(
                o.getString("name"), o.optString("region"), o.optString("country"),
                o.getDouble("latitude"), o.getDouble("longitude")
            )
        }.getOrDefault(defaultPlace)
    }

    fun savePlace(context: Context, place: WeatherPlace) {
        val o = JSONObject()
            .put("name", place.name).put("region", place.region).put("country", place.country)
            .put("latitude", place.latitude).put("longitude", place.longitude)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(PLACE_KEY, o.toString()).apply()
    }

    private fun cacheKey(place: WeatherPlace): String {
        val latitude = String.format(java.util.Locale.US, "%.3f", place.latitude)
        val longitude = String.format(java.util.Locale.US, "%.3f", place.longitude)
        return "forecast-$latitude,$longitude"
    }
    private fun updatedKey(place: WeatherPlace) = cacheKey(place) + "-updated"

    fun cachedForecast(context: Context, place: WeatherPlace = loadPlace(context)): Pair<WeatherForecast, Boolean>? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val raw = prefs.getString(cacheKey(place), null) ?: return null
        return runCatching {
            val updated = prefs.getLong(updatedKey(place), 0L)
            val forecast = parseCachedForecast(JSONObject(raw))
            forecast to (System.currentTimeMillis() - updated > CACHE_MAX_AGE)
        }.getOrNull()
    }

    private fun saveForecast(context: Context, place: WeatherPlace, forecast: WeatherForecast) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(cacheKey(place), forecastJson(forecast).toString())
            .putLong(updatedKey(place), forecast.updatedAt)
            .apply()
    }

    suspend fun refresh(context: Context, place: WeatherPlace = loadPlace()): WeatherForecast {
        val forecast = withContext(Dispatchers.IO) {
            val query = mapOf(
                "latitude" to place.latitude.toString(),
                "longitude" to place.longitude.toString(),
                "current" to "temperature_2m,relative_humidity_2m,apparent_temperature,is_day,weather_code,wind_speed_10m,wind_gusts_10m,precipitation,cloud_cover",
                "hourly" to "temperature_2m,precipitation_probability,precipitation,weather_code,wind_speed_10m,wind_gusts_10m,relative_humidity_2m,uv_index,is_day",
                "daily" to "weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max,wind_speed_10m_max,sunrise,sunset",
                "timezone" to "auto",
                "wind_speed_unit" to "kmh",
                "temperature_unit" to "celsius",
                "precipitation_unit" to "mm",
                "forecast_days" to "7"
            )
            val address = "https://api.open-meteo.com/v1/forecast?" + query.entries.joinToString("&") {
                URLEncoder.encode(it.key, "UTF-8") + "=" + URLEncoder.encode(it.value, "UTF-8")
            }
            val payload = getJson(address)
            parseForecast(payload)
        }
        saveForecast(context, place, forecast)
        return forecast
    }

    suspend fun searchPlaces(query: String): List<WeatherPlace> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.length < 2) return@withContext emptyList()
        val address = "https://geocoding-api.open-meteo.com/v1/search?name=" +
            URLEncoder.encode(clean, "UTF-8") + "&count=8&language=el&format=json"
        val payload = getJson(address)
        val rows = payload.optJSONArray("results") ?: return@withContext emptyList()
        buildList {
            for (i in 0 until rows.length()) {
                val row = rows.optJSONObject(i) ?: continue
                val lat = row.optDouble("latitude", Double.NaN)
                val lon = row.optDouble("longitude", Double.NaN)
                if (!lat.isFinite() || !lon.isFinite()) continue
                add(
                    WeatherPlace(
                        row.optString("name"),
                        row.optString("admin1"),
                        row.optString("country"),
                        lat,
                        lon
                    )
                )
            }
        }
    }

    fun cyclingWindows(forecast: WeatherForecast): List<CyclingWindow> {
        val now = forecast.current.time.take(13)
        val start = forecast.hourly.indexOfFirst { it.time.take(13) >= now }.coerceAtLeast(0)
        val candidates = mutableListOf<Pair<Int, Int>>()
        for (i in start until min(forecast.hourly.size - 1, start + 48)) {
            val first = score(forecast.hourly[i]) ?: continue
            val second = score(forecast.hourly[i + 1]) ?: continue
            candidates += i to (min(first, second) * 0.65 + max(first, second) * 0.35).roundToInt()
        }
        val selected = mutableListOf<Pair<Int, Int>>()
        for (item in candidates.sortedWith(compareByDescending<Pair<Int, Int>> { it.second }.thenBy { it.first })) {
            if (selected.all { kotlin.math.abs(it.first - item.first) >= 3 }) {
                selected += item
                if (selected.size == 3) break
            }
        }
        return selected.sortedBy { it.first }.mapNotNull { (index, value) ->
            val first = forecast.hourly.getOrNull(index) ?: return@mapNotNull null
            val end = forecast.hourly.getOrNull(index + 2)?.time ?: forecast.hourly.getOrNull(index + 1)?.time ?: first.time
            CyclingWindow(first.time, end, first.time.take(10), value)
        }
    }

    fun currentCyclingScore(forecast: WeatherForecast): Int? {
        val key = forecast.current.time.take(13)
        val index = forecast.hourly.indexOfFirst { it.time.take(13) >= key }
        return score(forecast.hourly.getOrNull(index.coerceAtLeast(0)) ?: return null)
    }

    private fun score(hour: WeatherHour): Int? {
        if (!hour.isDay) return null
        var value = 100.0
        value -= max(0, hour.rainProbability - 10) * 0.62
        if (hour.precipitation > 0.2) value -= 18
        value -= max(0.0, hour.wind - 12) * 1.3
        value -= max(0.0, hour.gust - 23) * 0.72
        if (hour.temperature < 12) value -= (12 - hour.temperature) * 2.2
        if (hour.temperature > 26) value -= (hour.temperature - 26) * 3
        if (hour.code >= 95) value -= 40
        if (hour.code in 71..86) value -= 28
        return value.coerceIn(0.0, 100.0).roundToInt()
    }

    private fun parseForecast(o: JSONObject): WeatherForecast {
        val current = o.getJSONObject("current")
        val hourly = o.getJSONObject("hourly")
        val daily = o.getJSONObject("daily")
        val hours = hourly.getJSONArray("time")
        val hourRows = buildList {
            for (i in 0 until hours.length()) {
                add(
                    WeatherHour(
                        hours.getString(i),
                        hourly.number("temperature_2m", i),
                        hourly.integer("weather_code", i),
                        hourly.integer("precipitation_probability", i),
                        hourly.number("precipitation", i),
                        hourly.number("wind_speed_10m", i),
                        hourly.number("wind_gusts_10m", i),
                        hourly.number("uv_index", i),
                        hourly.integer("is_day", i) == 1,
                        hourly.integer("relative_humidity_2m", i)
                    )
                )
            }
        }
        val dates = daily.getJSONArray("time")
        val dayRows = buildList {
            for (i in 0 until dates.length()) {
                add(
                    WeatherDay(
                        dates.getString(i),
                        daily.integer("weather_code", i),
                        daily.number("temperature_2m_max", i),
                        daily.number("temperature_2m_min", i),
                        daily.integer("precipitation_probability_max", i),
                        daily.number("wind_speed_10m_max", i),
                        daily.string("sunrise", i),
                        daily.string("sunset", i)
                    )
                )
            }
        }
        return WeatherForecast(
            WeatherCurrent(
                current.optString("time"),
                current.optDouble("temperature_2m", 0.0),
                current.optDouble("apparent_temperature", 0.0),
                current.optInt("relative_humidity_2m"),
                current.optInt("weather_code"),
                current.optDouble("wind_speed_10m", 0.0),
                current.optDouble("wind_gusts_10m", 0.0),
                current.optInt("is_day") == 1,
                current.optDouble("precipitation", 0.0),
                current.optInt("cloud_cover")
            ),
            hourRows,
            dayRows,
            System.currentTimeMillis()
        )
    }

    private fun forecastJson(f: WeatherForecast) = JSONObject().apply {
        put("updatedAt", f.updatedAt)
        put("current", JSONObject().apply {
            put("time", f.current.time); put("temperature", f.current.temperature)
            put("feelsLike", f.current.feelsLike); put("humidity", f.current.humidity)
            put("code", f.current.code); put("wind", f.current.wind); put("gust", f.current.gust)
            put("isDay", f.current.isDay); put("precipitation", f.current.precipitation); put("cloudCover", f.current.cloudCover)
        })
        put("hourly", JSONArray().apply {
            f.hourly.forEach { h -> put(JSONObject().apply {
                put("time", h.time); put("temperature", h.temperature); put("code", h.code)
                put("rainProbability", h.rainProbability); put("precipitation", h.precipitation)
                put("wind", h.wind); put("gust", h.gust); put("uv", h.uv); put("isDay", h.isDay); put("humidity", h.humidity)
            }) }
        })
        put("daily", JSONArray().apply {
            f.daily.forEach { d -> put(JSONObject().apply {
                put("date", d.date); put("code", d.code); put("maximum", d.maximum)
                put("minimum", d.minimum); put("rainProbability", d.rainProbability)
                put("wind", d.wind); put("sunrise", d.sunrise); put("sunset", d.sunset)
            }) }
        })
    }

    private fun parseCachedForecast(o: JSONObject): WeatherForecast {
        val c = o.getJSONObject("current")
        val hs = o.getJSONArray("hourly")
        val ds = o.getJSONArray("daily")
        val hours = buildList {
            for (i in 0 until hs.length()) {
                val h = hs.getJSONObject(i)
                add(WeatherHour(h.getString("time"), h.getDouble("temperature"), h.getInt("code"),
                    h.getInt("rainProbability"), h.getDouble("precipitation"), h.getDouble("wind"),
                    h.getDouble("gust"), h.getDouble("uv"), h.getBoolean("isDay"), h.getInt("humidity"))
            }
        }
        val days = buildList {
            for (i in 0 until ds.length()) {
                val d = ds.getJSONObject(i)
                add(WeatherDay(d.getString("date"), d.getInt("code"), d.getDouble("maximum"),
                    d.getDouble("minimum"), d.getInt("rainProbability"), d.getDouble("wind"),
                    d.getString("sunrise"), d.getString("sunset")))
            }
        }
        return WeatherForecast(
            WeatherCurrent(c.getString("time"), c.getDouble("temperature"), c.getDouble("feelsLike"),
                c.getInt("humidity"), c.getInt("code"), c.getDouble("wind"), c.getDouble("gust"), c.getBoolean("isDay"), c.getDouble("precipitation"), c.getInt("cloudCover")),
            hours, days, o.optLong("updatedAt", System.currentTimeMillis())
        )
    }

    private fun JSONObject.number(key: String, index: Int): Double =
        optJSONArray(key)?.optDouble(index, 0.0) ?: 0.0

    private fun JSONObject.integer(key: String, index: Int): Int =
        optJSONArray(key)?.optInt(index, 0) ?: 0

    private fun JSONObject.string(key: String, index: Int): String =
        optJSONArray(key)?.optString(index).orEmpty()

    private fun getJson(address: String): JSONObject {
        val connection = (URL(address).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10000
            readTimeout = 12000
            setRequestProperty("Accept", "application/json")
        }
        try {
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val raw = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (status !in 200..299) throw IllegalStateException("Η υπηρεσία καιρού δεν απάντησε ($status).")
            return JSONObject(raw)
        } finally {
            connection.disconnect()
        }
    }
}
