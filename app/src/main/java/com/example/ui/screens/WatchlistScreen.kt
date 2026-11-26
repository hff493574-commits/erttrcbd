package com.example.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.CandlestickChart
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.MarketSymbol
import com.example.data.PreviewRange
import com.example.data.PriceFormatter
import com.example.data.WsConnectionState
import com.example.ui.MarketUiState
import com.example.ui.components.BrandMarkLogo
import com.example.ui.components.SymbolBadge
import com.example.ui.components.WatchlistPreviewAreaChart
import com.example.ui.theme.PriceTextStyle
import com.example.ui.theme.TvAccentBlue
import com.example.ui.theme.TvBearRed
import com.example.ui.theme.TvBlack
import com.example.ui.theme.TvBorderSubtle
import com.example.ui.theme.TvBullGreen
import com.example.ui.theme.TvDivider
import com.example.ui.theme.TvFlagRed
import com.example.ui.theme.TvPillSurface
import com.example.ui.theme.TvSurfaceElevated
import com.example.ui.theme.TvTextPrimary
import com.example.ui.theme.TvTextSecondary

@Composable
fun WatchlistScreen(
    state: MarketUiState,
    onSymbolClick: (symbolId: String, openChart: Boolean) -> Unit,
    onToggleFlagFilter: () -> Unit,
    onToggleSymbolFlag: (String) -> Unit,
    onRemoveSymbol: (String) -> Unit,
    onSelectWatchlist: (String) -> Unit,
    onOpenAddList: () -> Unit,
    onDismissAddList: () -> Unit,
    onCreateWatchlist: (String) -> Unit,
    onOpenSearch: () -> Unit,
    onRefreshQuotes: () -> Unit,
    onOpenApiKeyDialog: () -> Unit,
    onSelectPreviewRange: (PreviewRange) -> Unit,
    onOpenFullChart: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(TvBlack)
            .statusBarsPadding(),
    ) {
        val isExpanded = maxWidth >= 680.dp

        if (isExpanded) {
            Row(modifier = Modifier.fillMaxSize()) {
                WatchlistPane(
                    state = state,
                    isSplitLayout = true,
                    onSymbolClick = { id -> onSymbolClick(id, false) },
                    onToggleFlagFilter = onToggleFlagFilter,
                    onToggleSymbolFlag = onToggleSymbolFlag,
                    onRemoveSymbol = onRemoveSymbol,
                    onSelectWatchlist = onSelectWatchlist,
                    onOpenAddList = onOpenAddList,
                    onOpenSearch = onOpenSearch,
                    onRefreshQuotes = onRefreshQuotes,
                    onOpenApiKeyDialog = onOpenApiKeyDialog,
                    modifier = Modifier
                        .weight(0.42f)
                        .fillMaxHeight(),
                )
                VerticalDivider(color = TvDivider, thickness = 1.dp)
                SymbolOverviewPane(
                    state = state,
                    onSelectPreviewRange = onSelectPreviewRange,
                    onOpenFullChart = onOpenFullChart,
                    modifier = Modifier
                        .weight(0.58f)
                        .fillMaxHeight(),
                )
            }
        } else {
            WatchlistPane(
                state = state,
                isSplitLayout = false,
                onSymbolClick = { id -> onSymbolClick(id, true) },
                onToggleFlagFilter = onToggleFlagFilter,
                onToggleSymbolFlag = onToggleSymbolFlag,
                onRemoveSymbol = onRemoveSymbol,
                onSelectWatchlist = onSelectWatchlist,
                onOpenAddList = onOpenAddList,
                onOpenSearch = onOpenSearch,
                onRefreshQuotes = onRefreshQuotes,
                onOpenApiKeyDialog = onOpenApiKeyDialog,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    if (state.isAddListOpen) {
        AddWatchlistDialog(
            onDismiss = onDismissAddList,
            onCreate = onCreateWatchlist,
        )
    }
}

@Composable
private fun WatchlistPane(
    state: MarketUiState,
    isSplitLayout: Boolean,
    onSymbolClick: (String) -> Unit,
    onToggleFlagFilter: () -> Unit,
    onToggleSymbolFlag: (String) -> Unit,
    onRemoveSymbol: (String) -> Unit,
    onSelectWatchlist: (String) -> Unit,
    onOpenAddList: () -> Unit,
    onOpenSearch: () -> Unit,
    onRefreshQuotes: () -> Unit,
    onOpenApiKeyDialog: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var listMenuExpanded by remember { mutableStateOf(false) }
    var topMoreMenuExpanded by remember { mutableStateOf(false) }

    Column(modifier = modifier.background(TvBlack)) {
        // Top Header Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Box {
                IconButton(
                    onClick = { topMoreMenuExpanded = true },
                    modifier = Modifier.testTag("watchlist_more_button"),
                ) {
                    if (state.isRefreshingQuotes) {
                        CircularProgressIndicator(
                            color = TvTextPrimary,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.MoreHoriz,
                            contentDescription = stringResource(R.string.watchlist_lists_menu_cd),
                            tint = TvTextPrimary,
                        )
                    }
                }
                DropdownMenu(
                    expanded = topMoreMenuExpanded,
                    onDismissRequest = { topMoreMenuExpanded = false },
                    containerColor = TvSurfaceElevated,
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.watchlist_refresh_cd), color = TvTextPrimary) },
                        leadingIcon = { Icon(Icons.Outlined.Refresh, null, tint = TvTextPrimary) },
                        onClick = {
                            topMoreMenuExpanded = false
                            onRefreshQuotes()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.api_key_change), color = TvTextPrimary) },
                        leadingIcon = { Icon(Icons.Outlined.Key, null, tint = TvTextPrimary) },
                        onClick = {
                            topMoreMenuExpanded = false
                            onOpenApiKeyDialog()
                        },
                    )
                }
            }

            // Center Brand Logo + Live LSE WebSocket dot
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BrandMarkLogo(tint = TvTextPrimary)
                val dotColor = when (state.wsConnectionState) {
                    WsConnectionState.AUTHENTICATED -> TvBullGreen
                    WsConnectionState.CONNECTING -> TvAccentBlue
                    WsConnectionState.ERROR -> TvBearRed
                    WsConnectionState.DISCONNECTED -> TvTextSecondary
                }
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                        .clickable(onClick = onOpenApiKeyDialog),
                )
            }

            IconButton(
                onClick = onOpenSearch,
                modifier = Modifier.testTag("watchlist_search_button"),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Search,
                    contentDescription = stringResource(R.string.watchlist_search_cd),
                    tint = TvTextPrimary,
                )
            }
        }

        // Sub-header row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box {
                IconButton(
                    onClick = { listMenuExpanded = true },
                    modifier = Modifier
                        .size(36.dp)
                        .testTag("watchlist_menu_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Menu,
                        contentDescription = stringResource(R.string.watchlist_lists_menu_cd),
                        tint = TvTextPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                DropdownMenu(
                    expanded = listMenuExpanded,
                    onDismissRequest = { listMenuExpanded = false },
                    containerColor = TvSurfaceElevated,
                ) {
                    state.watchlists.forEach { group ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "${group.name} (${group.symbols.size})",
                                    color = if (group.id == state.activeWatchlistId) TvTextPrimary else TvTextSecondary,
                                    fontWeight = if (group.id == state.activeWatchlistId) FontWeight.SemiBold else FontWeight.Normal,
                                )
                            },
                            onClick = {
                                listMenuExpanded = false
                                onSelectWatchlist(group.id)
                            },
                        )
                    }
                    HorizontalDivider(color = TvDivider)
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.api_key_change), color = TvTextPrimary) },
                        leadingIcon = { Icon(Icons.Outlined.Key, null, tint = TvTextPrimary) },
                        onClick = {
                            listMenuExpanded = false
                            onOpenApiKeyDialog()
                        },
                    )
                }
            }

            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(20.dp)
                    .background(TvDivider),
            )

            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (state.filterFlaggedOnly) TvFlagRed.copy(alpha = 0.22f) else Color.Transparent)
                    .clickable(onClick = onToggleFlagFilter)
                    .testTag("watchlist_flag_filter_button"),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.Bookmark,
                    contentDescription = stringResource(R.string.watchlist_flag_filter_cd),
                    tint = if (state.filterFlaggedOnly) TvFlagRed else TvFlagRed.copy(alpha = 0.85f),
                    modifier = Modifier.size(20.dp),
                )
            }

            state.watchlists.forEach { group ->
                val isSelected = group.id == state.activeWatchlistId
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isSelected) TvPillSurface else TvSurfaceElevated)
                        .border(
                            width = if (isSelected) 1.dp else 0.dp,
                            color = if (isSelected) TvBorderSubtle else Color.Transparent,
                            shape = RoundedCornerShape(8.dp),
                        )
                        .clickable { onSelectWatchlist(group.id) }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                        .testTag("watchlist_tab_${group.id}"),
                ) {
                    Text(
                        text = group.name,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (isSelected) TvTextPrimary else TvTextSecondary,
                    )
                }
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(TvSurfaceElevated)
                    .clickable(onClick = onOpenAddList)
                    .padding(horizontal = 14.dp, vertical = 8.dp)
                    .testTag("watchlist_add_list_button"),
            ) {
                Text(
                    text = stringResource(R.string.watchlist_add_list),
                    style = MaterialTheme.typography.labelLarge,
                    color = TvTextPrimary,
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        HorizontalDivider(color = TvDivider, thickness = 0.75.dp)

        val symbols = state.displayedSymbols
        if (symbols.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(32.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(
                        if (state.filterFlaggedOnly) R.string.watchlist_empty_flagged
                        else R.string.watchlist_empty_list
                    ),
                    color = TvTextSecondary,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .testTag("watchlist_lazy_column"),
            ) {
                items(symbols, key = { it.id }) { symbol ->
                    WatchlistSymbolRow(
                        symbol = symbol,
                        isSelected = isSplitLayout && symbol.id == state.selectedSymbol.id,
                        onClick = { onSymbolClick(symbol.id) },
                        onToggleFlag = { onToggleSymbolFlag(symbol.id) },
                        onRemove = { onRemoveSymbol(symbol.id) },
                    )
                    HorizontalDivider(
                        color = TvDivider,
                        thickness = 0.75.dp,
                        modifier = Modifier.padding(start = 16.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WatchlistSymbolRow(
    symbol: MarketSymbol,
    isSelected: Boolean,
    onClick: () -> Unit,
    onToggleFlag: () -> Unit,
    onRemove: () -> Unit,
) {
    var contextMenuExpanded by remember { mutableStateOf(false) }

    val priceColor = when (symbol.lastTickDirection) {
        1 -> TvBullGreen
        -1 -> TvBearRed
        else -> TvTextPrimary
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (isSelected) TvSurfaceElevated else Color.Transparent)
            .combinedClickable(
                onClick = onClick,
                onLongClick = { contextMenuExpanded = true },
            )
            .testTag("watchlist_row_${symbol.displayTicker}"),
    ) {
        if (symbol.isFlagged) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .width(5.dp)
                    .height(14.dp)
                    .clip(RoundedCornerShape(topEnd = 3.dp, bottomEnd = 3.dp))
                    .background(TvFlagRed),
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SymbolBadge(
                ticker = symbol.displayTicker,
                badgeStyle = symbol.badgeStyle,
                size = 38.dp,
            )

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = symbol.displayTicker,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = TvTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = symbol.name,
                    style = MaterialTheme.typography.bodySmall,
                    color = TvTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = PriceFormatter.formatPrice(symbol.lastPrice, symbol.decimals),
                    style = PriceTextStyle.copy(fontSize = 15.sp),
                    color = if (symbol.lastPrice != null) priceColor else TvTextPrimary,
                    maxLines = 1,
                )
                Spacer(modifier = Modifier.height(3.dp))
                val changeColor = if (symbol.isPositive) TvBullGreen else TvBearRed
                val changeStr = PriceFormatter.formatSignedChange(symbol.change, symbol.decimals)
                val pctStr = PriceFormatter.formatSignedPercent(symbol.changePercent)
                Text(
                    text = if (pctStr.isNotEmpty()) "$changeStr  $pctStr" else changeStr,
                    style = PriceTextStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium),
                    color = if (symbol.lastPrice != null) changeColor else TvTextSecondary,
                    maxLines = 1,
                )
            }
        }

        DropdownMenu(
            expanded = contextMenuExpanded,
            onDismissRequest = { contextMenuExpanded = false },
            containerColor = TvSurfaceElevated,
        ) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.watchlist_flag_toggle), color = TvTextPrimary) },
                leadingIcon = {
                    Icon(
                        imageVector = if (symbol.isFlagged) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                        contentDescription = null,
                        tint = TvFlagRed,
                    )
                },
                onClick = {
                    contextMenuExpanded = false
                    onToggleFlag()
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.watchlist_remove_symbol), color = TvBearRed) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = null,
                        tint = TvBearRed,
                    )
                },
                onClick = {
                    contextMenuExpanded = false
                    onRemove()
                },
            )
        }
    }
}

