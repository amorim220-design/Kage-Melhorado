package com.example.game.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.DoubleArrow
import androidx.compose.material.icons.filled.LocalDrink
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.game.engine.KageGameEngine
import com.example.game.model.HudSnapshot
import com.example.ui.theme.*

/**
 * Large, ergonomic, zero-latency multi-touch controls for mobile landscape play.
 * Features variable jump height (release cuts jump peak), radial cooldown rings on
 * Dash/Parry/Power pads, and instant pointer down/up detection with zero click debounce lag.
 */
@Composable
fun KageTouchControls(
    engine: KageGameEngine,
    hud: HudSnapshot,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        // BOTTOM-LEFT: Large directional pads + P01 Corte Relâmpago power slot (UI01 square slot)
        Column(
            modifier = Modifier.align(Alignment.BottomStart),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.Start
        ) {
            // P01 Corte Relâmpago (UI01 square copper-bordered power button)
            TouchActionPad(
                icon = Icons.Filled.Bolt,
                label = stringResource(R.string.btn_power),
                cd = stringResource(R.string.cd_power),
                tag = "btn_power",
                size = 56.dp,
                accentColor = if (hud.powerReady) KageElectricCyan else KageMutedText,
                fillColor = if (hud.powerReady) KageIndigo.copy(alpha = 0.85f) else KageGraphite.copy(alpha = 0.55f),
                cooldownFrac = hud.powerCooldownFrac,
                isSquare = true,
                onDown = { engine.input.powerPressed = true },
                onUp = {}
            )

            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                TouchActionPad(
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    label = "ESQ",
                    cd = stringResource(R.string.cd_move_left),
                    tag = "btn_left",
                    size = 66.dp,
                    accentColor = KageCopperBright,
                    fillColor = KageGraphite.copy(alpha = 0.72f),
                    onDown = { engine.input.moveLeft = true },
                    onUp = { engine.input.moveLeft = false }
                )
                TouchActionPad(
                    icon = Icons.AutoMirrored.Filled.ArrowForward,
                    label = "DIR",
                    cd = stringResource(R.string.cd_move_right),
                    tag = "btn_right",
                    size = 66.dp,
                    accentColor = KageCopperBright,
                    fillColor = KageGraphite.copy(alpha = 0.72f),
                    onDown = { engine.input.moveRight = true },
                    onUp = { engine.input.moveRight = false }
                )
            }
        }

        // BOTTOM-RIGHT: Ergonomic Action Cluster (Attack, Jump, Dash, Parry, UI01 Heal Flask)
        Column(
            modifier = Modifier.align(Alignment.BottomEnd),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Upper row: Heal Flask (UI01 circular flask) + Parry + Dash
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TouchActionPad(
                    icon = Icons.Filled.LocalDrink,
                    label = "${hud.healCharges}",
                    cd = stringResource(R.string.cd_heal),
                    tag = "btn_heal",
                    size = 52.dp,
                    accentColor = if (hud.healCharges > 0 && hud.hp < hud.maxHp) KageElectricCyan else KageMutedText,
                    fillColor = KageIndigo.copy(alpha = if (hud.healCharges > 0) 0.82f else 0.45f),
                    onDown = { engine.input.healPressed = true },
                    onUp = {}
                )
                TouchActionPad(
                    icon = Icons.Filled.Shield,
                    label = stringResource(R.string.btn_parry),
                    cd = stringResource(R.string.cd_parry),
                    tag = "btn_parry",
                    size = 58.dp,
                    accentColor = if (hud.parryReady) KageAmber else KageMutedText,
                    fillColor = KageGraphite.copy(alpha = 0.78f),
                    cooldownFrac = hud.parryCooldownFrac,
                    onDown = {
                        engine.input.parryPressed = true
                        engine.input.parryHeld = true
                    },
                    onUp = { engine.input.parryHeld = false }
                )
                TouchActionPad(
                    icon = Icons.Filled.DoubleArrow,
                    label = stringResource(R.string.btn_dash),
                    cd = stringResource(R.string.cd_dash),
                    tag = "btn_dash",
                    size = 58.dp,
                    accentColor = if (hud.dashReady) KageElectricCyan else KageMutedText,
                    fillColor = KageIndigo.copy(alpha = 0.78f),
                    cooldownFrac = hud.dashCooldownFrac,
                    onDown = { engine.input.dashPressed = true },
                    onUp = {}
                )
            }

            // Lower row: Heavy/Launcher/Plunge + Primary Attack + Jump
            val heavyLabel = when {
                hud.canRiposte -> stringResource(R.string.btn_riposte)
                hud.isAirborne -> stringResource(R.string.btn_plunge)
                hud.canLauncher -> stringResource(R.string.btn_launcher)
                else -> stringResource(R.string.btn_heavy)
            }
            val heavyAccent = when {
                hud.canRiposte || hud.isAirborne || hud.canLauncher -> KageElectricCyan
                else -> KageCopperBright
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                TouchActionPad(
                    icon = Icons.Filled.Bolt,
                    label = heavyLabel,
                    cd = stringResource(R.string.cd_heavy),
                    tag = "btn_heavy",
                    size = 60.dp,
                    accentColor = heavyAccent,
                    fillColor = if (hud.canLauncher || hud.isAirborne || hud.canRiposte) {
                        KageIndigo.copy(alpha = 0.86f)
                    } else {
                        KageGraphite.copy(alpha = 0.82f)
                    },
                    onDown = { engine.input.heavyPressed = true },
                    onUp = {}
                )
                TouchActionPad(
                    icon = Icons.Filled.Bolt,
                    label = if (hud.canRiposte) stringResource(R.string.btn_riposte) else stringResource(R.string.btn_attack),
                    cd = stringResource(R.string.cd_attack),
                    tag = "btn_attack",
                    size = 72.dp,
                    accentColor = if (hud.canRiposte) KageElectricCyan else KageAmber,
                    fillColor = if (hud.canRiposte) KageIndigo.copy(alpha = 0.88f) else KageCopper.copy(alpha = 0.54f),
                    onDown = { engine.input.attackPressed = true },
                    onUp = {}
                )
                TouchActionPad(
                    icon = Icons.Filled.ArrowUpward,
                    label = stringResource(R.string.btn_jump),
                    cd = stringResource(R.string.cd_jump),
                    tag = "btn_jump",
                    size = 62.dp,
                    accentColor = KageAshText,
                    fillColor = KageIndigo.copy(alpha = 0.80f),
                    onDown = { engine.input.jumpPressed = true },
                    onUp = { engine.input.jumpReleased = true }
                )
            }
        }
    }
}

