package com.example.game.render

import com.example.game.engine.CombatEngine
import com.example.game.model.*
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

data class Vec2(val x: Float, val y: Float)

/**
 * Local-space pose parameters (facing = +1 means right; renderer mirrors horizontally for -1).
 * All angles are in degrees where 0 = pointing right, +90 = pointing up, -90 = pointing down.
 */
data class StickPose(
    val hipOffsetX: Float = 0f,
    val hipHeight: Float = 84f,
    val torsoLeanDeg: Float = 8f,        // forward lean from vertical
    val headTiltDeg: Float = 0f,
    val frontShoulderDeg: Float = -35f,
    val frontElbowDeg: Float = 20f,
    val backShoulderDeg: Float = -115f,
    val backElbowDeg: Float = -45f,
    val frontHipDeg: Float = -68f,
    val frontKneeDeg: Float = -95f,
    val backHipDeg: Float = -118f,
    val backKneeDeg: Float = -132f,
    val swordAngleDeg: Float = 25f,      // blade direction from front hand
    val swordHeldByTwoHands: Boolean = false,
    val swordPlantedInGround: Boolean = false
)

data class SkeletonJoints(
    val pelvis: Vec2,
    val torsoMid: Vec2,
    val neck: Vec2,
    val head: Vec2,
    val frontElbow: Vec2,
    val frontHand: Vec2,
    val backElbow: Vec2,
    val backHand: Vec2,
    val frontKnee: Vec2,
    val frontFoot: Vec2,
    val backKnee: Vec2,
    val backFoot: Vec2,
    val swordHilt: Vec2,
    val swordTip: Vec2
)

object StickmanRig {

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t
    private fun easeOutCubic(t: Float): Float {
        val c = t.coerceIn(0f, 1f)
        val inv = 1f - c
        return 1f - inv * inv * inv
    }

    private fun easeInOutCubic(t: Float): Float {
        val c = t.coerceIn(0f, 1f)
        return if (c < 0.5f) 4f * c * c * c else 1f - (-2f * c + 2f).let { it * it * it } / 2f
    }

    private fun lerpPose(a: StickPose, b: StickPose, t: Float): StickPose {
        val c = t.coerceIn(0f, 1f)
        return StickPose(
            hipOffsetX = lerp(a.hipOffsetX, b.hipOffsetX, c),
            hipHeight = lerp(a.hipHeight, b.hipHeight, c),
            torsoLeanDeg = lerp(a.torsoLeanDeg, b.torsoLeanDeg, c),
            headTiltDeg = lerp(a.headTiltDeg, b.headTiltDeg, c),
            frontShoulderDeg = lerp(a.frontShoulderDeg, b.frontShoulderDeg, c),
            frontElbowDeg = lerp(a.frontElbowDeg, b.frontElbowDeg, c),
            backShoulderDeg = lerp(a.backShoulderDeg, b.backShoulderDeg, c),
            backElbowDeg = lerp(a.backElbowDeg, b.backElbowDeg, c),
            frontHipDeg = lerp(a.frontHipDeg, b.frontHipDeg, c),
            frontKneeDeg = lerp(a.frontKneeDeg, b.frontKneeDeg, c),
            backHipDeg = lerp(a.backHipDeg, b.backHipDeg, c),
            backKneeDeg = lerp(a.backKneeDeg, b.backKneeDeg, c),
            swordAngleDeg = lerp(a.swordAngleDeg, b.swordAngleDeg, c),
            swordHeldByTwoHands = if (c < 0.5f) a.swordHeldByTwoHands else b.swordHeldByTwoHands,
            swordPlantedInGround = if (c < 0.5f) a.swordPlantedInGround else b.swordPlantedInGround
        )
    }

    // ------------------------------------------------------------------------
    // HERO POSES
    // ------------------------------------------------------------------------

    private val heroIdleBase = StickPose(
        hipHeight = 82f,
        torsoLeanDeg = 12f,
        frontShoulderDeg = -48f,
        frontElbowDeg = 10f,
        backShoulderDeg = -74f,
        backElbowDeg = -8f,
        frontHipDeg = -64f,
        frontKneeDeg = -96f,
        backHipDeg = -120f,
        backKneeDeg = -128f,
        swordAngleDeg = 46f,
        swordHeldByTwoHands = true
    )

    private val heroParryGuard = StickPose(
        hipOffsetX = -6f,
        hipHeight = 76f,
        torsoLeanDeg = -4f,
        frontShoulderDeg = 22f,
        frontElbowDeg = 82f,
        backShoulderDeg = 12f,
        backElbowDeg = 68f,
        frontHipDeg = -58f,
        frontKneeDeg = -94f,
        backHipDeg = -124f,
        backKneeDeg = -132f,
        swordAngleDeg = 112f,
        swordHeldByTwoHands = true
    )

    private val heroParrySuccess = StickPose(
        hipOffsetX = -12f,
        hipHeight = 74f,
        torsoLeanDeg = -10f,
        frontShoulderDeg = 35f,
        frontElbowDeg = 96f,
        backShoulderDeg = 24f,
        backElbowDeg = 82f,
        frontHipDeg = -52f,
        frontKneeDeg = -92f,
        backHipDeg = -130f,
        backKneeDeg = -136f,
        swordAngleDeg = 124f,
        swordHeldByTwoHands = true
    )

    private val heroParryWhiff = StickPose(
        hipOffsetX = 4f,
        hipHeight = 80f,
        torsoLeanDeg = 20f,
        frontShoulderDeg = -68f,
        frontElbowDeg = -44f,
        backShoulderDeg = -128f,
        backElbowDeg = -105f,
        frontHipDeg = -70f,
        frontKneeDeg = -92f,
        backHipDeg = -112f,
        backKneeDeg = -122f,
        swordAngleDeg = -55f
    )

    private val heroCrouch = StickPose(
        hipOffsetX = 6f,
        hipHeight = 44f,
        torsoLeanDeg = 46f,
        headTiltDeg = -14f,
        frontShoulderDeg = -42f,
        frontElbowDeg = 14f,
        backShoulderDeg = -152f,
        backElbowDeg = -105f,
        frontHipDeg = -22f,
        frontKneeDeg = -114f,
        backHipDeg = -142f,
        backKneeDeg = -162f,
        swordAngleDeg = 12f
    )

    private val heroJumpRise = StickPose(
        hipHeight = 86f,
        torsoLeanDeg = 16f,
        frontShoulderDeg = 34f,
        frontElbowDeg = 72f,
        backShoulderDeg = -145f,
        backElbowDeg = -115f,
        frontHipDeg = -28f,
        frontKneeDeg = -124f,
        backHipDeg = -85f,
        backKneeDeg = -148f,
        swordAngleDeg = 140f
    )

    private val heroJumpFall = StickPose(
        hipHeight = 86f,
        torsoLeanDeg = 10f,
        frontShoulderDeg = 60f,
        frontElbowDeg = 95f,
        backShoulderDeg = 135f,
        backElbowDeg = 155f,
        frontHipDeg = -52f,
        frontKneeDeg = -112f,
        backHipDeg = -114f,
        backKneeDeg = -138f,
        swordAngleDeg = 155f
    )

    private val heroDodgeForward = StickPose(
        hipOffsetX = 14f,
        hipHeight = 66f,
        torsoLeanDeg = 38f,
        frontShoulderDeg = -145f,
        frontElbowDeg = -160f,
        backShoulderDeg = -155f,
        backElbowDeg = -168f,
        frontHipDeg = -34f,
        frontKneeDeg = -104f,
        backHipDeg = -144f,
        backKneeDeg = -154f,
        swordAngleDeg = -160f
    )

    private val heroDodgeBack = StickPose(
        hipOffsetX = -14f,
        hipHeight = 70f,
        torsoLeanDeg = -16f,
        frontShoulderDeg = -18f,
        frontElbowDeg = 22f,
        backShoulderDeg = -138f,
        backElbowDeg = -152f,
        frontHipDeg = -45f,
        frontKneeDeg = -96f,
        backHipDeg = -138f,
        backKneeDeg = -152f,
        swordAngleDeg = 28f
    )

    private val heroHurt = StickPose(
        hipOffsetX = -16f,
        hipHeight = 76f,
        torsoLeanDeg = -26f,
        headTiltDeg = -22f,
        frontShoulderDeg = -12f,
        frontElbowDeg = -52f,
        backShoulderDeg = -160f,
        backElbowDeg = -125f,
        frontHipDeg = -64f,
        frontKneeDeg = -84f,
        backHipDeg = -126f,
        backKneeDeg = -134f,
        swordAngleDeg = -45f
    )

    private val heroKnockdownFall = StickPose(
        hipOffsetX = -20f,
        hipHeight = 36f,
        torsoLeanDeg = -64f,
        headTiltDeg = -24f,
        frontShoulderDeg = -135f,
        frontElbowDeg = -155f,
        backShoulderDeg = -152f,
        backElbowDeg = -168f,
        frontHipDeg = -26f,
        frontKneeDeg = -58f,
        backHipDeg = -44f,
        backKneeDeg = -84f,
        swordAngleDeg = -152f
    )

    private val heroKnockdownGround = StickPose(
        hipOffsetX = -24f,
        hipHeight = 20f,
        torsoLeanDeg = -74f,
        headTiltDeg = -16f,
        frontShoulderDeg = -112f,
        frontElbowDeg = -96f,
        backShoulderDeg = -158f,
        backElbowDeg = -142f,
        frontHipDeg = -18f,
        frontKneeDeg = -44f,
        backHipDeg = -28f,
        backKneeDeg = -18f,
        swordAngleDeg = -162f
    )

    private val heroKnockdownRise = StickPose(
        hipOffsetX = -4f,
        hipHeight = 52f,
        torsoLeanDeg = 38f,
        headTiltDeg = -12f,
        frontShoulderDeg = -56f,
        frontElbowDeg = -78f,
        backShoulderDeg = -128f,
        backElbowDeg = -102f,
        frontHipDeg = -28f,
        frontKneeDeg = -112f,
        backHipDeg = -138f,
        backKneeDeg = -158f,
        swordAngleDeg = -72f
    )

    private val heroDead = StickPose(
        hipOffsetX = -24f,
        hipHeight = 20f,
        torsoLeanDeg = -78f,
        headTiltDeg = -15f,
        frontShoulderDeg = -160f,
        frontElbowDeg = -175f,
        backShoulderDeg = -145f,
        backElbowDeg = -160f,
        frontHipDeg = -12f,
        frontKneeDeg = -28f,
        backHipDeg = -20f,
        backKneeDeg = -10f,
        swordAngleDeg = -170f
    )

