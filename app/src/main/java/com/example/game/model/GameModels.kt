package com.example.game.model

enum class ScreenMode {
    TITLE,
    PLAYING,
    PAUSED,
    DEFEAT,
    VICTORY
}

enum class ZoneId(val index: Int, val code: String, val displayName: String, val startX: Float) {
    Z01(0, "Z01", "Sepultura do Templo", 2.0f),
    Z02(1, "Z02", "Rua dos Ferreiros", 24.0f),
    Z03(2, "Z03", "Moinho das Águas", 48.0f),
    Z04(3, "Z04", "Santuário do Sino", 71.0f)
}

enum class StyleRank(
    val letter: String,
    val title: String,
    val minScore: Float,
    val colorArgb: Long
) {
    NONE("", "", 0f, 0xFFAAB7CCL),
    D("D", "FAÍSCA", 8f, 0xFFAAB7CCL),
    C("C", "CORTE", 26f, 0xFFB8794CL),
    B("B", "VENDAVAL", 48f, 0xFFEDB965L),
    A("A", "TEMPESTADE", 72f, 0xFF5DE7FFL),
    S("S", "TROVÃO", 90f, 0xFF915CD6L);

    companion object {
        fun fromScore(score: Float): StyleRank = when {
            score >= S.minScore -> S
            score >= A.minScore -> A
            score >= B.minScore -> B
            score >= C.minScore -> C
            score >= D.minScore -> D
            else -> NONE
        }
    }
}

enum class SfxEvent {
    SLASH_LIGHT,
    SLASH_HEAVY,
    SLASH_LAUNCHER,
    HIT_LIGHT,
    HIT_HEAVY,
    PARRY_PERFECT,
    GUARD_BLOCK,
    DASH,
    PERFECT_DODGE,
    POWER_LIGHTNING,
    BOSS_SLAM,
    BOSS_PHASE2,
    JUMP,
    LAND,
    HEAL,
    PLAYER_HURT,
    CHECKPOINT,
    ENEMY_DEATH,
    ARROW_SHOOT,
    ARROW_CUT,
    R01_COLLECT
}

enum class HapticCue {
    LIGHT_IMPACT,
    HEAVY_IMPACT,
    PARRY_PERFECT,
    BOSS_SLAM,
    PLAYER_HURT
}

enum class KageAction {
    IDLE,
    RUN,
    JUMP_RISE,
    JUMP_APEX,
    JUMP_FALL,
    LAND,
    DASH,
    ATTACK_1,
    ATTACK_2,
    ATTACK_3,
    HEAVY_SLASH,
    LAUNCHER,
    AIR_ATTACK_1,
    AIR_ATTACK_2,
    PLUNGE_FALL,
    PLUNGE_IMPACT,
    DASH_STRIKE,
    COUNTER_RIPOSTE,
    POWER_SLASH,
    PARRY_GUARD,
    PARRY_DEFLECT,
    HEAL,
    HURT,
    DEAD
}

data class InputState(
    var moveLeft: Boolean = false,
    var moveRight: Boolean = false,
    var moveUp: Boolean = false,
    var moveDown: Boolean = false,
    var jumpPressed: Boolean = false,
    var jumpReleased: Boolean = false,
    var attackPressed: Boolean = false,
    var heavyPressed: Boolean = false,
    var dashPressed: Boolean = false,
    var parryHeld: Boolean = false,
    var parryPressed: Boolean = false,
    var powerPressed: Boolean = false,
    var healPressed: Boolean = false,
    var interactPressed: Boolean = false
)

