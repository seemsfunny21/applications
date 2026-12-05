package gr.seemsfunny.activitybridge

import android.net.Uri
import android.os.Bundle
import android.webkit.JavascriptInterface
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import androidx.webkit.WebViewAssetLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayInputStream

class DashboardActivity : ComponentActivity() {
    private lateinit var web: WebView
    private val url = "https://appassets.androidplatform.net/assets/index.html"
    private var fileChooser: ValueCallback<Array<Uri>>? = null
    private var pendingExport: Pair<String, String>? = null

    private val openDocument = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val callback = fileChooser
        fileChooser = null
        callback?.onReceiveValue(uri?.let { arrayOf(it) })
    }

    private val createDocument = registerForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val payload = pendingExport
        pendingExport = null
        if (uri != null && payload != null) {
            lifecycleScope.launch {
                runCatching {
                    withContext(Dispatchers.IO) {
                        contentResolver.openOutputStream(uri, "wt")?.use {
                            it.write(payload.second.toByteArray(Charsets.UTF_8))
                        } ?: error("No output stream")
                    }
                }.onFailure {
                    web.post { web.evaluateJavascript("window.nativeExportFailed&&window.nativeExportFailed()", null) }
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val loader = WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(this))
            .build()
        web = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.allowFileAccess = false
            settings.allowContentAccess = true
            settings.domStorageEnabled = false
            settings.setSupportMultipleWindows(false)
            settings.javaScriptCanOpenWindowsAutomatically = false
            addJavascriptInterface(NativeActivityBridge(), "NativeActivity")
            webChromeClient = object : WebChromeClient() {
                override fun onShowFileChooser(
                    view: WebView,
                    callback: ValueCallback<Array<Uri>>,
                    params: FileChooserParams
                ): Boolean {
                    fileChooser?.onReceiveValue(null)
                    fileChooser = callback
                    return try {
                        openDocument.launch(arrayOf("*/*"))
                        true
                    } catch (_: Exception) {
                        fileChooser = null
                        false
                    }
                }
            }
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true
                override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse {
                    val u = request.url
                    val allowed = u.scheme == "https" && u.host == "appassets.androidplatform.net" &&
                        u.path in setOf("/assets/index.html", "/assets/core.js", "/assets/adapters.js",
                            "/assets/vault.js", "/assets/icon.svg", "/assets/manifest.webmanifest")
                    return if (allowed) loader.shouldInterceptRequest(u) ?: blocked() else blocked()
                }
                override fun onPageFinished(view: WebView, loaded: String) {
                    if (loaded != url) return
                    lifecycleScope.launch {
                        try {
                            val snapshot = withContext(Dispatchers.IO) {
                                PrivateStore.snapshot(this@DashboardActivity).toString()
                            }
                            if (!isFinishing && !isDestroyed) {
                                view.evaluateJavascript("window.loadNativeSnapshot(" + JSONObject.quote(snapshot) + ")", null)
                            }
                        } catch (_: Exception) {
                            if (!isFinishing && !isDestroyed) view.evaluateJavascript("window.nativeReadFailed()", null)
                        }
                    }
                }
            }
        }
        setContentView(web)
        web.loadUrl(url)
    }

    private inner class NativeActivityBridge {
        @JavascriptInterface
        fun saveSnapshot(raw: String): String = try {
            require(raw.length <= 45 * 1024 * 1024) { "Το αρχείο είναι πολύ μεγάλο." }
            val incoming = JSONObject(raw).getJSONArray("records")
            val generation = PrivateStore.generation(this@DashboardActivity)
            val saved = PrivateStore.merge(this@DashboardActivity, incoming, generation)
            JSONObject().put("ok", true).put("snapshot", saved.toString()).toString()
        } catch (e: Exception) {
            JSONObject().put("ok", false).put("error", e.message ?: "Αποτυχία αποθήκευσης").toString()
        }

        @JavascriptInterface
        fun clearSnapshot(): String = try {
            PrivateStore.clear(this@DashboardActivity)
            JSONObject().put("ok", true)
                .put("snapshot", PrivateStore.snapshot(this@DashboardActivity).toString()).toString()
        } catch (e: Exception) {
            JSONObject().put("ok", false).put("error", e.message ?: "Αποτυχία διαγραφής").toString()
        }

        @JavascriptInterface
        fun exportText(name: String, mime: String, content: String) {
            if (name.length !in 1..100 || !name.matches(Regex("[A-Za-z0-9._-]+")) ||
                content.length > 45 * 1024 * 1024 || mime.length > 100) return
            runOnUiThread {
                pendingExport = mime to content
                createDocument.launch(name)
            }
        }
    }

    private fun blocked() = WebResourceResponse(
        "text/plain", "UTF-8", 403, "Blocked", emptyMap(), ByteArrayInputStream(ByteArray(0))
    )

    override fun onDestroy() {
        fileChooser?.onReceiveValue(null)
        fileChooser = null
        web.destroy()
        super.onDestroy()
    }
}