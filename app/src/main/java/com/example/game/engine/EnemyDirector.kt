package com.example.game.engine

import com.example.game.model.*
import kotlin.math.abs
import kotlin.math.sign

/**
 * Manages F01 enemy encounters, combat director limits (no off-screen cheap shots,
 * staggered simultaneous attacks, soft enemy spacing), reactive E01/E02 behaviors
 * (first-sight alert hop, windup pullback, E02 nimble backstep, stagger wobble),
 * and Boss B01 two-phase state machine with heavy physical presence.
 */
object EnemyDirector {

    fun createF01Encounters(): MutableList<EnemyEntity> {
        var nextId = 100
        fun spawn(type: EnemyType, zone: ZoneId, x: Float): EnemyEntity {
            val hp = when (type) {
                EnemyType.E01_ASH_WANDERER -> GameConstants.E01_MAX_HP
                EnemyType.E02_PAPER_WATCHER -> GameConstants.E02_MAX_HP
                EnemyType.B01_ASH_GUARDIAN -> GameConstants.B01_MAX_HP
            }
            return EnemyEntity(
                id = nextId++,
                type = type,
                zone = zone,
                x = x,
                y = GameConstants.groundElevationAt(x),
                facingRight = false,
                hp = hp,
                maxHp = hp,
                displayHp = hp.toFloat()
            )
        }

        return mutableListOf(
            // Z01 — Sepultura: lone Ash Wanderer to practice 3-hit combo, parry & dash
            spawn(EnemyType.E01_ASH_WANDERER, ZoneId.Z01, 15.5f),

            // Z02 — Rua dos Ferreiros: 2 E01, then 1 E01 + 1 E02
            spawn(EnemyType.E01_ASH_WANDERER, ZoneId.Z02, 27.5f),
            spawn(EnemyType.E01_ASH_WANDERER, ZoneId.Z02, 31.0f),
            spawn(EnemyType.E01_ASH_WANDERER, ZoneId.Z02, 39.0f),
            spawn(EnemyType.E02_PAPER_WATCHER, ZoneId.Z02, 43.2f),

            // Z03 — Moinho das Águas: 2 E02 + 1 E01 guarding the bridge & Registro R01
            spawn(EnemyType.E02_PAPER_WATCHER, ZoneId.Z03, 54.0f),
            spawn(EnemyType.E01_ASH_WANDERER, ZoneId.Z03, 60.5f),
            spawn(EnemyType.E02_PAPER_WATCHER, ZoneId.Z03, 66.0f),

            // Z04 — Santuário do Sino: Boss B01 Guardião de Cinzas
            spawn(EnemyType.B01_ASH_GUARDIAN, ZoneId.Z04, 89.5f)
        )
    }

