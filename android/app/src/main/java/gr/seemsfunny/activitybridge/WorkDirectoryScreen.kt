package gr.seemsfunny.activitybridge

import android.content.Context
import android.graphics.BitmapFactory
import android.util.Base64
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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.Normalizer
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val workRoles = linkedMapOf(
    "driver" to "Οδηγοί",
    "warehouse" to "Αποθήκη",
    "accounting" to "Λογιστήριο",
    "other" to "Λοιπό προσωπικό"
)

@Composable
fun WorkDirectoryScreen(
    context: Context,
    mode: String,
    onBack: () -> Unit,
    onLogout: () -> Unit
) {
    var snapshot by remember { mutableStateOf(NativeWorkRepository.load(context)) }
    var photos by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var loading by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var search by rememberSaveable { mutableStateOf("") }
    var selectedStaff by rememberSaveable { mutableStateOf("") }
    var leaveKind by rememberSaveable { mutableStateOf("week") }
    var showLeaveConfirm by remember { mutableStateOf(false) }
    var editDialog by remember { mutableStateOf(false) }
    var editId by remember { mutableStateOf<String?>(null) }
    var editName by remember { mutableStateOf("") }
    var editRole by remember { mutableStateOf("other") }
    var editActive by remember { mutableStateOf(true) }
    var roleMenu by remember { mutableStateOf(false) }
    var deleteLeave by remember { mutableStateOf<WorkLeave?>(null) }
    val scope = rememberCoroutineScope()
    val isStaffMode = mode == "staff"

    fun reload() {
        if (loading) return
        loading = true
        scope.launch {
            try {
                snapshot = withContext(Dispatchers.IO) { NativeWorkRepository.refresh(context) }
                photos = withContext(Dispatchers.IO) { NativeWorkRepository.photos(context) }
                status = if (snapshot.syncPending) "Ο συγχρονισμός μητρώου με τις Προβλέψεις εκκρεμεί." else "Ενημερώθηκε."
                error = ""
            } catch (e: Exception) {
                error = e.message ?: "Δεν ήταν δυνατή η φόρτωση."
                status = "Προβολή τελευταίων αποθηκευμένων στοιχείων."
            } finally { loading = false }
        }
    }

    fun openEdit(staff: WorkStaff? = null) {
        editId = staff?.id
        editName = staff?.name.orEmpty()
        editRole = staff?.role ?: "other"
        editActive = staff?.active ?: true
        editDialog = true
    }

    fun saveStaff() {
        val name = editName.trim().replace(Regex("\\\\s+"), " ")
        if (name.length !in 2..60) { error = "Το όνομα πρέπει να έχει 2–60 χαρακτήρες."; return }
        if (busy) return
        busy = true
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    NativeWorkRepository.saveStaff(context, editId, name, editRole, if (snapshot.isAdmin) editActive else true)
                }
                editDialog = false
                reload()
                status = "Αποθηκεύτηκε."
            } catch (e: Exception) { error = e.message ?: "Αποτυχία αποθήκευσης." }
            finally { busy = false }
        }
    }

    LaunchedEffect(Unit) { reload() }

    val normalizedSearch = normalizeWorkSearch(search)
    val today = runCatching { LocalDate.parse(snapshot.serverDate) }.getOrDefault(LocalDate.now())
    val byId = snapshot.staff.associateBy { it.id }
    val onLeave = snapshot.leaves.filter { it.startDate <= snapshot.serverDate && it.endDate >= snapshot.serverDate }

    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("‹ Εφαρμογές") }
            Text(if (isStaffMode) "Προσωπικό" else "Άδειες", color = Color(0xFFF2F8FF), fontSize = 21.sp, fontWeight = FontWeight.Bold)
            Row {
                TextButton(onClick = { reload() }, enabled = !loading) { Text("↻") }
                TextButton(onClick = onLogout) { Text("Έξοδος") }
            }
        }
        if (error.isNotBlank()) Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF4A2935))) {
            Text(error, modifier = Modifier.padding(10.dp), color = Color(0xFFFFD6DE), fontSize = 11.sp)
        }
        if (status.isNotBlank()) Text(status, color = Color(0xFF91AAC4), fontSize = 10.sp)

        if (isStaffMode) {
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF102743))) {
                Column(Modifier.fillMaxWidth().padding(11.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text("Κοινό μητρώο", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text("${snapshot.staff.count { it.active }} ενεργοί εργαζόμενοι", color = Color(0xFFB5CDE6), fontSize = 10.sp)
                    Button(onClick = { openEdit() }, modifier = Modifier.fillMaxWidth()) { Text("+ Νέος εργαζόμενος") }
                    OutlinedTextField(value = search, onValueChange = { search = it }, label = { Text("Αναζήτηση ονόματος") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            }
            workRoles.forEach { (role, label) ->
                val staff = snapshot.staff.filter { it.role == role && normalizeWorkSearch(it.name).contains(normalizedSearch) }
                if (staff.isNotEmpty()) {
                    Text("${label} · ${staff.size}", color = Color(0xFFE7F3FF), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    staff.forEach { person ->
                        Card(colors = CardDefaults.cardColors(containerColor = if (person.active) Color(0xFF173B61) else Color(0xFF102743))) {
                            Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                                WorkAvatar(person.name, photos[person.id])
                                Column(Modifier.weight(1f)) {
                                    Text(person.name, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                    Text(if (person.active) label else "Ανενεργός", color = Color(0xFFB5CDE6), fontSize = 10.sp)
                                }
                                if (snapshot.isAdmin) TextButton(onClick = { openEdit(person) }) { Text("Αλλαγή") }
                            }
                        }
                    }
                }
            }
        } else {
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF102743))) {
                Column(Modifier.fillMaxWidth().padding(11.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Σήμερα · ${today.format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale("el", "GR")))}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    if (onLeave.isEmpty()) Text("Κανείς σε άδεια.", color = Color(0xFFB5CDE6), fontSize = 11.sp)
                    onLeave.forEach { leave ->
                        val person = byId[leave.staffId]
                        if (person != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            WorkAvatar(person.name, photos[person.id])
                            Text(person.name, color = Color.White, fontSize = 12.sp)
                            Text("Σε άδεια", color = Color(0xFFFFD28A), fontSize = 10.sp)
                        }
                    }
                }
            }
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF173B61))) {
                Column(Modifier.fillMaxWidth().padding(11.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text("Νέα άδεια", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text("Επίλεξε εργαζόμενο", color = Color(0xFFB5CDE6), fontSize = 10.sp)
                    snapshot.staff.filter { it.active }.forEach { person ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            WorkAvatar(person.name, photos[person.id])
                            TextButton(onClick = { selectedStaff = person.id }) {
                                Text(if (selectedStaff == person.id) "● ${person.name}" else person.name, color = if (selectedStaff == person.id) Color(0xFF8FC8FF) else Color.White)
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        Button(onClick = { leaveKind = "week" }, modifier = Modifier.weight(1f)) { Text(if (leaveKind == "week") "✓ 5 ημέρες" else "5 ημέρες") }
                        Button(onClick = { leaveKind = "day" }, modifier = Modifier.weight(1f)) { Text(if (leaveKind == "day") "✓ 1 ημέρα" else "1 ημέρα") }
                    }
                    Text(if (leaveKind == "week") "Δευτέρα έως Παρασκευή · αυτόματη εβδομάδα" else "Σήμερα · ${snapshot.serverDate}", color = Color(0xFFB5CDE6), fontSize = 10.sp)
                    Button(onClick = { showLeaveConfirm = true }, enabled = selectedStaff.isNotBlank() && !busy, modifier = Modifier.fillMaxWidth()) { Text("Καταχώριση άδειας") }
                }
            }
            Text("Ιστορικό αδειών", color = Color(0xFFE7F3FF), fontSize = 14.sp, fontWeight = FontWeight.Bold)
            if (snapshot.leaves.isEmpty()) Text("Δεν έχουν καταχωριστεί άδειες.", color = Color(0xFFB5CDE6), fontSize = 11.sp)
            snapshot.leaves.forEach { leave ->
                val person = byId[leave.staffId]
                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF102743))) {
                    Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(person?.name ?: "Παλαιά εγγραφή", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                            Text(
                                if (leave.startDate == leave.endDate) leave.startDate else "${leave.startDate} – ${leave.endDate}",
                                color = Color(0xFFB5CDE6), fontSize = 10.sp
                            )
                        }
                        Text("${leave.daysCount} ημέρες", color = Color(0xFF8FC8FF), fontSize = 10.sp)
                        if (snapshot.isAdmin) TextButton(onClick = { deleteLeave = leave }) { Text("Διαγραφή", color = Color(0xFFFFA8B5)) }
                    }
                }
            }
        }
    }

    if (editDialog) {
        AlertDialog(
            onDismissRequest = { editDialog = false },
            title = { Text(if (editId == null) "Νέος εργαζόμενος" else "Επεξεργασία προσωπικού") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = editName, onValueChange = { editName = it.take(60) }, label = { Text("Όνομα") }, singleLine = true)
                    Box {
                        TextButton(onClick = { roleMenu = true }) { Text(workRoles[editRole] ?: "Λοιπό προσωπικό") }
                        DropdownMenu(expanded = roleMenu, onDismissRequest = { roleMenu = false }) {
                            workRoles.forEach { (key, label) -> DropdownMenuItem(text = { Text(label) }, onClick = { editRole = key; roleMenu = false }) }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Ενεργός", color = Color.White)
                        Switch(checked = if (snapshot.isAdmin) editActive else true, onCheckedChange = { editActive = it }, enabled = snapshot.isAdmin)
                    }
                }
            },
            confirmButton = { TextButton(onClick = { saveStaff() }, enabled = !busy) { Text("Αποθήκευση") } },
            dismissButton = { TextButton(onClick = { editDialog = false }) { Text("Άκυρο") } }
        )
    }

    if (showLeaveConfirm) {
        val person = snapshot.staff.firstOrNull { it.id == selectedStaff }
        AlertDialog(
            onDismissRequest = { showLeaveConfirm = false },
            title = { Text("Καταχώριση άδειας;") },
            text = { Text("${person?.name ?: "Εργαζόμενος"} · ${if (leaveKind == "week") "5 εργάσιμες ημέρες" else "1 ημέρα"}") },
            confirmButton = {
                TextButton(onClick = {
                    val id = selectedStaff
                    showLeaveConfirm = false
                    busy = true
                    scope.launch {
                        try {
                            withContext(Dispatchers.IO) { NativeWorkRepository.addLeave(context, id, leaveKind) }
                            selectedStaff = ""
                            reload()
                            status = "Η άδεια καταχωρίστηκε."
                        } catch (e: Exception) { error = e.message ?: "Αποτυχία καταχώρισης." }
                        finally { busy = false }
                    }
                }) { Text("Καταχώριση") }
            },
            dismissButton = { TextButton(onClick = { showLeaveConfirm = false }) { Text("Άκυρο") } }
        )
    }

    deleteLeave?.let { leave ->
        AlertDialog(
            onDismissRequest = { deleteLeave = null },
            title = { Text("Διαγραφή άδειας;") },
            text = { Text("Η εγγραφή θα διαγραφεί οριστικά.") },
            confirmButton = {
                TextButton(onClick = {
                    deleteLeave = null
                    busy = true
                    scope.launch {
                        try {
                            withContext(Dispatchers.IO) { NativeWorkRepository.deleteLeave(context, leave.id) }
                            reload()
                            status = "Η άδεια διαγράφηκε."
                        } catch (e: Exception) { error = e.message ?: "Αποτυχία διαγραφής." }
                        finally { busy = false }
                    }
                }) { Text("Διαγραφή") }
            },
            dismissButton = { TextButton(onClick = { deleteLeave = null }) { Text("Άκυρο") } }
        )
    }
}

@Composable
private fun WorkAvatar(name: String, dataUrl: String?) {
    val bitmap = remember(dataUrl) {
        runCatching {
            val encoded = dataUrl?.substringAfter("base64,") ?: return@runCatching null
            val bytes = Base64.decode(encoded, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        }.getOrNull()
    }
    if (bitmap != null) {
        Image(bitmap, contentDescription = null, modifier = Modifier.size(42.dp).clip(CircleShape))
    } else {
        Box(Modifier.size(42.dp).clip(CircleShape), contentAlignment = Alignment.Center) {
            Text(name.take(1).uppercase(), color = Color(0xFF8FC8FF), fontWeight = FontWeight.Bold)
        }
    }
}

private fun normalizeWorkSearch(value: String): String =
    Normalizer.normalize(value.trim(), Normalizer.Form.NFD)
        .replace(Regex("\\\\p{M}"), "")
        .lowercase(Locale("el", "GR"))
        .replace('ς', 'σ')
