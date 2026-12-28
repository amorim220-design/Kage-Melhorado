package com.example.game.engine

import com.example.game.model.*
import kotlin.math.abs

/**
 * Handles Kage's expanded katana moveset and combo routes:
 * - 3-Hit Ground Combo (10 / 11 / 15 dmg) with smooth forward enemy tracking
 * - Heavy Cleave / Quebra-Guarda (25 dmg + posture stagger)
 * - Rising Launcher / Corte Ascendente (12 dmg, launches E01/E02 + lifts Kage for air juggles!)
 * - 2-Hit Air Combo (10 / 14 dmg) with brief air-stall & air-dash refresh on hit
 * - Plunge Slash / Mergulho da Lâmina (20 dmg + ground electric shockwave AoE + rubble burst)
 * - Dash-Strike / Estocada Dash (14 dmg piercing lunge out of Dash)
 * - Counter-Riposte / Contra-Golpe (24 dmg explosive counter right after Perfect Parry)
 * - Arrow Cutting: katana arcs slice incoming E02 arrows mid-flight!
 */
object SwordCombatController {

    fun isGroundLightAttack(action: KageAction): Boolean =
        action == KageAction.ATTACK_1 || action == KageAction.ATTACK_2 || action == KageAction.ATTACK_3

    fun isAirAttack(action: KageAction): Boolean =
        action == KageAction.AIR_ATTACK_1 || action == KageAction.AIR_ATTACK_2

    fun isAnySwordAttack(action: KageAction): Boolean =
        isGroundLightAttack(action) || isAirAttack(action) ||
            action == KageAction.HEAVY_SLASH || action == KageAction.LAUNCHER ||
            action == KageAction.PLUNGE_FALL || action == KageAction.PLUNGE_IMPACT ||
            action == KageAction.DASH_STRIKE || action == KageAction.COUNTER_RIPOSTE

    fun tryStartSwordMove(engine: KageGameEngine, moveAxis: Float): Boolean {
        val p = engine.player
        val input = engine.input

        // 1. Dash-Strike: pressing Attack or Heavy during Dash unleashes a piercing thrust!
        if (p.action == KageAction.DASH && (p.attackBufferTimer > 0f || p.heavyBufferTimer > 0f)) {
            p.attackBufferTimer = 0f
            p.heavyBufferTimer = 0f
            startDashStrike(engine, moveAxis)
            return true
        }

        // 2. Counter-Riposte right after Perfect Parry or Perfect Dodge!
        val canRiposteState = p.riposteWindowTimer > 0f &&
            (p.action == KageAction.PARRY_DEFLECT || p.action == KageAction.IDLE || p.action == KageAction.RUN)
        if (canRiposteState && (p.attackBufferTimer > 0f || p.heavyBufferTimer > 0f)) {
            p.attackBufferTimer = 0f
            p.heavyBufferTimer = 0f
            p.riposteWindowTimer = 0f
            startRiposte(engine, moveAxis)
            return true
        }

        val isFree = p.action == KageAction.IDLE || p.action == KageAction.RUN ||
            p.action == KageAction.JUMP_RISE || p.action == KageAction.JUMP_APEX ||
            p.action == KageAction.JUMP_FALL || p.action == KageAction.LAND

        val canChainLight = isGroundLightAttack(p.action) && p.actionTimer <= 0.12f
        val canChainAir = isAirAttack(p.action) && p.actionTimer <= 0.11f
        val canCancelLauncherIntoAir = p.action == KageAction.LAUNCHER && p.actionTimer <= 0.22f && !p.onGround

        // 3. Airborne sword moves (Plunge Slash & 2-Hit Air Combo)
        if (!p.onGround) {
            val wantPlunge = p.heavyBufferTimer > 0f || (p.attackBufferTimer > 0f && input.moveDown)
            if (wantPlunge && (isFree || isAirAttack(p.action) || p.action == KageAction.LAUNCHER)) {
                p.heavyBufferTimer = 0f
                p.attackBufferTimer = 0f
                startPlungeFall(engine)
                return true
            }
            if (p.attackBufferTimer > 0f && (isFree || canChainAir || canCancelLauncherIntoAir) && p.airComboStep < 2) {
                p.attackBufferTimer = 0f
                startAirAttack(engine, moveAxis)
                return true
            }
            return false
        }

        // 4. Ground Heavy / Launcher moves
        if (p.heavyBufferTimer > 0f && (isFree || canChainLight)) {
            p.heavyBufferTimer = 0f
            // Combo branch: Attack 1 or 2 -> Heavy OR holding Up + Heavy triggers Rising Launcher!
            val chainIntoLauncher = (p.action == KageAction.ATTACK_1 || p.action == KageAction.ATTACK_2) || input.moveUp
            if (chainIntoLauncher) {
                startLauncher(engine, moveAxis)
            } else {
                startHeavySlash(engine, moveAxis)
            }
            return true
        }

        // 5. Ground Light Combo (or Up + Attack -> Launcher!)
        if (p.attackBufferTimer > 0f && (isFree || canChainLight)) {
            p.attackBufferTimer = 0f
            if (input.moveUp) {
                startLauncher(engine, moveAxis)
            } else {
                startLightComboStep(engine, moveAxis)
            }
            return true
        }

        return false
    }

