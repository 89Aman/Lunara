package com.lunara.tracker.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.lunara.tracker.BuildConfig
import com.lunara.tracker.R
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import kotlin.math.absoluteValue
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.ui.input.pointer.pointerInput
import com.lunara.tracker.ui.components.LunaraMascot
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material.icons.outlined.WbTwilight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.sp
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lunara.tracker.model.PeriodRecord
import com.lunara.tracker.ui.components.LunaraRoundLogo
import com.lunara.tracker.ui.components.PeriodEditSheet
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.lunara.tracker.data.AppLockManager
import com.lunara.tracker.data.AppUpdateInfo
import com.lunara.tracker.data.AppUpdateManager
import com.lunara.tracker.data.InstallLaunchResult
import com.lunara.tracker.domain.CycleForecastEngine
import com.lunara.tracker.domain.CycleInsightsEngine
import com.lunara.tracker.domain.DoctorReportPdfGenerator
import com.lunara.tracker.ui.components.AppUpdateDialog
import com.lunara.tracker.ui.components.CapturedScreenshot
import com.lunara.tracker.ui.components.CycleVisualStage
import com.lunara.tracker.ui.components.DailyCheckInSheet
import com.lunara.tracker.ui.components.FeedbackSheet
import com.lunara.tracker.ui.components.InAppBrowserSheet
import com.lunara.tracker.ui.components.InsightsSheet
import com.lunara.tracker.ui.components.LaunchChimePlayer
import com.lunara.tracker.ui.components.LegalDocsSheet
import com.lunara.tracker.ui.components.ShakeToFeedbackEffect
import com.lunara.tracker.ui.components.captureActivityScreenshot
import com.lunara.tracker.ui.components.findActivity
import com.lunara.tracker.ui.components.SettingsSheet
import com.lunara.tracker.ui.screens.AppLockScreen
import com.lunara.tracker.ui.screens.AuthScreen
import com.lunara.tracker.ui.screens.CalendarScreen
import com.lunara.tracker.ui.screens.CosmosScreen
import com.lunara.tracker.ui.screens.LumiScreen
import com.lunara.tracker.ui.screens.OnboardingScreen
import com.lunara.tracker.ui.screens.PartnerScreen
import com.lunara.tracker.ui.screens.TodayScreen
import com.lunara.tracker.ui.theme.LunaraColors
import com.lunara.tracker.ui.theme.LunaraMotion
import com.lunara.tracker.ui.theme.rememberLunaraLayout
import com.lunara.tracker.viewmodel.AuthStep
import com.lunara.tracker.viewmodel.TrackerViewModel
import java.time.LocalDate