    fun computePlayerPose(
        player: PlayerState,
        worldTime: Float,
        mindControlStage: Int = 0,
        inCloudArena: Boolean = false
    ): StickPose {
        val breathe = sin(worldTime * 3.8f)
        val idle = heroIdleBase.copy(
            hipHeight = heroIdleBase.hipHeight + breathe * 2.5f,
            torsoLeanDeg = heroIdleBase.torsoLeanDeg + breathe * 2f,
            frontShoulderDeg = heroIdleBase.frontShoulderDeg + breathe * 4f,
            swordAngleDeg = heroIdleBase.swordAngleDeg + breathe * 3.5f
        )

        val t = (player.actionTimer / player.actionDuration.coerceAtLeast(0.01f)).coerceIn(0f, 1f)

        val basePose = when (player.action) {
            PlayerAction.IDLE -> idle
            PlayerAction.PARRY_STANCE -> lerpPose(idle, heroParryGuard, easeOutCubic(t * 2.5f))
            PlayerAction.PARRY_SUCCESS -> lerpPose(heroParrySuccess, idle, easeInOutCubic(t))
            PlayerAction.PARRY_WHIFF -> lerpPose(heroParryGuard, heroParryWhiff, easeOutCubic(t * 1.4f))
            PlayerAction.CROUCH -> {
                val enter = easeOutCubic((player.actionTimer / 0.11f).coerceIn(0f, 1f))
                val exit = if (t > 0.84f) (t - 0.84f) / 0.16f else 0f
                val crouched = lerpPose(idle, heroCrouch, enter)
                lerpPose(crouched, idle, exit)
            }
            PlayerAction.JUMP -> {
                val airPose = if (player.vy > 0f) heroJumpRise else heroJumpFall
                lerpPose(heroJumpRise, airPose, 0.65f)
            }
            PlayerAction.DODGE_LEFT -> {
                val isForward = player.facing < 0f
                val target = if (isForward) heroDodgeForward else heroDodgeBack
                lerpPose(target, idle, if (t > 0.72f) (t - 0.72f) / 0.28f else 0f)
            }
            PlayerAction.DODGE_RIGHT -> {
                val isForward = player.facing > 0f
                val target = if (isForward) heroDodgeForward else heroDodgeBack
                lerpPose(target, idle, if (t > 0.72f) (t - 0.72f) / 0.28f else 0f)
            }
            PlayerAction.DODGE_UP -> {
                val risePose = heroJumpRise.copy(
                    torsoLeanDeg = -14f,
                    headTiltDeg = -10f,
                    frontShoulderDeg = 68f,
                    frontElbowDeg = 104f,
                    swordAngleDeg = 92f
                )
                lerpPose(risePose, idle, if (t > 0.72f) (t - 0.72f) / 0.28f else 0f)
            }
            PlayerAction.DODGE_DOWN -> {
                val divePose = heroJumpFall.copy(
                    torsoLeanDeg = 28f,
                    headTiltDeg = 12f,
                    frontShoulderDeg = -96f,
                    frontElbowDeg = -126f,
                    swordAngleDeg = -132f
                )
                lerpPose(divePose, idle, if (t > 0.72f) (t - 0.72f) / 0.28f else 0f)
            }
            PlayerAction.CLOUD_ASCENT -> {
                val buffet = sin(worldTime * 22f)
                heroHurt.copy(
                    hipHeight = 84f + buffet * 4f,
                    torsoLeanDeg = -18f + buffet * 6f,
                    headTiltDeg = -14f + buffet * 5f,
                    frontShoulderDeg = 46f + buffet * 14f,
                    frontElbowDeg = 92f,
                    backShoulderDeg = -134f - buffet * 12f,
                    backElbowDeg = -102f,
                    frontHipDeg = -46f + buffet * 10f,
                    frontKneeDeg = -122f,
                    backHipDeg = -114f - buffet * 10f,
                    backKneeDeg = -146f,
                    swordAngleDeg = 126f + buffet * 10f
                )
            }
            PlayerAction.ATTACK_1 -> {
                // Sleek Iaijutsu low-hip flash draw: drops into crouched coil, then explodes across into a diagonal-horizontal lunge!
                val coil = idle.copy(
                    hipOffsetX = -10f,
                    hipHeight = 64f,
                    torsoLeanDeg = 32f,
                    headTiltDeg = -8f,
                    frontShoulderDeg = -132f,
                    frontElbowDeg = -112f,
                    backShoulderDeg = -84f,
                    backElbowDeg = -46f,
                    frontHipDeg = -34f,
                    frontKneeDeg = -116f,
                    backHipDeg = -136f,
                    backKneeDeg = -152f,
                    swordAngleDeg = -158f
                )
                val strike = idle.copy(
                    hipOffsetX = 24f,
                    hipHeight = 72f,
                    torsoLeanDeg = 28f,
                    headTiltDeg = -4f,
                    frontShoulderDeg = 26f,
                    frontElbowDeg = 18f,
                    backShoulderDeg = -164f,
                    backElbowDeg = -148f,
                    frontHipDeg = -42f,
                    frontKneeDeg = -96f,
                    backHipDeg = -148f,
                    backKneeDeg = -156f,
                    swordAngleDeg = 22f
                )
                val windFrac = CombatEngine.HERO_WINDUP_FRAC
                val endFrac = CombatEngine.HERO_SWING_END_FRAC
                when {
                    t < windFrac -> lerpPose(idle, coil, easeOutCubic(t / windFrac))
                    t < endFrac -> {
                        val s = CombatEngine.heroSwingNorm(t)
                        val curved = s * s * s
                        lerpPose(coil, strike, curved)
                    }
                    else -> lerpPose(strike, idle, easeInOutCubic((t - endFrac) / (1f - endFrac)))
                }
            }
            PlayerAction.ATTACK_2 -> {
                // Spinning Rising Reverse Crescent: coils low on front knee, then vaults upward with a soaring uppercut arc!
                val coil = idle.copy(
                    hipOffsetX = -6f,
                    hipHeight = 62f,
                    torsoLeanDeg = 26f,
                    frontShoulderDeg = -84f,
                    frontElbowDeg = -102f,
                    backShoulderDeg = -150f,
                    backElbowDeg = -124f,
                    frontHipDeg = -36f,
                    frontKneeDeg = -112f,
                    backHipDeg = -138f,
                    backKneeDeg = -150f,
                    swordAngleDeg = -142f
                )
                val strike = idle.copy(
                    hipOffsetX = 22f,
                    hipHeight = 94f,
                    torsoLeanDeg = -12f,
                    headTiltDeg = 10f,
                    frontShoulderDeg = 104f,
                    frontElbowDeg = 92f,
                    backShoulderDeg = -158f,
                    backElbowDeg = -170f,
                    frontHipDeg = -56f,
                    frontKneeDeg = -86f,
                    backHipDeg = -114f,
                    backKneeDeg = -148f,
                    swordAngleDeg = 118f
                )
                val windFrac = CombatEngine.HERO_WINDUP_FRAC
                val endFrac = CombatEngine.HERO_SWING_END_FRAC
                when {
                    t < windFrac -> lerpPose(idle, coil, easeOutCubic(t / windFrac))
                    t < endFrac -> {
                        val s = CombatEngine.heroSwingNorm(t)
                        val curved = s * s * s
                        lerpPose(coil, strike, curved)
                    }
                    else -> lerpPose(strike, idle, easeInOutCubic((t - endFrac) / (1f - endFrac)))
                }
            }
            PlayerAction.ATTACK_3 -> {
                // Leaping Crimson Cyclone Finisher: spring-loaded low coil -> dynamic hop-step -> dramatic two-handed cross-cleave!
                val coil = idle.copy(
                    hipOffsetX = -14f,
                    hipHeight = 60f,
                    torsoLeanDeg = -22f,
                    headTiltDeg = 8f,
                    frontShoulderDeg = 148f,
                    frontElbowDeg = 172f,
                    backShoulderDeg = 138f,
                    backElbowDeg = 160f,
                    frontHipDeg = -38f,
                    frontKneeDeg = -116f,
                    backHipDeg = -134f,
                    backKneeDeg = -154f,
                    swordAngleDeg = 198f,
                    swordHeldByTwoHands = true
                )
                val strike = idle.copy(
                    hipOffsetX = 30f,
                    hipHeight = 62f,
                    torsoLeanDeg = 42f,
                    headTiltDeg = -10f,
                    frontShoulderDeg = -34f,
                    frontElbowDeg = -40f,
                    backShoulderDeg = -40f,
                    backElbowDeg = -46f,
                    frontHipDeg = -30f,
                    frontKneeDeg = -104f,
                    backHipDeg = -152f,
                    backKneeDeg = -160f,
                    swordAngleDeg = -58f,
                    swordHeldByTwoHands = true
                )
                val windFrac = CombatEngine.HERO_WINDUP_FRAC
                val endFrac = CombatEngine.HERO_SWING_END_FRAC
                when {
                    t < windFrac -> lerpPose(idle, coil, easeOutCubic(t / windFrac))
                    t < endFrac -> {
                        val s = CombatEngine.heroSwingNorm(t)
                        val curved = s * s * s
                        val hopArc = sin(s * PI).toFloat() * 20f
                        val base = lerpPose(coil, strike, curved)
                        base.copy(hipHeight = base.hipHeight + hopArc)
                    }
                    else -> lerpPose(strike, idle, easeInOutCubic((t - endFrac) / (1f - endFrac)))
                }
            }
            PlayerAction.AIR_SLASH -> {
                // Agile aerial spinning crescent wheel!
                val coil = heroJumpRise.copy(
                    torsoLeanDeg = -18f,
                    frontShoulderDeg = 144f,
                    frontElbowDeg = 168f,
                    swordAngleDeg = 192f,
                    swordHeldByTwoHands = true
                )
                val strike = heroJumpFall.copy(
                    hipOffsetX = 16f,
                    torsoLeanDeg = 36f,
                    frontShoulderDeg = -44f,
                    frontElbowDeg = -38f,
                    frontHipDeg = -28f,
                    frontKneeDeg = -124f,
                    backHipDeg = -126f,
                    backKneeDeg = -158f,
                    swordAngleDeg = -64f,
                    swordHeldByTwoHands = true
                )
                val windFrac = CombatEngine.HERO_WINDUP_FRAC
                val endFrac = CombatEngine.HERO_SWING_END_FRAC
                when {
                    t < windFrac -> lerpPose(heroJumpRise, coil, easeOutCubic(t / windFrac))
                    t < endFrac -> {
                        val s = CombatEngine.heroSwingNorm(t)
                        lerpPose(coil, strike, s * s * s)
                    }
                    else -> lerpPose(strike, heroJumpFall, easeInOutCubic((t - endFrac) / (1f - endFrac)))
                }
            }
            PlayerAction.SLOWMO_COUNTER -> {
                val coil = heroCrouch.copy(
                    hipHeight = 56f,
                    torsoLeanDeg = 34f,
                    frontShoulderDeg = -115f,
                    frontElbowDeg = -45f,
                    swordAngleDeg = -165f
                )
                val dash = heroDodgeForward.copy(
                    hipOffsetX = 18f,
                    torsoLeanDeg = 42f,
                    frontShoulderDeg = 10f,
                    frontElbowDeg = 8f,
                    swordAngleDeg = 18f
                )
                val sheath = idle.copy(
                    hipHeight = 78f,
                    torsoLeanDeg = 6f,
                    frontShoulderDeg = -42f,
                    frontElbowDeg = 12f,
                    swordAngleDeg = -155f
                )
                when {
                    t < 0.30f -> lerpPose(heroParrySuccess, coil, easeOutCubic(t / 0.30f))
                    t < 0.72f -> lerpPose(coil, dash, easeOutCubic((t - 0.30f) / 0.25f))
                    else -> lerpPose(dash, sheath, easeInOutCubic((t - 0.72f) / 0.28f))
                }
            }
            PlayerAction.HURT -> lerpPose(heroHurt, idle, easeInOutCubic(t))
            PlayerAction.KNOCKDOWN_STUN -> {
                // Short knockdown stun: slammed down onto the floor, brief grounded stun, then snappy kip-up!
                when {
                    t < 0.24f -> lerpPose(heroHurt, heroKnockdownFall, easeOutCubic(t / 0.24f))
                    t < 0.54f -> lerpPose(heroKnockdownFall, heroKnockdownGround, easeOutCubic((t - 0.24f) / 0.30f))
                    t < 0.80f -> lerpPose(heroKnockdownGround, heroKnockdownRise, easeInOutCubic((t - 0.54f) / 0.26f))
                    else -> lerpPose(heroKnockdownRise, idle, easeOutCubic((t - 0.80f) / 0.20f))
                }
            }
            PlayerAction.MIND_CONTROLLED -> {
                if (mindControlStage <= 1) {
                    // Stage 1: Unnatural violent psychic trembling & head spasms before dropping weapon!
                    val tremorA = sin(worldTime * 92f)
                    val tremorB = cos(worldTime * 118f)
                    idle.copy(
                        hipOffsetX = tremorA * 5.5f,
                        hipHeight = 76f + tremorB * 3.5f,
                        torsoLeanDeg = 6f + tremorA * 11f,
                        headTiltDeg = tremorB * 22f,
                        frontShoulderDeg = -32f + tremorA * 18f,
                        frontElbowDeg = 22f + tremorB * 24f,
                        backShoulderDeg = -85f - tremorA * 20f,
                        backElbowDeg = -20f + tremorB * 22f,
                        swordAngleDeg = 42f + tremorA * 26f,
                        swordHeldByTwoHands = false
                    )
                } else {
                    // Stage 2: Trembling stops -> katana dropped, hunched clutching head with BOTH hands in agony!
                    StickPose(
                        hipOffsetX = -4f,
                        hipHeight = 64f,
                        torsoLeanDeg = 30f,
                        headTiltDeg = -18f,
                        frontShoulderDeg = 68f,
                        frontElbowDeg = 138f,
                        backShoulderDeg = 76f,
                        backElbowDeg = 128f,
                        frontHipDeg = -44f,
                        frontKneeDeg = -112f,
                        backHipDeg = -128f,
                        backKneeDeg = -146f,
                        swordAngleDeg = -90f,
                        swordHeldByTwoHands = false,
                        swordPlantedInGround = true
                    )
                }
            }
            PlayerAction.DEAD -> lerpPose(heroHurt, heroDead, easeOutCubic((player.actionTimer / 0.55f).coerceIn(0f, 1f)))
        }

        if (!inCloudArena || player.action == PlayerAction.DEAD || player.action == PlayerAction.CLOUD_ASCENT) {
            return basePose
        }

        // Phase 3 Cloud Arena: sleek anime hovering/flying legs (arms & sword animations stay 100% intact!)
        val hoverWave = sin(worldTime * 4.4f)
        val hoverHip = 92f + hoverWave * 5.0f
        return when (player.action) {
            PlayerAction.DODGE_UP -> basePose.copy(
                hipHeight = hoverHip + 4f,
                frontHipDeg = -84f,
                frontKneeDeg = -104f,
                backHipDeg = -98f,
                backKneeDeg = -118f
            )
            PlayerAction.DODGE_DOWN -> basePose.copy(
                hipHeight = hoverHip,
                frontHipDeg = -54f,
                frontKneeDeg = -126f,
                backHipDeg = -124f,
                backKneeDeg = -150f
            )
            PlayerAction.DODGE_LEFT, PlayerAction.DODGE_RIGHT -> basePose.copy(
                hipHeight = hoverHip + 2f,
                frontHipDeg = -114f,
                frontKneeDeg = -142f,
                backHipDeg = -132f,
                backKneeDeg = -156f
            )
            else -> basePose.copy(
                hipHeight = hoverHip,
                torsoLeanDeg = basePose.torsoLeanDeg + 4f,
                frontHipDeg = -46f + hoverWave * 4.5f,
                frontKneeDeg = -114f + hoverWave * 5.0f,
                backHipDeg = -114f - hoverWave * 4.0f,
                backKneeDeg = -136f - hoverWave * 4.5f
            )
        }
    }

