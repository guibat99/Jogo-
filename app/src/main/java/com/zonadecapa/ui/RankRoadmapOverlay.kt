package com.zonadecapa.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zonadecapa.game.PlayerProfile
import com.zonadecapa.game.RankTier
import com.zonadecapa.ui.theme.GlooCyan
import com.zonadecapa.ui.theme.MutedText
import com.zonadecapa.ui.theme.ObsidianBg
import com.zonadecapa.ui.theme.ObsidianHud
import com.zonadecapa.ui.theme.ObsidianSurface
import com.zonadecapa.ui.theme.SlateBorder
import com.zonadecapa.ui.theme.TacticalAmber

@Composable
fun RankRoadmapOverlay(
    profile: PlayerProfile,
    cloudSyncStatus: String,
    onClose: () -> Unit
) {
    val brTier = profile.brRankTier
    val csTier = profile.csRankTier

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg.copy(alpha = 0.88f))
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = ObsidianSurface,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.5.dp, TacticalAmber.copy(alpha = 0.6f)),
            modifier = Modifier.widthIn(max = 660.dp).fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "PATENTES & TEMPORADA",
                            style = MaterialTheme.typography.headlineMedium,
                            color = TacticalAmber
                        )
                        Text(
                            text = "Terra até Demônio da Guerra • Backup: $cloudSyncStatus",
                            style = MaterialTheme.typography.labelSmall,
                            color = MutedText
                        )
                    }
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.testTag("rank_roadmap_close")
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "Fechar patentes", tint = Color.White)
                    }
                }

                // Current BR & CS highlights
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CurrentRankBanner("BATTLE ROYALE", profile.brRankPoints, brTier, TacticalAmber, Modifier.weight(1f))
                    CurrentRankBanner("CS 4v4 RANKEADO", profile.csRankPoints, csTier, GlooCyan, Modifier.weight(1f))
                }

                // Scrollable 13-tier roadmap
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 210.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    items(RankTier.entries) { tier ->
                        val isBr = tier == brTier
                        val isCs = tier == csTier
                        Surface(
                            color = if (isBr || isCs) tier.primaryColor.copy(alpha = 0.14f) else ObsidianHud,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(
                                width = if (isBr || isCs) 1.5.dp else 1.dp,
                                color = if (isBr || isCs) tier.primaryColor else SlateBorder
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                RankEmblem(tier = tier, sizeDp = 30.dp)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = tier.displayName,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = tier.primaryColor,
                                        fontSize = 13.sp
                                    )
                                    val rangeText = if (tier == RankTier.DEMONIO_DA_GUERRA) {
                                        "${tier.minPoints}+ pontos"
                                    } else {
                                        "${tier.minPoints} – ${tier.maxPointsExclusive - 1} pts"
                                    }
                                    Text(
                                        text = rangeText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MutedText,
                                        fontSize = 10.sp
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (isBr) ModeTag("BR", TacticalAmber)
                                    if (isCs) ModeTag("CS", GlooCyan)
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Jogue BR Rankeado ou CS 4v4 Rankeado para pontuar. Abates, capas e vitórias aceleram sua subida.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MutedText
                )
            }
        }
    }
}

@Composable
private fun CurrentRankBanner(
    label: String,
    points: Int,
    tier: RankTier,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = ObsidianHud,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            RankEmblem(tier = tier, sizeDp = 36.dp)
            Column {
                Text(label, style = MaterialTheme.typography.labelSmall, fontSize = 9.sp, color = accent, fontWeight = FontWeight.Bold)
                Text(tier.displayName, style = MaterialTheme.typography.titleMedium, fontSize = 14.sp, color = Color.White, maxLines = 1)
                Text("$points PTS", style = MaterialTheme.typography.labelSmall, fontSize = 10.sp, color = tier.primaryColor)
            }
        }
    }
}

@Composable
private fun ModeTag(label: String, color: Color) {
    Surface(
        color = color.copy(alpha = 0.22f),
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, color)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontWeight = FontWeight.Bold,
            fontSize = 10.sp,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
        )
    }
}
