package com.lunara.tracker.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.WbTwilight
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lunara.tracker.ui.components.CycleSettingsSheet
import com.lunara.tracker.ui.components.DayLogSheet
import com.lunara.tracker.ui.screens.CalendarScreen
import com.lunara.tracker.ui.screens.PartnerScreen
import com.lunara.tracker.ui.screens.TodayScreen
import com.lunara.tracker.ui.screens.WelcomeScreen
import com.lunara.tracker.ui.theme.LunaraColors
import com.lunara.tracker.viewmodel.TrackerViewModel
import kotlinx.coroutines.launch
import java.time.LocalDate

private enum class LunaraTab(val label: String, val icon: ImageVector) {
    TODAY("Today", Icons.Outlined.WbTwilight),
    CALENDAR("Calendar", Icons.Outlined.CalendarMonth),
    PARTNER("Partner", Icons.Outlined.FavoriteBorder)
}

@Composable
fun LunaraApp(
    viewModel: TrackerViewModel
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var showWelcome by rememberSaveable { mutableStateOf(true) }
    var activeTab by rememberSaveable { mutableStateOf(LunaraTab.TODAY) }
    var editingDateIso by rememberSaveable { mutableStateOf<String?>(null) }
    var showSettings by rememberSaveable { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    if (showWelcome) {
        WelcomeScreen(
            hasExistingLogs = uiState.logs.isNotEmpty(),
            onContinue = { showWelcome = false }
        )
        return
    }

    Scaffold(
        containerColor = LunaraColors.MoonCream,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            NavigationBar(
                containerColor = LunaraColors.SurfaceWhite
            ) {
                LunaraTab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = activeTab == tab,
                        onClick = { activeTab = tab },
                        icon = {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = tab.label
                            )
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
                    onTogglePeriodToday = {
                        viewModel.togglePeriodToday()
                    },
                    onEditDate = { date -> editingDateIso = date.toString() },
                    onDeleteDate = { date ->
                        viewModel.deleteLog(date)
                        scope.launch { snackbarHostState.showSnackbar("Log deleted") }
                    },
                    onOpenSettings = { showSettings = true }
                )

                LunaraTab.CALENDAR -> CalendarScreen(
                    uiState = uiState,
                    onEditDate = { date -> editingDateIso = date.toString() },
                    onDeleteDate = { date ->
                        viewModel.deleteLog(date)
                        scope.launch { snackbarHostState.showSnackbar("Log deleted") }
                    }
                )

                LunaraTab.PARTNER -> PartnerScreen(
                    uiState = uiState,
                    onUpdateShareOptions = viewModel::updateShareOptions,
                    onImportCode = viewModel::importPartnerCode,
                    onLoadDemoSnapshot = {
                        viewModel.loadDemoPartnerSnapshot()
                        scope.launch { snackbarHostState.showSnackbar("Loaded demo partner snapshot") }
                    },
                    onClearPartnerSnapshot = {
                        viewModel.clearPartnerSnapshot()
                        scope.launch { snackbarHostState.showSnackbar("Partner snapshot cleared") }
                    },
                    onDismissError = viewModel::dismissPartnerError,
                    onCodeCopied = {
                        scope.launch { snackbarHostState.showSnackbar("Share code copied") }
                    }
                )
            }
        }
    }

    val editingDate = editingDateIso?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    if (editingDate != null) {
        DayLogSheet(
            date = editingDate,
            existingLog = uiState.logs[editingDate],
            onDismiss = { editingDateIso = null },
            onSave = { log ->
                viewModel.saveLog(log)
                editingDateIso = null
                scope.launch { snackbarHostState.showSnackbar("Log saved") }
            },
            onDelete = { date ->
                viewModel.deleteLog(date)
                editingDateIso = null
                scope.launch { snackbarHostState.showSnackbar("Log deleted") }
            }
        )
    }

    if (showSettings) {
        CycleSettingsSheet(
            settings = uiState.settings,
            onDismiss = { showSettings = false },
            onSave = { updated ->
                viewModel.updateSettings(updated)
                showSettings = false
                scope.launch { snackbarHostState.showSnackbar("Cycle defaults updated") }
            }
        )
    }
}
