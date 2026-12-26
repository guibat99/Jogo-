package com.zonadecapa.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zonadecapa.game.RankTier
import com.zonadecapa.ui.theme.MutedText
import com.zonadecapa.ui.theme.ObsidianHud

@Composable
fun RankEmblem(
    tier: RankTier,
    sizeDp: Dp = 36.dp,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.size(sizeDp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(sizeDp)) {
            val w = size.width
            val h = size.height
            val cx = w * 0.5f
            val shield = Path().apply {
                moveTo(cx, h * 0.05f)
                lineTo(w * 0.90f, h * 0.22f)
                lineTo(w * 0.82f, h * 0.68f)
                lineTo(cx, h * 0.95f)
                lineTo(w * 0.18f, h * 0.68f)
                lineTo(w * 0.10f, h * 0.22f)
                close()
            }
            drawPath(
                path = shield,
                brush = Brush.verticalGradient(
                    colors = listOf(tier.primaryColor, tier.secondaryColor)
                )
            )
            drawPath(
                path = shield,
                color = Color.White.copy(alpha = if (tier.ordinal >= 8) 0.85f else 0.45f),
                style = Stroke(width = w * 0.05f)
            )
            // Crown/horn accents for high tiers (Mestre .. Demônio da Guerra)
            if (tier.ordinal >= 8) {
                val hornLeft = Path().apply {
                    moveTo(w * 0.16f, h * 0.22f)
                    lineTo(w * 0.04f, h * 0.04f)
                    lineTo(w * 0.30f, h * 0.14f)
                    close()
                }
                val hornRight = Path().apply {
                    moveTo(w * 0.84f, h * 0.22f)
                    lineTo(w * 0.96f, h * 0.04f)
                    lineTo(w * 0.70f, h * 0.14f)
                    close()
                }
                drawPath(hornLeft, tier.primaryColor)
                drawPath(hornRight, tier.primaryColor)
            }
            // Inner chevron shine
            drawLine(
                color = Color.White.copy(alpha = 0.28f),
                start = Offset(w * 0.24f, h * 0.28f),
                end = Offset(cx, h * 0.16f),
                strokeWidth = w * 0.04f
            )
        }
        Text(
            text = tier.iconGlyph,
            style = MaterialTheme.typography.labelLarge,
            fontSize = (sizeDp.value * 0.29f).sp,
            fontWeight = FontWeight.Black,
            color = if (tier == RankTier.PRATA || tier == RankTier.MESTRE_DIVINO || tier == RankTier.PLASTICO) {
                Color(0xFF0A0F14)
            } else {
                Color.White
            }
        )
    }
}

@Composable
fun RankPillCard(
    modeLabel: String,
    points: Int,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val tier = RankTier.fromPoints(points)
    val progress = RankTier.progressFraction(points)
    Surface(
        color = ObsidianHud,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, tier.primaryColor.copy(alpha = 0.72f)),
        modifier = modifier
            .testTag(testTag)
            .height(48.dp)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            RankEmblem(tier = tier, sizeDp = 30.dp)
            Column(modifier = Modifier.width(86.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = modeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 8.sp,
                        color = MutedText,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "$points pts",
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 8.sp,
                        color = tier.primaryColor,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = tier.displayName,
                    style = MaterialTheme.typography.labelLarge,
                    fontSize = 10.sp,
                    color = Color.White,
                    maxLines = 1
                )
                LinearProgressIndicator(
                    progress = { progress },
                    color = tier.primaryColor,
                    trackColor = Color.White.copy(alpha = 0.16f),
                    modifier = Modifier.fillMaxWidth().height(3.dp)
                )
            }
        }
    }
}
