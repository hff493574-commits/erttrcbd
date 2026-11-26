package com.example

import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.ShowChart
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.AppTab
import com.example.ui.MarketViewModel
import com.example.ui.components.ApiKeyOnboardingDialog
import com.example.ui.components.ChartSettingsDialog
import com.example.ui.components.DrawingSettingsDialog
import com.example.ui.components.PriceAlertDialog
import com.example.ui.components.SymbolSearchDialog
import com.example.ui.screens.ChartScreen
import com.example.ui.screens.WatchlistScreen
import com.example.ui.theme.ChartPulseTheme
import com.example.ui.theme.TvBlack
import com.example.ui.theme.TvDivider
import com.example.ui.theme.TvTextPrimary
import com.example.ui.theme.TvTextSecondary

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.BLACK),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.BLACK),
        )
        setContent {
            ChartPulseTheme {
                ChartPulseApp()
            }
        }
    }
}

@Composable
fun ChartPulseApp(
    viewModel: MarketViewModel = viewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    BackHandler(enabled = state.isFullscreen || state.activeTab == AppTab.CHART) {
        if (state.isFullscreen) {
            viewModel.toggleFullscreen()
        } else {
            viewModel.selectTab(AppTab.WATCHLIST)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TvBlack),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            when (state.activeTab) {
                AppTab.WATCHLIST -> WatchlistScreen(
                    state = state,
                    onSymbolClick = { symbolId, openChart ->
                        viewModel.selectSymbolFromWatchlist(symbolId, openChart)
                    },
                    onToggleFlagFilter = viewModel::toggleFlagFilter,
                    onToggleSymbolFlag = viewModel::toggleSymbolFlag,
                    onRemoveSymbol = viewModel::removeSymbolFromActiveWatchlist,
                    onSelectWatchlist = viewModel::selectWatchlist,
                    onOpenAddList = { viewModel.openAddListDialog(true) },
                    onDismissAddList = { viewModel.openAddListDialog(false) },
                    onCreateWatchlist = viewModel::createWatchlist,
                    onOpenSearch = { viewModel.openSearch(true) },
                    onRefreshQuotes = { viewModel.refreshAllQuotes(silent = false) },
                    onOpenApiKeyDialog = { viewModel.openApiKeyDialog(true) },
                    onSelectPreviewRange = viewModel::selectPreviewRange,
                    onOpenFullChart = { viewModel.selectTab(AppTab.CHART) },
                )

                AppTab.CHART -> ChartScreen(
                    state = state,
                    onSelectSymbol = viewModel::selectSymbolInChart,
                    onSelectTimeframe = viewModel::selectTimeframe,
                    onAddCustomTimeframe = viewModel::addCustomTimeframe,
                    onRemoveCustomTimeframe = viewModel::removeCustomTimeframe,
                    onLoadOlderHistory = viewModel::loadOlderHistoricalData,
                    onSelectChartStyle = viewModel::updateChartStyle,
                    onUpdateIndicators = viewModel::updateIndicators,
                    onCrosshairTimeChanged = viewModel::updateHoveredCandle,
                    onCrosshairScrub = viewModel::updateHoveredCandleByScrub,
                    onDismissTooltip = viewModel::dismissHoveredCandle,
                    onSelectDrawingTool = viewModel::selectDrawingTool,
                    onCycleMagnetMode = viewModel::cycleMagnetMode,
                    onToggleAngleLock = viewModel::toggleTrendlineAngleLock,
                    onSelectDrawingColor = viewModel::selectDrawingColor,
                    onCycleDrawingStrokeWidth = viewModel::cycleDrawingStrokeWidth,
                    onToggleDrawingToolbar = viewModel::toggleDrawingToolbarVisible,
                    onToggleDrawingsVisible = viewModel::toggleDrawingsVisible,
                    onAddDrawing = viewModel::addDrawing,
                    onSelectDrawing = viewModel::selectDrawing,
                    onUpdateDrawingLive = viewModel::updateDrawingLive,
                    onCommitDrawingEdit = { viewModel.commitDrawingUpdate(it, closeDialog = false) },
                    onOpenDrawingSettings = viewModel::openDrawingSettings,
                    onUpdateSelectedDrawingColor = viewModel::updateSelectedDrawingColor,
                    onCycleSelectedDrawingWidth = viewModel::cycleSelectedDrawingWidth,
                    onCycleSelectedDrawingLineStyle = viewModel::cycleSelectedDrawingLineStyle,
                    onToggleLockSelectedDrawing = viewModel::toggleLockSelectedDrawing,
                    onDeleteSelectedDrawing = viewModel::deleteSelectedDrawing,
                    onUndoDrawing = viewModel::undoDrawing,
                    onRedoDrawing = viewModel::redoDrawing,
                    onClearAllDrawings = viewModel::clearAllDrawingsForActiveChart,
                    onOpenAlerts = { viewModel.openAlertsDialog(true) },
                    onDismissAlertBanner = viewModel::dismissTriggeredAlertBanner,
                    onFitChart = viewModel::triggerFitChart,
                    onRefreshChart = { viewModel.loadActiveChart(forceNetwork = true) },
                    onOpenSettings = { viewModel.openSettings(true) },
                    onToggleFullscreen = viewModel::toggleFullscreen,
                )
            }
        }

        if (!state.isFullscreen) {
            TradingViewBottomBar(
                activeTab = state.activeTab,
                onSelectTab = viewModel::selectTab,
            )
        }
    }

    // First-launch or manual LSE API Key Onboarding Dialog
    if (state.requiresApiKeyOnboarding || state.isApiKeyDialogOpen) {
        ApiKeyOnboardingDialog(
            initialKey = state.apiKey,
            isFirstLaunch = state.requiresApiKeyOnboarding,
            isVerifying = state.isVerifyingApiKey,
            error = state.apiKeyError,
            onVerifyAndSave = { key -> viewModel.verifyAndSaveApiKey(key, skipVerification = false) },
            onSaveWithoutVerify = { key -> viewModel.verifyAndSaveApiKey(key, skipVerification = true) },
            onDismiss = { viewModel.openApiKeyDialog(false) },
        )
    }

    if (state.isSettingsOpen) {
        ChartSettingsDialog(
            initialSettings = state.chartSettings,
            wsConnectionState = state.wsConnectionState,
            onDismiss = { viewModel.openSettings(false) },
            onApply = viewModel::updateChartSettings,
            onOpenApiKeySettings = { viewModel.openApiKeyDialog(true) },
        )
    }

    state.editingDrawing?.let { editing ->
        DrawingSettingsDialog(
            initialDrawing = editing,
            initialTab = state.editingDrawingInitialTab,
            decimals = state.effectiveDecimals,
            timezone = state.chartSettings.timezone,
            onDismiss = viewModel::closeDrawingSettings,
            onApply = { updated -> viewModel.commitDrawingUpdate(updated, closeDialog = true) },
        )
    }

    if (state.isAlertsDialogOpen) {
        PriceAlertDialog(
            symbol = state.selectedSymbol,
            alerts = state.activeSymbolAlerts,
            onAddAlert = viewModel::addPriceAlert,
            onRemoveAlert = viewModel::removePriceAlert,
            onDismiss = { viewModel.openAlertsDialog(false) },
        )
    }

    if (state.isSearchOpen) {
        SymbolSearchDialog(
            query = state.searchQuery,
            marketFilter = state.searchMarketFilter,
            results = state.searchResults,
            existingLseKeys = state.activeWatchlist.symbols
                .map { "${it.lseMarket}:${it.lseSymbol}".uppercase() }
                .toSet(),
            isSearching = state.isSearching,
            isCatalogLoading = state.isCatalogLoading,
            catalogSymbolCount = state.catalogSymbolCount,
            catalogSyncStatus = state.catalogSyncStatus,
            error = state.searchError,
            onQueryChange = viewModel::updateSearchQuery,
            onMarketFilterChange = viewModel::updateSearchMarketFilter,
            onRetryCatalogSync = viewModel::retryCatalogSync,
            onAddSymbol = { candidate, openChart ->
                viewModel.addSearchedSymbol(candidate, openChart)
            },
            onDismiss = { viewModel.openSearch(false) },
        )
    }
}

