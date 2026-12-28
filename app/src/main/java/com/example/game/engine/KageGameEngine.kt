package com.example.game.engine

import com.example.game.model.*
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Core real-time 2D action simulation for KAGE — O Último Trovão (F01 Prototype).
 * Implements responsive combat feel (variable jump, air dash, 140ms input buffering,
 * perfect parry & perfect dodge, arrow cutting, Style Rank variety meter, directional
 * camera framing, procedural character squash/lean reactions, and particle simulation).
 */
class KageGameEngine {

    val player = PlayerState()
    val input = InputState()
    val enemies = mutableListOf<EnemyEntity>()
    val projectiles = mutableListOf<ProjectileEntity>()
    val vfxList = mutableListOf<VfxEvent>()
    val particles = mutableListOf<Particle>()
    val dashGhosts = mutableListOf<DashGhost>()

    var screenMode: ScreenMode = ScreenMode.TITLE
    var cameraX: Float = 6.0f
    var cameraY: Float = 0f
    var cameraPunchX: Float = 0f
    var cameraShake: Float = 0f
    var hitstopTimer: Float = 0f
    var worldTime: Float = 0f
    var currentZone: ZoneId = ZoneId.Z01

    var bossArenaLocked: Boolean = false
    var checkpointReached: Boolean = false
    var r01Collected: Boolean = false
    var highBrightness: Boolean = false
    var muted: Boolean = false

    // Optional hooks for procedural AudioTrack SFX and Android Haptics (no-op in pure unit tests)
    var onSfx: ((SfxEvent) -> Unit)? = null
    var onHaptic: ((HapticCue) -> Unit)? = null

    private var dialogueBanner: DialogueBanner? = null
    private var statusToast: String? = null
    private var statusToastTimer: Float = 0f
    private var nextProjectileId: Int = 1
    private var rngState: Int = 0x5EED1337
    private var ambientEmberTimer: Float = 0f
    private var lastMoveAxis: Float = 0f

    // Triggered narrative beats so they play once per run
    private var playedZ01Beat = false
    private var playedZ02Beat = false
    private var playedZ03Beat = false
    private var playedBossBeat = false

    // Real measured FPS telemetry
    private var fpsAccumSec: Float = 0f
    private var fpsFrameCount: Int = 0
    var measuredFps: Int = 60
        private set

    // Camera viewport width in world units (dynamically updated from canvas aspect ratio)
    var viewportWorldWidth: Float = 16.0f

    init {
        resetStage(ZoneId.Z01, keepTitle = true)
    }

    fun nextFloat(): Float {
        // Fast deterministic xorshift32 for zero-GC particle spread
        var x = rngState
        x = x xor (x shl 13)
        x = x xor (x ushr 17)
        x = x xor (x shl 5)
        rngState = x
        return ((x ushr 8) and 0xFFFFFF) / 16777216f
    }

    fun emitSfx(event: SfxEvent) {
        if (!muted) onSfx?.invoke(event)
    }

    fun emitHaptic(cue: HapticCue) {
        onHaptic?.invoke(cue)
    }

    fun resetStage(startZone: ZoneId = ZoneId.Z01, keepTitle: Boolean = false) {
        enemies.clear()
        enemies.addAll(EnemyDirector.createF01Encounters())
        projectiles.clear()
        vfxList.clear()
        particles.clear()
        dashGhosts.clear()

        val spawnX = startZone.startX
        resetPlayerAt(spawnX)
        currentZone = startZone
        cameraX = (spawnX + 3.0f).coerceIn(
            viewportWorldWidth * 0.5f,
            GameConstants.WORLD_MAX_X - viewportWorldWidth * 0.5f
        )
        cameraY = GameConstants.groundElevationAt(spawnX)
        cameraPunchX = 0f
        bossArenaLocked = false
        checkpointReached = startZone == ZoneId.Z04
        r01Collected = false
        hitstopTimer = 0f
        cameraShake = 0f
        lastMoveAxis = 0f

        playedZ01Beat = startZone.index > 0
        playedZ02Beat = startZone.index > 1
        playedZ03Beat = startZone.index > 2
        playedBossBeat = false

        // If starting directly at a later zone, mark earlier zone enemies defeated for clean flow
        for (e in enemies) {
            if (e.zone.index < startZone.index) {
                e.hp = 0
                e.displayHp = 0f
                e.behavior = EnemyBehavior.DEAD
                e.deathTimer = 10f
            }
        }

        screenMode = if (keepTitle) ScreenMode.TITLE else ScreenMode.PLAYING
        if (!keepTitle) {
            when (startZone) {
                ZoneId.Z01 -> {
                    playedZ01Beat = true
                    showDialogue("Nami", "“Você voltou. O mundo não.” — Siga para leste e encontre Mei.", 5.5f)
                }
                ZoneId.Z02 -> {
                    playedZ02Beat = true
                    showDialogue("Taro", "“A ponte caiu. A ferreira ainda está viva.”", 4.5f)
                }
                ZoneId.Z03 -> {
                    playedZ03Beat = true
                    showDialogue("Kage", "O moinho das águas... o registro da evacuação deve estar por aqui.", 4.5f)
                }
                ZoneId.Z04 -> {
                    showToast("CHECKPOINT ATIVADO — AVANCE PARA A ARENA DO SINO", 3.5f)
                }
            }
        }
    }

    fun respawnAtCheckpoint() {
        val targetZone = if (checkpointReached) ZoneId.Z04 else ZoneId.Z01
        val spawnX = if (checkpointReached) GameConstants.CHECKPOINT_X else ZoneId.Z01.startX
        projectiles.clear()
        vfxList.clear()
        particles.clear()
        dashGhosts.clear()
        resetPlayerAt(spawnX)
        bossArenaLocked = false
        playedBossBeat = false
        cameraShake = 0f
        cameraPunchX = 0f
        hitstopTimer = 0f

        // Reset Boss B01 cleanly (KAGE_03: chefes reiniciados inteiros ao morrer)
        for (e in enemies) {
            if (e.type == EnemyType.B01_ASH_GUARDIAN) {
                e.hp = e.maxHp
                e.displayHp = e.maxHp.toFloat()
                e.x = 89.5f
                e.y = GameConstants.groundElevationAt(e.x)
                e.behavior = EnemyBehavior.IDLE
                e.bossPhase = 1
                e.bossComboCounter = 0
                e.stateTimer = 0f
                e.attackCooldown = 0.6f
                e.deathTimer = 0f
                e.squashX = 1f
                e.squashY = 1f
                e.visualTiltDeg = 0f
            } else if (!checkpointReached) {
                e.hp = e.maxHp
                e.displayHp = e.maxHp.toFloat()
                e.behavior = EnemyBehavior.IDLE
                e.stateTimer = 0f
                e.deathTimer = 0f
                e.hasAlerted = false
                e.alertTimer = 0f
                e.squashX = 1f
                e.squashY = 1f
                e.visualTiltDeg = 0f
            }
        }
        currentZone = targetZone
        cameraX = (spawnX + 2.5f).coerceIn(
            viewportWorldWidth * 0.5f,
            GameConstants.WORLD_MAX_X - viewportWorldWidth * 0.5f
        )
        cameraY = GameConstants.groundElevationAt(spawnX)
        screenMode = ScreenMode.PLAYING
        showToast(if (checkpointReached) "RETORNANDO AO CHECKPOINT DO SANTUÁRIO" else "RECOMEÇANDO F01", 2.5f)
    }