@Composable
private fun SymbolOverviewPane(
    state: MarketUiState,
    onSelectPreviewRange: (PreviewRange) -> Unit,
    onOpenFullChart: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val symbol = state.selectedSymbol
    val changeColor = if (symbol.isPositive) TvBullGreen else TvBearRed

    Column(
        modifier = modifier
            .background(TvBlack)
            .padding(horizontal = 20.dp, vertical = 14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SymbolBadge(
                ticker = symbol.displayTicker,
                badgeStyle = symbol.badgeStyle,
                size = 36.dp,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = symbol.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = TvTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "${symbol.displayTicker} • ${symbol.exchange}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TvTextSecondary,
                    )
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(
                                if (state.wsConnectionState == WsConnectionState.AUTHENTICATED) TvBullGreen
                                else TvTextSecondary
                            ),
                    )
                }
            }
            IconButton(
                onClick = onOpenFullChart,
                modifier = Modifier.testTag("overview_open_chart_icon"),
            ) {
                Icon(
                    imageVector = Icons.Outlined.CandlestickChart,
                    contentDescription = stringResource(R.string.watchlist_open_chart),
                    tint = TvTextPrimary,
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = PriceFormatter.formatPrice(symbol.lastPrice, symbol.decimals),
                style = PriceTextStyle.copy(fontSize = 32.sp, fontWeight = FontWeight.Bold),
                color = TvTextPrimary,
            )
            Text(
                text = symbol.currency,
                style = MaterialTheme.typography.labelMedium,
                color = TvTextSecondary,
                modifier = Modifier.padding(bottom = 5.dp),
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "${PriceFormatter.formatSignedChange(symbol.change, symbol.decimals)}  ${PriceFormatter.formatSignedPercent(symbol.changePercent)}",
                style = PriceTextStyle.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
                color = if (symbol.lastPrice != null) changeColor else TvTextSecondary,
            )
            Text(
                text = stringResource(R.string.watchlist_today),
                style = MaterialTheme.typography.bodySmall,
                color = TvTextSecondary,
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(8.dp))
                .background(TvBlack),
        ) {
            WatchlistPreviewAreaChart(
                candles = state.previewCandles,
                isPositive = symbol.isPositive,
                decimals = symbol.decimals,
                modifier = Modifier.fillMaxSize(),
            )
            if (state.isPreviewLoading && state.previewCandles.isEmpty()) {
                CircularProgressIndicator(
                    color = TvBullGreen,
                    strokeWidth = 2.dp,
                    modifier = Modifier
                        .size(26.dp)
                        .align(Alignment.Center),
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            PreviewRange.entries.forEach { range ->
                val selected = range == state.previewRange
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (selected) TvPillSurface else Color.Transparent)
                        .clickable { onSelectPreviewRange(range) }
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                        .testTag("preview_range_${range.name}"),
                ) {
                    Text(
                        text = range.label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (selected) TvTextPrimary else TvTextSecondary,
                    )
                }
            }
            Spacer(modifier = Modifier.weight(1f))
            IconButton(
                onClick = onOpenFullChart,
                modifier = Modifier.size(36.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Fullscreen,
                    contentDescription = stringResource(R.string.watchlist_open_chart),
                    tint = TvTextPrimary,
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(TvTextPrimary)
                .clickable(onClick = onOpenFullChart)
                .padding(vertical = 13.dp)
                .testTag("overview_open_chart_button"),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(R.string.watchlist_open_chart),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = TvBlack,
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(TvSurfaceElevated)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            OverviewStatItem(
                label = stringResource(R.string.stat_open),
                value = PriceFormatter.formatPrice(symbol.dayOpen, symbol.decimals),
            )
            OverviewStatItem(
                label = stringResource(R.string.stat_high),
                value = PriceFormatter.formatPrice(symbol.dayHigh, symbol.decimals),
            )
            OverviewStatItem(
                label = stringResource(R.string.stat_low),
                value = PriceFormatter.formatPrice(symbol.dayLow, symbol.decimals),
            )
            OverviewStatItem(
                label = stringResource(R.string.stat_prev_close),
                value = PriceFormatter.formatPrice(symbol.previousClose, symbol.decimals),
            )
        }
    }
}

