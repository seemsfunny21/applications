package gr.seemsfunny.activitybridge

import android.Manifest
import android.app.DatePickerDialog
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import kotlin.math.ceil
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging

private val predictionTabs = listOf(
    "events" to "Γεγονότα", "ticket" to "Δελτίο", "casino" to "Καζίνο",
    "ranking" to "Κατάταξη", "bank" to "Τράπεζα", "profile" to "Προφίλ", "more" to "Περισσότερα"
)

private val predictionsPushKinds = listOf(
    "round" to "Άνοιγμα νέου γύρου",
    "event" to "Νέα γεγονότα και ερωτήσεις",
    "reminder" to "Υπενθύμιση δελτίου",
    "registration" to "Νέα εγγραφή",
    "approved" to "Έγκριση λογαριασμού",
    "loan_request" to "Αίτημα δανείου",
    "loan_accepted" to "Αποδοχή δανείου",
    "loan_repaid" to "Αποπληρωμή δανείου",
    "gift" to "Δώρα",
    "settled" to "Οριστικοποίηση αποτελεσμάτων",
    "vote_morning" to "Πρωινή ψηφοφορία",
    "vote_noon" to "Μεσημεριανή ψηφοφορία",
    "vote_final" to "Τελική ψηφοφορία",
    "won" to "Κερδισμένο δελτίο",
    "chat" to "Ομαδική συνομιλία",
    "private_chat" to "Ιδιωτική συνομιλία",
    "draw" to "Κληρώσεις",
    "bot_chat" to "Μηνύματα bot"
)

