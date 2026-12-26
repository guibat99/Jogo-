package com.zonadecapa.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Checkroom
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.zonadecapa.game.GameUiState
import com.zonadecapa.game.WeaponType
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
fun LobbyOverlay(
    state: GameUiState,
    onPlay: () -> Unit,
    onSelectPlayMode: (GamePlayMode) -> Unit,
    onToggleRanked: (Boolean) -> Unit,
    onOpenRankRoadmap: () -> Unit,
    onOpenVault: () -> Unit,
    onOpenSettings: () -> Unit,
    onSaveNickname: (String) -> Unit,
    onSignOut: () -> Unit
) {
    val p = state.profile
    var editNickOpen by remember { mutableStateOf(false) }
    var nickDraft by remember(p.nickname) { mutableStateOf(p.nickname) }
    val supportsRanked = state.playMode == GamePlayMode.BATTLE_ROYALE || state.playMode == GamePlayMode.CLASH_SQUAD

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.horizontalGradient(
                    colors = listOf(
                        ObsidianBg.copy(alpha = 0.86f),
                        ObsidianBg.copy(alpha = 0.36f),
                        Color.Transparent
                    )
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        // TOP-RIGHT: Nickname, Level, Gold, Booyah, Sync badge, Settings, Sign-out
        Row(
            modifier = Modifier.align(Alignment.TopEnd).horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = ObsidianHud,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, TacticalAmber.copy(alpha = 0.55f)),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("lobby_nickname_button")
                    .clickable {
                        nickDraft = p.nickname
                        editNickOpen = true
                    }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(Icons.Filled.Person, contentDescription = null, tint = TacticalAmber, modifier = Modifier.size(16.dp))
                    Text(p.nickname, style = MaterialTheme.typography.labelLarge, fontSize = 11.sp, color = Color.White, maxLines = 1)
                    Icon(Icons.Filled.Edit, contentDescription = "Editar nickname", tint = MutedText, modifier = Modifier.size(13.dp))
                }
            }
            Surface(
                color = ObsidianHud,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, SlateBorder)
            ) {
                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp).width(74.dp)) {
                    Text("NVL ${p.level}", style = MaterialTheme.typography.labelLarge, fontSize = 10.sp, color = GlooCyan)
                    Spacer(modifier = Modifier.height(2.dp))
                    LinearProgressIndicator(
                        progress = { p.xpProgress },
                        color = GlooCyan,
                        trackColor = Color.White.copy(alpha = 0.18f),
                        modifier = Modifier.height(4.dp)
                    )
                }
            }
            StatChip(Icons.Filled.MonetizationOn, BooyahGold, "${p.gold}")
            StatChip(Icons.Filled.EmojiEvents, BooyahGold, "${p.totalBooyahs}")
            Surface(
                color = ObsidianHud,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, SafeGreen.copy(alpha = 0.45f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(Icons.Filled.CloudDone, contentDescription = "Nuvem", tint = SafeGreen, modifier = Modifier.size(15.dp))
                    Text(state.cloudSyncStatus, style = MaterialTheme.typography.labelSmall, fontSize = 9.sp, color = SafeGreen)
                }
            }
            Surface(
                color = ObsidianHud,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, SlateBorder)
            ) {
                IconButton(onClick = onOpenSettings, modifier = Modifier.testTag("lobby_settings_button")) {
                    Icon(Icons.Filled.Settings, contentDescription = stringResource(R.string.cd_settings), tint = Color.White, modifier = Modifier.size(20.dp))
                }
            }
            Surface(
                color = ObsidianHud,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, CapaCrimson.copy(alpha = 0.45f))
            ) {
                IconButton(onClick = onSignOut, modifier = Modifier.testTag("lobby_signout_button")) {
                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "Sair da conta", tint = CapaCrimson, modifier = Modifier.size(20.dp))
                }
            }
        }

        // LEFT: Branding, Dual Rank Badges (BR & CS), Mode Selector + Ranked Toggle, Vault & Arsenal
        Column(
            modifier = Modifier.align(Alignment.CenterStart).widthIn(max = 520.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column {
                Text(
                    text = "ILHA BERMUDA • 4,8 KM • 50 JOGADORES",
                    style = MaterialTheme.typography.labelLarge,
                    fontSize = 10.sp,
                    color = GlooCyan,
                    letterSpacing = 1.8.sp
                )
                Text(
                    text = stringResource(R.string.app_name).uppercase(),
                    style = MaterialTheme.typography.displayLarge,
                    fontSize = 34.sp,
                    color = Color.White
                )
            }

            // Dual clickable Rank Pills (BR & CS) -> opens 13-tier RankRoadmapOverlay
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RankPillCard(
                    modeLabel = "BR",
                    points = p.brRankPoints,
                    onClick = onOpenRankRoadmap,
                    testTag = "rank_pill_br"
                )
                RankPillCard(
                    modeLabel = "CS",
                    points = p.csRankPoints,
                    onClick = onOpenRankRoadmap,
                    testTag = "rank_pill_cs"
                )
            }

            // All 5 Mode selector pills
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                GamePlayMode.entries.forEach { pm ->
                    val active = state.playMode == pm
                    val accent = when (pm) {
                        GamePlayMode.BATTLE_ROYALE -> TacticalAmber
                        GamePlayMode.CLASH_SQUAD -> GlooCyan
                        GamePlayMode.GLADIATORS_X1 -> CapaCrimson
                        GamePlayMode.TRAINING -> BooyahGold
                        GamePlayMode.LAN_BR -> SafeGreen
                    }
                    Surface(
                        color = if (active) accent.copy(alpha = 0.28f) else ObsidianHud,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(if (active) 1.6.dp else 1.dp, if (active) accent else SlateBorder),
                        modifier = Modifier
                            .testTag("mode_${pm.name.lowercase()}")
                            .height(48.dp)
                            .clickable { onSelectPlayMode(pm) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (pm == GamePlayMode.LAN_BR) {
                                Icon(Icons.Filled.Wifi, contentDescription = null, tint = if (active) accent else Color.White, modifier = Modifier.size(14.dp))
                            }
                            Text(
                                text = pm.shortLabel,
                                style = MaterialTheme.typography.labelLarge,
                                fontSize = 11.sp,
                                color = if (active) accent else Color.White,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Ranked Toggle (BR & CS) + Vault Button row
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (supportsRanked) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        RankModeChip("CASUAL", !state.isRanked, SlateBorder, "toggle_casual") { onToggleRanked(false) }
                        RankModeChip("RANKEADO", state.isRanked, TacticalAmber, "toggle_ranked") { onToggleRanked(true) }
                    }
                }
                OutlinedButton(
                    onClick = onOpenVault,
                    border = BorderStroke(1.dp, BooyahGold.copy(alpha = 0.6f)),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.height(48.dp).testTag("open_vault_button")
                ) {
                    Icon(Icons.Filled.Checkroom, contentDescription = null, tint = BooyahGold, modifier = Modifier.size(17.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("COFRE", style = MaterialTheme.typography.labelLarge, color = BooyahGold, fontSize = 11.sp)
                }
            }

            // Classic Arsenal strip
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                WeaponType.entries.forEach { w ->
                    Surface(
                        color = ObsidianHud,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, SlateBorder)
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                            Text(w.shortTag, style = MaterialTheme.typography.labelSmall, color = GlooCyan, fontWeight = FontWeight.Bold, fontSize = 8.sp)
                            Text(
                                text = if (w == WeaponType.DESERT) "DESERT" else w.displayName,
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White,
                                fontSize = 9.sp
                            )
                        }
                    }
                }
            }
        }

        // BOTTOM-RIGHT: Play CTA
        val ctaAccent = when (state.playMode) {
            GamePlayMode.BATTLE_ROYALE -> TacticalAmber
            GamePlayMode.CLASH_SQUAD -> GlooCyan
            GamePlayMode.GLADIATORS_X1 -> CapaCrimson
            GamePlayMode.TRAINING -> BooyahGold
            GamePlayMode.LAN_BR -> SafeGreen
        }
        val ctaLabel = when {
            !state.worldReady -> stringResource(R.string.loading_world)
            state.playMode == GamePlayMode.BATTLE_ROYALE -> if (state.isRanked) "BR RANKEADO" else "JOGAR BR"
            state.playMode == GamePlayMode.CLASH_SQUAD -> if (state.isRanked) "CS RANKEADO" else "JOGAR CS"
            state.playMode == GamePlayMode.GLADIATORS_X1 -> "DUELAR X1"
            state.playMode == GamePlayMode.TRAINING -> "TREINAR"
            else -> "ABRIR SALA"
        }
        Button(
            onClick = onPlay,
            enabled = state.worldReady,
            colors = ButtonDefaults.buttonColors(containerColor = ctaAccent, contentColor = Color(0xFF0A0F14)),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .testTag("play_button")
                .height(56.dp)
                .width(226.dp)
        ) {
            Icon(
                imageVector = if (state.playMode == GamePlayMode.LAN_BR) Icons.Filled.Wifi else Icons.Filled.PlayArrow,
                contentDescription = null,
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(text = ctaLabel, style = MaterialTheme.typography.headlineMedium, fontSize = 18.sp)
        }
    }

    if (editNickOpen) {
        AlertDialog(
            onDismissRequest = { editNickOpen = false },
            containerColor = ObsidianSurface,
            title = { Text("Editar Nickname", color = Color.White, style = MaterialTheme.typography.headlineMedium) },
            text = {
                OutlinedTextField(
                    value = nickDraft,
                    onValueChange = { if (it.length <= 16) nickDraft = it },
                    singleLine = true,
                    label = { Text("Seu apelido (2-16 chars)") },
                    modifier = Modifier.testTag("lobby_nickname_dialog_input")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveNickname(nickDraft)
                        editNickOpen = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TacticalAmber, contentColor = Color(0xFF140A00))
                ) { Text("SALVAR") }
            },
            dismissButton = {
                TextButton(onClick = { editNickOpen = false }) { Text("CANCELAR", color = MutedText) }
            }
        )
    }
}

@Composable
private fun RankModeChip(label: String, active: Boolean, accent: Color, testTag: String, onClick: () -> Unit) {
    Surface(
        color = if (active) accent.copy(alpha = 0.25f) else ObsidianHud,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(if (active) 1.5.dp else 1.dp, if (active) accent else SlateBorder),
        modifier = Modifier.testTag(testTag).height(48.dp).clickable(onClick = onClick)
    ) {
        Box(modifier = Modifier.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontSize = 10.sp,
                color = if (active) accent else MutedText,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun StatChip(icon: androidx.compose.ui.graphics.vector.ImageVector, tint: Color, value: String) {
    Surface(
        color = ObsidianHud,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, SlateBorder)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(15.dp))
            Text(value, style = MaterialTheme.typography.titleMedium, fontSize = 13.sp, color = Color.White)
        }
    }
}