    fun updateEnemies(
        dt: Float,
        engine: KageGameEngine,
        cameraHalfSpan: Float
    ) {
        val player = engine.player
        val enemies = engine.enemies

        // Combat director: count currently telegraphing/attacking regular enemies
        var activeAttackers = enemies.count {
            it.type != EnemyType.B01_ASH_GUARDIAN &&
                (it.behavior == EnemyBehavior.TELEGRAPH || it.behavior == EnemyBehavior.ATTACK)
        }

        // Soft separation so grounded regular enemies stay readable instead of overlapping 100%
        for (i in enemies.indices) {
            val a = enemies[i]
            if (a.behavior == EnemyBehavior.DEAD || a.type == EnemyType.B01_ASH_GUARDIAN) continue
            for (j in i + 1 until enemies.size) {
                val b = enemies[j]
                if (b.behavior == EnemyBehavior.DEAD || b.type == EnemyType.B01_ASH_GUARDIAN) continue
                val sep = a.x - b.x
                val absSep = abs(sep)
                if (absSep < GameConstants.ENEMY_SEPARATION_DIST) {
                    val pushDir = if (absSep < 0.01f) (if (i % 2 == 0) 1f else -1f) else sign(sep)
                    val push = (GameConstants.ENEMY_SEPARATION_DIST - absSep) * GameConstants.ENEMY_SEPARATION_FORCE * dt * 0.5f
                    if (a.behavior != EnemyBehavior.ATTACK) {
                        a.x = (a.x + pushDir * push).coerceIn(GameConstants.WORLD_MIN_X, GameConstants.WORLD_MAX_X)
                    }
                    if (b.behavior != EnemyBehavior.ATTACK) {
                        b.x = (b.x - pushDir * push).coerceIn(GameConstants.WORLD_MIN_X, GameConstants.WORLD_MAX_X)
                    }
                }
            }
        }

        val springRate = (11f * dt).coerceIn(0f, 1f)

        for (e in enemies) {
            e.animTimer += dt
            if (e.hitFlashTimer > 0f) e.hitFlashTimer = (e.hitFlashTimer - dt).coerceAtLeast(0f)
            if (e.attackCooldown > 0f) e.attackCooldown = (e.attackCooldown - dt).coerceAtLeast(0f)
            if (e.backstepCooldown > 0f) e.backstepCooldown = (e.backstepCooldown - dt).coerceAtLeast(0f)
            if (e.alertTimer > 0f) e.alertTimer = (e.alertTimer - dt).coerceAtLeast(0f)

            // Smooth delayed HP bar
            if (e.displayHp > e.hp) {
                val drainRate = if (e.type == EnemyType.B01_ASH_GUARDIAN) 95f else 38f
                e.displayHp = (e.displayHp - drainRate * dt).coerceAtLeast(e.hp.toFloat())
            } else {
                e.displayHp = e.hp.toFloat()
            }

            // Spring procedural squash & tilt back toward neutral
            e.squashX += (1f - e.squashX) * springRate
            e.squashY += (1f - e.squashY) * springRate
            e.visualTiltDeg *= (1f - (9f * dt).coerceAtMost(0.9f))

            if (e.behavior == EnemyBehavior.DEAD) {
                e.deathTimer += dt
                // Brief slide back on death before resting
                if (e.deathTimer < 0.35f) {
                    e.x = (e.x + e.vx * dt).coerceIn(GameConstants.WORLD_MIN_X, GameConstants.WORLD_MAX_X)
                    e.vx *= (1f - (7f * dt).coerceAtMost(0.9f))
                    e.y = GameConstants.groundElevationAt(e.x)
                }
                continue
            }

            // Boss stays dormant until arena is triggered
            if (e.type == EnemyType.B01_ASH_GUARDIAN && !engine.bossArenaLocked) {
                e.facingRight = player.x > e.x
                e.y = GameConstants.groundElevationAt(e.x)
                continue
            }

            val dx = player.x - e.x
            val dist = abs(dx)
            val onScreen = abs(e.x - engine.cameraX) <= (cameraHalfSpan - 0.6f)

            // Handle hurt / stagger / airborne juggle recovery
            val groundY = GameConstants.groundElevationAt(e.x)
            val isAirborne = e.y > groundY + 0.05f || e.vy > 0.1f
            if (e.behavior == EnemyBehavior.HURT || e.behavior == EnemyBehavior.STAGGER || isAirborne) {
                e.stateTimer -= dt
                e.x = (e.x + e.vx * dt).coerceIn(
                    if (e.type == EnemyType.B01_ASH_GUARDIAN) GameConstants.BOSS_ARENA_MIN_X + 1.0f else GameConstants.WORLD_MIN_X,
                    GameConstants.WORLD_MAX_X - 0.8f
                )
                e.vx *= (1f - (7f * dt).coerceAtMost(0.9f))
                if (isAirborne) {
                    e.vy -= 28.0f * dt
                    e.y += e.vy * dt
                    // Expressive juggle tilt in mid-air
                    e.visualTiltDeg = (e.vy * (if (e.facingRight) -1.6f else 1.6f)).coerceIn(-22f, 22f)
                    val newGround = GameConstants.groundElevationAt(e.x)
                    if (e.y <= newGround) {
                        e.y = newGround
                        e.vy = 0f
                        e.squashX = 1.22f
                        e.squashY = 0.78f
                        engine.spawnBurst(
                            kind = ParticleKind.DUST_PUFF,
                            x = e.x,
                            y = e.y + 0.08f,
                            count = 5,
                            speedMin = 0.8f,
                            speedMax = 2.4f,
                            colorArgb = 0xFF8AA2BCL,
                            gravity = 8f
                        )
                    }
                } else {
                    e.y = groundY
                }
                if (e.stateTimer <= 0f && e.y <= GameConstants.groundElevationAt(e.x) + 0.05f) {
                    e.behavior = EnemyBehavior.IDLE
                    e.vx = 0f
                    e.vy = 0f
                }
                continue
            }

            when (e.type) {
                EnemyType.E01_ASH_WANDERER -> {
                    activeAttackers = updateE01(e, dt, dx, dist, onScreen, activeAttackers, engine)
                }
                EnemyType.E02_PAPER_WATCHER -> {
                    activeAttackers = updateE02(e, dt, dx, dist, onScreen, activeAttackers, engine)
                }
                EnemyType.B01_ASH_GUARDIAN -> {
                    updateB01(e, dt, dx, dist, engine)
                }
            }
            e.y = GameConstants.groundElevationAt(e.x)
        }
    }

