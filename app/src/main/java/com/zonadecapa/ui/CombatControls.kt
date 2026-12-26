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
    modifier: Modifier = Modifier
) {
    val worldSpanMeters = 108f
    Canvas(
        modifier = modifier
            .size(96.dp)
            .clip(CircleShape)
            .background(Color(0xFF145B7A)) // Tropical ocean backdrop
            .border(1.5.dp, SlateBorder, CircleShape)
    ) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val scale = (size.width * 0.48f) / worldSpanMeters

        fun toX(wx: Float): Float = cx + (wx - playerX) * scale
        fun toY(wz: Float): Float = cy + (wz - playerZ) * scale

        // Sandy shoreline perimeter & lush island disc
        drawCircle(
            color = Color(0xFFD6BD84),
            radius = 102f * scale,
            center = Offset(toX(0f), toY(0f))
        )
        drawCircle(
            color = Color(0xFF3E6F33),
            radius = 94f * scale,
            center = Offset(toX(0f), toY(0f))
        )

        // Asphalt cross roads (N/S and E/W)
        val roadCol = Color(0xFF3E444B)
        drawLine(roadCol, Offset(toX(0f), toY(-89f)), Offset(toX(0f), toY(89f)), strokeWidth = 7.6f * scale)
        drawLine(roadCol, Offset(toX(-89f), toY(0f)), Offset(toX(89f), toY(0f)), strokeWidth = 7.6f * scale)

        // Central Clock Tower concrete plaza & tower footprint
        drawRect(
            color = Color(0xFFB5AC99),
            topLeft = Offset(toX(-21f), toY(-21f)),
            size = androidx.compose.ui.geometry.Size(42f * scale, 42f * scale)
        )
        drawRect(
            color = Color(0xFF8A4E36),
            topLeft = Offset(toX(-4.5f), toY(-4.5f)),
            size = androidx.compose.ui.geometry.Size(9f * scale, 9f * scale)
        )

        // Factory / Galpão (North)
        drawRect(
            color = Color(0xFF5D6A77),
            topLeft = Offset(toX(-22f), toY(-75f)),
            size = androidx.compose.ui.geometry.Size(44f * scale, 30f * scale)
        )

        // Six 2-story houses
        val houseCoords = listOf(
            -44f to -28f, 44f to -28f, -46f to 28f, 46f to 28f, -66f to 0f, 66f to 4f
        )
        for ((hx, hz) in houseCoords) {
            drawRect(
                color = Color(0xFF9F4C34),
                topLeft = Offset(toX(hx - 6f), toY(hz - 4.8f)),
                size = androidx.compose.ui.geometry.Size(12f * scale, 9.6f * scale)
            )
        }

        // Southern stone bridge crossing cove at (32, 74)
        drawRect(
            color = Color(0xFF9C988F),
            topLeft = Offset(toX(20f), toY(70.3f)),
            size = androidx.compose.ui.geometry.Size(24f * scale, 7.4f * scale)
        )

        // Radar range ring
        drawCircle(Color.White.copy(alpha = 0.14f), size.width * 0.28f, Offset(cx, cy), style = Stroke(1f))

        // Active Safe Zone circle
        drawCircle(
            color = GlooCyan,
            radius = safeZone.currentRadius * scale,
            center = Offset(toX(safeZone.currentX), toY(safeZone.currentZ)),
            style = Stroke(width = 2.2f)
        )

        // Next Safe Zone dashed circle
        drawCircle(
            color = Color.White.copy(alpha = 0.72f),
            radius = safeZone.nextRadius * scale,
            center = Offset(toX(safeZone.nextX), toY(safeZone.nextZ)),
            style = Stroke(width = 1.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 5f)))
        )

        for (dot in dots) {
            val dx = cx + dot.relX * scale
            val dy = cy + dot.relZ * scale
            if (hypot(dx - cx, dy - cy) > size.width * 0.46f) continue
            val col = when (dot.kind) {
                "enemy_fire" -> CapaCrimson
                "training_bot" -> TacticalAmber
                "gloo" -> GlooCyan
                else -> BodyGold
            }
            val r = if (dot.kind == "enemy_fire" || dot.kind == "training_bot") 4.2f else 2.6f
            drawCircle(col, r, Offset(dx, dy))
        }

        // Player heading arrow in center
        val rad = Math.toRadians(playerYawDeg.toDouble()).toFloat()
        val fx = sin(rad)
        val fz = -cos(rad)
        val rx = cos(rad)
        val rz = sin(rad)
        val tip = Offset(cx + fx * 9f, cy + fz * 9f)
        val left = Offset(cx - fx * 6f - rx * 5.5f, cy - fz * 6f - rz * 5.5f)
        val right = Offset(cx - fx * 6f + rx * 5.5f, cy - fz * 6f + rz * 5.5f)
        val path = Path().apply {
            moveTo(tip.x, tip.y)
            lineTo(left.x, left.y)
            lineTo(right.x, right.y)
            close()
        }
        drawPath(path, TacticalAmber)
    }
}
