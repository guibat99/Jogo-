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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.Leaderboard
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zonadecapa.R
import com.zonadecapa.game.LanPeerInfo
import com.zonadecapa.game.LanRole
import com.zonadecapa.game.LanRoomEntry
import com.zonadecapa.game.LanRoomState
import com.zonadecapa.game.ScoreboardRow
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

fun pingColor(pingMs: Int): Color = when {
    pingMs <= 0 -> MutedText
    pingMs < 60 -> SafeGreen
    pingMs <= 140 -> TacticalAmber
    else -> CapaCrimson
}

@Composable
fun PingBadge(pingMs: Int, modifier: Modifier = Modifier) {
    val color = pingColor(pingMs)
    val label = if (pingMs <= 0) "-- ms" else "${pingMs} ms"
    Surface(
        color = ObsidianHud,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.65f)),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(modifier = Modifier.size(7.dp).background(color, CircleShape))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontSize = 10.sp,
                color = color,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun LanRoomOverlay(
    lanRoom: LanRoomState,
    nickname: String,
    errorMessage: String?,
    onSaveNickname: (String) -> Unit,
    onHostRoom: () -> Unit,
    onJoinRoom: (String) -> Unit,
    onLeaveRoom: () -> Unit,
    onStartMatch: () -> Unit,
    onClose: () -> Unit
) {
    var nickInput by remember(nickname) { mutableStateOf(nickname) }
    var ipInput by remember { mutableStateOf("") }
    val activeError = lanRoom.errorText ?: errorMessage
    val isInRoom = lanRoom.role == LanRole.HOST || lanRoom.role == LanRole.CLIENT

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg.copy(alpha = 0.84f))
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = ObsidianSurface,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.5.dp, GlooCyan.copy(alpha = 0.55f)),
            modifier = Modifier.widthIn(max = 820.dp).fillMaxSize()
        ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Wifi,
                            contentDescription = null,
                            tint = GlooCyan,
                            modifier = Modifier.size(24.dp)
                        )
                        Column {
                            Text(
                                text = stringResource(R.string.lan_title),
                                style = MaterialTheme.typography.headlineMedium,
                                fontSize = 20.sp,
                                color = Color.White
                            )
                            Text(
                                text = if (lanRoom.localIp.isNotBlank()) {
                                    "Wi-Fi / Hotspot • IP ${lanRoom.localIp}"
                                } else {
                                    "Conecte no mesmo Wi-Fi ou Hotspot local"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MutedText
                            )
                        }
                    }

                    // Nickname quick editor right in the header
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = nickInput,
                            onValueChange = { if (it.length <= 16) nickInput = it },
                            singleLine = true,
                            label = { Text("Nickname", fontSize = 10.sp) },
                            leadingIcon = {
                                Icon(Icons.Filled.Person, contentDescription = null, tint = TacticalAmber, modifier = Modifier.size(16.dp))
                            },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { onSaveNickname(nickInput) }),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = TacticalAmber,
                                unfocusedBorderColor = SlateBorder,
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White
                            ),
                            modifier = Modifier.width(176.dp).testTag("nickname_input")
                        )
                        Surface(
                            color = TacticalAmber.copy(alpha = 0.2f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, TacticalAmber)
                        ) {
                            IconButton(
                                onClick = { onSaveNickname(nickInput) },
                                modifier = Modifier.testTag("save_nickname_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = stringResource(R.string.cd_save_nickname),
                                    tint = TacticalAmber
                                )
                            }
                        }
                        IconButton(
                            onClick = onClose,
                            modifier = Modifier.testTag("lan_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.cd_close),
                                tint = Color.White
                            )
                        }
                    }
                }

                if (!activeError.isNullOrBlank()) {
                    Surface(
                        color = CapaCrimson.copy(alpha = 0.20f),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, CapaCrimson.copy(alpha = 0.7f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = activeError,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }

                // Body: Left = Host / Room status & Players | Right = Discovery & Manual IP
                Row(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // LEFT COLUMN
                    Surface(
                        color = ObsidianBg.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, SlateBorder),
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize().padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (!isInRoom) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Filled.Groups, contentDescription = null, tint = TacticalAmber, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = "BATTLE ROYALE LOCAL (ATÉ 4 + BOTS)",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontSize = 11.sp,
                                        color = TacticalAmber
                                    )
                                }
                                Text(
                                    text = "Crie uma sala no seu Wi-Fi ou roteador Hotspot. Até 4 amigos entram pelo código ou IP, e o restante completa com bots táticos até 12 jogadores.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MutedText
                                )
                                Spacer(modifier = Modifier.weight(1f))
                                Button(
                                    onClick = {
                                        onSaveNickname(nickInput)
                                        onHostRoom()
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = TacticalAmber,
                                        contentColor = Color(0xFF140A00)
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth().height(52.dp).testTag("host_room_button")
                                ) {
                                    Icon(Icons.Filled.Lan, contentDescription = null, modifier = Modifier.size(20.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(stringResource(R.string.lan_host_room), style = MaterialTheme.typography.labelLarge)
                                }
                            } else {
                                // Active room code & IP banner
                                Surface(
                                    color = if (lanRoom.role == LanRole.HOST) TacticalAmber.copy(alpha = 0.16f) else GlooCyan.copy(alpha = 0.16f),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, if (lanRoom.role == LanRole.HOST) TacticalAmber else GlooCyan),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column {
                                            Text(
                                                text = if (lanRoom.role == LanRole.HOST) "SALA CRIADA (HOST)" else "CONECTADO NA SALA",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (lanRoom.role == LanRole.HOST) TacticalAmber else GlooCyan
                                            )
                                            Text(
                                                text = "CÓDIGO ${lanRoom.roomCode.ifBlank { "----" }}",
                                                style = MaterialTheme.typography.headlineMedium,
                                                fontSize = 20.sp,
                                                color = Color.White
                                            )
                                        }
                                        if (lanRoom.localIp.isNotBlank()) {
                                            Text(
                                                text = lanRoom.localIp,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontSize = 13.sp,
                                                color = Color.White
                                            )
                                        }
                                    }
                                }

                                Text(
                                    text = "JOGADORES (${lanRoom.peers.size}/4)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MutedText
                                )

                                Column(
                                    modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    lanRoom.peers.forEach { peer ->
                                        LanPeerRow(peer)
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = onLeaveRoom,
                                        border = BorderStroke(1.dp, CapaCrimson.copy(alpha = 0.7f)),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.height(48.dp).testTag("leave_lan_button")
                                    ) {
                                        Text(stringResource(R.string.lan_leave), style = MaterialTheme.typography.labelLarge, color = CapaCrimson)
                                    }
                                    if (lanRoom.role == LanRole.HOST) {
                                        Button(
                                            onClick = onStartMatch,
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = SafeGreen,
                                                contentColor = Color(0xFF04140B)
                                            ),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.weight(1f).height(48.dp).testTag("start_lan_match_button")
                                        ) {
                                            Icon(Icons.Filled.PlayArrow, contentDescription = null)
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(stringResource(R.string.lan_start_match), style = MaterialTheme.typography.labelLarge)
                                        }
                                    } else {
                                        Surface(
                                            color = ObsidianHud,
                                            shape = RoundedCornerShape(10.dp),
                                            border = BorderStroke(1.dp, SlateBorder),
                                            modifier = Modifier.weight(1f).height(48.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Text(
                                                    text = "Aguardando host…",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = GlooCyan,
                                                    fontSize = 12.sp
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // RIGHT COLUMN: Live LAN Discovery & Direct IP
                    Surface(
                        color = ObsidianBg.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, SlateBorder),
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize().padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "SALAS ENCONTRADAS (LAN)",
                                style = MaterialTheme.typography.labelLarge,
                                fontSize = 11.sp,
                                color = GlooCyan
                            )

                            Column(
                                modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (lanRoom.discoveredRooms.isEmpty()) {
                                    Box(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = if (lanRoom.statusText.isNotBlank()) lanRoom.statusText else "Procurando salas no Wi-Fi / Hotspot…",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MutedText
                                        )
                                    }
                                } else {
                                    lanRoom.discoveredRooms.forEach { entry ->
                                        DiscoveredRoomRow(
                                            entry = entry,
                                            enabled = !isInRoom && !entry.inMatch && entry.playerCount < entry.maxPlayers,
                                            onClick = {
                                                onSaveNickname(nickInput)
                                                onJoinRoom(entry.hostIp)
                                            }
                                        )
                                    }
                                }
                            }

                            HorizontalDivider(color = SlateBorder)

                            Text(
                                text = "ENTRAR POR IP MANUAL",
                                style = MaterialTheme.typography.labelSmall,
                                color = MutedText
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = ipInput,
                                    onValueChange = { ipInput = it.trim() },
                                    singleLine = true,
                                    placeholder = { Text("192.168.43.1", color = MutedText, fontSize = 12.sp) },
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Uri,
                                        imeAction = ImeAction.Go
                                    ),
                                    keyboardActions = KeyboardActions(
                                        onGo = {
                                            if (ipInput.isNotBlank()) {
                                                onSaveNickname(nickInput)
                                                onJoinRoom(ipInput)
                                            }
                                        }
                                    ),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = GlooCyan,
                                        unfocusedBorderColor = SlateBorder,
                                        focusedTextColor = Color.White,
                                        unfocusedTextColor = Color.White
                                    ),
                                    modifier = Modifier.weight(1f).testTag("manual_ip_input")
                                )
                                Button(
                                    onClick = {
                                        onSaveNickname(nickInput)
                                        onJoinRoom(ipInput)
                                    },
                                    enabled = ipInput.isNotBlank() && !isInRoom,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = GlooCyan,
                                        contentColor = Color(0xFF041418)
                                    ),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.height(52.dp).testTag("join_ip_button")
                                ) {
                                    Text("CONECTAR", style = MaterialTheme.typography.labelLarge, fontSize = 12.sp)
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
private fun LanPeerRow(peer: LanPeerInfo) {
    Surface(
        color = ObsidianHud,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, if (peer.isHost) TacticalAmber.copy(alpha = 0.6f) else SlateBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier.size(10.dp).background(if (peer.isHost) TacticalAmber else SafeGreen, CircleShape)
                )
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = peer.nickname,
                            style = MaterialTheme.typography.titleMedium,
                            fontSize = 14.sp,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (peer.isHost) {
                            Text(
                                text = "HOST",
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 9.sp,
                                color = TacticalAmber,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Text(
                        text = peer.skin.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        color = MutedText
                    )
                }
            }
            PingBadge(pingMs = peer.pingMs)
        }
    }
}

