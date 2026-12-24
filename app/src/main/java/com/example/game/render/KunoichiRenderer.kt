package com.example.game.render

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.example.game.model.*
import com.example.ui.theme.*
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Renders Boss 2 — Beyaz Gölge Yukina (agile white-clad kunoichi with signature flowing
 * crimson waist sash), her Phase 2 flanking Twin Shadow Clone, and her Phase 3 100-Clone
 * Zoomed-Out Flying Kick Storm with crisp trajectory telegraphs and aerial dive silhouettes.
 */
internal object KunoichiRenderer {

    /** Full combat scale matching the Hero (1.0f), uniform across all Yukina phases! */
    const val YUKINA_SCALE = 1.0f
    /** Sleek kunoichi ninjato length proportional to her 1.0f frame (Hero katana = 114f, Ronin nodachi = 152f). */
    const val YUKINA_SWORD_LEN = 88f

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

    // Reusable scratch list & Stroke to avoid per-frame allocations during 100-body storm & cloth draw
    private val waistNodesScratch = ArrayList<ScarfNode>(12)
    private val diveLandingHaloStroke = Stroke(width = 3f)

    fun DrawScope.drawKunoichiBoss(
        boss: BossState,
        joints: SkeletonJoints,
        tr: WorldTransform,
        worldTime: Float,
        spriteBank: AnimeSpriteBank? = null,
        phase2SplitT: Float = 1f
    ) {
        // During the 100-clone storm once Yukina leaps high off-screen, only the clones & telegraphs draw
        if (boss.action == BossAction.CLONE_STORM_100 && boss.y > 420f) return

        val hurtFlash = boss.hurtFlashTimer > 0f
        val phase2Or3 = boss.phase >= 2
        val scale = YUKINA_SCALE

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

        // Crisp trailing speed afterimages while Yukina glides rapidly Left <-> Right across the arena
        if (boss.slideDashTimer > 0f) {
            val slideDir = if (boss.slideTargetX >= boss.slideStartX) 1f else -1f
            val slidePose = StickmanRig.computeBossPose(boss, worldTime, AttackSpeedPreset.FLUID, BossType.WHITE_KUNOICHI)
            for (g in 1..2) {
                val gJoints = StickmanRig.buildSkeleton(
                    rootX = boss.x - slideDir * 28f * g,
                    rootY = boss.y,
                    facing = boss.facing,
                    scale = scale,
                    pose = slidePose,
                    swordLength = YUKINA_SWORD_LEN
                )
                with(CharacterRenderer) {
                    drawGhostSilhouette(
                        joints = gJoints,
                        tr = tr,
                        color = (if (g == 1) Color.White else ObiCrimsonBright).copy(alpha = 0.26f / g),
                        scale = scale
                    )
                }
            }
        }

        // Flowing crimson waist obi ribbon behind her (uses reusable scratch list to avoid per-frame allocation)
        with(CharacterRenderer) {
            waistNodesScratch.clear()
            for (idx in boss.cloak.indices) {
                val node = boss.cloak[idx]
                waistNodesScratch.add(
                    if (idx == 0) ScarfNode(joints.pelvis.x - boss.facing * 6f, joints.pelvis.y + 4f)
                    else ScarfNode(node.x, (node.y - 44f).coerceAtLeast(18f))
                )
            }
            drawFlowingRibbon(
                nodes = waistNodesScratch,
                tr = tr,
                baseWidth = tr.len(14f),
                fillColor = if (hurtFlash) Color(0xFFFF8A9B) else ObiCrimson,
                highlightColor = ObiCrimsonBright
            )
        }

        val isPhase2Stage1Kujiin = boss.action == BossAction.PHASE_TRANSITION &&
            boss.phase == 2 &&
            phase2SplitT < 0.34f
        val kfKujiin = spriteBank?.yukinaKfKujiin

        if (isPhase2Stage1Kujiin && kfKujiin != null) {
            with(AnimeBoneDrawer) {
                drawKeyframeSprite(
                    bitmap = kfKujiin,
                    anchorScreen = tr.toScreen(boss.x, boss.y),
                    facing = boss.facing,
                    heightPx = tr.len(196f),
                    hurtFlash = hurtFlash
                )
            }
        } else if (spriteBank != null && spriteBank.hasYukinaRig) {
            val aggressiveFace = boss.action == BossAction.SWORD_COMBO ||
                boss.action == BossAction.UNBLOCKABLE_THRUST ||
                boss.action == BossAction.CLONE_STORM_100
            drawAnimeKunoichiRig(
                spriteBank = spriteBank,
                joints = joints,
                facing = boss.facing,
                tr = tr,
                scale = scale,
                hurtFlash = hurtFlash,
                alpha = 1f,
                isClone = false,
                aggressiveFace = aggressiveFace,
                drawWeapon = true
            )
        } else {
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
        }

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
        worldTime: Float,
        spriteBank: AnimeSpriteBank? = null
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

        if (spriteBank != null && spriteBank.hasYukinaRig) {
            drawAnimeKunoichiRig(
                spriteBank = spriteBank,
                joints = joints,
                facing = clone.facing,
                tr = tr,
                scale = YUKINA_SCALE,
                hurtFlash = clone.hurtFlashTimer > 0f,
                alpha = 0.94f,
                isClone = true,
                aggressiveFace = clone.attacking,
                drawWeapon = true
            )
        } else {
            drawKunoichiBody(
                joints = joints,
                facing = clone.facing,
                tr = tr,
                worldTime = worldTime,
                scale = YUKINA_SCALE,
                hurtFlash = clone.hurtFlashTimer > 0f,
                alpha = 0.94f,
                isClone = true,
                swordEdgeColor = Color(0xFFFFD8E2),
                swordAccentGlow = ObiCrimsonBright
            )
        }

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
                    scale = YUKINA_SCALE,
                    pose = basePose,
                    swordLength = YUKINA_SWORD_LEN
                )
                with(CharacterRenderer) {
                    drawGhostSilhouette(
                        joints = echoJoints,
                        tr = tr,
                        color = (if (side < 0f) ObiCrimsonBright else Color.White).copy(alpha = 0.38f * sealP * sealFade),
                        scale = YUKINA_SCALE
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
                        scale = YUKINA_SCALE,
                        pose = clonePose,
                        swordLength = YUKINA_SWORD_LEN
                    )
                    with(CharacterRenderer) {
                        drawGhostSilhouette(
                            joints = gJoints,
                            tr = tr,
                            color = (if (g == 1) ObiCrimsonBright else Color.White).copy(alpha = 0.32f / g),
                            scale = YUKINA_SCALE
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
        tr: WorldTransform,
        spriteBank: AnimeSpriteBank? = null
    ) {
        val worldTime = snapshot.worldTime
        val spawnedCount = snapshot.cloneStormSpawnedCount
        val materializedCount = snapshot.cloneStormMaterializedCount
        val slots = com.example.game.engine.CombatEngine.CLONE_STORM_SLOTS
        val ranks = com.example.game.engine.CombatEngine.CLONE_STORM_LAUNCH_RANK
        val appearRanks = com.example.game.engine.CombatEngine.CLONE_STORM_APPEAR_RANK
        val perchedSprite = spriteBank?.yukinaKfKujiin

        // 1. Remaining unlaunched clones that have materialized 1-by-1 up to 100 around the zoomed-out arena!
        for (slotIdx in slots.indices) {
            val appearRank = appearRanks[slotIdx]
            if (appearRank >= materializedCount) continue
            if (ranks[slotIdx] < spawnedCount) continue
            val slot = slots[slotIdx]
            val bob = sin(worldTime * 3.8f + slotIdx * 0.67f) * 3.5f
            val pos = tr.toScreen(slot.x, slot.y + bob)
            val facing = if (slot.x < snapshot.player.x) 1f else -1f
            // Crisp pop-in scale bounce right as each clone materializes one by one
            val popAge = materializedCount - appearRank
            val popScale = if (snapshot.cloneStormIntroActive && popAge <= 4) {
                0.68f + (popAge / 4f) * 0.38f
            } else {
                1.0f
            }
            if (snapshot.cloneStormIntroActive && popAge <= 2) {
                val popR = tr.len(38f + popAge * 14f)
                drawCircle(
                    color = Color.White.copy(alpha = 0.55f / popAge),
                    radius = popR,
                    center = pos,
                    style = Stroke(width = max(1.8f, tr.len(2.6f)))
                )
            }
            if (perchedSprite != null) {
                val drawSize = tr.len(
                    (when (slot.kickType) {
                        FlyingKickType.OVERHEAD_DIVE -> 92f
                        FlyingKickType.SIDE_HIGH_KICK -> 98f
                        FlyingKickType.SIDE_LOW_SWEEP -> 96f
                    }) * popScale
                ).roundToInt().coerceAtLeast(12)
                val half = drawSize / 2
                // Viewport cull off-screen perched clones so GPU never wastes fill-rate outside the viewport
                if (pos.x + half < 0f || pos.x - half > size.width || pos.y + half < 0f || pos.y - half > size.height) {
                    continue
                }
                withTransform({
                    translate(pos.x, pos.y)
                    if (facing < 0f) {
                        scale(scaleX = -1f, scaleY = 1f, pivot = Offset.Zero)
                    }
                }) {
                    drawImage(
                        image = perchedSprite,
                        dstOffset = IntOffset(-half, -half),
                        dstSize = IntSize(drawSize, drawSize),
                        alpha = 0.84f,
                        colorFilter = AnimeBoneDrawer.backLimbDepthFilter,
                        filterQuality = FilterQuality.Low
                    )
                }
            } else {
                drawAestheticPerchedClone(
                    pos = pos,
                    facing = facing,
                    kickType = slot.kickType,
                    slotIdx = slotIdx,
                    tr = tr,
                    worldTime = worldTime
                )
            }
        }

        // 2. Active attacking Yukina body/bodies at full normal combat size (+ brief landing/vanish dust puff)
        for (clone in snapshot.flyingKickClones) {
            val isOverhead = clone.kickType == FlyingKickType.OVERHEAD_DIVE
            val startPt = tr.toScreen(clone.startX, clone.startY)
            val targetPt = tr.toScreen(clone.targetX, 0f)
            val curPt = tr.toScreen(clone.x, clone.y)
            val laneColor = if (isOverhead) ObiCrimsonBright else SunsetGold

            when (clone.phase) {
                FlyingKickPhase.TELEGRAPH -> {
                    val p = (clone.timer / clone.telegraphDur.coerceAtLeast(0.04f)).coerceIn(0f, 1f)
                    val pulse = 0.70f + 0.30f * sin(worldTime * 44f + clone.index)

                    if (isOverhead) {
                        // Clean red crimson glow solely on the ground where Yukina will land (no sky line/rings!)
                        val glowRx = tr.len(54f + p * 12f)
                        val glowRy = tr.len(13f + p * 3f)
                        val glowAlpha = (0.34f + 0.42f * p) * pulse
                        drawOval(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    ObiCrimsonBright.copy(alpha = glowAlpha),
                                    ObiCrimson.copy(alpha = glowAlpha * 0.62f),
                                    Color.Transparent
                                ),
                                center = targetPt,
                                radius = glowRx
                            ),
                            topLeft = Offset(targetPt.x - glowRx, targetPt.y - glowRy * 0.5f),
                            size = Size(glowRx * 2f, glowRy)
                        )
                    } else {
                        // Clear visible coil wind-up ("gerilme anı") at the left/right screen edge + golden floor runway + JUMP chevron!
                        val floorY = tr.groundScreenY
                        val coilCenter = tr.toScreen(clone.x, 42f)
                        val coilRingR = tr.len(68f * (1.15f - p * 0.48f))
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    SunsetGold.copy(alpha = 0.42f * pulse),
                                    ObiCrimsonBright.copy(alpha = 0.22f * p),
                                    Color.Transparent
                                ),
                                center = coilCenter,
                                radius = coilRingR * 1.25f
                            ),
                            radius = coilRingR * 1.25f,
                            center = coilCenter
                        )
                        drawCircle(
                            color = SunsetGold.copy(alpha = (0.65f + 0.35f * p) * pulse),
                            radius = coilRingR,
                            center = coilCenter,
                            style = Stroke(width = max(2.6f, tr.len(3.8f)))
                        )
                        drawLine(
                            brush = Brush.linearGradient(
                                colors = listOf(SunsetGold.copy(alpha = 0.92f * pulse), Color.White.copy(alpha = 0.88f * p), SunsetEmberOrange.copy(alpha = 0.78f)),
                                start = Offset(startPt.x, floorY - 2f),
                                end = Offset(targetPt.x, floorY - 2f)
                            ),
                            start = Offset(startPt.x, floorY - 2f),
                            end = Offset(targetPt.x, floorY - 2f),
                            strokeWidth = max(3.6f, tr.len(6.0f)),
                            cap = StrokeCap.Round
                        )
                        val cueCenter = tr.toScreen(snapshot.player.x, 32f)
                        val cs = tr.len(19f)
                        drawLine(
                            color = SunsetGold.copy(alpha = 0.96f * pulse),
                            start = Offset(cueCenter.x - cs, cueCenter.y + cs * 0.45f),
                            end = Offset(cueCenter.x, cueCenter.y - cs * 0.45f),
                            strokeWidth = max(3.2f, tr.len(4.8f)),
                            cap = StrokeCap.Round
                        )
                        drawLine(
                            color = SunsetGold.copy(alpha = 0.96f * pulse),
                            start = Offset(cueCenter.x + cs, cueCenter.y + cs * 0.45f),
                            end = Offset(cueCenter.x, cueCenter.y - cs * 0.45f),
                            strokeWidth = max(3.2f, tr.len(4.8f)),
                            cap = StrokeCap.Round
                        )
                    }

                    // Yukina's FULL REAL BODY poised (with clear backward stretch/coil crouch at the edge before sprinting!)
                    val coilPullBackX = if (!isOverhead) -clone.facing * 20f * sin(p * PI.toFloat()) else 0f
                    val coilJitterX = if (!isOverhead) sin(worldTime * 58f + clone.index) * 3.0f * p else 0f
                    val pose = StickmanRig.computeFlyingKickPose(clone, worldTime)
                    val joints = StickmanRig.buildSkeleton(
                        rootX = clone.x + coilPullBackX + coilJitterX,
                        rootY = clone.y,
                        facing = clone.facing,
                        scale = YUKINA_SCALE,
                        pose = pose,
                        swordLength = YUKINA_SWORD_LEN
                    )
                    drawFlyingKickCloneFigure(
                        clone = clone.copy(x = clone.x + coilPullBackX + coilJitterX),
                        joints = joints,
                        tr = tr,
                        worldTime = worldTime,
                        alpha = 1.0f,
                        isDiving = false,
                        telegraphProgress = p,
                        spriteBank = spriteBank
                    )

                    with(CharacterRenderer) {
                        drawGlintStar(
                            center = tr.toScreen(joints.head),
                            radius = tr.len(18f + p * 14f),
                            alpha = 0.65f + 0.35f * p,
                            color = laneColor
                        )
                    }
                }

