package com.ejemplo.kurikuri

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import org.json.JSONArray
import org.json.JSONObject

class PlayerActivity : AppCompatActivity() {

    private lateinit var root: FrameLayout
    private lateinit var web: WebView
    private lateinit var titleView: TextView
    private lateinit var episodeLabel: TextView
    private lateinit var episodeInput: EditText
    private lateinit var statusView: TextView
    private lateinit var episodeGrid: LinearLayout
    private lateinit var episodePanel: ScrollView
    private lateinit var topBar: View
    private lateinit var controlsBar: View
    private lateinit var languageButton: Button
    private lateinit var episodesButton: Button

    private var seriesId = ""
    private var aniId = ""
    private var seriesTitle = ""
    private var language = "sub"
    private var requestedEpisode = 1
    private var currentEpisodeIndex = -1
    private var episodes: List<JSONObject> = emptyList()
    private var fullscreenView: View? = null
    private var fullscreenCallback: WebChromeClient.CustomViewCallback? = null

    private val chromeClient = object : WebChromeClient() {
        override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
            if (view == null || fullscreenView != null) {
                callback?.onCustomViewHidden()
                return
            }
            fullscreenView = view
            fullscreenCallback = callback
            topBar.visibility = View.GONE
            controlsBar.visibility = View.GONE
            episodePanel.visibility = View.GONE
            statusView.visibility = View.GONE
            root.addView(
                view,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            )
        }

