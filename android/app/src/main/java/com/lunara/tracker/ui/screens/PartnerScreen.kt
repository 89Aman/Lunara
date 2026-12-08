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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lunara.tracker.domain.CycleForecastEngine
import com.lunara.tracker.model.CareProduct
import com.lunara.tracker.model.PartnerForecast
import com.lunara.tracker.model.ShareRecord
import com.lunara.tracker.ui.theme.LunaraColors
import com.lunara.tracker.ui.theme.rememberLunaraLayout
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.widthIn
import com.lunara.tracker.viewmodel.TrackerUiState
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val PartnerDateFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.getDefault())

private val KnownCareCategories = listOf(
    "chocolate" to "Dark chocolate",
    "pads" to "Sanitary pads",
    "heat" to "Hot water bag"
)

@Composable
fun PartnerScreen(
    uiState: TrackerUiState,
    onCreateShare: (showWindow: Boolean, showCare: Boolean, supportRequest: String?) -> Unit,
    onUpdateShare: (shareId: String, showWindow: Boolean, showCare: Boolean, supportRequest: String?) -> Unit,
    onRevokeShare: (shareId: String) -> Unit,
    onToggleCareCategoryHidden: (category: String, hidden: Boolean) -> Unit,
    onRedeemInvite: (String) -> Unit,
    onRefreshPartnerView: () -> Unit,
    onLeavePartnerShare: () -> Unit,
    onInviteCopied: () -> Unit,
    onOpenExternalUrl: ((title: String, url: String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    // Default to Partner Care mode if already viewing a shared connection.
    var selectedMode by rememberSaveable(uiState.activePartnerShareId != null) {
        mutableStateOf(if (uiState.activePartnerShareId != null) 1 else 0)
    }

    // All three owner sharing toggles default OFF per privacy spec.
    var showWindow by rememberSaveable { mutableStateOf(false) }
    var includeSupportRequest by rememberSaveable { mutableStateOf(false) }
    var supportRequestDraft by rememberSaveable { mutableStateOf("") }
    var showCare by rememberSaveable { mutableStateOf(false) }
    var inviteInput by rememberSaveable { mutableStateOf("") }

    val pendingShares = uiState.shares.filter { it.isPending }
    val activeShares = uiState.shares.filter { it.isActive }
    val previewForecast = CycleForecastEngine.toPartnerForecast(uiState.forecast)

    val layout = rememberLunaraLayout()

    Box(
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
            verticalArrangement = Arrangement.spacedBy(layout.sectionSpacing)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Sharing & Partner Care",
                        style = MaterialTheme.typography.headlineMedium,
                        color = LunaraColors.IndigoDeep
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FilterChip(
                            selected = selectedMode == 0,
                            onClick = { selectedMode = 0 },
                            label = {
                                Text(
                                    text = "Share My Cycle",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        )
                        FilterChip(
                            selected = selectedMode == 1,
                            onClick = { selectedMode = 1 },
                            label = {
                                Text(
                                    text = "Partner Care View",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        )
                    }
                }
            }

        if (selectedMode == 0) {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateContentSize(),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = LunaraColors.SurfaceWhite),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text(
                            text = "New 24-hour Invite",
                            style = MaterialTheme.typography.titleLarge,
                            color = LunaraColors.InkPrimary
                        )

                        ShareToggleRow(
                            title = "Forecast view",
                            subtitle = "Estimated next start only. Historical dates are never shared.",
                            checked = showWindow,
                            onCheckedChange = { showWindow = it }
                        )
                        ShareToggleRow(
                            title = "Owner-written support request",
                            subtitle = "Short note (1–500 characters) written by you.",
                            checked = includeSupportRequest,
                            onCheckedChange = { includeSupportRequest = it }
                        )
                        AnimatedVisibility(visible = includeSupportRequest) {
                            OutlinedTextField(
                                value = supportRequestDraft,
                                onValueChange = { supportRequestDraft = it.take(500) },
                                label = { Text("Support note (${supportRequestDraft.length}/500)") },
                                placeholder = { Text("e.g. Tea and a quiet evening help on day 1.") },
                                minLines = 2,
                                maxLines = 4,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        ShareToggleRow(
                            title = "Automatic care suggestions",
                            subtitle = "Shows up to 4 Blinkit care links for 7 days after a confirmed period start.",
                            checked = showCare,
                            onCheckedChange = { showCare = it }
                        )

                        val trimmedNote = if (includeSupportRequest) {
                            supportRequestDraft.trim().takeIf { it.isNotEmpty() }
                        } else {
                            null
                        }
                        val canCreate = showWindow || showCare || trimmedNote != null

                        // Partner Preview matching what the partner will see.
                        Surface(
                            color = LunaraColors.SurfaceSubtle,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Partner preview",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = LunaraColors.IndigoDeep
                                )
                                if (!canCreate) {
                                    Text(
                                        text = "Enable at least one option above to preview and create an invite.",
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
                                            text = "Support note: \"$trimmedNote\"",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = LunaraColors.InkPrimary
                                        )
                                    }
                                    if (showCare) {
                                        Text(
                                            text = "Care suggestions: Active only during a confirmed period (within 7 days). Opens Blinkit externally.",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = LunaraColors.CareSage
                                        )
                                    }
                                }
                            }
                        }

                        if (uiState.syncLoading) {
                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth(),
                                color = LunaraColors.IndigoNight,
                                trackColor = LunaraColors.IndigoTint
                            )
                        }

                        if (uiState.syncError != null) {
                            Surface(
                                color = LunaraColors.PeriodRoseTint,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = uiState.syncError,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LunaraColors.PeriodRose,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }

                        if (uiState.statusBanner != null) {
                            Surface(
                                color = LunaraColors.CareSageTint,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = uiState.statusBanner,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LunaraColors.CareSage,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }

                        Button(
                            onClick = { onCreateShare(showWindow, showCare, trimmedNote) },
                            enabled = canCreate && !uiState.syncLoading,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(24.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = LunaraColors.IndigoNight)
                        ) {
                            Text(
                                if (uiState.syncLoading) "Creating 24-hour Invite..."
                                else "Create 24-hour Invite Link"
                            )
                        }

                        val inviteToken = uiState.lastCreatedInviteToken
                        if (inviteToken != null) {
                            val inviteUrl = "lunara://invite?token=$inviteToken"
                            val shareMessage = "Join me on Lunara (expires in 24h):\n$inviteUrl\n\nOr paste this invite code in the Lunara app:\n$inviteToken"
                            Surface(
                                color = LunaraColors.IndigoTint,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "Single-display invite (expires in 24h)",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = LunaraColors.IndigoDeep
                                    )
                                    Text(
                                        text = inviteUrl,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                                        color = LunaraColors.InkPrimary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        OutlinedButton(
                                            onClick = {
                                                copyToClipboard(context, inviteToken)
                                                onInviteCopied()
                                            },
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(20.dp)
                                        ) {
                                            Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.size(6.dp))
                                            Text("Copy Code")
                                        }
                                        Button(
                                            onClick = { shareText(context, shareMessage) },
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(20.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = LunaraColors.IndigoNight)
                                        ) {
                                            Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.size(6.dp))
                                            Text("Share")
                                        }
                                    }
                                    uiState.lastCreatedShareId?.let { createdId ->
                                        TextButton(
                                            onClick = { onRevokeShare(createdId) },
                                            enabled = !uiState.syncLoading,
                                            modifier = Modifier.align(Alignment.End)
                                        ) {
                                            Text(
                                                text = if (uiState.syncLoading) "Cancelling..." else "Cancel Invite",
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

            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = LunaraColors.SurfaceWhite),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Care Suggestion Categories",
                            style = MaterialTheme.typography.titleLarge,
                            color = LunaraColors.InkPrimary
                        )
                        Text(
                            text = "Turn off any category you do not want suggested to your partner.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = LunaraColors.InkSecondary
                        )
                        KnownCareCategories.forEach { (categoryKey, label) ->
                            val isHidden = uiState.carePreferences.hiddenCategories
                                .any { it.equals(categoryKey, ignoreCase = true) }
                            ShareToggleRow(
                                title = label,
                                subtitle = if (isHidden) "Hidden from partner care suggestions" else "Allowed when care consent is on",
                                checked = !isHidden,
                                onCheckedChange = { allowed ->
                                    onToggleCareCategoryHidden(categoryKey, !allowed)
                                }
                            )
                        }
                    }
                }
            }

            if (pendingShares.isNotEmpty()) {
                item {
                    ShareListCard(
                        title = "Pending Invites (${pendingShares.size})",
                        shares = pendingShares,
                        isPending = true,
                        isBusy = uiState.syncLoading,
                        onUpdateShare = onUpdateShare,
                        onRevokeShare = onRevokeShare
                    )
                }
            }

            if (activeShares.isNotEmpty()) {
                item {
                    ShareListCard(
                        title = "Active Partner Connections (${activeShares.size})",
                        shares = activeShares,
                        isPending = false,
                        isBusy = uiState.syncLoading,
                        onUpdateShare = onUpdateShare,
                        onRevokeShare = onRevokeShare
                    )
                }
            }
        } else {
            // Partner View & Care Screen
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateContentSize(),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = LunaraColors.SurfaceWhite),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Partner View & Care",
                                style = MaterialTheme.typography.titleLarge,
                                color = LunaraColors.InkPrimary
                            )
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

                        Text(
                            text = "Partner data is read-only, refreshed on foreground, and never saved to this device.",
                            style = MaterialTheme.typography.bodySmall,
                            color = LunaraColors.InkSecondary
                        )

                        if (uiState.partnerError != null) {
                            Surface(
                                color = LunaraColors.PeriodRoseTint,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = uiState.partnerError,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = LunaraColors.PeriodRose,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }

                        if (uiState.partnerSharedView == null) {
                            OutlinedTextField(
                                value = inviteInput,
                                onValueChange = { inviteInput = it },
                                label = { Text("Paste invite link or code") },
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
                                modifier = Modifier.fillMaxWidth()
                            )
                            Button(
                                onClick = {
                                    onRedeemInvite(inviteInput)
                                    inviteInput = ""
                                },
                                enabled = inviteInput.isNotBlank() && !uiState.partnerLoading,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(24.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = LunaraColors.IndigoNight)
                            ) {
                                Text(if (uiState.partnerLoading) "Connecting..." else "Accept Partner Invite")
                            }
                        } else {
                            val shared = uiState.partnerSharedView
                            if (shared.forecast != null) {
                                Surface(
                                    color = LunaraColors.IndigoTint,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = "Shared Forecast (Planning Estimate)",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = LunaraColors.IndigoDeep
                                        )
                                        Text(
                                            text = formatPartnerForecastSummary(shared.forecast),
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = LunaraColors.InkPrimary
                                        )
                                    }
                                }
                            }

                            if (!shared.supportRequest.isNullOrBlank()) {
                                Surface(
                                    color = LunaraColors.SurfaceSubtle,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = "Support Note",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = LunaraColors.IndigoDeep
                                        )
                                        Text(
                                            text = shared.supportRequest,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = LunaraColors.InkPrimary
                                        )
                                    }
                                }
                            }

                            HorizontalDivider(color = LunaraColors.OutlineSoft)

                            Text(
                                text = "Care Suggestions",
                                style = MaterialTheme.typography.titleMedium,
                                color = LunaraColors.InkPrimary
                            )

                            val care = uiState.partnerSharedCare
                            if (care != null && care.active && care.products.isNotEmpty()) {
                                Text(
                                    text = "A confirmed period is active. Tap any item to open its public Blinkit page externally. Checkout happens on Blinkit.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LunaraColors.InkSecondary
                                )
                                care.products.take(4).forEach { product ->
                                    CareProductCard(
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
                                    text = "No active care suggestions right now. Suggestions appear only with consent during an active confirmed period (within 7 days) and clear automatically when ended or revoked.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LunaraColors.InkSecondary
                                )
                            }

                            OutlinedButton(
                                onClick = onLeavePartnerShare,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(22.dp),
                                border = BorderStroke(1.dp, LunaraColors.PeriodRose)
                            ) {
                                Text("Leave Partner Share", color = LunaraColors.PeriodRose)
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
private fun CareProductCard(
    product: CareProduct,
    onOpenBlinkit: () -> Unit
) {
    Surface(
        color = LunaraColors.CareSageTint,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = product.name,
                    style = MaterialTheme.typography.labelMedium,
                    color = LunaraColors.InkPrimary
                )
                Text(
                    text = "${product.packSize} • ${product.category}",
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
                Spacer(modifier = Modifier.size(4.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                    contentDescription = "Open ${product.name} on Blinkit",
                    tint = LunaraColors.CareSage,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun ShareListCard(
    title: String,
    shares: List<ShareRecord>,
    isPending: Boolean,
    isBusy: Boolean,
    onUpdateShare: (shareId: String, showWindow: Boolean, showCare: Boolean, supportRequest: String?) -> Unit,
    onRevokeShare: (shareId: String) -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = LunaraColors.SurfaceWhite),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = LunaraColors.InkPrimary
            )
            shares.forEach { share ->
                Surface(
                    color = LunaraColors.PeriodRoseTint.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = if (isPending) "Pending invite" else "Active connection",
                            style = MaterialTheme.typography.labelLarge,
                            color = LunaraColors.IndigoDeep
                        )
                        ShareToggleRow(
                            title = "Forecast view",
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
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            border = BorderStroke(1.dp, LunaraColors.PeriodRose)
                        ) {
                            Text(
                                text = when {
                                    isBusy && isPending -> "Cancelling..."
                                    isBusy -> "Stopping..."
                                    isPending -> "Cancel Invite"
                                    else -> "Stop Sharing"
                                },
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
                    style = MaterialTheme.typography.bodyMedium,
                    color = LunaraColors.InkSecondary
                )
            }
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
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
        "Next estimated start: $predicted (range $start – $end)."
    } else {
        "Next estimated start: $predicted."
    }
}

private fun copyToClipboard(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("Lunara Invite Link", text))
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