                FlyingKickPhase.DIVING -> {
                    val diveP = (clone.timer / clone.diveDur.coerceAtLeast(0.04f)).coerceIn(0f, 1f)
                    val dx = clone.targetX - clone.startX
                    val dy = clone.targetY - clone.startY
                    val dist = hypot(dx, dy).coerceAtLeast(1f)
                    val dirX = dx / dist
                    val dirY = dy / dist

                    // Crisp ground contact shadow underneath Yukina's real leaping / sprinting body
                    val shadowPt = tr.toScreen(clone.x, 0f)
                    val shadowScale = (1f - (clone.y / 520f)).coerceIn(0.32f, 1.0f)
                    drawOval(
                        color = Color(0xFF0A0610).copy(alpha = 0.42f * shadowScale),
                        topLeft = Offset(shadowPt.x - tr.len(38f * shadowScale), shadowPt.y - tr.len(7f * shadowScale)),
                        size = Size(tr.len(76f * shadowScale), tr.len(14f * shadowScale))
                    )

                    if (isOverhead) {
                        // Clean red crimson glow on the stone floor at the impact spot while Yukina dives down
                        val glowRx = tr.len(58f + diveP * 14f)
                        val glowRy = tr.len(14f + diveP * 4f)
                        val glowAlpha = 0.56f + 0.34f * diveP
                        drawOval(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    ObiCrimsonBright.copy(alpha = glowAlpha),
                                    ObiCrimson.copy(alpha = glowAlpha * 0.65f),
                                    Color.Transparent
                                ),
                                center = targetPt,
                                radius = glowRx
                            ),
                            topLeft = Offset(targetPt.x - glowRx, targetPt.y - glowRy * 0.5f),
                            size = Size(glowRx * 2f, glowRy)
                        )
                    } else {
                        // Light billowing ninja sprint smoke puffs + crisp heel friction sparks!
                        val heelPt = tr.toScreen(clone.x - clone.facing * 22f, 6f)
                        for (sm in 0..3) {
                            val smBack = tr.len(14f + sm * 24f)
                            val smLift = tr.len(6f + sm * 8f + sin(worldTime * 18f + sm * 1.4f) * 3f)
                            val smR = tr.len(10f + sm * 4.5f)
                            val smAlpha = (0.34f - sm * 0.07f).coerceAtLeast(0.06f)
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        Color(0xFFF4F6FA).copy(alpha = smAlpha),
                                        Color(0xFFD5DCE8).copy(alpha = smAlpha * 0.45f),
                                        Color.Transparent
                                    ),
                                    center = Offset(heelPt.x - clone.facing * smBack, heelPt.y - smLift),
                                    radius = smR
                                ),
                                radius = smR,
                                center = Offset(heelPt.x - clone.facing * smBack, heelPt.y - smLift)
                            )
                        }
                        for (sp in 0..3) {
                            val spBack = tr.len(18f + sp * 22f)
                            val spRise = tr.len(8f + (sp % 3) * 12f)
                            drawLine(
                                color = if (sp % 2 == 0) SunsetGold else Color.White.copy(alpha = 0.85f),
                                start = heelPt,
                                end = Offset(heelPt.x - clone.facing * spBack, heelPt.y - spRise),
                                strokeWidth = max(1.8f, tr.len(3.0f)),
                                cap = StrokeCap.Round
                            )
                        }
                    }

                    // Subtle sleek shinobi windlines behind her real body (clean & readable, never blurry projectile!)
                    val trailLen = if (isOverhead) 95f else 135f
                    val bodyMid = tr.toScreen(clone.x, clone.y + 84f)
                    val tailPt = tr.toScreen(clone.x - dirX * trailLen, max(16f, clone.y + 84f - dirY * trailLen))
                    for (lineSign in listOf(-1f, 0f, 1f)) {
                        val perpOff = tr.len(18f) * lineSign
                        drawLine(
                            brush = Brush.linearGradient(
                                colors = listOf(Color.Transparent, (if (lineSign == 0f) laneColor else Color.White).copy(alpha = 0.55f)),
                                start = Offset(tailPt.x, tailPt.y + perpOff),
                                end = Offset(bodyMid.x, bodyMid.y + perpOff * 0.7f)
                            ),
                            start = Offset(tailPt.x, tailPt.y + perpOff),
                            end = Offset(bodyMid.x, bodyMid.y + perpOff * 0.7f),
                            strokeWidth = max(1.6f, tr.len(2.8f)),
                            cap = StrokeCap.Round
                        )
                    }

                    // Crisp speed-echo ghost right behind Yukina's REAL full-size body!
                    val pose = StickmanRig.computeFlyingKickPose(clone, worldTime)
                    val echoJoints = StickmanRig.buildSkeleton(
                        rootX = clone.x - dirX * 26f,
                        rootY = max(0f, clone.y - dirY * 26f),
                        facing = clone.facing,
                        scale = YUKINA_SCALE,
                        pose = pose,
                        swordLength = YUKINA_SWORD_LEN
                    )
                    with(CharacterRenderer) {
                        drawGhostSilhouette(
                            joints = echoJoints,
                            tr = tr,
                            color = (if (isOverhead) Color.White else SunsetGold).copy(alpha = 0.24f),
                            scale = YUKINA_SCALE
                        )
                    }

                    val joints = StickmanRig.buildSkeleton(
                        rootX = clone.x,
                        rootY = clone.y,
                        facing = clone.facing,
                        scale = YUKINA_SCALE,
                        pose = pose,
                        swordLength = YUKINA_SWORD_LEN
                    )
                    drawFlyingKickCloneFigure(clone, joints, tr, worldTime, alpha = 1.0f, isDiving = true, spriteBank = spriteBank)
                }

                FlyingKickPhase.RECOVERY -> {
                    val recP = (clone.timer / 0.08f).coerceIn(0f, 1f)
                    val alpha = (1f - recP).coerceIn(0f, 1f)
                    // Brief landing crouch fading out into crisp white-crimson shinobi smoke poof
                    val pose = StickmanRig.computeFlyingKickPose(clone, worldTime)
                    val joints = StickmanRig.buildSkeleton(
                        rootX = clone.x,
                        rootY = clone.y,
                        facing = clone.facing,
                        scale = YUKINA_SCALE,
                        pose = pose,
                        swordLength = YUKINA_SWORD_LEN
                    )
                    drawFlyingKickCloneFigure(clone, joints, tr, worldTime, alpha = alpha * 0.75f, isDiving = false, spriteBank = spriteBank)

                    val poofR = tr.len(24f + recP * 48f)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.72f * alpha),
                                laneColor.copy(alpha = 0.34f * alpha),
                                Color.Transparent
                            ),
                            center = Offset(curPt.x, curPt.y - tr.len(42f)),
                            radius = poofR
                        ),
                        radius = poofR,
                        center = Offset(curPt.x, curPt.y - tr.len(42f))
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

    /**
     * Renders an attacking member of Yukina's 100-Body Storm using her dedicated full-body
     * anime action sprites:
     * - OVERHEAD_DIVE: [AnimeSpriteBank.yukinaDiveKick] plunging downward in a flying kick pose
     * - SIDE_LOW_SWEEP: [AnimeSpriteBank.yukinaSideRun] coiling/stretching at the edge, then sprinting across!
     * Falls back cleanly to her articulated skeletal body when custom sprites are unavailable.
     */
    private fun DrawScope.drawFlyingKickCloneFigure(
        clone: FlyingKickClone,
        joints: SkeletonJoints,
        tr: WorldTransform,
        worldTime: Float,
        alpha: Float,
        isDiving: Boolean,
        telegraphProgress: Float = 0f,
        spriteBank: AnimeSpriteBank? = null
    ) {
        val isOverhead = clone.kickType == FlyingKickType.OVERHEAD_DIVE
        val actionSprite = if (isOverhead) spriteBank?.yukinaDiveKick else spriteBank?.yukinaSideRun

        if (actionSprite != null) {
            val anchor = tr.toScreen(clone.x, clone.y)
            val baseSizePx = tr.len(if (isOverhead) 184f else 178f)
            val strideOsc = sin(worldTime * 28f + clone.index * 1.7f)

            val scaleXLocal: Float
            val scaleYLocal: Float
            val tiltDeg: Float
            val liftPx: Float

            if (isOverhead) {
                // Full-body straight-down vertical diving kick (dik yukarıdan aşağıya, not diagonal!)
                val coil = if (!isDiving) sin(telegraphProgress * PI.toFloat()) else 0f
                scaleXLocal = 1.0f - coil * 0.08f
                scaleYLocal = 1.0f - coil * 0.08f
                // Rotate sprite clockwise so body & kicking leg point straight vertically downward
                tiltDeg = if (isDiving) 28f else 12f - 8f * coil
                liftPx = if (isDiving) tr.len(72f) else tr.len(76f)
            } else if (!isDiving && clone.phase == FlyingKickPhase.TELEGRAPH) {
                // Edge stretch / wind-up coil before bursting into a full-speed sprint!
                val stretch = sin(telegraphProgress * PI.toFloat())
                scaleXLocal = 0.90f + 0.14f * (1f - stretch)
                scaleYLocal = 0.80f + 0.10f * (1f - stretch)
                tiltDeg = -10f * stretch
                liftPx = tr.len(62f)
            } else {
                // Dynamic 60 FPS shinobi sprint: energetic stride bob + micro forward lean pulse!
                val bob = kotlin.math.abs(strideOsc) * tr.len(9f)
                scaleXLocal = 1.03f + strideOsc * 0.035f
                scaleYLocal = 0.97f - strideOsc * 0.03f
                tiltDeg = 4f + strideOsc * 3.5f
                liftPx = tr.len(72f) + bob
            }

            val drawW = (baseSizePx * scaleXLocal).roundToInt().coerceAtLeast(16)
            val drawH = (baseSizePx * scaleYLocal).roundToInt().coerceAtLeast(16)

            withTransform({
                translate(anchor.x, anchor.y - liftPx)
                scale(scaleX = if (clone.facing < 0f) -1f else 1f, scaleY = 1f, pivot = Offset.Zero)
                rotate(degrees = tiltDeg, pivot = Offset.Zero)
            }) {
                drawImage(
                    image = actionSprite,
                    dstOffset = IntOffset(-drawW / 2, -drawH / 2),
                    dstSize = IntSize(drawW, drawH),
                    alpha = alpha.coerceIn(0f, 1f),
                    filterQuality = FilterQuality.Medium
                )
            }
            return
        }

        val wave = sin(worldTime * 22f + clone.index)

        // Multi-node flowing crimson waist obi sash trailing naturally behind Yukina's fallback rig!
        val sashNodes = List(6) { idx ->
            val step = idx.toFloat()
            if (isOverhead && isDiving) {
                ScarfNode(
                    x = joints.pelvis.x - clone.facing * (6f + step * 8f) + sin(worldTime * 18f + step) * 4f,
                    y = joints.pelvis.y + 4f + step * 16f
                )
            } else {
                ScarfNode(
                    x = joints.pelvis.x - clone.facing * (6f + step * 15f),
                    y = max(14f, joints.pelvis.y + 4f + sin(worldTime * 26f + step * 0.9f + wave) * 6f)
                )
            }
        }
        with(CharacterRenderer) {
            drawFlowingRibbon(
                nodes = sashNodes,
                tr = tr,
                baseWidth = tr.len(13.5f),
                fillColor = ObiCrimson.copy(alpha = alpha),
                highlightColor = ObiCrimsonBright.copy(alpha = alpha)
            )
        }

        // Procedural/skeletal fallback without weapon blocking the kick/sprint silhouette
        if (spriteBank != null && spriteBank.hasYukinaRig) {
            drawAnimeKunoichiRig(
                spriteBank = spriteBank,
                joints = joints,
                facing = clone.facing,
                tr = tr,
                scale = YUKINA_SCALE,
                hurtFlash = false,
                alpha = alpha,
                isClone = false,
                aggressiveFace = isDiving,
                drawWeapon = false
            )
        } else {
            drawKunoichiBody(
                joints = joints,
                facing = clone.facing,
                tr = tr,
                worldTime = worldTime,
                scale = YUKINA_SCALE,
                hurtFlash = false,
                alpha = alpha,
                isClone = false,
                swordEdgeColor = Color(0xFFFFE5EC),
                swordAccentGlow = ObiCrimsonBright,
                drawWeapon = false
            )
        }
    }

    /**
     * Hand-drawn 2D anime modular skeletal rig for Beyaz Gölge Yukina, her Phase 2 Twin Clone,
     * and active Phase 3 100-Body Storm attackers.
     */
    private fun DrawScope.drawAnimeKunoichiRig(
        spriteBank: AnimeSpriteBank,
        joints: SkeletonJoints,
        facing: Float,
        tr: WorldTransform,
        scale: Float,
        hurtFlash: Boolean,
        alpha: Float,
        isClone: Boolean,
        aggressiveFace: Boolean,
        drawWeapon: Boolean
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

        val frontFilter = if (isClone) AnimeBoneDrawer.twinCloneFilter else null
        val headBmp = if (aggressiveFace) {
            spriteBank.yukinaHeadAttack ?: spriteBank.yukinaHeadIdle
        } else {
            spriteBank.yukinaHeadIdle
        }

        // Torso-aligned anatomical frame (neck -> pelvis down axis, facing-aligned forward perpendicular)
        val spineDx = pPelvis.x - pNeck.x
        val spineDy = pPelvis.y - pNeck.y
        val spineLen = hypot(spineDx, spineDy).coerceAtLeast(1f)
        val downX = spineDx / spineLen
        val downY = spineDy / spineLen
        val fwdX = downY * facing
        val fwdY = -downX * facing

        // Seat front shoulder right at the sleeveless shoulder cap cutout and back shoulder at the far edge
        val pFrontShoulder = Offset(
            pNeck.x + downX * (spineLen * 0.08f) - fwdX * tr.len(15.8f * scale),
            pNeck.y + downY * (spineLen * 0.08f) - fwdY * tr.len(15.8f * scale)
        )
        val pBackShoulder = Offset(
            pNeck.x + downX * (spineLen * 0.11f) + fwdX * tr.len(7.5f * scale),
            pNeck.y + downY * (spineLen * 0.11f) + fwdY * tr.len(7.5f * scale)
        )
        val frontDeltaX = pFrontShoulder.x - pNeck.x
        val frontDeltaY = pFrontShoulder.y - pNeck.y
        val backDeltaX = pBackShoulder.x - pNeck.x
        val backDeltaY = pBackShoulder.y - pNeck.y

        // Keep both upper arm and forearm at natural athletic proportions while seating cleanly into shoulder sockets
        val pFElbowAdj = Offset(
            pFElbow.x + frontDeltaX * 0.78f,
            pFElbow.y + frontDeltaY * 0.78f
        )
        val pFHandAdj = Offset(
            pFHand.x + frontDeltaX * 0.52f,
            pFHand.y + frontDeltaY * 0.52f
        )
        val pSwordHiltAdj = Offset(
            pSwordHilt.x + frontDeltaX * 0.52f,
            pSwordHilt.y + frontDeltaY * 0.52f
        )
        val pSwordTipAdj = Offset(
            pSwordTip.x + frontDeltaX * 0.52f,
            pSwordTip.y + frontDeltaY * 0.52f
        )

        val backHandOnSword = hypot(joints.backHand.x - joints.swordHilt.x, joints.backHand.y - joints.swordHilt.y) <= 22f * scale
        val pBElbowAdj = if (backHandOnSword) {
            Offset(pBElbow.x + backDeltaX * 0.50f, pBElbow.y + backDeltaY * 0.50f)
        } else {
            Offset(pBElbow.x + backDeltaX * 0.72f, pBElbow.y + backDeltaY * 0.72f)
        }
        val pBHandAdj = if (backHandOnSword) {
            Offset(pBHand.x + frontDeltaX * 0.52f, pBHand.y + frontDeltaY * 0.52f)
        } else {
            Offset(pBHand.x + backDeltaX * 0.55f, pBHand.y + backDeltaY * 0.55f)
        }

        // Tuck hip anchors slightly under the white tunic skirt hem so both thighs emerge seamlessly
        val pBackHip = Offset(
            pPelvis.x - downX * tr.len(2.0f * scale) - fwdX * tr.len(2.0f * scale),
            pPelvis.y - downY * tr.len(2.0f * scale) - fwdY * tr.len(2.0f * scale)
        )
        val pFrontHip = Offset(
            pPelvis.x - downX * tr.len(3.0f * scale) + fwdX * tr.len(2.0f * scale),
            pPelvis.y - downY * tr.len(3.0f * scale) + fwdY * tr.len(2.0f * scale)
        )

        with(AnimeBoneDrawer) {
            // 1. Back Leg (tucked naturally beneath the white tunic skirt)
            spriteBank.yukinaThigh?.let {
                drawBoneSprite(it, pBackHip, pBKnee, facing, thicknessScale = 1.04f, overlapRatio = 0.16f, alpha = alpha, hurtFlash = hurtFlash, colorFilterOverride = backLimbDepthFilter)
            }
            spriteBank.yukinaShin?.let {
                drawBoneSprite(it, pBKnee, pBFoot, facing, thicknessScale = 1.02f, overlapRatio = 0.15f, alpha = alpha, hurtFlash = hurtFlash, colorFilterOverride = backLimbDepthFilter)
            }
            // 2. Front Leg (drawn BEFORE torso so the white tunic skirt drapes cleanly OVER both thighs!)
            spriteBank.yukinaThigh?.let {
                drawBoneSprite(it, pFrontHip, pFKnee, facing, thicknessScale = 1.06f, overlapRatio = 0.16f, alpha = alpha, hurtFlash = hurtFlash, colorFilterOverride = frontFilter)
            }
            spriteBank.yukinaShin?.let {
                drawBoneSprite(it, pFKnee, pFFoot, facing, thicknessScale = 1.04f, overlapRatio = 0.15f, alpha = alpha, hurtFlash = hurtFlash, colorFilterOverride = frontFilter)
            }
            // 3. Back Arm (full balanced athletic proportions matching front arm, anchored cleanly at far shoulder)
            spriteBank.yukinaUpperArm?.let {
                drawBoneSprite(it, pBackShoulder, pBElbowAdj, facing, thicknessScale = 0.90f, overlapRatio = 0.15f, alpha = alpha, hurtFlash = hurtFlash, colorFilterOverride = backLimbDepthFilter)
            }
            spriteBank.yukinaForearm?.let {
                drawBoneSprite(it, pBElbowAdj, pBHandAdj, facing, thicknessScale = 0.88f, overlapRatio = 0.13f, alpha = alpha, hurtFlash = hurtFlash, colorFilterOverride = backLimbDepthFilter)
            }
            // 4. Pearl-White Tunic + Vivid Crimson Obi Torso (drapes naturally over both thighs)
            spriteBank.yukinaTorso?.let {
                drawBoneSprite(it, pNeck, pPelvis, facing, thicknessScale = 1.24f, overlapRatio = 0.17f, alpha = alpha, hurtFlash = hurtFlash, colorFilterOverride = frontFilter)
            }
            // 5. Masked Kunoichi Head + Sweeping Obsidian High Ponytail (balanced 51f height so head never overwhelms body)
            headBmp?.let {
                drawHeadSprite(
                    bitmap = it,
                    neckPos = pNeck,
                    headPos = pHead,
                    facing = facing,
                    heightPx = tr.len(51f * scale),
                    alpha = alpha,
                    hurtFlash = hurtFlash,
                    colorFilterOverride = frontFilter,
                    offsetXLocalPx = -tr.len(2.0f * scale),
                    offsetYLocalPx = -tr.len(1.5f * scale)
                )
            }
            // 6. Sleek Silver-White Ninjato Blade (proportioned cleanly to Yukina's 1.0f frame!)
            if (drawWeapon) {
                spriteBank.yukinaNinjato?.let {
                    drawBoneSprite(
                        bitmap = it,
                        a = pSwordHiltAdj,
                        b = pSwordTipAdj,
                        facing = facing,
                        thicknessScale = 0.80f,
                        overlapRatio = 0.08f,
                        horizontalBoneAxis = true,
                        handlePivotFrac = 0.28f,
                        alpha = alpha,
                        hurtFlash = hurtFlash,
                        colorFilterOverride = frontFilter
                    )
                }
            }
            // 7. Front Sword Arm (anchored cleanly right inside the sleeveless near shoulder opening)
            spriteBank.yukinaUpperArm?.let {
                drawBoneSprite(it, pFrontShoulder, pFElbowAdj, facing, thicknessScale = 0.92f, overlapRatio = 0.20f, alpha = alpha, hurtFlash = hurtFlash, colorFilterOverride = frontFilter)
            }
            spriteBank.yukinaForearm?.let {
                drawBoneSprite(it, pFElbowAdj, pFHandAdj, facing, thicknessScale = 0.86f, overlapRatio = 0.13f, alpha = alpha, hurtFlash = hurtFlash, colorFilterOverride = frontFilter)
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

            // 9. Compact Sleek Silver-White Ninjato blade
            if (drawWeapon) {
                drawDetailedKatana(
                    hilt = pSwordHilt,
                    tip = pSwordTip,
                    thickness = tr.len(3.8f * scale),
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
