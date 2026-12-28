package com.example.game.render

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.example.game.assets.KageAssetStore
import com.example.game.engine.KageGameEngine
import com.example.game.model.*
import com.example.ui.theme.*
import kotlin.math.*

/**
 * High-performance 60 FPS Compose Canvas renderer for F01 — Aldeia sem Amanhecer.
 * Features 6 enhanced parallax layers, zone-distinct environmental storytelling & lighting,
 * forked storm lightning, wet-ground rain ripples & light pools, procedural character
 * squash/stretch/tilt/breathing transforms, real sprite Dash Ghosts, multi-kind particle
 * simulation, and zero-allocation floating combat numbers.
 */
@Composable
fun KageWorldCanvas(
    engine: KageGameEngine,
    assets: KageAssetStore,
    frameTick: Long,
    modifier: Modifier = Modifier
) {
    // Pre-allocated native Paint for zero-allocation combat numbers & alert markers
    val floatTextPaint = remember {
        android.graphics.Paint().apply {
            textAlign = android.graphics.Paint.Align.CENTER
            isFakeBoldText = true
            isAntiAlias = true
        }
    }

    // Reading frameTick binds Compose Canvas redraws directly to our 60fps simulation loop
    val tick = frameTick
    Canvas(modifier = modifier.fillMaxSize()) {
        if (tick < 0L || size.width <= 1f || size.height <= 1f) return@Canvas

        val worldViewHeight = 7.6f
        val ppu = size.height / worldViewHeight
        val worldViewWidth = size.width / ppu
        engine.viewportWorldWidth = worldViewWidth

        val shakeX = if (engine.cameraShake > 0f) {
            sin(engine.worldTime * 75f) * engine.cameraShake * ppu * 0.36f
        } else 0f
        val shakeY = if (engine.cameraShake > 0f) {
            cos(engine.worldTime * 61f) * engine.cameraShake * ppu * 0.26f
        } else 0f

        val camX = engine.cameraX + engine.cameraPunchX
        val camYOffsetPx = engine.cameraY * ppu * 0.42f
        val groundBaseY = size.height * 0.775f + camYOffsetPx

        fun toScreenX(wx: Float): Float = size.width * 0.5f + (wx - camX) * ppu + shakeX
        fun toScreenY(wy: Float): Float = groundBaseY - wy * ppu + shakeY

        val brightnessFilter = if (engine.highBrightness) {
            ColorFilter.colorMatrix(
                ColorMatrix(
                    floatArrayOf(
                        1.24f, 0f, 0f, 0f, 18f,
                        0f, 1.24f, 0f, 0f, 20f,
                        0f, 0f, 1.24f, 0f, 24f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
        } else null

        val boss = engine.enemies.firstOrNull { it.type == EnemyType.B01_ASH_GUARDIAN }
        val bossPhase2Active = engine.bossArenaLocked && boss != null && boss.bossPhase == 2 && boss.behavior != EnemyBehavior.DEAD

        // 1. L00 SKY (parallax 0.05) + Forked Storm Lightning
        drawTiledParallaxLayer(
            image = assets.l00Sky,
            camX = camX,
            parallax = GameConstants.PARALLAX_L00,
            ppu = ppu,
            tileWorldW = 24f,
            topY = 0f,
            drawHeight = size.height,
            alpha = 1f,
            colorFilter = brightnessFilter
        )

        val stormCycle = if (bossPhase2Active) 4.8f else 8.2f
        val stormPhase = engine.worldTime % stormCycle
        val lightningStrength = if (stormPhase < 0.24f) {
            val f = (0.24f - stormPhase) / 0.24f
            // Realistic double-flicker lightning envelope
            if (stormPhase in 0.08f..0.12f) f * 0.35f else f
        } else 0f

        if (lightningStrength > 0.01f) {
            val boltColor = if (bossPhase2Active) KageVoidViolet else KageElectricCyan
            val boltSeed = (engine.worldTime / stormCycle).toInt()
            val boltX = size.width * (0.22f + ((boltSeed * 37) % 58) / 100f)
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(boltColor.copy(alpha = lightningStrength * 0.28f), Color.Transparent),
                    center = Offset(boltX, size.height * 0.14f),
                    radius = size.width * 0.72f
                )
            )
            // Forked sky lightning bolt behind distant mountains
            drawForkedLightning(boltX, 0f, size.height * 0.56f, boltColor, lightningStrength, boltSeed)
        }

        // 2. L01 DISTANT MISTY MOUNTAINS (parallax 0.18) — freshly rebuilt clean atmospheric layer
        drawTiledParallaxLayer(
            image = assets.l01Mountains,
            camX = camX,
            parallax = GameConstants.PARALLAX_L01,
            ppu = ppu,
            tileWorldW = 22f,
            topY = size.height * 0.05f + camYOffsetPx * 0.18f,
            drawHeight = size.height * 0.88f,
            alpha = 0.96f,
            colorFilter = brightnessFilter
        )

        // Atmospheric valley mist separation veil between distant mountains and village midground
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.Transparent,
                    (if (bossPhase2Active) KageVoidViolet else KageIndigoLight).copy(alpha = 0.16f),
                    Color.Transparent
                ),
                startY = size.height * 0.36f,
                endY = size.height * 0.78f
            )
        )

        // 3. L02 MIDGROUND VILLAGE & LANTERNS (parallax 0.35)
        drawTiledParallaxLayer(
            image = assets.l02Midground,
            camX = camX,
            parallax = GameConstants.PARALLAX_L02,
            ppu = ppu,
            tileWorldW = 19.5f,
            topY = size.height * 0.08f + camYOffsetPx * 0.35f,
            drawHeight = size.height * 0.86f,
            alpha = 0.98f,
            colorFilter = brightnessFilter
        )

        // Zone-distinct architectural art accents & atmospheric lighting (Z01..Z04)
        drawZoneAtmosphere(engine, assets, ::toScreenX, ppu, brightnessFilter, bossPhase2Active)

        // 4. L03 NEAR BACKGROUND RUINED HOUSES (parallax 0.65)
        val l03Alpha = if (camX > 75f) 0.44f else 0.95f
        drawTiledParallaxLayer(
            image = assets.l03NearBg,
            camX = camX,
            parallax = GameConstants.PARALLAX_L03,
            ppu = ppu,
            tileWorldW = 17.5f,
            topY = size.height * 0.14f + camYOffsetPx * 0.65f,
            drawHeight = size.height * 0.78f,
            alpha = l03Alpha,
            colorFilter = brightnessFilter
        )

        // Far rain layer (depth cue between ruins and playable plane)
        drawRainStreaks(engine.worldTime, camX, count = 26, alpha = 0.09f, speedMult = 0.78f, strokeW = 1.1f)

        // Low-altitude drifting ground fog behind characters
        drawRollingGroundMist(engine.worldTime, camX, groundBaseY, ppu, engine.currentZone, bossPhase2Active)

        // 5. L04 PLAYABLE GROUND TERRAIN (parallax 1.00) + wet road sheen & rain ripples
        drawPlayableTerrainL04(
            terrain = assets.l04Terrain,
            camX = camX,
            ppu = ppu,
            groundBaseY = groundBaseY + shakeY,
            shakeX = shakeX,
            worldTime = engine.worldTime,
            zone = engine.currentZone,
            colorFilter = brightnessFilter
        )

        // Dynamic wet-ground light pools under Kage, Boss, and Lanterns
        drawWetGroundLightPools(engine, ::toScreenX, ::toScreenY, ppu)

        // World Props: Zone street lanterns, forge hearths, R01 Shrine, Z04 Checkpoint, Boss Barriers
        drawWorldProps(engine, ::toScreenX, ::toScreenY, ppu)

        // 6. ACTORS: Real Sprite Dash Ghosts, Enemies, Boss B01, Kage
        drawDashGhosts(engine.dashGhosts, assets, ::toScreenX, ::toScreenY, ppu)

        for (e in engine.enemies) {
            if (e.behavior == EnemyBehavior.DEAD && e.deathTimer > 3.5f) continue
            drawEnemy(e, assets, ::toScreenX, ::toScreenY, ppu, engine.worldTime, floatTextPaint)
        }

        drawKage(engine.player, assets, ::toScreenX, ::toScreenY, ppu, engine.worldTime)

        // 7. PROJECTILES, PARTICLES & COMBAT VFX
        drawProjectiles(engine.projectiles, ::toScreenX, ::toScreenY, ppu, engine.worldTime)
        drawParticles(engine.particles, ::toScreenX, ::toScreenY, ppu)
        drawVfxEvents(engine.vfxList, ::toScreenX, ::toScreenY, ppu, floatTextPaint)

        // 8. NEAR RAIN STREAKS (fast foreground storm rain)
        drawRainStreaks(engine.worldTime, camX, count = 36, alpha = 0.16f, speedMult = 1.25f, strokeW = 1.7f)

        // 9. L05 FOREGROUND (parallax 1.12) with dynamic combat transparency (KAGE_01 Section 8)
        val fgAlpha = if (engine.isInCombat() || engine.bossArenaLocked) 0.20f else 0.58f
        drawTiledParallaxLayer(
            image = assets.l05Foreground,
            camX = camX,
            parallax = GameConstants.PARALLAX_L05,
            ppu = ppu,
            tileWorldW = 17.0f,
            topY = 0f,
            drawHeight = size.height * 1.03f,
            alpha = fgAlpha,
            colorFilter = brightnessFilter
        )

        // 10. Subtle cinematic vignette + Phase 2 / low-HP peripheral tension
        drawAtmosphericVignette(engine, bossPhase2Active)
    }
}

