package com.zonadecapa.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Checkroom
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Whatshot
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
import com.zonadecapa.ui.theme.SafeGreen
import com.zonadecapa.ui.theme.SlateBorder
import com.zonadecapa.ui.theme.TacticalAmber

@Composable
fun LobbyOverlay(
    state: GameUiState,
    onPlay: () -> Unit,
    onSelectPlayMode: (GamePlayMode) -> Unit,
    onOpenVault: () -> Unit,
    onOpenSettings: () -> Unit,
    onSaveNickname: (String) -> Unit
) {
    val p = state.profile
    var editNickOpen by remember { mutableStateOf(false) }
    var nickDraft by remember(p.nickname) { mutableStateOf(p.nickname) }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.horizontalGradient(
                    colors = listOf(
                        ObsidianBg.copy(alpha = 0.84f),
                        ObsidianBg.copy(alpha = 0.34f),
                        Color.Transparent
                    )
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 24.dp, vertical = 14.dp)
    ) {
        // TOP-RIGHT: Nickname, Level/XP, Gold, Booyah record, Settings
        Row(
            modifier = Modifier.align(Alignment.TopEnd),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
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
                    Text(p.nickname, style = MaterialTheme.typography.labelLarge, fontSize = 12.sp, color = Color.White, maxLines = 1)
                    Icon(Icons.Filled.Edit, contentDescription = "Editar nickname", tint = MutedText, modifier = Modifier.size(14.dp))
                }
            }
            Surface(
                color = ObsidianHud,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, SlateBorder)
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp).width(88.dp)) {
                    Text("NVL ${p.level}", style = MaterialTheme.typography.labelLarge, fontSize = 11.sp, color = GlooCyan)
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
            StatChip(Icons.Filled.Whatshot, CapaCrimson, "${p.bestKills}")
            Surface(
                color = ObsidianHud,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, SlateBorder)
            ) {
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.testTag("lobby_settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Settings,
                        contentDescription = stringResource(R.string.cd_settings),
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }

        // LEFT: Branding, Mode Switch (Battle Royale / Treino de Capa), Vault button, Arsenal
        Column(
            modifier = Modifier.align(Alignment.CenterStart),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column {
                Text(
                    text = "ILHA BERMUDA • 240M",
                    style = MaterialTheme.typography.labelLarge,
                    color = GlooCyan,
                    letterSpacing = 2.2.sp
                )
                Text(
                    text = stringResource(R.string.app_name).uppercase(),
                    style = MaterialTheme.typography.displayLarge,
                    color = Color.White
                )
            }

            // Mode selector (Battle Royale / Treino de Capa / Sala Local LAN)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                GamePlayMode.entries.forEach { pm ->
                    val active = state.playMode == pm
                    val accent = when (pm) {
                        GamePlayMode.TRAINING -> GlooCyan
                        GamePlayMode.LAN_BR -> SafeGreen
                        GamePlayMode.BATTLE_ROYALE -> TacticalAmber
                    }
                    Surface(
                        color = if (active) accent.copy(alpha = 0.26f) else ObsidianHud,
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
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            if (pm == GamePlayMode.LAN_BR) {
                                Icon(Icons.Filled.Wifi, contentDescription = null, tint = if (active) accent else Color.White, modifier = Modifier.size(15.dp))
                            }
                            Text(
                                text = pm.label,
                                style = MaterialTheme.typography.labelLarge,
                                fontSize = 11.sp,
                                color = if (active) accent else Color.White,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Vault button
            OutlinedButton(
                onClick = onOpenVault,
                border = BorderStroke(1.dp, BooyahGold.copy(alpha = 0.6f)),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.height(48.dp).testTag("open_vault_button")
            ) {
                Icon(Icons.Filled.Checkroom, contentDescription = null, tint = BooyahGold, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("COFRE & SKINS", style = MaterialTheme.typography.labelLarge, color = BooyahGold)
            }

            // Classic Arsenal strip
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                WeaponType.entries.forEach { w ->
                    Surface(
                        color = ObsidianHud,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, SlateBorder)
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)) {
                            Text(w.shortTag, style = MaterialTheme.typography.labelSmall, color = GlooCyan, fontWeight = FontWeight.Bold, fontSize = 9.sp)
                            Text(
                                text = if (w == WeaponType.DESERT) "DESERT" else w.displayName,
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White,
                                fontSize = 10.sp
                            )
                        }
                    }
                }
            }
        }

        // BOTTOM-RIGHT: Play / Open LAN Room CTA
        Button(
            onClick = onPlay,
            enabled = state.worldReady,
            colors = ButtonDefaults.buttonColors(
                containerColor = when (state.playMode) {
                    GamePlayMode.TRAINING -> GlooCyan
                    GamePlayMode.LAN_BR -> SafeGreen
                    GamePlayMode.BATTLE_ROYALE -> TacticalAmber
                },
                contentColor = Color(0xFF0A0F14)
            ),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .testTag("play_button")
                .height(56.dp)
                .width(214.dp)
        ) {
            Icon(
                imageVector = if (state.playMode == GamePlayMode.LAN_BR) Icons.Filled.Wifi else Icons.Filled.PlayArrow,
                contentDescription = null,
                modifier = Modifier.size(26.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = when {
                    !state.worldReady -> stringResource(R.string.loading_world)
                    state.playMode == GamePlayMode.TRAINING -> "TREINAR"
                    state.playMode == GamePlayMode.LAN_BR -> "ABRIR SALA"
                    else -> stringResource(R.string.play)
                },
                style = MaterialTheme.typography.headlineMedium,
                fontSize = 19.sp
            )
        }
    }

    if (editNickOpen) {
        AlertDialog(
            onDismissRequest = { editNickOpen = false },
            containerColor = com.zonadecapa.ui.theme.ObsidianSurface,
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
                ) {
                    Text("SALVAR")
                }
            },
            dismissButton = {
                TextButton(onClick = { editNickOpen = false }) {
                    Text("CANCELAR", color = MutedText)
                }
            }
        )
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
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
            Text(value, style = MaterialTheme.typography.titleMedium, fontSize = 14.sp, color = Color.White)
        }
    }
}
