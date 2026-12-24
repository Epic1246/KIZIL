package com.example.game.render

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.example.game.model.*
import com.example.ui.theme.*
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

/**
 * Renders Boss 3 — Zihin Okuyan Yomi:
 * All-black occult-shinobi swordsman wearing a terrifying cracked bone-white geometric phantom mask
 * with glowing violet-crimson eye slits & third-eye spiral sigil.
 * Supports both modular 2D anime sprite rigging ([AnimeSpriteBank.hasMindReaderRig]) and
 * crisp procedural anime-cel fallback, plus psychic thinking rings, lag-crack feedback,
 * mirror-replay echo trails, and mind-control psychic tendrils.
 */
internal object MindReaderRenderer {

    const val MIND_READER_SCALE = 1.05f
    const val MIND_SWORD_LEN = 116f

    private val ShadowInk = Color(0xFF0A0A10)
    private val ShadowClothDark = Color(0xFF13131E)
    private val ShadowClothMid = Color(0xFF1F1E2E)
    private val ShadowClothRim = Color(0xFF473E63)
    private val MaskBone = Color(0xFFEBE7EE)
    private val MaskShade = Color(0xFFC0B8C9)
    private val PsychicViolet = Color(0xFFB54CFF)
    private val PsychicMagenta = Color(0xFFE02B8A)
    private val PsychicCore = Color(0xFFF6D9FF)

    private val tendrilPathScratch = Path()
    private val coatTailScratch = ArrayList<ScarfNode>(10)

