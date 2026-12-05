package gr.seemsfunny.activitybridge

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

object PredictionsRepository {
    private const val PUSH_URL = "https://zrbmsziipzabnniqcpav.supabase.co/functions/v1/predictions-push"

    fun state(context: Context): JSONObject = NativeAuthRepository.predictionsAction(context, "state")

    fun action(context: Context, action: String, fields: JSONObject = JSONObject()): JSONObject =
        NativeAuthRepository.predictionsAction(context, action, fields)

    fun casino(context: Context, operation: String, fields: JSONObject = JSONObject(), requestId: String = UUID.randomUUID().toString()): JSONObject {
        fields.put("operation", operation).put("request_id", requestId)
        return action(context, "casino", fields)
    }

    fun push(context: Context, action: String, fields: JSONObject = JSONObject()): JSONObject {
        val token = NativeAuthRepository.sessionToken(context) ?: error("Χρειάζεται σύνδεση.")
        val body = JSONObject(fields.toString()).put("action", action)
        val connection = (URL(PUSH_URL).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 10000
            readTimeout = 15000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "application/json")
            setRequestProperty("X-Predictions-Session", token)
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
}