    private fun triggerAlertReaction(e: EnemyEntity) {
        if (!e.hasAlerted) {
            e.hasAlerted = true
            e.alertTimer = 0.55f
            e.squashX = 0.88f
            e.squashY = 1.15f
        }
    }

    private fun updateE01(
        e: EnemyEntity,
        dt: Float,
        dx: Float,
        dist: Float,
        onScreen: Boolean,
        activeAttackers: Int,
        engine: KageGameEngine
    ): Int {
        var attackers = activeAttackers
        when (e.behavior) {
            EnemyBehavior.IDLE -> {
                if (dist < 11.5f && onScreen) {
                    e.facingRight = dx >= 0f
                    triggerAlertReaction(e)
                    e.behavior = EnemyBehavior.APPROACH
                }
            }
            EnemyBehavior.APPROACH -> {
                e.facingRight = dx >= 0f
                if (dist > 14f) {
                    e.behavior = EnemyBehavior.IDLE
                } else if (dist <= 1.95f && e.attackCooldown <= 0f && attackers < 2 && onScreen) {
                    e.behavior = EnemyBehavior.TELEGRAPH
                    e.stateTimer = GameConstants.E01_TELEGRAPH
                    e.telegraphDuration = GameConstants.E01_TELEGRAPH
                    e.hasDealtHit = false
                    e.squashX = 0.90f
                    e.squashY = 1.09f
                    attackers++
                } else if (dist > 1.55f) {
                    val dir = if (dx >= 0f) 1f else -1f
                    e.x = (e.x + dir * GameConstants.E01_SPEED * dt)
                        .coerceIn(GameConstants.WORLD_MIN_X, GameConstants.WORLD_MAX_X)
                    e.visualTiltDeg = dir * 5f
                }
            }
            EnemyBehavior.TELEGRAPH -> {
                e.stateTimer -= dt
                val dir = if (e.facingRight) 1f else -1f
                // Pull back in coiled anticipation before snapping forward!
                val progress = (1f - e.stateTimer / e.telegraphDuration.coerceAtLeast(0.1f)).coerceIn(0f, 1f)
                e.visualTiltDeg = -dir * (8f + 5f * progress)
                if (e.stateTimer <= 0f) {
                    e.behavior = EnemyBehavior.ATTACK
                    e.stateTimer = GameConstants.E01_ATTACK_DUR
                    e.hasDealtHit = false
                    e.squashX = 1.20f
                    e.squashY = 0.86f
                    e.visualTiltDeg = dir * 13f
                }
            }
            EnemyBehavior.ATTACK -> {
                e.stateTimer -= dt
                val lungeDir = if (e.facingRight) 1f else -1f
                e.x = (e.x + lungeDir * 2.9f * dt)
                    .coerceIn(GameConstants.WORLD_MIN_X, GameConstants.WORLD_MAX_X)

                if (!e.hasDealtHit && e.stateTimer <= GameConstants.E01_ATTACK_DUR * 0.72f) {
                    val strikeX = e.x + lungeDir * 1.15f
                    if (abs(engine.player.x - strikeX) <= 1.25f && abs(engine.player.y - e.y) <= 1.35f) {
                        e.hasDealtHit = true
                        engine.applyDamageToPlayer(
                            damage = GameConstants.E01_DAMAGE,
                            attacker = e,
                            knockDir = lungeDir,
                            parryable = true
                        )
                    }
                }
                if (e.stateTimer <= 0f) {
                    e.behavior = EnemyBehavior.RECOVER
                    e.stateTimer = GameConstants.E01_RECOVER
                    e.attackCooldown = 0.85f
                }
            }
            EnemyBehavior.RECOVER -> {
                e.stateTimer -= dt
                if (e.stateTimer <= 0f) {
                    e.behavior = EnemyBehavior.APPROACH
                }
            }
            else -> Unit
        }
        return attackers
    }

