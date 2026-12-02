package gr.seemsfunny.activitybridge

import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.webkit.WebViewFeature
import androidx.webkit.WebSettingsCompat

class HomeActivity : ComponentActivity() {
    private lateinit var web: WebView
    private val homeUrl = "https://seemsfunny21.github.io/applications/"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(7, 20, 38)
        window.navigationBarColor = Color.rgb(7, 20, 38)
        window.decorView.systemUiVisibility = 0

        web = WebView(this)
        web.setBackgroundColor(Color.rgb(7, 20, 38))
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.settings.databaseEnabled = true
        web.settings.allowFileAccess = false
        web.settings.allowContentAccess = false
        web.settings.javaScriptCanOpenWindowsAutomatically = false
        web.settings.setSupportMultipleWindows(false)
        web.settings.loadsImagesAutomatically = true
        web.settings.mediaPlaybackRequiresUserGesture = true
        web.settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
        web.settings.safeBrowsingEnabled = true
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, true)

        web.webChromeClient = WebChromeClient()
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val uri = request.url
                if (uri.scheme == "seemsfunnyapp" && uri.host == "activity") {
                    startActivity(Intent(this@HomeActivity, ActivitySettingsActivity::class.java))
                    return true
                }
                if (uri.scheme == "seemsfunnyactivity" && uri.host == "connect") {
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

        setContentView(web)
        if (savedInstanceState == null) web.loadUrl(homeUrl) else web.restoreState(savedInstanceState)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (::web.isInitialized && web.canGoBack()) web.goBack() else moveTaskToBack(true)
            }
        })
    }

    override fun onSaveInstanceState(outState: Bundle) {
        if (::web.isInitialized) web.saveState(outState)
        super.onSaveInstanceState(outState)
    }

    override fun onDestroy() {
        if (::web.isInitialized) {
            web.stopLoading()
            web.loadUrl("about:blank")
            web.destroy()
        }
        super.onDestroy()
    }
}