    // ------------------------------------------------------------------------
    // BOSS 1 (CRIMSON RONIN KARAN) POSES
    // ------------------------------------------------------------------------

    private val bossIdleBase = StickPose(
        hipHeight = 96f,
        torsoLeanDeg = 8f,
        frontShoulderDeg = -40f,
        frontElbowDeg = -12f,
        backShoulderDeg = -128f,
        backElbowDeg = -80f,
        frontHipDeg = -68f,
        frontKneeDeg = -96f,
        backHipDeg = -116f,
        backKneeDeg = -126f,
        swordAngleDeg = -32f
    )

    private val kunoichiIdleBase = StickPose(
        hipHeight = 82f,
        torsoLeanDeg = 14f,
        frontShoulderDeg = -52f,
        frontElbowDeg = 10f,
        backShoulderDeg = -68f,
        backElbowDeg = 18f,
        frontHipDeg = -60f,
        frontKneeDeg = -98f,
        backHipDeg = -124f,
        backKneeDeg = -134f,
        swordAngleDeg = 38f
    )

    private val bossStaggered = StickPose(
        hipOffsetX = -18f,
        hipHeight = 88f,
        torsoLeanDeg = -28f,
        headTiltDeg = -18f,
        frontShoulderDeg = 122f,
        frontElbowDeg = 105f,
        backShoulderDeg = -155f,
        backElbowDeg = -120f,
        frontHipDeg = -62f,
        frontKneeDeg = -84f,
        backHipDeg = -132f,
        backKneeDeg = -140f,
        swordAngleDeg = 104f
    )

    private val bossDefeated = StickPose(
        hipOffsetX = -8f,
        hipHeight = 52f,
        torsoLeanDeg = 32f,
        headTiltDeg = -28f,
        frontShoulderDeg = -68f,
        frontElbowDeg = -76f,
        backShoulderDeg = -110f,
        backElbowDeg = -92f,
        frontHipDeg = -20f,
        frontKneeDeg = -116f,
        backHipDeg = -124f,
        backKneeDeg = -172f,
        swordAngleDeg = -88f,
        swordPlantedInGround = true
    )

    private val mindReaderIdleBase = StickPose(
        hipHeight = 86f,
        torsoLeanDeg = 6f,
        frontShoulderDeg = -102f,
        frontElbowDeg = -10f,
        backShoulderDeg = -112f,
        backElbowDeg = -64f,
        frontHipDeg = -66f,
        frontKneeDeg = -96f,
        backHipDeg = -118f,
        backKneeDeg = -126f,
        swordAngleDeg = -32f
    )

    private val angelIdleBase = StickPose(
        hipHeight = 92f,
        torsoLeanDeg = -4f,
        frontShoulderDeg = -42f,
        frontElbowDeg = -12f,
        backShoulderDeg = -122f,
        backElbowDeg = -86f,
        frontHipDeg = -68f,
        frontKneeDeg = -98f,
        backHipDeg = -114f,
        backKneeDeg = -128f,
        swordAngleDeg = -28f
    )

    private val cosmicIdleBase = StickPose(
        hipHeight = 96f,
        torsoLeanDeg = -6f,
        frontShoulderDeg = -46f,
        frontElbowDeg = -18f,
        backShoulderDeg = -128f,
        backElbowDeg = -96f,
        frontHipDeg = -66f,
        frontKneeDeg = -94f,
        backHipDeg = -114f,
        backKneeDeg = -124f,
        swordAngleDeg = -22f
    )

