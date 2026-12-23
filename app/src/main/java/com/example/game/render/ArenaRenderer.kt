package com.example.game.render

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.example.game.model.*
import com.example.ui.theme.*
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

object ArenaRenderer {

    /**
     * Converts world coordinates into screen coordinates with dynamic close-up framing.
     * Characters stand at ~55-64% of viewport height in close-up duel framing.
     */
    private class WorldTransform(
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

    fun DrawScope.renderArena(
        snapshot: CombatSnapshot,
        backdropBitmap: ImageBitmap?
    ) {
        val tr = WorldTransform(size.width, size.height, snapshot.camera)

        // 1. Atmospheric Sunset Backdrop (generated painterly art + parallax + Phase 2 eclipse tint)
        drawSunsetBackdrop(snapshot, backdropBitmap, tr)

        // 2. Ambient Rising Sunset Embers (behind fighters)
        drawParticles(snapshot.ambientEmbers, tr, alphaScale = 0.72f)

        // 3. Stone Terrace Ground Glow & Contact Reflections
        drawGroundFloor(snapshot, tr)

        // 4. Slow-Mo Speedlines & Dramatic Contrast Dimming behind duelists
        if (snapshot.slowMoOverlayAlpha > 0.01f) {
            drawSlowMoBackdrop(snapshot.slowMoOverlayAlpha, snapshot.worldTime)
        }

        // 5. Boss Telegraph Auras (Unblockable crimson ground surge / Sky-leap drop target)
        drawBossTelegraphAuras(snapshot, tr)

        // 6. Slash Ribbon Trails
        drawSlashRibbon(snapshot.bossTrail, tr)
        drawSlashRibbon(snapshot.playerTrail, tr)

        // 7. Boss 1 (Kızıl Ronin Karan) Skeletal Silhouette
        val bossPose = StickmanRig.computeBossPose(
            boss = snapshot.boss,
            worldTime = snapshot.worldTime,
            preset = snapshot.strikeTimingPreset
        )
        val bossJoints = StickmanRig.buildSkeleton(
            rootX = snapshot.boss.x,
            rootY = snapshot.boss.y,
            facing = snapshot.boss.facing,
            scale = 1.18f,
            pose = bossPose,
            swordLength = 152f
        )
        drawBossCharacter(snapshot.boss, bossJoints, tr, snapshot.worldTime)

        // 8. Hero Stickman Skeletal Silhouette (+ Dodge / SlowMo afterimages)
        val heroPose = StickmanRig.computePlayerPose(snapshot.player, snapshot.worldTime)
        val heroJoints = StickmanRig.buildSkeleton(
            rootX = snapshot.player.x,
            rootY = snapshot.player.y,
            facing = snapshot.player.facing,
            scale = 1.0f,
            pose = heroPose,
            swordLength = 114f
        )
        drawHeroCharacter(snapshot.player, heroJoints, tr, snapshot.worldTime)

        // 9. Ground Shockwaves (Sky-Leap Slam)
        drawShockwaves(snapshot.shockwaves, tr, snapshot.worldTime)

        // 10. Arcane Sunset Beam (Charging Orb + Targeting Line + Roaring Laser)
        drawArcaneBeam(snapshot.beam, tr, snapshot.worldTime)

        // 11. Pending -100ms Parry Grace Tension Ring
        snapshot.pendingImpact?.let { pending ->
            drawPendingImpactRing(pending, tr)
        }

        // 12. Combat Sparks & Dust Particles (foreground)
        drawParticles(snapshot.particles, tr, alphaScale = 1f)

        // 13. Full-Screen Cinematic Flashes, Damage Vignette & Subtle Zone Feedback
        drawScreenOverlays(snapshot)
    }

    private val brightSunsetFilter = ColorFilter.colorMatrix(
        ColorMatrix(
            floatArrayOf(
                1.26f, 0f, 0f, 0f, 38f,
                0f, 1.22f, 0f, 0f, 30f,
                0f, 0f, 1.12f, 0f, 20f,
                0f, 0f, 0f, 1f, 0f
            )
        )
    )

    private fun DrawScope.drawSunsetBackdrop(
        snapshot: CombatSnapshot,
        backdropBitmap: ImageBitmap?,
        tr: WorldTransform
    ) {
        if (backdropBitmap != null) {
            val parallaxX = (-snapshot.camera.x * 0.14f).toInt()
            val padX = (size.width * 0.08f).toInt()
            val padY = (size.height * 0.06f).toInt()
            drawImage(
                image = backdropBitmap,
                dstOffset = IntOffset(-padX + parallaxX, -padY),
                dstSize = IntSize(size.width.toInt() + padX * 2, size.height.toInt() + padY * 2),
                colorFilter = brightSunsetFilter
            )
        } else {
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(SunsetCrimson, SunsetEmberOrange, SunsetGold, SunsetPaleGold)
                )
            )
        }

