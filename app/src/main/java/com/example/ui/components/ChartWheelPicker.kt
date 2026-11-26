package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.TvAccentBlue
import com.example.ui.theme.TvBlack
import com.example.ui.theme.TvTextMuted
import com.example.ui.theme.TvTextPrimary
import kotlinx.coroutines.delay
import kotlin.math.abs

/**
 * TradingView-accurate vertical scrollable drum wheel picker for the lower chart bar.
 *
 * - Displays 3 visible slots (dimmed previous above, crisp bold white center, dimmed next below).
 * - Loops seamlessly across watchlist symbols or timeframes just like the TradingView app.
 * - Snaps cleanly to each item as the user scrolls vertically.
 * - After the user scrolls/holds on a different item for [holdDurationMs] (default 1000ms),
 *   automatically commits [onCommitIndex] so rapid scrolling never spams chart reloads.
 * - Tapping the centered item invokes [onTapCenter] to open the full bottom-sheet picker.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TradingViewWheelPicker(
    labels: List<String>,
    selectedIndex: Int,
    onCommitIndex: (Int) -> Unit,
    onTapCenter: () -> Unit,
    testTagName: String,
    minWidth: Dp = 66.dp,
    maxWidth: Dp = 96.dp,
    holdDurationMs: Long = 1000L,
    modifier: Modifier = Modifier,
) {
    if (labels.isEmpty()) return

    val itemCount = labels.size
    val safeSelected = selectedIndex.coerceIn(0, itemCount - 1)
    val itemHeight = 18.dp
    val totalHeight = 54.dp

    // Use a large virtual count centered near Int.MAX_VALUE / 2 for seamless circular looping
    val loopEnabled = itemCount > 1
    val virtualCount = if (loopEnabled) 100_000 else 1
    val midBase = remember(itemCount) {
        if (loopEnabled) (virtualCount / 2) - ((virtualCount / 2) % itemCount) else 0
    }

    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = midBase + safeSelected,
    )
    val snapFling = rememberSnapFlingBehavior(lazyListState = listState)

    // Compute whichever visible item's vertical midpoint is closest to the viewport center
    val centeredVirtualIndex by remember {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            val visible = layoutInfo.visibleItemsInfo
            if (visible.isEmpty()) {
                listState.firstVisibleItemIndex
            } else {
                val viewportCenter = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2
                visible.minByOrNull { item ->
                    abs((item.offset + item.size / 2) - viewportCenter)
                }?.index ?: listState.firstVisibleItemIndex
            }
        }
    }

    val centeredRealIndex by remember(itemCount) {
        derivedStateOf {
            if (itemCount <= 1) 0 else ((centeredVirtualIndex % itemCount) + itemCount) % itemCount
        }
    }

    // Track last committed selection from external changes so external updates scroll the wheel smoothly
    var lastExternalSelected by remember { mutableIntStateOf(safeSelected) }
    LaunchedEffect(safeSelected, itemCount) {
        if (safeSelected != lastExternalSelected) {
            lastExternalSelected = safeSelected
            if (centeredRealIndex != safeSelected) {
                val currentVirtual = centeredVirtualIndex
                val currentMod = ((currentVirtual % itemCount) + itemCount) % itemCount
                var delta = safeSelected - currentMod
                if (loopEnabled) {
                    if (delta > itemCount / 2) delta -= itemCount
                    if (delta < -itemCount / 2) delta += itemCount
                }
                val targetVirtual = (currentVirtual + delta).coerceIn(0, virtualCount - 1)
                listState.animateScrollToItem(targetVirtual)
            }
        }
    }

    // 1-second hold-to-switch countdown:
    // Whenever centeredRealIndex differs from safeSelected and remains stationary for 1000ms
    // (whether the user scrolled & released or held their finger on the target item for 1s),
    // animate the subtle bottom indicator and commit the switch!
    val holdProgress = remember { Animatable(0f) }
    val isPendingCommit = centeredRealIndex != safeSelected

    LaunchedEffect(centeredRealIndex, safeSelected, itemCount) {
        holdProgress.snapTo(0f)
        if (centeredRealIndex != safeSelected) {
            holdProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = holdDurationMs.toInt(),
                    easing = LinearEasing,
                ),
            )
            // Guard against race if external selection already caught up
            if (centeredRealIndex != safeSelected) {
                lastExternalSelected = centeredRealIndex
                onCommitIndex(centeredRealIndex)
            }
            delay(120L)
            holdProgress.snapTo(0f)
        }
    }

    Box(
        modifier = modifier
            .height(totalHeight)
            .widthIn(min = minWidth, max = maxWidth)
            .clip(RoundedCornerShape(6.dp))
            .testTag(testTagName),
        contentAlignment = Alignment.CenterStart,
    ) {
        LazyColumn(
            state = listState,
            flingBehavior = snapFling,
            contentPadding = PaddingValues(vertical = itemHeight),
            modifier = Modifier
                .fillMaxWidth()
                .height(totalHeight)
                .drawWithContent {
                    drawContent()
                    // Subtle TradingView top & bottom fade into pitch black chrome
                    drawRect(
                        brush = Brush.verticalGradient(
                            0.0f to TvBlack.copy(alpha = 0.85f),
                            0.30f to Color.Transparent,
                            0.70f to Color.Transparent,
                            1.0f to TvBlack.copy(alpha = 0.85f),
                        ),
                    )
                },
        ) {
            items(
                count = virtualCount,
                key = { it },
            ) { virtualIndex ->
                val realIdx = if (itemCount <= 1) 0 else ((virtualIndex % itemCount) + itemCount) % itemCount
                val isCenter = virtualIndex == centeredVirtualIndex
                val label = labels[realIdx]
                val interactionSource = remember { MutableInteractionSource() }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(itemHeight)
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null,
                            enabled = isCenter,
                            onClick = onTapCenter,
                        )
                        .padding(horizontal = 4.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(
                        text = label,
                        fontSize = if (isCenter) 14.sp else 11.sp,
                        lineHeight = 16.sp,
                        fontWeight = if (isCenter) FontWeight.Bold else FontWeight.Medium,
                        color = if (isCenter) {
                            if (isPendingCommit) TvAccentBlue else TvTextPrimary
                        } else {
                            TvTextMuted.copy(alpha = 0.7f)
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // Subtle 2dp bottom hold-progress indicator showing the 1-second settle timer
        if (isPendingCommit && holdProgress.value > 0.01f) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(TvTextMuted.copy(alpha = 0.25f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(holdProgress.value.coerceIn(0f, 1f))
                        .background(TvAccentBlue),
                )
            }
        }
    }
}