@Composable
private fun OverviewStatItem(label: String, value: String) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TvTextSecondary,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = PriceTextStyle.copy(fontSize = 13.sp),
            color = TvTextPrimary,
        )
    }
}

@Composable
private fun AddWatchlistDialog(
    onDismiss: () -> Unit,
    onCreate: (String) -> Unit,
) {
    var name by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = TvSurfaceElevated,
        title = {
            Text(
                text = stringResource(R.string.watchlist_new_list_title),
                color = TvTextPrimary,
                style = MaterialTheme.typography.titleMedium,
            )
        },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                placeholder = {
                    Text(
                        text = stringResource(R.string.watchlist_new_list_hint),
                        color = TvTextSecondary,
                    )
                },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = TvTextPrimary,
                    unfocusedBorderColor = TvBorderSubtle,
                    focusedTextColor = TvTextPrimary,
                    unfocusedTextColor = TvTextPrimary,
                    cursorColor = TvTextPrimary,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("add_list_name_input"),
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onCreate(name) },
                enabled = name.trim().isNotEmpty(),
                modifier = Modifier.testTag("add_list_confirm_button"),
            ) {
                Text(
                    text = stringResource(R.string.watchlist_create),
                    color = if (name.trim().isNotEmpty()) TvTextPrimary else TvTextSecondary,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = stringResource(R.string.watchlist_cancel),
                    color = TvTextSecondary,
                )
            }
        },
    )
}
