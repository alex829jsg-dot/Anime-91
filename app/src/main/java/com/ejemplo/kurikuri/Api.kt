package com.ejemplo.kurikuri

import java.net.HttpURLConnection
import java.net.URL

object Api {
    const val BASE = "https://anikotoapi.site"
    val CONTENT_BASE: String = BuildConfig.CONTENT_API_BASE_URL.trim().trimEnd('/')

    private const val TIMEOUT_MS = 15000
    private const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"

    fun getJson(path: String): String = requestJson(BASE, path)

    fun getContentJson(path: String): String {
        if (CONTENT_BASE.isBlank()) {
            throw IllegalStateException(
                "Backend de Kuri Kuri sin configurar. Define CONTENT_API_BASE_URL con la URL pública del backend."
            )
        }
        return requestJson(CONTENT_BASE, path)
    }

    private fun requestJson(base: String, path: String): String {
        val connection = URL(base.trimEnd('/') + "/" + path.trimStart('/'))
            .openConnection() as HttpURLConnection
        return try {
            connection.requestMethod = "GET"
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.setRequestProperty("User-Agent", USER_AGENT)
            connection.setRequestProperty("Accept", "application/json")
            val code = connection.responseCode
            if (code !in 200..299) error("HTTP $code")
            connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }
}
