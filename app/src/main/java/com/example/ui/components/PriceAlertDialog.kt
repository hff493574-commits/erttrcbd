package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.MarketSymbol
import com.example.data.PriceAlert
import com.example.data.PriceFormatter
import com.example.ui.theme.PriceTextStyle
import com.example.ui.theme.TvBearRed
import com.example.ui.theme.TvBlack
import com.example.ui.theme.TvBorderSubtle
import com.example.ui.theme.TvBullGreen
import com.example.ui.theme.TvDivider
import com.example.ui.theme.TvPillSurface
import com.example.ui.theme.TvSurfaceElevated
import com.example.ui.theme.TvTextPrimary
import com.example.ui.theme.TvTextSecondary

@Composable
fun PriceAlertDialog(
    symbol: MarketSymbol,
    alerts: List<PriceAlert>,
    onAddAlert: (Double, Boolean) -> Unit,
    onRemoveAlert: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var priceInput by remember(symbol.id) {
        mutableStateOf(
            symbol.lastPrice?.let {
                String.format(java.util.Locale.US, "%.${symbol.decimals}f", it)
            }.orEmpty()
        )
    }
    var triggerAbove by remember { mutableStateOf(true) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 460.dp)
                .border(1.dp, TvBorderSubtle, RoundedCornerShape(16.dp)),
            shape = RoundedCornerShape(16.dp),
            color = TvBlack,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.NotificationsActive,
                            contentDescription = null,
                            tint = TvTextPrimary,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = "${stringResource(R.string.alerts_title)} · ${symbol.displayTicker}",
                            style = MaterialTheme.typography.titleMedium,
                            color = TvTextPrimary,
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.settings_close_cd),
                            tint = TvTextPrimary,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (triggerAbove) TvBullGreen.copy(alpha = 0.22f) else TvSurfaceElevated)
                            .border(
                                1.dp,
                                if (triggerAbove) TvBullGreen else TvBorderSubtle,
                                RoundedCornerShape(8.dp),
                            )
                            .clickable { triggerAbove = true }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.alerts_above),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (triggerAbove) TvBullGreen else TvTextSecondary,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (!triggerAbove) TvBearRed.copy(alpha = 0.22f) else TvSurfaceElevated)
                            .border(
                                1.dp,
                                if (!triggerAbove) TvBearRed else TvBorderSubtle,
                                RoundedCornerShape(8.dp),
                            )
                            .clickable { triggerAbove = false }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.alerts_below),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (!triggerAbove) TvBearRed else TvTextSecondary,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = priceInput,
                        onValueChange = { priceInput = it },
                        placeholder = {
                            Text(
                                text = stringResource(R.string.alerts_target_hint),
                                color = TvTextSecondary,
                            )
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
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
                            .weight(1f)
                            .testTag("alert_price_input"),
                    )

                    val parsed = priceInput.trim().toDoubleOrNull()
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (parsed != null && parsed > 0) TvTextPrimary else TvPillSurface)
                            .clickable(enabled = parsed != null && parsed > 0) {
                                if (parsed != null && parsed > 0) {
                                    onAddAlert(parsed, triggerAbove)
                                }
                            }
                            .padding(horizontal = 16.dp, vertical = 16.dp)
                            .testTag("alert_create_button"),
                    ) {
                        Text(
                            text = stringResource(R.string.alerts_create),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (parsed != null && parsed > 0) TvBlack else TvTextSecondary,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(color = TvDivider)
                Spacer(modifier = Modifier.height(10.dp))

                if (alerts.isEmpty()) {
                    Text(
                        text = stringResource(R.string.alerts_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = TvTextSecondary,
                        modifier = Modifier.padding(vertical = 12.dp),
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 200.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(alerts, key = { it.id }) { alert ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(TvSurfaceElevated)
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column {
                                    Text(
                                        text = "${if (alert.triggerAbove) "≥" else "≤"} ${PriceFormatter.formatPrice(alert.targetPrice, symbol.decimals)}",
                                        style = PriceTextStyle.copy(fontSize = 14.sp),
                                        color = if (alert.isTriggered) TvBullGreen else TvTextPrimary,
                                    )
                                    Text(
                                        text = if (alert.isTriggered) "Triggered" else "Active • Live WS",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (alert.isTriggered) TvBullGreen else TvTextSecondary,
                                    )
                                }
                                IconButton(
                                    onClick = { onRemoveAlert(alert.id) },
                                    modifier = Modifier.size(32.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = stringResource(R.string.watchlist_remove_symbol),
                                        tint = TvBearRed,
                                        modifier = Modifier.size(18.dp),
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
