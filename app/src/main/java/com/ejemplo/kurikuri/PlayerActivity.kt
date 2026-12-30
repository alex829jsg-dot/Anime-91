package com.ejemplo.kurikuri

import android.annotation.SuppressLint
import android.graphics.Color
import android.net.Uri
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
import org.json.JSONArray
import org.json.JSONObject

class PlayerActivity : AppCompatActivity() {

    private lateinit var root: FrameLayout
    private lateinit var web: WebView
    private lateinit var epInput: EditText
    private lateinit var titleView: TextView
    private var fullscreen: View? = null
    private var seriesId: String = ""
    private var aniId: String = ""
    private var displayTitle: String = ""
    private var lang: String = "sub"
    private var episodes = JSONArray()
    private var episodesLoaded = false
    private var episodesError: String? = null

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

        seriesId = intent.getStringExtra("seriesId").orEmpty()
        aniId = intent.getStringExtra("aniId").orEmpty()
        displayTitle = intent.getStringExtra("title").orEmpty().ifBlank { aniId }
        setContentView(R.layout.activity_player)

        root = findViewById(R.id.root)
        web = findViewById(R.id.web)
        epInput = findViewById(R.id.episode)
        titleView = findViewById(R.id.title)
        val langBtn = findViewById<Button>(R.id.lang)
        val playBtn = findViewById<Button>(R.id.play)

        titleView.text = displayTitle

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

        loadEpisodes()
    }

    private fun play() {
        val rawEp = epInput.text.toString().trim()
        val episodeNumber = rawEp.toIntOrNull()?.takeIf { it > 0 } ?: 1
        if (seriesId.isBlank() || seriesId == "null") {
            titleView.text = if (displayTitle.isBlank()) {
                "Falta el ID de la serie"
            } else {
                "$displayTitle · Falta el ID de la serie"
            }
            return
        }
        if (!episodesLoaded) {
            titleView.text = "Cargando episodios…"
            return
        }
        episodesError?.let {
            titleView.text = it
            return
        }
        if (episodes.length() == 0) {
            titleView.text = "La serie no tiene episodios disponibles"
            return
        }

        val episode = findEpisode(episodeNumber)
        if (episode == null) {
            titleView.text = "Episodio $episodeNumber no disponible"
            return
        }

        val embedUrl = episode.optJSONObject("embed_url")
            ?.optString(lang)
            .orEmpty()
            .takeUnless { it.isBlank() || it == "null" }
        val episodeEmbedId = episode.optString("episode_embed_id")
            .takeUnless { it.isBlank() || it == "null" }
        val playerUrl = embedUrl ?: episodeEmbedId?.let {
            "${Api.PLAYER}/s-2/${Uri.encode(it)}/$lang"
        }
        if (playerUrl.isNullOrBlank()) {
            titleView.text = "No hay reproducción ${lang.uppercase()} para el episodio $episodeNumber"
            return
        }

        epInput.setText(episodeNumber.toString())
        titleView.text = displayTitle
        loadIframe(playerUrl)
    }

    private fun loadEpisodes() {
        if (seriesId.isBlank() || seriesId == "null") {
            play()
            return
        }

        Thread {
            try {
                val response = JSONObject(Api.getJson("/series/${Uri.encode(seriesId)}"))
                val fetchedEpisodes = response.optJSONArray("episodes")
                    ?: response.optJSONObject("data")?.optJSONArray("episodes")
                    ?: JSONArray()
                runOnUiThread {
                    episodes = fetchedEpisodes
                    episodesLoaded = true
                    play()
                }
            } catch (error: Exception) {
                val message = "No se pudieron cargar episodios: ${error.message ?: "Error de conexión"}"
                runOnUiThread {
                    episodesLoaded = true
                    episodesError = message
                    titleView.text = message
                }
            }
        }.start()
    }

    private fun findEpisode(number: Int): JSONObject? {
        for (index in 0 until episodes.length()) {
            val episode = episodes.optJSONObject(index) ?: continue
            val episodeNumber = sequenceNumber(episode)
            if (episodeNumber == number) return episode
        }
        return episodes.optJSONObject(number - 1)
    }

    private fun sequenceNumber(episode: JSONObject): Int? {
        for (key in arrayOf("episode", "episode_number", "number")) {
            val value = episode.opt(key)
            val number = when (value) {
                is Number -> value.toInt()
                is String -> value.toIntOrNull() ?: value.toDoubleOrNull()?.toInt()
                else -> null
            }
            if (number != null) return number
        }
        return null
    }

    private fun loadIframe(url: String) {
        val safeUrl = url
            .replace("&", "&amp;")
            .replace("\"", "&quot;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
        val iframeHtml = """
            <!doctype html>
            <html>
            <head>
                <meta name="viewport" content="width=device-width, initial-scale=1">
                <style>
                    html, body { width: 100%; height: 100%; margin: 0; background: #000; overflow: hidden; }
                    iframe { display: block; width: 100%; height: 100%; border: 0; }
                </style>
            </head>
            <body>
                <iframe src="$safeUrl" width="100%" height="100%" frameborder="0"
                    allow="autoplay; fullscreen; encrypted-media; picture-in-picture"
                    allowfullscreen></iframe>
            </body>
            </html>
        """.trimIndent()
        web.loadDataWithBaseURL("https://anikotoapi.site/", iframeHtml, "text/html", "UTF-8", null)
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
