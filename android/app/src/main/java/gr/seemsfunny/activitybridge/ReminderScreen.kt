package gr.seemsfunny.activitybridge

import android.Manifest
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.core.app.NotificationManagerCompat
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

private val reminderRepeats = linkedMapOf(
    "once" to "Μία φορά",
    "daily" to "Καθημερινά",
    "weekdays" to "Δευ.–Παρ.",
    "weekly" to "Κάθε εβδομάδα",
    "monthly" to "Κάθε μήνα"
)
private val reminderCategories = linkedMapOf(
    "general" to "🔔 Γενικά",
    "bike" to "🚴 Ποδήλατο",
    "work" to "💼 Εργασία",
    "home" to "🏠 Σπίτι",
    "health" to "✨ Προσωπικά"
)

@Composable
fun ReminderScreen(context: Context = LocalContext.current, onBack: () -> Unit) {
    val database = remember { NativeLocalDatabase.get(context) }
    val reminders = remember { mutableStateListOf<NativeReminder>().apply { addAll(database.reminders()) } }
    val scope = rememberCoroutineScope()
    var filter by rememberSaveable { mutableStateOf("active") }
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    var showEditor by remember { mutableStateOf(false) }
    var editingId by remember { mutableStateOf<String?>(null) }
    var deleteId by remember { mutableStateOf<String?>(null) }
    var title by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(LocalDate.now().toString()) }
    var time by remember { mutableStateOf(LocalTime.now().withSecond(0).withNano(0).format(DateTimeFormatter.ofPattern("HH:mm"))) }
    var repeat by remember { mutableStateOf("once") }
    var category by remember { mutableStateOf("general") }
    var repeatMenu by remember { mutableStateOf(false) }
    var categoryMenu by remember { mutableStateOf(false) }
    var editorError by remember { mutableStateOf("") }
    var permissionGranted by remember { mutableStateOf(NotificationManagerCompat.from(context).areNotificationsEnabled()) }
    var exactAlarmGranted by remember { mutableStateOf(ReminderScheduler.exactAlarmAvailable(context)) }
    var exactAlarmMessage by remember { mutableStateOf("") }
    var onceNotifications by remember { mutableStateOf(ReminderScheduler.notificationKindEnabled(context, "once")) }
    var recurringNotifications by remember { mutableStateOf(ReminderScheduler.notificationKindEnabled(context, "recurring")) }

    fun requestExactAlarmAccess() {
        if (Build.VERSION.SDK_INT < 31) {
            exactAlarmGranted = true
            return
        }
        try {
            context.startActivity(
                Intent(
                    Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                    Uri.parse("package:" + context.packageName)
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            exactAlarmMessage = "Επίστρεψε εδώ και θα ελεγχθεί ξανά η άδεια."
        } catch (e: Exception) {
            exactAlarmMessage = e.message ?: "Δεν άνοιξαν οι ρυθμίσεις ακριβών ειδοποιήσεων."
        }
    }

    fun reload() {
        reminders.clear()
        reminders.addAll(database.reminders())
        reminders.forEach { ReminderScheduler.schedule(context, it) }
    }

    fun openEditor(existing: NativeReminder? = null) {
        editingId = existing?.id
        title = existing?.title.orEmpty()
        notes = existing?.notes.orEmpty()
        date = existing?.date ?: LocalDate.now().toString()
        time = existing?.time ?: LocalTime.now().withSecond(0).withNano(0).format(DateTimeFormatter.ofPattern("HH:mm"))
        repeat = existing?.repeat ?: "once"
        category = existing?.category ?: "general"
        editorError = ""
        showEditor = true
    }

    fun save() {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) { editorError = "Συμπλήρωσε τίτλο."; return }
        if (cleanTitle.length > 110 || notes.length > 500) { editorError = "Ο τίτλος ή οι σημειώσεις είναι πολύ μεγάλα."; return }
        val parsedDate = runCatching { LocalDate.parse(date) }.getOrNull()
        val parsedTime = runCatching { LocalTime.parse(time) }.getOrNull()
        if (parsedDate == null || parsedTime == null) { editorError = "Έλεγξε ημερομηνία και ώρα."; return }
        val previous = editingId?.let { id -> reminders.firstOrNull { it.id == id } }
        val item = NativeReminder(
            id = editingId ?: UUID.randomUUID().toString(),
            title = cleanTitle,
            notes = notes.take(500),
            date = parsedDate.toString(),
            time = parsedTime.format(DateTimeFormatter.ofPattern("HH:mm")),
            repeat = repeat,
            category = category,
            enabled = previous?.enabled ?: true,
            completed = previous?.completed ?: false,
            lastFiredAt = previous?.lastFiredAt
        )
        database.saveReminder(item)
        ReminderScheduler.schedule(context, item)
        reload()
        showEditor = false
    }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        if (uri != null) scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use {
                        it.write(database.exportReminders().toByteArray(Charsets.UTF_8))
                    } ?: error("Δεν άνοιξε το αρχείο εξαγωγής.")
                }
            }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) scope.launch {
            try {
                val raw = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                        ?: error("Δεν ήταν δυνατή η ανάγνωση του αρχείου.")
                }
                val previousIds = reminders.map { it.id }.toSet()
                database.importReminders(raw)
                val newIds = database.reminders().map { it.id }.toSet()
                (previousIds - newIds).forEach { ReminderScheduler.cancel(context, it) }
                reload()
            } catch (_: Exception) {
                editorError = "Το αρχείο δεν είναι έγκυρο αντίγραφο υπενθυμίσεων."
            }
        }
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        permissionGranted = NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    LaunchedEffect(Unit) {
        ReminderScheduler.scheduleAll(context)
        while (true) {
            now = System.currentTimeMillis()
            permissionGranted = NotificationManagerCompat.from(context).areNotificationsEnabled()
            val exactAvailable = ReminderScheduler.exactAlarmAvailable(context)
            if (exactAvailable != exactAlarmGranted) {
                exactAlarmGranted = exactAvailable
                exactAlarmMessage = if (exactAvailable) "Η ακριβής ώρα ενεργοποιήθηκε." else "Η ακριβής ώρα απενεργοποιήθηκε."
                ReminderScheduler.scheduleAll(context)
            }
            delay(1000)
        }
    }

    val today = LocalDate.now()
    val visible = reminders.filter { item ->
        val past = ReminderScheduler.isPastOneTime(item, now)
        when (filter) {
            "today" -> item.enabled && !item.completed && !past &&
                ReminderScheduler.occurrenceOn(item, today) != null
            "upcoming" -> ReminderScheduler.nextOccurrenceAt(item, now) != null
            "completed" -> item.completed || past
            else -> !item.completed && !past
        }
    }.sortedBy { item ->
        ReminderScheduler.nextOccurrenceAt(item, now)
            ?: if (ReminderScheduler.isPastOneTime(item, now)) runCatching { LocalDate.parse(item.date).atTime(LocalTime.parse(item.time)).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli() }.getOrDefault(Long.MAX_VALUE) else Long.MAX_VALUE
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("‹ Εφαρμογές") }
            Text("Υπενθυμίσεις", color = Color(0xFFF2F8FF), fontSize = 21.sp, fontWeight = FontWeight.Bold)
            TextButton(onClick = { openEditor() }) { Text("+ Νέα") }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            listOf("active" to "Λίστα", "today" to "Σήμερα", "upcoming" to "Προσεχώς", "completed" to "Ιστορικό").forEach { (key, label) ->
                TextButton(onClick = { filter = key }) {
                    Text(if (filter == key) "● $label" else label, color = if (filter == key) Color(0xFF8FC8FF) else Color(0xFFB5CDE6), fontSize = 11.sp)
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = { exportLauncher.launch("reminders-backup.json") }) { Text("Εξαγωγή") }
            Button(onClick = { importLauncher.launch("application/json") }) { Text("Εισαγωγή") }
            Text(if (permissionGranted) "🔔 Ενεργές" else "🔕 Ανενεργές", color = if (permissionGranted) Color(0xFF8FD9B6) else Color(0xFFFFD28A), fontSize = 11.sp)
        }
        if (!permissionGranted) {
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF4A3A25))) {
                Row(Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Ενεργοποίησε τις ειδοποιήσεις για τις υπενθυμίσεις.", color = Color(0xFFFFE3B0), fontSize = 11.sp, modifier = Modifier.weight(1f))
                    TextButton(onClick = {
                        if (Build.VERSION.SDK_INT >= 33) permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }) { Text("Ενεργοποίηση") }
                }
            }
        }
        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF102743))) {
            Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Ειδοποιήσεις", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                if (Build.VERSION.SDK_INT >= 31) {
                    Text(
                        if (exactAlarmGranted) "✓ Ακριβής ώρα Android ενεργή" else "Χωρίς ειδική άδεια, το Android μπορεί να καθυστερεί ειδοποιήσεις.",
                        color = if (exactAlarmGranted) Color(0xFF8FD9B6) else Color(0xFFFFD28A),
                        fontSize = 10.sp
                    )
                    if (!exactAlarmGranted) Button(onClick = { requestExactAlarmAccess() }, modifier = Modifier.fillMaxWidth()) {
                        Text("Ρύθμιση ακριβούς ώρας")
                    }
                    if (exactAlarmMessage.isNotBlank()) Text(exactAlarmMessage, color = Color(0xFFB5CDE6), fontSize = 9.sp)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Μεμονωμένες", color = Color(0xFFB5CDE6), fontSize = 11.sp)
                    TextButton(onClick = {
                        onceNotifications = !onceNotifications
                        ReminderScheduler.setNotificationKindEnabled(context, "once", onceNotifications)
                    }) { Text(if (onceNotifications) "✓ Ενεργές" else "○ Ανενεργές", fontSize = 11.sp) }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Επαναλαμβανόμενες", color = Color(0xFFB5CDE6), fontSize = 11.sp)
                    TextButton(onClick = {
                        recurringNotifications = !recurringNotifications
                        ReminderScheduler.setNotificationKindEnabled(context, "recurring", recurringNotifications)
                    }) { Text(if (recurringNotifications) "✓ Ενεργές" else "○ Ανενεργές", fontSize = 11.sp) }
                }
                TextButton(onClick = { ReminderScheduler.sendTestNotification(context) }, enabled = permissionGranted) {
                    Text("Δοκιμή ειδοποίησης", fontSize = 11.sp)
                }
            }
        }
        Text("${visible.size} στοιχεία", color = Color(0xFFB5CDE6), fontSize = 11.sp)
        if (visible.isEmpty()) {
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF102743))) {
                Text(
                    when (filter) {
                        "today" -> "Τίποτα προγραμματισμένο για σήμερα."
                        "upcoming" -> "Δεν υπάρχουν επόμενες υπενθυμίσεις."
                        "completed" -> "Δεν υπάρχει ιστορικό."
                        else -> "Η λίστα είναι άδεια."
                    },
                    color = Color(0xFFB5CDE6), modifier = Modifier.padding(16.dp), fontSize = 12.sp
                )
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(visible, key = { it.id }) { item ->
                    val next = ReminderScheduler.nextOccurrenceAt(item, now)
                    val past = ReminderScheduler.isPastOneTime(item, now)
                    val target = next ?: if (past) runCatching {
                        LocalDate.parse(item.date).atTime(LocalTime.parse(item.time)).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
                    }.getOrNull() else null
                    Card(
                        shape = RoundedCornerShape(15.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF14365A))
                    ) {
                        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("${reminderCategories[item.category] ?: "🔔 Γενικά"}", color = Color(0xFFB5DFFF), fontSize = 10.sp)
                                Text(
                                    when {
                                        item.completed -> "Ολοκληρώθηκε"
                                        past -> "Πέρασε η ώρα"
                                        !item.enabled -> "Σε παύση"
                                        else -> "Ενεργή"
                                    },
                                    color = if (item.enabled && !item.completed && !past) Color(0xFF8FD9B6) else Color(0xFFFFD28A),
                                    fontSize = 10.sp
                                )
                            }
                            Text(item.title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            Text("${item.date} · ${item.time} · ${reminderRepeats[item.repeat]}", color = Color(0xFFD4E7F8), fontSize = 11.sp)
                            if (item.notes.isNotBlank()) Text(item.notes, color = Color(0xFFB5CDE6), fontSize = 11.sp)
                            if (target != null && item.enabled && !item.completed && !past) {
                                val seconds = ((target - now).coerceAtLeast(0L) / 1000L)
                                val hours = seconds / 3600
                                val minutes = (seconds % 3600) / 60
                                val remaining = seconds % 60
                                Text("Απομένουν ${hours}ω ${minutes.toString().padStart(2, '0')}λ ${remaining.toString().padStart(2, '0')}δ", color = Color(0xFF8FC8FF), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                if (item.repeat == "once" && !item.completed && !past) {
                                    TextButton(onClick = {
                                        val updated = item.copy(completed = true, enabled = false)
                                        database.saveReminder(updated); ReminderScheduler.cancel(context, item.id); reload()
                                    }) { Text("Έγινε", fontSize = 11.sp) }
                                }
                                TextButton(onClick = {
                                    val updated = if (item.completed) item.copy(completed = false, enabled = true) else item.copy(enabled = !item.enabled)
                                    database.saveReminder(updated); ReminderScheduler.schedule(context, updated); reload()
                                }) { Text(if (item.completed || !item.enabled) "Ενεργοποίηση" else "Παύση", fontSize = 11.sp) }
                                TextButton(onClick = { openEditor(item) }) { Text("Αλλαγή", fontSize = 11.sp) }
                                TextButton(onClick = { deleteId = item.id }) { Text("Διαγραφή", color = Color(0xFFFFA8B5), fontSize = 11.sp) }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEditor) {
        AlertDialog(
            onDismissRequest = { showEditor = false },
            title = { Text(if (editingId == null) "Νέα υπενθύμιση" else "Αλλαγή υπενθύμισης") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it.take(110) }, label = { Text("Τίτλος") }, singleLine = true)
                    OutlinedTextField(value = notes, onValueChange = { notes = it.take(500) }, label = { Text("Σημειώσεις") }, minLines = 2)
                    Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = {
                            val current = runCatching { LocalDate.parse(date) }.getOrDefault(LocalDate.now())
                            DatePickerDialog(context, { _, y, m, d -> date = LocalDate.of(y, m + 1, d).toString() },
                                current.year, current.monthValue - 1, current.dayOfMonth).show()
                        }) { Text("📅 ${date}") }
                        TextButton(onClick = {
                            val current = runCatching { LocalTime.parse(time) }.getOrDefault(LocalTime.now())
                            TimePickerDialog(context, { _, h, m -> time = "%02d:%02d".format(h, m) },
                                current.hour, current.minute, true).show()
                        }) { Text("◷ ${time}") }
                    }
                    Column {
                        Text("Επανάληψη", color = Color(0xFFB5CDE6), fontSize = 11.sp)
                        TextButton(onClick = { repeatMenu = true }) { Text(reminderRepeats[repeat] ?: repeat) }
                        DropdownMenu(expanded = repeatMenu, onDismissRequest = { repeatMenu = false }) {
                            reminderRepeats.forEach { (key, label) ->
                                DropdownMenuItem(text = { Text(label) }, onClick = { repeat = key; repeatMenu = false })
                            }
                        }
                    }
                    Column {
                        Text("Κατηγορία", color = Color(0xFFB5CDE6), fontSize = 11.sp)
                        TextButton(onClick = { categoryMenu = true }) { Text(reminderCategories[category] ?: category) }
                        DropdownMenu(expanded = categoryMenu, onDismissRequest = { categoryMenu = false }) {
                            reminderCategories.forEach { (key, label) ->
                                DropdownMenuItem(text = { Text(label) }, onClick = { category = key; categoryMenu = false })
                            }
                        }
                    }
                    if (editorError.isNotBlank()) Text(editorError, color = Color(0xFFFFA8B5), fontSize = 11.sp)
                }
            },
            confirmButton = { TextButton(onClick = { save() }) { Text("Αποθήκευση") } },
            dismissButton = { TextButton(onClick = { showEditor = false }) { Text("Άκυρο") } }
        )
    }

    if (deleteId != null) {
        AlertDialog(
            onDismissRequest = { deleteId = null },
            title = { Text("Διαγραφή υπενθύμισης;") },
            text = { Text("Η υπενθύμιση θα διαγραφεί οριστικά από αυτή τη συσκευή.") },
            confirmButton = {
                TextButton(onClick = {
                    val id = deleteId!!
                    database.deleteReminder(id)
                    ReminderScheduler.cancel(context, id)
                    deleteId = null
                    reload()
                }) { Text("Διαγραφή") }
            },
            dismissButton = { TextButton(onClick = { deleteId = null }) { Text("Άκυρο") } }
        )
    }
}