private enum class LunaraTab(val label: String, val icon: ImageVector) {
    TODAY("Today", Icons.Outlined.WbTwilight),
    CALENDAR("Calendar", Icons.Outlined.CalendarMonth),
    SHARING("Sharing", Icons.Outlined.FavoriteBorder),
    COSMOS("Cosmos", Icons.Outlined.AutoAwesome)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LunaraApp(
    viewModel: TrackerViewModel
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var activeTab by rememberSaveable { mutableStateOf(LunaraTab.TODAY) }
    var editingPeriod by remember { mutableStateOf<PeriodRecord?>(null) }
    var creatingPeriodDateIso by rememberSaveable { mutableStateOf<String?>(null) }
    var checkInDateIso by rememberSaveable { mutableStateOf<String?>(null) }
    var showInsights by rememberSaveable { mutableStateOf(false) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showLegalDocs by rememberSaveable { mutableStateOf(false) }
    var showLumiSheet by rememberSaveable { mutableStateOf(false) }
    var showSplash by rememberSaveable { mutableStateOf(true) }
    var showFeedbackSheet by rememberSaveable { mutableStateOf(false) }
    var feedbackScreenshot by remember { mutableStateOf<CapturedScreenshot?>(null) }
    var biometricError by remember { mutableStateOf<String?>(null) }
    var suppressNextAutoLock by remember { mutableStateOf(false) }
    var browserTitle by rememberSaveable { mutableStateOf<String?>(null) }
    var browserUrl by rememberSaveable { mutableStateOf<String?>(null) }
    var availableUpdate by remember { mutableStateOf<AppUpdateInfo?>(null) }
    var checkingForUpdates by remember { mutableStateOf(false) }
    var downloadingUpdate by remember { mutableStateOf(false) }
    var updateProgress by remember { mutableStateOf(0f) }
    var updateStatusMessage by remember { mutableStateOf<String?>(null) }
    var downloadedApkFile by remember { mutableStateOf<java.io.File?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val todayListState = rememberLazyListState()
    val calendarListState = rememberLazyListState()
    val biometricsAvailable = remember(context) { AppLockManager.canUseBiometrics(context) }

    val exportDoctorPdf: () -> Unit = {
        val report = CycleInsightsEngine.compute(
            periods = uiState.periods,
            dailyLogs = uiState.dailyLogs,
            forecast = uiState.forecast,
            usualCycleLength = uiState.onboarding.usualCycleLength ?: uiState.appPreferences.preferredCycleLength,
            periodDurationDays = uiState.appPreferences.periodDurationDays,
            today = uiState.today,
            windowMonths = 12
        )
        runCatching {
            val pdfFile = DoctorReportPdfGenerator.generateOnePagePdf(
                context = context,
                report = report,
                irregularMode = uiState.effectiveIrregularMode
            )
            val shareIntent = DoctorReportPdfGenerator.createShareIntent(context, pdfFile)
            suppressNextAutoLock = true
            context.startActivity(Intent.createChooser(shareIntent, "Share Doctor Visit Summary"))
        }.onFailure {
            coroutineScope.launch {
                snackbarHostState.showSnackbar("Could not generate PDF right now.")
            }
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> }

    LaunchedEffect(Unit) {
        if (uiState.appPreferences.launchChimeEnabled) {
            coroutineScope.launch { LaunchChimePlayer.playWarmLaunchChime(context) }
        }
        coroutineScope.launch {
            AppUpdateManager.checkForUpdate().onSuccess { info ->
                if (info != null) {
                    availableUpdate = info
                }
            }
        }
        delay(LunaraMotion.SplashHoldMs)
        showSplash = false
    }

    LaunchedEffect(uiState.authStep, uiState.appPreferences.notificationsEnabled) {
        if (uiState.authStep == AuthStep.AUTHENTICATED) {
            viewModel.refreshWellness()
            if (uiState.appPreferences.notificationsEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
        }
    }

    ShakeToFeedbackEffect(
        enabled = uiState.authStep == AuthStep.AUTHENTICATED &&
            !uiState.isAppLocked &&
            uiState.appPreferences.shakeToFeedbackEnabled &&
            !showFeedbackSheet,
        onShakeDetected = {
            val activity = context.findActivity()
            if (activity != null) {
                captureActivityScreenshot(activity) { shot ->
                    feedbackScreenshot = shot
                    viewModel.clearFeedbackError()
                    showFeedbackSheet = true
                }
            } else {
                feedbackScreenshot = null
                viewModel.clearFeedbackError()
                showFeedbackSheet = true
            }
        }
    )

    // Refresh partner view on foreground (and never persist partner data); enforce app lock on background.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                viewModel.applyPendingLauncherIcon()
                if (suppressNextAutoLock) {
                    suppressNextAutoLock = false
                } else {
                    viewModel.lockIfEnabled()
                }
            } else if (event == Lifecycle.Event.ON_RESUME && uiState.authStep == AuthStep.AUTHENTICATED) {
                if (uiState.activePartnerShareId != null) {
                    viewModel.refreshPartnerView()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Switch to Sharing tab automatically when an invite link is redeemed.
    LaunchedEffect(uiState.activePartnerShareId) {
        if (uiState.activePartnerShareId != null) {
            activeTab = LunaraTab.SHARING
        }
    }

    LaunchedEffect(uiState.statusBanner) {
        val banner = uiState.statusBanner ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(banner)
        viewModel.dismissBanner()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        when {
            // Mandatory authentication gate: no guest mode.
            uiState.authStep != AuthStep.AUTHENTICATED -> {
                AuthScreen(
                    authStep = uiState.authStep,
                    loading = uiState.authLoading,
                    errorMessage = uiState.authError,
                    hasPendingInvite = uiState.pendingInviteToken != null,
                    onGoogleSignIn = {
                        coroutineScope.launch {
                            val activity = context.findActivity()
                            if (activity == null) {
                                viewModel.reportAuthUiError("Unable to start Google sign-in from this screen.")
                                return@launch
                            }
                            val webClientId = BuildConfig.FIREBASE_WEB_CLIENT_ID.ifBlank {
                                context.getString(R.string.default_web_client_id)
                            }
                            if (webClientId.isBlank()) {
                                viewModel.reportAuthUiError("Sign-in is not configured in this build. Please update the app.")
                                return@launch
                            }
                            val signInWithGoogleOption = GetSignInWithGoogleOption.Builder(webClientId)
                                .build()
                            val request = GetCredentialRequest.Builder()
                                .addCredentialOption(signInWithGoogleOption)
                                .build()
                            val credentialManager = CredentialManager.create(activity)
                            runCatching {
                                credentialManager.getCredential(activity, request)
                            }.onSuccess { result ->
                                val credential = result.credential
                                if (credential is CustomCredential &&
                                    credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
                                ) {
                                    val googleCred = GoogleIdTokenCredential.createFrom(credential.data)
                                    viewModel.signInWithGoogleIdToken(googleCred.idToken)
                                } else {
                                    viewModel.signInWithGoogleFallback(activity)
                                }
                            }.onFailure { error ->
                                when (error) {
                                    is GetCredentialCancellationException -> Unit
                                    is GetCredentialException -> viewModel.signInWithGoogleFallback(activity)
                                    else -> viewModel.reportAuthUiError(
                                        error.message ?: "Google sign-in failed. Please try again."
                                    )
                                }
                            }
                        }
                    }
                )
            }

            uiState.deletionPending -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(LunaraColors.MoonCream)
                        .padding(28.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Account deletion in progress",
                        style = MaterialTheme.typography.headlineMedium,
                        color = LunaraColors.IndigoDeep
                    )
                    Text(
                        text = "Reads and writes are blocked while your records, exports, and account are purged.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = LunaraColors.InkSecondary,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                    Button(
                        onClick = viewModel::signOut,
                        colors = ButtonDefaults.buttonColors(containerColor = LunaraColors.IndigoNight)
                    ) {
                        Text("Sign Out")
                    }
                }
            }

            !uiState.onboardingLoaded && uiState.syncLoading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(LunaraColors.MoonCream),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = LunaraColors.IndigoNight)
                }
            }

            // Single-screen post-auth onboarding for new owners (skipped if already viewing a redeemed partner invite).
            uiState.onboardingLoaded && !uiState.onboarding.completed && uiState.activePartnerShareId == null -> {
                OnboardingScreen(
                    submitting = uiState.onboardingSubmitting,
                    errorMessage = uiState.onboardingError,
                    onCompleteOwner = viewModel::completeOnboardingOwner,
                    onCompletePartner = viewModel::completeOnboardingPartner,
                    onSignOut = viewModel::signOut,
                    initialEmail = uiState.session?.email ?: ""
                )
            }

            else -> {
                val currentPhase = remember(
                    uiState.today,
                    uiState.activePeriods,
                    uiState.forecast,
                    uiState.appPreferences.preferredCycleLength,
                    uiState.appPreferences.periodDurationDays
                ) {
                    CycleForecastEngine.phaseForDate(
                        date = uiState.today,
                        periods = uiState.activePeriods,
                        forecast = uiState.forecast,
                        usualCycleLength = uiState.appPreferences.preferredCycleLength,
                        periodDurationDays = uiState.appPreferences.periodDurationDays
                    )
                }
                val lumiCycleStage = CycleVisualStage.fromPhase(currentPhase)

                val tabStateHolder = rememberSaveableStateHolder()
                val pagerState = rememberPagerState(
                    initialPage = activeTab.ordinal,
                    pageCount = { LunaraTab.entries.size }
                )
                LaunchedEffect(pagerState.currentPage) {
                    val pageTab = LunaraTab.entries.getOrNull(pagerState.currentPage)
                    if (pageTab != null && pageTab != activeTab) {
                        activeTab = pageTab
                    }
                }
                val handleDeletePeriod: (PeriodRecord) -> Unit = remember(viewModel, snackbarHostState, coroutineScope) {
                    { period ->
                        viewModel.deletePeriod(period)
                        coroutineScope.launch {
                            val res = snackbarHostState.showSnackbar(
                                message = "Period removed",
                                actionLabel = "Undo",
                                duration = SnackbarDuration.Short
                            )
                            if (res == SnackbarResult.ActionPerformed) {
                                viewModel.restorePeriod(period)
                            }
                        }
                    }
                }
                val onPullToRefresh = remember(viewModel) {
                    { viewModel.refreshOwnerData(isPullToRefresh = true) }
                }
                val onOpenSettings = remember { { showSettings = true } }
                val onOpenInsights = remember { { showInsights = true } }
                val onOpenDailyCheckIn: (LocalDate) -> Unit = remember { { date -> checkInDateIso = date.toString() } }
                val onCreatePeriodOnDate: (LocalDate) -> Unit = remember { { date -> creatingPeriodDateIso = date.toString() } }
                val onEditPeriod: (PeriodRecord) -> Unit = remember { { editingPeriod = it } }
                val onOpenExternalUrl: (String, String) -> Unit = remember {
                    { title, url ->
                        browserTitle = title
                        browserUrl = url
                    }
                }
                val onInviteCopied = remember(viewModel) { { viewModel.clearDisplayedInviteToken() } }
                val onRefreshPartnerView = remember(viewModel) { { viewModel.refreshPartnerView() } }
                val onTalkWithLumi = remember(viewModel) {
                    {
                        showLumiSheet = true
                        viewModel.openLumiWithDelayedPeriodPrompt()
                    }
                }
                val onOpenCalendar = remember(pagerState, coroutineScope) {
                    {
                        activeTab = LunaraTab.CALENDAR
                        coroutineScope.launch {
                            pagerState.animateScrollToPage(
                                page = LunaraTab.CALENDAR.ordinal,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessMediumLow
                                )
                            )
                        }
                        Unit
                    }
                }
                Scaffold(
                    containerColor = LunaraColors.MoonCream,
                    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                    bottomBar = {
                        LunaraPillBottomBar(
                            pagerPositionProvider = { pagerState.currentPage + pagerState.currentPageOffsetFraction },
                            activeTab = activeTab,
                            lumiOpen = showLumiSheet,
                            onSelectTab = { tab ->
                                if (activeTab != tab) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    activeTab = tab
                                    coroutineScope.launch {
                                        pagerState.animateScrollToPage(
                                            page = tab.ordinal,
                                            animationSpec = spring(
                                                dampingRatio = Spring.DampingRatioNoBouncy,
                                                stiffness = Spring.StiffnessMediumLow
                                            )
                                        )
                                    }
                                }
                            }
                        )
                    }
                ) { innerPadding ->
                    val onAddPeriodToday = remember(uiState.today) {
                        { creatingPeriodDateIso = uiState.today.toString() }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        HorizontalPager(
                            state = pagerState,
                            beyondViewportPageCount = 3,
                            modifier = Modifier.fillMaxSize()
                        ) { page ->
                            val tab = LunaraTab.entries[page]
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        val pageOffset = (
                                            (pagerState.currentPage - page) +
                                                pagerState.currentPageOffsetFraction
                                            ).absoluteValue.coerceIn(0f, 1f)
                                        alpha = 1f - (pageOffset * 0.14f)
                                        val scale = 1f - (pageOffset * 0.02f)
                                        scaleX = scale
                                        scaleY = scale
                                    }
                            ) {
                            tabStateHolder.SaveableStateProvider(tab) {
                            when (tab) {
                                LunaraTab.TODAY -> TodayScreen(
                                    uiState = uiState,
                                    onLogStartToday = viewModel::logPeriodStartToday,
                                    onEndActivePeriodToday = viewModel::endActivePeriodToday,
                                    onAddPeriod = onAddPeriodToday,
                                    onEditPeriod = onEditPeriod,
                                    onDeletePeriod = handleDeletePeriod,
                                    onRefresh = onPullToRefresh,
                                    onOpenSettings = onOpenSettings,
                                    onOpenDailyCheckIn = onOpenDailyCheckIn,
                                    onQuickLogToday = viewModel::quickLogToday,
                                    onOpenInsights = onOpenInsights,
                                    onOpenCalendar = onOpenCalendar,
                                    onTalkWithLumi = onTalkWithLumi,
                                    listState = todayListState,
                                    isLoadingSkeleton = uiState.initialSyncSkeleton
                                )

                                LunaraTab.CALENDAR -> CalendarScreen(
                                    uiState = uiState,
                                    onCreatePeriodOnDate = onCreatePeriodOnDate,
                                    onEditPeriod = onEditPeriod,
                                    onDeletePeriod = handleDeletePeriod,
                                    onOpenDailyCheckIn = onOpenDailyCheckIn,
                                    onOpenInsights = onOpenInsights,
                                    onRefresh = onPullToRefresh,
                                    appPreferences = uiState.appPreferences,
                                    listState = calendarListState,
                                    isLoadingSkeleton = uiState.initialSyncSkeleton
                                )

                                LunaraTab.SHARING -> PartnerScreen(
                                    uiState = uiState,
                                    onCreateShare = viewModel::createShare,
                                    onUpdateShare = viewModel::updateShare,
                                    onRevokeShare = viewModel::revokeShare,
                                    onToggleCareCategoryHidden = viewModel::toggleCareCategoryHidden,
                                    onRedeemInvite = viewModel::redeemInviteToken,
                                    onRefreshPartnerView = onRefreshPartnerView,
                                    onRefresh = onPullToRefresh,
                                    onLeavePartnerShare = viewModel::leavePartnerShare,
                                    onInviteCopied = onInviteCopied,
                                    onDismissError = viewModel::dismissBanner,
                                    onOpenExternalUrl = onOpenExternalUrl
                                )

                                LunaraTab.COSMOS -> CosmosScreen(
                                    userProfile = uiState.userProfile,
                                    cosmicReading = uiState.cosmicReading,
                                    onSaveProfile = viewModel::saveProfile,
                                    horoscopeLoading = uiState.horoscopeLoading,
                                    isRefreshing = uiState.isRefreshing,
                                    onRefresh = onPullToRefresh,
                                    wellnessFeed = uiState.wellnessFeed,
                                    currentPhase = currentPhase,
                                    onOpenArticle = onOpenExternalUrl
                                )
                            }
                            }
                            }
                        }

                        // Unified in-app Retry banner whenever any API call fails.
                        val retryError = uiState.retryableError
                        if (retryError != null) {
                            Surface(
                                color = LunaraColors.PeriodRoseTint,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, LunaraColors.PeriodRose.copy(alpha = 0.35f)),
                                shadowElevation = 4.dp,
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 10.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.ErrorOutline,
                                        contentDescription = null,
                                        tint = LunaraColors.PeriodRose,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = retryError.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFF5B1629),
                                        modifier = Modifier.weight(1f)
                                    )
                                    Button(
                                        onClick = viewModel::retryLastFailedAction,
                                        enabled = !uiState.syncLoading && !uiState.isRefreshing && !uiState.partnerLoading,
                                        shape = RoundedCornerShape(999.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = LunaraColors.IndigoNight,
                                            contentColor = Color.White
                                        )
                                    ) {
                                        Text(
                                            text = "Retry",
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    }
                                    IconButton(
                                        onClick = viewModel::dismissRetryError,
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Close,
                                            contentDescription = "Dismiss error",
                                            tint = Color(0xFF5B1629),
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // Floating Lumi companion button over the app (tap or swipe up)
                        FloatingLumiButton(
                            cycleStage = lumiCycleStage,
                            lumiOpen = showLumiSheet,
                            onOpenLumi = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                showLumiSheet = true
                            },
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(end = 18.dp, bottom = 12.dp)
                        )
                    }
                }