    private fun faceAndMagnet(engine: KageGameEngine, moveAxis: Float, baseLunge: Float): Float {
        val p = engine.player
        if (moveAxis != 0f) {
            p.facingRight = moveAxis > 0f
        } else {
            // Subtle auto-face closest living enemy within 2.9u if no direction held
            val near = engine.enemies
                .filter { it.behavior != EnemyBehavior.DEAD && abs(it.x - p.x) <= 2.9f }
                .minByOrNull { abs(it.x - p.x) }
            if (near != null) p.facingRight = near.x >= p.x
        }
        val dir = if (p.facingRight) 1f else -1f
        // If enemy is slightly ahead (1.35..3.25u), boost lunge slightly so combos feel crisp & connected
        val ahead = engine.enemies.any {
            it.behavior != EnemyBehavior.DEAD && (it.x - p.x) * dir in 1.35f..3.25f
        }
        return dir * if (ahead) baseLunge * 1.48f else baseLunge
    }

    private fun startLightComboStep(engine: KageGameEngine, moveAxis: Float) {
        val p = engine.player
        val step = p.comboStep.coerceIn(0, 2)
        p.action = when (step) {
            0 -> KageAction.ATTACK_1
            1 -> KageAction.ATTACK_2
            else -> KageAction.ATTACK_3
        }
        p.actionTimer = GameConstants.COMBO_DURATION[step]
        p.animTimer = 0f
        p.attackHitIds.clear()
        p.comboStep = (step + 1) % 3
        p.comboResetTimer = GameConstants.COMBO_DURATION[step] + GameConstants.COMBO_CHAIN_WINDOW
        p.outOfCombatTimer = 0f
        p.vx = faceAndMagnet(engine, moveAxis, if (step == 2) 5.2f else 2.9f)

        val dir = if (p.facingRight) 1f else -1f
        p.squashX = if (step == 2) 1.16f else 1.09f
        p.squashY = if (step == 2) 0.90f else 0.95f
        p.visualTiltDeg = dir * if (step == 2) 10f else 6f
        engine.emitSfx(if (step == 2) SfxEvent.SLASH_HEAVY else SfxEvent.SLASH_LIGHT)

        val (arcKind, moveLabel, col) = when (step) {
            0 -> Triple(VfxKind.SLASH_ARC_1, "CORTE I", 0xFFE8F4FFL)
            1 -> Triple(VfxKind.SLASH_ARC_2, "CORTE II", 0xFFD0F0FFL)
            else -> Triple(VfxKind.SLASH_ARC_3, "FINALIZADOR III", 0xFF5DE7FFL)
        }
        setMoveLabel(p, moveLabel)
        engine.spawnVfx(arcKind, p.x + dir * 1.15f, p.y + 1.0f, p.facingRight, 0.24f, colorArgb = col)
    }

