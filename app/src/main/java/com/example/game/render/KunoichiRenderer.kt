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
     * Renders Boss 2's Phase 3 100-Clone Zoomed-Out Rapid Sequential Flying Kick Storm:
     * 1. ALL remaining perched clones out of 100 rendered SOLID (100% opaque, crisp dark outline,
     *    white tunic & vivid crimson waist sash — zero fading!) around the zoomed-out amphitheater.
     * 2. Sequential one-by-one rapid attacker with 3 unmistakably distinct telegraphs & animations:
     *    - OVERHEAD_DIVE (sky meteor dive -> Swipe Left/Right)
     *    - SIDE_HIGH_KICK (elevated horizontal airborne Tobi Yoko-Geri at y=122 -> Swipe Down / Crouch)
     *    - SIDE_LOW_SWEEP (floor-skimming stone-sparking dragon slide at y=24 -> Swipe Up / Jump)
     * 3. Solid attacking body (alpha = 1.0f) + crisp subtle aerodynamic speedlines & tight speed echoes.
     */
    fun DrawScope.drawCloneStorm100(
        snapshot: CombatSnapshot,
        tr: WorldTransform
    ) {
        val worldTime = snapshot.worldTime
        val spawnedCount = snapshot.cloneStormSpawnedCount
        val slots = com.example.game.engine.CombatEngine.CLONE_STORM_SLOTS
        val ranks = com.example.game.engine.CombatEngine.CLONE_STORM_LAUNCH_RANK

        // 1. ALL remaining unlaunched clones out of 100 — SOLID, crisp, non-faded white-and-crimson kunoichi!
        for (slotIdx in slots.indices) {
            if (ranks[slotIdx] < spawnedCount) continue
            val slot = slots[slotIdx]
            val bob = sin(worldTime * 4.4f + slotIdx * 0.73f) * 3.5f
            val pos = tr.toScreen(slot.x, slot.y + bob)
            val s = tr.len(
                when (slot.kickType) {
                    FlyingKickType.OVERHEAD_DIVE -> 15.5f
                    FlyingKickType.SIDE_HIGH_KICK -> 17.5f
                    FlyingKickType.SIDE_LOW_SWEEP -> 17.5f
                }
            )
            val facing = if (slot.x < snapshot.player.x) 1f else -1f

            // Crisp dark ink outline behind white kunoichi body so every single one of the 100 bodies pops SOLIDLY!
            drawLine(
                color = DarkWrapSlate,
                start = Offset(pos.x, pos.y - s * 0.88f),
                end = Offset(pos.x - facing * s * 0.14f, pos.y + s * 0.62f),
                strokeWidth = s * 0.56f,
                cap = StrokeCap.Round
            )
            // Solid legs (dark thigh + crisp white lower shin)
            drawLine(
                color = DarkWrapSlate,
                start = Offset(pos.x - facing * s * 0.08f, pos.y + s * 0.34f),
                end = Offset(pos.x + facing * s * 0.30f, pos.y + s * 0.92f),
                strokeWidth = s * 0.24f,
                cap = StrokeCap.Round
            )
            drawLine(
                color = WhiteSilkBright,
                start = Offset(pos.x - facing * s * 0.16f, pos.y + s * 0.36f),
                end = Offset(pos.x - facing * s * 0.42f, pos.y + s * 0.90f),
                strokeWidth = s * 0.22f,
                cap = StrokeCap.Round
            )
            // Solid pure-white shinobi tunic torso
            drawLine(
                color = WhiteSilkBright,
                start = Offset(pos.x, pos.y - s * 0.82f),
                end = Offset(pos.x - facing * s * 0.12f, pos.y + s * 0.44f),
                strokeWidth = s * 0.40f,
                cap = StrokeCap.Round
            )
            // Solid obsidian hair ponytail flick + head
            drawLine(
                color = HairObsidian,
                start = Offset(pos.x - facing * s * 0.16f, pos.y - s * 1.12f),
                end = Offset(pos.x - facing * s * 0.88f, pos.y - s * 0.86f + sin(worldTime * 8f + slotIdx) * s * 0.14f),
                strokeWidth = s * 0.22f,
                cap = StrokeCap.Round
            )
            drawCircle(
                color = HairObsidian,
                radius = s * 0.34f,
                center = Offset(pos.x, pos.y - s * 1.06f)
            )
            drawCircle(
                color = WhiteSilkBright,
                radius = s * 0.22f,
                center = Offset(pos.x + facing * s * 0.08f, pos.y - s * 1.00f)
            )
            // Vivid solid crimson waist obi belt & trailing sash streamer
            drawLine(
                color = ObiCrimson,
                start = Offset(pos.x - facing * s * 0.28f, pos.y + s * 0.04f),
                end = Offset(pos.x + facing * s * 0.24f, pos.y + s * 0.04f),
                strokeWidth = s * 0.28f,
                cap = StrokeCap.Round
            )
            drawLine(
                color = ObiCrimsonBright,
                start = Offset(pos.x - facing * s * 0.22f, pos.y + s * 0.06f),
                end = Offset(pos.x - facing * s * 1.05f, pos.y - s * 0.04f + sin(worldTime * 9.5f + slotIdx) * s * 0.24f),
                strokeWidth = s * 0.20f,
                cap = StrokeCap.Round
            )
        }

        // 2. Active sequential attacking clone (+ brief impact dispersal puff)
        for (clone in snapshot.flyingKickClones) {
            val startPt = tr.toScreen(clone.startX, clone.startY)
            val targetPt = tr.toScreen(
                clone.targetX,
                if (clone.kickType == FlyingKickType.OVERHEAD_DIVE) 0f else clone.targetY
            )
            val curPt = tr.toScreen(clone.x, clone.y)

            val laneColor = when (clone.kickType) {
                FlyingKickType.OVERHEAD_DIVE -> ObiCrimsonBright
                FlyingKickType.SIDE_HIGH_KICK -> ArcaneViolet
                FlyingKickType.SIDE_LOW_SWEEP -> SunsetGold
            }

            when (clone.phase) {
                FlyingKickPhase.TELEGRAPH -> {
                    val p = (clone.timer / clone.telegraphDur.coerceAtLeast(0.05f)).coerceIn(0f, 1f)
                    val pulse = 0.68f + 0.32f * sin(worldTime * 42f + clone.index)

                    // Crisp height-coded trajectory telegraph lane!
                    drawLine(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                laneColor.copy(alpha = 0.35f + 0.55f * p),
                                Color.White.copy(alpha = 0.85f * p * pulse),
                                laneColor.copy(alpha = 0.95f * p)
                            ),
                            start = startPt,
                            end = targetPt
                        ),
                        start = startPt,
                        end = targetPt,
                        strokeWidth = max(2.8f, tr.len(5.0f + p * 4.5f)),
                        cap = StrokeCap.Round
                    )

                    when (clone.kickType) {
                        FlyingKickType.OVERHEAD_DIVE -> {
                            // Shrinking crimson target reticle on floor for Left/Right dodge
                            val ringRx = tr.len(54f * (1.28f - p * 0.65f))
                            val ringRy = tr.len(10f * (1.28f - p * 0.55f))
                            drawOval(
                                color = ObiCrimsonBright.copy(alpha = (0.55f + 0.45f * p) * pulse),
                                topLeft = Offset(targetPt.x - ringRx, targetPt.y - ringRy * 0.5f),
                                size = Size(ringRx * 2f, ringRy),
                                style = Stroke(width = max(2.5f, tr.len(3.8f)))
                            )
                            drawCircle(
                                color = Color.White.copy(alpha = 0.92f * p),
                                radius = tr.len(5.8f),
                                center = targetPt
                            )
                        }

                        FlyingKickType.SIDE_HIGH_KICK -> {
                            // Elevated horizontal violet wind-lane rails at head height (y=122) -> CROUCH!
                            val laneHalfH = tr.len(22f)
                            drawLine(
                                color = ArcaneViolet.copy(alpha = 0.65f * pulse),
                                start = Offset(startPt.x, startPt.y - laneHalfH),
                                end = Offset(targetPt.x, targetPt.y - laneHalfH),
                                strokeWidth = max(1.8f, tr.len(2.4f))
                            )
                            drawLine(
                                color = ArcaneViolet.copy(alpha = 0.65f * pulse),
                                start = Offset(startPt.x, startPt.y + laneHalfH),
                                end = Offset(targetPt.x, targetPt.y + laneHalfH),
                                strokeWidth = max(1.8f, tr.len(2.4f))
                            )
                            // Downward chevron cue directly over the player's lane ("DUCK!")
                            val cueCenter = tr.toScreen(snapshot.player.x, 122f)
                            val cs = tr.len(18f)
                            drawLine(
                                color = Color.White.copy(alpha = 0.95f * pulse),
                                start = Offset(cueCenter.x - cs, cueCenter.y - cs * 0.45f),
                                end = Offset(cueCenter.x, cueCenter.y + cs * 0.45f),
                                strokeWidth = max(3f, tr.len(4.5f)),
                                cap = StrokeCap.Round
                            )
                            drawLine(
                                color = Color.White.copy(alpha = 0.95f * pulse),
                                start = Offset(cueCenter.x + cs, cueCenter.y - cs * 0.45f),
                                end = Offset(cueCenter.x, cueCenter.y + cs * 0.45f),
                                strokeWidth = max(3f, tr.len(4.5f)),
                                cap = StrokeCap.Round
                            )
                        }

                        FlyingKickType.SIDE_LOW_SWEEP -> {
                            // Low golden-amber stone-floor sweep lane (y=24) -> JUMP!
                            val floorY = tr.groundScreenY
                            val laneTopY = tr.toScreen(clone.startX, 46f).y
                            drawLine(
                                color = SunsetGold.copy(alpha = 0.85f * pulse),
                                start = Offset(startPt.x, floorY - 2f),
                                end = Offset(targetPt.x, floorY - 2f),
                                strokeWidth = max(3.2f, tr.len(5.5f)),
                                cap = StrokeCap.Round
                            )
                            drawLine(
                                color = SunsetEmberOrange.copy(alpha = 0.55f * pulse),
                                start = Offset(startPt.x, laneTopY),
                                end = Offset(targetPt.x, laneTopY),
                                strokeWidth = max(1.8f, tr.len(2.4f))
                            )
                            // Upward chevron cue over the player's feet ("JUMP!")
                            val cueCenter = tr.toScreen(snapshot.player.x, 28f)
                            val cs = tr.len(18f)
                            drawLine(
                                color = SunsetGold.copy(alpha = 0.95f * pulse),
                                start = Offset(cueCenter.x - cs, cueCenter.y + cs * 0.45f),
                                end = Offset(cueCenter.x, cueCenter.y - cs * 0.45f),
                                strokeWidth = max(3f, tr.len(4.5f)),
                                cap = StrokeCap.Round
                            )
                            drawLine(
                                color = SunsetGold.copy(alpha = 0.95f * pulse),
                                start = Offset(cueCenter.x + cs, cueCenter.y + cs * 0.45f),
                                end = Offset(cueCenter.x, cueCenter.y - cs * 0.45f),
                                strokeWidth = max(3f, tr.len(4.5f)),
                                cap = StrokeCap.Round
                            )
                        }
                    }

                    // Solid (alpha = 1.0f) poised clone at launch origin!
                    val pose = StickmanRig.computeFlyingKickPose(clone, worldTime)
                    val joints = StickmanRig.buildSkeleton(
                        rootX = clone.x,
                        rootY = clone.y,
                        facing = clone.facing,
                        scale = 0.98f,
                        pose = pose,
                        swordLength = 54f
                    )
                    drawFlyingKickCloneFigure(clone, joints, tr, worldTime, alpha = 1.0f, isDiving = false)

                    with(CharacterRenderer) {
                        drawGlintStar(
                            center = curPt.copy(y = curPt.y - tr.len(52f)),
                            radius = tr.len(18f + p * 14f),
                            alpha = 0.65f + 0.35f * p,
                            color = laneColor
                        )
                    }
                }

                FlyingKickPhase.DIVING -> {
                    val diveP = (clone.timer / clone.diveDur.coerceAtLeast(0.05f)).coerceIn(0f, 1f)
                    val dx = clone.targetX - clone.startX
                    val dy = clone.targetY - clone.startY
                    val dist = hypot(dx, dy).coerceAtLeast(1f)
                    val dirX = dx / dist
                    val dirY = dy / dist

                    // Subtle crisp aerodynamic speedlines trailing closely behind the solid body
                    val trailLen = when (clone.kickType) {
                        FlyingKickType.OVERHEAD_DIVE -> 150f
                        FlyingKickType.SIDE_HIGH_KICK -> 210f
                        FlyingKickType.SIDE_LOW_SWEEP -> 210f
                    }
                    val tailPt = tr.toScreen(clone.x - dirX * trailLen, max(4f, clone.y - dirY * trailLen))
                    val midCenter = tr.toScreen(clone.x, clone.y + if (clone.kickType == FlyingKickType.SIDE_LOW_SWEEP) 20f else 48f)
                    val tailMid = Offset(tailPt.x, tailPt.y - tr.len(if (clone.kickType == FlyingKickType.SIDE_LOW_SWEEP) 14f else 36f))

                    drawLine(
                        brush = Brush.linearGradient(
                            colors = listOf(Color.Transparent, laneColor.copy(alpha = 0.42f), Color.White.copy(alpha = 0.72f)),
                            start = tailMid,
                            end = midCenter
                        ),
                        start = tailMid,
                        end = midCenter,
                        strokeWidth = max(3.5f, tr.len(15f)),
                        cap = StrokeCap.Round
                    )
                    // 2 razor-thin parallel white speed-streak ribbons
                    for (lineSign in listOf(-1f, 1f)) {
                        val perpOff = tr.len(16f) * lineSign
                        drawLine(
                            brush = Brush.linearGradient(
                                colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.80f)),
                                start = Offset(tailMid.x, tailMid.y + perpOff),
                                end = Offset(midCenter.x, midCenter.y + perpOff * 0.6f)
                            ),
                            start = Offset(tailMid.x, tailMid.y + perpOff),
                            end = Offset(midCenter.x, midCenter.y + perpOff * 0.6f),
                            strokeWidth = max(1.6f, tr.len(2.6f)),
                            cap = StrokeCap.Round
                        )
                    }

                    // Distinct signature VFX per kick height!
                    when (clone.kickType) {
                        FlyingKickType.OVERHEAD_DIVE -> {
                            val flareR = tr.len(36f + diveP * 22f)
                            drawOval(
                                color = ObiCrimsonBright.copy(alpha = 0.75f),
                                topLeft = Offset(targetPt.x - flareR, targetPt.y - tr.len(6f)),
                                size = Size(flareR * 2f, tr.len(12f)),
                                style = Stroke(width = 3f)
                            )
                        }

                        FlyingKickType.SIDE_HIGH_KICK -> {
                            // Spinning vertical airborne wind shock-rings around her horizontal flying kick!
                            for (ringIdx in 0..1) {
                                val rPos = tr.toScreen(clone.x - clone.facing * (18f + ringIdx * 48f), clone.y + 44f)
                                val rx = tr.len(11f + ringIdx * 4f)
                                val ry = tr.len(34f + ringIdx * 8f)
                                drawOval(
                                    color = ArcaneViolet.copy(alpha = 0.72f - ringIdx * 0.25f),
                                    topLeft = Offset(rPos.x - rx, rPos.y - ry),
                                    size = Size(rx * 2f, ry * 2f),
                                    style = Stroke(width = max(2.2f, tr.len(3.2f)))
                                )
                            }
                        }

                        FlyingKickType.SIDE_LOW_SWEEP -> {
                            // Blazing stone-scraping spark & dust rooster-tail spraying off the ground behind her slide!
                            val scrapeBase = tr.toScreen(clone.x - clone.facing * 24f, 4f)
                            for (sp in 0..4) {
                                val spBack = tr.len(22f + sp * 24f)
                                val spRise = tr.len(10f + (sp % 3) * 14f)
                                drawLine(
                                    color = if (sp % 2 == 0) SunsetGold else SunsetEmberOrange,
                                    start = scrapeBase,
                                    end = Offset(scrapeBase.x - clone.facing * spBack, scrapeBase.y - spRise),
                                    strokeWidth = max(2.0f, tr.len(3.4f)),
                                    cap = StrokeCap.Round
                                )
                            }
                        }
                    }

                    // Crisp subtle speed-echo silhouette right behind the SOLID (alpha = 1.0f) attacking clone
                    val pose = StickmanRig.computeFlyingKickPose(clone, worldTime)
                    val echoJoints = StickmanRig.buildSkeleton(
                        rootX = clone.x - dirX * 30f,
                        rootY = max(0f, clone.y - dirY * 30f),
                        facing = clone.facing,
                        scale = 0.98f,
                        pose = pose,
                        swordLength = 54f
                    )
                    with(CharacterRenderer) {
                        drawGhostSilhouette(
                            joints = echoJoints,
                            tr = tr,
                            color = laneColor.copy(alpha = 0.28f),
                            scale = 0.98f
                        )
                    }

                    val joints = StickmanRig.buildSkeleton(
                        rootX = clone.x,
                        rootY = clone.y,
                        facing = clone.facing,
                        scale = 1.0f,
                        pose = pose,
                        swordLength = 54f
                    )
                    drawFlyingKickCloneFigure(clone, joints, tr, worldTime, alpha = 1.0f, isDiving = true)
                }

                FlyingKickPhase.RECOVERY -> {
                    val recP = (clone.timer / 0.10f).coerceIn(0f, 1f)
                    val alpha = (1f - recP).coerceIn(0f, 1f)
                    val poofR = tr.len(26f + recP * 52f)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.72f * alpha),
                                laneColor.copy(alpha = 0.32f * alpha),
                                Color.Transparent
                            ),
                            center = Offset(curPt.x, curPt.y - tr.len(26f)),
                            radius = poofR
                        ),
                        radius = poofR,
                        center = Offset(curPt.x, curPt.y - tr.len(26f))
                    )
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
        // Only tilt steep OVERHEAD dives; SIDE_HIGH_KICK & SIDE_LOW_SWEEP use dedicated upright/horizontal poses so they look unmistakably distinct!
        val visualTilt = if (isDiving && clone.kickType == FlyingKickType.OVERHEAD_DIVE) {
            val dx = clone.targetX - clone.startX
            val dy = clone.targetY - clone.startY
            val dist = hypot(dx, dy).coerceAtLeast(1f)
            val steepness = (-dy / dist).coerceIn(0f, 1f)
            clone.facing * (18f + steepness * 34f)
        } else {
            0f
        }

        val auraColor = when (clone.kickType) {
            FlyingKickType.OVERHEAD_DIVE -> ObiCrimsonBright
            FlyingKickType.SIDE_HIGH_KICK -> ArcaneViolet
            FlyingKickType.SIDE_LOW_SWEEP -> SunsetGold
        }

        rotate(degrees = visualTilt, pivot = pivot) {
            // Trailing vivid crimson waist-sash streamer whipping behind the clone
            val sashTail = Offset(
                pivot.x - clone.facing * tr.len(48f),
                pivot.y - tr.len(if (clone.kickType == FlyingKickType.SIDE_LOW_SWEEP) 6f else 18f) +
                    sin(worldTime * 36f + clone.index) * tr.len(8f)
            )
            drawLine(
                color = ObiCrimsonBright.copy(alpha = alpha),
                start = pivot,
                end = sashTail,
                strokeWidth = tr.len(9.0f),
                cap = StrokeCap.Round
            )

            drawKunoichiBody(
                joints = joints,
                facing = clone.facing,
                tr = tr,
                worldTime = worldTime,
                scale = 0.98f,
                hurtFlash = false,
                alpha = alpha,
                isClone = false,
                swordEdgeColor = Color.Transparent,
                swordAccentGlow = Color.Transparent,
                drawWeapon = false
            )

            // Crisp height-coded kick impact flare around her extended lead foot
            if (isDiving) {
                val kickFoot = tr.toScreen(joints.frontFoot)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.98f * alpha),
                            auraColor.copy(alpha = 0.85f * alpha),
                            Color.Transparent
                        ),
                        center = kickFoot,
                        radius = tr.len(28f)
                    ),
                    radius = tr.len(28f),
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
