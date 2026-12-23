package com.example.game.model

import androidx.compose.ui.graphics.Color
import kotlin.math.PI
import kotlin.math.cos

enum class SwingCurveType {
    EASE_IN_QUAD,
    LINEAR_WEIGHTED,
    EASE_IN_CUBIC,
    EASE_IN_OUT_SINE
}

enum class StrikeTimingPreset(
    val code: String,
    val label: String,
    val description: String,
    val windupScale: Float,
    val swingScale: Float,
    val impactProgress: Float,
    val curveType: SwingCurveType
) {
    BALANCED_ARC(
        code = "1",
        label = "Dengeli Yay",
        description = "Kısa gerinme • Akıcı hızlanan vuruş yayı",
        windupScale = 0.44f,
        swingScale = 3.25f,
        impactProgress = 0.78f,
        curveType = SwingCurveType.EASE_IN_QUAD
    ),
    HEAVY_SWEEP(
        code = "2",
        label = "Ağır Savuruş",
        description = "Çok kısa gerinme • Uzun izlenebilir kılıç yolu",
        windupScale = 0.30f,
        swingScale = 4.45f,
        impactProgress = 0.80f,
        curveType = SwingCurveType.LINEAR_WEIGHTED
    ),
    WHIP_ACCEL(
        code = "3",
        label = "Keskin İvme",
        description = "Kısa gerinme • Başta yavaş sonda kırbaç hızı",
        windupScale = 0.40f,
        swingScale = 3.65f,
        impactProgress = 0.82f,
        curveType = SwingCurveType.EASE_IN_CUBIC
    ),
    FAST_RHYTHM(
        code = "4",
        label = "Hızlı Ritim",
        description = "Anlık gerinme • Sıkı ve yüksek tempolu vuruş",
        windupScale = 0.28f,
        swingScale = 2.55f,
        impactProgress = 0.76f,
        curveType = SwingCurveType.EASE_IN_OUT_SINE
    );

    fun windupDuration(hit: SwordHitSpec, phase: Int): Float {
        val phaseMul = if (phase >= 2) 0.90f else 1.0f
        return (hit.windupSec * phaseMul * windupScale).coerceAtLeast(0.11f)
    }

    fun swingDuration(hit: SwordHitSpec, phase: Int): Float {
        val phaseMul = if (phase >= 2) 0.90f else 1.0f
        return (hit.activeSec * phaseMul * swingScale).coerceAtLeast(0.24f)
    }

    fun applyCurve(tRaw: Float): Float {
        val t = tRaw.coerceIn(0f, 1f)
        return when (curveType) {
            SwingCurveType.EASE_IN_QUAD -> t * t
            SwingCurveType.LINEAR_WEIGHTED -> t * 0.62f + (t * t) * 0.38f
            SwingCurveType.EASE_IN_CUBIC -> t * t * t
            SwingCurveType.EASE_IN_OUT_SINE -> (-(cos(PI * t) - 1.0) / 2.0).toFloat()
        }
    }
}

enum class ScreenMode {
    TITLE,
    PLAYING,
    PAUSED,
    VICTORY,
    DEFEAT
}

enum class PlayerAction {
    IDLE,
    ATTACK_1,
    ATTACK_2,
    ATTACK_3,
    AIR_SLASH,
    PARRY_STANCE,
    PARRY_SUCCESS,
    PARRY_WHIFF,
    JUMP,
    CROUCH,
    DODGE_LEFT,
    DODGE_RIGHT,
    SLOWMO_COUNTER,
    HURT,
    DEAD
}

enum class BossAction {
    IDLE,
    APPROACH,
    RETREAT,
    SWORD_COMBO,
    UNBLOCKABLE_THRUST,
    SKY_LEAP_SLAM,
    ARCANE_BEAM,
    PHASE_TRANSITION,
    STAGGERED,
    DEFEATED
}

enum class SwordSwingStyle {
    OVERHEAD_CHOP,
    DIAGONAL_DOWN,
    REVERSE_UP,
    HORIZONTAL_SWEEP,
    HEAVY_FINISHER
}

enum class AttackCategory {
    PARRYABLE_SWORD,
    UNBLOCKABLE,
    JUMP_SHOCKWAVE,
    CROUCH_BEAM
}

data class SwordHitSpec(
    val windupSec: Float,
    val activeSec: Float,
    val damage: Int,
    val style: SwordSwingStyle,
    val lungeDistance: Float,
    val glintLeadSec: Float = 0.22f
)

data class BossPattern(
    val id: String,
    val displayName: String,
    val category: AttackCategory,
    val hits: List<SwordHitSpec> = emptyList(),
    val recoverySec: Float = 0.55f,
    val minPhase: Int = 1,
    val weightPhase1: Float = 1f,
    val weightPhase2: Float = 1f
)

data class PendingImpact(
    val damage: Int,
    val knockbackDir: Float,
    val hitIndex: Int,
    val totalHits: Int,
    val remainingSec: Float,
    val contactX: Float,
    val contactY: Float
)

data class Shockwave(
    val id: Long,
    val x: Float,
    val vx: Float,
    val width: Float = 54f,
    val height: Float = 76f,
    val life: Float = 1.6f,
    val maxLife: Float = 1.6f,
    val hasHitPlayer: Boolean = false
)

data class ArcaneBeamState(
    val active: Boolean = false,
    val charging: Boolean = false,
    val originX: Float = 0f,
    val direction: Float = -1f,
    val yCenter: Float = 124f,
    val halfThickness: Float = 30f,
    val chargeProgress: Float = 0f,
    val fireProgress: Float = 0f,
    val hasHitPlayer: Boolean = false
)

