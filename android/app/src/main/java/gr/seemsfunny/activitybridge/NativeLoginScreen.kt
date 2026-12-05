package gr.seemsfunny.activitybridge

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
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

@Composable
fun NativeLoginScreen(
    context: Context,
    title: String,
    onBack: () -> Unit,
    onSuccess: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val profiles = remember { mutableStateListOf<String>() }
    var selected by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var menuOpen by remember { mutableStateOf(false) }
    var loadingProfiles by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }

    fun loadProfiles() {
        if (loadingProfiles) return
        loadingProfiles = true
        scope.launch {
            try {
                val rows = withContext(Dispatchers.IO) { NativeAuthRepository.loginProfiles() }
                profiles.clear()
                profiles.addAll(rows)
                if (selected !in rows) selected = rows.firstOrNull().orEmpty()
                if (rows.isEmpty()) error = "Δεν βρέθηκαν εγκεκριμένα προφίλ."
            } catch (e: Exception) {
                error = e.message ?: "Δεν ήταν δυνατή η φόρτωση προφίλ."
            } finally { loadingProfiles = false }
        }
    }

    LaunchedEffect(Unit) { loadProfiles() }

    Column(
        modifier = Modifier.padding(horizontal = 18.dp, vertical = 22.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
            TextButton(onClick = onBack) { Text("‹ Εφαρμογές") }
        }
        Text(title, color = Color(0xFFF2F8FF), fontSize = 23.sp, fontWeight = FontWeight.Bold)
        Text("Σύνδεση με τον κοινό λογαριασμό seemsfunny", color = Color(0xFFB5CDE6), fontSize = 11.sp)
        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF102743))) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text("Προφίλ", color = Color(0xFFB5DFFF), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Box {
                    TextButton(onClick = { menuOpen = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(if (selected.isBlank()) "Επίλεξε προφίλ" else selected, color = Color.White)
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        profiles.forEach { name ->
                            DropdownMenuItem(text = { Text(name) }, onClick = { selected = name; menuOpen = false })
                        }
                    }
                }
                OutlinedTextField(
                    value = pin,
                    onValueChange = { pin = it.filter(Char::isDigit).take(8) },
                    label = { Text("PIN (4–8 ψηφία)") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        if (selected.isBlank() || pin.length !in 4..8 || loading) {
                            error = "Επίλεξε προφίλ και συμπλήρωσε PIN 4–8 ψηφίων."
                        } else {
                            loading = true
                            error = ""
                            scope.launch {
                                try {
                                    withContext(Dispatchers.IO) { NativeAuthRepository.login(context, selected, pin) }
                                    pin = ""
                                    onSuccess()
                                } catch (e: Exception) {
                                    error = e.message ?: "Αποτυχία σύνδεσης."
                                } finally { loading = false }
                            }
                        }
                    },
                    enabled = !loading && selected.isNotBlank() && pin.length in 4..8,
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (loading) "Σύνδεση…" else "Σύνδεση") }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { loadProfiles() }, enabled = !loadingProfiles) {
                        Text(if (loadingProfiles) "Φόρτωση…" else "↻ Ανανέωση προφίλ")
                    }
                    TextButton(onClick = { pin = ""; error = "" }) { Text("Καθαρισμός") }
                }
                if (error.isNotBlank()) Text(error, color = Color(0xFFFFA8B5), fontSize = 11.sp)
            }
        }
        Text("Το PIN δεν αποθηκεύεται. Το token σύνδεσης φυλάσσεται κρυπτογραφημένο με Android Keystore.", color = Color(0xFF91AAC4), fontSize = 10.sp)
    }
}