private fun DrawScope.drawForkedLightning(
    startX: Float,
    startY: Float,
    endY: Float,
    color: Color,
    strength: Float,
    seed: Int
) {
    val segments = 7
    val path = Path().apply { moveTo(startX, startY) }
    var cx = startX
    var cy = startY
    val stepY = (endY - startY) / segments
    for (i in 1..segments) {
        val jitter = sin((seed * 19 + i * 11).toFloat()) * 36f
        cx += jitter
        cy += stepY
        path.lineTo(cx, cy)
        if (i == 3 || i == 5) {
            val branchDir = if ((seed + i) % 2 == 0) 1f else -1f
            drawLine(
                color = color.copy(alpha = strength * 0.45f),
                start = Offset(cx, cy),
                end = Offset(cx + branchDir * 52f, cy + stepY * 1.2f),
                strokeWidth = 2.5f
            )
        }
    }
    drawPath(path, color = color.copy(alpha = strength * 0.50f), style = Stroke(width = 8f, cap = StrokeCap.Round))
    drawPath(path, color = Color.White.copy(alpha = strength * 0.85f), style = Stroke(width = 2.4f, cap = StrokeCap.Round))
}

private fun DrawScope.drawTiledParallaxLayer(
    image: ImageBitmap,
    camX: Float,
    parallax: Float,
    ppu: Float,
    tileWorldW: Float,
    topY: Float,
    drawHeight: Float,
    alpha: Float,
    colorFilter: ColorFilter?
) {
    val tilePxW = tileWorldW * ppu
    val scrollPx = camX * parallax * ppu
    val firstTile = floor((scrollPx - size.width * 0.6f) / tilePxW).toInt() - 1
    val lastTile = ceil((scrollPx + size.width * 1.2f) / tilePxW).toInt() + 1

    val dstH = drawHeight.toInt().coerceAtLeast(1)
    val dstW = ceil(tilePxW).toInt() + 2 // +2px overlap prevents hairline seams
    val dstY = topY.toInt()

    for (tileIdx in firstTile..lastTile) {
        val leftX = tileIdx * tilePxW - scrollPx + size.width * 0.5f
        if (leftX + dstW < -40f || leftX > size.width + 40f) continue
        val mirrored = (tileIdx and 1) != 0
        if (!mirrored) {
            drawImage(
                image = image,
                srcOffset = IntOffset.Zero,
                srcSize = IntSize(image.width, image.height),
                dstOffset = IntOffset(leftX.toInt(), dstY),
                dstSize = IntSize(dstW, dstH),
                alpha = alpha,
                colorFilter = colorFilter
            )
        } else {
            withTransform({
                scale(scaleX = -1f, scaleY = 1f, pivot = Offset(leftX + dstW * 0.5f, dstY + dstH * 0.5f))
            }) {
                drawImage(
                    image = image,
                    srcOffset = IntOffset.Zero,
                    srcSize = IntSize(image.width, image.height),
                    dstOffset = IntOffset(leftX.toInt(), dstY),
                    dstSize = IntSize(dstW, dstH),
                    alpha = alpha,
                    colorFilter = colorFilter
                )
            }
        }
    }
}

private fun DrawScope.drawZoneAtmosphere(
    engine: KageGameEngine,
    assets: KageAssetStore,
    toScreenX: (Float) -> Float,
    ppu: Float,
    colorFilter: ColorFilter?,
    bossPhase2Active: Boolean
) {
    val camX = engine.cameraX

    // Z01 Sepultura do Templo: subtle temple ruin landmark silhouette near start + moonlight wash
    val z01Blend = (1f - ((camX - 10f) / 11f).coerceIn(0f, 1f))
    if (z01Blend > 0.02f) {
        val z01Art = assets.zoneArt[0]
        drawImage(
            image = z01Art,
            srcOffset = IntOffset.Zero,
            srcSize = IntSize(z01Art.width, z01Art.height),
            dstOffset = IntOffset.Zero,
            dstSize = IntSize(size.width.toInt(), size.height.toInt()),
            alpha = z01Blend * 0.26f,
            colorFilter = colorFilter
        )
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(KageElectricCyan.copy(alpha = 0.14f * z01Blend), Color.Transparent),
                center = Offset(size.width * 0.72f, size.height * 0.22f),
                radius = size.height * 0.65f
            )
        )
    }

    // Z02 Rua dos Ferreiros: warm flickering copper/amber forge fires & subtle street landmark blend
    val z02Center = 34f
    val z02Blend = (1f - abs(camX - z02Center) / 14f).coerceIn(0f, 1f)
    if (z02Blend > 0.02f) {
        val z02Art = assets.zoneArt[1]
        drawImage(
            image = z02Art,
            srcOffset = IntOffset.Zero,
            srcSize = IntSize(z02Art.width, z02Art.height),
            dstOffset = IntOffset.Zero,
            dstSize = IntSize(size.width.toInt(), size.height.toInt()),
            alpha = z02Blend * 0.24f,
            colorFilter = colorFilter
        )
        val flicker = 0.84f + 0.16f * sin(engine.worldTime * 9.5f) * cos(engine.worldTime * 4.3f)
        for (hearthX in listOf(28.5f, 35.5f, 41.5f)) {
            val hx = toScreenX(hearthX)
            if (hx in -size.width..(size.width * 2f)) {
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            KageAmber.copy(alpha = 0.26f * flicker * z02Blend),
                            KageCopper.copy(alpha = 0.14f * z02Blend),
                            Color.Transparent
                        ),
                        center = Offset(hx, size.height * 0.64f),
                        radius = size.height * 0.52f
                    )
                )
            }
        }
    }

    // Z03 Moinho das Águas: cool misty watermill landmark blend & river reflection glow
    val z03Center = 58f
    val z03Blend = (1f - abs(camX - z03Center) / 13f).coerceIn(0f, 1f)
    if (z03Blend > 0.02f) {
        val z03Art = assets.zoneArt[2]
        drawImage(
            image = z03Art,
            srcOffset = IntOffset.Zero,
            srcSize = IntSize(z03Art.width, z03Art.height),
            dstOffset = IntOffset.Zero,
            dstSize = IntSize(size.width.toInt(), size.height.toInt()),
            alpha = z03Blend * 0.28f,
            colorFilter = colorFilter
        )
        val millX = toScreenX(58.5f)
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFF4EB8D8).copy(alpha = 0.18f * z03Blend), Color.Transparent),
                center = Offset(millX, size.height * 0.66f),
                radius = size.height * 0.62f
            )
        )
    }

    // Z04 Santuário do Sino: blend iconic real Cracked Bronze Bell artwork (F01-Z04_A) into arena backdrop!
    val arenaBlend = ((camX - 71f) / 7f).coerceIn(0f, 1f)
    if (arenaBlend > 0.01f) {
        val bellArt = assets.zoneArt[3]
        drawImage(
            image = bellArt,
            srcOffset = IntOffset.Zero,
            srcSize = IntSize(bellArt.width, bellArt.height),
            dstOffset = IntOffset.Zero,
            dstSize = IntSize(size.width.toInt(), size.height.toInt()),
            alpha = arenaBlend * 0.72f,
            colorFilter = colorFilter
        )
        if (bossPhase2Active) {
            val pulse = 0.65f + 0.35f * sin(engine.worldTime * 5.5f)
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        KageVoidViolet.copy(alpha = 0.28f * pulse * arenaBlend),
                        KageAmber.copy(alpha = 0.10f * pulse * arenaBlend),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.60f, size.height * 0.36f),
                    radius = size.height * 0.68f
                )
            )
        }
    }
}

private fun DrawScope.drawRollingGroundMist(
    worldTime: Float,
    camX: Float,
    groundBaseY: Float,
    ppu: Float,
    zone: ZoneId,
    bossPhase2Active: Boolean
) {
    val mistColor = when {
        bossPhase2Active -> KageVoidViolet
        zone == ZoneId.Z02 -> KageCopperBright
        zone == ZoneId.Z03 -> Color(0xFF6BC4E0)
        else -> Color(0xFF8AA8D0)
    }
    for (i in 0..4) {
        val drift = ((i * 0.27f - camX * 0.025f - worldTime * (0.018f + i * 0.004f)) % 1.4f + 1.4f) % 1.4f - 0.2f
        val cx = drift * size.width
        val cy = groundBaseY - ppu * (0.35f + (i % 2) * 0.35f)
        val r = ppu * (3.2f + (i % 3) * 0.85f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(mistColor.copy(alpha = 0.10f), Color.Transparent),
                center = Offset(cx, cy),
                radius = r
            ),
            radius = r,
            center = Offset(cx, cy)
        )
    }
}

