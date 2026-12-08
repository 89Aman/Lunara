package com.lunara.tracker.viewmodel

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.util.concurrent.atomic.AtomicLong
import com.lunara.tracker.BuildConfig
import com.lunara.tracker.data.AccountDeleteStatus
import com.lunara.tracker.data.ApiResult
import com.lunara.tracker.data.AppLockManager
import com.lunara.tracker.data.AuthResult
import com.lunara.tracker.data.HoroscopeClient
import com.lunara.tracker.data.HoroscopeResult
import com.lunara.tracker.data.LunaraApiClient
import com.lunara.tracker.data.LunaraErrorReporter
import com.lunara.tracker.data.SessionStore
import com.lunara.tracker.data.SupabaseAuthClient
import com.lunara.tracker.domain.CosmicEngine
import com.lunara.tracker.domain.CosmicReading
import com.lunara.tracker.domain.CycleForecastEngine
import com.lunara.tracker.model.AppLockConfig
import com.lunara.tracker.model.AppPreferences
import com.lunara.tracker.model.AuthSession
import com.lunara.tracker.model.CachedHoroscope
import com.lunara.tracker.model.CarePreferences
import com.lunara.tracker.model.DailyLogRecord
import com.lunara.tracker.model.ExportInfo
import com.lunara.tracker.model.LumiChatMessage
import com.lunara.tracker.model.LumiCycleContext
import com.lunara.tracker.model.OnboardingState
import com.lunara.tracker.model.OwnerCacheState
import com.lunara.tracker.model.OwnerForecast
import com.lunara.tracker.model.PeriodRecord
import com.lunara.tracker.model.ShareRecord
import com.lunara.tracker.model.SharedCare
import com.lunara.tracker.model.SharedView
import com.lunara.tracker.model.UserProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.lunara.tracker.domain.WellnessEngine
import com.lunara.tracker.model.WellnessFeed
import com.lunara.tracker.notifications.LunaraNotificationScheduler
import com.lunara.tracker.ui.components.AppIconManager
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.UUID

enum class AuthStep {
    RESTORING,
    ENTER_EMAIL,
    AUTHENTICATED
}

data class ConflictNotice(
    val periodId: String,
    val message: String,
    val serverPeriod: PeriodRecord?
)

@Immutable
data class RetryableError(
    val id: Long,
    val message: String
)

class RetryActionCoordinator {
    private val idCounter = AtomicLong(0L)
    @Volatile
    private var pendingAction: (() -> Unit)? = null

    val hasPendingRetry: Boolean
        get() = pendingAction != null

    fun recordFailure(message: String, action: () -> Unit): RetryableError {
        pendingAction = action
        return RetryableError(id = idCounter.incrementAndGet(), message = message)
    }

    fun retry(isBusy: Boolean): Boolean {
        if (isBusy) return false
        val action = pendingAction ?: return false
        pendingAction = null
        action()
        return true
    }

    fun clear() {
        pendingAction = null
    }
}

@Immutable
data class TrackerUiState(
    val today: LocalDate = LocalDate.now(),
    val authStep: AuthStep = AuthStep.RESTORING,
    val session: AuthSession? = null,
    val authLoading: Boolean = false,
    val authError: String? = null,
    val onboarding: OnboardingState = OnboardingState(),
    val onboardingLoaded: Boolean = false,
    val onboardingSubmitting: Boolean = false,
    val onboardingError: String? = null,
    val periods: List<PeriodRecord> = emptyList(),
    val dailyLogs: List<DailyLogRecord> = emptyList(),
    val syncVersion: Long = 0L,
    val forecast: OwnerForecast = CycleForecastEngine.compute(emptyList(), null),
    val carePreferences: CarePreferences = CarePreferences(),
    val shares: List<ShareRecord> = emptyList(),
    val lastCreatedInviteToken: String? = null,
    val lastCreatedShareId: String? = null,
    val revokingShareId: String? = null,
    val syncLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val syncError: String? = null,
    val retryableError: RetryableError? = null,
    val conflictNotice: ConflictNotice? = null,
    val deletionPending: Boolean = false,
    val requiresReauthForDeletion: Boolean = false,
    val exportLoading: Boolean = false,
    val lastExport: ExportInfo? = null,
    val pendingInviteToken: String? = null,
    // In-memory only partner state — never persisted to disk.
    val activePartnerShareId: String? = null,
    val partnerSharedView: SharedView? = null,
    val partnerSharedCare: SharedCare? = null,
    val partnerLoading: Boolean = false,
    val partnerError: String? = null,
    val statusBanner: String? = null,
    val appPreferences: AppPreferences = AppPreferences(),
    val userProfile: UserProfile = UserProfile(),
    val cosmicReading: CosmicReading = CosmicEngine.readingFor(UserProfile()),
    val horoscopeLoading: Boolean = false,
    val initialSyncSkeleton: Boolean = false,
    val wellnessFeed: WellnessFeed = WellnessEngine.defaultFeed,
    val feedbackSubmitting: Boolean = false,
    val feedbackError: String? = null,
    val hasPinConfigured: Boolean = false,
    val isAppLocked: Boolean = false,
    val lumiMessages: List<LumiChatMessage> = emptyList(),
    val lumiSessionId: String? = null,
    val lumiLoading: Boolean = false,
    val lumiError: String? = null,
    val lumiShareCycleContext: Boolean = true
) {
    // Cached once per TrackerUiState instance to avoid reallocating lists/maps on every recomposition.
    val activePeriods: List<PeriodRecord> =
        periods.filter { !it.deleted }.sortedByDescending { it.startsOn }

    val openPeriod: PeriodRecord? =
        activePeriods.firstOrNull { it.endsOn == null }

    val activeDailyLogsByDate: Map<String, DailyLogRecord> =
        dailyLogs.filter { !it.deleted && it.hasAnyData }.associateBy { it.logDate }

    val effectiveIrregularMode: Boolean
        get() = onboarding.irregularMode || appPreferences.irregularMode

    val lumiDelayedPeriodDays: Int? =
        WellnessEngine.delayedPeriodDays(today, forecast, periods)
}

class TrackerViewModel(application: Application) : AndroidViewModel(application) {

    private val sessionStore = SessionStore(application.applicationContext)
    private val authClient = SupabaseAuthClient(
        supabaseUrl = BuildConfig.SUPABASE_URL,
        supabaseAnonKey = BuildConfig.SUPABASE_ANON_KEY
    )
    private val apiClient = LunaraApiClient(apiBaseUrl = BuildConfig.API_BASE_URL)
    private val horoscopeClient = HoroscopeClient()
    private var liveHoroscope: CachedHoroscope? = null
    private var appLockConfig: AppLockConfig = AppLockConfig()
    private var lastLumiUserPrompt: String? = null
    private val retryCoordinator = RetryActionCoordinator()

    private val _uiState = MutableStateFlow(TrackerUiState())
    val uiState: StateFlow<TrackerUiState> = _uiState.asStateFlow()

    init {
        observeUiErrors()
        restoreLocalPreferencesAndProfile()
        restoreSession()
    }

    private fun observeUiErrors() {
        viewModelScope.launch(LunaraErrorReporter.coroutineExceptionHandler("ui_error_observer")) {
            var lastAuth: String? = null
            var lastOnboarding: String? = null
            var lastSync: String? = null
            var lastPartner: String? = null
            var lastFeedback: String? = null
            var lastLumi: String? = null
            uiState.collect { state ->
                if (state.authError != null && state.authError != lastAuth) {
                    LunaraErrorReporter.reportUiError("auth", "sign_in", state.authError)
                }
                lastAuth = state.authError

                if (state.onboardingError != null && state.onboardingError != lastOnboarding) {
                    LunaraErrorReporter.reportUiError("onboarding", "setup", state.onboardingError)
                }
                lastOnboarding = state.onboardingError

                if (state.syncError != null && state.syncError != lastSync) {
                    LunaraErrorReporter.reportUiError("app", "sync", state.syncError)
                }
                lastSync = state.syncError

                if (state.partnerError != null && state.partnerError != lastPartner) {
                    LunaraErrorReporter.reportUiError("partner", "sharing", state.partnerError)
                }
                lastPartner = state.partnerError

                if (state.feedbackError != null && state.feedbackError != lastFeedback) {
                    LunaraErrorReporter.reportUiError("feedback", "submit", state.feedbackError)
                }
                lastFeedback = state.feedbackError

                if (state.lumiError != null && state.lumiError != lastLumi) {
                    LunaraErrorReporter.reportUiError("lumi", "chat", state.lumiError)
                }
                lastLumi = state.lumiError
            }
        }
    }

