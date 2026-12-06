package gr.seemsfunny.activitybridge

import android.content.Context
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging

@Composable
fun AdminScreen(context: Context, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var authenticated by remember { mutableStateOf(!NativeAuthRepository.adminToken(context).isNullOrBlank()) }
    var pin by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<JSONObject?>(null) }
    var action by remember { mutableStateOf("status") }
    var confirmRepair by remember { mutableStateOf(false) }
    var confirmBackup by remember { mutableStateOf(false) }
    var backupCoreDb by remember { mutableStateOf(false) }
    var backupDromologiaDb by remember { mutableStateOf(false) }
    var backupStorage by remember { mutableStateOf(false) }
    var backupFunctions by remember { mutableStateOf(false) }
    var backupGitHub by remember { mutableStateOf(false) }
    var auditBusy by remember { mutableStateOf(false) }
    var auditError by remember { mutableStateOf("") }
    var appHealth by remember { mutableStateOf(emptyList<NativeAppHealth>()) }
    var versions by remember { mutableStateOf(emptyList<NativeRepoVersion>()) }
    var versionsLoaded by remember { mutableStateOf(false) }
    var pushBusy by remember { mutableStateOf(false) }
    var adminPushEnabled by remember { mutableStateOf(false) }
    val adminPushDisabledKinds = remember { mutableStateListOf<String>() }
    var pushMessage by remember { mutableStateOf("") }

    fun runAction(name: String, confirm: Boolean = false) {
        if (busy) return
        busy = true
        action = name
        error = ""
        scope.launch {
            try {
                result = withContext(Dispatchers.IO) { NativeAuthRepository.adminAction(context, name, confirm) }
            } catch (e: Exception) {
                error = e.message ?: "Η εργασία απέτυχε."
                if (error.contains("Απαιτείται νέα σύνδεση")) authenticated = false
            } finally { busy = false }
        }
    }

    fun checkApps() {
        if (auditBusy) return
        auditBusy = true
        auditError = ""
        scope.launch {
            try {
                appHealth = withContext(Dispatchers.IO) { NativeAdminRepository.checkPublishedApps() }
            } catch (e: Exception) {
                auditError = e.message ?: "Ο έλεγχος εφαρμογών απέτυχε."
            } finally { auditBusy = false }
        }
    }

    fun loadVersions() {
        if (auditBusy) return
        auditBusy = true
        auditError = ""
        scope.launch {
            try {
                versions = withContext(Dispatchers.IO) { NativeAdminRepository.latestVersions() }
                versionsLoaded = true
            } catch (e: Exception) {
                auditError = e.message ?: "Δεν φορτώθηκαν οι εκδόσεις GitHub."
            } finally { auditBusy = false }
        }
    }

    fun loadAdminPushStatus() {
        scope.launch {
            try {
                val status = withContext(Dispatchers.IO) { NativeVoltesRepository.fcm(context, "status") }
                adminPushEnabled = status.optBoolean("adminBackupEnabled")
                adminPushDisabledKinds.clear()
                val disabled = status.optJSONArray("adminBackupDisabledKinds") ?: org.json.JSONArray()
                for (i in 0 until disabled.length()) disabled.optString(i).takeIf { it.isNotBlank() }?.let { adminPushDisabledKinds.add(it) }
            } catch (e: Exception) {
                adminPushEnabled = false
                pushMessage = if (e.message?.contains("Device credentials rejected") == true) "" else e.message ?: "Δεν φορτώθηκε η κατάσταση ειδοποιήσεων Admin."
            }
        }
    }

    fun enableAdminPush() {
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
                            NativeVoltesRepository.fcm(context, "register", token, includePredictionsSession = false)
                            NativeVoltesRepository.fcm(context, "adminBackupEnabled", enabled = true)
                        }
                        adminPushEnabled = true
                        pushMessage = "Οι ειδοποιήσεις Backup Admin ενεργοποιήθηκαν."
                        loadAdminPushStatus()
                    } catch (e: Exception) {
                        pushMessage = e.message ?: "Δεν ενεργοποιήθηκαν οι ειδοποιήσεις Admin."
                    } finally { pushBusy = false }
                }
            }
            .addOnFailureListener { e ->
                pushBusy = false
                pushMessage = e.message ?: "Δεν λήφθηκε Firebase device token."
            }
    }

    val adminPushPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) enableAdminPush() else pushMessage = "Δεν δόθηκε άδεια ειδοποιήσεων Android."
    }

    fun requestAdminPush() {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            adminPushPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else enableAdminPush()
    }

    fun testAdminPush() {
        if (pushBusy) return
        pushBusy = true
        scope.launch {
            try {
                withContext(Dispatchers.IO) { NativeVoltesRepository.fcm(context, "adminBackupTest") }
                pushMessage = "Στάλθηκε δοκιμαστική ειδοποίηση Admin."
            } catch (e: Exception) {
                pushMessage = e.message ?: "Η δοκιμή ειδοποίησης Admin απέτυχε."
            } finally { pushBusy = false }
        }
    }

    fun saveAdminPushPreferences() {
        if (pushBusy || !adminPushEnabled) return
        pushBusy = true
        scope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    NativeVoltesRepository.fcm(context, "adminBackupPreferences", disabledKinds = adminPushDisabledKinds.toList())
                }
                adminPushDisabledKinds.clear()
                val values = result.optJSONArray("adminBackupDisabledKinds") ?: org.json.JSONArray()
                for (i in 0 until values.length()) values.optString(i).takeIf { it.isNotBlank() }?.let { adminPushDisabledKinds.add(it) }
                pushMessage = "Οι προτιμήσεις ειδοποιήσεων Admin αποθηκεύτηκαν."
            } catch (e: Exception) {
                pushMessage = e.message ?: "Δεν αποθηκεύτηκαν οι προτιμήσεις ειδοποιήσεων."
            } finally { pushBusy = false }
        }
    }

    fun disableAdminPush() {
        if (pushBusy) return
        pushBusy = true
        scope.launch {
            try {
                withContext(Dispatchers.IO) { NativeVoltesRepository.fcm(context, "adminBackupEnabled", enabled = false) }
                adminPushEnabled = false
                pushMessage = "Οι ειδοποιήσεις Backup Admin απενεργοποιήθηκαν."
            } catch (e: Exception) {
                pushMessage = e.message ?: "Δεν απενεργοποιήθηκαν οι ειδοποιήσεις Admin."
            } finally { pushBusy = false }
        }
    }

    LaunchedEffect(authenticated) {
        if (authenticated) { runAction("status"); loadAdminPushStatus() }
    }

    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = onBack) { Text("‹ Εφαρμογές") }
            Text("Admin", color = Color(0xFFF2F8FF), fontSize = 22.sp, fontWeight = FontWeight.Bold)
            if (authenticated) TextButton(onClick = {
                scope.launch { runCatching { withContext(Dispatchers.IO) { NativeVoltesRepository.fcm(context, "adminBackupEnabled", enabled = false) } }; withContext(Dispatchers.IO) { NativeAuthRepository.adminLogout(context) }; authenticated = false; adminPushEnabled = false; result = null }
            }) { Text("Έξοδος") }
        }
        if (!authenticated) {
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF102743))) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Σύνδεση διαχειριστή", color = Color.White, fontWeight = FontWeight.Bold)
                    Text("Χρησιμοποίησε το PIN του λογαριασμού Προβλέψεων του Admin.", color = Color(0xFFB5CDE6), fontSize = 11.sp)
                    OutlinedTextField(
                        value = pin,
                        onValueChange = { pin = it.filter(Char::isDigit).take(8) },
                        label = { Text("PIN Admin") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(onClick = {
                        if (pin.length !in 4..8 || busy) { error = "PIN 4–8 ψηφίων."; return@Button }
                        busy = true
                        error = ""
                        scope.launch {
                            try {
                                withContext(Dispatchers.IO) { NativeAuthRepository.adminLogin(context, pin) }
                                pin = ""
                                authenticated = true
                            } catch (e: Exception) { error = e.message ?: "Αποτυχία σύνδεσης." }
                            finally { busy = false }
                        }
                    }, enabled = !busy && pin.length in 4..8, modifier = Modifier.fillMaxWidth()) {
                        Text(if (busy) "Σύνδεση…" else "Σύνδεση")
                    }
                }
            }
        } else {
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF173B61))) {
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Συντήρηση συστήματος", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text("Οι εργασίες εκτελούνται από ασφαλή server-side διαδικασία. Η επισκευή μπορεί να αλλάξει δεδομένα.", color = Color(0xFFB5CDE6), fontSize = 10.sp)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button(onClick = { runAction("status") }, enabled = !busy, modifier = Modifier.weight(1f)) { Text("Κατάσταση") }
                        Button(onClick = { runAction("check") }, enabled = !busy, modifier = Modifier.weight(1f)) { Text("Έλεγχος") }
                    }
                    Button(onClick = { confirmRepair = true }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("Επισκευή συστήματος") }
                }
            }
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF102743))) {
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text("Αντίγραφα ασφαλείας", color = Color.White, fontWeight = FontWeight.Bold)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button(onClick = { runAction("backup_status") }, enabled = !busy, modifier = Modifier.weight(1f)) { Text("Κατάσταση backup") }
                        Button(onClick = { backupCoreDb = false; backupDromologiaDb = false; backupStorage = false; backupFunctions = false; backupGitHub = false; confirmBackup = true }, enabled = !busy, modifier = Modifier.weight(1f)) { Text("Επιβεβαίωση") }
                    }
                }
            }
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF102743))) {
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text("Native ειδοποιήσεις Admin", color = Color.White, fontWeight = FontWeight.Bold)
                    Text(if (adminPushEnabled) "✓ Ενεργές ειδοποιήσεις αντιγράφων ασφαλείας" else "○ Ανενεργές ειδοποιήσεις αντιγράφων ασφαλείας", color = if (adminPushEnabled) Color(0xFF65D6A4) else Color(0xFFB5CDE6), fontSize = 11.sp)
                    if (adminPushEnabled) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = !adminPushDisabledKinds.contains("backup"), onCheckedChange = { enabled ->
                                if (enabled) adminPushDisabledKinds.remove("backup") else if (!adminPushDisabledKinds.contains("backup")) adminPushDisabledKinds.add("backup")
                            })
                            Text("Εβδομαδιαία υπενθύμιση Backup", color = Color(0xFFB5DFFF), fontSize = 10.sp)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = !adminPushDisabledKinds.contains("health"), onCheckedChange = { enabled ->
                                if (enabled) adminPushDisabledKinds.remove("health") else if (!adminPushDisabledKinds.contains("health")) adminPushDisabledKinds.add("health")
                            })
                            Text("Ειδοποιήσεις ελέγχου υγείας συστήματος", color = Color(0xFFB5DFFF), fontSize = 10.sp)
                        }
                        Button(onClick = { saveAdminPushPreferences() }, enabled = !pushBusy, modifier = Modifier.fillMaxWidth()) { Text("Αποθήκευση προτιμήσεων") }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button(onClick = { requestAdminPush() }, enabled = !pushBusy && !adminPushEnabled, modifier = Modifier.weight(1f)) { Text("Ενεργοποίηση") }
                        Button(onClick = { testAdminPush() }, enabled = !pushBusy && adminPushEnabled, modifier = Modifier.weight(1f)) { Text("Δοκιμή") }
                        Button(onClick = { disableAdminPush() }, enabled = !pushBusy && adminPushEnabled, modifier = Modifier.weight(1f)) { Text("Κλείσιμο") }
                    }
                    if (pushBusy) Text("Επεξεργασία ειδοποιήσεων…", color = Color(0xFF8FC8FF), fontSize = 10.sp)
                    if (pushMessage.isNotBlank()) Text(pushMessage, color = Color(0xFFB5CDE6), fontSize = 10.sp)
                    Text("Απαιτείται Firebase Android configuration και ενεργή εγκεκριμένη σύνδεση Admin στις Προβλέψεις.", color = Color(0xFFB5CDE6), fontSize = 10.sp)
                }
            }
            if (busy) Text("Εκτέλεση: $action…", color = Color(0xFF8FC8FF), fontSize = 11.sp)

            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF102743))) {
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text("Έλεγχος εφαρμογών", color = Color.White, fontWeight = FontWeight.Bold)
                    Text("Έλεγχος διαθεσιμότητας των 12 δημοσιευμένων εφαρμογών και των δύο παιχνιδιών που διατηρούνται.", color = Color(0xFFB5CDE6), fontSize = 10.sp)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button(onClick = { checkApps() }, enabled = !auditBusy, modifier = Modifier.weight(1f)) { Text("Έλεγχος") }
                        Button(onClick = { loadVersions() }, enabled = !auditBusy, modifier = Modifier.weight(1f)) { Text("Ενημερώσεις GitHub") }
                    }
                    if (appHealth.isNotEmpty()) {
                        val good = appHealth.count { it.statusCode in 200..299 }
                        Text("$good/${appHealth.size} εφαρμογές διαθέσιμες μέσω HTTP", color = if (good == appHealth.size) Color(0xFF65D6A4) else Color(0xFFFFC078), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        appHealth.forEach { item ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(item.title, color = Color(0xFFE7F3FF), fontSize = 11.sp, modifier = Modifier.weight(1f))
                                Text(item.statusCode?.toString() ?: item.error ?: "—", color = if (item.statusCode in 200..299) Color(0xFF65D6A4) else Color(0xFFFFA8B5), fontSize = 11.sp)
                            }
                        }
                    }
                    if (versionsLoaded) {
                        Text("Τελευταίες ενημερώσεις (${versions.size})", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                        versions.take(15).forEach { repo ->
                            Text("${repo.name} · ενημέρωση ${repo.pushedAt.take(10)}", color = Color(0xFFB5CDE6), fontSize = 10.sp)
                        }
                    }
                    if (auditBusy) Text("Έλεγχος…", color = Color(0xFF8FC8FF), fontSize = 10.sp)
                    if (auditError.isNotBlank()) Text(auditError, color = Color(0xFFFFA8B5), fontSize = 10.sp)
                }
            }
            result?.let { json ->
                Text("Αποτέλεσμα: $action", color = Color(0xFFE7F3FF), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF0C223D))) {
                    Text(json.toString(2), color = Color(0xFFD4E7F8), fontSize = 10.sp, modifier = Modifier.padding(10.dp))
                }
            }
        }
        if (error.isNotBlank()) Text(error, color = Color(0xFFFFA8B5), fontSize = 11.sp)
    }

    if (confirmRepair) {
        AlertDialog(
            onDismissRequest = { confirmRepair = false },
            title = { Text("Επισκευή συστήματος;") },
            text = { Text("Η διαδικασία μπορεί να διορθώσει ασυνέπειες στη βάση. Εκτέλεσέ την μόνο αφού ελέγξεις πρώτα την κατάσταση.") },
            confirmButton = {
                TextButton(onClick = { confirmRepair = false; runAction("repair") }) { Text("Εκτέλεση επισκευής") }
            },
            dismissButton = { TextButton(onClick = { confirmRepair = false }) { Text("Άκυρο") } }
        )
    }

    if (confirmBackup) {
        AlertDialog(
            onDismissRequest = { confirmBackup = false },
            title = { Text("Επιβεβαίωση backup;") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Η επιβεβαίωση καταγράφεται μόνο αφού ελέγξεις τα αντίγραφα εκτός Supabase.")
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Checkbox(checked = backupCoreDb, onCheckedChange = { backupCoreDb = it })
                        Text("Κεντρική βάση Supabase")
                    }
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Checkbox(checked = backupDromologiaDb, onCheckedChange = { backupDromologiaDb = it })
                        Text("Βάση Δρομολογίων")
                    }
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Checkbox(checked = backupStorage, onCheckedChange = { backupStorage = it })
                        Text("Supabase Storage")
                    }
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Checkbox(checked = backupFunctions, onCheckedChange = { backupFunctions = it })
                        Text("Edge Functions και ρυθμίσεις")
                    }
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Checkbox(checked = backupGitHub, onCheckedChange = { backupGitHub = it })
                        Text("GitHub repositories και secrets")
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = backupCoreDb && backupDromologiaDb && backupStorage && backupFunctions && backupGitHub,
                    onClick = { confirmBackup = false; runAction("backup_confirm", true) }
                ) { Text("Επιβεβαίωση") }
            },
            dismissButton = { TextButton(onClick = { confirmBackup = false }) { Text("Άκυρο") } }
        )
    }
}
