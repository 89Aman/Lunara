package com.lunara.tracker.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.URI
import java.net.URLEncoder

data class DailyHoroscope(
    val date: String,
    val sign: String,
    val horoscope: String
)

sealed class HoroscopeResult {
    data class Success(val data: DailyHoroscope) : HoroscopeResult()
    data class Fallback(val reason: String) : HoroscopeResult()
}

@Serializable
private data class HoroscopeApiResponseDto(
    val data: HoroscopePayloadDto? = null
)

@Serializable
private data class HoroscopePayloadDto(
    val date: String = "",
    val sign: String = "",
    val horoscope: String = ""
)

/**
 * Fetches daily horoscopes with redirect support and clean offline fallback.
 */
class HoroscopeClient(
    private val transport: HttpTransport = UrlConnectionHttpTransport(),
    private val baseUrl: String = DEFAULT_BASE_URL
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun fetchDailyHoroscope(sign: String): HoroscopeResult {
        val normalizedSign = sign.trim().lowercase()
        if (normalizedSign.isBlank()) {
            return HoroscopeResult.Fallback("Missing zodiac sign")
        }

        val encodedSign = URLEncoder.encode(normalizedSign, Charsets.UTF_8.name())
        var currentUrl = "$baseUrl?sign=$encodedSign&day=TODAY"

        for (hop in 0..MAX_REDIRECTS) {
            val response = runCatching {
                transport.execute(
                    HttpRequest(
                        method = "GET",
                        url = currentUrl,
                        headers = mapOf("Accept" to "application/json")
                    )
                )
            }.getOrElse { error ->
                return HoroscopeResult.Fallback(error.message ?: "Network unavailable")
            }

            if (response.statusCode in REDIRECT_CODES) {
                if (hop == MAX_REDIRECTS) {
                    return HoroscopeResult.Fallback("Too many redirects")
                }
                val location = response.headers.entries
                    .firstOrNull { it.key.equals("Location", ignoreCase = true) }
                    ?.value
                    ?.trim()
                if (location.isNullOrBlank()) {
                    return HoroscopeResult.Fallback("Redirect missing Location header")
                }
                currentUrl = runCatching { URI(currentUrl).resolve(location).toString() }
                    .getOrElse { return HoroscopeResult.Fallback("Invalid redirect URL") }
                continue
            }

            if (response.statusCode !in 200..299) {
                return HoroscopeResult.Fallback("HTTP ${response.statusCode}")
            }

            val parsed = runCatching {
                json.decodeFromString(HoroscopeApiResponseDto.serializer(), response.body)
            }.getOrNull() ?: return HoroscopeResult.Fallback("Invalid horoscope response")

            val payload = parsed.data
                ?: return HoroscopeResult.Fallback("Missing horoscope data")
            val text = payload.horoscope.trim()
            if (text.isEmpty()) {
                return HoroscopeResult.Fallback("Empty horoscope text")
            }

            return HoroscopeResult.Success(
                DailyHoroscope(
                    date = payload.date.trim(),
                    sign = payload.sign.trim().ifEmpty { normalizedSign },
                    horoscope = text
                )
            )
        }

        return HoroscopeResult.Fallback("Too many redirects")
    }

    companion object {
        const val DEFAULT_BASE_URL = "https://horoscope-app-api.vercel.app/api/v1/get-horoscope/daily"
        private const val MAX_REDIRECTS = 5
        private val REDIRECT_CODES = setOf(301, 302, 307, 308)
    }
}
