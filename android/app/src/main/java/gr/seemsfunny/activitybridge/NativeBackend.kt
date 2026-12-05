package gr.seemsfunny.activitybridge

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Shared HTTP boundary for native screens.
 *
 * Only public Edge Function endpoints are called from the APK. Service-role
 * credentials and direct privileged database access must never be shipped here.
 */
object NativeBackend {
    const val CENTRAL_PROJECT = "https://zrbmsziipzabnniqcpav.supabase.co"
    const val WORK_PROJECT = "https://oikcdjnxkmgrpyedxera.supabase.co"

    suspend fun post(
        projectUrl: String,
        function: String,
        payload: JSONObject,
        headers: Map<String, String> = emptyMap(),
        timeoutMs: Int = 15000
    ): JSONObject = withContext(Dispatchers.IO) {
        require(function.matches(Regex("^[a-z0-9-]+$"))) { "Invalid service name" }
        val connection = (URL("$projectUrl/functions/v1/$function").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Cache-Control", "no-store")
            headers.forEach { (name, value) -> setRequestProperty(name, value) }
        }
        try {
            connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val raw = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            val result = if (raw.isBlank()) JSONObject() else runCatching { JSONObject(raw) }
                .getOrElse { throw IllegalStateException("Η υπηρεσία επέστρεψε μη έγκυρη απάντηση.") }
            if (status !in 200..299 || result.has("error") || (result.has("ok") && !result.optBoolean("ok"))) {
                val message = result.optString("error").ifBlank {
                    result.optString("message").ifBlank { "Σφάλμα επικοινωνίας ($status)." }
                }
                throw NativeApiException(message, status)
            }
            result
        } finally {
            connection.disconnect()
        }
    }

    suspend fun get(
        projectUrl: String,
        function: String,
        query: Map<String, String> = emptyMap(),
        headers: Map<String, String> = emptyMap(),
        timeoutMs: Int = 15000
    ): JSONObject = withContext(Dispatchers.IO) {
        require(function.matches(Regex("^[a-z0-9-]+$"))) { "Invalid service name" }
        val suffix = query.entries.joinToString("&") { (key, value) ->
            URLEncoder.encode(key, "UTF-8") + "=" + URLEncoder.encode(value, "UTF-8")
        }
        val address = "$projectUrl/functions/v1/$function" + if (suffix.isBlank()) "" else "?$suffix"
        val connection = (URL(address).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Cache-Control", "no-store")
            headers.forEach { (name, value) -> setRequestProperty(name, value) }
        }
        try {
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val raw = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            val result = if (raw.isBlank()) JSONObject() else runCatching { JSONObject(raw) }
                .getOrElse { throw IllegalStateException("Η υπηρεσία επέστρεψε μη έγκυρη απάντηση.") }
            if (status !in 200..299 || result.has("error") || result.optBoolean("ok") == false) {
                val message = result.optString("error").ifBlank {
                    result.optString("message").ifBlank { "Σφάλμα επικοινωνίας ($status)." }
                }
                throw NativeApiException(message, status)
            }
            result
        } finally {
            connection.disconnect()
        }
    }
}

class NativeApiException(message: String, val statusCode: Int) : Exception(message)
