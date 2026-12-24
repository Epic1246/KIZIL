package com.example.game.render

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import com.example.game.engine.CombatEngine
import com.example.game.model.*
import com.example.ui.theme.SunsetGold
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Renders Boss 4 — Gök Meleği Seraf:
 * Winged white-and-gold angelic samurai-seraphim with modular 2D anime sprites
 * ([AnimeSpriteBank.hasAngelRig]) + procedural anime-cel fallback, articulated flapping
 * feathered wings, glowing golden halo, true invisibility fade (Phase 2 slow-mo & Phase 3
 * instant air stealth), Phase 3 cloud flight trajectory guides, and ground updraft vortex.
 */
internal object AngelRenderer {

    const val ANGEL_SCALE = 1.08f
    const val ANGEL_SWORD_LEN = 128f

    private val AngelWhite = Color(0xFFFAFBFF)
    private val AngelCream = Color(0xFFF6EFD8)
    private val AngelGold = Color(0xFFF5C842)
    private val AngelGoldBright = Color(0xFFFFF0A6)
    private val AngelGoldDeep = Color(0xFFC48C1C)
    private val AngelInk = Color(0xFF1A1822)

    private val shimmerGoldFilter: ColorFilter = ColorFilter.colorMatrix(
        ColorMatrix(
            floatArrayOf(
                1.18f, 0f, 0f, 0f, 34f,
                0f, 1.12f, 0f, 0f, 24f,
                0f, 0f, 0.85f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            )
        )
    )

    private val wingBackFilter: ColorFilter = ColorFilter.colorMatrix(
        ColorMatrix(
            floatArrayOf(
                0.86f, 0f, 0f, 0f, 0f,
                0f, 0.84f, 0f, 0f, 0f,
                0f, 0f, 0.88f, 0f, 0f,
                0f, 0f, 0f, 0.92f, 0f
            )
        )
    )

    private val updraftPathScratch = Path()

    fun effectiveOpacity(boss: BossState, angel: AngelBossState): Float {
        if (boss.action == BossAction.DEFEATED) return 1f
        if (boss.action == BossAction.ANGEL_VANISH_SLOWMO) {
            return angel.opacity.coerceIn(0f, 1f)
        }
        if (angel.invisible) {
            // Brief ghostly shimmer right as each invisible combo attack begins, fading swiftly back to invisible!
            if (boss.action == BossAction.SWORD_COMBO && angel.shimmerTimer > 0f) {
                val dur = CombatEngine.ANGEL_COMBO_START_SHIMMER_SEC.coerceAtLeast(0.01f)
                val p = (1f - angel.shimmerTimer / dur).coerceIn(0f, 1f)
                return sin(p * PI.toFloat()).coerceIn(0f, 1f) * 0.34f
            }
            // Strictly 100% invisible when attacking otherwise (e.g., Phase 2 flight swoop)!
            val isNonAttacking = boss.action == BossAction.IDLE || boss.action == BossAction.APPROACH
            if (isNonAttacking && angel.distantFlickerTimer > 0f) {
                val dur = angel.distantFlickerDuration.coerceAtLeast(0.01f)
                val p = (1f - angel.distantFlickerTimer / dur).coerceIn(0f, 1f)
                // Very faint ghostly silhouette that softly fades in and vanishes again from afar
                return sin(p * PI.toFloat()).coerceIn(0f, 1f) * 0.24f
            }
            return 0f
        }
        return angel.opacity.coerceIn(0f, 1f)
    }

