package gr.seemsfunny.activitybridge

import android.content.Context
import android.app.DatePickerDialog
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.HealthConnectFeatures
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.permission.PermissionController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun ActivityScreen(context: Context = LocalContext.current, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val records = remember { mutableStateListOf<ActivityRecord>() }
    val dailySteps = remember { mutableStateListOf<Pair<String, Long>>() }
    var client by remember { mutableStateOf<HealthConnectClient?>(null) }
    var healthAvailable by remember { mutableStateOf(false) }
    var granted by remember { mutableStateOf(emptySet<String>()) } 
    var loading by remember { mutableStateOf(false) }
    var syncing by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var tab by rememberSaveable { mutableStateOf("today") }
    var filterType by rememberSaveable { mutableStateOf("all") }
    var selectedDay by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    var historyPage by rememberSaveable { mutableStateOf(0) }
    var sourceFilter by rememberSaveable { mutableStateOf("all") }
    var sourceMenu by remember { mutableStateOf(false) }
    var fromDate by rememberSaveable { mutableStateOf(LocalDate.now().minusDays(29).toString()) }
    var toDate by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    var selectedRideId by rememberSaveable { mutableStateOf("") }
    var heartRateSource by rememberSaveable { mutableStateOf("") }
    var heartRateSourceMenu by remember { mutableStateOf(false) }
    var rideStart by rememberSaveable { mutableStateOf("") }
    var rideEnd by rememberSaveable { mutableStateOf("") }
    var rideResult by remember { mutableStateOf<ActivityRideSummary?>(null) }
    var showClearConfirm by remember { mutableStateOf(false) }
    var pendingEncrypted by remember { mutableStateOf<String?>(null) }
    var password by remember { mutableStateOf("") }
    var passwordForExport by remember { mutableStateOf(false) }
    var pendingExport by remember { mutableStateOf<Pair<String, String>?>(null) }
    var backgroundEnabled by remember { mutableStateOf(PrivateStore.enabled(context)) }
    var cloudConnected by remember { mutableStateOf(!ActivityCloud.getToken(context).isNullOrBlank()) }
    var lastSync by remember { mutableStateOf("") }

    val readPermissions = remember {
        HealthReader.types.map { HealthPermission.getReadPermission(it) }.toSet()
    }
    val backgroundPermission = "android.permission.health.READ_HEALTH_DATA_IN_BACKGROUND"
    val permissionLauncher = rememberLauncherForActivityResult(
        PermissionController.createRequestPermissionResultContract()
    ) { result ->
        granted = result
        message = if (result.containsAll(readPermissions)) "Τα δικαιώματα ενημερώθηκαν." else "Δεν έχουν δοθεί όλα τα δικαιώματα Health Connect."
        scope.launch { runCatching { refreshDailySteps() } }
    }

    fun reloadLocal() {
        scope.launch {
            loading = true
            try {
                val snapshot = withContext(Dispatchers.IO) { PrivateStore.snapshot(context).toString() }
                val parsed = ActivityData.parseJson(snapshot)
                records.clear()
                records.addAll(parsed.sortedByDescending { it.end })
                lastSync = JSONObject(snapshot).optString("lastSync")
            } catch (e: Exception) {
                error = e.message ?: "Δεν ήταν δυνατή η ανάγνωση του ιστορικού."
            } finally { loading = false }
        }
    }

    suspend fun refreshDailySteps() {
        val hc = client ?: return
        if (HealthPermission.getReadPermission(androidx.health.connect.client.records.StepsRecord::class) !in granted) return
        val rows = HealthReader.dailySteps(hc, 30)
        val result = buildList {
            for (i in 0 until rows.length()) {
                val row = rows.optJSONObject(i) ?: continue
                add(row.optString("date") to row.optLong("steps"))
            }
        }
        dailySteps.clear()
        dailySteps.addAll(result)
    }

    fun syncHealth() {
        val hc = client
        if (hc == null || granted.intersect(readPermissions).isEmpty()) {
            error = "Σύνδεσε το Health Connect και δώσε δικαιώματα πρώτα."
            return
        }
        syncing = true
        error = ""
        scope.launch {
            try {
                val generation = PrivateStore.generation(context)
                val incoming = HealthReader.collect(hc, 30)
                PrivateStore.merge(context, incoming, generation)
                refreshDailySteps()
                reloadLocal()
                message = "Ο συγχρονισμός Health Connect ολοκληρώθηκε."
            } catch (e: Exception) {
                error = e.message ?: "Αποτυχία συγχρονισμού Health Connect."
            } finally { syncing = false }
        }
    }

    fun syncToVoltes() {
        val hc = client
        if (ActivityCloud.getToken(context).isNullOrBlank()) {
            error = "Δεν υπάρχει σύνδεση με την Ποδηλασία. Άνοιξε τη σύνδεση από την εφαρμογή Ποδηλασία."
            return
        }
        if (hc == null || HealthPermission.getReadPermission(androidx.health.connect.client.records.StepsRecord::class) !in granted) {
            error = "Χρειάζεται άδεια ανάγνωσης βημάτων από το Health Connect."
            return
        }
        syncing = true
        scope.launch {
            try {
                val steps = HealthReader.dailySteps(hc, 7)
                ActivityCloud.syncDailySteps(context, steps, 7, LocalDate.now().minusDays(6).toString())
                message = "Τα ημερήσια βήματα συγχρονίστηκαν με την Ποδηλασία."
                cloudConnected = true
            } catch (e: Exception) {
                error = e.message ?: "Αποτυχία συγχρονισμού με την Ποδηλασία."
            } finally { syncing = false }
        }
    }

    suspend fun importText(raw: String) {
        val incoming = if (raw.trimStart().startsWith("<")) {
            ActivityData.importAppleXml(raw).records
        } else {
            ActivityData.parseJson(raw)
        }
        val current = ActivityData.parseJson(PrivateStore.snapshot(context).toString())
        val merged = ActivityData.merge(current, incoming)
        val rows = JSONObject(ActivityData.toJson(merged)).getJSONArray("records")
        PrivateStore.merge(context, rows, PrivateStore.generation(context))
        reloadLocal()
        message = "Εισήχθησαν ${incoming.size} εγγραφές."
    }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) scope.launch {
            try {
                val raw = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { input -> String(readActivityBytes(input, 45 * 1024 * 1024), Charsets.UTF_8) }
                        ?: error("Δεν ήταν δυνατή η ανάγνωση του αρχείου.")
                }
                if (raw.trimStart().startsWith("{")) {
                    val root = JSONObject(raw)
                    if (root.optString("format") == "activity-vault-v1") {
                        pendingEncrypted = raw
                        password = ""
                    } else importText(raw)
                } else importText(raw)
            } catch (e: Exception) {
                error = e.message ?: "Μη έγκυρο αρχείο εισαγωγής."
            }
        }
    }

    fun writeFile(uri: Uri?, payload: String?) {
        if (uri == null || payload == null) return
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                        ?: error("Δεν ήταν δυνατή η αποθήκευση του αρχείου.")
                }
                message = "Το αρχείο εξήχθη."
            } catch (e: Exception) { error = e.message ?: "Αποτυχία εξαγωγής." }
        }
    }

    val exportJson = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        writeFile(uri, pendingExport?.second)
        pendingExport = null
    }
    val exportCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        writeFile(uri, pendingExport?.second)
        pendingExport = null
    }
    val exportEncrypted = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        writeFile(uri, pendingExport?.second)
        pendingExport = null
    }

    LaunchedEffect(Unit) {
        reloadLocal()
        val status = HealthConnectClient.getSdkStatus(context)
        healthAvailable = status == HealthConnectClient.SDK_AVAILABLE
        if (healthAvailable) {
            client = HealthConnectClient.getOrCreate(context)
            granted = client?.permissionController?.getGrantedPermissions().orEmpty()
            runCatching { refreshDailySteps() }
        }
        cloudConnected = !ActivityCloud.getToken(context).isNullOrBlank()
    }

    LaunchedEffect(filterType, sourceFilter, fromDate, toDate) { historyPage = 0 }

    val today = LocalDate.now()
    val selectedLocalDay = runCatching { LocalDate.parse(selectedDay) }.getOrDefault(today)
    val from = runCatching { LocalDate.parse(fromDate) }.getOrDefault(today.minusDays(29))
    val to = runCatching { LocalDate.parse(toDate) }.getOrDefault(today)
    val rangeValid = !from.isAfter(to)
    val sourceOptions = records.map { it.source }.distinct().sorted()
    val sourceSelected = sourceFilter.takeIf { it != "all" }
    val selectedRecords = if (rangeValid) ActivityData.select(records, sourceSelected, from, to) else emptyList()
    val todayRows = records.filter {
        runCatching { ActivityData.dateOf(it) == selectedLocalDay }.getOrDefault(false) &&
            (sourceSelected == null || it.source == sourceSelected)
    }
    val latest = ActivityData.latestByType(todayRows)
    val todaySteps = if (sourceSelected == null) dailySteps.firstOrNull { it.first == selectedDay }?.second
        ?: todayRows.filter { it.type == "steps" }.sumOf { it.value }.toLong()
        else todayRows.filter { it.type == "steps" }.sumOf { it.value }.toLong()
    val stepRows = dailySteps.takeLast(7)
    val maxSteps = stepRows.maxOfOrNull { it.second }?.coerceAtLeast(1L) ?: 1L
    val filteredRecords = selectedRecords.filter { filterType == "all" || it.type == filterType }
    val historyPages = maxOf(1, (filteredRecords.size + 39) / 40)
    val pageRecords = filteredRecords.drop(historyPage.coerceIn(0, historyPages - 1) * 40).take(40)
    val summaries = ActivityData.summarize(selectedRecords)
    val cyclingRecords = records.filter { it.type == "cycling_distance" && it.id.startsWith("ride:") }.sortedByDescending { it.start }
    val heartRateSources = records.filter { it.type == "heart_rate" }.map { it.source }.distinct().sorted()

    Column(verticalArrangement = Arrangement.spacedBy(9.dp), modifier = Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 10.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("‹ Εφαρμογές") }
            Text("Δραστηριότητα", color = Color(0xFFF2F8FF), fontSize = 21.sp, fontWeight = FontWeight.Bold)
            TextButton(onClick = { reloadLocal() }) { Text("↻") }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            listOf("today" to "Σήμερα", "history" to "Ιστορικό", "stats" to "Στατιστικά", "settings" to "Ρυθμίσεις").forEach { (key, label) ->
                TextButton(onClick = { tab = key }) {
                    Text(if (tab == key) "● $label" else label, color = if (tab == key) Color(0xFF8FC8FF) else Color(0xFFB5CDE6), fontSize = 11.sp)
                }
            }
        }
        if (error.isNotBlank()) Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF4A2935))) {
            Text(error, modifier = Modifier.padding(11.dp), color = Color(0xFFFFD6DE), fontSize = 11.sp)
        }
        if (message.isNotBlank()) Text(message, color = Color(0xFF8FD9B6), fontSize = 10.sp)

        when (tab) {
            "today" -> {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { selectedDay = selectedLocalDay.minusDays(1).toString() }) { Text("‹") }
                    Text(selectedLocalDay.format(DateTimeFormatter.ofPattern("EEEE d/M", Locale("el", "GR"))), color = Color.White, fontWeight = FontWeight.Bold)
                    TextButton(onClick = { selectedDay = selectedLocalDay.plusDays(1).toString() }, enabled = selectedLocalDay < today) { Text("›") }
                }
                Box {
                    TextButton(onClick = { sourceMenu = true }) {
                        Text(if (sourceFilter == "all") "Πηγή: Όλες" else "Πηγή: ${sourceFilter}", color = Color(0xFF8FC8FF), fontSize = 11.sp)
                    }
                    DropdownMenu(expanded = sourceMenu, onDismissRequest = { sourceMenu = false }) {
                        DropdownMenuItem(text = { Text("Όλες οι πηγές") }, onClick = { sourceFilter = "all"; sourceMenu = false })
                        sourceOptions.forEach { source ->
                            DropdownMenuItem(text = { Text(source) }, onClick = { sourceFilter = source; sourceMenu = false })
                        }
                    }
                }
                if (!healthAvailable) {
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF4A3A25))) {
                        Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Το Health Connect δεν είναι διαθέσιμο.", color = Color(0xFFFFE3B0), fontWeight = FontWeight.Bold)
                            Text("Εγκατάστησε ή ενημέρωσε το Health Connect και δοκίμασε ξανά.", color = Color(0xFFFFE3B0), fontSize = 11.sp)
                            TextButton(onClick = {
                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=com.google.android.apps.healthdata"))) }
                            }) { Text("Άνοιγμα Health Connect") }
                        }
                    }
                } else if (!granted.containsAll(readPermissions)) {
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF173B61))) {
                        Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            Text("Σύνδεση Health Connect", color = Color.White, fontWeight = FontWeight.Bold)
                            Text("Δώσε άδεια ανάγνωσης για τα δεδομένα που θέλεις να εμφανίζονται.", color = Color(0xFFD4E7F8), fontSize = 11.sp)
                            Button(onClick = { permissionLauncher.launch(readPermissions + backgroundPermission) }) { Text("Παραχώρηση δικαιωμάτων") }
                        }
                    }
                }
                MetricCard("Βήματα", todaySteps.toString(), "βήματα")
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    MetricCard("Καρδιακοί παλμοί", latest["heart_rate"]?.value?.let { "${it.toInt()}" } ?: "—", "bpm", Modifier.weight(1f))
                    MetricCard("Ηρεμίας", latest["resting_heart_rate"]?.value?.let { "${it.toInt()}" } ?: "—", "bpm", Modifier.weight(1f))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    MetricCard("SpO₂", latest["spo2"]?.value?.let { "${String.format(Locale.US, "%.1f", it)}%" } ?: "—", "οξυγόνο", Modifier.weight(1f))
                    MetricCard("Ύπνος", latest["sleep"]?.value?.let { "${(it / 60.0).formatOne()} ώρες" } ?: "—", "διάρκεια", Modifier.weight(1f))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    MetricCard("Ενεργές θερμίδες", todayRows.filter { it.type == "active_calories" }.sumOf { it.value }.toInt().toString(), "kcal", Modifier.weight(1f))
                    MetricCard("Ποδηλασία", todayRows.filter { it.type == "cycling_distance" }.sumOf { it.value }.formatOne(), "km", Modifier.weight(1f))
                }
                Button(onClick = { syncHealth() }, enabled = !syncing && healthAvailable, modifier = Modifier.fillMaxWidth()) {
                    Text(if (syncing) "Συγχρονισμός…" else "↻ Ανάγνωση Health Connect")
                }
                Button(onClick = { syncToVoltes() }, enabled = !syncing && cloudConnected, modifier = Modifier.fillMaxWidth()) {
                    Text("Συγχρονισμός βημάτων με Ποδηλασία")
                }
            }
            "history" -> {
                Text("Ιστορικό μετρήσεων", color = Color(0xFFE7F3FF), fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = {
                        DatePickerDialog(context, { _, y, m, d -> fromDate = LocalDate.of(y, m + 1, d).toString() },
                            from.year, from.monthValue - 1, from.dayOfMonth).show()
                    }) { Text("Από ${fromDate}") }
                    TextButton(onClick = {
                        DatePickerDialog(context, { _, y, m, d -> toDate = LocalDate.of(y, m + 1, d).toString() },
                            to.year, to.monthValue - 1, to.dayOfMonth).show()
                    }) { Text("Έως ${toDate}") }
                }
                Box {
                    TextButton(onClick = { sourceMenu = true }) {
                        Text(if (sourceFilter == "all") "Πηγή: Όλες" else "Πηγή: ${sourceFilter}", color = Color(0xFF8FC8FF), fontSize = 11.sp)
                    }
                    DropdownMenu(expanded = sourceMenu, onDismissRequest = { sourceMenu = false }) {
                        DropdownMenuItem(text = { Text("Όλες οι πηγές") }, onClick = { sourceFilter = "all"; sourceMenu = false })
                        sourceOptions.forEach { source ->
                            DropdownMenuItem(text = { Text(source) }, onClick = { sourceFilter = source; sourceMenu = false })
                        }
                    }
                }
                if (!rangeValid) Text("Η ημερομηνία έναρξης πρέπει να προηγείται της λήξης.", color = Color(0xFFFFA8B5), fontSize = 10.sp)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("all" to "Όλα", "steps" to "Βήματα", "heart_rate" to "Παλμοί", "resting_heart_rate" to "Ηρεμίας", "spo2" to "SpO₂", "sleep" to "Ύπνος", "active_calories" to "Θερμίδες", "cycling_distance" to "Ποδήλατο").forEach { (key, label) ->
                        TextButton(onClick = { filterType = key }) {
                            Text(if (filterType == key) "● $label" else label, fontSize = 10.sp)
                        }
                    }
                }
                if (filteredRecords.isEmpty()) Text("Δεν υπάρχουν καταγεγραμμένες μετρήσεις.", color = Color(0xFFB5CDE6), fontSize = 12.sp)
                pageRecords.forEach { record ->
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF102743))) {
                        Row(Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(activityTypeName(record.type), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                Text(record.start.replace("T", " ").take(16), color = Color(0xFF91AAC4), fontSize = 9.sp)
                                Text(record.source, color = Color(0xFF91AAC4), fontSize = 9.sp)
                            }
                            Text("${formatActivityValue(record)}", color = Color(0xFF8FC8FF), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                if (filteredRecords.isNotEmpty()) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { historyPage = (historyPage - 1).coerceAtLeast(0) }, enabled = historyPage > 0) { Text("‹ Προηγούμενα") }
                        Text("${historyPage + 1}/${historyPages}", color = Color(0xFF91AAC4), fontSize = 10.sp)
                        TextButton(onClick = { historyPage = (historyPage + 1).coerceAtMost(historyPages - 1) }, enabled = historyPage < historyPages - 1) { Text("Επόμενα ›") }
                    }
                }
            }
            "stats" -> {
                Text("Στατιστικά μετρήσεων", color = Color(0xFFE7F3FF), fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = {
                        DatePickerDialog(context, { _, y, m, d -> fromDate = LocalDate.of(y, m + 1, d).toString() },
                            from.year, from.monthValue - 1, from.dayOfMonth).show()
                    }) { Text("Από ${fromDate}") }
                    TextButton(onClick = {
                        DatePickerDialog(context, { _, y, m, d -> toDate = LocalDate.of(y, m + 1, d).toString() },
                            to.year, to.monthValue - 1, to.dayOfMonth).show()
                    }) { Text("Έως ${toDate}") }
                }
                Box {
                    TextButton(onClick = { sourceMenu = true }) {
                        Text(if (sourceFilter == "all") "Πηγή: Όλες" else "Πηγή: ${sourceFilter}", color = Color(0xFF8FC8FF), fontSize = 11.sp)
                    }
                    DropdownMenu(expanded = sourceMenu, onDismissRequest = { sourceMenu = false }) {
                        DropdownMenuItem(text = { Text("Όλες οι πηγές") }, onClick = { sourceFilter = "all"; sourceMenu = false })
                        sourceOptions.forEach { source ->
                            DropdownMenuItem(text = { Text(source) }, onClick = { sourceFilter = source; sourceMenu = false })
                        }
                    }
                }
                if (!rangeValid) Text("Η ημερομηνία έναρξης πρέπει να προηγείται της λήξης.", color = Color(0xFFFFA8B5), fontSize = 10.sp)
                Text("Σύνοψη περιόδου", color = Color(0xFFE7F3FF), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                summaries.forEach { (type, summary) ->
                    if (summary.count > 0) {
                        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF102743))) {
                            Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(activityTypeName(type), color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                                Text(
                                    if (summary.overlap) "Δεν υπολογίζεται σύνολο λόγω επικαλυπτόμενων διαστημάτων"
                                    else "${formatActivitySummary(type, summary.value)}",
                                    color = if (summary.overlap) Color(0xFFFFD28A) else Color(0xFF8FC8FF),
                                    fontSize = 12.sp
                                )
                                Text("${summary.count} εγγραφές · min ${summary.minimum?.let { formatActivitySummary(type, it) } ?: "—"} · max ${summary.maximum?.let { formatActivitySummary(type, it) } ?: "—"}",
                                    color = Color(0xFF91AAC4), fontSize = 9.sp)
                            }
                        }
                    }
                }
                Text("Βήματα τελευταίων 7 ημερών", color = Color(0xFFE7F3FF), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                stepRows.forEach { (date, value) ->
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(date, color = Color(0xFFB5CDE6), fontSize = 10.sp)
                            Text(value.toString(), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        LinearProgressIndicator(progress = { (value.toFloat() / maxSteps).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                    }
                }
                Text("Σύνολο εγγραφών: ${records.size}", color = Color(0xFFB5CDE6), fontSize = 11.sp)
                Text("Τελευταίος συγχρονισμός: ${lastSync.ifBlank { "—" }}", color = Color(0xFF91AAC4), fontSize = 10.sp)
                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF102743))) {
                    Column(Modifier.fillMaxWidth().padding(11.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Ποδηλατική διαδρομή", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text("Επίλεξε αυτόματη συνεδρία Biking ή συμπλήρωσε χειροκίνητα τις ώρες. Δεν διαβάζονται GPS διαδρομές.", color = Color(0xFFB5CDE6), fontSize = 10.sp)
                        cyclingRecords.take(10).forEach { ride ->
                            TextButton(onClick = {
                                selectedRideId = ride.id
                                heartRateSource = ride.source
                                rideStart = localDateTimeValue(ride.start)
                                rideEnd = localDateTimeValue(ride.end)
                                rideResult = null
                            }) {
                                Text("${if (selectedRideId == ride.id) "● " else ""}${ride.start.replace("T", " ").take(16)} · ${ride.value.formatOne()} km",
                                    color = Color(0xFF8FC8FF), fontSize = 10.sp)
                            }
                        }
                        Box {
                            TextButton(onClick = { heartRateSourceMenu = true }) {
                                Text("Πηγή παλμών: ${heartRateSource.ifBlank { heartRateSources.firstOrNull() ?: "—" }}", fontSize = 10.sp)
                            }
                            DropdownMenu(expanded = heartRateSourceMenu, onDismissRequest = { heartRateSourceMenu = false }) {
                                heartRateSources.forEach { source ->
                                    DropdownMenuItem(text = { Text(source) }, onClick = { heartRateSource = source; heartRateSourceMenu = false })
                                }
                            }
                        }
                        OutlinedTextField(value = rideStart, onValueChange = { rideStart = it }, label = { Text("Έναρξη (YYYY-MM-DDTHH:mm)") }, singleLine = true)
                        OutlinedTextField(value = rideEnd, onValueChange = { rideEnd = it }, label = { Text("Λήξη (YYYY-MM-DDTHH:mm)") }, singleLine = true)
                        Button(onClick = {
                            try {
                                val source = heartRateSource.ifBlank { heartRateSources.firstOrNull().orEmpty() }
                                val start = java.time.LocalDateTime.parse(rideStart).atZone(ZoneId.systemDefault()).toInstant().toString()
                                val end = java.time.LocalDateTime.parse(rideEnd).atZone(ZoneId.systemDefault()).toInstant().toString()
                                rideResult = ActivityData.rideSummary(records, source, start, end)
                                heartRateSource = source
                                error = ""
                            } catch (e: Exception) {
                                error = "Επίλεξε έγκυρη διαδρομή ή ώρα έναρξης και λήξης."
                            }
                        }, enabled = heartRateSources.isNotEmpty()) { Text("Σύγκριση παλμών") }
                        rideResult?.let { result ->
                            Text(
                                if (result.count == 0) "Δεν βρέθηκαν παλμοί στο διάστημα."
                                else "Μέσος ${result.mean?.toInt()} bpm · Ελάχιστος ${result.minimum?.toInt()} · Μέγιστος ${result.maximum?.toInt()} · ${result.count} δείγματα",
                                color = Color(0xFF8FC8FF), fontSize = 11.sp
                            )
                        }
                    }
                }
            }
            "settings" -> {
                Text("Δεδομένα και σύνδεση", color = Color(0xFFE7F3FF), fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF102743))) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(if (cloudConnected) "✓ Συνδεδεμένο με Ποδηλασία" else "Δεν υπάρχει σύνδεση με Ποδηλασία", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        Text("Η σύνδεση γίνεται με κωδικό μίας χρήσης από την εφαρμογή Ποδηλασία.", color = Color(0xFFB5CDE6), fontSize = 10.sp)
                        TextButton(onClick = { cloudConnected = !ActivityCloud.getToken(context).isNullOrBlank() }) { Text("Έλεγχος σύνδεσης") }
                    }
                }
                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF102743))) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Text("Αυτόματος βραδινός συγχρονισμός", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        Text("Προγραμματισμός μέσω Android WorkManager, με έλεγχο των αδειών Health Connect στο παρασκήνιο.", color = Color(0xFFB5CDE6), fontSize = 10.sp)
                        TextButton(onClick = {
                            val hc = client
                            if (hc == null || hc.features.getFeatureStatus(HealthConnectFeatures.FEATURE_READ_HEALTH_DATA_IN_BACKGROUND) != HealthConnectFeatures.FEATURE_STATUS_AVAILABLE) {
                                error = "Η συσκευή δεν υποστηρίζει ανάγνωση Health Connect στο παρασκήνιο."
                            } else if (backgroundPermission !in granted) {
                                permissionLauncher.launch(readPermissions + backgroundPermission)
                            } else {
                                backgroundEnabled = !backgroundEnabled
                                ActivitySyncScheduler.setEnabled(context, backgroundEnabled)
                            }
                        }) { Text(if (backgroundEnabled) "✓ Απενεργοποίηση" else "Ενεργοποίηση") }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(onClick = { importLauncher.launch("*/*") }) { Text("Εισαγωγή") }
                    Button(onClick = {
                        val payload = ActivityData.toJson(records)
                        pendingExport = "json" to payload
                        exportJson.launch("activity-backup.json")
                    }) { Text("JSON") }
                    Button(onClick = {
                        pendingExport = "csv" to ActivityData.csv(records)
                        exportCsv.launch("activity-export.csv")
                    }) { Text("CSV") }
                }
                Button(onClick = { passwordForExport = true; password = "" }, modifier = Modifier.fillMaxWidth()) {
                    Text("Εξαγωγή κρυπτογραφημένου backup")
                }
                TextButton(onClick = { showClearConfirm = true }) { Text("Διαγραφή τοπικού ιστορικού", color = Color(0xFFFFA8B5)) }
                Text("Τα δεδομένα ρολογιού εμφανίζονται όταν η εφαρμογή του κατασκευαστή τα συγχρονίζει στο Health Connect. Δεν υπάρχει καθολική απευθείας σύνδεση Bluetooth.", color = Color(0xFF91AAC4), fontSize = 10.sp)
            }
        }
    }

    if (pendingEncrypted != null) {
        AlertDialog(
            onDismissRequest = { pendingEncrypted = null; password = "" },
            title = { Text("Κρυπτογραφημένο backup") },
            text = { OutlinedTextField(value = password, onValueChange = { password = it }, label = { Text("Κωδικός backup") }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = {
                    val raw = pendingEncrypted ?: return@TextButton
                    try {
                        val decrypted = BackupCrypto.open(raw, password)
                        scope.launch { importText(decrypted) }
                        pendingEncrypted = null
                        password = ""
                    } catch (e: Exception) { error = "Λάθος κωδικός ή κατεστραμμένο backup." }
                }) { Text("Άνοιγμα") }
            },
            dismissButton = { TextButton(onClick = { pendingEncrypted = null; password = "" }) { Text("Άκυρο") } }
        )
    }

    if (passwordForExport) {
        AlertDialog(
            onDismissRequest = { passwordForExport = false; password = "" },
            title = { Text("Κρυπτογραφημένο backup") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Χρησιμοποίησε κωδικό τουλάχιστον 12 χαρακτήρων. Χωρίς αυτόν δεν μπορεί να ανακτηθεί το backup.", fontSize = 11.sp)
                    OutlinedTextField(value = password, onValueChange = { password = it }, label = { Text("Κωδικός") }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (password.length < 12) { error = "Ο κωδικός πρέπει να έχει τουλάχιστον 12 χαρακτήρες."; return@TextButton }
                    pendingExport = "activity-backup.activity" to BackupCrypto.seal(ActivityData.toJson(records), password)
                    passwordForExport = false
                    password = ""
                    exportEncrypted.launch("activity-backup.activity")
                }) { Text("Εξαγωγή") }
            },
            dismissButton = { TextButton(onClick = { passwordForExport = false; password = "" }) { Text("Άκυρο") } }
        )
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("Διαγραφή ιστορικού;") },
            text = { Text("Θα διαγραφούν όλες οι τοπικά αποθηκευμένες μετρήσεις. Η ενέργεια δεν αναιρείται.") },
            confirmButton = {
                TextButton(onClick = {
                    PrivateStore.clear(context)
                    ActivitySyncScheduler.setEnabled(context, false)
                    backgroundEnabled = false
                    records.clear()
                    dailySteps.clear()
                    showClearConfirm = false
                    message = "Το τοπικό ιστορικό διαγράφηκε."
                }) { Text("Διαγραφή") }
            },
            dismissButton = { TextButton(onClick = { showClearConfirm = false }) { Text("Άκυρο") } }
        )
    }
}