    private fun resetPlayerAt(spawnX: Float) {
        player.x = spawnX
        player.y = GameConstants.groundElevationAt(spawnX)
        player.vx = 0f
        player.vy = 0f
        player.facingRight = true
        player.onGround = true
        player.action = KageAction.IDLE
        player.actionTimer = 0f
        player.animTimer = 0f
        player.hp = GameConstants.KAGE_MAX_HP
        player.displayHp = GameConstants.KAGE_MAX_HP.toFloat()
        player.energy = 35f
        player.healCharges = GameConstants.HEAL_MAX_CHARGES
        player.coyoteTimer = 0f
        player.jumpBufferTimer = 0f
        player.attackBufferTimer = 0f
        player.heavyBufferTimer = 0f
        player.dashBufferTimer = 0f
        player.parryBufferTimer = 0f
        player.powerBufferTimer = 0f
        player.dashCooldown = 0f
        player.airDashCharges = GameConstants.AIR_DASH_MAX_CHARGES
        player.parryCooldown = 0f
        player.powerCooldown = 0f
        player.invulnTimer = 0f
        player.perfectDodgeCooldown = 0f
        player.comboStep = 0
        player.airComboStep = 0
        player.comboResetTimer = 0f
        player.riposteWindowTimer = 0f
        player.comboCount = 0
        player.comboDisplayTimer = 0f
        player.maxComboReached = 0
        player.perfectParries = 0
        player.perfectDodges = 0
        player.styleScore = 0f
        player.styleDecayTimer = 0f
        player.lastStyleMoveKey = ""
        player.repeatMoveCount = 0
        player.bestStyleRank = StyleRank.NONE
        player.lastMoveName = ""
        player.lastMoveTimer = 0f
        player.outOfCombatTimer = 0f
        player.squashX = 1f
        player.squashY = 1f
        player.visualTiltDeg = 0f
        player.hitFlashTimer = 0f
        player.footstepTimer = 0f
        player.attackHitIds.clear()
        clearOneShotInputs()
    }

    fun clearOneShotInputs() {
        input.jumpPressed = false
        input.jumpReleased = false
        input.attackPressed = false
        input.heavyPressed = false
        input.dashPressed = false
        input.parryPressed = false
        input.powerPressed = false
        input.healPressed = false
        input.interactPressed = false
    }

    fun stepFrame(rawDt: Float) {
        // Always update measured FPS accurately
        fpsAccumSec += rawDt
        fpsFrameCount++
        if (fpsAccumSec >= 0.25f) {
            measuredFps = (fpsFrameCount / fpsAccumSec).toInt().coerceIn(1, 240)
            fpsAccumSec = 0f
            fpsFrameCount = 0
        }

        if (screenMode != ScreenMode.PLAYING) {
            clearOneShotInputs()
            return
        }

        val dt = rawDt.coerceIn(0.001f, 0.045f)
        worldTime += dt

        // Timers that advance even during micro-hitstop
        if (cameraShake > 0f) cameraShake = (cameraShake - dt * 1.45f).coerceAtLeast(0f)
        cameraPunchX *= (1f - (12f * dt).coerceAtMost(0.9f))
        dialogueBanner?.let {
            it.remainingSec -= dt
            if (it.remainingSec <= 0f) dialogueBanner = null
        }
        if (statusToastTimer > 0f) {
            statusToastTimer -= dt
            if (statusToastTimer <= 0f) statusToast = null
        }

        if (hitstopTimer > 0f) {
            // Buffer inputs even during hitstop frames so rapid chains never drop!
            captureInputBuffers(dt)
            hitstopTimer = (hitstopTimer - dt).coerceAtLeast(0f)
            updateVfx(dt * 0.35f)
            updateParticles(dt * 0.28f)
            clearOneShotInputs()
            return
        }

        updatePlayer(dt)
        EnemyDirector.updateEnemies(dt, this, viewportWorldWidth * 0.5f)
        updateProjectiles(dt)
        updateVfx(dt)
        updateParticles(dt)
        updateDashGhosts(dt)
        updateAmbientZoneParticles(dt)
        updateZonesAndStory(dt)
        updateCamera(dt)

        clearOneShotInputs()
    }

    private fun captureInputBuffers(dt: Float) {
        val p = player
        if (input.jumpPressed) p.jumpBufferTimer = GameConstants.JUMP_BUFFER_SEC
        else if (p.jumpBufferTimer > 0f) p.jumpBufferTimer = (p.jumpBufferTimer - dt).coerceAtLeast(0f)

        if (input.attackPressed) p.attackBufferTimer = GameConstants.INPUT_BUFFER_SEC
        else if (p.attackBufferTimer > 0f) p.attackBufferTimer = (p.attackBufferTimer - dt).coerceAtLeast(0f)

        if (input.heavyPressed) p.heavyBufferTimer = GameConstants.INPUT_BUFFER_SEC
        else if (p.heavyBufferTimer > 0f) p.heavyBufferTimer = (p.heavyBufferTimer - dt).coerceAtLeast(0f)

        if (input.dashPressed) p.dashBufferTimer = GameConstants.INPUT_BUFFER_SEC
        else if (p.dashBufferTimer > 0f) p.dashBufferTimer = (p.dashBufferTimer - dt).coerceAtLeast(0f)

        if (input.parryPressed) p.parryBufferTimer = GameConstants.INPUT_BUFFER_SEC
        else if (p.parryBufferTimer > 0f) p.parryBufferTimer = (p.parryBufferTimer - dt).coerceAtLeast(0f)

        if (input.powerPressed) p.powerBufferTimer = GameConstants.INPUT_BUFFER_SEC
        else if (p.powerBufferTimer > 0f) p.powerBufferTimer = (p.powerBufferTimer - dt).coerceAtLeast(0f)
    }

    fun addStylePoints(moveKey: String, basePoints: Float) {
        val p = player
        val mult = if (moveKey == p.lastStyleMoveKey) {
            p.repeatMoveCount++
            when (p.repeatMoveCount) {
                1 -> 0.55f
                2 -> 0.25f
                else -> 0.10f
            }
        } else {
            p.lastStyleMoveKey = moveKey
            p.repeatMoveCount = 0
            1.15f // Variety bonus!
        }
        p.styleScore = (p.styleScore + basePoints * mult).coerceIn(0f, GameConstants.STYLE_MAX_SCORE)
        p.styleDecayTimer = GameConstants.STYLE_DECAY_DELAY
        val rank = StyleRank.fromScore(p.styleScore)
        if (rank.ordinal > p.bestStyleRank.ordinal) {
            p.bestStyleRank = rank
        }
    }

    fun registerComboHit(moveKey: String, stylePoints: Float, energyGain: Float) {
        val p = player
        p.comboCount++
        if (p.comboCount > p.maxComboReached) {
            p.maxComboReached = p.comboCount
        }
        p.comboDisplayTimer = 2.9f
        p.outOfCombatTimer = 0f
        addStylePoints(moveKey, stylePoints)
        val styleRank = StyleRank.fromScore(p.styleScore)
        val styleEnergyBonus = when (styleRank) {
            StyleRank.S -> 1.35f
            StyleRank.A -> 1.20f
            StyleRank.B -> 1.10f
            else -> 1.0f
        }
        p.energy = (p.energy + energyGain * styleEnergyBonus).coerceAtMost(GameConstants.KAGE_MAX_ENERGY)
        // Landing an aerial hit refreshes Air Dash for expressive air juggles!
        if (!p.onGround) {
            p.airDashCharges = GameConstants.AIR_DASH_MAX_CHARGES
        }
    }