    fun computeBossPose(
        boss: BossState,
        worldTime: Float,
        preset: AttackSpeedPreset = AttackSpeedPreset.FLUID,
        bossType: BossType = BossType.CRIMSON_RONIN,
        mind: MindReaderState = MindReaderState(),
        cosmic: CosmicEntityState = CosmicEntityState()
    ): StickPose {
        val breathe = sin(worldTime * (if (boss.phase >= 2) 4.8f else 3.1f))
        val template = when (bossType) {
            BossType.WHITE_KUNOICHI -> kunoichiIdleBase
            BossType.MIND_READER -> mindReaderIdleBase
            BossType.CELESTIAL_ANGEL -> angelIdleBase
            BossType.COSMIC_ENTITY -> cosmicIdleBase
            BossType.CRIMSON_RONIN -> bossIdleBase
        }
        val idle = template.copy(
            hipHeight = template.hipHeight + breathe * 2.6f,
            torsoLeanDeg = template.torsoLeanDeg + breathe * 2.2f,
            frontShoulderDeg = template.frontShoulderDeg + breathe * 3.5f,
            swordAngleDeg = template.swordAngleDeg + breathe * 3f
        )

        if (boss.slideDashTimer > 0f) {
            return StickPose(
                hipOffsetX = 12f,
                hipHeight = 70f,
                torsoLeanDeg = 38f,
                headTiltDeg = -10f,
                frontShoulderDeg = -142f,
                frontElbowDeg = -156f,
                backShoulderDeg = -158f,
                backElbowDeg = -168f,
                frontHipDeg = -34f,
                frontKneeDeg = -108f,
                backHipDeg = -142f,
                backKneeDeg = -156f,
                swordAngleDeg = -162f
            )
        }

        val basePose = when (boss.action) {
            BossAction.IDLE -> idle

            BossAction.MIND_INTRO_THINK -> {
                // Ominous contemplative thinking animation: head tilted slightly, back hand resting on masked chin!
                val sway = sin(worldTime * 2.4f)
                val t = (boss.actionTimer / boss.actionDuration.coerceAtLeast(0.01f)).coerceIn(0f, 1f)
                val thinkPose = mindReaderIdleBase.copy(
                    hipHeight = 88f + sway * 1.6f,
                    torsoLeanDeg = -4f + sway * 1.5f,
                    headTiltDeg = -11f + sway * 4.5f,
                    frontShoulderDeg = -68f,
                    frontElbowDeg = -42f,
                    backShoulderDeg = 32f,
                    backElbowDeg = 124f,
                    swordAngleDeg = -64f
                )
                when {
                    t < 0.18f -> lerpPose(idle, thinkPose, easeOutCubic(t / 0.18f))
                    t > 0.84f -> lerpPose(thinkPose, idle, easeInOutCubic((t - 0.84f) / 0.16f))
                    else -> thinkPose
                }
            }

            BossAction.MIND_READ_STANCE -> idle

            BossAction.MIND_BOSS_BLOCK -> {
                // Identical crisp parry/block guard stance to the Hero!
                val t = (boss.actionTimer / boss.actionDuration.coerceAtLeast(0.01f)).coerceIn(0f, 1f)
                val guardPose = heroParryGuard.copy(hipHeight = 82f)
                if (t < 0.25f) lerpPose(idle, guardPose, easeOutCubic(t / 0.25f))
                else lerpPose(guardPose, idle, easeInOutCubic(((t - 0.65f) / 0.35f).coerceIn(0f, 1f)))
            }

            BossAction.MIND_MIRROR_JUMP -> if (boss.vy > 0f) heroJumpRise.copy(hipHeight = 88f) else heroJumpFall.copy(hipHeight = 88f)

            BossAction.MIND_MIRROR_CROUCH -> heroCrouch.copy(hipHeight = 46f)

            BossAction.MIND_MIRROR_DODGE_LEFT -> {
                val isForward = boss.facing < 0f
                if (isForward) heroDodgeForward.copy(hipHeight = 68f) else heroDodgeBack.copy(hipHeight = 72f)
            }

            BossAction.MIND_MIRROR_DODGE_RIGHT -> {
                val isForward = boss.facing > 0f
                if (isForward) heroDodgeForward.copy(hipHeight = 68f) else heroDodgeBack.copy(hipHeight = 72f)
            }

            BossAction.MIND_KNOCKDOWN_STUN -> {
                // Identical dramatic knockdown-and-quick-kip-up animation to our Hero's KNOCKDOWN_STUN!
                val t = (boss.actionTimer / boss.actionDuration.coerceAtLeast(0.01f)).coerceIn(0f, 1f)
                when {
                    t < 0.24f -> lerpPose(heroHurt, heroKnockdownFall, easeOutCubic(t / 0.24f))
                    t < 0.54f -> lerpPose(heroKnockdownFall, heroKnockdownGround, easeOutCubic((t - 0.24f) / 0.30f))
                    t < 0.80f -> lerpPose(heroKnockdownGround, heroKnockdownRise, easeInOutCubic((t - 0.54f) / 0.26f))
                    else -> lerpPose(heroKnockdownRise, idle, easeOutCubic((t - 0.80f) / 0.20f))
                }
            }

            BossAction.MIND_REPLAY_INTRO -> {
                // Two fingers raised to masked temple as psychic replay erupts!
                val t = (boss.actionTimer / boss.actionDuration.coerceAtLeast(0.01f)).coerceIn(0f, 1f)
                val echoPose = mindReaderIdleBase.copy(
                    hipOffsetX = -8f,
                    hipHeight = 90f,
                    torsoLeanDeg = -14f,
                    headTiltDeg = 10f,
                    frontShoulderDeg = -54f,
                    frontElbowDeg = -18f,
                    backShoulderDeg = 46f,
                    backElbowDeg = 132f,
                    swordAngleDeg = -36f
                )
                lerpPose(idle, echoPose, easeOutCubic((t * 2.2f).coerceIn(0f, 1f)))
            }

            BossAction.MIND_REPLAY_EXECUTE -> computeMindReplayPose(boss, mind, idle, worldTime)

            BossAction.MIND_CONTROL_INTRO -> {
                // Both arms extended ominously toward Hero projecting psychic domination!
                val pulse = sin(worldTime * 22f) * 3.5f
                val t = (boss.actionTimer / boss.actionDuration.coerceAtLeast(0.01f)).coerceIn(0f, 1f)
                val domPose = mindReaderIdleBase.copy(
                    hipOffsetX = -6f,
                    hipHeight = 90f,
                    torsoLeanDeg = -10f,
                    headTiltDeg = 6f,
                    frontShoulderDeg = 14f + pulse,
                    frontElbowDeg = 10f,
                    backShoulderDeg = 22f - pulse,
                    backElbowDeg = 16f,
                    swordAngleDeg = -88f,
                    swordPlantedInGround = true
                )
                lerpPose(idle, domPose, easeOutCubic((t * 3.0f).coerceIn(0f, 1f)))
            }

            BossAction.APPROACH, BossAction.RETREAT -> {
                val stride = sin(worldTime * (if (boss.phase >= 2) 9.5f else 7.2f))
                idle.copy(
                    hipHeight = 94f + absSin(worldTime * 7.2f) * 4f,
                    torsoLeanDeg = 16f,
                    frontHipDeg = -76f + stride * 28f,
                    frontKneeDeg = -96f + stride * 18f,
                    backHipDeg = -104f - stride * 28f,
                    backKneeDeg = -124f - stride * 18f,
                    swordAngleDeg = -46f + stride * 6f
                )
            }

            BossAction.SWORD_COMBO -> computeBossSwordPose(boss, idle, preset, bossType, cosmic)

            BossAction.FRENZY_99 -> computeBossFrenzyPose(boss, idle, worldTime, preset)

            BossAction.UNBLOCKABLE_THRUST -> {
                // Straight two-handed overhead guillotine execution cleave (must dodge Left/Right!)
                val windup = CombatEngine.unblockableWindupSec(boss.phase)
                val smashEnd = windup + CombatEngine.UNBLOCKABLE_LUNGE_DUR_SEC
                val t = boss.actionTimer
                val tension = if (t < windup && t > windup * 0.42f) sin(worldTime * 56f) * 2.4f else 0f
                val overheadRaise = idle.copy(
                    hipOffsetX = -10f + tension * 0.35f,
                    hipHeight = 96f,
                    torsoLeanDeg = -18f + tension * 0.45f,
                    headTiltDeg = 6f,
                    frontShoulderDeg = 130f + tension,
                    frontElbowDeg = 122f,
                    backShoulderDeg = 124f,
                    backElbowDeg = 114f,
                    frontHipDeg = -58f,
                    frontKneeDeg = -94f,
                    backHipDeg = -124f,
                    backKneeDeg = -134f,
                    swordAngleDeg = 116f + tension * 0.6f,
                    swordHeldByTwoHands = true
                )
                val verticalSmash = idle.copy(
                    hipOffsetX = 24f,
                    hipHeight = 64f,
                    torsoLeanDeg = 42f,
                    headTiltDeg = -12f,
                    frontShoulderDeg = -54f,
                    frontElbowDeg = -64f,
                    backShoulderDeg = -62f,
                    backElbowDeg = -70f,
                    frontHipDeg = -34f,
                    frontKneeDeg = -106f,
                    backHipDeg = -146f,
                    backKneeDeg = -154f,
                    swordAngleDeg = -58f,
                    swordHeldByTwoHands = true
                )
                when {
                    t < windup -> lerpPose(idle, overheadRaise, easeOutCubic((t / (windup * 0.72f)).coerceIn(0f, 1f)))
                    t < smashEnd -> {
                        val s = ((t - windup) / CombatEngine.UNBLOCKABLE_LUNGE_DUR_SEC).coerceIn(0f, 1f)
                        val curved = preset.applyCurve(s)
                        lerpPose(overheadRaise, verticalSmash, curved)
                    }
                    else -> {
                        val recT = ((t - smashEnd - 0.14f) / 0.28f).coerceIn(0f, 1f)
                        lerpPose(verticalSmash, idle, easeInOutCubic(recT))
                    }
                }
            }

            BossAction.SKY_LEAP_SLAM -> {
                val crouch = idle.copy(
                    hipHeight = 62f,
                    torsoLeanDeg = 38f,
                    frontShoulderDeg = -60f,
                    frontElbowDeg = -25f,
                    frontHipDeg = -28f,
                    frontKneeDeg = -118f,
                    backHipDeg = -136f,
                    backKneeDeg = -156f,
                    swordAngleDeg = -130f
                )
                val ascend = idle.copy(
                    hipHeight = 96f,
                    torsoLeanDeg = 12f,
                    frontShoulderDeg = 105f,
                    frontElbowDeg = 132f,
                    frontHipDeg = -36f,
                    frontKneeDeg = -126f,
                    backHipDeg = -102f,
                    backKneeDeg = -146f,
                    swordAngleDeg = 118f,
                    swordHeldByTwoHands = true
                )
                val plunge = idle.copy(
                    hipHeight = 92f,
                    torsoLeanDeg = 24f,
                    frontShoulderDeg = -76f,
                    frontElbowDeg = -84f,
                    frontHipDeg = -64f,
                    frontKneeDeg = -118f,
                    backHipDeg = -112f,
                    backKneeDeg = -138f,
                    swordAngleDeg = -90f,
                    swordHeldByTwoHands = true
                )
                val landed = idle.copy(
                    hipHeight = 58f,
                    torsoLeanDeg = 46f,
                    frontShoulderDeg = -64f,
                    frontElbowDeg = -74f,
                    frontHipDeg = -24f,
                    frontKneeDeg = -112f,
                    backHipDeg = -142f,
                    backKneeDeg = -156f,
                    swordAngleDeg = -90f,
                    swordHeldByTwoHands = true,
                    swordPlantedInGround = true
                )
                when (boss.skyLeapStage) {
                    SkyLeapStage.CROUCH -> lerpPose(idle, crouch, easeOutCubic(boss.actionTimer / 0.15f))
                    SkyLeapStage.ASCEND -> lerpPose(crouch, ascend, easeOutCubic(boss.actionTimer / 0.28f))
                    SkyLeapStage.APEX -> lerpPose(ascend, plunge, easeInOutCubic(boss.actionTimer / 0.17f))
                    SkyLeapStage.SLAM -> plunge
                    SkyLeapStage.LANDED -> lerpPose(landed, idle, easeInOutCubic((boss.actionTimer / boss.actionDuration).coerceIn(0f, 1f)))
                }
            }

            BossAction.ARCANE_BEAM -> {
                val chargeDur = CombatEngine.beamChargeDurSec(boss.phase)
                val fireEnd = chargeDur + boss.beamFireDuration
                val t = boss.actionTimer
                val castPose = idle.copy(
                    hipOffsetX = -8f,
                    hipHeight = 88f,
                    torsoLeanDeg = -6f,
                    frontShoulderDeg = 6f,
                    frontElbowDeg = 4f,
                    backShoulderDeg = -84f,
                    backElbowDeg = -86f,
                    frontHipDeg = -58f,
                    frontKneeDeg = -96f,
                    backHipDeg = -124f,
                    backKneeDeg = -132f,
                    swordAngleDeg = -90f,
                    swordPlantedInGround = true
                )
                val firePose = castPose.copy(
                    hipOffsetX = -14f,
                    torsoLeanDeg = -14f,
                    frontShoulderDeg = 8f + sin(worldTime * 45f) * 3f,
                    frontElbowDeg = 4f
                )
                when {
                    t < chargeDur -> lerpPose(idle, castPose, easeOutCubic((t / 0.28f).coerceIn(0f, 1f)))
                    t < fireEnd -> firePose
                    else -> lerpPose(firePose, idle, easeInOutCubic(((t - fireEnd) / 0.30f).coerceIn(0f, 1f)))
                }
            }

            BossAction.PHASE_TRANSITION -> {
                val t = (boss.actionTimer / boss.actionDuration.coerceAtLeast(0.01f)).coerceIn(0f, 1f)
                if (bossType == BossType.WHITE_KUNOICHI && boss.phase == 2) {
                    val sealPose = idle.copy(
                        hipHeight = 76f,
                        torsoLeanDeg = 14f + sin(worldTime * 34f) * 1.8f,
                        frontShoulderDeg = 14f,
                        frontElbowDeg = 74f,
                        backShoulderDeg = 4f,
                        backElbowDeg = 64f,
                        frontHipDeg = -52f,
                        frontKneeDeg = -116f,
                        backHipDeg = -128f,
                        backKneeDeg = -142f,
                        swordAngleDeg = -152f
                    )
                    val splitLeapPose = idle.copy(
                        hipHeight = 92f,
                        torsoLeanDeg = 28f,
                        frontShoulderDeg = -16f,
                        frontElbowDeg = 24f,
                        backShoulderDeg = -158f,
                        backElbowDeg = -132f,
                        frontHipDeg = -28f,
                        frontKneeDeg = -132f,
                        backHipDeg = -146f,
                        backKneeDeg = -158f,
                        swordAngleDeg = -166f
                    )
                    val lockOnGuard = idle.copy(
                        hipHeight = 80f,
                        torsoLeanDeg = 20f,
                        frontShoulderDeg = 114f,
                        frontElbowDeg = 138f,
                        backShoulderDeg = -136f,
                        backElbowDeg = -96f,
                        frontHipDeg = -50f,
                        frontKneeDeg = -112f,
                        backHipDeg = -132f,
                        backKneeDeg = -144f,
                        swordAngleDeg = 128f
                    )
                    when {
                        t < 0.34f -> lerpPose(idle, sealPose, easeOutCubic((t / 0.16f).coerceIn(0f, 1f)))
                        t < 0.78f -> {
                            val sp = ((t - 0.34f) / 0.44f).coerceIn(0f, 1f)
                            if (sp < 0.72f) lerpPose(sealPose, splitLeapPose, easeOutCubic((sp / 0.28f).coerceIn(0f, 1f)))
                            else lerpPose(splitLeapPose, lockOnGuard, easeInOutCubic(((sp - 0.72f) / 0.28f).coerceIn(0f, 1f)))
                        }
                        else -> lerpPose(lockOnGuard, idle, easeInOutCubic(((t - 0.78f) / 0.22f).coerceIn(0f, 1f)))
                    }
                } else {
                    val powerSlam = idle.copy(
                        hipHeight = 70f,
                        torsoLeanDeg = -12f,
                        frontShoulderDeg = -66f,
                        frontElbowDeg = -76f,
                        backShoulderDeg = 140f,
                        backElbowDeg = 115f,
                        frontHipDeg = -46f,
                        frontKneeDeg = -102f,
                        backHipDeg = -132f,
                        backKneeDeg = -144f,
                        swordAngleDeg = -90f,
                        swordPlantedInGround = true
                    )
                    if (t < 0.72f) lerpPose(idle, powerSlam, easeOutCubic(t / 0.35f))
                    else lerpPose(powerSlam, idle, easeInOutCubic((t - 0.72f) / 0.28f))
                }
            }

            BossAction.CLONE_STORM_100 -> {
                val sealPose = idle.copy(
                    hipHeight = 76f,
                    torsoLeanDeg = 20f,
                    frontShoulderDeg = 22f,
                    frontElbowDeg = 76f,
                    backShoulderDeg = 12f,
                    backElbowDeg = 66f,
                    frontHipDeg = -46f,
                    frontKneeDeg = -114f,
                    backHipDeg = -132f,
                    backKneeDeg = -148f,
                    swordAngleDeg = -148f
                )
                if (boss.y > 40f) {
                    sealPose.copy(
                        hipHeight = 86f,
                        torsoLeanDeg = 14f,
                        frontHipDeg = -32f,
                        frontKneeDeg = -128f,
                        backHipDeg = -84f,
                        backKneeDeg = -148f
                    )
                } else {
                    lerpPose(idle, sealPose, easeOutCubic((boss.actionTimer / 0.35f).coerceIn(0f, 1f)))
                }
            }

            BossAction.ANGEL_FLIGHT_SWOOP -> {
                // Sleek aerodynamic winged flight dash: torso tilted forward, legs swept back, blade trailing!
                val flutter = sin(worldTime * 18f) * 3f
                idle.copy(
                    hipHeight = 96f,
                    torsoLeanDeg = 46f + flutter,
                    headTiltDeg = -18f,
                    frontShoulderDeg = -142f,
                    frontElbowDeg = -156f,
                    backShoulderDeg = -156f,
                    backElbowDeg = -164f,
                    frontHipDeg = -132f,
                    frontKneeDeg = -158f,
                    backHipDeg = -148f,
                    backKneeDeg = -168f,
                    swordAngleDeg = -168f
                )
            }

            BossAction.ANGEL_VANISH_SLOWMO -> {
                // Ethereal majestic levitation pose: rises gracefully, arches toward the heavens, arms sweeping wide as she dissolves!
                val t = (boss.actionTimer / boss.actionDuration.coerceAtLeast(0.01f)).coerceIn(0f, 1f)
                val rise = easeOutCubic((t / 0.45f).coerceIn(0f, 1f))
                val vanishPose = idle.copy(
                    hipHeight = 104f + rise * 22f,
                    torsoLeanDeg = -6f - rise * 12f,
                    headTiltDeg = -4f - rise * 14f,
                    frontShoulderDeg = 22f + rise * 34f,
                    frontElbowDeg = 12f + rise * 28f,
                    backShoulderDeg = 158f - rise * 32f,
                    backElbowDeg = 168f - rise * 24f,
                    frontHipDeg = -74f - rise * 8f,
                    frontKneeDeg = -104f - rise * 16f,
                    backHipDeg = -102f - rise * 6f,
                    backKneeDeg = -124f - rise * 14f,
                    swordAngleDeg = -14f + rise * 26f
                )
                lerpPose(idle, vanishPose, easeOutCubic((t * 2.4f).coerceIn(0f, 1f)))
            }

            BossAction.ANGEL_CLOUD_ASCENT -> {
                // Majestic ascending seraph pose calling the updraft skyward!
                idle.copy(
                    hipHeight = 104f,
                    torsoLeanDeg = -14f,
                    headTiltDeg = -12f,
                    frontShoulderDeg = 112f,
                    frontElbowDeg = 128f,
                    backShoulderDeg = 144f,
                    backElbowDeg = 158f,
                    frontHipDeg = -72f,
                    frontKneeDeg = -114f,
                    backHipDeg = -106f,
                    backKneeDeg = -134f,
                    swordAngleDeg = 96f
                )
            }

            BossAction.ANGEL_CLOUD_FALL -> {
                // Plummeting broken-wing fall back to the stone terrace!
                bossStaggered.copy(
                    hipHeight = 82f,
                    torsoLeanDeg = -28f,
                    headTiltDeg = -22f,
                    frontShoulderDeg = 64f,
                    frontElbowDeg = 110f,
                    swordAngleDeg = 142f
                )
            }

            BossAction.COSMIC_GIANT_GROW -> {
                val pulse = sin(worldTime * 16f) * 5f
                idle.copy(
                    hipHeight = 102f,
                    torsoLeanDeg = -16f,
                    headTiltDeg = 12f,
                    frontShoulderDeg = 42f + pulse,
                    frontElbowDeg = 22f,
                    backShoulderDeg = 148f - pulse,
                    backElbowDeg = 166f,
                    frontHipDeg = -64f,
                    frontKneeDeg = -96f,
                    backHipDeg = -118f,
                    backKneeDeg = -126f,
                    swordAngleDeg = 90f
                )
            }

            BossAction.COSMIC_GIANT_STOMP -> {
                val crouch = idle.copy(
                    hipHeight = 56f,
                    torsoLeanDeg = 32f,
                    frontShoulderDeg = -62f,
                    frontElbowDeg = -34f,
                    backShoulderDeg = -124f,
                    backElbowDeg = -94f,
                    frontHipDeg = -30f,
                    frontKneeDeg = -122f,
                    backHipDeg = -140f,
                    backKneeDeg = -156f
                )
                val airborne = idle.copy(
                    hipHeight = 100f,
                    torsoLeanDeg = 12f,
                    frontShoulderDeg = 82f,
                    frontElbowDeg = 114f,
                    backShoulderDeg = 118f,
                    backElbowDeg = 144f,
                    frontHipDeg = -48f,
                    frontKneeDeg = -124f,
                    backHipDeg = -112f,
                    backKneeDeg = -146f
                )
                val slam = idle.copy(
                    hipHeight = 88f,
                    torsoLeanDeg = 20f,
                    frontShoulderDeg = -46f,
                    frontElbowDeg = -26f,
                    backShoulderDeg = -132f,
                    backElbowDeg = -104f,
                    frontHipDeg = -74f,
                    frontKneeDeg = -92f,
                    backHipDeg = -104f,
                    backKneeDeg = -114f
                )
                val landed = crouch.copy(hipHeight = 52f, torsoLeanDeg = 40f)
                when (cosmic.giantStompStage) {
                    SkyLeapStage.CROUCH -> lerpPose(idle, crouch, easeOutCubic((boss.actionTimer / 0.11f).coerceIn(0f, 1f)))
                    SkyLeapStage.ASCEND, SkyLeapStage.APEX -> airborne
                    SkyLeapStage.SLAM -> slam
                    SkyLeapStage.LANDED -> lerpPose(landed, idle, easeInOutCubic((boss.actionTimer / 0.14f).coerceIn(0f, 1f)))
                }
            }

            BossAction.COSMIC_GIANT_HAND_SLAM -> {
                // Colossal Astralis stops, raises giant armored fist high overhead, then SMASHES the ground for shockwaves!
                val raisePose = idle.copy(
                    hipHeight = 96f,
                    torsoLeanDeg = -18f,
                    headTiltDeg = 10f,
                    frontShoulderDeg = 118f,
                    frontElbowDeg = 146f,
                    backShoulderDeg = -135f,
                    backElbowDeg = -108f,
                    frontHipDeg = -64f,
                    frontKneeDeg = -102f,
                    backHipDeg = -124f,
                    backKneeDeg = -138f
                )
                val impactPose = idle.copy(
                    hipHeight = 54f,
                    torsoLeanDeg = 46f,
                    headTiltDeg = -14f,
                    frontShoulderDeg = -66f,
                    frontElbowDeg = -78f,
                    backShoulderDeg = 148f,
                    backElbowDeg = 162f,
                    frontHipDeg = -26f,
                    frontKneeDeg = -122f,
                    backHipDeg = -142f,
                    backKneeDeg = -156f
                )
                when (cosmic.giantHandSlamStage) {
                    0 -> lerpPose(idle, raisePose, easeOutCubic((boss.actionTimer / 0.42f).coerceIn(0f, 1f)))
                    1 -> {
                        val slamT = (boss.actionTimer / 0.13f).coerceIn(0f, 1f)
                        lerpPose(raisePose, impactPose, slamT * slamT * slamT)
                    }
                    else -> lerpPose(impactPose, idle, easeInOutCubic((boss.actionTimer / 0.30f).coerceIn(0f, 1f)))
                }
            }

            BossAction.COSMIC_GIANT_BREATHER -> {
                // Rare kneeling panting pose — head bowed, heavy heaving chest, hands resting near knees!
                val pant = sin(worldTime * 7.8f)
                idle.copy(
                    hipHeight = 52f + pant * 4.5f,
                    torsoLeanDeg = 42f + pant * 5f,
                    headTiltDeg = -20f + pant * 4f,
                    frontShoulderDeg = -76f,
                    frontElbowDeg = -94f,
                    backShoulderDeg = -96f,
                    backElbowDeg = -112f,
                    frontHipDeg = -26f,
                    frontKneeDeg = -118f,
                    backHipDeg = -144f,
                    backKneeDeg = -160f
                )
            }

            BossAction.COSMIC_GIANT_SWORD_FINALE -> {
                val drawPose = idle.copy(
                    hipHeight = 96f,
                    torsoLeanDeg = -10f,
                    headTiltDeg = 6f,
                    frontShoulderDeg = 104f,
                    frontElbowDeg = 132f,
                    backShoulderDeg = 122f,
                    backElbowDeg = 148f,
                    swordAngleDeg = 124f
                )
                val deepCoilPose = idle.copy(
                    hipHeight = 82f,
                    torsoLeanDeg = -32f,
                    headTiltDeg = 14f,
                    frontShoulderDeg = 148f,
                    frontElbowDeg = 172f,
                    backShoulderDeg = 158f,
                    backElbowDeg = 176f,
                    frontHipDeg = -52f,
                    frontKneeDeg = -102f,
                    backHipDeg = -134f,
                    backKneeDeg = -150f,
                    swordAngleDeg = 198f
                )
                val cleavePose = idle.copy(
                    hipHeight = 58f,
                    torsoLeanDeg = 44f,
                    headTiltDeg = -14f,
                    frontShoulderDeg = -58f,
                    frontElbowDeg = -46f,
                    backShoulderDeg = -72f,
                    backElbowDeg = -60f,
                    frontHipDeg = -26f,
                    frontKneeDeg = -120f,
                    backHipDeg = -142f,
                    backKneeDeg = -158f,
                    swordAngleDeg = -64f
                )
                val pant = sin(worldTime * 7.8f)
                val tiredPose = idle.copy(
                    hipHeight = 52f + pant * 4.5f,
                    torsoLeanDeg = 42f + pant * 5f,
                    headTiltDeg = -20f + pant * 4f,
                    frontShoulderDeg = -76f,
                    frontElbowDeg = -94f,
                    backShoulderDeg = -96f,
                    backElbowDeg = -112f,
                    frontHipDeg = -26f,
                    frontKneeDeg = -118f,
                    backHipDeg = -144f,
                    backKneeDeg = -160f
                )
                val flyPose = idle.copy(
                    hipHeight = 104f + sin(worldTime * 5f) * 4f,
                    torsoLeanDeg = -12f,
                    headTiltDeg = 10f,
                    frontShoulderDeg = 32f,
                    frontElbowDeg = 18f,
                    backShoulderDeg = 152f,
                    backElbowDeg = 166f,
                    frontHipDeg = -74f,
                    frontKneeDeg = -112f,
                    backHipDeg = -104f,
                    backKneeDeg = -128f
                )
                when (cosmic.giantSwordStage) {
                    CosmicGiantSwordStage.DRAW -> {
                        val t = easeOutCubic((cosmic.giantSwordStageTimer / CombatEngine.COSMIC_GIANT_SWORD_DRAW_SEC).coerceIn(0f, 1f))
                        lerpPose(idle, drawPose, t)
                    }
                    CosmicGiantSwordStage.WINDUP -> {
                        val dur = cosmic.giantSwordWindupDuration.coerceAtLeast(1.0f)
                        val t = (cosmic.giantSwordStageTimer / dur).coerceIn(0f, 1f)
                        val coil = easeOutCubic(t)
                        val tremor = if (t > 0.55f) sin(worldTime * 46f) * 2.4f * ((t - 0.55f) / 0.45f) else 0f
                        val lerped = lerpPose(drawPose, deepCoilPose, coil)
                        lerped.copy(
                            torsoLeanDeg = lerped.torsoLeanDeg + tremor,
                            swordAngleDeg = lerped.swordAngleDeg + tremor * 1.4f
                        )
                    }
                    CosmicGiantSwordStage.STRIKE -> {
                        val t = (cosmic.giantSwordStageTimer / CombatEngine.COSMIC_GIANT_SWORD_STRIKE_SEC).coerceIn(0f, 1f)
                        lerpPose(deepCoilPose, cleavePose, t * t * t)
                    }
                    CosmicGiantSwordStage.RECOVERY -> {
                        val t = easeInOutCubic((cosmic.giantSwordStageTimer / CombatEngine.COSMIC_GIANT_SWORD_RECOVERY_SEC).coerceIn(0f, 1f))
                        lerpPose(cleavePose, drawPose, t * 0.72f)
                    }
                    CosmicGiantSwordStage.TIRED -> tiredPose
                    CosmicGiantSwordStage.SHRINK_FLY -> {
                        val t = easeOutCubic((cosmic.giantSwordStageTimer / 0.45f).coerceIn(0f, 1f))
                        lerpPose(tiredPose, flyPose, t)
                    }
                    CosmicGiantSwordStage.NONE -> idle
                }
            }

            BossAction.COSMIC_STARFALL_HELL, BossAction.COSMIC_RIFT_GAUNTLET -> {
                if (bossType != BossType.COSMIC_ENTITY && cosmic.riftStage == com.example.game.model.CosmicRiftStage.FIRST_WAVE_WAIT) {
                    idle
                } else {
                    // Ominous floating Alien X meditation/channeling pose controlling the maze or dimensional rifts!
                    val hover = sin(worldTime * 3.6f) * 4f
                    idle.copy(
                        hipHeight = 102f + hover,
                        torsoLeanDeg = -8f,
                        headTiltDeg = 6f,
                        frontShoulderDeg = 22f,
                        frontElbowDeg = 12f,
                        backShoulderDeg = 156f,
                        backElbowDeg = 166f,
                        frontHipDeg = -74f,
                        frontKneeDeg = -112f,
                        backHipDeg = -104f,
                        backKneeDeg = -128f
                    )
                }
            }

            BossAction.STAGGERED -> {
                val t = (boss.actionTimer / boss.actionDuration.coerceAtLeast(0.01f)).coerceIn(0f, 1f)
                if (t < 0.75f) bossStaggered
                else lerpPose(bossStaggered, idle, easeInOutCubic((t - 0.75f) / 0.25f))
            }

            BossAction.DEFEATED -> lerpPose(bossStaggered, bossDefeated, easeOutCubic((boss.actionTimer / 0.75f).coerceIn(0f, 1f)))
        }

        // Instant, snappy backward blade deflection recoil when parried — never stalls next strike!
        if (boss.parryRecoilTimer > 0f &&
            boss.action != BossAction.DEFEATED &&
            boss.action != BossAction.STAGGERED
        ) {
            val u = (boss.parryRecoilTimer / boss.parryRecoilDuration.coerceAtLeast(0.01f)).coerceIn(0f, 1f)
            val impulse = u * u
            val recoilPose = basePose.copy(
                hipOffsetX = basePose.hipOffsetX - 14f,
                torsoLeanDeg = basePose.torsoLeanDeg - 18f,
                frontShoulderDeg = 138f,
                frontElbowDeg = 162f,
                swordAngleDeg = 186f
            )
            return lerpPose(basePose, recoilPose, impulse)
        }

        return basePose
    }

