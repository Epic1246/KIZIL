package com.example.game.render

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import com.example.game.engine.CombatEngine
import com.example.game.model.*
import com.example.ui.theme.ArcaneViolet
import com.example.ui.theme.SunsetGold
import com.example.ui.theme.UnblockableRed
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Renders Boss 5 (Final Boss) — Kozmik Varlık Astralis (Original Celestial Sovereign):
 * - Modular 2D galactic sovereign sprites ([AnimeSpriteBank.hasCosmicRig]) + COLOSSAL galaxy greatsword (268f!)
 * - Dynamic colossal scaling in Phase 3 (up to 3.15x giant scale) with ground stomp crush zone & breather steam
 * - Phase 4 ultra-far zoom-out Falling Star Bullet Hell (countless glowing shooting stars & supernovas)
 * - Phase 5 overhead CEILING dimensional rift portal (rapid drop-in from ceiling -> vertical pull-back into ceiling; never on ground!)
 */
internal object CosmicRenderer {

    const val COSMIC_BASE_SCALE = 1.18f
    /** COLOSSAL galactic crescent greatsword — unmistakably huge & iconic! */
    const val COSMIC_SWORD_LEN = 268f

    private val CosmicObsidian = Color(0xFF0E1636)
    private val CosmicDeepBlue = Color(0xFF1F3275)
    private val CosmicCyan = Color(0xFF8BEFFF)
    private val CosmicGold = Color(0xFFFFDE82)
    private val CosmicViolet = Color(0xFFA86BFF)
    private val CosmicStarWhite = Color(0xFFF6FCFF)

    private val reusableCrownPath = Path()