                val periodToEdit = editingPeriod
                val createDate = creatingPeriodDateIso?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                if (periodToEdit != null || createDate != null) {
                    PeriodEditSheet(
                        existingPeriod = periodToEdit,
                        initialStartDate = createDate ?: uiState.today,
                        onDismiss = {
                            editingPeriod = null
                            creatingPeriodDateIso = null
                        },
                        onSave = { id, startsOn, endsOn, expectedRevision ->
                            viewModel.upsertPeriod(id, startsOn, endsOn, expectedRevision)
                            editingPeriod = null
                            creatingPeriodDateIso = null
                        },
                        onDelete = periodToEdit?.let {
                            { period ->
                                viewModel.deletePeriod(period)
                                editingPeriod = null
                            }
                        }
                    )
                }

                val checkInDate = checkInDateIso?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                if (checkInDate != null) {
                    val existingLog = uiState.activeDailyLogsByDate[checkInDate.toString()]
                    DailyCheckInSheet(
                        date = checkInDate,
                        existingLog = existingLog,
                        onDismiss = { checkInDateIso = null },
                        onSave = { flow, pain, moodMask, symptomMask, customTags, note ->
                            viewModel.upsertDailyLog(
                                logDate = checkInDate.toString(),
                                flow = flow,
                                pain = pain,
                                moodMask = moodMask,
                                symptomMask = symptomMask,
                                customTags = customTags,
                                note = note,
                                deleted = false
                            )
                            checkInDateIso = null
                        },
                        onClear = if (existingLog != null) {
                            {
                                viewModel.upsertDailyLog(
                                    logDate = checkInDate.toString(),
                                    flow = 0,
                                    pain = 0,
                                    moodMask = 0,
                                    symptomMask = 0,
                                    customTags = emptyList(),
                                    note = null,
                                    deleted = true
                                )
                                checkInDateIso = null
                            }
                        } else {
                            null
                        }
                    )
                }

