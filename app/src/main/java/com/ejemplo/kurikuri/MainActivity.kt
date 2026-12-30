package com.ejemplo.kurikuri

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.appcompat.app.AppCompatActivity
import org.json.JSONObject

class MainActivity : AppCompatActivity() {

    private lateinit var web: WebView

    inner class AndroidBridge {
        @JavascriptInterface
        fun openPlayer(seriesId: String?, aniId: String?, title: String?, ep: String?, lang: String?) {
            launchPlayer(seriesId, aniId, title, ep, lang)
        }

        @JavascriptInterface
        fun openPlayer(seriesId: String?, aniId: String?, title: String?) {
            launchPlayer(seriesId, aniId, title, null, null)
        }

        @JavascriptInterface
        fun openPlayer(aniId: String?, title: String?) {
            launchPlayer(null, aniId, title, null, null)
        }

        private fun launchPlayer(seriesId: String?, aniId: String?, title: String?, ep: String?, lang: String?) {
            runOnUiThread {
                val intent = Intent(this@MainActivity, PlayerActivity::class.java).apply {
                    putExtra("seriesId", seriesId.orEmpty())
                    putExtra("aniId", aniId.orEmpty())
                    putExtra("title", title.orEmpty())
                    putExtra("ep", ep?.takeIf { it.isNotBlank() } ?: "1")
                    putExtra("lang", lang?.takeIf { it == "sub" || it == "dub" } ?: "sub")
                }
                startActivity(intent)
            }
        }

        @JavascriptInterface
        fun fetchRecentAnime(page: Int) {
            val safePage = if (page < 1) 1 else page
            Thread {
                val result = runCatching {
                    Api.getJson("/recent-anime?page=$safePage&per_page=50")
                }
                runOnUiThread {
                    val ok = result.isSuccess
                    val payload = result.getOrElse { it.message ?: "Error de conexión" }
                    val escaped = JSONObject.quote(payload)
                    web.evaluateJavascript(
                        "window.__onNativeCatalog && window.__onNativeCatalog($ok, $escaped);",
                        null
                    )
                }
            }.start()
        }

        @JavascriptInterface
        fun fetchSeries(seriesId: String) {
            Thread {
                val result = runCatching {
                    Api.getJson("/series/$seriesId")
                }
                runOnUiThread {
                    val ok = result.isSuccess
                    val payload = result.getOrElse { it.message ?: "Error de conexión" }
                    val escaped = JSONObject.quote(payload)
                    web.evaluateJavascript(
                        "window.__onNativeSeries && window.__onNativeSeries($ok, $escaped);",
                        null
                    )
                }
            }.start()
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.statusBarColor = Color.parseColor("#06070a")
        window.navigationBarColor = Color.parseColor("#06070a")

        web = WebView(this).apply {
            setBackgroundColor(Color.parseColor("#06070a"))
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.allowFileAccess = true
            webViewClient = WebViewClient()
            webChromeClient = WebChromeClient()
            addJavascriptInterface(AndroidBridge(), "AndroidBridge")
        }

        setContentView(web)
        web.loadUrl("file:///android_asset/kuri-kuri.html")
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (web.canGoBack()) {
            web.goBack()
        } else {
            super.onBackPressed()
        }
    }
}
