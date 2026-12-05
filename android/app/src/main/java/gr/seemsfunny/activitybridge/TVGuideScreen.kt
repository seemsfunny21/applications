package gr.seemsfunny.activitybridge

import android.app.DatePickerDialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun TVGuideScreen(context: Context = LocalContext.current, onBack: () -> Unit) {
    var snapshot by remember { mutableStateOf(TVGuideRepository.cachedSnapshot(context)) }
    var movies by remember { mutableStateOf(snapshot?.let { TVGuideRepository.cachedMovies(context, it) } ?: emptyMap()) }
    var selectedDate by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    var loading by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    val expanded = remember { mutableStateListOf<String>() }
    val scope = rememberCoroutineScope()
    val today = LocalDate.now()

    fun refresh(force: Boolean) {
        if (loading) return
        loading = true
        error = ""
        scope.launch {
            try {
                val fresh = TVGuideRepository.refresh(context, force)
                if (fresh != null) {
                    snapshot = fresh
                    movies = TVGuideRepository.cachedMovies(context, fresh)
                    status = "Πηγή: ${fresh.source} · Ενημέρωση: ${formatTVDate(fresh.at)}"
                } else {
                    error = "Δεν υπάρχει διαθέσιμο επαληθευμένο πρόγραμμα."
                }
            } catch (e: Exception) {
                error = e.message ?: "Δεν ήταν δυνατή η ενημέρωση."
            } finally {
                loading = false
            }
        }
    }

    LaunchedEffect(Unit) {
        snapshot?.let {
            movies = TVGuideRepository.cachedMovies(context, it)
            status = "Πηγή: ${it.source} · Ενημέρωση: ${formatTVDate(it.at)}"
        }
        refresh(true)
        while (true) {
            delay(60_000)
            now = System.currentTimeMillis()
            if (LocalDate.now() != today) selectedDate = LocalDate.now().toString()
            if (System.currentTimeMillis() - (snapshot?.at ?: 0L) >= 15 * 60 * 1000L) refresh(false)
        }
    }

    val date = runCatching { LocalDate.parse(selectedDate) }.getOrDefault(LocalDate.now())
    val isToday = date == LocalDate.now()
    val rows = snapshot?.let { TVGuideRepository.programsForDate(it, date) }.orEmpty()
    val channelIds = snapshot?.channels?.keys?.filter { id -> rows.any { it.channelId == id } }
        ?.sortedBy { snapshot?.channels?.get(it).orEmpty() }.orEmpty()
    val filmRows = rows.filter { TVGuideRepository.isMovieCandidate(it, movies) }
        .distinctBy { TVGuideRepository.movieKey(it) }
        .sortedWith(
            compareByDescending<TVProgram> { movies[TVGuideRepository.movieKey(it)]?.rating ?: 0.0 }
                .thenBy { it.start }
        )

    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("‹ Εφαρμογές") }
            Text("Πρόγραμμα TV", color = Color(0xFFF2F8FF), fontSize = 20.sp, fontWeight = FontWeight.Bold)
            TextButton(onClick = { refresh(true) }, enabled = !loading) { Text(if (loading) "…" else "↻") }
        }
        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF102743))) {
            Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = {
                        selectedDate = date.minusDays(1).toString()
                        expanded.clear()
                    }) { Text("‹") }
                    TextButton(onClick = {
                        DatePickerDialog(
                            context,
                            { _, year, month, day -> selectedDate = LocalDate.of(year, month + 1, day).toString(); expanded.clear() },
                            date.year, date.monthValue - 1, date.dayOfMonth
                        ).show()
                    }) { Text(date.format(DateTimeFormatter.ofPattern("EEEE d/M", Locale("el", "GR"))), color = Color.White, fontWeight = FontWeight.Bold) }
                    TextButton(onClick = {
                        selectedDate = date.plusDays(1).toString()
                        expanded.clear()
                    }) { Text("›") }
                }
                Button(onClick = { selectedDate = LocalDate.now().toString(); expanded.clear() }, modifier = Modifier.fillMaxWidth()) { Text("Σήμερα") }
            }
        }
        if (status.isNotBlank()) Text(status, color = Color(0xFF91AAC4), fontSize = 10.sp)
        if (loading) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        if (error.isNotBlank()) {
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF4A2935))) {
                Text(error, modifier = Modifier.padding(12.dp), color = Color(0xFFFFD6DE), fontSize = 11.sp)
            }
        }

        Text(if (isToday) "Κανάλια · Τώρα και μετά" else "Πρόγραμμα καναλιών", color = Color(0xFFE7F3FF), fontSize = 15.sp, fontWeight = FontWeight.Bold)
        if (snapshot == null || rows.isEmpty()) {
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF102743))) {
                Text("Δεν υπάρχουν στοιχεία για την επιλεγμένη ημερομηνία.", modifier = Modifier.padding(14.dp), color = Color(0xFFB5CDE6), fontSize = 12.sp)
            }
        } else {
            channelIds.forEach { channelId ->
                val channelName = snapshot?.channels?.get(channelId).orEmpty()
                val channelRows = rows.filter { it.channelId == channelId }.sortedBy { it.start }
                val live = if (isToday) TVGuideRepository.currentProgram(snapshot!!, channelId, now) else null
                val next = if (isToday) TVGuideRepository.nextProgram(snapshot!!, channelId, live?.stop ?: now) else null
                val isExpanded = channelId in expanded
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = if (live != null) Color(0xFF173B61) else Color(0xFF102743))
                ) {
                    Column(Modifier.fillMaxWidth().padding(11.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(channelName, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            if (live != null) {
                                val remaining = ((live.stop - now).coerceAtLeast(0L) / 60_000L).toInt()
                                Text("● ${if (remaining >= 60) "${remaining / 60}ω ${remaining % 60}λ" else "${remaining}λ"} ακόμη", color = Color(0xFF8FD9B6), fontSize = 10.sp)
                            } else {
                                Text("${channelRows.size} εκπομπές", color = Color(0xFFB5CDE6), fontSize = 10.sp)
                            }
                        }
                        if (isToday) {
                            Text(live?.let { TVGuideRepository.cleanTitle(it.title) } ?: "Χωρίς πρόγραμμα τώρα", color = Color(0xFFEAF5FF), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            if (live != null) {
                                val fraction = ((now - live.start).toFloat() / (live.stop - live.start).toFloat()).coerceIn(0f, 1f)
                                Text("${TVGuideRepository.formatClock(live.start)} – ${TVGuideRepository.formatClock(live.stop)}", color = Color(0xFFB5CDE6), fontSize = 10.sp)
                                LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth(), color = Color(0xFF44A7FF))
                            }
                            Column {
                                Text("ΕΠΟΜΕΝΟ${if (next != null) " · ${TVGuideRepository.formatClock(next.start)}" else ""}", color = Color(0xFF91AAC4), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                Text(next?.let { TVGuideRepository.cleanTitle(it.title) } ?: "—", color = Color(0xFFDCEBFA), fontSize = 12.sp)
                            }
                        }
                        TextButton(onClick = {
                            if (isExpanded) expanded.remove(channelId) else expanded.add(channelId)
                        }) { Text(if (isExpanded) "Απόκρυψη προγράμματος" else "Πρόγραμμα") }
                        if (isExpanded) {
                            channelRows.forEach { program ->
                                val active = program.start <= now && now < program.stop
                                Column(
                                    Modifier.fillMaxWidth().padding(vertical = 3.dp)
                                ) {
                                    Text(
                                        "${TVGuideRepository.formatClock(program.start)} – ${TVGuideRepository.formatClock(program.stop)}  ${TVGuideRepository.cleanTitle(program.title)}",
                                        color = if (active) Color(0xFF8FC8FF) else Color(0xFFD4E7F8),
                                        fontSize = 11.sp,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal
                                    )
                                    if (program.description.isNotBlank()) Text(program.description, color = Color(0xFF91AAC4), fontSize = 10.sp)
                                }
                            }
                        }
                    }
                }
            }
        }

        Text("Αξίζει να δεις", color = Color(0xFFE7F3FF), fontSize = 15.sp, fontWeight = FontWeight.Bold)
        if (filmRows.isEmpty()) {
            Text("Δεν βρέθηκαν ταινίες για αυτή την ημερομηνία.", color = Color(0xFF91AAC4), fontSize = 11.sp)
        } else {
            filmRows.forEach { program ->
                val meta = movies[TVGuideRepository.movieKey(program)]
                val recommended = meta != null && meta.rating >= 7.0 && meta.votes >= 20
                Card(
                    shape = RoundedCornerShape(13.dp),
                    colors = CardDefaults.cardColors(containerColor = if (recommended) Color(0xFF173B61) else Color(0xFF102743))
                ) {
                    Column(Modifier.fillMaxWidth().padding(11.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (recommended) Text("★ Προτείνεται", color = Color(0xFF8FC8FF), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        if (!TVGuideRepository.isExplicitMovie(program) && meta == null) Text("Πιθανή ταινία", color = Color(0xFF91AAC4), fontSize = 9.sp)
                        Text(TVGuideRepository.cleanTitle(program.title), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text("${snapshot?.channels?.get(program.channelId)} · ${TVGuideRepository.formatClock(program.start)}–${TVGuideRepository.formatClock(program.stop)}", color = Color(0xFFB5CDE6), fontSize = 10.sp)
                        if (meta != null) {
                            Text("TMDB ${String.format(Locale.US, "%.1f", meta.rating)}/10 · ${meta.votes} ψήφοι", color = Color(0xFF8FC8FF), fontSize = 11.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(onClick = { openTVUrl(context, "https://www.themoviedb.org/movie/${meta.id}") }) { Text("TMDB") }
                                if (meta.trailer != null) TextButton(onClick = { openTVUrl(context, "https://www.youtube.com/watch?v=${meta.trailer}") }) { Text("▶ Trailer") }
                            }
                        } else {
                            TextButton(onClick = { openTVUrl(context, "https://www.themoviedb.org/search?query=" + Uri.encode(TVGuideRepository.movieQuery(program))) }) { Text("Αναζήτηση TMDB ↗") }
                        }
                    }
                }
            }
        }
        Text("Πηγή EPG: ${snapshot?.source ?: "—"} · Τα στοιχεία ανανεώνονται αυτόματα.", color = Color(0xFF91AAC4), fontSize = 9.sp)
    }
}

private fun openTVUrl(context: Context, url: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
}

private fun formatTVDate(timestamp: Long): String = runCatching {
    java.time.Instant.ofEpochMilli(timestamp).atZone(java.time.ZoneId.of("Europe/Athens"))
        .format(DateTimeFormatter.ofPattern("d/M HH:mm", Locale("el", "GR")))
}.getOrDefault("—")
