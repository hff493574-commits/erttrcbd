package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.BadgeStyle
import com.example.ui.theme.BadgeBlue
import com.example.ui.theme.BadgeEuBlue
import com.example.ui.theme.BadgeGold
import com.example.ui.theme.BadgeGreen
import com.example.ui.theme.BadgeOrange
import com.example.ui.theme.BadgeRed
import com.example.ui.theme.BadgeSilver
import com.example.ui.theme.BadgeUkBlue
import com.example.ui.theme.BadgeUsRed
import com.example.ui.theme.TvAccentBlue
import com.example.ui.theme.TvTextPrimary
import kotlin.math.abs

@Composable
fun SymbolBadge(
    ticker: String,
    badgeStyle: BadgeStyle,
    size: Dp = 36.dp,
    modifier: Modifier = Modifier,
) {
    when (badgeStyle) {
        BadgeStyle.INDEX_100 -> CircleTextBadge(
            text = "100",
            bg = BadgeBlue,
            size = size,
            fontSizeSp = (size.value * 0.34f),
            modifier = modifier,
        )

        BadgeStyle.INDEX_30 -> CircleTextBadge(
            text = "30",
            bg = BadgeBlue,
            size = size,
            fontSizeSp = (size.value * 0.40f),
            modifier = modifier,
        )

        BadgeStyle.INDEX_500 -> CircleTextBadge(
            text = "500",
            bg = BadgeRed,
            size = size,
            fontSizeSp = (size.value * 0.33f),
            modifier = modifier,
        )

        BadgeStyle.DOLLAR_INDEX -> CircleTextBadge(
            text = "$",
            bg = BadgeGreen,
            size = size,
            fontSizeSp = (size.value * 0.50f),
            modifier = modifier,
        )

        BadgeStyle.CRYPTO_BTC -> CircleTextBadge(
            text = "₿",
            bg = BadgeOrange,
            size = size,
            fontSizeSp = (size.value * 0.50f),
            modifier = modifier,
        )

        BadgeStyle.GOLD_BARS -> BarsIconBadge(
            bg = BadgeGold,
            barColor = Color.White,
            size = size,
            modifier = modifier,
        )

        BadgeStyle.SILVER_BARS -> BarsIconBadge(
            bg = BadgeSilver,
            barColor = Color.White,
            size = size,
            modifier = modifier,
        )

        BadgeStyle.FOREX_EU_US -> ForexPairBadge(
            primaryBg = BadgeEuBlue,
            secondaryBg = BadgeUsRed,
            isEu = true,
            size = size,
            modifier = modifier,
        )

        BadgeStyle.FOREX_GB_US -> ForexPairBadge(
            primaryBg = BadgeUkBlue,
            secondaryBg = BadgeUsRed,
            isEu = false,
            size = size,
            modifier = modifier,
        )

        BadgeStyle.GENERIC -> {
            val palette = listOf(BadgeBlue, TvAccentBlue, BadgeGreen, BadgeRed, BadgeOrange, Color(0xFF7B61FF))
            val color = palette[abs(ticker.hashCode()) % palette.size]
            val label = ticker.filter { it.isLetterOrDigit() }.take(3).uppercase().ifEmpty { "?" }
            CircleTextBadge(
                text = label,
                bg = color,
                size = size,
                fontSizeSp = if (label.length >= 3) size.value * 0.30f else size.value * 0.38f,
                modifier = modifier,
            )
        }
    }
}

@Composable
private fun CircleTextBadge(
    text: String,
    bg: Color,
    size: Dp,
    fontSizeSp: Float,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(bg),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = TvTextPrimary,
            fontSize = fontSizeSp.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

@Composable
private fun BarsIconBadge(
    bg: Color,
    barColor: Color,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(bg),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(size * 0.62f)) {
            val w = this.size.width
            val h = this.size.height

            fun drawIngot(cx: Float, cy: Float, bw: Float, bh: Float) {
                val path = Path().apply {
                    moveTo(cx - bw * 0.38f, cy - bh * 0.5f)
                    lineTo(cx + bw * 0.38f, cy - bh * 0.5f)
                    lineTo(cx + bw * 0.5f, cy + bh * 0.5f)
                    lineTo(cx - bw * 0.5f, cy + bh * 0.5f)
                    close()
                }
                drawPath(path, color = barColor)
            }

            // Top ingot + two bottom ingots (matches TradingView Gold/Silver icon)
            drawIngot(w * 0.50f, h * 0.32f, w * 0.44f, h * 0.28f)
            drawIngot(w * 0.28f, h * 0.68f, w * 0.44f, h * 0.28f)
            drawIngot(w * 0.72f, h * 0.68f, w * 0.44f, h * 0.28f)
        }
    }
}