    private fun updatePlayer(dt: Float) {
        val p = player
        p.animTimer += dt
        p.outOfCombatTimer += dt

        // Smooth delayed damage bar
        if (p.displayHp > p.hp) {
            p.displayHp = (p.displayHp - 42f * dt).coerceAtLeast(p.hp.toFloat())
        } else {
            p.displayHp = p.hp.toFloat()
        }

        // Spring procedural squash & stretch back to (1, 1)
        val springRate = (14f * dt).coerceIn(0f, 1f)
        p.squashX += (1f - p.squashX) * springRate
        p.squashY += (1f - p.squashY) * springRate

        // Cooldowns & buffers
        if (p.dashCooldown > 0f) p.dashCooldown = (p.dashCooldown - dt).coerceAtLeast(0f)
        if (p.parryCooldown > 0f) p.parryCooldown = (p.parryCooldown - dt).coerceAtLeast(0f)
        if (p.powerCooldown > 0f) p.powerCooldown = (p.powerCooldown - dt).coerceAtLeast(0f)
        if (p.invulnTimer > 0f) p.invulnTimer = (p.invulnTimer - dt).coerceAtLeast(0f)
        if (p.hitFlashTimer > 0f) p.hitFlashTimer = (p.hitFlashTimer - dt).coerceAtLeast(0f)
        if (p.perfectDodgeCooldown > 0f) p.perfectDodgeCooldown = (p.perfectDodgeCooldown - dt).coerceAtLeast(0f)
        if (p.comboResetTimer > 0f) {
            p.comboResetTimer -= dt
            if (p.comboResetTimer <= 0f) p.comboStep = 0
        }
        if (p.comboDisplayTimer > 0f) {
            p.comboDisplayTimer -= dt
            if (p.comboDisplayTimer <= 0f) p.comboCount = 0
        }
        if (p.riposteWindowTimer > 0f) {
            p.riposteWindowTimer = (p.riposteWindowTimer - dt).coerceAtLeast(0f)
        }
        if (p.lastMoveTimer > 0f) {
            p.lastMoveTimer -= dt
            if (p.lastMoveTimer <= 0f) p.lastMoveName = ""
        }

        // Style meter gradual decay after combat pause
        if (p.styleDecayTimer > 0f) {
            p.styleDecayTimer -= dt
        } else if (p.styleScore > 0f) {
            p.styleScore = (p.styleScore - GameConstants.STYLE_DECAY_RATE * dt).coerceAtLeast(0f)
        }

        // Passive energy regen out of combat up to 25 (KAGE_01 Section 6)
        if (p.outOfCombatTimer > 2.5f && p.energy < GameConstants.ENERGY_PASSIVE_CAP) {
            p.energy = (p.energy + GameConstants.ENERGY_PASSIVE_RATE * dt).coerceAtMost(GameConstants.ENERGY_PASSIVE_CAP)
        }

        // Subtle thunder crackle particles around Kage when charged at high energy or S-rank
        if ((p.energy >= 65f || StyleRank.fromScore(p.styleScore) >= StyleRank.A) && nextFloat() < dt * 7f) {
            spawnParticle(
                kind = ParticleKind.ELECTRIC_ARC,
                x = p.x + (nextFloat() - 0.5f) * 0.7f,
                y = p.y + 0.4f + nextFloat() * 1.1f,
                vx = (nextFloat() - 0.5f) * 1.6f,
                vy = 0.8f + nextFloat() * 1.4f,
                life = 0.24f,
                size = 0.06f,
                gravity = 0f,
                colorArgb = 0xFF5DE7FFL
            )
        }

        captureInputBuffers(dt)

        if (p.onGround) {
            p.coyoteTimer = GameConstants.COYOTE_TIME_SEC
            p.airDashCharges = GameConstants.AIR_DASH_MAX_CHARGES
        } else if (p.coyoteTimer > 0f) {
            p.coyoteTimer = (p.coyoteTimer - dt).coerceAtLeast(0f)
        }

        // Interact with R01 collectible
        if (input.interactPressed && !r01Collected && abs(p.x - GameConstants.R01_WORLD_X) < 1.9f) {
            r01Collected = true
            emitSfx(SfxEvent.R01_COLLECT)
            spawnBurst(
                kind = ParticleKind.HEAL_PETAL,
                x = GameConstants.R01_WORLD_X,
                y = GameConstants.groundElevationAt(GameConstants.R01_WORLD_X) + 0.9f,
                count = 14,
                speedMin = 1.4f,
                speedMax = 4.2f,
                colorArgb = 0xFFEDB965L,
                gravity = -1.5f
            )
            showDialogue("Registro R01", "“Evacuamos a margem. O sino é o último aviso.”", 6.0f)
            showToast("REGISTRO R01 COLETADO", 2.8f)
        }

        // Dead state
        if (p.action == KageAction.DEAD) {
            p.actionTimer -= dt
            p.visualTiltDeg += (if (p.facingRight) -24f else 24f - p.visualTiltDeg) * (6f * dt).coerceAtMost(1f)
            if (p.actionTimer <= 0f) {
                screenMode = ScreenMode.DEFEAT
            }
            return
        }

        val moveAxis = (if (input.moveRight) 1f else 0f) - (if (input.moveLeft) 1f else 0f)

        // Cancelable checks: Dash & Parry can cancel attack recovery (KAGE_01 Section 6)
        val canCancelIntoDefense = p.action != KageAction.HURT && p.action != KageAction.DASH && p.action != KageAction.PARRY_DEFLECT

        val canDashNow = p.dashCooldown <= 0f && canCancelIntoDefense && (p.onGround || p.airDashCharges > 0)
        if (p.dashBufferTimer > 0f && canDashNow) {
            p.dashBufferTimer = 0f
            if (!p.onGround) p.airDashCharges--
            if (moveAxis != 0f) p.facingRight = moveAxis > 0f
            p.action = KageAction.DASH
            p.actionTimer = GameConstants.DASH_DURATION
            p.dashCooldown = GameConstants.DASH_COOLDOWN
            p.invulnTimer = GameConstants.DASH_INVULN
            p.vy = 0f
            p.vx = (if (p.facingRight) 1f else -1f) * GameConstants.DASH_SPEED
            p.squashX = 1.24f
            p.squashY = 0.84f
            emitSfx(SfxEvent.DASH)
            dashGhosts.add(DashGhost(p.x, p.y, p.facingRight, KageAction.DASH, 0f, 0.24f, 0xFF5DE7FFL))
            spawnBurst(
                kind = ParticleKind.DUST_PUFF,
                x = p.x,
                y = p.y + 0.12f,
                count = 7,
                speedMin = 1.0f,
                speedMax = 3.2f,
                colorArgb = 0xFF8CA8C8L,
                gravity = 4f
            )
            return
        }

        if (p.parryBufferTimer > 0f && p.parryCooldown <= 0f && canCancelIntoDefense) {
            p.parryBufferTimer = 0f
            if (moveAxis != 0f) p.facingRight = moveAxis > 0f
            p.action = KageAction.PARRY_GUARD
            p.actionTimer = GameConstants.PARRY_HOLD_MAX
            p.parryCooldown = GameConstants.PARRY_COOLDOWN
            p.vx *= 0.25f
            p.squashX = 0.92f
            p.squashY = 1.06f
            return
        }

        val isFreeToAct = p.action == KageAction.IDLE || p.action == KageAction.RUN ||
            p.action == KageAction.JUMP_RISE || p.action == KageAction.JUMP_APEX ||
            p.action == KageAction.JUMP_FALL || p.action == KageAction.LAND

        // Heal action
        if (input.healPressed && isFreeToAct && p.onGround && p.healCharges > 0 && p.hp < p.maxHp) {
            p.action = KageAction.HEAL
            p.actionTimer = GameConstants.HEAL_DURATION
            p.vx = 0f
            p.healCharges--
            p.hp = (p.hp + GameConstants.HEAL_AMOUNT).coerceAtMost(p.maxHp)
            p.squashX = 0.90f
            p.squashY = 1.12f
            emitSfx(SfxEvent.HEAL)
            spawnVfx(VfxKind.HEAL_PULSE, p.x, p.y + 0.9f, p.facingRight, 0.55f, colorArgb = 0xFF5DE7FFL)
            spawnVfx(VfxKind.FLOAT_TEXT, p.x, p.y + 2.0f, true, 0.75f, text = "+${GameConstants.HEAL_AMOUNT} HP", colorArgb = 0xFF5AE0A8L)
            spawnBurst(
                kind = ParticleKind.HEAL_PETAL,
                x = p.x,
                y = p.y + 0.8f,
                count = 16,
                speedMin = 1.0f,
                speedMax = 3.5f,
                colorArgb = 0xFF5AE0A8L,
                gravity = -3.2f
            )
            return
        }

        // Power P01: Corte Relâmpago (buffered!)
        if (p.powerBufferTimer > 0f && (isFreeToAct || SwordCombatController.isAnySwordAttack(p.action)) && p.powerCooldown <= 0f && p.energy >= GameConstants.P01_ENERGY_COST) {
            p.powerBufferTimer = 0f
            if (moveAxis != 0f) p.facingRight = moveAxis > 0f
            p.energy -= GameConstants.P01_ENERGY_COST
            p.powerCooldown = GameConstants.P01_COOLDOWN
            p.action = KageAction.POWER_SLASH
            p.actionTimer = GameConstants.P01_DURATION
            p.animTimer = 0f
            p.vx = (if (p.facingRight) 1f else -1f) * 3.4f
            p.squashX = 1.18f
            p.squashY = 0.90f
            p.lastMoveName = "CORTE RELÂMPAGO"
            p.lastMoveTimer = 1.35f
            p.outOfCombatTimer = 0f
            val dir = if (p.facingRight) 1f else -1f
            emitSfx(SfxEvent.POWER_LIGHTNING)
            emitHaptic(HapticCue.HEAVY_IMPACT)
            addCameraShake(0.14f)
            cameraPunchX = dir * 0.30f
            spawnProjectile(
                kind = ProjectileKind.KAGE_LIGHTNING_WAVE,
                x = p.x + dir * 1.05f,
                y = p.y + 0.95f,
                vx = dir * GameConstants.P01_PROJECTILE_SPEED,
                damage = GameConstants.P01_DAMAGE,
                fromPlayer = true,
                life = 0.54f,
                radius = 0.88f
            )
            spawnVfx(VfxKind.ELECTRIC_SPARK, p.x + dir * 1.1f, p.y + 1.0f, p.facingRight, 0.28f, colorArgb = 0xFF5DE7FFL)
            spawnBurst(
                kind = ParticleKind.SPARK,
                x = p.x + dir * 1.1f,
                y = p.y + 1.0f,
                count = 12,
                speedMin = 3.0f,
                speedMax = 8.5f,
                colorArgb = 0xFF5DE7FFL,
                dirBiasX = dir * 4f,
                gravity = 8f
            )
            return
        }

        // Expanded Katana Combo & Technique Dispatcher
        SwordCombatController.tryStartSwordMove(this, moveAxis)

        // Variable jump height cut when player releases jump early while ascending
        if (input.jumpReleased && p.vy > 4.2f && !p.onGround && p.action != KageAction.LAUNCHER) {
            p.vy *= GameConstants.JUMP_CUT_MULT
        }

        // Execute current state physics
        when {
            p.action == KageAction.DASH -> {
                p.actionTimer -= dt
                val dir = if (p.facingRight) 1f else -1f
                p.vx = dir * GameConstants.DASH_SPEED
                p.vy = 0f
                p.visualTiltDeg = dir * 11f
                if ((p.actionTimer * 60f).toInt() % 3 == 0) {
                    dashGhosts.add(DashGhost(p.x, p.y, p.facingRight, KageAction.DASH, 0f, 0.20f, 0xFF5DE7FFL))
                }
                if (p.actionTimer <= 0f) {
                    p.action = if (p.onGround) KageAction.IDLE else KageAction.JUMP_FALL
                    p.vx *= 0.42f
                }
            }
            p.action == KageAction.PARRY_GUARD -> {
                p.actionTimer -= dt
                p.vx *= (1f - (12f * dt).coerceAtMost(0.9f))
                p.visualTiltDeg *= (1f - (12f * dt).coerceAtMost(0.9f))
                if (p.actionTimer <= 0f && !input.parryHeld) {
                    p.action = KageAction.IDLE
                } else if (!input.parryHeld && p.actionTimer < GameConstants.PARRY_HOLD_MAX - GameConstants.PARRY_WINDOW - 0.08f) {
                    p.action = KageAction.IDLE
                }
            }
            p.action == KageAction.PARRY_DEFLECT -> {
                p.actionTimer -= dt
                p.vx *= (1f - (10f * dt).coerceAtMost(0.9f))
                p.visualTiltDeg *= (1f - (10f * dt).coerceAtMost(0.9f))
                if (p.actionTimer <= 0f) p.action = KageAction.IDLE
            }
            p.action == KageAction.HEAL || p.action == KageAction.POWER_SLASH -> {
                p.actionTimer -= dt
                p.vx *= (1f - (10f * dt).coerceAtMost(0.9f))
                p.visualTiltDeg *= (1f - (10f * dt).coerceAtMost(0.9f))
                if (p.actionTimer <= 0f) p.action = if (p.onGround) KageAction.IDLE else KageAction.JUMP_FALL
            }
            p.action == KageAction.HURT -> {
                p.actionTimer -= dt
                p.vx *= (1f - (8f * dt).coerceAtMost(0.9f))
                val knockTilt = if (p.vx >= 0f) 14f else -14f
                p.visualTiltDeg += (knockTilt - p.visualTiltDeg) * (15f * dt).coerceAtMost(1f)
                if (p.actionTimer <= 0f) p.action = if (p.onGround) KageAction.IDLE else KageAction.JUMP_FALL
            }
            SwordCombatController.isAnySwordAttack(p.action) -> {
                SwordCombatController.updateActiveSwordAction(this, dt)
            }
            else -> {
                // Standard locomotion (0.12s ramp to 7.5 u/s)
                val targetVx = moveAxis * GameConstants.RUN_SPEED
                val accel = GameConstants.RUN_SPEED / GameConstants.ACCEL_TIME
                // Turnaround spray when reversing direction quickly on wet road!
                if (p.onGround && moveAxis != 0f && lastMoveAxis != 0f && moveAxis != lastMoveAxis && abs(p.vx) > 4.2f) {
                    spawnBurst(
                        kind = ParticleKind.WATER_SPLASH,
                        x = p.x,
                        y = p.y + 0.06f,
                        count = 6,
                        speedMin = 1.2f,
                        speedMax = 3.4f,
                        colorArgb = 0xFF9AC8E8L,
                        dirBiasX = -moveAxis * 2.2f,
                        gravity = 14f
                    )
                }
                lastMoveAxis = moveAxis

                p.vx = moveTowards(p.vx, targetVx, accel * dt)
                if (moveAxis != 0f) p.facingRight = moveAxis > 0f

                // Smooth velocity-driven forward lean when running!
                val targetTilt = (p.vx / GameConstants.RUN_SPEED) * 6.5f
                p.visualTiltDeg += (targetTilt - p.visualTiltDeg) * (12f * dt).coerceAtMost(1f)

                // Jump with coyote time & jump buffer
                if (p.jumpBufferTimer > 0f && p.coyoteTimer > 0f) {
                    p.vy = GameConstants.JUMP_VELOCITY
                    p.onGround = false
                    p.coyoteTimer = 0f
                    p.jumpBufferTimer = 0f
                    p.airComboStep = 0
                    p.action = KageAction.JUMP_RISE
                    p.animTimer = 0f
                    p.squashX = 0.86f
                    p.squashY = 1.18f
                    emitSfx(SfxEvent.JUMP)
                    spawnBurst(
                        kind = ParticleKind.DUST_PUFF,
                        x = p.x,
                        y = p.y + 0.05f,
                        count = 6,
                        speedMin = 0.8f,
                        speedMax = 2.6f,
                        colorArgb = 0xFF8AA2BCL,
                        gravity = 6f
                    )
                }

                if (p.onGround) {
                    if (p.action == KageAction.LAND) {
                        p.actionTimer -= dt
                        if (p.actionTimer <= 0f || abs(moveAxis) > 0.1f) {
                            p.action = if (abs(p.vx) > 0.6f) KageAction.RUN else KageAction.IDLE
                        }
                    } else {
                        p.action = if (abs(p.vx) > 0.6f) KageAction.RUN else KageAction.IDLE
                    }

                    // Wet-road footstep splashes synced to Kage's running stride!
                    if (p.action == KageAction.RUN && abs(p.vx) > 3.0f) {
                        p.footstepTimer -= dt
                        if (p.footstepTimer <= 0f) {
                            p.footstepTimer = 0.23f
                            val dir = if (p.vx >= 0f) 1f else -1f
                            spawnBurst(
                                kind = ParticleKind.WATER_SPLASH,
                                x = p.x - dir * 0.25f,
                                y = p.y + 0.04f,
                                count = 3,
                                speedMin = 0.8f,
                                speedMax = 2.1f,
                                colorArgb = 0xFF8ABAE0L,
                                dirBiasX = -dir * 1.4f,
                                gravity = 14f
                            )
                        }
                    } else {
                        p.footstepTimer = 0.06f
                    }
                } else {
                    p.action = when {
                        p.vy > 2.4f -> KageAction.JUMP_RISE
                        p.vy > -2.4f -> KageAction.JUMP_APEX
                        else -> KageAction.JUMP_FALL
                    }
                }
            }
        }

        // Integrate horizontal & vertical physics with L04 ground contour
        val minX = if (bossArenaLocked) GameConstants.BOSS_ARENA_MIN_X else GameConstants.WORLD_MIN_X
        val maxX = if (bossArenaLocked) GameConstants.BOSS_ARENA_MAX_X else GameConstants.WORLD_MAX_X
        p.x = (p.x + p.vx * dt).coerceIn(minX, maxX)

        val suspendGravity = p.action == KageAction.DASH || p.action == KageAction.DASH_STRIKE
        if (!suspendGravity) {
            val gravMult = if (SwordCombatController.isAirAttack(p.action)) 0.35f else 1.0f
            p.vy -= GameConstants.GRAVITY * gravMult * dt
        }
        p.y += p.vy * dt

        val groundY = GameConstants.groundElevationAt(p.x)
        if (p.y <= groundY) {
            val wasPlunging = p.action == KageAction.PLUNGE_FALL
            val impactVy = abs(p.vy)
            val wasAirborne = !p.onGround && p.vy < -4.2f
            p.y = groundY
            p.vy = 0f
            p.onGround = true
            p.airComboStep = 0
            p.airDashCharges = GameConstants.AIR_DASH_MAX_CHARGES
            if (wasPlunging) {
                SwordCombatController.triggerPlungeGroundImpact(this)
            } else if (wasAirborne) {
                val squashAmt = (impactVy / 22f).coerceIn(0.08f, 0.24f)
                p.squashX = 1f + squashAmt
                p.squashY = 1f - squashAmt * 0.85f
                emitSfx(SfxEvent.LAND)
                spawnBurst(
                    kind = ParticleKind.WATER_SPLASH,
                    x = p.x,
                    y = p.y + 0.05f,
                    count = 7,
                    speedMin = 1.0f,
                    speedMax = 3.0f,
                    colorArgb = 0xFF9AC8E8L,
                    gravity = 13f
                )
                if (isFreeToAct) {
                    p.action = KageAction.LAND
                    p.actionTimer = 0.09f
                }
            }
        } else {
            // Smooth slope hugging when running down slopes (step threshold 0.25u from KAGE_03)
            if (p.onGround && p.vy <= 0f && (p.y - groundY) <= 0.30f) {
                p.y = groundY
            } else {
                p.onGround = false
            }
        }
    }