@Composable
private fun DiscoveredRoomRow(
    entry: LanRoomEntry,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Surface(
        color = ObsidianHud,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, if (enabled) GlooCyan.copy(alpha = 0.55f) else SlateBorder),
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
            .clickable(enabled = enabled, onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "${entry.hostName} • #${entry.roomCode}",
                    style = MaterialTheme.typography.titleMedium,
                    fontSize = 13.sp,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = entry.hostIp,
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 10.sp,
                    color = MutedText
                )
            }
            Text(
                text = if (entry.inMatch) "EM PARTIDA" else "${entry.playerCount}/${entry.maxPlayers}",
                style = MaterialTheme.typography.labelLarge,
                fontSize = 12.sp,
                color = if (entry.inMatch) CapaCrimson else SafeGreen
            )
        }
    }
}

@Composable
fun ScoreboardOverlay(
    rows: List<ScoreboardRow>,
    onClose: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg.copy(alpha = 0.72f))
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = ObsidianSurface,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.5.dp, TacticalAmber.copy(alpha = 0.6f)),
            modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.Leaderboard, contentDescription = null, tint = TacticalAmber)
                        Text(
                            text = stringResource(R.string.scoreboard_title),
                            style = MaterialTheme.typography.headlineMedium,
                            fontSize = 20.sp,
                            color = Color.White
                        )
                    }
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.testTag("scoreboard_close_button")
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.cd_close), tint = Color.White)
                    }
                }

                ScoreboardTable(rows = rows, maxHeightDp = 240)
            }
        }
    }
}

