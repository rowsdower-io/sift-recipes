package com.sift.recipes.extraction

import com.sift.recipes.domain.model.ExtractionResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

class RecipeFetcher(
    private val parser: RecipeHtmlParser = RecipeHtmlParser(),
    private val client: OkHttpClient = defaultOkHttpClient(),
) {
    suspend fun fetchAndExtract(rawInput: String): ExtractionResult = withContext(Dispatchers.IO) {
        val normalizedUrl = normalizeUrl(rawInput)
            ?: return@withContext ExtractionResult.Error(
                message = "Please enter a valid web address (starting with https://).",
                canRetryInBrowser = false,
            )

        val request = Request.Builder()
            .url(normalizedUrl)
            .header(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 15; Pixel 9) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36",
            )
            .header(
                "Accept",
                "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,*/*;q=0.8",
            )
            .header("Accept-Language", "en-US,en;q=0.9")
            .header("Upgrade-Insecure-Requests", "1")
            .build()

        try {
            client.newCall(request).execute().use { response ->
                val finalUrl = response.request.url.toString()
                val body = response.body.string()

                if (response.code == 403 || response.code == 429 || response.code == 503) {
                    if (body.isNotBlank()) {
                        val parsed = parser.parse(body, finalUrl)
                        if (parsed is ExtractionResult.Success) return@withContext parsed
                    }
                    return@withContext ExtractionResult.BrowserVerificationRequired(
                        url = finalUrl,
                        reason = "This site blocked direct fetching (HTTP ${response.code}). Open it in the in-app browser to verify and extract.",
                    )
                }

                if (!response.isSuccessful) {
                    return@withContext ExtractionResult.Error(
                        message = "The site responded with HTTP ${response.code}. Check the link or try opening it in the in-app browser.",
                        canRetryInBrowser = true,
                    )
                }

                parser.parse(body, finalUrl)
            }
        } catch (e: IOException) {
            ExtractionResult.Error(
                message = "Couldn't reach the website (${e.localizedMessage ?: "network error"}). Check your internet connection.",
                canRetryInBrowser = true,
            )
        }
    }

    suspend fun extractFromHtml(html: String, url: String): ExtractionResult = withContext(Dispatchers.Default) {
        parser.parse(html, url)
    }

    companion object {
        fun normalizeUrl(rawInput: String): String? {
            val trimmed = rawInput.trim()
            if (trimmed.isBlank()) return null

            val candidate = RecipeTextCleaner.extractFirstUrl(trimmed)
                ?: if (!trimmed.contains(" ") && trimmed.contains(".")) {
                    "https://$trimmed"
                } else {
                    return null
                }

            return if (candidate.startsWith("http://", ignoreCase = true) ||
                candidate.startsWith("https://", ignoreCase = true)
            ) {
                candidate
            } else {
                null
            }
        }

        private fun defaultOkHttpClient(): OkHttpClient =
            OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .followRedirects(true)
                .followSslRedirects(true)
                .build()
    }
}