    fun damageEnemy(e: EnemyEntity, damage: Int, knockDir: Float, isHeavy: Boolean) {
        if (e.behavior == EnemyBehavior.DEAD) return
        e.hp = (e.hp - damage).coerceAtLeast(0)
        e.hitFlashTimer = 0.15f
        // Procedural hit reaction squash & directional recoil tilt
        e.squashX = if (isHeavy) 0.78f else 0.88f
        e.squashY = if (isHeavy) 1.20f else 1.10f
        e.visualTiltDeg = knockDir * if (isHeavy) 16f else 10f

        val isBoss = e.type == EnemyType.B01_ASH_GUARDIAN
        val hitY = e.y + if (isBoss) 1.45f else 1.05f
        val sparkColor = if (isHeavy) 0xFF5DE7FFL else 0xFFEDB965L
        spawnVfx(VfxKind.HIT_BLOOM, e.x, hitY, knockDir > 0f, 0.24f, colorArgb = sparkColor)
        spawnVfx(
            VfxKind.FLOAT_TEXT,
            e.x + (nextFloat() - 0.5f) * 0.45f,
            hitY + 0.7f,
            true,
            0.70f,
            text = if (isBoss && e.behavior == EnemyBehavior.STAGGER) "-$damage!" else "-$damage",
            colorArgb = if (isHeavy) 0xFF5DE7FFL else 0xFFEDF2FAL
        )
        spawnBurst(
            kind = ParticleKind.SPARK,
            x = e.x,
            y = hitY,
            count = if (isHeavy) 14 else 8,
            speedMin = 2.6f,
            speedMax = if (isHeavy) 9.5f else 6.2f,
            colorArgb = sparkColor,
            dirBiasX = knockDir * 4.5f,
            gravity = 12f
        )
        emitSfx(if (isHeavy) SfxEvent.HIT_HEAVY else SfxEvent.HIT_LIGHT)
        emitHaptic(if (isHeavy) HapticCue.HEAVY_IMPACT else HapticCue.LIGHT_IMPACT)
        cameraPunchX = knockDir * if (isHeavy) 0.22f else 0.09f

        if (e.hp <= 0) {
            e.behavior = EnemyBehavior.DEAD
            e.deathTimer = 0f
            e.vx = knockDir * if (isBoss) 0f else 3.2f
            emitSfx(SfxEvent.ENEMY_DEATH)
            spawnBurst(
                kind = ParticleKind.ASH_EMBER,
                x = e.x,
                y = hitY,
                count = if (isBoss) 32 else 18,
                speedMin = 1.5f,
                speedMax = if (isBoss) 7.5f else 4.8f,
                colorArgb = if (isBoss) 0xFF915CD6L else 0xFFEDB965L,
                gravity = -2.2f
            )
            if (isBoss) {
                bossArenaLocked = false
                hitstopTimer = 0.14f
                addCameraShake(0.38f)
                emitHaptic(HapticCue.BOSS_SLAM)
                spawnVfx(VfxKind.SHOCK_RING, e.x, e.y + 1.2f, true, 0.70f, colorArgb = 0xFF5DE7FFL)
                screenMode = ScreenMode.VICTORY
            }
            return
        }

        // Regular enemies get interrupted into hitstun; Boss only flinches if already staggered
        if (!isBoss) {
            e.behavior = EnemyBehavior.HURT
            e.stateTimer = if (isHeavy) 0.34f else 0.22f
            e.vx = knockDir * if (isHeavy) 5.5f else 3.2f
        }
    }