data class PlayerState(
    var x: Float = 2.5f,
    var y: Float = 0f,
    var vx: Float = 0f,
    var vy: Float = 0f,
    var facingRight: Boolean = true,
    var onGround: Boolean = true,
    var action: KageAction = KageAction.IDLE,
    var actionTimer: Float = 0f,
    var animTimer: Float = 0f,
    var hp: Int = GameConstants.KAGE_MAX_HP,
    var maxHp: Int = GameConstants.KAGE_MAX_HP,
    var displayHp: Float = GameConstants.KAGE_MAX_HP.toFloat(),
    var energy: Float = 35f,
    var healCharges: Int = GameConstants.HEAL_MAX_CHARGES,
    var coyoteTimer: Float = 0f,
    var jumpBufferTimer: Float = 0f,
    var attackBufferTimer: Float = 0f,
    var heavyBufferTimer: Float = 0f,
    var dashBufferTimer: Float = 0f,
    var parryBufferTimer: Float = 0f,
    var powerBufferTimer: Float = 0f,
    var dashCooldown: Float = 0f,
    var airDashCharges: Int = GameConstants.AIR_DASH_MAX_CHARGES,
    var parryCooldown: Float = 0f,
    var powerCooldown: Float = 0f,
    var invulnTimer: Float = 0f,
    var perfectDodgeCooldown: Float = 0f,
    var comboStep: Int = 0,
    var airComboStep: Int = 0,
    var comboResetTimer: Float = 0f,
    var riposteWindowTimer: Float = 0f,
    var attackHitIds: MutableSet<Int> = mutableSetOf(),
    var comboCount: Int = 0,
    var comboDisplayTimer: Float = 0f,
    var maxComboReached: Int = 0,
    var perfectParries: Int = 0,
    var perfectDodges: Int = 0,
    var styleScore: Float = 0f,
    var styleDecayTimer: Float = 0f,
    var lastStyleMoveKey: String = "",
    var repeatMoveCount: Int = 0,
    var bestStyleRank: StyleRank = StyleRank.NONE,
    var lastMoveName: String = "",
    var lastMoveTimer: Float = 0f,
    var outOfCombatTimer: Float = 0f,
    // Procedural secondary motion & character reaction state
    var squashX: Float = 1f,
    var squashY: Float = 1f,
    var visualTiltDeg: Float = 0f,
    var hitFlashTimer: Float = 0f,
    var footstepTimer: Float = 0f
)

enum class EnemyType {
    E01_ASH_WANDERER,
    E02_PAPER_WATCHER,
    B01_ASH_GUARDIAN
}

enum class EnemyBehavior {
    IDLE,
    APPROACH,
    RETREAT,
    TELEGRAPH,
    ATTACK,
    RECOVER,
    HURT,
    STAGGER,
    DEAD
}

enum class BossAttackKind {
    SLAM,
    SWIPE,
    ASH_LINES
}

data class EnemyEntity(
    val id: Int,
    val type: EnemyType,
    val zone: ZoneId,
    var x: Float,
    var y: Float,
    var vx: Float = 0f,
    var vy: Float = 0f,
    var facingRight: Boolean = false,
    var hp: Int,
    val maxHp: Int,
    var displayHp: Float = hp.toFloat(),
    var behavior: EnemyBehavior = EnemyBehavior.IDLE,
    var stateTimer: Float = 0f,
    var telegraphDuration: Float = 0.45f,
    var animTimer: Float = 0f,
    var attackCooldown: Float = 0.6f,
    var backstepCooldown: Float = 0f,
    var hasDealtHit: Boolean = false,
    var hitFlashTimer: Float = 0f,
    var bossPhase: Int = 1,
    var bossAttackKind: BossAttackKind = BossAttackKind.SLAM,
    var bossComboCounter: Int = 0,
    var deathTimer: Float = 0f,
    // Procedural character reaction & anticipation state
    var squashX: Float = 1f,
    var squashY: Float = 1f,
    var visualTiltDeg: Float = 0f,
    var alertTimer: Float = 0f,
    var hasAlerted: Boolean = false,
    var stepDustTimer: Float = 0f
)

enum class ProjectileKind {
    E02_ARROW,
    KAGE_LIGHTNING_WAVE,
    B01_SHOCKWAVE,
    B01_ASH_PILLAR
}

