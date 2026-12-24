package com.example.game.render

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.example.game.model.*
import com.example.ui.theme.*
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

internal class WorldTransform(
    val canvasWidth: Float,
    val canvasHeight: Float,
    val cam: CameraState
) {
    val baseScale: Float = (canvasHeight / 320f) * cam.zoom
    val groundScreenY: Float = canvasHeight * 0.82f + (cam.y - 102f) * baseScale * 0.45f + cam.shakeOffsetY

    fun toScreen(wx: Float, wy: Float): Offset {
        val sx = canvasWidth * 0.5f + (wx - cam.x) * baseScale + cam.shakeOffsetX
        val sy = groundScreenY - wy * baseScale
        return Offset(sx, sy)
    }

    fun toScreen(v: Vec2): Offset = toScreen(v.x, v.y)
    fun len(worldLen: Float): Float = worldLen * baseScale
}

/**
 * Detailed procedural samurai & armored ronin character renderer.
 * Draws layered kimono/haori garments, pleated hakama trousers, kyahan shin wraps,
 * o-yoroi lamellar armor, o-sode shoulder plates, kusazuri waist tassets,
 * horned kabuto helmet with menpo demon mask, flowing cloth ribbons, and tempered katana/nodachi blades.
 */
internal object CharacterRenderer {

    /** Balanced samurai katana length (shrunk 1-2 notches from 114f for sharper silhouette proportions). */
    const val HERO_SWORD_LEN = 96f

    // ------------------------------------------------------------------------
    // HERO — WANDERING CRIMSON SAMURAI (Detailed Kimono, Haori, Hakama & Saya)
    // ------------------------------------------------------------------------

