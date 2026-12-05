package gr.seemsfunny.activitybridge

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.XYTileSource
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polygon
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

@Composable
fun ParkingScreen(context: Context = LocalContext.current, onBack: () -> Unit) {
    val database = remember { NativeLocalDatabase.get(context) }
    val history = remember { mutableStateListOf<NativeParkingPosition>().apply { addAll(database.parkingPositions(5)) } }
    val saved = history.firstOrNull()
    val scope = rememberCoroutineScope()
    var currentLocation by remember { mutableStateOf<Location?>(null) }
    var locationGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        )
    }
    var capturing by remember { mutableStateOf(false) }
    var captureStarted by remember { mutableStateOf(0L) }
    var progress by remember { mutableStateOf(0f) }
    var message by remember { mutableStateOf("") }
    var lookingUp by remember { mutableStateOf(false) }
    var darkMap by rememberSaveable {
        mutableStateOf(context.getSharedPreferences("native-parking-v1", Context.MODE_PRIVATE).getBoolean("dark_map", true))
    }
    var historyExpanded by rememberSaveable { mutableStateOf(false) }
    var streetConfigOpen by remember { mutableStateOf(false) }
    var streetKey by remember { mutableStateOf(context.getSharedPreferences("native-parking-v1", Context.MODE_PRIVATE).getString("street_key", "").orEmpty()) }
    var streetKeyDraft by remember { mutableStateOf(streetKey) }
    var mapRef by remember { mutableStateOf<MapView?>(null) }

    fun reload() {
        history.clear()
        history.addAll(database.parkingPositions(5))
    }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        locationGranted = result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            result[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (!locationGranted) message = "Δεν δόθηκε άδεια τοποθεσίας."
    }

    LaunchedEffect(locationGranted) {
        if (!locationGranted) return@LaunchedEffect
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                currentLocation = location
            }
            override fun onProviderEnabled(provider: String) {}
            override fun onProviderDisabled(provider: String) {}
            @Deprecated("Deprecated in Android")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
        }
        try {
            if (manager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                manager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 5000L, 5f, listener, Looper.getMainLooper())
                manager.getLastKnownLocation(LocationManager.GPS_PROVIDER)?.let { currentLocation = it }
            }
            if (manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                manager.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 10000L, 10f, listener, Looper.getMainLooper())
                manager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)?.let {
                    if (currentLocation == null || it.accuracy < currentLocation!!.accuracy) currentLocation = it
                }
            }
        } catch (_: SecurityException) {
            locationGranted = false
        }
        try {
            kotlinx.coroutines.awaitCancellation()
        } finally {
            runCatching { manager.removeUpdates(listener) }
        }
    }

    LaunchedEffect(capturing) {
        if (!capturing) { progress = 0f; return@LaunchedEffect }
        while (capturing) {
            progress = ((System.currentTimeMillis() - captureStarted).toFloat() / 5000f).coerceIn(0f, 1f)
            delay(100)
        }
    }

    DisposableEffect(mapRef) {
        mapRef?.onResume()
        onDispose {
            mapRef?.onPause()
            mapRef?.onDetach()
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(9.dp), modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("‹ Εφαρμογές") }
            Text("Πάρκινγκ", color = Color(0xFFF2F8FF), fontSize = 21.sp, fontWeight = FontWeight.Bold)
            TextButton(onClick = {
                darkMap = !darkMap
                context.getSharedPreferences("native-parking-v1", Context.MODE_PRIVATE).edit().putBoolean("dark_map", darkMap).apply()
                mapRef?.setTileSource(if (darkMap) darkTileSource() else TileSourceFactory.MAPNIK)
            }) { Text(if (darkMap) "☀" else "☾") }
        }
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF173B61))
        ) {
            Column(Modifier.fillMaxWidth().padding(13.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(if (saved != null) "✓ Αποθηκευμένη θέση" else "○ Δεν υπάρχει αποθηκευμένη θέση", color = Color(0xFFB5DFFF), fontSize = 11.sp)
                Text(
                    saved?.address?.takeIf { it.isNotBlank() } ?: if (saved?.addressLookedUp == true) "Άγνωστη οδός" else if (saved != null) "Η θέση έχει αποθηκευτεί" else "Πάτησε «Αποθήκευση θέσης»",
                    color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp
                )
                if (saved != null) {
                    Text("${formatParkingDate(saved.savedAt)} · ${saved.latitude.formatCoordinate()}, ${saved.longitude.formatCoordinate()}", color = Color(0xFFD4E7F8), fontSize = 10.sp)
                    Text("Ακρίβεια GPS: ${saved.accuracy.toInt()} m", color = Color(0xFFB5CDE6), fontSize = 10.sp)
                }
                if (lookingUp) Text("Εύρεση οδού…", color = Color(0xFFB5DFFF), fontSize = 10.sp)
            }
        }

        Button(
            onClick = {
                if (!locationGranted) {
                    permissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                } else {
                    capturing = true
                    captureStarted = System.currentTimeMillis()
                    message = "Καταγραφή GPS σε 5 δευτερόλεπτα…"
                    scope.launch {
                        try {
                            val best = captureBestLocation(context)
                            if (best == null) {
                                message = "Δεν βρέθηκε θέση. Η προηγούμενη παραμένει."
                            } else {
                                val id = database.saveParkingPosition(best.latitude, best.longitude, best.accuracy, System.currentTimeMillis())
                                reload()
                                message = "✓ Αποθηκεύτηκε — μπορείς να κλειδώσεις."
                                resolveParkingAddress(database, id, best.latitude, best.longitude, best.accuracy) {
                                    reload()
                                    lookingUp = false
                                }
                            }
                        } catch (e: Exception) {
                            message = "Δεν ήταν δυνατή η λήψη GPS."
                        } finally {
                            capturing = false
                        }
                    }
                }
            },
            enabled = !capturing,
            modifier = Modifier.fillMaxWidth()
        ) { Text(if (capturing) "Εντοπισμός…" else "📍 Αποθήκευση θέσης") }

        if (capturing) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(progress = { progress }, color = Color(0xFF44C6FF))
                Text("  ${(5 - (progress * 5).toInt()).coerceAtLeast(0)} δευτ.", color = Color(0xFFB5DFFF), fontSize = 12.sp)
            }
        }
        if (message.isNotBlank()) Text(message, color = Color(0xFFB5CDE6), fontSize = 11.sp)

        AndroidView(
            modifier = Modifier.fillMaxWidth().height(330.dp),
            factory = { ctx ->
                Configuration.getInstance().userAgentValue = ctx.packageName
                MapView(ctx).apply {
                    setTileSource(if (darkMap) darkTileSource() else TileSourceFactory.MAPNIK)
                    setMultiTouchControls(true)
                    setBuiltInZoomControls(true)
                    controller.setZoom(15.0)
                    controller.setCenter(saved?.let { GeoPoint(it.latitude, it.longitude) } ?: GeoPoint(39.665, 20.853))
                    mapRef = this
                }
            },
            update = { map ->
                map.overlays.clear()
                saved?.let { position ->
                    val marker = Marker(map).apply {
                        this.position = GeoPoint(position.latitude, position.longitude)
                        title = "🚗 Σταθμευμένο αυτοκίνητο"
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                    }
                    map.overlays.add(marker)
                }
                currentLocation?.let { location ->
                    if (location.hasAccuracy() && location.accuracy > 0) {
                        map.overlays.add(accuracyPolygon(location.latitude, location.longitude, location.accuracy.toDouble()))
                    }
                    val marker = Marker(map).apply {
                        position = GeoPoint(location.latitude, location.longitude)
                        title = "Η θέση μου"
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                    }
                    map.overlays.add(marker)
                }
                map.invalidate()
            }
        )

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            TextButton(onClick = {
                val location = currentLocation
                if (location != null) mapRef?.controller?.animateTo(GeoPoint(location.latitude, location.longitude))
                else if (!locationGranted) permissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
            }) { Text("⌖ Θέση μου") }
            TextButton(onClick = {
                saved?.let {
                    val uri = Uri.parse("https://www.openstreetmap.org/?mlat=${it.latitude}&mlon=${it.longitude}#map=18/${it.latitude}/${it.longitude}")
                    context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                }
            }, enabled = saved != null) { Text("🗺 Χάρτης") }
            TextButton(onClick = {
                saved?.let {
                    val uri = Uri.parse("https://www.google.com/maps/dir/?api=1&destination=${it.latitude},${it.longitude}")
                    context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                }
            }, enabled = saved != null) { Text("➤ Πλοήγηση") }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Ιστορικό θέσεων ${history.size}/5", color = Color(0xFFE7F3FF), fontSize = 14.sp, fontWeight = FontWeight.Bold)
            TextButton(onClick = { historyExpanded = !historyExpanded }, enabled = history.isNotEmpty()) {
                Text(if (historyExpanded) "Απόκρυψη" else "Εμφάνιση")
            }
        }
        if (historyExpanded) {
            history.forEach { position ->
                Card(colors = CardDefaults.cardColors(containerColor = if (position.id == saved?.id) Color(0xFF1D4B77) else Color(0xFF102743))) {
                    Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(if (position.id == saved?.id) "✓ Τρέχουσα" else formatParkingDate(position.savedAt), color = Color(0xFFB5DFFF), fontSize = 10.sp)
                        Text(position.address.ifBlank { "Αποθηκευμένη θέση" }, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text("${position.latitude.formatCoordinate()}, ${position.longitude.formatCoordinate()}", color = Color(0xFFB5CDE6), fontSize = 10.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            TextButton(onClick = {
                                mapRef?.controller?.animateTo(GeoPoint(position.latitude, position.longitude))
                            }) { Text("Χάρτης") }
                            TextButton(onClick = {
                                val uri = Uri.parse("https://www.google.com/maps/dir/?api=1&destination=${position.latitude},${position.longitude}")
                                context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                            }) { Text("Πλοήγηση") }
                        }
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Street View", color = Color(0xFFE7F3FF), fontSize = 13.sp, fontWeight = FontWeight.Bold)
            TextButton(onClick = {
                saved?.let {
                    val uri = Uri.parse("https://www.google.com/maps/@?api=1&map_action=pano&viewpoint=${it.latitude},${it.longitude}")
                    context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                }
            }, enabled = saved != null) { Text("Άνοιγμα") }
        }
        TextButton(onClick = { streetConfigOpen = true }) { Text("Ρύθμιση Street View") }
    }

    if (streetConfigOpen) {
        AlertDialog(
            onDismissRequest = { streetConfigOpen = false },
            title = { Text("Street View") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Η προβολή ανοίγει στην εφαρμογή Google Maps ή στον browser. Το Maps Embed API key δεν χρειάζεται στην native έκδοση.", fontSize = 12.sp)
                    OutlinedTextField(value = streetKeyDraft, onValueChange = { streetKeyDraft = it }, label = { Text("Προαιρετικό Maps Embed API key") }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    streetKey = streetKeyDraft.trim()
                    context.getSharedPreferences("native-parking-v1", Context.MODE_PRIVATE).edit().putString("street_key", streetKey).apply()
                    streetConfigOpen = false
                }) { Text("Αποθήκευση") }
            },
            dismissButton = {
                TextButton(onClick = {
                    streetKey = ""
                    streetKeyDraft = ""
                    context.getSharedPreferences("native-parking-v1", Context.MODE_PRIVATE).edit().remove("street_key").apply()
                    streetConfigOpen = false
                }) { Text("Αφαίρεση") }
            }
        )
    }
}