private fun DrawScope.drawPlayableTerrainL04(
    terrain: ImageBitmap,
    camX: Float,
    ppu: Float,
    groundBaseY: Float,
    shakeX: Float,
    worldTime: Float,
    zone: ZoneId,
    colorFilter: ColorFilter?
) {
    // Deep muddy slate sub-layer below terrain so bottom of screen is solid even on tall screens
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(Color(0xFF1F2533), Color(0xFF121620)),
            startY = groundBaseY + ppu * 0.35f,
            endY = size.height
        ),
        topLeft = Offset(0f, groundBaseY + ppu * 0.35f),
        size = Size(size.width, (size.height - groundBaseY).coerceAtLeast(0f))
    )

    val tileW = GameConstants.L04_TILE_WIDTH * ppu
    val tileH = 9.0f * ppu // Matches GameConstants.groundElevationAt scale factor!
    // Surface reference is normY = 0.465f -> aligns exactly with groundBaseY
    val dstY = (groundBaseY - 0.465f * tileH).toInt()
    val dstW = ceil(tileW).toInt() + 2
    val dstH = ceil(tileH).toInt()

    val minWorldX = camX - (size.width / ppu) * 0.7f
    val maxWorldX = camX + (size.width / ppu) * 0.7f
    val startTile = floor(minWorldX / GameConstants.L04_TILE_WIDTH).toInt().coerceAtLeast(0)
    val endTile = ceil(maxWorldX / GameConstants.L04_TILE_WIDTH).toInt()

    for (tileIdx in startTile..endTile) {
        val worldLeft = tileIdx * GameConstants.L04_TILE_WIDTH
        val screenLeft = size.width * 0.5f + (worldLeft - camX) * ppu + shakeX
        val mirrored = (tileIdx and 1) != 0
        if (!mirrored) {
            drawImage(
                image = terrain,
                srcOffset = IntOffset.Zero,
                srcSize = IntSize(terrain.width, terrain.height),
                dstOffset = IntOffset(screenLeft.toInt(), dstY),
                dstSize = IntSize(dstW, dstH),
                colorFilter = colorFilter
            )
        } else {
            withTransform({
                scale(scaleX = -1f, scaleY = 1f, pivot = Offset(screenLeft + dstW * 0.5f, dstY + dstH * 0.5f))
            }) {
                drawImage(
                    image = terrain,
                    srcOffset = IntOffset.Zero,
                    srcSize = IntSize(terrain.width, terrain.height),
                    dstOffset = IntOffset(screenLeft.toInt(), dstY),
                    dstSize = IntSize(dstW, dstH),
                    colorFilter = colorFilter
                )
            }
        }
    }

    // Wet-road specular sheen ribbon colored subtly by current zone
    val sheenColor = when (zone) {
        ZoneId.Z02 -> KageAmber
        ZoneId.Z04 -> KageVoidViolet
        else -> KageElectricCyan
    }
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(Color.Transparent, sheenColor.copy(alpha = 0.09f), Color.Transparent),
            startY = groundBaseY - ppu * 0.35f,
            endY = groundBaseY + ppu * 0.55f
        ),
        topLeft = Offset(0f, groundBaseY - ppu * 0.35f),
        size = Size(size.width, ppu * 0.9f)
    )

    // Animated raindrop puddle ripples along the walkable wet road!
    val rippleCount = 9
    for (i in 0 until rippleCount) {
        val cycle = (worldTime * 1.45f + i * 0.37f) % 1f
        val wx = floor(camX - 7f) + ((i * 2.3f + floor(worldTime * 0.5f + i) * 1.7f) % 16f)
        val sx = size.width * 0.5f + (wx - camX) * ppu + shakeX
        if (sx < -20f || sx > size.width + 20f) continue
        val sy = groundBaseY - GameConstants.groundElevationAt(wx) * ppu + ppu * 0.04f
        val rx = ppu * (0.08f + cycle * 0.24f)
        val ry = rx * 0.28f
        val alpha = (1f - cycle) * 0.32f
        drawOval(
            color = KageElectricCyan.copy(alpha = alpha),
            topLeft = Offset(sx - rx, sy - ry),
            size = Size(rx * 2f, ry * 2f),
            style = Stroke(width = 1.6f)
        )
    }
}

private fun DrawScope.drawWetGroundLightPools(
    engine: KageGameEngine,
    toScreenX: (Float) -> Float,
    toScreenY: (Float) -> Float,
    ppu: Float
) {
    // Kage electric ground reflection pool
    val p = engine.player
    val px = toScreenX(p.x)
    val pgy = toScreenY(GameConstants.groundElevationAt(p.x))
    val energyGlow = 0.14f + (p.energy / GameConstants.KAGE_MAX_ENERGY) * 0.16f
    drawOval(
        brush = Brush.radialGradient(
            colors = listOf(KageElectricCyan.copy(alpha = energyGlow), Color.Transparent),
            center = Offset(px, pgy + ppu * 0.06f),
            radius = ppu * 1.35f
        ),
        topLeft = Offset(px - ppu * 1.35f, pgy - ppu * 0.20f),
        size = Size(ppu * 2.70f, ppu * 0.54f)
    )

    // Boss B01 heavy ember ground glow
    val boss = engine.enemies.firstOrNull { it.type == EnemyType.B01_ASH_GUARDIAN && it.behavior != EnemyBehavior.DEAD }
    if (boss != null && engine.bossArenaLocked) {
        val bx = toScreenX(boss.x)
        val bgy = toScreenY(GameConstants.groundElevationAt(boss.x))
        val col = if (boss.behavior == EnemyBehavior.STAGGER) KageAmber else if (boss.bossPhase == 2) KageVoidViolet else KageCopper
        drawOval(
            brush = Brush.radialGradient(
                colors = listOf(col.copy(alpha = 0.28f), Color.Transparent),
                center = Offset(bx, bgy + ppu * 0.08f),
                radius = ppu * 2.3f
            ),
            topLeft = Offset(bx - ppu * 2.3f, bgy - ppu * 0.34f),
            size = Size(ppu * 4.6f, ppu * 0.85f)
        )
    }
}

private fun DrawScope.drawWorldProps(
    engine: KageGameEngine,
    toScreenX: (Float) -> Float,
    toScreenY: (Float) -> Float,
    ppu: Float
) {
    // 0. Atmospheric roadside wooden/stone lanterns distributed across zones Z01..Z04
    val lanternPositions = listOf(
        8.5f to KageElectricCyan,   // Z01 temple spirit lantern
        19.5f to KageElectricCyan,
        26.5f to KageAmber,         // Z02 warm forge street lanterns
        34.5f to KageAmber,
        42.0f to KageCopperBright,
        51.0f to Color(0xFF7AD6F0), // Z03 watermill cool lanterns
        63.5f to Color(0xFF7AD6F0),
        76.5f to KageAmber,         // Z04 sanctuary gate lantern
        93.5f to KageAmber
    )
    for ((lx, flameColor) in lanternPositions) {
        val sx = toScreenX(lx)
        if (sx < -ppu * 2f || sx > size.width + ppu * 2f) continue
        val sy = toScreenY(GameConstants.groundElevationAt(lx))
        val sway = sin(engine.worldTime * 2.2f + lx) * ppu * 0.04f
        val pulse = 0.78f + 0.22f * sin(engine.worldTime * 5.2f + lx * 1.7f)

        // Weathered timber post + hanging arm
        drawRect(
            color = Color(0xFF1A1F2B),
            topLeft = Offset(sx - ppu * 0.06f, sy - ppu * 2.25f),
            size = Size(ppu * 0.12f, ppu * 2.28f)
        )
        drawRect(
            color = Color(0xFF283042),
            topLeft = Offset(sx - ppu * 0.06f, sy - ppu * 2.25f),
            size = Size(ppu * 0.56f, ppu * 0.09f)
        )
        // Swaying paper lantern box
        val lampX = sx + ppu * 0.44f + sway
        val lampY = sy - ppu * 1.88f
        drawLine(
            color = KageCopper.copy(alpha = 0.7f),
            start = Offset(sx + ppu * 0.44f, sy - ppu * 2.18f),
            end = Offset(lampX, lampY - ppu * 0.14f),
            strokeWidth = 2f
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(flameColor.copy(alpha = 0.42f * pulse), Color.Transparent),
                center = Offset(lampX, lampY),
                radius = ppu * 1.15f
            ),
            radius = ppu * 1.15f,
            center = Offset(lampX, lampY)
        )
        drawRoundRect(
            color = KageGraphiteDeep,
            topLeft = Offset(lampX - ppu * 0.12f, lampY - ppu * 0.17f),
            size = Size(ppu * 0.24f, ppu * 0.34f),
            cornerRadius = CornerRadius(4f, 4f)
        )
        drawRoundRect(
            color = flameColor.copy(alpha = 0.90f * pulse),
            topLeft = Offset(lampX - ppu * 0.08f, lampY - ppu * 0.12f),
            size = Size(ppu * 0.16f, ppu * 0.24f),
            cornerRadius = CornerRadius(3f, 3f)
        )
    }

    // 1. Optional Collectible: Registro R01 in Z03 with floating parchment & animated rune ring
    if (!engine.r01Collected) {
        val rx = toScreenX(GameConstants.R01_WORLD_X)
        val ry = toScreenY(GameConstants.groundElevationAt(GameConstants.R01_WORLD_X))
        if (rx in -120f..(size.width + 120f)) {
            val pulse = 0.74f + 0.26f * sin(engine.worldTime * 4.5f)
            val hover = sin(engine.worldTime * 3.2f) * ppu * 0.08f
            val cy = ry - ppu * 0.82f + hover
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(KageAmber.copy(alpha = 0.52f * pulse), Color.Transparent),
                    center = Offset(rx, cy),
                    radius = ppu * 1.15f
                ),
                radius = ppu * 1.15f,
                center = Offset(rx, cy)
            )
            // Orbiting copper rune ring
            drawCircle(
                color = KageAmber.copy(alpha = 0.55f * pulse),
                radius = ppu * 0.44f,
                center = Offset(rx, cy),
                style = Stroke(
                    width = 2.5f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), engine.worldTime * 24f)
                )
            )
            // Scroll icon pillar
            drawRoundRect(
                color = KageCopper,
                topLeft = Offset(rx - ppu * 0.18f, cy - ppu * 0.22f),
                size = Size(ppu * 0.36f, ppu * 0.44f),
                cornerRadius = CornerRadius(4f, 4f)
            )
            drawRoundRect(
                color = KageAmber,
                topLeft = Offset(rx - ppu * 0.12f, cy - ppu * 0.16f),
                size = Size(ppu * 0.24f, ppu * 0.32f),
                cornerRadius = CornerRadius(3f, 3f)
            )
        }
    }

    // 2. Z04 Checkpoint Stone Lantern Shrine (Toro)
    val cx = toScreenX(GameConstants.CHECKPOINT_X)
    val cy = toScreenY(GameConstants.groundElevationAt(GameConstants.CHECKPOINT_X))
    if (cx in -140f..(size.width + 140f)) {
        val activeColor = if (engine.checkpointReached) KageElectricCyan else KageCopper
        val pulse = 0.75f + 0.25f * sin(engine.worldTime * 4.2f)
        // Base & stone column
        drawRect(
            color = KageGraphiteDeep,
            topLeft = Offset(cx - ppu * 0.42f, cy - ppu * 0.22f),
            size = Size(ppu * 0.84f, ppu * 0.24f)
        )
        drawRect(
            color = KageGraphiteSurface,
            topLeft = Offset(cx - ppu * 0.22f, cy - ppu * 1.20f),
            size = Size(ppu * 0.44f, ppu * 1.00f)
        )
        // Stone fire chamber + curved shrine roof
        drawRect(
            color = KageCopper,
            topLeft = Offset(cx - ppu * 0.36f, cy - ppu * 1.32f),
            size = Size(ppu * 0.72f, ppu * 0.14f)
        )
        val roofPath = Path().apply {
            moveTo(cx - ppu * 0.56f, cy - ppu * 1.66f)
            lineTo(cx, cy - ppu * 2.02f)
            lineTo(cx + ppu * 0.56f, cy - ppu * 1.66f)
            close()
        }
        drawPath(roofPath, color = KageGraphiteSurface)
        drawPath(roofPath, color = KageCopper, style = Stroke(width = 2.5f))

        // Spirit flame glow
        val flameY = cy - ppu * 1.50f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(activeColor.copy(alpha = 0.75f * pulse), Color.Transparent),
                center = Offset(cx, flameY),
                radius = ppu * (if (engine.checkpointReached) 1.55f else 1.05f)
            ),
            radius = ppu * (if (engine.checkpointReached) 1.55f else 1.05f),
            center = Offset(cx, flameY)
        )
        drawCircle(color = activeColor, radius = ppu * 0.19f, center = Offset(cx, flameY))
        drawCircle(color = Color.White.copy(alpha = 0.85f), radius = ppu * 0.08f, center = Offset(cx, flameY))
    }

    // 3. Boss Arena Storm Barriers when locked
    if (engine.bossArenaLocked) {
        for (bx in listOf(GameConstants.BOSS_ARENA_MIN_X, GameConstants.BOSS_ARENA_MAX_X)) {
            val sx = toScreenX(bx)
            if (sx in -60f..(size.width + 60f)) {
                val pulse = 0.55f + 0.35f * sin(engine.worldTime * 8f)
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(Color.Transparent, KageVoidViolet.copy(alpha = 0.62f * pulse), Color.Transparent),
                        startX = sx - ppu * 0.42f,
                        endX = sx + ppu * 0.42f
                    ),
                    topLeft = Offset(sx - ppu * 0.42f, 0f),
                    size = Size(ppu * 0.84f, size.height)
                )
                drawLine(
                    color = KageElectricCyan.copy(alpha = 0.45f * pulse),
                    start = Offset(sx, 0f),
                    end = Offset(sx, size.height),
                    strokeWidth = 2.5f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(22f, 14f), engine.worldTime * 80f)
                )
            }
        }
    }
}