    private fun startHeavySlash(engine: KageGameEngine, moveAxis: Float) {
        val p = engine.player
        p.action = KageAction.HEAVY_SLASH
        p.actionTimer = GameConstants.HEAVY_DURATION
        p.animTimer = 0f
        p.attackHitIds.clear()
        p.comboStep = 0
        p.outOfCombatTimer = 0f
        p.vx = faceAndMagnet(engine, moveAxis, 4.4f)
        // Dramatic windup compression before cleaving forward
        p.squashX = 0.88f
        p.squashY = 1.12f
        val dir = if (p.facingRight) 1f else -1f
        p.visualTiltDeg = -dir * 8f
        setMoveLabel(p, "CORTE PESADO")
        engine.spawnVfx(VfxKind.ELECTRIC_SPARK, p.x + dir * 0.4f, p.y + 1.45f, p.facingRight, 0.24f, colorArgb = 0xFFEDB965L)
    }

    private fun startLauncher(engine: KageGameEngine, moveAxis: Float) {
        val p = engine.player
        p.action = KageAction.LAUNCHER
        p.actionTimer = GameConstants.LAUNCHER_DURATION
        p.animTimer = 0f
        p.attackHitIds.clear()
        p.comboStep = 0
        p.airComboStep = 0
        p.outOfCombatTimer = 0f
        p.vx = faceAndMagnet(engine, moveAxis, 3.6f)
        // Lift Kage slightly off the ground so air combo flows right out of the launcher!
        p.vy = GameConstants.LAUNCHER_KAGE_VY
        p.onGround = false
        p.squashX = 0.84f
        p.squashY = 1.22f
        val dir = if (p.facingRight) 1f else -1f
        p.visualTiltDeg = -dir * 7f
        engine.emitSfx(SfxEvent.SLASH_LAUNCHER)
        setMoveLabel(p, "CORTE ASCENDENTE")
        engine.spawnVfx(VfxKind.LAUNCHER_UP_ARC, p.x + dir * 1.05f, p.y + 1.15f, p.facingRight, 0.30f, colorArgb = 0xFF5DE7FFL)
        engine.spawnBurst(
            kind = ParticleKind.SPARK,
            x = p.x + dir * 0.8f,
            y = p.y + 0.5f,
            count = 8,
            speedMin = 2.0f,
            speedMax = 5.5f,
            colorArgb = 0xFF5DE7FFL,
            gravity = 4f
        )
    }

    private fun startAirAttack(engine: KageGameEngine, moveAxis: Float) {
        val p = engine.player
        val step = p.airComboStep.coerceIn(0, 1)
        p.action = if (step == 0) KageAction.AIR_ATTACK_1 else KageAction.AIR_ATTACK_2
        p.actionTimer = GameConstants.AIR_COMBO_DURATION[step]
        p.animTimer = 0f
        p.attackHitIds.clear()
        p.airComboStep = step + 1
        p.outOfCombatTimer = 0f
        p.vx = faceAndMagnet(engine, moveAxis, 2.8f)
        // Brief anti-gravity air stall for crisp aerial combos
        p.vy = p.vy.coerceAtLeast(if (step == 0) 3.4f else 2.2f)
        p.squashX = 1.12f
        p.squashY = 0.92f
        engine.emitSfx(if (step == 1) SfxEvent.SLASH_HEAVY else SfxEvent.SLASH_LIGHT)
        setMoveLabel(p, if (step == 0) "AÉREO I" else "AÉREO II")
        val dir = if (p.facingRight) 1f else -1f
        val vfx = if (step == 0) VfxKind.SLASH_ARC_1 else VfxKind.SLASH_ARC_3
        engine.spawnVfx(vfx, p.x + dir * 1.15f, p.y + 1.0f, p.facingRight, 0.24f, colorArgb = 0xFF5DE7FFL)
    }