    private fun computeMindReplayPose(
        boss: BossState,
        mind: MindReaderState,
        idle: StickPose,
        worldTime: Float
    ): StickPose {
        val move = mind.replayCurrentMove ?: return idle
        val mappedAction = when (move) {
            MindMoveKind.ATTACK_1 -> PlayerAction.ATTACK_1
            MindMoveKind.ATTACK_2 -> PlayerAction.ATTACK_2
            MindMoveKind.ATTACK_3 -> PlayerAction.ATTACK_3
            MindMoveKind.AIR_SLASH -> PlayerAction.AIR_SLASH
            MindMoveKind.JUMP -> PlayerAction.JUMP
            MindMoveKind.CROUCH -> PlayerAction.CROUCH
            MindMoveKind.DODGE_LEFT -> PlayerAction.DODGE_LEFT
            MindMoveKind.DODGE_RIGHT -> PlayerAction.DODGE_RIGHT
        }
        val synthetic = PlayerState(
            x = boss.x,
            y = boss.y,
            vx = boss.vx,
            vy = boss.vy,
            facing = boss.facing,
            action = mappedAction,
            actionTimer = mind.replayStepTimer,
            actionDuration = mind.replayStepDuration.coerceAtLeast(0.05f)
        )
        return computePlayerPose(synthetic, worldTime)
    }