private fun DrawScope.drawDashGhosts(
    ghosts: List<DashGhost>,
    assets: KageAssetStore,
    toScreenX: (Float) -> Float,
    toScreenY: (Float) -> Float,
    ppu: Float
) {
    for (g in ghosts) {
        val alpha = ((1f - g.age / g.duration) * 0.52f).coerceIn(0f, 0.55f)
        val sprite = when (g.action) {
            KageAction.DASH_STRIKE -> assets.kageAtk1[1]
            KageAction.COUNTER_RIPOSTE -> assets.kageParry[2]
            else -> assets.kageDash[1]
        }
        val sx = toScreenX(g.x)
        val feetY = toScreenY(g.y)
        val spriteWorldH = GameConstants.KAGE_HEIGHT * (210f / 174f)
        val spriteWorldW = spriteWorldH * (sprite.width.toFloat() / sprite.height.toFloat())
        val drawW = (spriteWorldW * ppu).toInt()
        val drawH = (spriteWorldH * ppu).toInt()
        val dstLeft = (sx - drawW * 0.5f).toInt()
        val dstTop = (feetY - drawH + (8f / 210f) * drawH).toInt()
        val tint = ColorFilter.tint(Color(g.colorArgb).copy(alpha = 0.82f), BlendMode.SrcAtop)
        drawSpriteTransformed(sprite, dstLeft, dstTop, drawW, drawH, g.facingRight, sx, feetY, 1.12f, 0.90f, if (g.facingRight) 9f else -9f, alpha, tint)
    }
}

private fun DrawScope.drawKage(
    p: PlayerState,
    assets: KageAssetStore,
    toScreenX: (Float) -> Float,
    toScreenY: (Float) -> Float,
    ppu: Float,
    worldTime: Float
) {
    val sx = toScreenX(p.x)
    val feetY = toScreenY(p.y)
    val groundY = toScreenY(GameConstants.groundElevationAt(p.x))

    // Grounded contact shadow (scales smoothly with jump height)
    val altitude = (p.y - GameConstants.groundElevationAt(p.x)).coerceAtLeast(0f)
    val shadowScale = (1f - altitude * 0.22f).coerceIn(0.32f, 1f)
    drawOval(
        color = Color.Black.copy(alpha = 0.52f * shadowScale),
        topLeft = Offset(sx - ppu * 0.54f * shadowScale, groundY - ppu * 0.10f),
        size = Size(ppu * 1.08f * shadowScale, ppu * 0.22f)
    )

    // Dynamic electric rim-halo (brightens when charged or in A/S Style Rank!)
    val styleRank = StyleRank.fromScore(p.styleScore)
    val auraAlpha = when (styleRank) {
        StyleRank.S -> 0.36f
        StyleRank.A -> 0.30f
        else -> 0.22f
    }
    val auraColor = if (styleRank == StyleRank.S) KageVoidViolet else KageElectricCyan
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(auraColor.copy(alpha = auraAlpha), Color.Transparent),
            center = Offset(sx, feetY - ppu * 0.95f),
            radius = ppu * 1.40f
        ),
        radius = ppu * 1.40f,
        center = Offset(sx, feetY - ppu * 0.95f)
    )

    // Riposte ready flashing ring around Kage!
    if (p.riposteWindowTimer > 0f) {
        val pulse = 0.65f + 0.35f * sin(worldTime * 32f)
        drawCircle(
            color = KageAmber.copy(alpha = 0.80f * pulse),
            radius = ppu * 1.08f,
            center = Offset(sx, feetY - ppu * 0.92f),
            style = Stroke(width = 3.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 8f), worldTime * 60f))
        )
    }

    val sprite: ImageBitmap = selectKageSprite(p, assets)
    val spriteWorldH = GameConstants.KAGE_HEIGHT * (210f / 174f)
    val spriteWorldW = spriteWorldH * (sprite.width.toFloat() / sprite.height.toFloat())
    val drawW = (spriteWorldW * ppu).toInt()
    val drawH = (spriteWorldH * ppu).toInt()
    val dstLeft = (sx - drawW * 0.5f).toInt()
    val dstTop = (feetY - drawH + (8f / 210f) * drawH).toInt()

    val blinkAlpha = if (p.invulnTimer > 0f && p.action != KageAction.DASH && ((worldTime * 24f).toInt() % 2 == 0)) {
        0.58f
    } else 1f

    val tint = when {
        p.hitFlashTimer > 0f -> ColorFilter.tint(Color.White.copy(alpha = 0.65f), BlendMode.SrcAtop)
        p.action == KageAction.PARRY_GUARD || p.action == KageAction.PARRY_DEFLECT ||
            p.action == KageAction.COUNTER_RIPOSTE || p.action == KageAction.DASH_STRIKE ->
            ColorFilter.tint(KageElectricCyan.copy(alpha = 0.26f), BlendMode.SrcAtop)
        p.action == KageAction.HEAVY_SLASH ->
            ColorFilter.tint(KageAmber.copy(alpha = 0.28f), BlendMode.SrcAtop)
        p.action == KageAction.HURT ->
            ColorFilter.tint(KageDangerRed.copy(alpha = 0.45f), BlendMode.SrcAtop)
        else -> null
    }

    // Heavy slash charge aura during windup
    if (p.action == KageAction.HEAVY_SLASH) {
        val progress = 1f - (p.actionTimer / GameConstants.HEAVY_DURATION)
        if (progress < 0.34f) {
            val chargeR = ppu * (0.45f + progress * 2.1f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(KageAmber.copy(alpha = 0.60f), KageElectricCyan.copy(alpha = 0.28f), Color.Transparent),
                    center = Offset(sx, feetY - ppu * 1.15f),
                    radius = chargeR
                ),
                radius = chargeR,
                center = Offset(sx, feetY - ppu * 1.15f)
            )
        }
    }

    // Subtle idle breathing bob + procedural squash/stretch & speed/recoil lean!
    val breathe = if (p.action == KageAction.IDLE) sin(worldTime * 3.4f) * 0.018f else 0f
    val scaleX = (p.squashX - breathe * 0.5f).coerceIn(0.68f, 1.38f)
    val scaleY = (p.squashY + breathe).coerceIn(0.68f, 1.35f)

    drawSpriteTransformed(
        image = sprite,
        left = dstLeft,
        top = dstTop,
        width = drawW,
        height = drawH,
        facingRight = p.facingRight,
        pivotX = sx,
        pivotY = feetY,
        scaleX = scaleX,
        scaleY = scaleY,
        tiltDeg = p.visualTiltDeg,
        alpha = blinkAlpha,
        colorFilter = tint
    )

    // Parry active window bright cyan guard arc
    if (p.action == KageAction.PARRY_GUARD) {
        val elapsed = GameConstants.PARRY_HOLD_MAX - p.actionTimer
        val isPerfectWindow = elapsed <= GameConstants.PARRY_WINDOW
        val guardColor = if (isPerfectWindow) KageElectricCyan else KageAmber
        val dir = if (p.facingRight) 1f else -1f
        drawArc(
            color = guardColor.copy(alpha = if (isPerfectWindow) 0.94f else 0.54f),
            startAngle = if (p.facingRight) -65f else 115f,
            sweepAngle = 130f,
            useCenter = false,
            topLeft = Offset(sx + dir * ppu * 0.15f - ppu * 0.65f, feetY - ppu * 1.55f),
            size = Size(ppu * 1.3f, ppu * 1.3f),
            style = Stroke(width = if (isPerfectWindow) 7.5f else 4f, cap = StrokeCap.Round)
        )
    }
}