    private fun updateE02(
        e: EnemyEntity,
        dt: Float,
        dx: Float,
        dist: Float,
        onScreen: Boolean,
        activeAttackers: Int,
        engine: KageGameEngine
    ): Int {
        var attackers = activeAttackers
        when (e.behavior) {
            EnemyBehavior.IDLE -> {
                if (dist < 13.5f && onScreen) {
                    e.facingRight = dx >= 0f
                    triggerAlertReaction(e)
                    e.behavior = EnemyBehavior.APPROACH
                }
            }
            EnemyBehavior.APPROACH -> {
                e.facingRight = dx >= 0f
                if (!onScreen) {
                    // Never shoot off-screen (KAGE_01/03 rule)
                    return attackers
                }
                if (dist < 2.4f && e.backstepCooldown <= 0f) {
                    // Nimble archer backstep retreat when Kage rushes right into melee!
                    val awayDir = if (dx >= 0f) -1f else 1f
                    e.behavior = EnemyBehavior.RETREAT
                    e.stateTimer = 0.28f
                    e.backstepCooldown = 2.6f
                    e.vx = awayDir * 6.8f
                    e.squashX = 1.15f
                    e.squashY = 0.88f
                    engine.spawnBurst(
                        kind = ParticleKind.DUST_PUFF,
                        x = e.x,
                        y = e.y + 0.08f,
                        count = 5,
                        speedMin = 0.8f,
                        speedMax = 2.4f,
                        colorArgb = 0xFFAAB7CCL,
                        gravity = 8f
                    )
                } else if (dist < 3.6f && e.attackCooldown > 0.2f) {
                    val awayDir = if (dx >= 0f) -1f else 1f
                    e.x = (e.x + awayDir * GameConstants.E02_SPEED * dt)
                        .coerceIn(GameConstants.WORLD_MIN_X + 1f, GameConstants.WORLD_MAX_X - 1f)
                } else if (dist > 9.5f) {
                    val dir = if (dx >= 0f) 1f else -1f
                    e.x = (e.x + dir * GameConstants.E02_SPEED * dt)
                        .coerceIn(GameConstants.WORLD_MIN_X, GameConstants.WORLD_MAX_X)
                } else if (e.attackCooldown <= 0f && attackers < 2) {
                    e.behavior = EnemyBehavior.TELEGRAPH
                    e.stateTimer = GameConstants.E02_TELEGRAPH
                    e.telegraphDuration = GameConstants.E02_TELEGRAPH
                    e.hasDealtHit = false
                    e.squashX = 0.92f
                    e.squashY = 1.06f
                    attackers++
                }
            }
            EnemyBehavior.RETREAT -> {
                e.stateTimer -= dt
                e.facingRight = dx >= 0f
                e.x = (e.x + e.vx * dt).coerceIn(GameConstants.WORLD_MIN_X + 1f, GameConstants.WORLD_MAX_X - 1f)
                e.vx *= (1f - (6f * dt).coerceAtMost(0.85f))
                if (e.stateTimer <= 0f) {
                    e.vx = 0f
                    e.behavior = EnemyBehavior.APPROACH
                }
            }
            EnemyBehavior.TELEGRAPH -> {
                e.facingRight = dx >= 0f
                e.stateTimer -= dt
                val dir = if (e.facingRight) 1f else -1f
                e.visualTiltDeg = -dir * 6f
                if (e.stateTimer <= 0f) {
                    e.behavior = EnemyBehavior.ATTACK
                    e.stateTimer = 0.28f
                    e.squashX = 1.14f
                    e.squashY = 0.90f
                    val shotX = e.x + dir * 0.9f
                    val shotY = e.y + 1.12f
                    engine.emitSfx(SfxEvent.ARROW_SHOOT)
                    engine.spawnProjectile(
                        kind = ProjectileKind.E02_ARROW,
                        x = shotX,
                        y = shotY,
                        vx = dir * GameConstants.E02_ARROW_SPEED,
                        damage = GameConstants.E02_DAMAGE,
                        fromPlayer = false,
                        life = 1.6f,
                        radius = 0.42f
                    )
                    engine.spawnBurst(
                        kind = ParticleKind.SPARK,
                        x = shotX,
                        y = shotY,
                        count = 5,
                        speedMin = 1.5f,
                        speedMax = 4.2f,
                        colorArgb = 0xFFEDB965L,
                        dirBiasX = dir * 2.5f,
                        gravity = 6f
                    )
                }
            }
            EnemyBehavior.ATTACK -> {
                e.stateTimer -= dt
                if (e.stateTimer <= 0f) {
                    e.behavior = EnemyBehavior.RECOVER
                    e.stateTimer = GameConstants.E02_RECOVER
                    e.attackCooldown = 1.25f
                }
            }
            EnemyBehavior.RECOVER -> {
                e.stateTimer -= dt
                if (e.stateTimer <= 0f) {
                    e.behavior = EnemyBehavior.APPROACH
                }
            }
            else -> Unit
        }
        return attackers
    }

