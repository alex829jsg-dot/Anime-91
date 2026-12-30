package com.ejemplo.kurikuri

import android.annotation.SuppressLint
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import org.json.JSONObject

class MainActivity : AppCompatActivity() {

    private lateinit var web: WebView
    private lateinit var root: FrameLayout
    private var splashView: View? = null
    private var splashDismissed = false
    private val splashHandler = Handler(Looper.getMainLooper())
    private var splashTimeout: Runnable? = null
    private var splashPulse: ValueAnimator? = null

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
        root = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#06070a"))
        }

        web = WebView(this).apply {
            id = R.id.web
            setBackgroundColor(Color.parseColor("#06070a"))
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.allowFileAccess = true
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    dismissSplash()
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
        splashTimeout = Runnable { dismissSplash() }
        splashTimeout?.let { splashHandler.postDelayed(it, 3_000) }
        web.loadUrl("file:///android_asset/kuri-kuri.html")
    }

    private fun createSplashView(): View {
        val splashRoot = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#06070a"))
        }
        val glow = View(this).apply {
            this.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                gradientType = GradientDrawable.RADIAL_GRADIENT
                gradientRadius = dp(145).toFloat()
                colors = intArrayOf(
                    Color.argb(72, 56, 189, 248),
                    Color.argb(28, 139, 92, 246),
                    Color.TRANSPARENT
                )
            }
            alpha = 0.8f
        }
        splashRoot.addView(
            glow,
            FrameLayout.LayoutParams(dp(290), dp(210), Gravity.CENTER).apply {
                topMargin = -dp(28)
            }
        )

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }
        val light = View(this).apply {
            this.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#7dd3fc"))
                setStroke(dp(2), Color.argb(170, 255, 255, 255))
            }
            alpha = 0f
            scaleX = 0.86f
            scaleY = 0.86f
            translationY = dp(8).toFloat()
        }
        content.addView(
            light,
            LinearLayout.LayoutParams(dp(18), dp(18)).apply {
                bottomMargin = dp(18)
            }
        )
        val title = TextView(this).apply {
            text = "Kuri Kuri"
            textSize = 38f
            setTextColor(Color.WHITE)
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            gravity = Gravity.CENTER
            alpha = 0f
            scaleX = 0.86f
            scaleY = 0.86f
            translationY = dp(10).toFloat()
        }
        content.addView(title)
        val subtitle = TextView(this).apply {
            text = "CINE & ANIME"
            textSize = 11f
            letterSpacing = 0.28f
            setTextColor(Color.parseColor("#cbd5e1"))
            gravity = Gravity.CENTER
            alpha = 0f
        }
        content.addView(
            subtitle,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(10)
            }
        )
        splashRoot.addView(
            content,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
        )

        AnimatorSet().apply {
            playTogether(
                ObjectAnimator.ofFloat(title, View.ALPHA, 0f, 1f),
                ObjectAnimator.ofFloat(title, View.SCALE_X, 0.86f, 1f),
                ObjectAnimator.ofFloat(title, View.SCALE_Y, 0.86f, 1f),
                ObjectAnimator.ofFloat(title, View.TRANSLATION_Y, dp(10).toFloat(), 0f),
                ObjectAnimator.ofFloat(light, View.ALPHA, 0f, 1f),
                ObjectAnimator.ofFloat(light, View.SCALE_X, 0.86f, 1f),
                ObjectAnimator.ofFloat(light, View.SCALE_Y, 0.86f, 1f),
                ObjectAnimator.ofFloat(light, View.TRANSLATION_Y, dp(8).toFloat(), 0f),
                ObjectAnimator.ofFloat(subtitle, View.ALPHA, 0f, 1f)
            )
            duration = 650
            interpolator = DecelerateInterpolator()
            start()
        }
        splashPulse = ValueAnimator.ofFloat(0.55f, 1f).apply {
            duration = 1_350
            repeatMode = ValueAnimator.REVERSE
            repeatCount = ValueAnimator.INFINITE
            addUpdateListener { animator ->
                val pulse = animator.animatedValue as Float
                glow.alpha = pulse * 0.8f
                glow.scaleX = 0.92f + pulse * 0.08f
                glow.scaleY = 0.92f + pulse * 0.08f
            }
            start()
        }
        return splashRoot
    }

    private fun dismissSplash() {
        if (splashDismissed) return
        splashDismissed = true
        splashTimeout?.let(splashHandler::removeCallbacks)
        splashPulse?.cancel()
        splashView?.animate()
            ?.alpha(0f)
            ?.setDuration(450)
            ?.withEndAction {
                splashView?.let(root::removeView)
                splashView = null
            }
            ?.start()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (web.canGoBack()) {
            web.goBack()
        } else {
            super.onBackPressed()
        }
    }
}
