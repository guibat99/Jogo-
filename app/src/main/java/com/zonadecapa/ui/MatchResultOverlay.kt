package com.zonadecapa.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zonadecapa.R
import com.zonadecapa.game.GamePlayMode
import com.zonadecapa.game.MatchSummary
import com.zonadecapa.ui.theme.BooyahGold
import com.zonadecapa.ui.theme.CapaCrimson
import com.zonadecapa.ui.theme.GlooCyan
import com.zonadecapa.ui.theme.MutedText
import com.zonadecapa.ui.theme.ObsidianBg
import com.zonadecapa.ui.theme.ObsidianHud
import com.zonadecapa.ui.theme.ObsidianSurface
import com.zonadecapa.ui.theme.SafeGreen
import com.zonadecapa.ui.theme.SlateBorder
import com.zonadecapa.ui.theme.TacticalAmber

@Composable
fun MatchResultOverlay(
    summary: MatchSummary,
    cloudSyncStatus: String,
    onPlayAgain: () -> Unit,
    onLobby: () -> Unit
) {
    val accent = if (summary.isBooyah) BooyahGold else CapaCrimson
    val isRoundMode = summary.playMode == GamePlayMode.CLASH_SQUAD || summary.playMode == GamePlayMode.GLADIATORS_X1
    val promoted = summary.rankTierAfter.ordinal > summary.rankTierBefore.ordinal
    val demoted = summary.rankTierAfter.ordinal < summary.rankTierBefore.ordinal

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(accent.copy(alpha = 0.25f), ObsidianBg.copy(alpha = 0.90f))
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = ObsidianSurface,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.5.dp, accent.copy(alpha = 0.65f)),
            modifier = Modifier.widthIn(max = 580.dp).fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = summary.titleText,
                    style = MaterialTheme.typography.displayLarge,
                    fontSize = 32.sp,
                    color = accent
                )
                if (isRoundMode) {
                    Text(
                        text = "${summary.playMode.label}  •  AZUL ${summary.csBlueScore} × ${summary.csRedScore} VERMELHO",
                        style = MaterialTheme.typography.labelLarge,
                        color = GlooCyan
                    )
                } else if (!summary.isBooyah && summary.killedBy.isNotBlank()) {
                    Text(
                        text = "Eliminado por ${summary.killedBy}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MutedText
                    )
                }

                // Ranked delta & Tier card
                if (summary.isRanked) {
                    val deltaColor = if (summary.rankPointsDelta >= 0) SafeGreen else CapaCrimson
                    val deltaText = if (summary.rankPointsDelta >= 0) "+${summary.rankPointsDelta} PTS" else "${summary.rankPointsDelta} PTS"
                    Surface(
                        color = ObsidianHud,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.2.dp, summary.rankTierAfter.primaryColor.copy(alpha = 0.72f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                RankEmblem(tier = summary.rankTierAfter, sizeDp = 36.dp)
                                Column {
                                    Text(
                                        text = when {
                                            promoted -> "PROMOVIDO PARA ${summary.rankTierAfter.displayName.uppercase()}!"
                                            demoted -> "REBAIXADO PARA ${summary.rankTierAfter.displayName.uppercase()}"
                                            else -> summary.rankTierAfter.displayName.uppercase()
                                        },
                                        style = MaterialTheme.typography.labelLarge,
                                        fontSize = 12.sp,
                                        color = summary.rankTierAfter.primaryColor
                                    )
                                    Text(
                                        text = "${summary.newRankPoints} pts • $cloudSyncStatus",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontSize = 10.sp,
                                        color = MutedText
                                    )
                                }
                            }
                            Text(
                                text = deltaText,
                                style = MaterialTheme.typography.headlineMedium,
                                color = deltaColor,
                                fontWeight = FontWeight.Black
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    StatCell(stringResource(R.string.stats_rank), "#${summary.rank}/${summary.totalPlayers}", Color.White)
                    StatCell(stringResource(R.string.stats_kills), "${summary.kills}", TacticalAmber)
                    StatCell(stringResource(R.string.stats_hs_rate), "${summary.headshotRatePercent}%", CapaCrimson)
                    StatCell(stringResource(R.string.stats_damage), "${summary.damageDealt}", GlooCyan)
                    val mins = summary.timeAliveSeconds / 60
                    val secs = summary.timeAliveSeconds % 60
                    StatCell(stringResource(R.string.stats_time), "%d:%02d".format(mins, secs), Color.White)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        color = BooyahGold.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, BooyahGold.copy(alpha = 0.55f))
                    ) {
                        Text(
                            text = "+${summary.earnedGold} OURO",
                            style = MaterialTheme.typography.labelLarge,
                            color = BooyahGold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }
                    Surface(
                        color = GlooCyan.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, GlooCyan.copy(alpha = 0.55f))
                    ) {
                        Text(
                            text = "+${summary.earnedXp} XP",
                            style = MaterialTheme.typography.labelLarge,
                            color = GlooCyan,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }
                    if (summary.leveledUp) {
                        Surface(
                            color = TacticalAmber.copy(alpha = 0.22f),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, TacticalAmber)
                        ) {
                            Text(
                                text = "SUBIU DE NÍVEL!",
                                style = MaterialTheme.typography.labelLarge,
                                color = TacticalAmber,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                            )
                        }
                    }
                }

                if (summary.scoreboard.isNotEmpty()) {
                    ScoreboardTable(rows = summary.scoreboard.take(6), maxHeightDp = 92)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onLobby,
                        border = BorderStroke(1.dp, SlateBorder),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).height(50.dp).testTag("result_lobby_button")
                    ) {
                        Text(stringResource(R.string.back_to_lobby), style = MaterialTheme.typography.labelLarge, color = Color.White)
                    }
                    Button(
                        onClick = onPlayAgain,
                        colors = ButtonDefaults.buttonColors(containerColor = TacticalAmber, contentColor = Color(0xFF140A00)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1.3f).height(50.dp).testTag("play_again_button")
                    ) {
                        Text(stringResource(R.string.play_again), style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun StatCell(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = MutedText)
        Text(text = value, style = MaterialTheme.typography.headlineMedium, color = color)
    }
}