    private fun updateB01(
        e: EnemyEntity,
        dt: Float,
        dx: Float,
        dist: Float,
        engine: KageGameEngine
    ) {
        // Trigger Phase 2 at 50% HP (175 HP)
        if (e.bossPhase == 1 && e.hp <= GameConstants.B01_PHASE2_THRESHOLD) {
            e.bossPhase = 2
            e.behavior = EnemyBehavior.RECOVER
            e.stateTimer = 0.85f
            e.attackCooldown = 0.7f
            engine.triggerBossPhase2Effects(e)
            return
        }

        // Phase 2 continuous ember aura shedding off the stone giant
        if (e.bossPhase == 2 && engine.nextFloat() < dt * 11f) {
            engine.spawnParticle(
                kind = ParticleKind.ASH_EMBER,
                x = e.x + (engine.nextFloat() - 0.5f) * 1.6f,
                y = e.y + 0.5f + engine.nextFloat() * 2.2f,
                vx = (engine.nextFloat() - 0.5f) * 1.2f,
                vy = 1.4f + engine.nextFloat() * 1.6f,
                life = 0.75f,
                size = 0.08f,
                gravity = -1.2f,
                colorArgb = if (engine.nextFloat() > 0.4f) 0xFF915CD6L else 0xFFEDB965L
            )
        }

        val minX = GameConstants.BOSS_ARENA_MIN_X + 1.2f
        val maxX = GameConstants.BOSS_ARENA_MAX_X - 1.2f

        when (e.behavior) {
            EnemyBehavior.IDLE -> {
                e.facingRight = dx >= 0f
                e.behavior = EnemyBehavior.APPROACH
            }
            EnemyBehavior.APPROACH -> {
                e.facingRight = dx >= 0f
                val desiredRange = if (e.bossPhase == 2) 3.6f else 2.95f
                if (dist <= desiredRange && e.attackCooldown <= 0f) {
                    // Alternate slam, swipe, and in Phase 2 ash lines
                    val nextKind = when {
                        e.bossPhase == 2 && e.bossComboCounter % 2 == 1 -> BossAttackKind.ASH_LINES
                        e.bossComboCounter % 2 == 0 -> BossAttackKind.SLAM
                        else -> BossAttackKind.SWIPE
                    }
                    e.bossAttackKind = nextKind
                    e.behavior = EnemyBehavior.TELEGRAPH
                    val teleDur = when (nextKind) {
                        BossAttackKind.SLAM -> if (e.bossPhase == 2) 0.68f else 0.78f
                        BossAttackKind.SWIPE -> 0.56f
                        BossAttackKind.ASH_LINES -> 0.72f
                    }
                    e.stateTimer = teleDur
                    e.telegraphDuration = teleDur
                    e.hasDealtHit = false
                    e.squashX = 0.90f
                    e.squashY = 1.14f
                } else if (dist > 2.1f) {
                    val dir = sign(dx)
                    val speed = if (e.bossPhase == 2) GameConstants.B01_SPEED * 1.20f else GameConstants.B01_SPEED
                    e.x = (e.x + dir * speed * dt).coerceIn(minX, maxX)
                    e.visualTiltDeg = dir * 3.5f
                    // Heavy stomping footsteps with dust & subtle micro-tremor!
                    e.stepDustTimer -= dt
                    if (e.stepDustTimer <= 0f) {
                        e.stepDustTimer = 0.52f
                        engine.addCameraShake(0.05f)
                        engine.spawnBurst(
                            kind = ParticleKind.DUST_PUFF,
                            x = e.x,
                            y = e.y + 0.08f,
                            count = 6,
                            speedMin = 0.8f,
                            speedMax = 2.6f,
                            colorArgb = 0xFF8AA2BCL,
                            gravity = 7f
                        )
                    }
                }
            }
            EnemyBehavior.TELEGRAPH -> {
                e.stateTimer -= dt
                val dir = if (e.facingRight) 1f else -1f
                val prog = (1f - e.stateTimer / e.telegraphDuration.coerceAtLeast(0.1f)).coerceIn(0f, 1f)
                e.visualTiltDeg = -dir * (6f + 6f * prog)
                if (e.stateTimer <= 0f) {
                    e.behavior = EnemyBehavior.ATTACK
                    e.stateTimer = 0.36f
                    e.hasDealtHit = false
                    e.squashX = 1.24f
                    e.squashY = 0.78f
                    e.visualTiltDeg = dir * 10f
                }
            }
            EnemyBehavior.ATTACK -> {
                e.stateTimer -= dt
                val dir = if (e.facingRight) 1f else -1f

                if (!e.hasDealtHit && e.stateTimer <= 0.28f) {
                    e.hasDealtHit = true
                    when (e.bossAttackKind) {
                        BossAttackKind.SLAM -> {
                            engine.addCameraShake(0.32f)
                            engine.emitSfx(SfxEvent.BOSS_SLAM)
                            engine.emitHaptic(HapticCue.BOSS_SLAM)
                            val impactX = e.x + dir * 1.4f
                            engine.spawnVfx(VfxKind.SHOCK_RING, impactX, e.y + 0.15f, e.facingRight, 0.44f, colorArgb = 0xFFEDB965L)
                            engine.spawnBurst(
                                kind = ParticleKind.RUBBLE,
                                x = impactX,
                                y = e.y + 0.15f,
                                count = 16,
                                speedMin = 2.2f,
                                speedMax = 7.5f,
                                colorArgb = 0xFFEDB965L,
                                gravity = 18f
                            )
                            // Direct slam hitbox
                            if (abs(engine.player.x - (e.x + dir * 1.6f)) <= 1.95f && abs(engine.player.y - e.y) <= 1.4f) {
                                engine.applyDamageToPlayer(GameConstants.B01_SLAM_DAMAGE, e, dir, parryable = true)
                            }
                            // Jumpable ground shockwave toward Kage
                            engine.spawnProjectile(
                                kind = ProjectileKind.B01_SHOCKWAVE,
                                x = impactX,
                                y = e.y + 0.35f,
                                vx = dir * (if (e.bossPhase == 2) 9.0f else 8.2f),
                                damage = GameConstants.B01_WAVE_DAMAGE,
                                fromPlayer = false,
                                life = 1.65f,
                                radius = 0.58f
                            )
                        }
                        BossAttackKind.SWIPE -> {
                            e.x = (e.x + dir * 0.95f).coerceIn(minX, maxX)
                            engine.emitSfx(SfxEvent.SLASH_HEAVY)
                            engine.addCameraShake(0.18f)
                            engine.spawnBurst(
                                kind = ParticleKind.ASH_EMBER,
                                x = e.x + dir * 1.5f,
                                y = e.y + 1.1f,
                                count = 10,
                                speedMin = 2.0f,
                                speedMax = 6.0f,
                                colorArgb = 0xFFB8794CL,
                                dirBiasX = dir * 4f,
                                gravity = 8f
                            )
                            if (abs(engine.player.x - (e.x + dir * 1.75f)) <= 2.1f && abs(engine.player.y - e.y) <= 1.55f) {
                                engine.applyDamageToPlayer(GameConstants.B01_SWIPE_DAMAGE, e, dir, parryable = true)
                            }
                        }
                        BossAttackKind.ASH_LINES -> {
                            engine.addCameraShake(0.34f)
                            engine.emitSfx(SfxEvent.BOSS_SLAM)
                            engine.emitHaptic(HapticCue.BOSS_SLAM)
                            engine.spawnVfx(VfxKind.SHOCK_RING, e.x + dir * 1.3f, e.y + 0.2f, e.facingRight, 0.45f, colorArgb = 0xFF915CD6L)
                            // Spawn 3 telegraphed slow ash eruption pillars across the arena
                            val startX = (engine.player.x - 2.6f).coerceIn(minX + 0.8f, maxX - 5.5f)
                            for (i in 0..2) {
                                val px = (startX + i * 2.7f).coerceIn(minX + 0.5f, maxX - 0.5f)
                                engine.spawnProjectile(
                                    kind = ProjectileKind.B01_ASH_PILLAR,
                                    x = px,
                                    y = GameConstants.groundElevationAt(px),
                                    vx = 0f,
                                    damage = GameConstants.B01_ASH_LINE_DAMAGE,
                                    fromPlayer = false,
                                    life = 1.45f,
                                    radius = 0.85f
                                )
                            }
                        }
                    }
                }

                if (e.stateTimer <= 0f) {
                    e.bossComboCounter++
                    // After every 2nd attack, expose glowing cracked core (KAGE_01 punish window!)
                    if (e.bossComboCounter % 2 == 0) {
                        e.behavior = EnemyBehavior.STAGGER
                        e.stateTimer = GameConstants.B01_STAGGER_DURATION
                        e.attackCooldown = 1.1f
                        e.squashX = 1.14f
                        e.squashY = 0.86f
                        engine.spawnVfx(
                            VfxKind.FLOAT_TEXT,
                            e.x,
                            e.y + 2.85f,
                            true,
                            1.05f,
                            text = "NÚCLEO EXPOSTO! +40%",
                            colorArgb = 0xFFEDB965L
                        )
                    } else {
                        e.behavior = EnemyBehavior.RECOVER
                        e.stateTimer = if (e.bossPhase == 2) 0.55f else 0.72f
                        e.attackCooldown = if (e.bossPhase == 2) 0.65f else 0.85f
                    }
                }
            }
            EnemyBehavior.RECOVER -> {
                e.stateTimer -= dt
                if (e.stateTimer <= 0f) {
                    e.behavior = EnemyBehavior.APPROACH
                }
            }
            else -> Unit
        }
    }
}
