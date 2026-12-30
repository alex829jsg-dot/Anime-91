package com.ejemplo.kurikuri

import java.net.HttpURLConnection
import java.net.URL

object Api {
    const val BASE = "https://anikotoapi.site"
    const val PLAYER = "https://megaplay.buzz/stream"

    private const val TIMEOUT_MS = 15000
    private const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"

    fun getJson(path: String): String {
        val connection = URL(BASE + path).openConnection() as HttpURLConnection
        return try {
            connection.requestMethod = "GET"
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.setRequestProperty("User-Agent", USER_AGENT)
            connection.setRequestProperty("Accept", "application/json")

            val code = connection.responseCode
            if (code !in 200..299) {
                error("HTTP $code")
            }

            connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }
}
