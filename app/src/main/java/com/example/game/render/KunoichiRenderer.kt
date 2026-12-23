package com.example.game.render

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import com.example.game.model.*
import com.example.ui.theme.*
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

/**
 * Renders Boss 2 — Beyaz Gölge Yukina (agile white-clad kunoichi with signature flowing
 * crimson waist sash), her Phase 2 flanking Twin Shadow Clone, and her Phase 3 100-Clone
 * Zoomed-Out Flying Kick Storm with crisp trajectory telegraphs and aerial dive silhouettes.
 */
internal object KunoichiRenderer {

    private val WhiteSilkBright = Color(0xFFFAFBFD)
    private val WhiteSilkMid = Color(0xFFE6EBF3)
    private val WhiteSilkShade = Color(0xFFB8C2D4)
    private val WhiteSilkRim = Color(0xFFFFFFFF)
    private val DarkWrapSlate = Color(0xFF1A1E2A)
    private val DarkWrapEdge = Color(0xFF3E465C)
    private val SkinPorcelain = Color(0xFFF6DFD4)
    private val HairObsidian = Color(0xFF10131C)
    private val HairSheen = Color(0xFF35405B)
    private val ObiCrimson = Color(0xFFD91130)
    private val ObiCrimsonBright = Color(0xFFFF3854)
    private val ObiCrimsonDeep = Color(0xFF8A0519)

