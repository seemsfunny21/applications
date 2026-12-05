package gr.seemsfunny.activitybridge

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext

class NativeApplicationActivity : ComponentActivity() {
    private var requestedModule by mutableStateOf<String?>(null)
    private var routeRequest by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedModule = intent.getStringExtra("open_module")
        window.statusBarColor = android.graphics.Color.rgb(7, 20, 38)
        window.navigationBarColor = android.graphics.Color.rgb(7, 20, 38)
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, true)
        setContent {
            ApplicationsNativeTheme {
                NativeApplicationsRoot(initialRoute = requestedModule, routeRequest = routeRequest)
            }
        }
        lifecycleScope.launch {
            delay(2200)
            AppUpdater.check(this@NativeApplicationActivity)
        }
    }

    override fun onResume() {
        super.onResume()
        AppUpdater.installPending(this)
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        requestedModule = intent.getStringExtra("open_module")
        routeRequest++
    }
}

private val NativeNavy = Color(0xFF071426)
private val NativeCardTop = Color(0xFF173E68)
private val NativeCardBottom = Color(0xFF0C2949)
private val NativeBlue = Color(0xFF70BFFF)
private val NativeText = Color(0xFFF2F8FF)
private val NativeMuted = Color(0xFFB5CDE6)

@Composable
private fun ApplicationsNativeTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = NativeBlue,
            onPrimary = NativeNavy,
            secondary = Color(0xFF48C89A),
            background = NativeNavy,
            surface = Color(0xFF102743),
            onSurface = NativeText,
            onBackground = NativeText
        ),
        content = content
    )
}

@Composable
private fun NativeApplicationsRoot(initialRoute: String? = null, routeRequest: Int = 0) {
    var selected by rememberSaveable { mutableStateOf(initialRoute) }
    androidx.compose.runtime.LaunchedEffect(initialRoute, routeRequest) { if (!initialRoute.isNullOrBlank()) selected = initialRoute }
    val module = NativeModule.entries.firstOrNull { it.route == selected }

    BackHandler(enabled = selected != null) { selected = null }

    Surface(modifier = Modifier.fillMaxSize(), color = NativeNavy) {
        if (module == null) {
            NativeLauncher(onSelect = { selected = it.route })
        } else {
            NativeModuleHost(module = module, onBack = { selected = null })
        }
    }
}

@Composable
private fun NativeLauncher(onSelect: (NativeModule) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF12345B), NativeNavy, NativeNavy)
                )
            )
            .padding(horizontal = 12.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "Οι εφαρμογές μου",
            color = NativeText,
            fontSize = 25.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "seemsfunny",
            color = NativeMuted,
            fontSize = 11.sp,
            letterSpacing = 2.sp
        )
        Spacer(Modifier.height(18.dp))
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 104.dp),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(9.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            items(NativeModule.allIncluded, key = { it.route }) { item ->
                NativeModuleCard(item = item, onClick = { onSelect(item) })
            }
        }
    }
}

@Composable
private fun NativeModuleCard(item: NativeModule, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .height(112.dp),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, Color(0x665DA8F2)),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.linearGradient(listOf(NativeCardTop, NativeCardBottom)))
                .padding(8.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = item.symbol,
                    color = NativeBlue,
                    fontSize = 25.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = item.title,
                    color = NativeText,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun NativeModuleHost(module: NativeModule, onBack: () -> Unit) {
    val context = LocalContext.current
    if (module == NativeModule.SUDOKU) { NativeSudokuScreen(context, onBack); return }
    if (module == NativeModule.REVERSI) { NativeReversiScreen(context, onBack); return }
    if (module == NativeModule.ADMIN) {
        AdminScreen(context = context, onBack = onBack)
        return
    }
    if (module == NativeModule.VOLTES) {
        VoltesScreen(context, onBack)
        return
    }
    if (module == NativeModule.STAFF || module == NativeModule.ADEIES || module == NativeModule.DOULEIA || module == NativeModule.APOTHIKI || module == NativeModule.PREDICTIONS) {
        var authenticated by remember(module.route) {
            mutableStateOf(!NativeAuthRepository.sessionToken(context).isNullOrBlank())
        }
        if (!authenticated) {
            NativeLoginScreen(context, module.title, onBack) { authenticated = true }
        } else {
            val logout = {
                NativeAuthRepository.logout(context)
                authenticated = false
            }
            when (module) {
                NativeModule.DOULEIA -> DromologiaScreen(context, onBack, logout)
                NativeModule.APOTHIKI -> WarehouseScreen(context, onBack, logout)
                NativeModule.PREDICTIONS -> PredictionsScreen(context, onBack, logout)
                else -> WorkDirectoryScreen(context, module.route, onBack, logout)
            }
        }
        return
    }
    if (module == NativeModule.ACTIVITY) {
        ActivityScreen(context = LocalContext.current, onBack = onBack)
        return
    }
    if (module == NativeModule.KAIROS) {
        KairosScreen(context = LocalContext.current, onBack = onBack)
        return
    }
    if (module == NativeModule.REMINDER) {
        ReminderScreen(context = LocalContext.current, onBack = onBack)
        return
    }
    if (module == NativeModule.PARKING) {
        ParkingScreen(context = LocalContext.current, onBack = onBack)
        return
    }
    if (module == NativeModule.TV_GUIDE) {
        TVGuideScreen(context = LocalContext.current, onBack = onBack)
        return
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NativeNavy)
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Start
        ) {
            Card(
                onClick = onBack,
                colors = CardDefaults.cardColors(containerColor = Color(0xFF173B61)),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text(
                    text = "‹  Εφαρμογές",
                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp),
                    color = NativeText,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
        Spacer(Modifier.height(24.dp))
        Text(
            text = module.title,
            color = NativeText,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = module.subtitle,
            color = NativeMuted,
            fontSize = 12.sp,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(18.dp))
        Text(
            text = "Δεν υπάρχει καταχωρισμένη native διαδρομή για αυτή την ενότητα.",
            color = NativeMuted,
            fontSize = 13.sp,
            textAlign = TextAlign.Center
        )
    }
}