    fun applyDamageToPlayer(
        damage: Int,
        attacker: EnemyEntity?,
        knockDir: Float,
        parryable: Boolean
    ): Boolean {
        val p = player
        if (p.action == KageAction.DEAD) return false

        // Perfect Dodge (Esquiva Perfeita): dashing cleanly through an active threat during i-frames!
        if (p.invulnTimer > 0f) {
            if ((p.action == KageAction.DASH || p.action == KageAction.DASH_STRIKE) && p.perfectDodgeCooldown <= 0f) {
                p.perfectDodgeCooldown = 0.45f
                p.perfectDodges++
                p.energy = (p.energy + GameConstants.PERFECT_DODGE_ENERGY_GAIN).coerceAtMost(GameConstants.KAGE_MAX_ENERGY)
                p.outOfCombatTimer = 0f
                p.riposteWindowTimer = p.riposteWindowTimer.coerceAtLeast(0.36f)
                addStylePoints("PERFECT_DODGE", 16f)
                hitstopTimer = GameConstants.PERFECT_DODGE_HITSTOP
                addCameraShake(0.12f)
                emitSfx(SfxEvent.PERFECT_DODGE)
                emitHaptic(HapticCue.LIGHT_IMPACT)
                spawnVfx(VfxKind.DODGE_FLASH, p.x, p.y + 0.95f, p.facingRight, 0.34f, colorArgb = 0xFF5DE7FFL)
                spawnVfx(VfxKind.FLOAT_TEXT, p.x, p.y + 2.15f, true, 0.85f, text = "ESQUIVA PERFEITA!", colorArgb = 0xFF5DE7FFL)
                spawnBurst(
                    kind = ParticleKind.ELECTRIC_ARC,
                    x = p.x,
                    y = p.y + 0.95f,
                    count = 12,
                    speedMin = 2.0f,
                    speedMax = 6.5f,
                    colorArgb = 0xFF5DE7FFL,
                    gravity = 2f
                )
            }
            return false
        }

        // Check Perfect Parry (within first 150ms of PARRY_GUARD!)
        if (p.action == KageAction.PARRY_GUARD) {
            val elapsed = GameConstants.PARRY_HOLD_MAX - p.actionTimer
            if (parryable && elapsed <= GameConstants.PARRY_WINDOW) {
                // PERFECT PARRY! Opens Counter-Riposte window
                p.action = KageAction.PARRY_DEFLECT
                p.actionTimer = 0.24f
                p.invulnTimer = 0.36f
                p.riposteWindowTimer = GameConstants.RIPOSTE_WINDOW
                p.energy = (p.energy + GameConstants.PARRY_ENERGY_GAIN).coerceAtMost(GameConstants.KAGE_MAX_ENERGY)
                p.outOfCombatTimer = 0f
                p.perfectParries++
                p.squashX = 1.16f
                p.squashY = 0.92f
                addStylePoints("PERFECT_PARRY", 22f)
                hitstopTimer = GameConstants.HITSTOP_PARRY
                addCameraShake(0.22f)
                cameraPunchX = -knockDir * 0.26f
                emitSfx(SfxEvent.PARRY_PERFECT)
                emitHaptic(HapticCue.PARRY_PERFECT)

                val sparkX = p.x + (if (p.facingRight) 0.7f else -0.7f)
                spawnVfx(VfxKind.PARRY_RING, sparkX, p.y + 1.05f, p.facingRight, 0.38f, colorArgb = 0xFF5DE7FFL)
                spawnVfx(VfxKind.FLOAT_TEXT, p.x, p.y + 2.25f, true, 0.90f, text = "APARO PERFEITO!", colorArgb = 0xFF5DE7FFL)
                spawnBurst(
                    kind = ParticleKind.BLOOM_SHARD,
                    x = sparkX,
                    y = p.y + 1.05f,
                    count = 18,
                    speedMin = 3.5f,
                    speedMax = 10.5f,
                    colorArgb = 0xFF5DE7FFL,
                    gravity = 9f
                )

                if (attacker != null && attacker.behavior != EnemyBehavior.DEAD) {
                    attacker.behavior = EnemyBehavior.STAGGER
                    attacker.stateTimer = if (attacker.type == EnemyType.B01_ASH_GUARDIAN) 1.45f else 1.25f
                    attacker.vx = -knockDir * 3.8f
                    attacker.squashX = 0.82f
                    attacker.squashY = 1.15f
                    attacker.visualTiltDeg = -knockDir * 15f
                }
                return true // Signals reflected/parried!
            } else {
                // Standard Guard Block (70% damage reduction)
                val reduced = (damage * GameConstants.GUARD_DAMAGE_MULT).toInt().coerceAtLeast(1)
                p.hp = (p.hp - reduced).coerceAtLeast(1)
                p.vx = knockDir * 3.0f
                p.invulnTimer = 0.25f
                p.outOfCombatTimer = 0f
                p.squashX = 0.88f
                p.squashY = 1.08f
                emitSfx(SfxEvent.GUARD_BLOCK)
                emitHaptic(HapticCue.LIGHT_IMPACT)
                spawnBurst(
                    kind = ParticleKind.SPARK,
                    x = p.x + (if (p.facingRight) 0.5f else -0.5f),
                    y = p.y + 1.0f,
                    count = 8,
                    speedMin = 2.0f,
                    speedMax = 5.5f,
                    colorArgb = 0xFFEDB965L,
                    gravity = 11f
                )
                spawnVfx(VfxKind.FLOAT_TEXT, p.x, p.y + 2.0f, true, 0.65f, text = "BLOQUEIO -$reduced", colorArgb = 0xFFEDB965L)
                return false
            }
        }

        // Unblocked hit
        p.hp = (p.hp - damage).coerceAtLeast(0)
        p.invulnTimer = GameConstants.KAGE_HURT_INVULN
        p.hitFlashTimer = 0.18f
        p.outOfCombatTimer = 0f
        p.comboCount = 0
        p.styleScore = (p.styleScore * 0.55f).coerceAtLeast(0f)
        p.squashX = 0.80f
        p.squashY = 1.18f
        p.visualTiltDeg = knockDir * 16f
        addCameraShake(0.24f)
        cameraPunchX = knockDir * 0.24f
        emitSfx(SfxEvent.PLAYER_HURT)
        emitHaptic(HapticCue.PLAYER_HURT)
        spawnVfx(VfxKind.HIT_BLOOM, p.x, p.y + 1.0f, knockDir > 0f, 0.26f, colorArgb = 0xFFE05A5AL)
        spawnVfx(VfxKind.FLOAT_TEXT, p.x, p.y + 2.0f, true, 0.72f, text = "-$damage", colorArgb = 0xFFE05A5AL)
        spawnBurst(
            kind = ParticleKind.SPARK,
            x = p.x,
            y = p.y + 1.0f,
            count = 10,
            speedMin = 2.2f,
            speedMax = 6.5f,
            colorArgb = 0xFFE05A5AL,
            dirBiasX = knockDir * 3.5f,
            gravity = 12f
        )

        if (p.hp <= 0) {
            p.action = KageAction.DEAD
            p.actionTimer = 0.95f
            p.vx = knockDir * 2.5f
        } else {
            p.action = KageAction.HURT
            p.actionTimer = 0.24f
            p.vx = knockDir * 4.5f
        }
        return false
    }