private fun darkTileSource() = XYTileSource(
    "CartoDBDarkMatter", 0, 19, 256, ".png",
    arrayOf("https://a.basemaps.cartocdn.com/dark_all/", "https://b.basemaps.cartocdn.com/dark_all/")
)

private fun accuracyPolygon(latitude: Double, longitude: Double, radiusMeters: Double): Polygon {
    val points = ArrayList<GeoPoint>()
    val earth = 6378137.0
    val latRad = Math.toRadians(latitude)
    for (i in 0..48) {
        val angle = 2.0 * Math.PI * i / 48.0
        val dLat = radiusMeters * kotlin.math.cos(angle) / earth
        val dLon = radiusMeters * kotlin.math.sin(angle) / (earth * kotlin.math.cos(latRad).coerceAtLeast(0.000001))
        points += GeoPoint(latitude + Math.toDegrees(dLat), longitude + Math.toDegrees(dLon))
    }
    return Polygon().apply {
        this.points = points
        fillPaint.color = android.graphics.Color.argb(35, 35, 143, 255)
        outlinePaint.color = android.graphics.Color.argb(110, 35, 143, 255)
        outlinePaint.strokeWidth = 2f
    }
}

private suspend fun captureBestLocation(context: Context): Location? = suspendCancellableCoroutine { continuation ->
    val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    var best: Location? = null
    val handler = Handler(Looper.getMainLooper())
    lateinit var listener: LocationListener
    fun finish() {
        runCatching { manager.removeUpdates(listener) }
        handler.removeCallbacksAndMessages(null)
        if (continuation.isActive) continuation.resume(best)
    }
    listener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            if (best == null || location.accuracy < best!!.accuracy) best = location
            if (location.hasAccuracy() && location.accuracy <= 35f) finish()
        }
        override fun onProviderEnabled(provider: String) {}
        override fun onProviderDisabled(provider: String) {}
        @Deprecated("Deprecated in Android")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
    }
    continuation.invokeOnCancellation {
        handler.removeCallbacksAndMessages(null)
        runCatching { manager.removeUpdates(listener) }
    }
    try {
        if (manager.isProviderEnabled(LocationManager.GPS_PROVIDER))
            manager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 0L, 0f, listener, Looper.getMainLooper())
        if (manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER))
            manager.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 0L, 0f, listener, Looper.getMainLooper())
        handler.postDelayed({ finish() }, 5000L)
    } catch (_: SecurityException) {
        finish()
    } catch (_: Exception) {
        finish()
    }
}

