package com.lunara.tracker

import com.lunara.tracker.data.ApiResult
import com.lunara.tracker.data.HttpRequest
import com.lunara.tracker.data.HttpResponse
import com.lunara.tracker.data.HttpTransport
import com.lunara.tracker.data.LunaraApiClient
import com.lunara.tracker.domain.CyclePhase
import com.lunara.tracker.domain.WellnessEngine
import com.lunara.tracker.model.LumiCycleContext
import com.lunara.tracker.model.OwnerForecast
import com.lunara.tracker.model.PeriodRecord
import com.lunara.tracker.ui.components.CycleVisualStage
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

private class LumiFakeHttpTransport(
    private val handler: (HttpRequest) -> HttpResponse
) : HttpTransport {
    val requests = mutableListOf<HttpRequest>()
    override suspend fun execute(request: HttpRequest): HttpResponse {
        requests.add(request)
        return handler(request)
    }
}

class LumiAndRedesignTest {

    @Test
    fun cycleVisualStageMapsAllCyclePhases() {
        assertEquals(CycleVisualStage.MENSTRUATION, CycleVisualStage.fromPhase(CyclePhase.CONFIRMED_PERIOD))
        assertEquals(CycleVisualStage.MENSTRUATION, CycleVisualStage.fromPhase(CyclePhase.PREDICTED_PERIOD))
        assertEquals(CycleVisualStage.EARLY_FOLLICULAR, CycleVisualStage.fromPhase(CyclePhase.FOLLICULAR))
        assertEquals(CycleVisualStage.PEAK_GLOW, CycleVisualStage.fromPhase(CyclePhase.HIGH_PREGNANCY_CHANCE))
        assertEquals(CycleVisualStage.PRE_PERIOD, CycleVisualStage.fromPhase(CyclePhase.LUTEAL))
        assertEquals(CycleVisualStage.NEUTRAL, CycleVisualStage.fromPhase(CyclePhase.NONE))
    }

    @Test
    fun delayedPeriodDaysReturnsNullWhenOnTimeOrOpenPeriodExists() {
        val today = LocalDate.of(2026, 7, 10)
        val forecast = OwnerForecast(status = "ready", predictedStartOn = "2026-07-10")
        val closedPastPeriod = PeriodRecord(
            id = "p1",
            startsOn = "2026-06-12",
            endsOn = "2026-06-16"
        )
        assertNull(WellnessEngine.delayedPeriodDays(today, forecast, listOf(closedPastPeriod)))

        val openPeriod = PeriodRecord(
            id = "p2",
            startsOn = "2026-07-08",
            endsOn = null
        )
        assertNull(
            WellnessEngine.delayedPeriodDays(
                LocalDate.of(2026, 7, 13),
                forecast,
                listOf(closedPastPeriod, openPeriod)
            )
        )
    }

    @Test
    fun delayedPeriodDaysReturnsExactDaysLateWhenPastPredictedStart() {
        val today = LocalDate.of(2026, 7, 14)
        val forecast = OwnerForecast(status = "ready", predictedStartOn = "2026-07-10")
        val closedPastPeriod = PeriodRecord(
            id = "p1",
            startsOn = "2026-06-12",
            endsOn = "2026-06-16"
        )
        assertEquals(4, WellnessEngine.delayedPeriodDays(today, forecast, listOf(closedPastPeriod)))

        val loggedOnPredicted = PeriodRecord(
            id = "p2",
            startsOn = "2026-07-11",
            endsOn = "2026-07-14"
        )
        assertNull(
            WellnessEngine.delayedPeriodDays(today, forecast, listOf(closedPastPeriod, loggedOnPredicted))
        )
        assertNull(WellnessEngine.delayedPeriodDays(today, null, listOf(closedPastPeriod)))
    }

    @Test
    fun sendChatMessageOmitsCycleContextWhenNullAndIncludesWhenOptedIn() = runTest {
        val transport = LumiFakeHttpTransport { req ->
            when {
                req.url.endsWith("/v1/chat/session") ->
                    HttpResponse(201, """{"session":{"id":"sess_1","createdAt":"2026-07-14T12:00:00Z","expiresAt":"2026-07-14T12:30:00Z","maxTurns":10}}""")
                req.url.endsWith("/v1/chat/health") ->
                    HttpResponse(200, """{"status":"ok","configuredProviders":["gemini"],"providers":[]}""")
                req.url.endsWith("/v1/chat") ->
                    HttpResponse(
                        200,
                        """{"sessionId":"sess_1","reply":"Take a gentle breath.","provider":"gemini","model":"gemini-2.5-flash","turnCount":1,"redFlag":{"triggered":false,"categories":[],"guidance":null}}"""
                    )
                else -> HttpResponse(404, """{"error":{"code":"NOT_FOUND","message":"Not found"}}""")
            }
        }
        val api = LunaraApiClient("https://api.lunara.app", transport)

        val sessionRes = api.createChatSession("tok_123")
        assertTrue(sessionRes is ApiResult.Success)
        assertEquals("sess_1", (sessionRes as ApiResult.Success).data.sessionId)

        val healthRes = api.getChatHealth("tok_123")
        assertTrue(healthRes is ApiResult.Success)
        val health = (healthRes as ApiResult.Success).data
        assertTrue(health.available)
        assertEquals("gemini", health.activeProvider)

        val noContextRes = api.sendChatMessage(
            accessToken = "tok_123",
            message = "How can I ease cramps?",
            sessionId = "sess_1",
            cycleContext = null
        )
        assertTrue(noContextRes is ApiResult.Success)
        val firstBody = Json.parseToJsonElement(transport.requests[2].body!!).jsonObject
        assertFalse("cycleContext must be omitted when null", firstBody.containsKey("cycleContext"))
        assertEquals("How can I ease cramps?", firstBody["message"]?.jsonPrimitive?.content)

        val withContextRes = api.sendChatMessage(
            accessToken = "tok_123",
            message = "My period is late",
            sessionId = "sess_1",
            cycleContext = LumiCycleContext(phase = "LUTEAL", cycleDay = 31, delayedDays = 3)
        )
        assertTrue(withContextRes is ApiResult.Success)
        val secondBody = Json.parseToJsonElement(transport.requests[3].body!!).jsonObject
        assertTrue(secondBody.containsKey("cycleContext"))
        val ctxObj = secondBody["cycleContext"]!!.jsonObject
        assertEquals("LUTEAL", ctxObj["phase"]?.jsonPrimitive?.content)
        assertEquals("3", ctxObj["delayedDays"]?.jsonPrimitive?.content)
    }

    @Test
    fun wellnessArticlesCoverAllSevenTopicsWithImagesAndReadTime() {
        val articles = WellnessEngine.defaultFeed.articles
        val expectedTopics = setOf(
            "Menstrual Health",
            "Hormonal Changes",
            "Nutrition",
            "Symptoms",
            "Lifestyle",
            "Hygiene",
            "General Reproductive Health"
        )
        val actualTopics = articles.map { it.category }.toSet()
        assertTrue("Missing topics: ${expectedTopics - actualTopics}", actualTopics.containsAll(expectedTopics))
        articles.forEach { article ->
            assertTrue("Article ${article.id} missing https imageUrl", article.imageUrl.startsWith("https://"))
            assertTrue("Article ${article.id} invalid readTimeMinutes", article.readTimeMinutes > 0)
            assertTrue("Article ${article.id} missing https url", article.url.startsWith("https://"))
        }
    }
}