    private fun startPlungeFall(engine: KageGameEngine) {
        val p = engine.player
        p.action = KageAction.PLUNGE_FALL
        p.actionTimer = 1.2f
        p.animTimer = 0f
        p.attackHitIds.clear()
        p.vx *= 0.25f
        p.vy = GameConstants.PLUNGE_FALL_SPEED
        p.outOfCombatTimer = 0f
        p.squashX = 0.82f
        p.squashY = 1.25f
        engine.emitSfx(SfxEvent.SLASH_HEAVY)
        setMoveLabel(p, "MERGULHO DA LÂMINA")
        engine.spawnVfx(VfxKind.PLUNGE_TRAIL, p.x, p.y + 0.9f, p.facingRight, 0.22f, colorArgb = 0xFF5DE7FFL)
    }

    private fun startDashStrike(engine: KageGameEngine, moveAxis: Float) {
        val p = engine.player
        p.action = KageAction.DASH_STRIKE
        p.actionTimer = GameConstants.DASH_STRIKE_DURATION
        p.animTimer = 0f
        p.attackHitIds.clear()
        p.comboStep = 1 // Can seamlessly continue into Attack 2 -> Attack 3 or Launcher!
        p.comboResetTimer = GameConstants.DASH_STRIKE_DURATION + GameConstants.COMBO_CHAIN_WINDOW
        p.outOfCombatTimer = 0f
        if (moveAxis != 0f) p.facingRight = moveAxis > 0f
        val dir = if (p.facingRight) 1f else -1f
        p.vx = dir * GameConstants.DASH_STRIKE_SPEED
        p.vy = 0f
        p.squashX = 1.26f
        p.squashY = 0.82f
        p.visualTiltDeg = dir * 12f
        engine.emitSfx(SfxEvent.SLASH_HEAVY)
        engine.dashGhosts.add(DashGhost(p.x, p.y, p.facingRight, KageAction.DASH_STRIKE, 0f, 0.22f, 0xFF5DE7FFL))
        setMoveLabel(p, "ESTOCADA DASH")
        engine.spawnVfx(VfxKind.THRUST_STREAK, p.x + dir * 1.25f, p.y + 1.0f, p.facingRight, 0.26f, colorArgb = 0xFF5DE7FFL)
    }

    private fun startRiposte(engine: KageGameEngine, moveAxis: Float) {
        val p = engine.player
        p.action = KageAction.COUNTER_RIPOSTE
        p.actionTimer = GameConstants.RIPOSTE_DURATION
        p.animTimer = 0f
        p.attackHitIds.clear()
        p.invulnTimer = 0.30f
        p.outOfCombatTimer = 0f
        p.vx = faceAndMagnet(engine, moveAxis, 5.6f)
        p.squashX = 1.22f
        p.squashY = 0.86f
        val dir = if (p.facingRight) 1f else -1f
        p.visualTiltDeg = dir * 11f
        engine.emitSfx(SfxEvent.SLASH_HEAVY)
        engine.dashGhosts.add(DashGhost(p.x, p.y, p.facingRight, KageAction.COUNTER_RIPOSTE, 0f, 0.24f, 0xFFEDB965L))
        setMoveLabel(p, "CONTRA-GOLPE!")
        engine.spawnVfx(VfxKind.HEAVY_CLEAVE, p.x + dir * 1.3f, p.y + 1.05f, p.facingRight, 0.30f, colorArgb = 0xFF5DE7FFL)
        engine.spawnVfx(VfxKind.PARRY_RING, p.x + dir * 0.9f, p.y + 1.0f, p.facingRight, 0.28f, colorArgb = 0xFFEDB965L)
    }

