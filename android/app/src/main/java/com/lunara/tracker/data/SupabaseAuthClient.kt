package com.lunara.tracker.data

import com.lunara.tracker.model.AuthSession
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Instant
import java.util.Base64

sealed class AuthResult<out T> {
    data class Success<T>(val value: T) : AuthResult<T>()
    data class Failure(val message: String, val code: String? = null) : AuthResult<Nothing>()
}

@Serializable
private data class SupabaseUserDto(
    val id: String,
    val email: String = ""
)

@Serializable
private data class SupabaseSessionDto(
    @SerialName("access_token") val accessToken: String,
    @SerialName("refresh_token") val refreshToken: String = "",
    @SerialName("expires_in") val expiresIn: Long = 3600L,
    @SerialName("expires_at") val expiresAt: Long? = null,
    val user: SupabaseUserDto
)

class SupabaseAuthClient(
    private val supabaseUrl: String,
    private val supabaseAnonKey: String,
    private val transport: HttpTransport = UrlConnectionHttpTransport(),
    private val clockEpochSeconds: () -> Long = { Instant.now().epochSecond }
) {
    private val json = Json {
        ignoreUnknownKeys = true
    }

    private val baseUrl: String
        get() = supabaseUrl.trimEnd('/')

    private fun baseHeaders(accessToken: String? = null): Map<String, String> = buildMap {
        put("apikey", supabaseAnonKey)
        put("Accept", "application/json")
        put("Content-Type", "application/json; charset=utf-8")
        if (!accessToken.isNullOrBlank()) {
            put("Authorization", "Bearer $accessToken")
        }
    }

    fun generatePkcePair(): Pair<String, String> {
        val bytes = ByteArray(32)
        SecureRandom().nextBytes(bytes)
        val verifier = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
        val digest = MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII))
        val challenge = Base64.getUrlEncoder().withoutPadding().encodeToString(digest)
        return verifier to challenge
    }

    fun buildGoogleOAuthUrl(codeChallenge: String): String {
        val encodedRedirect = URLEncoder.encode(AUTH_REDIRECT_URL, "UTF-8")
        val encodedChallenge = URLEncoder.encode(codeChallenge, "UTF-8")
        return "$baseUrl/auth/v1/authorize?provider=google&redirect_to=$encodedRedirect&code_challenge=$encodedChallenge&code_challenge_method=S256"
    }

    suspend fun sendEmailOtp(email: String): AuthResult<Unit> {
        val trimmed = email.trim().lowercase()
        if (trimmed.isBlank() || !trimmed.contains("@") || !trimmed.contains(".")) {
            return AuthResult.Failure("Enter a valid email address.")
        }

        val encodedRedirect = URLEncoder.encode(AUTH_REDIRECT_URL, "UTF-8")
        val payload = buildJsonObject {
            put("email", trimmed)
            put("create_user", true)
            put("email_redirect_to", AUTH_REDIRECT_URL)
        }.toString()

        return runCatching {
            val response = transport.execute(
                HttpRequest(
                    method = "POST",
                    url = "$baseUrl/auth/v1/otp?redirect_to=$encodedRedirect",
                    headers = baseHeaders(),
                    body = payload
                )
            )
            if (response.statusCode in 200..299) {
                AuthResult.Success(Unit)
            } else {
                AuthResult.Failure(parseErrorMessage(response.body, "Could not send verification code."))
            }
        }.getOrElse {
            AuthResult.Failure("Network error while sending verification code. Check your connection and retry.")
        }
    }

    suspend fun verifyEmailOtp(email: String, token: String): AuthResult<AuthSession> {
        val trimmedEmail = email.trim().lowercase()
        val trimmedToken = token.trim()
        if (trimmedToken.length < 6) {
            return AuthResult.Failure("Enter the verification code sent to your email.")
        }

        val payload = buildJsonObject {
            put("email", trimmedEmail)
            put("token", trimmedToken)
            put("type", "email")
        }.toString()

        return runCatching {
            val response = transport.execute(
                HttpRequest(
                    method = "POST",
                    url = "$baseUrl/auth/v1/verify",
                    headers = baseHeaders(),
                    body = payload
                )
            )
            if (response.statusCode in 200..299) {
                parseSession(response.body, trimmedEmail)
            } else {
                AuthResult.Failure(
                    parseErrorMessage(response.body, "Code is invalid or expired. Request a new code.")
                )
            }
        }.getOrElse {
            AuthResult.Failure("Network error while verifying code. Check your connection and retry.")
        }
    }

    suspend fun verifyTokenHash(tokenHash: String, type: String = "magiclink"): AuthResult<AuthSession> {
        val payload = buildJsonObject {
            put("token_hash", tokenHash.trim())
            put("type", type.ifBlank { "magiclink" })
        }.toString()

        return runCatching {
            val response = transport.execute(
                HttpRequest(
                    method = "POST",
                    url = "$baseUrl/auth/v1/verify",
                    headers = baseHeaders(),
                    body = payload
                )
            )
            if (response.statusCode in 200..299) {
                parseSession(response.body, "")
            } else {
                AuthResult.Failure(
                    parseErrorMessage(response.body, "Sign-in link is invalid or expired. Request a new one.")
                )
            }
        }.getOrElse {
            AuthResult.Failure("Network error while verifying sign-in link.")
        }
    }

    suspend fun exchangePkceCode(authCode: String, codeVerifier: String): AuthResult<AuthSession> {
        val payload = buildJsonObject {
            put("auth_code", authCode.trim())
            put("code_verifier", codeVerifier.trim())
        }.toString()

        return runCatching {
            val response = transport.execute(
                HttpRequest(
                    method = "POST",
                    url = "$baseUrl/auth/v1/token?grant_type=pkce",
                    headers = baseHeaders(),
                    body = payload
                )
            )
            if (response.statusCode in 200..299) {
                parseSession(response.body, "")
            } else {
                AuthResult.Failure(
                    parseErrorMessage(response.body, "Google sign-in failed or expired. Try again.")
                )
            }
        }.getOrElse {
            AuthResult.Failure("Network error while completing Google sign-in.")
        }
    }

    suspend fun completeImplicitSession(
        accessToken: String,
        refreshToken: String,
        expiresIn: Long
    ): AuthResult<AuthSession> {
        return runCatching {
            val response = transport.execute(
                HttpRequest(
                    method = "GET",
                    url = "$baseUrl/auth/v1/user",
                    headers = baseHeaders(accessToken)
                )
            )
            if (response.statusCode in 200..299) {
                val user = json.decodeFromString<SupabaseUserDto>(response.body)
                val expiresAt = clockEpochSeconds() + expiresIn.coerceAtLeast(60L)
                AuthResult.Success(
                    AuthSession(
                        accessToken = accessToken,
                        refreshToken = refreshToken,
                        expiresAtEpochSeconds = expiresAt,
                        userId = user.id,
                        email = user.email
                    )
                )
            } else {
                AuthResult.Failure(parseErrorMessage(response.body, "Could not verify sign-in session."))
            }
        }.getOrElse {
            AuthResult.Failure("Network error while completing sign-in.")
        }
    }

    suspend fun refreshSession(refreshToken: String): AuthResult<AuthSession> {
        if (refreshToken.isBlank()) {
            return AuthResult.Failure("Session expired. Sign in again.", code = "NO_REFRESH_TOKEN")
        }

        val payload = buildJsonObject {
            put("refresh_token", refreshToken)
        }.toString()

        return runCatching {
            val response = transport.execute(
                HttpRequest(
                    method = "POST",
                    url = "$baseUrl/auth/v1/token?grant_type=refresh_token",
                    headers = baseHeaders(),
                    body = payload
                )
            )
            if (response.statusCode in 200..299) {
                parseSession(response.body, "")
            } else {
                AuthResult.Failure(
                    parseErrorMessage(response.body, "Session expired. Sign in again."),
                    code = "REFRESH_FAILED"
                )
            }
        }.getOrElse {
            AuthResult.Failure("Network error while refreshing session.", code = "NETWORK_ERROR")
        }
    }

    suspend fun signOut(accessToken: String) {
        runCatching {
            transport.execute(
                HttpRequest(
                    method = "POST",
                    url = "$baseUrl/auth/v1/logout",
                    headers = baseHeaders(accessToken),
                    body = "{}"
                )
            )
        }
    }

    private fun parseSession(body: String, fallbackEmail: String): AuthResult<AuthSession> {
        return runCatching {
            val dto = json.decodeFromString<SupabaseSessionDto>(body)
            val now = clockEpochSeconds()
            val expiresAt = dto.expiresAt ?: (now + dto.expiresIn)
            AuthResult.Success(
                AuthSession(
                    accessToken = dto.accessToken,
                    refreshToken = dto.refreshToken,
                    expiresAtEpochSeconds = expiresAt,
                    userId = dto.user.id,
                    email = dto.user.email.ifBlank { fallbackEmail }
                )
            )
        }.getOrElse {
            AuthResult.Failure("Unexpected authentication response from server.")
        }
    }

    private fun parseErrorMessage(body: String, fallback: String): String {
        val obj = runCatching { json.decodeFromString<JsonObject>(body) }.getOrNull() ?: return fallback
        return obj["msg"]?.jsonPrimitive?.content
            ?: obj["error_description"]?.jsonPrimitive?.content
            ?: obj["message"]?.jsonPrimitive?.content
            ?: fallback
    }

    companion object {
        const val AUTH_REDIRECT_URL = "lunara://auth/callback"
    }
}