@Composable
private fun MetricCard(title: String, value: String, unit: String, modifier: Modifier = Modifier) {
    Card(modifier = modifier, shape = RoundedCornerShape(13.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFF173B61))) {
        Column(Modifier.fillMaxWidth().padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, color = Color(0xFFB5DFFF), fontSize = 10.sp)
            Text(value, color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold)
            Text(unit, color = Color(0xFFB5CDE6), fontSize = 9.sp)
        }
    }
}

private fun activityTypeName(type: String) = when (type) {
    "steps" -> "Βήματα"
    "heart_rate" -> "Καρδιακοί παλμοί"
    "resting_heart_rate" -> "Παλμοί ηρεμίας"
    "spo2" -> "Οξυγόνωση SpO₂"
    "sleep" -> "Ύπνος"
    "active_calories" -> "Ενεργές θερμίδες"
    "cycling_distance" -> "Απόσταση ποδηλασίας"
    else -> type
}

private fun readActivityBytes(input: java.io.InputStream, limit: Int): ByteArray {
    val output = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(16 * 1024)
    var total = 0
    while (true) {
        val count = input.read(buffer)
        if (count < 0) break
        total += count
        require(total <= limit) { "Το αρχείο υπερβαίνει το επιτρεπόμενο μέγεθος." }
        output.write(buffer, 0, count)
    }
    return output.toByteArray()
}

