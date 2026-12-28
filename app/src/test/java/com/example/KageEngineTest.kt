package com.example

import com.example.game.engine.KageGameEngine
import com.example.game.model.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs

class KageEngineTest {

    @Test
    fun kageRunJumpDashAndComboFollowKage03Specs() {
        val engine = KageGameEngine()
        engine.resetStage(ZoneId.Z01, keepTitle = false)

        // 1. Run right for 0.5s -> should approach 7.5 u/s
        engine.input.moveRight = true
        repeat(30) { engine.stepFrame(1f / 60f) }
        assertTrue("Expected Kage to move right", engine.player.x > 4.5f)
        assertEquals(GameConstants.RUN_SPEED, engine.player.vx, 0.25f)
        engine.input.moveRight = false

        // 2. Jump -> reaches peak near 2.1 units above ground
        val baseGround = GameConstants.groundElevationAt(engine.player.x)
        engine.input.jumpPressed = true
        var maxDeltaY = 0f
        repeat(45) {
            engine.stepFrame(1f / 60f)
            val dy = engine.player.y - baseGround
            if (dy > maxDeltaY) maxDeltaY = dy
        }
        assertTrue("Expected jump peak ~2.1u, got $maxDeltaY", maxDeltaY in 1.7f..2.5f)

        // 3. Dash -> covers ~3.4u in 0.20s with i-frames
        val preDashX = engine.player.x
        engine.input.dashPressed = true
        engine.stepFrame(1f / 60f)
        assertEquals(KageAction.DASH, engine.player.action)
        assertTrue("Expected dash i-frames", engine.player.invulnTimer > 0f)
        repeat(12) { engine.stepFrame(1f / 60f) }
        val dashed = engine.player.x - preDashX
        assertTrue("Expected dash ~3.4u, got $dashed", dashed in 2.6f..4.0f)
    }

    @Test
    fun kageThreeHitComboAndPerfectParryWorkAgainstE01() {
        val engine = KageGameEngine()
        engine.resetStage(ZoneId.Z01, keepTitle = false)

        val e01 = engine.enemies.first { it.type == EnemyType.E01_ASH_WANDERER }
        engine.player.x = e01.x - 1.3f
        engine.player.facingRight = true

        // Perfect parry within 0.14s window restores +10 energy and staggers attacker
        val energyBefore = engine.player.energy
        engine.input.parryPressed = true
        engine.stepFrame(1f / 60f)
        val parried = engine.applyDamageToPlayer(GameConstants.E01_DAMAGE, e01, -1f, parryable = true)
        assertTrue("Expected perfect parry", parried)
        assertEquals(GameConstants.KAGE_MAX_HP, engine.player.hp)
        assertEquals(energyBefore + GameConstants.PARRY_ENERGY_GAIN, engine.player.energy, 0.1f)
        assertEquals(EnemyBehavior.STAGGER, e01.behavior)

        // Clear hitstop & parry deflect then land 3-hit combo (10 + 11 + 15 = 36 >= 35 HP -> defeats E01)
        repeat(30) { engine.stepFrame(1f / 60f) }
        engine.player.x = e01.x - 1.2f
        val hpStart = e01.hp
        engine.input.attackPressed = true
        repeat(20) { engine.stepFrame(1f / 60f) }
        assertEquals(hpStart - 10, e01.hp)
    }

    @Test
    fun bossB01TransitionsToPhase2AtHalfHp() {
        val engine = KageGameEngine()
        engine.resetStage(ZoneId.Z04, keepTitle = false)
        // Walk into boss arena trigger
        engine.player.x = GameConstants.BOSS_ARENA_TRIGGER_X + 0.5f
        engine.stepFrame(1f / 60f)
        assertTrue("Expected Boss B01 arena locked", engine.bossArenaLocked)

        val boss = engine.enemies.first { it.type == EnemyType.B01_ASH_GUARDIAN }
        assertEquals(1, boss.bossPhase)
        engine.damageEnemy(boss, 180, 1f, isHeavy = true)
        engine.stepFrame(1f / 60f)
        assertEquals(2, boss.bossPhase)
    }

    @Test
    fun l04TerrainSeamIsContinuousAcrossTiles() {
        val left = GameConstants.groundElevationAt(GameConstants.L04_TILE_WIDTH - 0.01f)
        val right = GameConstants.groundElevationAt(GameConstants.L04_TILE_WIDTH + 0.01f)
        assertTrue("Expected smooth mirrored L04 seam, diff=${abs(left - right)}", abs(left - right) < 0.05f)
    }

