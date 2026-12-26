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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MonetizationOn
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zonadecapa.R
import com.zonadecapa.game.CharacterSkin
import com.zonadecapa.game.PlayerProfile
import com.zonadecapa.game.SkinCatalog
import com.zonadecapa.game.SkinStyle
import com.zonadecapa.ui.theme.BooyahGold
import com.zonadecapa.ui.theme.GlooCyan
import com.zonadecapa.ui.theme.MutedText
import com.zonadecapa.ui.theme.ObsidianBg
import com.zonadecapa.ui.theme.ObsidianHud
import com.zonadecapa.ui.theme.ObsidianSurface
import com.zonadecapa.ui.theme.SafeGreen
import com.zonadecapa.ui.theme.SlateBorder
import com.zonadecapa.ui.theme.TacticalAmber

@Composable
fun VaultOverlay(
    profile: PlayerProfile,
    selectedCharacter: CharacterSkin,
    onSelectCharacter: (CharacterSkin) -> Unit,
    onUnlockOrEquip: (SkinStyle) -> Unit,
    onClose: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg.copy(alpha = 0.78f))
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = ObsidianSurface,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, SlateBorder),
            modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 22.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "COFRE DE SKINS",
                            style = MaterialTheme.typography.headlineMedium,
                            color = Color.White
                        )
                        Text(
                            text = "Nível ${profile.level} • XP ${profile.xp}/${profile.xpForNextLevel}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MutedText
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Surface(
                            color = ObsidianHud,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, BooyahGold.copy(alpha = 0.55f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(Icons.Filled.MonetizationOn, contentDescription = null, tint = BooyahGold, modifier = Modifier.size(18.dp))
                                Text("${profile.gold}", style = MaterialTheme.typography.titleMedium, color = BooyahGold)
                            }
                        }
                        IconButton(onClick = onClose, modifier = Modifier.testTag("vault_close_button")) {
                            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.cd_close), tint = Color.White)
                        }
                    }
                }

                // Base character toggle
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CharacterSkin.entries.forEach { skin ->
                        val active = selectedCharacter == skin
                        Surface(
                            color = if (active) TacticalAmber.copy(alpha = 0.25f) else ObsidianHud,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(if (active) 1.5.dp else 1.dp, if (active) TacticalAmber else SlateBorder),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("vault_char_${skin.name.lowercase()}")
                                .clickable { onSelectCharacter(skin) }
                        ) {
                            Box(modifier = Modifier.padding(horizontal = 18.dp), contentAlignment = Alignment.Center) {
                                Text(skin.label.uppercase(), style = MaterialTheme.typography.labelLarge, color = if (active) TacticalAmber else Color.White)
                            }
                        }
                    }
                }

                // Unlockable skin styles carousel
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(SkinCatalog.all, key = { it.id }) { style ->
                        val unlocked = style.id in profile.unlockedSkinIds
                        val equipped = profile.equippedSkinId == style.id
                        val canBuy = !unlocked && profile.gold >= style.priceGold && profile.level >= style.requiredLevel
                        val swatch = Color(
                            red = (style.tintR * 0.72f).coerceIn(0f, 1f),
                            green = (style.tintG * 0.72f).coerceIn(0f, 1f),
                            blue = (style.tintB * 0.72f).coerceIn(0f, 1f)
                        )
                        Surface(
                            color = if (equipped) swatch.copy(alpha = 0.25f) else ObsidianHud,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(
                                width = if (equipped) 2.dp else 1.dp,
                                color = when {
                                    equipped -> SafeGreen
                                    canBuy -> BooyahGold
                                    else -> SlateBorder
                                }
                            ),
                            modifier = Modifier
                                .width(136.dp)
                                .testTag("skin_style_${style.id}")
                                .clickable { onUnlockOrEquip(style) }
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .background(if (style.isOriginal) Color(0xFF2B3540) else swatch, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    when {
                                        equipped -> Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
                                        !unlocked -> Icon(Icons.Filled.Lock, contentDescription = null, tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(18.dp))
                                    }
                                }
                                Text(
                                    text = style.name,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontSize = 11.sp,
                                    color = Color.White,
                                    maxLines = 1
                                )
                                val tag = when {
                                    equipped -> "EQUIPADA"
                                    unlocked -> "EQUIPAR"
                                    profile.level < style.requiredLevel -> "NVL ${style.requiredLevel}"
                                    else -> "${style.priceGold} OURO"
                                }
                                val tagColor = when {
                                    equipped -> SafeGreen
                                    unlocked -> GlooCyan
                                    canBuy -> BooyahGold
                                    else -> MutedText
                                }
                                Text(
                                    text = tag,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = tagColor
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
            }
        }
    }
}
