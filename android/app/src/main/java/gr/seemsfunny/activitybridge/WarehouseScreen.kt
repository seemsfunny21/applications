package gr.seemsfunny.activitybridge

import android.content.Context
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private data class WarehouseTask(
    val category: String,
    val route: String,
    val title: String,
    val maxPeople: Int = 2,
    val minPeople: Int = 1,
    val fixedFirstName: String? = null
)

@Composable
fun WarehouseScreen(context: Context, onBack: () -> Unit, onLogout: () -> Unit) {
    var data by remember { mutableStateOf(NativeWarehouseRepository.load(context)) }
    var tab by rememberSaveable { mutableStateOf("picking") }
    var date by rememberSaveable { mutableStateOf(LocalDate.now(ZoneId.of("Europe/Athens")).toString()) }
    var task by remember { mutableStateOf<WarehouseTask?>(null) }
    var cloudMode by remember { mutableStateOf("local") }
    var cloudMessage by remember { mutableStateOf("Τοπικό ιστορικό · σύνδεση για συγχρονισμό") }
    var cloudAdmin by remember { mutableStateOf(false) }
    var cloudRevision by remember { mutableStateOf(data.optInt("cloudRevision")) }
    var cloudRemote by remember { mutableStateOf<JSONObject?>(null) }
    var cloudBusy by remember { mutableStateOf(false) }
    var pushEnabled by remember { mutableStateOf(false) }
    var pushBusy by remember { mutableStateOf(false) }
    var pushMessage by remember { mutableStateOf("") }
    var pushScheduleEnabled by remember { mutableStateOf(true) }
    var pushScheduleBusy by remember { mutableStateOf(false) }
    var pushScheduleLoaded by remember { mutableStateOf(false) }
    var pushScheduleMessage by remember { mutableStateOf("") }
    val pushScheduleTimes = remember { mutableStateListOf<String>() }
    var rosterBusy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    var planDay by rememberSaveable { mutableStateOf(1) }
    var newRoute by rememberSaveable { mutableStateOf("") }
    var period by rememberSaveable { mutableStateOf("month") }
    var showDone by rememberSaveable { mutableStateOf(false) }
    var importBackupRaw by remember { mutableStateOf<String?>(null) }
    var csvExportRaw by remember { mutableStateOf("") }
    var conflictConfirm by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val exportBackupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        if (uri != null) scope.launch {
            withContext(Dispatchers.IO) {
                context.contentResolver.openOutputStream(uri)?.use { it.write(NativeWarehouseRepository.backup(data).toByteArray(Charsets.UTF_8)) }
            }
            status = "Το backup εξήχθη."
        }
    }
    val exportCsvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri: Uri? ->
        if (uri != null && csvExportRaw.isNotBlank()) scope.launch {
            withContext(Dispatchers.IO) {
                context.contentResolver.openOutputStream(uri)?.use { it.write(csvExportRaw.toByteArray(Charsets.UTF_8)) }
            }
            status = "Το CSV εξήχθη."
        }
    }
    val importBackupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) scope.launch {
            try {
                val raw = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: error("Δεν διαβάστηκε το αρχείο.")
                }
                val imported = NativeWarehouseRepository.importBackup(raw)
                NativeWarehouseRepository.saveSafetyBackup(context, data)
                data = imported
                NativeWarehouseRepository.save(context, data)
                status = "Το backup εισήχθη. Έλεγξε τον συγχρονισμό πριν συνεχίσεις."
                cloudMode = "conflict"
            } catch (e: Exception) { error = e.message ?: "Μη έγκυρο backup." }
        }
    }


    fun loadApothikiPushStatus() {
        scope.launch {
            try {
                val status = withContext(Dispatchers.IO) { NativeVoltesRepository.fcm(context, "status") }
                pushEnabled = status.optBoolean("apothikiEnabled")
            } catch (_: Exception) { pushEnabled = false }
        }
    }

    fun enableApothikiPush() {
        if (pushBusy) return
        if (FirebaseApp.getApps(context).isEmpty()) {
            pushMessage = "Λείπει το Firebase Android configuration για το package gr.seemsfunny.applications."
            return
        }
        pushBusy = true
        FirebaseMessaging.getInstance().token
            .addOnSuccessListener { token ->
                scope.launch {
                    try {
                        withContext(Dispatchers.IO) {
                            NativeVoltesRepository.fcm(context, "register", token)
                            NativeVoltesRepository.fcm(context, "apothikiEnabled", enabled = true)
                        }
                        pushEnabled = true
                        pushMessage = "Ενεργοποιήθηκαν οι ειδοποιήσεις εκκρεμών καταχωρίσεων Αποθήκης."
                    } catch (e: Exception) {
                        pushMessage = e.message ?: "Δεν ενεργοποιήθηκαν οι ειδοποιήσεις."
                    } finally { pushBusy = false }
                }
            }
            .addOnFailureListener { e ->
                pushBusy = false
                pushMessage = e.message ?: "Δεν λήφθηκε Firebase device token."
            }
    }

    val pushPermissionLauncher = rememberLauncherForActivityResult(RequestPermission()) { granted ->
        if (granted) enableApothikiPush() else pushMessage = "Δεν δόθηκε άδεια ειδοποιήσεων Android."
    }

    fun requestApothikiPush() {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            pushPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else enableApothikiPush()
    }

    fun testApothikiPush() {
        if (pushBusy) return
        pushBusy = true
        scope.launch {
            try {
                withContext(Dispatchers.IO) { NativeVoltesRepository.fcm(context, "apothikiTest") }
                pushMessage = "Στάλθηκε δοκιμαστική ειδοποίηση Αποθήκης."
            } catch (e: Exception) {
                pushMessage = e.message ?: "Η δοκιμή ειδοποιήσεων απέτυχε."
            } finally { pushBusy = false }
        }
    }

    fun disableApothikiPush() {
        if (pushBusy) return
        pushBusy = true
        scope.launch {
            try {
                withContext(Dispatchers.IO) { NativeVoltesRepository.fcm(context, "apothikiEnabled", enabled = false) }
                pushEnabled = false
                pushMessage = "Οι ειδοποιήσεις Αποθήκης απενεργοποιήθηκαν."
            } catch (e: Exception) {
                pushMessage = e.message ?: "Δεν απενεργοποιήθηκαν οι ειδοποιήσεις."
            } finally { pushBusy = false }
        }
    }

    fun loadPushSchedule() {
        if (!cloudAdmin || pushScheduleBusy) return
        pushScheduleBusy = true
        scope.launch {
            try {
                val config = withContext(Dispatchers.IO) { NativeWarehouseRepository.pushSettings(context) }
                pushScheduleEnabled = config.optBoolean("enabled")
                pushScheduleTimes.clear()
                val values = config.optJSONArray("times") ?: JSONArray()
                for (i in 0 until values.length()) pushScheduleTimes.add(values.optString(i))
                pushScheduleLoaded = true
                pushScheduleMessage = "Οι ώρες φορτώθηκαν από τον server."
            } catch (e: Exception) {
                pushScheduleMessage = e.message ?: "Δεν φορτώθηκαν οι ώρες ειδοποιήσεων."
            } finally { pushScheduleBusy = false }
        }
    }

    fun savePushSchedule() {
        if (!cloudAdmin || pushScheduleBusy) return
        val valid = Regex("^([01]\\d|2[0-3]):[0-5]\\d$")
        val times = pushScheduleTimes.map { it.trim() }
        if (times.size > 24 || times.any { !valid.matches(it) } || times.distinct().size != times.size) {
            pushScheduleMessage = "Συμπλήρωσε έως 24 διαφορετικές έγκυρες ώρες (HH:mm)."
            return
        }
        pushScheduleBusy = true
        scope.launch {
            try {
                val saved = withContext(Dispatchers.IO) {
                    NativeWarehouseRepository.savePushSettings(context, pushScheduleEnabled, times.sorted())
                }
                pushScheduleEnabled = saved.optBoolean("enabled")
                pushScheduleTimes.clear()
                val values = saved.optJSONArray("times") ?: JSONArray()
                for (i in 0 until values.length()) pushScheduleTimes.add(values.optString(i))
                pushScheduleMessage = "✓ Οι ώρες αποθηκεύτηκαν στον server."
                pushScheduleLoaded = true
            } catch (e: Exception) {
                pushScheduleMessage = e.message ?: "Δεν αποθηκεύτηκαν οι ώρες."
            } finally { pushScheduleBusy = false }
        }
    }

    fun refreshRoster() {
        if (rosterBusy) return
        rosterBusy = true
        scope.launch {
            try {
                val count = withContext(Dispatchers.IO) { NativeWarehouseRepository.refreshRoster(context, data) }
                data = NativeWarehouseRepository.load(context)
                status = "Ενημερώθηκαν $count εργαζόμενοι και οι άδειες."
                error = ""
            } catch (e: Exception) { error = e.message ?: "Δεν ενημερώθηκε το προσωπικό." }
            finally { rosterBusy = false }
        }
    }

    fun refreshCloud(mode: String = "refresh") {
        if (cloudBusy) return
        cloudBusy = true
        cloudMode = "loading"
        cloudMessage = "Έλεγχος κοινού ιστορικού…"
        scope.launch {
            try {
                val remote = withContext(Dispatchers.IO) { NativeWarehouseRepository.readCloud(context) }
                val revision = remote.optInt("revision")
                val snapshot = remote.optJSONObject("snapshot")
                val admin = remote.optBoolean("is_admin")
                cloudAdmin = admin
                cloudRemote = remote
                cloudRevision = revision
                val local = NativeWarehouseRepository.cloudSnapshot(data)
                val baseRevision = data.optInt("cloudRevision")
                if (revision <= 0 || snapshot == null) {
                    if (baseRevision > 0) {
                        cloudMode = "conflict"
                        cloudMessage = "Το κοινό ιστορικό δεν βρέθηκε. Τα τοπικά δεδομένα διατηρήθηκαν."
                    } else {
                        cloudMode = "initial"
                        cloudMessage = if (admin) "Έτοιμο για αρχική μεταφορά από αυτή τη συσκευή." else "Ο Admin πρέπει να μεταφέρει πρώτα το ιστορικό."
                        if (mode == "init" && admin) {
                            NativeWarehouseRepository.saveSafetyBackup(context, data)
                            val result = withContext(Dispatchers.IO) { NativeWarehouseRepository.writeCloud(context, 0, local) }
                            val newRevision = result.optInt("revision")
                            require(result.optBoolean("ok") && newRevision > 0) { "Η αρχική μεταφορά δεν επιβεβαιώθηκε." }
                            NativeWarehouseRepository.setCloudBase(context, data, local, newRevision)
                            cloudRevision = newRevision
                            cloudMode = "synced"
                            cloudMessage = "✓ Κοινό ιστορικό · έκδοση $newRevision"
                        }
                    }
                } else if (baseRevision == 0) {
                    if (!NativeWarehouseRepository.hasLocalWork(data) || NativeWarehouseRepository.sameCloudSnapshot(local, snapshot)) {
                        NativeWarehouseRepository.saveSafetyBackup(context, data)
                        NativeWarehouseRepository.applyCloud(context, data, snapshot, revision)
                        data = NativeWarehouseRepository.load(context)
                        cloudMode = "synced"
                        cloudMessage = "✓ Φορτώθηκε το κοινό ιστορικό · έκδοση $revision"
                    } else {
                        cloudMode = "conflict"
                        cloudMessage = "Υπάρχουν διαφορετικά τοπικά δεδομένα. Δεν αντικαταστάθηκαν."
                    }
                } else if (revision != baseRevision) {
                    if (NativeWarehouseRepository.cloudDirty(data)) {
                        cloudMode = "conflict"
                        cloudMessage = "Ταυτόχρονες αλλαγές. Το τοπικό ιστορικό διατηρήθηκε."
                    } else {
                        NativeWarehouseRepository.saveSafetyBackup(context, data)
                        NativeWarehouseRepository.applyCloud(context, data, snapshot, revision)
                        data = NativeWarehouseRepository.load(context)
                        cloudMode = "synced"
                        cloudMessage = "✓ Ενημερώθηκε το κοινό ιστορικό · έκδοση $revision"
                    }
                } else if (!NativeWarehouseRepository.cloudDirty(data)) {
                    NativeWarehouseRepository.setCloudBase(context, data, snapshot, revision)
                    cloudMode = "synced"
                    cloudMessage = "✓ Κοινό ιστορικό · έκδοση $revision"
                } else {
                    val result = withContext(Dispatchers.IO) { NativeWarehouseRepository.writeCloud(context, revision, local) }
                    val newRevision = result.optInt("revision")
                    require(result.optBoolean("ok") && newRevision > 0) { "Η αποθήκευση δεν επιβεβαιώθηκε." }
                    NativeWarehouseRepository.setCloudBase(context, data, local, newRevision)
                    cloudRevision = newRevision
                    cloudMode = "synced"
                    cloudMessage = "✓ Κοινό ιστορικό · έκδοση $newRevision"
                }
                data = NativeWarehouseRepository.load(context)
                error = ""
            } catch (e: Exception) {
                cloudMode = if (e.message.orEmpty().contains("409") || e.message.orEmpty().contains("Conflict")) "conflict" else "error"
                cloudMessage = "⚠ Τοπικό ιστορικό · ${e.message ?: "Αποτυχία συγχρονισμού"}"
                error = e.message ?: "Δεν έγινε συγχρονισμός."
            } finally { cloudBusy = false }
        }
    }

    fun saveLocal() {
        NativeWarehouseRepository.save(context, data)
        data = JSONObject(data.toString())
        if (cloudMode == "synced") {
            scope.launch {
                delay(700)
                refreshCloud()
            }
        }
    }

    fun adoptRemote() {
        val remote = cloudRemote ?: return
        val snapshot = remote.optJSONObject("snapshot") ?: return
        val revision = remote.optInt("revision")
        scope.launch {
            try {
                NativeWarehouseRepository.saveSafetyBackup(context, data)
                NativeWarehouseRepository.applyCloud(context, data, snapshot, revision)
                data = NativeWarehouseRepository.load(context)
                cloudMode = "synced"
                cloudMessage = "✓ Φορτώθηκε το κοινό ιστορικό · έκδοση $revision"
                error = ""
            } catch (e: Exception) { error = e.message ?: "Δεν φορτώθηκε το κοινό ιστορικό." }
        }
    }

    fun overwriteRemote() {
        val remote = cloudRemote ?: return
        val revision = remote.optInt("revision")
        scope.launch {
            try {
                NativeWarehouseRepository.saveSafetyBackup(context, data)
                val local = NativeWarehouseRepository.cloudSnapshot(data)
                val result = withContext(Dispatchers.IO) { NativeWarehouseRepository.writeCloud(context, revision, local) }
                val next = result.optInt("revision")
                require(result.optBoolean("ok") && next > 0) { "Η αντικατάσταση δεν επιβεβαιώθηκε." }
                NativeWarehouseRepository.setCloudBase(context, data, local, next)
                data = NativeWarehouseRepository.load(context)
                cloudMode = "synced"
                cloudMessage = "✓ Δημοσιεύτηκε η τοπική έκδοση · έκδοση $next"
                error = ""
            } catch (e: Exception) {
                cloudMode = "conflict"
                error = e.message ?: "Δεν αντικαταστάθηκε το κοινό ιστορικό."
            }
        }
    }

    fun dayObject(): JSONObject = NativeWarehouseRepository.getDay(data, date)
    fun routes(): List<String> {
        val arr = dayObject().optJSONArray("routes") ?: JSONArray()
        return buildList { for (i in 0 until arr.length()) add(arr.optString(i)) }
    }
    fun entries(day: JSONObject, category: String, route: String): List<String> {
        val ids = day.optJSONObject("entries")?.optJSONObject(category)?.optJSONArray(route) ?: JSONArray()
        return buildList { for (i in 0 until ids.length()) add(ids.optString(i)) }
    }
    fun isSkipped(day: JSONObject, category: String, route: String) =
        day.optJSONObject("skipped")?.optJSONObject(category)?.optBoolean(route) == true
    fun saveAssignment(ref: WarehouseTask, ids: List<String>) {
        val day = dayObject()
        val entries = day.optJSONObject("entries") ?: JSONObject().also { day.put("entries", it) }
        val byRoute = entries.optJSONObject(ref.category) ?: JSONObject().also { entries.put(ref.category, it) }
        byRoute.put(ref.route, JSONArray(ids.distinct()))
        val skipped = day.optJSONObject("skipped") ?: JSONObject().also { day.put("skipped", it) }
        val bySkipped = skipped.optJSONObject(ref.category) ?: JSONObject().also { skipped.put(ref.category, it) }
        bySkipped.put(ref.route, false)
        val start = day.optJSONObject("taskStartedAt") ?: JSONObject().also { day.put("taskStartedAt", it) }
        val starts = start.optJSONObject(ref.category) ?: JSONObject().also { start.put(ref.category, it) }
        if (!starts.has(ref.route)) starts.put(ref.route, Instant.now().toString())
        saveLocal()
        status = "Η εργασία καταχωρίστηκε."
    }
    fun skipAssignment(ref: WarehouseTask) {
        val day = dayObject()
        val entries = day.optJSONObject("entries") ?: JSONObject().also { day.put("entries", it) }
        val byRoute = entries.optJSONObject(ref.category) ?: JSONObject().also { entries.put(ref.category, it) }
        byRoute.remove(ref.route)
        val skipped = day.optJSONObject("skipped") ?: JSONObject().also { day.put("skipped", it) }
        val bySkipped = skipped.optJSONObject(ref.category) ?: JSONObject().also { skipped.put(ref.category, it) }
        bySkipped.put(ref.route, true)
        saveLocal()
        status = "Η εργασία σημειώθηκε ως μη απαραίτητη."
    }

    LaunchedEffect(Unit) {
        data = NativeWarehouseRepository.load(context)
        refreshRoster()
        while (rosterBusy) delay(100)
        refreshCloud()
        loadApothikiPushStatus()
    }

    LaunchedEffect(tab, cloudAdmin) {
        if (tab == "settings" && cloudAdmin && !pushScheduleLoaded) loadPushSchedule()
    }

    val people = NativeWarehouseRepository.staff(data)
    val today = LocalDate.now(ZoneId.of("Europe/Athens")).toString()
    val currentDay = dayObject()
    val routeList = routes()
    val weekday = runCatching { LocalDate.parse(date).dayOfWeek.value }.getOrDefault(6)
    val jobs = buildList {
        if (weekday in 1..5) {
            add(WarehouseTask("orders", "@job", "Παραγγελίες", 2))
            add(WarehouseTask("receiving", "@job", "Παραλαβή", 1, 1, "Θωμάς"))
            if (weekday <= 4) add(WarehouseTask("creta", "@job", "Creta Farm", 1, 1, "Νίκος"))
            if (weekday == 3) add(WarehouseTask("ioniki", "@job", "Ιονική", 2))
        }
    }
    val routeTasks = routeList.flatMap { route ->
        listOf(
            WarehouseTask("freezer", route, "Κατάψυξη · $route"),
            WarehouseTask("other", route, "Άλλοι χώροι · $route"),
            WarehouseTask("dry", route, "Ξηρό · $route"),
            WarehouseTask("chill", route, "Συντήρηση · $route")
        )
    }
    val putawayNames = (NativeWarehouseRepository.putawayDefaults + run {
        val found = mutableListOf<String>()
        val days = data.optJSONObject("days") ?: JSONObject()
        val dayKeys = days.keys()
        while (dayKeys.hasNext()) {
            val d = days.optJSONObject(dayKeys.next()) ?: continue
            val byRoute = d.optJSONObject("entries")?.optJSONObject("putaway") ?: continue
            val routeKeys = byRoute.keys()
            while (routeKeys.hasNext()) {
                val key = routeKeys.next()
                if (key.startsWith("@put:")) found += key.removePrefix("@put:")
            }
        }
        found
    }).distinct()
    val putawayTasks = putawayNames.map { WarehouseTask("putaway", "@put:$it", "Τακτοποίηση · $it", 2, 1, "Θωμάς") }

    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("‹ Εφαρμογές") }
            Text("Αποθήκη", color = Color(0xFFF2F8FF), fontSize = 21.sp, fontWeight = FontWeight.Bold)
            Row {
                TextButton(onClick = { refreshRoster(); refreshCloud() }, enabled = !rosterBusy && !cloudBusy) { Text("↻") }
                TextButton(onClick = onLogout) { Text("Έξοδος") }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf("picking" to "Μάζεμα", "history" to "Ιστορικό", "stats" to "Στατιστικά", "settings" to "Ρυθμίσεις").forEach { (key, label) ->
                TextButton(onClick = { tab = key }) { Text(if (tab == key) "● $label" else label, color = if (tab == key) Color(0xFF8FC8FF) else Color(0xFFB5CDE6), fontSize = 10.sp) }
            }
        }
        if (error.isNotBlank()) Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF4A2935))) {
            Text(error, modifier = Modifier.padding(10.dp), color = Color(0xFFFFD6DE), fontSize = 11.sp)
        }
        if (status.isNotBlank()) Text(status, color = Color(0xFF91AAC4), fontSize = 10.sp)

        when (tab) {
            "picking" -> {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { date = runCatching { LocalDate.parse(date).minusDays(1).toString() }.getOrDefault(today) }) { Text("‹") }
                    Text(date, color = Color.White, fontWeight = FontWeight.Bold)
                    TextButton(onClick = { date = runCatching { LocalDate.parse(date).plusDays(1).toString() }.getOrDefault(today) }, enabled = date < today) { Text("›") }
                }
                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF173B61))) {
                    Column(Modifier.fillMaxWidth().padding(11.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text("Πρόγραμμα ημέρας", color = Color.White, fontWeight = FontWeight.Bold)
                        Text("${routeList.size} δρομολόγια · ${routeTasks.count { entries(currentDay, it.category, it.route).isNotEmpty() }} καταχωρίσεις", color = Color(0xFFB5DFFF), fontSize = 10.sp)
                    }
                }
                Text("Δρομολόγια", color = Color(0xFFE7F3FF), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                routeList.forEach { route ->
                    val started = currentDay.optJSONObject("startedAt")?.optString(route).orEmpty()
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF102743))) {
                        Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("Δρομολόγιο $route", color = Color.White, fontWeight = FontWeight.Bold)
                                if (started.isNotBlank()) Text("Έναρξη ${warehouseClock(started)}", color = Color(0xFF8FC8FF), fontSize = 9.sp)
                            }
                            if (started.isBlank()) TextButton(onClick = {
                                val starts = currentDay.optJSONObject("startedAt") ?: JSONObject().also { currentDay.put("startedAt", it) }
                                starts.put(route, Instant.now().toString())
                                saveLocal()
                            }) { Text("▶ Έναρξη μαζέματος") }
                            routeTasks.filter { it.route == route }.forEach { ref ->
                                val ids = entries(currentDay, ref.category, ref.route)
                                val skipped = isSkipped(currentDay, ref.category, ref.route)
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(ref.title, color = Color(0xFFE7F3FF), fontSize = 11.sp)
                                        Text(when { ids.isNotEmpty() -> ids.joinToString(", ") { id -> people.firstOrNull { it.optString("id") == id }?.optString("name") ?: "Παλαιά εγγραφή" }; skipped -> "Δεν χρειάστηκε"; else -> "Εκκρεμεί" },
                                            color = if (ids.isNotEmpty()) Color(0xFF8FD9B6) else Color(0xFF91AAC4), fontSize = 9.sp)
                                    }
                                    TextButton(onClick = { task = ref }) { Text(if (ids.isNotEmpty() || skipped) "Διόρθωση" else "Καταχώριση") }
                                }
                            }
                        }
                    }
                }
                Text("Πόστα ημέρας", color = Color(0xFFE7F3FF), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                (jobs + putawayTasks).forEach { ref ->
                    val ids = entries(currentDay, ref.category, ref.route)
                    val skipped = isSkipped(currentDay, ref.category, ref.route)
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF102743))) {
                        Row(Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(ref.title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                Text(when { ids.isNotEmpty() -> ids.joinToString(", ") { id -> people.firstOrNull { it.optString("id") == id }?.optString("name") ?: "Παλαιά εγγραφή" }; skipped -> "Δεν χρειάστηκε"; else -> "Εκκρεμεί" }, color = Color(0xFF91AAC4), fontSize = 9.sp)
                            }
                            TextButton(onClick = { task = ref }) { Text(if (ids.isNotEmpty() || skipped) "Διόρθωση" else "Καταχώριση") }
                        }
                    }
                }
                Button(onClick = { tab = "history" }, modifier = Modifier.fillMaxWidth()) { Text("Ιστορικό ημέρας") }
            }
            "history" -> {
                Text("Ιστορικό", color = Color(0xFFE7F3FF), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                val days = data.optJSONObject("days") ?: JSONObject()
                val keys = days.keys().asSequence().toList().sortedDescending().take(60)
                keys.forEach { dayKey ->
                    val day = days.optJSONObject(dayKey) ?: return@forEach
                    val count = countEntries(day)
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF102743))) {
                        Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(dayKey, color = Color.White, fontWeight = FontWeight.Bold)
                                Text("$count εργασίες", color = Color(0xFF8FC8FF), fontSize = 10.sp)
                            }
                            (jsonStrings(day.optJSONArray("routes")).flatMap { route -> listOf("freezer" to "Κατάψυξη", "other" to "Άλλοι χώροι", "dry" to "Ξηρό", "chill" to "Συντήρηση").map { (category, title) -> WarehouseTask(category, route, "$title · $route") } } + jobsForDate(dayKey) + putawayTasks).forEach { ref ->
                                val assigned = entries(day, ref.category, ref.route)
                                val skipped = isSkipped(day, ref.category, ref.route)
                                if (assigned.isNotEmpty() || skipped) {
                                    Text("${ref.title}: ${if (skipped) "Δεν χρειάστηκε" else assigned.joinToString(", ") { id -> people.firstOrNull { it.optString("id") == id }?.optString("name") ?: "Παλαιά εγγραφή" }}",
                                        color = Color(0xFFB5CDE6), fontSize = 10.sp)
                                }
                            }
                            TextButton(onClick = { date = dayKey; tab = "picking" }) { Text("Άνοιγμα ημέρας") }
                        }
                    }
                }
            }
            "stats" -> {
                Text("Στατιστικά προσωπικού", color = Color(0xFFE7F3FF), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("week" to "Εβδομάδα", "month" to "Μήνας", "year" to "Έτος", "all" to "Όλα").forEach { (key, label) ->
                        TextButton(onClick = { period = key }) { Text(if (period == key) "● $label" else label, fontSize = 10.sp) }
                    }
                }
                val from = when (period) {
                    "week" -> LocalDate.now(ZoneId.of("Europe/Athens")).minusDays((LocalDate.now(ZoneId.of("Europe/Athens")).dayOfWeek.value - 1).toLong())
                    "month" -> LocalDate.now(ZoneId.of("Europe/Athens")).withDayOfMonth(1)
                    "year" -> LocalDate.now(ZoneId.of("Europe/Athens")).withDayOfYear(1)
                    else -> LocalDate.of(2000, 1, 1)
                }.toString()
                val to = LocalDate.now(ZoneId.of("Europe/Athens")).toString()
                val days = data.optJSONObject("days") ?: JSONObject()
                val counts = people.associate { it.optString("id") to mutableMapOf<String, Int>() }
                val keys = days.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    if (key < from || key > to) continue
                    val day = days.optJSONObject(key) ?: continue
                    val all = day.optJSONObject("entries") ?: continue
                    val catKeys = all.keys()
                    while (catKeys.hasNext()) {
                        val cat = catKeys.next()
                        val byRoute = all.optJSONObject(cat) ?: continue
                        val routeKeys = byRoute.keys()
                        while (routeKeys.hasNext()) {
                            val ids = byRoute.optJSONArray(routeKeys.next()) ?: continue
                            for (i in 0 until ids.length()) counts[ids.optString(i)]?.let { it[cat] = (it[cat] ?: 0) + 1 }
                        }
                    }
                }
                counts.forEach { (id, values) ->
                    val total = values.values.sum()
                    if (total > 0) {
                        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF102743))) {
                            Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(people.firstOrNull { it.optString("id") == id }?.optString("name") ?: id, color = Color.White, fontWeight = FontWeight.Bold)
                                Text("${total} συμμετοχές · ${values.entries.sortedByDescending { it.value }.take(4).joinToString(" · ") { "${it.key}: ${it.value}" }}",
                                    color = Color(0xFFB5CDE6), fontSize = 10.sp)
                            }
                        }
                    }
                }

                val startRows = mutableListOf<List<String>>()
                val startKeys = days.keys()
                while (startKeys.hasNext()) {
                    val dayKey = startKeys.next()
                    if (dayKey < from || dayKey > to) continue
                    val day = days.optJSONObject(dayKey) ?: continue
                    val started = day.optJSONObject("taskStartedAt") ?: continue
                    val categories = started.keys()
                    while (categories.hasNext()) {
                        val category = categories.next()
                        val routes = started.optJSONObject(category) ?: continue
                        val routeKeys = routes.keys()
                        while (routeKeys.hasNext()) {
                            val route = routeKeys.next()
                            val timestamp = routes.optString(route)
                            if (timestamp.isNotBlank()) startRows.add(listOf(dayKey, category, route, warehouseClock(timestamp)))
                        }
                    }
                }
                Text("Ώρες πρώτης έναρξης ανά εργασία", color = Color.White, fontWeight = FontWeight.Bold)
                if (startRows.isEmpty()) Text("Δεν υπάρχουν καταγεγραμμένες ώρες για την περίοδο.", color = Color(0xFFB5CDE6), fontSize = 10.sp)
                startRows.sortedByDescending { it[0] }.take(100).forEach { row ->
                    Text(row.joinToString(" · "), color = Color(0xFFB5CDE6), fontSize = 10.sp)
                }
                Button(onClick = {
                    val rows = mutableListOf(listOf("Ημερομηνία", "Κατηγορία", "Δρομολόγιο", "Έναρξη"))
                    rows.addAll(startRows.sortedBy { it[0] })
                    csvExportRaw = ("\uFEFF" + rows.joinToString("\r\n") { row -> row.joinToString(";") { csvField(it) } })
                    exportCsvLauncher.launch("apothiki-start-times-$from-$to.csv")
                }, enabled = startRows.isNotEmpty(), modifier = Modifier.fillMaxWidth()) { Text("Εξαγωγή CSV περιόδου") }
            }
            "settings" -> {
                Text("Ρυθμίσεις Αποθήκης", color = Color(0xFFE7F3FF), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                NativeModulePushCard(
                    title = "🔔 Native ειδοποιήσεις Αποθήκης",
                    enabled = pushEnabled,
                    busy = pushBusy,
                    message = pushMessage,
                    prerequisite = "Απαιτείται Firebase Android configuration και ενεργή εγκεκριμένη σύνδεση εργασίας. Οι ώρες αποστολής εξακολουθούν να ορίζονται από τον Admin.",
                    onEnable = { requestApothikiPush() },
                    onTest = { testApothikiPush() },
                    onDisable = { disableApothikiPush() }
                )
                if (cloudAdmin) {
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF102743))) {
                        Column(Modifier.fillMaxWidth().padding(11.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            Text("Πρόγραμμα ειδοποιήσεων", color = Color.White, fontWeight = FontWeight.Bold)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = pushScheduleEnabled, onCheckedChange = { pushScheduleEnabled = it })
                                Text("Ενεργές προγραμματισμένες ειδοποιήσεις", color = Color(0xFFB5DFFF), fontSize = 10.sp)
                            }
                            if (pushScheduleTimes.isEmpty()) Text("Δεν έχουν οριστεί ώρες.", color = Color(0xFFB5CDE6), fontSize = 10.sp)
                            pushScheduleTimes.forEachIndexed { index, value ->
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    OutlinedTextField(
                                        value = value,
                                        onValueChange = { pushScheduleTimes[index] = it.take(5) },
                                        label = { Text("Ώρα " + (index + 1)) },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(onClick = { pushScheduleTimes.removeAt(index) }, enabled = !pushScheduleBusy) { Text("Διαγραφή") }
                                }
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Button(onClick = { if (pushScheduleTimes.size < 24) pushScheduleTimes.add("16:00") }, enabled = !pushScheduleBusy && pushScheduleTimes.size < 24, modifier = Modifier.weight(1f)) { Text("+ Ώρα") }
                                Button(onClick = { loadPushSchedule() }, enabled = !pushScheduleBusy, modifier = Modifier.weight(1f)) { Text("Ανανέωση") }
                            }
                            Button(onClick = { savePushSchedule() }, enabled = !pushScheduleBusy && pushScheduleLoaded, modifier = Modifier.fillMaxWidth()) { Text(if (pushScheduleBusy) "Αποθήκευση…" else "Αποθήκευση προγράμματος") }
                            if (pushScheduleMessage.isNotBlank()) Text(pushScheduleMessage, color = Color(0xFFB5CDE6), fontSize = 10.sp)
                            Text("Δευτέρα–Παρασκευή, ώρα Ελλάδας. Αποστέλλεται μόνο όταν υπάρχουν εκκρεμείς καταχωρίσεις.", color = Color(0xFF91AAC4), fontSize = 9.sp)
                        }
                    }
                } else {
                    Text("Οι ώρες και η συχνότητα ειδοποιήσεων ορίζονται από τον Admin.", color = Color(0xFF91AAC4), fontSize = 10.sp)
                }
                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF102743))) {
                    Column(Modifier.fillMaxWidth().padding(11.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Εποχή", color = Color.White, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Button(onClick = { data.put("season", "winter"); saveLocal() }) { Text(if (data.optString("season") == "winter") "✓ Χειμώνας" else "Χειμώνας") }
                            Button(onClick = { data.put("season", "summer"); saveLocal() }) { Text(if (data.optString("season") == "summer") "✓ Καλοκαίρι" else "Καλοκαίρι") }
                        }
                    }
                }
                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF102743))) {
                    Column(Modifier.fillMaxWidth().padding(11.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Text("Εβδομαδιαία δρομολόγια", color = Color.White, fontWeight = FontWeight.Bold)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            (1..5).forEach { day ->
                                TextButton(onClick = { planDay = day }) { Text(if (planDay == day) "● ${day}" else day.toString()) }
                            }
                        }
                        val storedPlan = NativeWarehouseRepository.weeklyAt(data, today).optJSONArray(planDay.toString()) ?: JSONArray()
                        val plan = if (storedPlan.length() == 0) JSONArray().apply { NativeWarehouseRepository.baseRoutes.forEach { put(JSONObject().put("name", it).put("enabled", true)) } } else storedPlan
                        for (i in 0 until plan.length()) {
                            val row = plan.optJSONObject(i) ?: continue
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(row.optString("name"), color = Color.White, fontSize = 11.sp)
                                Checkbox(checked = row.optBoolean("enabled"), onCheckedChange = { enabled ->
                                    val updated = JSONArray()
                                    for (j in 0 until plan.length()) {
                                        val r = plan.optJSONObject(j) ?: continue
                                        updated.put(JSONObject(r.toString()).put("enabled", if (j == i) enabled else r.optBoolean("enabled")))
                                    }
                                    val week = NativeWarehouseRepository.weeklyAt(data, today)
                                    week.put(planDay.toString(), updated)
                                    val history = data.optJSONArray("weeklyHistory") ?: JSONArray()
                                    history.put(JSONObject().put("from", today).put("week", week))
                                    data.put("weeklyHistory", history)
                                    saveLocal()
                                })
                            }
                        }
                        OutlinedTextField(value = newRoute, onValueChange = { newRoute = it.take(80) }, label = { Text("Νέο δρομολόγιο") }, singleLine = true)
                        Button(onClick = {
                            val name = newRoute.trim()
                            if (name.isNotBlank() && plan.toString().contains(name).not()) {
                                val updated = JSONArray(plan.toString()).put(JSONObject().put("name", name).put("enabled", true))
                                val week = NativeWarehouseRepository.weeklyAt(data, today)
                                week.put(planDay.toString(), updated)
                                val history = data.optJSONArray("weeklyHistory") ?: JSONArray()
                                history.put(JSONObject().put("from", today).put("week", week))
                                data.put("weeklyHistory", history)
                                newRoute = ""
                                saveLocal()
                            } else error = "Το όνομα υπάρχει ήδη ή είναι κενό."
                        }) { Text("+ Προσθήκη") }
                    }
                }
                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF102743))) {
                    Column(Modifier.fillMaxWidth().padding(11.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Προσωπικό και άδειες", color = Color.White, fontWeight = FontWeight.Bold)
                        Text("${people.count { it.optBoolean("active") }} ενεργοί εργαζόμενοι · τελευταία ενημέρωση ${data.optString("staffSyncedAt").take(16).ifBlank { "—" }}",
                            color = Color(0xFFB5CDE6), fontSize = 10.sp)
                        Button(onClick = { refreshRoster() }, enabled = !rosterBusy, modifier = Modifier.fillMaxWidth()) { Text(if (rosterBusy) "Ενημέρωση…" else "Ανανέωση μητρώου") }
                    }
                }
                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF102743))) {
                    Column(Modifier.fillMaxWidth().padding(11.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Κοινό ιστορικό", color = Color.White, fontWeight = FontWeight.Bold)
                        Text(cloudMessage, color = Color(0xFFB5CDE6), fontSize = 10.sp)
                        Button(onClick = { refreshCloud() }, enabled = !cloudBusy, modifier = Modifier.fillMaxWidth()) { Text(if (cloudBusy) "Έλεγχος…" else "Έλεγχος / συγχρονισμός") }
                        if (cloudMode == "initial" && cloudAdmin) Button(onClick = { refreshCloud("init") }, enabled = !cloudBusy, modifier = Modifier.fillMaxWidth()) { Text("Αρχική μεταφορά στο Supabase") }
                        if (cloudMode == "conflict") {
                            Button(onClick = { adoptRemote() }, enabled = cloudRemote?.optJSONObject("snapshot") != null, modifier = Modifier.fillMaxWidth()) { Text("Φόρτωση κοινής έκδοσης") }
                            Button(onClick = { conflictConfirm = true }, enabled = cloudAdmin, modifier = Modifier.fillMaxWidth()) { Text("Δημοσίευση τοπικής έκδοσης") }
                        }
                    }
                }
                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF102743))) {
                    Column(Modifier.fillMaxWidth().padding(11.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Αντίγραφο ασφαλείας", color = Color.White, fontWeight = FontWeight.Bold)
                        Button(onClick = { exportBackupLauncher.launch("apothiki-backup.json") }, modifier = Modifier.fillMaxWidth()) { Text("Λήψη πλήρους backup JSON") }
                        Button(onClick = { importBackupLauncher.launch("*/*") }, modifier = Modifier.fillMaxWidth()) { Text("Εισαγωγή backup JSON") }
                    }
                }
            }
        }
    }

    if (task != null) {
        WarehouseTaskDialog(
            ref = task!!,
            staff = people,
            data = data,
            date = date,
            currentIds = entries(currentDay, task!!.category, task!!.route),
            onDismiss = { task = null },
            onSave = { ids ->
                saveAssignment(task!!, ids)
                task = null
            },
            onSkip = {
                skipAssignment(task!!)
                task = null
            }
        )
    }



    if (conflictConfirm) {
        AlertDialog(
            onDismissRequest = { conflictConfirm = false },
            title = { Text("Δημοσίευση τοπικού ιστορικού;") },
            text = { Text("Η τοπική έκδοση θα αντικαταστήσει την κοινή. Θα κρατηθεί backup της προηγούμενης τοπικής κατάστασης. Συνέχισε μόνο αν είσαι βέβαιος.") },
            confirmButton = { TextButton(onClick = { conflictConfirm = false; overwriteRemote() }) { Text("Δημοσίευση") } },
            dismissButton = { TextButton(onClick = { conflictConfirm = false }) { Text("Άκυρο") } }
        )
    }
}