private suspend fun resolveParkingAddress(
    database: NativeLocalDatabase,
    id: Long,
    latitude: Double,
    longitude: Double,
    accuracy: Float,
    finished: () -> Unit
) {
    try {
        val address = withContext(Dispatchers.IO) { reverseParkingAddress(latitude, longitude, accuracy) }
        database.updateParkingAddress(id, address, true)
    } catch (_: Exception) {
        // Keep addressLookedUp=false so the user can retry when connectivity returns.
    } finally {
        finished()
    }
}

private fun reverseParkingAddress(latitude: Double, longitude: Double, accuracy: Float): String {
    fun fetch(url: String): JSONObject {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8000
            readTimeout = 10000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "SeemsFunnyApplications/1.0")
        }
        try {
            if (connection.responseCode !in 200..299) error("Reverse geocoding failed")
            return JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
        } finally {
            connection.disconnect()
        }
    }
    val photonUrl = "https://photon.komoot.io/reverse?lat=${latitude}&lon=${longitude}&lang=el&limit=5"
    runCatching {
        val features = fetch(photonUrl).optJSONArray("features") ?: return@runCatching ""
        var properties: JSONObject? = null
        for (i in 0 until features.length()) {
            val p = features.optJSONObject(i)?.optJSONObject("properties") ?: continue
            if (p.optString("street").isNotBlank() || (p.optString("osm_key") == "highway" && p.optString("name").isNotBlank())) {
                properties = p; break
            }
        }
        val p = properties ?: return@runCatching ""
        val road = p.optString("street").ifBlank { if (p.optString("osm_key") == "highway") p.optString("name") else "" }.trim()
        val house = p.optString("housenumber").trim()
        val city = p.optString("city").ifBlank { p.optString("locality").ifBlank { p.optString("district") } }.trim()
        if (road.isBlank()) "" else road + (if (accuracy <= 40f && house.isNotBlank()) " $house" else "") + if (city.isNotBlank()) ", $city" else ""
    }.getOrNull()?.takeIf { it.isNotBlank() }?.let { return it }

    val nominatimUrl = "https://nominatim.openstreetmap.org/reverse?format=jsonv2&addressdetails=1&zoom=18&accept-language=el&lat=${latitude}&lon=${longitude}"
    val data = fetch(nominatimUrl)
    val address = data.optJSONObject("address") ?: return ""
    val road = listOf("road", "pedestrian", "residential", "living_street", "footway", "path")
        .firstNotNullOfOrNull { key -> address.optString(key).takeIf { it.isNotBlank() } }.orEmpty()
    val house = address.optString("house_number")
    val city = listOf("city", "town", "village", "municipality").firstNotNullOfOrNull { key -> address.optString(key).takeIf { it.isNotBlank() } }.orEmpty()
    if (road.isBlank()) "" else road + (if (accuracy <= 40f && house.isNotBlank()) " $house" else "") + if (city.isNotBlank()) ", $city" else ""
}

private fun formatParkingDate(timestamp: Long): String = runCatching {
    Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("d MMM yyyy · HH:mm", Locale("el", "GR")))
}.getOrDefault("—")

private fun Double.formatCoordinate(): String = String.format(Locale.US, "%.5f", this)
