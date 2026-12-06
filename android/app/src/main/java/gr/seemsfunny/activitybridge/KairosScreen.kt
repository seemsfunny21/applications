package gr.seemsfunny.activitybridge

import android.content.Context
import android.Manifest
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import android.content.pm.PackageManager
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.launch
import kotlinx.coroutines.isActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun KairosScreen(context: Context, onBack: () -> Unit) {
    var place by remember { mutableStateOf(KairosRepository.loadPlace(context)) }
    var forecast by remember { mutableStateOf<WeatherForecast?>(null) }
    var stale by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var showSearch by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    val results = remember { mutableStateListOf<WeatherPlace>() }
    val scope = rememberCoroutineScope()
    var locationLoading by remember { mutableStateOf(false) }
    var locationError by remember { mutableStateOf("") }
    val locationPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true || grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            locationLoading = true
            scope.launch {
                try {
                    val location = currentKairosLocation(context)
                    if (location != null) {
                        val selected = WeatherPlace("Η τοποθεσία μου", "GPS", "", location.latitude, location.longitude)
                        place = selected
                        KairosRepository.savePlace(context, selected)
                        showSearch = false
                    } else locationError = "Δεν βρέθηκε πρόσφατη θέση GPS."
                } catch (e: Exception) {
                    locationError = e.message ?: "Δεν ήταν δυνατός ο εντοπισμός."
                } finally {
                    locationLoading = false
                }
            }
        } else locationError = "Δεν δόθηκε άδεια τοποθεσίας."
    }

    fun refresh() {
        if (loading) return
        loading = true
        error = ""
        scope.launch {
            try {
                forecast = KairosRepository.refresh(context, place)
                stale = false
            } catch (e: Exception) {
                val cached = KairosRepository.cachedForecast(context, place)
                if (cached != null) {
                    forecast = cached.first
                    stale = cached.second
                }
                error = e.message ?: "Δεν ήταν δυνατή η ενημέρωση του καιρού."
            } finally {
                loading = false
            }
        }
    }

    LaunchedEffect(place.latitude, place.longitude) {
        val cached = KairosRepository.cachedForecast(context, place)
        if (cached != null) {
            forecast = cached.first
            stale = cached.second
        }
        refresh()
    }

    Column(
        modifier = Modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onBack) { Text("‹ Εφαρμογές") }
            TextButton(onClick = { showSearch = true }) { Text("⌖ ${place.name}") }
            TextButton(onClick = { refresh() }, enabled = !loading) { Text(if (loading) "…" else "↻") }
        }
        Text("Καιρός", color = Color(0xFFF2F8FF), fontSize = 25.sp, fontWeight = FontWeight.Bold)
        Text(place.label, color = Color(0xFFB5CDE6), fontSize = 12.sp)
        if (loading && forecast == null) {
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF102743))) {
                Row(Modifier.fillMaxWidth().padding(24.dp), horizontalArrangement = Arrangement.Center) {
                    CircularProgressIndicator()
                }
            }
        }
        if (error.isNotBlank()) {
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF4A2935))) {
                Text(error, modifier = Modifier.padding(12.dp), color = Color(0xFFFFD6DE), fontSize = 12.sp)
            }
        }
        forecast?.let { data ->
            val current = data.current
            val condition = weatherCondition(current.code)
            val currentHour = data.hourly.firstOrNull { it.time.take(13) >= current.time.take(13) }
            val currentDay = data.daily.firstOrNull()
            val currentScore = KairosRepository.currentCyclingScore(data)
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF173B61))
            ) {
                Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(condition.first, color = Color(0xFFB5DFFF), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text("${condition.second}  ${current.temperature.toInt()}°", color = Color.White, fontSize = 42.sp, fontWeight = FontWeight.Bold)
                    Text("Αίσθηση ${current.feelsLike.toInt()}° · Υγρασία ${current.humidity}%", color = Color(0xFFD4E7F8), fontSize = 12.sp)
                    Spacer(Modifier.padding(3.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        WeatherMetric("Άνεμος", "${current.wind.toInt()} km/h")
                        WeatherMetric("Ριπές", "${current.gust.toInt()} km/h")
                        WeatherMetric("Ενημέρωση", data.updatedAt.toClock())
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        WeatherMetric("Βροχή", "${currentHour?.rainProbability ?: 0}%")
                        WeatherMetric("UV", currentHour?.uv?.let { String.format(Locale.US, "%.1f", it) } ?: "--")
                        WeatherMetric("Ανατολή", currentDay?.sunrise?.clockText() ?: "--:--")
                        WeatherMetric("Δύση", currentDay?.sunset?.clockText() ?: "--:--")
                    }
                    Text(
                        "Μέγιστη ${currentDay?.maximum?.toInt() ?: "--"}° · Ελάχιστη ${currentDay?.minimum?.toInt() ?: "--"}° · Βροχόπτωση ${current.precipitation} mm",
                        color = Color(0xFFD4E7F8), fontSize = 11.sp
                    )
                    if (stale) Text("Προβολή αποθηκευμένων δεδομένων", color = Color(0xFFFFD28A), fontSize = 10.sp)
                }
            }

            val hourStart = data.hourly.indexOfFirst { it.time.take(13) >= current.time.take(13) }.coerceAtLeast(0)
            SectionTitle("Επόμενες ώρες")
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                data.hourly.drop(hourStart).take(12).forEachIndexed { index, hour ->
                    Card(
                        modifier = Modifier.width(78.dp),
                        colors = CardDefaults.cardColors(containerColor = if (index == 0) Color(0xFF1D4B77) else Color(0xFF102743))
                    ) {
                        Column(Modifier.padding(9.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(if (index == 0) "Τώρα" else hour.time.clockText(), color = Color(0xFFB5CDE6), fontSize = 10.sp)
                            Text(weatherCondition(hour.code).second, fontSize = 19.sp)
                            Text("${hour.temperature.toInt()}°", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            Text("☔ ${hour.rainProbability}%", color = Color(0xFFB5DFFF), fontSize = 10.sp)
                        }
                    }
                }
            }

            SectionTitle("Επόμενες 7 ημέρες")
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF102743))) {
                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    data.daily.take(7).forEachIndexed { index, day ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(dayName(day.date, index), color = Color(0xFFDCEBFA), fontSize = 12.sp, modifier = Modifier.weight(1.3f))
                            Text(weatherCondition(day.code).second, fontSize = 17.sp)
                            Text("${day.maximum.toInt()}° / ${day.minimum.toInt()}°", color = Color.White, fontSize = 12.sp, modifier = Modifier.weight(1f), textAlign = TextAlign.End)
                            Text("☔${day.rainProbability}%", color = Color(0xFFB5DFFF), fontSize = 10.sp, modifier = Modifier.weight(.7f), textAlign = TextAlign.End)
                            Text("${day.wind.toInt()} km/h", color = Color(0xFF91AAC4), fontSize = 9.sp)
                        }
                    }
                }
            }

            SectionTitle("Καλύτερες ώρες για ποδήλατο")
            Text(
                if (currentScore == null) "Τρέχουσα ώρα: εκτός φωτός ημέρας"
                else "Τρέχουσα ώρα: ${cyclingLabel(currentScore)} · ${currentScore}/100",
                color = Color(0xFF8FC8FF), fontSize = 11.sp, fontWeight = FontWeight.SemiBold
            )
            val windows = KairosRepository.cyclingWindows(data)
            if (windows.isEmpty()) {
                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF102743))) {
                    Text("Δεν υπάρχουν αρκετά διαθέσιμα δεδομένα ημέρας για προτεινόμενες ώρες.", modifier = Modifier.padding(12.dp), color = Color(0xFFB5CDE6), fontSize = 12.sp)
                }
            } else {
                windows.forEach { window ->
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF173B61))) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(dayName(window.date), color = Color(0xFFB5CDE6), fontSize = 10.sp)
                                Text("${window.start.clockText()} – ${window.end.clockText()}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(cyclingLabel(window.score), color = Color(0xFF8FD9B6), fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                                Text("${window.score}/100", color = Color(0xFFB5CDE6), fontSize = 10.sp)
                            }
                        }
                    }
                }
            }
            Text(
                "Πηγή: Open-Meteo · Οι ώρες ποδηλασίας είναι ενδεικτική αξιολόγηση πρόγνωσης.",
                color = Color(0xFF91AAC4),
                fontSize = 10.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
            )
        }
    }

    if (showSearch) {
        AlertDialog(
            onDismissRequest = { showSearch = false },
            title = { Text("Αναζήτηση τοποθεσίας") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        label = { Text("Πόλη ή περιοχή") },
                        singleLine = true
                    )
                    Button(
                        onClick = {
                            locationError = ""
                            val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                            val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                            if (fine || coarse) {
                                locationLoading = true
                                scope.launch {
                                    try {
                                        val location = currentKairosLocation(context)
                                        if (location != null) {
                                            val selected = WeatherPlace("Η τοποθεσία μου", "GPS", "", location.latitude, location.longitude)
                                            place = selected
                                            KairosRepository.savePlace(context, selected)
                                            showSearch = false
                                        } else locationError = "Δεν βρέθηκε πρόσφατη θέση GPS."
                                    } catch (e: Exception) { locationError = e.message ?: "Δεν ήταν δυνατός ο εντοπισμός." }
                                    finally { locationLoading = false }
                                }
                            } else locationPermissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                        },
                        enabled = !locationLoading,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(if (locationLoading) "Εντοπισμός…" else "⌖ Χρήση τοποθεσίας συσκευής") }
                    if (locationError.isNotBlank()) Text(locationError, color = Color(0xFFFFA8B5), fontSize = 11.sp)
                    Button(
                        onClick = {
                            if (searching || query.trim().length < 2) return@Button
                            searching = true
                            scope.launch {
                                try {
                                    results.clear()
                                    results.addAll(KairosRepository.searchPlaces(query))
                                } catch (e: Exception) {
                                    error = e.message ?: "Δεν βρέθηκαν τοποθεσίες."
                                } finally {
                                    searching = false
                                }
                            }
                        },
                        enabled = !searching && query.trim().length >= 2
                    ) { Text(if (searching) "Αναζήτηση…" else "Αναζήτηση") }
                    results.forEach { candidate ->
                        TextButton(
                            onClick = {
                                place = candidate
                                KairosRepository.savePlace(context, candidate)
                                results.clear()
                                query = ""
                                showSearch = false
                            }
                        ) {
                            Text(candidate.label, textAlign = TextAlign.Start, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showSearch = false }) { Text("Κλείσιμο") } }
        )
    }
}

