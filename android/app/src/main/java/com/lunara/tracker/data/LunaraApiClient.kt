package com.lunara.tracker.data

import com.lunara.tracker.model.CarePreferences
import com.lunara.tracker.model.DailyLogRecord
import com.lunara.tracker.model.ExportInfo
import com.lunara.tracker.model.FeedbackReceipt
import com.lunara.tracker.model.LumiChatHealth
import com.lunara.tracker.model.LumiChatResponse
import com.lunara.tracker.model.LumiChatSession
import com.lunara.tracker.model.LumiCycleContext
import com.lunara.tracker.model.LumiRedFlag
import com.lunara.tracker.model.OnboardingState
import com.lunara.tracker.model.OwnerBootstrap
import com.lunara.tracker.model.OwnerForecast
import com.lunara.tracker.model.PeriodRecord
import com.lunara.tracker.model.ShareRecord
import com.lunara.tracker.model.SharedCare
import com.lunara.tracker.model.SharedView
import com.lunara.tracker.model.WellnessFeed
import java.util.Base64
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.net.SocketTimeoutException
import java.net.UnknownHostException

sealed class ApiResult<out T> {
    data class Success<T>(val data: T) : ApiResult<T>()
    data object NotModified : ApiResult<Nothing>()
    data class Unauthorized(val code: String, val message: String) : ApiResult<Nothing>()
    data class DeletionPending(val message: String) : ApiResult<Nothing>()
    data class NotFound(val code: String, val message: String) : ApiResult<Nothing>()
    data class RevisionConflict(val current: PeriodRecord?, val message: String) : ApiResult<Nothing>()
    data class DailyLogRevisionConflict(val current: DailyLogRecord?, val message: String) : ApiResult<Nothing>()
    data class Conflict(val code: String, val message: String) : ApiResult<Nothing>()
    data class RateLimited(val message: String) : ApiResult<Nothing>()
    data class Error(val statusCode: Int, val code: String, val message: String) : ApiResult<Nothing>()
    data class NetworkError(val message: String) : ApiResult<Nothing>()
}

@Serializable
private data class PeriodsResponseDto(val periods: List<PeriodRecord>)

@Serializable
private data class PeriodResponseDto(val period: PeriodRecord)

@Serializable
private data class ConflictPeriodResponseDto(val current: PeriodRecord? = null)

@Serializable
private data class ConflictDailyLogResponseDto(val current: DailyLogRecord? = null)

@Serializable
private data class DailyLogUpsertResponseDto(
    val dailyLog: DailyLogRecord,
    val syncVersion: Long = 0L
)

@Serializable
private data class ProfileSettingsResponseDto(
    val onboarding: OnboardingState,
    val syncVersion: Long = 0L
)

data class DailyLogUpsertResult(
    val dailyLog: DailyLogRecord,
    val syncVersion: Long
)

data class ProfileSettingsResult(
    val onboarding: OnboardingState,
    val syncVersion: Long
)

@Serializable
private data class ForecastResponseDto(val forecast: OwnerForecast)

@Serializable
private data class SharesResponseDto(val shares: List<ShareRecord>)

@Serializable
private data class ShareCreateResponseDto(val share: ShareRecord, val inviteToken: String)

@Serializable
private data class ShareResponseDto(val share: ShareRecord)

@Serializable
private data class SharedViewResponseDto(val shared: SharedView)

@Serializable
private data class ExportResponseDto(val export: ExportInfo)

@Serializable
private data class AccountDeleteResponseDto(val status: String)

@Serializable
private data class WellnessResponseDto(val wellness: WellnessFeed)

@Serializable
private data class FeedbackResponseDto(val feedback: FeedbackReceipt)

@Serializable
private data class ChatSessionInnerDto(
    val id: String,
    val createdAt: String = "",
    val expiresAt: String = "",
    val maxTurns: Int = 10
)

@Serializable
private data class ChatSessionResponseDto(val session: ChatSessionInnerDto)

@Serializable
private data class ChatResponseDto(
    val sessionId: String,
    val reply: String,
    val provider: String = "",
    val model: String = "",
    val turnCount: Int = 0,
    val redFlag: LumiRedFlag? = null,
    val safetyAlert: Boolean = false,
    val disclaimer: String? = null
)

@Serializable
private data class ChatHealthResponseDto(
    val status: String = "unavailable",
    val configuredProviders: List<String> = emptyList(),
    val available: Boolean? = null,
    val activeProvider: String? = null
)

data class CreatedShare(
    val share: ShareRecord,
    val inviteToken: String
)

