package com.ejemplo.kurikuri

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import org.json.JSONObject

class MainActivity : AppCompatActivity() {

    private lateinit var web: WebView
    private lateinit var root: FrameLayout
    private var splashView: View? = null
    private var mainPageFinished = false
    private var minimumSplashElapsed = false
    private var splashRemovalStarted = false
    private val splashHandler = Handler(Looper.getMainLooper())
    private var animatedSplash: AnimatedImageDrawable? = null
    private val minimumSplashTask = Runnable {
        minimumSplashElapsed = true
        dismissSplashIfReady()
    }
    private val maximumSplashTask = Runnable { dismissSplashIfReady(force = true) }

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

        window.statusBarColor = Color.parseColor("#0D0F14")
        window.navigationBarColor = Color.parseColor("#0D0F14")
        root = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#0D0F14"))
        }

        web = WebView(this).apply {
            id = R.id.web
            setBackgroundColor(Color.parseColor("#0D0F14"))
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.allowFileAccess = true
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    mainPageFinished = true
                    dismissSplashIfReady()
                }
            }
            webChromeClient = WebChromeClient()
            addJavascriptInterface(AndroidBridge(), "AndroidBridge")
        }

        root.addView(
            web,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )
        splashView = createSplashView().also { splash ->
            root.addView(
                splash,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            )
        }
        setContentView(root)
        splashHandler.postDelayed(minimumSplashTask, MINIMUM_SPLASH_DURATION_MS)
        splashHandler.postDelayed(maximumSplashTask, MAXIMUM_SPLASH_DURATION_MS)
        animatedSplash?.start()
        web.loadUrl("file:///android_asset/kuri-kuri.html")
    }

    private fun createSplashView(): View {
        val splashRoot = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#0D0F14"))
        }
        loadSplashBackground()?.let { drawable ->
            splashRoot.addView(
                ImageView(this).apply {
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    setImageDrawable(drawable)
                },
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            )
        }

        val splashContent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            createAnimatedImageView()
        } else {
            createLegacySplashWebView()
        }
        if (splashContent != null) {
            splashRoot.addView(
                splashContent,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            )
        } else {
            splashRoot.addView(
                TextView(this).apply {
                    text = "Kuri Kuri"
                    textSize = 36f
                    setTextColor(Color.WHITE)
                    typeface = android.graphics.Typeface.create(
                        "sans-serif",
                        android.graphics.Typeface.BOLD
                    )
                    gravity = android.view.Gravity.CENTER
                },
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            )
        }
        return splashRoot
    }

    private fun createAnimatedImageView(): ImageView? {
        val drawable = try {
            ImageDecoder.decodeDrawable(ImageDecoder.createSource(assets, "intro.gif"))
        } catch (error: Exception) {
            Log.w(TAG, "No se pudo cargar assets/intro.gif", error)
            return null
        }
        if (drawable is AnimatedImageDrawable) {
            drawable.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
            animatedSplash = drawable
        }
        return ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            setImageDrawable(drawable)
        }
    }

    private fun createLegacySplashWebView(): WebView? {
        try {
            assets.open("intro.gif").use { }
        } catch (error: Exception) {
            Log.w(TAG, "No se pudo abrir assets/intro.gif para el splash", error)
            return null
        }
        return WebView(this).apply {
            setBackgroundColor(Color.TRANSPARENT)
            isVerticalScrollBarEnabled = false
            isHorizontalScrollBarEnabled = false
            settings.javaScriptEnabled = true
            settings.setSupportZoom(false)
            settings.builtInZoomControls = false
            settings.displayZoomControls = false
            settings.allowFileAccess = true
            loadDataWithBaseURL(
                "file:///android_asset/",
                """
                    <!doctype html>
                    <html><head><meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no">
                    <style>html,body{margin:0;padding:0;width:100%;height:100%;overflow:hidden;background:transparent}
                    img{display:block;width:100%;height:100%;object-fit:contain}</style></head>
                    <body><img src="intro.gif" onerror="this.style.display='none'"></body></html>
                """.trimIndent(),
                "text/html",
                "UTF-8",
                null
            )
        }
    }

    private fun loadSplashBackground(): Drawable? {
        val resourceId = resources.getIdentifier("splash_bg", "drawable", packageName)
        if (resourceId != 0) return getDrawable(resourceId)
        return try {
            val bitmap = assets.open("splash_bg.jpg").use { BitmapFactory.decodeStream(it) }
            if (bitmap == null) {
                Log.w(TAG, "No se encontró una imagen válida para el fondo del splash")
                null
            } else {
                BitmapDrawable(resources, bitmap)
            }
        } catch (error: Exception) {
            Log.w(TAG, "No se encontró splash_bg.jpg; se usará el fondo sólido", error)
            GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.parseColor("#111827"), Color.parseColor("#0D0F14"))
            )
        }
    }

    private fun dismissSplashIfReady(force: Boolean = false) {
        if (splashRemovalStarted || (!force && (!minimumSplashElapsed || !mainPageFinished))) return
        splashRemovalStarted = true
        splashHandler.removeCallbacks(minimumSplashTask)
        splashHandler.removeCallbacks(maximumSplashTask)
        animatedSplash?.stop()
        splashView?.animate()
            ?.alpha(0f)
            ?.setDuration(400)
            ?.withEndAction {
                splashView?.let(root::removeView)
                splashView = null
            }
            ?.start()
    }

    override fun onDestroy() {
        splashHandler.removeCallbacks(minimumSplashTask)
        splashHandler.removeCallbacks(maximumSplashTask)
        animatedSplash?.stop()
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (web.canGoBack()) {
            web.goBack()
        } else {
            super.onBackPressed()
        }
    }

    companion object {
        private const val TAG = "MainActivity"
        private const val MINIMUM_SPLASH_DURATION_MS = 2_200L
        private const val MAXIMUM_SPLASH_DURATION_MS = 4_500L
    }
}