private fun formatActivitySummary(type: String, value: Double?): String {
    if (value == null) return "—"
    return when (type) {
        "steps" -> "${value.toLong()} βήματα"
        "heart_rate", "resting_heart_rate" -> "${value.toInt()} bpm"
        "spo2" -> "${String.format(Locale.US, "%.1f", value)}%"
        "sleep" -> "${(value / 60.0).formatOne()} ώρες"
        "active_calories" -> "${value.toInt()} kcal"
        "cycling_distance" -> "${value.formatOne()} km"
        else -> value.toString()
    }
}

private fun localDateTimeValue(iso: String): String = runCatching {
    Instant.parse(iso).atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm"))
}.getOrDefault("")

private fun formatActivityValue(record: ActivityRecord): String = when (record.type) {
    "steps" -> "${record.value.toLong()} βήματα"
    "heart_rate", "resting_heart_rate" -> "${record.value.toInt()} bpm"
    "spo2" -> "${String.format(Locale.US, "%.1f", record.value)}%"
    "sleep" -> "${(record.value / 60.0).formatOne()} ώρες"
    "active_calories" -> "${record.value.toInt()} kcal"
    "cycling_distance" -> "${record.value.formatOne()} km"
    else -> record.value.toString()
}

private fun Double.formatOne() = String.format(Locale.US, "%.1f", this)