        // Bright luminous golden sunset glow behind the duelists so silhouettes pop vividly
        val sunCenter = Offset(size.width * 0.5f - snapshot.camera.x * 0.08f, size.height * 0.44f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    SunsetPaleGold.copy(alpha = 0.40f),
                    SunsetGold.copy(alpha = 0.24f),
                    SunsetEmberOrange.copy(alpha = 0.10f),
                    Color.Transparent
                ),
                center = sunCenter,
                radius = size.height * 0.72f
            ),
            radius = size.height * 0.72f,
            center = sunCenter
        )

        // Phase 2 Crimson Eclipse tint (kept luminous and readable, not murky)
        val eclipse = snapshot.eclipseFactor
        if (eclipse > 0.01f) {
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF3A0A18).copy(alpha = 0.28f * eclipse),
                        Color(0xFFA61C2C).copy(alpha = 0.22f * eclipse),
                        Color(0xFF4A0E18).copy(alpha = 0.20f * eclipse)
                    )
                )
            )
            val eclipseRadius = size.height * 0.19f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        DuskDeepVoid.copy(alpha = 0.78f * eclipse),
                        DuskDeepVoid.copy(alpha = 0.55f * eclipse),
                        BossPhase2Flame.copy(alpha = 0.70f * eclipse),
                        Color.Transparent
                    ),
                    center = sunCenter,
                    radius = eclipseRadius * 1.45f
                ),
                radius = eclipseRadius * 1.45f,
                center = sunCenter
            )
        }

        // Light warm golden horizon mist so foreground silhouettes have crisp contrast
        drawRect(
            brush = Brush.verticalGradient(
                colorStops = arrayOf(
                    0.0f to DuskDeepVoid.copy(alpha = 0.10f),
                    0.40f to Color.Transparent,
                    0.76f to SunsetGold.copy(alpha = 0.22f),
                    1.0f to DuskDeepVoid.copy(alpha = 0.30f)
                )
            )
        )
    }

    private fun DrawScope.drawGroundFloor(snapshot: CombatSnapshot, tr: WorldTransform) {
        val groundY = tr.groundScreenY
        // Dark silhouetted ancient terrace stone floor
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color(0xFF1A0E16).copy(alpha = 0.92f),
                    DuskDeepVoid
                ),
                startY = groundY,
                endY = size.height
            ),
            topLeft = Offset(0f, groundY),
            size = Size(size.width, max(0f, size.height - groundY))
        )

        // Glowing sunset rim line along the stone edge
        drawLine(
            brush = Brush.horizontalGradient(
                colors = listOf(
                    SunsetCrimson.copy(alpha = 0.35f),
                    SunsetGold.copy(alpha = 0.85f),
                    SunsetEmberOrange.copy(alpha = 0.75f),
                    SunsetCrimson.copy(alpha = 0.35f)
                )
            ),
            start = Offset(0f, groundY),
            end = Offset(size.width, groundY),
            strokeWidth = 3f
        )

        // Contact shadows beneath Player & Boss
        drawContactShadow(tr.toScreen(snapshot.player.x, 0f), tr.len(42f), snapshot.player.y)
        drawContactShadow(tr.toScreen(snapshot.boss.x, 0f), tr.len(54f), snapshot.boss.y)
    }

    private fun DrawScope.drawContactShadow(center: Offset, radiusX: Float, heightAboveGround: Float) {
        val scale = (1f - heightAboveGround / 360f).coerceIn(0.25f, 1f)
        drawOval(
            color = Color.Black.copy(alpha = 0.62f * scale),
            topLeft = Offset(center.x - radiusX * scale, center.y - 6f * scale),
            size = Size(radiusX * 2f * scale, 12f * scale)
        )
    }

    private fun DrawScope.drawSlowMoBackdrop(alpha: Float, worldTime: Float) {
        // Dark cinematic focus veil
        drawRect(color = DuskDeepVoid.copy(alpha = 0.55f * alpha))

        // Dramatic radial anime speedlines
        val center = Offset(size.width * 0.5f, size.height * 0.5f)
        val outerR = hypot(size.width, size.height) * 0.68f
        val innerR = min(size.width, size.height) * 0.28f
        for (i in 0 until 28) {
            val angle = (i / 28f) * (PI * 2.0) + worldTime * 0.25
            val jitter = 0.85f + 0.3f * sin(i * 3.7f + worldTime * 12f)
            val start = Offset(
                center.x + (cos(angle) * innerR * jitter).toFloat(),
                center.y + (sin(angle) * innerR * jitter).toFloat()
            )
            val end = Offset(
                center.x + (cos(angle) * outerR).toFloat(),
                center.y + (sin(angle) * outerR).toFloat()
            )
            drawLine(
                color = SunsetGold.copy(alpha = 0.22f * alpha),
                start = start,
                end = end,
                strokeWidth = if (i % 3 == 0) 3.5f else 1.8f
            )
        }

        // Top & bottom cinematic widescreen letterbox bars
        val barH = size.height * 0.085f * alpha
        drawRect(color = Color.Black, topLeft = Offset.Zero, size = Size(size.width, barH))
        drawRect(color = Color.Black, topLeft = Offset(0f, size.height - barH), size = Size(size.width, barH))
    }

    // ------------------------------------------------------------------------
    // HERO CHARACTER RENDERING (Aesthetic Sunset Silhouette Stickman)
    // ------------------------------------------------------------------------

    private fun DrawScope.drawHeroCharacter(
        player: PlayerState,
        joints: SkeletonJoints,
        tr: WorldTransform,
        worldTime: Float
    ) {
        val silhouetteColor = if (player.hurtFlashTimer > 0f) UnblockableRed else DuskDeepVoid
        val rimColor = when {
            player.action == PlayerAction.PARRY_STANCE || player.action == PlayerAction.PARRY_SUCCESS -> ParryFlashGold
            player.action == PlayerAction.SLOWMO_COUNTER -> SunsetPaleGold
            player.iFramesTimer > 0f -> SunsetGold
            else -> SunsetEmberOrange.copy(alpha = 0.82f)
        }

        // Silhouette afterimages during dodge or slow-mo counter dash
        if (player.iFramesTimer > 0f || player.action == PlayerAction.SLOWMO_COUNTER) {
            for (ghost in 1..2) {
                val offsetWorldX = -player.vx * 0.025f * ghost
                val gJoints = StickmanRig.buildSkeleton(
                    rootX = player.x + offsetWorldX,
                    rootY = player.y,
                    facing = player.facing,
                    scale = 1.0f,
                    pose = StickmanRig.computePlayerPose(player, worldTime),
                    swordLength = 114f
                )
                drawSilhouetteSkeleton(
                    joints = gJoints,
                    tr = tr,
                    bodyColor = SunsetGold.copy(alpha = 0.22f / ghost),
                    rimColor = Color.Transparent,
                    scale = 1.0f
                )
            }
        }

        // Flowing crimson headband/scarf behind silhouette
        drawFlowingRibbon(
            nodes = player.scarf,
            tr = tr,
            baseWidth = tr.len(9f),
            fillColor = SunsetCrimson,
            highlightColor = SunsetEmberOrange.copy(alpha = 0.7f)
        )

        // Hero articulated tapered stickman body
        drawSilhouetteSkeleton(
            joints = joints,
            tr = tr,
            bodyColor = silhouetteColor,
            rimColor = rimColor,
            scale = 1.0f
        )

        // Glowing focused samurai eye slit
        val headCenter = tr.toScreen(joints.head)
        val headR = tr.len(13.5f)
        val eyeStart = Offset(headCenter.x + player.facing * headR * 0.22f, headCenter.y - headR * 0.05f)
        val eyeEnd = Offset(headCenter.x + player.facing * headR * 0.72f, headCenter.y - headR * 0.16f)
        drawLine(
            color = if (player.action == PlayerAction.PARRY_WHIFF) SunsetMutedText else SunsetGold,
            start = eyeStart,
            end = eyeEnd,
            strokeWidth = tr.len(2.8f),
            cap = StrokeCap.Round
        )

        // Sleek Katana blade
        drawKatana(
            hilt = tr.toScreen(joints.swordHilt),
            tip = tr.toScreen(joints.swordTip),
            thickness = tr.len(4.6f),
            edgeColor = if (player.action == PlayerAction.PARRY_STANCE || player.action == PlayerAction.SLOWMO_COUNTER) {
                SunsetPaleGold
            } else {
                SunsetGold.copy(alpha = 0.9f)
            }
        )

        // Active Parry Shield Arc Glow (brief, sharp steel gleam)
        if (player.action == PlayerAction.PARRY_STANCE || player.action == PlayerAction.PARRY_SUCCESS) {
            val mid = Offset(
                (tr.toScreen(joints.swordHilt).x + tr.toScreen(joints.swordTip).x) * 0.5f,
                (tr.toScreen(joints.swordHilt).y + tr.toScreen(joints.swordTip).y) * 0.5f
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(ParryFlashGold.copy(alpha = 0.55f), Color.Transparent),
                    center = mid,
                    radius = tr.len(54f)
                ),
                radius = tr.len(54f),
                center = mid
            )
        }
    }

    // ------------------------------------------------------------------------
    // BOSS 1 (KIZIL RONİN KARAN) RENDERING
    // ------------------------------------------------------------------------

    private fun DrawScope.drawBossCharacter(
        boss: BossState,
        joints: SkeletonJoints,
        tr: WorldTransform,
        worldTime: Float
    ) {
        val isPhase2 = boss.phase >= 2
        val bodyColor = if (boss.hurtFlashTimer > 0f) SunsetPaleGold.copy(alpha = 0.85f) else DuskDeepVoid
        val rimColor = when {
            boss.action == BossAction.UNBLOCKABLE_THRUST -> UnblockableRed
            boss.action == BossAction.ARCANE_BEAM -> ArcaneViolet
            isPhase2 -> BossPhase2Flame
            else -> SunsetGold.copy(alpha = 0.85f)
        }

        // Phase 2 blazing crimson-gold aura halo behind Boss
        if (isPhase2 && boss.action != BossAction.DEFEATED) {
            val auraCenter = tr.toScreen(joints.torsoMid)
            val pulse = 1f + 0.12f * sin(worldTime * 11f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        BossPhase2Flame.copy(alpha = 0.36f),
                        SunsetCrimson.copy(alpha = 0.16f),
                        Color.Transparent
                    ),
                    center = auraCenter,
                    radius = tr.len(115f * pulse)
                ),
                radius = tr.len(115f * pulse),
                center = auraCenter
            )
        }

        // Tattered Ronin War Cloak
        drawFlowingRibbon(
            nodes = boss.cloak,
            tr = tr,
            baseWidth = tr.len(22f),
            fillColor = Color(0xFF14070D),
            highlightColor = if (isPhase2) BossPhase2Flame.copy(alpha = 0.78f) else SunsetCrimson.copy(alpha = 0.65f)
        )

        // Boss articulated silhouette (broader, heavier 1.18x scale)
        drawSilhouetteSkeleton(
            joints = joints,
            tr = tr,
            bodyColor = bodyColor,
            rimColor = rimColor,
            scale = 1.24f
        )

        // Armored Samurai Shoulder Pauldron Silhouette
        val neckPos = tr.toScreen(joints.neck)
        val pauldronPath = Path().apply {
            moveTo(neckPos.x - boss.facing * tr.len(22f), neckPos.y - tr.len(6f))
            lineTo(neckPos.x + boss.facing * tr.len(18f), neckPos.y - tr.len(8f))
            lineTo(neckPos.x + boss.facing * tr.len(24f), neckPos.y + tr.len(10f))
            lineTo(neckPos.x - boss.facing * tr.len(26f), neckPos.y + tr.len(12f))
            close()
        }
        drawPath(pauldronPath, color = bodyColor)
        drawPath(pauldronPath, color = rimColor.copy(alpha = 0.75f), style = Stroke(width = 2.2f))

        // Iconic Horned Ronin Kabuto / Crescent Crest Helmet
        val headPos = tr.toScreen(joints.head)
        val headR = tr.len(15.5f)
        val hornPath = Path().apply {
            // Wide brimmed ronin crest + sweeping horns
            moveTo(headPos.x - tr.len(26f), headPos.y - headR * 0.25f)
            quadraticTo(headPos.x, headPos.y - headR * 1.45f, headPos.x + tr.len(26f), headPos.y - headR * 0.25f)
            lineTo(headPos.x + tr.len(16f), headPos.y - headR * 0.45f)
            lineTo(headPos.x - tr.len(16f), headPos.y - headR * 0.45f)
            close()
        }
        drawPath(hornPath, color = bodyColor)
        drawPath(hornPath, color = rimColor, style = Stroke(width = 2.4f))

        // Crescent horns rising above helmet
        val crestCenter = Offset(headPos.x + boss.facing * tr.len(3f), headPos.y - headR * 1.05f)
        val leftHorn = Offset(crestCenter.x - tr.len(15f), crestCenter.y - tr.len(18f))
        val rightHorn = Offset(crestCenter.x + tr.len(15f), crestCenter.y - tr.len(18f))
        drawLine(color = rimColor, start = crestCenter, end = leftHorn, strokeWidth = tr.len(3.4f), cap = StrokeCap.Round)
        drawLine(color = rimColor, start = crestCenter, end = rightHorn, strokeWidth = tr.len(3.4f), cap = StrokeCap.Round)

        // Piercing Glowing Ronin Eye
        val eyeColor = when {
            boss.action == BossAction.ARCANE_BEAM -> ArcaneViolet
            isPhase2 -> SunsetPaleGold
            else -> SunsetEmberOrange
        }
        drawLine(
            color = eyeColor,
            start = Offset(headPos.x + boss.facing * headR * 0.2f, headPos.y),
            end = Offset(headPos.x + boss.facing * headR * 0.82f, headPos.y - headR * 0.14f),
            strokeWidth = tr.len(3.6f),
            cap = StrokeCap.Round
        )

        // Long Nodachi Blade
        val bladeEdgeColor = when {
            boss.action == BossAction.UNBLOCKABLE_THRUST -> UnblockableRed
            isPhase2 -> BossPhase2Flame
            else -> SunsetCrimson
        }
        drawKatana(
            hilt = tr.toScreen(joints.swordHilt),
            tip = tr.toScreen(joints.swordTip),
            thickness = tr.len(6.0f),
            edgeColor = bladeEdgeColor
        )

        // PARRYABLE SWORD TELEGRAPH GLINT STAR!
        if (boss.telegraphGlintAlpha > 0.05f) {
            val glintPos = tr.toScreen(joints.swordTip)
            drawGlintStar(
                center = glintPos,
                radius = tr.len(34f * boss.telegraphGlintAlpha + 12f),
                alpha = boss.telegraphGlintAlpha,
                color = ParryFlashGold
            )
        }

        // UNBLOCKABLE DANGER SIGIL (!) above Boss!
        if (boss.dangerWarningAlpha > 0.05f) {
            drawUnblockableSigil(
                center = Offset(headPos.x, headPos.y - tr.len(54f)),
                radius = tr.len(22f),
                alpha = boss.dangerWarningAlpha
            )
        }
    }

    // ------------------------------------------------------------------------
    // ARTICULATED TAPERED SILHOUETTE PRIMITIVES
    // ------------------------------------------------------------------------

    private fun DrawScope.drawSilhouetteSkeleton(
        joints: SkeletonJoints,
        tr: WorldTransform,
        bodyColor: Color,
        rimColor: Color,
        scale: Float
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

        // Back limbs first (slightly dimmed silhouette depth)
        drawTaperedLimb(pPelvis, pBKnee, tr.len(8.2f * scale), tr.len(5.6f * scale), bodyColor, rimColor.copy(alpha = 0.35f))
        drawTaperedLimb(pBKnee, pBFoot, tr.len(5.8f * scale), tr.len(3.8f * scale), bodyColor, rimColor.copy(alpha = 0.35f))
        drawTaperedLimb(pNeck, pBElbow, tr.len(6.4f * scale), tr.len(4.6f * scale), bodyColor, rimColor.copy(alpha = 0.4f))
        drawTaperedLimb(pBElbow, pBHand, tr.len(4.8f * scale), tr.len(3.4f * scale), bodyColor, rimColor.copy(alpha = 0.4f))

        // Torso (athletic V-taper)
        drawTaperedLimb(pNeck, pPelvis, tr.len(11.5f * scale), tr.len(7.5f * scale), bodyColor, rimColor)

        // Front leg
        drawTaperedLimb(pPelvis, pFKnee, tr.len(8.8f * scale), tr.len(6.0f * scale), bodyColor, rimColor)
        drawTaperedLimb(pFKnee, pFFoot, tr.len(6.2f * scale), tr.len(4.0f * scale), bodyColor, rimColor)

        // Head
        val headR = tr.len(13.2f * scale)
        drawCircle(color = bodyColor, radius = headR, center = pHead)
        if (rimColor != Color.Transparent) {
            drawCircle(color = rimColor, radius = headR, center = pHead, style = Stroke(width = 2.0f))
        }

        // Front sword arm
        drawTaperedLimb(pNeck, pFElbow, tr.len(6.8f * scale), tr.len(5.0f * scale), bodyColor, rimColor)
        drawTaperedLimb(pFElbow, pFHand, tr.len(5.2f * scale), tr.len(3.8f * scale), bodyColor, rimColor)
    }

    private fun DrawScope.drawTaperedLimb(
        a: Offset,
        b: Offset,
        rA: Float,
        rB: Float,
        fillColor: Color,
        rimColor: Color
    ) {
        val dx = b.x - a.x
        val dy = b.y - a.y
        val dist = hypot(dx, dy).coerceAtLeast(0.001f)
        val nx = -dy / dist
        val ny = dx / dist

        val path = Path().apply {
            moveTo(a.x + nx * rA, a.y + ny * rA)
            lineTo(b.x + nx * rB, b.y + ny * rB)
            lineTo(b.x - nx * rB, b.y - ny * rB)
            lineTo(a.x - nx * rA, a.y - ny * rA)
            close()
        }
        drawPath(path, color = fillColor)
        drawCircle(color = fillColor, radius = rA, center = a)
        drawCircle(color = fillColor, radius = rB, center = b)

        if (rimColor != Color.Transparent) {
            // Rim-light accent along upper/sunlit side of limb
            drawLine(
                color = rimColor,
                start = Offset(a.x + nx * rA, a.y + ny * rA),
                end = Offset(b.x + nx * rB, b.y + ny * rB),
                strokeWidth = 2.0f,
                cap = StrokeCap.Round
            )
        }
    }

    private fun DrawScope.drawKatana(
        hilt: Offset,
        tip: Offset,
        thickness: Float,
        edgeColor: Color
    ) {
        val dx = tip.x - hilt.x
        val dy = tip.y - hilt.y
        val dist = hypot(dx, dy).coerceAtLeast(0.001f)
        val ux = dx / dist
        val uy = dy / dist
        val nx = -uy
        val ny = ux

        // Handle behind hilt
        val pommel = Offset(hilt.x - ux * thickness * 3.8f, hilt.y - uy * thickness * 3.8f)
        drawLine(color = DuskDeepVoid, start = pommel, end = hilt, strokeWidth = thickness * 1.15f, cap = StrokeCap.Round)

        // Tsuba (handguard)
        drawLine(
            color = SunsetGold,
            start = Offset(hilt.x + nx * thickness * 1.9f, hilt.y + ny * thickness * 1.9f),
            end = Offset(hilt.x - nx * thickness * 1.9f, hilt.y - ny * thickness * 1.9f),
            strokeWidth = thickness * 0.75f,
            cap = StrokeCap.Round
        )

        // Curved tapered katana silhouette
        val mid = Offset((hilt.x + tip.x) * 0.5f + nx * dist * 0.035f, (hilt.y + tip.y) * 0.5f + ny * dist * 0.035f)
        val bladePath = Path().apply {
            moveTo(hilt.x + nx * thickness * 0.55f, hilt.y + ny * thickness * 0.55f)
            quadraticTo(mid.x + nx * thickness * 0.5f, mid.y + ny * thickness * 0.5f, tip.x, tip.y)
            quadraticTo(mid.x - nx * thickness * 0.35f, mid.y - ny * thickness * 0.35f, hilt.x - nx * thickness * 0.55f, hilt.y - ny * thickness * 0.55f)
            close()
        }
        drawPath(bladePath, color = DuskDeepVoid)
        // Bright glowing blade edge
        val edgePath = Path().apply {
            moveTo(hilt.x + nx * thickness * 0.55f, hilt.y + ny * thickness * 0.55f)
            quadraticTo(mid.x + nx * thickness * 0.5f, mid.y + ny * thickness * 0.5f, tip.x, tip.y)
        }
        drawPath(edgePath, color = edgeColor, style = Stroke(width = max(2f, thickness * 0.45f), cap = StrokeCap.Round))
    }

    private fun DrawScope.drawFlowingRibbon(
        nodes: List<ScarfNode>,
        tr: WorldTransform,
        baseWidth: Float,
        fillColor: Color,
        highlightColor: Color
    ) {
        if (nodes.size < 2) return
        val pts = nodes.map { tr.toScreen(it.x, it.y) }
        val topPts = ArrayList<Offset>(pts.size)
        val botPts = ArrayList<Offset>(pts.size)

        for (i in pts.indices) {
            val prev = pts[max(0, i - 1)]
            val next = pts[min(pts.lastIndex, i + 1)]
            val dx = next.x - prev.x
            val dy = next.y - prev.y
            val len = hypot(dx, dy).coerceAtLeast(0.001f)
            val nx = -dy / len
            val ny = dx / len
            val w = baseWidth * (1f - i.toFloat() / (pts.size + 1) * 0.72f)
            topPts.add(Offset(pts[i].x + nx * w * 0.5f, pts[i].y + ny * w * 0.5f))
            botPts.add(Offset(pts[i].x - nx * w * 0.5f, pts[i].y - ny * w * 0.5f))
        }

        val ribbon = Path().apply {
            moveTo(topPts[0].x, topPts[0].y)
            for (i in 1 until topPts.size) lineTo(topPts[i].x, topPts[i].y)
            for (i in botPts.lastIndex downTo 0) lineTo(botPts[i].x, botPts[i].y)
            close()
        }
        drawPath(ribbon, color = fillColor)

        val topEdge = Path().apply {
            moveTo(topPts[0].x, topPts[0].y)
            for (i in 1 until topPts.size) lineTo(topPts[i].x, topPts[i].y)
        }
        drawPath(topEdge, color = highlightColor, style = Stroke(width = 2.0f))
    }

    // ------------------------------------------------------------------------
    // COMBAT VFX: SLASH TRAILS, GLINTS, SHOCKWAVES, ARCANE BEAM
    // ------------------------------------------------------------------------

    private fun DrawScope.drawSlashRibbon(trail: List<SlashTrailPoint>, tr: WorldTransform) {
        if (trail.size < 2) return
        for (i in 1 until trail.size) {
            val prev = trail[i - 1]
            val cur = trail[i]
            val alpha = (cur.life / cur.maxLife).coerceIn(0f, 1f)
            val p1 = tr.toScreen(prev.x, prev.y)
            val p2 = tr.toScreen(cur.x, cur.y)
            val b1 = tr.toScreen(prev.baseX, prev.baseY)
            val b2 = tr.toScreen(cur.baseX, cur.baseY)

            val quad = Path().apply {
                moveTo(p1.x, p1.y)
                lineTo(p2.x, p2.y)
                lineTo(b2.x, b2.y)
                lineTo(b1.x, b1.y)
                close()
            }
            drawPath(quad, color = cur.color.copy(alpha = alpha * 0.65f))
            drawLine(
                color = SunsetPaleGold.copy(alpha = alpha * 0.92f),
                start = p1,
                end = p2,
                strokeWidth = 3.5f * alpha + 1.5f,
                cap = StrokeCap.Round
            )
        }
    }

    private fun DrawScope.drawGlintStar(center: Offset, radius: Float, alpha: Float, color: Color) {
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color.White.copy(alpha = alpha), color.copy(alpha = alpha * 0.7f), Color.Transparent),
                center = center,
                radius = radius
            ),
            radius = radius,
            center = center
        )
        // Sharp 4-point samurai glint cross
        val longArm = radius * 1.35f
        val shortArm = radius * 0.75f
        drawLine(Color.White.copy(alpha = alpha), Offset(center.x - longArm, center.y), Offset(center.x + longArm, center.y), strokeWidth = 4f, cap = StrokeCap.Round)
        drawLine(Color.White.copy(alpha = alpha), Offset(center.x, center.y - longArm), Offset(center.x, center.y + longArm), strokeWidth = 4f, cap = StrokeCap.Round)
        drawLine(color.copy(alpha = alpha * 0.85f), Offset(center.x - shortArm, center.y - shortArm), Offset(center.x + shortArm, center.y + shortArm), strokeWidth = 2.5f)
        drawLine(color.copy(alpha = alpha * 0.85f), Offset(center.x + shortArm, center.y - shortArm), Offset(center.x - shortArm, center.y + shortArm), strokeWidth = 2.5f)
    }

    private fun DrawScope.drawUnblockableSigil(center: Offset, radius: Float, alpha: Float) {
        // Pulsing crimson diamond + bold exclamation mark
        val diamond = Path().apply {
            moveTo(center.x, center.y - radius * 1.25f)
            lineTo(center.x + radius, center.y)
            lineTo(center.x, center.y + radius * 1.25f)
            lineTo(center.x - radius, center.y)
            close()
        }
        drawPath(diamond, color = UnblockableRed.copy(alpha = 0.25f * alpha))
        drawPath(diamond, color = UnblockableRed.copy(alpha = alpha), style = Stroke(width = 4f))

        // Exclamation bar
        drawLine(
            color = Color.White.copy(alpha = alpha),
            start = Offset(center.x, center.y - radius * 0.58f),
            end = Offset(center.x, center.y + radius * 0.16f),
            strokeWidth = radius * 0.28f,
            cap = StrokeCap.Round
        )
        drawCircle(
            color = Color.White.copy(alpha = alpha),
            radius = radius * 0.16f,
            center = Offset(center.x, center.y + radius * 0.52f)
        )
    }

    private fun DrawScope.drawBossTelegraphAuras(snapshot: CombatSnapshot, tr: WorldTransform) {
        val b = snapshot.boss
        // Sky-leap slam vertical drop beam guide while airborne
        if (b.action == BossAction.SKY_LEAP_SLAM && b.y > 40f) {
            val top = tr.toScreen(b.x, b.y)
            val floor = tr.toScreen(b.x, 0f)
            drawLine(
                brush = Brush.verticalGradient(
                    colors = listOf(Color.Transparent, SunsetEmberOrange.copy(alpha = 0.55f), SunsetGold.copy(alpha = 0.85f)),
                    startY = top.y,
                    endY = floor.y
                ),
                start = top,
                end = floor,
                strokeWidth = tr.len(10f)
            )
            drawOval(
                color = SunsetEmberOrange.copy(alpha = 0.55f),
                topLeft = Offset(floor.x - tr.len(54f), floor.y - tr.len(8f)),
                size = Size(tr.len(108f), tr.len(16f)),
                style = Stroke(width = 3f)
            )
        }

        // Unblockable thrust crimson surge under boss
        if (b.action == BossAction.UNBLOCKABLE_THRUST && b.dangerWarningAlpha > 0.05f) {
            val floor = tr.toScreen(b.x, 20f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(UnblockableRed.copy(alpha = 0.42f * b.dangerWarningAlpha), Color.Transparent),
                    center = floor,
                    radius = tr.len(95f)
                ),
                radius = tr.len(95f),
                center = floor
            )
        }
    }

    private fun DrawScope.drawShockwaves(shockwaves: List<Shockwave>, tr: WorldTransform, worldTime: Float) {
        for (wave in shockwaves) {
            val base = tr.toScreen(wave.x, 0f)
            val dir = if (wave.vx >= 0f) 1f else -1f
            val h = tr.len(wave.height)
            val w = tr.len(wave.width)
            val alpha = (wave.life / 0.35f).coerceIn(0f, 1f)

            // Jagged fiery crescent shockwave surging along the floor
            val path = Path().apply {
                moveTo(base.x - dir * w * 0.8f, base.y)
                quadraticTo(base.x + dir * w * 0.2f, base.y - h * 0.35f, base.x + dir * w * 0.65f, base.y - h)
                quadraticTo(base.x + dir * w * 0.95f, base.y - h * 0.45f, base.x + dir * w * 0.5f, base.y)
                close()
            }
            drawPath(
                path = path,
                brush = Brush.verticalGradient(
                    colors = listOf(SunsetPaleGold.copy(alpha = alpha), SunsetEmberOrange.copy(alpha = alpha), SunsetCrimson.copy(alpha = alpha)),
                    startY = base.y - h,
                    endY = base.y
                )
            )
            // Outer energy crest
            drawPath(path, color = SunsetGold.copy(alpha = alpha), style = Stroke(width = 3.5f))

            // Secondary flame ripple behind crest
            val pulse = 0.7f + 0.3f * sin(worldTime * 35f + wave.id)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(SunsetEmberOrange.copy(alpha = 0.5f * alpha * pulse), Color.Transparent),
                    center = Offset(base.x, base.y - h * 0.35f),
                    radius = w * 1.1f
                ),
                radius = w * 1.1f,
                center = Offset(base.x, base.y - h * 0.35f)
            )
        }
    }

    private fun DrawScope.drawArcaneBeam(beam: ArcaneBeamState, tr: WorldTransform, worldTime: Float) {
        if (!beam.charging && !beam.active) return

        val origin = tr.toScreen(beam.originX, beam.yCenter)
        val endX = if (beam.direction < 0f) 0f else size.width

        if (beam.charging) {
            val p = beam.chargeProgress
            val orbR = tr.len(16f + p * 26f)

            // Thin horizontal targeting laser sightline showing exact beam height (duck below!)
            val sightAlpha = (0.35f + 0.65f * p) * (0.65f + 0.35f * sin(worldTime * 42f))
            drawLine(
                color = ArcaneViolet.copy(alpha = sightAlpha * 0.55f),
                start = origin,
                end = Offset(endX, origin.y),
                strokeWidth = tr.len(4f + p * 5f)
            )
            drawLine(
                color = ArcaneCoreWhite.copy(alpha = sightAlpha),
                start = origin,
                end = Offset(endX, origin.y),
                strokeWidth = 2.5f
            )

            // Swirling Arcane Magic Circle + Charging Orb at Boss's outstretched palm
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(ArcaneCoreWhite, ArcaneViolet, Color.Transparent),
                    center = origin,
                    radius = orbR * 1.55f
                ),
                radius = orbR * 1.55f,
                center = origin
            )
            // Rotating magic rune ring
            val ringR = orbR * 1.35f
            drawCircle(
                color = SunsetGold.copy(alpha = 0.85f),
                radius = ringR,
                center = origin,
                style = Stroke(width = 3f)
            )
            for (k in 0 until 6) {
                val a = worldTime * 5.5f + k * (PI.toFloat() / 3f)
                val rx = origin.x + cos(a) * ringR
                val ry = origin.y + sin(a) * ringR
                drawCircle(color = ArcaneCoreWhite, radius = 3.5f, center = Offset(rx, ry))
            }
        }

        if (beam.active) {
            val fade = if (beam.fireProgress > 0.82f) (1f - beam.fireProgress) / 0.18f else 1f
            val wobble = 1f + 0.09f * sin(worldTime * 68f)
            val halfH = tr.len(beam.halfThickness * wobble) * fade

            val left = min(origin.x, endX)
            val width = kotlin.math.abs(endX - origin.x)

            // Outer violet-crimson plasma aura
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        ArcaneViolet.copy(alpha = 0.72f * fade),
                        SunsetGold.copy(alpha = 0.9f * fade),
                        ArcaneViolet.copy(alpha = 0.72f * fade),
                        Color.Transparent
                    ),
                    startY = origin.y - halfH * 1.55f,
                    endY = origin.y + halfH * 1.55f
                ),
                topLeft = Offset(left, origin.y - halfH * 1.55f),
                size = Size(width, halfH * 3.1f)
            )

            // Blinding hot white core
            drawRect(
                color = ArcaneCoreWhite.copy(alpha = 0.96f * fade),
                topLeft = Offset(left, origin.y - halfH * 0.42f),
                size = Size(width, halfH * 0.84f)
            )

            // Origin blast flare
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(ArcaneCoreWhite, ArcaneViolet, Color.Transparent),
                    center = origin,
                    radius = halfH * 2.1f
                ),
                radius = halfH * 2.1f,
                center = origin
            )
        }
    }

    private fun DrawScope.drawPendingImpactRing(pending: PendingImpact, tr: WorldTransform) {
        val pos = tr.toScreen(pending.contactX, pending.contactY)
        val norm = (pending.remainingSec / 0.100f).coerceIn(0f, 1f)
        val radius = tr.len(16f + (1f - norm) * 28f)
        drawCircle(
            color = ParryFlashGold.copy(alpha = norm * 0.9f),
            radius = radius,
            center = pos,
            style = Stroke(width = 4.5f)
        )
    }

    private fun DrawScope.drawParticles(particles: List<Particle>, tr: WorldTransform, alphaScale: Float) {
        for (pt in particles) {
            val pos = tr.toScreen(pt.x, pt.y)
            val a = (pt.life / pt.maxLife).coerceIn(0f, 1f) * alphaScale
            if (pt.isSpark) {
                val tail = Offset(pos.x - pt.vx * 0.018f, pos.y + pt.vy * 0.018f)
                drawLine(
                    color = pt.color.copy(alpha = a),
                    start = pos,
                    end = tail,
                    strokeWidth = tr.len(pt.size * 0.45f).coerceAtLeast(1.8f),
                    cap = StrokeCap.Round
                )
            } else {
                drawCircle(
                    color = pt.color.copy(alpha = a * 0.55f),
                    radius = tr.len(pt.size * (1.2f - a * 0.4f)),
                    center = pos
                )
            }
        }
    }

    private fun DrawScope.drawScreenOverlays(snapshot: CombatSnapshot) {
        // Subtle crisp parry flash
        if (snapshot.parryFlashAlpha > 0.01f) {
            drawRect(color = ParryFlashGold.copy(alpha = snapshot.parryFlashAlpha * 0.24f))
        }

        // Player hurt crimson edge vignette
        if (snapshot.playerDamageVignette > 0.01f) {
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(Color.Transparent, UnblockableRed.copy(alpha = snapshot.playerDamageVignette * 0.45f)),
                    center = Offset(size.width * 0.5f, size.height * 0.5f),
                    radius = hypot(size.width, size.height) * 0.52f
                )
            )
        }

        // Subtle tap-zone feedback pulse along left/right edges
        if (snapshot.leftZonePulse > 0.02f) {
            drawRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(ParryFlashGold.copy(alpha = snapshot.leftZonePulse * 0.14f), Color.Transparent),
                    startX = 0f,
                    endX = size.width * 0.25f
                ),
                size = Size(size.width * 0.25f, size.height)
            )
        }
        if (snapshot.rightZonePulse > 0.02f) {
            drawRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(Color.Transparent, SunsetEmberOrange.copy(alpha = snapshot.rightZonePulse * 0.14f)),
                    startX = size.width * 0.75f,
                    endX = size.width
                ),
                topLeft = Offset(size.width * 0.75f, 0f),
                size = Size(size.width * 0.25f, size.height)
            )
        }
    }
}
