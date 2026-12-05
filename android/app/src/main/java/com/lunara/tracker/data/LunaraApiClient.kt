package com.lunara.tracker.data

import com.lunara.tracker.model.CarePreferences
import com.lunara.tracker.model.ExportInfo
import com.lunara.tracker.model.OnboardingState
import com.lunara.tracker.model.OwnerBootstrap
import com.lunara.tracker.model.OwnerForecast
import com.lunara.tracker.model.PeriodRecord
import com.lunara.tracker.model.ShareRecord
import com.lunara.tracker.model.SharedCare
import com.lunara.tracker.model.SharedView
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.URI
import java.net.UnknownHostException
import javax.net.ssl.SSLException

sealed class ApiResult<out T> {
    data class Success<T>(val data: T) : ApiResult<T>()
    data class Unauthorized(val code: String, val message: String) : ApiResult<Nothing>()
    data class DeletionPending(val message: String) : ApiResult<Nothing>()
    data class NotFound(val code: String, val message: String) : ApiResult<Nothing>()
    data class RevisionConflict(val current: PeriodRecord?, val message: String) : ApiResult<Nothing>()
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

    private fun headers(accessToken: String): Map<String, String> = mapOf(
        "Authorization" to "Bearer $accessToken",
        "Accept" to "application/json",
        "Content-Type" to "application/json; charset=utf-8"
    )

    suspend fun getBootstrap(accessToken: String): ApiResult<OwnerBootstrap> =
        executeJson("GET", "/v1/bootstrap", accessToken, null) { body ->
            json.decodeFromString<OwnerBootstrap>(body)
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

    private suspend fun <T> executeJson(
        method: String,
        path: String,
        accessToken: String,
        body: String?,
        parser: (String) -> T
    ): ApiResult<T> {
        val response = runCatching {
            transport.execute(
                HttpRequest(
                    method = method,
                    url = "$baseUrl$path",
                    headers = headers(accessToken),
                    body = body
                )
            )
        }.getOrElse { err ->
            return ApiResult.NetworkError(formatNetworkError(err, method, path))
        }

        if (response.statusCode in 200..299) {
            return runCatching { ApiResult.Success(parser(response.body)) }.getOrElse {
                ApiResult.Error(response.statusCode, "PARSE_ERROR", "Unexpected response from server.")
            }
        }

        val (code, message) = parseError(response.body)
        return when (response.statusCode) {
            401 -> ApiResult.Unauthorized(code, message)
            403 -> if (code == "ACCOUNT_DELETION_PENDING") {
                ApiResult.DeletionPending(message)
            } else {
                ApiResult.Error(403, code, message)
            }
            404 -> ApiResult.NotFound(code, message)
            409 -> if (code == "REVISION_CONFLICT") {
                val current = runCatching {
                    json.decodeFromString<ConflictPeriodResponseDto>(response.body).current
                }.getOrNull()
                ApiResult.RevisionConflict(current, message)
            } else {
                ApiResult.Conflict(code, message)
            }
            429 -> ApiResult.RateLimited(message)
            else -> ApiResult.Error(response.statusCode, code, message)
        }
    }

    private fun formatNetworkError(err: Throwable, method: String, path: String): String {
        val host = runCatching { URI(baseUrl).host }.getOrNull().orEmpty().ifBlank { baseUrl }
        return when (err) {
            is UnknownHostException ->
                "Cannot reach server ($host). Check your internet connection or DNS."
            is SocketTimeoutException ->
                "Request timed out ($method $path). Please try again."
            is ConnectException ->
                "Connection refused by server ($host)."
            is SSLException ->
                "Secure connection failed (${err.javaClass.simpleName}). Check device date/time or network."
            else -> {
                val detail = err.message?.take(80)?.takeIf { it.isNotBlank() }
                if (detail != null) {
                    "Network unavailable (${err.javaClass.simpleName}: $detail)."
                } else {
                    "Network unavailable (${err.javaClass.simpleName}). Check your connection and try again."
                }
            }
        }
    }

    private fun parseError(body: String): Pair<String, String> {
        val root = runCatching { json.decodeFromString<JsonObject>(body) }.getOrNull()
            ?: return "UNKNOWN_ERROR" to "Request failed."
        val errObj = runCatching { root["error"]?.jsonObject }.getOrNull()
        val code = errObj?.get("code")?.jsonPrimitive?.content ?: "UNKNOWN_ERROR"
        val message = errObj?.get("message")?.jsonPrimitive?.content ?: "Request failed."
        return code to message
    }
}
