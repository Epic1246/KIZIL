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
import kotlin.math.sin

/**
 * Renders Boss 5 (Final Boss) — Kozmik Varlık Astralis (Alien X-inspired Starfield Entity):
 * - Modular 2D cosmic starfield sprites ([AnimeSpriteBank.hasCosmicRig]) + procedural obsidian-starfield fallback
 * - Dynamic colossal scaling in Phase 3 (up to 3.15x giant scale) with ground stomp crush zone & breather steam
 * - Phase 4 scrolling randomly-generated crimson laser-bar maze ("kızıl çubuklar"), fixed roaring left beam & exit portal
 * - Phase 5 swirling dimensional rift portals unleashing randomized previous bosses while Astralis watches from above
 */
internal object CosmicRenderer {

    const val COSMIC_BASE_SCALE = 1.16f
    const val COSMIC_SWORD_LEN = 192f

    private val CosmicObsidian = Color(0xFF0A0D1C)
    private val CosmicDeepBlue = Color(0xFF1A2552)
    private val CosmicCyan = Color(0xFF8BEFFF)
    private val CosmicViolet = Color(0xFFA26BFF)
    private val CosmicStarWhite = Color(0xFFF6FCFF)
    private val CrimsonLaserCore = Color(0xFFFFE6EA)
    private val CrimsonLaserMid = Color(0xFFFF2448)
    private val CrimsonLaserGlow = Color(0xFFCC0026)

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

        // Vertical cosmic crush shaft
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