data class ProjectileEntity(
    val id: Int,
    val kind: ProjectileKind,
    var x: Float,
    var y: Float,
    var vx: Float,
    val damage: Int,
    val fromPlayer: Boolean,
    var life: Float,
    val maxLife: Float,
    var radius: Float = 0.45f,
    var active: Boolean = true,
    var triggered: Boolean = false,
    val hitIds: MutableSet<Int> = mutableSetOf()
)

enum class VfxKind {
    SLASH_ARC_1,
    SLASH_ARC_2,
    SLASH_ARC_3,
    HEAVY_CLEAVE,
    LAUNCHER_UP_ARC,
    THRUST_STREAK,
    PLUNGE_TRAIL,
    ELECTRIC_SPARK,
    PARRY_RING,
    DASH_AFTERIMAGE,
    HIT_BLOOM,
    HEAL_PULSE,
    SHOCK_RING,
    DODGE_FLASH,
    FLOAT_TEXT
}

data class VfxEvent(
    val kind: VfxKind,
    var x: Float,
    var y: Float,
    val facingRight: Boolean = true,
    var age: Float = 0f,
    val duration: Float = 0.30f,
    val text: String = "",
    val colorArgb: Long = 0xFF5DE7FFL
)

enum class ParticleKind {
    SPARK,
    ASH_EMBER,
    DUST_PUFF,
    WATER_SPLASH,
    BLOOM_SHARD,
    HEAL_PETAL,
    RUBBLE,
    ELECTRIC_ARC
}

data class Particle(
    val kind: ParticleKind,
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    var age: Float = 0f,
    val life: Float = 0.45f,
    val size: Float = 0.08f,
    val gravity: Float = 16f,
    val drag: Float = 2.5f,
    val colorArgb: Long = 0xFF5DE7FFL
)

data class DashGhost(
    val x: Float,
    val y: Float,
    val facingRight: Boolean,
    val action: KageAction,
    var age: Float = 0f,
    val duration: Float = 0.22f,
    val colorArgb: Long = 0xFF5DE7FFL
)

data class DialogueBanner(
    val speaker: String,
    val text: String,
    var remainingSec: Float
)

data class HudSnapshot(
    val hp: Int = GameConstants.KAGE_MAX_HP,
    val maxHp: Int = GameConstants.KAGE_MAX_HP,
    val displayHp: Float = GameConstants.KAGE_MAX_HP.toFloat(),
    val energy: Float = 35f,
    val maxEnergy: Float = GameConstants.KAGE_MAX_ENERGY,
    val healCharges: Int = GameConstants.HEAL_MAX_CHARGES,
    val fps: Int = 60,
    val zone: ZoneId = ZoneId.Z01,
    val comboCount: Int = 0,
    val maxComboReached: Int = 0,
    val perfectParries: Int = 0,
    val perfectDodges: Int = 0,
    val styleRank: StyleRank = StyleRank.NONE,
    val styleScore: Float = 0f,
    val bestStyleRank: StyleRank = StyleRank.NONE,
    val lastMoveName: String = "",
    val isAirborne: Boolean = false,
    val canLauncher: Boolean = false,
    val canRiposte: Boolean = false,
    val dashReady: Boolean = true,
    val dashCooldownFrac: Float = 0f,
    val powerReady: Boolean = true,
    val powerCooldownFrac: Float = 0f,
    val parryReady: Boolean = true,
    val parryCooldownFrac: Float = 0f,
    val bossActive: Boolean = false,
    val bossHp: Int = 0,
    val bossDisplayHp: Float = 0f,
    val bossMaxHp: Int = GameConstants.B01_MAX_HP,
    val bossPhase: Int = 1,
    val bossStaggered: Boolean = false,
    val checkpointReached: Boolean = false,
    val r01Collected: Boolean = false,
    val nearR01: Boolean = false,
    val dialogue: DialogueBanner? = null,
    val statusToast: String? = null,
    val defeatedCount: Int = 0,
    val totalEnemies: Int = 0,
    val highBrightness: Boolean = false,
    val muted: Boolean = false,
    val screenMode: ScreenMode = ScreenMode.TITLE
)
