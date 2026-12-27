package com.example.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.net.URLEncoder

/**
 * Fetches genuine real-time YouTube search autocomplete suggestions without an API key.
 */
class YouTubeSuggestClient(
    private val client: OkHttpClient,
) {
    suspend fun fetchSuggestions(query: String): List<String> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.length < 2) return@withContext emptyList()
        val encoded = URLEncoder.encode(trimmed, "UTF-8")
        val url = "https://suggestqueries.google.com/complete/search?client=firefox&ds=yt&q=$encoded"
        val request = Request.Builder()
            .url(url)
            .header(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36",
            )
            .get()
            .build()

        runCatching {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use emptyList()
                val body = response.body?.string() ?: return@use emptyList()
                val root = JSONArray(body)
                val suggestionsArray = root.optJSONArray(1) ?: return@use emptyList()
                buildList {
                    for (i in 0 until minOf(suggestionsArray.length(), 8)) {
                        val suggestion = suggestionsArray.optString(i).trim()
                        if (suggestion.isNotEmpty()) add(suggestion)
                    }
                }
            }
        }.getOrDefault(emptyList())
    }
}