    private fun restoreLocalPreferencesAndProfile() {
        viewModelScope.launch {
            val prefs = sessionStore.readAppPreferences()
            val profile = sessionStore.readUserProfile()
            val lockConfig = sessionStore.readAppLockConfig()
            appLockConfig = lockConfig
            val hasPin = lockConfig.isConfigured
            val today = _uiState.value.today
            _uiState.update {
                it.copy(
                    appPreferences = prefs,
                    userProfile = profile,
                    cosmicReading = CosmicEngine.readingFor(profile, today),
                    hasPinConfigured = hasPin,
                    isAppLocked = prefs.appLockEnabled && hasPin,
                    lumiShareCycleContext = prefs.lumiShareCycleData
                )
            }
            refreshHoroscope()
        }
    }

    /** Loads today's horoscope from the encrypted cache, fetching live only when the cache is stale. */
    fun refreshHoroscope() {
        viewModelScope.launch {
            val state = _uiState.value
            val today = LocalDate.now()
            val sign = CosmicEngine.zodiacForBirthday(state.userProfile.birthdayIso)?.displayName
            if (sign == null) {
                liveHoroscope = null
                _uiState.update {
                    it.copy(
                        today = today,
                        horoscopeLoading = false,
                        cosmicReading = CosmicEngine.readingFor(it.userProfile, today)
                    )
                }
                return@launch
            }
            val cached = sessionStore.readCachedHoroscope()
                ?.takeIf { it.dateIso == today.toString() && it.sign.equals(sign, ignoreCase = true) }
            if (cached != null) {
                applyHoroscope(cached, today)
                return@launch
            }
            _uiState.update { it.copy(horoscopeLoading = true) }
            when (val res = horoscopeClient.fetchDailyHoroscope(sign)) {
                is HoroscopeResult.Success -> {
                    val fresh = CachedHoroscope(today.toString(), sign, res.data.horoscope)
                    sessionStore.saveCachedHoroscope(fresh)
                    applyHoroscope(fresh, today)
                }
                is HoroscopeResult.Fallback -> {
                    liveHoroscope = null
                    _uiState.update {
                        it.copy(
                            horoscopeLoading = false,
                            cosmicReading = CosmicEngine.readingFor(it.userProfile, today)
                        )
                    }
                }
            }
        }
    }

    private fun applyHoroscope(h: CachedHoroscope, today: LocalDate) {
        liveHoroscope = h
        _uiState.update {
            it.copy(
                today = today,
                horoscopeLoading = false,
                cosmicReading = CosmicEngine.readingFor(it.userProfile, today, h.text)
            )
        }
    }

    private fun currentLiveText(): String? {
        val h = liveHoroscope ?: return null
        val sign = CosmicEngine.zodiacForBirthday(_uiState.value.userProfile.birthdayIso)?.displayName
        return h.text.takeIf { h.dateIso == LocalDate.now().toString() && h.sign.equals(sign, ignoreCase = true) }
    }

    fun handleIncomingUri(uri: Uri?) {
        if (uri == null) return
        if (uri.scheme == "lunara" && uri.host == "auth") {
            handleAuthCallback(uri)
            return
        }
        val token = extractInviteToken(uri) ?: return
        _uiState.update { it.copy(pendingInviteToken = token) }
        if (_uiState.value.authStep == AuthStep.AUTHENTICATED) {
            redeemInviteToken(token)
        }
    }

    suspend fun prepareGoogleSignInUrl(): String {
        val (verifier, challenge) = authClient.generatePkcePair()
        sessionStore.savePkceVerifier(verifier)
        _uiState.update { it.copy(authError = null) }
        return authClient.buildGoogleOAuthUrl(challenge)
    }