    private fun computeBossFrenzyPose(
        boss: BossState,
        idle: StickPose,
        worldTime: Float,
        preset: AttackSpeedPreset
    ): StickPose {
        if (boss.frenzyIntroActive) {
            // Terrifying hunched crimson-charge tremor before the 99-hit storm erupts
            val jitter = sin(worldTime * 72f) * 3.8f
            val progress = (boss.frenzyIntroTimer / 1.35f).coerceIn(0f, 1f)
            val dreadCoil = idle.copy(
                hipOffsetX = -14f + jitter * 0.4f,
                hipHeight = 72f,
                torsoLeanDeg = 34f + jitter * 0.7f,
                headTiltDeg = -16f,
                frontShoulderDeg = 128f + jitter,
                frontElbowDeg = 152f,
                backShoulderDeg = 114f - jitter,
                backElbowDeg = 138f,
                frontHipDeg = -42f,
                frontKneeDeg = -106f,
                backHipDeg = -140f,
                backKneeDeg = -152f,
                swordAngleDeg = 164f + jitter * 1.4f,
                swordHeldByTwoHands = true
            )
            return lerpPose(idle, dreadCoil, easeOutCubic(progress * 1.4f))
        }

        val cycleStyle = frenzyStyleFor(boss.frenzyHitIndex)
        val (windPose, strikePose) = swordStylePoses(cycleStyle, idle)
        val norm = (boss.frenzyHitTimer / boss.frenzyCurrentStrikeDur.coerceAtLeast(0.05f)).coerceIn(0f, 1f)

        return if (norm < CombatEngine.FRENZY_BACKSWING_FRAC) {
            val prevPose = if (boss.frenzyHitIndex <= 0) {
                idle
            } else {
                swordStylePoses(frenzyStyleFor(boss.frenzyHitIndex - 1), idle).second
            }
            val backT = easeOutCubic((norm / CombatEngine.FRENZY_BACKSWING_FRAC).coerceIn(0f, 1f))
            lerpPose(prevPose, windPose, backT)
        } else {
            // Identical Keskin Ivme cubic forward swing synced 1:1 with CombatEngine.FRENZY_IMPACT_NORM!
            val swingNorm = CombatEngine.frenzySwingNorm(norm)
            val curved = preset.applyCurve(swingNorm)
            lerpPose(windPose, strikePose, curved)
        }
    }

    private fun frenzyStyleFor(hitIndex: Int): SwordSwingStyle = when (hitIndex % 8) {
        0 -> SwordSwingStyle.OVERHEAD_CHOP
        1 -> SwordSwingStyle.DIAGONAL_DOWN
        2 -> SwordSwingStyle.HIGH_ARC_CLEAVE
        3 -> SwordSwingStyle.QUICK_THRUST
        4 -> SwordSwingStyle.OVERHEAD_CHOP
        5 -> SwordSwingStyle.DIAGONAL_DOWN
        6 -> SwordSwingStyle.REVERSE_UP
        else -> SwordSwingStyle.HEAVY_FINISHER
    }