    /** Draws the Phase 3 giant stomp ground crush target zone + vertical cosmic descent column. */
    fun DrawScope.drawCosmicGiantStompTelegraph(
        snapshot: CombatSnapshot,
        tr: WorldTransform
    ) {
        if (snapshot.bossType != BossType.COSMIC_ENTITY) return
        val b = snapshot.boss
        val c = snapshot.cosmic
        if (b.action != BossAction.COSMIC_GIANT_STOMP) return
        if (c.giantStompStage != SkyLeapStage.ASCEND &&
            c.giantStompStage != SkyLeapStage.APEX &&
            c.giantStompStage != SkyLeapStage.SLAM
        ) return

        val pulse = 0.72f + 0.28f * sin(snapshot.worldTime * 34f)
        val isLocked = c.giantStompStage == SkyLeapStage.SLAM ||
            (c.giantStompStage == SkyLeapStage.APEX && b.actionTimer >= 0.16f)
        val zoneColor = if (isLocked) UnblockableRed else CosmicCyan
        val halfW = tr.len(CombatEngine.COSMIC_GIANT_STOMP_HALF_WIDTH)
        val center = tr.toScreen(c.giantTargetX, 0f)
        val topPt = tr.toScreen(c.giantTargetX, 620f)

        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.Transparent,
                    zoneColor.copy(alpha = 0.16f * pulse),
                    zoneColor.copy(alpha = 0.34f * pulse)
                ),
                startY = topPt.y,
                endY = center.y
            ),
            topLeft = Offset(center.x - halfW, topPt.y),
            size = Size(halfW * 2f, (center.y - topPt.y).coerceAtLeast(1f))
        )

        val ry = tr.len(22f)
        drawOval(
            color = zoneColor.copy(alpha = 0.36f * pulse),
            topLeft = Offset(center.x - halfW, center.y - ry),
            size = Size(halfW * 2f, ry * 2f)
        )
        drawOval(
            color = zoneColor.copy(alpha = 0.92f * pulse),
            topLeft = Offset(center.x - halfW, center.y - ry),
            size = Size(halfW * 2f, ry * 2f),
            style = Stroke(width = tr.len(5.5f))
        )
        drawOval(
            color = Color.White.copy(alpha = 0.85f * pulse),
            topLeft = Offset(center.x - halfW * 0.72f, center.y - ry * 0.65f),
            size = Size(halfW * 1.44f, ry * 1.30f),
            style = Stroke(width = 2.2f)
        )
    }

    /**
     * Draws Phase 4's ultra-zoomed-out Falling Star Bullet Hell ("Yıldız Kıyameti"):
     * High cosmic aurora rift + countless glowing shooting stars, golden aimed supernovas & violet comets!
     */
    fun DrawScope.drawCosmicStarfallBulletHell(
        snapshot: CombatSnapshot,
        tr: WorldTransform
    ) {
        if (snapshot.bossType != BossType.COSMIC_ENTITY || !snapshot.cosmic.starfallActive) return
        val c = snapshot.cosmic
        val wt = snapshot.worldTime

        // Subtle luminous cosmic aurora across the upper sky where stars pour down
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    CosmicViolet.copy(alpha = 0.24f),
                    CosmicCyan.copy(alpha = 0.12f),
                    Color.Transparent
                ),
                startY = 0f,
                endY = size.height * 0.34f
            ),
            topLeft = Offset.Zero,
            size = Size(size.width, size.height * 0.34f)
        )

        // Render every active falling star with bright directional comet tail + crisp 4-point star flare!
        for (st in c.starfallStars) {
            val head = tr.toScreen(st.x, st.y)
            val spd = hypot(st.vx, st.vy).coerceAtLeast(1f)
            val tailWorldLen = if (st.colorKind == 1) 128f else 92f
            val tail = tr.toScreen(
                st.x - (st.vx / spd) * tailWorldLen,
                st.y - (st.vy / spd) * tailWorldLen
            )
            val r = tr.len(st.radius).coerceAtLeast(4.5f)
            val primary = when (st.colorKind) {
                1 -> SunsetGold
                2 -> CosmicViolet
                else -> CosmicCyan
            }
            val twinkle = 0.82f + 0.18f * sin(wt * 22f + st.id * 1.7f)

            // Outer plasma comet tail
            drawLine(
                brush = Brush.linearGradient(
                    colors = listOf(primary.copy(alpha = 0.82f), Color.Transparent),
                    start = head,
                    end = tail
                ),
                start = head,
                end = tail,
                strokeWidth = r * 1.45f,
                cap = StrokeCap.Round
            )
            // White-hot inner tail filament
            drawLine(
                brush = Brush.linearGradient(
                    colors = listOf(Color.White.copy(alpha = 0.92f), Color.Transparent),
                    start = head,
                    end = Offset((head.x + tail.x) * 0.5f, (head.y + tail.y) * 0.5f)
                ),
                start = head,
                end = Offset((head.x + tail.x) * 0.5f, (head.y + tail.y) * 0.5f),
                strokeWidth = r * 0.52f,
                cap = StrokeCap.Round
            )
            // Soft outer halo + crisp star core
            drawCircle(
                color = primary.copy(alpha = 0.38f * twinkle),
                radius = r * 1.75f,
                center = head
            )
            drawCircle(
                color = primary.copy(alpha = 0.94f),
                radius = r * 0.98f,
                center = head
            )
            drawCircle(
                color = Color.White,
                radius = r * 0.54f,
                center = head
            )
            // 4-point anime star flare spikes
            val spike = r * 1.95f * twinkle
            drawLine(Color.White.copy(alpha = 0.92f), Offset(head.x - spike, head.y), Offset(head.x + spike, head.y), strokeWidth = (r * 0.22f).coerceAtLeast(1.4f))
            drawLine(Color.White.copy(alpha = 0.92f), Offset(head.x, head.y - spike), Offset(head.x, head.y + spike), strokeWidth = (r * 0.22f).coerceAtLeast(1.4f))
        }
    }

    /**
     * Draws Phase 5's OVERHEAD CEILING Dimensional Rift Portal (NEVER on the ground!).
     * Opens horizontally high in the ceiling during ENTER_DROP (boss plummets fast) and EXIT_PULL (boss yanked back up!).
     */
    fun DrawScope.drawCosmicDimensionalRiftPortal(
        snapshot: CombatSnapshot,
        tr: WorldTransform
    ) {
        if (snapshot.bossType != BossType.COSMIC_ENTITY || !snapshot.cosmic.riftActive) return
        val c = snapshot.cosmic
        val open = c.riftPortalOpen.coerceIn(0f, 1f)
        if (open <= 0.02f) return
        val wt = snapshot.worldTime
        val center = tr.toScreen(c.riftPortalX, c.riftPortalY)
        val rx = tr.len(138f * open)
        val ry = tr.len(34f * open)
        val pulse = 0.85f + 0.15f * sin(wt * 18f)

        // Vertical ceiling warp beam ONLY while dropping down or pulling back up!
        if (c.riftStage == CosmicRiftStage.ENTER_DROP || c.riftStage == CosmicRiftStage.EXIT_PULL) {
            val groundPt = tr.toScreen(c.riftPortalX, 0f)
            val beamW = tr.len(54f * open)
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        CosmicCyan.copy(alpha = 0.42f * open),
                        ArcaneViolet.copy(alpha = 0.26f * open),
                        Color.Transparent
                    ),
                    startY = center.y,
                    endY = groundPt.y
                ),
                topLeft = Offset(center.x - beamW * 0.5f, center.y),
                size = Size(beamW, (groundPt.y - center.y).coerceAtLeast(1f))
            )
        }

        // Overhead horizontal swirling ceiling portal!
        drawOval(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFF060414).copy(alpha = 0.95f * open),
                    ArcaneViolet.copy(alpha = 0.72f * open),
                    CosmicCyan.copy(alpha = 0.42f * open),
                    Color.Transparent
                ),
                center = center,
                radius = rx * 1.25f
            ),
            topLeft = Offset(center.x - rx * 1.25f, center.y - ry * 1.55f),
            size = Size(rx * 2.50f, ry * 3.10f)
        )

        for (ring in 0..2) {
            val scaleF = 1f - ring * 0.24f
            val color = when (ring) {
                0 -> CosmicCyan.copy(alpha = 0.92f * open * pulse)
                1 -> CosmicGold.copy(alpha = 0.88f * open)
                else -> Color.White.copy(alpha = 0.92f * open)
            }
            drawOval(
                color = color,
                topLeft = Offset(center.x - rx * scaleF, center.y - ry * scaleF),
                size = Size(rx * 2f * scaleF, ry * 2f * scaleF),
                style = Stroke(width = tr.len(4.6f - ring * 1.0f))
            )
        }

        // Orbiting horizontal ceiling rift star shards
        for (i in 0 until 8) {
            val ang = wt * 4.2f + i * (2f * PI.toFloat() / 8f)
            val sx = center.x + cos(ang) * rx * 1.04f
            val sy = center.y + sin(ang) * ry * 1.06f
            drawCircle(
                color = if (i % 2 == 0) CosmicGold else CosmicCyan,
                radius = tr.len(4.4f * open),
                center = Offset(sx, sy)
            )
        }
    }

    /** Renders Kozmik Varlık Astralis (supports both normal duel scale with colossal greatsword and 3.15x Phase 3 giant scale!). */
    fun DrawScope.drawCosmicBoss(
        boss: BossState,
        cosmic: CosmicEntityState,
        joints: SkeletonJoints,
        tr: WorldTransform,
        worldTime: Float,
        spriteBank: AnimeSpriteBank? = null,
        alpha: Float = 1f
    ) {
        val hurtFlash = boss.hurtFlashTimer > 0f
        val scale = COSMIC_BASE_SCALE * cosmic.giantScale
        val pPelvis = tr.toScreen(joints.pelvis)
        val pNeck = tr.toScreen(joints.neck)
        val pHead = tr.toScreen(joints.head)
        val bodyCenter = Offset((pPelvis.x + pNeck.x) * 0.5f, (pPelvis.y + pNeck.y) * 0.5f)
        val pulse = 0.80f + 0.20f * sin(worldTime * 5.2f)

        // 1. Celestial Sovereign Nebula Aura behind Astralis
        val auraR = tr.len(144f * scale)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    CosmicCyan.copy(alpha = 0.28f * alpha * pulse),
                    CosmicViolet.copy(alpha = 0.22f * alpha * pulse),
                    Color.Transparent
                ),
                center = bodyCenter,
                radius = auraR
            ),
            radius = auraR,
            center = bodyCenter
        )

        // 2. Orbiting Golden-Cyan Galactic Halo Ring behind torso
        val orbitRx = tr.len(78f * scale)
        val orbitRy = tr.len(20f * scale)
        withTransform({
            translate(bodyCenter.x, bodyCenter.y)
            rotate(degrees = -18f * boss.facing + sin(worldTime * 1.8f) * 4f, pivot = Offset.Zero)
        }) {
            drawOval(
                color = CosmicGold.copy(alpha = 0.45f * alpha * pulse),
                topLeft = Offset(-orbitRx, -orbitRy),
                size = Size(orbitRx * 2f, orbitRy * 2f),
                style = Stroke(width = tr.len(2.8f * scale.coerceAtMost(2.0f)))
            )
        }

        val showSword = boss.action != BossAction.COSMIC_GIANT_STOMP &&
            boss.action != BossAction.COSMIC_GIANT_BREATHER &&
            boss.action != BossAction.COSMIC_STARFALL_HELL

        // 3. Character Rig: Redesigned Celestial Sovereign Sprites OR Procedural Fallback
        if (spriteBank != null && spriteBank.hasCosmicRig) {
            drawAnimeCosmicRig(
                spriteBank = spriteBank,
                joints = joints,
                facing = boss.facing,
                tr = tr,
                scale = scale,
                alpha = alpha,
                hurtFlash = hurtFlash,
                showSword = showSword
            )
        } else {
            drawProceduralCosmicBody(
                joints = joints,
                facing = boss.facing,
                tr = tr,
                scale = scale,
                alpha = alpha,
                hurtFlash = hurtFlash,
                showSword = showSword
            )
        }

        // 4. Live Twinkling Cosmic Stars Overlay
        for (i in 0 until 7) {
            val twinkle = 0.35f + 0.65f * sin(worldTime * (4.5f + i * 1.1f) + i * 2.3f).coerceIn(0f, 1f)
            val ox = cos(i * 1.9f + worldTime * 0.4f) * tr.len(24f * scale)
            val oy = sin(i * 2.4f + worldTime * 0.35f) * tr.len(42f * scale)
            val sp = Offset(bodyCenter.x + ox, bodyCenter.y + oy)
            val r = tr.len((2.6f + (i % 3) * 1.1f) * scale.coerceAtMost(1.8f)) * twinkle
            drawCircle(CosmicStarWhite.copy(alpha = 0.90f * twinkle * alpha), radius = r, center = sp)
            drawLine(
                color = CosmicGold.copy(alpha = 0.72f * twinkle * alpha),
                start = Offset(sp.x - r * 2.4f, sp.y),
                end = Offset(sp.x + r * 2.4f, sp.y),
                strokeWidth = 1.6f
            )
            drawLine(
                color = CosmicCyan.copy(alpha = 0.72f * twinkle * alpha),
                start = Offset(sp.x, sp.y - r * 2.4f),
                end = Offset(sp.x, sp.y + r * 2.4f),
                strokeWidth = 1.6f
            )
        }

        // 5. Phase 3 Rare Breather panting ring so player spots the punish window instantly!
        if (boss.action == BossAction.COSMIC_GIANT_BREATHER) {
            val puffWave = ((worldTime * 2.4f) % 1f)
            val headGlow = Offset(pHead.x + boss.facing * tr.len(28f * scale), pHead.y + tr.len(10f * scale))
            drawCircle(
                color = SunsetGold.copy(alpha = (1f - puffWave) * 0.65f),
                radius = tr.len((18f + puffWave * 46f) * scale * 0.5f),
                center = headGlow,
                style = Stroke(width = tr.len(4.5f))
            )
        }

        // 6. Stagger Orbiting Cosmic Stars
        if (boss.action == BossAction.STAGGERED) {
            val isLongStagger = boss.actionDuration >= 5f
            val haloY = pHead.y - tr.len(38f * scale)
            val starCount = if (isLongStagger) 4 else 3
            for (i in 0 until starCount) {
                val ang = worldTime * 6.5f + i * (2f * PI.toFloat() / starCount)
                val sx = pHead.x + cos(ang) * tr.len(26f * scale)
                val sy = haloY + sin(ang) * tr.len(7f * scale)
                drawCircle(SunsetGold, radius = tr.len(5.2f * scale.coerceAtMost(1.8f)), center = Offset(sx, sy))
                drawCircle(Color.White, radius = tr.len(2.4f * scale.coerceAtMost(1.8f)), center = Offset(sx, sy))
            }
        }
    }

    private fun DrawScope.drawAnimeCosmicRig(
        spriteBank: AnimeSpriteBank,
        joints: SkeletonJoints,
        facing: Float,
        tr: WorldTransform,
        scale: Float,
        alpha: Float,
        hurtFlash: Boolean,
        showSword: Boolean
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
            pNeck.x + (pPelvis.x - pNeck.x) * 0.20f + facing * tr.len(9f * scale),
            pNeck.y + (pPelvis.y - pNeck.y) * 0.20f
        )
        val pFrontShoulder = Offset(
            pNeck.x + (pPelvis.x - pNeck.x) * 0.20f - facing * tr.len(9f * scale),
            pNeck.y + (pPelvis.y - pNeck.y) * 0.20f
        )
        val backFilter = AnimeBoneDrawer.backLimbDepthFilter

        with(AnimeBoneDrawer) {
            // 1. Back Leg
            spriteBank.cosmicThigh?.let {
                drawBoneSprite(it, pPelvis, pBKnee, facing, thicknessScale = 1.10f, overlapRatio = 0.16f, alpha = alpha, hurtFlash = hurtFlash, colorFilterOverride = backFilter)
            }
            spriteBank.cosmicShin?.let {
                drawBoneSprite(it, pBKnee, pBFoot, facing, thicknessScale = 1.04f, overlapRatio = 0.15f, alpha = alpha, hurtFlash = hurtFlash, colorFilterOverride = backFilter)
            }
            // 2. Back Arm
            spriteBank.cosmicUpperArm?.let {
                drawBoneSprite(it, pBackShoulder, pBElbow, facing, thicknessScale = 0.96f, overlapRatio = 0.16f, alpha = alpha, hurtFlash = hurtFlash, colorFilterOverride = backFilter)
            }
            spriteBank.cosmicForearm?.let {
                drawBoneSprite(it, pBElbow, pBHand, facing, thicknessScale = 0.96f, overlapRatio = 0.16f, alpha = alpha, hurtFlash = hurtFlash, colorFilterOverride = backFilter)
            }
            // 3. Celestial Sovereign Armor Torso
            spriteBank.cosmicTorso?.let {
                drawBoneSprite(it, pNeck, pPelvis, facing, thicknessScale = 1.18f, overlapRatio = 0.18f, alpha = alpha, hurtFlash = hurtFlash)
            }
            // 4. Front Leg
            spriteBank.cosmicThigh?.let {
                drawBoneSprite(it, pPelvis, pFKnee, facing, thicknessScale = 1.10f, overlapRatio = 0.16f, alpha = alpha, hurtFlash = hurtFlash)
            }
            spriteBank.cosmicShin?.let {
                drawBoneSprite(it, pFKnee, pFFoot, facing, thicknessScale = 1.04f, overlapRatio = 0.15f, alpha = alpha, hurtFlash = hurtFlash)
            }
            // 5. COLOSSAL Galactic Crescent Greatsword!
            if (showSword) {
                spriteBank.cosmicBlade?.let {
                    drawBoneSprite(
                        bitmap = it,
                        a = pSwordHilt,
                        b = pSwordTip,
                        facing = facing,
                        thicknessScale = 1.48f,
                        overlapRatio = 0.06f,
                        horizontalBoneAxis = true,
                        handlePivotFrac = 0.21f,
                        alpha = alpha,
                        hurtFlash = hurtFlash
                    )
                }
            }
            // 6. Celestial Sovereign Head with Floating Golden Crown & Constellation Eyes
            spriteBank.cosmicHead?.let { headBmp ->
                drawHeadSprite(
                    bitmap = headBmp,
                    neckPos = pNeck,
                    headPos = pHead,
                    facing = facing,
                    heightPx = tr.len(54f * scale),
                    alpha = alpha,
                    hurtFlash = hurtFlash,
                    offsetYLocalPx = -tr.len(6f * scale)
                )
            }
            // 7. Front Arm
            spriteBank.cosmicUpperArm?.let {
                drawBoneSprite(it, pFrontShoulder, pFElbow, facing, thicknessScale = 0.98f, overlapRatio = 0.16f, alpha = alpha, hurtFlash = hurtFlash)
            }
            spriteBank.cosmicForearm?.let {
                drawBoneSprite(it, pFElbow, pFHand, facing, thicknessScale = 0.98f, overlapRatio = 0.16f, alpha = alpha, hurtFlash = hurtFlash)
            }
        }
    }

    private fun DrawScope.drawProceduralCosmicBody(
        joints: SkeletonJoints,
        facing: Float,
        tr: WorldTransform,
        scale: Float,
        alpha: Float,
        hurtFlash: Boolean,
        showSword: Boolean
    ) {
        val fill = if (hurtFlash) Color.White else CosmicObsidian
        val rim = if (hurtFlash) Color.White else CosmicCyan.copy(alpha = 0.85f * alpha)
        val limbW = tr.len(16f * scale)
        val rimW = tr.len(20f * scale)

        fun limb(a: Vec2, b: Vec2) {
            val s = tr.toScreen(a)
            val e = tr.toScreen(b)
            drawLine(rim, s, e, strokeWidth = rimW, cap = StrokeCap.Round)
            drawLine(fill.copy(alpha = alpha), s, e, strokeWidth = limbW, cap = StrokeCap.Round)
        }

        limb(joints.pelvis, joints.backKnee)
        limb(joints.backKnee, joints.backFoot)
        limb(joints.neck, joints.backElbow)
        limb(joints.backElbow, joints.backHand)

        val pNeck = tr.toScreen(joints.neck)
        val pPelvis = tr.toScreen(joints.pelvis)
        drawLine(rim, pNeck, pPelvis, strokeWidth = tr.len(34f * scale), cap = StrokeCap.Round)
        drawLine(fill.copy(alpha = alpha), pNeck, pPelvis, strokeWidth = tr.len(29f * scale), cap = StrokeCap.Round)

        limb(joints.pelvis, joints.frontKnee)
        limb(joints.frontKnee, joints.frontFoot)

        // Colossal Galaxy Sword fallback
        if (showSword) {
            val sH = tr.toScreen(joints.swordHilt)
            val sT = tr.toScreen(joints.swordTip)
            drawLine(CosmicViolet.copy(alpha = 0.65f * alpha), sH, sT, strokeWidth = tr.len(28f * scale), cap = StrokeCap.Round)
            drawLine(CosmicDeepBlue.copy(alpha = alpha), sH, sT, strokeWidth = tr.len(18f * scale), cap = StrokeCap.Round)
            drawLine(CosmicCyan.copy(alpha = 0.95f * alpha), sH, sT, strokeWidth = tr.len(6f * scale), cap = StrokeCap.Round)
        }

        // Celestial Sovereign Head + Floating Golden Halo + 3 Constellation Eyes
        val pHead = tr.toScreen(joints.head)
        val hr = tr.len(20f * scale)
        drawCircle(rim, radius = hr + 2.5f, center = pHead)
        drawCircle(fill.copy(alpha = alpha), radius = hr, center = pHead)
        drawOval(
            color = CosmicGold.copy(alpha = 0.92f * alpha),
            topLeft = Offset(pHead.x - hr * 1.15f, pHead.y - hr * 1.55f),
            size = Size(hr * 2.30f, hr * 0.45f),
            style = Stroke(width = 3.0f)
        )
        val eyeY = pHead.y - hr * 0.04f
        drawOval(
            color = CosmicCyan.copy(alpha = alpha),
            topLeft = Offset(pHead.x + facing * hr * 0.14f - hr * 0.24f, eyeY - hr * 0.12f),
            size = Size(hr * 0.48f, hr * 0.24f)
        )
        drawCircle(CosmicGold.copy(alpha = alpha), radius = hr * 0.14f, center = Offset(pHead.x + facing * hr * 0.22f, pHead.y - hr * 0.44f))

        limb(joints.neck, joints.frontElbow)
        limb(joints.frontElbow, joints.frontHand)
    }
}