@Composable
private fun ForexPairBadge(
    primaryBg: Color,
    secondaryBg: Color,
    isEu: Boolean,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.size(size)) {
        // Back/top-right US mini circle
        Canvas(
            modifier = Modifier
                .size(size * 0.68f)
                .align(Alignment.TopEnd)
                .clip(CircleShape)
        ) {
            drawRect(color = Color.White)
            val stripeH = this.size.height / 7f
            for (i in 0 until 7 step 2) {
                drawRect(
                    color = secondaryBg,
                    topLeft = Offset(0f, i * stripeH),
                    size = Size(this.size.width, stripeH),
                )
            }
            drawRect(
                color = Color(0xFF0A3161),
                topLeft = Offset.Zero,
                size = Size(this.size.width * 0.52f, this.size.height * 0.52f),
            )
        }

        // Front/bottom-left EU or GB mini circle
        Canvas(
            modifier = Modifier
                .size(size * 0.68f)
                .align(Alignment.BottomStart)
                .clip(CircleShape)
        ) {
            drawCircle(color = primaryBg)
            val cx = this.size.width / 2f
            val cy = this.size.height / 2f
            if (isEu) {
                val r = this.size.minDimension * 0.30f
                for (i in 0 until 8) {
                    val angle = i * (Math.PI / 4.0)
                    val sx = cx + (r * kotlin.math.cos(angle)).toFloat()
                    val sy = cy + (r * kotlin.math.sin(angle)).toFloat()
                    drawCircle(
                        color = Color(0xFFFFCC00),
                        radius = this.size.minDimension * 0.065f,
                        center = Offset(sx, sy),
                    )
                }
            } else {
                // Stylized UK Union Jack cross
                drawRoundRect(
                    color = Color.White,
                    topLeft = Offset(0f, cy - this.size.height * 0.14f),
                    size = Size(this.size.width, this.size.height * 0.28f),
                    cornerRadius = CornerRadius.Zero,
                )
                drawRoundRect(
                    color = Color.White,
                    topLeft = Offset(cx - this.size.width * 0.14f, 0f),
                    size = Size(this.size.width * 0.28f, this.size.height),
                    cornerRadius = CornerRadius.Zero,
                )
                drawRect(
                    color = Color(0xFFC8102E),
                    topLeft = Offset(0f, cy - this.size.height * 0.08f),
                    size = Size(this.size.width, this.size.height * 0.16f),
                )
                drawRect(
                    color = Color(0xFFC8102E),
                    topLeft = Offset(cx - this.size.width * 0.08f, 0f),
                    size = Size(this.size.width * 0.16f, this.size.height),
                )
            }
        }
    }
}

@Composable
fun BrandMarkLogo(
    tint: Color = TvTextPrimary,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(width = 30.dp, height = 20.dp)) {
        val w = size.width
        val h = size.height
        // Geometric chart/pulse monogram inspired by TradingView's crisp minimalist mark
        val bar1 = Path().apply {
            moveTo(0f, h * 0.22f)
            lineTo(w * 0.44f, h * 0.22f)
            lineTo(w * 0.44f, h * 0.88f)
            lineTo(w * 0.26f, h * 0.88f)
            lineTo(w * 0.26f, h * 0.40f)
            lineTo(0f, h * 0.40f)
            close()
        }
        drawPath(bar1, color = tint)

        // Ascending diagonal stroke
        val diag = Path().apply {
            moveTo(w * 0.56f, h * 0.88f)
            lineTo(w * 0.78f, h * 0.22f)
            lineTo(w * 0.98f, h * 0.22f)
            lineTo(w * 0.76f, h * 0.88f)
            close()
        }
        drawPath(diag, color = tint)

        // Accent dot
        drawCircle(
            color = tint,
            radius = h * 0.14f,
            center = Offset(w * 0.56f, h * 0.30f),
        )
    }
}