    private fun swordStylePoses(style: SwordSwingStyle, idle: StickPose): Pair<StickPose, StickPose> {
        return when (style) {
            SwordSwingStyle.OVERHEAD_CHOP, SwordSwingStyle.HEAVY_FINISHER -> {
                val wind = idle.copy(
                    hipOffsetX = -10f,
                    hipHeight = 92f,
                    torsoLeanDeg = -16f,
                    frontShoulderDeg = 112f,
                    frontElbowDeg = 140f,
                    backShoulderDeg = 104f,
                    backElbowDeg = 132f,
                    frontHipDeg = -62f,
                    frontKneeDeg = -94f,
                    backHipDeg = -124f,
                    backKneeDeg = -132f,
                    swordAngleDeg = 152f,
                    swordHeldByTwoHands = true
                )
                val strike = idle.copy(
                    hipOffsetX = 24f,
                    hipHeight = 76f,
                    torsoLeanDeg = 38f,
                    frontShoulderDeg = -34f,
                    frontElbowDeg = -32f,
                    frontHipDeg = -38f,
                    frontKneeDeg = -98f,
                    backHipDeg = -144f,
                    backKneeDeg = -152f,
                    swordAngleDeg = -46f,
                    swordHeldByTwoHands = true
                )
                wind to strike
            }

            SwordSwingStyle.DIAGONAL_DOWN -> {
                val wind = idle.copy(
                    hipOffsetX = -10f,
                    torsoLeanDeg = -10f,
                    frontShoulderDeg = 128f,
                    frontElbowDeg = 156f,
                    swordAngleDeg = 170f,
                    swordHeldByTwoHands = true
                )
                val strike = idle.copy(
                    hipOffsetX = 20f,
                    hipHeight = 82f,
                    torsoLeanDeg = 30f,
                    frontShoulderDeg = -28f,
                    frontElbowDeg = -18f,
                    frontHipDeg = -44f,
                    frontKneeDeg = -98f,
                    backHipDeg = -136f,
                    backKneeDeg = -144f,
                    swordAngleDeg = -36f,
                    swordHeldByTwoHands = true
                )
                wind to strike
            }

            SwordSwingStyle.HIGH_ARC_CLEAVE -> {
                // Wide sweeping overhead arc drawn far back behind the kabuto, slicing sharply down-forward
                val wind = idle.copy(
                    hipOffsetX = -16f,
                    hipHeight = 100f,
                    torsoLeanDeg = -22f,
                    frontShoulderDeg = 148f,
                    frontElbowDeg = 172f,
                    backShoulderDeg = 136f,
                    backElbowDeg = 162f,
                    frontHipDeg = -64f,
                    frontKneeDeg = -92f,
                    backHipDeg = -126f,
                    backKneeDeg = -134f,
                    swordAngleDeg = 198f,
                    swordHeldByTwoHands = true
                )
                val strike = idle.copy(
                    hipOffsetX = 24f,
                    hipHeight = 78f,
                    torsoLeanDeg = 34f,
                    frontShoulderDeg = -18f,
                    frontElbowDeg = -28f,
                    frontHipDeg = -40f,
                    frontKneeDeg = -98f,
                    backHipDeg = -142f,
                    backKneeDeg = -150f,
                    swordAngleDeg = -52f,
                    swordHeldByTwoHands = true
                )
                wind to strike
            }

            SwordSwingStyle.QUICK_THRUST -> {
                // Parryable straight mid-line sword thrust (saplama)
                val wind = idle.copy(
                    hipOffsetX = -16f,
                    hipHeight = 82f,
                    torsoLeanDeg = 22f,
                    frontShoulderDeg = -132f,
                    frontElbowDeg = -108f,
                    backShoulderDeg = -118f,
                    backElbowDeg = -95f,
                    frontHipDeg = -50f,
                    frontKneeDeg = -100f,
                    backHipDeg = -134f,
                    backKneeDeg = -144f,
                    swordAngleDeg = -8f,
                    swordHeldByTwoHands = true
                )
                val strike = idle.copy(
                    hipOffsetX = 26f,
                    hipHeight = 84f,
                    torsoLeanDeg = 36f,
                    frontShoulderDeg = 6f,
                    frontElbowDeg = 2f,
                    frontHipDeg = -36f,
                    frontKneeDeg = -96f,
                    backHipDeg = -148f,
                    backKneeDeg = -156f,
                    swordAngleDeg = 2f,
                    swordHeldByTwoHands = true
                )
                wind to strike
            }

            SwordSwingStyle.REVERSE_UP -> {
                val wind = idle.copy(
                    hipOffsetX = -6f,
                    hipHeight = 78f,
                    torsoLeanDeg = 24f,
                    frontShoulderDeg = -66f,
                    frontElbowDeg = -84f,
                    swordAngleDeg = -126f
                )
                val strike = idle.copy(
                    hipOffsetX = 20f,
                    hipHeight = 96f,
                    torsoLeanDeg = 4f,
                    frontShoulderDeg = 76f,
                    frontElbowDeg = 64f,
                    frontHipDeg = -50f,
                    frontKneeDeg = -92f,
                    backHipDeg = -132f,
                    backKneeDeg = -140f,
                    swordAngleDeg = 86f
                )
                wind to strike
            }

            SwordSwingStyle.HORIZONTAL_SWEEP -> {
                val wind = idle.copy(
                    hipOffsetX = -14f,
                    torsoLeanDeg = -8f,
                    frontShoulderDeg = -138f,
                    frontElbowDeg = -122f,
                    swordAngleDeg = -168f
                )
                val strike = idle.copy(
                    hipOffsetX = 22f,
                    hipHeight = 84f,
                    torsoLeanDeg = 28f,
                    frontShoulderDeg = 14f,
                    frontElbowDeg = 10f,
                    frontHipDeg = -44f,
                    frontKneeDeg = -96f,
                    backHipDeg = -138f,
                    backKneeDeg = -146f,
                    swordAngleDeg = 6f
                )
                wind to strike
            }
        }
    }

    private fun computeBossSwordPose(
        boss: BossState,
        idle: StickPose,
        preset: AttackSpeedPreset,
        bossType: BossType = BossType.CRIMSON_RONIN,
        cosmic: CosmicEntityState = CosmicEntityState()
    ): StickPose {
        val pattern = boss.activePattern ?: return idle
        val hit = pattern.hits.getOrNull(boss.currentHitIndex) ?: return idle
        val effBoss = if (bossType == BossType.COSMIC_ENTITY && cosmic.riftActive) {
            cosmic.riftCurrentBoss ?: BossType.COSMIC_ENTITY
        } else {
            bossType
        }
        val isYukina = effBoss == BossType.WHITE_KUNOICHI
        val isAngel = effBoss == BossType.CELESTIAL_ANGEL
        val isCosmicOwn = bossType == BossType.COSMIC_ENTITY && !cosmic.riftActive
        val isRiftYomi = bossType == BossType.COSMIC_ENTITY &&
            cosmic.riftActive &&
            cosmic.riftCurrentKind == CosmicRiftAttackKind.YOMI_MIRROR_BLITZ
        val effectivePreset = if (isYukina) AttackSpeedPreset.FLUID else preset
        val effectiveSpeed = if (isYukina) 1.00f else null
        val effectivePhase = if (isYukina || isAngel || isCosmicOwn || isRiftYomi) 1 else boss.phase
        val cosmicTimeMul = when {
            isCosmicOwn && boss.phase >= 2 -> CombatEngine.COSMIC_PHASE2_TIME_MUL
            isRiftYomi -> 0.62f
            else -> 1.0f
        }
        val speedMul = if (effectivePhase >= 2) 0.90f else 1.0f
        val (windPose, strikePose) = swordStylePoses(hit.style, idle)

        return when (boss.hitSubPhase) {
            HitSubPhase.WINDUP -> {
                val dur = (effectivePreset.windupDuration(hit, effectivePhase, effectiveSpeed) * cosmicTimeMul).coerceAtLeast(0.03f)
                val t = easeOutCubic((boss.hitSubTimer / dur).coerceIn(0f, 1f))
                lerpPose(idle, windPose, t)
            }
            HitSubPhase.ACTIVE -> {
                val dur = (effectivePreset.swingDuration(hit, effectivePhase, effectiveSpeed) * cosmicTimeMul).coerceAtLeast(0.05f)
                val norm = (boss.hitSubTimer / dur).coerceIn(0f, 1f)
                val curved = effectivePreset.applyCurve(norm)
                lerpPose(windPose, strikePose, curved)
            }
            HitSubPhase.RECOVERY -> {
                val dur = (pattern.recoverySec * speedMul * 0.68f).coerceAtLeast(0.09f)
                val t = easeInOutCubic((boss.hitSubTimer / dur).coerceIn(0f, 1f))
                lerpPose(strikePose, idle, t)
            }
        }
    }

    /**
     * Computes agile kunoichi sword-strike poses for Boss 2's Phase 2 Twin Shadow Clone.
     * Locked to Yukina's fixed 1.00x tempo to match CombatEngine 1:1.
     */
    fun computeTwinClonePose(
        clone: TwinCloneState,
        worldTime: Float,
        preset: AttackSpeedPreset = AttackSpeedPreset.FLUID,
        isPhase2Split: Boolean = false,
        splitProgress: Float = 1f
    ): StickPose {
        val breathe = sin(worldTime * 5.2f + 1.1f)
        val idle = kunoichiIdleBase.copy(
            hipHeight = kunoichiIdleBase.hipHeight + breathe * 2.4f,
            torsoLeanDeg = kunoichiIdleBase.torsoLeanDeg + breathe * 2.2f,
            frontShoulderDeg = kunoichiIdleBase.frontShoulderDeg + breathe * 3.5f,
            swordAngleDeg = kunoichiIdleBase.swordAngleDeg + breathe * 3f
        )

        if (isPhase2Split) {
            val splitLeapPose = idle.copy(
                hipHeight = 94f,
                torsoLeanDeg = 32f,
                frontShoulderDeg = -18f,
                frontElbowDeg = 20f,
                backShoulderDeg = -160f,
                backElbowDeg = -134f,
                frontHipDeg = -24f,
                frontKneeDeg = -136f,
                backHipDeg = -148f,
                backKneeDeg = -162f,
                swordAngleDeg = -168f
            )
            val lockOnGuard = idle.copy(
                hipHeight = 80f,
                torsoLeanDeg = 20f,
                frontShoulderDeg = 114f,
                frontElbowDeg = 138f,
                backShoulderDeg = -136f,
                backElbowDeg = -96f,
                frontHipDeg = -50f,
                frontKneeDeg = -112f,
                backHipDeg = -132f,
                backKneeDeg = -144f,
                swordAngleDeg = 128f
            )
            return when {
                splitProgress < 0.78f -> {
                    val sp = ((splitProgress - 0.34f) / 0.44f).coerceIn(0f, 1f)
                    if (sp < 0.72f) splitLeapPose
                    else lerpPose(splitLeapPose, lockOnGuard, easeInOutCubic(((sp - 0.72f) / 0.28f).coerceIn(0f, 1f)))
                }
                else -> lerpPose(lockOnGuard, idle, easeInOutCubic(((splitProgress - 0.78f) / 0.22f).coerceIn(0f, 1f)))
            }
        }

        val basePose = if (!clone.attacking || clone.currentHit == null) {
            idle
        } else {
            val hit = clone.currentHit
            val effectivePreset = AttackSpeedPreset.FLUID
            val (windPose, strikePose) = swordStylePoses(clone.currentStyle, idle)
            when (clone.hitSubPhase) {
                HitSubPhase.WINDUP -> {
                    val dur = effectivePreset.windupDuration(hit, phase = 1, speedOverride = 1.00f)
                    val t = easeOutCubic((clone.hitSubTimer / dur).coerceIn(0f, 1f))
                    lerpPose(idle, windPose, t)
                }
                HitSubPhase.ACTIVE -> {
                    val dur = effectivePreset.swingDuration(hit, phase = 1, speedOverride = 1.00f)
                    val norm = (clone.hitSubTimer / dur).coerceIn(0f, 1f)
                    val curved = effectivePreset.applyCurve(norm)
                    lerpPose(windPose, strikePose, curved)
                }
                HitSubPhase.RECOVERY -> {
                    val t = easeInOutCubic((clone.hitSubTimer / 0.16f).coerceIn(0f, 1f))
                    lerpPose(strikePose, idle, t)
                }
            }
        }

        if (clone.parryRecoilTimer > 0f) {
            val u = (clone.parryRecoilTimer / clone.parryRecoilDuration.coerceAtLeast(0.01f)).coerceIn(0f, 1f)
            val impulse = u * u
            val recoilPose = basePose.copy(
                hipOffsetX = basePose.hipOffsetX - 14f,
                torsoLeanDeg = basePose.torsoLeanDeg - 18f,
                frontShoulderDeg = 136f,
                frontElbowDeg = 160f,
                swordAngleDeg = 184f
            )
            return lerpPose(basePose, recoilPose, impulse)
        }
        return basePose
    }