        override fun getDefaultVideoPoster(): Bitmap =
            Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).apply {
                eraseColor(Color.TRANSPARENT)
            }

        override fun onHideCustomView() {
            val view = fullscreenView ?: return
            root.removeView(view)
            fullscreenView = null
            topBar.visibility = View.VISIBLE
            controlsBar.visibility = View.VISIBLE
            fullscreenCallback?.onCustomViewHidden()
            fullscreenCallback = null
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(5, 6, 8)
        window.navigationBarColor = Color.rgb(5, 6, 8)

        seriesId = intent.getStringExtra("seriesId").orEmpty()
        aniId = intent.getStringExtra("aniId").orEmpty()
        seriesTitle = intent.getStringExtra("title").orEmpty().ifBlank { aniId }
        requestedEpisode = intent.getStringExtra("ep")?.toIntOrNull()?.takeIf { it > 0 } ?: 1
        language = intent.getStringExtra("lang")?.takeIf { it == "sub" || it == "dub" } ?: "sub"

        setContentView(R.layout.activity_player)
        root = findViewById(R.id.root)
        web = findViewById(R.id.web)
        titleView = findViewById(R.id.player_title)
        episodeLabel = findViewById(R.id.current_episode)
        episodeInput = findViewById(R.id.episode_input)
        statusView = findViewById(R.id.player_status)
        episodeGrid = findViewById(R.id.episode_grid)
        episodePanel = findViewById(R.id.episode_panel)
        topBar = findViewById(R.id.player_top_bar)
        controlsBar = findViewById(R.id.episode_controls)
        languageButton = findViewById(R.id.language_button)
        episodesButton = findViewById(R.id.episodes_button)

        titleView.text = seriesTitle.ifBlank { "Reproductor" }
        episodeInput.setText(requestedEpisode.toString())
        updateLanguageButton()

        web.setBackgroundColor(Color.BLACK)
        web.setLayerType(View.LAYER_TYPE_HARDWARE, null)
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.settings.mediaPlaybackRequiresUserGesture = false
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest
            ): Boolean = shouldBlockNavigation(request.url)

            @Deprecated("Deprecated in Java")
            override fun shouldOverrideUrlLoading(view: WebView?, url: String): Boolean =
                shouldBlockNavigation(Uri.parse(url))

            private fun shouldBlockNavigation(uri: Uri): Boolean {
                if (uri.scheme != "http" && uri.scheme != "https") return false
                val host = uri.host?.lowercase() ?: return true
                val isAllowed = host == "megaplay.buzz" ||
                    host.endsWith(".megaplay.buzz") ||
                    host == "anikotoapi.site" ||
                    host.endsWith(".anikotoapi.site")
                return !isAllowed
            }
        }
        web.webChromeClient = chromeClient

        findViewById<Button>(R.id.back_button).setOnClickListener { finish() }
        findViewById<Button>(R.id.previous_episode).setOnClickListener { moveEpisode(-1) }
        findViewById<Button>(R.id.next_episode).setOnClickListener { moveEpisode(1) }
        findViewById<Button>(R.id.go_episode).setOnClickListener {
            val number = episodeInput.text.toString().toIntOrNull()
            if (number == null || number < 1) {
                showStatus("Escribe un número de episodio válido")
            } else {
                playEpisode(number)
            }
        }
        languageButton.setOnClickListener {
            language = if (language == "sub") "dub" else "sub"
            updateLanguageButton()
            if (currentEpisodeIndex >= 0) playEpisode(episodeNumber(currentEpisodeIndex))
        }
        episodesButton.setOnClickListener {
            val visible = episodePanel.visibility != View.VISIBLE
            episodePanel.visibility = if (visible) View.VISIBLE else View.GONE
            episodesButton.text = if (visible) "Cerrar" else "Episodios"
        }

        loadSeries()
    }

    private fun loadSeries() {
        if (seriesId.isBlank() || seriesId == "null") {
            showStatus("No se recibió el ID de la serie")
            return
        }

        showStatus("Cargando episodios…")
        Thread {
            try {
                val response = JSONObject(Api.getJson("/series/${Uri.encode(seriesId)}"))
                val data = response.optJSONObject("data")
                val nestedSeries = data?.optJSONObject("series") ?: response.optJSONObject("series")
                val episodeArray = response.optJSONArray("episodes")
                    ?: data?.optJSONArray("episodes")
                    ?: nestedSeries?.optJSONArray("episodes")
                    ?: JSONArray()
                val loadedEpisodes = (0 until episodeArray.length())
                    .mapNotNull { episodeArray.optJSONObject(it) }
                runOnUiThread {
                    episodes = loadedEpisodes
                    if (episodes.isEmpty()) {
                        showStatus("La serie no tiene episodios disponibles")
                    } else {
                        populateEpisodeGrid()
                        playEpisode(requestedEpisode)
                    }
                }
            } catch (error: Exception) {
                runOnUiThread {
                    showStatus("No se pudieron cargar episodios: ${error.message ?: "Error de conexión"}")
                }
            }
        }.start()
    }

    private fun playEpisode(number: Int) {
        val index = episodes.indices.firstOrNull { episodeNumber(it) == number }
            ?: (number - 1).takeIf { it in episodes.indices }
        if (index == null) {
            web.loadUrl("about:blank")
            showStatus("Episodio $number no disponible")
            return
        }

        currentEpisodeIndex = index
        val episode = episodes[index]
        val selectedNumber = episodeNumber(index)
        episodeInput.setText(selectedNumber.toString())
        episodeLabel.text = "Ep $selectedNumber"
        updateEpisodeSelection()

        val embedUrl = episode.optJSONObject("embed_url")
            ?.optString(language)
            .orEmpty()
            .takeUnless { it.isBlank() || it == "null" }
        val embedId = episode.optString("episode_embed_id")
            .takeUnless { it.isBlank() || it == "null" }
        val playerUrl = embedUrl ?: embedId?.let {
            "${Api.PLAYER}/s-2/${Uri.encode(it)}/$language"
        }
        if (playerUrl.isNullOrBlank()) {
            web.loadUrl("about:blank")
            showStatus("No hay reproducción ${language.uppercase()} para el episodio $selectedNumber")
            return
        }

        val escapedUrl = playerUrl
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
                <iframe src="$escapedUrl" width="100%" height="100%" frameborder="0"
                    allow="autoplay; fullscreen; encrypted-media; picture-in-picture"
                    allowfullscreen></iframe>
            </body>
            </html>
        """.trimIndent()
        statusView.visibility = View.GONE
        web.loadDataWithBaseURL("https://anikotoapi.site/", iframeHtml, "text/html", "UTF-8", null)
    }

    private fun populateEpisodeGrid() {
        episodeGrid.removeAllViews()
        val rowSize = 4
        episodes.indices.chunked(rowSize).forEach { rowIndices ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
            }
            rowIndices.forEach { index ->
                val number = episodeNumber(index)
                val button = Button(this).apply {
                    text = "Ep $number"
                    isAllCaps = false
                    textSize = 12f
                    setTextColor(Color.WHITE)
                    setPadding(4, 0, 4, 0)
                    setBackgroundResource(R.drawable.glass_episode_bg)
                    setOnClickListener {
                        episodePanel.visibility = View.GONE
                        episodesButton.text = "Episodios"
                        playEpisode(number)
                    }
                }
                val params = LinearLayout.LayoutParams(0, dp(42), 1f).apply {
                    setMargins(dp(4), dp(4), dp(4), dp(4))
                }
                row.addView(button, params)
            }
            episodeGrid.addView(
                row,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            )
        }
    }

    private fun updateEpisodeSelection() {
        for (rowIndex in 0 until episodeGrid.childCount) {
            val row = episodeGrid.getChildAt(rowIndex) as? LinearLayout ?: continue
            for (buttonIndex in 0 until row.childCount) {
                val button = row.getChildAt(buttonIndex) as? Button ?: continue
                val index = rowIndex * 4 + buttonIndex
                button.setBackgroundResource(
                    if (index == currentEpisodeIndex) {
                        R.drawable.glass_episode_selected_bg
                    } else {
                        R.drawable.glass_episode_bg
                    }
                )
            }
        }
    }

    private fun moveEpisode(offset: Int) {
        val target = currentEpisodeIndex + offset
        if (target !in episodes.indices) {
            showStatus(if (offset < 0) "Ya estás en el primer episodio" else "Ya estás en el último episodio")
            return
        }
        playEpisode(episodeNumber(target))
    }

    private fun episodeNumber(index: Int): Int {
        val episode = episodes.getOrNull(index) ?: return index + 1
        for (key in arrayOf("episode", "episode_number", "number")) {
            val value = episode.opt(key)
            val number = when (value) {
                is Number -> value.toInt()
                is String -> value.toIntOrNull() ?: value.toDoubleOrNull()?.toInt()
                else -> null
            }
            if (number != null && number > 0) return number
        }
        return index + 1
    }

    private fun updateLanguageButton() {
        languageButton.text = language.uppercase()
    }

    private fun showStatus(message: String) {
        statusView.text = message
        statusView.visibility = View.VISIBLE
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        when {
            fullscreenView != null -> chromeClient.onHideCustomView()
            episodePanel.visibility == View.VISIBLE -> {
                episodePanel.visibility = View.GONE
                episodesButton.text = "Episodios"
            }
            else -> super.onBackPressed()
        }
    }
}