enum class AccountDeleteStatus {
    DELETED,
    DELETION_PENDING
}

class LunaraApiClient(
    private val apiBaseUrl: String,
    private val transport: HttpTransport = UrlConnectionHttpTransport()
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val baseUrl: String
        get() = apiBaseUrl.trimEnd('/')

    private fun headers(accessToken: String, method: String, hasBody: Boolean): Map<String, String> = buildMap {
        put("Authorization", "Bearer $accessToken")
        put("Accept", "application/json")
        if (hasBody) {
            put("Content-Type", "application/json; charset=utf-8")
        } else if (method.equals("DELETE", ignoreCase = true)) {
            // Prevent Android HttpURLConnection from injecting application/x-www-form-urlencoded (HTTP 415).
            put("Content-Type", "text/plain; charset=utf-8")
        }
    }

    suspend fun getBootstrap(
        accessToken: String,
        ifNoneMatchSyncVersion: Long? = null
    ): ApiResult<OwnerBootstrap> {
        val extraHeaders = if (ifNoneMatchSyncVersion != null && ifNoneMatchSyncVersion > 0L) {
            mapOf("If-None-Match" to """W/"v$ifNoneMatchSyncVersion"""")
        } else {
            emptyMap()
        }
        return executeJson("GET", "/v1/bootstrap", accessToken, null, extraHeaders) { body ->
            json.decodeFromString<OwnerBootstrap>(body)
        }
    }

    suspend fun upsertDailyLog(
        accessToken: String,
        logDate: String,
        flow: Int,
        pain: Int,
        moodMask: Int,
        symptomMask: Int,
        customTags: List<String>,
        note: String?,
        expectedRevision: Int,
        deleted: Boolean = false
    ): ApiResult<DailyLogUpsertResult> {
        val body = buildJsonObject {
            put("flow", flow)
            put("pain", pain)
            put("moodMask", moodMask)
            put("symptomMask", symptomMask)
            put("customTags", buildJsonArray { customTags.forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) } })
            if (note != null) put("note", note) else put("note", JsonNull)
            put("expectedRevision", expectedRevision)
            put("deleted", deleted)
        }.toString()
        return executeJson("PUT", "/v1/daily-logs/$logDate", accessToken, body, parseDailyLogConflict = true) { resp ->
            val dto = json.decodeFromString<DailyLogUpsertResponseDto>(resp)
            DailyLogUpsertResult(dailyLog = dto.dailyLog, syncVersion = dto.syncVersion)
        }
    }

    suspend fun updateProfileSettings(
        accessToken: String,
        irregularMode: Boolean,
        usualCycleLength: Int?,
        timeZone: String
    ): ApiResult<ProfileSettingsResult> {
        val body = buildJsonObject {
            put("irregularMode", irregularMode)
            if (usualCycleLength != null) put("usualCycleLength", usualCycleLength) else put("usualCycleLength", JsonNull)
            put("timeZone", timeZone)
        }.toString()
        return executeJson("PATCH", "/v1/profile/settings", accessToken, body) { resp ->
            val dto = json.decodeFromString<ProfileSettingsResponseDto>(resp)
            ProfileSettingsResult(onboarding = dto.onboarding, syncVersion = dto.syncVersion)
        }
    }

    suspend fun getOnboarding(accessToken: String): ApiResult<OnboardingState> =
        executeJson("GET", "/v1/onboarding", accessToken, null) { body ->
            json.decodeFromString<OnboardingState>(body)
        }

    suspend fun completeOnboarding(
        accessToken: String,
        usualCycleLength: Int?,
        startDate: String?,
        timeZone: String
    ): ApiResult<OnboardingState> {
        val body = buildJsonObject {
            if (usualCycleLength != null) put("usualCycleLength", usualCycleLength) else put("usualCycleLength", JsonNull)
            if (startDate != null) put("startDate", startDate) else put("startDate", JsonNull)
            put("timeZone", timeZone)
        }.toString()
        return executeJson("PUT", "/v1/onboarding", accessToken, body) { resp ->
            json.decodeFromString<OnboardingState>(resp)
        }
    }

    suspend fun getCarePreferences(accessToken: String): ApiResult<CarePreferences> =
        executeJson("GET", "/v1/care/preferences", accessToken, null) { body ->
            json.decodeFromString<CarePreferences>(body)
        }

    suspend fun updateCarePreferences(
        accessToken: String,
        hiddenCategories: List<String>
    ): ApiResult<CarePreferences> {
        val body = buildJsonObject {
            put("hiddenCategories", buildJsonArray { hiddenCategories.forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) } })
        }.toString()
        return executeJson("PUT", "/v1/care/preferences", accessToken, body) { resp ->
            json.decodeFromString<CarePreferences>(resp)
        }
    }

    suspend fun getPeriods(accessToken: String): ApiResult<List<PeriodRecord>> =
        executeJson("GET", "/v1/periods", accessToken, null) { body ->
            json.decodeFromString<PeriodsResponseDto>(body).periods
        }

    suspend fun upsertPeriod(
        accessToken: String,
        id: String,
        startsOn: String,
        endsOn: String?,
        expectedRevision: Int,
        deleted: Boolean = false
    ): ApiResult<PeriodRecord> {
        val body = buildJsonObject {
            put("startsOn", startsOn)
            if (endsOn != null) put("endsOn", endsOn) else put("endsOn", JsonNull)
            put("expectedRevision", expectedRevision)
            put("deleted", deleted)
        }.toString()
        return executeJson("PUT", "/v1/periods/$id", accessToken, body) { resp ->
            json.decodeFromString<PeriodResponseDto>(resp).period
        }
    }

    suspend fun getForecast(accessToken: String): ApiResult<OwnerForecast> =
        executeJson("GET", "/v1/forecast", accessToken, null) { body ->
            json.decodeFromString<ForecastResponseDto>(body).forecast
        }

    suspend fun getShares(accessToken: String): ApiResult<List<ShareRecord>> =
        executeJson("GET", "/v1/shares", accessToken, null) { body ->
            json.decodeFromString<SharesResponseDto>(body).shares
        }

    suspend fun getPartnerShares(accessToken: String): ApiResult<List<ShareRecord>> =
        executeJson("GET", "/v1/shared", accessToken, null) { body ->
            json.decodeFromString<SharesResponseDto>(body).shares
        }

    suspend fun createShare(
        accessToken: String,
        showWindow: Boolean,
        showCare: Boolean,
        supportRequest: String?
    ): ApiResult<CreatedShare> {
        val body = buildJsonObject {
            put("showWindow", showWindow)
            put("showCare", showCare)
            val trimmed = supportRequest?.trim()?.takeIf { it.isNotEmpty() }
            if (trimmed != null) put("supportRequest", trimmed) else put("supportRequest", JsonNull)
        }.toString()
        return executeJson("POST", "/v1/shares", accessToken, body) { resp ->
            val dto = json.decodeFromString<ShareCreateResponseDto>(resp)
            CreatedShare(share = dto.share, inviteToken = dto.inviteToken)
        }
    }

    suspend fun updateShare(
        accessToken: String,
        shareId: String,
        showWindow: Boolean,
        showCare: Boolean,
        supportRequest: String?
    ): ApiResult<ShareRecord> {
        val body = buildJsonObject {
            put("showWindow", showWindow)
            put("showCare", showCare)
            val trimmed = supportRequest?.trim()?.takeIf { it.isNotEmpty() }
            if (trimmed != null) put("supportRequest", trimmed) else put("supportRequest", JsonNull)
        }.toString()
        return executeJson("PATCH", "/v1/shares/$shareId", accessToken, body) { resp ->
            json.decodeFromString<ShareResponseDto>(resp).share
        }
    }

    suspend fun revokeShare(accessToken: String, shareId: String): ApiResult<Unit> =
        executeJson("DELETE", "/v1/shares/$shareId", accessToken, null) { }

    suspend fun redeemShare(accessToken: String, token: String): ApiResult<ShareRecord> {
        val body = buildJsonObject {
            put("token", token.trim())
        }.toString()
        return executeJson("POST", "/v1/shares/redeem", accessToken, body) { resp ->
            json.decodeFromString<ShareResponseDto>(resp).share
        }
    }

    suspend fun getSharedView(accessToken: String, shareId: String): ApiResult<SharedView> =
        executeJson("GET", "/v1/shared/$shareId", accessToken, null) { resp ->
            json.decodeFromString<SharedViewResponseDto>(resp).shared
        }

    suspend fun getSharedCare(accessToken: String, shareId: String): ApiResult<SharedCare> =
        executeJson("GET", "/v1/shared/$shareId/care", accessToken, null) { resp ->
            json.decodeFromString<SharedCare>(resp)
        }

    suspend fun createExport(accessToken: String): ApiResult<ExportInfo> =
        executeJson("POST", "/v1/exports", accessToken, "{}") { resp ->
            json.decodeFromString<ExportResponseDto>(resp).export
        }

    suspend fun deleteAccount(accessToken: String): ApiResult<AccountDeleteStatus> =
        executeJson("DELETE", "/v1/account", accessToken, null) { resp ->
            val dto = json.decodeFromString<AccountDeleteResponseDto>(resp)
            if (dto.status == "deleted") AccountDeleteStatus.DELETED else AccountDeleteStatus.DELETION_PENDING
        }

    suspend fun getWellness(accessToken: String): ApiResult<WellnessFeed> =
        executeJson("GET", "/v1/wellness", accessToken, null) { resp ->
            json.decodeFromString<WellnessResponseDto>(resp).wellness
        }

    suspend fun submitFeedback(
        accessToken: String,
        category: String,
        message: String,
        screenName: String?,
        appVersion: String?,
        deviceInfo: String?,
        screenshotJpegBytes: ByteArray?
    ): ApiResult<FeedbackReceipt> {
        val payload = buildJsonObject {
            put("category", category)
            put("message", message)
            screenName?.let { put("screenName", it) }
            appVersion?.let { put("appVersion", it) }
            deviceInfo?.let { put("deviceInfo", it) }
            if (screenshotJpegBytes != null && screenshotJpegBytes.isNotEmpty()) {
                put("screenshotBase64", Base64.getEncoder().encodeToString(screenshotJpegBytes))
                put("screenshotMimeType", "image/jpeg")
            }
        }.toString()
        return executeJson("POST", "/v1/feedback", accessToken, payload) { resp ->
            json.decodeFromString<FeedbackResponseDto>(resp).feedback
        }
    }

    suspend fun createChatSession(accessToken: String): ApiResult<LumiChatSession> =
        executeJson("POST", "/v1/chat/session", accessToken, "{}") { resp ->
            val dto = json.decodeFromString<ChatSessionResponseDto>(resp).session
            LumiChatSession(
                sessionId = dto.id,
                expiresAt = dto.expiresAt,
                createdAt = dto.createdAt,
                maxTurns = dto.maxTurns
            )
        }

    suspend fun sendChatMessage(
        accessToken: String,
        message: String,
        sessionId: String? = null,
        includeAccountContext: Boolean = true,
        cycleContext: LumiCycleContext? = null
    ): ApiResult<LumiChatResponse> {
        val payload = buildJsonObject {
            put("message", message)
            put("includeAccountContext", includeAccountContext)
            if (sessionId != null) {
                put("sessionId", sessionId)
            }
            if (cycleContext != null) {
                put("cycleContext", buildJsonObject {
                    cycleContext.phase?.let { put("phase", it) }
                    cycleContext.cycleDay?.let { put("cycleDay", it) }
                    cycleContext.delayedDays?.let { put("delayedDays", it) }
                    cycleContext.usualCycleLength?.let { put("usualCycleLength", it) }
                    cycleContext.irregularMode?.let { put("irregularMode", it) }
                    cycleContext.personalType?.let { put("personalType", it) }
                    cycleContext.zodiacSign?.let { put("zodiacSign", it) }
                })
            }
        }.toString()
        return executeJson(
            method = "POST",
            path = "/v1/chat",
            accessToken = accessToken,
            body = payload,
            readTimeoutMs = 30_000
        ) { resp ->
            val dto = json.decodeFromString<ChatResponseDto>(resp)
            LumiChatResponse(
                sessionId = dto.sessionId,
                reply = dto.reply,
                provider = dto.provider,
                model = dto.model,
                turnCount = dto.turnCount,
                redFlag = dto.redFlag,
                safetyAlert = dto.redFlag?.triggered == true || dto.safetyAlert,
                disclaimer = dto.disclaimer
            )
        }
    }

    suspend fun getChatHealth(accessToken: String): ApiResult<LumiChatHealth> =
        executeJson("GET", "/v1/chat/health", accessToken, null) { resp ->
            val dto = json.decodeFromString<ChatHealthResponseDto>(resp)
            val isAvailable = dto.available ?: (dto.configuredProviders.isNotEmpty() && dto.status == "ok")
            LumiChatHealth(
                available = isAvailable,
                activeProvider = dto.activeProvider ?: dto.configuredProviders.firstOrNull(),
                status = dto.status,
                configuredProviders = dto.configuredProviders
            )
        }

    private suspend fun <T> executeJson(
        method: String,
        path: String,
        accessToken: String,
        body: String?,
        extraHeaders: Map<String, String> = emptyMap(),
        parseDailyLogConflict: Boolean = false,
        readTimeoutMs: Int? = null,
        parser: (String) -> T
    ): ApiResult<T> {
        val response = runCatching {
            transport.execute(
                HttpRequest(
                    method = method,
                    url = "$baseUrl$path",
                    headers = headers(accessToken, method, body != null) + extraHeaders,
                    body = body,
                    readTimeoutMs = readTimeoutMs
                )
            )
        }.getOrElse { err ->
            val userMsg = formatNetworkError(err)
            val detail = err.message?.take(120)?.takeIf { it.isNotBlank() }
            val techMsg = if (detail != null) {
                "$method $path failed (${err.javaClass.simpleName}: $detail)"
            } else {
                "$method $path failed (${err.javaClass.simpleName})"
            }
            LunaraErrorReporter.reportApiFailure(method, path, null, err.javaClass.simpleName, techMsg)
            return ApiResult.NetworkError(userMsg)
        }

        if (response.statusCode == 304) {
            return ApiResult.NotModified
        }

        if (response.statusCode in 200..299) {
            return runCatching { ApiResult.Success(parser(response.body)) }.getOrElse { parseErr ->
                LunaraErrorReporter.reportException("api_parse", parseErr, mapOf("route" to path))
                ApiResult.Error(response.statusCode, "PARSE_ERROR", "Something went wrong. Please try again.")
            }
        }

        val (code, message) = parseError(response.body)
        LunaraErrorReporter.reportApiFailure(method, path, response.statusCode, code, message)
        return when (response.statusCode) {
            401 -> ApiResult.Unauthorized(code, message)
            403 -> if (code == "ACCOUNT_DELETION_PENDING") {
                ApiResult.DeletionPending(message)
            } else {
                ApiResult.Error(403, code, message)
            }
            404 -> ApiResult.NotFound(code, message)
            409 -> if (code == "REVISION_CONFLICT") {
                if (parseDailyLogConflict) {
                    val currentLog = runCatching {
                        json.decodeFromString<ConflictDailyLogResponseDto>(response.body).current
                    }.getOrNull()
                    ApiResult.DailyLogRevisionConflict(currentLog, message)
                } else {
                    val current = runCatching {
                        json.decodeFromString<ConflictPeriodResponseDto>(response.body).current
                    }.getOrNull()
                    ApiResult.RevisionConflict(current, message)
                }
            } else {
                ApiResult.Conflict(code, message)
            }
            429 -> ApiResult.RateLimited(message)
            else -> ApiResult.Error(response.statusCode, code, message)
        }
    }

    private fun formatNetworkError(err: Throwable): String = when (err) {
        is SocketTimeoutException -> "That took too long. Please try again."
        is UnknownHostException -> "No internet connection. Check your signal and try again."
        else -> "Could not connect. Please try again."
    }

    private fun parseError(body: String): Pair<String, String> {
        val fallback = "Something went wrong. Please try again."
        val root = runCatching { json.decodeFromString<JsonObject>(body) }.getOrNull()
            ?: return "UNKNOWN_ERROR" to fallback
        val errObj = runCatching { root["error"]?.jsonObject }.getOrNull()
        val code = errObj?.get("code")?.jsonPrimitive?.content
            ?: root["code"]?.jsonPrimitive?.content
            ?: "UNKNOWN_ERROR"
        val rawMessage = errObj?.get("message")?.jsonPrimitive?.content
            ?: root["message"]?.jsonPrimitive?.content
        return code to simplifyErrorMessage(code, rawMessage, fallback)
    }

    private fun simplifyErrorMessage(code: String, rawMessage: String?, fallback: String): String {
        return when (code) {
            "RATE_LIMITED" -> "Too many tries. Wait a moment and try again."
            "INVITE_UNAVAILABLE" -> "This invite expired or was already used. Ask for a new one."
            "ALREADY_CONNECTED" -> "You are already connected with this partner."
            "SELF_SHARE_FORBIDDEN" -> "You cannot accept your own invite."
            "SHARE_NOT_FOUND" -> "This invite is no longer active."
            "INVALID_SHARE_ID", "VALIDATION_ERROR" -> "Please check your details and try again."
            "UNAUTHORIZED", "INVALID_TOKEN" -> "Please sign in again."
            "FST_ERR_CTP_INVALID_MEDIA_TYPE", "FST_ERR_CTP_EMPTY_JSON_BODY", "INTERNAL_ERROR" -> fallback
            else -> rawMessage
                ?.trim()
                ?.takeIf { it.isNotEmpty() && !it.equals("Request failed.", ignoreCase = true) && !it.startsWith("Unsupported Media Type", ignoreCase = true) }
                ?: fallback
        }
    }
}