    fun triggerBossPhase2Effects(boss: EnemyEntity) {
        addCameraShake(0.38f)
        hitstopTimer = 0.08f
        boss.squashX = 1.18f
        boss.squashY = 0.86f
        emitSfx(SfxEvent.BOSS_PHASE2)
        emitHaptic(HapticCue.BOSS_SLAM)
        spawnVfx(VfxKind.SHOCK_RING, boss.x, boss.y + 1.2f, true, 0.65f, colorArgb = 0xFF915CD6L)
        spawnBurst(
            kind = ParticleKind.ASH_EMBER,
            x = boss.x,
            y = boss.y + 1.4f,
            count = 28,
            speedMin = 2.5f,
            speedMax = 8.5f,
            colorArgb = 0xFF915CD6L,
            gravity = -2.5f
        )
        showDialogue("Guardião de Cinzas", "O sino racha em brasas — ETAPA II: cuidado com as linhas de cinzas!", 4.5f)
    }

    fun spawnProjectile(
        kind: ProjectileKind,
        x: Float,
        y: Float,
        vx: Float,
        damage: Int,
        fromPlayer: Boolean,
        life: Float,
        radius: Float
    ) {
        projectiles.add(
            ProjectileEntity(
                id = nextProjectileId++,
                kind = kind,
                x = x,
                y = y,
                vx = vx,
                damage = damage,
                fromPlayer = fromPlayer,
                life = life,
                maxLife = life,
                radius = radius
            )
        )
    }