@Composable
private fun WarehouseTaskDialog(
    ref: WarehouseTask,
    staff: List<JSONObject>,
    data: JSONObject,
    date: String,
    currentIds: List<String>,
    onDismiss: () -> Unit,
    onSave: (List<String>) -> Unit,
    onSkip: () -> Unit
) {
    var search by remember { mutableStateOf("") }
    val fixed = ref.fixedFirstName?.let { first ->
        staff.filter { it.optString("name").trim().split(" ").firstOrNull().equals(first, true) && NativeWarehouseRepository.canSelect(data, it.optString("id"), date) }
    }?.singleOrNull()
    val selected = remember(ref.category, ref.route) {
        mutableStateListOf<String>().apply { addAll(currentIds.ifEmpty { fixed?.let { listOf(it.optString("id")) }.orEmpty() }) }
    }
    val available = staff.filter { person ->
        val id = person.optString("id")
        val name = person.optString("name")
        (NativeWarehouseRepository.canSelect(data, id, date) || id in selected) &&
            normalizeWarehouseSearch(name).contains(normalizeWarehouseSearch(search))
    }.sortedBy { it.optString("name") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(ref.title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text("Επίλεξε ${ref.minPeople}–${ref.maxPeople} άτομα. Οι άδειες και οι ανενεργοί εργαζόμενοι δεν είναι διαθέσιμοι.", color = Color(0xFFB5CDE6), fontSize = 10.sp)
                OutlinedTextField(value = search, onValueChange = { search = it }, label = { Text("Αναζήτηση") }, singleLine = true)
                available.forEach { person ->
                    val id = person.optString("id")
                    val checked = id in selected
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = checked, onCheckedChange = { value ->
                            if (value && selected.size < ref.maxPeople) selected.add(id)
                            if (!value) selected.remove(id)
                        }, enabled = checked || selected.size < ref.maxPeople)
                        Text(person.optString("name"), color = Color.White, fontSize = 11.sp)
                    }
                }
                if (available.isEmpty()) Text("Δεν υπάρχουν διαθέσιμα ονόματα.", color = Color(0xFFFFD28A), fontSize = 10.sp)
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(selected.toList()) }, enabled = selected.size in ref.minPeople..ref.maxPeople) { Text("Αποθήκευση") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onSkip) { Text("Δεν χρειάστηκε") }
                TextButton(onClick = onDismiss) { Text("Άκυρο") }
            }
        }
    )
}