                if (showInsights) {
                    val insightsReport = remember(
                        uiState.periods,
                        uiState.dailyLogs,
                        uiState.forecast,
                        uiState.onboarding,
                        uiState.appPreferences,
                        uiState.today
                    ) {
                        CycleInsightsEngine.compute(
                            periods = uiState.periods,
                            dailyLogs = uiState.dailyLogs,
                            forecast = uiState.forecast,
                            usualCycleLength = uiState.onboarding.usualCycleLength ?: uiState.appPreferences.preferredCycleLength,
                            periodDurationDays = uiState.appPreferences.periodDurationDays,
                            today = uiState.today,
                            windowMonths = 12
                        )
                    }
                    InsightsSheet(
                        report = insightsReport,
                        irregularMode = uiState.effectiveIrregularMode,
                        onExportDoctorPdf = exportDoctorPdf,
                        onDismiss = { showInsights = false }
                    )
                }

                if (showSettings) {
                    SettingsSheet(
                        email = uiState.session?.email ?: "",
                        usualCycleLength = uiState.onboarding.usualCycleLength,
                        exportLoading = uiState.exportLoading,
                        lastExport = uiState.lastExport,
                        requiresReauthForDeletion = uiState.requiresReauthForDeletion,
                        onDismiss = { showSettings = false },
                        onCreateExport = viewModel::createExport,
                        onSignOut = {
                            showSettings = false
                            viewModel.signOut()
                        },
                        onDeleteAccount = {
                            viewModel.deleteAccount()
                        },
                        appPreferences = uiState.appPreferences,
                        onUpdatePreferences = viewModel::updatePreferences,
                        irregularMode = uiState.effectiveIrregularMode,
                        onToggleIrregularMode = viewModel::setIrregularMode,
                        hasPinConfigured = uiState.hasPinConfigured,
                        biometricsAvailable = biometricsAvailable,
                        onSetPin = viewModel::setPin,
                        onToggleAppLock = viewModel::setAppLockEnabled,
                        onToggleBiometrics = viewModel::setBiometricsEnabled,
                        onClearPin = viewModel::clearPin,
                        onExportDoctorPdf = {
                            showSettings = false
                            exportDoctorPdf()
                        },
                        onOpenCosmos = {
                            showSettings = false
                            activeTab = LunaraTab.COSMOS
                        },
                        onOpenFeedback = {
                            showSettings = false
                            val activity = context.findActivity()
                            if (activity != null) {
                                captureActivityScreenshot(activity) { shot ->
                                    feedbackScreenshot = shot
                                    viewModel.clearFeedbackError()
                                    showFeedbackSheet = true
                                }
                            } else {
                                feedbackScreenshot = null
                                viewModel.clearFeedbackError()
                                showFeedbackSheet = true
                            }
                        },
                        onCheckForUpdates = {
                            if (!checkingForUpdates) {
                                checkingForUpdates = true
                                coroutineScope.launch {
                                    val result = AppUpdateManager.checkForUpdate()
                                    checkingForUpdates = false
                                    result.onSuccess { info ->
                                        if (info != null) {
                                            showSettings = false
                                            updateStatusMessage = null
                                            downloadedApkFile = null
                                            availableUpdate = info
                                        } else {
                                            snackbarHostState.showSnackbar("You are on the latest version.")
                                        }
                                    }.onFailure { err ->
                                        snackbarHostState.showSnackbar(
                                            err.message ?: "Could not check for updates right now."
                                        )
                                    }
                                }
                            }
                        },
                        checkingForUpdates = checkingForUpdates,
                        onOpenLegal = {
                            showSettings = false
                            showLegalDocs = true
                        }
                    )
                }

