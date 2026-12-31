package com.ejemplo.kurikuri

import android.content.Context
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import org.json.JSONArray
import org.json.JSONObject

class PlayerActivity : AppCompatActivity() {

    private lateinit var playerView: PlayerView
    private lateinit var titleView: TextView
    private lateinit var episodeLabel: TextView
    private lateinit var episodeInput: EditText
    private lateinit var statusView: TextView
    private lateinit var episodeGrid: LinearLayout
    private lateinit var episodePanel: ScrollView
    private lateinit var topBar: View
    private lateinit var controlsBar: View
    private lateinit var languageButton: Button
    private lateinit var sourceButton: Button
    private lateinit var episodesButton: Button
    private lateinit var controlsToggle: Button

    private var player: ExoPlayer? = null
    private var seriesId = ""
    private var seriesTitle = ""
    private var language = "sub"
    private var requestedEpisode = 1
    private var currentEpisodeIndex = -1
    private var episodes: List<JSONObject> = emptyList()
    private var sources: List<PlaybackSource> = emptyList()
    private var controlsVisible = true
    private var selectedSource: PlaybackSource? = null
    private val controlsHandler = Handler(Looper.getMainLooper())
    private val hideControlsTask = Runnable { hideControlsIfAllowed() }
    private val progressTask = object : Runnable {
        override fun run() {
            saveProgress()
            controlsHandler.postDelayed(this, PROGRESS_SAVE_INTERVAL_MS)
        }
    }

    private data class PlaybackSource(
        val id: String,
        val url: String,
        val audio: String,
        val quality: String
    ) {
        val label: String get() = "${audio.uppercase()} · $quality"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(5, 6, 8)
        window.navigationBarColor = Color.rgb(5, 6, 8)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        WindowInsetsControllerCompat(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }

        seriesId = intent.getStringExtra("seriesId").orEmpty()
        seriesTitle = intent.getStringExtra("title").orEmpty().ifBlank { "Kuri Kuri" }
        requestedEpisode = intent.getStringExtra("ep")?.toIntOrNull()?.takeIf { it > 0 } ?: 1
        language = when (intent.getStringExtra("lang")) {
            "lat", "dub" -> "lat"
            else -> "sub"
        }

        setContentView(R.layout.activity_player)
        playerView = findViewById(R.id.player_view)
        titleView = findViewById(R.id.player_title)
        episodeLabel = findViewById(R.id.current_episode)
        episodeInput = findViewById(R.id.episode_input)
        statusView = findViewById(R.id.player_status)
        episodeGrid = findViewById(R.id.episode_grid)
        episodePanel = findViewById(R.id.episode_panel)
        topBar = findViewById(R.id.player_top_bar)
        controlsBar = findViewById(R.id.episode_controls)
        languageButton = findViewById(R.id.language_button)
        sourceButton = findViewById(R.id.source_button)
        episodesButton = findViewById(R.id.episodes_button)
        controlsToggle = findViewById(R.id.toggle_controls)

        titleView.text = seriesTitle
        episodeInput.setText(requestedEpisode.toString())
        updateLanguageButton()
        playerView.setKeepContentOnPlayerReset(true)
        playerView.setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)

        player = ExoPlayer.Builder(this).build().also { exo ->
            playerView.player = exo
            exo.addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    when (playbackState) {
                        Player.STATE_BUFFERING -> showStatus("Cargando vídeo…")
                        Player.STATE_READY -> statusView.visibility = View.GONE
                        Player.STATE_ENDED -> {
                            saveProgress(clear = true)
                            moveEpisode(1)
                        }
                    }
                }

