package gr.seemsfunny.activitybridge

import android.Manifest
import android.app.DatePickerDialog
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import java.util.UUID
import kotlin.math.ceil

private data class VoltesRideForm(
    val date: String, val time: String, val place: String, val title: String,
    val routeType: String, val estimate: String, val templateId: String
)

private val voltesMainTabs = listOf(
    "rides" to "Βόλτες", "profile" to "Προφίλ", "activity" to "Άθληση", "bikes" to "Ποδήλατο", "more" to "Περισσότερα"
)
private val voltesGameSports = listOf("bike" to "Ποδήλατο", "run" to "Τρέξιμο", "walk" to "Περπάτημα", "gym" to "Γυμναστήριο")

@Composable
fun VoltesScreen(context: Context, onBack: () -> Unit) {
    var rideState by remember { mutableStateOf(JSONObject()) }
    var member by remember { mutableStateOf(JSONObject()) }
    var gameState by remember { mutableStateOf(JSONObject()) }
    var bikeState by remember { mutableStateOf(JSONObject()) }
    var linkState by remember { mutableStateOf(JSONObject()) }
    var tab by rememberSaveable { mutableStateOf("rides") }
    var moreTab by rememberSaveable { mutableStateOf("menu") }
    var gameTab by rememberSaveable { mutableStateOf("activity") }
    var busy by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    var memberMode by rememberSaveable { mutableStateOf("login") }
    var memberNameInput by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var newPassword by rememberSaveable { mutableStateOf("") }
    var confirmPassword by rememberSaveable { mutableStateOf("") }
    var bootstrapName by rememberSaveable { mutableStateOf("") }
    var resetCode by rememberSaveable { mutableStateOf("") }
    var adminPin by rememberSaveable { mutableStateOf("") }
    var signupName by rememberSaveable { mutableStateOf("") }
    var selectedRideId by rememberSaveable { mutableStateOf("") }
    var createDate by rememberSaveable { mutableStateOf(LocalDate.now(ZoneId.of("Europe/Athens")).plusDays(1).toString()) }
    var createTime by rememberSaveable { mutableStateOf("09:00") }
    var createPlace by rememberSaveable { mutableStateOf("Πλατεία Μαβίλη") }
    var createTitle by rememberSaveable { mutableStateOf("") }
    var createRouteType by rememberSaveable { mutableStateOf("flat") }
    var createEstimate by rememberSaveable { mutableStateOf("") }
    var createTemplate by rememberSaveable { mutableStateOf("") }
    var finishKm by rememberSaveable { mutableStateOf("") }
    var finishSpeed by rememberSaveable { mutableStateOf("") }
    var finishElevation by rememberSaveable { mutableStateOf("0") }
    var finishTime by rememberSaveable { mutableStateOf("") }
    var finishStrava by rememberSaveable { mutableStateOf("") }
    val finishAttendees = remember { mutableStateListOf<String>() }
    val finishSlowed = remember { mutableStateListOf<String>() }
    var memberSearch by rememberSaveable { mutableStateOf("") }
    var gameSport by rememberSaveable { mutableStateOf("bike") }
    var gameAmount by rememberSaveable { mutableStateOf("10") }
    var gameDay by rememberSaveable { mutableStateOf(LocalDate.now(ZoneId.of("Europe/Athens")).toString()) }
    var groupMode by rememberSaveable { mutableStateOf(false) }
    val groupParticipants = remember { mutableStateListOf<String>() }
    var planSport by rememberSaveable { mutableStateOf("bike") }
    var planTitle by rememberSaveable { mutableStateOf("") }
    var planPlace by rememberSaveable { mutableStateOf("") }
    var planDay by rememberSaveable { mutableStateOf(LocalDate.now(ZoneId.of("Europe/Athens")).plusDays(1).toString()) }
    var planTime by rememberSaveable { mutableStateOf("09:00") }
    var planAmount by rememberSaveable { mutableStateOf("20") }
    var planDuration by rememberSaveable { mutableStateOf("90") }
    var gameMessage by rememberSaveable { mutableStateOf("") }
    var shopCategory by rememberSaveable { mutableStateOf("all") }
    var giftTarget by rememberSaveable { mutableStateOf("") }
    var giftVisible by rememberSaveable { mutableStateOf(false) }
    var giftItem by rememberSaveable { mutableStateOf("") }
    var bikeName by rememberSaveable { mutableStateOf("") }
    var selectedBikeId by rememberSaveable { mutableStateOf("") }
    var serviceWork by rememberSaveable { mutableStateOf("") }
    var serviceDate by rememberSaveable { mutableStateOf(LocalDate.now(ZoneId.of("Europe/Athens")).toString()) }
    var serviceKm by rememberSaveable { mutableStateOf("") }
    var serviceNotes by rememberSaveable { mutableStateOf("") }
    var maintenanceLabel by rememberSaveable { mutableStateOf("") }
    var maintenanceIntervalKm by rememberSaveable { mutableStateOf("") }
    var maintenanceIntervalDays by rememberSaveable { mutableStateOf("") }
    var frontBar by rememberSaveable { mutableStateOf("") }
    var rearBar by rememberSaveable { mutableStateOf("") }
    var fcmMessage by remember { mutableStateOf("Δεν έχει γίνει εγγραφή FCM σε αυτή τη συσκευή.") }
    var adminKeepaliveEnabled by remember { mutableStateOf(false) }
    var pairCode by remember { mutableStateOf("") }
    var adminPanel by rememberSaveable { mutableStateOf("overview") }
    var gameAdminTab by rememberSaveable { mutableStateOf("approvals") }
    var gameAdminState by remember { mutableStateOf(JSONObject()) }
    var economyReward by rememberSaveable { mutableStateOf("1.0") }
    var economyPace by rememberSaveable { mutableStateOf("1.0") }
    var economyPreview by remember { mutableStateOf(JSONObject()) }
    var seasonState by remember { mutableStateOf(JSONObject()) }
    var routeEditId by rememberSaveable { mutableStateOf("") }
    var routeName by rememberSaveable { mutableStateOf("") }
    var routePointsText by rememberSaveable { mutableStateOf("") }
    var routeType by rememberSaveable { mutableStateOf("flat") }
    var routeEstimate by rememberSaveable { mutableStateOf("") }
    var historyDate by rememberSaveable { mutableStateOf(LocalDate.now(ZoneId.of("Europe/Athens")).toString()) }
    var historyTime by rememberSaveable { mutableStateOf("09:00") }
    var historyTitle by rememberSaveable { mutableStateOf("") }
    var historyRouteTemplateId by rememberSaveable { mutableStateOf("") }
    var historyNotes by rememberSaveable { mutableStateOf("") }
    var adminAccounts by remember { mutableStateOf(JSONObject()) }
    var trashItems by remember { mutableStateOf(emptyList<JSONObject>()) }
    var showConfirm by remember { mutableStateOf(false) }
    var confirmMessage by remember { mutableStateOf("") }
    var confirmAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    val scope = rememberCoroutineScope()

    fun loadGameAdminPanel() {
        if (NativeVoltesRepository.adminToken(context).isNullOrBlank() || busy) return
        busy = true
        scope.launch {
            try {
                val loaded = withContext(Dispatchers.IO) {
                    val admin = NativeVoltesRepository.game(context, "admin_state", admin = true)
                    val season = NativeVoltesRepository.game(context, "season_state", admin = true)
                    admin to season
                }
                gameAdminState = loaded.first
                seasonState = loaded.second
                error = ""
            } catch (e: Exception) { error = e.message ?: "Δεν φορτώθηκαν τα εργαλεία παιχνιδιού." }
            finally { busy = false }
        }
    }

    fun refreshGameAdmin() {
        if (NativeVoltesRepository.adminToken(context).isNullOrBlank() || busy) return
        busy = true
        scope.launch {
            try {
                gameAdminState = withContext(Dispatchers.IO) {
                    NativeVoltesRepository.game(context, "admin_state", admin = true)
                }
                status = "Τα στοιχεία διαχείρισης παιχνιδιού ενημερώθηκαν."
                error = ""
            } catch (e: Exception) { error = e.message ?: "Δεν φορτώθηκαν τα στοιχεία διαχείρισης παιχνιδιού." }
            finally { busy = false }
        }
    }

    fun gameAdminAction(action: String, fields: JSONObject = JSONObject(), success: String) {
        if (NativeVoltesRepository.adminToken(context).isNullOrBlank() || busy) return
        busy = true
        scope.launch {
            try {
                gameAdminState = withContext(Dispatchers.IO) {
                    NativeVoltesRepository.game(context, action, fields, admin = true)
                }
                status = success
                error = ""
            } catch (e: Exception) { error = e.message ?: "Η διαχειριστική ενέργεια παιχνιδιού απέτυχε." }
            finally { busy = false }
        }
    }

    fun previewEconomy() {
        if (NativeVoltesRepository.adminToken(context).isNullOrBlank() || busy) return
        val reward = economyReward.replace(',', '.').toDoubleOrNull()
        val pace = economyPace.replace(',', '.').toDoubleOrNull()
        if (reward == null || pace == null || reward !in 0.5..3.0 || pace !in 1.0..3.0) {
            error = "Η ανταμοιβή πρέπει να είναι 0,5–3 και ο ρυθμός 1–3."
            return
        }
        busy = true
        scope.launch {
            try {
                economyPreview = withContext(Dispatchers.IO) {
                    NativeVoltesRepository.game(context, "economy_plan", JSONObject().put("reward", reward).put("pace", pace), admin = true)
                }
                error = ""
                status = "Η προεπισκόπηση οικονομίας δημιουργήθηκε. Δεν εφαρμόστηκε ακόμη."
            } catch (e: Exception) { error = e.message ?: "Δεν δημιουργήθηκε το οικονομικό πλάνο." }
            finally { busy = false }
        }
    }

    fun applyEconomy() {
        if (NativeVoltesRepository.adminToken(context).isNullOrBlank() || busy) return
        val fingerprint = economyPreview.optString("fingerprint")
        if (fingerprint.isBlank()) { error = "Δημιούργησε πρώτα νέα προεπισκόπηση."; return }
        busy = true
        scope.launch {
            try {
                economyPreview = withContext(Dispatchers.IO) {
                    NativeVoltesRepository.game(
                        context, "economy_apply",
                        JSONObject().put("reward", economyPreview.optDouble("reward"))
                            .put("pace", economyPreview.optDouble("pace")).put("expected", fingerprint),
                        admin = true
                    )
                }
                gameAdminState = withContext(Dispatchers.IO) {
                    NativeVoltesRepository.game(context, "admin_state", admin = true)
                }
                status = "Το οικονομικό πλάνο εφαρμόστηκε."
                error = ""
            } catch (e: Exception) { error = e.message ?: "Δεν εφαρμόστηκε το οικονομικό πλάνο." }
            finally { busy = false }
        }
    }

    fun loadSeasonState() {
        if (NativeVoltesRepository.adminToken(context).isNullOrBlank() || busy) return
        busy = true
        scope.launch {
            try {
                seasonState = withContext(Dispatchers.IO) {
                    NativeVoltesRepository.game(context, "season_state", admin = true)
                }
                error = ""
            } catch (e: Exception) { error = e.message ?: "Δεν φορτώθηκε η κατάσταση σεζόν." }
            finally { busy = false }
        }
    }

    fun startNewSeason() {
        if (NativeVoltesRepository.adminToken(context).isNullOrBlank() || busy) return
        val current = seasonState.optJSONObject("current")?.optInt("season_no") ?: 0
        if (current <= 0) { error = "Ανανέωσε πρώτα την κατάσταση σεζόν."; return }
        busy = true
        scope.launch {
            try {
                seasonState = withContext(Dispatchers.IO) {
                    NativeVoltesRepository.game(context, "season_start", JSONObject().put("expected", current), admin = true)
                }
                status = "Η νέα σεζόν ξεκίνησε."
                error = ""
            } catch (e: Exception) { error = e.message ?: "Δεν ξεκίνησε νέα σεζόν." }
            finally { busy = false }
        }
    }

    fun loadTrash() {
        if (busy || NativeVoltesRepository.adminToken(context).isNullOrBlank()) return
        busy = true
        scope.launch {
            try {
                trashItems = withContext(Dispatchers.IO) { jsonObjects(NativeVoltesRepository.trashList(context)) }
                error = ""
            } catch (e: Exception) { error = e.message ?: "Δεν φορτώθηκε ο κάδος." }
            finally { busy = false }
        }
    }

    fun refresh() {
        if (loading) return
        loading = true
        scope.launch {
            try {
                rideState = withContext(Dispatchers.IO) { NativeVoltesRepository.state(context) }
                if (NativeVoltesRepository.isMemberSignedIn(context)) {
                    member = withContext(Dispatchers.IO) { NativeVoltesRepository.memberSession(context).optJSONObject("member") ?: JSONObject() }
                    gameState = withContext(Dispatchers.IO) { NativeVoltesRepository.game(context, "state") }
                    bikeState = withContext(Dispatchers.IO) { NativeVoltesRepository.bikeState(context) }
                    linkState = withContext(Dispatchers.IO) { NativeVoltesRepository.activityLinkStatus(context) }
                } else {
                    member = JSONObject(); gameState = JSONObject(); bikeState = JSONObject(); linkState = JSONObject()
                }
                if (!NativeVoltesRepository.adminToken(context).isNullOrBlank()) {
                    runCatching { adminAccounts = withContext(Dispatchers.IO) { NativeVoltesRepository.adminAccountStates(context) } }
                }
                error = ""
                status = "Τα δεδομένα ενημερώθηκαν."
            } catch (e: Exception) { error = e.message ?: "Δεν φορτώθηκαν τα δεδομένα Ποδηλασίας." }
            finally { loading = false }
        }
    }

    fun rideAction(action: String, fields: JSONObject = JSONObject(), success: String = "", onSuccess: (() -> Unit)? = null) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                rideState = withContext(Dispatchers.IO) { NativeVoltesRepository.rideAction(context, action, fields) }
                status = success.ifBlank { "Η ενέργεια ολοκληρώθηκε." }
                error = ""
                onSuccess?.invoke()
            } catch (e: Exception) { error = e.message ?: "Η ενέργεια βόλτας απέτυχε." }
            finally { busy = false }
        }
    }

    fun gameAction(action: String, fields: JSONObject = JSONObject(), admin: Boolean = false, success: String = "") {
        if (busy) return
        busy = true
        scope.launch {
            try {
                gameState = withContext(Dispatchers.IO) { NativeVoltesRepository.game(context, action, fields, admin) }
                status = success.ifBlank { "Η δραστηριότητα ενημερώθηκε." }
                error = ""
            } catch (e: Exception) { error = e.message ?: "Η ενέργεια δραστηριότητας απέτυχε." }
            finally { busy = false }
        }
    }

    fun bikeAction(action: String, fields: JSONObject = JSONObject(), success: String = "") {
        if (busy) return
        busy = true
        scope.launch {
            try {
                bikeState = withContext(Dispatchers.IO) { NativeVoltesRepository.bikeAction(context, action, fields) }
                status = success.ifBlank { "Τα στοιχεία ποδηλάτου ενημερώθηκαν." }
                error = ""
            } catch (e: Exception) { error = e.message ?: "Η ενέργεια ποδηλάτου απέτυχε." }
            finally { busy = false }
        }
    }

    fun memberAction(action: String, fields: JSONObject = JSONObject(), success: String = "") {
        if (busy) return
        busy = true
        scope.launch {
            try {
                val result = withContext(Dispatchers.IO) { NativeVoltesRepository.memberAction(context, action, fields) }
                member = result.optJSONObject("member") ?: member
                status = success.ifBlank { "Το προφίλ ενημερώθηκε." }
                error = ""
            } catch (e: Exception) { error = e.message ?: "Η ενέργεια μέλους απέτυχε." }
            finally { busy = false }
        }
    }

    fun confirm(text: String, run: () -> Unit) {
        confirmMessage = text
        confirmAction = run
        showConfirm = true
    }

    val avatarLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) scope.launch {
            try {
                val avatar = withContext(Dispatchers.IO) {
                    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: error("Δεν διαβάστηκε η φωτογραφία.")
                    val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: error("Μη έγκυρη εικόνα.")
                    val edge = minOf(bitmap.width, bitmap.height)
                    val square = Bitmap.createBitmap(bitmap, (bitmap.width-edge)/2, (bitmap.height-edge)/2, edge, edge)
                    val scaled = Bitmap.createScaledBitmap(square, 192, 192, true)
                    val output = ByteArrayOutputStream()
                    scaled.compress(Bitmap.CompressFormat.JPEG, 78, output)
                    val encoded = Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)
                    require(encoded.length <= 90_000) { "Η φωτογραφία είναι πολύ μεγάλη." }
                    "data:image/jpeg;base64,$encoded"
                }
                memberAction("setAvatar", JSONObject().put("avatar", avatar), "Η φωτογραφία ενημερώθηκε.")
            } catch (e: Exception) { error = e.message ?: "Δεν άλλαξε η φωτογραφία." }
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) enableVoltesFcm(context, scope, { fcmMessage = it }, { error = it })
        else fcmMessage = "Δεν δόθηκε άδεια ειδοποιήσεων."
    }

    fun enableNotifications() {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else enableVoltesFcm(context, scope, { fcmMessage = it }, { error = it })
    }

    val backupExportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        if (uri != null) scope.launch {
            try {
                val backup = withContext(Dispatchers.IO) { NativeVoltesRepository.backupExport(context) }
                context.contentResolver.openOutputStream(uri)?.use { it.write(backup.toString(2).toByteArray(Charsets.UTF_8)) }
                status = "Το backup εξήχθη."
            } catch (e: Exception) { error = e.message ?: "Δεν εξήχθη το backup." }
        }
    }
    val backupImportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) scope.launch {
            try {
                val raw = withContext(Dispatchers.IO) { context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: error("Δεν διαβάστηκε το αρχείο.") }
                confirm("Να γίνει επαναφορά του backup;") {
                    scope.launch {
                        try {
                            rideState = withContext(Dispatchers.IO) { NativeVoltesRepository.backupRestore(context, JSONObject(raw)) }
                            status = "Το backup επαναφέρθηκε."
                        } catch (e: Exception) { error = e.message ?: "Η επαναφορά απέτυχε." }
                    }
                }
            } catch (e: Exception) { error = e.message ?: "Μη έγκυρο backup." }
        }
    }

    LaunchedEffect(Unit) {
        refresh()
        runCatching {
            val pushStatus = withContext(Dispatchers.IO) { NativeVoltesRepository.fcm(context, "status") }
            adminKeepaliveEnabled = pushStatus.optBoolean("adminKeepaliveAlerts")
        }
    }

    val rides = jsonObjects(rideState.optJSONArray("rides"))
    val routeTemplates = jsonObjects(rideState.optJSONArray("routeTemplates"))
    val riders = jsonObjects(rideState.optJSONArray("riders"))
    val publicMembers = jsonObjects(rideState.optJSONArray("publicMembers"))
    val isAdmin = rideState.optBoolean("admin") || !NativeVoltesRepository.adminToken(context).isNullOrBlank()
    val memberSigned = NativeVoltesRepository.isMemberSignedIn(context)
    val upcomingRides = rides.filter { !it.optBoolean("done") }.sortedBy { it.optString("date") + " " + it.optString("time") }
    val pastRides = rides.filter { it.optBoolean("done") }.sortedByDescending { it.optString("date") }
    val gameStatus = gameState.optString("status", "unregistered")
    val gameMember = gameState.optJSONObject("member") ?: JSONObject()
    val gameMembers = jsonObjects(gameState.optJSONArray("members"))
    val gameCatalog = jsonObjects(gameState.optJSONArray("catalog"))
    val gameOwned = jsonStrings(gameMember.optJSONArray("owned")).toSet()
    val gameActivities = jsonObjects(gameState.optJSONArray("activities"))
    val gamePlans = jsonObjects(gameState.optJSONArray("plans"))
    val gameMessages = jsonObjects(gameState.optJSONArray("messages"))
    val gameGroups = jsonObjects(gameState.optJSONArray("groups"))
    val bikes = jsonObjects(bikeState.optJSONArray("bikes"))
    val services = jsonObjects(bikeState.optJSONArray("services"))
    val maintenance = jsonObjects(bikeState.optJSONArray("maintenance"))
    val memberDisplayName = member.optString("name", NativeVoltesRepository.memberName(context))

    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("‹ Εφαρμογές") }
            Text("Ποδηλασία", color = Color(0xFFF2F8FF), fontSize = 21.sp, fontWeight = FontWeight.Bold)
            TextButton(onClick = { refresh() }, enabled = !loading) { Text("↻") }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            voltesMainTabs.forEach { (key, label) ->
                TextButton(onClick = { tab = key }) { Text(if (tab == key) "● $label" else label, color = if (tab == key) Color(0xFF8FD9B6) else Color(0xFFB5CDE6), fontSize = 10.sp) }
            }
        }
        if (error.isNotBlank()) Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF4A2935))) { Text(error, Modifier.padding(10.dp), color = Color(0xFFFFD6DE), fontSize = 11.sp) }
        if (status.isNotBlank()) Text(status, color = Color(0xFF8FD9B6), fontSize = 10.sp)

        when (tab) {
            "rides" -> {
                Text("Προσεχείς βόλτες", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                if (isAdmin) Button(onClick = { moreTab = "newRide"; tab = "more" }, modifier = Modifier.fillMaxWidth()) { Text("+ Νέα βόλτα") }
                if (upcomingRides.isEmpty()) Text("Δεν υπάρχουν προγραμματισμένες βόλτες.", color = Color(0xFFB5CDE6))
                upcomingRides.forEach { ride ->
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF102743))) {
                        Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text(ride.optString("title").ifBlank { "Ποδηλατική βόλτα" }, color = Color.White, fontWeight = FontWeight.Bold)
                            Text("📅 ${ride.optString("date")} · ${rideDepartureNative(ride)}", color = Color(0xFFB5CDE6), fontSize = 10.sp)
                            if (ride.optString("place").isNotBlank()) Text("📍 ${ride.optString("place")}", color = Color(0xFFB5CDE6), fontSize = 10.sp)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("🚴 ${ride.optString("estimate").ifBlank { "—" }} km", color = Color(0xFF8FC8FF), fontSize = 10.sp)
                                Text("👥 ${ride.optInt("signupCount", jsonObjects(ride.optJSONArray("signups")).size)} συμμετοχές", color = Color(0xFF8FC8FF), fontSize = 10.sp)
                            }
                            if ((ride.optJSONArray("routePoints")?.length() ?: 0) > 0) Text(jsonStrings(ride.optJSONArray("routePoints")).joinToString(" → "), color = Color(0xFF91AAC4), fontSize = 9.sp)
                            if (ride.optInt("publicForecastMinutes") > 0) Text("Εκτιμώμενη διάρκεια ${formatRideMinutes(ride.optInt("publicForecastMinutes"))}", color = Color(0xFF91AAC4), fontSize = 9.sp)
                            if (ride.optBoolean("mySignup")) {
                                Text("✓ Έχεις δηλώσει συμμετοχή", color = Color(0xFF8FD9B6), fontSize = 10.sp)
                                TextButton(onClick = { confirm("Να ακυρωθεί η συμμετοχή σου;") {
                                    scope.launch {
                                        try { rideState = withContext(Dispatchers.IO) { NativeVoltesRepository.cancelSignup(context, ride.optString("id")) }; status = "Η συμμετοχή ακυρώθηκε." }
                                        catch (e: Exception) { error = e.message ?: "Δεν ακυρώθηκε." }
                                    }
                                } }) { Text("Ακύρωση συμμετοχής") }
                            } else TextButton(onClick = { selectedRideId = ride.optString("id"); signupName = memberDisplayName; moreTab = "signup"; tab = "more" }) { Text("Δήλωση συμμετοχής") }
                            if (isAdmin) Row {
                                TextButton(onClick = { selectedRideId = ride.optString("id"); moreTab = "finish"; tab = "more"; finishAttendees.clear(); jsonObjects(ride.optJSONArray("signups")).forEach { finishAttendees.add(it.optString("name")) } }) { Text("Ολοκλήρωση") }
                                TextButton(onClick = { selectedRideId = ride.optString("id"); moreTab = "editRide"; tab = "more"; loadRideIntoForm(ride) { form ->
                                    createDate = form.date; createTime = form.time; createPlace = form.place; createTitle = form.title
                                    createRouteType = form.routeType; createEstimate = form.estimate; createTemplate = form.templateId
                                } }) { Text("Επεξεργασία") }
                                TextButton(onClick = { confirm("Διαγραφή προγραμματισμένης βόλτας;") { rideAction("delete", JSONObject().put("id", ride.optString("id")), "Η βόλτα διαγράφηκε.") } }) { Text("Διαγραφή") }
                            }
                        }
                    }
                }
                Text("Ιστορικό βόλτων", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                pastRides.take(20).forEach { ride ->
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF102743))) {
                        Column(Modifier.padding(9.dp)) {
                            Text(ride.optString("title").ifBlank { "Ποδηλατική βόλτα" }, color = Color.White, fontWeight = FontWeight.Bold)
                            Text("${ride.optString("date")} · ${ride.optString("km")} km · ${formatRideMinutes(ride.optInt("movingMinutes"))}", color = Color(0xFFB5CDE6), fontSize = 10.sp)
                            Text("Υψομετρικά ${ride.optString("elevationGain", "—")} m · ${ride.optString("speed", "—")} km/h", color = Color(0xFF91AAC4), fontSize = 9.sp)
                        }
                    }
                }
            }
            "profile" -> {
                Text("Προσωπικό προφίλ", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                if (!memberSigned) {
                    Text("Σύνδεση ή εγγραφή για δηλώσεις συμμετοχής, ποδήλατα, σέρβις και ανταμοιβές.", color = Color(0xFFB5CDE6), fontSize = 11.sp)
                    OutlinedTextField(value = memberNameInput, onValueChange = { memberNameInput = it.take(70) }, label = { Text("Ονοματεπώνυμο / ψευδώνυμο") }, singleLine = true)
                    OutlinedTextField(value = password, onValueChange = { password = it.take(64) }, label = { Text("Κωδικός") }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
                    if (memberMode == "register") OutlinedTextField(value = confirmPassword, onValueChange = { confirmPassword = it.take(64) }, label = { Text("Επανάληψη κωδικού") }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
                    if (memberMode == "bootstrap") {
                        OutlinedTextField(value = newPassword, onValueChange = { newPassword = it.take(15) }, label = { Text("Νέος προσωπικός κωδικός") }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
                        OutlinedTextField(value = confirmPassword, onValueChange = { confirmPassword = it.take(15) }, label = { Text("Επανάληψη νέου κωδικού") }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
                    }
                    Row {
                        TextButton(onClick = { memberMode = "login" }) { Text("Σύνδεση") }
                        TextButton(onClick = { memberMode = "register" }) { Text("Νέα εγγραφή") }
                        TextButton(onClick = { memberMode = "recovery" }) { Text("Επαναφορά") }
                    }
                    if (memberMode == "recovery") {
                        OutlinedTextField(value = resetCode, onValueChange = { resetCode = it.take(32) }, label = { Text("Κωδικός επαναφοράς Admin") }, singleLine = true)
                        OutlinedTextField(value = newPassword, onValueChange = { newPassword = it.take(15) }, label = { Text("Νέος κωδικός") }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
                        OutlinedTextField(value = confirmPassword, onValueChange = { confirmPassword = it.take(15) }, label = { Text("Επανάληψη νέου κωδικού") }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
                        Button(onClick = {
                            if (newPassword != confirmPassword || !validVoltesNewPassword(newPassword)) error = "Έλεγξε τον νέο κωδικό."
                            else scope.launch {
                                busy = true
                                try {
                                    val result = withContext(Dispatchers.IO) { NativeVoltesRepository.resetPassword(context, memberNameInput.trim(), resetCode, newPassword) }
                                    member = result.optJSONObject("member") ?: JSONObject()
                                    refresh()
                                    memberMode = "login"
                                } catch (e: Exception) { error = e.message ?: "Η επαναφορά απέτυχε." }
                                finally { busy = false }
                            }
                        }, enabled = !busy) { Text("Επαναφορά κωδικού") }
                    } else Button(onClick = {
                        if (memberMode == "register") {
                            if (memberNameInput.trim().split(Regex("\\s+")).size < 2 || password.length !in 6..64 || password != confirmPassword) error = "Απαιτείται ονοματεπώνυμο και ίδιος κωδικός 6–64 χαρακτήρων."
                            else scope.launch {
                                busy = true
                                try {
                                    val result = withContext(Dispatchers.IO) { NativeVoltesRepository.memberRegister(context, memberNameInput.trim(), password) }
                                    if (result.optBoolean("mustChangePassword")) { bootstrapName = memberNameInput.trim(); memberMode = "bootstrap"; status = "Ορίστε τον προσωπικό σας κωδικό." }
                                    else { member = result.optJSONObject("member") ?: JSONObject(); refresh() }
                                } catch (e: Exception) { error = e.message ?: "Η εγγραφή απέτυχε." }
                                finally { busy = false }
                            }
                        } else if (memberMode == "bootstrap") {
                            if (newPassword != confirmPassword || !validVoltesNewPassword(newPassword)) error = "Ο νέος κωδικός πρέπει να είναι PIN 4–8 ψηφίων ή κωδικός 5–15 χαρακτήρων."
                            else scope.launch {
                                busy = true
                                try {
                                    val result = withContext(Dispatchers.IO) { NativeVoltesRepository.memberLogin(context, bootstrapName, password, newPassword) }
                                    member = result.optJSONObject("member") ?: JSONObject()
                                    gameState = withContext(Dispatchers.IO) { NativeVoltesRepository.game(context, "join") }
                                    refresh()
                                    memberMode = "login"
                                } catch (e: Exception) { error = e.message ?: "Η αρχική αλλαγή κωδικού απέτυχε." }
                                finally { busy = false }
                            }
                        } else {
                            scope.launch {
                                busy = true
                                try {
                                    val result = withContext(Dispatchers.IO) { NativeVoltesRepository.memberLogin(context, memberNameInput.trim(), password) }
                                    if (result.optBoolean("mustChangePassword")) { bootstrapName = memberNameInput.trim(); memberMode = "bootstrap"; status = "Χρειάζεται να ορίσεις νέο προσωπικό κωδικό." }
                                    else { member = result.optJSONObject("member") ?: JSONObject(); refresh() }
                                } catch (e: Exception) { error = e.message ?: "Η σύνδεση απέτυχε." }
                                finally { busy = false }
                            }
                        }
                    }, enabled = !busy) { Text(if (memberMode == "register") "Εγγραφή" else if (memberMode == "bootstrap") "Αποθήκευση νέου κωδικού" else "Σύνδεση") }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        VoltesAvatar(member)
                        Column {
                            Text(memberDisplayName, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            Text("Προσωπικός λογαριασμός · session token κρυπτογραφημένο", color = Color(0xFF91AAC4), fontSize = 9.sp)
                        }
                    }
                    Text("Συμμετοχές ${member.optInt("ride_count")} · ${member.optDouble("ride_km")} km", color = Color(0xFFB5CDE6), fontSize = 11.sp)
                    Button(onClick = { avatarLauncher.launch("image/*") }) { Text("Αλλαγή φωτογραφίας") }
                    OutlinedTextField(value = password, onValueChange = { password = it.take(64) }, label = { Text("Παλιός κωδικός") }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
                    OutlinedTextField(value = newPassword, onValueChange = { newPassword = it.take(15) }, label = { Text("Νέος κωδικός") }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
                    Button(onClick = {
                        if (password.isBlank() || !validVoltesNewPassword(newPassword)) error = "Έλεγξε τον παλιό και νέο κωδικό."
                        else memberAction("changePassword", JSONObject().put("currentPassword", password).put("newPassword", newPassword), "Ο προσωπικός κωδικός άλλαξε.")
                    }) { Text("Αλλαγή κωδικού") }
                    Button(onClick = { confirm("Να γίνει αποσύνδεση μέλους;") { NativeVoltesRepository.memberLogout(context); member = JSONObject(); refresh() } }) { Text("Αποσύνδεση") }
                    Text("Μέλη ομάδας", color = Color.White, fontWeight = FontWeight.Bold)
                    OutlinedTextField(value = memberSearch, onValueChange = { memberSearch = it.take(50) }, label = { Text("Αναζήτηση") }, singleLine = true)
                    publicMembers.filter { normalizeVoltesSearch(it.optString("name")).contains(normalizeVoltesSearch(memberSearch)) }.forEach { person ->
                        Text("${person.optString("name")} · ${person.optString("activityKm")} km", color = Color(0xFFB5CDE6), fontSize = 10.sp)
                    }
                }
            }
            "activity" -> {
                Text("Δραστηριότητες και ανταμοιβές", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                if (!memberSigned) Text("Συνδέσου στο προσωπικό σου προφίλ.", color = Color(0xFFB5CDE6))
                else when (gameStatus) {
                    "pending" -> Text("Η αίτησή σου στο παιχνίδι αναμένει έγκριση Admin.", color = Color(0xFFFFD28A))
                    "unregistered" -> Button(onClick = { gameAction("join", success = "Η αίτηση συμμετοχής υποβλήθηκε.") }) { Text("Συμμετοχή στο παιχνίδι") }
                    "approved" -> {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            listOf("activity" to "Άθληση", "plans" to "Ομαδικά", "ranking" to "Κατάταξη", "shop" to "Κατάστημα", "chat" to "Chat").forEach { (key, label) ->
                                TextButton(onClick = { gameTab = key }) { Text(if (gameTab == key) "● $label" else label, fontSize = 9.sp) }
                            }
                        }
                        when (gameTab) {
                            "activity" -> {
                                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                    voltesGameSports.forEach { (key, label) -> TextButton(onClick = { gameSport = key }) { Text(if (gameSport == key) "● $label" else label, fontSize = 9.sp) } }
                                    TextButton(onClick = { gameSport = "steps" }) { Text(if (gameSport == "steps") "● Βήματα" else "Βήματα", fontSize = 9.sp) }
                                }
                                if (gameSport == "steps") {
                                    val steps = gameState.optJSONObject("stepsSummary") ?: JSONObject()
                                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF102743))) {
                                        Column(Modifier.padding(10.dp)) {
                                            Text("Αυτόματος συγχρονισμός βημάτων", color = Color.White, fontWeight = FontWeight.Bold)
                                            Text("Τα βήματα εισάγονται από το Health Connect. Δεν καταχωρίζονται χειροκίνητα.", color = Color(0xFFB5CDE6), fontSize = 10.sp)
                                            Text("Σύνολο: ${steps.optLong("total")} βήματα", color = Color(0xFF8FC8FF), fontWeight = FontWeight.Bold)
                                            Text("Ημερήσιο όριο και ανταμοιβή εφαρμόζονται από τον server.", color = Color(0xFF91AAC4), fontSize = 9.sp)
                                        }
                                    }
                                } else {
                                    OutlinedTextField(value = gameAmount, onValueChange = { gameAmount = it.filter { ch -> ch.isDigit() || ch == '.' }.take(8) }, label = { Text(if (gameSport == "gym") "Διάρκεια σε λεπτά" else "Απόσταση σε km") }, singleLine = true)
                                    OutlinedTextField(value = gameDay, onValueChange = { }, label = { Text("Ημερομηνία") }, readOnly = true)
                                    Button(onClick = {
                                        val d = runCatching { LocalDate.parse(gameDay) }.getOrDefault(LocalDate.now())
                                        DatePickerDialog(context, { _, y, m, day -> gameDay = LocalDate.of(y, m + 1, day).toString() }, d.year, d.monthValue - 1, d.dayOfMonth).show()
                                    }) { Text("Επιλογή ημέρας") }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Checkbox(checked = groupMode, onCheckedChange = { groupMode = it })
                                        Text("Ομαδική δραστηριότητα", color = Color(0xFFB5CDE6), fontSize = 10.sp)
                                    }
                                    if (groupMode) gameMembers.filter { it.optString("id") != gameMember.optString("id") }.forEach { person ->
                                        val id = person.optString("id")
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Checkbox(checked = id in groupParticipants, onCheckedChange = { if (it) groupParticipants.add(id) else groupParticipants.remove(id) })
                                            Text(person.optString("name"), color = Color(0xFFB5CDE6), fontSize = 10.sp)
                                        }
                                    }
                                    Button(onClick = {
                                        val amount = gameAmount.toDoubleOrNull() ?: 0.0
                                        if (amount <= 0 || amount > 10000 || (groupMode && groupParticipants.isEmpty())) error = "Έλεγξε ποσότητα και συμμετέχοντες."
                                        else {
                                            val fields = JSONObject().put("sport", gameSport).put("amount", amount).put("day", gameDay).put("requestId", UUID.randomUUID().toString())
                                            if (groupMode) fields.put("participants", JSONArray(groupParticipants.toList()))
                                            gameAction(if (groupMode) "group_activity" else "activity", fields, success = "Η δραστηριότητα καταχωρίστηκε.")
                                            groupParticipants.clear()
                                        }
                                    }, enabled = !busy) { Text("Καταχώριση δραστηριότητας") }
                                }
                                val totals = gameMember.optJSONObject("totals") ?: JSONObject()
                                Text("Σύνολα: ποδήλατο ${totals.optString("bike", "0")} km · τρέξιμο ${totals.optString("run", "0")} km · περπάτημα ${totals.optString("walk", "0")} km · γυμναστήριο ${totals.optString("gym", "0")} λεπτά", color = Color(0xFF8FC8FF), fontSize = 10.sp)
                                gameActivities.take(15).forEach { item -> Text("${item.optString("day")} · ${item.optString("sport")} · ${item.optString("amount")} · ${item.optString("status")}", color = Color(0xFFB5CDE6), fontSize = 10.sp) }
                            }
                            "plans" -> {
                                Text("Νέα ομαδική δραστηριότητα", color = Color.White, fontWeight = FontWeight.Bold)
                                OutlinedTextField(value = planTitle, onValueChange = { planTitle = it.take(100) }, label = { Text("Τίτλος") })
                                OutlinedTextField(value = planPlace, onValueChange = { planPlace = it.take(120) }, label = { Text("Σημείο συνάντησης") })
                                OutlinedTextField(value = planAmount, onValueChange = { planAmount = it.filter { ch -> ch.isDigit() || ch == '.' }.take(8) }, label = { Text("Απόσταση km ή λεπτά γυμναστηρίου") })
                                OutlinedTextField(value = planDuration, onValueChange = { planDuration = it.filter(Char::isDigit).take(4) }, label = { Text("Διάρκεια λεπτά") })
                                OutlinedTextField(value = planDay, onValueChange = { }, label = { Text("Ημερομηνία") }, readOnly = true)
                                Button(onClick = {
                                    val d = runCatching { LocalDate.parse(planDay) }.getOrDefault(LocalDate.now())
                                    DatePickerDialog(context, { _, y, m, day -> planDay = LocalDate.of(y, m + 1, day).toString() }, d.year, d.monthValue - 1, d.dayOfMonth).show()
                                }) { Text("Επιλογή ημέρας") }
                                OutlinedTextField(value = planTime, onValueChange = { planTime = it.take(5) }, label = { Text("Ώρα HH:MM") })
                                Button(onClick = {
                                    val amount = planAmount.toDoubleOrNull() ?: 0.0
                                    val duration = planDuration.toIntOrNull() ?: 0
                                    if (planTitle.isBlank() || planPlace.isBlank() || amount <= 0 || duration <= 0) error = "Συμπλήρωσε όλα τα στοιχεία."
                                    else gameAction("plan", JSONObject().put("sport", planSport).put("title", planTitle).put("place", planPlace).put("day", planDay).put("time", planTime).put("amount", amount).put("duration", duration).put("requestId", UUID.randomUUID().toString()), success = "Το πλάνο δημοσιεύθηκε.")
                                }, enabled = !busy) { Text("Δημοσίευση πλάνου") }
                                gamePlans.forEach { plan ->
                                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF102743))) {
                                        Column(Modifier.padding(9.dp)) {
                                            Text(plan.optString("title"), color = Color.White, fontWeight = FontWeight.Bold)
                                            Text("${plan.optString("day")} · ${plan.optString("start_time").take(5)} · ${plan.optString("place")}", color = Color(0xFFB5CDE6), fontSize = 10.sp)
                                            Text("${plan.optString("sport")} · ${plan.optString("amount")} · ${plan.optString("duration")} λεπτά", color = Color(0xFF91AAC4), fontSize = 9.sp)
                                            Row {
                                                TextButton(onClick = { gameAction("rsvp", JSONObject().put("target", plan.optString("id")), success = "Η συμμετοχή καταχωρίστηκε.") }) { Text("Συμμετοχή") }
                                                TextButton(onClick = { gameAction("leave_plan", JSONObject().put("target", plan.optString("id")), success = "Αποχώρησες.") }) { Text("Αποχώρηση") }
                                                if (plan.optString("creator") == gameMember.optString("id")) TextButton(onClick = { confirm("Ακύρωση δραστηριότητας;") { gameAction("cancel_plan", JSONObject().put("target", plan.optString("id")), success = "Το πλάνο ακυρώθηκε.") } }) { Text("Ακύρωση") }
                                            }
                                        }
                                    }
                                }
                            }
                            "ranking" -> gameMembers.sortedByDescending { it.optLong("xp") }.forEachIndexed { index, person ->
                                Row(Modifier.fillMaxWidth().padding(5.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("${index + 1}. ${person.optString("name")}", color = Color.White, fontSize = 11.sp)
                                    Text("${person.optLong("xp")} XP · ${person.optLong("coins")} 🪙", color = Color(0xFF8FC8FF), fontSize = 10.sp)
                                }
                            }
                            "shop" -> {
                                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                    listOf("all" to "Όλα", "avatar" to "Avatar", "frame" to "Πλαίσια", "badge" to "Σήματα", "background" to "Φόντα").forEach { (key, label) ->
                                        TextButton(onClick = { shopCategory = key }) { Text(if (shopCategory == key) "● $label" else label, fontSize = 9.sp) }
                                    }
                                }
                                Text("Νομίσματα ${gameMember.optLong("coins")} · XP ${gameMember.optLong("xp")}", color = Color(0xFF8FC8FF), fontWeight = FontWeight.Bold)
                                val giftRecipients = gameMembers.filter { it.optString("id") != gameMember.optString("id") }
                                if (giftTarget.isNotBlank()) {
                                    var giftMenu by remember { mutableStateOf(false) }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        TextButton(onClick = { giftMenu = true }) { Text("Παραλήπτης: ${giftRecipients.firstOrNull { it.optString("id") == giftTarget }?.optString("name") ?: "Επίλεξε"}") }
                                        DropdownMenu(expanded = giftMenu, onDismissRequest = { giftMenu = false }) {
                                            giftRecipients.forEach { recipient -> DropdownMenuItem(text = { Text(recipient.optString("name")) }, onClick = { giftTarget = recipient.optString("id"); giftMenu = false }) }
                                        }
                                        Checkbox(checked = giftVisible, onCheckedChange = { giftVisible = it })
                                        Text("Δημόσιο δώρο", color = Color(0xFFB5CDE6), fontSize = 9.sp)
                                    }
                                }
                                gameCatalog.filter { shopCategory == "all" || it.optString("category") == shopCategory }.forEach { item ->
                                    val id = item.optString("id")
                                    val owned = id in gameOwned
                                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF102743))) {
                                        Column(Modifier.padding(8.dp)) {
                                            Text(item.optString("name"), color = Color.White, fontWeight = FontWeight.Bold)
                                            Text("${item.optString("description")} · ${item.optInt("price")} 🪙", color = Color(0xFFB5CDE6), fontSize = 9.sp)
                                            if (owned) TextButton(onClick = { gameAction("equip", JSONObject().put("item", id).put("category", item.optString("category")), success = "Το αντικείμενο εξοπλίστηκε.") }) { Text("Εξοπλισμός") }
                                            else {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    TextButton(onClick = { confirm("Αγορά ${item.optString("name")};") {
                                                        gameAction("buy", JSONObject().put("item", id).put("expectedPrice", item.optInt("price")).put("requestId", UUID.randomUUID().toString()), success = "Η αγορά ολοκληρώθηκε.")
                                                    } }) { Text("Αγορά") }
                                                    TextButton(onClick = { giftItem = id; giftTarget = gameMembers.firstOrNull { it.optString("id") != gameMember.optString("id") }?.optString("id").orEmpty() }) { Text("Δώρο") }
                                                }
                                            }
                                        }
                                    }
                                }
                                if (giftTarget.isNotBlank() && giftItem.isNotBlank()) {
                                    Button(onClick = {
                                        val item = gameCatalog.firstOrNull { it.optString("id") == giftItem }
                                        if (item == null) error = "Το αντικείμενο δεν βρέθηκε."
                                        else confirm("Να σταλεί ${item.optString("name")} στο επιλεγμένο μέλος;") {
                                            gameAction("gift", JSONObject().put("item", giftItem).put("target", giftTarget).put("visible", giftVisible)
                                                .put("expectedPrice", item.optInt("price")).put("requestId", UUID.randomUUID().toString()), success = "Το δώρο στάλθηκε.")
                                            giftItem = ""; giftTarget = ""; giftVisible = false
                                        }
                                    }, enabled = !busy) { Text("Αποστολή δώρου") }
                                }
                            }
                            "chat" -> {
                                gameMessages.takeLast(50).forEach { msg -> Text("${msg.optString("name")}: ${msg.optString("body")}", color = Color(0xFFB5CDE6), fontSize = 10.sp) }
                                OutlinedTextField(value = gameMessage, onValueChange = { gameMessage = it.take(500) }, label = { Text("Μήνυμα") })
                                Button(onClick = { if (gameMessage.isNotBlank()) gameAction("message", JSONObject().put("body", gameMessage).put("target", ""), success = "Το μήνυμα στάλθηκε."); gameMessage = "" }) { Text("Αποστολή") }
                            }
                        }
                    }
                    else -> Text("Η κατάσταση παιχνιδιού δεν είναι διαθέσιμη.", color = Color(0xFFB5CDE6))
                }
            }
            "bikes" -> {
                Text("Ποδήλατα και συντήρηση", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                if (!memberSigned) Text("Συνδέσου στο προσωπικό σου προφίλ.", color = Color(0xFFB5CDE6))
                else {
                    OutlinedTextField(value = bikeName, onValueChange = { bikeName = it.take(90) }, label = { Text("Όνομα ποδηλάτου") })
                    Button(onClick = { if (bikeName.trim().length < 2) error = "Συμπλήρωσε όνομα ποδηλάτου." else bikeAction("createBike", JSONObject().put("name", bikeName.trim()), "Το ποδήλατο προστέθηκε.") }, enabled = !busy) { Text("Προσθήκη ποδηλάτου") }
                    bikes.forEach { bike ->
                        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF102743))) {
                            Column(Modifier.padding(9.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(bike.optString("name"), color = Color.White, fontWeight = FontWeight.Bold)
                                    TextButton(onClick = { selectedBikeId = bike.optString("id"); bikeAction("setDefault", JSONObject().put("bikeId", selectedBikeId), "Ορίστηκε προεπιλεγμένο ποδήλατο.") }) { Text(if (bike.optBoolean("is_default")) "✓ Προεπιλογή" else "Ορισμός") }
                                }
                                Text("${bike.optString("odometer_km", "—")} km", color = Color(0xFFB5CDE6), fontSize = 10.sp)
                                OutlinedTextField(value = serviceKm, onValueChange = { serviceKm = it.filter { ch -> ch.isDigit() || ch == '.' }.take(8) }, label = { Text("Οδόμετρο km") })
                                TextButton(onClick = { bikeAction("setOdometer", JSONObject().put("bikeId", bike.optString("id")).put("km", serviceKm.toDoubleOrNull() ?: 0.0), "Το οδόμετρο ενημερώθηκε.") }) { Text("Αποθήκευση οδομέτρου") }
                                val details = bike.optJSONObject("bike_details") ?: JSONObject()
                                Text("Πίεση ελαστικών: μπροστά ${details.optString("frontBar", "—")} bar · πίσω ${details.optString("rearBar", "—")} bar", color = Color(0xFF91AAC4), fontSize = 9.sp)
                                OutlinedTextField(value = frontBar, onValueChange = { frontBar = it.filter { ch -> ch.isDigit() || ch == '.' }.take(4) }, label = { Text("Πίεση μπροστά bar") })
                                OutlinedTextField(value = rearBar, onValueChange = { rearBar = it.filter { ch -> ch.isDigit() || ch == '.' }.take(4) }, label = { Text("Πίεση πίσω bar") })
                                OutlinedTextField(value = serviceNotes, onValueChange = { serviceNotes = it.take(160) }, label = { Text("Άλλα εξαρτήματα") })
                                TextButton(onClick = {
                                    val f = frontBar.toDoubleOrNull()
                                    val r = rearBar.toDoubleOrNull()
                                    if (f != null && f !in 0.5..10.0 || r != null && r !in 0.5..10.0) error = "Η πίεση πρέπει να είναι 0,5–10 bar."
                                    else bikeAction("saveBikeDetails", JSONObject().put("bikeId", bike.optString("id")).put("details", JSONObject().put("frontBar", f).put("rearBar", r).put("other", serviceNotes)), "Οι πληροφορίες ποδηλάτου αποθηκεύτηκαν.")
                                }) { Text("Αποθήκευση πληροφοριών") }
                            }
                        }
                    }
                    Text("Νέο σέρβις", color = Color.White, fontWeight = FontWeight.Bold)
                    if (bikes.isNotEmpty()) {
                        var serviceBikeMenu by remember { mutableStateOf(false) }
                        Box {
                            TextButton(onClick = { serviceBikeMenu = true }) { Text("Ποδήλατο: ${bikes.firstOrNull { it.optString("id") == selectedBikeId }?.optString("name") ?: bikes.first().optString("name")}") }
                            DropdownMenu(expanded = serviceBikeMenu, onDismissRequest = { serviceBikeMenu = false }) {
                                bikes.forEach { bike -> DropdownMenuItem(text = { Text(bike.optString("name")) }, onClick = { selectedBikeId = bike.optString("id"); serviceBikeMenu = false }) }
                            }
                        }
                        OutlinedTextField(value = serviceWork, onValueChange = { serviceWork = it.take(100) }, label = { Text("Εργασία / ανταλλακτικό") })
                        OutlinedTextField(value = serviceDate, onValueChange = { }, label = { Text("Ημερομηνία") }, readOnly = true)
                        Button(onClick = {
                            val d = runCatching { LocalDate.parse(serviceDate) }.getOrDefault(LocalDate.now())
                            DatePickerDialog(context, { _, y, m, day -> serviceDate = LocalDate.of(y, m + 1, day).toString() }, d.year, d.monthValue - 1, d.dayOfMonth).show()
                        }) { Text("Επιλογή ημερομηνίας") }
                        OutlinedTextField(value = serviceKm, onValueChange = { serviceKm = it.filter(Char::isDigit).take(8) }, label = { Text("Χιλιόμετρα (ακέραια)") })
                        OutlinedTextField(value = serviceNotes, onValueChange = { serviceNotes = it.take(600) }, label = { Text("Σημειώσεις") })
                        Button(onClick = {
                            val km = serviceKm.toIntOrNull()
                            if (serviceWork.trim().length < 2) error = "Συμπλήρωσε εργασία."
                            else bikeAction("addService", JSONObject().put("bikeId", selectedBikeId.ifBlank { bikes.first().optString("id") }).put("work", serviceWork.trim()).put("date", serviceDate).put("km", km).put("notes", serviceNotes), "Το σέρβις καταχωρίστηκε.")
                        }, enabled = !busy) { Text("Καταχώριση σέρβις") }
                    }
                    Text("Ιστορικό σέρβις", color = Color.White, fontWeight = FontWeight.Bold)
                    services.take(30).forEach { service -> Text("${service.optString("service_date")} · ${service.optString("work")} · ${service.optString("km")} km", color = Color(0xFFB5CDE6), fontSize = 10.sp) }
                    Text("Προγραμματισμένοι έλεγχοι", color = Color.White, fontWeight = FontWeight.Bold)
                    OutlinedTextField(value = maintenanceLabel, onValueChange = { maintenanceLabel = it.take(100) }, label = { Text("Εργασία / έλεγχος") })
                    OutlinedTextField(value = maintenanceIntervalKm, onValueChange = { maintenanceIntervalKm = it.filter(Char::isDigit).take(6) }, label = { Text("Επανάληψη ανά km (προαιρετικά)") })
                    OutlinedTextField(value = maintenanceIntervalDays, onValueChange = { maintenanceIntervalDays = it.filter(Char::isDigit).take(4) }, label = { Text("Επανάληψη ανά ημέρες (προαιρετικά)") })
                    Button(onClick = {
                        val km = maintenanceIntervalKm.toIntOrNull()
                        val days = maintenanceIntervalDays.toIntOrNull()
                        if (maintenanceLabel.trim().length < 2 || (km == null && days == null) || selectedBikeId.isBlank() && bikes.isEmpty()) error = "Συμπλήρωσε εργασία και ένα διάστημα."
                        else bikeAction("saveMaintenance", JSONObject().put("bikeId", selectedBikeId.ifBlank { bikes.first().optString("id") }).put("label", maintenanceLabel.trim()).put("intervalKm", km).put("intervalDays", days), "Ο έλεγχος προγραμματίστηκε.")
                    }, enabled = !busy && bikes.isNotEmpty()) { Text("Προσθήκη ελέγχου") }
                    maintenance.forEach { item ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${item.optString("label")} · κάθε ${item.optString("interval_km")} km / ${item.optString("interval_days")} ημέρες", color = Color(0xFFB5CDE6), fontSize = 9.sp)
                            TextButton(onClick = { bikeAction("completeMaintenance", JSONObject().put("bikeId", item.optString("bike_id")).put("id", item.optString("id")), "Ο έλεγχος ολοκληρώθηκε.") }) { Text("✓") }
                        }
                    }
                }
            }
            "more" -> {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    listOf("menu" to "Μενού", "newRide" to "Νέα βόλτα", "routes" to "Διαδρομές", "notifications" to "Ειδοποιήσεις", "admin" to "Admin").forEach { (key, label) ->
                        if (key != "admin" || isAdmin || !NativeVoltesRepository.adminToken(context).isNullOrBlank()) TextButton(onClick = { moreTab = key }) { Text(if (moreTab == key) "● $label" else label, fontSize = 9.sp) }
                    }
                }
                when (moreTab) {
                    "menu" -> {
                        Button(onClick = { moreTab = "newRide" }, modifier = Modifier.fillMaxWidth(), enabled = isAdmin) { Text("+ Νέα βόλτα") }
                        Button(onClick = { moreTab = "routes" }, modifier = Modifier.fillMaxWidth()) { Text("Αποθηκευμένες διαδρομές") }
                        Button(onClick = { moreTab = "notifications" }, modifier = Modifier.fillMaxWidth()) { Text("Ειδοποιήσεις και Activity link") }
                        if (!isAdmin) {
                            OutlinedTextField(value = adminPin, onValueChange = { adminPin = it.take(10) }, label = { Text("PIN Admin") }, visualTransformation = PasswordVisualTransformation())
                            Button(onClick = {
                                scope.launch {
                                    busy = true
                                    try { withContext(Dispatchers.IO) { NativeVoltesRepository.adminLogin(context, adminPin) }; refresh(); moreTab = "admin" }
                                    catch (e: Exception) { error = e.message ?: "Η είσοδος Admin απέτυχε." }
                                    finally { busy = false }
                                }
                            }, enabled = !busy && adminPin.isNotBlank()) { Text("Σύνδεση Admin") }
                        }
                        if (isAdmin) Button(onClick = { moreTab = "admin" }, modifier = Modifier.fillMaxWidth()) { Text("Διαχείριση Admin") }
                    }
                    "newRide", "editRide" -> {
                        Text(if (moreTab == "editRide") "Επεξεργασία βόλτας" else "Νέα βόλτα", color = Color.White, fontWeight = FontWeight.Bold)
                        OutlinedTextField(value = createDate, onValueChange = { }, label = { Text("Ημερομηνία") }, readOnly = true)
                        Button(onClick = {
                            val d = runCatching { LocalDate.parse(createDate) }.getOrDefault(LocalDate.now())
                            DatePickerDialog(context, { _, y, m, day -> createDate = LocalDate.of(y, m + 1, day).toString() }, d.year, d.monthValue - 1, d.dayOfMonth).show()
                        }) { Text("Επιλογή ημερομηνίας") }
                        OutlinedTextField(value = createTime, onValueChange = { createTime = it.take(5) }, label = { Text("Ώρα HH:MM") })
                        OutlinedTextField(value = createPlace, onValueChange = { createPlace = it.take(120) }, label = { Text("Σημείο συνάντησης") })
                        OutlinedTextField(value = createTitle, onValueChange = { createTitle = it.take(100) }, label = { Text("Τίτλος (προαιρετικά)") })
                        OutlinedTextField(value = createEstimate, onValueChange = { createEstimate = it.filter { ch -> ch.isDigit() || ch == '.' }.take(8) }, label = { Text("Εκτιμώμενα km") })
                        Row {
                            TextButton(onClick = { createRouteType = "flat" }) { Text(if (createRouteType == "flat") "● Επίπεδη 20" else "Επίπεδη 20") }
                            TextButton(onClick = { createRouteType = "mixed" }) { Text(if (createRouteType == "mixed") "● Μικτή 12" else "Μικτή 12") }
                            TextButton(onClick = { createRouteType = "mountain" }) { Text(if (createRouteType == "mountain") "● Ορεινή 9" else "Ορεινή 9") }
                        }
                        var routeMenu by remember { mutableStateOf(false) }
                        Box {
                            TextButton(onClick = { routeMenu = true }) { Text("Διαδρομή: ${routeTemplates.firstOrNull { it.optString("id") == createTemplate }?.optString("name") ?: "Χωρίς αποθηκευμένη διαδρομή"}") }
                            DropdownMenu(expanded = routeMenu, onDismissRequest = { routeMenu = false }) {
                                DropdownMenuItem(text = { Text("Χωρίς αποθηκευμένη διαδρομή") }, onClick = { createTemplate = ""; routeMenu = false })
                                routeTemplates.forEach { template -> DropdownMenuItem(text = { Text(template.optString("name")) }, onClick = { createTemplate = template.optString("id"); routeMenu = false; if (createTitle.isBlank()) createTitle = template.optString("name"); if (createEstimate.isBlank()) createEstimate = template.optString("estimate") }) }
                            }
                        }
                        val speed = when (createRouteType) { "mixed" -> 12.0; "mountain" -> 9.0; else -> 20.0 }
                        val distance = createEstimate.toDoubleOrNull() ?: 0.0
                        if (distance > 0) Text("Εκτίμηση ${formatRideMinutes(ceil(distance / speed * 60).toInt() + 10)} · ${speed.toInt()} km/h + 10΄ buffer. Πρόσθεσε 15΄ προετοιμασία πριν την αναχώρηση.", color = Color(0xFF91AAC4), fontSize = 10.sp)
                        Button(onClick = {
                            if (!isAdmin || createDate.isBlank() || createTime.isBlank() || createPlace.isBlank()) error = "Συμπλήρωσε τα απαραίτητα στοιχεία."
                            else {
                                val fields = JSONObject().put("date", createDate).put("time", createTime).put("place", createPlace).put("title", createTitle)
                                    .put("routeType", createRouteType).put("estimate", createEstimate.toDoubleOrNull()).put("routeTemplateId", createTemplate)
                                rideAction(if (moreTab == "editRide") "editPlannedRide" else "create", if (moreTab == "editRide") fields.put("id", selectedRideId) else fields, "Η βόλτα αποθηκεύτηκε.")
                                moreTab = "menu"
                            }
                        }, enabled = !busy && isAdmin, modifier = Modifier.fillMaxWidth()) { Text(if (moreTab == "editRide") "Αποθήκευση αλλαγών" else "Δημοσίευση βόλτας") }
                    }
                    "signup" -> {
                        OutlinedTextField(value = signupName, onValueChange = { signupName = it.take(70) }, label = { Text("Όνομα συμμετέχοντα") })
                        Button(onClick = {
                            if (signupName.trim().length < 2) error = "Συμπλήρωσε όνομα."
                            else scope.launch {
                                busy = true
                                try { rideState = withContext(Dispatchers.IO) { NativeVoltesRepository.signup(context, selectedRideId, signupName.trim()) }; status = "Η συμμετοχή δηλώθηκε."; moreTab = "menu" }
                                catch (e: Exception) { error = e.message ?: "Η δήλωση απέτυχε." }
                                finally { busy = false }
                            }
                        }, enabled = !busy) { Text("Δήλωση συμμετοχής") }
                    }
                    "finish" -> {
                        val ride = rides.firstOrNull { it.optString("id") == selectedRideId } ?: JSONObject()
                        Text("Ολοκλήρωση βόλτας · ${ride.optString("title")}", color = Color.White, fontWeight = FontWeight.Bold)
                        OutlinedTextField(value = finishKm, onValueChange = { finishKm = it.filter { ch -> ch.isDigit() || ch == '.' }.take(8) }, label = { Text("Πραγματική απόσταση km") })
                        OutlinedTextField(value = finishSpeed, onValueChange = { finishSpeed = it.filter { ch -> ch.isDigit() || ch == '.' }.take(6) }, label = { Text("Μέση ταχύτητα km/h") })
                        OutlinedTextField(value = finishElevation, onValueChange = { finishElevation = it.filter(Char::isDigit).take(6) }, label = { Text("Υψομετρικά m") })
                        OutlinedTextField(value = finishTime, onValueChange = { finishTime = it.take(6) }, label = { Text("Χρόνος κίνησης H:MM") })
                        OutlinedTextField(value = finishStrava, onValueChange = { finishStrava = it.take(300) }, label = { Text("Σύνδεσμος Strava") })
                        val attendees = (jsonObjects(ride.optJSONArray("signups")).map { it.optString("name") } + riders.map { it.optString("name") }).distinct()
                        Text("Πραγματικοί συμμετέχοντες", color = Color.White, fontWeight = FontWeight.Bold)
                        attendees.forEach { name -> Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(checked = name in finishAttendees, onCheckedChange = { if (it) finishAttendees.add(name) else finishAttendees.remove(name) }); Text(name, color = Color(0xFFB5CDE6), fontSize = 10.sp) } }
                        Text("Ποιος δυσκολεύτηκε να ακολουθήσει; (Admin)", color = Color.White, fontWeight = FontWeight.Bold)
                        attendees.forEach { name -> Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(checked = name in finishSlowed, onCheckedChange = { if (it) finishSlowed.add(name) else finishSlowed.remove(name) }); Text(name, color = Color(0xFFB5CDE6), fontSize = 10.sp) } }
                        Button(onClick = {
                            val km = finishKm.toDoubleOrNull() ?: 0.0
                            val speed = finishSpeed.toDoubleOrNull() ?: 0.0
                            val minutes = parseRideMinutes(finishTime)
                            if (km <= 0 || speed <= 0 || finishElevation.toIntOrNull() == null || minutes <= 0 || finishAttendees.isEmpty()) error = "Συμπλήρωσε όλα τα πραγματικά στοιχεία και συμμετέχοντες."
                            else rideAction("finish", JSONObject().put("id", selectedRideId).put("km", km).put("speed", speed).put("elevationGain", finishElevation.toInt())
                                .put("movingMinutes", minutes).put("strava", finishStrava).put("attendees", JSONArray(finishAttendees.toList()))
                                .put("slowed", JSONArray(finishSlowed.toList())).put("slowdownNotes", ""), "Η βόλτα καταχωρίστηκε στο ιστορικό.")
                        }, enabled = !busy && isAdmin) { Text("Αποθήκευση ιστορικού") }
                    }
                    "routes" -> {
                        Text("Αποθηκευμένες διαδρομές", color = Color.White, fontWeight = FontWeight.Bold)
                        routeTemplates.forEach { template ->
                            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF102743))) {
                                Column(Modifier.padding(9.dp)) {
                                    Text(template.optString("name"), color = Color.White, fontWeight = FontWeight.Bold)
                                    Text(jsonStrings(template.optJSONArray("points")).joinToString(" → "), color = Color(0xFFB5CDE6), fontSize = 10.sp)
                                    Text("${template.optString("estimate")} km · χρήση ${template.optInt("usageCount")}", color = Color(0xFF91AAC4), fontSize = 9.sp)
                                }
                            }
                        }
                    }
                    "notifications" -> {
                        Text("Ειδοποιήσεις και σύνδεση Δραστηριότητας", color = Color.White, fontWeight = FontWeight.Bold)
                        Text(fcmMessage, color = Color(0xFFB5CDE6), fontSize = 10.sp)
                        Button(onClick = { enableNotifications() }, enabled = memberSigned, modifier = Modifier.fillMaxWidth()) { Text("Ενεργοποίηση ειδοποιήσεων FCM") }
                        Button(onClick = {
                            scope.launch {
                                try {
                                    val result = withContext(Dispatchers.IO) { NativeVoltesRepository.fcm(context, "status") }
                                    adminKeepaliveEnabled = result.optBoolean("adminKeepaliveAlerts")
                                    fcmMessage = "Ενεργές: ${result.optBoolean("enabled")} · Admin Keep Alive: ${adminKeepaliveEnabled}"
                                } catch (e: Exception) { error = e.message ?: "Δεν φορτώθηκε η κατάσταση FCM." }
                            }
                        }, enabled = memberSigned) { Text("Έλεγχος κατάστασης ειδοποιήσεων") }
                        Button(onClick = {
                            scope.launch {
                                try {
                                    val result = withContext(Dispatchers.IO) { NativeVoltesRepository.fcm(context, "test") }
                                    fcmMessage = result.optString("message", "Το δοκιμαστικό push στάλθηκε.")
                                } catch (e: Exception) { error = e.message ?: "Δεν στάλθηκε δοκιμαστική ειδοποίηση." }
                            }
                        }, enabled = memberSigned) { Text("Δοκιμή ειδοποίησης") }
                        if (isAdmin) Button(onClick = {
                            val next = !adminKeepaliveEnabled
                            scope.launch {
                                try {
                                    withContext(Dispatchers.IO) { NativeVoltesRepository.fcm(context, "adminAlerts", enabled = next) }
                                    adminKeepaliveEnabled = next
                                    fcmMessage = if (next) "Οι ειδοποιήσεις Admin Keep Alive ενεργοποιήθηκαν." else "Οι ειδοποιήσεις Admin Keep Alive απενεργοποιήθηκαν."
                                } catch (e: Exception) { error = e.message ?: "Δεν ενημερώθηκαν οι ειδοποιήσεις Admin." }
                            }
                        }) { Text(if (adminKeepaliveEnabled) "Απενεργοποίηση Admin Keep Alive" else "Ενεργοποίηση Admin Keep Alive") }
                        Button(onClick = {
                            scope.launch {
                                try { val result = withContext(Dispatchers.IO) { NativeVoltesRepository.fcm(context, "disable") }; adminKeepaliveEnabled = false; fcmMessage = result.optString("message", "Οι ειδοποιήσεις απενεργοποιήθηκαν.") }
                                catch (e: Exception) { error = e.message ?: "Δεν απενεργοποιήθηκαν." }
                            }
                        }, enabled = memberSigned) { Text("Απενεργοποίηση ειδοποιήσεων") }
                        Text("Σύνδεση Activity με Ποδηλασία", color = Color.White, fontWeight = FontWeight.Bold)
                        Text("Κατάσταση: ${linkState.optString("status", "—")}", color = Color(0xFFB5CDE6), fontSize = 10.sp)
                        Button(onClick = {
                            scope.launch {
                                try { val result = withContext(Dispatchers.IO) { NativeVoltesRepository.createActivityPairCode(context) }; pairCode = result.optString("code"); status = "Ο κωδικός δημιουργήθηκε." }
                                catch (e: Exception) { error = e.message ?: "Δεν δημιουργήθηκε κωδικός." }
                            }
                        }, enabled = memberSigned) { Text("Δημιουργία κωδικού σύνδεσης") }
                        if (pairCode.isNotBlank()) Text("Κωδικός: ${pairCode} · Ισχύει για 10 λεπτά", color = Color(0xFF8FC8FF), fontWeight = FontWeight.Bold)
                        Button(onClick = { scope.launch { try { linkState = withContext(Dispatchers.IO) { NativeVoltesRepository.activityLinkStatus(context) } } catch (e: Exception) { error = e.message ?: "Δεν φορτώθηκε." } } }, enabled = memberSigned) { Text("Έλεγχος σύνδεσης") }
                        Button(onClick = { confirm("Ανάκληση Activity link;") { scope.launch { try { linkState = withContext(Dispatchers.IO) { NativeVoltesRepository.revokeActivityLink(context) }; status = "Η σύνδεση ανακλήθηκε." } catch (e: Exception) { error = e.message ?: "Δεν ανακλήθηκε." } } } }, enabled = memberSigned) { Text("Ανάκληση σύνδεσης") }
                        if (isAdmin) {
                            Button(onClick = { backupExportLauncher.launch("voltes-backup.json") }) { Text("Εξαγωγή πλήρους backup") }
                            Button(onClick = { backupImportLauncher.launch("*/*") }) { Text("Επαναφορά backup") }
                            Button(onClick = { scope.launch { try { fcmMessage = withContext(Dispatchers.IO) { NativeVoltesRepository.keepalive(context, "status") }.toString(2) } catch (e: Exception) { error = e.message ?: "Keep Alive." } } }) { Text("Έλεγχος Keep Alive") }
                        }
                    }
                    "admin" -> {
                        if (!isAdmin) {
                            OutlinedTextField(value = adminPin, onValueChange = { adminPin = it.take(10) }, label = { Text("PIN Admin") }, visualTransformation = PasswordVisualTransformation())
                            Button(onClick = { scope.launch { busy = true; try { withContext(Dispatchers.IO) { NativeVoltesRepository.adminLogin(context, adminPin) }; refresh(); moreTab = "admin" } catch (e: Exception) { error = e.message ?: "Η είσοδος απέτυχε." } finally { busy = false } } }, enabled = !busy) { Text("Σύνδεση Admin") }
                        } else {
                            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) { TextButton(onClick = { adminPanel = "overview" }) { Text("Επισκόπηση") }; TextButton(onClick = { adminPanel = "members" }) { Text("Μέλη") }; TextButton(onClick = { adminPanel = "backup" }) { Text("Backup") }; TextButton(onClick = { adminPanel = "routes" }) { Text("Διαδρομές") }; TextButton(onClick = { adminPanel = "stats" }) { Text("Στατιστικά") }; TextButton(onClick = { adminPanel = "history" }) { Text("Παλιά βόλτα") }; TextButton(onClick = { adminPanel = "trash"; loadTrash() }) { Text("Κάδος") }; TextButton(onClick = { adminPanel = "game"; gameAdminTab = "approvals"; loadGameAdminPanel() }) { Text("Παιχνίδι") } }
                            when (adminPanel) {
                                "overview" -> {
                                    Text("${upcomingRides.size} προσεχείς · ${pastRides.size} ολοκληρωμένες · ${riders.size} ποδηλάτες", color = Color(0xFFB5CDE6))
                                    Button(onClick = { refresh() }) { Text("Ανανέωση") }
                                    Button(onClick = { confirm("Αποσύνδεση Admin;") { NativeVoltesRepository.adminLogout(context); refresh() } }) { Text("Αποσύνδεση Admin") }
                                }
                                "members" -> {
                                    val activeIds = jsonStrings(adminAccounts.optJSONArray("activeMemberIds")).toSet()
                                    publicMembers.forEach { account ->
                                        val id = account.optString("id")
                                        val active = id in activeIds
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text("${account.optString("name")} · ${if (active) "Ενεργός" else "Χωρίς κωδικό"}", color = Color(0xFFB5CDE6), fontSize = 10.sp)
                                            if (active) TextButton(onClick = { scope.launch { try {
                                                val result = withContext(Dispatchers.IO) { NativeVoltesRepository.adminIssueReset(context, id) }
                                                status = "Κωδικός επαναφοράς για ${account.optString("name")}: ${result.optString("resetCode")}"
                                            } catch (e: Exception) { error = e.message ?: "Δεν εκδόθηκε κωδικός." } } }) { Text("Reset") }
                                            else TextButton(onClick = { memberTarget = id }) { Text("Αρχικός κωδικός") }
                                        }
                                    }
                                }
                                "backup" -> {
                                    Button(onClick = { backupExportLauncher.launch("voltes-backup.json") }) { Text("Εξαγωγή backup") }
                                    Button(onClick = { backupImportLauncher.launch("*/*") }) { Text("Επαναφορά backup") }
                                }


                                "game" -> {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        TextButton(onClick = { gameAdminTab = "approvals"; refreshGameAdmin() }) { Text("Εγκρίσεις") }
                                        TextButton(onClick = { gameAdminTab = "rates"; refreshGameAdmin() }) { Text("Τιμές") }
                                        TextButton(onClick = { gameAdminTab = "economy" }) { Text("Οικονομία") }
                                        TextButton(onClick = { gameAdminTab = "season"; loadSeasonState() }) { Text("Σεζόν") }
                                    }
                                    when (gameAdminTab) {
                                        "approvals" -> {
                                            Text("Εκκρεμή μέλη", color = Color.White, fontWeight = FontWeight.Bold)
                                            val pendingMembers = jsonObjects(gameAdminState.optJSONArray("pendingMembers"))
                                            if (pendingMembers.isEmpty()) Text("Δεν υπάρχουν αιτήσεις μελών.", color = Color(0xFFB5CDE6), fontSize = 10.sp)
                                            pendingMembers.forEach { person ->
                                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                                    Text(person.optString("name"), color = Color(0xFFB5DFFF), fontSize = 10.sp, modifier = Modifier.weight(1f))
                                                    TextButton(onClick = { gameAdminAction("approve_member", JSONObject().put("target", person.optString("id")), "Το μέλος εγκρίθηκε.") }, enabled = !busy) { Text("Έγκριση") }
                                                }
                                            }
                                            Text("Εκκρεμείς δραστηριότητες", color = Color.White, fontWeight = FontWeight.Bold)
                                            val pendingActivities = jsonObjects(gameAdminState.optJSONArray("pendingActivities"))
                                            if (pendingActivities.isEmpty()) Text("Δεν υπάρχουν δραστηριότητες προς έγκριση.", color = Color(0xFFB5CDE6), fontSize = 10.sp)
                                            pendingActivities.forEach { item ->
                                                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF102743))) {
                                                    Column(Modifier.fillMaxWidth().padding(8.dp)) {
                                                        Text(item.optString("name") + " · " + item.optString("sport") + " · " + item.optString("amount") + " · " + item.optString("day"), color = Color.White, fontSize = 10.sp)
                                                        Text("Ανταμοιβή " + item.optInt("reward") + " νομίσματα", color = Color(0xFF91AAC4), fontSize = 9.sp)
                                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                            TextButton(onClick = { gameAdminAction("approve_activity", JSONObject().put("target", item.optString("id")), "Η δραστηριότητα εγκρίθηκε.") }, enabled = !busy) { Text("Έγκριση") }
                                                            TextButton(onClick = { gameAdminAction("reject_activity", JSONObject().put("target", item.optString("id")), "Η δραστηριότητα απορρίφθηκε.") }, enabled = !busy) { Text("Απόρριψη") }
                                                        }
                                                    }
                                                }
                                            }
                                            Text("Εκκρεμείς ομαδικές δραστηριότητες", color = Color.White, fontWeight = FontWeight.Bold)
                                            val pendingGroups = jsonObjects(gameAdminState.optJSONArray("pendingGroups"))
                                            if (pendingGroups.isEmpty()) Text("Δεν υπάρχουν ομαδικές αιτήσεις.", color = Color(0xFFB5CDE6), fontSize = 10.sp)
                                            pendingGroups.forEach { item ->
                                                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF102743))) {
                                                    Column(Modifier.fillMaxWidth().padding(8.dp)) {
                                                        Text(item.optString("name") + " · " + item.optString("sport") + " · " + item.optString("amount") + " · " + item.optString("day"), color = Color.White, fontSize = 10.sp)
                                                        Text("Επιβεβαιωμένοι: " + item.optInt("people") + " · Αναμένουν: " + item.optInt("waiting"), color = Color(0xFF91AAC4), fontSize = 9.sp)
                                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                            TextButton(onClick = { gameAdminAction("approve_group", JSONObject().put("target", item.optString("id")), "Η ομαδική δραστηριότητα εγκρίθηκε.") }, enabled = !busy && item.optInt("waiting") == 0) { Text("Έγκριση") }
                                                            TextButton(onClick = { gameAdminAction("reject_group", JSONObject().put("target", item.optString("id")), "Η ομαδική δραστηριότητα απορρίφθηκε.") }, enabled = !busy) { Text("Απόρριψη") }
                                                        }
                                                    }
                                                }
                                            }
                                            TextButton(onClick = { refreshGameAdmin() }, enabled = !busy) { Text("Ανανέωση εκκρεμοτήτων") }
                                        }
                                        "rates" -> {
                                            Text("Ανταμοιβές και ημερήσια όρια", color = Color.White, fontWeight = FontWeight.Bold)
                                            jsonObjects(gameAdminState.optJSONArray("rates")).forEach { item ->
                                                val sport = item.optString("sport")
                                                var rateText by remember(sport) { mutableStateOf(item.optInt("rate").toString()) }
                                                var capText by remember(sport) { mutableStateOf(item.optInt("daily_cap").toString()) }
                                                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF102743))) {
                                                    Column(Modifier.fillMaxWidth().padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                        Text(sport.uppercase(), color = Color.White, fontWeight = FontWeight.Bold)
                                                        OutlinedTextField(value = rateText, onValueChange = { rateText = it.filter(Char::isDigit).take(4) }, label = { Text("Ανταμοιβή ανά μονάδα") }, singleLine = true)
                                                        OutlinedTextField(value = capText, onValueChange = { capText = it.filter(Char::isDigit).take(5) }, label = { Text("Ημερήσιο όριο") }, singleLine = true)
                                                        Button(onClick = {
                                                            val rate = rateText.toIntOrNull(); val cap = capText.toIntOrNull()
                                                            if (rate == null || rate !in 1..1000 || cap == null || cap !in 1..100000) error = "Μη έγκυρη ανταμοιβή ή όριο."
                                                            else gameAdminAction("set_rate", JSONObject().put("sport", sport).put("rate", rate).put("cap", cap), "Οι ρυθμίσεις δραστηριότητας αποθηκεύτηκαν.")
                                                        }, enabled = !busy) { Text("Αποθήκευση") }
                                                    }
                                                }
                                            }
                                            Text("Πολλαπλασιαστές ομάδας", color = Color.White, fontWeight = FontWeight.Bold)
                                            jsonObjects(gameAdminState.optJSONArray("multipliers")).forEach { item ->
                                                val people = item.optInt("people")
                                                var multiplier by remember(people) { mutableStateOf(item.optString("multiplier")) }
                                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                                    Text(people.toString() + " άτομα", color = Color(0xFFB5DFFF), modifier = Modifier.weight(1f))
                                                    OutlinedTextField(value = multiplier, onValueChange = { multiplier = it.filter { ch -> ch.isDigit() || ch == '.' }.take(5) }, label = { Text("×") }, modifier = Modifier.weight(1f), singleLine = true)
                                                    TextButton(onClick = {
                                                        val value = multiplier.toDoubleOrNull()
                                                        if (value == null || value !in 1.0..5.0) error = "Μη έγκυρος πολλαπλασιαστής."
                                                        else gameAdminAction("set_multiplier", JSONObject().put("people", people).put("multiplier", value), "Ο πολλαπλασιαστής αποθηκεύτηκε.")
                                                    }, enabled = !busy) { Text("OK") }
                                                }
                                            }
                                            Text("Τιμές καταστήματος", color = Color.White, fontWeight = FontWeight.Bold)
                                            jsonObjects(gameAdminState.optJSONArray("catalog")).forEach { item ->
                                                val id = item.optString("id")
                                                var price by remember(id) { mutableStateOf(item.optInt("price").toString()) }
                                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                                    Text(item.optString("name"), color = Color(0xFFB5DFFF), modifier = Modifier.weight(1f), fontSize = 10.sp)
                                                    OutlinedTextField(value = price, onValueChange = { price = it.filter(Char::isDigit).take(7) }, label = { Text("Νομίσματα") }, modifier = Modifier.weight(1f), singleLine = true)
                                                    TextButton(onClick = {
                                                        val value = price.toIntOrNull()
                                                        if (value == null || value !in 0..1000000) error = "Μη έγκυρη τιμή."
                                                        else gameAdminAction("set_price", JSONObject().put("item", id).put("price", value), "Η τιμή ενημερώθηκε.")
                                                    }, enabled = !busy) { Text("OK") }
                                                }
                                            }
                                        }
                                        "economy" -> {
                                            Text("Οδηγός εξισορρόπησης οικονομίας", color = Color.White, fontWeight = FontWeight.Bold)
                                            OutlinedTextField(value = economyReward, onValueChange = { economyReward = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' }.take(4) }, label = { Text("Πολλαπλασιαστής ανταμοιβής (0.5–3)") }, singleLine = true)
                                            OutlinedTextField(value = economyPace, onValueChange = { economyPace = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' }.take(4) }, label = { Text("Ρυθμός τιμών (1–3)") }, singleLine = true)
                                            Button(onClick = { previewEconomy() }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("Προεπισκόπηση χωρίς αλλαγές") }
                                            if (economyPreview.has("fingerprint")) {
                                                Text("Σύνολο τιμών: " + economyPreview.optLong("old_total") + " → " + economyPreview.optLong("new_total"), color = Color(0xFFB5DFFF), fontSize = 10.sp)
                                                Text("Μέλη δείγματος: " + economyPreview.optInt("sample_members") + " · Διάμεση εβδομαδιαία ανταμοιβή: " + economyPreview.optDouble("median_weekly_earned"), color = Color(0xFF91AAC4), fontSize = 9.sp)
                                                jsonObjects(economyPreview.optJSONArray("rates")).forEach { Text(it.optString("sport") + ": " + it.optInt("old_rate") + " → " + it.optInt("new_rate"), color = Color(0xFFB5CDE6), fontSize = 9.sp) }
                                                Button(onClick = { confirm("Να εφαρμοστεί το οικονομικό πλάνο; Θα αλλάξουν οι ανταμοιβές και οι τιμές καταστήματος.") { applyEconomy() } }, enabled = !busy && !economyPreview.optBoolean("applied"), modifier = Modifier.fillMaxWidth()) { Text("Εφαρμογή πλάνου") }
                                            }
                                        }
                                        "season" -> {
                                            val current = seasonState.optJSONObject("current")
                                            Text("Σεζόν", color = Color.White, fontWeight = FontWeight.Bold)
                                            if (current != null) {
                                                Text("Τρέχουσα: #" + current.optInt("season_no") + " · Έναρξη " + current.optString("started_on"), color = Color(0xFFB5DFFF), fontSize = 10.sp)
                                                Text("Παλαιές εκκρεμότητες: " + seasonState.optInt("pending_old"), color = Color(0xFF91AAC4), fontSize = 9.sp)
                                                Button(onClick = { confirm("Να κλείσει η τρέχουσα σεζόν και να ξεκινήσει η επόμενη;") { startNewSeason() } }, enabled = !busy && seasonState.optInt("pending_old") == 0, modifier = Modifier.fillMaxWidth()) { Text("Έναρξη νέας σεζόν") }
                                            }
                                            jsonObjects(seasonState.optJSONArray("archives")).forEach { item ->
                                                Text("Σεζόν #" + item.optInt("season_no") + " · " + item.optString("started_on") + " – " + item.optString("ended_on"), color = Color(0xFFB5CDE6), fontSize = 9.sp)
                                            }
                                            TextButton(onClick = { loadSeasonState() }, enabled = !busy) { Text("Ανανέωση σεζόν") }
                                        }
                                    }
                                }
                                "stats" -> {
                                    val totalKm = pastRides.sumOf { it.optDouble("km") }
                                    val totalMinutes = pastRides.sumOf { it.optInt("moving_minutes") }
                                    val averageSpeed = if (totalMinutes > 0) totalKm / (totalMinutes / 60.0) else 0.0
                                    Text("Στατιστικά ομάδας", color = Color.White, fontWeight = FontWeight.Bold)
                                    Text("${pastRides.size} ολοκληρωμένες βόλτες · ${String.format(Locale.US, "%.1f", totalKm)} km · ${totalMinutes / 60}ω ${totalMinutes % 60}λ", color = Color(0xFF8FC8FF), fontWeight = FontWeight.Bold)
                                    Text("Σταθμισμένη μέση ταχύτητα: ${String.format(Locale.US, "%.1f", averageSpeed)} km/h", color = Color(0xFFB5CDE6), fontSize = 11.sp)
                                    Text("Ανά ποδηλάτη", color = Color.White, fontWeight = FontWeight.SemiBold)
                                    riders.sortedBy { it.optString("name") }.forEach { rider ->
                                        val name = rider.optString("name")
                                        val ridesForMember = pastRides.filter { name in jsonStrings(it.optJSONArray("attendees")) }
                                        val memberKm = ridesForMember.sumOf { it.optDouble("km") }
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text(name, color = Color(0xFFE7F3FF), fontSize = 10.sp, modifier = Modifier.weight(1f))
                                            Text("${ridesForMember.size} βόλτες · ${String.format(Locale.US, "%.1f", memberKm)} km", color = Color(0xFFB5CDE6), fontSize = 10.sp)
                                        }
                                    }
                                }
                                "history" -> {
                                    Text("Προσθήκη παλιάς βόλτας", color = Color.White, fontWeight = FontWeight.Bold)
                                    OutlinedTextField(value = historyDate, onValueChange = { historyDate = it.take(10) }, label = { Text("Ημερομηνία YYYY-MM-DD") }, modifier = Modifier.fillMaxWidth())
                                    OutlinedTextField(value = historyTime, onValueChange = { historyTime = it.take(5) }, label = { Text("Ώρα HH:MM") }, modifier = Modifier.fillMaxWidth())
                                    OutlinedTextField(value = historyTitle, onValueChange = { historyTitle = it.take(100) }, label = { Text("Τίτλος (προαιρετικός)") }, modifier = Modifier.fillMaxWidth())
                                    OutlinedTextField(value = finishKm, onValueChange = { finishKm = it.filter { ch -> ch.isDigit() || ch == '.' }.take(8) }, label = { Text("Απόσταση km") }, modifier = Modifier.fillMaxWidth())
                                    OutlinedTextField(value = finishSpeed, onValueChange = { finishSpeed = it.filter { ch -> ch.isDigit() || ch == '.' }.take(6) }, label = { Text("Μέση ταχύτητα km/h") }, modifier = Modifier.fillMaxWidth())
                                    OutlinedTextField(value = finishElevation, onValueChange = { finishElevation = it.filter(Char::isDigit).take(6) }, label = { Text("Υψομετρικά m") }, modifier = Modifier.fillMaxWidth())
                                    OutlinedTextField(value = finishTime, onValueChange = { finishTime = it.take(6) }, label = { Text("Χρόνος κίνησης H:MM") }, modifier = Modifier.fillMaxWidth())
                                    OutlinedTextField(value = finishStrava, onValueChange = { finishStrava = it.take(300) }, label = { Text("Σύνδεσμος Strava") }, modifier = Modifier.fillMaxWidth())
                                    Text("Αποθηκευμένη διαδρομή (προαιρετικά)", color = Color.White, fontWeight = FontWeight.SemiBold)
                                    FilterChip(selected = historyRouteTemplateId.isBlank(), onClick = { historyRouteTemplateId = "" }, label = { Text("Χωρίς") })
                                    routeTemplates.forEach { route ->
                                        FilterChip(selected = historyRouteTemplateId == route.optString("id"), onClick = { historyRouteTemplateId = route.optString("id") }, label = { Text(route.optString("name")) })
                                    }
                                    Text("Πραγματικοί συμμετέχοντες", color = Color.White, fontWeight = FontWeight.Bold)
                                    riders.forEach { rider ->
                                        val name = rider.optString("name")
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Checkbox(checked = name in finishAttendees, onCheckedChange = { if (it) finishAttendees.add(name) else finishAttendees.remove(name) })
                                            Text(name, color = Color(0xFFB5CDE6), fontSize = 10.sp)
                                        }
                                    }
                                    Text("Ποιος δυσκολεύτηκε να ακολουθήσει;", color = Color.White, fontWeight = FontWeight.Bold)
                                    finishAttendees.forEach { name ->
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Checkbox(checked = name in finishSlowed, onCheckedChange = { if (it) finishSlowed.add(name) else finishSlowed.remove(name) })
                                            Text(name, color = Color(0xFFB5CDE6), fontSize = 10.sp)
                                        }
                                    }
                                    OutlinedTextField(value = historyNotes, onValueChange = { historyNotes = it.take(2000) }, label = { Text("Ιδιωτική παρατήρηση (προαιρετικά)") }, modifier = Modifier.fillMaxWidth())
                                    Button(onClick = {
                                        val minutes = parseRideMinutes(finishTime)
                                        val km = finishKm.toDoubleOrNull()
                                        val speed = finishSpeed.toDoubleOrNull()
                                        val elevation = finishElevation.toIntOrNull()
                                        val validDate = runCatching { LocalDate.parse(historyDate) }.getOrNull()
                                        val dateValid = validDate != null && validDate >= LocalDate.of(2000, 1, 1) && validDate <= LocalDate.now(ZoneId.of("Europe/Athens")).plusDays(1)
                                        val timeValid = Regex("^(?:[01]\\d|2[0-3]):[0-5]\\d$").matches(historyTime)
                                        val stravaValid = finishStrava.isBlank() || runCatching {
                                            val url = java.net.URI(finishStrava)
                                            url.scheme == "https" && (url.host == "strava.com" || url.host == "www.strava.com") && url.userInfo == null && url.port == -1
                                        }.getOrDefault(false)
                                        if (!dateValid || !timeValid || km == null || km !in 0.1..1000.0 || speed == null || speed !in 1.0..100.0 || elevation == null || elevation !in 0..50000 || minutes !in 1..59999 || finishAttendees.isEmpty() || finishSlowed.any { it !in finishAttendees } || !stravaValid) {
                                            error = "Έλεγξε ημερομηνία, ώρα, στοιχεία διαδρομής, Strava και συμμετέχοντες."
                                        } else {
                                            val fields = JSONObject().put("date", historyDate).put("time", historyTime).put("title", historyTitle)
                                                .put("km", km).put("speed", speed).put("elevationGain", elevation).put("movingMinutes", minutes)
                                                .put("attendees", JSONArray(finishAttendees.toList())).put("slowed", JSONArray(finishSlowed.toList()))
                                                .put("slowdownNotes", historyNotes).put("strava", finishStrava).put("routeTemplateId", historyRouteTemplateId)
                                            rideAction("addHistoricalRide", fields, "Η παλιά βόλτα προστέθηκε.", onSuccess = { finishAttendees.clear(); finishSlowed.clear(); finishKm = ""; finishSpeed = ""; finishElevation = "0"; finishTime = ""; finishStrava = ""; historyTitle = ""; historyNotes = ""; historyRouteTemplateId = "" })
                                        }
                                    }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("Προσθήκη στο ιστορικό") }
                                }
                                "routes" -> {
                                    Text("Αποθηκευμένες διαδρομές", color = Color.White, fontWeight = FontWeight.Bold)
                                    routeTemplates.forEach { route ->
                                        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF102743))) {
                                            Column(Modifier.fillMaxWidth().padding(9.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Text(route.optString("name"), color = Color.White, fontWeight = FontWeight.SemiBold)
                                                Text(jsonStrings(route.optJSONArray("points")).joinToString(" → "), color = Color(0xFFB5CDE6), fontSize = 10.sp)
                                                Text("${route.optString("route_type")} · ${route.optString("estimate")} km", color = Color(0xFF8FC8FF), fontSize = 9.sp)
                                                Row {
                                                    TextButton(onClick = {
                                                        routeEditId = route.optString("id")
                                                        routeName = route.optString("name")
                                                        routePointsText = jsonStrings(route.optJSONArray("points")).joinToString(", ")
                                                        routeType = route.optString("route_type", "flat")
                                                        routeEstimate = route.optString("estimate")
                                                    }) { Text("Επεξεργασία") }
                                                    TextButton(onClick = { createTemplate = route.optString("id"); moreTab = "newRide"; tab = "more" }) { Text("Νέα βόλτα") }
                                                    TextButton(onClick = {
                                                        confirm("Να διαγραφεί η αποθηκευμένη διαδρομή «" + route.optString("name") + "»;") {
                                                            rideAction("deleteRoute", JSONObject().put("id", route.optString("id")), "Η διαδρομή διαγράφηκε.")
                                                        }
                                                    }) { Text("Διαγραφή", color = Color(0xFFFFA8B5)) }
                                                }
                                            }
                                        }
                                    }
                                    Text(if (routeEditId.isBlank()) "Νέα διαδρομή" else "Επεξεργασία διαδρομής", color = Color.White, fontWeight = FontWeight.Bold)
                                    OutlinedTextField(value = routeName, onValueChange = { routeName = it.take(100) }, label = { Text("Όνομα") }, modifier = Modifier.fillMaxWidth())
                                    OutlinedTextField(value = routePointsText, onValueChange = { routePointsText = it.take(500) }, label = { Text("2–6 σημεία, χωρισμένα με κόμμα") }, modifier = Modifier.fillMaxWidth())
                                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                        listOf("flat" to "Επίπεδη", "mixed" to "Μικτή", "mountain" to "Ορεινή").forEach { (value,label) ->
                                            FilterChip(selected = routeType == value, onClick = { routeType = value }, label = { Text(label) })
                                        }
                                    }
                                    OutlinedTextField(value = routeEstimate, onValueChange = { routeEstimate = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' }.take(7) }, label = { Text("Χιλιόμετρα (προαιρετικά)") }, modifier = Modifier.fillMaxWidth())
                                    Button(onClick = {
                                        val points = routePointsText.split(",").map { it.trim() }.filter { it.isNotBlank() }
                                        val estimate = routeEstimate.replace(',', '.').toDoubleOrNull()
                                        if (routeName.trim().length !in 2..100 || points.size !in 2..6 || points.any { it.length !in 2..80 } || (routeEstimate.isNotBlank() && (estimate == null || estimate !in 1.0..1000.0))) {
                                            error = "Έλεγξε όνομα, 2–6 σημεία και χιλιόμετρα."
                                        } else {
                                            val fields = JSONObject().put("name", routeName.trim()).put("points", JSONArray(points)).put("routeType", routeType).put("estimate", estimate ?: JSONObject.NULL)
                                            if (routeEditId.isNotBlank()) fields.put("id", routeEditId)
                                            rideAction(
                                                if (routeEditId.isBlank()) "saveRoute" else "editRoute",
                                                fields,
                                                if (routeEditId.isBlank()) "Η διαδρομή αποθηκεύτηκε." else "Η διαδρομή ενημερώθηκε.",
                                                onSuccess = { routeEditId = ""; routeName = ""; routePointsText = ""; routeType = "flat"; routeEstimate = "" }
                                            )
                                        }
                                    }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text(if (routeEditId.isBlank()) "Αποθήκευση διαδρομής" else "Αποθήκευση αλλαγών") }
                                    if (routeEditId.isNotBlank()) TextButton(onClick = { routeEditId = ""; routeName = ""; routePointsText = ""; routeEstimate = "" }) { Text("Ακύρωση επεξεργασίας") }
                                }

                                "trash" -> {
                                    Text("Τα διαγραμμένα στοιχεία διατηρούνται για 30 ημέρες. Η επαναφορά δεν στέλνει Push.", color = Color(0xFFB5CDE6), fontSize = 10.sp)
                                    Button(onClick = { loadTrash() }, enabled = !busy) { Text("Ανανέωση κάδου") }
                                    if (trashItems.isEmpty() && !busy) Text("Ο κάδος είναι άδειος.", color = Color(0xFFB5CDE6))
                                    trashItems.forEach { item ->
                                        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF102743))) {
                                            Row(Modifier.fillMaxWidth().padding(9.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                                Column(Modifier.weight(1f)) {
                                                    Text(item.optString("label", "Χωρίς τίτλο"), color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 11.sp)
                                                    Text(item.optString("kind") + " · " + item.optString("deleted_at").take(16).replace("T", " "), color = Color(0xFFB5CDE6), fontSize = 9.sp)
                                                }
                                                TextButton(onClick = {
                                                    val id = item.optString("id")
                                                    confirm("Να επαναφερθεί η καταχώριση «${item.optString("label")}»;") {
                                                        scope.launch {
                                                            busy = true
                                                            try {
                                                                withContext(Dispatchers.IO) { NativeVoltesRepository.trashRestore(context, id) }
                                                                rideState = withContext(Dispatchers.IO) { NativeVoltesRepository.state(context) }
                                                                trashItems = withContext(Dispatchers.IO) { jsonObjects(NativeVoltesRepository.trashList(context)) }
                                                                status = "Η καταχώριση επανήλθε."
                                                            } catch (e: Exception) { error = e.message ?: "Αδυναμία επαναφοράς." }
                                                            finally { busy = false }
                                                        }
                                                    }
                                                }) { Text("Επαναφορά") }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showConfirm) AlertDialog(
        onDismissRequest = { showConfirm = false; confirmAction = null },
        title = { Text("Επιβεβαίωση") },
        text = { Text(confirmMessage) },
        confirmButton = { TextButton(onClick = { val run = confirmAction; showConfirm = false; confirmAction = null; run?.invoke() }) { Text("Συνέχεια") } },
        dismissButton = { TextButton(onClick = { showConfirm = false; confirmAction = null }) { Text("Άκυρο") } }
    )
}

@Composable
private fun VoltesAvatar(member: JSONObject) {
    val bitmap = remember(member.optString("avatar_data_url")) {
        runCatching {
            val encoded = member.optString("avatar_data_url").substringAfter("base64,", "")
            if (encoded.isBlank()) null else {
                val bytes = Base64.decode(encoded, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            }
        }.getOrNull()
    }
    if (bitmap != null) Image(bitmap, null, modifier = Modifier.size(58.dp).clip(CircleShape))
    else Box(Modifier.size(58.dp), contentAlignment = Alignment.Center) { Text(member.optString("name").take(1), color = Color(0xFF8FC8B6), fontWeight = FontWeight.Bold) }
}

private fun enableVoltesFcm(context: Context, scope: kotlinx.coroutines.CoroutineScope, onMessage: (String) -> Unit, onError: (String) -> Unit) {
    scope.launch {
        try {
            if (com.google.firebase.FirebaseApp.getApps(context).isEmpty()) error("Δεν υπάρχει google-services.json. Πρόσθεσέ το από το Firebase project πριν ενεργοποιήσεις FCM.")
            val token = withContext(Dispatchers.IO) { com.google.android.gms.tasks.Tasks.await(com.google.firebase.messaging.FirebaseMessaging.getInstance().token) }
            val result = withContext(Dispatchers.IO) { NativeVoltesRepository.fcm(context, "register", token, true) }
            onMessage(result.optString("message", "Οι ειδοποιήσεις ενεργοποιήθηκαν."))
        } catch (e: Exception) { onError(e.message ?: "Δεν ενεργοποιήθηκαν οι ειδοποιήσεις.") }
    }
}

private fun jsonObjects(rows: JSONArray?): List<JSONObject> = buildList {
    if (rows == null) return@buildList
    for (i in 0 until rows.length()) rows.optJSONObject(i)?.let { add(it) }
}

private fun jsonStrings(rows: JSONArray?): List<String> = buildList {
    if (rows == null) return@buildList
    for (i in 0 until rows.length()) add(rows.optString(i))
}

private fun normalizeVoltesSearch(value: String): String =
    java.text.Normalizer.normalize(value.trim(), java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}"), "").lowercase(Locale("el", "GR")).replace('ς', 'σ')

private fun rideDepartureNative(ride: JSONObject): String =
    ride.optString("time").ifBlank { ride.optString("timePeriod").ifBlank { "Ώρα υπό συνεννόηση" } }

private fun formatRideMinutes(minutes: Int): String {
    if (minutes <= 0) return "—"
    val hours = minutes / 60
    val rest = minutes % 60
    return if (hours > 0) "$hours:" + rest.toString().padStart(2, '0') else "$rest΄"
}

private fun parseRideMinutes(value: String): Int {
    val parts = value.trim().split(":")
    if (parts.size != 2) return 0
    val hours = parts[0].toIntOrNull() ?: return 0
    val minutes = parts[1].toIntOrNull() ?: return 0
    if (hours !in 0..999 || minutes !in 0..59) return 0
    return hours * 60 + minutes
}

private fun validVoltesNewPassword(value: String): Boolean =
    (value.length in 4..8 && value.all(Char::isDigit)) || value.length in 5..15

private fun loadRideIntoForm(ride: JSONObject, set: (VoltesRideForm) -> Unit) {
    set(VoltesRideForm(
        ride.optString("date"), ride.optString("time"), ride.optString("place"), ride.optString("title"),
        ride.optString("routeType", "flat"), ride.optString("estimate"), ride.optString("routeTemplateId")
    ))
}
