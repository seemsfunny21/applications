package gr.seemsfunny.activitybridge

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

object NativeVoltesRepository {
    private const val BASE = "https://zrbmsziipzabnniqcpav.supabase.co/functions/v1/"
    private const val RAPID = BASE + "rapid-responder"
    private const val ACCOUNTS = BASE + "member-accounts"
    private const val GAME = BASE + "voltes-game"
    private const val BIKES = BASE + "bike-services"
    private const val FCM = BASE + "voltes-fcm"
    private const val KEEPALIVE = BASE + "voltes-keepalive"
    private const val PREFS = "native-voltes-v1"
    private const val SIGNUPS = "signup_ids"

    fun memberToken(context: Context) = SecureTokenStore.get(context, "voltes_member_token")
    fun adminToken(context: Context) = SecureTokenStore.get(context, "voltes_admin_token")
    fun memberName(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("member_name", "").orEmpty()
    fun isMemberSignedIn(context: Context) = !memberToken(context).isNullOrBlank()
    fun hasPushIdentity(context: Context): Boolean = isMemberSignedIn(context) ||
        !NativeAuthRepository.sessionToken(context).isNullOrBlank() ||
        !NativeAuthRepository.adminToken(context).isNullOrBlank() ||
        !adminToken(context).isNullOrBlank()

    fun memberLogin(context: Context, name: String, password: String, newPassword: String? = null): JSONObject {
        val result = post(ACCOUNTS, JSONObject().put("action", "login").put("name", name).put("password", password).apply {
            if (newPassword != null) put("newPassword", newPassword)
        })
        if (result.optBoolean("ok") && result.has("memberToken")) saveMemberSession(context, result)
        return result
    }

    fun memberRegister(context: Context, name: String, password: String): JSONObject {
        val result = post(ACCOUNTS, JSONObject().put("action", "register").put("name", name).put("password", password))
        if (result.optBoolean("ok") && result.has("memberToken")) saveMemberSession(context, result)
        return result
    }

    fun memberSession(context: Context): JSONObject {
        val token = memberToken(context) ?: error("Δεν υπάρχει σύνδεση μέλους.")
        val result = post(ACCOUNTS, JSONObject().put("action", "session").put("memberToken", token))
        if (!result.optBoolean("ok")) throw IllegalStateException(result.optString("error", "Η σύνδεση έληξε."))
        val member = result.optJSONObject("member") ?: JSONObject()
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("member_name", member.optString("name")).apply()
        return result
    }

    fun memberLogout(context: Context) {
        val token = memberToken(context)
        if (!token.isNullOrBlank()) runCatching { post(ACCOUNTS, JSONObject().put("action", "logout").put("memberToken", token)) }
        SecureTokenStore.remove(context, "voltes_member_token")
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove("member_name").apply()
    }

    fun changePassword(context: Context, current: String, next: String): JSONObject {
        val token = memberToken(context) ?: error("Συνδέσου πρώτα.")
        val result = post(ACCOUNTS, JSONObject().put("action", "changePassword").put("memberToken", token)
            .put("currentPassword", current).put("newPassword", next))
        if (result.optBoolean("ok") && result.has("memberToken")) saveMemberSession(context, result)
        return result
    }

    fun resetPassword(context: Context, name: String, code: String, next: String): JSONObject {
        val result = post(ACCOUNTS, JSONObject().put("action", "resetPassword").put("name", name)
            .put("resetCode", code).put("newPassword", next))
        if (result.optBoolean("ok") && result.has("memberToken")) saveMemberSession(context, result)
        return result
    }

    fun adminLogin(context: Context, pin: String): JSONObject {
        val result = post(RAPID, JSONObject().put("action", "login").put("pin", pin))
        val token = result.optString("adminToken")
        if (result.optBoolean("ok") && token.matches(Regex("^[0-9a-f]{64}$"))) SecureTokenStore.put(context, "voltes_admin_token", token)
        return result
    }

    fun adminLogout(context: Context) {
        val token = adminToken(context)
        if (!token.isNullOrBlank()) {
            runCatching { fcm(context, "adminAlerts", enabled = false) }
            runCatching { post(RAPID, JSONObject().put("action", "logout").put("adminToken", token)) }
        }
        SecureTokenStore.remove(context, "voltes_admin_token")
    }

    fun state(context: Context): JSONObject {
        val body = JSONObject().put("action", "state")
        adminToken(context)?.let { body.put("adminToken", it) }
        memberToken(context)?.let { body.put("memberToken", it) }
        val signupTokens = signupTokens(context)
        body.put("signupTokens", signupTokens)
        return post(RAPID, body)
    }

    fun rideAction(context: Context, action: String, fields: JSONObject = JSONObject()): JSONObject {
        val body = JSONObject(fields.toString()).put("action", action)
        adminToken(context)?.let { body.put("adminToken", it) }
        memberToken(context)?.let { body.put("memberToken", it) }
        if (action == "state") body.put("signupTokens", signupTokens(context))
        return post(RAPID, body)
    }

    fun trashList(context: Context): JSONArray =
        rideAction(context, "trashList").optJSONArray("items") ?: JSONArray()

    fun trashRestore(context: Context, id: String): JSONObject =
        rideAction(context, "trashRestore", JSONObject().put("id", id))

    fun signup(context: Context, rideId: String, name: String): JSONObject {
        val cancelToken = randomHexToken()
        val body = JSONObject().put("action", "signup").put("id", rideId).put("name", name).put("cancelToken", cancelToken)
        memberToken(context)?.let { body.put("memberToken", it) }
        val result = post(RAPID, body)
        if (result.optBoolean("ok")) saveSignupToken(context, rideId, cancelToken)
        return result
    }

    fun cancelSignup(context: Context, rideId: String): JSONObject {
        val token = SecureTokenStore.get(context, signupKey(rideId)) ?: error("Δεν βρέθηκε τοπικό κλειδί ακύρωσης για αυτή τη δήλωση.")
        val result = post(RAPID, JSONObject().put("action", "cancelSignup").put("id", rideId).put("cancelToken", token))
        if (result.optBoolean("ok")) removeSignupToken(context, rideId)
        return result
    }

    fun memberAction(context: Context, action: String, fields: JSONObject = JSONObject()): JSONObject {
        val token = memberToken(context) ?: error("Συνδέσου πρώτα στο προσωπικό σου προφίλ.")
        return post(ACCOUNTS, JSONObject(fields.toString()).put("action", action).put("memberToken", token))
    }

    fun createActivityPairCode(context: Context): JSONObject = memberAction(context, "createActivityPairCode")
    fun activityLinkStatus(context: Context): JSONObject = memberAction(context, "activityLinkStatus")
    fun revokeActivityLink(context: Context): JSONObject = memberAction(context, "revokeActivityLink")

    fun bikeState(context: Context): JSONObject {
        val name = memberName(context)
        if (name.isBlank()) return JSONObject().put("bikes", JSONArray()).put("services", JSONArray()).put("maintenance", JSONArray())
        return post(BIKES, JSONObject().put("action", "state").put("memberName", name))
    }

    fun bikeAction(context: Context, action: String, fields: JSONObject = JSONObject()): JSONObject {
        val token = memberToken(context) ?: error("Συνδέσου στο προσωπικό σου προφίλ για αλλαγές ποδηλάτου.")
        return post(BIKES, JSONObject(fields.toString()).put("action", action).put("memberName", memberName(context)).put("memberToken", token))
    }

    fun game(context: Context, action: String, fields: JSONObject = JSONObject(), admin: Boolean = false): JSONObject {
        val body = JSONObject(fields.toString()).put("action", action)
        if (admin) body.put("adminToken", adminToken(context) ?: error("Απαιτείται Admin."))
        else body.put("memberToken", memberToken(context) ?: error("Συνδέσου στο προσωπικό σου προφίλ."))
        return post(GAME, body)
    }

    fun fcmDeviceCredentials(context: Context): Pair<String, String> {
        var id = SecureTokenStore.get(context, "voltes_device_id")
        var token = SecureTokenStore.get(context, "voltes_device_token")
        if (id.isNullOrBlank() || token.isNullOrBlank()) {
            id = UUID.randomUUID().toString()
            token = android.util.Base64.encodeToString(java.security.SecureRandom().generateSeed(32), android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP or android.util.Base64.NO_PADDING)
            SecureTokenStore.put(context, "voltes_device_id", id)
            SecureTokenStore.put(context, "voltes_device_token", token)
        }
        return id to token
    }

    fun fcm(context: Context, action: String, fcmToken: String? = null, enabled: Boolean? = null, includePredictionsSession: Boolean = false, disabledKinds: List<String>? = null): JSONObject {
        val (deviceId, token) = fcmDeviceCredentials(context)
        val body = JSONObject().put("action", action).put("deviceId", deviceId).put("token", token)
        if (fcmToken != null) body.put("fcmToken", fcmToken)
        if (enabled != null) body.put("enabled", enabled)
        disabledKinds?.let { values -> body.put("disabled", JSONArray().apply { values.forEach { put(it) } }) }
        if (action == "adminBackupEnabled" || ((action == "dromologiaEnabled" || action == "apothikiEnabled") && enabled == true) || (action == "register" && includePredictionsSession)) NativeAuthRepository.sessionToken(context)?.takeIf { it.isNotBlank() }?.let { body.put("predictionsSession", it) }
        adminToken(context)?.let { body.put("adminToken", it) }
        return post(FCM, body)
    }

    fun keepalive(context: Context, action: String): JSONObject {
        val token = adminToken(context) ?: error("Απαιτείται σύνδεση Admin.")
        return post(KEEPALIVE, JSONObject().put("action", action).put("adminToken", token))
    }

    fun backupExport(context: Context): JSONObject = rideAction(context, "backupExport")
    fun backupRestore(context: Context, backup: JSONObject): JSONObject = rideAction(context, "backupRestore", JSONObject().put("backup", backup))

    fun adminSetPassword(context: Context, memberId: String, password: String): JSONObject {
        val admin = adminToken(context) ?: error("Απαιτείται Admin.")
        return post(ACCOUNTS, JSONObject().put("action", "adminSetPassword").put("adminToken", admin).put("memberId", memberId).put("password", password))
    }

    fun adminIssueReset(context: Context, memberId: String): JSONObject {
        val admin = adminToken(context) ?: error("Απαιτείται Admin.")
        return post(ACCOUNTS, JSONObject().put("action", "adminIssueReset").put("adminToken", admin).put("memberId", memberId))
    }

    fun adminAccountStates(context: Context): JSONObject {
        val admin = adminToken(context) ?: error("Απαιτείται Admin.")
        return post(ACCOUNTS, JSONObject().put("action", "adminAccountStates").put("adminToken", admin))
    }

    fun weather(): JSONObject = post(BASE + "voltes-weather", JSONObject().put("action", "forecast"))

    private fun saveMemberSession(context: Context, result: JSONObject) {
        val token = result.optString("memberToken")
        val member = result.optJSONObject("member") ?: JSONObject()
        require(token.matches(Regex("^[0-9a-f]{64}$")) && member.optString("id").isNotBlank())
        SecureTokenStore.put(context, "voltes_member_token", token)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("member_name", member.optString("name")).apply()
    }

    private fun signupKey(id: String) = "voltes_signup_" + id.lowercase()
    private fun signupTokens(context: Context): JSONObject {
        val ids = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(SIGNUPS, null)
            ?.let { runCatching { JSONArray(it) }.getOrNull() } ?: JSONArray()
        val out = JSONObject()
        for (i in 0 until ids.length()) {
            val id = ids.optString(i)
            val token = SecureTokenStore.get(context, signupKey(id))
            if (!token.isNullOrBlank()) out.put(id, token)
        }
        return out
    }

    private fun saveSignupToken(context: Context, id: String, token: String) {
        SecureTokenStore.put(context, signupKey(id), token)
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val ids = prefs.getString(SIGNUPS, null)?.let { runCatching { JSONArray(it) }.getOrNull() } ?: JSONArray()
        val next = (0 until ids.length()).map { ids.optString(it) }.filter { it != id } + id
        prefs.edit().putString(SIGNUPS, JSONArray(next).toString()).apply()
    }

    private fun removeSignupToken(context: Context, id: String) {
        SecureTokenStore.remove(context, signupKey(id))
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val ids = prefs.getString(SIGNUPS, null)?.let { runCatching { JSONArray(it) }.getOrNull() } ?: JSONArray()
        val next = (0 until ids.length()).map { ids.optString(it) }.filter { it != id }
        prefs.edit().putString(SIGNUPS, JSONArray(next).toString()).apply()
    }

    private fun randomHexToken(): String = buildString {
        val bytes = ByteArray(32).also { java.security.SecureRandom().nextBytes(it) }
        bytes.forEach { append("%02x".format(it)) }
    }

    private fun post(address: String, body: JSONObject): JSONObject {
        val connection = (URL(address).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 10000
            readTimeout = 20000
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
            if (status !in 200..299 || json.has("error") || json.optBoolean("ok", true).not()) {
                throw IllegalStateException(json.optString("error").ifBlank { "Η υπηρεσία Ποδηλασίας απέτυχε ($status)." })
            }
            return json
        } finally { connection.disconnect() }
    }
}