private suspend fun currentKairosLocation(context: Context): Location? {
    val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    if (!fine && !coarse) throw SecurityException("Δεν δόθηκε άδεια τοποθεσίας.")
    val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
        .filter { runCatching { manager.isProviderEnabled(it) }.getOrDefault(false) }
    if (providers.isEmpty()) return null
    if (Build.VERSION.SDK_INT >= 30) {
        return suspendCancellableCoroutine { continuation ->
            val signal = CancellationSignal()
            continuation.invokeOnCancellation { signal.cancel() }
            try {
                manager.getCurrentLocation(providers.first(), signal, ContextCompat.getMainExecutor(context)) { location ->
                    if (continuation.isActive) continuation.resume(location)
                }
            } catch (e: Exception) {
                if (continuation.isActive) continuation.resume(null)
            }
        }
    }
    return providers.mapNotNull { provider ->
        runCatching { manager.getLastKnownLocation(provider) }.getOrNull()
    }.filter { System.currentTimeMillis() - it.time <= 2 * 60 * 60 * 1000L }
        .minByOrNull { if (it.hasAccuracy()) it.accuracy else Float.MAX_VALUE }
}

@Composable
private fun WeatherMetric(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Text(label, color = Color(0xFFB5CDE6), fontSize = 10.sp)
    }
}

