package com.lunara.tracker

import com.lunara.tracker.data.HoroscopeClient
import com.lunara.tracker.data.HoroscopeResult
import com.lunara.tracker.data.HttpRequest
import com.lunara.tracker.data.HttpResponse
import com.lunara.tracker.data.HttpTransport
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

private class FakeHoroscopeTransport(
    private val handler: (HttpRequest) -> HttpResponse
) : HttpTransport {
    val requests = mutableListOf<HttpRequest>()
    override suspend fun execute(request: HttpRequest): HttpResponse {
        requests.add(request)
        return handler(request)
    }
}

class HoroscopeClientTest {

    @Test
    fun fetchDailyHoroscopeParsesValidPayload() = runTest {
        val transport = FakeHoroscopeTransport { req ->
            assertEquals("GET", req.method)
            assertTrue(req.url.contains("sign=taurus"))
            assertTrue(req.url.contains("day=TODAY"))
            HttpResponse(
                statusCode = 200,
                body = """{"data":{"date":"Dec 6, 2026","sign":"Taurus","horoscope":"Steady focus brings calm progress."},"status":200,"success":true}"""
            )
        }

        val client = HoroscopeClient(transport)
        val result = client.fetchDailyHoroscope("  Taurus ")

        assertTrue(result is HoroscopeResult.Success)
        val data = (result as HoroscopeResult.Success).data
        assertEquals("Dec 6, 2026", data.date)
        assertEquals("Taurus", data.sign)
        assertEquals("Steady focus brings calm progress.", data.horoscope)
    }

    @Test
    fun fetchDailyHoroscopeFollows301And308Redirects() = runTest {
        val transport = FakeHoroscopeTransport { req ->
            when (req.url) {
                "https://horoscope-app-api.vercel.app/api/v1/get-horoscope/daily?sign=leo&day=TODAY" ->
                    HttpResponse(
                        statusCode = 301,
                        body = "",
                        headers = mapOf("location" to "https://cdn.horoscope.example/v1/daily?sign=leo")
                    )
                "https://cdn.horoscope.example/v1/daily?sign=leo" ->
                    HttpResponse(
                        statusCode = 308,
                        body = "",
                        headers = mapOf("Location" to "/v2/daily?sign=leo")
                    )
                "https://cdn.horoscope.example/v2/daily?sign=leo" ->
                    HttpResponse(
                        statusCode = 200,
                        body = """{"data":{"date":"2026-12-06","sign":"Leo","horoscope":"Bright energy lights your path."}}"""
                    )
                else -> HttpResponse(statusCode = 404, body = "{}")
            }
        }

        val client = HoroscopeClient(transport)
        val result = client.fetchDailyHoroscope("Leo")

        assertTrue(result is HoroscopeResult.Success)
        val data = (result as HoroscopeResult.Success).data
        assertEquals("Bright energy lights your path.", data.horoscope)
        assertEquals(3, transport.requests.size)
    }

    @Test
    fun fetchDailyHoroscopeFallsBackCleanlyWhenOfflineOrErrored() = runTest {
        val offlineTransport = FakeHoroscopeTransport {
            throw IOException("Network unreachable")
        }
        val offlineClient = HoroscopeClient(offlineTransport)
        val offlineResult = offlineClient.fetchDailyHoroscope("aries")
        assertTrue(offlineResult is HoroscopeResult.Fallback)

        val loopTransport = FakeHoroscopeTransport {
            HttpResponse(
                statusCode = 302,
                body = "",
                headers = mapOf("Location" to "https://horoscope-app-api.vercel.app/api/v1/get-horoscope/daily?sign=aries&day=TODAY")
            )
        }
        val loopClient = HoroscopeClient(loopTransport)
        val loopResult = loopClient.fetchDailyHoroscope("aries")
        assertTrue(loopResult is HoroscopeResult.Fallback)
        assertTrue((loopResult as HoroscopeResult.Fallback).reason.contains("redirects"))
    }
}