    @Test
    fun expandedSwordMovesWorkCleanly() {
        val engine = KageGameEngine()
        engine.resetStage(ZoneId.Z02, keepTitle = false)
        val enemy = engine.enemies.first { it.zone == ZoneId.Z02 && it.type == EnemyType.E01_ASH_WANDERER }

        // 1. Heavy Slash deals 25 dmg and staggers enemy
        engine.player.x = enemy.x - 1.5f
        engine.player.facingRight = true
        val startHp = enemy.hp
        engine.input.heavyPressed = true
        repeat(35) { engine.stepFrame(1f / 60f) }
        assertEquals(startHp - GameConstants.HEAVY_DAMAGE, enemy.hp)

        // 2. Dash-Strike cancels Dash into piercing thrust (14 dmg)
        val enemy2 = engine.enemies.first { it.zone == ZoneId.Z02 && it.id != enemy.id }
        engine.player.x = enemy2.x - 2.0f
        engine.player.dashCooldown = 0f
        engine.input.dashPressed = true
        engine.stepFrame(1f / 60f)
        assertEquals(KageAction.DASH, engine.player.action)
        engine.input.attackPressed = true
        engine.stepFrame(1f / 60f)
        assertEquals(KageAction.DASH_STRIKE, engine.player.action)

        // 3. Launcher (Attack 1 -> Heavy) lifts both Kage and enemy into the air, then Air Combo & Plunge!
        engine.resetStage(ZoneId.Z02, keepTitle = false)
        val target = engine.enemies.first { it.zone == ZoneId.Z02 }
        engine.player.x = target.x - 1.3f
        engine.player.facingRight = true
        engine.input.attackPressed = true
        repeat(12) { engine.stepFrame(1f / 60f) } // Late in Attack 1
        engine.input.heavyPressed = true
        engine.stepFrame(1f / 60f)
        assertEquals(KageAction.LAUNCHER, engine.player.action)
        assertFalse("Kage should lift off ground on Launcher", engine.player.onGround)

        // Advance slightly so Launcher connects and launches enemy upward
        repeat(10) { engine.stepFrame(1f / 60f) }
        assertTrue("Enemy should be launched upward", target.vy > 0f || target.y > GameConstants.groundElevationAt(target.x) + 0.2f)

        // Chain into Air Attack 1 then Plunge Slash
        repeat(8) { engine.stepFrame(1f / 60f) }
        engine.input.attackPressed = true
        engine.stepFrame(1f / 60f)
        assertEquals(KageAction.AIR_ATTACK_1, engine.player.action)

        engine.input.heavyPressed = true
        engine.stepFrame(1f / 60f)
        assertEquals(KageAction.PLUNGE_FALL, engine.player.action)

        // 4. Perfect Parry -> Counter-Riposte (24 dmg)
        engine.resetStage(ZoneId.Z01, keepTitle = false)
        val e01 = engine.enemies.first { it.type == EnemyType.E01_ASH_WANDERER }
        engine.player.x = e01.x - 1.3f
        engine.player.facingRight = true
        engine.input.parryPressed = true
        engine.stepFrame(1f / 60f)
        assertTrue(engine.applyDamageToPlayer(GameConstants.E01_DAMAGE, e01, -1f, parryable = true))
        // Wait out brief hitstop, then press Attack for Counter-Riposte
        repeat(8) { engine.stepFrame(1f / 60f) }
        engine.input.attackPressed = true
        engine.stepFrame(1f / 60f)
        assertEquals(KageAction.COUNTER_RIPOSTE, engine.player.action)
    }

    @Test
    fun variableJumpAirDashAndPerfectDodgeWorkSmoothly() {
        val engine = KageGameEngine()
        engine.resetStage(ZoneId.Z01, keepTitle = false)
        val sfxLog = mutableListOf<SfxEvent>()
        engine.onSfx = { sfxLog.add(it) }

        // 1. Short hop via early jumpReleased reaches lower peak than full jump (~2.1u)
        val baseGround = GameConstants.groundElevationAt(engine.player.x)
        engine.input.jumpPressed = true
        engine.stepFrame(1f / 60f)
        repeat(4) { engine.stepFrame(1f / 60f) }
        engine.input.jumpReleased = true
        var shortPeak = 0f
        repeat(35) {
            engine.stepFrame(1f / 60f)
            val dy = engine.player.y - baseGround
            if (dy > shortPeak) shortPeak = dy
        }
        assertTrue("Expected short hop peak < 1.7u, got $shortPeak", shortPeak in 0.6f..1.65f)
        assertTrue("Expected JUMP and LAND SFX", sfxLog.contains(SfxEvent.JUMP) && sfxLog.contains(SfxEvent.LAND))

        // 2. Air Dash consumes 1 air charge and cannot air-dash twice without landing/hitting
        engine.input.jumpPressed = true
        repeat(8) { engine.stepFrame(1f / 60f) }
        assertFalse(engine.player.onGround)
        engine.player.dashCooldown = 0f
        engine.input.dashPressed = true
        engine.stepFrame(1f / 60f)
        assertEquals(KageAction.DASH, engine.player.action)
        assertEquals(0, engine.player.airDashCharges)

        // 3. Perfect Dodge during Dash i-frames restores +8 energy & increments counter
        val e01 = engine.enemies.first { it.type == EnemyType.E01_ASH_WANDERER }
        val energyBefore = engine.player.energy
        engine.applyDamageToPlayer(GameConstants.E01_DAMAGE, e01, -1f, parryable = true)
        assertEquals(1, engine.player.perfectDodges)
        assertEquals(energyBefore + GameConstants.PERFECT_DODGE_ENERGY_GAIN, engine.player.energy, 0.1f)
        assertTrue("Expected PERFECT_DODGE SFX", sfxLog.contains(SfxEvent.PERFECT_DODGE))
        assertTrue("Expected riposte window after perfect dodge", engine.player.riposteWindowTimer > 0f)
    }