                if (showLegalDocs) {
                    LegalDocsSheet(
                        onDismiss = { showLegalDocs = false }
                    )
                }

                val pendingUpdate = availableUpdate
                if (pendingUpdate != null && !showSplash) {
                    AppUpdateDialog(
                        updateInfo = pendingUpdate,
                        downloading = downloadingUpdate,
                        downloadProgress = updateProgress,
                        statusMessage = updateStatusMessage,
                        onDownloadAndInstall = {
                            if (downloadingUpdate) return@AppUpdateDialog
                            val existingApk = downloadedApkFile?.takeIf { it.exists() }
                            if (existingApk != null) {
                                suppressNextAutoLock = true
                                when (AppUpdateManager.installApk(context, existingApk)) {
                                    InstallLaunchResult.LAUNCHED_INSTALLER -> {
                                        availableUpdate = null
                                        updateStatusMessage = null
                                    }
                                    InstallLaunchResult.NEEDS_INSTALL_PERMISSION -> {
                                        updateStatusMessage = "Allow \"Install unknown apps\" for Lunara, then tap Update now again."
                                    }
                                    InstallLaunchResult.FAILED -> {
                                        updateStatusMessage = "Could not open the Android installer."
                                    }
                                }
                                return@AppUpdateDialog
                            }
                            downloadingUpdate = true
                            updateProgress = 0f
                            updateStatusMessage = null
                            coroutineScope.launch {
                                val res = AppUpdateManager.downloadUpdateApk(
                                    context = context,
                                    info = pendingUpdate,
                                    onProgress = { p -> updateProgress = p }
                                )
                                downloadingUpdate = false
                                res.onSuccess { apkFile ->
                                    downloadedApkFile = apkFile
                                    suppressNextAutoLock = true
                                    when (AppUpdateManager.installApk(context, apkFile)) {
                                        InstallLaunchResult.LAUNCHED_INSTALLER -> {
                                            availableUpdate = null
                                            updateStatusMessage = null
                                        }
                                        InstallLaunchResult.NEEDS_INSTALL_PERMISSION -> {
                                            updateStatusMessage = "Allow \"Install unknown apps\" for Lunara, then tap Update now again."
                                        }
                                        InstallLaunchResult.FAILED -> {
                                            updateStatusMessage = "Could not open the Android installer."
                                        }
                                    }
                                }.onFailure { err ->
                                    updateStatusMessage = err.message ?: "Download failed. Please try again."
                                }
                            }
                        },
                        onDismiss = {
                            if (!downloadingUpdate) {
                                availableUpdate = null
                                updateStatusMessage = null
                            }
                        }
                    )
                }

