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
     * Dramatic 2.35s cinematic Phase 2 Twin-Shadow Split VFX for Yukina:
     * - Stage 1 (0.00..0.34): Spinning white-crimson lotus shinobi seal, converging energy streams,
     *   and peeling shadow-echo silhouettes vibrating off her body.
     * - Stage 2 (0.34..0.78): Dual shockwave rings erupting at split origin, luminous swirling white &
     *   crimson double-helix silk ribbons connecting the two separating bodies, and fluttering sakura petals.
     * - Stage 3 (0.78..1.00): Mirrored crescent ground halos beneath both flanking bodies and a taut
     *   crimson shinobi fate thread snapping cleanly across the Hero.
     */
    fun DrawScope.drawKunoichiPhase2SplitEffect(
        snapshot: CombatSnapshot,
        tr: WorldTransform
    ) {
        val boss = snapshot.boss
        val clone = snapshot.twinClone ?: return
        val dur = boss.actionDuration.coerceAtLeast(0.01f)
        val t = (boss.actionTimer / dur).coerceIn(0f, 1f)
        val worldTime = snapshot.worldTime

        val originPt = tr.toScreen(clone.splitOriginX, 98f)
        val bossPt = tr.toScreen(boss.x, boss.y + 92f)
        val clonePt = tr.toScreen(clone.x, clone.y + 92f)

        // Subtle moonlight-crimson cinema dimming veil for extra visual drama
        val dimAlpha = when {
            t < 0.14f -> (t / 0.14f) * 0.28f
            t < 0.84f -> 0.28f
            else -> ((1f - t) / 0.16f).coerceIn(0f, 1f) * 0.28f
        }
        if (dimAlpha > 0.01f) {
            drawRect(color = Color(0xFF0A0614).copy(alpha = dimAlpha))
        }

        if (t < 0.38f) {
            // STAGE 1: Spinning Lotus Shinobi Seal Ring + Peeling Shadow Echoes
            val sealP = (t / 0.34f).coerceIn(0f, 1f)
            val sealFade = if (t < 0.34f) 1f else ((0.38f - t) / 0.04f).coerceIn(0f, 1f)
            val ringR = tr.len(62f + sealP * 54f)

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.42f * sealP * sealFade),
                        ObiCrimsonBright.copy(alpha = 0.26f * sealP * sealFade),
                        Color.Transparent
                    ),
                    center = originPt,
                    radius = ringR * 1.45f
                ),
                radius = ringR * 1.45f,
                center = originPt
            )
            // Outer & inner spinning lotus-seal rings
            drawCircle(
                color = Color.White.copy(alpha = 0.85f * sealP * sealFade),
                radius = ringR,
                center = originPt,
                style = Stroke(width = max(2.2f, tr.len(3.2f)))
            )
            drawCircle(
                color = ObiCrimsonBright.copy(alpha = 0.82f * sealP * sealFade),
                radius = ringR * 0.72f,
                center = originPt,
                style = Stroke(width = max(1.8f, tr.len(2.4f)))
            )
            // 6 rotating shinobi lotus petals / spokes
            for (i in 0 until 6) {
                val ang = worldTime * 3.8f + i * (PI.toFloat() / 3f)
                val inner = Offset(originPt.x + cos(ang) * ringR * 0.38f, originPt.y + sin(ang) * ringR * 0.38f)
                val outer = Offset(originPt.x + cos(ang) * ringR * 1.12f, originPt.y + sin(ang) * ringR * 1.12f)
                drawLine(
                    color = if (i % 2 == 0) ObiCrimsonBright.copy(alpha = 0.82f * sealP * sealFade)
                    else Color.White.copy(alpha = 0.85f * sealP * sealFade),
                    start = inner,
                    end = outer,
                    strokeWidth = max(2f, tr.len(3.4f)),
                    cap = StrokeCap.Round
                )
            }
            // Vibrating peeling shadow-clone echo silhouettes tearing away left & right from Yukina
            val peelDist = 14f + sealP * 44f + sin(worldTime * 46f) * 6f
            val basePose = StickmanRig.computeBossPose(boss, worldTime, snapshot.attackSpeedPreset, BossType.WHITE_KUNOICHI)
            for (side in listOf(-1f, 1f)) {
                val echoJoints = StickmanRig.buildSkeleton(
                    rootX = boss.x + side * peelDist,
                    rootY = boss.y,
                    facing = boss.facing,
                    scale = 1.02f,
                    pose = basePose,
                    swordLength = 110f
                )
                with(CharacterRenderer) {
                    drawGhostSilhouette(
                        joints = echoJoints,
                        tr = tr,
                        color = (if (side < 0f) ObiCrimsonBright else Color.White).copy(alpha = 0.38f * sealP * sealFade),
                        scale = 1.02f
                    )
                }
            }
        }

        if (t >= 0.34f && t < 0.86f) {
            // STAGE 2: Explosive Split Shockwaves + Swirling Double-Helix Twin Silk Ribbons + Fluttering Petals
            val splitP = ((t - 0.34f) / 0.44f).coerceIn(0f, 1f)
            val burstAlpha = (1f - ((t - 0.34f) / 0.36f).coerceIn(0f, 1f))
            if (burstAlpha > 0.02f) {
                val waveR1 = tr.len(34f + (1f - burstAlpha) * 290f)
                val waveR2 = tr.len(22f + (1f - burstAlpha) * 210f)
                drawCircle(
                    color = Color.White.copy(alpha = 0.82f * burstAlpha),
                    radius = waveR1,
                    center = originPt,
                    style = Stroke(width = max(3f, tr.len(6.5f * burstAlpha)))
                )
                drawCircle(
                    color = ObiCrimsonBright.copy(alpha = 0.78f * burstAlpha),
                    radius = waveR2,
                    center = originPt,
                    style = Stroke(width = max(2.4f, tr.len(5.0f * burstAlpha)))
                )
            }

            // Double-helix luminous silk ribbons binding Real Yukina & Twin Clone as they tear apart!
            val ribbonAlpha = if (t < 0.76f) 0.90f else ((0.86f - t) / 0.10f).coerceIn(0f, 1f) * 0.90f
            val midPt = Offset((bossPt.x + clonePt.x) * 0.5f, (bossPt.y + clonePt.y) * 0.5f)
            val archLift = tr.len(58f * (1f - splitP * 0.4f))
            val whiteRibbon = Path().apply {
                moveTo(bossPt.x, bossPt.y)
                quadraticTo(midPt.x, midPt.y - archLift, clonePt.x, clonePt.y)
            }
            val crimsonRibbon = Path().apply {
                moveTo(bossPt.x, bossPt.y)
                quadraticTo(midPt.x, midPt.y + archLift * 0.65f, clonePt.x, clonePt.y)
            }
            drawPath(
                path = whiteRibbon,
                color = Color.White.copy(alpha = 0.78f * ribbonAlpha),
                style = Stroke(width = max(2.8f, tr.len(5.6f * (1f - splitP * 0.35f))), cap = StrokeCap.Round)
            )
            drawPath(
                path = crimsonRibbon,
                color = ObiCrimsonBright.copy(alpha = 0.84f * ribbonAlpha),
                style = Stroke(width = max(2.6f, tr.len(5.0f * (1f - splitP * 0.35f))), cap = StrokeCap.Round)
            )

            // Trailing motion afterimages behind the leaping Twin Clone
            if (t < 0.78f) {
                val clonePose = StickmanRig.computeTwinClonePose(clone, worldTime, snapshot.attackSpeedPreset, true, t)
                val dx = clone.x - clone.splitOriginX
                for (g in 1..2) {
                    val gJoints = StickmanRig.buildSkeleton(
                        rootX = clone.x - dx * 0.12f * g,
                        rootY = max(0f, clone.y - 10f * g),
                        facing = clone.facing,
                        scale = 1.0f,
                        pose = clonePose,
                        swordLength = 110f
                    )
                    with(CharacterRenderer) {
                        drawGhostSilhouette(
                            joints = gJoints,
                            tr = tr,
                            color = (if (g == 1) ObiCrimsonBright else Color.White).copy(alpha = 0.32f / g),
                            scale = 1.0f
                        )
                    }
                }
            }

            // Swirling crimson & white sakura/silk petals drifting around the split arc
            for (pIdx in 0 until 14) {
                val ang = pIdx * 0.92f + worldTime * 4.2f
                val rad = tr.len(42f + splitP * 220f + (pIdx % 4) * 34f)
                val px = originPt.x + cos(ang) * rad * 1.45f
                val py = originPt.y + sin(ang) * rad * 0.55f - tr.len(20f)
                val pColor = if (pIdx % 2 == 0) ObiCrimsonBright else Color.White
                drawOval(
                    color = pColor.copy(alpha = 0.85f * ribbonAlpha),
                    topLeft = Offset(px - tr.len(5.5f), py - tr.len(3f)),
                    size = Size(tr.len(11f), tr.len(6f))
                )
            }
        }

        if (t >= 0.74f) {
            // STAGE 3: Mirrored Crescent Ground Halos + Taut Crimson Fate Thread across the Hero
            val lockP = ((t - 0.74f) / 0.26f).coerceIn(0f, 1f)
            val threadAlpha = sin(lockP * PI.toFloat()).coerceIn(0f, 1f)
            val bossFoot = tr.toScreen(boss.x, 2f)
            val cloneFoot = tr.toScreen(clone.x, 2f)
            val haloRx = tr.len(48f + lockP * 22f)
            val haloRy = tr.len(11f)
            drawOval(
                color = Color.White.copy(alpha = 0.76f * threadAlpha),
                topLeft = Offset(bossFoot.x - haloRx, bossFoot.y - haloRy * 0.5f),
                size = Size(haloRx * 2f, haloRy),
                style = Stroke(width = max(2.2f, tr.len(3.4f)))
            )
            drawOval(
                color = ObiCrimsonBright.copy(alpha = 0.80f * threadAlpha),
                topLeft = Offset(cloneFoot.x - haloRx, cloneFoot.y - haloRy * 0.5f),
                size = Size(haloRx * 2f, haloRy),
                style = Stroke(width = max(2.2f, tr.len(3.4f)))
            )
            // Taut gleaming crimson-white pincer fate thread linking both swords across the arena
            drawLine(
                brush = Brush.linearGradient(
                    colors = listOf(Color.White.copy(alpha = 0.90f * threadAlpha), ObiCrimsonBright.copy(alpha = 0.92f * threadAlpha), Color.White.copy(alpha = 0.90f * threadAlpha)),
                    start = bossPt,
                    end = clonePt
                ),
                start = bossPt,
                end = clonePt,
                strokeWidth = max(2.0f, tr.len(3.4f)),
                cap = StrokeCap.Round
            )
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

        // 1. ALL remaining unlaunched clones out of 100 — SOLID, aesthetic sculpted miniature kunoichi!
        for (slotIdx in slots.indices) {
            if (ranks[slotIdx] < spawnedCount) continue
            val slot = slots[slotIdx]
            val bob = sin(worldTime * 3.8f + slotIdx * 0.67f) * 4.2f
            val pos = tr.toScreen(slot.x, slot.y + bob)
            val facing = if (slot.x < snapshot.player.x) 1f else -1f
            drawAestheticPerchedClone(
                pos = pos,
                facing = facing,
                kickType = slot.kickType,
                slotIdx = slotIdx,
                tr = tr,
                worldTime = worldTime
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

    /**
     * Draws an aesthetic, sculptural, 100% SOLID miniature kunoichi silhouette for each perched
     * member of Yukina's 100-clone amphitheater: distinct poised stance per attack height,
     * hourglass white kimono tunic + side-slit skirt hem, curved flowing obsidian ponytail,
     * white shinobi face mask, crimson obi belt, and waving crimson silk sash streamer.
     */
    private fun DrawScope.drawAestheticPerchedClone(
        pos: Offset,
        facing: Float,
        kickType: FlyingKickType,
        slotIdx: Int,
        tr: WorldTransform,
        worldTime: Float
    ) {
        val s = tr.len(
            when (kickType) {
                FlyingKickType.OVERHEAD_DIVE -> 17.5f
                FlyingKickType.SIDE_HIGH_KICK -> 20.0f
                FlyingKickType.SIDE_LOW_SWEEP -> 19.5f
            }
        )
        val wave = sin(worldTime * 7.4f + slotIdx * 0.85f)
        val accentTint = when (kickType) {
            FlyingKickType.OVERHEAD_DIVE -> ObiCrimsonBright
            FlyingKickType.SIDE_HIGH_KICK -> ArcaneViolet
            FlyingKickType.SIDE_LOW_SWEEP -> SunsetGold
        }

        // Subtle ethereal rim-halo behind each clone so the crescent-moon formation glows artfully
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.22f),
                    accentTint.copy(alpha = 0.10f),
                    Color.Transparent
                ),
                center = Offset(pos.x, pos.y - s * 0.15f),
                radius = s * 1.45f
            ),
            radius = s * 1.45f,
            center = Offset(pos.x, pos.y - s * 0.15f)
        )

        // 1. Gracefully waving crimson silk waist-sash streamer (S-curve quadraticTo behind waist)
        val waistY = pos.y + s * 0.08f
        val sashPath = Path().apply {
            moveTo(pos.x - facing * s * 0.18f, waistY)
            quadraticTo(
                pos.x - facing * s * 0.78f,
                waistY - s * 0.22f + wave * s * 0.18f,
                pos.x - facing * s * 1.38f,
                waistY + s * 0.10f - wave * s * 0.22f
            )
        }
        drawPath(
            path = sashPath,
            color = ObiCrimsonDeep,
            style = Stroke(width = s * 0.26f, cap = StrokeCap.Round)
        )
        drawPath(
            path = sashPath,
            color = ObiCrimsonBright,
            style = Stroke(width = s * 0.16f, cap = StrokeCap.Round)
        )

        // 2. Sculpted martial-arts legs (distinct silhouette per kick height!)
        when (kickType) {
            FlyingKickType.OVERHEAD_DIVE -> {
                // Poised falcon-perch mid-air crouch (lead knee tucked, rear foot trailing gracefully)
                val hip = Offset(pos.x - facing * s * 0.06f, pos.y + s * 0.34f)
                val fKnee = Offset(pos.x + facing * s * 0.36f, pos.y + s * 0.62f)
                val fFoot = Offset(pos.x + facing * s * 0.16f, pos.y + s * 1.06f)
                val bKnee = Offset(pos.x - facing * s * 0.34f, pos.y + s * 0.68f)
                val bFoot = Offset(pos.x - facing * s * 0.56f, pos.y + s * 1.02f)
                drawLine(DarkWrapSlate, hip, bKnee, strokeWidth = s * 0.24f, cap = StrokeCap.Round)
                drawLine(WhiteSilkShade, bKnee, bFoot, strokeWidth = s * 0.17f, cap = StrokeCap.Round)
                drawLine(DarkWrapSlate, hip, fKnee, strokeWidth = s * 0.26f, cap = StrokeCap.Round)
                drawLine(WhiteSilkBright, fKnee, fFoot, strokeWidth = s * 0.19f, cap = StrokeCap.Round)
            }
            FlyingKickType.SIDE_HIGH_KICK -> {
                // Elevated chambered side-kick stance (one knee raised high, poised to launch horizontally!)
                val hip = Offset(pos.x - facing * s * 0.05f, pos.y + s * 0.30f)
                val chamberKnee = Offset(pos.x + facing * s * 0.46f, pos.y + s * 0.18f)
                val chamberFoot = Offset(pos.x + facing * s * 0.24f, pos.y + s * 0.54f)
                val standKnee = Offset(pos.x - facing * s * 0.20f, pos.y + s * 0.70f)
                val standFoot = Offset(pos.x - facing * s * 0.30f, pos.y + s * 1.12f)
                drawLine(DarkWrapSlate, hip, standKnee, strokeWidth = s * 0.24f, cap = StrokeCap.Round)
                drawLine(WhiteSilkShade, standKnee, standFoot, strokeWidth = s * 0.18f, cap = StrokeCap.Round)
                drawLine(DarkWrapSlate, hip, chamberKnee, strokeWidth = s * 0.26f, cap = StrokeCap.Round)
                drawLine(WhiteSilkBright, chamberKnee, chamberFoot, strokeWidth = s * 0.20f, cap = StrokeCap.Round)
                drawCircle(color = ArcaneViolet, radius = s * 0.11f, center = chamberFoot)
            }
            FlyingKickType.SIDE_LOW_SWEEP -> {
                // Low coiled sprinter-dragon crouch hugging the stone edge!
                val hip = Offset(pos.x - facing * s * 0.16f, pos.y + s * 0.36f)
                val fKnee = Offset(pos.x + facing * s * 0.38f, pos.y + s * 0.48f)
                val fFoot = Offset(pos.x + facing * s * 0.50f, pos.y + s * 0.88f)
                val bKnee = Offset(pos.x - facing * s * 0.48f, pos.y + s * 0.64f)
                val bFoot = Offset(pos.x - facing * s * 0.78f, pos.y + s * 0.88f)
                drawLine(DarkWrapSlate, hip, bKnee, strokeWidth = s * 0.24f, cap = StrokeCap.Round)
                drawLine(WhiteSilkShade, bKnee, bFoot, strokeWidth = s * 0.17f, cap = StrokeCap.Round)
                drawLine(DarkWrapSlate, hip, fKnee, strokeWidth = s * 0.26f, cap = StrokeCap.Round)
                drawLine(WhiteSilkBright, fKnee, fFoot, strokeWidth = s * 0.19f, cap = StrokeCap.Round)
                drawCircle(color = SunsetGold, radius = s * 0.10f, center = fFoot)
            }
        }

        // 3. Flowing obsidian high-ponytail curving gracefully behind head
        val headCenter = Offset(pos.x + facing * s * 0.06f, pos.y - s * 0.92f)
        val ponyRoot = Offset(headCenter.x - facing * s * 0.26f, headCenter.y - s * 0.14f)
        val ponyPath = Path().apply {
            moveTo(ponyRoot.x, ponyRoot.y - s * 0.10f)
            quadraticTo(
                ponyRoot.x - facing * s * 0.68f,
                ponyRoot.y - s * 0.18f + wave * s * 0.12f,
                ponyRoot.x - facing * s * 1.12f,
                ponyRoot.y + s * 0.42f + wave * s * 0.16f
            )
            quadraticTo(
                ponyRoot.x - facing * s * 0.54f,
                ponyRoot.y + s * 0.16f,
                ponyRoot.x,
                ponyRoot.y + s * 0.10f
            )
            close()
        }
        drawPath(ponyPath, color = HairObsidian)
        drawCircle(color = ObiCrimsonBright, radius = s * 0.11f, center = ponyRoot)

        // 4. Sculpted hourglass white kunoichi kimono tunic + flared side-slit skirt hem
        val shoulderTop = pos.y - s * 0.62f
        val hipBot = pos.y + s * 0.42f
        val tunicPath = Path().apply {
            moveTo(pos.x - facing * s * 0.28f, shoulderTop)
            lineTo(pos.x + facing * s * 0.30f, shoulderTop + s * 0.04f)
            quadraticTo(pos.x + facing * s * 0.14f, waistY, pos.x + facing * s * 0.36f, hipBot + s * 0.22f)
            lineTo(pos.x + facing * s * 0.06f, hipBot + s * 0.10f)
            lineTo(pos.x - facing * s * 0.42f, hipBot + s * 0.26f)
            quadraticTo(pos.x - facing * s * 0.18f, waistY, pos.x - facing * s * 0.28f, shoulderTop)
            close()
        }
        drawPath(
            path = tunicPath,
            brush = Brush.linearGradient(
                colors = listOf(WhiteSilkBright, WhiteSilkMid, WhiteSilkShade),
                start = Offset(pos.x + facing * s * 0.3f, shoulderTop),
                end = Offset(pos.x - facing * s * 0.3f, hipBot + s * 0.2f)
            )
        )
        drawPath(tunicPath, color = DarkWrapSlate, style = Stroke(width = max(1.1f, s * 0.075f)))
        // Crisp crimson V-collar accent
        drawLine(
            color = ObiCrimson,
            start = Offset(pos.x + facing * s * 0.14f, shoulderTop + s * 0.06f),
            end = Offset(pos.x + facing * s * 0.04f, waistY - s * 0.12f),
            strokeWidth = max(1.1f, s * 0.09f),
            cap = StrokeCap.Round
        )

        // 5. Sleek poised kunoichi arms (swept ninja balance stance)
        drawLine(
            color = WhiteSilkBright,
            start = Offset(pos.x + facing * s * 0.12f, shoulderTop + s * 0.12f),
            end = Offset(pos.x - facing * s * 0.42f, waistY + s * 0.06f),
            strokeWidth = s * 0.16f,
            cap = StrokeCap.Round
        )
        drawLine(
            color = DarkWrapSlate,
            start = Offset(pos.x - facing * s * 0.34f, waistY + s * 0.02f),
            end = Offset(pos.x - facing * s * 0.62f, waistY + s * 0.16f),
            strokeWidth = s * 0.13f,
            cap = StrokeCap.Round
        )

        // 6. Signature vivid crimson waist Obi belt with sculpted side knot
        drawLine(
            color = ObiCrimsonDeep,
            start = Offset(pos.x - facing * s * 0.26f, waistY),
            end = Offset(pos.x + facing * s * 0.24f, waistY),
            strokeWidth = s * 0.26f,
            cap = StrokeCap.Round
        )
        drawLine(
            color = ObiCrimsonBright,
            start = Offset(pos.x - facing * s * 0.22f, waistY - s * 0.02f),
            end = Offset(pos.x + facing * s * 0.22f, waistY - s * 0.02f),
            strokeWidth = s * 0.14f,
            cap = StrokeCap.Round
        )

        // 7. Sculpted kunoichi head: obsidian crown, porcelain brow, white silk mask, glowing crimson eye
        val headR = s * 0.31f
        drawCircle(color = SkinPorcelain, radius = headR, center = headCenter)
        drawCircle(color = HairObsidian, radius = headR * 1.04f, center = Offset(headCenter.x - facing * headR * 0.12f, headCenter.y - headR * 0.16f))
        // White shinobi face mask covering lower face
        drawOval(
            color = WhiteSilkBright,
            topLeft = Offset(headCenter.x - headR * 0.65f, headCenter.y - headR * 0.05f),
            size = Size(headR * 1.45f, headR * 1.05f)
        )
        // Crimson forehead band & piercing eye dot
        drawLine(
            color = ObiCrimsonBright,
            start = Offset(headCenter.x - facing * headR * 0.65f, headCenter.y - headR * 0.38f),
            end = Offset(headCenter.x + facing * headR * 0.78f, headCenter.y - headR * 0.32f),
            strokeWidth = max(1.0f, s * 0.085f),
            cap = StrokeCap.Round
        )
        drawCircle(
            color = ObiCrimsonBright,
            radius = max(1.1f, s * 0.075f),
            center = Offset(headCenter.x + facing * headR * 0.50f, headCenter.y - headR * 0.10f)
        )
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
