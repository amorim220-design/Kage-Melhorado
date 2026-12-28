package com.example.game.model

import kotlin.math.sqrt

/**
 * Exact gameplay & parallax parameters from KAGE_01 (Section 8) & KAGE_03 (Section 2).
 * Unit system: Kage standing height = 1.75 world units.
 */
object GameConstants {
    // Reference scale
    const val KAGE_HEIGHT = 1.75f
    const val KAGE_HALF_WIDTH = 0.42f
    const val WORLD_MIN_X = 0.6f
    const val WORLD_MAX_X = 95.5f

    // Kage locomotion (KAGE_03 Section 2)
    const val RUN_SPEED = 7.5f          // units/s
    const val WALK_SPEED = 3.2f         // units/s
    const val ACCEL_TIME = 0.12f        // seconds to full speed
    const val JUMP_HEIGHT = 2.1f        // units
    const val GRAVITY = 34.0f           // units/s^2
    val JUMP_VELOCITY: Float = sqrt(2f * GRAVITY * JUMP_HEIGHT)

    // Buffers & feel (KAGE_03 Section 1 & 2)
    const val INPUT_BUFFER_SEC = 0.14f  // 140 ms responsive buffer
    const val COYOTE_TIME_SEC = 0.11f   // 110 ms
    const val JUMP_BUFFER_SEC = 0.13f   // 130 ms
    const val JUMP_CUT_MULT = 0.50f     // Variable jump height on early button release

    // Dash & Air Dash (KAGE_03 Section 2)
    const val DASH_DISTANCE = 3.4f      // units
    const val DASH_DURATION = 0.20f     // seconds
    const val DASH_SPEED = DASH_DISTANCE / DASH_DURATION
    const val DASH_COOLDOWN = 0.38f     // seconds
    const val DASH_INVULN = 0.14f       // seconds (generous i-frames for crisp dodges)
    const val AIR_DASH_MAX_CHARGES = 1
    const val PERFECT_DODGE_ENERGY_GAIN = 8f
    const val PERFECT_DODGE_HITSTOP = 0.045f
    const val ARROW_CUT_ENERGY_GAIN = 6f

    // Parry & Guard (KAGE_03 Section 2)
    const val PARRY_WINDOW = 0.15f      // 150 ms perfect parry window
    const val PARRY_HOLD_MAX = 0.42f    // total guard stance duration on tap
    const val PARRY_COOLDOWN = 0.20f
    const val PARRY_ENERGY_GAIN = 10f
    const val GUARD_DAMAGE_MULT = 0.30f // 70% mitigation on regular guard block

    // Style Rank system (KAGE_01 Section 6: rewards variety & defense)
    const val STYLE_DECAY_DELAY = 3.2f
    const val STYLE_DECAY_RATE = 14f
    const val STYLE_MAX_SCORE = 100f

    // Enemy tactical spacing & VFX caps
    const val ENEMY_SEPARATION_DIST = 1.35f
    const val ENEMY_SEPARATION_FORCE = 4.4f
    const val MAX_PARTICLES = 180

    // Light 3-hit combo (KAGE_03 Section 2)
    val COMBO_DAMAGE = intArrayOf(10, 11, 15)
    val COMBO_DURATION = floatArrayOf(0.26f, 0.28f, 0.36f)
    const val COMBO_CHAIN_WINDOW = 0.38f
    const val LIGHT_HIT_ENERGY_GAIN = 5f
    const val ATTACK_RANGE = 2.40f

    // Expanded Katana Moveset (KAGE_01 Section 6 / KAGE_03 Section 2)
    const val HEAVY_DAMAGE = 25
    const val HEAVY_DURATION = 0.54f
    const val HEAVY_RANGE = 2.90f
    const val HEAVY_ENERGY_GAIN = 8f

    const val LAUNCHER_DAMAGE = 12
    const val LAUNCHER_DURATION = 0.40f
    const val LAUNCHER_ENEMY_VY = 10.6f
    const val LAUNCHER_KAGE_VY = 8.4f

    val AIR_COMBO_DAMAGE = intArrayOf(10, 14)
    val AIR_COMBO_DURATION = floatArrayOf(0.24f, 0.30f)

    const val PLUNGE_DAMAGE = 20
    const val PLUNGE_FALL_SPEED = -22.5f
    const val PLUNGE_IMPACT_DURATION = 0.24f
    const val PLUNGE_AOE_RADIUS = 2.75f

    const val DASH_STRIKE_DAMAGE = 14
    const val DASH_STRIKE_DURATION = 0.26f
    const val DASH_STRIKE_SPEED = 13.8f

    const val RIPOSTE_DAMAGE = 24
    const val RIPOSTE_DURATION = 0.30f
    const val RIPOSTE_WINDOW = 0.40f

    // Power P01: Corte Relâmpago (KAGE_01 Section 6)
    const val P01_ENERGY_COST = 15f
    const val P01_DAMAGE = 22
    const val P01_COOLDOWN = 0.75f
    const val P01_DURATION = 0.32f
    const val P01_PROJECTILE_SPEED = 17.0f