    fun DrawScope.drawHeroCharacter(
        player: PlayerState,
        joints: SkeletonJoints,
        tr: WorldTransform,
        worldTime: Float,
        spriteBank: AnimeSpriteBank? = null,
        mindReader: MindReaderState = MindReaderState(),
        inCloudArena: Boolean = false
    ) {
        val isMindControlled = player.action == PlayerAction.MIND_CONTROLLED
        val isMindAgonyStage = isMindControlled && mindReader.mindControlStage == 2
        val isMindTremorStage = isMindControlled && mindReader.mindControlStage == 1

        // Stage 2 of Mind Control: Hero stops trembling, drops katana, and clutches head with BOTH hands in agony!
        if (isMindAgonyStage && spriteBank?.heroMindAgony != null) {
            val agonyBmp = spriteBank.heroMindAgony
            val anchor = tr.toScreen(player.x, player.y)
            // Eerie crimson-violet psychic agony halo behind Hero
            val pulse = 0.78f + 0.22f * sin(worldTime * 16f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFFE02B8A).copy(alpha = 0.34f * pulse),
                        Color(0xFF9C42FF).copy(alpha = 0.22f * pulse),
                        Color.Transparent
                    ),
                    center = Offset(anchor.x, anchor.y - tr.len(105f)),
                    radius = tr.len(122f)
                ),
                radius = tr.len(122f),
                center = Offset(anchor.x, anchor.y - tr.len(105f))
            )
            with(AnimeBoneDrawer) {
                drawKeyframeSprite(
                    bitmap = agonyBmp,
                    anchorScreen = anchor,
                    facing = player.facing,
                    heightPx = tr.len(194f),
                    verticalLiftPx = -tr.len(12f),
                    hurtFlash = false
                )
            }
            return
        }

        val isHurt = player.hurtFlashTimer > 0f
        val baseInk = if (isHurt) Color(0xFFB81228) else Color(0xFF10131D)
        val fabricPrimary = if (isHurt) Color(0xFFD62238) else Color(0xFF181E2E)
        val fabricDark = if (isHurt) Color(0xFF8C0A1C) else Color(0xFF0E111B)
        val fabricSheen = if (isHurt) Color(0xFFFF7A8A) else Color(0xFF2D3852)
        val rimColor = when {
            isMindControlled || mindReader.mindControlActive -> Color(0xFFD966FF)
            player.healFlashTimer > 0.05f -> Color(0xFF5CF2A0)
            player.action == PlayerAction.PARRY_STANCE || player.action == PlayerAction.PARRY_SUCCESS -> Color(0xFFF6F9FF)
            player.action == PlayerAction.SLOWMO_COUNTER -> SunsetPaleGold
            player.iFramesTimer > 0f -> Color(0xFF7EE0FF)
            else -> Color(0xFFFFF2C6).copy(alpha = 0.88f)
        }

        // Stage 1 of Mind Control: eerie chromatic glitching double-image jitter while Hero trembles violently!
        if (isMindTremorStage) {
            for (g in listOf(-1f, 1f)) {
                val jx = sin(worldTime * 88f + g * 1.4f) * 14f * g
                val jy = cos(worldTime * 112f + g) * 6f
                val gJoints = StickmanRig.buildSkeleton(
                    rootX = player.x + jx,
                    rootY = (player.y + jy).coerceAtLeast(0f),
                    facing = player.facing,
                    scale = 1.0f,
                    pose = StickmanRig.computePlayerPose(player, worldTime, mindReader.mindControlStage, inCloudArena),
                    swordLength = HERO_SWORD_LEN
                )
                drawGhostSilhouette(
                    joints = gJoints,
                    tr = tr,
                    color = (if (g < 0f) Color(0xFFB54CFF) else Color(0xFFFF2A6D)).copy(alpha = 0.36f),
                    scale = 1.0f
                )
            }
        }

        // Dodge / Slow-Mo / Stylish ATTACK_3 Lunge afterimage ghosts (NOT shown during knockdown stun!)
        val isStylishFinisher = player.action == PlayerAction.ATTACK_3 &&
            player.actionTimer >= player.actionDuration * 0.25f &&
            player.actionTimer <= player.actionDuration * 0.90f
        val showDodgeAfterimage = player.iFramesTimer > 0f && player.action != PlayerAction.KNOCKDOWN_STUN
        if (showDodgeAfterimage || player.action == PlayerAction.SLOWMO_COUNTER || isStylishFinisher) {
            for (ghost in 1..2) {
                val offsetWorldX = if (isStylishFinisher) {
                    -player.facing * 18f * ghost
                } else {
                    -player.vx * 0.025f * ghost
                }
                val offsetWorldY = if (player.action == PlayerAction.DODGE_UP || player.action == PlayerAction.DODGE_DOWN) {
                    -player.vy * 0.025f * ghost
                } else {
                    0f
                }
                val gJoints = StickmanRig.buildSkeleton(
                    rootX = player.x + offsetWorldX,
                    rootY = (player.y + offsetWorldY).coerceAtLeast(0f),
                    facing = player.facing,
                    scale = 1.0f,
                    pose = StickmanRig.computePlayerPose(player, worldTime, mindReader.mindControlStage, inCloudArena),
                    swordLength = HERO_SWORD_LEN
                )
                drawGhostSilhouette(
                    joints = gJoints,
                    tr = tr,
                    color = when {
                        player.action == PlayerAction.SLOWMO_COUNTER -> SunsetGold
                        isStylishFinisher -> Color(0xFFDCEBFF)
                        else -> Color(0xFF6DD4FF)
                    }.copy(alpha = (if (isStylishFinisher) 0.20f else 0.24f) / ghost),
                    scale = 1.0f
                )
            }
        }

        // Parry +5 HP Vitality Heal Ring
        if (player.healFlashTimer > 0.02f) {
            val hAlpha = (player.healFlashTimer / 0.42f).coerceIn(0f, 1f)
            val center = tr.toScreen(joints.torsoMid)
            val expandR = tr.len(34f + (1f - hAlpha) * 32f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF5CF2A0).copy(alpha = 0.30f * hAlpha), Color.Transparent),
                    center = center,
                    radius = expandR
                ),
                radius = expandR,
                center = center
            )
            drawCircle(
                color = Color(0xFF8CFFC0).copy(alpha = 0.62f * hAlpha),
                radius = expandR * 0.82f,
                center = center,
                style = Stroke(width = 2.4f)
            )
        }

        // Flowing twin-tail crimson hachimaki headband behind silhouette
        drawFlowingRibbon(
            nodes = player.scarf,
            tr = tr,
            baseWidth = tr.len(8.0f),
            fillColor = SunsetCrimson,
            highlightColor = Color(0xFFFF8F6B).copy(alpha = 0.82f)
        )
        val twinTail = player.scarf.take(6).mapIndexed { idx, n ->
            ScarfNode(n.x - player.facing * idx * 1.4f, n.y - 5.5f - idx * 1.8f)
        }
        drawFlowingRibbon(
            nodes = twinTail,
            tr = tr,
            baseWidth = tr.len(5.2f),
            fillColor = SunsetCrimsonDark,
            highlightColor = SunsetCrimson.copy(alpha = 0.72f)
        )

        // Flowing waist obi sash ribbon trailing from pelvis
        drawFlowingRibbon(
            nodes = player.sash,
            tr = tr,
            baseWidth = tr.len(8.2f),
            fillColor = Color(0xFFB51B30),
            highlightColor = SunsetGold.copy(alpha = 0.84f)
        )

        val pPelvis = tr.toScreen(joints.pelvis)
        val pTorsoMid = tr.toScreen(joints.torsoMid)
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
        val facing = player.facing

        // Hybrid Hand-Drawn 2D Anime Sprite Rig — consistent uniform scale across all strikes (no fire VFX / no size jumps)
        if (spriteBank != null && spriteBank.hasHeroRig) {
            val heroHeadBmp = when {
                isHurt || isMindControlled || mindReader.mindControlActive || player.action == PlayerAction.CLOUD_ASCENT ||
                    player.action == PlayerAction.HURT || player.action == PlayerAction.KNOCKDOWN_STUN ||
                    player.action == PlayerAction.DEAD ->
                    spriteBank.heroHeadHurt ?: spriteBank.heroHeadIdle
                player.action == PlayerAction.PARRY_STANCE || player.action == PlayerAction.PARRY_SUCCESS ->
                    spriteBank.heroHeadParry ?: spriteBank.heroHeadIdle
                player.action == PlayerAction.ATTACK_1 || player.action == PlayerAction.ATTACK_2 ||
                    player.action == PlayerAction.ATTACK_3 || player.action == PlayerAction.AIR_SLASH ||
                    player.action == PlayerAction.SLOWMO_COUNTER ->
                    spriteBank.heroHeadAttack ?: spriteBank.heroHeadIdle
                else -> spriteBank.heroHeadIdle
            }

            with(AnimeBoneDrawer) {
                // Scabbard (Saya) tucked cleanly behind waist
                spriteBank.heroSaya?.let { sayaBmp ->
                    val sayaBack = Offset(pPelvis.x - facing * tr.len(54f), pPelvis.y - tr.len(18f))
                    val sayaFront = Offset(pPelvis.x + facing * tr.len(16f), pPelvis.y + tr.len(8f))
                    drawBoneSprite(
                        bitmap = sayaBmp,
                        a = sayaBack,
                        b = sayaFront,
                        facing = facing,
                        thicknessScale = 1.15f,
                        overlapRatio = 0.08f,
                        horizontalBoneAxis = true,
                        handlePivotFrac = 0.08f,
                        hurtFlash = isHurt
                    )
                }
                // 1. Back Leg (subtle depth shade)
                spriteBank.heroThigh?.let {
                    drawBoneSprite(it, pPelvis, pBKnee, facing, thicknessScale = 1.05f, overlapRatio = 0.16f, hurtFlash = isHurt, colorFilterOverride = backLimbDepthFilter)
                }
                spriteBank.heroShin?.let {
                    drawBoneSprite(it, pBKnee, pBFoot, facing, thicknessScale = 1.04f, overlapRatio = 0.16f, hurtFlash = isHurt, colorFilterOverride = backLimbDepthFilter)
                }
                val pBackShoulder = Offset(
                    pNeck.x + (pPelvis.x - pNeck.x) * 0.10f + facing * tr.len(11f),
                    pNeck.y + (pPelvis.y - pNeck.y) * 0.10f
                )
                val pFrontShoulder = Offset(
                    pNeck.x + (pPelvis.x - pNeck.x) * 0.11f - facing * tr.len(14.5f),
                    pNeck.y + (pPelvis.y - pNeck.y) * 0.11f
                )
                // Keep arm size identical while shifting elbows cleanly toward the anatomical shoulder seam
                val spineDy = pPelvis.y - pNeck.y
                val pBElbowAdj = Offset(pBElbow.x, pBElbow.y - spineDy * 0.03f)
                val pFElbowAdj = Offset(pFElbow.x - facing * tr.len(2.5f), pFElbow.y - spineDy * 0.02f)

                val bArmDx = pBHand.x - pBElbowAdj.x
                val bArmDy = pBHand.y - pBElbowAdj.y
                val bArmLen = hypot(bArmDx, bArmDy).coerceAtLeast(1f)
                val pBHandGrip = Offset(
                    pBHand.x + (bArmDx / bArmLen) * tr.len(3.0f),
                    pBHand.y + (bArmDy / bArmLen) * tr.len(3.0f)
                )
                val fArmDx = pFHand.x - pFElbowAdj.x
                val fArmDy = pFHand.y - pFElbowAdj.y
                val fArmLen = hypot(fArmDx, fArmDy).coerceAtLeast(1f)
                val pFHandGrip = Offset(
                    pFHand.x + (fArmDx / fArmLen) * tr.len(3.0f),
                    pFHand.y + (fArmDy / fArmLen) * tr.len(3.0f)
                )
                // 2. Back Arm (emerging cleanly from far shoulder socket)
                spriteBank.heroUpperArm?.let {
                    drawBoneSprite(it, pBackShoulder, pBElbowAdj, facing, thicknessScale = 0.92f, overlapRatio = 0.18f, hurtFlash = isHurt, colorFilterOverride = backLimbDepthFilter)
                }
                spriteBank.heroForearm?.let {
                    drawBoneSprite(it, pBElbowAdj, pBHandGrip, facing, thicknessScale = 0.90f, overlapRatio = 0.16f, hurtFlash = isHurt, colorFilterOverride = backLimbDepthFilter)
                }
                // 3. Torso (kimono + haori + crimson obi)
                spriteBank.heroTorso?.let {
                    drawBoneSprite(it, pNeck, pPelvis, facing, thicknessScale = 1.06f, overlapRatio = 0.16f, hurtFlash = isHurt)
                }
                // 4. Front Leg
                spriteBank.heroThigh?.let {
                    drawBoneSprite(it, pPelvis, pFKnee, facing, thicknessScale = 1.08f, overlapRatio = 0.17f, hurtFlash = isHurt)
                }
                spriteBank.heroShin?.let {
                    drawBoneSprite(it, pFKnee, pFFoot, facing, thicknessScale = 1.06f, overlapRatio = 0.16f, hurtFlash = isHurt)
                }
                // 5. Dynamic Expression Anime Head
                heroHeadBmp?.let {
                    drawHeadSprite(
                        bitmap = it,
                        neckPos = pNeck,
                        headPos = pHead,
                        facing = facing,
                        heightPx = tr.len(42f),
                        hurtFlash = isHurt,
                        offsetYLocalPx = -tr.len(4f)
                    )
                }
                // 6. Front Sword Arm (kimono sleeve anchored flush over upper shoulder cap -> tapered forearm & fist)
                spriteBank.heroUpperArm?.let {
                    drawBoneSprite(it, pFrontShoulder, pFElbowAdj, facing, thicknessScale = 0.99f, overlapRatio = 0.20f, hurtFlash = isHurt)
                }
                // 7. Tempered Steel Katana (shrunk 1-2 notches for sharp silhouette proportions, both hands on wrapped hilt)
                spriteBank.heroKatana?.let {
                    drawBoneSprite(
                        bitmap = it,
                        a = pSwordHilt,
                        b = pSwordTip,
                        facing = facing,
                        thicknessScale = 1.04f,
                        overlapRatio = 0.10f,
                        horizontalBoneAxis = true,
                        handlePivotFrac = 0.22f,
                        hurtFlash = isHurt
                    )
                }
                spriteBank.heroForearm?.let {
                    drawBoneSprite(it, pFElbowAdj, pFHandGrip, facing, thicknessScale = 0.93f, overlapRatio = 0.16f, hurtFlash = isHurt)
                }
            }
        } else {
            // Safe Procedural Fallback while sprites decode asynchronously on Dispatchers.IO
            drawHeroScabbard(pPelvis, facing, tr, rimColor)

            drawHakamaLeg(
                pelvis = pPelvis,
                knee = pBKnee,
                foot = pBFoot,
                facing = facing,
                tr = tr,
                scale = 1.0f,
                hakamaColor = fabricDark,
                pleatColor = fabricPrimary,
                wrapColor = Color(0xFF141722),
                laceColor = SunsetCrimsonDark,
                rimColor = rimColor.copy(alpha = 0.28f),
                isFront = false
            )

            drawSamuraiArm(
                shoulder = pNeck,
                elbow = pBElbow,
                hand = pBHand,
                tr = tr,
                scale = 1.0f,
                sleeveColor = fabricDark,
                bracerColor = Color(0xFF191F2E),
                trimColor = SunsetCrimsonDark,
                rimColor = rimColor.copy(alpha = 0.34f),
                sleeveFlare = 1.38f
            )

            drawHeroTorsoAndHaori(
                neck = pNeck,
                torsoMid = pTorsoMid,
                pelvis = pPelvis,
                facing = facing,
                tr = tr,
                fabricPrimary = fabricPrimary,
                fabricDark = fabricDark,
                fabricSheen = fabricSheen,
                rimColor = rimColor,
                worldTime = worldTime
            )

            drawHakamaLeg(
                pelvis = pPelvis,
                knee = pFKnee,
                foot = pFFoot,
                facing = facing,
                tr = tr,
                scale = 1.0f,
                hakamaColor = fabricPrimary,
                pleatColor = fabricSheen,
                wrapColor = baseInk,
                laceColor = SunsetCrimson,
                rimColor = rimColor,
                isFront = true
            )

            drawHeroObiBelt(pPelvis, facing, tr, fabricDark, rimColor)
            drawHeroHead(
                pHead,
                pNeck,
                facing,
                tr,
                baseInk,
                fabricSheen,
                rimColor,
                isWhiff = player.action == PlayerAction.PARRY_WHIFF,
                isAgony = isHurt || isMindControlled || mindReader.mindControlActive ||
                    player.action == PlayerAction.HURT || player.action == PlayerAction.KNOCKDOWN_STUN
            )

            drawSamuraiArm(
                shoulder = pNeck,
                elbow = pFElbow,
                hand = pFHand,
                tr = tr,
                scale = 1.0f,
                sleeveColor = fabricPrimary,
                bracerColor = Color(0xFF232B3E),
                trimColor = SunsetGold,
                rimColor = rimColor,
                sleeveFlare = 1.44f
            )

            drawDetailedKatana(
                hilt = pSwordHilt,
                tip = pSwordTip,
                thickness = tr.len(4.8f),
                edgeColor = if (player.action == PlayerAction.PARRY_STANCE || player.action == PlayerAction.SLOWMO_COUNTER) {
                    Color.White
                } else {
                    Color(0xFFFFF6DE)
                },
                accentGlow = SunsetGold,
                isNodachi = false
            )
        }

        // Subtle metallic parry blade sheen while guarding
        if (player.action == PlayerAction.PARRY_STANCE || player.action == PlayerAction.PARRY_SUCCESS) {
            val mid = Offset((pSwordHilt.x + pSwordTip.x) * 0.5f, (pSwordHilt.y + pSwordTip.y) * 0.5f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White.copy(alpha = 0.58f), Color(0xFFE0EEFF).copy(alpha = 0.28f), Color.Transparent),
                    center = mid,
                    radius = tr.len(44f)
                ),
                radius = tr.len(44f),
                center = mid
            )
        }

        // Persistent psychic interference static around Hero's head during Mind Control tremor & scrambled combat
        if (mindReader.mindControlActive || isMindTremorStage) {
            val sparkCount = if (isMindTremorStage) 6 else 4
            val baseR = tr.len(if (isMindTremorStage) 26f else 22f)
            for (i in 0 until sparkCount) {
                val ang = worldTime * 7.5f + i * (PI.toFloat() * 2f / sparkCount)
                val sx = pHead.x + cos(ang) * baseR
                val sy = pHead.y - tr.len(4f) + sin(ang) * (baseR * 0.72f)
                val ex = sx + cos(ang + 0.4f) * tr.len(10f)
                val ey = sy + sin(ang - 0.5f) * tr.len(9f)
                drawLine(
                    color = (if (i % 2 == 0) Color(0xFFB54CFF) else Color(0xFFE02B8A)).copy(alpha = 0.78f),
                    start = Offset(sx, sy),
                    end = Offset(ex, ey),
                    strokeWidth = 2.4f,
                    cap = StrokeCap.Round
                )
            }
        }

        // Brief knockdown-stun impact shock ring & orbiting gold stun sparks while downed on the stone terrace
        if (player.action == PlayerAction.KNOCKDOWN_STUN) {
            val kdT = (player.actionTimer / player.actionDuration.coerceAtLeast(0.01f)).coerceIn(0f, 1f)
            if (kdT in 0.14f..0.72f) {
                val sparkAlpha = sin(((kdT - 0.14f) / 0.58f) * PI.toFloat()).coerceIn(0f, 1f)
                val haloY = pHead.y - tr.len(20f)
                for (i in 0 until 3) {
                    val ang = worldTime * 8.5f + i * (PI.toFloat() * 2f / 3f)
                    val sx = pHead.x + cos(ang) * tr.len(20f)
                    val sy = haloY + sin(ang) * tr.len(6.5f)
                    drawCircle(
                        color = SunsetGold.copy(alpha = 0.90f * sparkAlpha),
                        radius = tr.len(3.4f),
                        center = Offset(sx, sy)
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.92f * sparkAlpha),
                        radius = tr.len(1.5f),
                        center = Offset(sx, sy)
                    )
                }
            }
        }
    }

    private fun DrawScope.drawHeroScabbard(
        pelvis: Offset,
        facing: Float,
        tr: WorldTransform,
        rimColor: Color
    ) {
        val back = Offset(pelvis.x - facing * tr.len(48f), pelvis.y - tr.len(18f))
        val mid = Offset(pelvis.x - facing * tr.len(16f), pelvis.y - tr.len(5f))
        val front = Offset(pelvis.x + facing * tr.len(16f), pelvis.y + tr.len(7f))

        val sayaPath = Path().apply {
            moveTo(back.x, back.y)
            quadraticTo(mid.x, mid.y + tr.len(3f), front.x, front.y)
        }
        drawPath(sayaPath, color = Color(0xFF141620), style = Stroke(width = tr.len(5.6f), cap = StrokeCap.Round))
        drawPath(sayaPath, color = rimColor.copy(alpha = 0.45f), style = Stroke(width = tr.len(1.4f), cap = StrokeCap.Round))

        // Gold kojiri cap at scabbard tip & koiguchi mouth ring
        drawLine(
            color = SunsetGold,
            start = back,
            end = Offset(back.x + facing * tr.len(7f), back.y + tr.len(2.6f)),
            strokeWidth = tr.len(6.0f),
            cap = StrokeCap.Round
        )
        // Crimson sageo cord wrap near front of scabbard
        drawLine(
            color = SunsetCrimson,
            start = Offset(pelvis.x + facing * tr.len(2f), pelvis.y + tr.len(1f)),
            end = Offset(pelvis.x + facing * tr.len(11f), pelvis.y + tr.len(5f)),
            strokeWidth = tr.len(6.0f),
            cap = StrokeCap.Round
        )
    }

    private fun DrawScope.drawHeroTorsoAndHaori(
        neck: Offset,
        torsoMid: Offset,
        pelvis: Offset,
        facing: Float,
        tr: WorldTransform,
        fabricPrimary: Color,
        fabricDark: Color,
        fabricSheen: Color,
        rimColor: Color,
        worldTime: Float
    ) {
        val dx = pelvis.x - neck.x
        val dy = pelvis.y - neck.y
        val dist = hypot(dx, dy).coerceAtLeast(1f)
        val nx = -dy / dist
        val ny = dx / dist
        val fSign = if (facing >= 0f) 1f else -1f

        val topW = tr.len(14.5f)
        val waistW = tr.len(9.5f)
        val chestW = tr.len(13.2f)

        // Haori outer coat body
        val torsoPath = Path().apply {
            moveTo(neck.x + nx * topW, neck.y + ny * topW)
            quadraticTo(torsoMid.x + nx * chestW, torsoMid.y + ny * chestW, pelvis.x + nx * waistW, pelvis.y + ny * waistW)
            lineTo(pelvis.x - nx * waistW, pelvis.y - ny * waistW)
            quadraticTo(torsoMid.x - nx * chestW, torsoMid.y - ny * chestW, neck.x - nx * topW, neck.y - ny * topW)
            close()
        }
        drawPath(
            path = torsoPath,
            brush = Brush.linearGradient(
                colors = listOf(fabricSheen, fabricPrimary, fabricDark),
                start = Offset(neck.x + fSign * topW, neck.y),
                end = Offset(pelvis.x - fSign * waistW, pelvis.y)
            )
        )
        drawPath(torsoPath, color = rimColor.copy(alpha = 0.78f), style = Stroke(width = 1.9f))

        // Flowing lower Haori coat-tail flaring behind the waist
        val flutter = sin(worldTime * 8.5f) * tr.len(2.5f)
        val tailPath = Path().apply {
            moveTo(pelvis.x - fSign * tr.len(4f), pelvis.y - tr.len(2f))
            lineTo(pelvis.x - fSign * tr.len(24f), pelvis.y + tr.len(20f) + flutter)
            lineTo(pelvis.x - fSign * tr.len(8f), pelvis.y + tr.len(24f))
            lineTo(pelvis.x + fSign * tr.len(9f), pelvis.y + tr.len(16f))
            lineTo(pelvis.x + fSign * tr.len(8f), pelvis.y - tr.len(2f))
            close()
        }
        drawPath(tailPath, color = fabricDark)
        drawPath(tailPath, color = SunsetCrimson.copy(alpha = 0.72f), style = Stroke(width = 1.8f))

        // Folded Samurai Kimono V-Collar (Eri) with crimson lapel & gold inner trim
        val collarBottom = Offset(torsoMid.x + fSign * tr.len(3.5f), torsoMid.y + tr.len(5f))
        val collarFrontTop = Offset(neck.x + fSign * tr.len(6.5f), neck.y + tr.len(1.5f))
        val collarBackTop = Offset(neck.x - fSign * tr.len(5.0f), neck.y + tr.len(2.5f))
        val collarPath = Path().apply {
            moveTo(collarFrontTop.x, collarFrontTop.y)
            lineTo(collarBottom.x, collarBottom.y)
            lineTo(collarBackTop.x, collarBackTop.y)
        }
        drawPath(collarPath, color = SunsetCrimson, style = Stroke(width = tr.len(3.6f), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(collarPath, color = SunsetGold.copy(alpha = 0.80f), style = Stroke(width = tr.len(1.3f), cap = StrokeCap.Round, join = StrokeJoin.Round))

        // Crisp shoulder mantle trim
        drawLine(
            color = rimColor.copy(alpha = 0.85f),
            start = Offset(neck.x - fSign * tr.len(10f), neck.y - tr.len(2f)),
            end = Offset(neck.x + fSign * tr.len(11f), neck.y - tr.len(1.5f)),
            strokeWidth = tr.len(2.4f),
            cap = StrokeCap.Round
        )
    }

    private fun DrawScope.drawHeroObiBelt(
        pelvis: Offset,
        facing: Float,
        tr: WorldTransform,
        darkTone: Color,
        rimColor: Color
    ) {
        // Broad crimson brocade obi sash band
        drawLine(
            color = SunsetCrimsonDark,
            start = Offset(pelvis.x - tr.len(11.5f), pelvis.y + tr.len(1f)),
            end = Offset(pelvis.x + tr.len(11.5f), pelvis.y + tr.len(1f)),
            strokeWidth = tr.len(7.6f),
            cap = StrokeCap.Round
        )
        drawLine(
            color = SunsetCrimson,
            start = Offset(pelvis.x - tr.len(10.5f), pelvis.y - tr.len(0.5f)),
            end = Offset(pelvis.x + tr.len(10.5f), pelvis.y - tr.len(0.5f)),
            strokeWidth = tr.len(4.6f),
            cap = StrokeCap.Round
        )
        // Woven golden obijime waist cord
        drawLine(
            color = SunsetGold,
            start = Offset(pelvis.x - tr.len(10f), pelvis.y),
            end = Offset(pelvis.x + tr.len(10f), pelvis.y),
            strokeWidth = tr.len(1.7f),
            cap = StrokeCap.Round
        )
        // Sculpted obi knot at rear hip
        val knotCenter = Offset(pelvis.x - facing * tr.len(10.5f), pelvis.y - tr.len(1f))
        drawCircle(color = darkTone, radius = tr.len(4.8f), center = knotCenter)
        drawCircle(color = SunsetCrimson, radius = tr.len(3.8f), center = knotCenter)
        drawCircle(color = rimColor.copy(alpha = 0.7f), radius = tr.len(4.4f), center = knotCenter, style = Stroke(width = 1.2f))
    }

    private fun DrawScope.drawHeroHead(
        headCenter: Offset,
        neck: Offset,
        facing: Float,
        tr: WorldTransform,
        baseInk: Color,
        hairSheen: Color,
        rimColor: Color,
        isWhiff: Boolean,
        isAgony: Boolean = false
    ) {
        val headR = tr.len(13.2f)
        // Neck connector
        drawLine(color = baseInk, start = neck, end = headCenter, strokeWidth = tr.len(8.5f), cap = StrokeCap.Round)

        // Sculpted samurai head silhouette (crisp chin/jaw contour)
        val headPath = Path().apply {
            moveTo(headCenter.x - facing * headR * 0.85f, headCenter.y - headR * 0.65f)
            quadraticTo(headCenter.x, headCenter.y - headR * 1.15f, headCenter.x + facing * headR * 0.92f, headCenter.y - headR * 0.32f)
            lineTo(headCenter.x + facing * headR * 0.88f, headCenter.y + headR * 0.46f)
            quadraticTo(headCenter.x + facing * headR * 0.25f, headCenter.y + headR * 1.02f, headCenter.x - facing * headR * 0.68f, headCenter.y + headR * 0.72f)
            close()
        }
        drawPath(headPath, color = baseInk)
        drawPath(headPath, color = rimColor.copy(alpha = 0.82f), style = Stroke(width = 1.9f))

        // Layered windswept samurai hair silhouette (crown crest + flowing back tufts + front lock)
        val hairPath = Path().apply {
            moveTo(headCenter.x + facing * headR * 0.65f, headCenter.y - headR * 0.68f)
            quadraticTo(headCenter.x - facing * headR * 0.15f, headCenter.y - headR * 1.52f, headCenter.x - facing * headR * 1.38f, headCenter.y - headR * 1.08f)
            quadraticTo(headCenter.x - facing * headR * 0.96f, headCenter.y - headR * 0.82f, headCenter.x - facing * headR * 1.72f, headCenter.y - headR * 0.44f)
            quadraticTo(headCenter.x - facing * headR * 1.08f, headCenter.y - headR * 0.32f, headCenter.x - facing * headR * 1.48f, headCenter.y + headR * 0.14f)
            quadraticTo(headCenter.x - facing * headR * 0.82f, headCenter.y + headR * 0.18f, headCenter.x - facing * headR * 0.55f, headCenter.y + headR * 0.62f)
            lineTo(headCenter.x - facing * headR * 0.42f, headCenter.y - headR * 0.25f)
            close()
        }
        drawPath(
            path = hairPath,
            brush = Brush.linearGradient(
                colors = listOf(hairSheen, baseInk),
                start = Offset(headCenter.x, headCenter.y - headR * 1.4f),
                end = Offset(headCenter.x, headCenter.y + headR * 0.5f)
            )
        )
        drawPath(hairPath, color = rimColor.copy(alpha = 0.72f), style = Stroke(width = 1.6f))

        // Crimson hachimaki headband + rear tie knot
        drawLine(
            color = SunsetCrimson,
            start = Offset(headCenter.x - facing * headR * 0.96f, headCenter.y - headR * 0.26f),
            end = Offset(headCenter.x + facing * headR * 0.94f, headCenter.y - headR * 0.34f),
            strokeWidth = tr.len(4.4f),
            cap = StrokeCap.Round
        )
        drawLine(
            color = SunsetGold.copy(alpha = 0.72f),
            start = Offset(headCenter.x - facing * headR * 0.85f, headCenter.y - headR * 0.36f),
            end = Offset(headCenter.x + facing * headR * 0.85f, headCenter.y - headR * 0.42f),
            strokeWidth = tr.len(1.2f),
            cap = StrokeCap.Round
        )
        drawCircle(
            color = SunsetCrimsonDark,
            radius = tr.len(3.8f),
            center = Offset(headCenter.x - facing * headR * 0.96f, headCenter.y - headR * 0.24f)
        )

        // Glowing focused samurai eye slit (or clenched agony brow during hurt/mind control)
        if (isAgony) {
            val eyeMid = Offset(headCenter.x + facing * headR * 0.48f, headCenter.y - headR * 0.06f)
            val dx = facing * headR * 0.24f
            val dy = headR * 0.14f
            drawLine(
                color = Color(0xFFFFD6E0),
                start = Offset(eyeMid.x - dx, eyeMid.y - dy),
                end = Offset(eyeMid.x + dx, eyeMid.y + dy * 0.45f),
                strokeWidth = tr.len(2.6f),
                cap = StrokeCap.Round
            )
            drawLine(
                color = Color(0xFFFFD6E0),
                start = Offset(eyeMid.x - dx, eyeMid.y + dy),
                end = Offset(eyeMid.x + dx, eyeMid.y - dy * 0.45f),
                strokeWidth = tr.len(2.6f),
                cap = StrokeCap.Round
            )
        } else {
            val eyeStart = Offset(headCenter.x + facing * headR * 0.20f, headCenter.y - headR * 0.02f)
            val eyeEnd = Offset(headCenter.x + facing * headR * 0.78f, headCenter.y - headR * 0.14f)
            drawLine(
                color = if (isWhiff) SunsetMutedText else Color(0xFFFFF8D6),
                start = eyeStart,
                end = eyeEnd,
                strokeWidth = tr.len(3.0f),
                cap = StrokeCap.Round
            )
        }
    }

    // ------------------------------------------------------------------------
    // BOSS 1 — KIZIL RONİN KARAN (O-Yoroi Armor, O-Sode, Kusazuri, Menpo & Kabuto)
    // ------------------------------------------------------------------------

    fun DrawScope.drawBossCharacter(
        boss: BossState,
        joints: SkeletonJoints,
        tr: WorldTransform,
        worldTime: Float,
        spriteBank: AnimeSpriteBank? = null
    ) {
        val isPhase2 = boss.phase >= 2
        val isFrenzy = boss.action == BossAction.FRENZY_99
        val isHurt = boss.hurtFlashTimer > 0f

        val armorBase = if (isHurt) Color(0xFFE8C8A0) else Color(0xFF120B12)
        val armorHighlight = if (isHurt) Color(0xFFFFF0D4) else Color(0xFF2D1C28)
        val clothDark = if (isHurt) Color(0xFFD6A080) else Color(0xFF1A0D16)
        val lacingCrimson = if (isPhase2 || isFrenzy) Color(0xFFE62038) else SunsetCrimson
        val rimColor = when {
            isFrenzy -> UnblockableRed
            boss.action == BossAction.UNBLOCKABLE_THRUST -> UnblockableRed
            boss.action == BossAction.ARCANE_BEAM -> ArcaneViolet
            isPhase2 -> BossPhase2Flame
            else -> SunsetGold.copy(alpha = 0.92f)
        }

        // Phase 2 / Frenzy 99 blazing crimson-gold aura halo behind Boss
        if ((isPhase2 || isFrenzy) && boss.action != BossAction.DEFEATED) {
            val auraCenter = tr.toScreen(joints.torsoMid)
            val pulse = 1f + 0.14f * sin(worldTime * (if (isFrenzy) 26f else 11f))
            val radius = tr.len((if (isFrenzy) 144f else 114f) * pulse)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        (if (isFrenzy) UnblockableRed else BossPhase2Flame).copy(alpha = if (isFrenzy) 0.50f else 0.34f),
                        SunsetCrimson.copy(alpha = 0.18f),
                        Color.Transparent
                    ),
                    center = auraCenter,
                    radius = radius
                ),
                radius = radius,
                center = auraCenter
            )
        }

        // Grand Layered Tattered Ronin War Cloak (crimson silk lining + obsidian tattered mantle)
        val innerCloak = boss.cloak.mapIndexed { idx, n ->
            ScarfNode(n.x + boss.facing * 2f, n.y - 6.5f - idx * 1.1f)
        }
        drawFlowingRibbon(
            nodes = innerCloak,
            tr = tr,
            baseWidth = tr.len(19f),
            fillColor = Color(0xFF7D0F20),
            highlightColor = if (isPhase2 || isFrenzy) UnblockableRed else SunsetCrimson
        )
        drawFlowingRibbon(
            nodes = boss.cloak,
            tr = tr,
            baseWidth = tr.len(25f),
            fillColor = Color(0xFF140910),
            highlightColor = rimColor.copy(alpha = 0.85f)
        )

        val pPelvis = tr.toScreen(joints.pelvis)
        val pTorsoMid = tr.toScreen(joints.torsoMid)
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
        val facing = boss.facing

        if (spriteBank != null && spriteBank.hasRoninRig) {
            val roninHeadBmp = if (isPhase2 || isFrenzy) {
                spriteBank.roninHeadP2 ?: spriteBank.roninHeadP1
            } else {
                spriteBank.roninHeadP1
            }
            with(AnimeBoneDrawer) {
                // 1. Back Leg
                spriteBank.roninThigh?.let {
                    drawBoneSprite(it, pPelvis, pBKnee, facing, thicknessScale = 0.92f, overlapRatio = 0.17f, hurtFlash = isHurt, colorFilterOverride = backLimbDepthFilter)
                }
                spriteBank.roninShin?.let {
                    drawBoneSprite(it, pBKnee, pBFoot, facing, thicknessScale = 1.05f, overlapRatio = 0.16f, hurtFlash = isHurt, colorFilterOverride = backLimbDepthFilter)
                }
                // 2. Back Arm
                spriteBank.roninUpperArm?.let {
                    drawBoneSprite(it, pNeck, pBElbow, facing, thicknessScale = 0.88f, overlapRatio = 0.18f, hurtFlash = isHurt, colorFilterOverride = backLimbDepthFilter)
                }
                spriteBank.roninForearm?.let {
                    drawBoneSprite(it, pBElbow, pBHand, facing, thicknessScale = 1.04f, overlapRatio = 0.16f, hurtFlash = isHurt, colorFilterOverride = backLimbDepthFilter)
                }
                // 3. O-Yoroi Torso + Kusazuri
                spriteBank.roninTorso?.let {
                    drawBoneSprite(it, pNeck, pPelvis, facing, thicknessScale = 1.15f, overlapRatio = 0.18f, hurtFlash = isHurt)
                }
                // 4. Front Leg
                spriteBank.roninThigh?.let {
                    drawBoneSprite(it, pPelvis, pFKnee, facing, thicknessScale = 0.94f, overlapRatio = 0.18f, hurtFlash = isHurt)
                }
                spriteBank.roninShin?.let {
                    drawBoneSprite(it, pFKnee, pFFoot, facing, thicknessScale = 1.08f, overlapRatio = 0.16f, hurtFlash = isHurt)
                }
                // 5. Horned Kabuto + Menpo Head (Phase 1 / Phase 2 glowing ember eyes)
                roninHeadBmp?.let {
                    drawHeadSprite(
                        bitmap = it,
                        neckPos = pNeck,
                        headPos = pHead,
                        facing = facing,
                        heightPx = tr.len(64f),
                        hurtFlash = isHurt,
                        offsetYLocalPx = -tr.len(8f)
                    )
                }
                // 6. Front Sword Arm
                spriteBank.roninUpperArm?.let {
                    drawBoneSprite(it, pNeck, pFElbow, facing, thicknessScale = 0.92f, overlapRatio = 0.18f, hurtFlash = isHurt)
                }
                // 7. Heavy Nodachi Greatsword
                spriteBank.roninNodachi?.let {
                    drawBoneSprite(
                        bitmap = it,
                        a = pSwordHilt,
                        b = pSwordTip,
                        facing = facing,
                        thicknessScale = 1.05f,
                        overlapRatio = 0.12f,
                        horizontalBoneAxis = true,
                        handlePivotFrac = 0.28f,
                        hurtFlash = isHurt
                    )
                }
                spriteBank.roninForearm?.let {
                    drawBoneSprite(it, pFElbow, pFHand, facing, thicknessScale = 1.06f, overlapRatio = 0.16f, hurtFlash = isHurt)
                }
                // 8. 3-Tiered O-Sode Shoulder Pauldron covering front shoulder joint cleanly
                spriteBank.roninPauldron?.let {
                    val pauldronEnd = Offset(
                        pNeck.x + (pFElbow.x - pNeck.x) * 0.62f - facing * tr.len(6f),
                        pNeck.y + (pFElbow.y - pNeck.y) * 0.62f + tr.len(6f)
                    )
                    drawBoneSprite(
                        bitmap = it,
                        a = Offset(pNeck.x - facing * tr.len(4f), pNeck.y - tr.len(4f)),
                        b = pauldronEnd,
                        facing = facing,
                        thicknessScale = 0.96f,
                        overlapRatio = 0.22f,
                        hurtFlash = isHurt
                    )
                }
            }
        } else {
            // Safe Procedural Fallback
            drawArmoredBossLeg(
                pelvis = pPelvis,
                knee = pBKnee,
                foot = pBFoot,
                facing = facing,
                tr = tr,
                hakamaColor = Color(0xFF140A10),
                armorColor = armorBase,
                lacingColor = SunsetCrimsonDark,
                rimColor = rimColor.copy(alpha = 0.34f),
                isFront = false
            )

            drawArmoredBossArm(
                shoulder = pNeck,
                elbow = pBElbow,
                hand = pBHand,
                tr = tr,
                armorColor = armorBase,
                highlightColor = armorHighlight,
                lacingColor = SunsetCrimsonDark,
                rimColor = rimColor.copy(alpha = 0.38f)
            )

            drawBossCuirass(
                neck = pNeck,
                torsoMid = pTorsoMid,
                pelvis = pPelvis,
                facing = facing,
                tr = tr,
                armorBase = armorBase,
                armorHighlight = armorHighlight,
                lacingCrimson = lacingCrimson,
                rimColor = rimColor
            )

            drawArmoredBossLeg(
                pelvis = pPelvis,
                knee = pFKnee,
                foot = pFFoot,
                facing = facing,
                tr = tr,
                hakamaColor = clothDark,
                armorColor = armorBase,
                lacingColor = lacingCrimson,
                rimColor = rimColor,
                isFront = true
            )

            drawBossKusazuri(pPelvis, facing, tr, armorBase, armorHighlight, lacingCrimson, rimColor)
            drawBossPauldrons(pNeck, facing, tr, armorBase, armorHighlight, lacingCrimson, rimColor)

            drawBossHelmetAndHead(
                headPos = pHead,
                neckPos = pNeck,
                boss = boss,
                tr = tr,
                armorBase = armorBase,
                armorHighlight = armorHighlight,
                lacingCrimson = lacingCrimson,
                rimColor = rimColor,
                worldTime = worldTime
            )

            drawArmoredBossArm(
                shoulder = pNeck,
                elbow = pFElbow,
                hand = pFHand,
                tr = tr,
                armorColor = armorBase,
                highlightColor = armorHighlight,
                lacingColor = lacingCrimson,
                rimColor = rimColor
            )

            val bladeEdgeColor = when {
                boss.action == BossAction.UNBLOCKABLE_THRUST -> UnblockableRed
                isFrenzy -> Color(0xFFFF8F9E)
                isPhase2 -> Color(0xFFE6B4B8)
                else -> Color(0xFFD6CED4)
            }
            drawDetailedKatana(
                hilt = pSwordHilt,
                tip = pSwordTip,
                thickness = tr.len(6.0f),
                edgeColor = bladeEdgeColor,
                accentGlow = if (isFrenzy) Color(0xFFFFD8DE) else SunsetGold.copy(alpha = 0.88f),
                isNodachi = true
            )
        }

        // PARRYABLE SWORD TELEGRAPH GLINT STAR
        if (boss.telegraphGlintAlpha > 0.05f) {
            val glintPos = tr.toScreen(joints.swordTip)
            drawGlintStar(
                center = glintPos,
                radius = tr.len(34f * boss.telegraphGlintAlpha + 12f),
                alpha = boss.telegraphGlintAlpha,
                color = if (isFrenzy) Color(0xFFFF3855) else ParryFlashGold
            )
        }

        // STAGGERED 3-second golden posture-break stars orbiting above Boss's slumped Kabuto!
        if (boss.action == BossAction.STAGGERED) {
            val stunCenter = Offset(pHead.x, pHead.y - tr.len(42f))
            val rx = tr.len(34f)
            val ry = tr.len(10f)
            for (s in 0 until 3) {
                val ang = worldTime * 5.2f + s * (2f * PI.toFloat() / 3f)
                val sx = stunCenter.x + cos(ang) * rx
                val sy = stunCenter.y + sin(ang) * ry
                drawGlintStar(
                    center = Offset(sx, sy),
                    radius = tr.len(10f + 2.5f * sin(worldTime * 12f + s)),
                    alpha = 0.92f,
                    color = ParryFlashGold
                )
            }
        }

        // LARGE, UNMISTAKABLE CALLIGRAPHIC PERIL KANJI (危) above Boss for Unblockable Overhead Smash!
        if (boss.dangerWarningAlpha > 0.05f && boss.action == BossAction.UNBLOCKABLE_THRUST) {
            val popBoost = 1f + 0.24f * (1f - (boss.actionTimer / 0.18f).coerceIn(0f, 1f))
            drawKanjiPerilSigil(
                center = Offset(pHead.x, pHead.y - tr.len(94f)),
                size = tr.len(68f * popBoost),
                alpha = boss.dangerWarningAlpha,
                worldTime = worldTime
            )
        }
    }

    private fun DrawScope.drawBossCuirass(
        neck: Offset,
        torsoMid: Offset,
        pelvis: Offset,
        facing: Float,
        tr: WorldTransform,
        armorBase: Color,
        armorHighlight: Color,
        lacingCrimson: Color,
        rimColor: Color
    ) {
        val dx = pelvis.x - neck.x
        val dy = pelvis.y - neck.y
        val dist = hypot(dx, dy).coerceAtLeast(1f)
        val nx = -dy / dist
        val ny = dx / dist
        val topW = tr.len(18.5f)
        val midW = tr.len(16.8f)
        val botW = tr.len(13.2f)

        val cuirassPath = Path().apply {
            moveTo(neck.x + nx * topW, neck.y + ny * topW)
            quadraticTo(torsoMid.x + nx * midW, torsoMid.y + ny * midW, pelvis.x + nx * botW, pelvis.y + ny * botW)
            lineTo(pelvis.x - nx * botW, pelvis.y - ny * botW)
            quadraticTo(torsoMid.x - nx * midW, torsoMid.y - ny * midW, neck.x - nx * topW, neck.y - ny * topW)
            close()
        }
        drawPath(
            path = cuirassPath,
            brush = Brush.linearGradient(
                colors = listOf(armorHighlight, armorBase, Color(0xFF0A050A)),
                start = Offset(neck.x + facing * topW, neck.y),
                end = Offset(pelvis.x - facing * botW, pelvis.y)
            )
        )
        drawPath(cuirassPath, color = rimColor.copy(alpha = 0.86f), style = Stroke(width = 2.2f))

        // 4 Horizontal Lamellar Armor Lames (Kozane) with Crimson Lacing (Odoshi)
        for (i in 1..4) {
            val f = i / 5f
            val cx = neck.x + dx * f
            val cy = neck.y + dy * f
            val halfW = topW * (1f - f) + botW * f
            drawLine(
                color = lacingCrimson.copy(alpha = 0.85f),
                start = Offset(cx - nx * halfW * 0.90f, cy - ny * halfW * 0.90f),
                end = Offset(cx + nx * halfW * 0.90f, cy + ny * halfW * 0.90f),
                strokeWidth = tr.len(2.4f),
                cap = StrokeCap.Round
            )
            drawLine(
                color = rimColor.copy(alpha = 0.45f),
                start = Offset(cx - nx * halfW * 0.85f, cy - ny * halfW * 0.85f - tr.len(1.6f)),
                end = Offset(cx + nx * halfW * 0.85f, cy + ny * halfW * 0.85f - tr.len(1.6f)),
                strokeWidth = tr.len(1.1f)
            )
        }

        // Golden Ronin Clan Emblem (Crescent Mon) embossed on chest
        val crestPos = Offset(torsoMid.x + facing * tr.len(4.5f), torsoMid.y - tr.len(5f))
        drawCircle(color = SunsetGold.copy(alpha = 0.88f), radius = tr.len(4.2f), center = crestPos, style = Stroke(width = tr.len(1.6f)))
        drawCircle(color = lacingCrimson, radius = tr.len(2.1f), center = crestPos)
    }

    private fun DrawScope.drawBossKusazuri(
        pelvis: Offset,
        facing: Float,
        tr: WorldTransform,
        armorBase: Color,
        armorHighlight: Color,
        lacingCrimson: Color,
        rimColor: Color
    ) {
        // 4 overlapping armored skirt panels (kusazuri)
        val panelOffsets = floatArrayOf(-17f, -6f, 6f, 17f)
        for (idx in panelOffsets.indices) {
            val cx = pelvis.x + tr.len(panelOffsets[idx])
            val sway = (idx - 1.5f) * tr.len(4.5f)
            val panelW = tr.len(8.5f)
            val panelH = tr.len(if (idx == 0 || idx == 3) 27f else 24f)
            val panelPath = Path().apply {
                moveTo(cx - panelW * 0.72f, pelvis.y - tr.len(1f))
                lineTo(cx + panelW * 0.72f, pelvis.y - tr.len(1f))
                lineTo(cx + panelW + sway * 0.35f, pelvis.y + panelH)
                lineTo(cx - panelW + sway * 0.35f, pelvis.y + panelH)
                close()
            }
            drawPath(
                path = panelPath,
                brush = Brush.verticalGradient(
                    colors = listOf(armorHighlight, armorBase),
                    startY = pelvis.y,
                    endY = pelvis.y + panelH
                )
            )
            // Horizontal lame lacing across each tasset
            for (row in 1..2) {
                val ry = pelvis.y + panelH * (row / 3f)
                drawLine(
                    color = lacingCrimson.copy(alpha = 0.82f),
                    start = Offset(cx - panelW * 0.75f + sway * 0.12f * row, ry),
                    end = Offset(cx + panelW * 0.75f + sway * 0.12f * row, ry),
                    strokeWidth = tr.len(2.0f)
                )
            }
            drawPath(panelPath, color = rimColor.copy(alpha = 0.76f), style = Stroke(width = 1.6f))
        }

        // Thick braided crimson & gold warlord waist sash (Uwa-obi)
        drawLine(
            color = lacingCrimson,
            start = Offset(pelvis.x - tr.len(20f), pelvis.y - tr.len(1f)),
            end = Offset(pelvis.x + tr.len(20f), pelvis.y - tr.len(1f)),
            strokeWidth = tr.len(6.8f),
            cap = StrokeCap.Round
        )
        drawLine(
            color = SunsetGold.copy(alpha = 0.90f),
            start = Offset(pelvis.x - tr.len(18f), pelvis.y - tr.len(1f)),
            end = Offset(pelvis.x + tr.len(18f), pelvis.y - tr.len(1f)),
            strokeWidth = tr.len(2.0f),
            cap = StrokeCap.Round
        )
        // Central gold buckle knot
        val buckle = Offset(pelvis.x + facing * tr.len(4f), pelvis.y - tr.len(1f))
        drawCircle(color = SunsetGold, radius = tr.len(4.2f), center = buckle)
        drawCircle(color = armorBase, radius = tr.len(2.0f), center = buckle)
    }

    private fun DrawScope.drawBossPauldrons(
        neckPos: Offset,
        facing: Float,
        tr: WorldTransform,
        armorBase: Color,
        armorHighlight: Color,
        lacingCrimson: Color,
        rimColor: Color
    ) {
        // 3 stacked curved lamellar O-Sode shoulder armor plates
        for (tier in 0 until 3) {
            val yOff = tier * tr.len(6.4f)
            val wExp = tier * tr.len(3.4f)
            val pauldronPath = Path().apply {
                moveTo(neckPos.x - facing * (tr.len(23f) + wExp), neckPos.y - tr.len(8f) + yOff)
                quadraticTo(
                    neckPos.x,
                    neckPos.y - tr.len(13f) + yOff,
                    neckPos.x + facing * (tr.len(19f) + wExp),
                    neckPos.y - tr.len(9f) + yOff
                )
                lineTo(neckPos.x + facing * (tr.len(24f) + wExp), neckPos.y + tr.len(1f) + yOff)
                quadraticTo(
                    neckPos.x,
                    neckPos.y - tr.len(3f) + yOff,
                    neckPos.x - facing * (tr.len(27f) + wExp),
                    neckPos.y + tr.len(2.5f) + yOff
                )
                close()
            }
            drawPath(
                path = pauldronPath,
                brush = Brush.verticalGradient(
                    colors = listOf(armorHighlight, armorBase),
                    startY = neckPos.y - tr.len(12f) + yOff,
                    endY = neckPos.y + tr.len(4f) + yOff
                )
            )
            // Crimson odoshi silk lacing along bottom of each plate
            drawLine(
                color = lacingCrimson.copy(alpha = 0.88f),
                start = Offset(neckPos.x - facing * (tr.len(24f) + wExp), neckPos.y + yOff),
                end = Offset(neckPos.x + facing * (tr.len(21f) + wExp), neckPos.y - tr.len(1f) + yOff),
                strokeWidth = tr.len(1.8f)
            )
            drawPath(pauldronPath, color = rimColor.copy(alpha = 0.84f), style = Stroke(width = 1.9f))
        }
    }

    private fun DrawScope.drawBossHelmetAndHead(
        headPos: Offset,
        neckPos: Offset,
        boss: BossState,
        tr: WorldTransform,
        armorBase: Color,
        armorHighlight: Color,
        lacingCrimson: Color,
        rimColor: Color,
        worldTime: Float
    ) {
        val facing = boss.facing
        val isPhase2 = boss.phase >= 2
        val isFrenzy = boss.action == BossAction.FRENZY_99
        val headR = tr.len(15.8f)

        // Armored collar / gorget (Nodowa)
        drawLine(color = armorBase, start = neckPos, end = headPos, strokeWidth = tr.len(11f), cap = StrokeCap.Round)

        // 3-Tiered Flared Rear Helmet Neck Guard (Shikoro)
        for (tier in 0 until 3) {
            val drop = tier * tr.len(5.5f)
            val flare = tier * tr.len(4.0f)
            val shikoro = Path().apply {
                moveTo(headPos.x - facing * headR * 0.35f, headPos.y + headR * 0.08f + drop)
                lineTo(headPos.x - facing * (tr.len(22f) + flare), headPos.y + headR * 0.52f + drop)
                lineTo(headPos.x - facing * (tr.len(19f) + flare), headPos.y + headR * 0.88f + drop)
                lineTo(headPos.x - facing * tr.len(6f), headPos.y + headR * 0.45f + drop)
                close()
            }
            drawPath(shikoro, color = if (tier % 2 == 0) armorBase else armorHighlight)
            drawPath(shikoro, color = if (tier == 2) rimColor else lacingCrimson.copy(alpha = 0.85f), style = Stroke(width = 1.6f))
        }

        // Base head + dark-iron Menpo Demon Half-Mask covering chin & cheeks
        drawCircle(color = armorBase, radius = headR, center = headPos)
        drawCircle(color = rimColor.copy(alpha = 0.72f), radius = headR, center = headPos, style = Stroke(width = 1.8f))

        val menpoPath = Path().apply {
            moveTo(headPos.x + facing * headR * 0.10f, headPos.y + headR * 0.10f)
            lineTo(headPos.x + facing * headR * 1.02f, headPos.y + headR * 0.16f)
            lineTo(headPos.x + facing * headR * 0.88f, headPos.y + headR * 0.88f)
            quadraticTo(headPos.x + facing * headR * 0.35f, headPos.y + headR * 1.12f, headPos.x - facing * headR * 0.20f, headPos.y + headR * 0.78f)
            close()
        }
        drawPath(menpoPath, color = armorHighlight)
        drawPath(menpoPath, color = rimColor.copy(alpha = 0.86f), style = Stroke(width = 1.7f))
        // Subtle fierce Menpo jaw fang/grin highlight
        drawLine(
            color = lacingCrimson.copy(alpha = 0.90f),
            start = Offset(headPos.x + facing * headR * 0.34f, headPos.y + headR * 0.56f),
            end = Offset(headPos.x + facing * headR * 0.86f, headPos.y + headR * 0.48f),
            strokeWidth = tr.len(2.2f),
            cap = StrokeCap.Round
        )

        // Wide Sculpted Kabuto War-Helmet Dome (Hachi) with Swept Visor Brim (Mabizashi)
        val helmetPath = Path().apply {
            moveTo(headPos.x - tr.len(31f), headPos.y - headR * 0.16f)
            quadraticTo(headPos.x, headPos.y - headR * 1.72f, headPos.x + tr.len(31f), headPos.y - headR * 0.16f)
            quadraticTo(headPos.x, headPos.y - headR * 0.54f, headPos.x - tr.len(31f), headPos.y - headR * 0.16f)
            close()
        }
        drawPath(
            path = helmetPath,
            brush = Brush.verticalGradient(
                colors = listOf(armorHighlight, armorBase),
                startY = headPos.y - headR * 1.6f,
                endY = headPos.y - headR * 0.15f
            )
        )
        drawPath(helmetPath, color = rimColor, style = Stroke(width = 2.6f))
        // Helmet crown gold ridge ribs
        drawLine(
            color = SunsetGold.copy(alpha = 0.72f),
            start = Offset(headPos.x, headPos.y - headR * 1.52f),
            end = Offset(headPos.x - facing * tr.len(10f), headPos.y - headR * 0.44f),
            strokeWidth = tr.len(1.6f)
        )
        drawLine(
            color = SunsetGold.copy(alpha = 0.72f),
            start = Offset(headPos.x, headPos.y - headR * 1.52f),
            end = Offset(headPos.x + facing * tr.len(12f), headPos.y - headR * 0.44f),
            strokeWidth = tr.len(1.6f)
        )

        // Sweeping Double-Curved Golden-Crimson Crescent Maedate Horns + Central Sun Crest
        val crestCenter = Offset(headPos.x + facing * tr.len(4f), headPos.y - headR * 1.06f)
        val leftHornPath = Path().apply {
            moveTo(crestCenter.x, crestCenter.y)
            quadraticTo(crestCenter.x - tr.len(15f), crestCenter.y - tr.len(5f), crestCenter.x - tr.len(22f), crestCenter.y - tr.len(27f))
        }
        val rightHornPath = Path().apply {
            moveTo(crestCenter.x, crestCenter.y)
            quadraticTo(crestCenter.x + tr.len(15f), crestCenter.y - tr.len(5f), crestCenter.x + tr.len(22f), crestCenter.y - tr.len(27f))
        }
        drawPath(leftHornPath, color = rimColor, style = Stroke(width = tr.len(4.2f), cap = StrokeCap.Round))
        drawPath(rightHornPath, color = rimColor, style = Stroke(width = tr.len(4.2f), cap = StrokeCap.Round))
        drawPath(leftHornPath, color = SunsetPaleGold.copy(alpha = 0.75f), style = Stroke(width = tr.len(1.5f), cap = StrokeCap.Round))
        drawPath(rightHornPath, color = SunsetPaleGold.copy(alpha = 0.75f), style = Stroke(width = tr.len(1.5f), cap = StrokeCap.Round))
        drawCircle(color = SunsetGold, radius = tr.len(4.6f), center = crestCenter)
        drawCircle(color = lacingCrimson, radius = tr.len(2.2f), center = crestCenter)

        // Piercing Glowing Ronin Eye (+ blazing flame wisp in Phase 2 / Frenzy 99)
        val eyeColor = when {
            isFrenzy -> Color(0xFFFF2442)
            boss.action == BossAction.ARCANE_BEAM -> ArcaneViolet
            isPhase2 -> SunsetPaleGold
            else -> SunsetEmberOrange
        }
        val eyeStart = Offset(headPos.x + facing * headR * 0.22f, headPos.y - headR * 0.04f)
        val eyeEnd = Offset(headPos.x + facing * headR * 0.86f, headPos.y - headR * 0.16f)
        drawLine(
            color = eyeColor,
            start = eyeStart,
            end = eyeEnd,
            strokeWidth = tr.len(3.8f),
            cap = StrokeCap.Round
        )
        if (isPhase2 || isFrenzy) {
            val wispLen = tr.len(if (isFrenzy) 38f else 24f)
            val flutter = sin(worldTime * 30f) * tr.len(6f)
            val wispPath = Path().apply {
                moveTo(eyeStart.x, eyeStart.y)
                quadraticTo(
                    eyeStart.x - facing * wispLen * 0.5f,
                    eyeStart.y - tr.len(8f) + flutter,
                    eyeStart.x - facing * wispLen,
                    eyeStart.y - tr.len(14f) - flutter
                )
            }
            drawPath(
                wispPath,
                color = eyeColor.copy(alpha = 0.85f),
                style = Stroke(width = tr.len(3.2f), cap = StrokeCap.Round)
            )
        }
    }

    // ------------------------------------------------------------------------
    // SHARED GARMENT, ARMOR & WEAPON PRIMITIVES
    // ------------------------------------------------------------------------

    /**
     * Draws a wide pleated samurai Hakama trouser from pelvis to mid-calf, tapering cleanly
     * into tightly bound Kyahan shin wraps with criss-cross bindings and Tabi sandal foot.
     */
    private fun DrawScope.drawHakamaLeg(
        pelvis: Offset,
        knee: Offset,
        foot: Offset,
        facing: Float,
        tr: WorldTransform,
        scale: Float,
        hakamaColor: Color,
        pleatColor: Color,
        wrapColor: Color,
        laceColor: Color,
        rimColor: Color,
        isFront: Boolean
    ) {
        val midCalf = Offset(knee.x + (foot.x - knee.x) * 0.34f, knee.y + (foot.y - knee.y) * 0.34f)

        // Wide flared Hakama trouser drape over thigh & knee
        drawGarmentSegment(
            a = pelvis,
            b = knee,
            rA = tr.len(11.5f * scale),
            rB = tr.len(12.2f * scale),
            fillColor = hakamaColor,
            highlightColor = pleatColor,
            rimColor = rimColor,
            bulge = 1.18f
        )
        drawGarmentSegment(
            a = knee,
            b = midCalf,
            rA = tr.len(12.0f * scale),
            rB = tr.len(7.2f * scale),
            fillColor = hakamaColor,
            highlightColor = pleatColor,
            rimColor = rimColor,
            bulge = 1.08f
        )
        // Sharp vertical hakama pleat crease line
        if (isFront) {
            drawLine(
                color = pleatColor.copy(alpha = 0.85f),
                start = Offset(pelvis.x + facing * tr.len(2f), pelvis.y + tr.len(4f)),
                end = Offset(knee.x + facing * tr.len(2f), knee.y + tr.len(2f)),
                strokeWidth = tr.len(1.8f),
                cap = StrokeCap.Round
            )
        }

        // Tightly bound Kyahan shin wraps (mid-calf to ankle)
        drawTaperedLimb(midCalf, foot, tr.len(6.0f * scale), tr.len(4.0f * scale), wrapColor, rimColor, curveBulge = 1.06f)

        // Criss-cross shin wrap lacing bands
        val sdx = foot.x - midCalf.x
        val sdy = foot.y - midCalf.y
        val slen = hypot(sdx, sdy).coerceAtLeast(1f)
        val snx = -sdy / slen
        val sny = sdx / slen
        for (band in 1..3) {
            val bf = band / 4f
            val bx = midCalf.x + sdx * bf
            val by = midCalf.y + sdy * bf
            val bw = tr.len((5.6f - band * 0.5f) * scale)
            drawLine(
                color = laceColor.copy(alpha = if (isFront) 0.90f else 0.50f),
                start = Offset(bx - snx * bw, by - sny * bw),
                end = Offset(bx + snx * bw, by + sny * bw),
                strokeWidth = tr.len(1.8f * scale),
                cap = StrokeCap.Round
            )
        }

        // Shaped Tabi & Waraji sandal foot
        drawFootSilhouette(foot, facing, tr, scale, wrapColor, SunsetGold.copy(alpha = if (isFront) 0.78f else 0.35f))
    }

    /**
     * Draws a Samurai arm with wide draped Kimono sleeve on upper arm + metallic Kote bracer on forearm.
     */
    private fun DrawScope.drawSamuraiArm(
        shoulder: Offset,
        elbow: Offset,
        hand: Offset,
        tr: WorldTransform,
        scale: Float,
        sleeveColor: Color,
        bracerColor: Color,
        trimColor: Color,
        rimColor: Color,
        sleeveFlare: Float
    ) {
        // Upper kimono sleeve (wider tapered drape)
        drawTaperedLimb(
            shoulder,
            elbow,
            tr.len(7.6f * scale),
            tr.len(7.2f * scale * sleeveFlare * 0.85f),
            sleeveColor,
            rimColor,
            curveBulge = 1.22f
        )
        // Forearm wrapped bracer (Kote)
        drawTaperedLimb(
            elbow,
            hand,
            tr.len(5.8f * scale),
            tr.len(4.0f * scale),
            bracerColor,
            rimColor,
            curveBulge = 1.12f
        )
        // Decorative cuff band at elbow & wrist
        val adx = hand.x - elbow.x
        val ady = hand.y - elbow.y
        val alen = hypot(adx, ady).coerceAtLeast(1f)
        val anx = -ady / alen
        val any = adx / alen
        val wrist = Offset(elbow.x + adx * 0.80f, elbow.y + ady * 0.80f)
        drawLine(
            color = trimColor,
            start = Offset(wrist.x - anx * tr.len(4.5f * scale), wrist.y - any * tr.len(4.5f * scale)),
            end = Offset(wrist.x + anx * tr.len(4.5f * scale), wrist.y + any * tr.len(4.5f * scale)),
            strokeWidth = tr.len(2.4f * scale),
            cap = StrokeCap.Round
        )
        drawCircle(color = Color(0xFF1A1E2B), radius = tr.len(4.2f * scale), center = hand)
    }

    /**
     * Boss heavy armored leg: wide billowing Hakama thigh + Suneate plated shin armor + Knee guard (Tateage).
     */
    private fun DrawScope.drawArmoredBossLeg(
        pelvis: Offset,
        knee: Offset,
        foot: Offset,
        facing: Float,
        tr: WorldTransform,
        hakamaColor: Color,
        armorColor: Color,
        lacingColor: Color,
        rimColor: Color,
        isFront: Boolean
    ) {
        val scale = 1.24f
        // Heavy pleated warlord hakama thigh
        drawGarmentSegment(
            a = pelvis,
            b = knee,
            rA = tr.len(12.2f * scale),
            rB = tr.len(11.6f * scale),
            fillColor = hakamaColor,
            highlightColor = Color(0xFF2D1924),
            rimColor = rimColor,
            bulge = 1.18f
        )
        // Armored Suneate shin guard
        drawTaperedLimb(knee, foot, tr.len(7.6f * scale), tr.len(4.8f * scale), armorColor, rimColor, curveBulge = 1.18f)

        // Knee armor plate (Tateage)
        val kneePlate = Path().apply {
            moveTo(knee.x, knee.y - tr.len(9f))
            lineTo(knee.x + facing * tr.len(10f), knee.y)
            lineTo(knee.x + facing * tr.len(4f), knee.y + tr.len(10f))
            lineTo(knee.x - facing * tr.len(7f), knee.y + tr.len(5f))
            close()
        }
        drawPath(kneePlate, color = armorColor)
        drawPath(kneePlate, color = rimColor, style = Stroke(width = 1.8f))

        // Gold/crimson vertical splint stripe along armored greave
        if (isFront) {
            drawLine(
                color = lacingColor.copy(alpha = 0.85f),
                start = Offset(knee.x + facing * tr.len(2f), knee.y + tr.len(6f)),
                end = Offset(foot.x + facing * tr.len(2f), foot.y - tr.len(5f)),
                strokeWidth = tr.len(2.4f),
                cap = StrokeCap.Round
            )
        }

        // Armored war boot/tabi
        drawFootSilhouette(foot, facing, tr, scale, armorColor, rimColor)
    }

    /**
     * Boss heavy armored arm: plated upper sleeve, spiked elbow cop, and iron Kote vambrace.
     */
    private fun DrawScope.drawArmoredBossArm(
        shoulder: Offset,
        elbow: Offset,
        hand: Offset,
        tr: WorldTransform,
        armorColor: Color,
        highlightColor: Color,
        lacingColor: Color,
        rimColor: Color
    ) {
        val scale = 1.24f
        drawTaperedLimb(shoulder, elbow, tr.len(7.8f * scale), tr.len(6.0f * scale), armorColor, rimColor, curveBulge = 1.14f)
        drawTaperedLimb(elbow, hand, tr.len(6.4f * scale), tr.len(4.4f * scale), highlightColor, rimColor, curveBulge = 1.16f)

        // Spiked elbow guard cop
        drawCircle(color = armorColor, radius = tr.len(6.2f), center = elbow)
        drawCircle(color = rimColor, radius = tr.len(6.2f), center = elbow, style = Stroke(width = 1.7f))

        // Crimson lacing cuff & iron gauntlet
        val adx = hand.x - elbow.x
        val ady = hand.y - elbow.y
        val alen = hypot(adx, ady).coerceAtLeast(1f)
        val anx = -ady / alen
        val any = adx / alen
        val cuff = Offset(elbow.x + adx * 0.65f, elbow.y + ady * 0.65f)
        drawLine(
            color = lacingColor,
            start = Offset(cuff.x - anx * tr.len(5.8f), cuff.y - any * tr.len(5.8f)),
            end = Offset(cuff.x + anx * tr.len(5.8f), cuff.y + any * tr.len(5.8f)),
            strokeWidth = tr.len(2.8f),
            cap = StrokeCap.Round
        )
        drawCircle(color = armorColor, radius = tr.len(5.2f), center = hand)
        drawCircle(color = rimColor.copy(alpha = 0.8f), radius = tr.len(5.2f), center = hand, style = Stroke(width = 1.4f))
    }

    internal fun DrawScope.drawFootSilhouette(
        foot: Offset,
        facing: Float,
        tr: WorldTransform,
        scale: Float,
        fillColor: Color,
        trimColor: Color
    ) {
        val toe = Offset(foot.x + facing * tr.len(11.5f * scale), foot.y + tr.len(1.5f))
        val heel = Offset(foot.x - facing * tr.len(4.5f * scale), foot.y + tr.len(1.5f))
        drawLine(color = fillColor, start = heel, end = toe, strokeWidth = tr.len(5.2f * scale), cap = StrokeCap.Round)
        drawLine(color = trimColor, start = heel, end = toe, strokeWidth = tr.len(1.6f * scale), cap = StrokeCap.Round)
    }

    internal fun DrawScope.drawGarmentSegment(
        a: Offset,
        b: Offset,
        rA: Float,
        rB: Float,
        fillColor: Color,
        highlightColor: Color,
        rimColor: Color,
        bulge: Float
    ) {
        val dx = b.x - a.x
        val dy = b.y - a.y
        val dist = hypot(dx, dy).coerceAtLeast(0.001f)
        val nx = -dy / dist
        val ny = dx / dist
        val midX = (a.x + b.x) * 0.5f
        val midY = (a.y + b.y) * 0.5f
        val rMid = (rA * 0.52f + rB * 0.48f) * bulge

        val path = Path().apply {
            moveTo(a.x + nx * rA, a.y + ny * rA)
            quadraticTo(midX + nx * rMid, midY + ny * rMid, b.x + nx * rB, b.y + ny * rB)
            lineTo(b.x - nx * rB, b.y - ny * rB)
            quadraticTo(midX - nx * rMid, midY - ny * rMid, a.x - nx * rA, a.y - ny * rA)
            close()
        }
        drawPath(
            path = path,
            brush = Brush.linearGradient(
                colors = listOf(highlightColor, fillColor),
                start = Offset(a.x + nx * rA, a.y + ny * rA),
                end = Offset(b.x - nx * rB, b.y - ny * rB)
            )
        )
        if (rimColor != Color.Transparent) {
            val rimPath = Path().apply {
                moveTo(a.x + nx * rA, a.y + ny * rA)
                quadraticTo(midX + nx * rMid, midY + ny * rMid, b.x + nx * rB, b.y + ny * rB)
            }
            drawPath(rimPath, color = rimColor, style = Stroke(width = 1.9f, cap = StrokeCap.Round))
        }
    }

    internal fun DrawScope.drawGhostSilhouette(
        joints: SkeletonJoints,
        tr: WorldTransform,
        color: Color,
        scale: Float
    ) {
        val pPelvis = tr.toScreen(joints.pelvis)
        val pNeck = tr.toScreen(joints.neck)
        val pHead = tr.toScreen(joints.head)
        drawTaperedLimb(pNeck, pPelvis, tr.len(13f * scale), tr.len(8.5f * scale), color, Color.Transparent)
        drawTaperedLimb(pPelvis, tr.toScreen(joints.frontKnee), tr.len(10f * scale), tr.len(8f * scale), color, Color.Transparent)
        drawTaperedLimb(tr.toScreen(joints.frontKnee), tr.toScreen(joints.frontFoot), tr.len(7f * scale), tr.len(4f * scale), color, Color.Transparent)
        drawTaperedLimb(pPelvis, tr.toScreen(joints.backKnee), tr.len(9f * scale), tr.len(7f * scale), color, Color.Transparent)
        drawTaperedLimb(tr.toScreen(joints.backKnee), tr.toScreen(joints.backFoot), tr.len(6.5f * scale), tr.len(3.8f * scale), color, Color.Transparent)
        drawTaperedLimb(pNeck, tr.toScreen(joints.frontElbow), tr.len(7.5f * scale), tr.len(6f * scale), color, Color.Transparent)
        drawTaperedLimb(tr.toScreen(joints.frontElbow), tr.toScreen(joints.frontHand), tr.len(5.6f * scale), tr.len(3.8f * scale), color, Color.Transparent)
        drawCircle(color = color, radius = tr.len(13.2f * scale), center = pHead)
    }

    internal fun DrawScope.drawTaperedLimb(
        a: Offset,
        b: Offset,
        rA: Float,
        rB: Float,
        fillColor: Color,
        rimColor: Color,
        curveBulge: Float = 1.10f
    ) {
        val dx = b.x - a.x
        val dy = b.y - a.y
        val dist = hypot(dx, dy).coerceAtLeast(0.001f)
        val nx = -dy / dist
        val ny = dx / dist
        val midX = (a.x + b.x) * 0.5f
        val midY = (a.y + b.y) * 0.5f
        val rMid = (rA * 0.56f + rB * 0.44f) * curveBulge

        val path = Path().apply {
            moveTo(a.x + nx * rA, a.y + ny * rA)
            quadraticTo(midX + nx * rMid, midY + ny * rMid, b.x + nx * rB, b.y + ny * rB)
            lineTo(b.x - nx * rB, b.y - ny * rB)
            quadraticTo(midX - nx * rMid, midY - ny * rMid, a.x - nx * rA, a.y - ny * rA)
            close()
        }
        drawPath(path, color = fillColor)
        drawCircle(color = fillColor, radius = rA, center = a)
        drawCircle(color = fillColor, radius = rB, center = b)

        if (rimColor != Color.Transparent) {
            val rimPath = Path().apply {
                moveTo(a.x + nx * rA, a.y + ny * rA)
                quadraticTo(midX + nx * rMid, midY + ny * rMid, b.x + nx * rB, b.y + ny * rB)
            }
            drawPath(
                path = rimPath,
                color = rimColor,
                style = Stroke(width = 1.9f, cap = StrokeCap.Round)
            )
        }
    }

    /**
     * Mastercrafted Katana / Nodachi with diamond tsuka-ito grip wrap, ornate tsuba guard,
     * brass habaki collar, fuller/hamon temper line, and curved steel sheen.
     */
    internal fun DrawScope.drawDetailedKatana(
        hilt: Offset,
        tip: Offset,
        thickness: Float,
        edgeColor: Color,
        accentGlow: Color,
        isNodachi: Boolean
    ) {
        val dx = tip.x - hilt.x
        val dy = tip.y - hilt.y
        val dist = hypot(dx, dy).coerceAtLeast(0.001f)
        val ux = dx / dist
        val uy = dy / dist
        val nx = -uy
        val ny = ux

        val handleLen = thickness * (if (isNodachi) 5.2f else 4.2f)
        val pommel = Offset(hilt.x - ux * handleLen, hilt.y - uy * handleLen)

        // Tsuka wrapped handle
        drawLine(color = Color(0xFF13151E), start = pommel, end = hilt, strokeWidth = thickness * 1.24f, cap = StrokeCap.Round)
        val wrapDots = if (isNodachi) 5 else 4
        for (i in 1..wrapDots) {
            val f = i.toFloat() / (wrapDots + 1)
            val wx = hilt.x - ux * handleLen * f
            val wy = hilt.y - uy * handleLen * f
            drawCircle(color = SunsetCrimson.copy(alpha = 0.90f), radius = thickness * 0.30f, center = Offset(wx, wy))
        }
        // Gold kashira pommel cap
        drawCircle(color = accentGlow, radius = thickness * 0.56f, center = pommel)

        // Nodachi hanging crimson pommel tassel
        if (isNodachi) {
            drawLine(
                color = SunsetCrimson,
                start = pommel,
                end = Offset(pommel.x - ux * thickness * 1.8f, pommel.y + thickness * 2.2f),
                strokeWidth = thickness * 0.42f,
                cap = StrokeCap.Round
            )
        }

        // Brass habaki blade collar just above tsuba
        val habakiEnd = Offset(hilt.x + ux * thickness * 1.5f, hilt.y + uy * thickness * 1.5f)
        drawLine(color = SunsetGold, start = hilt, end = habakiEnd, strokeWidth = thickness * 1.10f, cap = StrokeCap.Butt)

        // Ornate Tsuba handguard
        val guardHalf = thickness * (if (isNodachi) 2.5f else 2.1f)
        drawLine(
            color = Color(0xFF1A141E),
            start = Offset(hilt.x + nx * guardHalf, hilt.y + ny * guardHalf),
            end = Offset(hilt.x - nx * guardHalf, hilt.y - ny * guardHalf),
            strokeWidth = thickness * 1.05f,
            cap = StrokeCap.Round
        )
        drawLine(
            color = accentGlow,
            start = Offset(hilt.x + nx * guardHalf * 0.92f, hilt.y + ny * guardHalf * 0.92f),
            end = Offset(hilt.x - nx * guardHalf * 0.92f, hilt.y - ny * guardHalf * 0.92f),
            strokeWidth = thickness * 0.58f,
            cap = StrokeCap.Round
        )

        // Curved sori blade silhouette with forged steel sheen
        val curveAmt = dist * (if (isNodachi) 0.048f else 0.040f)
        val mid = Offset((hilt.x + tip.x) * 0.5f + nx * curveAmt, (hilt.y + tip.y) * 0.5f + ny * curveAmt)
        val bladePath = Path().apply {
            moveTo(hilt.x + nx * thickness * 0.60f, hilt.y + ny * thickness * 0.60f)
            quadraticTo(mid.x + nx * thickness * 0.54f, mid.y + ny * thickness * 0.54f, tip.x, tip.y)
            quadraticTo(mid.x - nx * thickness * 0.38f, mid.y - ny * thickness * 0.38f, hilt.x - nx * thickness * 0.60f, hilt.y - ny * thickness * 0.60f)
            close()
        }
        drawPath(
            path = bladePath,
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFF1B1E2B), Color(0xFF4F5970), Color(0xFF232735)),
                start = hilt,
                end = tip
            )
        )

        // Subtle forged bo-hi / hamon fuller line running down blade center
        val fullerPath = Path().apply {
            moveTo(habakiEnd.x + nx * thickness * 0.14f, habakiEnd.y + ny * thickness * 0.14f)
            quadraticTo(mid.x + nx * thickness * 0.12f, mid.y + ny * thickness * 0.12f, tip.x - ux * dist * 0.12f, tip.y - uy * dist * 0.12f)
        }
        drawPath(fullerPath, color = Color.White.copy(alpha = 0.28f), style = Stroke(width = max(1.0f, thickness * 0.18f)))

        // Sharp gleaming cutting edge
        val edgePath = Path().apply {
            moveTo(hilt.x + nx * thickness * 0.60f, hilt.y + ny * thickness * 0.60f)
            quadraticTo(mid.x + nx * thickness * 0.54f, mid.y + ny * thickness * 0.54f, tip.x, tip.y)
        }
        drawPath(edgePath, color = edgeColor, style = Stroke(width = max(2.2f, thickness * 0.46f), cap = StrokeCap.Round))
    }

    // Reusable scratch buffers & Skia Paths so drawFlowingRibbon runs with ZERO per-frame allocations!
    private val ribbonFillPath = Path()
    private val ribbonEdgePath = Path()
    private val ribbonEdgeStroke = Stroke(width = 2.0f)
    private var ribbonPtX = FloatArray(16)
    private var ribbonPtY = FloatArray(16)
    private var ribbonTopX = FloatArray(16)
    private var ribbonTopY = FloatArray(16)
    private var ribbonBotX = FloatArray(16)
    private var ribbonBotY = FloatArray(16)

    internal fun DrawScope.drawFlowingRibbon(
        nodes: List<ScarfNode>,
        tr: WorldTransform,
        baseWidth: Float,
        fillColor: Color,
        highlightColor: Color
    ) {
        val count = nodes.size
        if (count < 2) return
        if (ribbonPtX.size < count) {
            ribbonPtX = FloatArray(count)
            ribbonPtY = FloatArray(count)
            ribbonTopX = FloatArray(count)
            ribbonTopY = FloatArray(count)
            ribbonBotX = FloatArray(count)
            ribbonBotY = FloatArray(count)
        }

        for (i in 0 until count) {
            val pt = tr.toScreen(nodes[i].x, nodes[i].y)
            ribbonPtX[i] = pt.x
            ribbonPtY[i] = pt.y
        }

        val lastIdx = count - 1
        for (i in 0 until count) {
            val prevIdx = if (i > 0) i - 1 else 0
            val nextIdx = if (i < lastIdx) i + 1 else lastIdx
            val dx = ribbonPtX[nextIdx] - ribbonPtX[prevIdx]
            val dy = ribbonPtY[nextIdx] - ribbonPtY[prevIdx]
            val len = hypot(dx, dy).coerceAtLeast(0.001f)
            val nx = -dy / len
            val ny = dx / len
            val halfW = baseWidth * (1f - i.toFloat() / (count + 1) * 0.72f) * 0.5f
            val px = ribbonPtX[i]
            val py = ribbonPtY[i]
            ribbonTopX[i] = px + nx * halfW
            ribbonTopY[i] = py + ny * halfW
            ribbonBotX[i] = px - nx * halfW
            ribbonBotY[i] = py - ny * halfW
        }

        ribbonFillPath.rewind()
        ribbonFillPath.moveTo(ribbonTopX[0], ribbonTopY[0])
        for (i in 1 until count) ribbonFillPath.lineTo(ribbonTopX[i], ribbonTopY[i])
        for (i in lastIdx downTo 0) ribbonFillPath.lineTo(ribbonBotX[i], ribbonBotY[i])
        ribbonFillPath.close()
        drawPath(ribbonFillPath, color = fillColor)

        ribbonEdgePath.rewind()
        ribbonEdgePath.moveTo(ribbonTopX[0], ribbonTopY[0])
        for (i in 1 until count) ribbonEdgePath.lineTo(ribbonTopX[i], ribbonTopY[i])
        drawPath(ribbonEdgePath, color = highlightColor, style = ribbonEdgeStroke)
    }

    internal fun DrawScope.drawGlintStar(center: Offset, radius: Float, alpha: Float, color: Color) {
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color.White.copy(alpha = alpha), color.copy(alpha = alpha * 0.7f), Color.Transparent),
                center = center,
                radius = radius
            ),
            radius = radius,
            center = center
        )
        val longArm = radius * 1.35f
        val shortArm = radius * 0.75f
        drawLine(Color.White.copy(alpha = alpha), Offset(center.x - longArm, center.y), Offset(center.x + longArm, center.y), strokeWidth = 4f, cap = StrokeCap.Round)
        drawLine(Color.White.copy(alpha = alpha), Offset(center.x, center.y - longArm), Offset(center.x, center.y + longArm), strokeWidth = 4f, cap = StrokeCap.Round)
        drawLine(color.copy(alpha = alpha * 0.85f), Offset(center.x - shortArm, center.y - shortArm), Offset(center.x + shortArm, center.y + shortArm), strokeWidth = 2.5f)
        drawLine(color.copy(alpha = alpha * 0.85f), Offset(center.x + shortArm, center.y - shortArm), Offset(center.x - shortArm, center.y + shortArm), strokeWidth = 2.5f)
    }

    /**
     * Draws a bold, ominous Sekiro-inspired Japanese Peril Kanji「危」(Mortal Danger)
     * using calligraphic brush strokes above the Boss's head, paired with minimal
     * left/right dodge chevrons so the player instantly reads "Swipe Left/Right!".
     */
    internal fun DrawScope.drawKanjiPerilSigil(
        center: Offset,
        size: Float,
        alpha: Float,
        worldTime: Float
    ) {
        val a = alpha.coerceIn(0f, 1f)
        val shiverX = sin(worldTime * 48f) * size * 0.028f * a
        val shiverY = cos(worldTime * 62f) * size * 0.020f * a
        val cx = center.x + shiverX
        val cy = center.y + shiverY
        val half = size * 0.5f

        // 1. Deep dark ink-and-crimson splash halo so the giant Kanji pops unmistakably against bright sky
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFF0E0003).copy(alpha = 0.94f * a),
                    Color(0xFF3A0009).copy(alpha = 0.80f * a),
                    Color(0xFFD60622).copy(alpha = 0.36f * a),
                    Color.Transparent
                ),
                center = Offset(cx, cy),
                radius = size * 1.15f
            ),
            radius = size * 1.15f,
            center = Offset(cx, cy)
        )

        // Double pulsing crimson peril aura rings
        val ringPulse = 1f + 0.09f * sin(worldTime * 24f)
        drawCircle(
            color = Color(0xFFFF1232).copy(alpha = 0.72f * a),
            radius = size * 0.78f * ringPulse,
            center = Offset(cx, cy),
            style = Stroke(width = max(2.4f, size * 0.048f))
        )
        drawCircle(
            color = Color(0xFFFFB2BE).copy(alpha = 0.42f * a),
            radius = size * 0.90f * (1f + 0.06f * cos(worldTime * 18f)),
            center = Offset(cx, cy),
            style = Stroke(width = max(1.4f, size * 0.022f))
        )

        // Helper mapping normalized [-1, 1] Kanji box coords into screen space
        fun pt(nx: Float, ny: Float): Offset = Offset(cx + nx * half, cy + ny * half)

        // Calligraphic 6-stroke Kanji「危」constructed cleanly with expressive brush curves
        val kanjiPath = Path().apply {
            // Stroke 1: Top-left slanted brush flick (ノ)
            moveTo(pt(-0.08f, -0.94f).x, pt(-0.08f, -0.94f).y)
            quadraticTo(pt(-0.26f, -0.62f).x, pt(-0.26f, -0.62f).y, pt(-0.62f, -0.34f).x, pt(-0.34f, -0.34f).y)

            // Stroke 2: Top horizontal bar sweeping right + sharp inward brush hook (乛)
            moveTo(pt(-0.18f, -0.76f).x, pt(-0.18f, -0.76f).y)
            lineTo(pt(0.42f, -0.78f).x, pt(0.42f, -0.78f).y)
            quadraticTo(pt(0.32f, -0.58f).x, pt(0.32f, -0.58f).y, pt(0.10f, -0.40f).x, pt(0.10f, -0.40f).y)

            // Stroke 3: Cliff roof horizontal bar + long sweeping left tail (厂)
            moveTo(pt(-0.52f, -0.34f).x, pt(-0.52f, -0.34f).y)
            lineTo(pt(0.76f, -0.38f).x, pt(0.76f, -0.38f).y)
            moveTo(pt(-0.48f, -0.34f).x, pt(-0.48f, -0.34f).y)
            quadraticTo(pt(-0.52f, 0.34f).x, pt(-0.52f, 0.34f).y, pt(-0.84f, 0.90f).x, pt(-0.84f, 0.90f).y)

            // Stroke 4: Inner enclosure roof + descending right leg with hook (㔾 upper-right)
            moveTo(pt(-0.18f, -0.02f).x, pt(-0.18f, -0.02f).y)
            lineTo(pt(0.56f, -0.06f).x, pt(0.56f, -0.06f).y)
            quadraticTo(pt(0.54f, 0.24f).x, pt(0.54f, 0.24f).y, pt(0.44f, 0.44f).x, pt(0.44f, 0.44f).y)
            lineTo(pt(0.24f, 0.34f).x, pt(0.24f, 0.34f).y)

            // Stroke 5: Inner left spine sweeping cleanly across base and flicking up (乚)
            moveTo(pt(-0.16f, -0.02f).x, pt(-0.16f, -0.02f).y)
            lineTo(pt(-0.16f, 0.66f).x, pt(-0.16f, 0.66f).y)
            quadraticTo(pt(-0.16f, 0.88f).x, pt(-0.16f, 0.88f).y, pt(0.12f, 0.88f).x, pt(0.12f, 0.88f).y)
            lineTo(pt(0.68f, 0.86f).x, pt(0.68f, 0.86f).y)
            quadraticTo(pt(0.84f, 0.84f).x, pt(0.84f, 0.84f).y, pt(0.84f, 0.56f).x, pt(0.84f, 0.56f).y)
        }

        // Layer A: Thick jet-black shadow silhouette for razor contrast
        drawPath(
            path = kanjiPath,
            color = Color(0xFF0A0002).copy(alpha = 0.98f * a),
            style = Stroke(width = size * 0.24f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        // Layer B: Vivid blazing crimson calligraphy body
        drawPath(
            path = kanjiPath,
            color = Color(0xFFFF0E2C).copy(alpha = a),
            style = Stroke(width = size * 0.165f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        // Layer C: Bright incandescent white-pink calligraphy core
        drawPath(
            path = kanjiPath,
            color = Color(0xFFFFF0F3).copy(alpha = 0.96f * a),
            style = Stroke(width = size * 0.068f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        // Bold Left / Right swipe-dodge chevrons beneath the Kanji (←   →)
        val chevY = cy + half * 1.34f
        val chevSpread = half * (0.76f + 0.16f * sin(worldTime * 18f))
        val chevSize = size * 0.165f
        val leftChev = Path().apply {
            moveTo(cx - chevSpread + chevSize, chevY - chevSize * 0.72f)
            lineTo(cx - chevSpread, chevY)
            lineTo(cx - chevSpread + chevSize, chevY + chevSize * 0.72f)
        }
        val rightChev = Path().apply {
            moveTo(cx + chevSpread - chevSize, chevY - chevSize * 0.72f)
            lineTo(cx + chevSpread, chevY)
            lineTo(cx + chevSpread - chevSize, chevY + chevSize * 0.72f)
        }
        drawPath(leftChev, color = Color(0xFF0A0002).copy(alpha = 0.92f * a), style = Stroke(width = size * 0.115f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(rightChev, color = Color(0xFF0A0002).copy(alpha = 0.92f * a), style = Stroke(width = size * 0.115f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(leftChev, color = SunsetPaleGold.copy(alpha = a), style = Stroke(width = size * 0.062f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(rightChev, color = SunsetPaleGold.copy(alpha = a), style = Stroke(width = size * 0.062f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}