@Composable
private fun SectionTitle(value: String) {
    Text(value, color = Color(0xFFE7F3FF), fontSize = 15.sp, fontWeight = FontWeight.Bold)
}

private fun weatherCondition(code: Int): Pair<String, String> = when {
    code == 0 -> "Αίθριος καιρός" to "☀️"
    code == 1 -> "Κυρίως αίθριος" to "🌤️"
    code == 2 -> "Λίγα σύννεφα" to "⛅"
    code == 3 -> "Συννεφιά" to "☁️"
    code == 45 || code == 48 -> "Ομίχλη" to "🌫️"
    code in 51..57 -> "Ψιχάλα" to "🌦️"
    code in 61..67 -> "Βροχή" to "🌧️"
    code in 71..77 -> "Χιονόπτωση" to "🌨️"
    code in 80..82 -> "Μπόρες" to "🌦️"
    code in 85..86 -> "Χιονομπόρες" to "🌨️"
    code >= 95 -> "Καταιγίδα" to "⛈️"
    else -> "Άστατος καιρός" to "🌥️"
}

private fun cyclingLabel(score: Int): String = when {
    score >= 78 -> "Πολύ καλό"
    score >= 57 -> "Καλό"
    score >= 37 -> "Μέτριο"
    else -> "Δύσκολο"
}

private fun dayName(date: String, index: Int = -1): String {
    if (index == 0) return "Σήμερα"
    if (index == 1) return "Αύριο"
    return runCatching {
        LocalDate.parse(date).format(DateTimeFormatter.ofPattern("EEE d/M", Locale("el", "GR")))
    }.getOrDefault(date)
}

private fun String.clockText(): String = substringAfter('T', this).take(5)

private fun Long.toClock(): String = runCatching {
    java.time.Instant.ofEpochMilli(this).atZone(java.time.ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("HH:mm"))
}.getOrDefault("--:--")
