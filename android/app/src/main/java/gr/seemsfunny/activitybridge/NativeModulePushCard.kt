package gr.seemsfunny.activitybridge

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun NativeModulePushCard(
    title: String,
    enabled: Boolean,
    busy: Boolean,
    message: String,
    prerequisite: String,
    onEnable: () -> Unit,
    onTest: () -> Unit,
    onDisable: () -> Unit
) {
    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF102743))) {
        Column(
            Modifier.fillMaxWidth().padding(11.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            Text(
                if (enabled) "✓ Οι native ειδοποιήσεις είναι ενεργές." else "○ Οι native ειδοποιήσεις είναι ανενεργές.",
                color = if (enabled) Color(0xFF65D6A4) else Color(0xFFB5CDE6),
                fontSize = 10.sp
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(onClick = onEnable, enabled = !busy && !enabled, modifier = Modifier.weight(1f)) {
                    Text("Ενεργοποίηση", fontSize = 10.sp)
                }
                Button(onClick = onTest, enabled = !busy && enabled, modifier = Modifier.weight(1f)) {
                    Text("Δοκιμή", fontSize = 10.sp)
                }
                Button(onClick = onDisable, enabled = !busy && enabled, modifier = Modifier.weight(1f)) {
                    Text("Κλείσιμο", fontSize = 10.sp)
                }
            }
            if (busy) Text("Επεξεργασία…", color = Color(0xFF8FC8FF), fontSize = 10.sp)
            if (message.isNotBlank()) Text(message, color = Color(0xFFB5CDE6), fontSize = 10.sp)
            Text(prerequisite, color = Color(0xFF91AAC4), fontSize = 9.sp)
        }
    }
}