@Composable
private fun TradingViewBottomBar(
    activeTab: AppTab,
    onSelectTab: (AppTab) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(TvBlack)
            .navigationBarsPadding(),
    ) {
        HorizontalDivider(color = TvDivider, thickness = 0.75.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BottomBarItem(
                label = stringResource(R.string.nav_watchlist),
                selectedIcon = Icons.Filled.Bookmark,
                unselectedIcon = Icons.Outlined.BookmarkBorder,
                selected = activeTab == AppTab.WATCHLIST,
                testTag = "nav_tab_watchlist",
                onClick = { onSelectTab(AppTab.WATCHLIST) },
                modifier = Modifier.weight(1f),
            )
            BottomBarItem(
                label = stringResource(R.string.nav_chart),
                selectedIcon = Icons.Filled.ShowChart,
                unselectedIcon = Icons.Outlined.ShowChart,
                selected = activeTab == AppTab.CHART,
                testTag = "nav_tab_chart",
                onClick = { onSelectTab(AppTab.CHART) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun BottomBarItem(
    label: String,
    selectedIcon: ImageVector,
    unselectedIcon: ImageVector,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .height(56.dp)
            .clickable(onClick = onClick)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = if (selected) selectedIcon else unselectedIcon,
            contentDescription = label,
            tint = if (selected) TvTextPrimary else TvTextSecondary,
            modifier = Modifier.size(23.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) TvTextPrimary else TvTextSecondary,
        )
    }
}