    fun updateActiveSwordAction(engine: KageGameEngine, dt: Float) {
        val p = engine.player
        val dir = if (p.facingRight) 1f else -1f

        when (p.action) {
            KageAction.ATTACK_1, KageAction.ATTACK_2, KageAction.ATTACK_3 -> {
                val step = when (p.action) {
                    KageAction.ATTACK_1 -> 0
                    KageAction.ATTACK_2 -> 1
                    else -> 2
                }
                val totalDur = GameConstants.COMBO_DURATION[step]
                p.actionTimer -= dt
                p.vx *= (1f - (9f * dt).coerceAtMost(0.9f))
                p.visualTiltDeg *= (1f - (8f * dt).coerceAtMost(0.9f))
                val progress = 1f - (p.actionTimer / totalDur)
                if (progress in 0.16f..0.74f) {
                    applyMeleeHitbox(
                        engine = engine,
                        moveKey = "LIGHT_$step",
                        stylePoints = if (step == 2) 11f else 7f,
                        range = GameConstants.ATTACK_RANGE,
                        damage = GameConstants.COMBO_DAMAGE[step],
                        energyGain = GameConstants.LIGHT_HIT_ENERGY_GAIN,
                        isHeavy = (step == 2),
                        hitstop = if (step == 2) GameConstants.HITSTOP_HEAVY else GameConstants.HITSTOP_LIGHT,
                        shake = if (step == 2) 0.16f else 0.08f
                    )
                }
                if (p.actionTimer <= 0f) {
                    p.action = if (p.onGround) KageAction.IDLE else KageAction.JUMP_FALL
                }
            }
            KageAction.HEAVY_SLASH -> {
                val prevProgress = 1f - (p.actionTimer / GameConstants.HEAVY_DURATION)
                p.actionTimer -= dt
                val progress = 1f - (p.actionTimer / GameConstants.HEAVY_DURATION)
                p.vx *= (1f - (8f * dt).coerceAtMost(0.9f))
                // Spawn cleave arc right when windup finishes (34%)
                if (prevProgress < 0.34f && progress >= 0.34f) {
                    p.vx = dir * 4.8f
                    p.squashX = 1.24f
                    p.squashY = 0.84f
                    p.visualTiltDeg = dir * 13f
                    engine.emitSfx(SfxEvent.SLASH_HEAVY)
                    engine.spawnVfx(VfxKind.HEAVY_CLEAVE, p.x + dir * 1.35f, p.y + 1.05f, p.facingRight, 0.28f, colorArgb = 0xFFEDB965L)
                    engine.spawnBurst(
                        kind = ParticleKind.SPARK,
                        x = p.x + dir * 1.2f,
                        y = p.y + 1.05f,
                        count = 10,
                        speedMin = 2.5f,
                        speedMax = 6.5f,
                        colorArgb = 0xFFEDB965L,
                        dirBiasX = dir * 3f,
                        gravity = 8f
                    )
                }
                if (progress in 0.34f..0.76f) {
                    applyMeleeHitbox(
                        engine = engine,
                        moveKey = "HEAVY_SLASH",
                        stylePoints = 14f,
                        range = GameConstants.HEAVY_RANGE,
                        damage = GameConstants.HEAVY_DAMAGE,
                        energyGain = GameConstants.HEAVY_ENERGY_GAIN,
                        isHeavy = true,
                        forceStaggerSec = 0.90f,
                        hitstop = GameConstants.HITSTOP_HEAVY,
                        shake = 0.23f
                    )
                }
                if (p.actionTimer <= 0f) p.action = KageAction.IDLE
            }
            KageAction.LAUNCHER -> {
                p.actionTimer -= dt
                p.vx *= (1f - (6f * dt).coerceAtMost(0.85f))
                val progress = 1f - (p.actionTimer / GameConstants.LAUNCHER_DURATION)
                if (progress in 0.14f..0.68f) {
                    applyMeleeHitbox(
                        engine = engine,
                        moveKey = "LAUNCHER",
                        stylePoints = 13f,
                        range = 2.50f,
                        damage = GameConstants.LAUNCHER_DAMAGE,
                        energyGain = 6f,
                        isHeavy = true,
                        launchVy = GameConstants.LAUNCHER_ENEMY_VY,
                        hitstop = 0.044f,
                        shake = 0.15f
                    )
                }
                if (p.actionTimer <= 0f) {
                    p.action = if (p.onGround) KageAction.IDLE else KageAction.JUMP_APEX
                }
            }
            KageAction.AIR_ATTACK_1, KageAction.AIR_ATTACK_2 -> {
                val step = if (p.action == KageAction.AIR_ATTACK_1) 0 else 1
                val totalDur = GameConstants.AIR_COMBO_DURATION[step]
                p.actionTimer -= dt
                p.vx *= (1f - (5f * dt).coerceAtMost(0.8f))
                val progress = 1f - (p.actionTimer / totalDur)
                if (progress in 0.16f..0.74f) {
                    applyMeleeHitbox(
                        engine = engine,
                        moveKey = "AIR_$step",
                        stylePoints = if (step == 1) 12f else 9f,
                        range = 2.50f,
                        damage = GameConstants.AIR_COMBO_DAMAGE[step],
                        energyGain = 6f,
                        isHeavy = (step == 1),
                        juggleLiftVy = if (step == 0) 5.5f else 3.2f,
                        hitstop = if (step == 1) 0.045f else 0.028f,
                        shake = if (step == 1) 0.14f else 0.07f
                    )
                }
                if (p.actionTimer <= 0f || p.onGround) {
                    p.action = if (p.onGround) KageAction.IDLE else KageAction.JUMP_FALL
                }
            }
            KageAction.PLUNGE_FALL -> {
                p.actionTimer -= dt
                p.vy = GameConstants.PLUNGE_FALL_SPEED
                p.vx *= (1f - (6f * dt).coerceAtMost(0.8f))
                if ((p.actionTimer * 60f).toInt() % 2 == 0) {
                    engine.spawnVfx(VfxKind.PLUNGE_TRAIL, p.x, p.y + 0.9f, p.facingRight, 0.16f, colorArgb = 0xFF5DE7FFL)
                }
                // Slice enemies passed through mid-fall
                applyMeleeHitbox(
                    engine = engine,
                    moveKey = "PLUNGE_FALL",
                    stylePoints = 6f,
                    range = 1.65f,
                    damage = 8,
                    energyGain = 3f,
                    isHeavy = false,
                    hitstop = 0.02f,
                    shake = 0.06f
                )
            }
            KageAction.PLUNGE_IMPACT -> {
                p.actionTimer -= dt
                p.vx *= (1f - (12f * dt).coerceAtMost(0.9f))
                if (p.actionTimer <= 0f) p.action = KageAction.IDLE
            }
            KageAction.DASH_STRIKE -> {
                p.actionTimer -= dt
                p.vx *= (1f - (6f * dt).coerceAtMost(0.85f))
                p.vy = 0f
                if ((p.actionTimer * 60f).toInt() % 3 == 0) {
                    engine.dashGhosts.add(DashGhost(p.x, p.y, p.facingRight, KageAction.DASH_STRIKE, 0f, 0.18f, 0xFF5DE7FFL))
                }
                val progress = 1f - (p.actionTimer / GameConstants.DASH_STRIKE_DURATION)
                if (progress in 0.12f..0.76f) {
                    applyMeleeHitbox(
                        engine = engine,
                        moveKey = "DASH_STRIKE",
                        stylePoints = 12f,
                        range = 2.80f,
                        damage = GameConstants.DASH_STRIKE_DAMAGE,
                        energyGain = 6f,
                        isHeavy = true,
                        hitstop = 0.044f,
                        shake = 0.15f
                    )
                }
                if (p.actionTimer <= 0f) {
                    p.action = if (p.onGround) KageAction.IDLE else KageAction.JUMP_FALL
                }
            }
            KageAction.COUNTER_RIPOSTE -> {
                p.actionTimer -= dt
                p.vx *= (1f - (9f * dt).coerceAtMost(0.9f))
                val progress = 1f - (p.actionTimer / GameConstants.RIPOSTE_DURATION)
                if (progress in 0.14f..0.72f) {
                    applyMeleeHitbox(
                        engine = engine,
                        moveKey = "COUNTER_RIPOSTE",
                        stylePoints = 18f,
                        range = 2.95f,
                        damage = GameConstants.RIPOSTE_DAMAGE,
                        energyGain = 10f,
                        isHeavy = true,
                        forceStaggerSec = 1.15f,
                        hitstop = 0.068f,
                        shake = 0.26f
                    )
                }
                if (p.actionTimer <= 0f) p.action = KageAction.IDLE
            }
            else -> Unit
        }
    }

