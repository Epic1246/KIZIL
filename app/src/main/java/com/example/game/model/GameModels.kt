package com.example.game.model

import androidx.compose.ui.graphics.Color
import com.example.game.i18n.GameLanguage

/**
 * Locked on user-chosen "3. Keskin İvme" (whip ease-in cubic curve)
 * with 4 selectable attack speed presets to pick the ideal tempo.
 */
enum class AttackSpeedPreset(
    val code: String,
    val label: String,
    val description: String,
    val speedMultiplier: Float
) {
    FLUID(
        code = "1",
        label = "Akıcı",
        description = "Keskin İvme • 1.25x dengeli hızlı tempo",
        speedMultiplier = 1.25f
    ),
    FAST(
        code = "2",
        label = "Hızlı",
        description = "Keskin İvme • 1.48x refleks odaklı tempo",
        speedMultiplier = 1.48f
    ),
    VERY_FAST(
        code = "3",
        label = "Çok Hızlı",
        description = "Keskin İvme • 1.75x agresif kılıç hızı",
        speedMultiplier = 1.75f
    ),
    LIGHTNING(
        code = "4",
        label = "Şimşek",
        description = "Keskin İvme • 2.05x yıldırım temposu",
        speedMultiplier = 2.05f
    );

    val impactProgress: Float get() = 0.82f

    fun windupDuration(hit: SwordHitSpec, phase: Int, speedOverride: Float? = null): Float {
        val phaseMul = if (phase >= 2) 0.90f else 1.0f
        val speed = speedOverride ?: speedMultiplier
        return (hit.windupSec * phaseMul * 0.36f / speed).coerceAtLeast(0.075f)
    }

    fun swingDuration(hit: SwordHitSpec, phase: Int, speedOverride: Float? = null): Float {
        val phaseMul = if (phase >= 2) 0.90f else 1.0f
        val speed = speedOverride ?: speedMultiplier
        return (hit.activeSec * phaseMul * 3.45f / speed).coerceAtLeast(0.145f)
    }

    /** Keskin İvme (Whip Ease-In Cubic): glides visibly at start, snaps sharply at contact. */
    fun applyCurve(tRaw: Float): Float {
        val t = tRaw.coerceIn(0f, 1f)
        return t * t * t
    }
}

enum class ScreenMode {
    TITLE,
    TUTORIAL,
    BOSS_INTRO,
    PLAYING,
    PAUSED,
    VICTORY,
    DEFEAT
}

enum class TutorialStep {
    PARRY_TIMING,
    PARRY_COMBO,
    ATTACK,
    JUMP_SHOCKWAVE,
    CROUCH_BEAM,
    DODGE_SWIPE,
    COMPLETE
}

data class TutorialState(
    val active: Boolean = false,
    val step: TutorialStep = TutorialStep.PARRY_TIMING,
    val stepProgress: Int = 0,
    val stepTarget: Int = 2,
    val stepTimer: Float = 0f,
    val beamCrouchHoldSec: Float = 0f,
    val lastCountedWaveId: Long = -1L,
    val currentRepCounted: Boolean = false,
    val feedbackText: String = "",
    val feedbackTimer: Float = 0f,
    val feedbackIsError: Boolean = false,
    val transitionTimer: Float = 0f
)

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
    DODGE_UP,
    DODGE_DOWN,
    CLOUD_ASCENT,
    SLOWMO_COUNTER,
    HURT,
    KNOCKDOWN_STUN,
    MIND_CONTROLLED,
    DEAD
}