private fun selectKageSprite(p: PlayerState, assets: KageAssetStore): ImageBitmap {
    return when (p.action) {
        KageAction.IDLE -> {
            if (p.outOfCombatTimer < 2.5f) assets.kageStance
            else assets.kageIdle[((p.animTimer * 3.5f).toInt()) % assets.kageIdle.size]
        }
        KageAction.RUN -> assets.kageRun[((p.animTimer * 13.5f).toInt()) % assets.kageRun.size]
        KageAction.JUMP_RISE -> if (p.vy > 7.0f) assets.kageJump[1] else assets.kageJump[2]
        KageAction.JUMP_APEX -> assets.kageJump[3]
        KageAction.JUMP_FALL -> assets.kageJump[4]
        KageAction.LAND -> assets.kageJump[5]
        KageAction.DASH -> {
            val progress = 1f - (p.actionTimer / GameConstants.DASH_DURATION)
            if (progress < 0.22f) assets.kageDash[0] else assets.kageDash[1]
        }
        KageAction.ATTACK_1 -> {
            val idx = ((1f - p.actionTimer / GameConstants.COMBO_DURATION[0]) * 4f).toInt().coerceIn(0, 3)
            assets.kageAtk1[idx]
        }
        KageAction.ATTACK_2 -> {
            val idx = ((1f - p.actionTimer / GameConstants.COMBO_DURATION[1]) * 4f).toInt().coerceIn(0, 3)
            assets.kageAtk2[idx]
        }
        KageAction.ATTACK_3, KageAction.POWER_SLASH -> {
            val dur = if (p.action == KageAction.POWER_SLASH) GameConstants.P01_DURATION else GameConstants.COMBO_DURATION[2]
            val idx = ((1f - p.actionTimer / dur) * 4f).toInt().coerceIn(0, 3)
            assets.kageAtk3[idx]
        }
        KageAction.HEAVY_SLASH -> {
            val progress = 1f - (p.actionTimer / GameConstants.HEAVY_DURATION)
            when {
                progress < 0.34f -> assets.kageAtk3[0]
                progress < 0.62f -> assets.kageAtk3[1]
                progress < 0.85f -> assets.kageAtk3[2]
                else -> assets.kageAtk3[3]
            }
        }
        KageAction.LAUNCHER -> {
            val progress = 1f - (p.actionTimer / GameConstants.LAUNCHER_DURATION)
            when {
                progress < 0.25f -> assets.kageAtk2[0]
                progress < 0.65f -> assets.kageParry[2]
                else -> assets.kageJump[2]
            }
        }
        KageAction.AIR_ATTACK_1 -> {
            val idx = ((1f - p.actionTimer / GameConstants.AIR_COMBO_DURATION[0]) * 3f).toInt().coerceIn(0, 2)
            assets.kageAtk1[idx]
        }
        KageAction.AIR_ATTACK_2 -> {
            val idx = ((1f - p.actionTimer / GameConstants.AIR_COMBO_DURATION[1]) * 3f).toInt().coerceIn(0, 2)
            assets.kageAtk3[idx]
        }
        KageAction.PLUNGE_FALL -> assets.kageAtk3[1]
        KageAction.PLUNGE_IMPACT -> assets.kageDash[0]
        KageAction.DASH_STRIKE -> {
            val progress = 1f - (p.actionTimer / GameConstants.DASH_STRIKE_DURATION)
            if (progress < 0.65f) assets.kageAtk1[1] else assets.kageAtk1[2]
        }
        KageAction.COUNTER_RIPOSTE -> {
            val progress = 1f - (p.actionTimer / GameConstants.RIPOSTE_DURATION)
            when {
                progress < 0.45f -> assets.kageParry[2]
                else -> assets.kageAtk3[2]
            }
        }
        KageAction.PARRY_GUARD -> {
            val elapsed = GameConstants.PARRY_HOLD_MAX - p.actionTimer
            if (elapsed < 0.05f) assets.kageParry[0] else assets.kageParry[1]
        }
        KageAction.PARRY_DEFLECT -> assets.kageParry[2]
        KageAction.HEAL -> assets.kageJump[0]
        KageAction.HURT -> assets.kageParry[0]
        KageAction.DEAD -> assets.kageJump[5]
    }
}