    fun triggerPlungeGroundImpact(engine: KageGameEngine) {
        val p = engine.player
        p.action = KageAction.PLUNGE_IMPACT
        p.actionTimer = GameConstants.PLUNGE_IMPACT_DURATION
        p.vx = 0f
        p.squashX = 1.30f
        p.squashY = 0.72f
        p.attackHitIds.clear()
        engine.addCameraShake(0.30f)
        engine.emitSfx(SfxEvent.BOSS_SLAM)
        engine.emitHaptic(HapticCue.HEAVY_IMPACT)
        engine.spawnVfx(VfxKind.SHOCK_RING, p.x, p.y + 0.18f, p.facingRight, 0.40f, colorArgb = 0xFF5DE7FFL)
        engine.spawnVfx(VfxKind.ELECTRIC_SPARK, p.x, p.y + 0.5f, p.facingRight, 0.30f, colorArgb = 0xFFEDB965L)
        engine.spawnBurst(
            kind = ParticleKind.RUBBLE,
            x = p.x,
            y = p.y + 0.1f,
            count = 14,
            speedMin = 2.0f,
            speedMax = 6.5f,
            colorArgb = 0xFF5DE7FFL,
            gravity = 18f
        )

        // Radial AoE slam hits all nearby enemies on both sides!
        var hitAny = false
        for (e in engine.enemies) {
            if (e.behavior == EnemyBehavior.DEAD) continue
            val ew = if (e.type == EnemyType.B01_ASH_GUARDIAN) 1.25f else 0.55f
            if (abs(e.x - p.x) <= GameConstants.PLUNGE_AOE_RADIUS + ew && abs(e.y - p.y) <= 2.1f) {
                val knockDir = if (e.x >= p.x) 1f else -1f
                engine.damageEnemy(e, GameConstants.PLUNGE_DAMAGE, knockDir, isHeavy = true)
                if (e.type != EnemyType.B01_ASH_GUARDIAN && e.behavior != EnemyBehavior.DEAD) {
                    e.behavior = EnemyBehavior.STAGGER
                    e.stateTimer = 0.80f
                    e.vy = 0f
                }
                engine.registerComboHit("PLUNGE_IMPACT", 14f, 6f)
                hitAny = true
            }
        }
        if (hitAny) {
            engine.hitstopTimer = GameConstants.HITSTOP_HEAVY
        }
    }