    private fun handleAuthCallback(uri: Uri) {
        val fragmentParams = parseQueryParams(uri.fragment)
        val errorDesc = uri.getQueryParameter("error_description")
            ?: fragmentParams["error_description"]
            ?: uri.getQueryParameter("error")
            ?: fragmentParams["error"]
        if (!errorDesc.isNullOrBlank()) {
            _uiState.update {
                it.copy(
                    authLoading = false,
                    authStep = AuthStep.ENTER_EMAIL,
                    authError = errorDesc.replace('+', ' ')
                )
            }
            return
        }

        val code = uri.getQueryParameter("code") ?: fragmentParams["code"]
        val accessToken = fragmentParams["access_token"] ?: uri.getQueryParameter("access_token")
        val refreshToken = fragmentParams["refresh_token"] ?: uri.getQueryParameter("refresh_token") ?: ""
        val expiresIn = (fragmentParams["expires_in"] ?: uri.getQueryParameter("expires_in"))?.toLongOrNull() ?: 3600L

        viewModelScope.launch {
            _uiState.update { it.copy(authLoading = true, authError = null) }
            val res: AuthResult<AuthSession> = when {
                !code.isNullOrBlank() -> {
                    val verifier = sessionStore.consumePkceVerifier()
                    if (verifier.isNullOrBlank()) {
                        AuthResult.Failure("Sign-in session expired. Please try Google sign-in again.")
                    } else {
                        authClient.exchangePkceCode(code, verifier)
                    }
                }
                !accessToken.isNullOrBlank() -> authClient.completeImplicitSession(accessToken, refreshToken, expiresIn)
                else -> AuthResult.Failure("Missing sign-in credentials in callback.")
            }

            when (res) {
                is AuthResult.Success -> {
                    sessionStore.saveSession(res.value)
                    _uiState.update {
                        it.copy(
                            authLoading = false,
                            authStep = AuthStep.AUTHENTICATED,
                            session = res.value,
                            authError = null,
                            requiresReauthForDeletion = false
                        )
                    }
                    refreshOwnerData()
                    _uiState.value.pendingInviteToken?.let { redeemInviteToken(it) }
                }
                is AuthResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            authLoading = false,
                            authStep = AuthStep.ENTER_EMAIL,
                            authError = res.message
                        )
                    }
                }
            }
        }
    }

    private fun parseQueryParams(raw: String?): Map<String, String> {
        if (raw.isNullOrBlank()) return emptyMap()
        return raw.split("&").mapNotNull { pair ->
            val idx = pair.indexOf('=')
            if (idx <= 0) return@mapNotNull null
            val k = Uri.decode(pair.substring(0, idx))
            val v = Uri.decode(pair.substring(idx + 1))
            k to v
        }.toMap()
    }

    private fun restoreSession() {
        viewModelScope.launch {
            val saved = sessionStore.readSession()
            if (saved == null) {
                _uiState.update { it.copy(authStep = AuthStep.ENTER_EMAIL) }
                return@launch
            }

            val validSession = ensureFreshSession(saved)
            if (validSession == null) {
                sessionStore.clearAll()
                _uiState.update {
                    it.copy(
                        authStep = AuthStep.ENTER_EMAIL,
                        session = null,
                        authError = "Session expired. Sign in again."
                    )
                }
                return@launch
            }

            // Load account-scoped owner cache if it matches the authenticated userId.
            val cached = runCatching {
                var result: OwnerCacheState? = null
                sessionStore.ownerCacheFlow.collect {
                    result = it
                    throw StopCollect()
                }
                result
            }.getOrNull()

            val matchingCache = cached?.takeIf { it.userId == validSession.userId }
            _uiState.update {
                it.copy(
                    authStep = AuthStep.AUTHENTICATED,
                    session = validSession,
                    syncVersion = matchingCache?.syncVersion ?: 0L,
                    onboarding = matchingCache?.onboarding ?: OnboardingState(),
                    periods = matchingCache?.periods ?: emptyList(),
                    dailyLogs = matchingCache?.dailyLogs ?: emptyList(),
                    forecast = matchingCache?.forecast
                        ?: CycleForecastEngine.compute(
                            matchingCache?.periods ?: emptyList(),
                            matchingCache?.onboarding?.usualCycleLength
                        ),
                    carePreferences = matchingCache?.carePreferences ?: CarePreferences()
                )
            }
            refreshOwnerData()
            _uiState.value.pendingInviteToken?.let { redeemInviteToken(it) }
        }
    }

    private class StopCollect : Exception()

    private suspend fun ensureFreshSession(current: AuthSession): AuthSession? {
        val now = Instant.now().epochSecond
        if (!current.isExpired(now)) return current
        if (current.refreshToken.isBlank()) return null

        return when (val refreshed = authClient.refreshSession(current.refreshToken)) {
            is AuthResult.Success -> {
                val updated = refreshed.value.copy(
                    email = refreshed.value.email.ifBlank { current.email }
                )
                sessionStore.saveSession(updated)
                _uiState.update { it.copy(session = updated) }
                updated
            }
            is AuthResult.Failure -> null
        }
    }

    private suspend fun <T> withValidToken(block: suspend (String) -> ApiResult<T>): ApiResult<T> {
        val current = _uiState.value.session
            ?: return ApiResult.Unauthorized("NO_SESSION", "Sign in to continue.")
        val valid = ensureFreshSession(current)
        if (valid == null) {
            forceSignOut("Session expired. Sign in again.")
            return ApiResult.Unauthorized("SESSION_EXPIRED", "Session expired. Sign in again.")
        }

        val first = block(valid.accessToken)
        if (first is ApiResult.Unauthorized && first.code != "REAUTHENTICATION_REQUIRED") {
            val refreshed = if (valid.refreshToken.isNotBlank()) {
                when (val r = authClient.refreshSession(valid.refreshToken)) {
                    is AuthResult.Success -> {
                        val updated = r.value.copy(email = r.value.email.ifBlank { valid.email })
                        sessionStore.saveSession(updated)
                        _uiState.update { it.copy(session = updated) }
                        updated
                    }
                    is AuthResult.Failure -> null
                }
            } else {
                null
            }
            if (refreshed != null) {
                return block(refreshed.accessToken)
            }
            forceSignOut("Session expired. Sign in again.")
        }
        return first
    }

    fun signOut() {
        viewModelScope.launch {
            val token = _uiState.value.session?.accessToken
            if (!token.isNullOrBlank()) {
                authClient.signOut(token)
            }
            forceSignOut(null)
        }
    }

    private suspend fun forceSignOut(reason: String?) {
        sessionStore.clearAll()
        appLockConfig = AppLockConfig()
        lastLumiUserPrompt = null
        _uiState.value = TrackerUiState(
            authStep = AuthStep.ENTER_EMAIL,
            authError = reason,
            pendingInviteToken = _uiState.value.pendingInviteToken
        )
    }

    fun refreshOwnerData(forceFullRefresh: Boolean = false, isPullToRefresh: Boolean = false) {
        viewModelScope.launch {
            val today = LocalDate.now()
            val liveText = currentLiveText()
            val currentSyncVersion = _uiState.value.syncVersion
            val sendIfNoneMatch = if (!forceFullRefresh && _uiState.value.onboardingLoaded && currentSyncVersion > 0L) {
                currentSyncVersion
            } else {
                null
            }
            _uiState.update {
                it.copy(
                    syncLoading = if (isPullToRefresh) it.syncLoading else true,
                    isRefreshing = if (isPullToRefresh) true else it.isRefreshing,
                    syncError = null,
                    retryableError = null,
                    today = today,
                    initialSyncSkeleton = !it.onboardingLoaded,
                    cosmicReading = CosmicEngine.readingFor(it.userProfile, today, liveText)
                )
            }
            refreshHoroscope()

            when (val res = withValidToken { apiClient.getBootstrap(it, ifNoneMatchSyncVersion = sendIfNoneMatch) }) {
                is ApiResult.NotModified -> {
                    retryCoordinator.clear()
                    _uiState.update {
                        it.copy(
                            syncLoading = false,
                            isRefreshing = false,
                            syncError = null,
                            retryableError = null,
                            onboardingLoaded = true,
                            initialSyncSkeleton = false
                        )
                    }
                }
                is ApiResult.Success -> {
                    retryCoordinator.clear()
                    val data = res.data
                    val syncedPrefs = if (data.onboarding.irregularMode != _uiState.value.appPreferences.irregularMode) {
                        _uiState.value.appPreferences.copy(irregularMode = data.onboarding.irregularMode).also {
                            sessionStore.saveAppPreferences(it)
                        }
                    } else {
                        _uiState.value.appPreferences
                    }
                    _uiState.update {
                        it.copy(
                            syncLoading = false,
                            isRefreshing = false,
                            syncError = null,
                            retryableError = null,
                            syncVersion = data.syncVersion,
                            onboarding = data.onboarding,
                            onboardingLoaded = true,
                            periods = data.periods,
                            dailyLogs = data.dailyLogs,
                            forecast = data.forecast,
                            carePreferences = data.carePreferences,
                            shares = data.shares,
                            appPreferences = syncedPrefs,
                            deletionPending = false,
                            initialSyncSkeleton = false
                        )
                    }
                    persistOwnerCache()
                }
                is ApiResult.DeletionPending -> {
                    _uiState.update {
                        it.copy(syncLoading = false, isRefreshing = false, deletionPending = true, onboardingLoaded = true, initialSyncSkeleton = false)
                    }
                }
                is ApiResult.NetworkError -> {
                    val retryErr = retryCoordinator.recordFailure(res.message) {
                        refreshOwnerData(forceFullRefresh = forceFullRefresh, isPullToRefresh = isPullToRefresh)
                    }
                    _uiState.update { it.copy(syncLoading = false, isRefreshing = false, initialSyncSkeleton = false, syncError = res.message, retryableError = retryErr) }
                }
                is ApiResult.Error -> {
                    val retryErr = retryCoordinator.recordFailure(res.message) {
                        refreshOwnerData(forceFullRefresh = forceFullRefresh, isPullToRefresh = isPullToRefresh)
                    }
                    _uiState.update { it.copy(syncLoading = false, isRefreshing = false, initialSyncSkeleton = false, syncError = res.message, retryableError = retryErr) }
                }
                else -> {
                    val msg = "Could not refresh right now. Please try again."
                    val retryErr = retryCoordinator.recordFailure(msg) {
                        refreshOwnerData(forceFullRefresh = forceFullRefresh, isPullToRefresh = isPullToRefresh)
                    }
                    _uiState.update { it.copy(syncLoading = false, isRefreshing = false, initialSyncSkeleton = false, retryableError = retryErr) }
                }
            }
        }
    }

    fun completeOnboardingOwner(profile: UserProfile, startDate: String?, usualCycleLength: Int?) {
        saveProfile(profile.copy(role = "owner"), banner = null)
        completeOnboarding(startDate, usualCycleLength)
    }

    fun completeOnboardingPartner(profile: UserProfile, inviteCodeOrLink: String) {
        val token = extractTokenFromText(inviteCodeOrLink)
        if (token.length < 16) {
            _uiState.update { it.copy(onboardingError = "Paste a valid invite link or invite code.") }
            return
        }
        saveProfile(profile.copy(role = "partner"), banner = null)
        _uiState.update {
            it.copy(
                onboardingError = null,
                onboarding = it.onboarding.copy(completed = true),
                onboardingLoaded = true
            )
        }
        redeemInviteToken(token)
    }

    fun saveQuizResult(personalTypeTitle: String, quizAnswers: List<Int>) {
        saveProfile(
            _uiState.value.userProfile.copy(personalTypeTitle = personalTypeTitle, quizAnswers = quizAnswers),
            banner = "Personal type saved"
        )
    }

    fun completeOnboarding(startDate: String?, usualCycleLength: Int?) {
        val cleanStart = startDate?.trim()?.takeIf { it.isNotEmpty() }
        if (cleanStart != null && runCatching { LocalDate.parse(cleanStart) }.isFailure) {
            _uiState.update { it.copy(onboardingError = "Use YYYY-MM-DD format for the start date.") }
            return
        }
        if (usualCycleLength != null && usualCycleLength !in 15..90) {
            _uiState.update { it.copy(onboardingError = "Usual cycle length must be between 15 and 90 days.") }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(onboardingSubmitting = true, onboardingError = null) }
            val tz = ZoneId.systemDefault().id
            when (val res = withValidToken {
                apiClient.completeOnboarding(
                    accessToken = it,
                    usualCycleLength = usualCycleLength,
                    startDate = cleanStart,
                    timeZone = tz
                )
            }) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            onboardingSubmitting = false,
                            onboarding = res.data,
                            onboardingLoaded = true
                        )
                    }
                    refreshOwnerData()
                }
                is ApiResult.Conflict -> {
                    if (res.code == "ONBOARDING_ALREADY_COMPLETED") {
                        _uiState.update {
                            it.copy(
                                onboardingSubmitting = false,
                                onboarding = it.onboarding.copy(completed = true),
                                onboardingLoaded = true
                            )
                        }
                        refreshOwnerData()
                    } else {
                        _uiState.update { it.copy(onboardingSubmitting = false, onboardingError = res.message) }
                    }
                }
                is ApiResult.DeletionPending -> {
                    _uiState.update { it.copy(onboardingSubmitting = false, deletionPending = true) }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update { it.copy(onboardingSubmitting = false, onboardingError = res.message) }
                }
                is ApiResult.Error -> {
                    _uiState.update { it.copy(onboardingSubmitting = false, onboardingError = res.message) }
                }
                else -> {
                    _uiState.update { it.copy(onboardingSubmitting = false) }
                }
            }
        }
    }

    fun logPeriodStartToday() {
        val today = LocalDate.now().toString()
        val id = UUID.randomUUID().toString()
        upsertPeriod(
            id = id,
            startsOn = today,
            endsOn = null,
            expectedRevision = 0,
            deleted = false,
            successMessage = "Period start logged"
        )
    }

    fun endActivePeriodToday() {
        val open = _uiState.value.openPeriod ?: return
        val today = LocalDate.now().toString()
        if (today < open.startsOn) {
            _uiState.update { it.copy(syncError = "End date cannot be before start date.") }
            return
        }
        upsertPeriod(
            id = open.id,
            startsOn = open.startsOn,
            endsOn = today,
            expectedRevision = open.revision,
            deleted = false,
            successMessage = "Period end logged"
        )
    }

    fun upsertPeriod(
        id: String,
        startsOn: String,
        endsOn: String?,
        expectedRevision: Int,
        deleted: Boolean = false,
        successMessage: String = "Period saved"
    ) {
        val cleanEnd = endsOn?.trim()?.takeIf { it.isNotEmpty() }
        if (runCatching { LocalDate.parse(startsOn) }.isFailure) {
            _uiState.update { it.copy(syncError = "Enter a valid start date (YYYY-MM-DD).") }
            return
        }
        if (cleanEnd != null) {
            val endDate = runCatching { LocalDate.parse(cleanEnd) }.getOrNull()
            val startDate = LocalDate.parse(startsOn)
            if (endDate == null || endDate.isBefore(startDate)) {
                _uiState.update { it.copy(syncError = "End date must be on or after the start date.") }
                return
            }
        }

        viewModelScope.launch {
            _uiState.update { it.copy(syncLoading = true, syncError = null, conflictNotice = null) }
            when (val res = withValidToken {
                apiClient.upsertPeriod(
                    accessToken = it,
                    id = id,
                    startsOn = startsOn,
                    endsOn = cleanEnd,
                    expectedRevision = expectedRevision,
                    deleted = deleted
                )
            }) {
                is ApiResult.Success -> {
                    val saved = res.data
                    val updatedList = _uiState.value.periods
                        .filterNot { it.id == saved.id } + saved
                    val forecastRes = withValidToken { apiClient.getForecast(it) }
                    val forecast = (forecastRes as? ApiResult.Success)?.data
                        ?: CycleForecastEngine.compute(updatedList, _uiState.value.onboarding.usualCycleLength)

                    _uiState.update {
                        it.copy(
                            syncLoading = false,
                            periods = updatedList,
                            forecast = forecast,
                            statusBanner = successMessage
                        )
                    }
                    persistOwnerCache()
                }
                is ApiResult.RevisionConflict -> {
                    val serverPeriod = res.current
                    val merged = if (serverPeriod != null) {
                        _uiState.value.periods.filterNot { it.id == serverPeriod.id } + serverPeriod
                    } else {
                        _uiState.value.periods
                    }
                    _uiState.update {
                        it.copy(
                            syncLoading = false,
                            periods = merged,
                            conflictNotice = ConflictNotice(
                                periodId = id,
                                message = "This period changed on another device. Server state was loaded.",
                                serverPeriod = serverPeriod
                            )
                        )
                    }
                    persistOwnerCache()
                }
                is ApiResult.Conflict -> {
                    _uiState.update {
                        it.copy(syncLoading = false, syncError = res.message)
                    }
                }
                is ApiResult.DeletionPending -> {
                    _uiState.update { it.copy(syncLoading = false, deletionPending = true) }
                }
                is ApiResult.NetworkError -> {
                    val retryErr = retryCoordinator.recordFailure(res.message) {
                        upsertPeriod(id, startsOn, endsOn, expectedRevision, deleted, successMessage)
                    }
                    _uiState.update { it.copy(syncLoading = false, syncError = res.message, retryableError = retryErr) }
                }
                is ApiResult.Error -> {
                    val retryErr = retryCoordinator.recordFailure(res.message) {
                        upsertPeriod(id, startsOn, endsOn, expectedRevision, deleted, successMessage)
                    }
                    _uiState.update { it.copy(syncLoading = false, syncError = res.message, retryableError = retryErr) }
                }
                else -> {
                    _uiState.update { it.copy(syncLoading = false) }
                }
            }
        }
    }

    fun deletePeriod(period: PeriodRecord) {
        upsertPeriod(
            id = period.id,
            startsOn = period.startsOn,
            endsOn = period.endsOn,
            expectedRevision = period.revision,
            deleted = true,
            successMessage = "Period deleted"
        )
    }

    fun restorePeriod(period: PeriodRecord) {
        val currentRevision = _uiState.value.periods.firstOrNull { it.id == period.id }?.revision
            ?: (period.revision + 1)
        upsertPeriod(
            id = period.id,
            startsOn = period.startsOn,
            endsOn = period.endsOn,
            expectedRevision = currentRevision,
            deleted = false,
            successMessage = "Period restored"
        )
    }

    fun upsertDailyLog(
        logDate: String,
        flow: Int,
        pain: Int,
        moodMask: Int,
        symptomMask: Int,
        customTags: List<String>,
        note: String?,
        deleted: Boolean = false
    ) {
        if (runCatching { LocalDate.parse(logDate) }.isFailure) {
            _uiState.update { it.copy(syncError = "Invalid date for daily check-in.") }
            return
        }
        val safeFlow = flow.coerceIn(0, 4)
        val safePain = pain.coerceIn(0, 4)
        val safeTags = customTags
            .map { it.trim().take(32) }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(10)
        val safeNote = note?.trim()?.take(500)?.takeIf { it.isNotEmpty() }

        val existing = _uiState.value.dailyLogs.firstOrNull { it.logDate == logDate }
        val expectedRevision = existing?.revision ?: 0
        val optimistic = DailyLogRecord(
            logDate = logDate,
            flow = if (deleted) 0 else safeFlow,
            pain = if (deleted) 0 else safePain,
            moodMask = if (deleted) 0 else moodMask,
            symptomMask = if (deleted) 0 else symptomMask,
            customTags = if (deleted) emptyList() else safeTags,
            note = if (deleted) null else safeNote,
            revision = expectedRevision,
            deleted = deleted
        )

        viewModelScope.launch {
            val optimisticList = _uiState.value.dailyLogs.filterNot { it.logDate == logDate } + optimistic
            _uiState.update {
                it.copy(
                    dailyLogs = optimisticList,
                    syncLoading = true,
                    syncError = null
                )
            }
            persistOwnerCache()

            when (val res = withValidToken { token ->
                apiClient.upsertDailyLog(
                    accessToken = token,
                    logDate = logDate,
                    flow = optimistic.flow,
                    pain = optimistic.pain,
                    moodMask = optimistic.moodMask,
                    symptomMask = optimistic.symptomMask,
                    customTags = optimistic.customTags,
                    note = optimistic.note,
                    expectedRevision = expectedRevision,
                    deleted = deleted
                )
            }) {
                is ApiResult.Success -> {
                    val saved = res.data.dailyLog
                    val merged = _uiState.value.dailyLogs.filterNot { it.logDate == saved.logDate } + saved
                    _uiState.update {
                        it.copy(
                            syncLoading = false,
                            dailyLogs = merged,
                            syncVersion = maxOf(it.syncVersion, res.data.syncVersion),
                            statusBanner = if (deleted) "Daily check-in cleared" else "Daily check-in saved"
                        )
                    }
                    persistOwnerCache()
                }
                is ApiResult.DailyLogRevisionConflict -> {
                    val serverLog = res.current
                    val merged = if (serverLog != null) {
                        _uiState.value.dailyLogs.filterNot { it.logDate == serverLog.logDate } + serverLog
                    } else {
                        _uiState.value.dailyLogs
                    }
                    _uiState.update {
                        it.copy(
                            syncLoading = false,
                            dailyLogs = merged,
                            syncError = "Daily check-in changed on another device. Latest server version loaded."
                        )
                    }
                    persistOwnerCache()
                }
                is ApiResult.DeletionPending -> {
                    _uiState.update { it.copy(syncLoading = false, deletionPending = true) }
                }
                is ApiResult.NetworkError -> {
                    val msg = "Saved locally. Tap Retry when back online."
                    val retryErr = retryCoordinator.recordFailure(msg) {
                        upsertDailyLog(logDate, flow, pain, moodMask, symptomMask, customTags, note, deleted)
                    }
                    _uiState.update {
                        it.copy(
                            syncLoading = false,
                            syncError = msg,
                            retryableError = retryErr
                        )
                    }
                }
                is ApiResult.Error -> {
                    val retryErr = retryCoordinator.recordFailure(res.message) {
                        upsertDailyLog(logDate, flow, pain, moodMask, symptomMask, customTags, note, deleted)
                    }
                    _uiState.update { it.copy(syncLoading = false, syncError = res.message, retryableError = retryErr) }
                }
                else -> {
                    _uiState.update { it.copy(syncLoading = false) }
                }
            }
        }
    }

    fun quickLogToday(flowCode: Int? = null, toggleCramps: Boolean = false) {
        val todayIso = _uiState.value.today.toString()
        val existing = _uiState.value.dailyLogs.firstOrNull { it.logDate == todayIso && !it.deleted }
        val currentFlow = existing?.flow ?: 0
        val currentSymptoms = existing?.symptomMask ?: 0
        val nextFlow = if (flowCode != null) {
            if (currentFlow == flowCode) 0 else flowCode
        } else {
            currentFlow
        }
        val crampMask = com.lunara.tracker.model.SymptomBit.CRAMPS.mask
        val nextSymptoms = if (toggleCramps) currentSymptoms xor crampMask else currentSymptoms
        upsertDailyLog(
            logDate = todayIso,
            flow = nextFlow,
            pain = existing?.pain ?: 0,
            moodMask = existing?.moodMask ?: 0,
            symptomMask = nextSymptoms,
            customTags = existing?.customTags ?: emptyList(),
            note = existing?.note,
            deleted = false
        )
    }

    fun setIrregularMode(enabled: Boolean) {
        viewModelScope.launch {
            val nextPrefs = _uiState.value.appPreferences.copy(irregularMode = enabled)
            sessionStore.saveAppPreferences(nextPrefs)
            _uiState.update {
                it.copy(
                    appPreferences = nextPrefs,
                    onboarding = it.onboarding.copy(irregularMode = enabled),
                    statusBanner = if (enabled) "Irregular / PCOS mode enabled" else "Standard cycle mode enabled"
                )
            }
            persistOwnerCache()

            val cycleLen = _uiState.value.onboarding.usualCycleLength
                ?: nextPrefs.preferredCycleLength
            val tz = ZoneId.systemDefault().id
            when (val res = withValidToken { token ->
                apiClient.updateProfileSettings(
                    accessToken = token,
                    irregularMode = enabled,
                    usualCycleLength = cycleLen,
                    timeZone = tz
                )
            }) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            onboarding = res.data.onboarding,
                            syncVersion = maxOf(it.syncVersion, res.data.syncVersion)
                        )
                    }
                    persistOwnerCache()
                }
                else -> Unit
            }
        }
    }

    fun setPin(pin: String): Boolean {
        if (!AppLockManager.isValidPin(pin)) return false
        val config = AppLockManager.createPinConfig(pin)
        appLockConfig = config
        viewModelScope.launch {
            sessionStore.saveAppLockConfig(config)
            val nextPrefs = _uiState.value.appPreferences.copy(appLockEnabled = true)
            sessionStore.saveAppPreferences(nextPrefs)
            _uiState.update {
                it.copy(
                    appPreferences = nextPrefs,
                    hasPinConfigured = true,
                    isAppLocked = false,
                    statusBanner = "App lock PIN saved"
                )
            }
        }
        return true
    }

    fun verifyPin(pin: String): Boolean {
        val ok = AppLockManager.verifyPin(pin, appLockConfig)
        if (ok) {
            _uiState.update { it.copy(isAppLocked = false) }
        }
        return ok
    }

    fun unlockWithBiometrics() {
        _uiState.update { it.copy(isAppLocked = false) }
    }

    fun lockIfEnabled() {
        val state = _uiState.value
        if (state.authStep == AuthStep.AUTHENTICATED && state.appPreferences.appLockEnabled && state.hasPinConfigured) {
            _uiState.update { it.copy(isAppLocked = true) }
        }
    }

    fun setAppLockEnabled(enabled: Boolean) {
        viewModelScope.launch {
            if (enabled && !appLockConfig.isConfigured) {
                return@launch
            }
            val nextPrefs = _uiState.value.appPreferences.copy(
                appLockEnabled = enabled,
                biometricsEnabled = if (enabled) _uiState.value.appPreferences.biometricsEnabled else false
            )
            sessionStore.saveAppPreferences(nextPrefs)
            _uiState.update {
                it.copy(
                    appPreferences = nextPrefs,
                    isAppLocked = false,
                    statusBanner = if (enabled) "App lock enabled" else "App lock disabled"
                )
            }
        }
    }

    fun setBiometricsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            val nextPrefs = _uiState.value.appPreferences.copy(biometricsEnabled = enabled)
            sessionStore.saveAppPreferences(nextPrefs)
            _uiState.update {
                it.copy(
                    appPreferences = nextPrefs,
                    statusBanner = if (enabled) "Biometric unlock enabled" else "Biometric unlock disabled"
                )
            }
        }
    }

    fun clearPin() {
        appLockConfig = AppLockConfig()
        viewModelScope.launch {
            sessionStore.clearAppLockConfig()
            val nextPrefs = _uiState.value.appPreferences.copy(
                appLockEnabled = false,
                biometricsEnabled = false
            )
            sessionStore.saveAppPreferences(nextPrefs)
            _uiState.update {
                it.copy(
                    appPreferences = nextPrefs,
                    hasPinConfigured = false,
                    isAppLocked = false,
                    statusBanner = "App lock PIN removed"
                )
            }
        }
    }

    fun toggleCareCategoryHidden(category: String, hidden: Boolean) {
        val current = _uiState.value.carePreferences.hiddenCategories.toMutableSet()
        if (hidden) current.add(category) else current.remove(category)
        val nextList = current.sorted()

        viewModelScope.launch {
            _uiState.update { it.copy(syncLoading = true, syncError = null) }
            when (val res = withValidToken { apiClient.updateCarePreferences(it, nextList) }) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            syncLoading = false,
                            carePreferences = res.data,
                            statusBanner = "Care preferences updated"
                        )
                    }
                    persistOwnerCache()
                }
                is ApiResult.NetworkError -> _uiState.update { it.copy(syncLoading = false, syncError = res.message) }
                is ApiResult.Error -> _uiState.update { it.copy(syncLoading = false, syncError = res.message) }
                else -> _uiState.update { it.copy(syncLoading = false) }
            }
        }
    }

    fun createShare(showWindow: Boolean, showCare: Boolean, supportRequest: String?) {
        viewModelScope.launch {
            _uiState.update { it.copy(syncLoading = true, syncError = null) }
            when (val res = withValidToken {
                apiClient.createShare(it, showWindow, showCare, supportRequest)
            }) {
                is ApiResult.Success -> {
                    val created = res.data
                    _uiState.update {
                        it.copy(
                            syncLoading = false,
                            shares = listOf(created.share) + it.shares.filterNot { s -> s.id == created.share.id },
                            lastCreatedInviteToken = created.inviteToken,
                            lastCreatedShareId = created.share.id,
                            statusBanner = "Invite created"
                        )
                    }
                }
                is ApiResult.RateLimited -> {
                    val msg = "Too many invites. Wait a moment and try again."
                    val retryErr = retryCoordinator.recordFailure(msg) { createShare(showWindow, showCare, supportRequest) }
                    _uiState.update { it.copy(syncLoading = false, syncError = msg, retryableError = retryErr) }
                }
                is ApiResult.NetworkError -> {
                    val retryErr = retryCoordinator.recordFailure(res.message) { createShare(showWindow, showCare, supportRequest) }
                    _uiState.update { it.copy(syncLoading = false, syncError = res.message, retryableError = retryErr) }
                }
                is ApiResult.Error -> {
                    val msg = "Could not create invite. Please try again."
                    val retryErr = retryCoordinator.recordFailure(msg) { createShare(showWindow, showCare, supportRequest) }
                    _uiState.update { it.copy(syncLoading = false, syncError = msg, retryableError = retryErr) }
                }
                else -> {
                    val msg = "Could not create invite. Please try again."
                    val retryErr = retryCoordinator.recordFailure(msg) { createShare(showWindow, showCare, supportRequest) }
                    _uiState.update { it.copy(syncLoading = false, syncError = msg, retryableError = retryErr) }
                }
            }
        }
    }

    fun updateShare(shareId: String, showWindow: Boolean, showCare: Boolean, supportRequest: String?) {
        val previousShares = _uiState.value.shares
        val optimisticShares = previousShares.map { s ->
            if (s.id == shareId) {
                s.copy(showWindow = showWindow, showCare = showCare, supportRequest = supportRequest)
            } else {
                s
            }
        }
        viewModelScope.launch {
            _uiState.update { it.copy(shares = optimisticShares, syncError = null) }
            when (val res = withValidToken {
                apiClient.updateShare(it, shareId, showWindow, showCare, supportRequest)
            }) {
                is ApiResult.Success -> {
                    val updated = res.data
                    _uiState.update {
                        it.copy(
                            syncLoading = false,
                            shares = it.shares.map { s -> if (s.id == updated.id) updated else s },
                            statusBanner = "Sharing updated"
                        )
                    }
                    persistOwnerCache()
                }
                is ApiResult.NetworkError -> {
                    val retryErr = retryCoordinator.recordFailure(res.message) { updateShare(shareId, showWindow, showCare, supportRequest) }
                    _uiState.update { it.copy(syncLoading = false, shares = previousShares, syncError = res.message, retryableError = retryErr) }
                }
                is ApiResult.Error -> {
                    val msg = "Could not update sharing. Please try again."
                    val retryErr = retryCoordinator.recordFailure(msg) { updateShare(shareId, showWindow, showCare, supportRequest) }
                    _uiState.update { it.copy(syncLoading = false, shares = previousShares, syncError = msg, retryableError = retryErr) }
                }
                else -> _uiState.update { it.copy(syncLoading = false, shares = previousShares) }
            }
        }
    }

    fun revokeShare(shareId: String) {
        val wasPending = _uiState.value.shares.firstOrNull { it.id == shareId }?.isPending == true
        viewModelScope.launch {
            _uiState.update { it.copy(syncLoading = true, revokingShareId = shareId, syncError = null) }
            when (val res = withValidToken { apiClient.revokeShare(it, shareId) }) {
                is ApiResult.Success, is ApiResult.NotFound -> {
                    _uiState.update {
                        it.copy(
                            syncLoading = false,
                            revokingShareId = null,
                            shares = it.shares.filterNot { s -> s.id == shareId },
                            lastCreatedInviteToken = if (it.lastCreatedShareId == shareId) null else it.lastCreatedInviteToken,
                            lastCreatedShareId = if (it.lastCreatedShareId == shareId) null else it.lastCreatedShareId,
                            statusBanner = if (wasPending) "Invite cancelled" else "Sharing stopped"
                        )
                    }
                    persistOwnerCache()
                }
                is ApiResult.NetworkError -> {
                    val retryErr = retryCoordinator.recordFailure(res.message) { revokeShare(shareId) }
                    _uiState.update {
                        it.copy(syncLoading = false, revokingShareId = null, syncError = res.message, retryableError = retryErr)
                    }
                }
                is ApiResult.Error -> {
                    val msg = if (wasPending) "Could not cancel invite. Please try again." else "Could not stop sharing. Please try again."
                    val retryErr = retryCoordinator.recordFailure(msg) { revokeShare(shareId) }
                    _uiState.update {
                        it.copy(
                            syncLoading = false,
                            revokingShareId = null,
                            syncError = msg,
                            retryableError = retryErr
                        )
                    }
                }
                else -> {
                    val msg = if (wasPending) "Could not cancel invite. Please try again." else "Could not stop sharing. Please try again."
                    val retryErr = retryCoordinator.recordFailure(msg) { revokeShare(shareId) }
                    _uiState.update {
                        it.copy(
                            syncLoading = false,
                            revokingShareId = null,
                            syncError = msg,
                            retryableError = retryErr
                        )
                    }
                }
            }
        }
    }

    fun clearDisplayedInviteToken() {
        _uiState.update { it.copy(lastCreatedInviteToken = null, lastCreatedShareId = null) }
    }

    fun redeemInviteToken(rawInput: String) {
        val token = extractTokenFromText(rawInput)
        if (token.length < 16) {
            _uiState.update { it.copy(partnerError = "That invite code looks wrong. Check it and try again.") }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(partnerLoading = true, partnerError = null, pendingInviteToken = null) }
            when (val res = withValidToken { apiClient.redeemShare(it, token) }) {
                is ApiResult.Success -> {
                    val shareId = res.data.id
                    _uiState.update { it.copy(activePartnerShareId = shareId) }
                    refreshPartnerView(shareId)
                }
                is ApiResult.NotFound -> {
                    _uiState.update {
                        it.copy(
                            partnerLoading = false,
                            partnerError = "This invite expired or was already used. Ask for a new one."
                        )
                    }
                }
                is ApiResult.Conflict -> {
                    _uiState.update { it.copy(partnerLoading = false, partnerError = res.message) }
                }
                is ApiResult.RateLimited -> {
                    _uiState.update { it.copy(partnerLoading = false, partnerError = "Too many tries. Wait a moment and try again.") }
                }
                is ApiResult.NetworkError -> {
                    val retryErr = retryCoordinator.recordFailure(res.message) { redeemInviteToken(rawInput) }
                    _uiState.update { it.copy(partnerLoading = false, partnerError = res.message, retryableError = retryErr) }
                }
                is ApiResult.Error -> {
                    val retryErr = retryCoordinator.recordFailure(res.message) { redeemInviteToken(rawInput) }
                    _uiState.update { it.copy(partnerLoading = false, partnerError = res.message, retryableError = retryErr) }
                }
                else -> {
                    val msg = "Could not accept invite. Please try again."
                    val retryErr = retryCoordinator.recordFailure(msg) { redeemInviteToken(rawInput) }
                    _uiState.update { it.copy(partnerLoading = false, partnerError = msg, retryableError = retryErr) }
                }
            }
        }
    }

    fun refreshPartnerView(overrideShareId: String? = null) {
        val shareId = overrideShareId ?: _uiState.value.activePartnerShareId ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(partnerLoading = true, partnerError = null) }
            val viewRes = withValidToken { apiClient.getSharedView(it, shareId) }
            if (viewRes is ApiResult.NotFound) {
                // Revoked or unavailable: clear immediately from memory.
                _uiState.update {
                    it.copy(
                        partnerLoading = false,
                        activePartnerShareId = null,
                        partnerSharedView = null,
                        partnerSharedCare = null,
                        partnerError = "Your partner stopped sharing."
                    )
                }
                return@launch
            }
            if (viewRes is ApiResult.NetworkError) {
                // Offline clears partner view per privacy spec.
                val msg = "You are offline. Connect to refresh."
                val retryErr = retryCoordinator.recordFailure(msg) { refreshPartnerView(overrideShareId) }
                _uiState.update {
                    it.copy(
                        partnerLoading = false,
                        partnerSharedView = null,
                        partnerSharedCare = null,
                        partnerError = msg,
                        retryableError = retryErr
                    )
                }
                return@launch
            }
            if (viewRes !is ApiResult.Success) {
                val msg = (viewRes as? ApiResult.Error)?.message ?: "Could not load partner view. Please try again."
                val retryErr = retryCoordinator.recordFailure(msg) { refreshPartnerView(overrideShareId) }
                _uiState.update {
                    it.copy(
                        partnerLoading = false,
                        partnerSharedView = null,
                        partnerSharedCare = null,
                        partnerError = msg,
                        retryableError = retryErr
                    )
                }
                return@launch
            }

            val careRes = withValidToken { apiClient.getSharedCare(it, shareId) }
            val care = when (careRes) {
                is ApiResult.Success -> careRes.data
                is ApiResult.NotFound -> {
                    _uiState.update {
                        it.copy(
                            partnerLoading = false,
                            activePartnerShareId = null,
                            partnerSharedView = null,
                            partnerSharedCare = null,
                            partnerError = "Your partner stopped sharing."
                        )
                    }
                    return@launch
                }
                else -> SharedCare(active = false, products = emptyList())
            }

            _uiState.update {
                it.copy(
                    partnerLoading = false,
                    activePartnerShareId = shareId,
                    partnerSharedView = viewRes.data,
                    partnerSharedCare = care,
                    partnerError = null
                )
            }
        }
    }

    fun leavePartnerShare() {
        val shareId = _uiState.value.activePartnerShareId ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(partnerLoading = true, partnerError = null) }
            withValidToken { apiClient.revokeShare(it, shareId) }
            _uiState.update {
                it.copy(
                    partnerLoading = false,
                    activePartnerShareId = null,
                    partnerSharedView = null,
                    partnerSharedCare = null,
                    statusBanner = "Left partner share"
                )
            }
        }
    }

    fun createExport() {
        viewModelScope.launch {
            _uiState.update { it.copy(exportLoading = true, syncError = null) }
            when (val res = withValidToken { apiClient.createExport(it) }) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            exportLoading = false,
                            lastExport = res.data,
                            statusBanner = "Private 24-hour export created"
                        )
                    }
                }
                is ApiResult.DeletionPending -> _uiState.update { it.copy(exportLoading = false, deletionPending = true) }
                is ApiResult.NetworkError -> _uiState.update { it.copy(exportLoading = false, syncError = res.message) }
                is ApiResult.Error -> _uiState.update { it.copy(exportLoading = false, syncError = res.message) }
                else -> _uiState.update { it.copy(exportLoading = false) }
            }
        }
    }

    fun deleteAccount() {
        viewModelScope.launch {
            _uiState.update { it.copy(syncLoading = true, syncError = null, requiresReauthForDeletion = false) }
            when (val res = withValidToken { apiClient.deleteAccount(it) }) {
                is ApiResult.Success -> {
                    if (res.data == AccountDeleteStatus.DELETED) {
                        forceSignOut("Your account and synced data were deleted.")
                    } else {
                        _uiState.update {
                            it.copy(
                                syncLoading = false,
                                deletionPending = true,
                                statusBanner = "Account deletion is in progress."
                            )
                        }
                    }
                }
                is ApiResult.Unauthorized -> {
                    if (res.code == "REAUTHENTICATION_REQUIRED") {
                        _uiState.update {
                            it.copy(
                                syncLoading = false,
                                requiresReauthForDeletion = true,
                                syncError = "Sign in with a fresh email code before deleting your account."
                            )
                        }
                    } else {
                        _uiState.update { it.copy(syncLoading = false, syncError = res.message) }
                    }
                }
                is ApiResult.NetworkError -> _uiState.update { it.copy(syncLoading = false, syncError = res.message) }
                is ApiResult.Error -> _uiState.update { it.copy(syncLoading = false, syncError = res.message) }
                else -> _uiState.update { it.copy(syncLoading = false) }
            }
        }
    }

    fun saveProfile(profile: UserProfile) = saveProfile(profile, "Cosmic profile saved")

    private fun saveProfile(profile: UserProfile, banner: String?) {
        viewModelScope.launch {
            val cleaned = profile.copy(
                name = profile.name.trim(),
                birthdayIso = profile.birthdayIso.trim(),
                birthLocation = profile.birthLocation.trim(),
                email = profile.email.trim()
            )
            sessionStore.saveUserProfile(cleaned)
            val currentPrefs = _uiState.value.appPreferences
            val updatedPrefs = if (cleaned.language != currentPrefs.language) {
                currentPrefs.copy(language = cleaned.language).also {
                    sessionStore.saveAppPreferences(it)
                }
            } else {
                currentPrefs
            }
            val reading = CosmicEngine.readingFor(cleaned, _uiState.value.today)
            _uiState.update {
                it.copy(
                    userProfile = cleaned,
                    appPreferences = updatedPrefs,
                    cosmicReading = reading,
                    statusBanner = banner ?: it.statusBanner
                )
            }
            refreshHoroscope()
        }
    }

    fun updatePreferences(preferences: AppPreferences) {
        viewModelScope.launch {
            val clamped = preferences.copy(
                preferredCycleLength = preferences.preferredCycleLength.coerceIn(15, 90),
                periodDurationDays = preferences.periodDurationDays.coerceIn(1, 14)
            )
            sessionStore.saveAppPreferences(clamped)
            val currentProfile = _uiState.value.userProfile
            val updatedProfile = if (clamped.language != currentProfile.language) {
                currentProfile.copy(language = clamped.language).also {
                    sessionStore.saveUserProfile(it)
                }
            } else {
                currentProfile
            }
            val reading = CosmicEngine.readingFor(updatedProfile, _uiState.value.today, currentLiveText())
            _uiState.update {
                it.copy(
                    appPreferences = clamped,
                    userProfile = updatedProfile,
                    cosmicReading = reading,
                    lumiShareCycleContext = clamped.lumiShareCycleData,
                    statusBanner = "Preferences updated"
                )
            }
            syncNotifications()
        }
    }

    fun refreshWellness() {
        viewModelScope.launch {
            val res = withValidToken { token -> apiClient.getWellness(token) }
            if (res is ApiResult.Success && res.data.tips.isNotEmpty()) {
                _uiState.update { it.copy(wellnessFeed = res.data) }
            }
        }
    }

    fun submitFeedback(
        category: String,
        message: String,
        screenName: String?,
        name: String?,
        email: String?,
        screenshotJpegBytes: ByteArray?,
        onSuccess: () -> Unit
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(feedbackSubmitting = true, feedbackError = null) }
            val sent = withContext(Dispatchers.IO) {
                LunaraErrorReporter.submitUserFeedback(
                    category = category,
                    comments = message,
                    screenName = screenName,
                    name = name,
                    email = email,
                    screenshotJpegBytes = screenshotJpegBytes
                )
            }
            if (sent) {
                _uiState.update {
                    it.copy(
                        feedbackSubmitting = false,
                        feedbackError = null,
                        statusBanner = "Thank you — feedback received!"
                    )
                }
                onSuccess()
            } else {
                _uiState.update {
                    it.copy(
                        feedbackSubmitting = false,
                        feedbackError = "Could not send feedback right now."
                    )
                }
            }
        }
    }

    fun clearFeedbackError() {
        _uiState.update { it.copy(feedbackError = null) }
    }

    fun sendLumiMessage(rawText: String) {
        val text = rawText.trim()
        if (text.isEmpty() || _uiState.value.lumiLoading) return
        val userMsg = LumiChatMessage(
            id = UUID.randomUUID().toString(),
            role = "user",
            content = text,
            createdAt = Instant.now().toString()
        )
        lastLumiUserPrompt = text
        _uiState.update {
            it.copy(
                lumiMessages = it.lumiMessages + userMsg,
                lumiLoading = true,
                lumiError = null
            )
        }
        dispatchLumiRequest(text)
    }

    fun retryLastLumiMessage() {
        if (_uiState.value.lumiLoading) return
        val prompt = lastLumiUserPrompt
            ?: _uiState.value.lumiMessages.lastOrNull { it.role == "user" }?.content
            ?: return
        _uiState.update { it.copy(lumiLoading = true, lumiError = null) }
        dispatchLumiRequest(prompt)
    }

    fun startNewLumiChat() {
        lastLumiUserPrompt = null
        _uiState.update {
            it.copy(
                lumiMessages = emptyList(),
                lumiSessionId = null,
                lumiLoading = false,
                lumiError = null
            )
        }
    }

    fun toggleLumiCycleContext(enabled: Boolean) {
        val nextPrefs = _uiState.value.appPreferences.copy(lumiShareCycleData = enabled)
        _uiState.update {
            it.copy(
                appPreferences = nextPrefs,
                lumiShareCycleContext = enabled
            )
        }
        viewModelScope.launch {
            sessionStore.saveAppPreferences(nextPrefs)
        }
    }

    fun openLumiWithDelayedPeriodPrompt() {
        val state = _uiState.value
        if (state.lumiMessages.isNotEmpty() || state.lumiLoading) return
        val days = state.lumiDelayedPeriodDays
        val prompt = if (days != null) {
            val unit = if (days == 1) "day" else "days"
            "My period is $days $unit past my expected date. What are common reasons a period can be late, and when should I check in with a doctor?"
        } else {
            "My period hasn't started yet. What are common reasons a period can be late?"
        }
        sendLumiMessage(prompt)
    }

    private fun dispatchLumiRequest(prompt: String) {
        viewModelScope.launch {
            val state = _uiState.value
            val shareCycleData = state.appPreferences.lumiShareCycleData
            val cycleContext = if (shareCycleData) {
                buildLumiCycleContext(state)
            } else {
                null
            }
            val res = withValidToken { token ->
                apiClient.sendChatMessage(
                    accessToken = token,
                    message = prompt,
                    sessionId = state.lumiSessionId,
                    includeAccountContext = shareCycleData,
                    cycleContext = cycleContext
                )
            }
            when (res) {
                is ApiResult.Success -> {
                    val replyMsg = LumiChatMessage(
                        id = UUID.randomUUID().toString(),
                        role = "assistant",
                        content = res.data.reply,
                        createdAt = Instant.now().toString(),
                        isSafetyAlert = res.data.safetyAlert
                    )
                    _uiState.update {
                        it.copy(
                            lumiSessionId = res.data.sessionId,
                            lumiMessages = it.lumiMessages + replyMsg,
                            lumiLoading = false,
                            lumiError = null
                        )
                    }
                }
                is ApiResult.RateLimited -> {
                    _uiState.update { it.copy(lumiLoading = false, lumiError = res.message) }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update { it.copy(lumiLoading = false, lumiError = res.message) }
                }
                is ApiResult.Error -> {
                    _uiState.update { it.copy(lumiLoading = false, lumiError = res.message) }
                }
                else -> {
                    _uiState.update {
                        it.copy(lumiLoading = false, lumiError = "Could not reach Lumi right now.")
                    }
                }
            }
        }
    }

    private fun buildLumiCycleContext(state: TrackerUiState): LumiCycleContext {
        val usualLength = state.onboarding.usualCycleLength ?: state.appPreferences.preferredCycleLength
        val phase = CycleForecastEngine.phaseForDate(
            date = state.today,
            periods = state.activePeriods,
            forecast = state.forecast,
            usualCycleLength = usualLength,
            periodDurationDays = state.appPreferences.periodDurationDays
        )
        val latestStart = state.activePeriods
            .mapNotNull { runCatching { LocalDate.parse(it.startsOn) }.getOrNull() }
            .filter { !it.isAfter(state.today) }
            .maxOrNull()
        val cycleDay = latestStart?.let {
            ChronoUnit.DAYS.between(it, state.today).toInt() + 1
        }?.takeIf { it >= 1 }
        return LumiCycleContext(
            phase = phase.name.lowercase(),
            cycleDay = cycleDay,
            delayedDays = state.lumiDelayedPeriodDays,
            usualCycleLength = usualLength,
            irregularMode = state.effectiveIrregularMode,
            personalType = state.userProfile.personalTypeTitle.takeIf { it.isNotBlank() },
            zodiacSign = state.cosmicReading.zodiac?.name?.lowercase()
                ?.replaceFirstChar { it.uppercase() }
                ?: state.cosmicReading.zodiacLabel.takeIf { it.isNotBlank() }
        )
    }

    private fun syncNotifications() {
        val state = _uiState.value
        LunaraNotificationScheduler.syncSchedules(
            context = getApplication(),
            enabled = state.appPreferences.notificationsEnabled,
            reminderEnabled = state.appPreferences.periodReminderEnabled,
            hourOfDay = state.appPreferences.dailyGreetingHour,
            predictedStartIso = state.forecast.predictedStartOn,
            irregularMode = state.effectiveIrregularMode
        )
        AppIconManager.scheduleIconSync(
            isPeriodActive = state.openPeriod != null
        )
    }

    fun applyPendingLauncherIcon() {
        AppIconManager.applyPendingIconIfNeeded(getApplication())
    }

    fun dismissBanner() {
        retryCoordinator.clear()
        _uiState.update {
            it.copy(
                statusBanner = null,
                syncError = null,
                partnerError = null,
                retryableError = null,
                conflictNotice = null
            )
        }
    }

    fun retryLastFailedAction() {
        val state = _uiState.value
        val busy = state.syncLoading || state.isRefreshing || state.partnerLoading
        if (retryCoordinator.retry(isBusy = busy)) {
            _uiState.update { it.copy(retryableError = null, syncError = null, partnerError = null) }
        }
    }

    fun dismissRetryError() {
        retryCoordinator.clear()
        _uiState.update { it.copy(retryableError = null) }
    }

    fun reportAuthUiError(message: String) {
        _uiState.update { it.copy(authLoading = false, authError = message) }
    }

    private suspend fun persistOwnerCache() {
        val state = _uiState.value
        val userId = state.session?.userId ?: return
        sessionStore.saveOwnerCache(
            OwnerCacheState(
                userId = userId,
                syncVersion = state.syncVersion,
                onboarding = state.onboarding,
                periods = state.periods,
                dailyLogs = state.dailyLogs,
                forecast = state.forecast,
                carePreferences = state.carePreferences
            )
        )
        syncNotifications()
    }

    companion object {
        fun extractInviteToken(uri: Uri): String? {
            uri.getQueryParameter("token")?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
            val segments = uri.pathSegments
            val inviteIndex = segments.indexOf("invite")
            if (inviteIndex >= 0 && inviteIndex + 1 < segments.size) {
                return segments[inviteIndex + 1].trim().takeIf { it.isNotEmpty() }
            }
            return null
        }

        fun extractTokenFromText(raw: String): String {
            val trimmed = raw.trim()
            val uriMatch = Regex("""(?:https?|lunara)://\S+""").find(trimmed)?.value
            if (uriMatch != null) {
                val parsed = runCatching { Uri.parse(uriMatch) }.getOrNull()
                if (parsed != null) {
                    extractInviteToken(parsed)?.let { return it }
                }
            }
            return trimmed
        }
    }
}