private fun DrawScope.drawEnemy(
    e: EnemyEntity,
    assets: KageAssetStore,
    toScreenX: (Float) -> Float,
    toScreenY: (Float) -> Float,
    ppu: Float,
    worldTime: Float,
    nativePaint: android.graphics.Paint
) {
    val sx = toScreenX(e.x)
    if (sx < -ppu * 4f || sx > size.width + ppu * 4f) return
    val feetY = toScreenY(e.y)
    val groundY = toScreenY(GameConstants.groundElevationAt(e.x))

    val isBoss = e.type == EnemyType.B01_ASH_GUARDIAN
    val altitude = (e.y - GameConstants.groundElevationAt(e.x)).coerceAtLeast(0f)
    val shadowScale = (1f - altitude * 0.22f).coerceIn(0.35f, 1f)
    val shadowW = (if (isBoss) ppu * 2.3f else ppu * 0.98f) * shadowScale
    val deadAlpha = if (e.behavior == EnemyBehavior.DEAD) (1f - e.deathTimer / 3.5f).coerceIn(0f, 1f) else 1f

    // Contact shadow anchored to actual ground elevation (crucial during air juggles!)
    drawOval(
        color = Color.Black.copy(alpha = 0.48f * deadAlpha * shadowScale),
        topLeft = Offset(sx - shadowW * 0.5f, groundY - ppu * 0.12f),
        size = Size(shadowW, ppu * 0.24f)
    )

    // Dynamic silhouette backlight (highlights telegraphing, stagger, and Boss Phase 2!)
    val rimColor = when {
        isBoss && e.behavior == EnemyBehavior.STAGGER -> KageAmber.copy(alpha = 0.54f)
        isBoss && e.bossPhase == 2 -> KageVoidViolet.copy(alpha = 0.42f)
        e.behavior == EnemyBehavior.TELEGRAPH -> KageAmber.copy(alpha = 0.44f)
        e.behavior == EnemyBehavior.STAGGER -> KageElectricCyan.copy(alpha = 0.34f)
        else -> KageVoidViolet.copy(alpha = 0.16f)
    }
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(rimColor.copy(alpha = rimColor.alpha * deadAlpha), Color.Transparent),
            center = Offset(sx, feetY - ppu * (if (isBoss) 1.5f else 0.95f)),
            radius = ppu * (if (isBoss) 2.4f else 1.25f)
        ),
        radius = ppu * (if (isBoss) 2.4f else 1.25f),
        center = Offset(sx, feetY - ppu * (if (isBoss) 1.5f else 0.95f))
    )

    // Boss B01 Exposed Core light rays during STAGGER!
    if (isBoss && e.behavior == EnemyBehavior.STAGGER) {
        val coreCenter = Offset(sx, feetY - ppu * 1.45f)
        val pulse = 0.72f + 0.28f * sin(worldTime * 16f)
        for (ray in 0 until 6) {
            val angle = worldTime * 1.8f + ray * (PI.toFloat() / 3f)
            val len = ppu * (1.1f + 0.35f * pulse)
            drawLine(
                color = KageAmber.copy(alpha = 0.45f * pulse),
                start = coreCenter,
                end = Offset(coreCenter.x + cos(angle) * len, coreCenter.y + sin(angle) * len),
                strokeWidth = 4.5f,
                cap = StrokeCap.Round
            )
        }
    }

    val sprite = selectEnemySprite(e, assets)
    val targetWorldH = if (isBoss) 3.45f else 2.15f
    val drawH = (targetWorldH * ppu).toInt()
    val drawW = (drawH * (sprite.width.toFloat() / sprite.height.toFloat())).toInt()
    val dstLeft = (sx - drawW * 0.5f).toInt()
    val dstTop = (feetY - drawH + (8f / sprite.height.toFloat()) * drawH).toInt()

    // Hit-react shudder jitter when taking damage or staggered!
    val shudderX = when {
        e.hitFlashTimer > 0f -> sin(worldTime * 95f) * ppu * 0.09f
        e.behavior == EnemyBehavior.STAGGER -> sin(worldTime * 28f) * ppu * 0.04f
        else -> 0f
    }

    val breathe = if (e.behavior == EnemyBehavior.IDLE || e.behavior == EnemyBehavior.APPROACH) {
        sin(worldTime * (if (isBoss) 2.2f else 3.2f) + e.id) * 0.020f
    } else 0f

    val tint = when {
        e.hitFlashTimer > 0f -> ColorFilter.tint(Color.White.copy(alpha = 0.65f), BlendMode.SrcAtop)
        isBoss && e.behavior == EnemyBehavior.STAGGER -> ColorFilter.tint(KageAmber.copy(alpha = 0.24f), BlendMode.SrcAtop)
        e.behavior == EnemyBehavior.TELEGRAPH -> ColorFilter.tint(KageAmber.copy(alpha = 0.16f), BlendMode.SrcAtop)
        else -> null
    }

    drawSpriteTransformed(
        image = sprite,
        left = (dstLeft + shudderX).toInt(),
        top = dstTop,
        width = drawW,
        height = drawH,
        facingRight = e.facingRight,
        pivotX = sx + shudderX,
        pivotY = feetY,
        scaleX = (e.squashX - breathe * 0.4f).coerceIn(0.70f, 1.34f),
        scaleY = (e.squashY + breathe).coerceIn(0.70f, 1.32f),
        tiltDeg = e.visualTiltDeg,
        alpha = deadAlpha,
        colorFilter = tint
    )

    // First-sight Alert Exclamation Reaction (!)
    if (e.alertTimer > 0f && e.behavior != EnemyBehavior.DEAD) {
        val alertAlpha = (e.alertTimer / 0.55f).coerceIn(0f, 1f)
        val popY = feetY - ppu * (if (isBoss) 3.4f else 2.25f) - (1f - alertAlpha) * ppu * 0.25f
        drawContext.canvas.nativeCanvas.apply {
            nativePaint.color = android.graphics.Color.argb((alertAlpha * 255).toInt(), 237, 185, 101)
            nativePaint.textSize = ppu * 0.48f
            nativePaint.setShadowLayer(6f, 0f, 2f, android.graphics.Color.BLACK)
            drawText("!", sx, popY, nativePaint)
        }
    }

    // Stagger orbiting dizzy sparks above staggered regular enemies!
    if (!isBoss && e.behavior == EnemyBehavior.STAGGER) {
        val headY = feetY - ppu * 2.08f
        for (k in 0 until 3) {
            val a = worldTime * 6.5f + k * (2f * PI.toFloat() / 3f)
            val ox = sx + cos(a) * ppu * 0.36f
            val oy = headY + sin(a) * ppu * 0.11f
            drawCircle(color = KageAmber, radius = 4.5f, center = Offset(ox, oy))
        }
    }

    // Clear Visual Telegraph Indicators with rising starburst glint (KAGE_01/03 readability without sound!)
    if (e.behavior == EnemyBehavior.TELEGRAPH) {
        val progress = (1f - e.stateTimer / e.telegraphDuration.coerceAtLeast(0.1f)).coerceIn(0f, 1f)
        val pulse = 0.65f + 0.35f * sin(worldTime * 32f)
        val warnY = feetY - ppu * (if (isBoss) 3.15f else 2.08f)
        val glintLen = ppu * (if (isBoss) 0.55f else 0.34f) * (0.5f + 0.7f * progress)

        // Sharp 4-point danger glint star
        drawLine(
            color = Color.White.copy(alpha = 0.92f * pulse),
            start = Offset(sx - glintLen, warnY),
            end = Offset(sx + glintLen, warnY),
            strokeWidth = 3.5f,
            cap = StrokeCap.Round
        )
        drawLine(
            color = Color.White.copy(alpha = 0.92f * pulse),
            start = Offset(sx, warnY - glintLen),
            end = Offset(sx, warnY + glintLen),
            strokeWidth = 3.5f,
            cap = StrokeCap.Round
        )
        drawCircle(
            color = KageAmber.copy(alpha = 0.95f * pulse),
            radius = ppu * (if (isBoss) 0.22f else 0.14f),
            center = Offset(sx, warnY)
        )
        drawCircle(
            color = KageDangerRed.copy(alpha = 0.88f * pulse),
            radius = ppu * (if (isBoss) 0.44f else 0.28f) * (1.25f - 0.35f * progress),
            center = Offset(sx, warnY),
            style = Stroke(width = 4f)
        )

        // E02 Archer laser sightline tightening as shot approaches!
        if (e.type == EnemyType.E02_PAPER_WATCHER) {
            val dir = if (e.facingRight) 1f else -1f
            val lineColor = if (progress > 0.72f) KageDangerRed else KageAmber
            drawLine(
                color = lineColor.copy(alpha = (0.45f + 0.45f * progress) * pulse),
                start = Offset(sx + dir * ppu * 0.6f, feetY - ppu * 1.12f),
                end = Offset(sx + dir * ppu * 8.2f, feetY - ppu * 1.12f),
                strokeWidth = 2.2f + progress * 2.2f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(16f, 10f))
            )
        }
    }

    // Floating compact HP bar with delayed damage ghost bar for non-boss enemies
    if (!isBoss && e.behavior != EnemyBehavior.DEAD && e.hp < e.maxHp) {
        val barW = ppu * 1.18f
        val barH = 8.5f
        val barX = sx - barW * 0.5f
        val barY = feetY - ppu * 2.08f
        drawRect(
            color = KageGraphiteDeep.copy(alpha = 0.88f),
            topLeft = Offset(barX - 2f, barY - 2f),
            size = Size(barW + 4f, barH + 4f)
        )
        // Trailing white-amber damage ghost bar
        val ghostFrac = (e.displayHp / e.maxHp).coerceIn(0f, 1f)
        drawRect(
            color = KageAmber.copy(alpha = 0.72f),
            topLeft = Offset(barX, barY),
            size = Size(barW * ghostFrac, barH)
        )
        drawRect(
            color = KageCopper,
            topLeft = Offset(barX, barY),
            size = Size(barW * (e.hp.toFloat() / e.maxHp).coerceIn(0f, 1f), barH)
        )
    }
}

private fun selectEnemySprite(e: EnemyEntity, assets: KageAssetStore): ImageBitmap {
    return when (e.type) {
        EnemyType.E01_ASH_WANDERER -> when (e.behavior) {
            EnemyBehavior.IDLE, EnemyBehavior.RECOVER -> assets.e01Idle
            EnemyBehavior.APPROACH, EnemyBehavior.RETREAT -> assets.e01Walk[((e.animTimer * 5f).toInt()) % 2]
            EnemyBehavior.TELEGRAPH -> assets.e01Windup
            EnemyBehavior.ATTACK -> assets.e01Attack
            EnemyBehavior.HURT -> assets.e01Hit
            EnemyBehavior.STAGGER -> assets.e01Stagger
            EnemyBehavior.DEAD -> assets.e01Dead
        }
        EnemyType.E02_PAPER_WATCHER -> when (e.behavior) {
            EnemyBehavior.IDLE -> assets.e02Idle
            EnemyBehavior.APPROACH, EnemyBehavior.RETREAT -> if (((e.animTimer * 4.5f).toInt()) % 2 == 0) assets.e02Walk else assets.e02Idle
            EnemyBehavior.TELEGRAPH -> assets.e02Aim
            EnemyBehavior.ATTACK -> assets.e02Shoot
            EnemyBehavior.RECOVER -> assets.e02Reload
            EnemyBehavior.HURT -> assets.e02Hit
            EnemyBehavior.STAGGER -> assets.e02Stagger
            EnemyBehavior.DEAD -> assets.e02Dead
        }
        EnemyType.B01_ASH_GUARDIAN -> {
            if (e.behavior == EnemyBehavior.DEAD) return assets.b01Dead
            if (e.behavior == EnemyBehavior.STAGGER) return assets.b01P1Stagger
            if (e.bossPhase == 2) {
                when (e.behavior) {
                    EnemyBehavior.TELEGRAPH -> assets.b01P2Raise
                    EnemyBehavior.ATTACK -> assets.b01P2Slam
                    EnemyBehavior.APPROACH -> if (((e.animTimer * 3.5f).toInt()) % 2 == 0) assets.b01P1Walk else assets.b01P2Idle
                    else -> assets.b01P2Idle
                }
            } else {
                when (e.behavior) {
                    EnemyBehavior.APPROACH -> if (((e.animTimer * 3.5f).toInt()) % 2 == 0) assets.b01P1Walk else assets.b01P1Idle
                    EnemyBehavior.TELEGRAPH -> if (e.bossAttackKind == BossAttackKind.SWIPE) assets.b01P1Windup else assets.b01P1Raise
                    EnemyBehavior.ATTACK -> if (e.bossAttackKind == BossAttackKind.SWIPE) assets.b01P1Swipe else assets.b01P1Slam
                    EnemyBehavior.RECOVER -> assets.b01P1Stand
                    else -> assets.b01P1Idle
                }
            }
        }
    }
}

private fun DrawScope.drawSpriteTransformed(
    image: ImageBitmap,
    left: Int,
    top: Int,
    width: Int,
    height: Int,
    facingRight: Boolean,
    pivotX: Float,
    pivotY: Float,
    scaleX: Float,
    scaleY: Float,
    tiltDeg: Float,
    alpha: Float,
    colorFilter: ColorFilter?
) {
    val sx = if (facingRight) scaleX else -scaleX
    withTransform({
        rotate(degrees = tiltDeg, pivot = Offset(pivotX, pivotY))
        scale(scaleX = sx, scaleY = scaleY, pivot = Offset(pivotX, pivotY))
    }) {
        drawImage(
            image = image,
            srcOffset = IntOffset.Zero,
            srcSize = IntSize(image.width, image.height),
            dstOffset = IntOffset(left, top),
            dstSize = IntSize(width, height),
            alpha = alpha,
            colorFilter = colorFilter
        )
    }
}