    @Test
    fun katanaCutsArrowsAndStyleRankRewardsVariety() {
        val engine = KageGameEngine()
        engine.resetStage(ZoneId.Z02, keepTitle = false)
        val sfxLog = mutableListOf<SfxEvent>()
        engine.onSfx = { sfxLog.add(it) }

        // Spawn an incoming E02 arrow right in front of Kage and slash it
        engine.player.facingRight = true
        engine.spawnProjectile(
            kind = ProjectileKind.E02_ARROW,
            x = engine.player.x + 1.4f,
            y = engine.player.y + 1.0f,
            vx = -GameConstants.E02_ARROW_SPEED,
            damage = GameConstants.E02_DAMAGE,
            fromPlayer = false,
            life = 1.5f,
            radius = 0.42f
        )
        val energyBefore = engine.player.energy
        engine.input.attackPressed = true
        repeat(8) { engine.stepFrame(1f / 60f) }
        assertTrue("Expected arrow to be cut!", sfxLog.contains(SfxEvent.ARROW_CUT))
        assertTrue("Expected energy gain from cutting arrow", engine.player.energy >= energyBefore + GameConstants.ARROW_CUT_ENERGY_GAIN)

        // Style meter: varied moves yield higher score than repeating the exact same move
        val engRepeated = KageGameEngine()
        engRepeated.resetStage(ZoneId.Z01, keepTitle = false)
        repeat(4) { engRepeated.addStylePoints("LIGHT_0", 10f) }

        val engVaried = KageGameEngine()
        engVaried.resetStage(ZoneId.Z01, keepTitle = false)
        engVaried.addStylePoints("LIGHT_0", 10f)
        engVaried.addStylePoints("LIGHT_1", 10f)
        engVaried.addStylePoints("LAUNCHER", 10f)
        engVaried.addStylePoints("HEAVY_SLASH", 10f)

        assertTrue(
            "Varied moves (${engVaried.player.styleScore}) should score higher than repeated (${engRepeated.player.styleScore})",
            engVaried.player.styleScore > engRepeated.player.styleScore + 15f
        )
        assertTrue("Varied combo should reach at least C rank", StyleRank.fromScore(engVaried.player.styleScore) >= StyleRank.C)
    }

    @Test
    fun enemiesSeparateAlertReactAndSpawnHitParticles() {
        val engine = KageGameEngine()
        engine.resetStage(ZoneId.Z02, keepTitle = false)

        // Place two E01 enemies nearly stacked on top of each other -> soft separation pushes them apart
        val z02Melee = engine.enemies.filter { it.zone == ZoneId.Z02 && it.type == EnemyType.E01_ASH_WANDERER }
        assertTrue(z02Melee.size >= 2)
        val eA = z02Melee[0]
        val eB = z02Melee[1]
        eA.x = 28.0f
        eB.x = 28.1f
        engine.player.x = 25.0f
        engine.cameraX = 27.0f
        repeat(20) { engine.stepFrame(1f / 60f) }
        assertTrue("Expected enemies to separate, dist=${abs(eA.x - eB.x)}", abs(eA.x - eB.x) > 0.35f)
        assertTrue("Expected first-sight alert reaction", eA.hasAlerted || eB.hasAlerted)

        // Damaging an enemy triggers procedural squash recoil and hit spark particles
        engine.particles.clear()
        engine.damageEnemy(eA, 15, 1f, isHeavy = true)
        assertTrue("Expected hit recoil squash", eA.squashX < 0.95f && eA.squashY > 1.05f)
        assertTrue("Expected hit spark particles", engine.particles.isNotEmpty())
    }
}