    // Vitality & Healing (KAGE_01 Section 6 / KAGE_03 Section 2)
    const val KAGE_MAX_HP = 100
    const val KAGE_MAX_ENERGY = 100f
    const val ENERGY_PASSIVE_CAP = 25f
    const val ENERGY_PASSIVE_RATE = 4.5f
    const val HEAL_AMOUNT = 35
    const val HEAL_MAX_CHARGES = 3
    const val HEAL_DURATION = 0.72f

    // Hitstop & feedback (KAGE_03 Section 2: 25-60 ms)
    const val HITSTOP_LIGHT = 0.032f
    const val HITSTOP_HEAVY = 0.056f
    const val HITSTOP_PARRY = 0.080f
    const val KAGE_HURT_INVULN = 0.58f

    // Enemy stats (KAGE_03 Section 2)
    const val E01_MAX_HP = 35
    const val E01_DAMAGE = 8
    const val E01_SPEED = 3.1f
    const val E01_TELEGRAPH = 0.38f
    const val E01_ATTACK_DUR = 0.22f
    const val E01_RECOVER = 0.52f

    const val E02_MAX_HP = 25
    const val E02_DAMAGE = 7
    const val E02_SPEED = 2.4f
    const val E02_TELEGRAPH = 0.52f
    const val E02_RECOVER = 0.85f
    const val E02_ARROW_SPEED = 11.5f

    // Boss B01 — Guardião de Cinzas (KAGE_03 Section 2)
    const val B01_MAX_HP = 350
    const val B01_PHASE2_THRESHOLD = 175
    const val B01_SPEED = 2.3f
    const val B01_SLAM_DAMAGE = 18
    const val B01_SWIPE_DAMAGE = 14
    const val B01_WAVE_DAMAGE = 12
    const val B01_ASH_LINE_DAMAGE = 13
    const val B01_STAGGER_DURATION = 1.65f

    // Parallax factors (KAGE_01 Section 8)
    const val PARALLAX_L00 = 0.05f
    const val PARALLAX_L01 = 0.18f
    const val PARALLAX_L02 = 0.35f
    const val PARALLAX_L03 = 0.65f
    const val PARALLAX_L04 = 1.00f
    const val PARALLAX_L05 = 1.12f

    // Zone boundaries in world units
    const val Z01_END = 22f
    const val Z02_END = 46f
    const val Z03_END = 70f
    const val CHECKPOINT_X = 71.5f
    const val BOSS_ARENA_TRIGGER_X = 77.5f
    const val BOSS_ARENA_MIN_X = 75.5f
    const val BOSS_ARENA_MAX_X = 95.0f
    const val R01_WORLD_X = 57.5f

    // Ground tile width in world units (1280x720 L04 tile mapped cleanly to 16 world units wide)
    const val L04_TILE_WIDTH = 16.0f

    // Sampled walkable top surface normalized Y (0..1) from real F01-L04 artwork (32 bins)
    val L04_SURFACE_SAMPLES = floatArrayOf(
        0.4528f, 0.4514f, 0.4611f, 0.4694f, 0.4722f, 0.4694f, 0.4542f, 0.4458f,
        0.4306f, 0.4153f, 0.4194f, 0.4153f, 0.4250f, 0.4306f, 0.4472f, 0.4778f,
        0.4958f, 0.5083f, 0.5139f, 0.5194f, 0.5153f, 0.5167f, 0.5125f, 0.4972f,
        0.4597f, 0.4306f, 0.4250f, 0.4208f, 0.4222f, 0.4194f, 0.4208f, 0.4208f
    )

    /**
     * Returns terrain elevation offset in world units (positive = higher ground)
     * matching the mirrored seamless L04 ground strip!
     */
    fun groundElevationAt(worldX: Float): Float {
        // Flatten gently inside the Boss Arena sanctuary (x >= 75.5) for clean boss combat readability
        val rawNormY = sampleL04NormY(worldX)
        val flatNormY = 0.455f
        val arenaBlend = ((worldX - 73.5f) / 3.0f).coerceIn(0f, 1f)
        val effectiveNormY = rawNormY * (1f - arenaBlend) + flatNormY * arenaBlend
        // Convert normalized image Y delta into world elevation (1 tile height = 9 world units)
        return (0.465f - effectiveNormY) * 9.0f
    }

    fun sampleL04NormY(worldX: Float): Float {
        val tileFloat = (worldX / L04_TILE_WIDTH).coerceAtLeast(0f)
        val tileIndex = tileFloat.toInt()
        var frac = tileFloat - tileIndex
        if (tileIndex % 2 == 1) {
            frac = 1f - frac // Mirror odd tiles for 100% seamless continuous terrain height!
        }
        val pos = (frac * (L04_SURFACE_SAMPLES.size - 1)).coerceIn(0f, (L04_SURFACE_SAMPLES.size - 1).toFloat())
        val idx0 = pos.toInt()
        val idx1 = (idx0 + 1).coerceAtMost(L04_SURFACE_SAMPLES.size - 1)
        val t = pos - idx0
        return L04_SURFACE_SAMPLES[idx0] * (1f - t) + L04_SURFACE_SAMPLES[idx1] * t
    }
}