private fun DrawScope.drawProjectiles(
    projectiles: List<ProjectileEntity>,
    toScreenX: (Float) -> Float,
    toScreenY: (Float) -> Float,
    ppu: Float,
    worldTime: Float
) {
    for (proj in projectiles) {
        val sx = toScreenX(proj.x)
        val sy = toScreenY(proj.y)
        val dir = if (proj.vx >= 0f) 1f else -1f

        when (proj.kind) {
            ProjectileKind.E02_ARROW -> {
                // Glowing readable arrow shaft + motion tail + bright arrowhead
                drawLine(
                    color = KageAmber.copy(alpha = 0.45f),
                    start = Offset(sx - dir * ppu * 1.05f, sy),
                    end = Offset(sx + dir * ppu * 0.35f, sy),
                    strokeWidth = 9f,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = KageAshText,
                    start = Offset(sx - dir * ppu * 0.58f, sy),
                    end = Offset(sx + dir * ppu * 0.35f, sy),
                    strokeWidth = 3.5f,
                    cap = StrokeCap.Round
                )
                drawCircle(color = KageAmber, radius = 6.5f, center = Offset(sx + dir * ppu * 0.36f, sy))
            }
            ProjectileKind.KAGE_LIGHTNING_WAVE -> {
                val r = ppu * 0.96f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(KageElectricCyan.copy(alpha = 0.62f), Color.Transparent),
                        center = Offset(sx, sy),
                        radius = r * 1.35f
                    ),
                    radius = r * 1.35f,
                    center = Offset(sx, sy)
                )
                drawArc(
                    color = KageElectricCyan,
                    startAngle = if (dir > 0f) -72f else 108f,
                    sweepAngle = 144f,
                    useCenter = false,
                    topLeft = Offset(sx - r * 0.75f, sy - r * 0.75f),
                    size = Size(r * 1.5f, r * 1.5f),
                    style = Stroke(width = 12f, cap = StrokeCap.Round)
                )
                drawArc(
                    color = Color.White,
                    startAngle = if (dir > 0f) -56f else 124f,
                    sweepAngle = 112f,
                    useCenter = false,
                    topLeft = Offset(sx - r * 0.65f, sy - r * 0.65f),
                    size = Size(r * 1.3f, r * 1.3f),
                    style = Stroke(width = 4.5f, cap = StrokeCap.Round)
                )
            }
            ProjectileKind.B01_SHOCKWAVE -> {
                val r = ppu * 0.74f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(KageAmber.copy(alpha = 0.42f), Color.Transparent),
                        center = Offset(sx, sy),
                        radius = r * 1.3f
                    ),
                    radius = r * 1.3f,
                    center = Offset(sx, sy)
                )
                drawArc(
                    color = KageAmber,
                    startAngle = 180f,
                    sweepAngle = 180f,
                    useCenter = true,
                    topLeft = Offset(sx - r, sy - r * 0.72f),
                    size = Size(r * 2f, r * 1.44f),
                    alpha = 0.88f
                )
                drawArc(
                    color = KageCopper,
                    startAngle = 180f,
                    sweepAngle = 180f,
                    useCenter = false,
                    topLeft = Offset(sx - r * 1.06f, sy - r * 0.80f),
                    size = Size(r * 2.12f, r * 1.60f),
                    style = Stroke(width = 6.5f)
                )
            }
            ProjectileKind.B01_ASH_PILLAR -> {
                val elapsed = proj.maxLife - proj.life
                val groundY = toScreenY(proj.y)
                if (elapsed < 0.72f) {
                    val warnProg = (elapsed / 0.72f).coerceIn(0f, 1f)
                    val w = ppu * 1.50f * (0.5f + 0.5f * warnProg)
                    drawOval(
                        color = KageVoidViolet.copy(alpha = 0.48f + 0.4f * sin(worldTime * 28f).coerceAtLeast(0f)),
                        topLeft = Offset(sx - w * 0.5f, groundY - ppu * 0.16f),
                        size = Size(w, ppu * 0.32f)
                    )
                    drawOval(
                        color = KageAmber,
                        topLeft = Offset(sx - w * 0.5f, groundY - ppu * 0.16f),
                        size = Size(w, ppu * 0.32f),
                        style = Stroke(width = 3.2f)
                    )
                } else {
                    val eruptAlpha = (proj.life / 0.73f).coerceIn(0f, 1f)
                    val colH = ppu * 3.15f
                    val colW = ppu * 1.38f
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                KageVoidViolet.copy(alpha = 0.88f * eruptAlpha),
                                KageAmber.copy(alpha = 0.94f * eruptAlpha)
                            ),
                            startY = groundY - colH,
                            endY = groundY
                        ),
                        topLeft = Offset(sx - colW * 0.5f, groundY - colH),
                        size = Size(colW, colH)
                    )
                    // Bright inner plasma core
                    drawRect(
                        color = Color.White.copy(alpha = 0.48f * eruptAlpha),
                        topLeft = Offset(sx - colW * 0.16f, groundY - colH * 0.85f),
                        size = Size(colW * 0.32f, colH * 0.85f)
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawParticles(
    particles: List<Particle>,
    toScreenX: (Float) -> Float,
    toScreenY: (Float) -> Float,
    ppu: Float
) {
    for (pt in particles) {
        val t = (pt.age / pt.life).coerceIn(0f, 1f)
        val alpha = (1f - t).coerceIn(0f, 1f)
        val sx = toScreenX(pt.x)
        if (sx < -40f || sx > size.width + 40f) continue
        val sy = toScreenY(pt.y)
        val col = Color(pt.colorArgb)
        val rad = (pt.size * ppu * (1f - t * 0.45f)).coerceAtLeast(1.8f)

        when (pt.kind) {
            ParticleKind.SPARK, ParticleKind.BLOOM_SHARD -> {
                val tailX = sx - pt.vx * ppu * 0.022f
                val tailY = sy + pt.vy * ppu * 0.022f
                drawLine(
                    color = col.copy(alpha = alpha * 0.92f),
                    start = Offset(tailX, tailY),
                    end = Offset(sx, sy),
                    strokeWidth = rad * 1.15f,
                    cap = StrokeCap.Round
                )
                drawCircle(color = Color.White.copy(alpha = alpha), radius = rad * 0.45f, center = Offset(sx, sy))
            }
            ParticleKind.ELECTRIC_ARC -> {
                val midX = sx - pt.vx * ppu * 0.015f + (if ((pt.age * 100f).toInt() % 2 == 0) 6f else -6f)
                val midY = sy + pt.vy * ppu * 0.015f
                drawLine(
                    color = col.copy(alpha = alpha),
                    start = Offset(sx, sy),
                    end = Offset(midX, midY),
                    strokeWidth = 2.6f,
                    cap = StrokeCap.Round
                )
            }
            ParticleKind.DUST_PUFF -> {
                val puffR = pt.size * ppu * (1.2f + t * 2.2f)
                drawCircle(
                    color = col.copy(alpha = alpha * 0.34f),
                    radius = puffR,
                    center = Offset(sx, sy)
                )
            }
            ParticleKind.WATER_SPLASH -> {
                drawCircle(
                    color = col.copy(alpha = alpha * 0.72f),
                    radius = rad * 0.9f,
                    center = Offset(sx, sy)
                )
            }
            ParticleKind.ASH_EMBER, ParticleKind.HEAL_PETAL -> {
                drawCircle(
                    color = col.copy(alpha = alpha * 0.32f),
                    radius = rad * 2.2f,
                    center = Offset(sx, sy)
                )
                drawCircle(
                    color = col.copy(alpha = alpha * 0.95f),
                    radius = rad * 0.85f,
                    center = Offset(sx, sy)
                )
            }
            ParticleKind.RUBBLE -> {
                drawRect(
                    color = col.copy(alpha = alpha * 0.88f),
                    topLeft = Offset(sx - rad, sy - rad),
                    size = Size(rad * 2f, rad * 1.6f)
                )
            }
        }
    }
}

private fun DrawScope.drawVfxEvents(
    vfxList: List<VfxEvent>,
    toScreenX: (Float) -> Float,
    toScreenY: (Float) -> Float,
    ppu: Float,
    nativePaint: android.graphics.Paint
) {
    for (v in vfxList) {
        val t = (v.age / v.duration).coerceIn(0f, 1f)
        val alpha = (1f - t).coerceIn(0f, 1f)
        val sx = toScreenX(v.x)
        val sy = toScreenY(v.y)
        val baseColor = Color(v.colorArgb)

        when (v.kind) {
            VfxKind.SLASH_ARC_1, VfxKind.SLASH_ARC_2, VfxKind.SLASH_ARC_3 -> {
                val r = ppu * (if (v.kind == VfxKind.SLASH_ARC_3) 1.56f else 1.25f)
                val startA = when {
                    v.kind == VfxKind.SLASH_ARC_2 && v.facingRight -> 25f
                    v.kind == VfxKind.SLASH_ARC_2 -> 155f
                    v.facingRight -> -78f
                    else -> 102f
                }
                val sweepA = if (v.kind == VfxKind.SLASH_ARC_2) -140f else 150f
                drawArc(
                    color = baseColor.copy(alpha = alpha * 0.78f),
                    startAngle = startA,
                    sweepAngle = sweepA,
                    useCenter = false,
                    topLeft = Offset(sx - r, sy - r * 0.78f),
                    size = Size(r * 2f, r * 1.56f),
                    style = Stroke(width = (17f * alpha).coerceAtLeast(3f), cap = StrokeCap.Round)
                )
                drawArc(
                    color = Color.White.copy(alpha = alpha * 0.95f),
                    startAngle = startA + sweepA * 0.1f,
                    sweepAngle = sweepA * 0.8f,
                    useCenter = false,
                    topLeft = Offset(sx - r * 0.94f, sy - r * 0.72f),
                    size = Size(r * 1.88f, r * 1.44f),
                    style = Stroke(width = (5.8f * alpha).coerceAtLeast(1.5f), cap = StrokeCap.Round)
                )
            }
            VfxKind.HEAVY_CLEAVE -> {
                val r = ppu * 1.90f
                val startA = if (v.facingRight) -105f else -75f
                val sweepA = if (v.facingRight) 185f else -185f
                drawArc(
                    color = baseColor.copy(alpha = alpha * 0.88f),
                    startAngle = startA,
                    sweepAngle = sweepA,
                    useCenter = false,
                    topLeft = Offset(sx - r, sy - r * 0.85f),
                    size = Size(r * 2f, r * 1.7f),
                    style = Stroke(width = (24f * alpha).coerceAtLeast(4f), cap = StrokeCap.Round)
                )
                drawArc(
                    color = Color.White.copy(alpha = alpha),
                    startAngle = startA + sweepA * 0.12f,
                    sweepAngle = sweepA * 0.76f,
                    useCenter = false,
                    topLeft = Offset(sx - r * 0.92f, sy - r * 0.78f),
                    size = Size(r * 1.84f, r * 1.56f),
                    style = Stroke(width = (7.5f * alpha).coerceAtLeast(2f), cap = StrokeCap.Round)
                )
            }
            VfxKind.LAUNCHER_UP_ARC -> {
                val r = ppu * 1.58f
                val startA = if (v.facingRight) 65f else 115f
                val sweepA = if (v.facingRight) -165f else 165f
                drawArc(
                    color = KageElectricCyan.copy(alpha = alpha * 0.90f),
                    startAngle = startA,
                    sweepAngle = sweepA,
                    useCenter = false,
                    topLeft = Offset(sx - r * 0.85f, sy - r),
                    size = Size(r * 1.7f, r * 2f),
                    style = Stroke(width = (19f * alpha).coerceAtLeast(3f), cap = StrokeCap.Round)
                )
                drawArc(
                    color = Color.White.copy(alpha = alpha),
                    startAngle = startA + sweepA * 0.1f,
                    sweepAngle = sweepA * 0.8f,
                    useCenter = false,
                    topLeft = Offset(sx - r * 0.78f, sy - r * 0.92f),
                    size = Size(r * 1.56f, r * 1.84f),
                    style = Stroke(width = (6.2f * alpha).coerceAtLeast(1.5f), cap = StrokeCap.Round)
                )
            }
            VfxKind.THRUST_STREAK -> {
                val dir = if (v.facingRight) 1f else -1f
                val len = ppu * (2.5f + 0.9f * t)
                drawLine(
                    color = KageElectricCyan.copy(alpha = alpha * 0.88f),
                    start = Offset(sx - dir * len * 0.65f, sy),
                    end = Offset(sx + dir * len * 0.58f, sy),
                    strokeWidth = (19f * alpha).coerceAtLeast(3f),
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = Color.White.copy(alpha = alpha),
                    start = Offset(sx - dir * len * 0.45f, sy),
                    end = Offset(sx + dir * len * 0.60f, sy),
                    strokeWidth = (6.5f * alpha).coerceAtLeast(1.5f),
                    cap = StrokeCap.Round
                )
            }
            VfxKind.PLUNGE_TRAIL -> {
                val h = ppu * 1.95f
                drawLine(
                    color = KageElectricCyan.copy(alpha = alpha * 0.80f),
                    start = Offset(sx, sy - h),
                    end = Offset(sx, sy + ppu * 0.35f),
                    strokeWidth = (16f * alpha).coerceAtLeast(3f),
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = Color.White.copy(alpha = alpha * 0.92f),
                    start = Offset(sx, sy - h * 0.8f),
                    end = Offset(sx, sy + ppu * 0.3f),
                    strokeWidth = (5.2f * alpha).coerceAtLeast(1.5f),
                    cap = StrokeCap.Round
                )
            }
            VfxKind.PARRY_RING, VfxKind.SHOCK_RING, VfxKind.HEAL_PULSE -> {
                val maxR = ppu * (if (v.kind == VfxKind.SHOCK_RING) 2.35f else 1.55f)
                val curR = maxR * (0.22f + 0.78f * t)
                drawCircle(
                    color = baseColor.copy(alpha = alpha * 0.92f),
                    radius = curR,
                    center = Offset(sx, sy),
                    style = Stroke(width = (10f * alpha).coerceAtLeast(2f))
                )
                if (v.kind == VfxKind.PARRY_RING) {
                    // Inner white shock flash ring on Perfect Parry
                    drawCircle(
                        color = Color.White.copy(alpha = alpha * 0.85f),
                        radius = curR * 0.68f,
                        center = Offset(sx, sy),
                        style = Stroke(width = (4f * alpha).coerceAtLeast(1.2f))
                    )
                }
            }
            VfxKind.DODGE_FLASH -> {
                val r = ppu * (0.55f + 1.35f * t)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color.White.copy(alpha = alpha * 0.75f), KageElectricCyan.copy(alpha = alpha * 0.45f), Color.Transparent),
                        center = Offset(sx, sy),
                        radius = r
                    ),
                    radius = r,
                    center = Offset(sx, sy)
                )
                for (row in -1..1) {
                    val ly = sy + row * ppu * 0.28f
                    drawLine(
                        color = KageElectricCyan.copy(alpha = alpha * 0.85f),
                        start = Offset(sx - ppu * 1.2f, ly),
                        end = Offset(sx + ppu * 1.2f, ly),
                        strokeWidth = (4.5f * alpha).coerceAtLeast(1.2f),
                        cap = StrokeCap.Round
                    )
                }
            }
            VfxKind.DASH_AFTERIMAGE -> {
                drawOval(
                    color = KageElectricCyan.copy(alpha = alpha * 0.42f),
                    topLeft = Offset(sx - ppu * 0.5f, sy - ppu * 1.4f),
                    size = Size(ppu * 1.0f, ppu * 1.35f)
                )
            }
            VfxKind.HIT_BLOOM, VfxKind.ELECTRIC_SPARK -> {
                val r = ppu * (0.38f + 0.58f * t)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color.White.copy(alpha = alpha), baseColor.copy(alpha = alpha * 0.72f), Color.Transparent),
                        center = Offset(sx, sy),
                        radius = r
                    ),
                    radius = r,
                    center = Offset(sx, sy)
                )
            }
            VfxKind.FLOAT_TEXT -> {
                val popScale = if (t < 0.16f) 1.25f - (t / 0.16f) * 0.25f else 1f
                drawContext.canvas.nativeCanvas.apply {
                    nativePaint.color = android.graphics.Color.argb(
                        (alpha * 255).toInt(),
                        (baseColor.red * 255).toInt(),
                        (baseColor.green * 255).toInt(),
                        (baseColor.blue * 255).toInt()
                    )
                    nativePaint.textSize = ppu * 0.35f * popScale
                    nativePaint.setShadowLayer(6f, 0f, 2f, android.graphics.Color.BLACK)
                    drawText(v.text, sx, sy, nativePaint)
                }
            }
        }
    }
}