enum class BossType(val orderNumber: Int) {
    CRIMSON_RONIN(1),
    WHITE_KUNOICHI(2),
    MIND_READER(3),
    CELESTIAL_ANGEL(4),
    COSMIC_ENTITY(5)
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
    FRENZY_99,
    CLONE_STORM_100,
    MIND_INTRO_THINK,
    MIND_READ_STANCE,
    MIND_BOSS_BLOCK,
    MIND_MIRROR_JUMP,
    MIND_MIRROR_CROUCH,
    MIND_MIRROR_DODGE_LEFT,
    MIND_MIRROR_DODGE_RIGHT,
    MIND_KNOCKDOWN_STUN,
    MIND_REPLAY_INTRO,
    MIND_REPLAY_EXECUTE,
    MIND_CONTROL_INTRO,
    ANGEL_FLIGHT_SWOOP,
    ANGEL_VANISH_SLOWMO,
    ANGEL_CLOUD_ASCENT,
    ANGEL_CLOUD_FALL,
    COSMIC_GIANT_GROW,
    COSMIC_GIANT_STOMP,
    COSMIC_GIANT_HAND_SLAM,
    COSMIC_GIANT_BREATHER,
    COSMIC_GIANT_SWORD_FINALE,
    COSMIC_STARFALL_HELL,
    COSMIC_RIFT_GAUNTLET,
    STAGGERED,
    DEFEATED
}

enum class SwordSwingStyle {
    OVERHEAD_CHOP,
    DIAGONAL_DOWN,
    HIGH_ARC_CLEAVE,
    QUICK_THRUST,
    REVERSE_UP,
    HORIZONTAL_SWEEP,
    HEAVY_FINISHER
}

enum class AttackCategory {
    PARRYABLE_SWORD,
    UNBLOCKABLE,
    JUMP_SHOCKWAVE,
    CROUCH_BEAM,
    ANGEL_FLIGHT_SWOOP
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
    val contactY: Float,
    val isFrenzyHit: Boolean = false,
    val attackerX: Float = contactX,
    val fromClone: Boolean = false,
    val sourceId: Long = 0L,
    val isGiantSwordFinale: Boolean = false,
    val fromQuadFighterIndex: Int = -1
)

enum class FlyingKickPhase {
    TELEGRAPH,
    DIVING,
    RECOVERY
}

enum class FlyingKickType {
    OVERHEAD_DIVE,
    SIDE_HIGH_KICK,
    SIDE_LOW_SWEEP
}

data class FlyingKickClone(
    val id: Long,
    val index: Int,
    val slotIndex: Int = index,
    val kickType: FlyingKickType = FlyingKickType.OVERHEAD_DIVE,
    val startX: Float,
    val startY: Float,
    val targetX: Float,
    val targetY: Float,
    val x: Float,
    val y: Float,
    val facing: Float,
    val angleDeg: Float,
    val phase: FlyingKickPhase = FlyingKickPhase.TELEGRAPH,
    val timer: Float = 0f,
    val telegraphDur: Float = 0.24f,
    val diveDur: Float = 0.20f,
    val hasHitPlayer: Boolean = false,
    val dodgedByPlayer: Boolean = false
)

data class TwinCloneState(
    val active: Boolean = false,
    val x: Float = -180f,
    val y: Float = 0f,
    val facing: Float = 1f,
    val attacking: Boolean = false,
    val hitSubPhase: HitSubPhase = HitSubPhase.WINDUP,
    val hitSubTimer: Float = 0f,
    val currentStyle: SwordSwingStyle = SwordSwingStyle.DIAGONAL_DOWN,
    val currentHit: SwordHitSpec? = null,
    val hitIndex: Int = 0,
    val totalComboHits: Int = 1,
    val hitEvaluated: Boolean = false,
    val pendingStartDelay: Float = 0f,
    val attackCooldown: Float = 0.65f,
    val telegraphGlintAlpha: Float = 0f,
    val parryRecoilTimer: Float = 0f,
    val parryRecoilDuration: Float = 0.12f,
    val hurtFlashTimer: Float = 0f,
    val splitOriginX: Float = 0f,
    val sash: List<ScarfNode> = List(7) { ScarfNode(-180f - it * 11f, 88f) }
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
    val aimTargetX: Float = 0f,
    val aimTargetY: Float = 124f,
    val aimingAirborne: Boolean = false,
    val halfThickness: Float = 30f,
    val chargeProgress: Float = 0f,
    val fireProgress: Float = 0f,
    val hasHitPlayer: Boolean = false
)