@Composable
fun PredictionsScreen(context: Context, onBack: () -> Unit, onLogout: () -> Unit) {
    var state by remember { mutableStateOf(JSONObject()) }
    var tab by rememberSaveable { mutableStateOf("events") }
    var moreTab by rememberSaveable { mutableStateOf("menu") }
    var busy by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    val pushDisabled = remember { mutableStateListOf<String>() }
    var pushPrefsLoaded by remember { mutableStateOf(false) }
    var pushPrefsBusy by remember { mutableStateOf(false) }
    var fcmBusy by remember { mutableStateOf(false) }
    var fcmEnabled by remember { mutableStateOf(false) }
    var fcmPredictionsEnabled by remember { mutableStateOf(false) }
    var fcmMessage by remember { mutableStateOf("") }
    val picks = remember { mutableStateMapOf<String, String>() }
    var ticketStake by rememberSaveable { mutableStateOf("10") }
    var bankAmount by rememberSaveable { mutableStateOf("100") }
    var repayAmount by rememberSaveable { mutableStateOf("100") }
    var ticketCount by rememberSaveable { mutableStateOf(1) }
    val ticketGroups = remember { mutableStateMapOf<String, Int>() }
    val ticketStakes = remember { mutableStateListOf(10, 10, 10) }
    var rankingPeriod by rememberSaveable { mutableStateOf("wealth") }
    var casinoMode by rememberSaveable { mutableStateOf("blackjack") }
    var casinoStake by rememberSaveable { mutableStateOf("10") }
    var casinoChoice by rememberSaveable { mutableStateOf("") }
    var casinoPendingId by remember { mutableStateOf<String?>(null) }
    var casinoPendingKey by remember { mutableStateOf("") }
    var chatPeer by rememberSaveable { mutableStateOf("") }
    var chatPrivate by rememberSaveable { mutableStateOf(false) }
    var chatMessages by remember { mutableStateOf(JSONArray()) }
    var chatText by remember { mutableStateOf("") }
    var chatBusy by remember { mutableStateOf(false) }
    var profileTarget by rememberSaveable { mutableStateOf("") }
    var memberSearch by rememberSaveable { mutableStateOf("") }
    var newEventWorker by rememberSaveable { mutableStateOf("") }
    var shopCategory by rememberSaveable { mutableStateOf("frame") }
    var giftGroup by rememberSaveable { mutableStateOf("general") }
    var giftRecipient by rememberSaveable { mutableStateOf("") }
    var adminPanel by rememberSaveable { mutableStateOf("requests") }
    var adminPin by remember { mutableStateOf("") }
    var adminResult by remember { mutableStateOf<JSONObject?>(null) }
    var adminBusy by remember { mutableStateOf(false) }
    var adminStatsDays by rememberSaveable { mutableStateOf(30) }
    var adminStatsSeason by rememberSaveable { mutableStateOf("all") }
    var adminAnnouncement by remember { mutableStateOf("") }
    var adminNewPin by remember { mutableStateOf("") }
    var adminRename by remember { mutableStateOf("") }
    var adminAmount by remember { mutableStateOf("100") }
    var adminWeekly by remember { mutableStateOf("2000") }
    var adminPace by remember { mutableStateOf("2") }
    var adminCasinoLimit by remember { mutableStateOf("500") }
    var adminExpected by remember { mutableStateOf("") }
    var adminGameExpected by remember { mutableStateOf(0) }
    var departureWorker by rememberSaveable { mutableStateOf("") }
    var departureBucket by rememberSaveable { mutableStateOf(1) }
    var departureStake by rememberSaveable { mutableStateOf("50") }
    var departureDate by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    var showConfirm by remember { mutableStateOf(false) }
    var confirmMessage by remember { mutableStateOf("") }
    var confirmAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    val scope = rememberCoroutineScope()

    fun loadPushPreferences() {
        if (pushPrefsBusy) return
        pushPrefsBusy = true
        scope.launch {
            try {
                val result = withContext(Dispatchers.IO) { PredictionsRepository.push(context, "preferences") }
                val disabled = result.optJSONArray("disabled") ?: JSONArray()
                pushDisabled.clear()
                for (i in 0 until disabled.length()) disabled.optString(i).takeIf { it.isNotBlank() }?.let { pushDisabled.add(it) }
                pushPrefsLoaded = true
            } catch (e: Exception) {
                fcmMessage = e.message ?: "Δεν φορτώθηκαν οι προτιμήσεις ειδοποιήσεων."
            } finally { pushPrefsBusy = false }
        }
    }

    fun savePushPreferences() {
        if (pushPrefsBusy) return
        pushPrefsBusy = true
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    PredictionsRepository.push(context, "set_preferences", JSONObject().put("disabled", JSONArray(pushDisabled.toList())))
                }
                fcmMessage = "Οι προτιμήσεις ειδοποιήσεων αποθηκεύτηκαν."
            } catch (e: Exception) {
                fcmMessage = e.message ?: "Δεν αποθηκεύτηκαν οι προτιμήσεις."
            } finally { pushPrefsBusy = false }
        }
    }

    fun loadFcmStatus() {
        scope.launch {
            try {
                val result = withContext(Dispatchers.IO) { NativeVoltesRepository.fcm(context, "status") }
                fcmEnabled = result.optBoolean("enabled")
                fcmPredictionsEnabled = result.optBoolean("predictionsEnabled")
            } catch (_: Exception) {
                fcmEnabled = false
                fcmPredictionsEnabled = false
            }
        }
    }

    fun enableNativeFcm() {
        if (FirebaseApp.getApps(context).isEmpty()) {
            fcmMessage = "Λείπει το Firebase Android configuration για το package gr.seemsfunny.applications."
            return
        }
        fcmBusy = true
        FirebaseMessaging.getInstance().token
            .addOnSuccessListener { token ->
                scope.launch {
                    try {
                        val result = withContext(Dispatchers.IO) { NativeVoltesRepository.fcm(context, "register", token, includePredictionsSession = true) }
                        fcmEnabled = result.optBoolean("enabled", true)
                        fcmPredictionsEnabled = result.optBoolean("predictionsEnabled", true)
                        fcmMessage = "Οι ειδοποιήσεις Προβλέψεων ενεργοποιήθηκαν."
                    } catch (e: Exception) {
                        fcmMessage = e.message ?: "Αποτυχία εγγραφής ειδοποιήσεων."
                    } finally { fcmBusy = false }
                }
            }
            .addOnFailureListener { e ->
                fcmBusy = false
                fcmMessage = e.message ?: "Δεν λήφθηκε Firebase device token."
            }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) enableNativeFcm() else fcmMessage = "Δεν δόθηκε άδεια ειδοποιήσεων Android."
    }

    fun requestNativeFcm() {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else enableNativeFcm()
    }

    fun testNativeFcm() {
        if (fcmBusy) return
        fcmBusy = true
        scope.launch {
            try {
                withContext(Dispatchers.IO) { NativeVoltesRepository.fcm(context, "predictionsTest") }
                fcmMessage = "Στάλθηκε δοκιμαστική ειδοποίηση Προβλέψεων."
            } catch (e: Exception) {
                fcmMessage = e.message ?: "Η δοκιμή ειδοποίησης απέτυχε."
            } finally { fcmBusy = false }
        }
    }

    fun disableNativeFcm() {
        if (fcmBusy) return
        fcmBusy = true
        scope.launch {
            try {
                withContext(Dispatchers.IO) { NativeVoltesRepository.fcm(context, "predictionsEnabled", enabled = false) }
                fcmPredictionsEnabled = false
                fcmMessage = "Οι ειδοποιήσεις Προβλέψεων απενεργοποιήθηκαν."
            } catch (e: Exception) {
                fcmMessage = e.message ?: "Δεν απενεργοποιήθηκαν οι ειδοποιήσεις."
            } finally { fcmBusy = false }
        }
    }

    fun logoutAndDisablePush() {
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { NativeVoltesRepository.fcm(context, "predictionsEnabled", enabled = false) } }
            onLogout()
        }
    }

    fun refresh() {
        if (loading) return
        loading = true
        scope.launch {
            try {
                state = withContext(Dispatchers.IO) { PredictionsRepository.state(context) }
                val open = state.optJSONObject("game")?.optString("open_date").orEmpty()
                if (open.isNotBlank()) {
                    val valid = state.optJSONObject("game")?.optJSONArray("events")
                    val ids = buildSet {
                        if (valid != null) for (i in 0 until valid.length()) valid.optJSONObject(i)?.let { add(it.optString("id")) }
                    }
                    picks.keys.toList().filter { it !in ids }.forEach { picks.remove(it) }
                }
                message = "Ενημερώθηκε."
                error = ""
            } catch (e: Exception) { error = e.message ?: "Δεν φορτώθηκαν οι Προβλέψεις." }
            finally { loading = false }
        }
    }

    fun action(action: String, fields: JSONObject = JSONObject(), success: String = "") {
        if (busy) return
        busy = true
        error = ""
        scope.launch {
            try {
                val result = withContext(Dispatchers.IO) { PredictionsRepository.action(context, action, fields) }
                if (result.has("player") && result.has("game")) state = result
                else state = withContext(Dispatchers.IO) { PredictionsRepository.state(context) }
                if (action == "place" || action == "place_batch") {
                    picks.clear()
                    ticketGroups.clear()
                    ticketCount = 1
                }
                if (success.isNotBlank()) message = success
            } catch (e: Exception) { error = e.message ?: "Η ενέργεια απέτυχε." }
            finally { busy = false }
        }
    }

    fun casinoAction(operation: String, fields: JSONObject = JSONObject()) {
        if (busy) return
        val requestKey = operation + ":" + fields.toString()
        if (casinoPendingId != null && casinoPendingKey != requestKey) {
            error = "Υπάρχει εκκρεμής ενέργεια Καζίνο. Επανάλαβε την ίδια ενέργεια ή ανανέωσε την κατάσταση."
            return
        }
        val id = casinoPendingId ?: UUID.randomUUID().toString().also {
            casinoPendingId = it
            casinoPendingKey = requestKey
        }
        busy = true
        error = ""
        scope.launch {
            try {
                val result = withContext(Dispatchers.IO) { PredictionsRepository.casino(context, operation, fields, id) }
                casinoPendingId = null
                casinoPendingKey = ""
                state = if (result.has("casino") && result.has("player")) result
                    else withContext(Dispatchers.IO) { PredictionsRepository.state(context) }
                message = "Η ενέργεια στο Καζίνο ολοκληρώθηκε."
            } catch (e: Exception) {
                if (e.message.orEmpty().contains("400") || e.message.orEmpty().contains("403")) { casinoPendingId = null; casinoPendingKey = "" }
                error = e.message ?: "Η ενέργεια στο Καζίνο απέτυχε."
            } finally { busy = false }
        }
    }

    fun adminRequest(name: String, fields: JSONObject = JSONObject()) {
        if (adminBusy) return
        adminBusy = true
        error = ""
        scope.launch {
            try {
                val result = withContext(Dispatchers.IO) { PredictionsRepository.action(context, name, fields) }
                if (result.has("player") && result.has("game")) {
                    state = result
                    adminResult = null
                } else {
                    adminResult = result
                    if (name == "admin_economy" && fields.has("weekly") && !fields.optBoolean("apply")) { adminExpected = result.optString("fingerprint"); adminCasinoLimit = result.optString("casino_limit", adminCasinoLimit) }
                    if (name == "admin_economy" && !fields.has("weekly")) { adminWeekly = result.optString("current_weekly", adminWeekly); adminPace = result.optString("current_pace", adminPace); adminCasinoLimit = result.optString("current_casino_limit", adminCasinoLimit) }
                    if (name == "admin_economy" && fields.optBoolean("apply")) adminCasinoLimit = result.optString("casino_limit", adminCasinoLimit)
                    if (name == "admin_game_season" && !fields.optBoolean("apply")) adminGameExpected = result.optJSONObject("current")?.optInt("season_no") ?: 0
                    if ((name == "admin_economy" || name == "admin_game_season") && fields.optBoolean("apply")) {
                        if (name == "admin_economy") adminExpected = ""
                        if (name == "admin_game_season") adminGameExpected = 0
                        state = withContext(Dispatchers.IO) { PredictionsRepository.state(context) }
                    }
                }
                message = "Η ενέργεια Admin ολοκληρώθηκε."
            } catch (e: Exception) { error = e.message ?: "Η ενέργεια Admin απέτυχε." }
            finally { adminBusy = false }
        }
    }

    fun confirm(text: String, run: () -> Unit) {
        confirmMessage = text
        confirmAction = run
        showConfirm = true
    }

    fun loadChat() {
        if (chatBusy) return
        chatBusy = true
        scope.launch {
            try {
                val fields = JSONObject().put("peer", if (chatPrivate) chatPeer else JSONObject.NULL)
                val result = withContext(Dispatchers.IO) { PredictionsRepository.action(context, "chat_list", fields) }
                chatMessages = result.optJSONArray("messages") ?: JSONArray()
                error = ""
            } catch (e: Exception) { error = e.message ?: "Δεν φορτώθηκαν τα μηνύματα." }
            finally { chatBusy = false }
        }
    }

    fun sendChat() {
        val body = chatText.trim()
        if (body.isBlank() || body.length > 1000 || chatBusy) return
        chatBusy = true
        scope.launch {
            try {
                val fields = JSONObject().put("body", body).put("peer", if (chatPrivate) chatPeer else JSONObject.NULL)
                    .put("request_id", UUID.randomUUID().toString())
                withContext(Dispatchers.IO) { PredictionsRepository.action(context, "chat_send", fields) }
                chatText = ""
                chatBusy = false
                loadChat()
            } catch (e: Exception) { error = e.message ?: "Το μήνυμα δεν στάλθηκε."; chatBusy = false }
        }
    }

    val avatarLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) scope.launch {
            try {
                val data = withContext(Dispatchers.IO) {
                    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: error("Δεν διαβάστηκε η εικόνα.")
                    val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: error("Μη έγκυρη εικόνα.")
                    val size = minOf(bitmap.width, bitmap.height)
                    val square = Bitmap.createBitmap(bitmap, (bitmap.width-size)/2, (bitmap.height-size)/2, size, size)
                    val scaled = Bitmap.createScaledBitmap(square, 256, 256, true)
                    val output = ByteArrayOutputStream()
                    scaled.compress(Bitmap.CompressFormat.JPEG, 82, output)
                    var encoded = Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)
                    if (encoded.length > 100_000) {
                        output.reset()
                        scaled.compress(Bitmap.CompressFormat.JPEG, 60, output)
                        encoded = Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)
                    }
                    require(encoded.length <= 100_000) { "Η εικόνα είναι πολύ μεγάλη." }
                    "data:image/jpeg;base64,$encoded"
                }
                action("avatar", JSONObject().put("avatar", data), "Η φωτογραφία προφίλ ενημερώθηκε.")
            } catch (e: Exception) { error = e.message ?: "Δεν άλλαξε η φωτογραφία." }
        }
    }

    LaunchedEffect(Unit) { refresh(); loadPushPreferences(); loadFcmStatus() }
    LaunchedEffect(tab, moreTab, chatPrivate, chatPeer) {
        if (tab == "more" && moreTab == "chat") {
            while (true) {
                delay(60_000)
                loadChat()
            }
        }
    }

    val player = state.optJSONObject("player") ?: JSONObject()
    val game = state.optJSONObject("game") ?: JSONObject()
    val bank = state.optJSONObject("bank") ?: JSONObject()
    val casino = state.optJSONObject("casino") ?: JSONObject()
    val shop = state.optJSONObject("shop") ?: JSONObject()
    val departure = state.optJSONObject("departure") ?: JSONObject()
    val available = bank.optLong("available", player.optLong("chips"))
    val openDate = game.optString("open_date")
    val phase = game.optString("phase")
    val events = jsonObjects(game.optJSONArray("events"))
    val currentEvents = events.filter { it.optString("open_date") == openDate }
    val eligible = currentEvents.filter { !it.optBoolean("settled") && !it.optBoolean("already_bet") && it.optBoolean("can_bet", phase == "open") }
    val selectedEvents = eligible.filter { picks.containsKey(it.optString("id")) }
    val players = jsonObjects(state.optJSONArray("players"))
    val accounts = jsonObjects(state.optJSONArray("accounts"))
    val shopCatalog = jsonObjects(shop.optJSONArray("catalog"))
    val shopOwned = jsonStrings(shop.optJSONArray("owned")).toSet()
    val shopProfiles = jsonObjects(shop.optJSONArray("profiles"))
    val cosmetics = shopProfiles.firstOrNull { it.optString("id") == (profileTarget.ifBlank { player.optString("id") }) } ?: JSONObject()
    val casinoRound = casino.optJSONObject("round") ?: JSONObject()
    LaunchedEffect(casinoRound.optString("kind"), casinoRound.optString("status")) {
        if (casinoRound.optString("status") == "open" && casinoRound.optString("kind") == "blackjack") casinoMode = "blackjack"
    }
    val isAdmin = player.optBoolean("is_admin")
    val currentProfile = players.firstOrNull { it.optString("id") == profileTarget } ?: player

    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("‹ Εφαρμογές") }
            Text("Προβλέψεις", color = Color(0xFFF2F8FF), fontSize = 21.sp, fontWeight = FontWeight.Bold)
            Row {
                TextButton(onClick = { refresh() }, enabled = !loading) { Text("↻") }
                TextButton(onClick = { logoutAndDisablePush() }) { Text("Έξοδος") }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            predictionTabs.forEach { (key, label) ->
                TextButton(onClick = { tab = key }) {
                    Text(if (tab == key) "● $label" else label, color = if (tab == key) Color(0xFF8FC8FF) else Color(0xFFB5CDE6), fontSize = 9.sp)
                }
            }
        }
        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF102743))) {
            Row(Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text(player.optString("nickname", "Παίκτης"), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Text("${formatCoins(player.optLong("chips"))} 🪙 · ${if (game.optBoolean("sync_ok")) "Συγχρονισμός OK" else "Συγχρονισμός σε αναμονή"}",
                        color = Color(0xFFB5CDE6), fontSize = 10.sp)
                }
                Text("${game.optString("season", "Χειμερινή")}", color = Color(0xFF8FC8FF), fontSize = 10.sp)
            }
        }
        if (error.isNotBlank()) Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF4A2935))) {
            Text(error, modifier = Modifier.padding(10.dp), color = Color(0xFFFFD6DE), fontSize = 11.sp)
        }
        if (message.isNotBlank()) Text(message, color = Color(0xFF8FD9B6), fontSize = 10.sp)

        when (tab) {
            "events" -> {
                state.optJSONObject("announcement")?.optString("body")?.takeIf { it.isNotBlank() }?.let {
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1D473B))) {
                        Column(Modifier.padding(11.dp)) {
                            Text("📢 Ανακοίνωση Admin", color = Color(0xFFB4FFDB), fontWeight = FontWeight.Bold)
                            Text(it, color = Color.White, fontSize = 12.sp)
                        }
                    }
                }
                Text("Γεγονότα · ${openDate.ifBlank { "—" }}", color = Color(0xFFE7F3FF), fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text(
                    when {
                        !state.optBoolean("economy_enabled") -> "Η οικονομία δεν έχει ενεργοποιηθεί."
                        !game.optBoolean("sync_ok") -> "Ο συγχρονισμός εκκρεμεί. Οι ενέργειες είναι κλειστές."
                        phase == "open" -> "Ποντάρισμα 12:00–00:00 · μέχρι 6 επιλογές ανά δελτίο."
                        else -> "Οι νέες ερωτήσεις εμφανίζονται στις 10:00 και τα στοιχήματα ανοίγουν στις 12:00."
                    },
                    color = Color(0xFFB5CDE6), fontSize = 10.sp
                )
                if ((casino.optJSONArray("draws")?.length() ?: 0) > 0) {
                    val draw = casino.optJSONArray("draws")!!.optJSONObject(0)!!
                    Text("🎁 Ημερήσια κλήρωση · ${draw.optString("day")} · ${draw.optString("winner_name")}", color = Color(0xFFFFD28A), fontSize = 11.sp)
                }
                if (currentEvents.isEmpty()) Text("Δεν υπάρχουν διαθέσιμες ερωτήσεις.", color = Color(0xFFB5CDE6), fontSize = 12.sp)
                currentEvents.forEach { event ->
                    val id = event.optString("id")
                    val options = marketOptions(event)
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF102743))) {
                        Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            Text(eventName(event.optString("name")), color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            if (event.optBoolean("settled") || event.optBoolean("already_bet")) {
                                Text(if (event.optBoolean("settled")) "Ακυρώθηκε / ολοκληρώθηκε" else "✓ Έχεις ήδη ποντάρει", color = Color(0xFF8FD9B6), fontSize = 10.sp)
                            } else if (phase == "open" && event.optBoolean("can_bet", true) && game.optBoolean("sync_ok")) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    options.forEach { option ->
                                        val key = option.optString("key")
                                        Button(
                                            onClick = {
                                                if (picks[id] == key) picks.remove(id)
                                                else if (picks.size >= 6) error = "Μέχρι 6 επιλογές ανά δελτίο."
                                                else picks[id] = key
                                            },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text((if (picks[id] == key) "✓ " else "") + option.optString("label") + "\n" + formatOdds(option.optDouble("odds")), fontSize = 10.sp)
                                        }
                                    }
                                }
                            } else {
                                Text(options.joinToString(" · ") { "${it.optString("label")} ${formatOdds(it.optDouble("odds"))}" }, color = Color(0xFF91AAC4), fontSize = 10.sp)
                            }
                        }
                    }
                }
                if (phase == "open" && !game.optBoolean("market_v2") && currentEvents.size < 7) {
                    val workers = jsonObjects(game.optJSONArray("workers"))
                    if (workers.isNotEmpty()) {
                        var workerMenu by remember { mutableStateOf(false) }
                        Box {
                            TextButton(onClick = { workerMenu = true }) {
                                Text("Πρόσθεσε εργαζόμενο: ${workers.firstOrNull { it.optString("id") == newEventWorker }?.optString("name") ?: "Επίλεξε"}")
                            }
                            DropdownMenu(expanded = workerMenu, onDismissRequest = { workerMenu = false }) {
                                workers.forEach { worker ->
                                    DropdownMenuItem(text = { Text(worker.optString("name")) }, onClick = { newEventWorker = worker.optString("id"); workerMenu = false })
                                }
                            }
                        }
                        Button(onClick = {
                            if (newEventWorker.isBlank()) error = "Επίλεξε εργαζόμενο."
                            else action("add_event", JSONObject().put("worker_id", newEventWorker), "Προστέθηκε νέα ερώτηση.")
                        }, enabled = !busy && newEventWorker.isNotBlank()) { Text("Προσθήκη ερώτησης") }
                    }
                }
                if (picks.isNotEmpty()) Button(onClick = { tab = "ticket" }, modifier = Modifier.fillMaxWidth()) {
                    Text("Παίξε δελτίο · ${picks.size} επιλογές")
                }
                Button(onClick = { tab = "more"; moreTab = "results" }, modifier = Modifier.fillMaxWidth()) { Text("Τι έγινε σήμερα;") }
                val todayNet = jsonObjects(game.optJSONArray("tickets")).filter { it.optString("settled_at").startsWith(openDate) }
                    .sumOf { it.optLong("paid") - it.optLong("stake") }
                Text("Κέρδη ημέρας: ${if (todayNet > 0) "+" else ""}${formatCoins(todayNet)} 🪙", color = if (todayNet >= 0) Color(0xFF8FD9B6) else Color(0xFFFFA8B5), fontWeight = FontWeight.Bold)
            }
            "ticket" -> {
                Text("Το δελτίο μου · ${selectedEvents.size} επιλογές", color = Color(0xFFE7F3FF), fontSize = 15.sp, fontWeight = FontWeight.Bold)
                if (selectedEvents.isEmpty()) Text("Επίλεξε τουλάχιστον μία απάντηση από τα Γεγονότα.", color = Color(0xFFB5CDE6))
                else {
                    if (selectedEvents.size >= 2) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            (1..minOf(3, selectedEvents.size)).forEach { count ->
                                TextButton(onClick = {
                                    ticketCount = count
                                    selectedEvents.forEachIndexed { index, event -> ticketGroups[event.optString("id")] = index % count }
                                }) { Text(if (ticketCount == count) "● $count δελτία" else "$count δελτία") }
                            }
                        }
                    }
                    selectedEvents.forEach { event ->
                        val id = event.optString("id")
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(eventName(event.optString("name")), color = Color.White, fontSize = 11.sp)
                                Text(marketOptions(event).firstOrNull { it.optString("key") == picks[id] }?.optString("label").orEmpty(), color = Color(0xFF8FC8FF), fontSize = 10.sp)
                            }
                            if (ticketCount > 1) {
                                var menu by remember(id) { mutableStateOf(false) }
                                Box {
                                    TextButton(onClick = { menu = true }) { Text("Δελτίο ${(ticketGroups[id] ?: 0) + 1}") }
                                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                        (0 until ticketCount).forEach { group ->
                                            DropdownMenuItem(text = { Text("Δελτίο ${group + 1}") }, onClick = { ticketGroups[id] = group; menu = false })
                                        }
                                    }
                                }
                            }
                            TextButton(onClick = { picks.remove(id) }) { Text("×") }
                        }
                    }
                    if (ticketCount == 1) {
                        OutlinedTextField(value = ticketStake, onValueChange = { ticketStake = it.filter(Char::isDigit).take(4) }, label = { Text("Ποντάρισμα 10–1.000") }, singleLine = true)
                        val totalOdds = selectedEvents.fold(1.0) { acc, event ->
                            acc * (marketOptions(event).firstOrNull { it.optString("key") == picks[event.optString("id")] }?.optDouble("odds") ?: 1.0)
                        }
                        val amount = ticketStake.toLongOrNull() ?: 0L
                        Text("Συνολική απόδοση ${formatOdds(totalOdds)} · Πιθανή επιστροφή ${formatCoins(cappedReturn(amount, totalOdds))} 🪙", color = Color(0xFF8FC8FF), fontSize = 11.sp)
                        Button(onClick = {
                            if (amount !in 10..1000 || amount > available || !game.optBoolean("sync_ok") || phase != "open") error = "Μη έγκυρο ποντάρισμα ή ανεπαρκές υπόλοιπο."
                            else action("place", JSONObject().put("ids", JSONArray(selectedEvents.map { it.optString("id") })).put("sides", JSONArray(selectedEvents.map { picks[it.optString("id")] })).put("stake", amount), "Το δελτίο καταχωρίστηκε οριστικά.")
                        }, enabled = !busy && amount in 10..1000 && amount <= available && game.optBoolean("sync_ok") && phase == "open", modifier = Modifier.fillMaxWidth()) { Text("Οριστικό ποντάρισμα") }
                    } else {
                        val groups = (0 until ticketCount).map { group -> selectedEvents.filter { (ticketGroups[it.optString("id")] ?: 0) == group } }
                        groups.forEachIndexed { index, group ->
                            OutlinedTextField(
                                value = ticketStakes[index].toString(),
                                onValueChange = { v -> ticketStakes[index] = v.filter(Char::isDigit).take(4).toIntOrNull() ?: 0 },
                                label = { Text("Ποντάρισμα δελτίου ${index + 1} · 10–1.000") },
                                singleLine = true
                            )
                            val groupOdds = group.fold(1.0) { acc, e -> acc * (marketOptions(e).firstOrNull { it.optString("key") == picks[e.optString("id")] }?.optDouble("odds") ?: 1.0) }
                            Text("${group.size} επιλογές · ${formatOdds(groupOdds)} απόδοση · επιστροφή ${formatCoins(cappedReturn(ticketStakes[index].toLong(), groupOdds))}", color = Color(0xFF91AAC4), fontSize = 10.sp)
                        }
                        val total = (0 until ticketCount).sumOf { ticketStakes[it].toLong() }
                        Button(onClick = {
                            val groupsValid = groups.all { it.isNotEmpty() } && groups.all { it.size <= 6 }
                            val stakesValid = (0 until ticketCount).all { ticketStakes[it] in 10..1000 }
                            if (!groupsValid || !stakesValid || total > available) error = "Κάθε δελτίο χρειάζεται επιλογές και διαθέσιμο ποντάρισμα."
                            else {
                                val tickets = JSONArray()
                                groups.forEachIndexed { index, group ->
                                    tickets.put(JSONObject().put("ids", JSONArray(group.map { it.optString("id") }))
                                        .put("sides", JSONArray(group.map { picks[it.optString("id")] })).put("stake", ticketStakes[index]))
                                }
                                action("place_batch", JSONObject().put("tickets", tickets), "Τα δελτία καταχωρίστηκαν.")
                            }
                        }, enabled = !busy && total <= available, modifier = Modifier.fillMaxWidth()) { Text("Καταχώριση ${ticketCount} δελτίων · ${formatCoins(total)} 🪙") }
                    }
                }
                Text("Ιστορικό δελτίων", color = Color(0xFFE7F3FF), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                jsonObjects(game.optJSONArray("tickets")).forEachIndexed { index, ticket ->
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF102743))) {
                        Column(Modifier.padding(10.dp)) {
                            Text("Δελτίο #${index + 1} · ${if (ticket.isNull("settled_at")) "Εκκρεμεί" else "Ολοκληρώθηκε"}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                            Text("Ποντάρισμα ${formatCoins(ticket.optLong("stake"))} · Επιστροφή ${formatCoins(ticket.optLong("paid"))} 🪙", color = Color(0xFFB5CDE6), fontSize = 10.sp)
                            jsonObjects(ticket.optJSONArray("picks")).forEach { pick ->
                                Text("${pick.optString("name")} · ${pick.optString("label")} · ${formatOdds(pick.optDouble("odds"))}", color = Color(0xFF91AAC4), fontSize = 9.sp)
                            }
                        }
                    }
                }
            }
            "bank" -> {
                Text("Τράπεζα", color = Color(0xFFE7F3FF), fontSize = 15.sp, fontWeight = FontWeight.Bold)
                listOf(
                    "Υπόλοιπο" to formatCoins(player.optLong("chips")),
                    "Διαθέσιμες μάρκες" to formatCoins(available),
                    "Δεσμευμένες" to formatCoins(player.optLong("chips") - available),
                    "Δάνειο εβδομάδας" to "${bank.optInt("borrowed")} / 300",
                    "Δανεισμός εβδομάδας" to "${bank.optInt("lent")} / 300",
                    "Επόμενη πίστωση" to bank.optString("due_date")
                ).forEach { (label, value) -> PredictionRow(label, value) }
                val maxBorrow = (300 - bank.optInt("borrowed")).coerceAtLeast(0)
                val myRequest = jsonObjects(bank.optJSONArray("requests")).firstOrNull { it.optString("borrower") == player.optString("id") }
                if (myRequest != null) {
                    Text("Αίτημα δανείου: ${formatCoins(myRequest.optLong("principal"))} 🪙 · Αναμονή", color = Color(0xFFFFD28A))
                    Button(onClick = { action("bank", JSONObject().put("operation", "cancel").put("id", myRequest.optString("id")), "Το αίτημα ακυρώθηκε.") }) { Text("Ακύρωση αιτήματος") }
                } else {
                    OutlinedTextField(value = bankAmount, onValueChange = { bankAmount = it.filter(Char::isDigit).take(3) }, label = { Text("Ποσό δανείου 50–${maxBorrow}") }, singleLine = true)
                    Button(onClick = {
                        val n = bankAmount.toIntOrNull() ?: 0
                        if (n !in 50..maxBorrow) error = "Το ποσό πρέπει να είναι 50–${maxBorrow}."
                        else action("bank", JSONObject().put("operation", "request").put("amount", n), "Το αίτημα δημοσιεύθηκε.")
                    }, enabled = !busy && bank.optBoolean("borrow_available") && maxBorrow >= 50) { Text("Ζήτησε δάνειο") }
                }
                Text("Αιτήματα παικτών", color = Color(0xFFE7F3FF), fontWeight = FontWeight.Bold)
                jsonObjects(bank.optJSONArray("requests")).filter { it.optString("borrower") != player.optString("id") }.forEach { request ->
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF102743))) {
                        Column(Modifier.padding(9.dp)) {
                            Text(request.optString("name"), color = Color.White, fontWeight = FontWeight.Bold)
                            Text("${formatCoins(request.optLong("principal"))} 🪙", color = Color(0xFF8FC8FF))
                            Button(onClick = { confirm("Να δανείσεις ${formatCoins(request.optLong("principal"))} μάρκες στον ${request.optString("name")};") {
                                action("bank", JSONObject().put("operation", "accept").put("id", request.optString("id")), "Το δάνειο ολοκληρώθηκε.")
                            } }, enabled = !busy && bank.optLong("lend_available") >= request.optLong("principal")) { Text("Δάνεισε") }
                        }
                    }
                }
                Text("Τα δάνειά μου", color = Color(0xFFE7F3FF), fontWeight = FontWeight.Bold)
                jsonObjects(bank.optJSONArray("loans")).forEach { loan ->
                    val borrowing = loan.optString("borrower") == player.optString("id")
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF102743))) {
                        Column(Modifier.padding(9.dp)) {
                            Text(if (borrowing) "Οφείλεις στον ${loan.optString("lender_name")}" else "Δάνεισες στον ${loan.optString("borrower_name")}", color = Color.White)
                            Text(if (loan.optString("status") == "paid") "Εξοφλήθηκε · τόκος ${formatCoins(loan.optLong("interest_paid"))}" else "Υπόλοιπο ${formatCoins(loan.optLong("outstanding"))} · ${loan.optString("status")}", color = Color(0xFFB5CDE6), fontSize = 10.sp)
                            if (loan.optString("status") == "active") Text("Λήξη ${loan.optString("due_date")} · τόκος 10% αν δεν εξοφληθεί: ${formatCoins(ceil(loan.optLong("outstanding") / 10.0).toLong())} 🪙", color = Color(0xFF91AAC4), fontSize = 9.sp)
                            if (borrowing && loan.optString("status") == "active") {
                                val maxRepay = minOf(loan.optLong("outstanding"), available).coerceAtLeast(0L)
                                OutlinedTextField(value = repayAmount, onValueChange = { repayAmount = it.filter(Char::isDigit).take(7) }, label = { Text("Ποσό εξόφλησης έως ${formatCoins(maxRepay)}") }, singleLine = true)
                                Button(onClick = {
                                    val amount = repayAmount.toLongOrNull() ?: 0L
                                    if (amount !in 1..maxRepay) error = "Μη έγκυρο ποσό εξόφλησης."
                                    else confirm("Εξόφληση ${formatCoins(amount)} μαρκών χωρίς τόκο;") {
                                        action("bank", JSONObject().put("operation", "repay").put("id", loan.optString("id")).put("amount", amount), "Η εξόφληση καταχωρίστηκε.")
                                    }
                                }, enabled = !busy && maxRepay > 0) { Text("Εξόφληση") }
                            }
                        }
                    }
                }
                Text("Εξόφληση πριν τη Δευτέρα: χωρίς τόκο. Στη λήξη αφαιρείται τόκος 10%. Μόνο ο τόκος μετρά στην κατάταξη.", color = Color(0xFF91AAC4), fontSize = 9.sp)
            }
            "ranking" -> {
                Text("Κατάταξη μελών", color = Color(0xFFE7F3FF), fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    listOf("wealth" to "Περιουσία", "net" to "Κέρδη", "season_net" to "Σεζόν", "weekly_net" to "Εβδομάδα", "monthly_net" to "Μήνας").forEach { (key, label) ->
                        TextButton(onClick = { rankingPeriod = key }) { Text(if (rankingPeriod == key) "● $label" else label, fontSize = 9.sp) }
                    }
                }
                val stats = jsonObjects(game.optJSONArray("stats"))
                fun assetValue(personId: String): Long {
                    val profile = shopProfiles.firstOrNull { it.optString("id") == personId } ?: return 0L
                    val owned = jsonStrings(profile.optJSONArray("collection")).toSet()
                    return shopCatalog.filter { it.optString("code") in owned && it.optString("category") != "gift" }
                        .sumOf { it.optLong("price") }
                }
                val sorted = players.sortedByDescending { p ->
                    val stat = stats.firstOrNull { it.optString("id") == p.optString("id") } ?: JSONObject()
                    if (rankingPeriod == "wealth") p.optLong("chips") + assetValue(p.optString("id")) else stat.optLong(rankingPeriod)
                }
                sorted.forEachIndexed { index, person ->
                    val stat = stats.firstOrNull { it.optString("id") == person.optString("id") } ?: JSONObject()
                    Card(colors = CardDefaults.cardColors(containerColor = if (index < 3) Color(0xFF173B61) else Color(0xFF102743))) {
                        Row(Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("${index + 1}. ${person.optString("nickname")}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                Text("${stat.optInt("wins")} νίκες · ${stat.optInt("losses")} ήττες", color = Color(0xFF91AAC4), fontSize = 9.sp)
                            }
                            Text("${formatCoins(if (rankingPeriod == "wealth") person.optLong("chips") + assetValue(person.optString("id")) else stat.optLong(rankingPeriod))} 🪙", color = Color(0xFF8FC8FF), fontWeight = FontWeight.Bold, fontSize = 11.sp)
                            TextButton(onClick = { profileTarget = person.optString("id"); tab = "profile" }) { Text("Προφίλ") }
                        }
                    }
                }
            }
            "casino" -> {
                Text("Καζίνο · μόνο εικονικές μάρκες", color = Color(0xFFE7F3FF), fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text("Διαθέσιμες ${formatCoins(casino.optLong("available"))} 🪙 · Ποντάρισμα ${casino.optInt("wagered")}/500 · Blackjack ${casino.optInt("blackjack_count")}/10 · Φρουτάκια ${casino.optInt("slot_count")}/20 · Άλλα ${casino.optInt("extra_count")}/20",
                    color = Color(0xFFB5CDE6), fontSize = 10.sp)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    listOf("blackjack" to "Blackjack", "slots" to "Φρουτάκια", "roulette" to "Ρουλέτα", "dice" to "Ζάρια", "coin" to "Νόμισμα", "scratch" to "Ξυστό", "hilo" to "Hi-Lo", "wheel" to "Τροχός").forEach { (key, label) ->
                        TextButton(onClick = { casinoMode = key }) { Text(if (casinoMode == key) "● $label" else label, fontSize = 9.sp) }
                    }
                }
                val round = casinoRound
                if (casinoMode == "blackjack") {
                    if (round.optString("status") == "open" && round.optString("kind") == "blackjack") {
                        Text("Blackjack · ${round.optString("day")}", color = Color.White, fontWeight = FontWeight.Bold)
                        jsonObjects(round.optJSONArray("hands")).forEachIndexed { index, hand ->
                            Text("Χέρι ${index + 1} · ${hand.optInt("bet")} μάρκες · ${hand.optString("status")}", color = Color(0xFFB5CDE6), fontSize = 10.sp)
                            Text("Φύλλα: ${jsonInts(hand.optJSONArray("cards")).joinToString(" · ") { cardName(it) }}", color = Color.White, fontSize = 12.sp)
                        }
                        Text("Dealer: ${jsonInts(round.optJSONArray("dealer")).joinToString(" · ") { cardName(it) }}", color = Color(0xFFB5CDE6))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Button(onClick = { casinoAction("hit", JSONObject().put("round_id", round.optString("id")).put("version", round.optInt("version"))) }, enabled = !busy) { Text("Φύλλο") }
                            Button(onClick = { casinoAction("stand", JSONObject().put("round_id", round.optString("id")).put("version", round.optInt("version"))) }, enabled = !busy) { Text("Μένω") }
                            Button(onClick = { casinoAction("double", JSONObject().put("round_id", round.optString("id")).put("version", round.optInt("version"))) }, enabled = !busy && jsonObjects(round.optJSONArray("hands")).getOrNull(round.optInt("active_hand"))?.optJSONArray("cards")?.length() == 2 && round.optString("day") == casino.optString("day")) { Text("Double") }
                            Button(onClick = { casinoAction("split", JSONObject().put("round_id", round.optString("id")).put("version", round.optInt("version"))) }, enabled = !busy && jsonObjects(round.optJSONArray("hands")).getOrNull(round.optInt("active_hand"))?.optJSONArray("cards")?.length() == 2 && jsonObjects(round.optJSONArray("hands")).size == 1 && round.optString("day") == casino.optString("day")) { Text("Split") }
                        }
                    } else {
                        OutlinedTextField(value = casinoStake, onValueChange = { casinoStake = it.filter(Char::isDigit).take(3) }, label = { Text("Ποντάρισμα 10–100") }, singleLine = true)
                        Button(onClick = { casinoAction("start", JSONObject().put("stake", casinoStake.toIntOrNull() ?: 0)) }, enabled = !busy && casinoStake.toIntOrNull() in 10..100 && (casinoStake.toIntOrNull() ?: 0) <= minOf(100, (500 - casino.optInt("wagered")).coerceAtLeast(0), casino.optInt("available")) && casino.optBoolean("enabled") && casino.optInt("blackjack_count") < 10) { Text("Νέα παρτίδα Blackjack") }
                    }
                } else {
                    OutlinedTextField(value = casinoStake, onValueChange = { casinoStake = it.filter(Char::isDigit).take(3) }, label = { Text("Ποντάρισμα 10–100") }, singleLine = true)
                    val choices = when (casinoMode) {
                        "roulette" -> listOf("roulette_red" to "Κόκκινο", "roulette_black" to "Μαύρο")
                        "dice" -> listOf("dice_low" to "Κάτω από 7", "dice_high" to "Πάνω από 7")
                        "coin" -> listOf("coin_heads" to "Κορώνα", "coin_tails" to "Γράμματα")
                        "hilo" -> listOf("hilo_low" to "Μικρότερο", "hilo_high" to "Μεγαλύτερο")
                        else -> emptyList()
                    }
                    choices.forEach { (key, label) ->
                        TextButton(onClick = { casinoChoice = key }) { Text(if (casinoChoice == key) "● $label" else label) }
                    }
                    val operation = when (casinoMode) {
                        "slots" -> "slots"
                        "roulette", "dice", "coin", "hilo" -> casinoChoice
                        else -> casinoMode
                    }
                    Button(onClick = { casinoAction(operation, JSONObject().put("stake", casinoStake.toIntOrNull() ?: 0)) },
                        enabled = !busy && casinoStake.toIntOrNull() in 10..100 && (casinoStake.toIntOrNull() ?: 0) <= minOf(100, (500 - casino.optInt("wagered")).coerceAtLeast(0), casino.optInt("available")) && (casinoMode !in setOf("roulette", "dice", "coin", "hilo") || casinoChoice.isNotBlank()) && casino.optBoolean("enabled") && (if (casinoMode == "slots") casino.optInt("slot_count") < 20 else casino.optInt("extra_count") < 20)) {
                        Text(when (casinoMode) { "slots" -> "SPIN"; "scratch" -> "Νέο ξυστό"; "wheel" -> "Περιστροφή"; else -> "Παίξε" })
                    }
                }
                if (round.optString("status") == "settled" && round.optString("kind") == casinoMode) Text("Τελευταίο αποτέλεσμα · Ποντάρισμα ${formatCoins(round.optLong("stake"))} · Επιστροφή ${formatCoins(round.optLong("paid"))} 🪙", color = Color(0xFF8FC8FF), fontSize = 11.sp)
                Button(onClick = { casinoMode = "blackjack"; refresh() }, modifier = Modifier.fillMaxWidth()) { Text("Ανανέωση κατάστασης") }
            }
            "profile" -> {
                val target = currentProfile
                val own = target.optString("id") == player.optString("id")
                Text(if (own) "Το προφίλ μου" else "Προφίλ μέλους", color = Color(0xFFE7F3FF), fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PredictionAvatar(target)
                    Column {
                        Text(target.optString("nickname"), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text("${formatCoins(target.optLong("chips"))} 🪙", color = Color(0xFF8FC8FF))
                    }
                }
                val stat = jsonObjects(game.optJSONArray("stats")).firstOrNull { it.optString("id") == target.optString("id") } ?: JSONObject()
                Text("Νίκες ${stat.optInt("wins")} · Ήττες ${stat.optInt("losses")} · Καθαρά ${formatCoins(stat.optLong("net"))} 🪙", color = Color(0xFFB5CDE6), fontSize = 11.sp)
                val appearance = cosmetics.optJSONObject("appearance") ?: JSONObject()
                Text("Εμφάνιση προφίλ", color = Color(0xFFE7F3FF), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Text("Πλαίσιο: ${cosmetics.optString("frame", "Προεπιλογή")} · Τρόπαιο: ${cosmetics.optString("trophy", "—")}", color = Color(0xFFB5CDE6), fontSize = 10.sp)
                Text("Χρώμα: ${appearance.optString("color", "Προεπιλογή")} · Φόντο: ${appearance.optString("background", "—")} · Εφέ: ${appearance.optString("effect", "—")}", color = Color(0xFFB5CDE6), fontSize = 10.sp)
                Text("Συλλογή: ${jsonStrings(cosmetics.optJSONArray("collection")).size} αντικείμενα", color = Color(0xFF91AAC4), fontSize = 10.sp)
                if (!own) Button(onClick = { profileTarget = player.optString("id") }) { Text("Το προφίλ μου") }
                if (own) {
                    Button(onClick = { avatarLauncher.launch("image/*") }) { Text("Αλλαγή φωτογραφίας") }
                    TextButton(onClick = { action("avatar", JSONObject().put("avatar", JSONObject.NULL), "Η φωτογραφία αφαιρέθηκε.") }) { Text("Αφαίρεση φωτογραφίας") }
                    Button(onClick = { tab = "more"; moreTab = "settings" }) { Text("Ρυθμίσεις λογαριασμού") }
                } else if (isAdmin) {
                    TextButton(onClick = { tab = "more"; moreTab = "admin" }) { Text("Διαχείριση μέλους") }
                }
                Button(onClick = { tab = "more"; moreTab = "shop" }, modifier = Modifier.fillMaxWidth()) { Text("Κατάστημα και αποκτήματα") }
            }
            "more" -> {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("menu" to "Μενού", "chat" to "Chat", "departures" to "Παραιτήσεις", "members" to "Μέλη", "shop" to "Κατάστημα", "settings" to "Ρυθμίσεις").forEach { (key, label) ->
                        TextButton(onClick = { moreTab = key }) { Text(if (moreTab == key) "● $label" else label, fontSize = 9.sp) }
                    }
                    if (isAdmin) TextButton(onClick = { moreTab = "admin" }) { Text("Admin", fontSize = 9.sp) }
                }
                when (moreTab) {
                    "menu" -> {
                        listOf("chat" to "Μηνύματα", "departures" to "Μακροχρόνιες προβλέψεις", "members" to "Μέλη", "shop" to "Κατάστημα", "settings" to "Ρυθμίσεις").forEach { (key, label) ->
                            Button(onClick = { moreTab = key }, modifier = Modifier.fillMaxWidth()) { Text(label) }
                        }
                        if (isAdmin) Button(onClick = { moreTab = "admin" }, modifier = Modifier.fillMaxWidth()) { Text("Διαχείριση Admin") }
                    }
                    "members" -> {
                        Text("Μέλη", color = Color.White, fontWeight = FontWeight.Bold)
                        OutlinedTextField(value = memberSearch, onValueChange = { memberSearch = it.take(50) }, label = { Text("Αναζήτηση μέλους") }, singleLine = true)
                        players.filter { normalizePredictionSearch(it.optString("nickname")).contains(normalizePredictionSearch(memberSearch)) }
                            .sortedBy { it.optString("nickname").lowercase(Locale("el", "GR")) }
                            .forEach { person ->
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    PredictionAvatar(person)
                                    Column(Modifier.weight(1f)) {
                                        Text(person.optString("nickname"), color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                                        Text("${formatCoins(person.optLong("chips"))} 🪙", color = Color(0xFF91AAC4), fontSize = 9.sp)
                                    }
                                    TextButton(onClick = { profileTarget = person.optString("id"); tab = "profile" }) { Text("Προφίλ") }
                                }
                            }
                    }
                    "chat" -> {
                        Text("Μηνύματα", color = Color.White, fontWeight = FontWeight.Bold)
                        val inbox = jsonObjects(game.optJSONArray("private_inbox"))
                        Button(onClick = { chatPrivate = false; chatPeer = ""; loadChat() }) { Text("Shoutbox") }
                        inbox.forEach { peer ->
                            TextButton(onClick = { chatPrivate = true; chatPeer = peer.optString("peer_id"); loadChat() }) {
                                Text("🔒 ${peer.optString("name")}")
                            }
                        }
                        chatMessages.let { rows ->
                            for (i in 0 until rows.length()) {
                                val m = rows.optJSONObject(i) ?: continue
                                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF102743))) {
                                    Column(Modifier.padding(8.dp)) {
                                        Text(m.optString("sender_name"), color = Color(0xFF8FC8FF), fontWeight = FontWeight.Bold, fontSize = 10.sp)
                                        Text(m.optString("body"), color = Color.White, fontSize = 12.sp)
                                        Text(m.optString("created_at").replace("T", " ").take(16), color = Color(0xFF91AAC4), fontSize = 9.sp)
                                    }
                                }
                            }
                        }
                        OutlinedTextField(value = chatText, onValueChange = { chatText = it.take(1000) }, label = { Text("Μήνυμα") }, modifier = Modifier.fillMaxWidth())
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Button(onClick = { sendChat() }, enabled = !chatBusy && chatText.isNotBlank(), modifier = Modifier.weight(1f)) { Text("Αποστολή") }
                            TextButton(onClick = { loadChat() }, enabled = !chatBusy) { Text("Ανανέωση") }
                        }
                    }
                    "departures" -> {
                        Text("Μακροχρόνιες προβλέψεις", color = Color.White, fontWeight = FontWeight.Bold)
                        Text("Μπόνους σωστής πρόβλεψης +2.000 μάρκες. Επιστροφή 2× ποντάρισμα + μπόνους.", color = Color(0xFFB5CDE6), fontSize = 10.sp)
                        val subjects = jsonObjects(departure.optJSONArray("subjects")).filter { !it.optBoolean("already") }
                        if (subjects.isNotEmpty()) {
                            subjects.forEach { worker ->
                                TextButton(onClick = { departureWorker = worker.optString("id") }) {
                                    Text(if (departureWorker == worker.optString("id")) "● ${worker.optString("name")}" else worker.optString("name"))
                                }
                            }
                            val windows = jsonObjects(departure.optJSONArray("windows"))
                            windows.forEach { window ->
                                TextButton(onClick = { departureBucket = window.optInt("bucket") }) {
                                    Text("${if (departureBucket == window.optInt("bucket")) "● " else ""}${window.optString("label", "Περίοδος ${window.optInt("bucket")}")}")
                                }
                            }
                            OutlinedTextField(value = departureStake, onValueChange = { departureStake = it.filter(Char::isDigit).take(3) }, label = { Text("Ποντάρισμα 10–100") }, singleLine = true)
                            Button(onClick = {
                                val n = departureStake.toIntOrNull() ?: 0
                                if (departureWorker.isBlank() || n !in 10..100 || n > departure.optLong("available")) error = "Έλεγξε εργαζόμενο και ποντάρισμα."
                                else confirm("Οριστική πρόβλεψη · ${formatCoins(n)} μάρκες;") {
                                    action("departure", JSONObject().put("operation", "place").put("worker_id", departureWorker).put("bucket", departureBucket).put("stake", n), "Η πρόβλεψη καταχωρίστηκε.")
                                }
                            }, enabled = !busy && departureWorker.isNotBlank()) { Text("Οριστική πρόβλεψη") }
                        } else Text("Δεν υπάρχουν διαθέσιμες προβλέψεις.", color = Color(0xFFB5CDE6))
                        jsonObjects(departure.optJSONArray("picks")).forEach { pick ->
                            Text("${pick.optString("worker_name")} · ${pick.optString("status")} · ${formatCoins(pick.optLong("stake"))} 🪙", color = Color(0xFFB5CDE6), fontSize = 10.sp)
                        }
                        if (isAdmin) {
                            Text("Συγκαταθέσεις εργαζομένων", color = Color.White, fontWeight = FontWeight.Bold)
                            OutlinedTextField(value = adminPin, onValueChange = { adminPin = it.take(15) }, label = { Text("PIN Admin") }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
                            OutlinedTextField(value = departureDate, onValueChange = { }, label = { Text("Ημερομηνία αποχώρησης") }, readOnly = true, singleLine = true)
                            Button(onClick = {
                                val d = runCatching { LocalDate.parse(departureDate) }.getOrDefault(LocalDate.now())
                                DatePickerDialog(context, { _, y, m, day -> departureDate = LocalDate.of(y, m + 1, day).toString() }, d.year, d.monthValue - 1, d.dayOfMonth).show()
                            }) { Text("Επιλογή ημερομηνίας") }
                            jsonObjects(departure.optJSONArray("admin_subjects")).forEach { worker ->
                                Text("${worker.optString("name")} · ${if (worker.optBoolean("enabled")) "Ενεργή" else "Ανενεργή"} · ${if (worker.optBoolean("confirmed")) "Επιβεβαιωμένη" else "Σε εκκρεμότητα"}", color = Color(0xFFB5CDE6), fontSize = 10.sp)
                                Row {
                                    if (!worker.optBoolean("enabled")) TextButton(onClick = {
                                        if (adminPin.isBlank()) error = "Συμπλήρωσε PIN Admin."
                                        else confirm("Έχεις λάβει ρητή συγκατάθεση από ${worker.optString("name")} για ενεργοποίηση;") {
                                            action("departure", JSONObject().put("operation", "enable").put("worker_id", worker.optString("id")).put("admin_pin", adminPin).put("consent", true), "Η συγκατάθεση ενεργοποιήθηκε.")
                                        }
                                    }) { Text("Ενεργοποίηση") }
                                    if (worker.optBoolean("enabled")) TextButton(onClick = {
                                        if (adminPin.isBlank()) error = "Συμπλήρωσε PIN Admin."
                                        else confirm("Ανάκληση συγκατάθεσης για ${worker.optString("name")};") {
                                            action("departure", JSONObject().put("operation", "disable").put("worker_id", worker.optString("id")).put("admin_pin", adminPin), "Η συγκατάθεση ανακλήθηκε.")
                                        }
                                    }) { Text("Ανάκληση") }
                                    if (worker.optBoolean("enabled") && !worker.optBoolean("confirmed")) TextButton(onClick = {
                                        if (adminPin.isBlank()) error = "Συμπλήρωσε PIN Admin."
                                        else confirm("Επιβεβαίωση αποχώρησης ${worker.optString("name")} στις ${departureDate};") {
                                            action("departure", JSONObject().put("operation", "confirm").put("worker_id", worker.optString("id"))
                                                .put("admin_pin", adminPin).put("confirmed", true).put("departed_on", departureDate), "Η αποχώρηση επιβεβαιώθηκε.")
                                        }
                                    }) { Text("Επιβεβαίωση αποχώρησης") }
                                }
                            }
                        }
                    }
                    "shop" -> {
                        Text("Κατάστημα", color = Color.White, fontWeight = FontWeight.Bold)
                        val categories = listOf(
                            "gift" to "Δώρα", "trophy" to "Τρόπαια", "color" to "Χρώματα", "frame" to "Πλαίσια",
                            "background" to "Φόντα", "title" to "Τίτλοι", "effect" to "Εφέ", "home" to "Σπίτι",
                            "car" to "Αυτοκίνητο", "motorcycle" to "Μηχανή", "pet" to "Κατοικίδιο", "phone" to "Κινητό",
                            "watch" to "Ρολόι", "bicycle" to "Ποδήλατο", "technology" to "Τεχνολογία", "travel" to "Ταξίδια",
                            "amenity" to "Ανέσεις", "luxury" to "Πολυτέλεια", "art" to "Συλλεκτικά",
                            "seasonal" to "Εποχιακά", "donation" to "Προσφορές", "achievements" to "Επιτεύγματα"
                        )
                        categories.chunked(4).forEach { group ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                group.forEach { (key, label) ->
                                    TextButton(onClick = { shopCategory = key }) {
                                        Text(if (shopCategory == key) "● $label" else label, fontSize = 9.sp)
                                    }
                                }
                            }
                        }
                        val recipients = players.filter { it.optString("id") != player.optString("id") }
                        if (shopCategory == "gift") {
                            var recipientMenu by remember { mutableStateOf(false) }
                            Box {
                                TextButton(onClick = { recipientMenu = true }) {
                                    Text("Παραλήπτης: ${recipients.firstOrNull { it.optString("id") == giftRecipient }?.optString("nickname") ?: "Επίλεξε μέλος"}")
                                }
                                DropdownMenu(expanded = recipientMenu, onDismissRequest = { recipientMenu = false }) {
                                    recipients.forEach { person ->
                                        DropdownMenuItem(text = { Text(person.optString("nickname")) }, onClick = { giftRecipient = person.optString("id"); recipientMenu = false })
                                    }
                                }
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                listOf("men" to "Ανδρικά", "women" to "Γυναικεία", "general" to "Γενικά").forEach { (key, label) ->
                                    TextButton(onClick = { giftGroup = key }) { Text(if (giftGroup == key) "● $label" else label, fontSize = 10.sp) }
                                }
                            }
                            Text("Το δώρο εμφανίζεται μόνο στον παραλήπτη και στον αποστολέα.", color = Color(0xFF91AAC4), fontSize = 9.sp)
                        }
                        if (shopCategory == "achievements") {
                            val achievements = jsonObjects(cosmetics.optJSONArray("achievements"))
                            if (achievements.isEmpty()) Text("Δεν έχουν ξεκλειδωθεί ακόμη επιτεύγματα.", color = Color(0xFFB5CDE6), fontSize = 11.sp)
                            achievements.forEach { item ->
                                Text("✓ ${item.optString("name", item.optString("code"))}", color = Color(0xFF8FD9B6), fontSize = 11.sp)
                            }
                        } else {
                            val appearance = shopCategory in setOf("frame", "trophy", "color", "background", "title", "effect")
                            val items = shopCatalog.filter {
                                it.optString("category") == shopCategory && it.optBoolean("active", true) && !(shopCategory == "title" && it.optString("code") == "title_custom") &&
                                    (shopCategory != "gift" || it.optString("gift_group", "general") == giftGroup)
                            }.sortedBy { it.optLong("price") }
                            if (items.isEmpty()) Text("Δεν υπάρχουν διαθέσιμα αντικείμενα σε αυτή την κατηγορία.", color = Color(0xFFB5CDE6), fontSize = 11.sp)
                            items.forEach { item ->
                                val code = item.optString("code")
                                val owned = code in shopOwned
                                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF102743))) {
                                    Column(Modifier.fillMaxWidth().padding(9.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text("${item.optString("icon")} ${item.optString("name")}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                        Text(if (owned) "✓ Αποκτήθηκε" else "${formatCoins(item.optLong("price"))} 🪙", color = Color(0xFFB5CDE6), fontSize = 10.sp)
                                        when {
                                            shopCategory == "gift" && !owned -> Button(
                                                onClick = {
                                                    if (giftRecipient.isBlank()) error = "Επίλεξε παραλήπτη."
                                                    else confirm("Να στείλεις ${item.optString("name")} στον ${recipients.firstOrNull { it.optString("id") == giftRecipient }?.optString("nickname")};") {
                                                        action("shop", JSONObject().put("operation", "gift").put("code", code).put("recipient", giftRecipient)
                                                            .put("expected_price", item.optLong("price")).put("request_id", UUID.randomUUID().toString()), "Το δώρο στάλθηκε.")
                                                    }
                                                }, enabled = !busy && giftRecipient.isNotBlank() && available >= item.optLong("price")
                                            ) { Text("Αποστολή δώρου") }
                                            appearance && owned -> Button(
                                                onClick = { action("shop", JSONObject().put("operation", "equip_$shopCategory").put("code", code), "Η εμφάνιση ενημερώθηκε.") },
                                                enabled = !busy
                                            ) { Text("Εφαρμογή") }
                                            !owned && shopCategory != "achievements" -> Button(
                                                onClick = { confirm("Αγορά ${item.optString("name")} για ${formatCoins(item.optLong("price"))} μάρκες;") {
                                                    action("shop", JSONObject().put("operation", "buy").put("code", code)
                                                        .put("expected_price", item.optLong("price")).put("request_id", UUID.randomUUID().toString()), "Η αγορά ολοκληρώθηκε.")
                                                } },
                                                enabled = !busy && available >= item.optLong("price")
                                            ) { Text("Αγορά") }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    "settings" -> {
                        Text("Ρυθμίσεις λογαριασμού", color = Color.White, fontWeight = FontWeight.Bold)
                        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF102743))) {
                            Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                Text("Native ειδοποιήσεις Android", color = Color.White, fontWeight = FontWeight.Bold)
                                Text(
                                    if (fcmPredictionsEnabled) "Ενεργές για τον λογαριασμό Προβλέψεων."
                                    else if (fcmEnabled) "Η συσκευή είναι εγγεγραμμένη, αλλά οι ειδοποιήσεις Προβλέψεων είναι απενεργοποιημένες."
                                    else "Δεν έχει ενεργοποιηθεί native FCM σε αυτή τη συσκευή.",
                                    color = if (fcmPredictionsEnabled) Color(0xFF65D6A4) else Color(0xFFB5CDE6), fontSize = 10.sp
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Button(onClick = { requestNativeFcm() }, enabled = !fcmBusy, modifier = Modifier.weight(1f)) {
                                        Text(if (fcmPredictionsEnabled) "Επανασύνδεση" else "Ενεργοποίηση")
                                    }
                                    TextButton(onClick = { testNativeFcm() }, enabled = !fcmBusy && fcmPredictionsEnabled) { Text("Δοκιμή") }
                                    TextButton(onClick = { disableNativeFcm() }, enabled = !fcmBusy && fcmPredictionsEnabled) { Text("Off") }
                                }
                                if (fcmBusy) Text("Ενημέρωση ειδοποιήσεων…", color = Color(0xFF8FC8FF), fontSize = 10.sp)
                                if (fcmMessage.isNotBlank()) Text(fcmMessage, color = Color(0xFFB5CDE6), fontSize = 10.sp)
                                Text("Απαιτείται Firebase Android configuration για το package gr.seemsfunny.applications.", color = Color(0xFF91AAC4), fontSize = 9.sp)
                            }
                        }
                        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF102743))) {
                            Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Text("Κατηγορίες ειδοποιήσεων", color = Color.White, fontWeight = FontWeight.Bold)
                                Text("Οι επιλογές ισχύουν για Web Push και native FCM.", color = Color(0xFF91AAC4), fontSize = 9.sp)
                                if (!pushPrefsLoaded || pushPrefsBusy) Text("Φόρτωση προτιμήσεων…", color = Color(0xFF8FC8FF), fontSize = 10.sp)
                                predictionsPushKinds.forEach { (kind, label) ->
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                        Checkbox(
                                            checked = kind !in pushDisabled,
                                            onCheckedChange = { enabled ->
                                                if (enabled) pushDisabled.remove(kind) else if (kind !in pushDisabled) pushDisabled.add(kind)
                                            },
                                            enabled = pushPrefsLoaded && !pushPrefsBusy
                                        )
                                        Text(label, color = Color(0xFFE7F3FF), fontSize = 10.sp)
                                    }
                                }
                                Button(onClick = { savePushPreferences() }, enabled = pushPrefsLoaded && !pushPrefsBusy, modifier = Modifier.fillMaxWidth()) {
                                    Text("Αποθήκευση προτιμήσεων")
                                }
                            }
                        }
                        Text("Η αλλαγή PIN δεν υποστηρίζεται από το τρέχον endpoint λογαριασμού. Το PIN δεν αποθηκεύεται στη συσκευή· μόνο το session token φυλάσσεται κρυπτογραφημένο.", color = Color(0xFF91AAC4), fontSize = 10.sp)
                        Button(onClick = { refresh() }, modifier = Modifier.fillMaxWidth()) { Text("Ανανέωση στοιχείων λογαριασμού") }
                    }

                    "admin" -> {
                        if (!isAdmin) Text("Δεν έχεις δικαιώματα Admin.", color = Color(0xFFFFA8B5))
                        else {
                            OutlinedTextField(value = adminPin, onValueChange = { adminPin = it.take(15) }, label = { Text("PIN Admin") }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                listOf("requests" to "Αιτήματα", "members" to "Μέλη", "economy" to "Οικονομία", "season" to "Σεζόν", "tools" to "Εργαλεία", "stats" to "Στατιστικά").forEach { (key, label) ->
                                    TextButton(onClick = { adminPanel = key }) { Text(if (adminPanel == key) "● $label" else label, fontSize = 9.sp) }
                                }
                            }
                            when (adminPanel) {
                                "requests", "members" -> {
                                    val list = accounts.filter {
                                        if (adminPanel == "requests") it.optString("status") == "pending"
                                        else it.optString("status") == "approved" || it.optString("status") == "suspended"
                                    }
                                    if (list.isEmpty()) Text("Δεν υπάρχουν μέλη σε αυτή την κατηγορία.", color = Color(0xFFB5CDE6), fontSize = 11.sp)
                                    list.forEach { account ->
                                        val target = account.optString("id")
                                        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF102743))) {
                                            Column(Modifier.fillMaxWidth().padding(9.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                                Text(account.optString("nickname"), color = Color.White, fontWeight = FontWeight.Bold)
                                                Text("${account.optString("status")} · ${if (account.optBoolean("is_admin")) "Admin" else "Μέλος"}", color = Color(0xFFB5CDE6), fontSize = 10.sp)
                                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                    if (account.optString("status") == "pending") {
                                                        TextButton(onClick = { action("manage", JSONObject().put("target", target).put("operation", "approve"), "Το μέλος εγκρίθηκε.") }) { Text("Έγκριση") }
                                                        TextButton(onClick = { action("manage", JSONObject().put("target", target).put("operation", "reject"), "Το αίτημα απορρίφθηκε.") }) { Text("Απόρριψη") }
                                                    }
                                                    if (account.optString("status") == "approved") {
                                                        TextButton(onClick = { action("manage", JSONObject().put("target", target).put("operation", "suspend"), "Το μέλος τέθηκε σε αναστολή.") }) { Text("Αναστολή") }
                                                    }
                                                    if (account.optString("status") == "suspended") {
                                                        TextButton(onClick = { action("manage", JSONObject().put("target", target).put("operation", "approve"), "Το μέλος ενεργοποιήθηκε.") }) { Text("Επαναφορά") }
                                                    }
                                                }
                                                if (adminPanel == "members") {
                                                    OutlinedTextField(value = adminRename, onValueChange = { adminRename = it.take(40) }, label = { Text("Νέο όνομα") }, singleLine = true)
                                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                        TextButton(onClick = {
                                                            if (adminRename.trim().length !in 2..40 || adminPin.isBlank()) error = "Συμπλήρωσε όνομα και PIN Admin."
                                                            else action("member_manage", JSONObject().put("target", target).put("operation", "rename").put("nickname", adminRename.trim()).put("admin_pin", adminPin), "Το όνομα ενημερώθηκε.")
                                                        }) { Text("Μετονομασία") }
                                                        TextButton(onClick = { confirm("Να αρχειοθετηθεί το μέλος ${account.optString("nickname")};") {
                                                            action("member_manage", JSONObject().put("target", target).put("operation", "archive").put("admin_pin", adminPin), "Το μέλος αρχειοθετήθηκε.")
                                                        } }) { Text("Αρχειοθέτηση") }
                                                    }
                                                    OutlinedTextField(value = adminNewPin, onValueChange = { adminNewPin = it.filter(Char::isDigit).take(8) }, label = { Text("Νέο PIN μέλους") }, singleLine = true, visualTransformation = PasswordVisualTransformation())
                                                    TextButton(onClick = {
                                                        if (adminNewPin.length !in 4..8 || adminPin.isBlank()) error = "Νέο PIN 4–8 ψηφίων και PIN Admin."
                                                        else action("manage", JSONObject().put("target", target).put("operation", "reset_pin").put("new_pin", adminNewPin).put("admin_pin", adminPin), "Το PIN μέλους επαναφέρθηκε.")
                                                    }) { Text("Επαναφορά PIN") }
                                                    OutlinedTextField(value = adminAmount, onValueChange = { adminAmount = it.filter(Char::isDigit).take(6) }, label = { Text("Μάρκες") }, singleLine = true)
                                                    Row {
                                                        TextButton(onClick = {
                                                            val amount = adminAmount.toIntOrNull() ?: 0
                                                            if (amount !in 1..100000 || adminPin.isBlank()) error = "Ποσό 1–100.000 και PIN Admin."
                                                            else action("admin_grant", JSONObject().put("target", target).put("amount", amount).put("admin_pin", adminPin).put("request_id", UUID.randomUUID().toString()), "Οι μάρκες πιστώθηκαν.")
                                                        }) { Text("Πίστωση") }
                                                        TextButton(onClick = {
                                                            val amount = adminAmount.toIntOrNull() ?: 0
                                                            if (amount !in 1..100000 || adminPin.isBlank()) error = "Ποσό 1–100.000 και PIN Admin."
                                                            else confirm("Αφαίρεση ${formatCoins(amount.toLong())} μαρκών από ${account.optString("nickname")};") {
                                                                action("admin_remove", JSONObject().put("target", target).put("amount", amount).put("admin_pin", adminPin).put("request_id", UUID.randomUUID().toString()), "Οι μάρκες αφαιρέθηκαν.")
                                                            }
                                                        }) { Text("Αφαίρεση") }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                                "economy" -> {
                                    Text("Οικονομία παιχνιδιού", color = Color.White, fontWeight = FontWeight.Bold)
                                    Button(onClick = { adminRequest("admin_economy") }, enabled = !adminBusy) { Text("Φόρτωση τρεχουσών ρυθμίσεων") }
                                    OutlinedTextField(value = adminWeekly, onValueChange = { adminWeekly = it.filter(Char::isDigit).take(4); adminExpected = "" }, label = { Text("Εβδομαδιαία πίστωση 500–5.000") }, singleLine = true)
                                    OutlinedTextField(value = adminPace, onValueChange = { adminPace = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' }.take(3); adminExpected = "" }, label = { Text("Δυσκολία 1–3") }, singleLine = true)
                                    OutlinedTextField(value = adminCasinoLimit, onValueChange = { adminCasinoLimit = it.filter(Char::isDigit).take(4); adminExpected = "" }, label = { Text("Συνολικό ημερήσιο ποντάρισμα καζίνο 100–2.000") }, singleLine = true)
                                    Button(onClick = {
                                        val weekly = adminWeekly.toIntOrNull() ?: 0
                                        val pace = adminPace.replace(',', '.').toDoubleOrNull() ?: 0.0
                                        val casinoLimit = adminCasinoLimit.toIntOrNull() ?: 0
                                        if (weekly !in 500..5000 || pace !in 1.0..3.0 || casinoLimit !in 100..2000) error = "Έλεγξε πίστωση, δυσκολία και ημερήσιο όριο."
                                        else adminRequest("admin_economy", JSONObject().put("weekly", weekly).put("pace", pace).put("casino_limit", casinoLimit).put("apply", false))
                                    }, enabled = !adminBusy) { Text("Προεπισκόπηση αλλαγών") }
                                    Button(onClick = {
                                        val weekly = adminWeekly.toIntOrNull() ?: 0
                                        val pace = adminPace.replace(',', '.').toDoubleOrNull() ?: 0.0
                                        val casinoLimit = adminCasinoLimit.toIntOrNull() ?: 0
                                        if (adminExpected.isBlank() || adminPin.isBlank()) error = "Πρώτα προεπισκόπηση και PIN Admin."
                                        else if (weekly !in 500..5000 || pace !in 1.0..3.0 || casinoLimit !in 100..2000) error = "Οι τιμές άλλαξαν. Κάνε νέα προεπισκόπηση."
                                        else confirm("Εφαρμογή νέας οικονομίας;") {
                                            adminRequest("admin_economy", JSONObject().put("weekly", weekly).put("pace", pace).put("casino_limit", casinoLimit).put("apply", true).put("expected", adminExpected).put("admin_pin", adminPin))
                                        }
                                    }, enabled = !adminBusy && adminExpected.isNotBlank()) { Text("Εφαρμογή") }
                                    adminResult?.let { Text(it.toString(2), color = Color(0xFFB5CDE6), fontSize = 9.sp) }
                                }
                                "season" -> {
                                    Text("Σεζόν παιχνιδιού", color = Color.White, fontWeight = FontWeight.Bold)
                                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                        Button(onClick = { action("season", JSONObject().put("season", "winter"), "Η σεζόν άλλαξε σε χειμερινή.") }) { Text("Χειμερινή") }
                                        Button(onClick = { action("season", JSONObject().put("season", "summer"), "Η σεζόν άλλαξε σε καλοκαιρινή.") }) { Text("Καλοκαιρινή") }
                                    }
                                    Button(onClick = { adminRequest("admin_game_season", JSONObject().put("apply", false)) }, enabled = !adminBusy) { Text("Έλεγχος επόμενης σεζόν") }
                                    Button(onClick = {
                                        if (adminGameExpected < 1 || adminPin.isBlank()) error = "Πρώτα έλεγχος σεζόν και PIN Admin."
                                        else confirm("Να εφαρμοστεί η μετάβαση σεζόν;") {
                                            adminRequest("admin_game_season", JSONObject().put("apply", true).put("expected", adminGameExpected).put("admin_pin", adminPin))
                                        }
                                    }, enabled = !adminBusy && adminGameExpected > 0) { Text("Εφαρμογή μετάβασης") }
                                    adminResult?.let { Text(it.toString(2), color = Color(0xFFB5CDE6), fontSize = 9.sp) }
                                }
                                "tools" -> {
                                    Text("Εργαλεία Admin", color = Color.White, fontWeight = FontWeight.Bold)
                                    Button(onClick = { adminRequest("admin_overview") }, enabled = !adminBusy) { Text("Επισκόπηση συστήματος") }
                                    OutlinedTextField(value = adminAnnouncement, onValueChange = { adminAnnouncement = it.take(1000) }, label = { Text("Κείμενο ανακοίνωσης") })
                                    Button(onClick = {
                                        if (adminAnnouncement.trim().isBlank() || adminPin.isBlank()) error = "Συμπλήρωσε ανακοίνωση και PIN Admin."
                                        else confirm("Αποστολή ανακοίνωσης σε όλα τα μέλη;") {
                                            action("admin_announcement", JSONObject().put("body", adminAnnouncement.trim()).put("admin_pin", adminPin).put("request_id", UUID.randomUUID().toString()), "Η ανακοίνωση στάλθηκε.")
                                        }
                                    }, enabled = !busy) { Text("Αποστολή ανακοίνωσης") }
                                    Text("Ακύρωση ερώτησης", color = Color(0xFFE7F3FF), fontWeight = FontWeight.Bold)
                                    events.filter { !it.optBoolean("settled") }.forEach { event ->
                                        TextButton(onClick = {
                                            if (adminPin.isBlank()) error = "Συμπλήρωσε PIN Admin."
                                            else confirm("Ακύρωση ερώτησης ${event.optString("name")};") {
                                                action("admin_cancel", JSONObject().put("event_id", event.optString("id")).put("admin_pin", adminPin).put("request_id", UUID.randomUUID().toString()), "Η ερώτηση ακυρώθηκε.")
                                            }
                                        }) { Text("Ακύρωση · ${event.optString("name")}") }
                                    }
                                }
                                "stats" -> {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        listOf(0, 7, 30, 90).forEach { days ->
                                            TextButton(onClick = { adminStatsDays = days }) { Text(if (adminStatsDays == days) "● $days" else "$days", fontSize = 10.sp) }
                                        }
                                    }
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        listOf("all" to "Όλα", "winter" to "Χειμώνας", "summer" to "Καλοκαίρι").forEach { (key, label) ->
                                            TextButton(onClick = { adminStatsSeason = key }) { Text(if (adminStatsSeason == key) "● $label" else label, fontSize = 10.sp) }
                                        }
                                    }
                                    Button(onClick = { adminRequest("admin_stats", JSONObject().put("days", adminStatsDays).put("season", adminStatsSeason)) }, enabled = !adminBusy) { Text("Φόρτωση στατιστικών") }
                                    adminResult?.let { Text(it.toString(2), color = Color(0xFFB5CDE6), fontSize = 9.sp) }
                                }
                            }
                            adminResult?.takeIf { adminPanel == "tools" }?.let {
                                Text(it.toString(2), color = Color(0xFFB5CDE6), fontSize = 9.sp)
                            }
                        }
                    }

                    "results" -> {
                        val today = game.optString("now").take(10).ifBlank { LocalDate.now().toString() }
                        val localTime = runCatching { Instant.parse(game.optString("now")).atZone(ZoneId.of("Europe/Athens")) }.getOrNull()
                        val minuteOfDay = localTime?.let { it.hour * 60 + it.minute } ?: 0
                        val prior = events.filter { it.optString("date") == today || (!it.optBoolean("settled") && it.optString("date") < today) }
                        Text("Πραγματικά αποτελέσματα", color = Color.White, fontWeight = FontWeight.Bold)
                        prior.forEach { event ->
                            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF102743))) {
                                Column(Modifier.fillMaxWidth().padding(9.dp)) {
                                    Text(eventName(event.optString("name")), color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 11.sp)
                                    when {
                                        event.optBoolean("settled") -> Text("Αποτέλεσμα: ${event.optString("result", "Ολοκληρώθηκε")}", color = Color(0xFF8FD9B6), fontSize = 10.sp)
                                        isAdmin && (event.optString("date") < today || minuteOfDay >= 17 * 60) -> {
                                            Text("Καταχώριση αποτελέσματος Admin", color = Color(0xFFFFD28A), fontSize = 10.sp)
                                            marketOptions(event).forEach { option ->
                                                TextButton(onClick = { action("vote", JSONObject().put("event_id", event.optString("id")).put("side", option.optString("key")).put("admin_result", true), "Το αποτέλεσμα καταχωρίστηκε.") }) { Text(option.optString("label")) }
                                            }
                                        }
                                        event.optBoolean("can_vote") && minuteOfDay < 17 * 60 + 30 -> {
                                            Text("Ψήφισε τι συνέβη", color = Color(0xFFB5CDE6), fontSize = 10.sp)
                                            marketOptions(event).forEach { option ->
                                                TextButton(onClick = { action("vote", JSONObject().put("event_id", event.optString("id")).put("side", option.optString("key")), "Η ψήφος καταχωρίστηκε.") }) { Text(option.optString("label")) }
                                            }
                                        }
                                        else -> Text("Η ψηφοφορία δεν είναι διαθέσιμη.", color = Color(0xFF91AAC4), fontSize = 10.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showConfirm) {
        AlertDialog(
            onDismissRequest = { showConfirm = false; confirmAction = null },
            title = { Text("Επιβεβαίωση") },
            text = { Text(confirmMessage) },
            confirmButton = {
                TextButton(onClick = {
                    val run = confirmAction
                    showConfirm = false
                    confirmAction = null
                    run?.invoke()
                }) { Text("Συνέχεια") }
            },
            dismissButton = { TextButton(onClick = { showConfirm = false; confirmAction = null }) { Text("Άκυρο") } }
        )
    }
}

@Composable
private fun PredictionRow(label: String, value: String) {
    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF102743))) {
        Row(Modifier.fillMaxWidth().padding(9.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = Color(0xFFB5CDE6), fontSize = 10.sp)
            Text(value, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun PredictionAvatar(person: JSONObject) {
    val bitmap = remember(person.optString("avatar")) {
        runCatching {
            val encoded = person.optString("avatar").substringAfter("base64,", "")
            if (encoded.isBlank()) null else {
                val bytes = Base64.decode(encoded, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            }
        }.getOrNull()
    }
    if (bitmap != null) Image(bitmap, null, modifier = Modifier.size(52.dp).clip(CircleShape))
    else Box(Modifier.size(52.dp).clip(CircleShape), contentAlignment = Alignment.Center) {
        Text(person.optString("nickname").take(1).uppercase(), color = Color(0xFF8FC8FF), fontWeight = FontWeight.Bold)
    }
}

private fun marketOptions(event: JSONObject): List<JSONObject> {
    val rows = event.optJSONArray("options")
    if (rows != null && rows.length() > 0) return jsonObjects(rows)
    return listOf(
        JSONObject().put("key", "yes").put("label", "Θα έρθει").put("odds", event.optDouble("odds_yes", 1.0)),
        JSONObject().put("key", "no").put("label", "Δεν θα έρθει").put("odds", event.optDouble("odds_no", 1.0))
    )
}

private fun jsonObjects(rows: JSONArray?): List<JSONObject> = buildList {
    if (rows == null) return@buildList
    for (i in 0 until rows.length()) rows.optJSONObject(i)?.let { add(it) }
}

private fun jsonStrings(rows: JSONArray?): List<String> = buildList {
    if (rows == null) return@buildList
    for (i in 0 until rows.length()) add(rows.optString(i))
}

private fun jsonInts(rows: JSONArray?): List<Int> = buildList {
    if (rows == null) return@buildList
    for (i in 0 until rows.length()) add(rows.optInt(i))
}

private fun normalizePredictionSearch(value: String): String = java.text.Normalizer.normalize(value.trim(), java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}"), "").lowercase(Locale("el", "GR")).replace('ς', 'σ')

private fun cappedReturn(stake: Long, odds: Double): Long = runCatching { BigDecimal.valueOf(stake).multiply(BigDecimal.valueOf(odds)).setScale(0, RoundingMode.DOWN).longValueExact().coerceIn(0L, 10_000L) }.getOrDefault(0L)

private fun formatCoins(value: Long): String = String.format(Locale("el", "GR"), "%,d", value)
private fun formatOdds(value: Double): String = String.format(Locale("el", "GR"), "%.2f", value)
private fun eventName(value: String): String = value
    .replace("Νωπές πατάτες στην ώρα τους", "Θα είναι οι νωπές πατάτες έτοιμες στην ώρα τους για τα δρομολόγια;")
    .replace("Ώρα αποχώρησης", "Ώρα λήξης εργασίας")

private fun cardName(number: Int): String {
    if (number !in 1..52) return "—"
    val ranks = listOf("A", "2", "3", "4", "5", "6", "7", "8", "9", "10", "J", "Q", "K")
    val suits = listOf("♠", "♥", "♦", "♣")
    return ranks[(number - 1) % 13] + suits[(number - 1) / 13]
}
