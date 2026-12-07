package com.lunara.tracker

import com.lunara.tracker.data.ApiResult
import com.lunara.tracker.data.AppLockManager
import com.lunara.tracker.data.HttpRequest
import com.lunara.tracker.data.HttpResponse
import com.lunara.tracker.data.HttpTransport
import com.lunara.tracker.data.LunaraApiClient
import com.lunara.tracker.domain.CycleInsightsEngine
import com.lunara.tracker.domain.InsightPhase
import com.lunara.tracker.model.AppPreferences
import com.lunara.tracker.model.DailyLogRecord
import com.lunara.tracker.model.FlowLevel
import com.lunara.tracker.model.MoodBit
import com.lunara.tracker.model.OwnerForecast
import com.lunara.tracker.model.PainLevel
import com.lunara.tracker.model.PeriodRecord
import com.lunara.tracker.model.SymptomBit
import com.lunara.tracker.notifications.NotificationCopyEngine
import com.lunara.tracker.notifications.NotificationKind
import com.lunara.tracker.ui.components.AppIconManager
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class V150FeaturesTest {

    @Test
    fun moodAndSymptomBitmasksMatchSharedContract() {
        assertEquals(1, MoodBit.CALM.mask)
        assertEquals(2, MoodBit.HAPPY.mask)
        assertEquals(4, MoodBit.SENSITIVE.mask)
        assertEquals(8, MoodBit.ANXIOUS.mask)
        assertEquals(16, MoodBit.IRRITABLE.mask)
        assertEquals(32, MoodBit.LOW_ENERGY.mask)
        assertEquals(64, MoodBit.SAD.mask)
        assertEquals(128, MoodBit.FOCUSED.mask)

        val moodMask = MoodBit.encode(listOf(MoodBit.CALM, MoodBit.ANXIOUS, MoodBit.FOCUSED))
        assertEquals(1 + 8 + 128, moodMask)
        assertEquals(listOf(MoodBit.CALM, MoodBit.ANXIOUS, MoodBit.FOCUSED), MoodBit.decode(moodMask))

        assertEquals(1, SymptomBit.CRAMPS.mask)
        assertEquals(2, SymptomBit.HEADACHE.mask)
        assertEquals(4, SymptomBit.BLOATING.mask)
        assertEquals(8, SymptomBit.FATIGUE.mask)
        assertEquals(16, SymptomBit.BACK_PAIN.mask)
        assertEquals(32, SymptomBit.BREAST_TENDERNESS.mask)
        assertEquals(64, SymptomBit.ACNE.mask)
        assertEquals(128, SymptomBit.NAUSEA.mask)
        assertEquals(256, SymptomBit.CRAVINGS.mask)
        assertEquals(512, SymptomBit.INSOMNIA.mask)
        assertEquals(1024, SymptomBit.BRAIN_FOG.mask)
        assertEquals(2048, SymptomBit.HOT_FLASHES.mask)

        val symptomMask = SymptomBit.encode(listOf(SymptomBit.CRAMPS, SymptomBit.FATIGUE, SymptomBit.HOT_FLASHES))
        assertEquals(1 + 8 + 2048, symptomMask)
        assertEquals(
            listOf(SymptomBit.CRAMPS, SymptomBit.FATIGUE, SymptomBit.HOT_FLASHES),
            SymptomBit.decode(symptomMask)
        )

        assertEquals(FlowLevel.SPOTTING, FlowLevel.fromCode(1))
        assertEquals(FlowLevel.HEAVY, FlowLevel.fromCode(4))
        assertEquals(PainLevel.SEVERE, PainLevel.fromCode(4))
    }

    @Test
    fun cycleInsightsEngineComputesStatsAndPhaseCorrelations() {
        val periods = listOf(
            PeriodRecord(id = "p1", startsOn = "2026-01-01", endsOn = "2026-01-05"),
            PeriodRecord(id = "p2", startsOn = "2026-01-29", endsOn = "2026-02-02"), // 28d cycle
            PeriodRecord(id = "p3", startsOn = "2026-02-28", endsOn = "2026-03-04")  // 30d cycle
        )
        val logs = listOf(
            // Menstrual day (Jan 1)
            DailyLogRecord(
                logDate = "2026-01-01",
                flow = FlowLevel.HEAVY.code,
                pain = PainLevel.STRONG.code,
                moodMask = MoodBit.LOW_ENERGY.mask,
                symptomMask = SymptomBit.encode(listOf(SymptomBit.CRAMPS, SymptomBit.FATIGUE))
            ),
            // Follicular day (Jan 8)
            DailyLogRecord(
                logDate = "2026-01-08",
                flow = FlowLevel.NONE.code,
                pain = 0,
                moodMask = MoodBit.FOCUSED.mask,
                symptomMask = SymptomBit.HEADACHE.mask
            ),
            // Ovulatory day (Jan 15, 14 days before Jan 29)
            DailyLogRecord(
                logDate = "2026-01-15",
                flow = FlowLevel.SPOTTING.code,
                pain = PainLevel.MILD.code,
                moodMask = MoodBit.HAPPY.mask,
                symptomMask = SymptomBit.BLOATING.mask
            ),
            // Luteal day (Jan 24)
            DailyLogRecord(
                logDate = "2026-01-24",
                flow = FlowLevel.NONE.code,
                pain = PainLevel.MODERATE.code,
                moodMask = MoodBit.IRRITABLE.mask,
                symptomMask = SymptomBit.encode(listOf(SymptomBit.CRAVINGS, SymptomBit.BLOATING))
            )
        )

        val report = CycleInsightsEngine.compute(
            periods = periods,
            dailyLogs = logs,
            today = LocalDate.of(2026, 3, 15),
            windowMonths = 12
        )

        assertEquals(3, report.totalLoggedPeriods)
        assertEquals(2, report.completedCycles)
        assertEquals(29.0, report.averageCycleLengthDays!!, 0.01)
        assertEquals(29, report.medianCycleLengthDays)
        assertEquals(28, report.shortestCycleLengthDays)
        assertEquals(30, report.longestCycleLengthDays)
        assertEquals(5.0, report.averagePeriodDurationDays!!, 0.01)
        assertEquals(1, report.spottingDaysInWindow)
        assertEquals(1, report.bleedingDaysInWindow)
        assertEquals(4, report.totalDailyLogsInWindow)
        assertEquals(3, report.painDaysCount)
        assertEquals(2.0, report.averagePainOnPainDays!!, 0.01)

        val menstrualPattern = report.phasePatterns.firstOrNull { it.phase == InsightPhase.MENSTRUAL }
        assertNotNull(menstrualPattern)
        assertEquals(1, menstrualPattern!!.loggedDays)
        assertTrue(menstrualPattern.topSymptoms.any { it.symptom == SymptomBit.CRAMPS })

        val lutealPattern = report.phasePatterns.firstOrNull { it.phase == InsightPhase.LUTEAL }
        assertNotNull(lutealPattern)
        assertTrue(lutealPattern!!.topSymptoms.any { it.symptom == SymptomBit.CRAVINGS })
    }

    @Test
    fun appLockManagerHashesAndVerifiesPinSafely() {
        assertFalse(AppLockManager.isValidPin("123"))
        assertFalse(AppLockManager.isValidPin("1234567"))
        assertFalse(AppLockManager.isValidPin("12ab"))
        assertTrue(AppLockManager.isValidPin("2580"))
        assertTrue(AppLockManager.isValidPin("194820"))

        val configA = AppLockManager.createPinConfig("2580", iterations = 20_000)
        val configB = AppLockManager.createPinConfig("2580", iterations = 20_000)

        assertTrue(configA.isConfigured)
        assertNotEquals(configA.saltBase64, configB.saltBase64)
        assertNotEquals(configA.pinHash, configB.pinHash)
        assertFalse(configA.pinHash.contains("2580"))

        assertTrue(AppLockManager.verifyPin("2580", configA))
        assertTrue(AppLockManager.verifyPin("2580", configB))
        assertFalse(AppLockManager.verifyPin("0000", configA))
        assertFalse(AppLockManager.verifyPin("25801", configA))
    }

    @Test
    fun notificationCopyEngineSuppressesTwoDayReminderInIrregularMode() {
        val today = LocalDate.of(2026, 6, 10)
        val forecast = OwnerForecast(status = "ready", predictedStartOn = "2026-06-12")

        val standardMsg = NotificationCopyEngine.buildMessage(
            today = today,
            userName = "Aria",
            periods = emptyList(),
            forecast = forecast,
            allowPeriodReminder = true,
            irregularMode = false
        )
        assertEquals(NotificationKind.TWO_DAY_REMINDER, standardMsg.kind)

        val irregularMsg = NotificationCopyEngine.buildMessage(
            today = today,
            userName = "Aria",
            periods = emptyList(),
            forecast = forecast,
            allowPeriodReminder = true,
            irregularMode = true
        )
        assertEquals(NotificationKind.DAILY_GREETING, irregularMsg.kind)
        assertFalse(irregularMsg.body.contains("2 days"))
    }

    @Test
    fun apiClientSupportsEtag304DailyLogsAndProfileSettings() = runTest {
        val requests = mutableListOf<HttpRequest>()
        val transport = object : HttpTransport {
            override suspend fun execute(request: HttpRequest): HttpResponse {
                requests.add(request)
                return when {
                    request.url.endsWith("/v1/bootstrap") && request.headers["If-None-Match"] == """W/"v7"""" ->
                        HttpResponse(304, "")
                    request.url.endsWith("/v1/daily-logs/2026-06-10") && request.method == "PUT" ->
                        HttpResponse(
                            200,
                            """{"dailyLog":{"logDate":"2026-06-10","flow":1,"pain":2,"moodMask":9,"symptomMask":5,"customTags":["Tea"],"note":"Rested","revision":1,"deleted":false},"syncVersion":8}"""
                        )
                    request.url.endsWith("/v1/profile/settings") && request.method == "PATCH" ->
                        HttpResponse(
                            200,
                            """{"onboarding":{"completed":true,"usualCycleLength":30,"irregularMode":true},"syncVersion":9}"""
                        )
                    else -> HttpResponse(404, """{"error":{"code":"NOT_FOUND","message":"Not found"}}""")
                }
            }
        }
        val api = LunaraApiClient("https://api.lunara.app", transport)

        val notMod = api.getBootstrap("tok", ifNoneMatchSyncVersion = 7L)
        assertTrue(notMod is ApiResult.NotModified)
        assertEquals("""W/"v7"""", requests.last().headers["If-None-Match"])

        val logRes = api.upsertDailyLog(
            accessToken = "tok",
            logDate = "2026-06-10",
            flow = 1,
            pain = 2,
            moodMask = 9,
            symptomMask = 5,
            customTags = listOf("Tea"),
            note = "Rested",
            expectedRevision = 0
        )
        assertTrue(logRes is ApiResult.Success)
        val saved = (logRes as ApiResult.Success).data
        assertEquals(8L, saved.syncVersion)
        assertEquals(FlowLevel.SPOTTING, saved.dailyLog.flowLevel)
        assertEquals(listOf("Tea"), saved.dailyLog.customTags)

        val settingsRes = api.updateProfileSettings(
            accessToken = "tok",
            irregularMode = true,
            usualCycleLength = 30,
            timeZone = "UTC"
        )
        assertTrue(settingsRes is ApiResult.Success)
        val updated = (settingsRes as ApiResult.Success).data
        assertTrue(updated.onboarding.irregularMode)
        assertEquals(9L, updated.syncVersion)
    }

    @Test
    fun appIconSyncIsDeferredAndExperimentalModeDefaultsOff() {
        AppIconManager.scheduleIconSync(true)
        assertTrue(AppIconManager.hasPendingSync())

        val defaults = AppPreferences()
        assertFalse(defaults.experimentalMode)
        val beta = defaults.copy(experimentalMode = true)
        assertTrue(beta.experimentalMode)
    }
}