enum class ParticleKind {
    SPARK,
    DUST,
    BLOOD_DROP,
    BLOOD_MIST
}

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
    val isSpark: Boolean = true,
    val kind: ParticleKind = if (isSpark) ParticleKind.SPARK else ParticleKind.DUST
)

data class ParryMetallicFlash(
    val x: Float,
    val y: Float,
    val life: Float,
    val maxLife: Float,
    val scale: Float = 1f,
    val angleDeg: Float = 0f
)

data class BloodStain(
    val x: Float,
    val radiusX: Float,
    val life: Float,
    val maxLife: Float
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
    val x: Float = -165f,
    val y: Float = 0f,
    val vx: Float = 0f,
    val vy: Float = 0f,
    val facing: Float = 1f,
    val hp: Int = 100,
    val maxHp: Int = 100,
    val action: PlayerAction = PlayerAction.IDLE,
    val actionTimer: Float = 0f,
    val actionDuration: Float = 0.01f,
    val crouchHeld: Boolean = false,
    val parryWindowTimer: Float = 0f,
    val parryCooldownTimer: Float = 0f,
    val iFramesTimer: Float = 0f,
    val hurtFlashTimer: Float = 0f,
    val healFlashTimer: Float = 0f,
    val attackHitDealt: Boolean = false,
    val queuedAttack: Boolean = false,
    val attackStartX: Float = -165f,
    val attackTargetX: Float = -165f,
    val attackStartY: Float = 0f,
    val attackTargetY: Float = 0f,
    val counterComboHits: Int = 0,
    val counterSlashStage: Int = 0,
    val counterStartX: Float = 0f,
    val counterTargetX: Float = 0f,
    val scarf: List<ScarfNode> = List(8) { ScarfNode(-165f - it * 11f, 134f) },
    val sash: List<ScarfNode> = List(6) { ScarfNode(-165f - it * 9f, 84f) }
)

