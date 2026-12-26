package com.zonadecapa.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zonadecapa.game.MinimapDot
import com.zonadecapa.game.SafeZoneState
import com.zonadecapa.ui.theme.BodyGold
import com.zonadecapa.ui.theme.CapaCrimson
import com.zonadecapa.ui.theme.GlooCyan
import com.zonadecapa.ui.theme.ObsidianHud
import com.zonadecapa.ui.theme.SlateBorder
import com.zonadecapa.ui.theme.TacticalAmber
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun VirtualJoystick(
    modifier: Modifier = Modifier,
    sizeDp: Dp = 124.dp,
    onMove: (Float, Float) -> Unit
) {
    var knobOffset by remember { mutableStateOf(Offset.Zero) }

    Box(
        modifier = modifier
            .size(sizeDp)
            .testTag("virtual_joystick")
            .background(Color.Black.copy(alpha = 0.28f), CircleShape)
            .border(1.5.dp, Color.White.copy(alpha = 0.28f), CircleShape)
            .pointerInput(Unit) {
                val maxRadius = size.width * 0.36f
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val center = Offset(size.width / 2f, size.height / 2f)
                    fun dispatch(pos: Offset) {
                        val delta = pos - center
                        val dist = hypot(delta.x, delta.y)
                        val clamped = if (dist > maxRadius && dist > 0.001f) {
                            Offset(delta.x / dist * maxRadius, delta.y / dist * maxRadius)
                        } else delta
                        knobOffset = clamped
                        onMove(clamped.x / maxRadius, -(clamped.y / maxRadius))
                    }
                    dispatch(down.position)
                    do {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change == null || !change.pressed) {
                            break
                        }
                        change.consume()
                        dispatch(change.position)
                    } while (true)
                    knobOffset = Offset.Zero
                    onMove(0f, 0f)
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .offset { IntOffset(knobOffset.x.roundToInt(), knobOffset.y.roundToInt()) }
                .size(48.dp)
                .background(
                    Brush.radialGradient(
                        listOf(Color.White.copy(alpha = 0.78f), Color.White.copy(alpha = 0.32f))
                    ),
                    CircleShape
                )
                .border(1.dp, Color.White.copy(alpha = 0.7f), CircleShape)
        )
    }
}

/**
 * Primary Fire / "Puxada de Capa" button.
 * Pressing fires the active weapon; dragging UP pulls camera pitch toward the enemy's head.
 */
@Composable
fun FireCapaButton(
    isFiring: Boolean,
    pullIntensity: Float,
    contentDescriptionText: String,
    onFiringChange: (Boolean) -> Unit,
    onDragDelta: (Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val activeColor = if (pullIntensity > 0.15f) CapaCrimson else TacticalAmber
    Box(
        modifier = modifier
            .size(96.dp)
            .testTag("fire_capa_button")
            .semantics { contentDescription = contentDescriptionText }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    onFiringChange(true)
                    var lastPos = down.position
                    do {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change == null || !change.pressed) break
                        val dx = change.position.x - lastPos.x
                        val dy = change.position.y - lastPos.y
                        lastPos = change.position
                        change.consume()
                        onDragDelta(dx, dy)
                    } while (true)
                    onFiringChange(false)
                }
            },
        contentAlignment = Alignment.Center
    ) {
        // Outer glow pulse when pulling capa
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    if (isFiring) activeColor.copy(alpha = 0.28f + pullIntensity * 0.22f)
                    else Color.Black.copy(alpha = 0.32f),
                    CircleShape
                )
                .border(
                    width = if (isFiring) 3.dp else 2.dp,
                    color = if (isFiring) activeColor else Color.White.copy(alpha = 0.72f),
                    shape = CircleShape
                )
        )
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = Icons.Filled.KeyboardArrowUp,
                contentDescription = null,
                tint = if (pullIntensity > 0.15f) Color.White else activeColor,
                modifier = Modifier.size(18.dp).offset(y = (-2).dp)
            )
            Icon(
                imageVector = Icons.Filled.GpsFixed,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(32.dp)
            )
            Text(
                text = if (isFiring && pullIntensity > 0.15f) "CAPA↑" else "ATIRAR",
                style = MaterialTheme.typography.labelSmall,
                fontSize = 9.sp,
                color = if (isFiring) Color.White else Color.White.copy(alpha = 0.85f)
            )
        }
    }
}

