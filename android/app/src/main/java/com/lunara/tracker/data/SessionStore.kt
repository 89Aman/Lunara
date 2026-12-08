package com.lunara.tracker.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.lunara.tracker.model.AppLockConfig
import com.lunara.tracker.model.AppPreferences
import com.lunara.tracker.model.AuthSession
import com.lunara.tracker.model.CachedHoroscope
import com.lunara.tracker.model.OwnerCacheState
import com.lunara.tracker.model.UserProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private val Context.lunaraDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "lunara_secure_state"
)

interface SessionCipher {
    fun encrypt(plaintext: String): String
    fun decrypt(ciphertext: String): String?
}

/**
 * Encrypts session tokens using an Android Keystore AES-256-GCM key.
 */
class AndroidKeystoreSessionCipher(
    private val keyAlias: String = "lunara_session_aes_gcm_v1"
) : SessionCipher {

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = keyStore.getKey(keyAlias, null) as? SecretKey
        if (existing != null) return existing

        val keyGenerator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            "AndroidKeyStore"
        )
        val spec = KeyGenParameterSpec.Builder(
            keyAlias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    override fun encrypt(plaintext: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val encrypted = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
        val dataB64 = Base64.encodeToString(encrypted, Base64.NO_WRAP)
        return "$ivB64:$dataB64"
    }

    override fun decrypt(ciphertext: String): String? = runCatching {
        val parts = ciphertext.split(":", limit = 2)
        if (parts.size != 2) return null
        val iv = Base64.decode(parts[0], Base64.NO_WRAP)
        val data = Base64.decode(parts[1], Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
        String(cipher.doFinal(data), Charsets.UTF_8)
    }.getOrNull()
}

class SessionStore(
    private val context: Context,
    private val cipher: SessionCipher = AndroidKeystoreSessionCipher()
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val sessionKey = stringPreferencesKey("encrypted_auth_session_v1")
    private val ownerCacheKey = stringPreferencesKey("owner_cache_v1")
    private val pkceVerifierKey = stringPreferencesKey("pkce_verifier_v1")
    private val appPreferencesKey = stringPreferencesKey("encrypted_app_preferences_v1")
    private val userProfileKey = stringPreferencesKey("encrypted_user_profile_v1")
    private val cachedHoroscopeKey = stringPreferencesKey("encrypted_cached_horoscope_v1")
    private val appLockConfigKey = stringPreferencesKey("encrypted_app_lock_v1")
    private val lumiShareCycleDataKey = booleanPreferencesKey("lumi_share_cycle_data_v1")

    val sessionFlow: Flow<AuthSession?> = context.lunaraDataStore.data.map { prefs ->
        val raw = prefs[sessionKey] ?: return@map null
        val decrypted = cipher.decrypt(raw) ?: return@map null
        runCatching { json.decodeFromString<AuthSession>(decrypted) }.getOrNull()
    }

    val ownerCacheFlow: Flow<OwnerCacheState?> = context.lunaraDataStore.data.map { prefs ->
        val raw = prefs[ownerCacheKey] ?: return@map null
        val payload = cipher.decrypt(raw) ?: raw
        runCatching { json.decodeFromString<OwnerCacheState>(payload) }.getOrNull()
    }

    val appLockConfigFlow: Flow<AppLockConfig> = context.lunaraDataStore.data.map { prefs ->
        val raw = prefs[appLockConfigKey] ?: return@map AppLockConfig()
        val decrypted = cipher.decrypt(raw) ?: return@map AppLockConfig()
        runCatching { json.decodeFromString<AppLockConfig>(decrypted) }.getOrDefault(AppLockConfig())
    }

    val appPreferencesFlow: Flow<AppPreferences> = context.lunaraDataStore.data.map { prefs ->
        val lumiPref = prefs[lumiShareCycleDataKey]
        val raw = prefs[appPreferencesKey]
        val base = if (raw != null) {
            val decrypted = cipher.decrypt(raw)
            if (decrypted != null) {
                runCatching { json.decodeFromString<AppPreferences>(decrypted) }.getOrDefault(AppPreferences())
            } else {
                AppPreferences()
            }
        } else {
            AppPreferences()
        }
        if (lumiPref != null) base.copy(lumiShareCycleData = lumiPref) else base
    }

    val userProfileFlow: Flow<UserProfile> = context.lunaraDataStore.data.map { prefs ->
        val raw = prefs[userProfileKey] ?: return@map UserProfile()
        val decrypted = cipher.decrypt(raw) ?: return@map UserProfile()
        runCatching { json.decodeFromString<UserProfile>(decrypted) }.getOrDefault(UserProfile())
    }

    val cachedHoroscopeFlow: Flow<CachedHoroscope?> = context.lunaraDataStore.data.map { prefs ->
        val raw = prefs[cachedHoroscopeKey] ?: return@map null
        val decrypted = cipher.decrypt(raw) ?: return@map null
        runCatching { json.decodeFromString<CachedHoroscope>(decrypted) }.getOrNull()
    }

    suspend fun readSession(): AuthSession? = sessionFlow.first()

    suspend fun readAppPreferences(): AppPreferences = appPreferencesFlow.first()

    suspend fun saveAppPreferences(preferences: AppPreferences) {
        val serialized = json.encodeToString(AppPreferences.serializer(), preferences)
        val encrypted = cipher.encrypt(serialized)
        context.lunaraDataStore.edit { prefs ->
            prefs[appPreferencesKey] = encrypted
            prefs[lumiShareCycleDataKey] = preferences.lumiShareCycleData
        }
    }

    suspend fun readUserProfile(): UserProfile = userProfileFlow.first()

    suspend fun saveUserProfile(profile: UserProfile) {
        val serialized = json.encodeToString(UserProfile.serializer(), profile)
        val encrypted = cipher.encrypt(serialized)
        context.lunaraDataStore.edit { prefs ->
            prefs[userProfileKey] = encrypted
        }
    }

    suspend fun readCachedHoroscope(): CachedHoroscope? = cachedHoroscopeFlow.first()

    suspend fun saveCachedHoroscope(horoscope: CachedHoroscope) {
        val serialized = json.encodeToString(CachedHoroscope.serializer(), horoscope)
        val encrypted = cipher.encrypt(serialized)
        context.lunaraDataStore.edit { prefs ->
            prefs[cachedHoroscopeKey] = encrypted
        }
    }

    suspend fun saveSession(session: AuthSession) {
        val serialized = json.encodeToString(AuthSession.serializer(), session)
        val encrypted = cipher.encrypt(serialized)
        context.lunaraDataStore.edit { prefs ->
            prefs[sessionKey] = encrypted
        }
    }

    suspend fun saveOwnerCache(cache: OwnerCacheState) {
        val serialized = json.encodeToString(OwnerCacheState.serializer(), cache)
        val encrypted = cipher.encrypt(serialized)
        context.lunaraDataStore.edit { prefs ->
            prefs[ownerCacheKey] = encrypted
        }
    }

    suspend fun readAppLockConfig(): AppLockConfig = appLockConfigFlow.first()

    suspend fun saveAppLockConfig(config: AppLockConfig) {
        val serialized = json.encodeToString(AppLockConfig.serializer(), config)
        val encrypted = cipher.encrypt(serialized)
        context.lunaraDataStore.edit { prefs ->
            prefs[appLockConfigKey] = encrypted
        }
    }

    suspend fun clearAppLockConfig() {
        context.lunaraDataStore.edit { prefs ->
            prefs.remove(appLockConfigKey)
        }
    }

    suspend fun savePkceVerifier(verifier: String) {
        context.lunaraDataStore.edit { prefs ->
            prefs[pkceVerifierKey] = cipher.encrypt(verifier)
        }
    }

    suspend fun consumePkceVerifier(): String? {
        val prefs = context.lunaraDataStore.data.first()
        val encrypted = prefs[pkceVerifierKey] ?: return null
        context.lunaraDataStore.edit { it.remove(pkceVerifierKey) }
        return cipher.decrypt(encrypted)
    }

    suspend fun clearAll() {
        context.lunaraDataStore.edit { prefs ->
            prefs.remove(sessionKey)
            prefs.remove(ownerCacheKey)
            prefs.remove(pkceVerifierKey)
            prefs.remove(appPreferencesKey)
            prefs.remove(userProfileKey)
            prefs.remove(cachedHoroscopeKey)
            prefs.remove(appLockConfigKey)
            prefs.remove(lumiShareCycleDataKey)
        }
    }
}