    fun DrawScope.drawKunoichiBoss(
        boss: BossState,
        joints: SkeletonJoints,
        tr: WorldTransform,
        worldTime: Float
    ) {
        // During the 100-clone storm once Yukina leaps high off-screen, only the clones & telegraphs draw
        if (boss.action == BossAction.CLONE_STORM_100 && boss.y > 420f) return

        val hurtFlash = boss.hurtFlashTimer > 0f
        val phase2Or3 = boss.phase >= 2
        val scale = 1.02f

        val pPelvis = tr.toScreen(joints.pelvis)
        val pNeck = tr.toScreen(joints.neck)
        val pHead = tr.toScreen(joints.head)

        // Phase 2/3 ethereal pearlescent-crimson shinobi aura
        if (phase2Or3) {
            val pulse = 0.72f + 0.28f * sin(worldTime * 11f)
            val auraCenter = Offset((pPelvis.x + pNeck.x) * 0.5f, (pPelvis.y + pNeck.y) * 0.5f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        ObiCrimsonBright.copy(alpha = 0.30f * pulse),
                        Color(0xFFFFFFFF).copy(alpha = 0.16f * pulse),
                        Color.Transparent
                    ),
                    center = auraCenter,
                    radius = tr.len(112f)
                ),
                radius = tr.len(112f),
                center = auraCenter
            )
        }

        // Flowing crimson waist obi ribbon behind her (uses boss.cloak nodes anchored near waist/pelvis)
        with(CharacterRenderer) {
            val waistNodes = boss.cloak.mapIndexed { idx, node ->
                if (idx == 0) ScarfNode(joints.pelvis.x - boss.facing * 6f, joints.pelvis.y + 4f)
                else ScarfNode(node.x, (node.y - 44f).coerceAtLeast(18f))
            }
            drawFlowingRibbon(
                nodes = waistNodes,
                tr = tr,
                baseWidth = tr.len(14f),
                fillColor = if (hurtFlash) Color(0xFFFF8A9B) else ObiCrimson,
                highlightColor = ObiCrimsonBright
            )
        }

        drawKunoichiBody(
            joints = joints,
            facing = boss.facing,
            tr = tr,
            worldTime = worldTime,
            scale = scale,
            hurtFlash = hurtFlash,
            alpha = 1f,
            isClone = false,
            swordEdgeColor = when {
                boss.action == BossAction.UNBLOCKABLE_THRUST -> UnblockableRed
                phase2Or3 -> Color(0xFFFFE5EC)
                else -> Color(0xFFF2F7FF)
            },
            swordAccentGlow = if (phase2Or3) ObiCrimsonBright else Color(0xFF9AC2FF)
        )

        // Blade-tip parry telegraph glint star
        if (boss.telegraphGlintAlpha > 0.05f) {
            val tip = tr.toScreen(joints.swordTip)
            with(CharacterRenderer) {
                drawGlintStar(
                    center = tip,
                    radius = tr.len(26f),
                    alpha = boss.telegraphGlintAlpha,
                    color = if (phase2Or3) ObiCrimsonBright else SunsetGold
                )
            }
        }

        // Unblockable overhead cleave Sekiro-style「危」Kanji sigil
        if (boss.dangerWarningAlpha > 0.05f) {
            val warnPos = Offset(pHead.x, pHead.y - tr.len(84f))
            with(CharacterRenderer) {
                drawKanjiPerilSigil(
                    center = warnPos,
                    size = tr.len(80f),
                    alpha = boss.dangerWarningAlpha,
                    worldTime = worldTime
                )
            }
        }

        // Staggered orbiting stun stars & visible stagger pulse (especially dramatic for the 10s punish window!)
        if (boss.action == BossAction.STAGGERED) {
            val haloY = pHead.y - tr.len(34f)
            val isLongStagger = boss.actionDuration >= 8f
            val starCount = if (isLongStagger) 4 else 3
            for (i in 0 until starCount) {
                val angle = worldTime * 5.8f + i * (PI.toFloat() * 2f / starCount)
                val sx = pHead.x + cos(angle) * tr.len(28f)
                val sy = haloY + sin(angle) * tr.len(9f)
                drawCircle(
                    color = if (isLongStagger) ObiCrimsonBright else SunsetGold,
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
    }

    /**
     * Renders Yukina's Phase 2 Flanking Shadow Clone (same white kunoichi + crimson waist sash,
     * distinguished by a crisp silver-white & crimson mist rim so left/right threats read instantly).
     */
    fun DrawScope.drawTwinClone(
        clone: TwinCloneState,
        joints: SkeletonJoints,
        tr: WorldTransform,
        worldTime: Float
    ) {
        if (!clone.active) return

        val pPelvis = tr.toScreen(joints.pelvis)
        val pNeck = tr.toScreen(joints.neck)
        val center = Offset((pPelvis.x + pNeck.x) * 0.5f, (pPelvis.y + pNeck.y) * 0.5f)
        val pulse = 0.78f + 0.22f * sin(worldTime * 14f)

        // Crisp pearlescent clone mist silhouette behind the twin
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFFEAF3FF).copy(alpha = 0.28f * pulse),
                    ObiCrimsonBright.copy(alpha = 0.20f * pulse),
                    Color.Transparent
                ),
                center = center,
                radius = tr.len(98f)
            ),
            radius = tr.len(98f),
            center = center
        )

        // Flowing crimson waist sash on the twin clone
        with(CharacterRenderer) {
            drawFlowingRibbon(
                nodes = clone.sash,
                tr = tr,
                baseWidth = tr.len(13f),
                fillColor = ObiCrimson.copy(alpha = 0.92f),
                highlightColor = ObiCrimsonBright
            )
        }

        drawKunoichiBody(
            joints = joints,
            facing = clone.facing,
            tr = tr,
            worldTime = worldTime,
            scale = 1.00f,
            hurtFlash = clone.hurtFlashTimer > 0f,
            alpha = 0.94f,
            isClone = true,
            swordEdgeColor = Color(0xFFFFD8E2),
            swordAccentGlow = ObiCrimsonBright
        )

        // Blade-tip telegraph glint star on the Twin Clone so player can read overlapping L/R parries
        if (clone.telegraphGlintAlpha > 0.05f) {
            val tip = tr.toScreen(joints.swordTip)
            with(CharacterRenderer) {
                drawGlintStar(
                    center = tip,
                    radius = tr.len(26f),
                    alpha = clone.telegraphGlintAlpha,
                    color = ObiCrimsonBright
                )
            }
        }
    }

    /**
     * Renders Boss 2's Phase 3 100-Clone Zoomed-Out Flying Kick Storm:
     * 1. Distant silhouetted army of poised white-and-crimson clones across the zoomed-out panorama
     * 2. Sharp crimson-white trajectory telegraphs + ground impact reticles for incoming kicks
     * 3. High-velocity diving white kunoichi clones with aerodynamic kick streaks & smoke poofs
     */
    fun DrawScope.drawCloneStorm100(
        snapshot: CombatSnapshot,
        tr: WorldTransform
    ) {
        val worldTime = snapshot.worldTime
        val remaining = (snapshot.cloneStormTotal - snapshot.cloneStormCompletedCount).coerceAtLeast(0)

        // 1. Background panoramic swarm of perched/airborne clones symbolizing the 100-body split
        val bgCloneCount = ((remaining / 100f) * 34f).toInt().coerceIn(0, 34)
        for (i in 0 until bgCloneCount) {
            val t = if (bgCloneCount <= 1) 0.5f else i.toFloat() / (bgCloneCount - 1)
            val arcWorldX = -780f + t * 1560f + sin(worldTime * 1.9f + i * 1.7f) * 26f
            val row = i % 3
            val arcWorldY = 230f + row * 105f + sin(worldTime * 3.1f + i * 2.1f) * 18f
            val pos = tr.toScreen(arcWorldX, arcWorldY)
            val s = tr.len(16f + (2 - row) * 3.5f)
            val facing = if (arcWorldX < snapshot.player.x) 1f else -1f
            val bgAlpha = 0.24f + (2 - row) * 0.08f

            // Minimal crisp white silhouette with red waist dot & flowing scarf flick
            drawLine(
                color = WhiteSilkBright.copy(alpha = bgAlpha),
                start = Offset(pos.x, pos.y - s * 0.85f),
                end = Offset(pos.x - facing * s * 0.15f, pos.y + s * 0.55f),
                strokeWidth = s * 0.34f,
                cap = StrokeCap.Round
            )
            drawCircle(
                color = WhiteSilkBright.copy(alpha = bgAlpha * 1.1f),
                radius = s * 0.26f,
                center = Offset(pos.x, pos.y - s * 1.02f)
            )
            // Signature crimson waist sash accent
            drawLine(
                color = ObiCrimsonBright.copy(alpha = bgAlpha * 1.35f),
                start = Offset(pos.x - facing * s * 0.22f, pos.y + s * 0.06f),
                end = Offset(pos.x - facing * s * 0.95f, pos.y - s * 0.08f + sin(worldTime * 8f + i) * s * 0.22f),
                strokeWidth = s * 0.18f,
                cap = StrokeCap.Round
            )
        }

        // 2. Active diving & telegraphing flying-kick clones
        for (clone in snapshot.flyingKickClones) {
            val startPt = tr.toScreen(clone.startX, clone.startY)
            val targetPt = tr.toScreen(clone.targetX, 0f)
            val curPt = tr.toScreen(clone.x, clone.y)

            when (clone.phase) {
                FlyingKickPhase.TELEGRAPH -> {
                    val p = (clone.timer / clone.telegraphDur.coerceAtLeast(0.05f)).coerceIn(0f, 1f)
                    val pulse = 0.62f + 0.38f * sin(worldTime * 38f + clone.index)

                    // Sharp dive trajectory telegraph line from clone to floor target
                    drawLine(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                ObiCrimsonBright.copy(alpha = 0.28f + 0.50f * p),
                                Color.White.copy(alpha = 0.65f * p * pulse),
                                ObiCrimsonBright.copy(alpha = 0.90f * p)
                            ),
                            start = startPt,
                            end = targetPt
                        ),
                        start = startPt,
                        end = targetPt,
                        strokeWidth = max(2.0f, tr.len(3.8f + p * 3.5f)),
                        cap = StrokeCap.Round
                    )

                    // Shrinking crimson target reticle on the stone floor so player knows exact dodge lane
                    val ringRx = tr.len(54f * (1.28f - p * 0.65f))
                    val ringRy = tr.len(10f * (1.28f - p * 0.55f))
                    drawOval(
                        color = ObiCrimsonBright.copy(alpha = (0.45f + 0.50f * p) * pulse),
                        topLeft = Offset(targetPt.x - ringRx, targetPt.y - ringRy * 0.5f),
                        size = Size(ringRx * 2f, ringRy),
                        style = Stroke(width = max(2.2f, tr.len(3.4f)))
                    )
                    // Inner warning diamond on floor
                    drawCircle(
                        color = Color.White.copy(alpha = 0.85f * p),
                        radius = tr.len(5.5f),
                        center = targetPt
                    )

                    // Poised white-and-crimson clone at launch point with glint flash
                    val pose = StickmanRig.computeFlyingKickPose(clone, worldTime)
                    val joints = StickmanRig.buildSkeleton(
                        rootX = clone.x,
                        rootY = clone.y,
                        facing = clone.facing,
                        scale = 0.94f,
                        pose = pose,
                        swordLength = 54f
                    )
                    drawFlyingKickCloneFigure(clone, joints, tr, worldTime, alpha = 0.90f, isDiving = false)

                    with(CharacterRenderer) {
                        drawGlintStar(
                            center = curPt.copy(y = curPt.y - tr.len(58f)),
                            radius = tr.len(16f + p * 14f),
                            alpha = 0.55f + 0.45f * p,
                            color = ObiCrimsonBright
                        )
                    }
                }

                FlyingKickPhase.DIVING -> {
                    val diveP = (clone.timer / clone.diveDur.coerceAtLeast(0.05f)).coerceIn(0f, 1f)

                    // High-speed aerodynamic white + crimson dive streak behind flying kick
                    val trailStart = Offset(
                        curPt.x + (startPt.x - curPt.x) * 0.52f,
                        curPt.y + (startPt.y - curPt.y) * 0.52f
                    )
                    drawLine(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.White.copy(alpha = 0.60f),
                                ObiCrimsonBright.copy(alpha = 0.95f)
                            ),
                            start = trailStart,
                            end = curPt
                        ),
                        start = trailStart,
                        end = curPt,
                        strokeWidth = max(4.5f, tr.len(22f)),
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        brush = Brush.linearGradient(
                            colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.95f)),
                            start = trailStart,
                            end = curPt
                        ),
                        start = trailStart,
                        end = curPt,
                        strokeWidth = max(2.0f, tr.len(7.5f)),
                        cap = StrokeCap.Round
                    )

                    // Ground danger flare at target
                    val flareR = tr.len(38f + diveP * 24f)
                    drawOval(
                        color = ObiCrimsonBright.copy(alpha = 0.72f),
                        topLeft = Offset(targetPt.x - flareR, targetPt.y - tr.len(6f)),
                        size = Size(flareR * 2f, tr.len(12f)),
                        style = Stroke(width = 3f)
                    )

                    val pose = StickmanRig.computeFlyingKickPose(clone, worldTime)
                    val joints = StickmanRig.buildSkeleton(
                        rootX = clone.x,
                        rootY = clone.y,
                        facing = clone.facing,
                        scale = 0.96f,
                        pose = pose,
                        swordLength = 54f
                    )
                    drawFlyingKickCloneFigure(clone, joints, tr, worldTime, alpha = 1f, isDiving = true)
                }

                FlyingKickPhase.RECOVERY -> {
                    val recP = (clone.timer / 0.16f).coerceIn(0f, 1f)
                    val alpha = (1f - recP).coerceIn(0f, 1f)
                    // Ninja smoke poof dispersal ring on impact
                    val poofR = tr.len(26f + recP * 54f)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.62f * alpha),
                                Color(0xFFE0E8F5).copy(alpha = 0.34f * alpha),
                                Color.Transparent
                            ),
                            center = Offset(curPt.x, curPt.y - tr.len(28f)),
                            radius = poofR
                        ),
                        radius = poofR,
                        center = Offset(curPt.x, curPt.y - tr.len(28f))
                    )
                    if (alpha > 0.15f) {
                        val pose = StickmanRig.computeFlyingKickPose(clone, worldTime)
                        val joints = StickmanRig.buildSkeleton(
                            rootX = clone.x,
                            rootY = clone.y,
                            facing = clone.facing,
                            scale = 0.92f,
                            pose = pose,
                            swordLength = 50f
                        )
                        drawFlyingKickCloneFigure(clone, joints, tr, worldTime, alpha = alpha * 0.85f, isDiving = false)
                    }
                }
            }
        }
    }

    private fun DrawScope.drawFlyingKickCloneFigure(
        clone: FlyingKickClone,
        joints: SkeletonJoints,
        tr: WorldTransform,
        worldTime: Float,
        alpha: Float,
        isDiving: Boolean
    ) {
        val pivot = tr.toScreen(joints.pelvis)
        // Tilt the body naturally along the flying-kick angle when diving
        val visualTilt = if (isDiving) {
            val dx = clone.targetX - clone.startX
            val dy = clone.targetY - clone.startY
            val dist = hypot(dx, dy).coerceAtLeast(1f)
            val steepness = (-dy / dist).coerceIn(0f, 1f)
            clone.facing * (18f + steepness * 34f)
        } else {
            0f
        }

        rotate(degrees = visualTilt, pivot = pivot) {
            // Trailing crimson waist-sash streamer whipping behind the diving clone
            val sashTail = Offset(
                pivot.x - clone.facing * tr.len(42f),
                pivot.y - tr.len(18f) + sin(worldTime * 34f + clone.index) * tr.len(8f)
            )
            drawLine(
                color = ObiCrimsonBright.copy(alpha = 0.92f * alpha),
                start = pivot,
                end = sashTail,
                strokeWidth = tr.len(8.5f),
                cap = StrokeCap.Round
            )

            drawKunoichiBody(
                joints = joints,
                facing = clone.facing,
                tr = tr,
                worldTime = worldTime,
                scale = 0.94f,
                hurtFlash = false,
                alpha = alpha,
                isClone = true,
                swordEdgeColor = Color.Transparent,
                swordAccentGlow = Color.Transparent,
                drawWeapon = false
            )

            // Glowing crimson-white flying kick impact aura around her extended front foot
            if (isDiving) {
                val kickFoot = tr.toScreen(joints.frontFoot)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.95f * alpha),
                            ObiCrimsonBright.copy(alpha = 0.78f * alpha),
                            Color.Transparent
                        ),
                        center = kickFoot,
                        radius = tr.len(26f)
                    ),
                    radius = tr.len(26f),
                    center = kickFoot
                )
            }
        }
    }

    /**
     * Detailed, tasteful, sleek white-clad kunoichi fighter with signature crimson waist sash (obi),
     * high-slit white shinobi tunic, dark forearm/shin wraps, crimson-tied obsidian high ponytail,
     * and silver-edged ninjato.
     */
    private fun DrawScope.drawKunoichiBody(
        joints: SkeletonJoints,
        facing: Float,
        tr: WorldTransform,
        worldTime: Float,
        scale: Float,
        hurtFlash: Boolean,
        alpha: Float,
        isClone: Boolean,
        swordEdgeColor: Color,
        swordAccentGlow: Color,
        drawWeapon: Boolean = true
    ) {
        val pPelvis = tr.toScreen(joints.pelvis)
        val pTorsoMid = tr.toScreen(joints.torsoMid)
        val pNeck = tr.toScreen(joints.neck)
        val pHead = tr.toScreen(joints.head)
        val pFrontElbow = tr.toScreen(joints.frontElbow)
        val pFrontHand = tr.toScreen(joints.frontHand)
        val pBackElbow = tr.toScreen(joints.backElbow)
        val pBackHand = tr.toScreen(joints.backHand)
        val pFrontKnee = tr.toScreen(joints.frontKnee)
        val pFrontFoot = tr.toScreen(joints.frontFoot)
        val pBackKnee = tr.toScreen(joints.backKnee)
        val pBackFoot = tr.toScreen(joints.backFoot)
        val pSwordHilt = tr.toScreen(joints.swordHilt)
        val pSwordTip = tr.toScreen(joints.swordTip)

        val whiteMain = (if (hurtFlash) Color(0xFFFFD8DF) else WhiteSilkBright).copy(alpha = alpha)
        val whiteMid = (if (hurtFlash) Color(0xFFFFB2C0) else WhiteSilkMid).copy(alpha = alpha)
        val whiteShade = (if (hurtFlash) Color(0xFFE07D8F) else WhiteSilkShade).copy(alpha = alpha)
        val rimGlow = (if (isClone) ObiCrimsonBright.copy(alpha = 0.55f * alpha) else WhiteSilkRim.copy(alpha = 0.85f * alpha))
        val darkWrap = DarkWrapSlate.copy(alpha = alpha)
        val darkEdge = DarkWrapEdge.copy(alpha = alpha)
        val obiMain = (if (hurtFlash) Color(0xFFFF6880) else ObiCrimson).copy(alpha = alpha)
        val obiBright = ObiCrimsonBright.copy(alpha = alpha)
        val skinColor = (if (hurtFlash) Color(0xFFFFB4BE) else SkinPorcelain).copy(alpha = alpha)

        val uDx = pNeck.x - pPelvis.x
        val uDy = pNeck.y - pPelvis.y
        val uDist = hypot(uDx, uDy).coerceAtLeast(1f)
        val ux = uDx / uDist
        val uy = uDy / uDist
        val perpX = -uy * facing
        val perpY = ux * facing

        with(CharacterRenderer) {
            // 1. Back leg (dark shinobi thigh tights -> white shin wrap -> crimson ankle band -> white tabi foot)
            drawGarmentSegment(pPelvis, pBackKnee, tr.len(8.2f * scale), tr.len(5.8f * scale), darkWrap, darkEdge, Color.Transparent, 1.08f)
            drawGarmentSegment(pBackKnee, pBackFoot, tr.len(5.4f * scale), tr.len(3.8f * scale), whiteShade, whiteMid, rimGlow, 1.06f)
            drawFootSilhouette(pBackFoot, facing, tr, scale * 0.90f, whiteMid, obiMain)

            // 2. Back arm (sleek white sleeve -> dark forearm wrap)
            drawGarmentSegment(pNeck, pBackElbow, tr.len(6.0f * scale), tr.len(4.6f * scale), whiteShade, whiteMid, Color.Transparent, 1.04f)
            drawTaperedLimb(pBackElbow, pBackHand, tr.len(4.3f * scale), tr.len(3.1f * scale), darkWrap, darkEdge)

            // 3. Flowing long obsidian high-ponytail behind head (moves expressively with facing & time)
            val ponyRoot = Offset(pHead.x - facing * tr.len(9f * scale), pHead.y - tr.len(8f * scale))
            val sway = sin(worldTime * 7.8f) * tr.len(6.5f * scale)
            val ponyMid = Offset(ponyRoot.x - facing * tr.len(26f * scale), ponyRoot.y + tr.len(9f * scale) + sway * 0.5f)
            val ponyTip = Offset(ponyRoot.x - facing * tr.len(52f * scale), ponyRoot.y + tr.len(26f * scale) + sway)
            val ponyPath = Path().apply {
                moveTo(ponyRoot.x, ponyRoot.y - tr.len(4.5f * scale))
                quadraticTo(ponyMid.x, ponyMid.y - tr.len(7.5f * scale), ponyTip.x, ponyTip.y)
                quadraticTo(ponyMid.x - facing * tr.len(2f * scale), ponyMid.y + tr.len(6.5f * scale), ponyRoot.x, ponyRoot.y + tr.len(4.2f * scale))
                close()
            }
            drawPath(ponyPath, color = HairObsidian.copy(alpha = alpha))
            drawPath(
                Path().apply {
                    moveTo(ponyRoot.x, ponyRoot.y - tr.len(2.5f * scale))
                    quadraticTo(ponyMid.x, ponyMid.y - tr.len(5.0f * scale), ponyTip.x, ponyTip.y)
                },
                color = HairSheen.copy(alpha = 0.72f * alpha),
                style = Stroke(width = tr.len(2.0f * scale), cap = StrokeCap.Round)
            )
            // Crimson silk ponytail tie ribbon
            drawCircle(color = obiBright, radius = tr.len(4.2f * scale), center = ponyRoot)

            // 4. Sculpted white kunoichi tunic torso (slender cinched hourglass silhouette)
            val chestCenter = Offset(pPelvis.x + ux * uDist * 0.68f, pPelvis.y + uy * uDist * 0.68f)
            val waistCenter = Offset(pPelvis.x + ux * uDist * 0.24f, pPelvis.y + uy * uDist * 0.24f)
            val tunicPath = Path().apply {
                // Shoulders / chest curving smoothly down to slender waist, flaring subtly to hips
                moveTo(pNeck.x + perpX * tr.len(10.5f * scale), pNeck.y + perpY * tr.len(10.5f * scale))
                quadraticTo(
                    chestCenter.x + perpX * tr.len(12.2f * scale),
                    chestCenter.y + perpY * tr.len(12.2f * scale),
                    waistCenter.x + perpX * tr.len(6.4f * scale),
                    waistCenter.y + perpY * tr.len(6.4f * scale)
                )
                lineTo(pPelvis.x + perpX * tr.len(10.5f * scale), pPelvis.y + perpY * tr.len(10.5f * scale))
                lineTo(pPelvis.x - perpX * tr.len(9.8f * scale), pPelvis.y - perpY * tr.len(9.8f * scale))
                quadraticTo(
                    waistCenter.x - perpX * tr.len(6.2f * scale),
                    waistCenter.y - perpY * tr.len(6.2f * scale),
                    pNeck.x - perpX * tr.len(9.5f * scale),
                    pNeck.y - perpY * tr.len(9.5f * scale)
                )
                close()
            }
            drawPath(
                path = tunicPath,
                brush = Brush.linearGradient(
                    colors = listOf(whiteMain, whiteMid, whiteShade),
                    start = Offset(pNeck.x + perpX * tr.len(10f), pNeck.y),
                    end = Offset(pPelvis.x - perpX * tr.len(10f), pPelvis.y)
                )
            )
            // Crisp white-silver kimono V-lapel trim with subtle crimson inner collar accent
            drawLine(
                color = obiMain,
                start = Offset(pNeck.x + perpX * tr.len(4.5f * scale), pNeck.y + perpY * tr.len(4.5f * scale)),
                end = Offset(waistCenter.x + perpX * tr.len(1.5f * scale), waistCenter.y + perpY * tr.len(1.5f * scale)),
                strokeWidth = tr.len(2.4f * scale),
                cap = StrokeCap.Round
            )
            drawPath(tunicPath, color = rimGlow, style = Stroke(width = 1.6f))

            // 5. Flowing white side-slit kunoichi combat skirt panels swaying around the hips
            val flapSway = sin(worldTime * 8.4f) * tr.len(4f * scale)
            val backFlap = Path().apply {
                moveTo(pPelvis.x - perpX * tr.len(9.2f * scale), pPelvis.y)
                lineTo(pPelvis.x - perpX * tr.len(17f * scale) - facing * tr.len(5f * scale), pPelvis.y + tr.len(24f * scale) + flapSway * 0.4f)
                lineTo(pPelvis.x - perpX * tr.len(3f * scale), pPelvis.y + tr.len(20f * scale))
                close()
            }
            drawPath(backFlap, color = whiteShade)
            drawPath(backFlap, color = obiMain.copy(alpha = 0.72f * alpha), style = Stroke(width = 1.6f))

            // 6. Front leg (graceful agile stance: dark thigh wrap -> white knee-high shin wrap with crimson criss-cross -> white tabi)
            drawGarmentSegment(pPelvis, pFrontKnee, tr.len(8.8f * scale), tr.len(6.0f * scale), darkWrap, darkEdge, Color.Transparent, 1.10f)
            drawGarmentSegment(pFrontKnee, pFrontFoot, tr.len(5.6f * scale), tr.len(3.8f * scale), whiteMain, whiteMid, rimGlow, 1.07f)
            // Crimson shin wrap ribbons
            val shinMid = Offset((pFrontKnee.x + pFrontFoot.x) * 0.5f, (pFrontKnee.y + pFrontFoot.y) * 0.5f)
            val shinTop = Offset(pFrontKnee.x * 0.76f + pFrontFoot.x * 0.24f, pFrontKnee.y * 0.76f + pFrontFoot.y * 0.24f)
            drawCircle(color = obiMain, radius = tr.len(3.2f * scale), center = shinTop)
            drawCircle(color = obiMain, radius = tr.len(2.8f * scale), center = shinMid)
            drawFootSilhouette(pFrontFoot, facing, tr, scale * 0.92f, whiteMain, obiBright)

            // Front white skirt hem panel fluttering gracefully over the hip
            val frontFlap = Path().apply {
                moveTo(pPelvis.x + perpX * tr.len(9.6f * scale), pPelvis.y + tr.len(1f * scale))
                lineTo(pPelvis.x + perpX * tr.len(14f * scale) + facing * tr.len(4f * scale), pPelvis.y + tr.len(23f * scale) - flapSway * 0.35f)
                lineTo(pPelvis.x + perpX * tr.len(1.5f * scale), pPelvis.y + tr.len(21f * scale))
                close()
            }
            drawPath(frontFlap, color = whiteMain)
            drawPath(frontFlap, color = obiBright.copy(alpha = 0.80f * alpha), style = Stroke(width = 1.6f))

            // 7. SIGNATURE CRIMSON WAIST SASH (OBI) — bold, vivid red belt with sculpted side knot
            val obiLeft = Offset(waistCenter.x - perpX * tr.len(9.4f * scale), waistCenter.y - perpY * tr.len(9.4f * scale))
            val obiRight = Offset(waistCenter.x + perpX * tr.len(9.6f * scale), waistCenter.y + perpY * tr.len(9.6f * scale))
            drawLine(
                color = ObiCrimsonDeep.copy(alpha = alpha),
                start = obiLeft,
                end = obiRight,
                strokeWidth = tr.len(10.6f * scale),
                cap = StrokeCap.Round
            )
            drawLine(
                color = obiMain,
                start = obiLeft,
                end = obiRight,
                strokeWidth = tr.len(8.2f * scale),
                cap = StrokeCap.Round
            )
            drawLine(
                color = obiBright,
                start = Offset(obiLeft.x + ux * tr.len(2f), obiLeft.y + uy * tr.len(2f)),
                end = Offset(obiRight.x + ux * tr.len(2f), obiRight.y + uy * tr.len(2f)),
                strokeWidth = tr.len(2.4f * scale),
                cap = StrokeCap.Round
            )
            // Side obi bow knot at back-hip
            val knotPos = Offset(waistCenter.x - facing * tr.len(7.5f * scale), waistCenter.y + tr.len(2f * scale))
            drawCircle(color = obiBright, radius = tr.len(5.2f * scale), center = knotPos)
            drawCircle(color = SunsetPaleGold.copy(alpha = 0.85f * alpha), radius = tr.len(1.8f * scale), center = knotPos)

            // 8. Head, crisp white shinobi collar veil, porcelain face, dark bangs, and fierce crimson eye
            val headR = tr.len(11.8f * scale)
            // Porcelain face + obsidian hair crown
            drawCircle(color = skinColor, radius = headR, center = pHead)
            // Lower white shinobi silk mask covering mouth/chin with crimson edge
            val maskPath = Path().apply {
                moveTo(pHead.x - headR * 0.82f, pHead.y + headR * 0.08f)
                lineTo(pHead.x + facing * headR * 0.96f, pHead.y + headR * 0.06f)
                quadraticTo(pHead.x + facing * headR * 0.72f, pHead.y + headR * 1.05f, pHead.x, pHead.y + headR * 1.02f)
                quadraticTo(pHead.x - facing * headR * 0.72f, pHead.y + headR * 0.96f, pHead.x - headR * 0.82f, pHead.y + headR * 0.08f)
                close()
            }
            drawPath(maskPath, color = whiteMain)
            drawPath(maskPath, color = obiMain.copy(alpha = 0.78f * alpha), style = Stroke(width = 1.4f))

            // Sleek obsidian hair dome + framing front bangs
            val hairPath = Path().apply {
                moveTo(pHead.x - facing * headR * 1.05f, pHead.y + headR * 0.25f)
                quadraticTo(pHead.x - facing * headR * 1.05f, pHead.y - headR * 1.15f, pHead.x + facing * headR * 0.15f, pHead.y - headR * 1.12f)
                quadraticTo(pHead.x + facing * headR * 1.08f, pHead.y - headR * 0.92f, pHead.x + facing * headR * 0.86f, pHead.y - headR * 0.22f)
                quadraticTo(pHead.x + facing * headR * 0.28f, pHead.y - headR * 0.54f, pHead.x - facing * headR * 0.35f, pHead.y - headR * 0.10f)
                close()
            }
            drawPath(hairPath, color = HairObsidian.copy(alpha = alpha))

            // Slender crimson-and-silver shinobi forehead headband
            drawLine(
                color = whiteMain,
                start = Offset(pHead.x - facing * headR * 0.88f, pHead.y - headR * 0.48f),
                end = Offset(pHead.x + facing * headR * 0.88f, pHead.y - headR * 0.42f),
                strokeWidth = tr.len(3.0f * scale),
                cap = StrokeCap.Round
            )
            drawLine(
                color = obiBright,
                start = Offset(pHead.x + facing * headR * 0.20f, pHead.y - headR * 0.45f),
                end = Offset(pHead.x + facing * headR * 0.84f, pHead.y - headR * 0.43f),
                strokeWidth = tr.len(2.2f * scale),
                cap = StrokeCap.Round
            )

            // Fierce glowing crimson kunoichi eye
            val eyeStart = Offset(pHead.x + facing * headR * 0.28f, pHead.y - headR * 0.16f)
            val eyeEnd = Offset(pHead.x + facing * headR * 0.78f, pHead.y - headR * 0.10f)
            drawLine(color = Color(0xFF10131C).copy(alpha = alpha), start = eyeStart, end = eyeEnd, strokeWidth = tr.len(3.8f * scale), cap = StrokeCap.Round)
            drawLine(color = obiBright, start = eyeStart, end = eyeEnd, strokeWidth = tr.len(2.2f * scale), cap = StrokeCap.Round)
            drawCircle(color = Color.White.copy(alpha = alpha), radius = tr.len(1.1f * scale), center = Offset(eyeEnd.x - facing * tr.len(1.4f), eyeEnd.y))

            // 9. Sleek silver-white Ninjato blade
            if (drawWeapon) {
                drawDetailedKatana(
                    hilt = pSwordHilt,
                    tip = pSwordTip,
                    thickness = tr.len(5.0f * scale),
                    edgeColor = swordEdgeColor,
                    accentGlow = swordAccentGlow,
                    isNodachi = false
                )
            }

            // 10. Front arm (fitted white shoulder sleeve -> dark fingerless forearm wrap with crimson cord)
            drawGarmentSegment(pNeck, pFrontElbow, tr.len(6.6f * scale), tr.len(4.8f * scale), whiteMain, whiteMid, rimGlow, 1.06f)
            drawTaperedLimb(pFrontElbow, pFrontHand, tr.len(4.5f * scale), tr.len(3.2f * scale), darkWrap, darkEdge)
            // Crimson wrist ribbon cuff
            drawCircle(color = obiBright, radius = tr.len(3.4f * scale), center = pFrontHand)
        }
    }
}