data class Particle(
    val x: Float,
    val y: Float,
    val vx: Float,
    val vy: Float,
    val size: Float,
    val color: Color,
    val life: Float,
    val maxLife: Float,
    val gravity: Float = 420f,
    val isSpark: Boolean = true
)

data class SlashTrailPoint(
    val x: Float,
    val y: Float,
    val baseX: Float,
    val baseY: Float,
    val life: Float,
    val maxLife: Float,
    val color: Color
)

data class FloatingCallout(
    val id: Long,
    val text: String,
    val x: Float,
    val y: Float,
    val color: Color,
    val life: Float,
    val maxLife: Float,
    val scale: Float = 1f
)

data class ScarfNode(
    val x: Float,
    val y: Float
)

data class PlayerState(
    val x: Float = -135f,
    val y: Float = 0f,
    val vx: Float = 0f,
    val vy: Float = 0f,
    val facing: Float = 1f,
    val hp: Int = 100,
    val maxHp: Int = 100,
    val action: PlayerAction = PlayerAction.IDLE,
    val actionTimer: Float = 0f,
    val actionDuration: Float = 0.01f,
    val parryWindowTimer: Float = 0f,
    val iFramesTimer: Float = 0f,
    val hurtFlashTimer: Float = 0f,
    val attackHitDealt: Boolean = false,
    val queuedAttack: Boolean = false,
    val counterComboHits: Int = 0,
    val counterSlashStage: Int = 0,
    val counterStartX: Float = 0f,
    val counterTargetX: Float = 0f,
    val scarf: List<ScarfNode> = List(7) { ScarfNode(-135f - it * 10f, 130f) }
)

data class BossState(
    val x: Float = 145f,
    val y: Float = 0f,
    val vx: Float = 0f,
    val vy: Float = 0f,
    val facing: Float = -1f,
    val hp: Int = 1600,
    val maxHp: Int = 1600,
    val phase: Int = 1,
    val action: BossAction = BossAction.IDLE,
    val actionTimer: Float = 0f,
    val actionDuration: Float = 0.6f,
    val activePattern: BossPattern? = null,
    val currentHitIndex: Int = 0,
    val hitSubPhase: HitSubPhase = HitSubPhase.WINDUP,
    val hitSubTimer: Float = 0f,
    val hitEvaluated: Boolean = false,
    val comboParriedCount: Int = 0,
    val attackCooldown: Float = 0.9f,
    val lastSpecialId: String = "",
    val hurtFlashTimer: Float = 0f,
    val telegraphGlintAlpha: Float = 0f,
    val dangerWarningAlpha: Float = 0f,
    val skyLeapStage: SkyLeapStage = SkyLeapStage.CROUCH,
    val cloak: List<ScarfNode> = List(8) { ScarfNode(145f + it * 12f, 148f) }
)

enum class HitSubPhase {
    WINDUP,
    ACTIVE,
    RECOVERY
}

enum class SkyLeapStage {
    CROUCH,
    ASCEND,
    APEX,
    SLAM,
    LANDED
}

data class CombatStats(
    val elapsedSec: Float = 0f,
    val perfectParries: Int = 0,
    val currentParryStreak: Int = 0,
    val maxParryStreak: Int = 0,
    val slowMoCounters: Int = 0,
    val dodges: Int = 0
)

data class CameraState(
    val x: Float = 0f,
    val y: Float = 95f,
    val zoom: Float = 1f,
    val shakeIntensity: Float = 0f,
    val shakeOffsetX: Float = 0f,
    val shakeOffsetY: Float = 0f
)

data class CombatSnapshot(
    val screenMode: ScreenMode = ScreenMode.TITLE,
    val bossTitle: String = "KIZIL RONİN",
    val bossName: String = "KARAN",
    val player: PlayerState = PlayerState(),
    val boss: BossState = BossState(),
    val pendingImpact: PendingImpact? = null,
    val shockwaves: List<Shockwave> = emptyList(),
    val beam: ArcaneBeamState = ArcaneBeamState(),
    val particles: List<Particle> = emptyList(),
    val ambientEmbers: List<Particle> = emptyList(),
    val playerTrail: List<SlashTrailPoint> = emptyList(),
    val bossTrail: List<SlashTrailPoint> = emptyList(),
    val callouts: List<FloatingCallout> = emptyList(),
    val camera: CameraState = CameraState(),
    val stats: CombatStats = CombatStats(),
    val timeScale: Float = 1f,
    val slowMoOverlayAlpha: Float = 0f,
    val eclipseFactor: Float = 0f,
    val phase2BannerTimer: Float = 0f,
    val controlHintAlpha: Float = 1f,
    val soundEnabled: Boolean = true,
    val worldTime: Float = 0f,
    val parryFlashAlpha: Float = 0f,
    val playerDamageVignette: Float = 0f,
    val leftZonePulse: Float = 0f,
    val rightZonePulse: Float = 0f,
    val strikeTimingPreset: StrikeTimingPreset = StrikeTimingPreset.BALANCED_ARC
)

sealed interface CombatSoundEvent {
    data object PlayerSwing : CombatSoundEvent
    data object PlayerHit : CombatSoundEvent
    data object BossSwing : CombatSoundEvent
    data class ParryClang(val chainIndex: Int) : CombatSoundEvent
    data object ParryWhiff : CombatSoundEvent
    data object SlowMoTrigger : CombatSoundEvent
    data object SlowMoFinisher : CombatSoundEvent
    data object UnblockableWarning : CombatSoundEvent
    data object ShockwaveSlam : CombatSoundEvent
    data object BeamCharge : CombatSoundEvent
    data object BeamFire : CombatSoundEvent
    data object PlayerHurt : CombatSoundEvent
    data object DodgeWhoosh : CombatSoundEvent
    data object JumpWhoosh : CombatSoundEvent
    data object Phase2Roar : CombatSoundEvent
}
