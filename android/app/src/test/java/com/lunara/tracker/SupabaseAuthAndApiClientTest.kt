package com.lunara.tracker

import com.lunara.tracker.data.ApiResult
import com.lunara.tracker.data.AuthResult
import com.lunara.tracker.data.HttpRequest
import com.lunara.tracker.data.HttpResponse
import com.lunara.tracker.data.HttpTransport
import com.lunara.tracker.data.LunaraApiClient
import com.lunara.tracker.data.SupabaseAuthClient
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeHttpTransport(
    private val handler: (HttpRequest) -> HttpResponse
) : HttpTransport {
    val requests = mutableListOf<HttpRequest>()
    override suspend fun execute(request: HttpRequest): HttpResponse {
        requests.add(request)
        return handler(request)
    }
}

class SupabaseAuthAndApiClientTest {

    @Test
    fun sendAndVerifyEmailOtpReturnsSession() = runTest {
        val transport = FakeHttpTransport { req ->
            when {
                req.url.contains("/auth/v1/otp") -> HttpResponse(200, "{}")
                req.url.endsWith("/auth/v1/verify") -> HttpResponse(
                    200,
                    """{"access_token":"tok_123","refresh_token":"ref_456","expires_in":3600,"user":{"id":"11111111-1111-4111-8111-111111111111","email":"owner@example.com"}}"""
                )
                else -> HttpResponse(404, "{}")
            }
        }
        val auth = SupabaseAuthClient(
            supabaseUrl = "https://example.supabase.co",
            supabaseAnonKey = "anon-key",
            transport = transport,
            clockEpochSeconds = { 1_700_000_000L }
        )

        val otpRes = auth.sendEmailOtp("owner@example.com")
        assertTrue(otpRes is AuthResult.Success)

        val verifyRes = auth.verifyEmailOtp("owner@example.com", "123456")
        assertTrue(verifyRes is AuthResult.Success)
        val session = (verifyRes as AuthResult.Success).value
        assertEquals("tok_123", session.accessToken)
        assertEquals("owner@example.com", session.email)
        assertEquals(1_700_003_600L, session.expiresAtEpochSeconds)
    }

    @Test
    fun upsertPeriodHandlesRevisionConflictWithServerState() = runTest {
        val transport = FakeHttpTransport {
            HttpResponse(
                409,
                """{"error":{"code":"REVISION_CONFLICT","message":"Conflict"},"current":{"id":"22222222-2222-4222-8222-222222222222","ownerId":"11111111-1111-4111-8111-111111111111","startsOn":"2026-03-01","endsOn":"2026-03-05","revision":2,"deleted":false}}"""
            )
        }
        val api = LunaraApiClient("https://api.lunara.app", transport)
        val res = api.upsertPeriod(
            accessToken = "tok_123",
            id = "22222222-2222-4222-8222-222222222222",
            startsOn = "2026-03-01",
            endsOn = "2026-03-06",
            expectedRevision = 1
        )
        assertTrue(res is ApiResult.RevisionConflict)
        val conflict = res as ApiResult.RevisionConflict
        assertEquals(2, conflict.current?.revision)
        assertEquals("2026-03-05", conflict.current?.endsOn)
    }

    @Test
    fun sharedCareParsesActiveBlinkitProductsAndHandlesRevocation() = runTest {
        var revoked = false
        val transport = FakeHttpTransport {
            if (revoked) {
                HttpResponse(404, """{"error":{"code":"SHARED_VIEW_UNAVAILABLE","message":"Unavailable"}}""")
            } else {
                HttpResponse(
                    200,
                    """{"active":true,"products":[{"id":"19501","name":"Amul dark chocolate","packSize":"150 g","category":"chocolate","url":"https://blinkit.com/prn/product/prid/19501"}]}"""
                )
            }
        }
        val api = LunaraApiClient("https://api.lunara.app", transport)

        val activeRes = api.getSharedCare("partner_tok", "33333333-3333-4333-8333-333333333333")
        assertTrue(activeRes is ApiResult.Success)
        val care = (activeRes as ApiResult.Success).data
        assertTrue(care.active)
        assertEquals(1, care.products.size)
        assertEquals("https://blinkit.com/prn/product/prid/19501", care.products.first().url)

        revoked = true
        val revokedRes = api.getSharedCare("partner_tok", "33333333-3333-4333-8333-333333333333")
        assertTrue(revokedRes is ApiResult.NotFound)
    }