@Composable
fun HudActionButton(
    icon: ImageVector,
    label: String? = null,
    badge: String? = null,
    active: Boolean = false,
    accent: Color = Color.White,
    testTag: String,
    contentDescriptionText: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier) {
        Surface(
            color = if (active) accent.copy(alpha = 0.32f) else ObsidianHud,
            shape = CircleShape,
            border = BorderStroke(
                width = if (active) 1.8.dp else 1.dp,
                color = if (active) accent else SlateBorder
            ),
            modifier = Modifier
                .size(50.dp)
                .testTag(testTag)
                .clip(CircleShape)
                .clickable(onClick = onClick)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescriptionText,
                    tint = if (active) accent else Color.White,
                    modifier = Modifier.size(21.dp)
                )
                if (label != null) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 8.sp,
                        color = if (active) accent else Color.White.copy(alpha = 0.8f)
                    )
                }
            }
        }
        if (badge != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .background(accent, RoundedCornerShape(6.dp))
                    .padding(horizontal = 4.dp, vertical = 1.dp)
            ) {
                Text(
                    text = badge,
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 9.sp,
                    color = Color(0xFF0A0F14)
                )
            }
        }
    }
}

@Composable
fun MiniMapRadar(
    playerX: Float,
    playerZ: Float,
    playerYawDeg: Float,
    safeZone: SafeZoneState,
    dots: List<MinimapDot>,
    plane: com.zonadecapa.game.PlaneFlightState = com.zonadecapa.game.PlaneFlightState(),
    isAirborne: Boolean = false,
    modifier: Modifier = Modifier
) {
    val worldSpanMeters = if (isAirborne) 2250f else 180f
    Canvas(
        modifier = modifier
            .size(if (isAirborne) 112.dp else 96.dp)
            .clip(CircleShape)
            .background(Color(0xFF145B7A)) // Tropical ocean backdrop
            .border(1.5.dp, SlateBorder, CircleShape)
    ) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val scale = (size.width * 0.48f) / worldSpanMeters

        fun toX(wx: Float): Float = if (isAirborne) cx + wx * scale else cx + (wx - playerX) * scale
        fun toY(wz: Float): Float = if (isAirborne) cy + wz * scale else cy + (wz - playerZ) * scale

        // Sandy shoreline perimeter & lush 4.8 km island disc
        drawCircle(
            color = Color(0xFFD6BD84),
            radius = 2060f * scale,
            center = Offset(toX(0f), toY(0f))
        )
        drawCircle(
            color = Color(0xFF3E6F33),
            radius = 1980f * scale,
            center = Offset(toX(0f), toY(0f))
        )

        // Highway cross roads spanning the massive island
        val roadCol = Color(0xFF3E444B)
        val roadStroke = (if (isAirborne) 28f else 7.6f) * scale
        drawLine(roadCol, Offset(toX(0f), toY(-1850f)), Offset(toX(0f), toY(1850f)), strokeWidth = roadStroke.coerceAtLeast(1.4f))
        drawLine(roadCol, Offset(toX(-1850f), toY(0f)), Offset(toX(1850f), toY(0f)), strokeWidth = roadStroke.coerceAtLeast(1.4f))

        // Central Clock Tower concrete plaza & tower footprint
        drawRect(
            color = Color(0xFFB5AC99),
            topLeft = Offset(toX(-21f), toY(-21f)),
            size = androidx.compose.ui.geometry.Size((42f * scale).coerceAtLeast(4f), (42f * scale).coerceAtLeast(4f))
        )
        drawRect(
            color = Color(0xFF8A4E36),
            topLeft = Offset(toX(-4.5f), toY(-4.5f)),
            size = androidx.compose.ui.geometry.Size((9f * scale).coerceAtLeast(2f), (9f * scale).coerceAtLeast(2f))
        )

        // Outer named sector markers
        val sectorCoords = listOf(
            0f to -640f, 680f to -420f, 760f to 440f, -620f to -540f,
            -780f to 260f, 0f to 780f, -1240f to -110f, 1260f to -40f
        )
        for ((sx, sz) in sectorCoords) {
            drawCircle(
                color = Color(0xFFD6B98C),
                radius = if (isAirborne) 3.2f else (18f * scale).coerceAtLeast(2.5f),
                center = Offset(toX(sx), toY(sz))
            )
        }

        // Radar range ring
        drawCircle(Color.White.copy(alpha = 0.14f), size.width * 0.28f, Offset(cx, cy), style = Stroke(1f))

        // Active Safe Zone circle
        drawCircle(
            color = GlooCyan,
            radius = safeZone.currentRadius * scale,
            center = Offset(toX(safeZone.currentX), toY(safeZone.currentZ)),
            style = Stroke(width = 2.0f)
        )

        // Next Safe Zone dashed circle
        drawCircle(
            color = Color.White.copy(alpha = 0.72f),
            radius = safeZone.nextRadius * scale,
            center = Offset(toX(safeZone.nextX), toY(safeZone.nextZ)),
            style = Stroke(width = 1.4f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 5f)))
        )

        // Airplane flight path dashed amber line
        if (plane.active || isAirborne) {
            drawLine(
                color = TacticalAmber.copy(alpha = 0.85f),
                start = Offset(toX(plane.startX), toY(plane.startZ)),
                end = Offset(toX(plane.endX), toY(plane.endZ)),
                strokeWidth = 2.2f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(7f, 5f))
            )
            drawCircle(
                color = Color.White,
                radius = 4.2f,
                center = Offset(toX(plane.x), toY(plane.z))
            )
        }

        for (dot in dots) {
            val dx = if (isAirborne) cx + (playerX + dot.relX) * scale else cx + dot.relX * scale
            val dy = if (isAirborne) cy + (playerZ + dot.relZ) * scale else cy + dot.relZ * scale
            if (hypot(dx - cx, dy - cy) > size.width * 0.46f) continue
            val col = when (dot.kind) {
                "enemy_fire", "enemy" -> CapaCrimson
                "training_bot" -> TacticalAmber
                "ally" -> Color(0xFF39E6C4)
                "gloo" -> GlooCyan
                else -> BodyGold
            }
            val r = when (dot.kind) {
                "enemy_fire", "training_bot" -> 4.0f
                "ally" -> 3.6f
                else -> 2.4f
            }
            drawCircle(col, r, Offset(dx, dy))
        }

        // Player heading arrow
        val px = if (isAirborne) toX(playerX) else cx
        val py = if (isAirborne) toY(playerZ) else cy
        val rad = Math.toRadians(playerYawDeg.toDouble()).toFloat()
        val fx = sin(rad)
        val fz = -cos(rad)
        val rx = cos(rad)
        val rz = sin(rad)
        val tip = Offset(px + fx * 8.5f, py + fz * 8.5f)
        val left = Offset(px - fx * 5.5f - rx * 5f, py - fz * 5.5f - rz * 5f)
        val right = Offset(px - fx * 5.5f + rx * 5f, py - fz * 5.5f + rz * 5f)
        val path = Path().apply {
            moveTo(tip.x, tip.y)
            lineTo(left.x, left.y)
            lineTo(right.x, right.y)
            close()
        }
        drawPath(path, TacticalAmber)
    }
}