    private fun updateProjectiles(dt: Float) {
        val iter = projectiles.iterator()
        while (iter.hasNext()) {
            val proj = iter.next()
            proj.life -= dt
            if (proj.life <= 0f || !proj.active) {
                iter.remove()
                continue
            }

            proj.x += proj.vx * dt
            if (proj.kind == ProjectileKind.B01_SHOCKWAVE) {
                proj.y = GameConstants.groundElevationAt(proj.x) + 0.32f
                if (nextFloat() < dt * 22f) {
                    spawnParticle(
                        kind = ParticleKind.RUBBLE,
                        x = proj.x,
                        y = proj.y - 0.1f,
                        vx = -proj.vx * 0.15f + (nextFloat() - 0.5f) * 1.8f,
                        vy = 2.0f + nextFloat() * 3.0f,
                        life = 0.36f,
                        size = 0.08f,
                        gravity = 18f,
                        colorArgb = 0xFFEDB965L
                    )
                }
            }

            if (proj.kind == ProjectileKind.KAGE_LIGHTNING_WAVE && nextFloat() < dt * 30f) {
                spawnParticle(
                    kind = ParticleKind.ELECTRIC_ARC,
                    x = proj.x + (nextFloat() - 0.5f) * 0.4f,
                    y = proj.y + (nextFloat() - 0.5f) * 0.6f,
                    vx = -proj.vx * 0.12f,
                    vy = (nextFloat() - 0.5f) * 2.5f,
                    life = 0.20f,
                    size = 0.07f,
                    gravity = 0f,
                    colorArgb = 0xFF5DE7FFL
                )
            }

            if (proj.kind == ProjectileKind.B01_ASH_PILLAR) {
                // First 0.72s is ground telegraph; then erupts!
                val elapsed = proj.maxLife - proj.life
                if (elapsed in 0.72f..1.18f) {
                    if (nextFloat() < dt * 24f) {
                        spawnParticle(
                            kind = ParticleKind.ASH_EMBER,
                            x = proj.x + (nextFloat() - 0.5f) * 0.8f,
                            y = proj.y + nextFloat() * 2.2f,
                            vx = (nextFloat() - 0.5f) * 1.5f,
                            vy = 3.0f + nextFloat() * 3.5f,
                            life = 0.42f,
                            size = 0.08f,
                            gravity = -1.5f,
                            colorArgb = 0xFF915CD6L
                        )
                    }
                    if (!proj.triggered && abs(player.x - proj.x) <= proj.radius && abs(player.y - proj.y) <= 2.4f) {
                        proj.triggered = true
                        applyDamageToPlayer(proj.damage, null, if (player.x >= proj.x) 1f else -1f, parryable = false)
                    }
                }
                continue
            }

            if (proj.fromPlayer) {
                for (e in enemies) {
                    if (e.behavior == EnemyBehavior.DEAD || proj.hitIds.contains(e.id)) continue
                    val eh = if (e.type == EnemyType.B01_ASH_GUARDIAN) 2.7f else 1.75f
                    val ew = if (e.type == EnemyType.B01_ASH_GUARDIAN) 1.2f else 0.55f
                    if (abs(e.x - proj.x) <= (proj.radius + ew) && proj.y in (e.y - 0.3f)..(e.y + eh + 0.3f)) {
                        proj.hitIds.add(e.id)
                        damageEnemy(e, proj.damage, if (proj.vx >= 0f) 1f else -1f, isHeavy = true)
                        registerComboHit("POWER_LIGHTNING", 12f, 0f)
                    }
                }
            } else {
                // Enemy projectile vs Kage
                val kageCenterY = player.y + GameConstants.KAGE_HEIGHT * 0.52f
                val verticalHit = if (proj.kind == ProjectileKind.B01_SHOCKWAVE) {
                    // Low shockwave can be jumped cleanly!
                    player.y <= proj.y + 0.42f
                } else {
                    abs(kageCenterY - proj.y) <= 0.92f
                }

                if (abs(player.x - proj.x) <= (proj.radius + GameConstants.KAGE_HALF_WIDTH) && verticalHit) {
                    val knockDir = if (proj.vx >= 0f) 1f else -1f
                    val parried = applyDamageToPlayer(
                        proj.damage,
                        null,
                        knockDir,
                        parryable = proj.kind == ProjectileKind.E02_ARROW
                    )
                    if (parried && proj.kind == ProjectileKind.E02_ARROW) {
                        // Reflect arrow right back as a thunder bolt!
                        proj.vx = -proj.vx * 1.40f
                        proj.life = 1.2f
                        proj.hitIds.clear()
                        projectiles.add(
                            ProjectileEntity(
                                id = nextProjectileId++,
                                kind = ProjectileKind.KAGE_LIGHTNING_WAVE,
                                x = proj.x,
                                y = proj.y,
                                vx = proj.vx,
                                damage = 18,
                                fromPlayer = true,
                                life = 1.0f,
                                maxLife = 1.0f,
                                radius = 0.65f
                            )
                        )
                        proj.active = false
                    } else {
                        proj.active = false
                    }
                }
            }
        }
    }

    private fun updateZonesAndStory(dt: Float) {
        val px = player.x
        currentZone = when {
            px < GameConstants.Z01_END -> ZoneId.Z01
            px < GameConstants.Z02_END -> ZoneId.Z02
            px < GameConstants.Z03_END -> ZoneId.Z03
            else -> ZoneId.Z04
        }

        if (!playedZ02Beat && currentZone == ZoneId.Z02) {
            playedZ02Beat = true
            showDialogue("Taro", "“A ponte caiu. A ferreira ainda está viva.”", 4.8f)
        }
        if (!playedZ03Beat && currentZone == ZoneId.Z03) {
            playedZ03Beat = true
            showDialogue("Nami", "Moinho das águas — procure o registro R01 junto à ponte.", 4.5f)
        }

        // Checkpoint shrine in Z04
        if (!checkpointReached && px >= GameConstants.CHECKPOINT_X) {
            checkpointReached = true
            player.hp = player.maxHp
            player.displayHp = player.maxHp.toFloat()
            player.energy = player.energy.coerceAtLeast(50f)
            player.healCharges = GameConstants.HEAL_MAX_CHARGES
            emitSfx(SfxEvent.CHECKPOINT)
            emitHaptic(HapticCue.LIGHT_IMPACT)
            val shrineY = GameConstants.groundElevationAt(GameConstants.CHECKPOINT_X) + 1.1f
            spawnVfx(VfxKind.HEAL_PULSE, GameConstants.CHECKPOINT_X, shrineY, true, 0.70f, colorArgb = 0xFF5DE7FFL)
            spawnBurst(
                kind = ParticleKind.HEAL_PETAL,
                x = GameConstants.CHECKPOINT_X,
                y = shrineY,
                count = 20,
                speedMin = 1.2f,
                speedMax = 4.2f,
                colorArgb = 0xFF5DE7FFL,
                gravity = -3.0f
            )
            showToast("CHECKPOINT ATIVADO · VIDA E FRASCOS RESTAURADOS", 3.5f)
        }

        // Boss Arena lock
        val boss = enemies.firstOrNull { it.type == EnemyType.B01_ASH_GUARDIAN }
        if (boss != null && boss.behavior != EnemyBehavior.DEAD && !bossArenaLocked && px >= GameConstants.BOSS_ARENA_TRIGGER_X) {
            bossArenaLocked = true
            addCameraShake(0.18f)
            if (!playedBossBeat) {
                playedBossBeat = true
                showDialogue(
                    "Santuário do Sino",
                    "O Guardião de Cinzas desperta! Salte a onda rasteira e aproveite o núcleo exposto.",
                    5.2f
                )
            }
        }
    }

    private fun updateCamera(dt: Float) {
        val halfW = viewportWorldWidth * 0.5f
        val targetX = if (bossArenaLocked) {
            // Wide arena framing showing both Kage and Boss B01
            val boss = enemies.firstOrNull { it.type == EnemyType.B01_ASH_GUARDIAN }
            val mid = if (boss != null) (player.x * 0.55f + boss.x * 0.45f) else 85.0f
            mid.coerceIn(
                GameConstants.BOSS_ARENA_MIN_X + halfW * 0.85f,
                GameConstants.BOSS_ARENA_MAX_X - halfW * 0.85f
            )
        } else {
            val velLead = (player.vx / GameConstants.RUN_SPEED) * 1.4f
            val faceLead = if (player.facingRight) 1.5f else -1.2f
            (player.x + faceLead + velLead).coerceIn(halfW, GameConstants.WORLD_MAX_X - halfW)
        }
        val smoothX = (6.8f * dt).coerceIn(0f, 1f)
        cameraX += (targetX - cameraX) * smoothX

        // Gentle vertical framing follows terrain & high air combos without seasickness
        val groundY = GameConstants.groundElevationAt(player.x)
        val airLift = ((player.y - groundY) * 0.28f).coerceIn(0f, 0.9f)
        val targetY = groundY * 0.55f + airLift
        val smoothY = (5.0f * dt).coerceIn(0f, 1f)
        cameraY += (targetY - cameraY) * smoothY
    }

    private fun updateVfx(dt: Float) {
        val iter = vfxList.iterator()
        while (iter.hasNext()) {
            val v = iter.next()
            v.age += dt
            if (v.kind == VfxKind.FLOAT_TEXT) {
                v.y += 1.05f * dt
            }
            if (v.age >= v.duration) {
                iter.remove()
            }
        }
    }

    private fun updateParticles(dt: Float) {
        val iter = particles.iterator()
        while (iter.hasNext()) {
            val pt = iter.next()
            pt.age += dt
            if (pt.age >= pt.life) {
                iter.remove()
                continue
            }
            pt.vy -= pt.gravity * dt
            val damp = (1f - pt.drag * dt).coerceIn(0.2f, 1f)
            pt.vx *= damp
            pt.x += pt.vx * dt
            pt.y += pt.vy * dt
            if (pt.kind == ParticleKind.RUBBLE || pt.kind == ParticleKind.SPARK || pt.kind == ParticleKind.WATER_SPLASH) {
                val gy = GameConstants.groundElevationAt(pt.x)
                if (pt.y < gy) {
                    pt.y = gy
                    pt.vy = -pt.vy * 0.35f
                    pt.vx *= 0.65f
                }
            }
        }
    }

    private fun updateDashGhosts(dt: Float) {
        val iter = dashGhosts.iterator()
        while (iter.hasNext()) {
            val g = iter.next()
            g.age += dt
            if (g.age >= g.duration) iter.remove()
        }
    }