private fun jsonStrings(array: JSONArray?): List<String> = buildList {
    if (array == null) return@buildList
    for (i in 0 until array.length()) add(array.optString(i))
}

private fun countEntries(day: JSONObject): Int {
    val entries = day.optJSONObject("entries") ?: return 0
    var count = 0
    val cats = entries.keys()
    while (cats.hasNext()) {
        val routes = entries.optJSONObject(cats.next()) ?: continue
        val keys = routes.keys()
        while (keys.hasNext()) if ((routes.optJSONArray(keys.next())?.length() ?: 0) > 0) count++
    }
    return count
}

private fun jobsForDate(date: String): List<WarehouseTask> {
    val weekday = runCatching { LocalDate.parse(date).dayOfWeek.value }.getOrDefault(6)
    if (weekday !in 1..5) return emptyList()
    return buildList {
        add(WarehouseTask("orders", "@job", "Παραγγελίες", 2))
        add(WarehouseTask("receiving", "@job", "Παραλαβή", 1, 1, "Θωμάς"))
        if (weekday <= 4) add(WarehouseTask("creta", "@job", "Creta Farm", 1, 1, "Νίκος"))
        if (weekday == 3) add(WarehouseTask("ioniki", "@job", "Ιονική", 2))
    }
}

private fun csvField(value: String): String = "\"" + value.replace("\"", "\"\"") + "\""

private fun warehouseClock(iso: String): String = runCatching {
    Instant.parse(iso).atZone(ZoneId.of("Europe/Athens")).format(DateTimeFormatter.ofPattern("HH:mm"))
}.getOrDefault("—")

private fun normalizeWarehouseSearch(value: String): String =
    java.text.Normalizer.normalize(value.trim(), java.text.Normalizer.Form.NFD)
        .replace(Regex("\\\\p{M}"), "").lowercase(Locale("el", "GR")).replace('ς', 'σ')
