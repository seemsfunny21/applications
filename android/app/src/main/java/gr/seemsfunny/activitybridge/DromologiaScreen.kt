package gr.seemsfunny.activitybridge

import android.app.DatePickerDialog
import android.content.Context
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun DromologiaScreen(context: Context, onBack: () -> Unit, onLogout: () -> Unit) {
    var state by remember { mutableStateOf<DromologiaState?>(null) }
    val history = remember { mutableStateListOf<DromologiaRun>() }
    val auditRows = remember { mutableStateListOf<DromologiaAuditEntry>() }
    var isAdmin by remember { mutableStateOf(false) }
    var tab by rememberSaveable { mutableStateOf("today") }
    var loading by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var auditBusy by remember { mutableStateOf(false) }
    var auditHasMore by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    var fromDate by rememberSaveable { mutableStateOf(LocalDate.now().minusDays(30).toString()) }
    var toDate by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    var correctRun by remember { mutableStateOf<DromologiaRun?>(null) }
    var removeRun by remember { mutableStateOf<DromologiaRun?>(null) }
    var editDriver by remember { mutableStateOf("") }
    var editDeparture by remember { mutableStateOf("") }
    var editArrival by remember { mutableStateOf("") }
    var editReason by remember { mutableStateOf("") }
    var removeReason by remember { mutableStateOf("") }
    var pushEnabled by remember { mutableStateOf(false) }
    var pushBusy by remember { mutableStateOf(false) }
    var pushMessage by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    fun refresh() {
        if (loading) return
        loading = true
        scope.launch {
            try {
                val fresh = withContext(Dispatchers.IO) { NativeDromologiaRepository.state() }
                state = fresh
                val access = runCatching { withContext(Dispatchers.IO) { NativeAuthRepository.workAccess(context) } }.getOrNull()
                isAdmin = access?.optBoolean("is_admin") == true
                status = "Ενημερώθηκε ${fresh.todayDate}."
                error = ""
            } catch (e: Exception) { error = e.message ?: "Δεν ήταν δυνατή η φόρτωση δρομολογίων." }
            finally { loading = false }
        }
    }

    fun loadHistory() {
        if (busy) return
        busy = true
        scope.launch {
            try {
                val rows = withContext(Dispatchers.IO) { NativeDromologiaRepository.history(fromDate, toDate) }
                history.clear()
                history.addAll(rows)
                error = ""
            } catch (e: Exception) { error = e.message ?: "Δεν ήταν δυνατή η φόρτωση ιστορικού." }
            finally { busy = false }
        }
    }

    fun loadAudit(reset: Boolean = true) {
        if (!isAdmin || auditBusy) return
        auditBusy = true
        scope.launch {
            try {
                val offset = if (reset) 0 else auditRows.size
                val rows = withContext(Dispatchers.IO) { NativeDromologiaRepository.adminAudit(context, offset) }
                if (reset) auditRows.clear()
                auditRows.addAll(rows)
                auditHasMore = rows.size == 100
                error = ""
            } catch (e: Exception) {
                error = e.message ?: "Δεν φορτώθηκε το ιστορικό αλλαγών."
            } finally { auditBusy = false }
        }
    }

    fun doAction(action: String, fields: JSONObject, success: String) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                withContext(Dispatchers.IO) { if (action == "correct" || action == "remove") NativeDromologiaRepository.adminAction(context, action, fields) else NativeDromologiaRepository.action(action, fields) }
                status = success
                error = ""
                busy = false
                refresh()
                if (tab == "history") {
                    val rows = withContext(Dispatchers.IO) { NativeDromologiaRepository.history(fromDate, toDate) }
                    history.clear()
                    history.addAll(rows)
                }
            } catch (e: Exception) { error = e.message ?: "Η ενέργεια απέτυχε." }
            finally { busy = false }
        }
    }

    fun loadDromologiaPushStatus() {
        scope.launch {
            try {
                val status = withContext(Dispatchers.IO) { NativeVoltesRepository.fcm(context, "status") }
                pushEnabled = status.optBoolean("dromologiaEnabled")
            } catch (_: Exception) { pushEnabled = false }
        }
    }

    fun enableDromologiaPush() {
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
                            NativeVoltesRepository.fcm(context, "dromologiaEnabled", enabled = true)
                        }
                        pushEnabled = true
                        pushMessage = "Ενεργοποιήθηκαν οι ειδοποιήσεις αναχώρησης, άφιξης και καθυστερήσεων."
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
        if (granted) enableDromologiaPush() else pushMessage = "Δεν δόθηκε άδεια ειδοποιήσεων Android."
    }

    fun requestDromologiaPush() {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            pushPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else enableDromologiaPush()
    }

    fun testDromologiaPush() {
        if (pushBusy) return
        pushBusy = true
        scope.launch {
            try {
                withContext(Dispatchers.IO) { NativeVoltesRepository.fcm(context, "dromologiaTest") }
                pushMessage = "Στάλθηκε δοκιμαστική ειδοποίηση Δρομολογίων."
            } catch (e: Exception) {
                pushMessage = e.message ?: "Η δοκιμή ειδοποιήσεων απέτυχε."
            } finally { pushBusy = false }
        }
    }

    fun disableDromologiaPush() {
        if (pushBusy) return
        pushBusy = true
        scope.launch {
            try {
                withContext(Dispatchers.IO) { NativeVoltesRepository.fcm(context, "dromologiaEnabled", enabled = false) }
                pushEnabled = false
                pushMessage = "Οι ειδοποιήσεις Δρομολογίων απενεργοποιήθηκαν."
            } catch (e: Exception) {
                pushMessage = e.message ?: "Δεν απενεργοποιήθηκαν οι ειδοποιήσεις."
            } finally { pushBusy = false }
        }
    }

    fun openCorrection(run: DromologiaRun) {
        correctRun = run
        editDriver = run.driverId
        editDeparture = dromologiaLocalDateTime(run.departureAt)
        editArrival = run.arrivalAt?.let { dromologiaLocalDateTime(it) }.orEmpty()
        editReason = ""
    }

    LaunchedEffect(Unit) { refresh(); loadDromologiaPushStatus() }
    LaunchedEffect(tab, isAdmin) {
        if (tab == "history") loadHistory()
        if (tab == "audit" && isAdmin) loadAudit()
    }

    val snapshot = state
    val allDrivers = snapshot?.drivers.orEmpty()
    val drivers = allDrivers.filter { it.active }
    val driverNames = allDrivers.associate { it.id to it.name }

    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("‹ Εφαρμογές") }
            Text("Δρομολόγια", color = Color(0xFFF2F8FF), fontSize = 21.sp, fontWeight = FontWeight.Bold)
            Row {
                TextButton(onClick = { refresh() }, enabled = !loading) { Text("↻") }
                TextButton(onClick = onLogout) { Text("Έξοδος") }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            (listOf("today" to "Σήμερα", "history" to "Ιστορικό", "stats" to "Στατιστικά", "drivers" to "Οδηγοί") + if (isAdmin) listOf("audit" to "Έλεγχος") else emptyList()).forEach { (key, label) ->
                TextButton(onClick = { tab = key }) { Text(if (tab == key) "● $label" else label, fontSize = 10.sp, color = if (tab == key) Color(0xFF8FC8FF) else Color(0xFFB5CDE6)) }
            }
        }
        if (error.isNotBlank()) Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF4A2935))) {
            Text(error, modifier = Modifier.padding(10.dp), color = Color(0xFFFFD6DE), fontSize = 11.sp)
        }
        if (status.isNotBlank()) Text(status, color = Color(0xFF91AAC4), fontSize = 10.sp)
        NativeModulePushCard(
            title = "🔔 Native ειδοποιήσεις Δρομολογίων",
            enabled = pushEnabled,
            busy = pushBusy,
            message = pushMessage,
            prerequisite = "Απαιτείται Firebase Android configuration και ενεργή εγκεκριμένη σύνδεση εργασίας.",
            onEnable = { requestDromologiaPush() },
            onTest = { testDromologiaPush() },
            onDisable = { disableDromologiaPush() }
        )
        if (loading) Text("Φόρτωση…", color = Color(0xFF8FC8FF), fontSize = 11.sp)

        when (tab) {
            "today" -> {
                Text("${snapshot?.todayDate ?: "—"}", color = Color(0xFFE7F3FF), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                if (snapshot == null) Text("Δεν υπάρχουν δεδομένα.", color = Color(0xFFB5CDE6))
                snapshot?.routes?.sortedBy { it.sortOrder }?.forEach { route ->
                    val run = snapshot.today.firstOrNull { it.routeCode == route.code }
                    RouteRunCard(
                        route = route,
                        run = run,
                        drivers = drivers,
                        driverNames = driverNames,
                        busy = busy,
                        isAdmin = isAdmin,
                        onStart = { driver ->
                            doAction("start", JSONObject().put("p_route", route.code).put("p_driver", driver), "Η διαδρομή ${route.code} ξεκίνησε.")
                        },
                        onArrive = { selected ->
                            doAction("arrive", JSONObject().put("p_run", selected.id), "Καταχωρίστηκε άφιξη.")
                        },
                        onEdit = { openCorrection(it) },
                        onRemove = { removeRun = it; removeReason = "" }
                    )
                }
            }
            "history" -> {
                Text("Ιστορικό δρομολογίων", color = Color(0xFFE7F3FF), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = {
                        val d = runCatching { LocalDate.parse(fromDate) }.getOrDefault(LocalDate.now().minusDays(30))
                        DatePickerDialog(context, { _, y, m, day -> fromDate = LocalDate.of(y, m + 1, day).toString() }, d.year, d.monthValue - 1, d.dayOfMonth).show()
                    }) { Text("Από ${fromDate}") }
                    TextButton(onClick = {
                        val d = runCatching { LocalDate.parse(toDate) }.getOrDefault(LocalDate.now())
                        DatePickerDialog(context, { _, y, m, day -> toDate = LocalDate.of(y, m + 1, day).toString() }, d.year, d.monthValue - 1, d.dayOfMonth).show()
                    }) { Text("Έως ${toDate}") }
                }
                Button(onClick = { loadHistory() }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("Αναζήτηση") }
                Text("${history.size} εγγραφές", color = Color(0xFF91AAC4), fontSize = 10.sp)
                history.forEach { run ->
                    val routeName = snapshot?.routes?.firstOrNull { it.code == run.routeCode }?.name ?: run.routeCode
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF102743))) {
                        Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("$routeName · ${driverNames[run.driverId] ?: run.driverId}", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                            Text("${run.serviceDate} · ${formatDromologiaTime(run.departureAt)} → ${run.arrivalAt?.let { formatDromologiaTime(it) } ?: "Σε εξέλιξη"}", color = Color(0xFFB5CDE6), fontSize = 10.sp)
                            if (isAdmin) TextButton(onClick = { openCorrection(run) }) { Text("Διόρθωση") }
                        }
                    }
                }
                val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
                    if (uri != null) {
                        val csv = "\uFEFF" + buildString {
                            appendLine("Ημερομηνία;Δρομολόγιο;Οδηγός;Αναχώρηση;Άφιξη")
                            history.forEach { row ->
                                appendLine(listOf(row.serviceDate, row.routeCode, driverNames[row.driverId] ?: row.driverId, row.departureAt, row.arrivalAt.orEmpty())
                                    .joinToString(";") { "\"" + it.replace("\"", "\"\"") + "\"" })
                            }
                        }
                        scope.launch { withContext(Dispatchers.IO) { context.contentResolver.openOutputStream(uri)?.use { it.write(csv.toByteArray()) } } }
                    }
                }
                TextButton(onClick = { exportLauncher.launch("dromologia-history.csv") }, enabled = history.isNotEmpty()) { Text("Εξαγωγή CSV") }
            }
            "stats" -> {
                Text("Στατιστικά οδηγών", color = Color(0xFFE7F3FF), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                snapshot?.stats?.groupBy { it.driverId }?.forEach { (driverId, stats) ->
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF102743))) {
                        Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(driverNames[driverId] ?: driverId, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            stats.forEach { stat ->
                                Text("${stat.routeCode}: ${stat.trips} δρομολόγια · μ.ο. ${formatDuration(stat.averageSeconds)} · τελευταίο ${stat.lastSeconds?.let { formatDuration(it.toDouble()) } ?: "—"}",
                                    color = Color(0xFFB5CDE6), fontSize = 10.sp)
                            }
                        }
                    }
                }
                Text("Στατιστικά διαδρομών", color = Color(0xFFE7F3FF), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                snapshot?.routeStats?.forEach { stat ->
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF173B61))) {
                        Row(Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(stat.routeCode, color = Color.White, fontWeight = FontWeight.Bold)
                            Text("${stat.trips} διαδρομές · μ.ο. ${formatDuration(stat.averageSeconds)}", color = Color(0xFFB5DFFF), fontSize = 10.sp)
                        }
                    }
                }
            }
            "audit" -> {
                Text("Ιστορικό αλλαγών διαχειριστή", color = Color(0xFFE7F3FF), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text("Καταγράφονται διορθώσεις και αφαιρέσεις με αιτιολογία.", color = Color(0xFF91AAC4), fontSize = 10.sp)
                if (auditBusy && auditRows.isEmpty()) Text("Φόρτωση…", color = Color(0xFF8FC8FF), fontSize = 11.sp)
                auditRows.forEach { item ->
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF102743))) {
                        Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(item.action.uppercase() + " · " + item.runId.take(8), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                            Text(formatAuditTime(item.createdAt) + " · " + item.reason, color = Color(0xFFB5DFFF), fontSize = 10.sp)
                            if (item.oldValue.isNotBlank()) Text("Πριν: " + item.oldValue.take(240), color = Color(0xFFB5CDE6), fontSize = 9.sp)
                            if (item.newValue.isNotBlank()) Text("Μετά: " + item.newValue.take(240), color = Color(0xFFB5CDE6), fontSize = 9.sp)
                        }
                    }
                }
                if (auditRows.isEmpty() && !auditBusy) Text("Δεν υπάρχουν καταγεγραμμένες αλλαγές.", color = Color(0xFFB5CDE6), fontSize = 10.sp)
                if (auditHasMore) Button(onClick = { loadAudit(reset = false) }, enabled = !auditBusy, modifier = Modifier.fillMaxWidth()) { Text(if (auditBusy) "Φόρτωση…" else "Παλαιότερες αλλαγές") }
                TextButton(onClick = { loadAudit() }, enabled = !auditBusy) { Text("Ανανέωση") }
            }
            "drivers" -> {
                Text("Οδηγοί", color = Color(0xFFE7F3FF), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                snapshot?.drivers?.forEach { driver ->
                    Card(colors = CardDefaults.cardColors(containerColor = if (driver.active) Color(0xFF173B61) else Color(0xFF102743))) {
                        Row(Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(driver.name, color = Color.White, fontSize = 12.sp)
                            Text(if (driver.active) "Ενεργός" else "Ανενεργός", color = Color(0xFFB5CDE6), fontSize = 10.sp)
                        }
                    }
                }
                Text("Η διαχείριση ονομάτων οδηγών γίνεται από το κοινό μητρώο Προσωπικού.", color = Color(0xFF91AAC4), fontSize = 10.sp)
            }
        }
    }

    correctRun?.let { run ->
        AlertDialog(
            onDismissRequest = { correctRun = null },
            title = { Text("Διόρθωση διαδρομής ${run.routeCode}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    OutlinedTextField(value = editDeparture, onValueChange = { editDeparture = it }, label = { Text("Αναχώρηση YYYY-MM-DDTHH:mm") }, singleLine = true)
                    OutlinedTextField(value = editArrival, onValueChange = { editArrival = it }, label = { Text("Άφιξη YYYY-MM-DDTHH:mm") }, singleLine = true)
                    OutlinedTextField(value = editReason, onValueChange = { editReason = it.take(500) }, label = { Text("Αιτιολογία αλλαγής") })
                    Text("Οδηγός: ${driverNames[editDriver] ?: editDriver}", color = Color(0xFFB5CDE6), fontSize = 10.sp)
                    TextButton(onClick = { editDriver = drivers.firstOrNull { it.id != editDriver }?.id ?: editDriver }) { Text("Επόμενος οδηγός") }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    try {
                        val departure = LocalDateTime.parse(editDeparture).atZone(ZoneId.of("Europe/Athens")).toInstant().toString()
                        val arrival = editArrival.trim().takeIf { it.isNotBlank() }?.let { LocalDateTime.parse(it).atZone(ZoneId.of("Europe/Athens")).toInstant().toString() } ?: JSONObject.NULL
                        if (editReason.trim().length < 4) error = "Συμπλήρωσε αιτιολογία (τουλάχιστον 4 χαρακτήρες)."
                        else {
                            correctRun = null
                            doAction("correct", JSONObject().put("p_run", run.id).put("p_driver", editDriver)
                                .put("p_departure", departure).put("p_arrival", arrival).put("p_reason", editReason.trim()), "Η διαδρομή διορθώθηκε.")
                        }
                    } catch (_: Exception) { error = "Έλεγξε τις ημερομηνίες και ώρες." }
                }) { Text("Αποθήκευση") }
            },
            dismissButton = { TextButton(onClick = { correctRun = null }) { Text("Άκυρο") } }
        )
    }

    removeRun?.let { run ->
        AlertDialog(
            onDismissRequest = { removeRun = null },
            title = { Text("Αφαίρεση δρομολογίου;") },
            text = { OutlinedTextField(value = removeReason, onValueChange = { removeReason = it.take(500) }, label = { Text("Αιτιολογία (υποχρεωτική)") }) },
            confirmButton = {
                TextButton(onClick = {
                    if (removeReason.trim().length < 4) error = "Συμπλήρωσε αιτιολογία (τουλάχιστον 4 χαρακτήρες)."
                    else {
                        removeRun = null
                        doAction("remove", JSONObject().put("p_run", run.id).put("p_reason", removeReason.trim()), "Το δρομολόγιο αφαιρέθηκε.")
                    }
                }) { Text("Αφαίρεση") }
            },
            dismissButton = { TextButton(onClick = { removeRun = null }) { Text("Άκυρο") } }
        )
    }
}