@Composable
fun ScoreboardTable(rows: List<ScoreboardRow>, maxHeightDp: Int = 180) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        // Column headers
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("#", style = MaterialTheme.typography.labelSmall, color = MutedText, modifier = Modifier.width(26.dp))
            Text("NICKNAME", style = MaterialTheme.typography.labelSmall, color = MutedText, modifier = Modifier.weight(1f))
            Text("ABT", style = MaterialTheme.typography.labelSmall, color = MutedText, modifier = Modifier.width(40.dp))
            Text("CAPA", style = MaterialTheme.typography.labelSmall, color = MutedText, modifier = Modifier.width(44.dp))
            Text("DANO", style = MaterialTheme.typography.labelSmall, color = MutedText, modifier = Modifier.width(54.dp))
            Text("PING", style = MaterialTheme.typography.labelSmall, color = MutedText, modifier = Modifier.width(54.dp))
        }
        HorizontalDivider(color = SlateBorder)
        Column(
            modifier = Modifier.fillMaxWidth().height(maxHeightDp.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            rows.forEachIndexed { idx, row ->
                val bg = when {
                    row.isLocal -> TacticalAmber.copy(alpha = 0.20f)
                    row.isHuman -> GlooCyan.copy(alpha = 0.14f)
                    else -> ObsidianHud
                }
                val border = when {
                    row.isLocal -> TacticalAmber.copy(alpha = 0.7f)
                    row.isHuman -> GlooCyan.copy(alpha = 0.45f)
                    else -> SlateBorder.copy(alpha = 0.5f)
                }
                Surface(
                    color = bg,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${idx + 1}",
                            style = MaterialTheme.typography.labelLarge,
                            fontSize = 12.sp,
                            color = if (idx == 0) BooyahGold else MutedText,
                            modifier = Modifier.width(26.dp)
                        )
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .background(if (row.alive) SafeGreen else CapaCrimson.copy(alpha = 0.7f), CircleShape)
                            )
                            Text(
                                text = row.nickname,
                                style = MaterialTheme.typography.titleMedium,
                                fontSize = 12.sp,
                                color = if (row.alive) Color.White else MutedText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text("${row.kills}", style = MaterialTheme.typography.labelLarge, fontSize = 12.sp, color = TacticalAmber, modifier = Modifier.width(40.dp))
                        Text("${row.headshots}", style = MaterialTheme.typography.labelLarge, fontSize = 12.sp, color = CapaCrimson, modifier = Modifier.width(44.dp))
                        Text("${row.damage}", style = MaterialTheme.typography.labelLarge, fontSize = 12.sp, color = Color.White, modifier = Modifier.width(54.dp))
                        Text(
                            text = if (row.isHuman) (if (row.pingMs > 0) "${row.pingMs}ms" else "HOST") else "BOT",
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 10.sp,
                            color = if (row.isHuman) pingColor(row.pingMs) else MutedText,
                            modifier = Modifier.width(54.dp)
                        )
                    }
                }
            }
        }
    }
}