    /**
     * Computes sword-strike, parry recoil, and exhausted tired poses for each of the 4 bosses
     * summoned simultaneously during Boss 5 Phase 5's Quad-Portal Climax.
     */
    fun computeQuadFighterPose(
        fighter: QuadRiftFighter,
        worldTime: Float,
        preset: AttackSpeedPreset = AttackSpeedPreset.FLUID
    ): StickPose {
        val breathe = sin(worldTime * 4.8f + fighter.bossType.orderNumber * 1.3f)
        val template = when (fighter.bossType) {
            BossType.WHITE_KUNOICHI -> kunoichiIdleBase
            BossType.MIND_READER -> mindReaderIdleBase
            BossType.CELESTIAL_ANGEL -> angelIdleBase
            else -> bossIdleBase
        }
        val idle = template.copy(
            hipHeight = template.hipHeight + breathe * 2.4f,
            torsoLeanDeg = template.torsoLeanDeg + breathe * 2.2f,
            frontShoulderDeg = template.frontShoulderDeg + breathe * 3.5f,
            swordAngleDeg = template.swordAngleDeg + breathe * 3f
        )

        if (fighter.isTired) {
            val pant = sin(worldTime * 7.8f + fighter.bossType.orderNumber)
            return bossStaggered.copy(
                hipHeight = 64f + pant * 3.5f,
                torsoLeanDeg = 34f + pant * 4.5f,
                headTiltDeg = -22f + pant * 3f
            )
        }

        val basePose = if (!fighter.isActiveAttacker || fighter.currentHit == null) {
            idle
        } else {
            val (windPose, strikePose) = swordStylePoses(fighter.currentStyle, idle)
            when (fighter.hitSubPhase) {
                HitSubPhase.WINDUP -> {
                    val t = easeOutCubic((fighter.hitSubTimer / CombatEngine.COSMIC_QUAD_STRIKE_WINDUP_SEC).coerceIn(0f, 1f))
                    lerpPose(idle, windPose, t)
                }
                HitSubPhase.ACTIVE -> {
                    val norm = (fighter.hitSubTimer / CombatEngine.COSMIC_QUAD_STRIKE_ACTIVE_SEC).coerceIn(0f, 1f)
                    val curved = preset.applyCurve(norm)
                    lerpPose(windPose, strikePose, curved)
                }
                HitSubPhase.RECOVERY -> {
                    val t = easeInOutCubic((fighter.hitSubTimer / 0.16f).coerceIn(0f, 1f))
                    lerpPose(strikePose, idle, t)
                }
            }
        }

        if (fighter.parryRecoilTimer > 0f) {
            val u = (fighter.parryRecoilTimer / fighter.parryRecoilDuration.coerceAtLeast(0.01f)).coerceIn(0f, 1f)
            val impulse = u * u
            val recoilPose = basePose.copy(
                hipOffsetX = basePose.hipOffsetX - 14f,
                torsoLeanDeg = basePose.torsoLeanDeg - 18f,
                frontShoulderDeg = 138f,
                frontElbowDeg = 162f,
                swordAngleDeg = 186f
            )
            return lerpPose(basePose, recoilPose, impulse)
        }
        return basePose
    }

    /**
     * Computes real full-body shinobi poses for Boss 2 Phase 3's 100-Body Storm:
     * - OVERHEAD_DIVE: Yukina's real body leaping athletically downward from above (Dodge Left/Right)
     * - SIDE_LOW_SWEEP: Yukina's real body sprinting rapidly along the ground from the edges (Jump!)
     */
    fun computeFlyingKickPose(clone: FlyingKickClone, worldTime: Float): StickPose {
        val flutter = sin(worldTime * 22f + clone.index * 0.9f) * 2.5f
        val (coilPose, attackPose, recoverPose) = when (clone.kickType) {
            FlyingKickType.OVERHEAD_DIVE -> Triple(
                // Coiled shinobi jump takeoff crouch on her sky perch, ninjato drawn ready
                StickPose(
                    hipHeight = 76f,
                    torsoLeanDeg = 30f,
                    headTiltDeg = -10f,
                    frontShoulderDeg = 104f,
                    frontElbowDeg = 132f,
                    backShoulderDeg = -146f,
                    backElbowDeg = -114f,
                    frontHipDeg = -34f,
                    frontKneeDeg = -124f,
                    backHipDeg = -118f,
                    backKneeDeg = -146f,
                    swordAngleDeg = 148f
                ),
                // Dynamic full-body flying diving foot-kick (extended front kicking leg thrust straight downward-forward!)
                StickPose(
                    hipHeight = 84f,
                    torsoLeanDeg = -18f + flutter * 0.4f,
                    headTiltDeg = 18f,
                    frontShoulderDeg = -132f + flutter,
                    frontElbowDeg = -96f,
                    backShoulderDeg = 148f,
                    backElbowDeg = 166f,
                    frontHipDeg = -52f,
                    frontKneeDeg = -54f,
                    backHipDeg = -12f,
                    backKneeDeg = -138f,
                    swordAngleDeg = -152f
                ),
                // Crisp 3-point ninja landing crouch on the stone terrace
                StickPose(
                    hipHeight = 56f,
                    torsoLeanDeg = 40f,
                    frontShoulderDeg = -44f,
                    frontElbowDeg = -16f,
                    backShoulderDeg = -148f,
                    backElbowDeg = -120f,
                    frontHipDeg = -32f,
                    frontKneeDeg = -114f,
                    backHipDeg = -134f,
                    backKneeDeg = -156f,
                    swordAngleDeg = -142f
                )
            )

            FlyingKickType.SIDE_LOW_SWEEP, FlyingKickType.SIDE_HIGH_KICK -> {
                // Expressive 60 FPS anime shinobi sprint across the stone floor!
                val stride = sin(worldTime * 34f + clone.index * 1.9f)
                val hipBob = kotlin.math.abs(stride) * 8.5f
                Triple(
                    // Explosive low shinobi sprinter start at ground level (y = 0)
                    StickPose(
                        hipHeight = 64f,
                        torsoLeanDeg = 46f,
                        headTiltDeg = -14f,
                        frontShoulderDeg = -136f,
                        frontElbowDeg = -118f,
                        backShoulderDeg = -158f,
                        backElbowDeg = -138f,
                        frontHipDeg = -28f,
                        frontKneeDeg = -116f,
                        backHipDeg = -142f,
                        backKneeDeg = -154f,
                        swordAngleDeg = -164f
                    ),
                    // Full-body anime ninja sprint: high-drive pumping knees, rhythmic bob, ninjato swept sleekly behind!
                    StickPose(
                        hipHeight = 76f + hipBob,
                        torsoLeanDeg = 44f + stride * 5f,
                        headTiltDeg = -12f,
                        frontShoulderDeg = -144f + stride * 14f,
                        frontElbowDeg = -126f,
                        backShoulderDeg = -158f - stride * 18f,
                        backElbowDeg = -138f,
                        frontHipDeg = -58f + stride * 52f,
                        frontKneeDeg = -108f + stride * 34f,
                        backHipDeg = -58f - stride * 52f,
                        backKneeDeg = -108f - stride * 34f,
                        swordAngleDeg = -168f + stride * 4f
                    ),
                    // Crisp skidding ninja braking stance
                    StickPose(
                        hipHeight = 64f,
                        torsoLeanDeg = 22f,
                        frontShoulderDeg = -38f,
                        frontElbowDeg = -12f,
                        backShoulderDeg = -146f,
                        backElbowDeg = -124f,
                        frontHipDeg = -40f,
                        frontKneeDeg = -106f,
                        backHipDeg = -136f,
                        backKneeDeg = -152f,
                        swordAngleDeg = -145f
                    )
                )
            }
        }

        return when (clone.phase) {
            FlyingKickPhase.TELEGRAPH -> {
                val p = (clone.timer / clone.telegraphDur.coerceAtLeast(0.05f)).coerceIn(0f, 1f)
                lerpPose(coilPose, attackPose, easeOutCubic((p - 0.55f).coerceAtLeast(0f) / 0.45f))
            }
            FlyingKickPhase.DIVING -> attackPose
            FlyingKickPhase.RECOVERY -> {
                val p = (clone.timer / 0.08f).coerceIn(0f, 1f)
                lerpPose(attackPose, recoverPose, easeOutCubic(p))
            }
        }
    }

    private fun absSin(v: Float): Float = kotlin.math.abs(sin(v))

    // ------------------------------------------------------------------------
    // FORWARD KINEMATICS (World-Space Joint Calculation)
    // ------------------------------------------------------------------------

    fun buildSkeleton(
        rootX: Float,
        rootY: Float,
        facing: Float,
        scale: Float,
        pose: StickPose,
        swordLength: Float
    ): SkeletonJoints {
        fun dir(deg: Float): Vec2 {
            val rad = deg * (PI / 180.0)
            return Vec2((cos(rad) * facing).toFloat(), sin(rad).toFloat())
        }

        val torsoLen = 54f * scale
        val neckLen = 14f * scale
        val upperArmLen = 30f * scale
        val lowerArmLen = 28f * scale
        val upperLegLen = 44f * scale
        val lowerLegLen = 42f * scale

        val pelvis = Vec2(rootX + pose.hipOffsetX * facing * scale, rootY + pose.hipHeight * scale)
        val spineDir = dir(90f - pose.torsoLeanDeg)
        val torsoMid = Vec2(pelvis.x + spineDir.x * (torsoLen * 0.52f), pelvis.y + spineDir.y * (torsoLen * 0.52f))
        val neck = Vec2(pelvis.x + spineDir.x * torsoLen, pelvis.y + spineDir.y * torsoLen)
        val headDir = dir(90f - pose.torsoLeanDeg + pose.headTiltDeg)
        val head = Vec2(neck.x + headDir.x * neckLen, neck.y + headDir.y * neckLen)

        val fArm1 = dir(pose.frontShoulderDeg)
        val frontElbow = Vec2(neck.x + fArm1.x * upperArmLen, neck.y + fArm1.y * upperArmLen)
        val fArm2 = dir(pose.frontElbowDeg)
        val frontHand = Vec2(frontElbow.x + fArm2.x * lowerArmLen, frontElbow.y + fArm2.y * lowerArmLen)

        val sDir = dir(pose.swordAngleDeg)

        val bArm1 = dir(pose.backShoulderDeg)
        val backElbow = Vec2(neck.x + bArm1.x * upperArmLen, neck.y + bArm1.y * upperArmLen)
        val bArm2 = dir(pose.backElbowDeg)
        val backHand = if (pose.swordHeldByTwoHands && !pose.swordPlantedInGround) {
            Vec2(frontHand.x - sDir.x * 12f * scale, frontHand.y - sDir.y * 12f * scale)
        } else {
            Vec2(backElbow.x + bArm2.x * lowerArmLen, backElbow.y + bArm2.y * lowerArmLen)
        }

        val fLeg1 = dir(pose.frontHipDeg)
        val frontKnee = Vec2(pelvis.x + fLeg1.x * upperLegLen, pelvis.y + fLeg1.y * upperLegLen)
        val fLeg2 = dir(pose.frontKneeDeg)
        val frontFoot = Vec2(frontKnee.x + fLeg2.x * lowerLegLen, (frontKnee.y + fLeg2.y * lowerLegLen).coerceAtLeast(rootY))

        val bLeg1 = dir(pose.backHipDeg)
        val backKnee = Vec2(pelvis.x + bLeg1.x * upperLegLen, pelvis.y + bLeg1.y * upperLegLen)
        val bLeg2 = dir(pose.backKneeDeg)
        val backFoot = Vec2(backKnee.x + bLeg2.x * lowerLegLen, (backKnee.y + bLeg2.y * lowerLegLen).coerceAtLeast(rootY))

        val swordHilt: Vec2
        val swordTip: Vec2
        if (pose.swordPlantedInGround) {
            val plantX = rootX + facing * 14f * scale
            swordTip = Vec2(plantX, rootY + 2f)
            swordHilt = Vec2(plantX, rootY + swordLength * 0.92f)
        } else {
            swordHilt = frontHand
            swordTip = Vec2(swordHilt.x + sDir.x * swordLength, swordHilt.y + sDir.y * swordLength)
        }

        return SkeletonJoints(
            pelvis = pelvis,
            torsoMid = torsoMid,
            neck = neck,
            head = head,
            frontElbow = frontElbow,
            frontHand = frontHand,
            backElbow = backElbow,
            backHand = backHand,
            frontKnee = frontKnee,
            frontFoot = frontFoot,
            backKnee = backKnee,
            backFoot = backFoot,
            swordHilt = swordHilt,
            swordTip = swordTip
        )
    }
}
