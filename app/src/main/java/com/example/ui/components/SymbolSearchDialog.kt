package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.BadgeStyle
import com.example.data.LseWsEndpoint
import com.example.data.SearchSymbolCandidate
import com.example.ui.theme.TvBlack
import com.example.ui.theme.TvBorderSubtle
import com.example.ui.theme.TvBullGreen
import com.example.ui.theme.TvDivider
import com.example.ui.theme.TvPillSurface
import com.example.ui.theme.TvSurfaceElevated
import com.example.ui.theme.TvTextPrimary
import com.example.ui.theme.TvTextSecondary

@Composable
fun SymbolSearchDialog(
    query: String,
    marketFilter: String,
    results: List<SearchSymbolCandidate>,
    existingLseKeys: Set<String>,
    isSearching: Boolean,
    isCatalogLoading: Boolean,
    catalogSymbolCount: Int,
    catalogSyncStatus: String,
    error: String?,
    onQueryChange: (String) -> Unit,
    onMarketFilterChange: (String) -> Unit,
    onRetryCatalogSync: () -> Unit,
    onAddSymbol: (SearchSymbolCandidate, Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val markets = listOf(
        "all" to "All",
        "futures" to "Futures",
        "us_stocks" to "US Stocks",
        "forex" to "Forex",
        "crypto" to "Crypto",
        "uk_stocks" to "UK Stocks",
        "ca_stocks" to "CA Stocks",
        "commodities" to "Commodities",
        "indices" to "Indices",
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 580.dp)
                .border(1.dp, TvBorderSubtle, RoundedCornerShape(16.dp)),
            shape = RoundedCornerShape(16.dp),
            color = TvBlack,
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.search_title),
                            style = MaterialTheme.typography.headlineSmall,
                            color = TvTextPrimary,
                        )
                        val subtitle = when {
                            catalogSyncStatus.isNotBlank() -> catalogSyncStatus
                            isCatalogLoading -> "Syncing LSE Data 3.0 symbols…"
                            catalogSymbolCount > 0 -> "%,d LSE symbols indexed".format(catalogSymbolCount)
                            else -> "Type any ticker or name"
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (isCatalogLoading) {
                                CircularProgressIndicator(
                                    color = TvTextSecondary,
                                    strokeWidth = 1.5.dp,
                                    modifier = Modifier.size(11.dp),
                                )
                            }
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = TvTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("search_close_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.settings_close_cd),
                            tint = TvTextPrimary,
                        )
                    }
                }

                OutlinedTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    placeholder = {
                        Text(
                            text = stringResource(R.string.search_hint),
                            color = TvTextSecondary,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = null,
                            tint = TvTextSecondary,
                        )
                    },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { onQueryChange("") }) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = stringResource(R.string.search_clear_cd),
                                    tint = TvTextSecondary,
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = TvTextPrimary,
                        unfocusedBorderColor = TvBorderSubtle,
                        focusedContainerColor = TvSurfaceElevated,
                        unfocusedContainerColor = TvSurfaceElevated,
                        focusedTextColor = TvTextPrimary,
                        unfocusedTextColor = TvTextPrimary,
                        cursorColor = TvTextPrimary,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .testTag("symbol_search_input"),
                )

                // Always-visible market filter pills covering all LSE asset classes
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    markets.forEach { (marketKey, marketLabel) ->
                        val selected = marketFilter == marketKey
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (selected) TvTextPrimary else TvSurfaceElevated)
                                .clickable { onMarketFilterChange(marketKey) }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                                .testTag("search_market_$marketKey"),
                        ) {
                            Text(
                                text = marketLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (selected) TvBlack else TvTextSecondary,
                            )
                        }
                    }
                }

                if (!error.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(TvSurfaceElevated)
                            .border(1.dp, TvBorderSubtle, RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = error,
                            style = MaterialTheme.typography.labelSmall,
                            color = TvTextSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Box(
                            modifier = Modifier
                                .padding(start = 8.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(TvTextPrimary)
                                .clickable(onClick = onRetryCatalogSync)
                                .padding(horizontal = 9.dp, vertical = 4.dp)
                                .testTag("search_retry_sync_button"),
                        ) {
                            Text(
                                text = stringResource(R.string.chart_retry),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = TvBlack,
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = TvDivider)

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 240.dp, max = 420.dp),
                ) {
                    if ((isSearching || isCatalogLoading) && results.isEmpty()) {
                        Column(
                            modifier = Modifier.align(Alignment.Center),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            CircularProgressIndicator(
                                color = TvTextPrimary,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(26.dp),
                            )
                            Text(
                                text = if (isCatalogLoading) "Loading all LSE symbols..." else "Searching...",
                                style = MaterialTheme.typography.bodySmall,
                                color = TvTextSecondary,
                            )
                        }
                    } else {
                        LazyColumn(modifier = Modifier.fillMaxWidth()) {
                            items(results, key = { "${it.lseMarket}:${it.lseSymbol}" }) { candidate ->
                                val alreadyAdded = existingLseKeys.contains(
                                    "${candidate.lseMarket}:${candidate.lseSymbol}".uppercase()
                                )
                                SearchCandidateRow(
                                    candidate = candidate,
                                    alreadyAdded = alreadyAdded,
                                    onAddSymbol = onAddSymbol,
                                )
                                HorizontalDivider(color = TvDivider)
                            }

                            // Direct custom LSE symbol add fallback if exact symbol isn't already in results
                            val cleanTyped = query.trim().uppercase()
                            if (cleanTyped.isNotEmpty() &&
                                results.none {
                                    it.lseSymbol.equals(cleanTyped, ignoreCase = true) ||
                                        it.displayTicker.equals(cleanTyped, ignoreCase = true)
                                }
                            ) {
                                val targetMarket = if (marketFilter == "all") "us_stocks" else marketFilter
                                val customWs = when (targetMarket) {
                                    "futures", "cme" -> LseWsEndpoint.CME
                                    "forex" -> LseWsEndpoint.CHICAGO
                                    "crypto", "uk_stocks" -> LseWsEndpoint.LONDON
                                    "ca_stocks" -> LseWsEndpoint.TSX
                                    else -> LseWsEndpoint.DATA
                                }
                                val customCandidate = SearchSymbolCandidate(
                                    lseMarket = targetMarket,
                                    lseSymbol = cleanTyped,
                                    displayTicker = cleanTyped,
                                    name = "Add custom symbol ($targetMarket)",
                                    exchange = targetMarket.uppercase(),
                                    wsEndpoint = customWs,
                                )
                                item(key = "custom_direct_add") {
                                    SearchCandidateRow(
                                        candidate = customCandidate,
                                        alreadyAdded = existingLseKeys.contains("$targetMarket:$cleanTyped".uppercase()),
                                        onAddSymbol = onAddSymbol,
                                    )
                                    HorizontalDivider(color = TvDivider)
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
private fun SearchCandidateRow(
    candidate: SearchSymbolCandidate,
    alreadyAdded: Boolean,
    onAddSymbol: (SearchSymbolCandidate, Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onAddSymbol(candidate, true) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SymbolBadge(
            ticker = candidate.displayTicker,
            badgeStyle = BadgeStyle.GENERIC,
            size = 32.dp,
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = candidate.displayTicker,
                style = MaterialTheme.typography.titleSmall,
                color = TvTextPrimary,
                maxLines = 1,
            )
            Text(
                text = "${candidate.name} • ${candidate.exchange}",
                style = MaterialTheme.typography.bodySmall,
                color = TvTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(if (alreadyAdded) TvPillSurface else TvTextPrimary)
                .clickable { onAddSymbol(candidate, false) }
                .padding(horizontal = 10.dp, vertical = 6.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = if (alreadyAdded) Icons.Outlined.Check else Icons.Outlined.Add,
                    contentDescription = null,
                    tint = if (alreadyAdded) TvBullGreen else TvBlack,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = stringResource(if (alreadyAdded) R.string.search_added else R.string.search_add),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (alreadyAdded) TvTextPrimary else TvBlack,
                )
            }
        }
    }
}