    /** Draws the dramatic rising updraft wind vortex & rushing air ribbons during Phase 3 ascent! */
    fun DrawScope.drawUpdraftVortex(
        snapshot: CombatSnapshot,
        tr: WorldTransform
    ) {
        val intensity = snapshot.angel.updraftIntensity
        if (intensity <= 0.02f) return
        val worldTime = snapshot.worldTime

        val columnCount = 7
        for (i in 0 until columnCount) {
            val frac = (i / (columnCount - 1f)) * 2f - 1f
            val baseX = size.width * (0.5f + frac * 0.44f) + sin(worldTime * 4.5f + i * 1.4f) * 26f
            val colW = size.width * (0.045f + (i % 3) * 0.018f)
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color(0xFFFFF8DC).copy(alpha = 0.22f * intensity),
                        Color(0xFFFFFFFF).copy(alpha = 0.34f * intensity),
                        AngelGoldBright.copy(alpha = 0.26f * intensity)
                    )
                ),
                topLeft = Offset(baseX - colW * 0.5f, 0f),
                size = Size(colW, size.height)
            )

            // Rapidly rising curved wind ribbons streaming upward
            val scroll = ((worldTime * (2.6f + (i % 3) * 0.6f) + i * 0.29f) % 1f)
            val yBot = size.height * (1.15f - scroll * 1.35f)
            val yTop = yBot - size.height * 0.28f
            updraftPathScratch.rewind()
            updraftPathScratch.moveTo(baseX - 18f, yBot)
            updraftPathScratch.quadraticTo(baseX + 24f, (yBot + yTop) * 0.5f, baseX - 10f, yTop)
            drawPath(
                path = updraftPathScratch,
                color = Color.White.copy(alpha = 0.58f * intensity),
                style = Stroke(width = 3.2f, cap = StrokeCap.Round)
            )
            drawPath(
                path = updraftPathScratch,
                color = AngelGoldBright.copy(alpha = 0.45f * intensity),
                style = Stroke(width = 7.5f, cap = StrokeCap.Round)
            )
        }
    }

    /** Draws flight swoop aiming corridor (Phase 3 cloud 4-way dodge guide + subtle Phase 1 cue). */
    fun DrawScope.drawAngelFlightTelegraph(
        snapshot: CombatSnapshot,
        tr: WorldTransform
    ) {
        val b = snapshot.boss
        val a = snapshot.angel
        if (b.action != BossAction.ANGEL_FLIGHT_SWOOP) return
        if (a.invisible) return // Zero visual tell while invisible in Phase 2!
        if (a.flightPhase != AngelFlightPhase.WINDUP && a.flightPhase != AngelFlightPhase.DASHING) return

        val pulse = 0.72f + 0.28f * sin(snapshot.worldTime * 36f)
        val alpha = if (a.flightPhase == AngelFlightPhase.WINDUP) {
            (0.45f + 0.55f * (a.flightTimer / a.flightTelegraphDur.coerceAtLeast(0.01f)).coerceIn(0f, 1f)) * pulse
        } else {
            0.35f
        }

        val start = tr.toScreen(a.flightStartX, a.flightStartY + 86f)
        val end = tr.toScreen(a.flightTargetX, a.flightTargetY + 86f)

        // Luminous golden-white trajectory ribbon showing exact flight path
        drawLine(
            color = AngelGold.copy(alpha = 0.34f * alpha),
            start = start,
            end = end,
            strokeWidth = tr.len(if (a.cloudArenaActive) 34f else 22f),
            cap = StrokeCap.Round
        )
        drawLine(
            color = AngelGoldBright.copy(alpha = 0.72f * alpha),
            start = start,
            end = end,
            strokeWidth = tr.len(7f),
            cap = StrokeCap.Round
        )
        drawLine(
            color = Color.White.copy(alpha = 0.92f * alpha),
            start = start,
            end = end,
            strokeWidth = 2.6f,
            cap = StrokeCap.Round
        )

        if (a.cloudArenaActive && a.flightPhase == AngelFlightPhase.WINDUP) {
            val aimPt = tr.toScreen(a.flightAimX, a.flightAimY + 72f)
            val ringR = tr.len(42f * (1.25f - 0.35f * (a.flightTimer / a.flightTelegraphDur.coerceAtLeast(0.01f)).coerceIn(0f, 1f)))
            drawCircle(
                color = AngelGold.copy(alpha = 0.75f * alpha),
                radius = ringR,
                center = aimPt,
                style = Stroke(width = 3.2f)
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.85f * alpha),
                radius = ringR * 0.55f,
                center = aimPt,
                style = Stroke(width = 2.0f)
            )
        }
    }

    fun DrawScope.drawAngelBoss(
        boss: BossState,
        angel: AngelBossState,
        joints: SkeletonJoints,
        tr: WorldTransform,
        worldTime: Float,
        spriteBank: AnimeSpriteBank? = null
    ) {
        val alpha = effectiveOpacity(boss, angel)
        val isVanishSlowMo = boss.action == BossAction.ANGEL_VANISH_SLOWMO
        if (alpha <= 0.01f && !isVanishSlowMo) return

        val hurtFlash = boss.hurtFlashTimer > 0f
        val isShimmerOnly = angel.invisible && boss.action != BossAction.STAGGERED && boss.action != BossAction.DEFEATED
        val scale = ANGEL_SCALE
        val pPelvis = tr.toScreen(joints.pelvis)
        val pNeck = tr.toScreen(joints.neck)
        val pHead = tr.toScreen(joints.head)
        val bodyCenter = Offset((pPelvis.x + pNeck.x) * 0.5f, (pPelvis.y + pNeck.y) * 0.5f)
        val pulse = 0.78f + 0.22f * sin(worldTime * 5.8f)

        // 1a. Extended Dramatic Slow-Mo Vanish Celestial Backdrop VFX (runs across full 0..1 vanish arc, even after opacity hits 0!)
        if (isVanishSlowMo) {
            drawAngelVanishBackdropVfx(boss, bodyCenter, tr, worldTime, scale)
        }

        if (alpha <= 0.01f) {
            if (isVanishSlowMo) {
                drawAngelVanishForegroundFlash(boss, bodyCenter, tr, scale)
            }
            return
        }

        // 1. Radiant Golden-White Celestial Halo Aura behind Seraf (kept ultra-faint during combo-start ghost shimmer)
        val auraScaleAlpha = if (isShimmerOnly) 0.45f else 1f
        val auraR = tr.len(if (boss.action == BossAction.ANGEL_FLIGHT_SWOOP) 142f else 118f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    AngelGoldBright.copy(alpha = 0.34f * alpha * pulse * auraScaleAlpha),
                    AngelGold.copy(alpha = 0.18f * alpha * pulse * auraScaleAlpha),
                    Color.Transparent
                ),
                center = bodyCenter,
                radius = auraR
            ),
            radius = auraR,
            center = bodyCenter
        )

        // 2. Articulated Double Feathered Angel Wings (behind torso)
        val useShimmerFilter = isShimmerOnly || (isVanishSlowMo && alpha < 0.78f)
        drawAngelWings(
            spriteBank = spriteBank,
            pNeck = pNeck,
            pPelvis = pPelvis,
            facing = boss.facing,
            tr = tr,
            scale = scale,
            worldTime = worldTime,
            boss = boss,
            alpha = alpha,
            hurtFlash = hurtFlash,
            isShimmer = useShimmerFilter
        )

        // 3. Wing-swoop golden ghost trail while visibly dashing
        if (boss.action == BossAction.ANGEL_FLIGHT_SWOOP && angel.flightPhase == AngelFlightPhase.DASHING && alpha > 0.4f) {
            val dx = angel.flightTargetX - angel.flightStartX
            val dy = angel.flightTargetY - angel.flightStartY
            val dist = hypot(dx, dy).coerceAtLeast(1f)
            for (g in 1..2) {
                val gx = boss.x - (dx / dist) * 34f * g
                val gy = (boss.y - (dy / dist) * 34f * g).coerceAtLeast(0f)
                val gJoints = StickmanRig.buildSkeleton(
                    rootX = gx,
                    rootY = gy,
                    facing = boss.facing,
                    scale = scale,
                    pose = StickmanRig.computeBossPose(boss, worldTime, AttackSpeedPreset.FLUID, BossType.CELESTIAL_ANGEL),
                    swordLength = ANGEL_SWORD_LEN
                )
                with(CharacterRenderer) {
                    drawGhostSilhouette(
                        joints = gJoints,
                        tr = tr,
                        color = AngelGoldBright.copy(alpha = (0.28f / g) * alpha),
                        scale = scale
                    )
                }
            }
        }

        // 4. Character Rig: Modular 2D Anime Sprites OR Procedural Cel Fallback
        val tintOverride = if (useShimmerFilter) shimmerGoldFilter else null
        if (spriteBank != null && spriteBank.hasAngelRig) {
            drawAnimeAngelRig(
                spriteBank = spriteBank,
                joints = joints,
                facing = boss.facing,
                tr = tr,
                scale = scale,
                alpha = alpha,
                hurtFlash = hurtFlash,
                tintOverride = tintOverride
            )
        } else {
            drawProceduralAngelBody(
                joints = joints,
                facing = boss.facing,
                tr = tr,
                scale = scale,
                alpha = alpha,
                hurtFlash = hurtFlash,
                worldTime = worldTime
            )
        }

        // 5. Floating Luminous Golden Halo Ring above hood!
        val haloCenter = Offset(
            pHead.x - boss.facing * tr.len(4f * scale),
            pHead.y - tr.len(29f * scale) + sin(worldTime * 4.2f) * tr.len(2.4f)
        )
        val haloRx = tr.len(22f * scale)
        val haloRy = tr.len(6.8f * scale)
        withTransform({
            translate(haloCenter.x, haloCenter.y)
            rotate(degrees = -boss.facing * 11f, pivot = Offset.Zero)
        }) {
            drawOval(
                color = AngelGold.copy(alpha = 0.45f * alpha * pulse),
                topLeft = Offset(-haloRx * 1.12f, -haloRy * 1.25f),
                size = Size(haloRx * 2.24f, haloRy * 2.5f),
                style = Stroke(width = tr.len(6.5f * scale))
            )
            drawOval(
                color = AngelGoldBright.copy(alpha = 0.95f * alpha),
                topLeft = Offset(-haloRx, -haloRy),
                size = Size(haloRx * 2f, haloRy * 2f),
                style = Stroke(width = tr.len(2.8f * scale))
            )
            drawOval(
                color = Color.White.copy(alpha = 0.90f * alpha),
                topLeft = Offset(-haloRx * 0.96f, -haloRy * 0.92f),
                size = Size(haloRx * 1.92f, haloRy * 1.84f),
                style = Stroke(width = 1.4f)
            )
        }

        // 6. Stagger Orbiting Golden Stars (both 1.25s parry stagger and 10s ground crash stagger!)
        if (boss.action == BossAction.STAGGERED) {
            val isLongStagger = boss.actionDuration >= 5f
            val haloY = pHead.y - tr.len(38f * scale)
            val starCount = if (isLongStagger) 4 else 3
            for (i in 0 until starCount) {
                val ang = worldTime * 6.4f + i * (PI.toFloat() * 2f / starCount)
                val sx = pHead.x + cos(ang) * tr.len(30f * scale)
                val sy = haloY + sin(ang) * tr.len(8.5f * scale)
                drawCircle(color = SunsetGold.copy(alpha = alpha), radius = tr.len(4.8f), center = Offset(sx, sy))
                drawCircle(color = Color.White.copy(alpha = alpha), radius = tr.len(2.2f), center = Offset(sx, sy))
            }
        }

        // 7. Blade-tip parry telegraph glint (ONLY when visible!)
        if (boss.telegraphGlintAlpha > 0.05f && !angel.invisible) {
            val tip = tr.toScreen(joints.swordTip)
            with(CharacterRenderer) {
                drawGlintStar(
                    center = tip,
                    radius = tr.len(30f),
                    alpha = boss.telegraphGlintAlpha * alpha,
                    color = AngelGoldBright
                )
            }
        }

        // 8. Foreground vanish flare / dissolving starburst when in slow-mo vanish
        if (isVanishSlowMo) {
            drawAngelVanishForegroundFlash(boss, bodyCenter, tr, scale)
        }
    }

    /** Heavenly light column, rotating sacred 8-ray starburst, rising feather wisps & divine rings during ANGEL_VANISH_SLOWMO. */
    private fun DrawScope.drawAngelVanishBackdropVfx(
        boss: BossState,
        bodyCenter: Offset,
        tr: WorldTransform,
        worldTime: Float,
        scale: Float
    ) {
        val t = (boss.actionTimer / boss.actionDuration.coerceAtLeast(0.01f)).coerceIn(0f, 1f)
        val env = sin(t * PI.toFloat()).coerceIn(0f, 1f)

        // 1. Descending heavenly vertical column of sacred light
        val colWidth = tr.len(
            when {
                t < 0.72f -> 95f + 85f * sin((t / 0.72f) * PI.toFloat() * 0.5f)
                else -> 180f * (1f - ((t - 0.72f) / 0.28f).coerceIn(0f, 1f))
            }
        ).coerceAtLeast(2f)
        drawRect(
            brush = Brush.horizontalGradient(
                colors = listOf(
                    Color.Transparent,
                    AngelGold.copy(alpha = 0.22f * env),
                    Color.White.copy(alpha = 0.34f * env),
                    AngelGold.copy(alpha = 0.22f * env),
                    Color.Transparent
                ),
                startX = bodyCenter.x - colWidth,
                endX = bodyCenter.x + colWidth
            ),
            topLeft = Offset(bodyCenter.x - colWidth, 0f),
            size = Size(colWidth * 2f, size.height)
        )

        // 2. Rotating 8-ray sacred celestial starburst behind Seraf
        if (t in 0.06f..0.88f) {
            val rayEnv = sin(((t - 0.06f) / 0.82f) * PI.toFloat()).coerceIn(0f, 1f)
            val baseRot = worldTime * 1.4f + t * 2.2f
            val rayLen = tr.len((130f + 110f * rayEnv) * scale)
            for (i in 0 until 8) {
                val ang = baseRot + i * (PI.toFloat() / 4f)
                val len = if (i % 2 == 0) rayLen else rayLen * 0.68f
                val endPt = Offset(bodyCenter.x + cos(ang) * len, bodyCenter.y + sin(ang) * len)
                drawLine(
                    color = AngelGoldBright.copy(alpha = 0.42f * rayEnv),
                    start = bodyCenter,
                    end = endPt,
                    strokeWidth = tr.len(if (i % 2 == 0) 6.5f else 3.8f),
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = Color.White.copy(alpha = 0.52f * rayEnv),
                    start = bodyCenter,
                    end = Offset(bodyCenter.x + cos(ang) * len * 0.6f, bodyCenter.y + sin(ang) * len * 0.6f),
                    strokeWidth = tr.len(2.2f),
                    cap = StrokeCap.Round
                )
            }
        }

        // 3. Expanding concentric divine light ripples (4 overlapping waves)
        for (r in 0..3) {
            val wave = ((t * 2.1f + r * 0.25f) % 1f)
            val ringAlpha = (1f - wave) * 0.80f * env
            drawCircle(
                color = AngelGoldBright.copy(alpha = ringAlpha),
                radius = tr.len(28f + wave * 235f),
                center = bodyCenter,
                style = Stroke(width = tr.len(5.2f) * (1f - wave * 0.65f))
            )
            drawCircle(
                color = Color.White.copy(alpha = ringAlpha * 0.7f),
                radius = tr.len(24f + wave * 228f),
                center = bodyCenter,
                style = Stroke(width = 1.6f)
            )
        }

        // 4. Rising translucent golden feather-light wisps spiraling skyward around Seraf
        for (f in 0 until 10) {
            val phase = ((t * 1.85f + f * 0.11f) % 1f)
            val spiralAng = f * 1.3f + phase * 4.8f
            val rx = tr.len((32f + phase * 95f) * scale)
            val fx = bodyCenter.x + cos(spiralAng) * rx
            val fy = bodyCenter.y + tr.len(70f * scale) - phase * tr.len(260f * scale)
            val fAlpha = sin(phase * PI.toFloat()).coerceIn(0f, 1f) * 0.85f * env
            val fLen = tr.len(16f * scale)
            drawLine(
                color = AngelGoldBright.copy(alpha = fAlpha),
                start = Offset(fx - cos(spiralAng) * fLen * 0.5f, fy + fLen * 0.4f),
                end = Offset(fx + cos(spiralAng) * fLen * 0.5f, fy - fLen * 0.4f),
                strokeWidth = tr.len(4.4f * scale),
                cap = StrokeCap.Round
            )
            drawCircle(
                color = Color.White.copy(alpha = fAlpha),
                radius = tr.len(2.4f * scale),
                center = Offset(fx, fy)
            )
        }
    }

    /** Crisp anime vanishing-point cross-flare right as Seraf finishes dissolving into pure invisibility! */
    private fun DrawScope.drawAngelVanishForegroundFlash(
        boss: BossState,
        bodyCenter: Offset,
        tr: WorldTransform,
        scale: Float
    ) {
        val t = (boss.actionTimer / boss.actionDuration.coerceAtLeast(0.01f)).coerceIn(0f, 1f)
        if (t < 0.68f) return
        val u = ((t - 0.68f) / 0.32f).coerceIn(0f, 1f)
        val flashEnv = sin(u * PI.toFloat()).coerceIn(0f, 1f)
        val coreR = tr.len((58f * (1f - u * 0.55f)) * scale)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.92f * flashEnv),
                    AngelGoldBright.copy(alpha = 0.68f * flashEnv),
                    Color.Transparent
                ),
                center = bodyCenter,
                radius = coreR * 1.9f
            ),
            radius = coreR * 1.9f,
            center = bodyCenter
        )
        // Sharp anime horizontal & vertical cross-star collapse
        val hLen = tr.len((240f * flashEnv + 45f) * scale)
        val vLen = tr.len((195f * flashEnv + 35f) * scale)
        drawLine(
            color = AngelGoldBright.copy(alpha = 0.85f * flashEnv),
            start = Offset(bodyCenter.x - hLen, bodyCenter.y),
            end = Offset(bodyCenter.x + hLen, bodyCenter.y),
            strokeWidth = tr.len(7.5f * flashEnv).coerceAtLeast(1.2f),
            cap = StrokeCap.Round
        )
        drawLine(
            color = Color.White.copy(alpha = 0.96f * flashEnv),
            start = Offset(bodyCenter.x - hLen * 0.82f, bodyCenter.y),
            end = Offset(bodyCenter.x + hLen * 0.82f, bodyCenter.y),
            strokeWidth = tr.len(2.8f * flashEnv).coerceAtLeast(1f),
            cap = StrokeCap.Round
        )
        drawLine(
            color = AngelGoldBright.copy(alpha = 0.80f * flashEnv),
            start = Offset(bodyCenter.x, bodyCenter.y - vLen),
            end = Offset(bodyCenter.x, bodyCenter.y + vLen),
            strokeWidth = tr.len(6.0f * flashEnv).coerceAtLeast(1.2f),
            cap = StrokeCap.Round
        )
        drawLine(
            color = Color.White.copy(alpha = 0.95f * flashEnv),
            start = Offset(bodyCenter.x, bodyCenter.y - vLen * 0.80f),
            end = Offset(bodyCenter.x, bodyCenter.y + vLen * 0.80f),
            strokeWidth = tr.len(2.4f * flashEnv).coerceAtLeast(1f),
            cap = StrokeCap.Round
        )
    }

    private fun DrawScope.drawAngelWings(
        spriteBank: AnimeSpriteBank?,
        pNeck: Offset,
        pPelvis: Offset,
        facing: Float,
        tr: WorldTransform,
        scale: Float,
        worldTime: Float,
        boss: BossState,
        alpha: Float,
        hurtFlash: Boolean,
        isShimmer: Boolean
    ) {
        val flapSpeed = when (boss.action) {
            BossAction.ANGEL_FLIGHT_SWOOP -> 17f
            BossAction.ANGEL_CLOUD_ASCENT -> 12f
            BossAction.ANGEL_VANISH_SLOWMO -> 3.5f
            BossAction.STAGGERED -> 2.4f
            else -> 5.6f
        }
        val flapAmp = when (boss.action) {
            BossAction.ANGEL_FLIGHT_SWOOP -> 22f
            BossAction.ANGEL_CLOUD_ASCENT -> 18f
            BossAction.ANGEL_VANISH_SLOWMO -> 20f
            BossAction.STAGGERED -> 5f
            else -> 12f
        }
        val flap = sin(worldTime * flapSpeed) * flapAmp
        val vanishT = if (boss.action == BossAction.ANGEL_VANISH_SLOWMO) {
            (boss.actionTimer / boss.actionDuration.coerceAtLeast(0.01f)).coerceIn(0f, 1f)
        } else 0f
        val spreadBoost = when (boss.action) {
            BossAction.ANGEL_FLIGHT_SWOOP, BossAction.ANGEL_CLOUD_ASCENT -> 1.18f
            BossAction.ANGEL_VANISH_SLOWMO -> 1.12f + vanishT * 0.34f
            BossAction.STAGGERED -> 0.86f
            else -> 1.0f
        }

        val shoulderAnchor = Offset(
            pNeck.x + (pPelvis.x - pNeck.x) * 0.24f - facing * tr.len(8f * scale),
            pNeck.y + (pPelvis.y - pNeck.y) * 0.24f
        )
        val wingLen = tr.len(134f * scale * spreadBoost)

        val wingBmp = spriteBank?.angelWing
        if (wingBmp != null) {
            // Back Wing (angled higher & slightly behind)
            val backAngleRad = Math.toRadians((-132.0 + flap * 0.85) * if (facing > 0f) 1.0 else -1.0)
            val backTip = Offset(
                shoulderAnchor.x - facing * cos(Math.toRadians(42.0 - flap * 0.85)).toFloat() * wingLen * 0.90f,
                shoulderAnchor.y - sin(Math.toRadians(42.0 - flap * 0.85)).toFloat() * wingLen * 0.90f
            )
            // Front/Main Sweeping Wing (sweeping majestically backward-upward)
            val mainLiftDeg = (if (boss.action == BossAction.ANGEL_FLIGHT_SWOOP) 24.0 else 30.0) + flap
            val mainTip = Offset(
                shoulderAnchor.x - facing * cos(Math.toRadians(mainLiftDeg)).toFloat() * wingLen,
                shoulderAnchor.y - sin(Math.toRadians(mainLiftDeg)).toFloat() * wingLen
            )
            // Keep unused warning quiet
            val _unused = backAngleRad

            with(AnimeBoneDrawer) {
                drawBoneSprite(
                    bitmap = wingBmp,
                    a = shoulderAnchor,
                    b = backTip,
                    facing = -facing,
                    thicknessScale = 1.06f,
                    overlapRatio = 0.08f,
                    horizontalBoneAxis = true,
                    handlePivotFrac = 0.08f,
                    alpha = alpha * 0.84f,
                    hurtFlash = hurtFlash,
                    colorFilterOverride = if (isShimmer) shimmerGoldFilter else wingBackFilter
                )
                drawBoneSprite(
                    bitmap = wingBmp,
                    a = shoulderAnchor,
                    b = mainTip,
                    facing = -facing,
                    thicknessScale = 1.14f,
                    overlapRatio = 0.08f,
                    horizontalBoneAxis = true,
                    handlePivotFrac = 0.08f,
                    alpha = alpha,
                    hurtFlash = hurtFlash,
                    colorFilterOverride = if (isShimmer) shimmerGoldFilter else null
                )
            }
        } else {
            // Crisp procedural layered anime-cel feathered wings fallback
            for (layer in 0..1) {
                val isBack = layer == 0
                val deg = (if (isBack) 48.0 else 28.0) + flap * (if (isBack) 0.8 else 1.0)
                val len = wingLen * (if (isBack) 0.86f else 1.0f)
                val tipX = shoulderAnchor.x - facing * cos(Math.toRadians(deg)).toFloat() * len
                val tipY = shoulderAnchor.y - sin(Math.toRadians(deg)).toFloat() * len
                val wingPath = Path().apply {
                    moveTo(shoulderAnchor.x, shoulderAnchor.y)
                    quadraticTo(
                        (shoulderAnchor.x + tipX) * 0.5f,
                        minOf(shoulderAnchor.y, tipY) - tr.len(28f * scale),
                        tipX,
                        tipY
                    )
                    lineTo(tipX + facing * len * 0.24f, tipY + tr.len(26f * scale))
                    lineTo(shoulderAnchor.x - facing * len * 0.34f, shoulderAnchor.y + tr.len(34f * scale))
                    close()
                }
                drawPath(
                    path = wingPath,
                    color = (if (isBack) AngelCream else AngelWhite).copy(alpha = alpha * (if (isBack) 0.82f else 0.96f))
                )
                drawPath(
                    path = wingPath,
                    color = AngelGold.copy(alpha = alpha * 0.85f),
                    style = Stroke(width = 2.2f)
                )
            }
        }
    }

    private fun DrawScope.drawAnimeAngelRig(
        spriteBank: AnimeSpriteBank,
        joints: SkeletonJoints,
        facing: Float,
        tr: WorldTransform,
        scale: Float,
        alpha: Float,
        hurtFlash: Boolean,
        tintOverride: ColorFilter?
    ) {
        val pPelvis = tr.toScreen(joints.pelvis)
        val pNeck = tr.toScreen(joints.neck)
        val pHead = tr.toScreen(joints.head)
        val pFElbow = tr.toScreen(joints.frontElbow)
        val pFHand = tr.toScreen(joints.frontHand)
        val pBElbow = tr.toScreen(joints.backElbow)
        val pBHand = tr.toScreen(joints.backHand)
        val pFKnee = tr.toScreen(joints.frontKnee)
        val pFFoot = tr.toScreen(joints.frontFoot)
        val pBKnee = tr.toScreen(joints.backKnee)
        val pBFoot = tr.toScreen(joints.backFoot)
        val pSwordHilt = tr.toScreen(joints.swordHilt)
        val pSwordTip = tr.toScreen(joints.swordTip)

        val pBackShoulder = Offset(
            pNeck.x + (pPelvis.x - pNeck.x) * 0.20f + facing * tr.len(7f * scale),
            pNeck.y + (pPelvis.y - pNeck.y) * 0.20f
        )
        val pFrontShoulder = Offset(
            pNeck.x + (pPelvis.x - pNeck.x) * 0.22f - facing * tr.len(9f * scale),
            pNeck.y + (pPelvis.y - pNeck.y) * 0.22f
        )

        val backFilter = tintOverride ?: AnimeBoneDrawer.backLimbDepthFilter

        with(AnimeBoneDrawer) {
            // 1. Back Leg
            spriteBank.angelThigh?.let {
                drawBoneSprite(it, pPelvis, pBKnee, facing, thicknessScale = 1.06f, overlapRatio = 0.17f, alpha = alpha, hurtFlash = hurtFlash, colorFilterOverride = backFilter)
            }
            spriteBank.angelShin?.let {
                drawBoneSprite(it, pBKnee, pBFoot, facing, thicknessScale = 1.00f, overlapRatio = 0.15f, alpha = alpha, hurtFlash = hurtFlash, colorFilterOverride = backFilter)
            }
            // 2. Back Arm
            spriteBank.angelUpperArm?.let {
                drawBoneSprite(it, pBackShoulder, pBElbow, facing, thicknessScale = 0.84f, overlapRatio = 0.16f, alpha = alpha, hurtFlash = hurtFlash, colorFilterOverride = backFilter)
            }
            spriteBank.angelForearm?.let {
                drawBoneSprite(it, pBElbow, pBHand, facing, thicknessScale = 0.94f, overlapRatio = 0.16f, alpha = alpha, hurtFlash = hurtFlash, colorFilterOverride = backFilter)
            }
            // 3. White-and-Gold Ceremonial Torso
            spriteBank.angelTorso?.let {
                drawBoneSprite(it, pNeck, pPelvis, facing, thicknessScale = 1.08f, overlapRatio = 0.18f, alpha = alpha, hurtFlash = hurtFlash, colorFilterOverride = tintOverride)
            }
            // 4. Front Leg
            spriteBank.angelThigh?.let {
                drawBoneSprite(it, pPelvis, pFKnee, facing, thicknessScale = 1.08f, overlapRatio = 0.17f, alpha = alpha, hurtFlash = hurtFlash, colorFilterOverride = tintOverride)
            }
            spriteBank.angelShin?.let {
                drawBoneSprite(it, pFKnee, pFFoot, facing, thicknessScale = 1.02f, overlapRatio = 0.15f, alpha = alpha, hurtFlash = hurtFlash, colorFilterOverride = tintOverride)
            }
            // 5. Hooded Angelic Masked Head
            spriteBank.angelHeadIdle?.let {
                drawHeadSprite(
                    bitmap = it,
                    neckPos = pNeck,
                    headPos = pHead,
                    facing = facing,
                    heightPx = tr.len(45f * scale),
                    alpha = alpha,
                    hurtFlash = hurtFlash,
                    colorFilterOverride = tintOverride,
                    offsetYLocalPx = -tr.len(4f * scale)
                )
            }
            // 6. Radiant White-and-Gold Celestial Blade
            spriteBank.angelBlade?.let {
                drawBoneSprite(
                    bitmap = it,
                    a = pSwordHilt,
                    b = pSwordTip,
                    facing = facing,
                    thicknessScale = 1.06f,
                    overlapRatio = 0.10f,
                    horizontalBoneAxis = true,
                    handlePivotFrac = 0.23f,
                    alpha = alpha,
                    hurtFlash = hurtFlash,
                    colorFilterOverride = tintOverride
                )
            }
            // 7. Front Arm + Shoulder Pauldron
            spriteBank.angelUpperArm?.let {
                drawBoneSprite(it, pFrontShoulder, pFElbow, facing, thicknessScale = 0.88f, overlapRatio = 0.16f, alpha = alpha, hurtFlash = hurtFlash, colorFilterOverride = tintOverride)
            }
            spriteBank.angelForearm?.let {
                drawBoneSprite(it, pFElbow, pFHand, facing, thicknessScale = 0.98f, overlapRatio = 0.16f, alpha = alpha, hurtFlash = hurtFlash, colorFilterOverride = tintOverride)
            }
        }
    }

    private fun DrawScope.drawProceduralAngelBody(
        joints: SkeletonJoints,
        facing: Float,
        tr: WorldTransform,
        scale: Float,
        alpha: Float,
        hurtFlash: Boolean,
        worldTime: Float
    ) {
        val pPelvis = tr.toScreen(joints.pelvis)
        val pNeck = tr.toScreen(joints.neck)
        val pHead = tr.toScreen(joints.head)
        val pFElbow = tr.toScreen(joints.frontElbow)
        val pFHand = tr.toScreen(joints.frontHand)
        val pBElbow = tr.toScreen(joints.backElbow)
        val pBHand = tr.toScreen(joints.backHand)
        val pFKnee = tr.toScreen(joints.frontKnee)
        val pFFoot = tr.toScreen(joints.frontFoot)
        val pBKnee = tr.toScreen(joints.backKnee)
        val pBFoot = tr.toScreen(joints.backFoot)
        val pSwordHilt = tr.toScreen(joints.swordHilt)
        val pSwordTip = tr.toScreen(joints.swordTip)

        val primary = (if (hurtFlash) Color(0xFFFF8A98) else AngelWhite).copy(alpha = alpha)
        val shade = (if (hurtFlash) Color(0xFFD62238) else AngelCream).copy(alpha = alpha)
        val gold = AngelGold.copy(alpha = alpha)
        val ink = AngelInk.copy(alpha = alpha)

        with(CharacterRenderer) {
            drawGarmentSegment(pPelvis, pBKnee, tr.len(11f * scale), tr.len(8f * scale), shade, primary, Color.Transparent, 1.12f)
            drawGarmentSegment(pBKnee, pBFoot, tr.len(7f * scale), tr.len(4.8f * scale), ink, shade, gold, 1.06f)
            drawGarmentSegment(pNeck, pBElbow, tr.len(8f * scale), tr.len(5.8f * scale), shade, primary, Color.Transparent, 1.12f)
            drawTaperedLimb(pBElbow, pBHand, tr.len(5.2f * scale), tr.len(3.6f * scale), shade, gold)

            // Celestial white-and-gold robe torso
            val dx = pNeck.x - pPelvis.x
            val dy = pNeck.y - pPelvis.y
            val dist = hypot(dx, dy).coerceAtLeast(1f)
            val perpX = -(dy / dist) * facing
            val perpY = (dx / dist) * facing
            val torsoPath = Path().apply {
                moveTo(pNeck.x + perpX * tr.len(14f * scale), pNeck.y + perpY * tr.len(14f * scale))
                lineTo(pPelvis.x + perpX * tr.len(13f * scale), pPelvis.y + perpY * tr.len(13f * scale))
                lineTo(pPelvis.x - perpX * tr.len(13f * scale), pPelvis.y - perpY * tr.len(13f * scale))
                lineTo(pNeck.x - perpX * tr.len(14f * scale), pNeck.y - perpY * tr.len(14f * scale))
                close()
            }
            drawPath(torsoPath, color = primary)
            drawPath(torsoPath, color = gold, style = Stroke(width = 2.2f))

            drawGarmentSegment(pPelvis, pFKnee, tr.len(11.5f * scale), tr.len(8.2f * scale), shade, primary, gold, 1.14f)
            drawGarmentSegment(pFKnee, pFFoot, tr.len(7.2f * scale), tr.len(4.8f * scale), ink, primary, gold, 1.06f)

            // White hooded head + golden visor eye glow
            val headR = tr.len(13.5f * scale)
            drawCircle(color = primary, radius = headR * 1.14f, center = pHead)
            drawCircle(color = gold, radius = headR * 1.14f, center = pHead, style = Stroke(width = 2.0f))
            val eyePulse = (0.80f + 0.20f * sin(worldTime * 9f)) * alpha
            drawLine(
                color = AngelGoldBright.copy(alpha = eyePulse),
                start = Offset(pHead.x + facing * headR * 0.20f, pHead.y - headR * 0.08f),
                end = Offset(pHead.x + facing * headR * 0.78f, pHead.y - headR * 0.04f),
                strokeWidth = tr.len(3.6f * scale),
                cap = StrokeCap.Round
            )

            // Celestial golden-white katana
            drawDetailedKatana(
                hilt = pSwordHilt,
                tip = pSwordTip,
                thickness = tr.len(4.6f * scale),
                edgeColor = Color.White.copy(alpha = alpha),
                accentGlow = AngelGoldDeep.copy(alpha = alpha),
                isNodachi = false
            )

            drawGarmentSegment(pNeck, pFElbow, tr.len(8.2f * scale), tr.len(6.0f * scale), shade, primary, gold, 1.14f)
            drawTaperedLimb(pFElbow, pFHand, tr.len(5.4f * scale), tr.len(3.8f * scale), primary, gold)
        }
    }
}
