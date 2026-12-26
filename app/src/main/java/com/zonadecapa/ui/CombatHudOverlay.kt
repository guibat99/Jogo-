package com.zonadecapa.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Healing
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Leaderboard
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zonadecapa.R
import com.zonadecapa.game.AimLockState
import com.zonadecapa.game.GamePlayMode
import com.zonadecapa.game.GameUiState
import com.zonadecapa.game.WeaponSlot
import com.zonadecapa.ui.theme.BodyGold
import com.zonadecapa.ui.theme.CapaCrimson
import com.zonadecapa.ui.theme.GlooCyan
import com.zonadecapa.ui.theme.MutedText
import com.zonadecapa.ui.theme.ObsidianHud
import com.zonadecapa.ui.theme.SafeGreen
import com.zonadecapa.ui.theme.SlateBorder
import com.zonadecapa.ui.theme.TacticalAmber
import kotlin.math.roundToInt

@Composable
fun CombatHudOverlay(
    state: GameUiState,
    onMove: (Float, Float) -> Unit,
    onLookDrag: (Float, Float) -> Unit,
    onFireState: (Boolean) -> Unit,
    onFireDrag: (Float, Float) -> Unit,
    onToggleAds: () -> Unit,
    onToggleCrouch: () -> Unit,
    onToggleAutoRun: () -> Unit,
    onJump: () -> Unit,
    onReload: () -> Unit,
    onSelectSlot: (Int) -> Unit,
    onDeployGloo: () -> Unit,
    onMedkit: () -> Unit,
    onPickupLoot: () -> Unit,
    onResetTraining: () -> Unit,
    onToggleScoreboard: () -> Unit,
    onPause: () -> Unit
) {
    val isTraining = state.playMode == GamePlayMode.TRAINING

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val wPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val hPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)

        // 1. Multi-touch free camera look surface
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        onLookDrag(dragAmount.x, dragAmount.y)
                    }
                }
        )

        // 2. Tracers, Dynamic Crosshair, Hitmarker & Directional Damage Arc Indicators
        Canvas(modifier = Modifier.fillMaxSize()) {
            for (tr in state.tracers) {
                val color = when {
                    tr.isHeadshot -> CapaCrimson
                    tr.isEnemy -> BodyGold
                    else -> Color.White
                }
                drawLine(
                    color = color.copy(alpha = tr.alpha),
                    start = Offset(tr.x1 * size.width, tr.y1 * size.height),
                    end = Offset(tr.x2 * size.width, tr.y2 * size.height),
                    strokeWidth = if (tr.isHeadshot) 5f else 3f,
                    cap = StrokeCap.Round
                )
            }

            val cx = size.width / 2f
            val cy = size.height / 2f

            // Directional enemy damage arcs around center crosshair!
            val arcRadius = minOf(size.width, size.height) * 0.24f
            for (ind in state.damageIndicators) {
                drawArc(
                    color = CapaCrimson.copy(alpha = ind.alpha * 0.9f),
                    startAngle = ind.angleDeg - 110f,
                    sweepAngle = 40f,
                    useCenter = false,
                    topLeft = Offset(cx - arcRadius, cy - arcRadius),
                    size = Size(arcRadius * 2f, arcRadius * 2f),
                    style = Stroke(width = 10f, cap = StrokeCap.Round)
                )
            }

            // 3-State Dynamic Crosshair: WHITE (free) -> AMBER (adhesive chest lock) -> CRIMSON (capa head lock)
            val gap = (if (state.isAds) 6f else 11f) * state.crosshairSpread
            val len = if (state.isAds) 10f else 13f
            val retColor = when (state.aimLockState) {
                AimLockState.HEAD -> CapaCrimson
                AimLockState.BODY -> TacticalAmber
                AimLockState.NONE -> if (state.isFiring) TacticalAmber else Color.White.copy(alpha = 0.94f)
            }
            val retStroke = when (state.aimLockState) {
                AimLockState.HEAD -> 4.2f
                AimLockState.BODY -> 3.6f
                AimLockState.NONE -> 3.0f
            }
            drawLine(retColor, Offset(cx - gap - len, cy), Offset(cx - gap, cy), retStroke, StrokeCap.Round)
            drawLine(retColor, Offset(cx + gap, cy), Offset(cx + gap + len, cy), retStroke, StrokeCap.Round)
            drawLine(retColor, Offset(cx, cy - gap - len), Offset(cx, cy - gap), retStroke, StrokeCap.Round)
            drawLine(retColor, Offset(cx, cy + gap), Offset(cx, cy + gap + len), retStroke, StrokeCap.Round)
            drawCircle(
                retColor,
                radius = if (state.aimLockState == AimLockState.HEAD) 4.4f else if (state.aimLockState == AimLockState.BODY) 3.4f else 2.5f,
                center = Offset(cx, cy)
            )
            if (state.aimLockState == AimLockState.BODY || state.aimLockState == AimLockState.HEAD) {
                val lockR = gap + len + 6f
                drawCircle(
                    color = retColor.copy(alpha = 0.45f),
                    radius = lockR,
                    center = Offset(cx, cy),
                    style = Stroke(width = if (state.aimLockState == AimLockState.HEAD) 2.6f else 1.8f)
                )
            }

            if (state.hitmarkerAlpha > 0.02f) {
                val hmColor = (if (state.hitmarkerHeadshot) CapaCrimson else BodyGold).copy(alpha = state.hitmarkerAlpha)
                val s = if (state.hitmarkerHeadshot) 16f else 10f
                val e = if (state.hitmarkerHeadshot) 30f else 20f
                val stroke = if (state.hitmarkerHeadshot) 5.5f else 3.5f
                drawLine(hmColor, Offset(cx - e, cy - e), Offset(cx - s, cy - s), stroke, StrokeCap.Round)
                drawLine(hmColor, Offset(cx + s, cy - s), Offset(cx + e, cy - e), stroke, StrokeCap.Round)
                drawLine(hmColor, Offset(cx - e, cy + e), Offset(cx - s, cy + s), stroke, StrokeCap.Round)
                drawLine(hmColor, Offset(cx + s, cy + s), Offset(cx + e, cy + e), stroke, StrokeCap.Round)
            }
        }

        // 3. Floating damage numbers
        for (d in state.floatingDamages) {
            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            (d.screenX * wPx - 28f).roundToInt(),
                            (d.screenY * hPx - 20f).roundToInt()
                        )
                    }
                    .alpha(d.alpha)
            ) {
                Text(
                    text = d.text,
                    style = MaterialTheme.typography.headlineMedium,
                    fontSize = (if (d.isHeadshot) 24 else 16).sp,
                    color = if (d.isHeadshot) CapaCrimson else BodyGold
                )
            }
        }

        // 4. Red damage / gas vignette
        if (state.damageVignetteAlpha > 0.03f || state.outsideZone) {
            val strength = if (state.outsideZone) maxOf(state.damageVignetteAlpha, 0.36f) else state.damageVignetteAlpha
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(Color.Transparent, CapaCrimson.copy(alpha = strength * 0.62f))
                        )
                    )
            )
        }

        // 5. CAPA! flash above reticle
        if (state.capaBannerAlpha > 0.05f) {
            Text(
                text = stringResource(R.string.headshot_label),
                style = MaterialTheme.typography.headlineMedium,
                color = CapaCrimson,
                modifier = Modifier
                    .align(Alignment.Center)
                    .offset(y = (-68).dp)
                    .alpha(state.capaBannerAlpha)
            )
        }

        // 6. Reload / Heal channel bar
        if (state.isHealing || state.isReloading) {
            val isHeal = state.isHealing
            val prog = if (isHeal) state.healProgress else state.reloadProgress
            Surface(
                color = ObsidianHud,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, SlateBorder),
                modifier = Modifier.align(Alignment.Center).offset(y = 58.dp)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp).width(140.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = if (isHeal) stringResource(R.string.healing) else stringResource(R.string.reloading),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isHeal) SafeGreen else TacticalAmber
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    LinearProgressIndicator(
                        progress = { prog },
                        color = if (isHeal) SafeGreen else TacticalAmber,
                        trackColor = Color.White.copy(alpha = 0.2f),
                        modifier = Modifier.fillMaxWidth().height(5.dp)
                    )
                }
            }
        }

        // 7. Inset-safe HUD chrome (zero overlaps!)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            // TOP-LEFT: Mini-map + Safe Zone timer (or Training badge)
            Column(
                modifier = Modifier.align(Alignment.TopStart),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                MiniMapRadar(
                    playerX = state.playerX,
                    playerZ = state.playerZ,
                    playerYawDeg = state.playerYawDeg,
                    safeZone = state.safeZone,
                    dots = state.minimapDots
                )
                Surface(
                    color = if (state.outsideZone) CapaCrimson.copy(alpha = 0.85f) else ObsidianHud,
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, if (state.outsideZone) CapaCrimson else if (isTraining) GlooCyan else SlateBorder)
                ) {
                    val label = if (isTraining) {
                        "TREINO DE CAPA"
                    } else {
                        val secs = state.safeZone.timeRemaining.toInt().coerceAtLeast(0)
                        when {
                            state.outsideZone -> stringResource(R.string.zone_danger)
                            state.safeZone.isShrinking -> "${stringResource(R.string.zone_closing)} ${secs}s"
                            else -> "${stringResource(R.string.zone_waiting)} ${secs}s"
                        }
                    }
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            // TOP-CENTER: Training Mode live streak panel!
            if (isTraining) {
                val ts = state.trainingStats
                Surface(
                    color = ObsidianHud,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, GlooCyan.copy(alpha = 0.6f)),
                    modifier = Modifier.align(Alignment.TopCenter)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TrainingMetric("CAPAS", "${ts.headshots}", CapaCrimson)
                        TrainingMetric("SEQ.", "${ts.currentStreak}", TacticalAmber)
                        TrainingMetric("RECORDE", "${ts.bestStreak}", GlooCyan)
                        TrainingMetric("TAXA", "${ts.ratePercent}%", Color.White)
                        IconButton(
                            onClick = onResetTraining,
                            modifier = Modifier.size(48.dp).testTag("reset_training_button")
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Zerar treino", tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            // TOP-RIGHT: Alive / Kills / Pause + Kill Feed
            Column(
                modifier = Modifier.align(Alignment.TopEnd),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (state.playMode == GamePlayMode.LAN_BR) {
                        PingBadge(pingMs = state.pingMs)
                    }
                    if (!isTraining) {
                        StatBadge(label = stringResource(R.string.alive), value = state.aliveCount.toString(), accent = Color.White)
                    }
                    StatBadge(label = stringResource(R.string.kills), value = state.kills.toString(), accent = TacticalAmber)
                    if (!isTraining) {
                        Surface(
                            color = ObsidianHud,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, SlateBorder)
                        ) {
                            IconButton(onClick = onToggleScoreboard, modifier = Modifier.testTag("scoreboard_button")) {
                                Icon(Icons.Filled.Leaderboard, contentDescription = stringResource(R.string.cd_scoreboard), tint = TacticalAmber, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                    Surface(
                        color = ObsidianHud,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, SlateBorder)
                    ) {
                        IconButton(onClick = onPause, modifier = Modifier.testTag("pause_button")) {
                            Icon(Icons.Filled.Pause, contentDescription = stringResource(R.string.cd_pause), tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                    }
                }
                if (!isTraining) {
                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        state.killFeed.take(3).forEach { entry ->
                            Surface(
                                color = ObsidianHud,
                                shape = RoundedCornerShape(5.dp),
                                border = if (entry.isPlayerInvolved) BorderStroke(1.dp, TacticalAmber.copy(alpha = 0.65f)) else null
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(entry.killer, style = MaterialTheme.typography.labelSmall, fontSize = 10.sp, color = Color.White)
                                    Text(
                                        text = if (entry.isHeadshot) "CAPA" else entry.weapon,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontSize = 9.sp,
                                        color = if (entry.isHeadshot) CapaCrimson else MutedText,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(entry.victim, style = MaterialTheme.typography.labelSmall, fontSize = 10.sp, color = MutedText)
                                }
                            }
                        }
                    }
                }
            }

            // BOTTOM-LEFT: Joystick cleanly separated from Auto-Run / Kit / Gel row above it!
            Column(
                modifier = Modifier.align(Alignment.BottomStart).padding(start = 6.dp, bottom = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.Start
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    HudActionButton(
                        icon = Icons.AutoMirrored.Filled.DirectionsRun,
                        active = state.isAutoRunning,
                        accent = SafeGreen,
                        testTag = "autorun_button",
                        contentDescriptionText = stringResource(R.string.cd_auto_run),
                        onClick = onToggleAutoRun
                    )
                    HudActionButton(
                        icon = Icons.Filled.Healing,
                        label = stringResource(R.string.medkit),
                        badge = if (isTraining) "∞" else state.medkits.toString(),
                        accent = SafeGreen,
                        testTag = "medkit_button",
                        contentDescriptionText = stringResource(R.string.cd_medkit),
                        onClick = onMedkit
                    )
                    HudActionButton(
                        icon = Icons.Filled.Shield,
                        label = stringResource(R.string.gloo_wall),
                        badge = if (isTraining) "∞" else state.glooWalls.toString(),
                        accent = GlooCyan,
                        testTag = "gloo_button",
                        contentDescriptionText = stringResource(R.string.cd_gloo),
                        onClick = onDeployGloo
                    )
                }
                VirtualJoystick(onMove = onMove)
            }

            // BOTTOM-CENTER: Compact loot prompt + HP/Armor + Weapon Slots
            Column(
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                if (state.nearbyLootId >= 0 && state.nearbyLootItems.isNotEmpty()) {
                    val primaryLabel = state.nearbyLootItems.first().label
                    Surface(
                        color = ObsidianHud,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.5.dp, BodyGold),
                        modifier = Modifier
                            .testTag("loot_pickup_button")
                            .height(48.dp)
                            .clickable(onClick = onPickupLoot)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Filled.Inventory2, contentDescription = null, tint = BodyGold, modifier = Modifier.size(18.dp))
                            Text(
                                text = "${stringResource(R.string.loot_pickup)}: $primaryLabel",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White,
                                fontSize = 12.sp
                            )
                        }
                    }
                }

                Column(modifier = Modifier.width(232.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(2.dp))
                    ) {
                        val epFrac = (state.armor.toFloat() / state.maxArmor.toFloat()).coerceIn(0f, 1f)
                        Box(modifier = Modifier.fillMaxHeight().fillMaxWidth(epFrac).background(GlooCyan, RoundedCornerShape(2.dp)))
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(13.dp)
                            .background(Color.Black.copy(alpha = 0.68f), RoundedCornerShape(4.dp))
                            .border(1.dp, SlateBorder, RoundedCornerShape(4.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        val hpFrac = (state.hp.toFloat() / state.maxHp.toFloat()).coerceIn(0f, 1f)
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .fillMaxHeight()
                                .fillMaxWidth(hpFrac)
                                .background(if (hpFrac > 0.35f) SafeGreen else CapaCrimson, RoundedCornerShape(3.dp))
                        )
                        Text(
                            text = "${state.hp} / ${state.maxHp}",
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 9.sp,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WeaponSlotCard(state.slot0, state.activeSlotIndex == 0, isTraining, "weapon_slot_0") { onSelectSlot(0) }
                    WeaponSlotCard(state.slot1, state.activeSlotIndex == 1, isTraining, "weapon_slot_1") { onSelectSlot(1) }
                }
            }

            // BOTTOM-RIGHT: Action cluster + Fire/Capa button
            Box(modifier = Modifier.align(Alignment.BottomEnd).size(width = 216.dp, height = 188.dp)) {
                HudActionButton(
                    icon = Icons.Filled.MyLocation,
                    active = state.isAds,
                    accent = TacticalAmber,
                    testTag = "ads_button",
                    contentDescriptionText = stringResource(R.string.cd_ads),
                    onClick = onToggleAds,
                    modifier = Modifier.align(Alignment.TopEnd).padding(end = 6.dp)
                )
                HudActionButton(
                    icon = Icons.Filled.ArrowUpward,
                    testTag = "jump_button",
                    contentDescriptionText = stringResource(R.string.cd_jump),
                    onClick = onJump,
                    modifier = Modifier.align(Alignment.CenterStart).padding(bottom = 12.dp)
                )
                HudActionButton(
                    icon = Icons.Filled.ArrowDownward,
                    active = state.isCrouching,
                    accent = GlooCyan,
                    testTag = "crouch_button",
                    contentDescriptionText = stringResource(R.string.cd_crouch),
                    onClick = onToggleCrouch,
                    modifier = Modifier.align(Alignment.BottomStart).padding(start = 10.dp, bottom = 6.dp)
                )
                HudActionButton(
                    icon = Icons.Filled.Refresh,
                    testTag = "reload_button",
                    contentDescriptionText = stringResource(R.string.cd_reload),
                    onClick = onReload,
                    modifier = Modifier.align(Alignment.TopCenter).padding(end = 16.dp, top = 8.dp)
                )
                FireCapaButton(
                    isFiring = state.isFiring,
                    pullIntensity = state.capaPullIntensity,
                    contentDescriptionText = stringResource(R.string.cd_shoot),
                    onFiringChange = onFireState,
                    onDragDelta = onFireDrag,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(end = 4.dp, bottom = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun TrainingMetric(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelSmall, fontSize = 9.sp, color = MutedText)
        Text(value, style = MaterialTheme.typography.titleMedium, fontSize = 14.sp, color = color)
    }
}

@Composable
private fun StatBadge(label: String, value: String, accent: Color) {
    Surface(
        color = ObsidianHud,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, SlateBorder)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(text = label, style = MaterialTheme.typography.labelSmall, fontSize = 9.sp, color = MutedText)
            Text(text = value, style = MaterialTheme.typography.titleMedium, color = accent)
        }
    }
}

@Composable
private fun WeaponSlotCard(
    slot: WeaponSlot,
    selected: Boolean,
    infiniteAmmo: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        color = if (selected) TacticalAmber.copy(alpha = 0.24f) else ObsidianHud,
        shape = RoundedCornerShape(9.dp),
        border = BorderStroke(
            width = if (selected) 1.8.dp else 1.dp,
            color = if (selected) TacticalAmber else SlateBorder
        ),
        modifier = Modifier
            .testTag(testTag)
            .height(48.dp)
            .width(114.dp)
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = slot.type.displayName.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                fontSize = 10.sp,
                color = if (selected) TacticalAmber else Color.White,
                maxLines = 1
            )
            Text(
                text = "${slot.ammoInMag} / ${if (infiniteAmmo) "∞" else slot.reserveAmmo}",
                style = MaterialTheme.typography.titleMedium,
                fontSize = 13.sp,
                color = if (slot.ammoInMag == 0) CapaCrimson else Color.White
            )
        }
    }
}