    @Test
    fun getBootstrapParsesBatchedOwnerPayload() = runTest {
        val transport = FakeHttpTransport { req ->
            assertTrue(req.url.endsWith("/v1/bootstrap"))
            HttpResponse(
                200,
                """{"onboarding":{"completed":true,"usualCycleLength":28},"periods":[{"id":"22222222-2222-4222-8222-222222222222","ownerId":"11111111-1111-4111-8111-111111111111","startsOn":"2026-04-01","endsOn":null,"revision":1,"deleted":false}],"forecast":{"status":"ready","latestStartOn":"2026-04-01","predictedStartOn":"2026-04-29","windowStartOn":null,"windowEndOn":null,"medianIntervalDays":28,"shortestIntervalDays":null,"longestIntervalDays":null,"observedStarts":1,"observedIntervals":0},"carePreferences":{"hiddenCategories":["heat"]},"shares":[]}"""
            )
        }
        val api = LunaraApiClient("https://api.lunara.app", transport)
        val res = api.getBootstrap("tok_123")
        assertTrue(res is ApiResult.Success)
        val bootstrap = (res as ApiResult.Success).data
        assertTrue(bootstrap.onboarding.completed)
        assertEquals(28, bootstrap.onboarding.usualCycleLength)
        assertEquals(1, bootstrap.periods.size)
        assertEquals("2026-04-29", bootstrap.forecast.predictedStartOn)
        assertEquals(listOf("heat"), bootstrap.carePreferences.hiddenCategories)
    }

    @Test
    fun sendEmailOtpIncludesAppRedirectAndGooglePkceExchangeWorks() = runTest {
        val transport = FakeHttpTransport { req ->
            when {
                req.url.contains("/auth/v1/otp") -> {
                    assertTrue(req.url.contains("redirect_to=lunara%3A%2F%2Fauth%2Fcallback"))
                    assertTrue(req.body?.contains("lunara://auth/callback") == true)
                    HttpResponse(200, "{}")
                }
                req.url.endsWith("/auth/v1/token?grant_type=pkce") -> HttpResponse(
                    200,
                    """{"access_token":"g_tok","refresh_token":"g_ref","expires_in":3600,"user":{"id":"11111111-1111-4111-8111-111111111111","email":"g@example.com"}}"""
                )
                req.url.endsWith("/auth/v1/user") -> HttpResponse(
                    200,
                    """{"id":"11111111-1111-4111-8111-111111111111","email":"imp@example.com"}"""
                )
                else -> HttpResponse(404, "{}")
            }
        }
        val auth = SupabaseAuthClient(
            supabaseUrl = "https://example.supabase.co",
            supabaseAnonKey = "anon-key",
            transport = transport,
            clockEpochSeconds = { 1_700_000_000L }
        )

        assertTrue(auth.sendEmailOtp("owner@example.com") is AuthResult.Success)
        val (verifier, challenge) = auth.generatePkcePair()
        val oauthUrl = auth.buildGoogleOAuthUrl(challenge)
        assertTrue(oauthUrl.contains("provider=google"))
        assertTrue(oauthUrl.contains("redirect_to=lunara%3A%2F%2Fauth%2Fcallback"))
        assertTrue(oauthUrl.contains("code_challenge_method=S256"))

        val pkceRes = auth.exchangePkceCode("auth_code_1", verifier)
        assertTrue(pkceRes is AuthResult.Success)
        assertEquals("g@example.com", (pkceRes as AuthResult.Success).value.email)

        val impRes = auth.completeImplicitSession("imp_tok", "imp_ref", 3600L)
        assertTrue(impRes is AuthResult.Success)
        assertEquals("imp@example.com", (impRes as AuthResult.Success).value.email)
    }
}
