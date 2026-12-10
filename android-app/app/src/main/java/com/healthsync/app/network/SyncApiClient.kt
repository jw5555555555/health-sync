package com.healthsync.app.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSink
import okio.GzipSink
import okio.buffer
import java.io.IOException
import java.util.concurrent.TimeUnit

class SyncApiClient {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    /**
     * Single shared OkHttpClient to maximize HTTP keep-alive & TLS session reuse,
     * minimizing radio active time and battery drain.
     */
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .retryOnConnectionFailure(false) // Let WorkManager handle exponential backoff
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun testConnection(
        baseUrl: String,
        bearerToken: String,
    ): Result<ServerHealthResponseDto> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanBase = baseUrl.trim().trimEnd('/')
            require(cleanBase.startsWith("http://") || cleanBase.startsWith("https://")) {
                "服务器地址必须以 http:// 或 https:// 开头"
            }

            val reqBuilder = Request.Builder()
                .url("$cleanBase/api/v1/health")
                .get()
            if (bearerToken.isNotBlank()) {
                reqBuilder.header("Authorization", "Bearer ${bearerToken.trim()}")
            }

            httpClient.newCall(reqBuilder.build()).execute().use { response ->
                val bodyStr = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw IOException("HTTP ${response.code}: ${bodyStr.take(200)}")
                }
                json.decodeFromString<ServerHealthResponseDto>(bodyStr)
            }
        }
    }

    suspend fun uploadBatch(
        baseUrl: String,
        bearerToken: String,
        batch: SyncBatchRequestDto,
        gzipEnabled: Boolean,
    ): SyncBatchResponseDto = withContext(Dispatchers.IO) {
        val cleanBase = baseUrl.trim().trimEnd('/')
        val payloadStr = json.encodeToString(batch)
        val rawBody = payloadStr.toRequestBody(jsonMediaType)
        val finalBody = if (gzipEnabled) gzipRequestBody(rawBody) else rawBody

        val reqBuilder = Request.Builder()
            .url("$cleanBase/api/v1/sync/batch")
            .header("X-Device-Id", batch.device.deviceId)
            .post(finalBody)

        if (gzipEnabled) {
            reqBuilder.header("Content-Encoding", "gzip")
        }
        if (bearerToken.isNotBlank()) {
            reqBuilder.header("Authorization", "Bearer ${bearerToken.trim()}")
        }

        httpClient.newCall(reqBuilder.build()).execute().use { response ->
            val bodyStr = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IOException("上传失败 HTTP ${response.code}: ${bodyStr.take(300)}")
            }
            if (bodyStr.isBlank()) {
                SyncBatchResponseDto(status = "ok", batchId = batch.batchId)
            } else {
                json.decodeFromString<SyncBatchResponseDto>(bodyStr)
            }
        }
    }

    private fun gzipRequestBody(delegate: RequestBody): RequestBody = object : RequestBody() {
        override fun contentType() = delegate.contentType()
        override fun contentLength(): Long = -1L
        override fun writeTo(sink: BufferedSink) {
            GzipSink(sink).buffer().use { gzipSink ->
                delegate.writeTo(gzipSink)
            }
        }
    }
}
