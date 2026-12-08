package com.sift.recipes.data

import com.sift.recipes.domain.model.ServerHealthResponse
import com.sift.recipes.domain.model.SyncRequestPayload
import com.sift.recipes.domain.model.SyncResponsePayload
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

class LanSyncClient(
    private val client: OkHttpClient = defaultClient(),
    private val json: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    },
) {
    suspend fun checkHealth(rawServerUrl: String): Result<ServerHealthResponse> = withContext(Dispatchers.IO) {
        val baseUrl = normalizeBaseUrl(rawServerUrl)
            ?: return@withContext Result.failure(
                IllegalArgumentException("Enter a valid server address, e.g. http://192.168.1.50:8765"),
            )

        val request = Request.Builder()
            .url("$baseUrl/api/v1/health")
            .get()
            .build()

        try {
            client.newCall(request).execute().use { response ->
                val body = response.body.string()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IOException("Server responded with HTTP ${response.code}."),
                    )
                }
                val health = runCatching { json.decodeFromString<ServerHealthResponse>(body) }
                    .getOrElse {
                        return@withContext Result.failure(
                            IOException("Unexpected response — is this a Sift LAN Sync server?"),
                        )
                    }
                if (health.service != "sift-sync") {
                    return@withContext Result.failure(
                        IOException("Endpoint did not identify as a Sift LAN Sync server."),
                    )
                }
                Result.success(health)
            }
        } catch (e: IOException) {
            Result.failure(
                IOException("Could not reach $baseUrl (${e.localizedMessage ?: "connection failed"}). Check LAN IP & port."),
            )
        }
    }

    suspend fun sync(
        rawServerUrl: String,
        payload: SyncRequestPayload,
    ): Result<SyncResponsePayload> = withContext(Dispatchers.IO) {
        val baseUrl = normalizeBaseUrl(rawServerUrl)
            ?: return@withContext Result.failure(
                IllegalArgumentException("Enter a valid server address, e.g. http://192.168.1.50:8765"),
            )

        val requestBody = json.encodeToString(payload).toRequestBody(JSON_MEDIA_TYPE)
        val request = Request.Builder()
            .url("$baseUrl/api/v1/sync")
            .post(requestBody)
            .build()

        try {
            client.newCall(request).execute().use { response ->
                val body = response.body.string()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IOException("Sync failed with HTTP ${response.code}."),
                    )
                }
                val parsed = runCatching { json.decodeFromString<SyncResponsePayload>(body) }
                    .getOrElse { err ->
                        return@withContext Result.failure(
                            IOException("Failed to parse sync response: ${err.localizedMessage}"),
                        )
                    }
                Result.success(parsed)
            }
        } catch (e: IOException) {
            Result.failure(
                IOException("Could not sync with $baseUrl (${e.localizedMessage ?: "network error"})."),
            )
        }
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        fun normalizeBaseUrl(raw: String): String? {
            val trimmed = raw.trim().trimEnd('/')
            if (trimmed.isBlank() || trimmed.contains(" ")) return null
            val withScheme = if (trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true)
            ) {
                trimmed
            } else {
                "http://$trimmed"
            }
            return runCatching {
                val uri = java.net.URI(withScheme)
                if (uri.host.isNullOrBlank()) null else withScheme
            }.getOrNull()
        }

        private fun defaultClient(): OkHttpClient =
            OkHttpClient.Builder()
                .connectTimeout(6, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .writeTimeout(15, TimeUnit.SECONDS)
                .build()
    }
}
