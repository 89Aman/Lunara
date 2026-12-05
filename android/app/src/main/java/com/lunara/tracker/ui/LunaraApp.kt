package com.lunara.tracker.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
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
import com.lunara.tracker.ui.components.PeriodEditSheet
import com.lunara.tracker.ui.components.SettingsSheet
import com.lunara.tracker.ui.screens.AuthScreen
import com.lunara.tracker.ui.screens.CalendarScreen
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
    SHARING("Sharing", Icons.Outlined.FavoriteBorder)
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

    val snackbarHostState = remember { SnackbarHostState() }
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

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

    // Mandatory authentication gate: no guest mode.
    if (uiState.authStep != AuthStep.AUTHENTICATED) {
        AuthScreen(
            authStep = uiState.authStep,
            pendingEmail = uiState.pendingEmail,
            loading = uiState.authLoading,
            errorMessage = uiState.authError,
            infoMessage = uiState.authInfo,
            hasPendingInvite = uiState.pendingInviteToken != null,
            onGoogleSignIn = {
                coroutineScope.launch {
                    val oauthUrl = viewModel.prepareGoogleSignInUrl()
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(oauthUrl)).apply {
                        addCategory(Intent.CATEGORY_BROWSABLE)
                    }
                    runCatching { context.startActivity(intent) }
                }
            },
            onSendOtp = viewModel::sendEmailOtp,
            onVerifyOtp = viewModel::verifyEmailOtp,
            onChangeEmail = viewModel::returnToEmailEntry
        )
        return
    }

    if (uiState.deletionPending) {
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
        return
    }

    if (!uiState.onboardingLoaded && uiState.syncLoading) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(LunaraColors.MoonCream),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(color = LunaraColors.IndigoNight)
        }
        return
    }

    // Single-screen post-auth onboarding for new owners (skipped if already viewing a redeemed partner invite).
    if (uiState.onboardingLoaded && !uiState.onboarding.completed && uiState.activePartnerShareId == null) {
        OnboardingScreen(
            submitting = uiState.onboardingSubmitting,
            errorMessage = uiState.onboardingError,
            onComplete = viewModel::completeOnboarding,
            onSignOut = viewModel::signOut
        )
        return
    }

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
            when (activeTab) {
                LunaraTab.TODAY -> TodayScreen(
                    uiState = uiState,
                    onLogStartToday = viewModel::logPeriodStartToday,
                    onEndActivePeriodToday = viewModel::endActivePeriodToday,
                    onAddPeriod = { creatingPeriodDateIso = uiState.today.toString() },
                    onEditPeriod = { editingPeriod = it },
                    onDeletePeriod = viewModel::deletePeriod,
                    onRefresh = viewModel::refreshOwnerData,
                    onOpenSettings = { showSettings = true }
                )

                LunaraTab.CALENDAR -> CalendarScreen(
                    uiState = uiState,
                    onCreatePeriodOnDate = { date -> creatingPeriodDateIso = date.toString() },
                    onEditPeriod = { editingPeriod = it },
                    onDeletePeriod = viewModel::deletePeriod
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
            }
        )
    }
}