@Composable
private fun TouchActionPad(
    icon: ImageVector,
    label: String,
    cd: String,
    tag: String,
    size: Dp,
    accentColor: Color,
    fillColor: Color,
    cooldownFrac: Float = 0f,
    isSquare: Boolean = false,
    onDown: () -> Unit,
    onUp: () -> Unit
) {
    var pressed by remember { mutableStateOf(false) }
    val shape = if (isSquare) RoundedCornerShape(12.dp) else CircleShape
    val bg = if (pressed) accentColor.copy(alpha = 0.45f) else fillColor

    Box(
        modifier = Modifier
            .size(size.coerceAtLeast(48.dp))
            .testTag(tag)
            .semantics { contentDescription = cd }
            .clip(shape)
            .background(bg)
            .border(
                width = if (pressed) 2.5.dp else 1.8.dp,
                color = if (pressed) KageElectricCyan else accentColor.copy(alpha = 0.90f),
                shape = shape
            )
            .pointerInput(tag) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    pressed = true
                    onDown()
                    waitForUpOrCancellation()
                    pressed = false
                    onUp()
                }
            },
        contentAlignment = Alignment.Center
    ) {
        if (cooldownFrac > 0.02f) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val inset = 3.dp.toPx()
                drawArc(
                    color = KageElectricCyan.copy(alpha = 0.72f),
                    startAngle = -90f,
                    sweepAngle = 360f * (1f - cooldownFrac),
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = Size(this.size.width - inset * 2f, this.size.height - inset * 2f),
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                )
            }
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (pressed) Color.White else accentColor,
                modifier = Modifier.size((size.value * 0.40f).dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    color = KageAshText,
                    fontSize = 9.sp
                ),
                maxLines = 1
            )
        }
    }
}
