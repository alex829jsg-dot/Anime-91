package com.ejemplo.kurikuri

import android.annotation.SuppressLint
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class PlayerActivity : AppCompatActivity() {

    private lateinit var root: FrameLayout
    private lateinit var web: WebView
    private lateinit var epInput: EditText
    private var fullscreen: View? = null
    private var aniId: String = ""
    private var lang: String = "sub"

    private val chromeClient = object : WebChromeClient() {
        private var customViewCallback: CustomViewCallback? = null

        override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
            if (view == null || fullscreen != null) {
                callback?.onCustomViewHidden()
                return
            }
            fullscreen = view
            customViewCallback = callback
            web.visibility = View.GONE
            root.addView(
                view,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            )
        }

        override fun onHideCustomView() {
            val view = fullscreen ?: return
            root.removeView(view)
            fullscreen = null
            web.visibility = View.VISIBLE
            customViewCallback?.onCustomViewHidden()
            customViewCallback = null
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.parseColor("#06070a")
        window.navigationBarColor = Color.parseColor("#06070a")

        aniId = intent.getStringExtra("aniId").orEmpty()
        setContentView(R.layout.activity_player)

        root = findViewById(R.id.root)
        web = findViewById(R.id.web)
        epInput = findViewById(R.id.episode)
        val titleView = findViewById<TextView>(R.id.title)
        val langBtn = findViewById<Button>(R.id.lang)
        val playBtn = findViewById<Button>(R.id.play)

        titleView.text = intent.getStringExtra("title").orEmpty()

        web.setBackgroundColor(Color.BLACK)
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.settings.mediaPlaybackRequiresUserGesture = false
        web.webViewClient = WebViewClient()
        web.webChromeClient = chromeClient

        playBtn.setOnClickListener { play() }
        langBtn.setOnClickListener {
            lang = if (lang == "sub") "dub" else "sub"
            langBtn.text = lang.uppercase()
            play()
        }

        play()
    }

    private fun play() {
        val rawEp = epInput.text.toString().trim()
        val ep = if (rawEp.isEmpty()) "1" else rawEp
        if (aniId.isNotBlank()) {
            web.loadUrl("${Api.PLAYER}/ani/$aniId/$ep/$lang")
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (fullscreen != null) {
            chromeClient.onHideCustomView()
        } else {
            super.onBackPressed()
        }
    }
}
