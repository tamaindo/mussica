package com.mussica.app

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.WebViewAssetLoader
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.CopyOnWriteArrayList

class MainActivity : Activity() {
    private lateinit var web: WebView
    private var chooser: ValueCallback<Array<Uri>>? = null
    private val shared = CopyOnWriteArrayList<Uri>()   // file musik yang dibuka dari app lain
    private var loaded = false
    private var sent = 0

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = 0xFF0E0A1F.toInt()
        window.navigationBarColor = 0xFF1B1535.toInt()
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 2)

        // alamat tetap https://appassets.androidplatform.net supaya penyimpanan (IndexedDB) stabil
        val loader = WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(this)).build()

        web = WebView(this)
        web.setBackgroundColor(0xFF0E0A1F.toInt())
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.settings.mediaPlaybackRequiresUserGesture = false
        web.addJavascriptInterface(Bridge(), "Mussica")

        web.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                val path = request.url.path ?: ""
                if (path.startsWith("/open/")) {
                    val uri = shared.getOrNull(path.removePrefix("/open/").toIntOrNull() ?: -1) ?: return null
                    return try {
                        WebResourceResponse(
                            contentResolver.getType(uri) ?: "audio/mpeg", null,
                            contentResolver.openInputStream(uri)
                        )
                    } catch (e: Exception) { null }
                }
                return loader.shouldInterceptRequest(request.url)
            }

            override fun onPageFinished(view: WebView, url: String) { loaded = true; flush() }

            // kalau proses WebView mati (mis. kehabisan memori), app dimuat ulang, bukan ikut crash
            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                view.destroy(); recreate(); return true
            }
        }

        web.webChromeClient = object : WebChromeClient() {
            override fun onShowFileChooser(
                view: WebView, callback: ValueCallback<Array<Uri>>, params: WebChromeClient.FileChooserParams
            ): Boolean {
                chooser?.onReceiveValue(null)
                chooser = callback
                return try { startActivityForResult(params.createIntent(), 1); true }
                catch (e: Exception) { chooser = null; false }
            }
        }

        setContentView(web)
        web.loadUrl("https://appassets.androidplatform.net/assets/index.html")
        if (savedInstanceState == null) handle(intent)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 1) {
            chooser?.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(resultCode, data))
            chooser = null
        }
    }

    override fun onNewIntent(intent: Intent?) { super.onNewIntent(intent); handle(intent) }

    private fun handle(i: Intent?) {
        if (i == null || i.action != Intent.ACTION_VIEW) return
        val uri = i.data ?: return
        shared.add(uri)
        flush()
    }

    // kirim file yang dibuka dari app lain ke halaman; halaman mengambilnya lewat /open/<nomor>
    private fun flush() {
        if (!loaded || sent >= shared.size) return
        val arr = JSONArray()
        for (k in sent until shared.size) {
            val u = shared[k]
            var name = u.lastPathSegment ?: "audio"
            try {
                contentResolver.query(u, null, null, null, null)?.use { c ->
                    val ix = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (ix >= 0 && c.moveToFirst()) name = c.getString(ix)
                }
            } catch (e: Exception) {}
            arr.put(JSONObject().put("n", name).put("u", "/open/$k"))
        }
        sent = shared.size
        web.evaluateJavascript("openShared($arr)", null)
    }

    inner class Bridge {
        @JavascriptInterface
        fun playing(on: Boolean, title: String, artist: String) {
            try {
                val i = Intent(this@MainActivity, PlayService::class.java)
                    .putExtra("on", on).putExtra("t", title).putExtra("a", artist)
                if (on) startForegroundService(i) else stopService(i)
            } catch (e: Exception) {}
        }
    }

    // tombol kembali: tutup lapisan di halaman, atau minimalkan app (musik tetap jalan)
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() { if (web.canGoBack()) web.goBack() else moveTaskToBack(true) }

    override fun onDestroy() {
        stopService(Intent(this, PlayService::class.java))
        super.onDestroy()
    }
}