private fun DrawScope.drawRainStreaks(
    worldTime: Float,
    camX: Float,
    count: Int,
    alpha: Float,
    speedMult: Float,
    strokeW: Float
) {
    val rainColor = KageElectricCyan.copy(alpha = alpha)
    for (i in 0 until count) {
        val seed = i * 73.137f + count * 17f
        val xFrac = ((seed * 0.013f - camX * 0.06f * speedMult - worldTime * 0.20f * speedMult) % 1f + 1f) % 1f
        val yFrac = ((seed * 0.029f + worldTime * (1.15f + (i % 4) * 0.14f) * speedMult) % 1f + 1f) % 1f
        val sx = xFrac * size.width
        val sy = yFrac * size.height
        val len = (16f + (i % 3) * 10f) * speedMult
        drawLine(
            color = rainColor,
            start = Offset(sx, sy),
            end = Offset(sx - len * 0.25f, sy + len),
            strokeWidth = strokeW
        )
    }
}

private fun DrawScope.drawAtmosphericVignette(engine: KageGameEngine, bossPhase2Active: Boolean) {
    val lowHpPulse = if (engine.player.hp <= 28 && engine.player.hp > 0) {
        0.16f + 0.10f * sin(engine.worldTime * 7f)
    } else 0f

    val edgeColor = when {
        lowHpPulse > 0.01f -> KageDangerRed.copy(alpha = lowHpPulse)
        bossPhase2Active -> Color(0xFF1A0F2E).copy(alpha = 0.34f)
        else -> KageGraphiteDeep.copy(alpha = 0.28f)
    }
    drawRect(
        brush = Brush.radialGradient(
            colors = listOf(Color.Transparent, Color.Transparent, edgeColor),
            center = Offset(size.width * 0.5f, size.height * 0.5f),
            radius = max(size.width, size.height) * 0.72f
        )
    )
}