    private fun applyMeleeHitbox(
        engine: KageGameEngine,
        moveKey: String,
        stylePoints: Float,
        range: Float,
        damage: Int,
        energyGain: Float,
        isHeavy: Boolean,
        launchVy: Float = 0f,
        juggleLiftVy: Float = 0f,
        forceStaggerSec: Float = 0f,
        hitstop: Float,
        shake: Float
    ) {
        val p = engine.player
        val dir = if (p.facingRight) 1f else -1f
        val hitCenterX = p.x + dir * (range * 0.52f)
        val hitHalfW = range * 0.56f

        // Katana arcs can slice incoming E02 arrows right out of the air!
        for (proj in engine.projectiles) {
            if (!proj.active || proj.fromPlayer || proj.kind != ProjectileKind.E02_ARROW) continue
            if (abs(proj.x - hitCenterX) <= (hitHalfW + proj.radius + 0.35f) &&
                proj.y in (p.y - 0.2f)..(p.y + GameConstants.KAGE_HEIGHT + 0.45f)
            ) {
                proj.active = false
                engine.emitSfx(SfxEvent.ARROW_CUT)
                engine.emitHaptic(HapticCue.LIGHT_IMPACT)
                engine.addStylePoints("ARROW_CUT", 12f)
                p.energy = (p.energy + GameConstants.ARROW_CUT_ENERGY_GAIN).coerceAtMost(GameConstants.KAGE_MAX_ENERGY)
                engine.spawnVfx(VfxKind.HIT_BLOOM, proj.x, proj.y, p.facingRight, 0.22f, colorArgb = 0xFFEDB965L)
                engine.spawnVfx(VfxKind.FLOAT_TEXT, proj.x, proj.y + 0.6f, true, 0.72f, text = "FLECHA CORTADA!", colorArgb = 0xFFEDB965L)
                engine.spawnBurst(
                    kind = ParticleKind.SPARK,
                    x = proj.x,
                    y = proj.y,
                    count = 10,
                    speedMin = 2.5f,
                    speedMax = 7.0f,
                    colorArgb = 0xFFEDB965L,
                    gravity = 12f
                )
            }
        }

        for (e in engine.enemies) {
            if (e.behavior == EnemyBehavior.DEAD || p.attackHitIds.contains(e.id)) continue
            val enemyHalfW = if (e.type == EnemyType.B01_ASH_GUARDIAN) 1.25f else 0.58f
            val enemyH = if (e.type == EnemyType.B01_ASH_GUARDIAN) 2.75f else 1.85f
            if (abs(e.x - hitCenterX) <= (hitHalfW + enemyHalfW) &&
                p.y <= e.y + enemyH + 0.35f && p.y + GameConstants.KAGE_HEIGHT + 0.35f >= e.y - 0.35f
            ) {
                p.attackHitIds.add(e.id)
                val finalDamage = if (e.type == EnemyType.B01_ASH_GUARDIAN && e.behavior == EnemyBehavior.STAGGER) {
                    (damage * 1.4f).toInt()
                } else damage

                engine.damageEnemy(e, finalDamage, dir, isHeavy = isHeavy)

                if (e.behavior != EnemyBehavior.DEAD && e.type != EnemyType.B01_ASH_GUARDIAN) {
                    if (launchVy > 0f) {
                        e.vy = launchVy
                        e.vx = dir * 1.4f
                        e.behavior = EnemyBehavior.HURT
                        e.stateTimer = 0.65f
                    } else if (juggleLiftVy > 0f && e.y > GameConstants.groundElevationAt(e.x) + 0.08f) {
                        e.vy = e.vy.coerceAtLeast(juggleLiftVy)
                        e.stateTimer = 0.48f
                    }
                    if (forceStaggerSec > 0f) {
                        e.behavior = EnemyBehavior.STAGGER
                        e.stateTimer = forceStaggerSec
                    }
                } else if (e.behavior != EnemyBehavior.DEAD && e.type == EnemyType.B01_ASH_GUARDIAN && forceStaggerSec >= 1.0f) {
                    // Counter-Riposte briefly staggers even Boss B01!
                    e.behavior = EnemyBehavior.STAGGER
                    e.stateTimer = 1.20f
                }

                engine.registerComboHit(moveKey, stylePoints, energyGain)
                engine.hitstopTimer = hitstop
                engine.addCameraShake(shake)
            }
        }
    }

    private fun setMoveLabel(p: PlayerState, label: String) {
        p.lastMoveName = label
        p.lastMoveTimer = 1.35f
    }
}
