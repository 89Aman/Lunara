package com.lunara.tracker.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lunara.tracker.BuildConfig
import com.lunara.tracker.domain.CycleForecastEngine
import com.lunara.tracker.model.CareProduct
import com.lunara.tracker.model.PartnerForecast
import com.lunara.tracker.model.ShareRecord
import com.lunara.tracker.model.SharedView
import com.lunara.tracker.ui.theme.LunaraColors
import com.lunara.tracker.ui.theme.rememberLunaraLayout
import com.lunara.tracker.viewmodel.TrackerUiState
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

private val PartnerDateFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.getDefault())

private val KnownCareCategories = listOf(
    "chocolate" to "Dark chocolate",
    "pads" to "Sanitary pads",
    "heat" to "Hot water bag"
)

private val SectionShape = RoundedCornerShape(16.dp)
private val ControlShape = RoundedCornerShape(999.dp)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PartnerScreen(
    uiState: TrackerUiState,
    onCreateShare: (showWindow: Boolean, showCare: Boolean, supportRequest: String?) -> Unit,
    onUpdateShare: (shareId: String, showWindow: Boolean, showCare: Boolean, supportRequest: String?) -> Unit,
    onRevokeShare: (shareId: String) -> Unit,
    onToggleCareCategoryHidden: (category: String, hidden: Boolean) -> Unit,
    onRedeemInvite: (String) -> Unit,
    onRefreshPartnerView: () -> Unit,
    onRefresh: () -> Unit = {},
    onLeavePartnerShare: () -> Unit,
    onInviteCopied: () -> Unit,
    onDismissError: () -> Unit = {},
    onOpenExternalUrl: ((title: String, url: String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    var selectedMode by rememberSaveable(uiState.activePartnerShareId != null) {
        mutableStateOf(if (uiState.activePartnerShareId != null) 1 else 0)
    }

    // Privacy-first defaults: period calendar/window starts ON so partners see the cycle view; optional note/care start OFF.
    var showWindow by rememberSaveable { mutableStateOf(true) }
    var includeSupportRequest by rememberSaveable { mutableStateOf(false) }
    var supportRequestDraft by rememberSaveable { mutableStateOf("") }
    var showCare by rememberSaveable { mutableStateOf(false) }
    var inviteInput by rememberSaveable { mutableStateOf("") }

    val pendingShares = remember(uiState.shares) { uiState.shares.filter { it.isPending } }
    val activeShares = remember(uiState.shares) { uiState.shares.filter { it.isActive } }
    val previewForecast = remember(uiState.forecast) {
        CycleForecastEngine.toPartnerForecast(uiState.forecast)
    }
    val activeError = if (selectedMode == 0) uiState.syncError else uiState.partnerError

    val layout = rememberLunaraLayout()

    PullToRefreshBox(
        isRefreshing = if (selectedMode == 0) uiState.isRefreshing else uiState.partnerLoading,
        onRefresh = {
            if (selectedMode == 0) onRefresh() else onRefreshPartnerView()
        },
        modifier = modifier
            .fillMaxSize()
            .background(LunaraColors.MoonCream),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = layout.maxContentWidth),
            contentPadding = PaddingValues(
                horizontal = layout.horizontalPadding,
                vertical = layout.sectionSpacing
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(key = "partner_header", contentType = "header") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Partner Sharing",
                        style = MaterialTheme.typography.headlineLarge,
                        color = LunaraColors.IndigoDeep
                    )
                    ModeSegmentedControl(
                        selectedIndex = selectedMode,
                        onSelect = { selectedMode = it }
                    )
                }
            }

            if (activeError != null) {
                item {
                    InlineErrorBanner(
                        message = activeError,
                        onDismiss = onDismissError
                    )
                }
            }

            if (selectedMode == 0) {
                val inviteToken = uiState.lastCreatedInviteToken
                if (inviteToken != null) {
                    item {
                        CreatedInviteCard(
                            inviteToken = inviteToken,
                            shareId = uiState.lastCreatedShareId,
                            isCancelling = uiState.lastCreatedShareId != null &&
                                uiState.revokingShareId == uiState.lastCreatedShareId,
                            isBusy = uiState.syncLoading,
                            onCopyCode = {
                                copyToClipboard(context, inviteToken)
                                onInviteCopied()
                            },
                            onShareInvite = {
                                val inviteUrl = "https://${BuildConfig.APP_LINK_HOST}/invite?token=$inviteToken"
                                val shareMessage =
                                    "Join me on Lunara (expires in 24h):\n$inviteUrl\n\nOr paste this invite code in the Lunara app:\n$inviteToken"
                                shareText(context, shareMessage)
                            },
                            onCancelInvite = { shareId -> onRevokeShare(shareId) }
                        )
                    }
                }

                item {
                    val trimmedNote = if (includeSupportRequest) {
                        supportRequestDraft.trim().takeIf { it.isNotEmpty() }
                    } else {
                        null
                    }
                    val canCreate = showWindow || showCare || trimmedNote != null
                    val isCreating = uiState.syncLoading && uiState.revokingShareId == null

                    SectionCard {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "Create an invite",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = LunaraColors.InkPrimary
                                )
                                Text(
                                    text = "Choose what your partner can see. Links expire after 24 hours.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = LunaraColors.InkSecondary
                                )
                            }

                            ShareToggleRow(
                                title = "Period calendar & forecast",
                                subtitle = "Past, current, and predicted future period dates on a calendar.",
                                checked = showWindow,
                                onCheckedChange = { showWindow = it }
                            )

                            HorizontalDivider(color = LunaraColors.OutlineSoft)

                            ShareToggleRow(
                                title = "Support note",
                                subtitle = "A short note written by you.",
                                checked = includeSupportRequest,
                                onCheckedChange = { includeSupportRequest = it }
                            )

                            AnimatedVisibility(visible = includeSupportRequest) {
                                OutlinedTextField(
                                    value = supportRequestDraft,
                                    onValueChange = { supportRequestDraft = it.take(500) },
                                    label = { Text("Note (${supportRequestDraft.length}/500)") },
                                    placeholder = { Text("Tea and a quiet evening help on day 1.") },
                                    minLines = 2,
                                    maxLines = 4,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = LunaraColors.IndigoNight,
                                        unfocusedBorderColor = LunaraColors.OutlineSoft
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }

                            HorizontalDivider(color = LunaraColors.OutlineSoft)

                            ShareToggleRow(
                                title = "Care suggestions",
                                subtitle = "Shows care links for 7 days after you log a period.",
                                checked = showCare,
                                onCheckedChange = { showCare = it }
                            )

                            HorizontalDivider(color = LunaraColors.OutlineSoft)

                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "What your partner sees",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = LunaraColors.IndigoDeep
                                )
                                if (!canCreate) {
                                    Text(
                                        text = "Turn on at least one option to create an invite.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = LunaraColors.InkSecondary
                                    )
                                } else {
                                    if (showWindow) {
                                        Text(
                                            text = formatPartnerForecastSummary(previewForecast),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = LunaraColors.InkPrimary
                                        )
                                    }
                                    if (trimmedNote != null) {
                                        Text(
                                            text = "Note: \"$trimmedNote\"",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = LunaraColors.InkPrimary
                                        )
                                    }
                                    if (showCare) {
                                        Text(
                                            text = "Care suggestions appear during an active period.",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = LunaraColors.CareSage
                                        )
                                    }
                                }
                            }

                            Button(
                                onClick = { onCreateShare(showWindow, showCare, trimmedNote) },
                                enabled = canCreate && !uiState.syncLoading,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp),
                                shape = ControlShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = LunaraColors.IndigoNight,
                                    contentColor = Color.White,
                                    disabledContainerColor = LunaraColors.SurfaceSubtle,
                                    disabledContentColor = LunaraColors.InkMuted
                                )
                            ) {
                                if (isCreating) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = Color.White
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Creating invite...")
                                } else {
                                    Text("Create 24-hour invite")
                                }
                            }
                        }
                    }
                }

                if (pendingShares.isNotEmpty()) {
                    item {
                        ShareListSection(
                            title = "Pending invites",
                            count = pendingShares.size,
                            shares = pendingShares,
                            isPending = true,
                            revokingShareId = uiState.revokingShareId,
                            isBusy = uiState.syncLoading,
                            onUpdateShare = onUpdateShare,
                            onRevokeShare = onRevokeShare
                        )
                    }
                }

                if (activeShares.isNotEmpty()) {
                    item {
                        ShareListSection(
                            title = "Connected partners",
                            count = activeShares.size,
                            shares = activeShares,
                            isPending = false,
                            revokingShareId = uiState.revokingShareId,
                            isBusy = uiState.syncLoading,
                            onUpdateShare = onUpdateShare,
                            onRevokeShare = onRevokeShare
                        )
                    }
                }

                item {
                    SectionCard {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "Care categories",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = LunaraColors.InkPrimary
                                )
                                Text(
                                    text = "Hide items you do not want suggested to your partner.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = LunaraColors.InkSecondary
                                )
                            }
                            KnownCareCategories.forEachIndexed { index, (categoryKey, label) ->
                                if (index > 0) {
                                    HorizontalDivider(color = LunaraColors.OutlineSoft)
                                }
                                val isHidden = uiState.carePreferences.hiddenCategories
                                    .any { it.equals(categoryKey, ignoreCase = true) }
                                ShareToggleRow(
                                    title = label,
                                    subtitle = if (isHidden) "Hidden" else "Visible when care is on",
                                    checked = !isHidden,
                                    onCheckedChange = { allowed ->
                                        onToggleCareCategoryHidden(categoryKey, !allowed)
                                    }
                                )
                            }
                        }
                    }
                }
            } else {
                item {
                    SectionCard {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = if (uiState.partnerSharedView == null) {
                                            "Accept an invite"
                                        } else {
                                            "Shared with you"
                                        },
                                        style = MaterialTheme.typography.titleLarge,
                                        color = LunaraColors.InkPrimary
                                    )
                                    Text(
                                        text = "Read-only. Never saved on this device.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = LunaraColors.InkSecondary
                                    )
                                }
                                if (uiState.activePartnerShareId != null) {
                                    IconButton(
                                        onClick = onRefreshPartnerView,
                                        enabled = !uiState.partnerLoading
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Refresh,
                                            contentDescription = "Refresh partner view",
                                            tint = LunaraColors.IndigoDeep
                                        )
                                    }
                                }
                            }

                            if (uiState.partnerSharedView == null) {
                                OutlinedTextField(
                                    value = inviteInput,
                                    onValueChange = { inviteInput = it },
                                    label = { Text("Invite link or code") },
                                    placeholder = { Text("lunara://invite?token=...") },
                                    trailingIcon = {
                                        TextButton(
                                            onClick = {
                                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                                val clip = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim()
                                                if (!clip.isNullOrEmpty()) {
                                                    inviteInput = clip
                                                }
                                            }
                                        ) {
                                            Text("Paste", color = LunaraColors.IndigoNight)
                                        }
                                    },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = LunaraColors.IndigoNight,
                                        unfocusedBorderColor = LunaraColors.OutlineSoft
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Button(
                                    onClick = {
                                        onRedeemInvite(inviteInput)
                                        inviteInput = ""
                                    },
                                    enabled = inviteInput.isNotBlank() && !uiState.partnerLoading,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp),
                                    shape = ControlShape,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = LunaraColors.IndigoNight,
                                        contentColor = Color.White,
                                        disabledContainerColor = LunaraColors.SurfaceSubtle,
                                        disabledContentColor = LunaraColors.InkMuted
                                    )
                                ) {
                                    if (uiState.partnerLoading) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp,
                                            color = Color.White
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Connecting...")
                                    } else {
                                        Text("Accept invite")
                                    }
                                }
                            } else {
                                val shared = uiState.partnerSharedView
                                if (shared.forecast != null || shared.periods.isNotEmpty()) {
                                    HorizontalDivider(color = LunaraColors.OutlineSoft)
                                    PartnerCycleSummarySection(shared = shared, today = uiState.today)
                                    Spacer(modifier = Modifier.height(4.dp))
                                    PartnerCycleCalendarCard(shared = shared, today = uiState.today)
                                }

                                if (!shared.supportRequest.isNullOrBlank()) {
                                    HorizontalDivider(color = LunaraColors.OutlineSoft)
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            text = "Support note",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = LunaraColors.IndigoDeep
                                        )
                                        Text(
                                            text = shared.supportRequest,
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = LunaraColors.InkPrimary
                                        )
                                    }
                                }

                                HorizontalDivider(color = LunaraColors.OutlineSoft)

                                Text(
                                    text = "Care suggestions",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = LunaraColors.InkPrimary
                                )

                                val care = uiState.partnerSharedCare
                                if (care != null && care.active && care.products.isNotEmpty()) {
                                    Text(
                                        text = "A period is active. Tap an item to view it on Blinkit.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = LunaraColors.InkSecondary
                                    )
                                    care.products.take(4).forEachIndexed { idx, product ->
                                        if (idx > 0) {
                                            HorizontalDivider(color = LunaraColors.OutlineSoft)
                                        }
                                        CareProductRow(
                                            product = product,
                                            onOpenBlinkit = {
                                                if (onOpenExternalUrl != null) {
                                                    onOpenExternalUrl(product.name, product.url)
                                                } else {
                                                    openExternalUrl(context, product.url)
                                                }
                                            }
                                        )
                                    }
                                } else {
                                    Text(
                                        text = "No active suggestions right now. They appear during a logged period when enabled.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = LunaraColors.InkSecondary
                                    )
                                }

                                HorizontalDivider(color = LunaraColors.OutlineSoft)

                                OutlinedButton(
                                    onClick = onLeavePartnerShare,
                                    enabled = !uiState.partnerLoading,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(46.dp),
                                    shape = ControlShape,
                                    border = BorderStroke(1.dp, LunaraColors.PeriodRose)
                                ) {
                                    Text(
                                        text = if (uiState.partnerLoading) "Leaving..." else "Leave partner view",
                                        color = LunaraColors.PeriodRose
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ModeSegmentedControl(
    selectedIndex: Int,
    onSelect: (Int) -> Unit
) {
    Surface(
        color = LunaraColors.SurfaceSubtle,
        shape = ControlShape,
        border = BorderStroke(1.dp, LunaraColors.OutlineSoft),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf("Share my cycle", "Partner view").forEachIndexed { index, label ->
                val selected = selectedIndex == index
                Surface(
                    color = if (selected) LunaraColors.SurfaceWhite else Color.Transparent,
                    shape = ControlShape,
                    border = if (selected) BorderStroke(1.dp, LunaraColors.OutlineSoft) else null,
                    modifier = Modifier
                        .weight(1f)
                        .clip(ControlShape)
                        .clickable(role = Role.Tab) { onSelect(index) }
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp, horizontal = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (selected) LunaraColors.IndigoDeep else LunaraColors.InkSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InlineErrorBanner(
    message: String,
    onDismiss: () -> Unit
) {
    Surface(
        color = LunaraColors.PeriodRoseTint,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, LunaraColors.PeriodRose.copy(alpha = 0.28f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.ErrorOutline,
                contentDescription = null,
                tint = LunaraColors.PeriodRose,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFF5B1629),
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onDismiss) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = "Dismiss message",
                    tint = Color(0xFF5B1629),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun CreatedInviteCard(
    inviteToken: String,
    shareId: String?,
    isCancelling: Boolean,
    isBusy: Boolean,
    onCopyCode: () -> Unit,
    onShareInvite: () -> Unit,
    onCancelInvite: (String) -> Unit
) {
    val inviteUrl = "lunara://invite?token=$inviteToken"
    Surface(
        color = LunaraColors.IndigoTint,
        shape = SectionShape,
        border = BorderStroke(1.dp, LunaraColors.IndigoSoft.copy(alpha = 0.25f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Invite ready",
                    style = MaterialTheme.typography.titleLarge,
                    color = LunaraColors.IndigoDeep
                )
                StatusPill(
                    text = "24h limit",
                    containerColor = LunaraColors.SurfaceWhite,
                    contentColor = LunaraColors.IndigoDeep
                )
            }

            Text(
                text = "Shown once. Share it now or copy the code.",
                style = MaterialTheme.typography.bodyMedium,
                color = LunaraColors.InkSecondary
            )

            Surface(
                color = LunaraColors.SurfaceWhite,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, LunaraColors.OutlineSoft),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = inviteUrl,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = LunaraColors.InkPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = onCopyCode,
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp),
                    shape = ControlShape,
                    border = BorderStroke(1.dp, LunaraColors.IndigoNight.copy(alpha = 0.35f))
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ContentCopy,
                        contentDescription = null,
                        tint = LunaraColors.IndigoDeep,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Copy code", color = LunaraColors.IndigoDeep)
                }
                Button(
                    onClick = onShareInvite,
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp),
                    shape = ControlShape,
                    colors = ButtonDefaults.buttonColors(containerColor = LunaraColors.IndigoNight)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Share,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Share")
                }
            }

            if (shareId != null) {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                    TextButton(
                        onClick = { onCancelInvite(shareId) },
                        enabled = !isBusy
                    ) {
                        if (isCancelling) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp,
                                color = LunaraColors.PeriodRose
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Cancelling...", color = LunaraColors.PeriodRose)
                        } else {
                            Text("Cancel invite", color = LunaraColors.PeriodRose)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ShareListSection(
    title: String,
    count: Int,
    shares: List<ShareRecord>,
    isPending: Boolean,
    revokingShareId: String?,
    isBusy: Boolean,
    onUpdateShare: (shareId: String, showWindow: Boolean, showCare: Boolean, supportRequest: String?) -> Unit,
    onRevokeShare: (shareId: String) -> Unit
) {
    SectionCard {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = LunaraColors.InkPrimary
                )
                StatusPill(
                    text = "$count",
                    containerColor = if (isPending) LunaraColors.IndigoTint else LunaraColors.CareSageTint,
                    contentColor = if (isPending) LunaraColors.IndigoDeep else LunaraColors.CareSage
                )
            }

            shares.forEachIndexed { index, share ->
                if (index > 0) {
                    HorizontalDivider(color = LunaraColors.OutlineSoft)
                }
                val isCancellingThis = revokingShareId == share.id
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusPill(
                            text = if (isPending) "Waiting for partner" else "Connected",
                            containerColor = if (isPending) LunaraColors.IndigoTint else LunaraColors.CareSageTint,
                            contentColor = if (isPending) LunaraColors.IndigoDeep else LunaraColors.CareSage
                        )
                        if (isPending) {
                            Text(
                                text = formatExpiryLabel(share.expiresAt),
                                style = MaterialTheme.typography.bodySmall,
                                color = LunaraColors.InkSecondary
                            )
                        }
                    }

                    ShareToggleRow(
                        title = "Next period forecast",
                        subtitle = null,
                        checked = share.showWindow,
                        onCheckedChange = { next ->
                            if (next || share.showCare || !share.supportRequest.isNullOrBlank()) {
                                onUpdateShare(share.id, next, share.showCare, share.supportRequest)
                            }
                        }
                    )

                    ShareToggleRow(
                        title = "Care suggestions",
                        subtitle = null,
                        checked = share.showCare,
                        onCheckedChange = { next ->
                            if (share.showWindow || next || !share.supportRequest.isNullOrBlank()) {
                                onUpdateShare(share.id, share.showWindow, next, share.supportRequest)
                            }
                        }
                    )

                    OutlinedButton(
                        onClick = { onRevokeShare(share.id) },
                        enabled = !isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp),
                        shape = ControlShape,
                        border = BorderStroke(1.dp, LunaraColors.PeriodRose.copy(alpha = 0.7f))
                    ) {
                        if (isCancellingThis) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(15.dp),
                                strokeWidth = 2.dp,
                                color = LunaraColors.PeriodRose
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isPending) "Cancelling..." else "Stopping...",
                                color = LunaraColors.PeriodRose
                            )
                        } else {
                            Text(
                                text = if (isPending) "Cancel invite" else "Stop sharing",
                                color = LunaraColors.PeriodRose
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionCard(
    content: @Composable () -> Unit
) {
    Surface(
        color = LunaraColors.SurfaceWhite,
        shape = SectionShape,
        border = BorderStroke(1.dp, LunaraColors.OutlineSoft),
        modifier = Modifier.fillMaxWidth(),
        content = content
    )
}

@Composable
private fun StatusPill(
    text: String,
    containerColor: Color,
    contentColor: Color
) {
    Surface(
        color = containerColor,
        shape = ControlShape
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun CareProductRow(
    product: CareProduct,
    onOpenBlinkit: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = product.name,
                style = MaterialTheme.typography.titleSmall,
                color = LunaraColors.InkPrimary
            )
            Text(
                text = "${product.packSize} · ${product.category}",
                style = MaterialTheme.typography.bodySmall,
                color = LunaraColors.InkSecondary
            )
        }
        TextButton(onClick = onOpenBlinkit) {
            Text(
                text = "Blinkit",
                style = MaterialTheme.typography.labelMedium,
                color = LunaraColors.CareSage
            )
            Spacer(modifier = Modifier.width(4.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                contentDescription = "Open ${product.name} on Blinkit",
                tint = LunaraColors.CareSage,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun ShareToggleRow(
    title: String,
    subtitle: String?,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = LunaraColors.InkPrimary
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = LunaraColors.InkSecondary
                )
            }
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

private fun formatExpiryLabel(expiresAtIso: String): String {
    val expiresAt = runCatching { Instant.parse(expiresAtIso) }.getOrNull() ?: return "Expires in 24h"
    val remaining = Duration.between(Instant.now(), expiresAt)
    val minutes = remaining.toMinutes()
    return when {
        minutes <= 0 -> "Expired"
        minutes < 60 -> "Expires in ${minutes}m"
        else -> "Expires in ${remaining.toHours()}h"
    }
}

private fun formatPartnerForecastSummary(forecast: PartnerForecast): String {
    if (!forecast.isReady || forecast.predictedStartOn == null) {
        return "Not enough cycle history yet for an estimate."
    }
    val predicted = runCatching { LocalDate.parse(forecast.predictedStartOn).format(PartnerDateFormatter) }
        .getOrDefault(forecast.predictedStartOn)
    return if (forecast.windowStartOn != null && forecast.windowEndOn != null) {
        val start = runCatching { LocalDate.parse(forecast.windowStartOn).format(PartnerDateFormatter) }
            .getOrDefault(forecast.windowStartOn)
        val end = runCatching { LocalDate.parse(forecast.windowEndOn).format(PartnerDateFormatter) }
            .getOrDefault(forecast.windowEndOn)
        "Next estimated start: $predicted ($start – $end)."
    } else {
        "Next estimated start: $predicted."
    }
}

private fun copyToClipboard(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("Lunara Invite Code", text))
}

private fun shareText(context: Context, text: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(intent, "Share Lunara invite"))
}

private fun openExternalUrl(context: Context, url: String) {
    val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return
    if (uri.scheme != "https") return
    val intent = Intent(Intent.ACTION_VIEW, uri).apply {
        addCategory(Intent.CATEGORY_BROWSABLE)
    }
    runCatching { context.startActivity(intent) }
}

private val PartnerMonthFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault())
private val PartnerDayHeaders = listOf("S", "M", "T", "W", "T", "F", "S")

@Composable
private fun PartnerCycleSummarySection(
    shared: SharedView,
    today: LocalDate
) {
    val parsedRanges = remember(shared.periods) {
        shared.periods.mapNotNull { range ->
            val start = runCatching { LocalDate.parse(range.startsOn) }.getOrNull() ?: return@mapNotNull null
            val end = range.endsOn?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                ?: start.plusDays(4)
            start to if (end.isBefore(start)) start else end
        }.sortedByDescending { it.first }
    }

    val activePeriod = parsedRanges.firstOrNull { (s, e) -> !today.isBefore(s) && !today.isAfter(e) }
    val latestStart = parsedRanges.firstOrNull()?.first
    val predictedStart = shared.forecast?.predictedStartOn?.let {
        runCatching { LocalDate.parse(it) }.getOrNull()
    }
    val cycleLen = shared.medianCycleLength ?: shared.usualCycleLength

    val statusText = when {
        activePeriod != null -> {
            val dayNum = ChronoUnit.DAYS.between(activePeriod.first, today).toInt() + 1
            "Period active · Day $dayNum"
        }
        predictedStart != null && !predictedStart.isBefore(today) -> {
            val daysUntil = ChronoUnit.DAYS.between(today, predictedStart).toInt()
            if (daysUntil == 0) "Next period estimated today" else "Next period in $daysUntil days"
        }
        latestStart != null && !latestStart.isAfter(today) -> {
            val cycleDay = ChronoUnit.DAYS.between(latestStart, today).toInt() + 1
            "Cycle day $cycleDay"
        }
        else -> "Cycle tracking active"
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "Cycle overview",
            style = MaterialTheme.typography.labelMedium,
            color = LunaraColors.IndigoDeep
        )
        Surface(
            color = LunaraColors.SurfaceSubtle,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, LunaraColors.OutlineSoft),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.titleMedium,
                    color = LunaraColors.IndigoDeep
                )
                shared.forecast?.let { forecast ->
                    Text(
                        text = formatPartnerForecastSummary(forecast),
                        style = MaterialTheme.typography.bodyMedium,
                        color = LunaraColors.InkPrimary
                    )
                }
                val cycleMeta = buildList {
                    if (cycleLen != null) add("Typical cycle: ~$cycleLen days")
                    if (shared.irregularMode) add("Irregular cycle mode")
                }
                if (cycleMeta.isNotEmpty()) {
                    Text(
                        text = cycleMeta.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = LunaraColors.InkSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun PartnerCycleCalendarCard(
    shared: SharedView,
    today: LocalDate
) {
    var displayedMonth by rememberSaveable { mutableStateOf(YearMonth.from(today)) }

    val loggedRanges = remember(shared.periods) {
        shared.periods.mapNotNull { range ->
            val start = runCatching { LocalDate.parse(range.startsOn) }.getOrNull() ?: return@mapNotNull null
            val end = range.endsOn?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                ?: start.plusDays(4)
            start to if (end.isBefore(start)) start else end
        }
    }

    val cycleLen = (shared.medianCycleLength ?: shared.usualCycleLength ?: 28).coerceIn(15, 90)
    val predictedStarts = remember(shared.forecast?.predictedStartOn, cycleLen, displayedMonth) {
        val base = shared.forecast?.predictedStartOn?.let {
            runCatching { LocalDate.parse(it) }.getOrNull()
        } ?: return@remember emptyList<LocalDate>()
        val monthEnd = displayedMonth.atEndOfMonth()
        val starts = mutableListOf<LocalDate>()
        var cursor = base
        var steps = 0
        while (!cursor.isAfter(monthEnd) && steps < 24) {
            starts.add(cursor)
            cursor = cursor.plusDays(cycleLen.toLong())
            steps += 1
        }
        starts
    }

    val windowStart = shared.forecast?.windowStartOn?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    val windowEnd = shared.forecast?.windowEndOn?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

    Surface(
        color = Color.White,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, LunaraColors.OutlineSoft),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { displayedMonth = displayedMonth.minusMonths(1) },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ChevronLeft,
                        contentDescription = "Previous month",
                        tint = LunaraColors.IndigoDeep
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = displayedMonth.format(PartnerMonthFormatter),
                        style = MaterialTheme.typography.titleMedium,
                        color = LunaraColors.IndigoDeep
                    )
                    if (displayedMonth != YearMonth.from(today)) {
                        TextButton(
                            onClick = { displayedMonth = YearMonth.from(today) },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                        ) {
                            Text("Today", style = MaterialTheme.typography.labelMedium, color = LunaraColors.IndigoNight)
                        }
                    }
                }

                IconButton(
                    onClick = { displayedMonth = displayedMonth.plusMonths(1) },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ChevronRight,
                        contentDescription = "Next month",
                        tint = LunaraColors.IndigoDeep
                    )
                }
            }

            Row(modifier = Modifier.fillMaxWidth()) {
                PartnerDayHeaders.forEach { header ->
                    Text(
                        text = header,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelSmall,
                        color = LunaraColors.InkMuted
                    )
                }
            }

            val firstOfMonth = displayedMonth.atDay(1)
            val leadingEmpty = firstOfMonth.dayOfWeek.value % 7
            val daysInMonth = displayedMonth.lengthOfMonth()
            val totalCells = ((leadingEmpty + daysInMonth + 6) / 7) * 7

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                for (rowStart in 0 until totalCells step 7) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        for (offset in 0 until 7) {
                            val cellIndex = rowStart + offset
                            val dayNum = cellIndex - leadingEmpty + 1
                            if (dayNum < 1 || dayNum > daysInMonth) {
                                Spacer(modifier = Modifier.weight(1f).aspectRatio(1f))
                            } else {
                                val date = displayedMonth.atDay(dayNum)
                                val isLogged = loggedRanges.any { (s, e) -> !date.isBefore(s) && !date.isAfter(e) }
                                val isPredicted = !isLogged && predictedStarts.any { s ->
                                    !date.isBefore(s) && !date.isAfter(s.plusDays(4))
                                }
                                val isWindow = !isLogged && !isPredicted &&
                                    windowStart != null && windowEnd != null &&
                                    !date.isBefore(windowStart) && !date.isAfter(windowEnd)
                                val isToday = date == today

                                val bgColor = when {
                                    isLogged -> LunaraColors.PeriodRose
                                    isPredicted -> LunaraColors.PeriodRose.copy(alpha = 0.14f)
                                    isWindow -> LunaraColors.CareSage.copy(alpha = 0.14f)
                                    else -> Color.Transparent
                                }
                                val textColor = when {
                                    isLogged -> Color.White
                                    isPredicted -> LunaraColors.PeriodRose
                                    isToday -> LunaraColors.IndigoDeep
                                    else -> LunaraColors.InkPrimary
                                }

                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .aspectRatio(1f)
                                        .clip(CircleShape)
                                        .background(bgColor)
                                        .then(
                                            if (isPredicted) {
                                                Modifier.drawBehind {
                                                    drawCircle(
                                                        color = LunaraColors.PeriodRose.copy(alpha = 0.65f),
                                                        style = Stroke(
                                                            width = 1.5.dp.toPx(),
                                                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 4f), 0f)
                                                        )
                                                    )
                                                }
                                            } else {
                                                Modifier
                                            }
                                        )
                                        .then(
                                            if (isToday) {
                                                Modifier.border(1.5.dp, LunaraColors.IndigoNight, CircleShape)
                                            } else {
                                                Modifier
                                            }
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = dayNum.toString(),
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = if (isToday || isLogged) FontWeight.SemiBold else FontWeight.Normal,
                                        color = textColor
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PartnerLegendItem(color = LunaraColors.PeriodRose, label = "Period")
                PartnerLegendItem(color = LunaraColors.PeriodRose.copy(alpha = 0.14f), label = "Predicted", borderColor = LunaraColors.PeriodRose)
                PartnerLegendItem(color = Color.Transparent, label = "Today", borderColor = LunaraColors.IndigoNight)
            }
        }
    }
}

@Composable
private fun PartnerLegendItem(
    color: Color,
    label: String,
    borderColor: Color? = null
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(color)
                .then(
                    if (borderColor != null) Modifier.border(1.dp, borderColor, CircleShape) else Modifier
                )
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = LunaraColors.InkSecondary
        )
    }
}
