package com.lunara.tracker.data

import io.sentry.Attachment
import io.sentry.Breadcrumb
import io.sentry.Sentry
import io.sentry.SentryLevel
import io.sentry.UserFeedback
import io.sentry.protocol.SentryId

/**
 * Centralized PII-scrubbed Sentry error and breadcrumb reporter for Lunara.
 */
object LunaraErrorReporter {
    private val emailRegex = Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}")
    private val jwtRegex = Regex("eyJ[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+")
    private val isoDateRegex = Regex("\\b\\d{4}-\\d{2}-\\d{2}\\b")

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
        // Skip normal auth-expiry or expected not-found responses; report 5xx, timeouts, parse, and network failures.
        if (statusCode != null && statusCode in 400..499 && statusCode != 408 && statusCode != 429) {
            recordBreadcrumb(
                category = "http",
                message = "$method $route -> $statusCode ($errorCode)"
            )
            return
        }
        runCatching {
            Sentry.withScope { scope ->
                scope.level = if (statusCode != null && statusCode >= 500) SentryLevel.ERROR else SentryLevel.WARNING
                scope.setTag("http.method", method)
                scope.setTag("http.route", route.substringBefore('?'))
                if (statusCode != null) {
                    scope.setTag("http.status_code", statusCode.toString())
                }
                if (!errorCode.isNullOrBlank()) {
                    scope.setTag("api.error_code", errorCode)
                }
                Sentry.captureMessage("API failure $method ${route.substringBefore('?')}: ${sanitize(message)}")
            }
        }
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

    private fun sanitize(input: String): String =
        input
            .replace(jwtRegex, "[jwt]")
            .replace(emailRegex, "[email]")
            .replace(isoDateRegex, "[date]")
            .take(240)
}