    private fun updateAmbientZoneParticles(dt: Float) {
        ambientEmberTimer -= dt
        if (ambientEmberTimer > 0f || particles.size > GameConstants.MAX_PARTICLES - 25) return
        ambientEmberTimer = 0.085f

        val spawnX = cameraX + (nextFloat() - 0.5f) * viewportWorldWidth * 1.1f
        val groundY = GameConstants.groundElevationAt(spawnX)

        when (currentZone) {
            ZoneId.Z01 -> {
                // Spirit fireflies / Nami cyan wisps drifting over temple ruins
                spawnParticle(
                    kind = ParticleKind.HEAL_PETAL,
                    x = spawnX,
                    y = groundY + 0.3f + nextFloat() * 2.6f,
                    vx = -0.35f + nextFloat() * 0.5f,
                    vy = 0.35f + nextFloat() * 0.45f,
                    life = 1.4f,
                    size = 0.055f,
                    gravity = -0.15f,
                    drag = 0.5f,
                    colorArgb = 0xFF5DE7FFL
                )
            }
            ZoneId.Z02 -> {
                // Warm forge embers drifting up from Rua dos Ferreiros hearths!
                spawnParticle(
                    kind = ParticleKind.ASH_EMBER,
                    x = spawnX,
                    y = groundY + 0.1f + nextFloat() * 1.4f,
                    vx = -0.7f + nextFloat() * 1.1f,
                    vy = 0.9f + nextFloat() * 1.2f,
                    life = 1.3f,
                    size = 0.06f,
                    gravity = -0.4f,
                    drag = 0.6f,
                    colorArgb = if (nextFloat() > 0.35f) 0xFFEDB965L else 0xFFD49566L
                )
            }
            ZoneId.Z03 -> {
                // Cool river mist droplets & rain splashes near Moinho das Águas
                spawnParticle(
                    kind = ParticleKind.WATER_SPLASH,
                    x = spawnX,
                    y = groundY + 0.05f,
                    vx = (nextFloat() - 0.5f) * 1.4f,
                    vy = 1.2f + nextFloat() * 1.6f,
                    life = 0.38f,
                    size = 0.05f,
                    gravity = 11f,
                    drag = 1.5f,
                    colorArgb = 0xFF7EC8E8L
                )
            }
            ZoneId.Z04 -> {
                // Swirling sanctuary ash & violet/amber storm embers!
                val boss = enemies.firstOrNull { it.type == EnemyType.B01_ASH_GUARDIAN }
                val phase2 = boss?.bossPhase == 2 && boss.behavior != EnemyBehavior.DEAD
                spawnParticle(
                    kind = ParticleKind.ASH_EMBER,
                    x = spawnX,
                    y = groundY + 0.15f + nextFloat() * 2.2f,
                    vx = -1.2f + nextFloat() * 0.8f,
                    vy = if (phase2) 1.3f + nextFloat() * 1.5f else 0.45f + nextFloat() * 0.7f,
                    life = 1.25f,
                    size = if (phase2) 0.075f else 0.055f,
                    gravity = -0.35f,
                    drag = 0.5f,
                    colorArgb = if (phase2) 0xFF915CD6L else 0xFFEDB965L
                )
            }
        }
    }

    fun spawnParticle(
        kind: ParticleKind,
        x: Float,
        y: Float,
        vx: Float,
        vy: Float,
        life: Float = 0.45f,
        size: Float = 0.07f,
        gravity: Float = 14f,
        drag: Float = 2.2f,
        colorArgb: Long = 0xFF5DE7FFL
    ) {
        if (particles.size >= GameConstants.MAX_PARTICLES) {
            particles.removeAt(0)
        }
        particles.add(Particle(kind, x, y, vx, vy, 0f, life, size, gravity, drag, colorArgb))
    }

    fun spawnBurst(
        kind: ParticleKind,
        x: Float,
        y: Float,
        count: Int,
        speedMin: Float,
        speedMax: Float,
        colorArgb: Long,
        dirBiasX: Float = 0f,
        gravity: Float = 14f
    ) {
        for (i in 0 until count) {
            val angle = nextFloat() * (2f * PI.toFloat())
            val speed = speedMin + nextFloat() * (speedMax - speedMin)
            val vx = cos(angle) * speed + dirBiasX
            val vy = sin(angle) * speed + 1.4f
            val life = 0.24f + nextFloat() * 0.34f
            val size = 0.05f + nextFloat() * 0.06f
            spawnParticle(kind, x, y, vx, vy, life, size, gravity, 2.2f, colorArgb)
        }
    }

    fun spawnVfx(
        kind: VfxKind,
        x: Float,
        y: Float,
        facingRight: Boolean,
        duration: Float,
        text: String = "",
        colorArgb: Long = 0xFF5DE7FFL
    ) {
        vfxList.add(VfxEvent(kind, x, y, facingRight, 0f, duration, text, colorArgb))
    }

    fun addCameraShake(amount: Float) {
        cameraShake = (cameraShake + amount).coerceAtMost(0.48f)
    }

    fun showDialogue(speaker: String, text: String, durationSec: Float) {
        dialogueBanner = DialogueBanner(speaker, text, durationSec)
    }

    fun showToast(text: String, durationSec: Float) {
        statusToast = text
        statusToastTimer = durationSec
    }

    fun isInCombat(): Boolean {
        return enemies.any {
            it.behavior != EnemyBehavior.DEAD && abs(it.x - player.x) < 7.5f
        }
    }

    fun buildHudSnapshot(): HudSnapshot {
        val boss = enemies.firstOrNull { it.type == EnemyType.B01_ASH_GUARDIAN }
        val nearR01 = !r01Collected && abs(player.x - GameConstants.R01_WORLD_X) < 1.9f
        val defeated = enemies.count { it.behavior == EnemyBehavior.DEAD }
        val canLauncher = player.onGround &&
            (player.action == KageAction.ATTACK_1 || player.action == KageAction.ATTACK_2)
        val styleRank = StyleRank.fromScore(player.styleScore)
        return HudSnapshot(
            hp = player.hp,
            maxHp = player.maxHp,
            displayHp = player.displayHp,
            energy = player.energy,
            maxEnergy = GameConstants.KAGE_MAX_ENERGY,
            healCharges = player.healCharges,
            fps = measuredFps,
            zone = currentZone,
            comboCount = player.comboCount,
            maxComboReached = player.maxComboReached,
            perfectParries = player.perfectParries,
            perfectDodges = player.perfectDodges,
            styleRank = styleRank,
            styleScore = player.styleScore,
            bestStyleRank = player.bestStyleRank,
            lastMoveName = player.lastMoveName,
            isAirborne = !player.onGround,
            canLauncher = canLauncher,
            canRiposte = player.riposteWindowTimer > 0f,
            dashReady = player.dashCooldown <= 0f && (player.onGround || player.airDashCharges > 0),
            dashCooldownFrac = (player.dashCooldown / GameConstants.DASH_COOLDOWN).coerceIn(0f, 1f),
            powerReady = player.powerCooldown <= 0f && player.energy >= GameConstants.P01_ENERGY_COST,
            powerCooldownFrac = (player.powerCooldown / GameConstants.P01_COOLDOWN).coerceIn(0f, 1f),
            parryReady = player.parryCooldown <= 0f,
            parryCooldownFrac = (player.parryCooldown / GameConstants.PARRY_COOLDOWN).coerceIn(0f, 1f),
            bossActive = bossArenaLocked && boss != null && boss.behavior != EnemyBehavior.DEAD,
            bossHp = boss?.hp ?: 0,
            bossDisplayHp = boss?.displayHp ?: 0f,
            bossMaxHp = boss?.maxHp ?: GameConstants.B01_MAX_HP,
            bossPhase = boss?.bossPhase ?: 1,
            bossStaggered = boss?.behavior == EnemyBehavior.STAGGER,
            checkpointReached = checkpointReached,
            r01Collected = r01Collected,
            nearR01 = nearR01,
            dialogue = dialogueBanner,
            statusToast = statusToast,
            defeatedCount = defeated,
            totalEnemies = enemies.size,
            highBrightness = highBrightness,
            muted = muted,
            screenMode = screenMode
        )
    }

    private fun moveTowards(current: Float, target: Float, maxDelta: Float): Float {
        return when {
            abs(target - current) <= maxDelta -> target
            target > current -> current + maxDelta
            else -> current - maxDelta
        }
    }
}
