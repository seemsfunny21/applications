package gr.seemsfunny.activitybridge

import android.os.Bundle
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.activity.result.contract.ActivityResultContracts
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.HealthConnectFeatures
import androidx.work.*
import java.util.concurrent.TimeUnit
import java.time.ZonedDateTime
import java.time.ZoneId
import android.app.AlertDialog
import android.widget.EditText
import android.text.InputType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.health.connect.client.PermissionController
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.*
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.Duration
import java.time.format.DateTimeFormatterBuilder

class PrivacyActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(TextView(this).apply {
            text = "Η εφαρμογή διαβάζει μόνο τις μετρήσεις που επιτρέπεις στο Health Connect. Όταν συνδέσεις τον λογαριασμό σου στην Ποδηλασία, αποστέλλει με ασφαλή σύνδεση μόνο τα ημερήσια συγκεντρωτικά βήματα για την επιβράβευση. Δεν αποστέλλει καρδιακούς παλμούς, ύπνο ή διαδρομές GPS. Το ιδιωτικό ιστορικό παραμένει στη συσκευή και μπορείς να ανακαλέσεις τις άδειες στις ρυθμίσεις Health Connect ή να αποσυνδέσεις τον λογαριασμό σου."
            setPadding(32,32,32,32)
        })
    }
}
class ActivitySettingsActivity : ComponentActivity() {
    private lateinit var status: TextView
    private var client: HealthConnectClient? = null
    private var pending: String? = null
    private var pendingCloudSync = false
    private var autoCloseAfterSync = false
    private val types = setOf(StepsRecord::class, HeartRateRecord::class, RestingHeartRateRecord::class, OxygenSaturationRecord::class, SleepSessionRecord::class, ActiveCaloriesBurnedRecord::class, ExerciseSessionRecord::class, DistanceRecord::class)
    private val permissions = types.map { HealthPermission.getReadPermission(it) }.toSet()
    private val requestPermissions = registerForActivityResult(PermissionController.createRequestPermissionResultContract()) { granted ->
        status.text = "Επιτράπηκαν " + granted.intersect(permissions).size + " από " + permissions.size + " τύπους μετρήσεων."
    }
    private val backgroundPermission = "android.permission.health.READ_HEALTH_DATA_IN_BACKGROUND"
    private val stepsPermission = HealthPermission.getReadPermission(StepsRecord::class)
    private val requestCloudSteps = registerForActivityResult(PermissionController.createRequestPermissionResultContract()) { granted ->
        if (stepsPermission in granted) {
            if (pendingCloudSync) {
                pendingCloudSync = false
                syncVoltesSteps(autoCloseAfterSync)
            } else enableCloudBackground()
        } else {
            pendingCloudSync = false
            status.text = "Δεν δόθηκε άδεια ανάγνωσης βημάτων."
            if (autoCloseAfterSync) finish()
        }
    }
    private val requestBackground = registerForActivityResult(PermissionController.createRequestPermissionResultContract()) { granted ->
        if(backgroundPermission in granted) scheduleSync() else status.text = "Δεν δόθηκε άδεια αυτόματου συγχρονισμού."
    }
    private val saveFile = registerForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val data = pending
        pending = null
        if (uri == null || data == null) { status.text = "Δεν αποθηκεύτηκε αρχείο."; return@registerForActivityResult }
        lifecycleScope.launch {
            try {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    contentResolver.openOutputStream(uri, "wt")?.use { it.write(data.toByteArray(Charsets.UTF_8)) } ?: error("No output stream")
                }
                status.text = "Το κρυπτογραφημένο αρχείο αποθηκεύτηκε. Εισήγαγέ το στην ιδιωτική έκδοση Δραστηριότητα."
            } catch (e: Exception) { status.text = "Αποτυχία αποθήκευσης αρχείου." }
        }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(7, 17, 31)
        window.navigationBarColor = Color.rgb(7, 17, 31)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (android.os.Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
        fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
        fun panelBackground() = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(Color.rgb(20,45,75), Color.rgb(10,27,47))).apply { cornerRadius = dp(20).toFloat(); setStroke(dp(1), Color.rgb(48,91,135)) }
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18),dp(22),dp(18),dp(28)); setBackgroundColor(Color.rgb(7,17,31)) }
        root.addView(TextView(this).apply { text = "Δραστηριότητα"; textSize = 27f; setTextColor(Color.rgb(239,247,255)); typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD); letterSpacing = -0.02f }, LinearLayout.LayoutParams(-1,-2).apply { bottomMargin = dp(4) })
        root.addView(TextView(this).apply { text = "HEALTH CONNECT  •  PRIVATE ACTIVITY"; textSize = 11f; letterSpacing = 0.12f; setTextColor(Color.rgb(91,190,231)) }, LinearLayout.LayoutParams(-1,-2).apply { bottomMargin = dp(18) })
        status = TextView(this).apply { text = "Έλεγχος Health Connect..."; textSize = 14f; setTextColor(Color.rgb(205,225,245)); setPadding(dp(15),dp(14),dp(15),dp(14)); background = panelBackground(); setLineSpacing(dp(3).toFloat(),1f) }
        root.addView(status, LinearLayout.LayoutParams(-1,-2).apply { bottomMargin = dp(16) })
        root.addView(TextView(this).apply { text = "ΔΙΑΧΕΙΡΙΣΗ ΔΕΔΟΜΕΝΩΝ"; textSize = 11f; letterSpacing = 0.10f; setTextColor(Color.rgb(127,163,199)) }, LinearLayout.LayoutParams(-1,-2).apply { leftMargin = dp(4); bottomMargin = dp(8) })
        fun button(label: String, action: () -> Unit) {
            val b = Button(this).apply { text = label; textSize = 14f; isAllCaps = false; letterSpacing = 0.01f; setTextColor(Color.rgb(239,248,255)); background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(Color.rgb(24,91,157),Color.rgb(17,119,133))).apply { cornerRadius = dp(15).toFloat(); setStroke(dp(1),Color.rgb(61,143,191)) }; elevation = dp(3).toFloat(); minimumHeight = dp(56); setPadding(dp(12),dp(10),dp(12),dp(10)); setOnClickListener { action() } }
            root.addView(b, LinearLayout.LayoutParams(-1,-2).apply { bottomMargin = dp(10) })
        }
        button("Σύνδεση με την Ποδηλασία · βήματα") { connectVoltes() }
        button("Άμεσος συγχρονισμός βημάτων") { syncVoltesSteps() }
        button("Άμεσος συγχρονισμός Zelda") { syncZeldaSteps() }
        button("Αποσύνδεση από την Ποδηλασία") {
            lifecycleScope.launch {
                try { withContext(Dispatchers.IO) { ActivityCloud.logout(this@ActivitySettingsActivity) } }
                catch (_: Exception) { ActivityCloud.clearToken(this@ActivitySettingsActivity) }
                status.text = "Αποσυνδέθηκε ο λογαριασμός Ποδηλασίας."
            }
        }
        button("Δικαιώματα ανάγνωσης") { if (client != null) requestPermissions.launch(permissions) else status.text = "Το Health Connect δεν είναι διαθέσιμο." }
        button("Συγχρονισμός τελευταίων 7 ημερών") { sync(7) }
        button("Συγχρονισμός τελευταίων 30 ημερών") { sync(30) }
        button("Αυτόματος βραδινός συγχρονισμός") { enableBackground() }
        button("Διακοπή αυτόματου συγχρονισμού") { ActivitySyncScheduler.setEnabled(this,false); status.text="Ζητήθηκε διακοπή αυτόματου συγχρονισμού." }
        button("Προβολή μετρήσεων") { startActivity(android.content.Intent(this,DashboardActivity::class.java)) }
        button("Τοπικό ιστορικό") { showHistory() }
        button("Κρυπτογραφημένο αντίγραφο") { backup() }
        button("Διαγραφή ιστορικού") { AlertDialog.Builder(this).setMessage("Να διαγραφούν οι τοπικές μετρήσεις και να σταματήσει ο αυτόματος συγχρονισμός;").setNegativeButton("Άκυρο",null).setPositiveButton("Διαγραφή"){_,_->ActivitySyncScheduler.setEnabled(this,false);lifecycleScope.launch { withContext(Dispatchers.IO){PrivateStore.clear(this@ActivitySettingsActivity)};status.text="Διαγράφηκε το ιστορικό και απενεργοποιήθηκε ο αυτόματος συγχρονισμός." }}.show() }
        val scroll = android.widget.ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(Color.rgb(7,17,31))
            clipToPadding = false
            addView(root)
        }
        ViewCompat.setOnApplyWindowInsetsListener(scroll) { view, insets ->
            val safe = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            view.setPadding(safe.left, safe.top, safe.right, safe.bottom)
            insets
        }
        setContentView(scroll)
        ViewCompat.requestApplyInsets(scroll)
        if (HealthConnectClient.getSdkStatus(this) == HealthConnectClient.SDK_AVAILABLE) {
            client = HealthConnectClient.getOrCreate(this)
            status.text = if (ActivityCloud.hasToken(this)) {
                "Ο λογαριασμός της Ποδηλασίας είναι ήδη συνδεδεμένος. Έλεγξε τα δικαιώματα Health Connect και τον συγχρονισμό."
            } else {
                "Για να συνδεθείς αυτόματα, άνοιξε την Ποδηλασία και πάτησε «Σύνδεση Activity με το προφίλ μου»."
            }
        } else status.text = "Απαιτείται διαθέσιμο και ενημερωμένο Health Connect."
        handleIncomingIntent(intent)
    }
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(incoming: Intent?) {
        val uri = incoming?.data ?: return
        if (uri.scheme == "seemsfunnyactivity" && uri.host == "zelda-connect") {
            handleZeldaConnectIntent(incoming)
            return
        }
        if (uri.scheme == "seemsfunnyactivity" && uri.host == "sync") {
            incoming.data = null
            // Keep the native sync screen open so the user can see the result.
            // Finishing this activity here made the Android app appear to close.
            autoCloseAfterSync = false
            syncVoltesSteps(false)
            return
        }
        handleConnectIntent(incoming)
    }

    private fun handleZeldaConnectIntent(incoming: Intent?) {
        val uri = incoming?.data ?: return
        if (uri.scheme != "seemsfunnyactivity" || uri.host != "zelda-connect") return
        val code = uri.getQueryParameter("code")
        incoming.data = null
        if (code.isNullOrBlank() || !code.matches(Regex("^[0-9a-f]{64}$"))) {
            status.text = "Ο σύνδεσμος σύνδεσης Zelda δεν είναι έγκυρος. Δημιούργησε νέο από τις ρυθμίσεις λογαριασμού."
            return
        }
        lifecycleScope.launch {
            try {
                status.text = "Ασφαλής σύνδεση με τον λογαριασμό Zelda..."
                val player = withContext(Dispatchers.IO) {
                    ActivityCloud.exchangeZeldaPairCode(this@ActivitySettingsActivity, code)
                }
                status.text = "✓ Συνδέθηκε το Activity APK με τον λογαριασμό Zelda ($player)."
                syncZeldaSteps()
            } catch (e: Exception) {
                status.text = e.message ?: "Η σύνδεση Zelda απέτυχε. Δημιούργησε νέο σύνδεσμο από το παιχνίδι."
            }
        }
    }

    private fun handleConnectIntent(incoming: Intent?) {
        val uri = incoming?.data ?: return
        if (uri.scheme != "seemsfunnyactivity" || uri.host != "connect") return
        val code = uri.getQueryParameter("code")
        incoming.data = null
        if (code.isNullOrBlank()) {
            connectVoltes()
            return
        }
        if (!code.matches(Regex("^[0-9a-f]{64}$"))) {
            status.text = "Ο σύνδεσμος σύνδεσης δεν είναι έγκυρος. Άνοιξε ξανά τη σύνδεση από την Ποδηλασία."
            return
        }
        lifecycleScope.launch {
            try {
                status.text = "Ασφαλής σύνδεση με το προφίλ της Ποδηλασίας..."
                val member = withContext(Dispatchers.IO) {
                    ActivityCloud.exchangePairCode(this@ActivitySettingsActivity, code)
                }
                status.text = "✓ Συνδέθηκε αυτόματα το προφίλ $member."
                enableCloudBackground()
            } catch (e: Exception) {
                status.text = e.message ?: "Η σύνδεση απέτυχε. Άνοιξε ξανά τη σύνδεση από το προφίλ σου."
            }
        }
    }

    private fun connectVoltes() {
        if (ActivityCloud.hasToken(this)) {
            status.text = "Ο λογαριασμός της Ποδηλασίας είναι ήδη συνδεδεμένος."
            enableCloudBackground()
            return
        }
        status.text = "Για αυτόματη σύνδεση, επέστρεψε στην Ποδηλασία και πάτησε «Σύνδεση Activity με το προφίλ μου». Δεν χρειάζεται να πληκτρολογήσεις όνομα ή PIN εδώ."
    }
    private fun enableCloudBackground() {
        val hc = client
        if (hc == null) { status.text = "Το Health Connect δεν είναι διαθέσιμο."; return }
        if (hc.features.getFeatureStatus(HealthConnectFeatures.FEATURE_READ_HEALTH_DATA_IN_BACKGROUND) != HealthConnectFeatures.FEATURE_STATUS_AVAILABLE) {
            status.text = "Η συσκευή δεν υποστηρίζει αυτόματο συγχρονισμό Health Connect στο παρασκήνιο."
            return
        }
        lifecycleScope.launch {
            val granted = hc.permissionController.getGrantedPermissions()
            if (stepsPermission !in granted) {
                requestCloudSteps.launch(setOf(stepsPermission))
                return@launch
            }
            if (backgroundPermission in granted) scheduleSync()
            else requestBackground.launch(setOf(backgroundPermission))
        }
    }
    private fun syncZeldaSteps(closeWhenDone: Boolean = false) {
        val hc = client
        if (hc == null) { status.text = "Το Health Connect δεν είναι διαθέσιμο."; if (closeWhenDone) finish(); return }
        if (!ActivityCloud.hasZeldaToken(this)) {
            status.text = "Δεν υπάρχει σύνδεση Zelda. Άνοιξε τις Ρυθμίσεις λογαριασμού στο Zelda και πάτησε «Σύνδεση Activity APK»."
            if (closeWhenDone) finish()
            return
        }
        lifecycleScope.launch {
            try {
                val granted = hc.permissionController.getGrantedPermissions()
                if (stepsPermission !in granted) {
                    pendingCloudSync = true
                    requestCloudSteps.launch(setOf(stepsPermission))
                    return@launch
                }
                status.text = "Συγχρονισμός βημάτων με τον λογαριασμό Zelda..."
                val saved = withContext(Dispatchers.IO) {
                    ActivityCloud.syncZeldaDailySteps(this@ActivitySettingsActivity, hc, 7)
                }
                status.text = "✓ Το Zelda ενημερώθηκε με $saved ημερήσια σύνολα βημάτων."
                if (closeWhenDone) finish()
            } catch (e: Exception) {
                status.text = e.message ?: "Αποτυχία συγχρονισμού με το Zelda."
                if (closeWhenDone) finish()
            }
        }
    }

    private fun syncVoltesSteps(closeWhenDone: Boolean = false) {
        val hc = client
        if (hc == null) { status.text = "Το Health Connect δεν είναι διαθέσιμο."; if (closeWhenDone) finish(); return }
        if (!ActivityCloud.hasToken(this)) {
            if (ActivityCloud.hasZeldaToken(this)) { syncZeldaSteps(closeWhenDone); return }
            if (closeWhenDone) finish() else connectVoltes()
            return
        }
        autoCloseAfterSync = closeWhenDone
        lifecycleScope.launch {
            try {
                val granted = hc.permissionController.getGrantedPermissions()
                if (stepsPermission !in granted) {
                    pendingCloudSync = true
                    requestCloudSteps.launch(setOf(stepsPermission))
                    return@launch
                }
                status.text = "Συγχρονισμός βημάτων και ενημέρωση τοπικού ιστορικού..."
                val syncResult = withContext(Dispatchers.IO) {
                    val context = this@ActivitySettingsActivity
                    val generation = PrivateStore.generation(context)
                    val local = PrivateStore.merge(context, HealthReader.collect(hc, 7), generation)
                    val saved = ActivityCloud.syncDailySteps(context, hc, 7)
                    val zeldaSaved = if (ActivityCloud.hasZeldaToken(context))
                        ActivityCloud.syncZeldaDailySteps(context, hc, 7) else 0
                    Triple(local.getJSONArray("records").length(), saved, zeldaSaved)
                }
                status.text = "✓ Ποδηλασία: ${syncResult.second} σύνολα · Zelda: ${syncResult.third} σύνολα. Τοπικό ιστορικό: ${syncResult.first} μετρήσεις."
                if (autoCloseAfterSync) finish()
            } catch (e: Exception) {
                status.text = e.message ?: "Αποτυχία συγχρονισμού βημάτων."
                if (autoCloseAfterSync) finish()
            }
        }
    }
    private var busy=false
    private fun sync(days: Long) {
        val hc=client?:return
        if(busy)return
        busy=true
        lifecycleScope.launch {
            try {
                status.text="Ανάγνωση μετρήσεων..."
                val generation=PrivateStore.generation(this@ActivitySettingsActivity)
                val result=withContext(Dispatchers.IO){PrivateStore.merge(this@ActivitySettingsActivity,HealthReader.collect(hc,days),generation)}
                status.text="Σύνολο ιστορικού: "+result.getJSONArray("records").length()+" εγγραφές."
            } catch(e:kotlinx.coroutines.CancellationException){throw e}
            catch(e:Exception){status.text="Αποτυχία ανάγνωσης. Έλεγξε τις άδειες και την περίοδο."}
            finally{busy=false}
        }
    }
    private fun enableBackground(){
        val hc=client?:return
        if(hc.features.getFeatureStatus(HealthConnectFeatures.FEATURE_READ_HEALTH_DATA_IN_BACKGROUND)!=HealthConnectFeatures.FEATURE_STATUS_AVAILABLE){status.text="Η συσκευή δεν υποστηρίζει ανάγνωση στο παρασκήνιο.";return}
        lifecycleScope.launch {
            val granted=hc.permissionController.getGrantedPermissions()
            if(granted.intersect(permissions).isEmpty()){status.text="Δώσε πρώτα άδεια στις μετρήσεις.";return@launch}
            if(backgroundPermission in granted)scheduleSync() else requestBackground.launch(setOf(backgroundPermission))
        }
    }
    private fun scheduleSync(){
        ActivitySyncScheduler.setEnabled(this,true)
        status.text="Προγραμματίστηκε ημερήσιος συγχρονισμός περίπου στις 22:00. Η ακριβής ώρα εξαρτάται από το Android."
    }
    private fun showHistory(){
        lifecycleScope.launch {
            try{val o=withContext(Dispatchers.IO){PrivateStore.snapshot(this@ActivitySettingsActivity)};val rows=o.getJSONArray("records");val counts=linkedMapOf<String,Int>();for(i in 0 until rows.length()){val type=rows.getJSONObject(i).getString("type");counts[type]=(counts[type]?:0)+1};status.text="Σύνολο: "+rows.length()+"\nΤελευταίος συγχρονισμός: "+o.optString("lastSync","—")+"\n"+counts.entries.joinToString("\n"){it.key+": "+it.value}}
            catch(e:Exception){status.text="Αδυναμία ανάγνωσης ιστορικού."}
        }
    }
    private fun backup(){
        if(busy||pending!=null)return
        val input=EditText(this).apply{inputType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD;hint="Τουλάχιστον 12 χαρακτήρες"}
        AlertDialog.Builder(this).setTitle("Συνθηματικό αντιγράφου").setMessage("Φύλαξε το συνθηματικό. Δεν μπορεί να ανακτηθεί.").setView(input).setNegativeButton("Άκυρο",null).setPositiveButton("Εξαγωγή"){_,_->
            val password=input.text.toString();input.text.clear()
            if(password.length<12){status.text="Χρειάζονται τουλάχιστον 12 χαρακτήρες.";return@setPositiveButton}
            busy=true
            lifecycleScope.launch{
                try{
                    pending=withContext(Dispatchers.IO){BackupCrypto.seal(PrivateStore.snapshot(this@ActivitySettingsActivity).toString(),password)}
                    saveFile.launch("activity-backup.activity")
                }catch(e:Exception){pending=null;status.text="Αποτυχία δημιουργίας αντιγράφου."}
                finally{busy=false}
            }
        }.show()
    }
}