        // Ground danger footprint ellipse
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
     * Draws Phase 4's randomly-generated crimson laser-rod maze ("kızıl çubuklar"),
     * the Golden Exit Portal on the right edge, and the FIXED roaring Left Cosmic Death Beam.
     */
    fun DrawScope.drawCosmicCrimsonMaze(
        snapshot: CombatSnapshot,
        tr: WorldTransform
    ) {
        if (snapshot.bossType != BossType.COSMIC_ENTITY || !snapshot.cosmic.mazeActive) return
        val c = snapshot.cosmic
        val wt = snapshot.worldTime
        val pulse = 0.82f + 0.18f * sin(wt * 22f)
        val cellSize = c.mazeCellSize
        val mazeW = c.mazeCols * cellSize
        val mazeH = c.mazeRows * cellSize

        val mazeTopLeft = tr.toScreen(c.mazeOriginX, c.mazeOriginY + mazeH)
        val mazeBottomRight = tr.toScreen(c.mazeOriginX + mazeW, c.mazeOriginY)

        // 1. Translucent dark astral grid backdrop behind the crimson maze so bright corridors pop!
        drawRect(
            color = Color(0xFF0A0C1B).copy(alpha = 0.56f),
            topLeft = mazeTopLeft,
            size = Size(
                (mazeBottomRight.x - mazeTopLeft.x).coerceAtLeast(1f),
                (mazeBottomRight.y - mazeTopLeft.y).coerceAtLeast(1f)
            )
        )

        // Subtle starlight corridor guide tiles
        for (row in 0 until c.mazeRows) {
            for (col in 0 until c.mazeCols) {
                val wx0 = c.mazeOriginX + col * cellSize
                val wy0 = c.mazeOriginY + row * cellSize
                val pTL = tr.toScreen(wx0, wy0 + cellSize)
                val pBR = tr.toScreen(wx0 + cellSize, wy0)
                val isPlayerCell = col == c.mazePlayerCol && row == c.mazePlayerRow
                val isExitCell = col == c.mazeCols - 1 && row == c.mazeExitRow
                if (isPlayerCell) {
                    drawRect(
                        color = CosmicCyan.copy(alpha = 0.14f),
                        topLeft = pTL,
                        size = Size(pBR.x - pTL.x, pBR.y - pTL.y)
                    )
                } else if (isExitCell) {
                    drawRect(
                        color = SunsetGold.copy(alpha = 0.24f * pulse),
                        topLeft = pTL,
                        size = Size(pBR.x - pTL.x, pBR.y - pTL.y)
                    )
                }
            }
        }

        // 2. Glowing Golden Exit Portal on the rightmost exit cell!
        val exitCenter = tr.toScreen(
            c.mazeOriginX + (c.mazeCols - 0.5f) * cellSize,
            c.mazeOriginY + (c.mazeExitRow + 0.5f) * cellSize
        )
        val portalR = tr.len(cellSize * 0.44f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.92f),
                    SunsetGold.copy(alpha = 0.85f),
                    CosmicCyan.copy(alpha = 0.35f),
                    Color.Transparent
                ),
                center = exitCenter,
                radius = portalR * 1.45f
            ),
            radius = portalR * 1.45f,
            center = exitCenter
        )
        drawCircle(
            color = SunsetGold.copy(alpha = 0.95f),
            radius = portalR * (0.85f + 0.12f * sin(wt * 8f)),
            center = exitCenter,
            style = Stroke(width = tr.len(5.5f))
        )
        drawCircle(
            color = Color.White,
            radius = portalR * 0.45f,
            center = exitCenter,
            style = Stroke(width = tr.len(3.0f))
        )

        // 3. Crimson Laser Rods ("Kızıl Çubuklar") for every solid maze wall!
        val outerW = tr.len(17f)
        val midW = tr.len(9.5f)
        val coreW = tr.len(3.6f)
        val nodeR = tr.len(7.5f)

        fun drawCrimsonRod(ax: Float, ay: Float, bx: Float, by: Float) {
            val s = tr.toScreen(ax, ay)
            val e = tr.toScreen(bx, by)
            drawLine(CrimsonLaserGlow.copy(alpha = 0.45f * pulse), s, e, strokeWidth = outerW, cap = StrokeCap.Round)
            drawLine(CrimsonLaserMid.copy(alpha = 0.94f), s, e, strokeWidth = midW, cap = StrokeCap.Round)
            drawLine(CrimsonLaserCore.copy(alpha = 0.96f), s, e, strokeWidth = coreW, cap = StrokeCap.Round)
        }

        for (cell in c.mazeCells) {
            val x0 = c.mazeOriginX + cell.col * cellSize
            val y0 = c.mazeOriginY + cell.row * cellSize
            val x1 = x0 + cellSize
            val y1 = y0 + cellSize

            // Draw top & right walls for all cells, plus outer bottom (row==0) & outer left (col==0) to avoid double-drawing
            if (cell.wallTop) drawCrimsonRod(x0, y1, x1, y1)
            if (cell.wallRight) drawCrimsonRod(x1, y0, x1, y1)
            if (cell.row == 0 && cell.wallBottom) drawCrimsonRod(x0, y0, x1, y0)
            if (cell.col == 0 && cell.wallLeft) drawCrimsonRod(x0, y0, x0, y1)
        }

        // Glowing ruby corner nodes at maze lattice intersections
        for (row in 0..c.mazeRows) {
            for (col in 0..c.mazeCols) {
                val pt = tr.toScreen(c.mazeOriginX + col * cellSize, c.mazeOriginY + row * cellSize)
                drawCircle(CrimsonLaserMid.copy(alpha = 0.85f), radius = nodeR, center = pt)
                drawCircle(CrimsonLaserCore, radius = nodeR * 0.42f, center = pt)
            }
        }

        // 4. FIXED ROARING LEFT COSMIC DEATH BEAM (maze & Hero drift leftward straight into this!)
        val beamCenterX = tr.toScreen(c.mazeBeamWorldX, 0f).x
        val beamHalfW = tr.len(CombatEngine.COSMIC_MAZE_BEAM_HALF_WIDTH)
        val beamLeftEdge = (beamCenterX - beamHalfW * 2.2f).coerceAtMost(0f)
        // Blazing crimson-violet annihilation zone left of the beam
        drawRect(
            brush = Brush.horizontalGradient(
                colors = listOf(
                    Color(0xFF450012).copy(alpha = 0.88f),
                    CrimsonLaserGlow.copy(alpha = 0.72f * pulse),
                    CrimsonLaserMid.copy(alpha = 0.96f),
                    CrimsonLaserCore,
                    CrimsonLaserMid.copy(alpha = 0.55f),
                    Color.Transparent
                ),
                startX = beamLeftEdge,
                endX = beamCenterX + beamHalfW * 1.45f
            ),
            topLeft = Offset(beamLeftEdge, 0f),
            size = Size((beamCenterX + beamHalfW * 1.45f - beamLeftEdge).coerceAtLeast(1f), size.height)
        )
        // White-hot vertical lethal beam spine
        drawLine(
            color = Color.White.copy(alpha = 0.95f),
            start = Offset(beamCenterX + beamHalfW * 0.2f, 0f),
            end = Offset(beamCenterX + beamHalfW * 0.2f, size.height),
            strokeWidth = tr.len(14f) * pulse
        )
        // Crackling energy arcs rippling along the beam's leading right edge
        val edgeX = beamCenterX + beamHalfW
        for (i in 0..9) {
            val yFrac = ((i * 0.11f + wt * 0.85f) % 1.0f)
            val py = yFrac * size.height
            val jitterX = sin(wt * 42f + i * 2.1f) * tr.len(12f)
            drawCircle(
                color = CrimsonLaserCore.copy(alpha = 0.85f),
                radius = tr.len(8f) * pulse,
                center = Offset(edgeX + jitterX, py)
            )
        }
    }

    /** Draws Phase 5's swirling violet-cyan Dimensional Rift Portal behind the summoned boss! */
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
        val rx = tr.len(76f * open)
        val ry = tr.len(134f * open)
        val pulse = 0.85f + 0.15f * sin(wt * 14f)

        // Outer cosmic nebula glow
        drawOval(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFF0A061C).copy(alpha = 0.92f * open),
                    ArcaneViolet.copy(alpha = 0.65f * open),
                    CosmicCyan.copy(alpha = 0.36f * open),
                    Color.Transparent
                ),
                center = center,
                radius = ry * 1.4f
            ),
            topLeft = Offset(center.x - rx * 1.5f, center.y - ry * 1.35f),
            size = Size(rx * 3.0f, ry * 2.7f)
        )

        // Swirling dimensional rings
        for (ring in 0..2) {
            val scaleF = 1f - ring * 0.22f
            val color = when (ring) {
                0 -> CosmicCyan.copy(alpha = 0.88f * open * pulse)
                1 -> ArcaneViolet.copy(alpha = 0.92f * open)
                else -> Color.White.copy(alpha = 0.90f * open)
            }
            withTransform({
                translate(center.x, center.y)
                rotate(degrees = (if (ring % 2 == 0) 1f else -1f) * wt * (42f + ring * 22f), pivot = Offset.Zero)
            }) {
                drawOval(
                    color = color,
                    topLeft = Offset(-rx * scaleF, -ry * scaleF),
                    size = Size(rx * 2f * scaleF, ry * 2f * scaleF),
                    style = Stroke(width = tr.len(4.5f - ring * 1.0f))
                )
            }
        }

        // Orbiting dimensional star shards
        for (i in 0 until 8) {
            val ang = wt * 3.2f + i * (2f * PI.toFloat() / 8f)
            val sx = center.x + cos(ang) * rx * 1.08f
            val sy = center.y + sin(ang) * ry * 1.04f
            drawCircle(
                color = if (i % 2 == 0) CosmicCyan else Color.White,
                radius = tr.len(4.2f * open),
                center = Offset(sx, sy)
            )
        }
    }

    /** Renders Kozmik Varlık Astralis (supports both normal duel scale and 3.15x colossal Phase 3 giant scale!). */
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

        // 1. Alien X Cosmic Starlight Halo Aura behind Astralis
        val auraR = tr.len(138f * scale)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    CosmicCyan.copy(alpha = 0.30f * alpha * pulse),
                    CosmicViolet.copy(alpha = 0.22f * alpha * pulse),
                    Color.Transparent
                ),
                center = bodyCenter,
                radius = auraR
            ),
            radius = auraR,
            center = bodyCenter
        )

        // 2. Orbiting Galactic Ring behind torso (subtle cosmic majesty)
        val orbitRx = tr.len(72f * scale)
        val orbitRy = tr.len(19f * scale)
        withTransform({
            translate(bodyCenter.x, bodyCenter.y)
            rotate(degrees = -16f * boss.facing + sin(worldTime * 1.8f) * 4f, pivot = Offset.Zero)
        }) {
            drawOval(
                color = CosmicCyan.copy(alpha = 0.42f * alpha * pulse),
                topLeft = Offset(-orbitRx, -orbitRy),
                size = Size(orbitRx * 2f, orbitRy * 2f),
                style = Stroke(width = tr.len(2.8f * scale.coerceAtMost(2.0f)))
            )
        }

        // 3. Character Rig: Modular 2D Alien X Sprites OR Procedural Cosmic Starfield Fallback
        if (spriteBank != null && spriteBank.hasCosmicRig) {
            drawAnimeCosmicRig(
                spriteBank = spriteBank,
                joints = joints,
                facing = boss.facing,
                tr = tr,
                scale = scale,
                alpha = alpha,
                hurtFlash = hurtFlash,
                showSword = boss.action != BossAction.COSMIC_GIANT_STOMP &&
                    boss.action != BossAction.COSMIC_GIANT_BREATHER &&
                    boss.action != BossAction.COSMIC_MAZE_ACTIVE
            )
        } else {
            drawProceduralCosmicBody(
                joints = joints,
                facing = boss.facing,
                tr = tr,
                scale = scale,
                alpha = alpha,
                hurtFlash = hurtFlash,
                worldTime = worldTime,
                showSword = boss.action != BossAction.COSMIC_GIANT_STOMP &&
                    boss.action != BossAction.COSMIC_GIANT_BREATHER &&
                    boss.action != BossAction.COSMIC_MAZE_ACTIVE
            )
        }

        // 4. Live Twinkling Cosmic Stars Overlay across Astralis's silhouette!
        for (i in 0 until 7) {
            val twinkle = 0.35f + 0.65f * sin(worldTime * (4.5f + i * 1.1f) + i * 2.3f).coerceIn(0f, 1f)
            val ox = cos(i * 1.9f + worldTime * 0.4f) * tr.len(24f * scale)
            val oy = sin(i * 2.4f + worldTime * 0.35f) * tr.len(42f * scale)
            val sp = Offset(bodyCenter.x + ox, bodyCenter.y + oy)
            val r = tr.len((2.6f + (i % 3) * 1.1f) * scale.coerceAtMost(1.8f)) * twinkle
            drawCircle(CosmicStarWhite.copy(alpha = 0.90f * twinkle * alpha), radius = r, center = sp)
            drawLine(
                color = CosmicCyan.copy(alpha = 0.72f * twinkle * alpha),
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

        // 5. Phase 3 Rare Breather panting cosmic steam rings so player spots the punish window instantly!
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

        // 6. Stagger Orbiting Cosmic Stars (both 1.25s parry stagger and 10s Phase 5 finale stagger!)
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
            // 3. Alien X Starfield Torso
            spriteBank.cosmicTorso?.let {
                drawBoneSprite(it, pNeck, pPelvis, facing, thicknessScale = 1.14f, overlapRatio = 0.18f, alpha = alpha, hurtFlash = hurtFlash)
            }
            // 4. Front Leg
            spriteBank.cosmicThigh?.let {
                drawBoneSprite(it, pPelvis, pFKnee, facing, thicknessScale = 1.10f, overlapRatio = 0.16f, alpha = alpha, hurtFlash = hurtFlash)
            }
            spriteBank.cosmicShin?.let {
                drawBoneSprite(it, pFKnee, pFFoot, facing, thicknessScale = 1.04f, overlapRatio = 0.15f, alpha = alpha, hurtFlash = hurtFlash)
            }
            // 5. Giant Curved Galaxy Greatsword
            if (showSword) {
                spriteBank.cosmicBlade?.let {
                    drawBoneSprite(
                        bitmap = it,
                        a = pSwordHilt,
                        b = pSwordTip,
                        facing = facing,
                        thicknessScale = 1.24f,
                        overlapRatio = 0.06f,
                        horizontalBoneAxis = true,
                        handlePivotFrac = 0.21f,
                        alpha = alpha,
                        hurtFlash = hurtFlash
                    )
                }
            }
            // 6. Alien X 3-Horn Cosmic Head with Glowing Cyan Eyes
            spriteBank.cosmicHead?.let { headBmp ->
                drawHeadSprite(
                    bitmap = headBmp,
                    neckPos = pNeck,
                    headPos = pHead,
                    facing = facing,
                    heightPx = tr.len(54f * scale),
                    alpha = alpha,
                    hurtFlash = hurtFlash,
                    offsetYLocalPx = -tr.len(7f * scale)
                )
            }
            // 7. Front Arm (holding Giant Galaxy Sword)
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
        worldTime: Float,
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

        // Torso
        val pNeck = tr.toScreen(joints.neck)
        val pPelvis = tr.toScreen(joints.pelvis)
        drawLine(rim, pNeck, pPelvis, strokeWidth = tr.len(34f * scale), cap = StrokeCap.Round)
        drawLine(fill.copy(alpha = alpha), pNeck, pPelvis, strokeWidth = tr.len(29f * scale), cap = StrokeCap.Round)

        limb(joints.pelvis, joints.frontKnee)
        limb(joints.frontKnee, joints.frontFoot)

        // Giant Galaxy Sword
        if (showSword) {
            val sH = tr.toScreen(joints.swordHilt)
            val sT = tr.toScreen(joints.swordTip)
            drawLine(CosmicViolet.copy(alpha = 0.65f * alpha), sH, sT, strokeWidth = tr.len(20f * scale), cap = StrokeCap.Round)
            drawLine(CosmicDeepBlue.copy(alpha = alpha), sH, sT, strokeWidth = tr.len(12f * scale), cap = StrokeCap.Round)
            drawLine(CosmicCyan.copy(alpha = 0.95f * alpha), sH, sT, strokeWidth = tr.len(4f * scale), cap = StrokeCap.Round)
        }

        // Alien X Head + 3 Crown Horns + Glowing Almond Eyes
        val pHead = tr.toScreen(joints.head)
        val hr = tr.len(20f * scale)
        drawCircle(rim, radius = hr + 2.5f, center = pHead)
        drawCircle(fill.copy(alpha = alpha), radius = hr, center = pHead)
        reusableCrownPath.rewind()
        reusableCrownPath.moveTo(pHead.x - hr * 0.7f, pHead.y - hr * 0.5f)
        reusableCrownPath.lineTo(pHead.x - hr * 1.15f, pHead.y - hr * 1.7f)
        reusableCrownPath.lineTo(pHead.x - hr * 0.25f, pHead.y - hr * 0.85f)
        reusableCrownPath.lineTo(pHead.x, pHead.y - hr * 2.0f)
        reusableCrownPath.lineTo(pHead.x + hr * 0.30f, pHead.y - hr * 0.85f)
        reusableCrownPath.lineTo(pHead.x + hr * 1.10f, pHead.y - hr * 1.65f)
        reusableCrownPath.lineTo(pHead.x + hr * 0.68f, pHead.y - hr * 0.45f)
        reusableCrownPath.close()
        drawPath(reusableCrownPath, fill.copy(alpha = alpha))
        drawPath(reusableCrownPath, rim, style = Stroke(width = 2.4f))

        // Glowing cyan eyes
        val eyeY = pHead.y - hr * 0.08f
        drawOval(
            color = CosmicCyan.copy(alpha = alpha),
            topLeft = Offset(pHead.x + facing * hr * 0.14f - hr * 0.24f, eyeY - hr * 0.12f),
            size = Size(hr * 0.48f, hr * 0.24f)
        )

        limb(joints.neck, joints.frontElbow)
        limb(joints.frontElbow, joints.frontHand)
    }
}
