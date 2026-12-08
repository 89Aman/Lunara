package com.lunara.tracker.data

import android.util.Log
import io.sentry.Attachment
import io.sentry.Breadcrumb
import io.sentry.Sentry
import io.sentry.SentryLevel
import io.sentry.UserFeedback
import io.sentry.protocol.SentryId
import kotlinx.coroutines.CoroutineExceptionHandler
import java.util.concurrent.ConcurrentHashMap

/**
 * Centralized PII-scrubbed Sentry error and breadcrumb reporter for Lunara.
 */
object LunaraErrorReporter {
    private const val TAG = "LunaraError"
    private const val UI_DEDUP_WINDOW_MS = 5_000L
    private val emailRegex = Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}")
    private val jwtRegex = Regex("eyJ[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+")
    private val isoDateRegex = Regex("\\b\\d{4}-\\d{2}-\\d{2}\\b")
    private val uuidRegex = Regex("\\b[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}\\b")
    private val recentUiErrors = ConcurrentHashMap<String, Long>()

    fun recordBreadcrumb(
        category: String,
        message: String,
        data: Map<String, String> = emptyMap()
    ) {
        runCatching {
            val breadcrumb = Breadcrumb().apply {
                this.category = category
                this.message = sanitize(message)
                this.level = SentryLevel.INFO
                data.forEach { (k, v) -> setData(k, sanitize(v)) }
            }
            Sentry.addBreadcrumb(breadcrumb)
        }
    }

    fun reportApiFailure(
        method: String,
        route: String,
        statusCode: Int?,
        errorCode: String?,
        message: String
    ) {
        val normalizedRoute = normalizeRoute(route)
        val cleanMessage = sanitize(message)
        // Skip only routine 401 token refreshes and expected 404 share/invite lookups; report all other 4xx, 5xx, and network errors.
        val isRoutine401 = statusCode == 401
        val isExpected404 = statusCode == 404 && errorCode in setOf("SHARE_NOT_FOUND", "INVITE_UNAVAILABLE")
        val isExpectedConflict = statusCode == 409 && errorCode == "REVISION_CONFLICT"
        if (isRoutine401 || isExpected404 || isExpectedConflict) {
            recordBreadcrumb(
                category = "http",
                message = "$method $normalizedRoute -> $statusCode ($errorCode)"
            )
            return
        }
        logLocal("API $method $normalizedRoute -> ${statusCode ?: "network"} ($errorCode): $cleanMessage")
        runCatching {
            Sentry.withScope { scope ->
                scope.level = when {
                    statusCode == null -> SentryLevel.WARNING
                    statusCode >= 500 || statusCode == 415 || statusCode == 405 -> SentryLevel.ERROR
                    else -> SentryLevel.WARNING
                }
                scope.setTag("lunara.area", "api")
                scope.setTag("http.method", method)
                scope.setTag("http.route", normalizedRoute)
                if (statusCode != null) {
                    scope.setTag("http.status_code", statusCode.toString())
                }
                if (!errorCode.isNullOrBlank()) {
                    scope.setTag("api.error_code", errorCode)
                }
                scope.fingerprint = listOf("api-failure", method, normalizedRoute, (statusCode ?: "network").toString(), errorCode ?: "unknown")
                Sentry.captureMessage("API failure $method $normalizedRoute (${statusCode ?: "network"}): $cleanMessage")
            }
        }
    }

    fun reportUiError(
        screen: String,
        action: String,
        message: String,
        code: String? = null
    ) {
        val cleanMessage = sanitize(message).trim()
        if (cleanMessage.isEmpty()) return
        val dedupKey = "$screen|$action|${code.orEmpty()}|$cleanMessage"
        val nowMs = System.currentTimeMillis()
        val lastSent = recentUiErrors[dedupKey]
        if (lastSent != null && nowMs - lastSent < UI_DEDUP_WINDOW_MS) {
            return
        }
        recentUiErrors[dedupKey] = nowMs
        if (recentUiErrors.size > 64) {
            recentUiErrors.entries.removeIf { nowMs - it.value > UI_DEDUP_WINDOW_MS * 6 }
        }
        recordBreadcrumb(category = "ui.error", message = "$screen/$action: $cleanMessage")
        logLocal("UI [$screen/$action] $cleanMessage")
        runCatching {
            Sentry.withScope { scope ->
                scope.level = SentryLevel.WARNING
                scope.setTag("lunara.area", "ui")
                scope.setTag("ui.screen", screen)
                scope.setTag("ui.action", action)
                if (!code.isNullOrBlank()) {
                    scope.setTag("ui.error_code", code)
                }
                scope.fingerprint = listOf("ui-error", screen, action, cleanMessage)
                Sentry.captureMessage("UI error [$screen/$action]: $cleanMessage")
            }
        }
    }

    fun coroutineExceptionHandler(area: String): CoroutineExceptionHandler =
        CoroutineExceptionHandler { _, throwable ->
            reportException(area, throwable)
        }

    fun reportException(
        tag: String,
        throwable: Throwable,
        extras: Map<String, String> = emptyMap()
    ) {
        runCatching {
            Sentry.withScope { scope ->
                scope.setTag("lunara.area", tag)
                extras.forEach { (k, v) -> scope.setExtra(k, sanitize(v)) }
                Sentry.captureException(throwable)
            }
        }
    }

    /**
     * Submits explicit user-initiated feedback to Sentry.
     * Never attaches cycle dates, phase, symptoms, or health notes.
     */
    fun submitUserFeedback(
        category: String,
        comments: String,
        screenName: String?,
        name: String?,
        email: String?,
        screenshotJpegBytes: ByteArray?
    ): Boolean {
        if (!Sentry.isEnabled()) return false
        return runCatching {
            val cleanComments = comments.trim()
            if (cleanComments.isEmpty()) return false
            val cleanName = name?.trim()?.takeIf { it.isNotEmpty() }
            val cleanEmail = email?.trim()?.takeIf { it.isNotEmpty() }

            var capturedEventId: SentryId = SentryId.EMPTY_ID
            Sentry.withScope { scope ->
                scope.level = SentryLevel.INFO
                scope.setTag("feedback.category", category)
                if (!screenName.isNullOrBlank()) {
                    scope.setTag("feedback.screen", screenName)
                }
                if (screenshotJpegBytes != null && screenshotJpegBytes.isNotEmpty()) {
                    scope.addAttachment(
                        Attachment(screenshotJpegBytes, "feedback-screenshot.jpg", "image/jpeg")
                    )
                }
                capturedEventId = Sentry.captureMessage("User feedback [$category]")
            }
            if (capturedEventId == SentryId.EMPTY_ID) {
                return false
            }
            val userFeedback = UserFeedback(capturedEventId).apply {
                this.comments = cleanComments
                this.name = cleanName
                this.email = cleanEmail
            }
            Sentry.captureUserFeedback(userFeedback)
            true
        }.getOrElse { false }
    }

    private fun normalizeRoute(route: String): String =
        route.substringBefore('?')
            .replace(uuidRegex, ":id")
            .replace(isoDateRegex, ":date")

    private fun logLocal(message: String) {
        runCatching { Log.w(TAG, message) }
    }

    private fun sanitize(input: String): String =
        input
            .replace(jwtRegex, "[jwt]")
            .replace(emailRegex, "[email]")
            .replace(uuidRegex, "[id]")
            .replace(isoDateRegex, "[date]")
            .take(240)
}
