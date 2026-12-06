package gr.seemsfunny.activitybridge

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object NativeAuthRepository {
    private const val CENTRAL = "https://zrbmsziipzabnniqcpav.supabase.co/functions/v1"
    private const val WORK = "https://oikcdjnxkmgrpyedxera.supabase.co/functions/v1/work-directory"
    private const val SESSION_KEY = "predictions_session"
    private const val ADMIN_KEY = "system_admin_token"

    fun sessionToken(context: Context) = SecureTokenStore.get(context, SESSION_KEY)
    fun updateSessionToken(context: Context, token: String) = SecureTokenStore.put(context, SESSION_KEY, token)
    fun adminToken(context: Context) = SecureTokenStore.get(context, ADMIN_KEY)

    fun loginProfiles(): List<String> {
        val response = post("$CENTRAL/predictions-account", JSONObject().put("action", "login_profiles"))
        val profiles = response.optJSONArray("profiles") ?: JSONArray()
        return buildList {
            for (i in 0 until profiles.length()) {
                val name = profiles.optJSONObject(i)?.optString("nickname").orEmpty()
                if (name.isNotBlank()) add(name)
            }
        }
    }

    fun registrationOptions(): JSONArray =
        post("$CENTRAL/predictions-account", JSONObject().put("action", "registration_options"))
            .optJSONArray("staff") ?: JSONArray()

    fun login(context: Context, nickname: String, pin: String): JSONObject {
        val response = post(
            "$CENTRAL/predictions-account",
            JSONObject().put("action", "login").put("nickname", nickname).put("pin", pin)
        )
        val token = response.optString("token")
        require(token.matches(Regex("^[a-f0-9]{64}$"))) { "Η σύνδεση δεν επέστρεψε έγκυρο token." }
        SecureTokenStore.put(context, SESSION_KEY, token)
        return post("$CENTRAL/predictions-account", JSONObject().put("action", "state"), token)
    }

    fun register(context: Context, staffId: String, pin: String): JSONObject {
        val response = post(
            "$CENTRAL/predictions-account",
            JSONObject().put("action", "register").put("staff_id", staffId).put("pin", pin)
        )
        val token = response.optString("token")
        require(token.matches(Regex("^[a-f0-9]{64}$"))) { "Η εγγραφή δεν επέστρεψε έγκυρο token." }
        SecureTokenStore.put(context, SESSION_KEY, token)
        return post("$CENTRAL/predictions-account", JSONObject().put("action", "state"), token)
    }

    fun workAccess(context: Context): JSONObject {
        val token = sessionToken(context) ?: error("Χρειάζεται σύνδεση.")
        return post("$CENTRAL/predictions-account", JSONObject().put("action", "work_access"), token)
    }

    fun predictionsAction(context: Context, action: String, fields: JSONObject = JSONObject()): JSONObject {
        val token = sessionToken(context) ?: error("Χρειάζεται σύνδεση.")
        fields.put("action", action)
        return post("$CENTRAL/predictions-account", fields, token)
    }

    fun workDirectory(context: Context, action: String, fields: JSONObject = JSONObject()): JSONObject {
        val token = sessionToken(context) ?: error("Χρειάζεται σύνδεση.")
        fields.put("action", action)
        return post(WORK, fields, token)
    }

    fun logout(context: Context) {
        // Disable account-bound native notifications before the shared work session is cleared.
        runCatching { NativeVoltesRepository.fcm(context, "predictionsEnabled", enabled = false) }
        runCatching { NativeVoltesRepository.fcm(context, "adminBackupEnabled", enabled = false) }
        runCatching { NativeVoltesRepository.fcm(context, "dromologiaEnabled", enabled = false) }
        runCatching { NativeVoltesRepository.fcm(context, "apothikiEnabled", enabled = false) }
        runCatching { predictionsAction(context, "logout") }
        SecureTokenStore.remove(context, SESSION_KEY)
    }

    fun adminLogin(context: Context, pin: String): JSONObject {
        val response = post(
            "$CENTRAL/system-maintenance",
            JSONObject().put("action", "login").put("pin", pin)
        )
        val token = response.optString("adminToken")
        require(token.isNotBlank()) { "Δεν επιστράφηκε token διαχειριστή." }
        SecureTokenStore.put(context, ADMIN_KEY, token)
        return response
    }

    fun adminAction(context: Context, action: String, confirm: Boolean = false): JSONObject {
        val token = adminToken(context) ?: error("Απαιτείται σύνδεση διαχειριστή.")
        return post(
            "$CENTRAL/system-maintenance",
            JSONObject().put("action", action).put("adminToken", token).put("confirm", confirm)
        )
    }

    fun adminLogout(context: Context) {
        val token = adminToken(context) ?: return
        runCatching {
            post("$CENTRAL/system-maintenance", JSONObject().put("action", "logout").put("adminToken", token))
        }
        SecureTokenStore.remove(context, ADMIN_KEY)
    }

    private fun post(address: String, body: JSONObject, session: String? = null): JSONObject {
        val connection = (URL(address).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 10000
            readTimeout = 15000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "application/json")
            if (!session.isNullOrBlank()) setRequestProperty("x-predictions-session", session)
        }
        try {
            connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val raw = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            val json = runCatching { JSONObject(raw) }.getOrElse { JSONObject() }
            if (status !in 200..299) {
                val error = json.optString("error").ifBlank { "Η υπηρεσία δεν απάντησε ($status)." }
                throw IllegalStateException(error)
            }
            if (json.has("error")) throw IllegalStateException(json.optString("error"))
            return json
        } finally {
            connection.disconnect()
        }
    }
}