                override fun onPlayerError(error: PlaybackException) {
                    showStatus("No se pudo reproducir esta fuente. Prueba otro servidor.")
                }
            })
        }

        findViewById<Button>(R.id.back_button).setOnClickListener { finish() }
        findViewById<Button>(R.id.previous_episode).setOnClickListener { moveEpisode(-1) }
        findViewById<Button>(R.id.next_episode).setOnClickListener { moveEpisode(1) }
        findViewById<Button>(R.id.go_episode).setOnClickListener {
            val number = episodeInput.text.toString().toIntOrNull()
            if (number == null || number < 1) showStatus("Escribe un número de episodio válido")
            else {
                hideEpisodeKeyboard()
                playEpisode(number)
            }
        }
        languageButton.setOnClickListener {
            language = if (language == "sub") "lat" else "sub"
            updateLanguageButton()
            if (currentEpisodeIndex >= 0) playEpisode(episodeNumber(currentEpisodeIndex))
        }
        sourceButton.setOnClickListener { showSourcePicker() }
        episodesButton.setOnClickListener {
            val visible = episodePanel.visibility != View.VISIBLE
            episodePanel.visibility = if (visible) View.VISIBLE else View.GONE
            episodesButton.text = if (visible) "Cerrar" else "Episodios"
            if (visible) controlsHandler.removeCallbacks(hideControlsTask) else scheduleControlsHide()
        }
        controlsToggle.setOnClickListener { if (controlsVisible) hideControls() else showControls() }
        playerView.setOnClickListener { showControls() }
        episodeInput.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus) showControls() else scheduleControlsHide()
        }

        controlsHandler.post(progressTask)
        loadEpisodes()
        showControls()
    }

    private fun loadEpisodes() {
        if (seriesId.isBlank() || seriesId == "null") {
            showStatus("No se recibió el identificador del anime")
            return
        }
        showStatus("Cargando episodios…")
        Thread {
            try {
                val response = JSONObject(Api.getContentJson("/api/anime/${android.net.Uri.encode(seriesId)}/episodios"))
                val array = response.optJSONArray("episodios") ?: JSONArray()
                val loaded = (0 until array.length()).mapNotNull { array.optJSONObject(it) }
                runOnUiThread {
                    episodes = loaded
                    if (episodes.isEmpty()) showStatus("No hay episodios disponibles en el catálogo")
                    else {
                        populateEpisodeGrid()
                        val saved = getPreferences(MODE_PRIVATE)
                            .getInt(progressKey(episodeIdForNumber(requestedEpisode)), 0)
                        playEpisode(requestedEpisode, saved.toLong() * 1000L)
                    }
                }
            } catch (error: Exception) {
                runOnUiThread {
                    showStatus("No se pudieron cargar episodios: ${error.message ?: "Error de conexión"}")
                }
            }
        }.start()
    }

    private fun playEpisode(number: Int, resumePositionMs: Long? = null) {
        val index = episodes.indices.firstOrNull { episodeNumber(it) == number }
            ?: (number - 1).takeIf { it in episodes.indices }
        if (index == null) {
            showStatus("Episodio $number no disponible")
            return
        }
        currentEpisodeIndex = index
        val episode = episodes[index]
        val selectedNumber = episodeNumber(index)
        episodeInput.setText(selectedNumber.toString())
        episodeLabel.text = "Ep $selectedNumber"
        updateEpisodeSelection()
        selectedSource = null
        sources = emptyList()
        sourceButton.text = "Servidor"
        player?.stop()

        showStatus("Buscando fuentes · episodio $selectedNumber…")
        val episodeId = episode.optString("id")
        if (episodeId.isBlank()) {
            showStatus("El episodio no tiene un identificador válido en la API")
            return
        }
        Thread {
            try {
                val response = JSONObject(Api.getContentJson("/api/episodio/${android.net.Uri.encode(episodeId)}/fuentes"))
                val array = response.optJSONArray("fuentes") ?: JSONArray()
                val loadedSources = (0 until array.length()).mapNotNull { i ->
                    val item = array.optJSONObject(i) ?: return@mapNotNull null
                    val url = item.optString("url")
                    val audio = item.optString("audio")
                    if (url.isBlank() || (audio != "sub" && audio != "lat")) return@mapNotNull null
                    PlaybackSource(
                        id = item.optString("id"),
                        url = url,
                        audio = audio,
                        quality = item.optString("calidad", "Auto")
                    )
                }
                runOnUiThread {
                    sources = loadedSources
                    val matching = sources.filter { it.audio == language }
                    if (matching.isEmpty()) {
                        showStatus(if (sources.isEmpty()) "Este episodio todavía no tiene fuentes activas" else "No hay fuente ${language.uppercase()} para este episodio")
                        if (sources.isNotEmpty()) showSourcePicker()
                    } else {
                        val preferred = matching.firstOrNull()
                        if (preferred != null) startSource(preferred, resumePositionMs)
                        if (matching.size > 1) showSourcePicker()
                    }
                }
            } catch (error: Exception) {
                runOnUiThread {
                    showStatus("Error consultando fuentes: ${error.message ?: "conexión"}")
                }
            }
        }.start()
    }

    private fun startSource(source: PlaybackSource, resumePositionMs: Long? = null) {
        selectedSource = source
        sourceButton.text = source.quality
        val mediaItem = MediaItem.Builder()
            .setUri(source.url)
            .setMimeType(MimeTypes.APPLICATION_M3U8)
            .build()
        player?.apply {
            setMediaItem(mediaItem)
            prepare()
            seekTo(resumePositionMs ?: getSavedPosition(currentEpisodeIndex))
            playWhenReady = true
        }
        statusView.visibility = View.GONE
        scheduleControlsHide()
    }

    private fun showSourcePicker() {
        val matching = sources.filter { it.audio == language }
        if (matching.isEmpty()) {
            showStatus("No hay servidores ${language.uppercase()} disponibles")
            return
        }
        val labels = matching.map { it.label }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Elegir servidor")
            .setItems(labels) { _, which ->
                matching.getOrNull(which)?.let { source ->
                    val position = player?.currentPosition ?: getSavedPosition(currentEpisodeIndex)
                    startSource(source, position)
                }
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun populateEpisodeGrid() {
        episodeGrid.removeAllViews()
        episodes.indices.chunked(4).forEach { indices ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            indices.forEach { index ->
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
                        hideEpisodeKeyboard()
                        playEpisode(number)
                    }
                }
                row.addView(button, LinearLayout.LayoutParams(0, dp(42), 1f).apply {
                    setMargins(dp(4), dp(4), dp(4), dp(4))
                })
            }
            episodeGrid.addView(row, LinearLayout.LayoutParams(
                ViewGroupLayout.MATCH_PARENT, ViewGroupLayout.WRAP_CONTENT
            ))
        }
    }

    private fun updateEpisodeSelection() {
        for (rowIndex in 0 until episodeGrid.childCount) {
            val row = episodeGrid.getChildAt(rowIndex) as? LinearLayout ?: continue
            for (buttonIndex in 0 until row.childCount) {
                val button = row.getChildAt(buttonIndex) as? Button ?: continue
                val index = rowIndex * 4 + buttonIndex
                button.setBackgroundResource(
                    if (index == currentEpisodeIndex) R.drawable.glass_episode_selected_bg
                    else R.drawable.glass_episode_bg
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
        val value = episode.optDouble("numero", Double.NaN)
        return if (!value.isNaN() && value > 0) value.toInt() else index + 1
    }

    private fun episodeIdForNumber(number: Int): String =
        episodes.firstOrNull { episodeNumber(episodes.indexOf(it)) == number }?.optString("id").orEmpty()

    private fun progressKey(episodeId: String): String = "progress:$seriesId:$episodeId"

    private fun getSavedPosition(index: Int): Long {
        val id = episodes.getOrNull(index)?.optString("id").orEmpty()
        return getPreferences(MODE_PRIVATE).getInt(progressKey(id), 0).toLong() * 1000L
    }

    private fun saveProgress(clear: Boolean = false) {
        if (currentEpisodeIndex !in episodes.indices) return
        val id = episodes[currentEpisodeIndex].optString("id")
        if (id.isBlank()) return
        val exo = player ?: return
        val position = if (clear) 0 else (exo.currentPosition / 1000L).toInt()
        getPreferences(MODE_PRIVATE).edit().putInt(progressKey(id), position).apply()
    }

    private fun updateLanguageButton() {
        languageButton.text = language.uppercase()
    }

    private fun showStatus(message: String) {
        statusView.text = message
        statusView.visibility = View.VISIBLE
        showControls()
    }

    private fun showControls() {
        controlsHandler.removeCallbacks(hideControlsTask)
        controlsVisible = true
        topBar.animate().cancel()
        controlsBar.animate().cancel()
        topBar.visibility = View.VISIBLE
        controlsBar.visibility = View.VISIBLE
        controlsToggle.visibility = View.VISIBLE
        topBar.animate().alpha(1f).setDuration(CONTROLS_FADE_DURATION_MS).start()
        controlsBar.animate().alpha(1f).setDuration(CONTROLS_FADE_DURATION_MS).start()
        controlsToggle.text = "⌃"
        scheduleControlsHide()
    }

    private fun scheduleControlsHide() {
        controlsHandler.removeCallbacks(hideControlsTask)
        if (episodePanel.visibility != View.VISIBLE && !episodeInput.hasFocus()) {
            controlsHandler.postDelayed(hideControlsTask, CONTROLS_HIDE_DELAY_MS)
        }
    }

    private fun hideControlsIfAllowed() {
        if (episodePanel.visibility == View.VISIBLE || episodeInput.hasFocus()) return
        hideControls()
    }

    private fun hideControls() {
        controlsHandler.removeCallbacks(hideControlsTask)
        controlsVisible = false
        topBar.animate().cancel()
        controlsBar.animate().cancel()
        topBar.animate().alpha(0f).setDuration(CONTROLS_FADE_DURATION_MS).withEndAction {
            if (!controlsVisible) topBar.visibility = View.GONE
        }.start()
        controlsBar.animate().alpha(0f).setDuration(CONTROLS_FADE_DURATION_MS).withEndAction {
            if (!controlsVisible) controlsBar.visibility = View.GONE
        }.start()
        controlsToggle.text = "⋯"
    }

    private fun hideEpisodeKeyboard() {
        (getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager)
            ?.hideSoftInputFromWindow(episodeInput.windowToken, 0)
        episodeInput.clearFocus()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onPause() {
        saveProgress()
        player?.pause()
        super.onPause()
    }

    override fun onDestroy() {
        controlsHandler.removeCallbacks(hideControlsTask)
        controlsHandler.removeCallbacks(progressTask)
        saveProgress()
        playerView.player = null
        player?.release()
        player = null
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (episodePanel.visibility == View.VISIBLE) {
            episodePanel.visibility = View.GONE
            episodesButton.text = "Episodios"
            scheduleControlsHide()
        } else super.onBackPressed()
    }

    private object ViewGroupLayout {
        const val MATCH_PARENT = -1
        const val WRAP_CONTENT = -2
    }

    companion object {
        private const val CONTROLS_HIDE_DELAY_MS = 3_500L
        private const val CONTROLS_FADE_DURATION_MS = 250L
        private const val PROGRESS_SAVE_INTERVAL_MS = 10_000L
    }
}
