package gr.seemsfunny.activitybridge

import android.Manifest
import android.app.DownloadManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.view.View
import android.widget.FrameLayout
import android.widget.Toast
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.ValueCallback
import android.webkit.URLUtil
import android.webkit.WebViewClient
import android.webkit.JavascriptInterface
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.StepsRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.activity.OnBackPressedCallback
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat

class HomeActivity : ComponentActivity() {
    private lateinit var web: WebView
    private lateinit var root: FrameLayout
    private var pendingFileChooser: ValueCallback<Array<Uri>>? = null
    private val fileChooserLauncher = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        pendingFileChooser?.onReceiveValue(uris.takeIf { it.isNotEmpty() }?.toTypedArray())
        pendingFileChooser = null
    }
    private val homeUrl = "https://seemsfunny21.github.io/applications/"
    private var pendingGeoCallback: GeolocationPermissions.Callback? = null
    private var pendingGeoOrigin: String? = null
    @Volatile private var profileStepsSyncRunning = false
    private var pendingProfileStepsPermission = false
    private val stepsPermission = HealthPermission.getReadPermission(StepsRecord::class)
    private val requestProfileStepsPermission = registerForActivityResult(PermissionController.createRequestPermissionResultContract()) { granted ->
        val retry = pendingProfileStepsPermission
        pendingProfileStepsPermission = false
        if (retry && stepsPermission in granted) ProfileActivityBridge().syncProfileSteps()
    }

    companion object {
        private const val GEOLOCATION_REQUEST_CODE = 7314
        private const val TRUSTED_GEO_HOST = "seemsfunny21.github.io"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(7, 20, 38)
        window.navigationBarColor = Color.rgb(7, 20, 38)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            window.isNavigationBarContrastEnforced = false
            window.isStatusBarContrastEnforced = false
        }

        root = FrameLayout(this).apply { setBackgroundColor(Color.rgb(7, 20, 38)) }
        web = WebView(this).apply {
            setBackgroundColor(Color.rgb(7, 20, 38))
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        // Apply insets to the WebView's OUTER layout bounds, not its internal padding.
        // This reduces the actual web viewport, so fixed-bottom page buttons cannot
        // render underneath Android's gesture/three-button navigation area.
        root.addView(web)
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val safe = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or
                    WindowInsetsCompat.Type.displayCutout()
            )
            val lp = web.layoutParams as FrameLayout.LayoutParams
            if (lp.leftMargin != safe.left || lp.topMargin != safe.top ||
                lp.rightMargin != safe.right || lp.bottomMargin != safe.bottom) {
                lp.setMargins(safe.left, safe.top, safe.right, safe.bottom)
                web.layoutParams = lp
            }
            insets
        }

        web.settings.javaScriptEnabled = true
        web.addJavascriptInterface(ProfileActivityBridge(), "SeemsFunnyActivity")
        web.settings.userAgentString = web.settings.userAgentString + " SeemsFunnyAndroidApp/1"
        web.settings.domStorageEnabled = true
        web.settings.databaseEnabled = true
        web.settings.allowFileAccess = false
        web.settings.allowContentAccess = true
        web.settings.javaScriptCanOpenWindowsAutomatically = false
        web.settings.setSupportMultipleWindows(false)
        web.settings.loadsImagesAutomatically = true
        web.settings.mediaPlaybackRequiresUserGesture = true
        web.settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
        web.settings.safeBrowsingEnabled = true
        web.settings.setGeolocationEnabled(true)
        // Clear any stale per-origin WebView denial left by an earlier APK version.
        // The trusted HTTPS origin will be re-authorized below using Android runtime permission.
        GeolocationPermissions.getInstance().clear("https://seemsfunny21.github.io")
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, true)

        web.webChromeClient = object : WebChromeClient() {
            override fun onShowFileChooser(
                view: WebView,
                filePathCallback: ValueCallback<Array<Uri>>,
                fileChooserParams: WebChromeClient.FileChooserParams
            ): Boolean {
                pendingFileChooser?.onReceiveValue(null)
                pendingFileChooser = filePathCallback
                return try {
                    fileChooserLauncher.launch(arrayOf("*/*"))
                    true
                } catch (_: Exception) {
                    pendingFileChooser = null
                    false
                }
            }

            override fun onGeolocationPermissionsShowPrompt(
                origin: String,
                callback: GeolocationPermissions.Callback
            ) {
                val uri = runCatching { Uri.parse(origin) }.getOrNull()
                if (uri?.scheme != "https" || uri.host != TRUSTED_GEO_HOST) {
                    callback.invoke(origin, false, false)
                    return
                }

                val fineGranted = ContextCompat.checkSelfPermission(
                    this@HomeActivity, Manifest.permission.ACCESS_FINE_LOCATION
                ) == PackageManager.PERMISSION_GRANTED
                val coarseGranted = ContextCompat.checkSelfPermission(
                    this@HomeActivity, Manifest.permission.ACCESS_COARSE_LOCATION
                ) == PackageManager.PERMISSION_GRANTED

                if (fineGranted || coarseGranted) {
                    callback.invoke(origin, true, true)
                    return
                }

                // WebView geolocation needs both an Android runtime permission and
                // an explicit WebChromeClient grant for the requesting HTTPS origin.
                pendingGeoCallback?.invoke(pendingGeoOrigin.orEmpty(), false, false)
                pendingGeoOrigin = origin
                pendingGeoCallback = callback
                ActivityCompat.requestPermissions(
                    this@HomeActivity,
                    arrayOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    ),
                    GEOLOCATION_REQUEST_CODE
                )
            }
        }

        web.setDownloadListener { downloadUrl, userAgent, contentDisposition, mimeType, _ ->
            val uri = runCatching { Uri.parse(downloadUrl) }.getOrNull()
            if (uri == null || uri.scheme !in setOf("https", "http")) {
                Toast.makeText(this, "Δεν υποστηρίζεται αυτή η μορφή λήψης.", Toast.LENGTH_SHORT).show()
            } else {
                runCatching {
                    val filename = URLUtil.guessFileName(downloadUrl, contentDisposition, mimeType)
                        .replace(Regex("""[\\/:*?"<>|]"""), "_")
                    val request = DownloadManager.Request(uri)
                        .setTitle(filename)
                        .setDescription("Λήψη αρχείου από το Applications")
                        .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                        .setDestinationInExternalFilesDir(this, Environment.DIRECTORY_DOWNLOADS, filename)
                        .setMimeType(mimeType?.takeIf { it.isNotBlank() } ?: "application/octet-stream")
                        .addRequestHeader("User-Agent", userAgent?.takeIf { it.isNotBlank() } ?: web.settings.userAgentString)
                    CookieManager.getInstance().getCookie(downloadUrl)?.takeIf { it.isNotBlank() }?.let {
                        request.addRequestHeader("Cookie", it)
                    }
                    val manager = getSystemService(DOWNLOAD_SERVICE) as DownloadManager
                    manager.enqueue(request)
                    Toast.makeText(this, "Ξεκίνησε η λήψη: $filename", Toast.LENGTH_SHORT).show()
                }.onFailure {
                    Toast.makeText(this, "Δεν ήταν δυνατή η λήψη του αρχείου.", Toast.LENGTH_LONG).show()
                }
            }
        }

        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val uri = request.url
                if (uri.scheme == "seemsfunnyapp" && uri.host == "activity") {
                    startActivity(Intent(this@HomeActivity, ActivitySettingsActivity::class.java))
                    return true
                }
                if (uri.scheme == "seemsfunnyactivity" && (uri.host == "connect" || uri.host == "sync")) {
                    startActivity(Intent(Intent.ACTION_VIEW, uri))
                    return true
                }
                if (uri.scheme == "https" || uri.scheme == "http") return false
                if (uri.scheme == "mailto" || uri.scheme == "tel") {
                    runCatching { startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                    return true
                }
                return true
            }

            override fun onPageFinished(view: WebView, url: String) {
                super.onPageFinished(view, url)
                if (url.substringBefore("?").trimEnd('/') != homeUrl.trimEnd('/')) return
                view.evaluateJavascript(
                    """(function(){
                        if(window.__seemsfunnyNativeActivityHook)return;
                        window.__seemsfunnyNativeActivityHook=true;
                        // The cycling app is rendered inside the same-origin Voltes iframe.
                        // Its profile screen notifies this host explicitly; observing the
                        // top-level document cannot see DOM changes inside that iframe.
                        window.addEventListener('message',function(event){
                          var frame=document.getElementById('frame-voltes');
                          if(event.origin!=='https://seemsfunny21.github.io'||!frame||event.source!==frame.contentWindow)return;
                          if(!event.data||event.data.type!=='voltes:profile-open')return;
                          try{window.SeemsFunnyActivity.syncProfileSteps();}catch(e){}
                        });
                        window.__seemsFunnyStepsSynced=function(){
                          try{if(typeof gameCall==='function')gameCall('state').then(function(){if(document.querySelector('.member-profile')&&typeof render==='function')render();});}catch(e){}
                        };
                        document.addEventListener('click',function(event){
                          var tile=event.target&&event.target.closest?event.target.closest('#tab-activity'):null;
                          if(!tile)return;
                          event.preventDefault();
                          event.stopImmediatePropagation();
                          window.location.href='seemsfunnyapp://activity';
                        },true);
                    })();""",
                    null
                )
            }
        }

        setContentView(root)
        ViewCompat.requestApplyInsets(root)
        if (savedInstanceState == null) web.loadUrl(homeUrl) else web.restoreState(savedInstanceState)

        lifecycleScope.launch {
            delay(2200)
            AppUpdater.check(this@HomeActivity)
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (::web.isInitialized && web.canGoBack()) web.goBack() else moveTaskToBack(true)
            }
        })
    }

    private inner class ProfileActivityBridge {
        @JavascriptInterface
        fun syncProfileSteps() {
            if (profileStepsSyncRunning) return
            profileStepsSyncRunning = true
            lifecycleScope.launch {
                try {
                    if (HealthConnectClient.getSdkStatus(this@HomeActivity) != HealthConnectClient.SDK_AVAILABLE) return@launch
                    if (!ActivityCloud.hasToken(this@HomeActivity)) return@launch
                    val hc = HealthConnectClient.getOrCreate(this@HomeActivity)
                    val granted = hc.permissionController.getGrantedPermissions()
                    if (stepsPermission !in granted) {
                        pendingProfileStepsPermission = true
                        requestProfileStepsPermission.launch(setOf(stepsPermission))
                        return@launch
                    }
                    withContext(Dispatchers.IO) {
                        val context = this@HomeActivity
                        val generation = PrivateStore.generation(context)
                        val records = HealthReader.collect(hc, 7)
                        PrivateStore.merge(context, records, generation)
                        ActivityCloud.syncDailySteps(context, hc, 7)
                    }
                    web.post {
                        if (::web.isInitialized) web.evaluateJavascript("window.__seemsFunnyStepsSynced&&window.__seemsFunnyStepsSynced()", null)
                    }
                } catch (_: Exception) {
                    // A failed optional refresh must not interrupt profile navigation.
                } finally {
                    profileStepsSyncRunning = false
                }
            }
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != GEOLOCATION_REQUEST_CODE) return

        val granted = grantResults.indices.any {
            grantResults[it] == PackageManager.PERMISSION_GRANTED &&
                (permissions[it] == Manifest.permission.ACCESS_FINE_LOCATION ||
                    permissions[it] == Manifest.permission.ACCESS_COARSE_LOCATION)
        }
        pendingGeoCallback?.invoke(pendingGeoOrigin.orEmpty(), granted, granted)
        pendingGeoCallback = null
        pendingGeoOrigin = null
    }

    override fun onResume() {
        super.onResume()
        AppUpdater.installPending(this)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        if (::web.isInitialized) web.saveState(outState)
        super.onSaveInstanceState(outState)
    }

    override fun onDestroy() {
        pendingGeoCallback?.invoke(pendingGeoOrigin.orEmpty(), false, false)
        pendingGeoCallback = null
        pendingFileChooser?.onReceiveValue(null)
        pendingFileChooser = null
        pendingGeoOrigin = null
        if (::web.isInitialized) {
            web.stopLoading()
            web.loadUrl("about:blank")
            web.destroy()
        }
        super.onDestroy()
    }
}