                val activeBrowserUrl = browserUrl
                if (activeBrowserUrl != null) {
                    InAppBrowserSheet(
                        title = browserTitle ?: "Article",
                        url = activeBrowserUrl,
                        onDismiss = {
                            browserUrl = null
                            browserTitle = null
                        }
                    )
                }

                if (showFeedbackSheet) {
                    FeedbackSheet(
                        screenshot = feedbackScreenshot,
                        submitting = uiState.feedbackSubmitting,
                        errorMessage = uiState.feedbackError,
                        onDismiss = {
                            showFeedbackSheet = false
                            feedbackScreenshot = null
                        },
                        onSubmit = { category, message, name, email, includeScreenshot ->
                            viewModel.submitFeedback(
                                category = category,
                                message = message,
                                screenName = activeTab.name,
                                name = name,
                                email = email,
                                screenshotJpegBytes = if (includeScreenshot) feedbackScreenshot?.jpegBytes else null,
                                onSuccess = {
                                    showFeedbackSheet = false
                                    feedbackScreenshot = null
                                }
                            )
                        }
                    )
                }

                if (showLumiSheet) {
                    val lumiSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
                    ModalBottomSheet(
                        onDismissRequest = { showLumiSheet = false },
                        sheetState = lumiSheetState,
                        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                        containerColor = Color(0xFF10122E),
                        contentColor = Color(0xFFF2EFE9)
                    ) {
                        LumiScreen(
                            messages = uiState.lumiMessages,
                            isLoading = uiState.lumiLoading,
                            errorMessage = uiState.lumiError,
                            shareCycleContext = uiState.appPreferences.lumiShareCycleData,
                            delayedPeriodDays = uiState.lumiDelayedPeriodDays,
                            cycleStage = lumiCycleStage,
                            onSendMessage = viewModel::sendLumiMessage,
                            onRetry = viewModel::retryLastLumiMessage,
                            onNewChat = viewModel::startNewLumiChat,
                            onToggleShareCycleContext = viewModel::toggleLumiCycleContext,
                            modifier = Modifier.fillMaxHeight(0.88f)
                        )
                    }
                }
            }
        }

        if (uiState.authStep == AuthStep.AUTHENTICATED && uiState.isAppLocked && !showSplash) {
            AppLockScreen(
                biometricsAvailable = biometricsAvailable,
                biometricsEnabled = uiState.appPreferences.biometricsEnabled,
                onVerifyPin = { pin ->
                    biometricError = null
                    viewModel.verifyPin(pin)
                },
                onRequestBiometrics = {
                    val activity = context.findActivity()
                    if (activity != null) {
                        suppressNextAutoLock = true
                        AppLockManager.promptBiometricUnlock(
                            activity = activity,
                            onSuccess = {
                                biometricError = null
                                viewModel.unlockWithBiometrics()
                            },
                            onError = { err ->
                                biometricError = err
                            }
                        )
                    }
                },
                biometricError = biometricError
            )
        }

        AnimatedVisibility(
            visible = showSplash,
            enter = fadeIn(animationSpec = LunaraMotion.standardTween(LunaraMotion.QuickMs)),
            exit = fadeOut(animationSpec = LunaraMotion.standardTween(LunaraMotion.GentleMs))
        ) {
            LunaraSplashOverlay()
        }
    }
}

