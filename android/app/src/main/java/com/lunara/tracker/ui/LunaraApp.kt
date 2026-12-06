package com.lunara.tracker.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.WbTwilight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import com.lunara.tracker.ui.components.SettingsSheet
import com.lunara.tracker.ui.screens.AuthScreen
import com.lunara.tracker.ui.screens.CalendarScreen
import com.lunara.tracker.ui.screens.CosmosScreen
import com.lunara.tracker.ui.screens.OnboardingScreen
import com.lunara.tracker.ui.screens.PartnerScreen
import com.lunara.tracker.ui.screens.TodayScreen
import com.lunara.tracker.ui.theme.LunaraColors
import com.lunara.tracker.viewmodel.AuthStep
import com.lunara.tracker.viewmodel.TrackerViewModel
import java.time.LocalDate

private enum class LunaraTab(val label: String, val icon: ImageVector) {
    TODAY("Today", Icons.Outlined.WbTwilight),
    CALENDAR("Calendar", Icons.Outlined.CalendarMonth),
    SHARING("Sharing", Icons.Outlined.FavoriteBorder),
    COSMOS("Cosmos", Icons.Outlined.AutoAwesome)
}

@Composable
fun LunaraApp(
    viewModel: TrackerViewModel
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var activeTab by rememberSaveable { mutableStateOf(LunaraTab.TODAY) }
    var editingPeriod by remember { mutableStateOf<PeriodRecord?>(null) }
    var creatingPeriodDateIso by rememberSaveable { mutableStateOf<String?>(null) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showSplash by rememberSaveable { mutableStateOf(true) }

    val snackbarHostState = remember { SnackbarHostState() }
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        delay(1400)
        showSplash = false
    }

    // Refresh partner view on foreground (and never persist partner data).
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && uiState.authStep == AuthStep.AUTHENTICATED) {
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
                            val oauthUrl = viewModel.prepareGoogleSignInUrl()
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(oauthUrl)).apply {
                                addCategory(Intent.CATEGORY_BROWSABLE)
                            }
                            runCatching { context.startActivity(intent) }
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
                Scaffold(
                    containerColor = LunaraColors.MoonCream,
                    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                    bottomBar = {
                        NavigationBar(containerColor = LunaraColors.SurfaceWhite) {
                            LunaraTab.entries.forEach { tab ->
                                NavigationBarItem(
                                    selected = activeTab == tab,
                                    onClick = { activeTab = tab },
                                    icon = {
                                        Icon(imageVector = tab.icon, contentDescription = tab.label)
                                    },
                                    label = { Text(tab.label) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = LunaraColors.IndigoDeep,
                                        selectedTextColor = LunaraColors.IndigoDeep,
                                        indicatorColor = LunaraColors.IndigoTint,
                                        unselectedIconColor = LunaraColors.InkMuted,
                                        unselectedTextColor = LunaraColors.InkMuted
                                    )
                                )
                            }
                        }
                    }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        AnimatedContent(
                            targetState = activeTab,
                            transitionSpec = {
                                val forward = targetState.ordinal >= initialState.ordinal
                                val enterOffset: (Int) -> Int = { width ->
                                    if (forward) width / 5 else -width / 5
                                }
                                val exitOffset: (Int) -> Int = { width ->
                                    if (forward) -width / 5 else width / 5
                                }
                                (slideInHorizontally(animationSpec = tween(260), initialOffsetX = enterOffset) +
                                    fadeIn(animationSpec = tween(260)))
                                    .togetherWith(
                                        slideOutHorizontally(animationSpec = tween(220), targetOffsetX = exitOffset) +
                                            fadeOut(animationSpec = tween(220))
                                    )
                                    .using(SizeTransform(clip = false))
                            },
                            label = "lunara_tab_transition"
                        ) { tab ->
                            when (tab) {
                                LunaraTab.TODAY -> TodayScreen(
                                    uiState = uiState,
                                    onLogStartToday = viewModel::logPeriodStartToday,
                                    onEndActivePeriodToday = viewModel::endActivePeriodToday,
                                    onAddPeriod = { creatingPeriodDateIso = uiState.today.toString() },
                                    onEditPeriod = { editingPeriod = it },
                                    onDeletePeriod = viewModel::deletePeriod,
                                    onRefresh = viewModel::refreshOwnerData,
                                    onOpenSettings = { showSettings = true },
                                    isLoadingSkeleton = uiState.initialSyncSkeleton
                                )

                                LunaraTab.CALENDAR -> CalendarScreen(
                                    uiState = uiState,
                                    onCreatePeriodOnDate = { date -> creatingPeriodDateIso = date.toString() },
                                    onEditPeriod = { editingPeriod = it },
                                    onDeletePeriod = viewModel::deletePeriod,
                                    appPreferences = uiState.appPreferences,
                                    isLoadingSkeleton = uiState.initialSyncSkeleton
                                )

                                LunaraTab.SHARING -> PartnerScreen(
                                    uiState = uiState,
                                    onCreateShare = viewModel::createShare,
                                    onUpdateShare = viewModel::updateShare,
                                    onRevokeShare = viewModel::revokeShare,
                                    onToggleCareCategoryHidden = viewModel::toggleCareCategoryHidden,
                                    onRedeemInvite = viewModel::redeemInviteToken,
                                    onRefreshPartnerView = { viewModel.refreshPartnerView() },
                                    onLeavePartnerShare = viewModel::leavePartnerShare,
                                    onInviteCopied = {
                                        viewModel.clearDisplayedInviteToken()
                                    }
                                )

                                LunaraTab.COSMOS -> CosmosScreen(
                                    userProfile = uiState.userProfile,
                                    cosmicReading = uiState.cosmicReading,
                                    onSaveProfile = viewModel::saveProfile,
                                    horoscopeLoading = uiState.horoscopeLoading
                                )
                            }
                        }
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
                        onOpenCosmos = {
                            showSettings = false
                            activeTab = LunaraTab.COSMOS
                        }
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = showSplash,
            enter = fadeIn(animationSpec = tween(250)),
            exit = fadeOut(animationSpec = tween(600))
        ) {
            LunaraSplashOverlay()
        }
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
