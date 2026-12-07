package com.lunara.tracker.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

data class HttpRequest(
    val method: String,
    val url: String,
    val headers: Map<String, String> = emptyMap(),
    val body: String? = null,
    val readTimeoutMs: Int? = null
)

data class HttpResponse(
    val statusCode: Int,
    val body: String,
    val headers: Map<String, String> = emptyMap()
)

interface HttpTransport {
    suspend fun execute(request: HttpRequest): HttpResponse
}

class UrlConnectionHttpTransport(
    private val connectTimeoutMs: Int = 15_000,
    private val readTimeoutMs: Int = 15_000
) : HttpTransport {
    override suspend fun execute(request: HttpRequest): HttpResponse = withContext(Dispatchers.IO) {
        val connection = (URL(request.url).openConnection() as HttpURLConnection).apply {
            requestMethod = request.method
            connectTimeout = connectTimeoutMs
            readTimeout = request.readTimeoutMs ?: readTimeoutMs
            useCaches = false
            doInput = true
            request.headers.forEach { (k, v) -> setRequestProperty(k, v) }
            if (request.body != null) {
                doOutput = true
                if (!request.headers.keys.any { it.equals("Content-Type", ignoreCase = true) }) {
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                }
            }
        }

        try {
            if (request.body != null) {
                connection.outputStream.use { os ->
                    os.write(request.body.toByteArray(Charsets.UTF_8))
                }
            }
            val code = connection.responseCode
            val stream = if (code == HttpURLConnection.HTTP_NOT_MODIFIED || code == HttpURLConnection.HTTP_NO_CONTENT) {
                null
            } else if (code in 200..399) {
                runCatching { connection.inputStream }.getOrNull()
            } else {
                runCatching { connection.errorStream }.getOrNull()
            }
            val text = if (stream != null) {
                BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
            } else {
                ""
            }
            val responseHeaders = buildMap {
                connection.headerFields.forEach { (key, values) ->
                    if (key != null && !values.isNullOrEmpty()) {
                        put(key, values.last())
                    }
                }
            }
            HttpResponse(statusCode = code, body = text, headers = responseHeaders)
        } finally {
            connection.disconnect()
        }
    }
}