@Composable
private fun LunaraPillBottomBar(
    pagerPositionProvider: () -> Float,
    activeTab: LunaraTab,
    lumiOpen: Boolean,
    onSelectTab: (LunaraTab) -> Unit
) {
    val layout = rememberLunaraLayout()
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = layout.horizontalPadding, vertical = 8.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = layout.maxBottomBarWidth),
            shape = RoundedCornerShape(26.dp),
            color = LunaraColors.SurfaceWhite,
            border = BorderStroke(1.dp, LunaraColors.OutlineSoft),
            shadowElevation = 4.dp,
            tonalElevation = 0.dp
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp)
            ) {
                val tabs = LunaraTab.entries
                val slotWidth = maxWidth / tabs.size
                val slotWidthPx = with(LocalDensity.current) { slotWidth.toPx() }
                val maxIndex = (tabs.size - 1).toFloat()

                // GPU-layer sliding pill synced with HorizontalPager (zero recomposition per swipe frame)
                Box(
                    modifier = Modifier
                        .graphicsLayer {
                            translationX = slotWidthPx * pagerPositionProvider().coerceIn(0f, maxIndex)
                        }
                        .width(slotWidth)
                        .height(46.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(if (!lumiOpen) LunaraColors.IndigoTint else Color.Transparent)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    tabs.forEach { tab ->
                        ThinNavTabItem(
                            tab = tab,
                            selected = activeTab == tab && !lumiOpen,
                            onClick = { onSelectTab(tab) },
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FloatingLumiButton(
    cycleStage: CycleVisualStage,
    lumiOpen: Boolean,
    onOpenLumi: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onOpenLumi,
        shape = CircleShape,
        color = LunaraColors.IndigoDeep,
        border = BorderStroke(
            width = if (lumiOpen) 2.dp else 1.5.dp,
            color = LunaraColors.LunarGold
        ),
        shadowElevation = 8.dp,
        modifier = modifier
            .size(54.dp)
            .pointerInput(Unit) {
                var draggedUp = false
                detectVerticalDragGestures(
                    onDragStart = { draggedUp = false },
                    onVerticalDrag = { _, dragAmount ->
                        if (!draggedUp && dragAmount < -18f) {
                            draggedUp = true
                            onOpenLumi()
                        }
                    }
                )
            }
    ) {
        Box(contentAlignment = Alignment.Center) {
            LunaraMascot(
                cycleStage = cycleStage,
                size = 42.dp,
                showBadge = false,
                animated = false
            )
        }
    }
}

@Composable
private fun ThinNavTabItem(
    tab: LunaraTab,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val contentColor by animateColorAsState(
        targetValue = if (selected) LunaraColors.IndigoDeep else LunaraColors.InkMuted,
        animationSpec = LunaraMotion.standardTween(LunaraMotion.QuickMs),
        label = "tab_content_color"
    )
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Tab,
                onClick = onClick
            )
            .padding(horizontal = 2.dp, vertical = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = tab.icon,
            contentDescription = tab.label,
            tint = contentColor,
            modifier = Modifier.size(19.dp)
        )
        Text(
            text = tab.label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.5.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = contentColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun LunaraSplashOverlay() {
    val transition = rememberInfiniteTransition(label = "splash_twinkle")
    val twinkleA by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "twinkle_a"
    )
    val twinkleB by transition.animateFloat(
        initialValue = 0.9f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "twinkle_b"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(LunaraColors.IndigoDeep, LunaraColors.IndigoNight)
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stars = listOf(
                Triple(0.16f, 0.18f, 3.5f),
                Triple(0.82f, 0.15f, 4.5f),
                Triple(0.28f, 0.30f, 2.5f),
                Triple(0.72f, 0.34f, 3.0f),
                Triple(0.14f, 0.72f, 4.0f),
                Triple(0.86f, 0.68f, 3.5f),
                Triple(0.32f, 0.84f, 2.5f),
                Triple(0.68f, 0.82f, 4.0f)
            )
            stars.forEachIndexed { index, (fx, fy, radius) ->
                val alpha = if (index % 2 == 0) twinkleA else twinkleB
                drawCircle(
                    color = LunaraColors.StarGlow.copy(alpha = alpha),
                    radius = radius.dp.toPx(),
                    center = Offset(size.width * fx, size.height * fy)
                )
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            LunaraRoundLogo(
                size = 112.dp,
                animateGlow = true
            )
            Spacer(modifier = Modifier.height(20.dp))
            Text(
                text = "Lunara",
                style = MaterialTheme.typography.headlineMedium,
                color = LunaraColors.MoonCream
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Cycle & Cosmic Rhythm",
                style = MaterialTheme.typography.bodyMedium,
                color = LunaraColors.LunarGold
            )
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
