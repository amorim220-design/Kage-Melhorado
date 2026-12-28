package com.example.game.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.game.model.HudSnapshot
import com.example.game.model.StyleRank
import com.example.ui.theme.*

/**
 * UI01-faithful HUD with enhanced combat feedback:
 * - Top-left: Angled graphite/indigo/copper HP (with delayed damage ghost bar) & Energy bars + circular electric medallion + Style Rank & Combo badge
 * - Top-center: Boss B01 bar (with delayed damage trail & Phase II styling) + Status Toasts
 * - Top-right: Zone pill, real measured FPS counter, Audio Mute toggle, Brightness boost toggle, Pause button
 * - Bottom-center: UI01 copper-framed dialogue / R01 interact strip
 */
@Composable
fun KageHudOverlay(
    hud: HudSnapshot,
    onPauseClick: () -> Unit,
    onToggleBrightness: () -> Unit,
    onToggleMute: () -> Unit,
    onInteractClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        // TOP-LEFT: UI01 Vital Bars + Thunder Medallion + Style Rank
        Row(
            modifier = Modifier.align(Alignment.TopStart),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                // Angled HP Bar (Amber/Copper fill over delayed white-red damage trail)
                AngledStatusBar(
                    fraction = (hud.hp.toFloat() / hud.maxHp).coerceIn(0f, 1f),
                    ghostFraction = (hud.displayHp / hud.maxHp).coerceIn(0f, 1f),
                    fillBrush = Brush.horizontalGradient(
                        if (hud.hp <= 28) listOf(KageDangerRed, KageAmber) else listOf(KageCopper, KageAmber)
                    ),
                    widthDp = 178f,
                    heightDp = 18f,
                    label = "${hud.hp}/${hud.maxHp}"
                )
                // Angled Energy Bar (Electric Cyan fill)
                AngledStatusBar(
                    fraction = (hud.energy / hud.maxEnergy).coerceIn(0f, 1f),
                    ghostFraction = (hud.energy / hud.maxEnergy).coerceIn(0f, 1f),
                    fillBrush = Brush.horizontalGradient(listOf(KageIndigoLight, KageElectricCyan)),
                    widthDp = 154f,
                    heightDp = 12f,
                    label = "${hud.energy.toInt()}"
                )
            }

            // UI01 Circular Electric Medallion
            Box(
                modifier = Modifier.size(46.dp),
                contentAlignment = Alignment.Center
            ) {
                val energyFrac = (hud.energy / hud.maxEnergy).coerceIn(0f, 1f)
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawCircle(color = KageIndigo, radius = size.minDimension * 0.46f)
                    drawCircle(
                        color = KageCopper,
                        radius = size.minDimension * 0.46f,
                        style = Stroke(width = 2.6.dp.toPx())
                    )
                    drawArc(
                        color = KageElectricCyan,
                        startAngle = -90f,
                        sweepAngle = 360f * energyFrac,
                        useCenter = false,
                        topLeft = Offset(3.dp.toPx(), 3.dp.toPx()),
                        size = Size(size.width - 6.dp.toPx(), size.height - 6.dp.toPx()),
                        style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
                Icon(
                    imageVector = Icons.Filled.Bolt,
                    contentDescription = stringResource(R.string.hud_energy_label),
                    tint = if (hud.powerReady) KageElectricCyan else KageMutedText,
                    modifier = Modifier.size(22.dp)
                )
            }

            // Style Rank + Combo + Active Katana Technique badge
            AnimatedVisibility(
                visible = hud.comboCount >= 2 || hud.lastMoveName.isNotEmpty() || hud.styleRank != StyleRank.NONE,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                val rankColor = if (hud.styleRank != StyleRank.NONE) Color(hud.styleRank.colorArgb) else KageElectricCyan
                Surface(
                    color = KageIndigo.copy(alpha = 0.88f),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier
                        .testTag("hud_style_badge")
                        .border(
                            1.2.dp,
                            if (hud.canRiposte) KageAmber else rankColor,
                            RoundedCornerShape(6.dp)
                        )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        if (hud.styleRank != StyleRank.NONE) {
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(KageGraphiteDeep)
                                    .border(1.5.dp, rankColor, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = hud.styleRank.letter,
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        color = rankColor,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 14.sp
                                    )
                                )
                            }
                        }
                        Column {
                            if (hud.comboCount >= 2) {
                                Text(
                                    text = stringResource(R.string.hud_combo_format, hud.comboCount),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = KageElectricCyan,
                                        fontSize = 12.sp
                                    )
                                )
                            } else if (hud.styleRank != StyleRank.NONE) {
                                Text(
                                    text = hud.styleRank.title,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = rankColor,
                                        fontSize = 10.sp
                                    )
                                )
                            }
                            if (hud.lastMoveName.isNotEmpty()) {
                                Text(
                                    text = hud.lastMoveName,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = KageAmber,
                                        fontSize = 10.sp
                                    ),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }

        // TOP-CENTER: Boss B01 Health Bar OR Status Toast
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .widthIn(max = 320.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (hud.bossActive) {
                BossHealthPanel(hud = hud)
            }
            AnimatedVisibility(visible = hud.statusToast != null, enter = fadeIn(), exit = fadeOut()) {
                hud.statusToast?.let { toast ->
                    Surface(
                        color = KageGraphite.copy(alpha = 0.90f),
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier.border(1.dp, KageAmber, RoundedCornerShape(6.dp))
                    ) {
                        Text(
                            text = toast,
                            style = MaterialTheme.typography.labelSmall.copy(color = KageAmber),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // TOP-RIGHT: Zone indicator, Measured FPS, Audio Mute Toggle, Brightness Toggle, Pause Button
        Row(
            modifier = Modifier.align(Alignment.TopEnd),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Zone Pill
            Surface(
                color = KageGraphite.copy(alpha = 0.85f),
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier.border(1.dp, KageCopper.copy(alpha = 0.8f), RoundedCornerShape(6.dp))
            ) {
                Text(
                    text = "${hud.zone.code} · ${hud.zone.displayName}",
                    style = MaterialTheme.typography.labelSmall.copy(color = KageAshText),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                    maxLines = 1
                )
            }

            // Real Measured FPS Badge
            val fpsColor = when {
                hud.fps >= 50 -> KageElectricCyan
                hud.fps >= 30 -> KageAmber
                else -> KageDangerRed
            }
            Surface(
                color = KageGraphiteDeep.copy(alpha = 0.90f),
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier
                    .testTag("hud_fps_badge")
                    .border(1.dp, fpsColor.copy(alpha = 0.85f), RoundedCornerShape(6.dp))
            ) {
                Text(
                    text = stringResource(R.string.hud_fps_format, hud.fps),
                    style = MaterialTheme.typography.labelSmall.copy(color = fpsColor, fontSize = 11.sp),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                )
            }

            // Audio Mute Toggle Button
            IconButton(
                onClick = onToggleMute,
                modifier = Modifier
                    .testTag("hud_mute_button")
                    .clip(CircleShape)
                    .background(if (hud.muted) KageDangerRed.copy(alpha = 0.25f) else KageGraphite.copy(alpha = 0.82f))
                    .border(1.dp, if (hud.muted) KageDangerRed else KageCopper, CircleShape)
            ) {
                Icon(
                    imageVector = if (hud.muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = stringResource(R.string.cd_mute),
                    tint = if (hud.muted) KageDangerRed else KageElectricCyan,
                    modifier = Modifier.size(20.dp)
                )
            }

            // Mobile Readability Brightness Boost Button
            IconButton(
                onClick = onToggleBrightness,
                modifier = Modifier
                    .testTag("hud_brightness_button")
                    .clip(CircleShape)
                    .background(if (hud.highBrightness) KageAmber.copy(alpha = 0.28f) else KageGraphite.copy(alpha = 0.82f))
                    .border(1.dp, if (hud.highBrightness) KageAmber else KageCopper, CircleShape)
            ) {
                Icon(
                    imageVector = Icons.Filled.WbSunny,
                    contentDescription = stringResource(R.string.cd_brightness),
                    tint = if (hud.highBrightness) KageAmber else KageAshText,
                    modifier = Modifier.size(20.dp)
                )
            }

            // Pause Button
            IconButton(
                onClick = onPauseClick,
                modifier = Modifier
                    .testTag("hud_pause_button")
                    .clip(CircleShape)
                    .background(KageGraphite.copy(alpha = 0.85f))
                    .border(1.dp, KageCopper, CircleShape)
            ) {
                Icon(
                    imageVector = Icons.Filled.Pause,
                    contentDescription = stringResource(R.string.cd_pause),
                    tint = KageAshText,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        // BOTTOM-CENTER: UI01 Dialogue / Registro R01 Prompt Strip
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 6.dp)
                .widthIn(max = 360.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AnimatedVisibility(visible = hud.nearR01, enter = fadeIn(), exit = fadeOut()) {
                Surface(
                    color = KageIndigo.copy(alpha = 0.92f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .testTag("interact_r01_button")
                        .heightIn(min = 48.dp)
                        .border(1.5.dp, KageAmber, RoundedCornerShape(8.dp))
                        .clickable { onInteractClick() }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.MenuBook,
                            contentDescription = null,
                            tint = KageAmber,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "[E] ${stringResource(R.string.btn_interact)}",
                            style = MaterialTheme.typography.labelLarge.copy(color = KageAmber)
                        )
                    }
                }
            }

            AnimatedVisibility(visible = hud.dialogue != null, enter = fadeIn(), exit = fadeOut()) {
                hud.dialogue?.let { dlg ->
                    Surface(
                        color = KageIndigo.copy(alpha = 0.90f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.border(1.5.dp, KageCopper, RoundedCornerShape(8.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = dlg.speaker.uppercase(),
                                style = MaterialTheme.typography.labelSmall.copy(color = KageAmber)
                            )
                            Text(
                                text = dlg.text,
                                style = MaterialTheme.typography.bodyMedium.copy(color = KageAshText),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AngledStatusBar(
    fraction: Float,
    ghostFraction: Float,
    fillBrush: Brush,
    widthDp: Float,
    heightDp: Float,
    label: String
) {
    Box(
        modifier = Modifier
            .width(widthDp.dp)
            .height(heightDp.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val slant = size.height * 0.65f
            val bgPath = Path().apply {
                moveTo(0f, 0f)
                lineTo(size.width, 0f)
                lineTo((size.width - slant).coerceAtLeast(0f), size.height)
                lineTo(0f, size.height)
                close()
            }
            drawPath(bgPath, color = KageIndigo.copy(alpha = 0.92f))

            // Delayed white-red damage ghost trail
            if (ghostFraction > fraction + 0.005f) {
                val ghostW = (size.width * ghostFraction).coerceIn(0f, size.width)
                val ghostPath = Path().apply {
                    moveTo(0f, 0f)
                    lineTo(ghostW, 0f)
                    lineTo((ghostW - slant * ghostFraction).coerceAtLeast(0f), size.height)
                    lineTo(0f, size.height)
                    close()
                }
                drawPath(ghostPath, color = KageAshText.copy(alpha = 0.78f))
            }

            val fillW = (size.width * fraction).coerceIn(0f, size.width)
            if (fillW > 2f) {
                val fillPath = Path().apply {
                    moveTo(0f, 0f)
                    lineTo(fillW, 0f)
                    lineTo((fillW - slant * fraction).coerceAtLeast(0f), size.height)
                    lineTo(0f, size.height)
                    close()
                }
                drawPath(fillPath, brush = fillBrush)
            }

            drawPath(bgPath, color = KageCopper, style = Stroke(width = 1.8.dp.toPx()))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                color = KageAshText,
                fontSize = if (heightDp >= 16f) 10.sp else 9.sp,
                fontWeight = FontWeight.Bold
            ),
            modifier = Modifier.padding(start = 7.dp)
        )
    }
}

@Composable
private fun BossHealthPanel(hud: HudSnapshot) {
    val hpFrac = (hud.bossHp.toFloat() / hud.bossMaxHp).coerceIn(0f, 1f)
    val ghostFrac = (hud.bossDisplayHp / hud.bossMaxHp).coerceIn(0f, 1f)
    Surface(
        color = KageGraphiteDeep.copy(alpha = 0.90f),
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                1.5.dp,
                when {
                    hud.bossStaggered -> KageAmber
                    hud.bossPhase == 2 -> KageVoidViolet
                    else -> KageCopper
                },
                RoundedCornerShape(8.dp)
            )
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (hud.bossStaggered) "${stringResource(R.string.boss_b01_name)} · EXPOSTO!" else stringResource(R.string.boss_b01_name),
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = if (hud.bossStaggered) KageAmber else KageAshText,
                        fontSize = 11.sp
                    )
                )
                Text(
                    text = if (hud.bossPhase == 2) "ETAPA II · ${hud.bossHp}" else "${hud.bossHp}/${hud.bossMaxHp}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = if (hud.bossPhase == 2) KageVoidViolet else KageAmber,
                        fontSize = 10.sp
                    )
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(KageIndigo)
            ) {
                // Delayed damage trail on Boss HP bar
                if (ghostFrac > hpFrac) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(ghostFrac)
                            .fillMaxHeight()
                            .background(KageAshText.copy(alpha = 0.72f))
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth(hpFrac)
                        .fillMaxHeight()
                        .background(
                            Brush.horizontalGradient(
                                if (hud.bossPhase == 2) listOf(KageVoidViolet, KageAmber)
                                else listOf(KageCopper, KageAmber)
                            )
                        )
                )
            }
        }
    }
}