@Composable
private fun RouteRunCard(
    route: DromologiaRoute,
    run: DromologiaRun?,
    drivers: List<DromologiaDriver>,
    driverNames: Map<String, String>,
    busy: Boolean,
    isAdmin: Boolean,
    onStart: (String) -> Unit,
    onArrive: (DromologiaRun) -> Unit,
    onEdit: (DromologiaRun) -> Unit,
    onRemove: (DromologiaRun) -> Unit
) {
    var selectedDriver by remember(route.code) { mutableStateOf(drivers.firstOrNull()?.id.orEmpty()) }
    var menuOpen by remember { mutableStateOf(false) }
    LaunchedEffect(drivers) { if (selectedDriver !in drivers.map { it.id }) selectedDriver = drivers.firstOrNull()?.id.orEmpty() }
    Card(colors = CardDefaults.cardColors(containerColor = if (run?.arrivalAt != null) Color(0xFF163A42) else Color(0xFF102743))) {
        Column(Modifier.fillMaxWidth().padding(11.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("${route.code} · ${route.name}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text(
                    when { run == null -> "Σε αναμονή"; run.arrivalAt == null -> "Σε εξέλιξη"; else -> "Ολοκληρώθηκε" },
                    color = if (run?.arrivalAt != null) Color(0xFF8FD9B6) else Color(0xFFB5CDE6), fontSize = 10.sp
                )
            }
            if (run == null) {
                Box {
                    TextButton(onClick = { menuOpen = true }) { Text("Οδηγός: ${driverNames[selectedDriver] ?: "Επίλεξε οδηγό"}") }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        drivers.forEach { driver -> DropdownMenuItem(text = { Text(driver.name) }, onClick = { selectedDriver = driver.id; menuOpen = false }) }
                    }
                }
                Button(onClick = { onStart(selectedDriver) }, enabled = !busy && selectedDriver.isNotBlank(), modifier = Modifier.fillMaxWidth()) { Text("Έναρξη διαδρομής") }
            } else {
                Text("Οδηγός: ${driverNames[run.driverId] ?: run.driverId}", color = Color(0xFFB5DFFF), fontSize = 11.sp)
                Text("Αναχώρηση: ${formatDromologiaTime(run.departureAt)}", color = Color(0xFFB5CDE6), fontSize = 10.sp)
                if (run.arrivalAt == null) {
                    Button(onClick = { onArrive(run) }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("Καταχώριση άφιξης") }
                    if (run.estimatedReturnAt != null) Text("Εκτιμώμενη επιστροφή: ${formatDromologiaTime(run.estimatedReturnAt)} · ${run.estimationSamples} δείγματα", color = Color(0xFF8FC8FF), fontSize = 10.sp)
                } else {
                    Text("Άφιξη: ${formatDromologiaTime(run.arrivalAt)}", color = Color(0xFF8FD9B6), fontSize = 10.sp)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    if (isAdmin) TextButton(onClick = { onEdit(run) }) { Text("Διόρθωση") }
                    if (isAdmin) TextButton(onClick = { onRemove(run) }) { Text("Αφαίρεση", color = Color(0xFFFFA8B5)) }
                }
            }
        }
    }
}

private fun dromologiaLocalDateTime(iso: String): String = runCatching {
    Instant.parse(iso).atZone(ZoneId.of("Europe/Athens")).format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm"))
}.getOrDefault("")

private fun formatAuditTime(iso: String): String = runCatching {
    Instant.parse(iso).atZone(ZoneId.of("Europe/Athens")).format(DateTimeFormatter.ofPattern("dd/MM HH:mm"))
}.getOrDefault(iso)

private fun formatDromologiaTime(iso: String): String = runCatching {
    Instant.parse(iso).atZone(ZoneId.of("Europe/Athens")).format(DateTimeFormatter.ofPattern("HH:mm"))
}.getOrDefault(iso)

private fun formatDuration(seconds: Double): String {
    val total = seconds.toInt().coerceAtLeast(0)
    return "${total / 3600}ω ${(total % 3600) / 60}λ"
}
