package gr.seemsfunny.activitybridge

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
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

    LaunchedEffect(authenticated) {
        if (authenticated) runAction("status")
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

    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = onBack) { Text("‹ Εφαρμογές") }
            Text("Admin", color = Color(0xFFF2F8FF), fontSize = 22.sp, fontWeight = FontWeight.Bold)
            if (authenticated) TextButton(onClick = {
                scope.launch { withContext(Dispatchers.IO) { NativeAuthRepository.adminLogout(context) }; authenticated = false; result = null }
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
                    onClick = { confirmBackup = false; backupSql = false; backupFiles = false; backupCode = false; runAction("backup_confirm", true) }
                ) { Text("Επιβεβαίωση") }
            },
            dismissButton = { TextButton(onClick = { confirmBackup = false; backupSql = false; backupFiles = false; backupCode = false }) { Text("Άκυρο") } }
        )
    }
}