data class BossState(
    val x: Float = 165f,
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
    val attackCooldown: Float = 0.45f,
    val lastSpecialId: String = "",
    val hurtFlashTimer: Float = 0f,
    val parryRecoilTimer: Float = 0f,
    val parryRecoilDuration: Float = 0.13f,
    val telegraphGlintAlpha: Float = 0f,
    val dangerWarningAlpha: Float = 0f,
    val skyLeapStage: SkyLeapStage = SkyLeapStage.CROUCH,
    val skyLeapRemainingChain: Int = 0,
    val skyLeapTotalChain: Int = 1,
    val beamFireDuration: Float = 0.68f,
    val beamExtended: Boolean = false,
    val frenzy99Triggered: Boolean = false,
    val frenzyIntroActive: Boolean = false,
    val frenzyIntroTimer: Float = 0f,
    val frenzyHitIndex: Int = 0,
    val frenzyTotalHits: Int = 99,
    val frenzyHitTimer: Float = 0f,
    val frenzyCurrentStrikeDur: Float = 0.46f,
    val frenzyParriedCount: Int = 0,
    val cloneStormTriggered: Boolean = false,
    val slideDashTimer: Float = 0f,
    val slideDashDuration: Float = 0.14f,
    val slideStartX: Float = 0f,
    val slideTargetX: Float = 0f,
    val cloak: List<ScarfNode> = List(9) { ScarfNode(165f + it * 13f, 152f) }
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

enum class ControlInput {
    TAP_LEFT,
    TAP_RIGHT,
    SWIPE_UP,
    SWIPE_DOWN,
    SWIPE_LEFT,
    SWIPE_RIGHT
}

enum class ControlAction {
    PARRY,
    ATTACK,
    JUMP,
    CROUCH,
    DODGE_LEFT,
    DODGE_RIGHT
}

fun defaultControlMapping(): Map<ControlInput, ControlAction> = mapOf(
    ControlInput.TAP_LEFT to ControlAction.PARRY,
    ControlInput.TAP_RIGHT to ControlAction.ATTACK,
    ControlInput.SWIPE_UP to ControlAction.JUMP,
    ControlInput.SWIPE_DOWN to ControlAction.CROUCH,
    ControlInput.SWIPE_LEFT to ControlAction.DODGE_LEFT,
    ControlInput.SWIPE_RIGHT to ControlAction.DODGE_RIGHT
)

enum class MindMoveKind {
    ATTACK_1,
    ATTACK_2,
    ATTACK_3,
    AIR_SLASH,
    JUMP,
    CROUCH,
    DODGE_LEFT,
    DODGE_RIGHT;

    val isAttack: Boolean
        get() = this == ATTACK_1 || this == ATTACK_2 || this == ATTACK_3 || this == AIR_SLASH
}

data class MindRecordedMove(
    val kind: MindMoveKind,
    val delayBeforeSec: Float
)

data class MindReaderState(
    val readLagSec: Float = 0f,
    val attackLagSec: Float = 0f,
    val movementLagSec: Float = 0f,
    val hasMixupBeforeLag: Boolean = false,
    val hitsTakenSinceReplay: Int = 0,
    val hitsRequiredForReplay: Int = 1,
    val pendingMindControlAfterKnockdown: Boolean = false,
    val mindControlHitsCompleted: Int = 0,
    val mindControlFinaleStaggerUnlocked: Boolean = false,
    val recordedMoves: List<MindRecordedMove> = emptyList(),
    val replayQueue: List<MindRecordedMove> = emptyList(),
    val replayIndex: Int = 0,
    val replayStepTimer: Float = 0f,
    val replayStepDuration: Float = 0.28f,
    val replayCurrentMove: MindMoveKind? = null,
    val replayHitEvaluated: Boolean = false,
    val pendingBlockTimer: Float = -1f,
    val pendingMirrorMove: MindMoveKind? = null,
    val pendingMirrorTimer: Float = -1f,
    val mindControlTriggered: Boolean = false,
    val mindControlActive: Boolean = false,
    val mindControlStage: Int = 0, // 0=none, 1=trembling, 2=dropped sword + agony, 3=active scrambled controls
    val controlMapping: Map<ControlInput, ControlAction> = defaultControlMapping(),
    val scrambleGeneration: Int = 0,
    val lastPlayerInputWorldTime: Float = -10f
)

enum class AngelFlightPhase {
    NONE,
    WINDUP,
    DASHING,
    RECOVERY
}

data class AngelBossState(
    val invisible: Boolean = false,
    val opacity: Float = 1f,
    val shimmerTimer: Float = 0f,
    val distantFlickerTimer: Float = 0f,
    val distantFlickerDuration: Float = 0.44f,
    val distantFlickerCooldown: Float = 5.2f,
    val cloudArenaActive: Boolean = false,
    val cloudBlend: Float = 0f,
    val updraftIntensity: Float = 0f,
    val phase3Triggered: Boolean = false,
    val cloudFallTriggered: Boolean = false,
    val flightPhase: AngelFlightPhase = AngelFlightPhase.NONE,
    val flightAxisVertical: Boolean = false,
    val flightTimer: Float = 0f,
    val flightTelegraphDur: Float = 0.78f,
    val flightDashDur: Float = 0.36f,
    val flightRecoveryDur: Float = 0.24f,
    val flightStartX: Float = 0f,
    val flightStartY: Float = 0f,
    val flightTargetX: Float = 0f,
    val flightTargetY: Float = 0f,
    val flightAimX: Float = 0f,
    val flightAimY: Float = 0f,
    val flightHitPlayer: Boolean = false,
    val flightDodgedByPlayer: Boolean = false,
    val flightCuePlayed: Boolean = false,
    val flightChainRemaining: Int = 0,
    val swordCuePlayedForHitIndex: Int = -1,
    val cloudAttackToggle: Int = 0
)

data class CosmicFallingStar(
    val id: Long,
    val x: Float,
    val y: Float,
    val vx: Float,
    val vy: Float,
    val radius: Float = 17f,
    val colorKind: Int = 0, // 0=cyan-star, 1=gold-supernova, 2=violet-meteor
    val hasHitPlayer: Boolean = false
)

enum class CosmicRiftStage {
    IDLE,
    ENTER_DROP,
    FIRST_WAVE_WAIT,
    ACTIVE_ATTACK,
    EXIT_PULL
}

enum class CosmicRiftAttackKind(
    val sourceBoss: BossType,
    val displayLabel: String,
    val isFinalPhaseShortened: Boolean = false
) {
    KARAN_P1_SWORD(BossType.CRIMSON_RONIN, "KARAN • FAZ I"),
    KARAN_P2_UNBLOCKABLE(BossType.CRIMSON_RONIN, "KARAN • KIZIL İNFAZ"),
    KARAN_P2_SKY_LEAP(BossType.CRIMSON_RONIN, "KARAN • GÖK ÇÖKÜŞÜ"),
    KARAN_P2_LONG_BEAM(BossType.CRIMSON_RONIN, "KARAN • KIZIL IŞIN"),
    KARAN_P3_MINI_FRENZY(BossType.CRIMSON_RONIN, "KARAN • KISA HİDDET", isFinalPhaseShortened = true),
    YUKINA_P1_SWORD(BossType.WHITE_KUNOICHI, "YUKİNA • FAZ I"),
    YUKINA_P2_TWIN_PINCER(BossType.WHITE_KUNOICHI, "YUKİNA • İKİZ GÖLGE"),
    YUKINA_P3_MINI_CLONE_STORM(BossType.WHITE_KUNOICHI, "YUKİNA • KISA KLON FIRTINASI", isFinalPhaseShortened = true),
    YOMI_MIRROR_BLITZ(BossType.MIND_READER, "YOMİ • ZİHİN YANKISI", isFinalPhaseShortened = true),
    SERAF_P1_FLIGHT_SWOOP(BossType.CELESTIAL_ANGEL, "SERAF • GÖK DALIŞI"),
    SERAF_MINI_INVISIBLE_SWORD(BossType.CELESTIAL_ANGEL, "SERAF • KISA GÖRÜNMEZ İLAHİ", isFinalPhaseShortened = true)
}

enum class CosmicGiantSwordStage {
    NONE,
    DRAW,
    WINDUP,
    STRIKE,
    RECOVERY,
    TIRED,
    SHRINK_FLY
}

enum class CosmicQuadStage {
    NONE,
    OPENING_PORTALS,
    DROPPING,
    ASSAULT_15S,
    ALL_TIRED,
    MAIN_BOSS_DROP
}

data class QuadRiftFighter(
    val bossType: BossType,
    val portalX: Float,
    val homeX: Float,
    val x: Float,
    val y: Float = 475f,
    val facing: Float = -1f,
    val isActiveAttacker: Boolean = false,
    val hitSubPhase: HitSubPhase = HitSubPhase.WINDUP,
    val hitSubTimer: Float = 0f,
    val currentStyle: SwordSwingStyle = SwordSwingStyle.OVERHEAD_CHOP,
    val currentHit: SwordHitSpec? = null,
    val hitEvaluated: Boolean = false,
    val telegraphGlintAlpha: Float = 0f,
    val parryRecoilTimer: Float = 0f,
    val parryRecoilDuration: Float = 0.13f,
    val dashStartX: Float = homeX,
    val dashTargetX: Float = homeX,
    val isTired: Boolean = false
)

data class CosmicEntityState(
    val giantScale: Float = 1f,
    val giantStompCount: Int = 0,
    val giantStompsBeforeBreather: Int = 4,
    val giantStompStage: SkyLeapStage = SkyLeapStage.CROUCH,
    val giantTargetX: Float = 0f,
    val giantStompHitPlayer: Boolean = false,
    val giantHandSlamStage: Int = 0, // 0=windup raise, 1=slam down, 2=recovery
    val giantHandSlamRemaining: Int = 0,
    val giantHandSlamDoneInCycle: Boolean = false,
    val giantHandSlamTargetX: Float = 0f,
    // Phase 3 Finale (right before Phase 4): Giant Sword Random-Delay Reflex Strikes -> Tired -> Shrink & Fly into Phase 4!
    val giantSwordFinaleTriggered: Boolean = false,
    val giantSwordStage: CosmicGiantSwordStage = CosmicGiantSwordStage.NONE,
    val giantSwordStageTimer: Float = 0f,
    val giantSwordWindupDuration: Float = 1.5f,
    val giantSwordStrikesDone: Int = 0,
    val giantSwordTotalStrikes: Int = 4,
    val giantSwordHitEvaluated: Boolean = false,
    val giantSwordLastWindupSec: Float = 0f,
    val giantSwordObservedWindups: List<Float> = emptyList(),
    val phaseSlowMoTimer: Float = 0f,
    val phaseSlowMoDuration: Float = 0f,
    val phase3Triggered: Boolean = false,
    val phase4Triggered: Boolean = false,
    val phase5Triggered: Boolean = false,
    val phase5CompletedStagger: Boolean = false,
    // Phase 4: Ultra-far zoom-out Falling Star Bullet Hell (long & intense!)
    val starfallActive: Boolean = false,
    val starfallTimer: Float = 0f,
    val starfallDuration: Float = 24.0f,
    val starfallSpawnAccum: Float = 0f,
    val starfallWaveIndex: Int = 0,
    val starfallStars: List<CosmicFallingStar> = emptyList(),
    // Phase 5: Overhead Ceiling Dimensional Rift Portal (drops boss fast from ceiling -> pulls back up into ceiling!)
    val riftActive: Boolean = false,
    val riftQueue: List<CosmicRiftAttackKind> = emptyList(),
    val riftWaveIndex: Int = 0,
    val riftStage: CosmicRiftStage = CosmicRiftStage.IDLE,
    val riftStageTimer: Float = 0f,
    val riftPortalOpen: Float = 0f,
    val riftPortalX: Float = 185f,
    val riftPortalY: Float = 470f,
    val riftExitStartX: Float = 185f,
    val riftExitStartY: Float = 0f,
    val riftTransitionTimer: Float = 0f,
    val riftCurrentBoss: BossType? = null,
    val riftCurrentKind: CosmicRiftAttackKind? = null,
    // Phase 5 Climax: 4 simultaneous overhead portals -> 4 bosses drop together -> 15s zero-wait sequential assault -> all tired -> main boss drop -> 10s stagger!
    val quadStage: CosmicQuadStage = CosmicQuadStage.NONE,
    val quadStageTimer: Float = 0f,
    val quadAssaultTimer: Float = 0f,
    val quadAssaultDuration: Float = 15.0f,
    val quadPortalOpen: Float = 0f,
    val quadFighters: List<QuadRiftFighter> = emptyList(),
    val quadActiveAttackerIndex: Int = 0,
    val quadRelayStrikesCount: Int = 0,
    val quadMainDropStartX: Float = 0f,
    val quadMainDropStartY: Float = 360f,
    val quadMainDropTargetX: Float = 185f
)

data class CombatSnapshot(
    val screenMode: ScreenMode = ScreenMode.TITLE,
    val bossType: BossType = BossType.CRIMSON_RONIN,
    val bossTitle: String = "KIZIL RONİN",
    val bossName: String = "KARAN",
    val bossTotalPhases: Int = 3,
    val bossPhase2ThresholdRatio: Float = 0.56f,
    val bossPhase3ThresholdRatio: Float? = 0.18f,
    val bossPhase4ThresholdRatio: Float? = null,
    val bossPhase5ThresholdRatio: Float? = null,
    val player: PlayerState = PlayerState(),
    val boss: BossState = BossState(),
    val pendingImpacts: List<PendingImpact> = emptyList(),
    val twinClone: TwinCloneState? = null,
    val twinCloneTrail: List<SlashTrailPoint> = emptyList(),
    val flyingKickClones: List<FlyingKickClone> = emptyList(),
    val cloneStormIntroActive: Boolean = false,
    val cloneStormIntroTimer: Float = 0f,
    val cloneStormMaterializedCount: Int = 0,
    val cloneStormSpawnedCount: Int = 0,
    val cloneStormCompletedCount: Int = 0,
    val cloneStormTotal: Int = 100,
    val mindReader: MindReaderState = MindReaderState(),
    val angel: AngelBossState = AngelBossState(),
    val cosmic: CosmicEntityState = CosmicEntityState(),
    val shockwaves: List<Shockwave> = emptyList(),
    val beam: ArcaneBeamState = ArcaneBeamState(),
    val particles: List<Particle> = emptyList(),
    val ambientEmbers: List<Particle> = emptyList(),
    val parryFlashes: List<ParryMetallicFlash> = emptyList(),
    val bloodStains: List<BloodStain> = emptyList(),
    val playerTrail: List<SlashTrailPoint> = emptyList(),
    val bossTrail: List<SlashTrailPoint> = emptyList(),
    val callouts: List<FloatingCallout> = emptyList(),
    val camera: CameraState = CameraState(),
    val stats: CombatStats = CombatStats(),
    val timeScale: Float = 1f,
    val slowMoOverlayAlpha: Float = 0f,
    val eclipseFactor: Float = 0f,
    val frenzyTerrorFactor: Float = 0f,
    val phase2BannerTimer: Float = 0f,
    val phaseBannerTitle: String = "",
    val phaseBannerSubtitle: String = "",
    val controlHintAlpha: Float = 1f,
    val soundEnabled: Boolean = true,
    val worldTime: Float = 0f,
    val parryFlashAlpha: Float = 0f,
    val playerDamageVignette: Float = 0f,
    val leftZonePulse: Float = 0f,
    val rightZonePulse: Float = 0f,
    val attackSpeedPreset: AttackSpeedPreset = AttackSpeedPreset.FLUID,
    val unlockedBossCount: Int = 1,
    val tutorialCompleted: Boolean = false,
    val tutorial: TutorialState = TutorialState(),
    val bossIntroTimer: Float = 0f,
    val bossIntroDuration: Float = 1.85f,
    val hardMode: Boolean = false,
    val language: GameLanguage = GameLanguage.TR
) {
    val pendingImpact: PendingImpact?
        get() = pendingImpacts.minByOrNull { it.remainingSec }
}

sealed interface CombatSoundEvent {
    data object PlayerSwing : CombatSoundEvent
    data object PlayerHit : CombatSoundEvent
    data object BossSwing : CombatSoundEvent
    data class ParryClang(val chainIndex: Int) : CombatSoundEvent
    data class FrenzyClash(val hitNumber: Int) : CombatSoundEvent
    data object FrenzyStart : CombatSoundEvent
    data object ParryWhiff : CombatSoundEvent
    data object SlowMoTrigger : CombatSoundEvent
    data object SlowMoFinisher : CombatSoundEvent
    data object UnblockableWarning : CombatSoundEvent
    data object ShockwaveSlam : CombatSoundEvent
    data object BeamCharge : CombatSoundEvent
    data object BeamFire : CombatSoundEvent
    data object BeamFireLong : CombatSoundEvent
    data object PlayerHurt : CombatSoundEvent
    data object DodgeWhoosh : CombatSoundEvent
    data object JumpWhoosh : CombatSoundEvent
    data object Phase2Roar : CombatSoundEvent
    data object ClonePoof : CombatSoundEvent
    data object ClonePop : CombatSoundEvent
    data object FlyingKickWhoosh : CombatSoundEvent
    data object AngelSwordCue : CombatSoundEvent
    data object AngelFlightCue : CombatSoundEvent
    data object AngelVanish : CombatSoundEvent
    data object AngelUpdraft : CombatSoundEvent
    data object CosmicSwordSwing : CombatSoundEvent
    data object CosmicGiantGrow : CombatSoundEvent
    data object CosmicGiantStomp : CombatSoundEvent
    data object CosmicMazeZap : CombatSoundEvent
    data object CosmicRiftOpen : CombatSoundEvent
}