    fun DrawScope.drawMindReaderBoss(
        boss: BossState,
        mind: MindReaderState,
        player: PlayerState,
        joints: SkeletonJoints,
        tr: WorldTransform,
        worldTime: Float,
        spriteBank: AnimeSpriteBank? = null
    ) {
        val hurtFlash = boss.hurtFlashTimer > 0f
        val scale = MIND_READER_SCALE
        val pPelvis = tr.toScreen(joints.pelvis)
        val pNeck = tr.toScreen(joints.neck)
        val pHead = tr.toScreen(joints.head)
        val pFHand = tr.toScreen(joints.frontHand)
        val pBHand = tr.toScreen(joints.backHand)

        val bodyCenter = Offset((pPelvis.x + pNeck.x) * 0.5f, (pPelvis.y + pNeck.y) * 0.5f)
        val isReplay = boss.action == BossAction.MIND_REPLAY_INTRO || boss.action == BossAction.MIND_REPLAY_EXECUTE
        val isMindControl = boss.action == BossAction.MIND_CONTROL_INTRO || mind.mindControlActive
        val pulse = 0.72f + 0.28f * sin(worldTime * (if (isMindControl) 13f else 6.5f))

        // 1. Sinister void-violet psychic aura behind Yomi
        val auraRadius = tr.len(if (isMindControl || isReplay) 132f else 104f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    (if (isMindControl) PsychicMagenta else PsychicViolet).copy(alpha = (if (isReplay || isMindControl) 0.34f else 0.18f) * pulse),
                    Color(0xFF0A0414).copy(alpha = 0.26f * pulse),
                    Color.Transparent
                ),
                center = bodyCenter,
                radius = auraRadius
            ),
            radius = auraRadius,
            center = bodyCenter
        )

        // 2. Echo ghost trails during Mirror Replay or Mirror Dodge!
        val showEcho = boss.action == BossAction.MIND_REPLAY_EXECUTE ||
            boss.action == BossAction.MIND_MIRROR_DODGE_LEFT ||
            boss.action == BossAction.MIND_MIRROR_DODGE_RIGHT
        if (showEcho) {
            for (g in 1..2) {
                val shiftX = if (boss.vx != 0f) -boss.vx * 0.028f * g else -boss.facing * 20f * g
                val ghostPose = StickmanRig.computeBossPose(boss, worldTime, AttackSpeedPreset.FLUID, BossType.MIND_READER, mind)
                val gJoints = StickmanRig.buildSkeleton(
                    rootX = boss.x + shiftX,
                    rootY = boss.y,
                    facing = boss.facing,
                    scale = scale,
                    pose = ghostPose,
                    swordLength = MIND_SWORD_LEN
                )
                with(CharacterRenderer) {
                    drawGhostSilhouette(
                        joints = gJoints,
                        tr = tr,
                        color = (if (g == 1) PsychicViolet else PsychicMagenta).copy(alpha = 0.26f / g),
                        scale = scale
                    )
                }
            }
        }

        // 3. Subtle pitch-black shadow coat tails trailing strictly BEHIND pelvis (never slicing across sword)
        with(CharacterRenderer) {
            coatTailScratch.clear()
            for (idx in boss.cloak.indices) {
                val node = boss.cloak[idx]
                val minBehindX = joints.pelvis.x - boss.facing * (6f + idx * 5f)
                val clampedX = if (boss.facing >= 0f) minOf(node.x, minBehindX) else maxOf(node.x, minBehindX)
                coatTailScratch.add(
                    if (idx == 0) ScarfNode(joints.pelvis.x - boss.facing * 6f, joints.pelvis.y + 2f)
                    else ScarfNode(clampedX, (node.y - 52f).coerceIn(14f, joints.pelvis.y + 4f))
                )
            }
            drawFlowingRibbon(
                nodes = coatTailScratch,
                tr = tr,
                baseWidth = tr.len(7.5f),
                fillColor = if (hurtFlash) Color(0xFF6B1028) else ShadowInk.copy(alpha = 0.85f),
                highlightColor = if (isMindControl) PsychicMagenta.copy(alpha = 0.55f) else PsychicViolet.copy(alpha = 0.36f)
            )
        }

        // 4. Character Rig: Modular 2D Anime Sprites OR Procedural Cel Fallback
        if (spriteBank != null && spriteBank.hasMindReaderRig) {
            drawAnimeMindReaderRig(
                spriteBank = spriteBank,
                joints = joints,
                facing = boss.facing,
                tr = tr,
                scale = scale,
                hurtFlash = hurtFlash
            )
        } else {
            drawProceduralMindReaderBody(
                joints = joints,
                facing = boss.facing,
                tr = tr,
                scale = scale,
                hurtFlash = hurtFlash,
                worldTime = worldTime,
                isMindControl = isMindControl
            )
        }

        // 5. Special Intro Thinking Animation VFX (concentric hypnotic thought rings & floating third-eye sigil!)
        if (boss.action == BossAction.MIND_INTRO_THINK) {
            val thinkCenter = Offset(pHead.x + boss.facing * tr.len(16f), pHead.y - tr.len(34f))
            for (r in 0..2) {
                val wave = ((worldTime * 0.95f + r * 0.33f) % 1f)
                val rad = tr.len(12f + wave * 42f)
                val a = (1f - wave) * 0.65f
                drawCircle(
                    color = PsychicViolet.copy(alpha = a),
                    radius = rad,
                    center = thinkCenter,
                    style = Stroke(width = max(1.5f, tr.len(2.4f) * (1f - wave)))
                )
            }
            // Floating hypnotic eye sigil pulsing quietly above mask
            val eyeW = tr.len(22f)
            val eyeH = tr.len(11f)
            drawOval(
                color = Color(0xFF140724).copy(alpha = 0.85f),
                topLeft = Offset(thinkCenter.x - eyeW * 0.5f, thinkCenter.y - eyeH * 0.5f),
                size = Size(eyeW, eyeH)
            )
            drawOval(
                color = PsychicViolet.copy(alpha = 0.92f),
                topLeft = Offset(thinkCenter.x - eyeW * 0.5f, thinkCenter.y - eyeH * 0.5f),
                size = Size(eyeW, eyeH),
                style = Stroke(width = 2.0f)
            )
            drawCircle(
                color = PsychicCore.copy(alpha = 0.95f),
                radius = tr.len(3.8f + sin(worldTime * 8f) * 0.8f),
                center = thinkCenter
            )
        }

        // 6. Input-Reading Overload / Lag-Crack Visual Feedback around Yomi's mask
        if (mind.readLagSec > 0.06f &&
            boss.action != BossAction.MIND_INTRO_THINK &&
            boss.action != BossAction.MIND_KNOCKDOWN_STUN
        ) {
            val crackNorm = ((mind.readLagSec - 0.06f) / 0.14f).coerceIn(0f, 1f)
            val sparkCount = 3 + (crackNorm * 4).toInt()
            for (i in 0 until sparkCount) {
                val ang = worldTime * 11f + i * (PI.toFloat() * 2f / sparkCount)
                val r1 = tr.len(18f)
                val r2 = tr.len(26f + crackNorm * 18f)
                val midAng = ang + sin(worldTime * 34f + i * 2.1f) * 0.25f
                val sPt = Offset(pHead.x + cos(ang) * r1, pHead.y + sin(ang) * r1)
                val mPt = Offset(pHead.x + cos(midAng) * ((r1 + r2) * 0.5f), pHead.y + sin(midAng) * ((r1 + r2) * 0.5f))
                val ePt = Offset(pHead.x + cos(ang) * r2, pHead.y + sin(ang) * r2)
                drawLine(
                    color = (if (crackNorm > 0.55f) UnblockableRed else PsychicViolet).copy(alpha = 0.72f * crackNorm),
                    start = sPt,
                    end = mPt,
                    strokeWidth = 2.4f,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = PsychicCore.copy(alpha = 0.80f * crackNorm),
                    start = mPt,
                    end = ePt,
                    strokeWidth = 1.6f,
                    cap = StrokeCap.Round
                )
            }
        }

        // 6b. Knockdown Stun & 10s Stagger orbiting gold-violet stars (pure character feedback, zero HUD box!)
        if (boss.action == BossAction.MIND_KNOCKDOWN_STUN || boss.action == BossAction.STAGGERED) {
            val isLongStagger = boss.action == BossAction.STAGGERED
            val haloY = pHead.y - tr.len(if (isLongStagger) 32f else 26f)
            val starCount = if (isLongStagger) 4 else 3
            for (i in 0 until starCount) {
                val angle = worldTime * (if (isLongStagger) 6.2f else 7.4f) + i * (PI.toFloat() * 2f / starCount)
                val sx = pHead.x + cos(angle) * tr.len(if (isLongStagger) 28f else 24f)
                val sy = haloY + sin(angle) * tr.len(8.5f)
                drawCircle(
                    color = if (i % 2 == 0) SunsetGold else PsychicViolet,
                    radius = tr.len(4.6f),
                    center = Offset(sx, sy)
                )
                drawCircle(
                    color = Color.White,
                    radius = tr.len(2.1f),
                    center = Offset(sx, sy)
                )
            }
        }

        // 7. Boss Block Blade Guard Sheen (just like Hero's parry guard!)
        if (boss.action == BossAction.MIND_BOSS_BLOCK) {
            val pHilt = tr.toScreen(joints.swordHilt)
            val pTip = tr.toScreen(joints.swordTip)
            drawLine(
                color = PsychicCore.copy(alpha = 0.90f),
                start = pHilt,
                end = pTip,
                strokeWidth = tr.len(6.0f),
                cap = StrokeCap.Round
            )
            drawLine(
                color = PsychicViolet.copy(alpha = 0.65f),
                start = pHilt,
                end = pTip,
                strokeWidth = tr.len(11.0f),
                cap = StrokeCap.Round
            )
        }

        // 8. Mirror Replay Intro Psychic Burst (eye glare + expanding violet-crimson ring!)
        if (boss.action == BossAction.MIND_REPLAY_INTRO) {
            val t = (boss.actionTimer / boss.actionDuration.coerceAtLeast(0.01f)).coerceIn(0f, 1f)
            val ringR = tr.len(18f + t * 140f)
            drawCircle(
                color = PsychicMagenta.copy(alpha = (1f - t) * 0.85f),
                radius = ringR,
                center = pHead,
                style = Stroke(width = tr.len(4.5f) * (1f - t * 0.5f))
            )
            with(CharacterRenderer) {
                drawGlintStar(
                    center = Offset(pHead.x + boss.facing * tr.len(5f), pHead.y - tr.len(2f)),
                    radius = tr.len(24f + sin(t * PI.toFloat()) * 20f),
                    alpha = 0.95f,
                    color = PsychicViolet
                )
            }
        }

        // 9. Blade-tip parry telegraph glint during Mirror Replay slashes!
        if (boss.telegraphGlintAlpha > 0.05f) {
            val tip = tr.toScreen(joints.swordTip)
            with(CharacterRenderer) {
                drawGlintStar(
                    center = tip,
                    radius = tr.len(28f),
                    alpha = boss.telegraphGlintAlpha,
                    color = PsychicViolet
                )
            }
        }

        // 10. Mind Control Cutscene Psychic Tendrils linking Yomi's hands directly to Hero's head!
        if (boss.action == BossAction.MIND_CONTROL_INTRO) {
            val heroHeadScreen = tr.toScreen(player.x, player.y + 148f)
            val castOrigin = Offset((pFHand.x + pBHand.x) * 0.5f, (pFHand.y + pBHand.y) * 0.5f)
            for (strand in 0..2) {
                tendrilPathScratch.rewind()
                tendrilPathScratch.moveTo(castOrigin.x, castOrigin.y)
                val segs = 9
                for (s in 1..segs) {
                    val f = s / segs.toFloat()
                    val bx = castOrigin.x + (heroHeadScreen.x - castOrigin.x) * f
                    val by = castOrigin.y + (heroHeadScreen.y - castOrigin.y) * f
                    val envelope = sin(f * PI.toFloat())
                    val jag = sin(worldTime * (26f + strand * 9f) + s * 2.1f + strand * 1.7f) * tr.len(22f) * envelope
                    tendrilPathScratch.lineTo(bx, by + jag)
                }
                drawPath(
                    path = tendrilPathScratch,
                    color = (if (strand == 1) PsychicMagenta else PsychicViolet).copy(alpha = 0.62f),
                    style = Stroke(width = tr.len(5.2f - strand), cap = StrokeCap.Round)
                )
                drawPath(
                    path = tendrilPathScratch,
                    color = PsychicCore.copy(alpha = 0.85f),
                    style = Stroke(width = tr.len(1.8f), cap = StrokeCap.Round)
                )
            }
            // Swirling domination halo around Hero's head
            val haloR = tr.len(30f + sin(worldTime * 18f) * 6f)
            drawCircle(
                color = PsychicMagenta.copy(alpha = 0.72f),
                radius = haloR,
                center = heroHeadScreen,
                style = Stroke(width = 3.2f)
            )
        }
    }

    private fun DrawScope.drawAnimeMindReaderRig(
        spriteBank: AnimeSpriteBank,
        joints: SkeletonJoints,
        facing: Float,
        tr: WorldTransform,
        scale: Float,
        hurtFlash: Boolean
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
            pNeck.x + (pPelvis.x - pNeck.x) * 0.15f + facing * tr.len(14f * scale),
            pNeck.y + (pPelvis.y - pNeck.y) * 0.15f
        )
        val pFrontShoulder = Offset(
            pNeck.x + (pPelvis.x - pNeck.x) * 0.14f - facing * tr.len(16f * scale),
            pNeck.y + (pPelvis.y - pNeck.y) * 0.14f
        )
        // Shift front arm + katana assembly cleanly into the near tattered sleeve opening while keeping exact arm length/size!
        val frontShiftX = -facing * tr.len(8.5f * scale)
        val frontShiftY = (pPelvis.y - pNeck.y) * 0.02f
        val pFElbowAdj = Offset(pFElbow.x + frontShiftX, pFElbow.y + frontShiftY)
        val pFHandAdj = Offset(pFHand.x + frontShiftX, pFHand.y + frontShiftY)
        val pSwordHiltAdj = Offset(pSwordHilt.x + frontShiftX, pSwordHilt.y + frontShiftY)
        val pSwordTipAdj = Offset(pSwordTip.x + frontShiftX, pSwordTip.y + frontShiftY)

        val backHandOnSword = hypot(joints.backHand.x - joints.swordHilt.x, joints.backHand.y - joints.swordHilt.y) <= 22f * scale
        val backShiftX = (pBackShoulder.x - pNeck.x) * 0.65f
        val backShiftY = (pBackShoulder.y - pNeck.y) * 0.65f
        val pBElbowAdj = Offset(pBElbow.x + backShiftX, pBElbow.y + backShiftY)
        val pBHandAdj = if (backHandOnSword) {
            Offset(pBHand.x + frontShiftX, pBHand.y + frontShiftY)
        } else {
            Offset(pBHand.x + backShiftX, pBHand.y + backShiftY)
        }

        val bArmDx = pBHandAdj.x - pBElbowAdj.x
        val bArmDy = pBHandAdj.y - pBElbowAdj.y
        val bArmLen = hypot(bArmDx, bArmDy).coerceAtLeast(1f)
        val pBHandGrip = Offset(
            pBHandAdj.x + (bArmDx / bArmLen) * tr.len(3.0f * scale),
            pBHandAdj.y + (bArmDy / bArmLen) * tr.len(3.0f * scale)
        )
        val fArmDx = pFHandAdj.x - pFElbowAdj.x
        val fArmDy = pFHandAdj.y - pFElbowAdj.y
        val fArmLen = hypot(fArmDx, fArmDy).coerceAtLeast(1f)
        val pFHandGrip = Offset(
            pFHandAdj.x + (fArmDx / fArmLen) * tr.len(3.0f * scale),
            pFHandAdj.y + (fArmDy / fArmLen) * tr.len(3.0f * scale)
        )

        with(AnimeBoneDrawer) {
            // 1. Back Leg
            spriteBank.mindThigh?.let {
                drawBoneSprite(it, pPelvis, pBKnee, facing, thicknessScale = 1.02f, overlapRatio = 0.16f, hurtFlash = hurtFlash, colorFilterOverride = backLimbDepthFilter)
            }
            spriteBank.mindShin?.let {
                drawBoneSprite(it, pBKnee, pBFoot, facing, thicknessScale = 1.00f, overlapRatio = 0.15f, hurtFlash = hurtFlash, colorFilterOverride = backLimbDepthFilter)
            }
            // 2. Back Arm (emerging naturally from far tattered sleeve)
            spriteBank.mindUpperArm?.let {
                drawBoneSprite(it, pBackShoulder, pBElbowAdj, facing, thicknessScale = 0.72f, overlapRatio = 0.14f, hurtFlash = hurtFlash, colorFilterOverride = backLimbDepthFilter)
            }
            spriteBank.mindForearm?.let {
                drawBoneSprite(it, pBElbowAdj, pBHandGrip, facing, thicknessScale = 0.94f, overlapRatio = 0.16f, hurtFlash = hurtFlash, colorFilterOverride = backLimbDepthFilter)
            }
            // 2b. Front Upper Arm tucked cleanly INSIDE torso's painted tattered short sleeve (zero double-sleeve clutter!)
            spriteBank.mindUpperArm?.let {
                drawBoneSprite(it, pFrontShoulder, pFElbowAdj, facing, thicknessScale = 0.72f, overlapRatio = 0.14f, hurtFlash = hurtFlash)
            }
            // 3. High-Collared Black Occult Coat Torso (painted tattered sleeves overlap shoulders seamlessly)
            spriteBank.mindTorso?.let {
                drawBoneSprite(it, pNeck, pPelvis, facing, thicknessScale = 1.06f, overlapRatio = 0.18f, hurtFlash = hurtFlash)
            }
            // 4. Front Leg
            spriteBank.mindThigh?.let {
                drawBoneSprite(it, pPelvis, pFKnee, facing, thicknessScale = 1.04f, overlapRatio = 0.16f, hurtFlash = hurtFlash)
            }
            spriteBank.mindShin?.let {
                drawBoneSprite(it, pFKnee, pFFoot, facing, thicknessScale = 1.02f, overlapRatio = 0.15f, hurtFlash = hurtFlash)
            }
            // 5. Terrifying Masked Head
            spriteBank.mindHeadIdle?.let {
                drawHeadSprite(
                    bitmap = it,
                    neckPos = pNeck,
                    headPos = pHead,
                    facing = facing,
                    heightPx = tr.len(43f * scale),
                    hurtFlash = hurtFlash,
                    offsetYLocalPx = -tr.len(4f * scale)
                )
            }
            // 6. Obsidian Psychic-Edged Katana
            spriteBank.mindBlade?.let {
                drawBoneSprite(
                    bitmap = it,
                    a = pSwordHiltAdj,
                    b = pSwordTipAdj,
                    facing = facing,
                    thicknessScale = 1.06f,
                    overlapRatio = 0.10f,
                    horizontalBoneAxis = true,
                    handlePivotFrac = 0.22f,
                    hurtFlash = hurtFlash
                )
            }
            // 7. Front Bandaged Forearm emerging directly out of near tattered short sleeve onto blade grip
            spriteBank.mindForearm?.let {
                drawBoneSprite(it, pFElbowAdj, pFHandGrip, facing, thicknessScale = 0.98f, overlapRatio = 0.16f, hurtFlash = hurtFlash)
            }
        }
    }

    private fun DrawScope.drawProceduralMindReaderBody(
        joints: SkeletonJoints,
        facing: Float,
        tr: WorldTransform,
        scale: Float,
        hurtFlash: Boolean,
        worldTime: Float,
        isMindControl: Boolean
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

        val darkCloth = if (hurtFlash) Color(0xFF7D102A) else ShadowClothDark
        val midCloth = if (hurtFlash) Color(0xFFB81E40) else ShadowClothMid
        val rim = if (isMindControl) PsychicMagenta else PsychicViolet

        with(CharacterRenderer) {
            // Back leg & arm
            drawGarmentSegment(pPelvis, pBKnee, tr.len(10f * scale), tr.len(7f * scale), ShadowInk, darkCloth, Color.Transparent, 1.12f)
            drawGarmentSegment(pBKnee, pBFoot, tr.len(6.5f * scale), tr.len(4.5f * scale), ShadowInk, darkCloth, rim.copy(alpha = 0.35f), 1.06f)
            drawGarmentSegment(pNeck, pBElbow, tr.len(7.5f * scale), tr.len(5.5f * scale), ShadowInk, darkCloth, Color.Transparent, 1.15f)
            drawTaperedLimb(pBElbow, pBHand, tr.len(5.0f * scale), tr.len(3.5f * scale), ShadowInk, ShadowClothRim)

            // Layered high-collar obsidian coat torso
            val dx = pNeck.x - pPelvis.x
            val dy = pNeck.y - pPelvis.y
            val dist = hypot(dx, dy).coerceAtLeast(1f)
            val perpX = -(dy / dist) * facing
            val perpY = (dx / dist) * facing
            val torsoPath = Path().apply {
                moveTo(pNeck.x + perpX * tr.len(14f * scale), pNeck.y + perpY * tr.len(14f * scale) - tr.len(6f * scale))
                lineTo(pPelvis.x + perpX * tr.len(13f * scale), pPelvis.y + perpY * tr.len(13f * scale))
                lineTo(pPelvis.x - perpX * tr.len(12f * scale), pPelvis.y - perpY * tr.len(12f * scale))
                lineTo(pNeck.x - perpX * tr.len(14f * scale), pNeck.y - perpY * tr.len(14f * scale) - tr.len(6f * scale))
                close()
            }
            drawPath(torsoPath, color = darkCloth)
            drawPath(torsoPath, color = rim.copy(alpha = 0.55f), style = Stroke(width = 1.8f))

            // Front leg
            drawGarmentSegment(pPelvis, pFKnee, tr.len(10.5f * scale), tr.len(7.2f * scale), darkCloth, midCloth, rim.copy(alpha = 0.40f), 1.14f)
            drawGarmentSegment(pFKnee, pFFoot, tr.len(6.8f * scale), tr.len(4.6f * scale), ShadowInk, darkCloth, rim.copy(alpha = 0.55f), 1.06f)

            // Terrifying full-face geometric bone mask
            val headR = tr.len(13.2f * scale)
            drawCircle(color = ShadowInk, radius = headR * 1.08f, center = pHead)
            val maskPath = Path().apply {
                moveTo(pHead.x - facing * headR * 0.25f, pHead.y - headR * 0.96f)
                lineTo(pHead.x + facing * headR * 0.88f, pHead.y - headR * 0.72f)
                lineTo(pHead.x + facing * headR * 0.94f, pHead.y + headR * 0.36f)
                lineTo(pHead.x + facing * headR * 0.28f, pHead.y + headR * 1.02f)
                lineTo(pHead.x - facing * headR * 0.32f, pHead.y + headR * 0.56f)
                close()
            }
            drawPath(maskPath, color = if (hurtFlash) Color(0xFFFFB0C0) else MaskBone)
            drawPath(maskPath, color = ShadowInk, style = Stroke(width = 1.8f))
            // Glowing hypnotic violet eye slit & spiral forehead third-eye
            val eyePulse = 0.82f + 0.18f * sin(worldTime * 10f)
            drawLine(
                color = rim.copy(alpha = eyePulse),
                start = Offset(pHead.x + facing * headR * 0.18f, pHead.y - headR * 0.10f),
                end = Offset(pHead.x + facing * headR * 0.74f, pHead.y - headR * 0.04f),
                strokeWidth = tr.len(3.4f * scale),
                cap = StrokeCap.Round
            )
            drawCircle(
                color = rim.copy(alpha = eyePulse),
                radius = tr.len(2.6f * scale),
                center = Offset(pHead.x + facing * headR * 0.44f, pHead.y - headR * 0.48f)
            )

            // Obsidian violet-edged katana
            drawDetailedKatana(
                hilt = pSwordHilt,
                tip = pSwordTip,
                thickness = tr.len(4.4f * scale),
                edgeColor = PsychicCore,
                accentGlow = rim,
                isNodachi = false
            )

            // Front arm
            drawGarmentSegment(pNeck, pFElbow, tr.len(8.0f * scale), tr.len(5.8f * scale), darkCloth, midCloth, rim.copy(alpha = 0.50f), 1.15f)
            drawTaperedLimb(pFElbow, pFHand, tr.len(5.2f * scale), tr.len(3.6f * scale), ShadowInk, ShadowClothRim)
        }
    }
}
