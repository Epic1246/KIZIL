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

        // 1. Sunny Daytime Backdrop (same mountain/torii artwork transformed to bright daylight + god rays + Frenzy 99 terror storm)
        drawDaylightBackdrop(snapshot, backdropBitmap, tr)

        // 2. Ambient Rising Sunlit Motes / Embers (behind fighters)
        drawParticles(snapshot.ambientEmbers, tr, alphaScale = 0.72f)

        // 3. Stone Terrace Ground Glow & Contact Reflections
        drawGroundFloor(snapshot, tr)

        // 4. Slow-Mo Speedlines & Dramatic Contrast Dimming behind duelists
        if (snapshot.slowMoOverlayAlpha > 0.01f) {
            drawSlowMoBackdrop(snapshot.slowMoOverlayAlpha, snapshot.worldTime)
        }

        // 5. Boss Telegraph Auras (Unblockable crimson ground surge / Sky-leap drop target / Frenzy 99 storm)
        drawBossTelegraphAuras(snapshot, tr)

        // 6. Slash Ribbon Trails (Boss crimson trail kept refined & subtle)
        drawSlashRibbon(snapshot.bossTrail, tr, opacityScale = 0.34f, edgeAlphaScale = 0.42f)
        drawSlashRibbon(snapshot.playerTrail, tr, opacityScale = 0.85f, edgeAlphaScale = 0.90f)

        // 7. Boss 1 (Kızıl Ronin Karan) Skeletal Silhouette
        val bossPose = StickmanRig.computeBossPose(
            boss = snapshot.boss,
            worldTime = snapshot.worldTime,
            preset = snapshot.attackSpeedPreset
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

        // 10. Arcane Beam (Charging Orb + Targeting Line + Roaring Laser)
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

    /**
     * Daylight color transform that preserves the exact mountain/torii artwork
     * while shifting its warm dusk palette into bright, crisp sunny daytime lighting.
     */
    private val sunnyDaylightFilter = ColorFilter.colorMatrix(
        ColorMatrix(
            floatArrayOf(
                0.96f, 0.08f, 0.04f, 0f, 26f,
                0.08f, 1.16f, 0.14f, 0f, 48f,
                0.06f, 0.24f, 1.48f, 0f, 86f,
                0f, 0f, 0f, 1f, 0f
            )
        )
    )

    private fun DrawScope.drawDaylightBackdrop(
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
                colorFilter = sunnyDaylightFilter
            )
        } else {
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFF39A8F6), Color(0xFF8CD7FF), Color(0xFFFFF5D4))
                )
            )
        }

        // Crisp sunny azure sky wash so the scene unmistakably reads as a bright sunny day
        drawRect(
            brush = Brush.verticalGradient(
                colorStops = arrayOf(
                    0.0f to Color(0xFF2FA4F8).copy(alpha = 0.42f),
                    0.34f to Color(0xFF7FD2FF).copy(alpha = 0.28f),
                    0.66f to Color(0xFFFFF8DF).copy(alpha = 0.22f),
                    1.0f to Color(0xFFFFF3CE).copy(alpha = 0.10f)
                )
            )
        )

        // Bright high daytime sun + radiant white-gold glow
        val sunCenter = Offset(size.width * 0.50f - snapshot.camera.x * 0.08f, size.height * 0.21f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFFFFFFFF).copy(alpha = 0.90f),
                    Color(0xFFFFFCE2).copy(alpha = 0.62f),
                    Color(0xFFFFE79A).copy(alpha = 0.28f),
                    Color.Transparent
                ),
                center = sunCenter,
                radius = size.height * 0.52f
            ),
            radius = size.height * 0.52f,
            center = sunCenter
        )

        // Diagonal sunlit god-rays slanting across the mountain arena
        val rayDrift = sin(snapshot.worldTime * 0.45f) * size.width * 0.018f
        for (i in 0 until 4) {
            val baseX = sunCenter.x - size.width * 0.16f + i * size.width * 0.13f + rayDrift
            val rayWidth = size.width * (0.055f + (i % 2) * 0.025f)
            val rayPath = Path().apply {
                moveTo(baseX, 0f)
                lineTo(baseX + rayWidth, 0f)
                lineTo(baseX + rayWidth * 2.5f + size.width * 0.12f, tr.groundScreenY)
                lineTo(baseX + size.width * 0.10f, tr.groundScreenY)
                close()
            }
            drawPath(
                path = rayPath,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFFFFFCE8).copy(alpha = 0.15f),
                        Color(0xFFFFF5C8).copy(alpha = 0.08f),
                        Color.Transparent
                    ),
                    startY = 0f,
                    endY = tr.groundScreenY
                )
            )
        }

        // Phase 2 blazing solar tension heat-haze (stays bright & readable in daytime)
        val eclipse = snapshot.eclipseFactor
        if (eclipse > 0.01f) {
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFFD64526).copy(alpha = 0.18f * eclipse),
                        Color(0xFFFFB24A).copy(alpha = 0.14f * eclipse),
                        Color.Transparent
                    )
                )
            )
            // Blazing golden-crimson solar flare ring around the sun
            drawCircle(
                color = BossPhase2Flame.copy(alpha = 0.45f * eclipse),
                radius = size.height * 0.14f,
                center = sunCenter,
                style = Stroke(width = 4f)
            )
        }

        // TERRIFYING FRENZY 99 STORM VEIL & CRIMSON LIGHTNING
        val terror = snapshot.frenzyTerrorFactor
        if (terror > 0.01f) {
            val pulse = 0.75f + 0.25f * sin(snapshot.worldTime * 28f)
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF42040D).copy(alpha = 0.40f * terror),
                        Color(0xFF140206).copy(alpha = 0.72f * terror * pulse)
                    ),
                    center = Offset(size.width * 0.5f, size.height * 0.5f),
                    radius = hypot(size.width, size.height) * 0.58f
                )
            )
            // Intermittent jagged crimson lightning bolts tearing the sky
            val boltCycle = ((snapshot.worldTime * 7.5f) % 1f)
            if (boltCycle < 0.28f) {
                val boltAlpha = (1f - boltCycle / 0.28f) * terror
                val boltX = size.width * (0.22f + ((snapshot.worldTime * 1.7f).toInt() % 5) * 0.14f)
                val boltPath = Path().apply {
                    moveTo(boltX, 0f)
                    lineTo(boltX - 24f, size.height * 0.22f)
                    lineTo(boltX + 18f, size.height * 0.44f)
                    lineTo(boltX - 30f, size.height * 0.68f)
                    lineTo(boltX + 8f, tr.groundScreenY)
                }
                drawPath(boltPath, color = UnblockableRed.copy(alpha = 0.55f * boltAlpha), style = Stroke(width = 8f, cap = StrokeCap.Round))
                drawPath(boltPath, color = Color(0xFFFFE5EA).copy(alpha = 0.85f * boltAlpha), style = Stroke(width = 2.6f, cap = StrokeCap.Round))
            }
        }
    }

    private fun DrawScope.drawGroundFloor(snapshot: CombatSnapshot, tr: WorldTransform) {
        val groundY = tr.groundScreenY
        // Crisp sunlit dark-slate stone terrace floor so character footing pops sharply
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color(0xFF252832).copy(alpha = 0.94f),
                    Color(0xFF13151D)
                ),
                startY = groundY,
                endY = size.height
            ),
            topLeft = Offset(0f, groundY),
            size = Size(size.width, max(0f, size.height - groundY))
        )

        // Bright sunlit warm-gold stone edge rim along the terrace
        val rimMid = if (snapshot.frenzyTerrorFactor > 0.25f) UnblockableRed else Color(0xFFFFF4CC)
        drawLine(
            brush = Brush.horizontalGradient(
                colors = listOf(
                    Color(0xFF9AC9E8).copy(alpha = 0.45f),
                    rimMid.copy(alpha = 0.92f),
                    SunsetGold.copy(alpha = 0.80f),
                    Color(0xFF9AC9E8).copy(alpha = 0.45f)
                )
            ),
            start = Offset(0f, groundY),
            end = Offset(size.width, groundY),
            strokeWidth = 3.2f
        )

        // Contact shadows beneath Player & Boss
        drawContactShadow(tr.toScreen(snapshot.player.x, 0f), tr.len(42f), snapshot.player.y)
        drawContactShadow(tr.toScreen(snapshot.boss.x, 0f), tr.len(54f), snapshot.boss.y)
    }

    private fun DrawScope.drawContactShadow(center: Offset, radiusX: Float, heightAboveGround: Float) {
        val scale = (1f - heightAboveGround / 360f).coerceIn(0.25f, 1f)
        drawOval(
            color = Color.Black.copy(alpha = 0.56f * scale),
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
                color = SunsetGold.copy(alpha = 0.24f * alpha),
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
    // HERO CHARACTER RENDERING (Aesthetic Martial-Arts Ronin Stickman)
    // ------------------------------------------------------------------------

    private fun DrawScope.drawHeroCharacter(
        player: PlayerState,
        joints: SkeletonJoints,
        tr: WorldTransform,
        worldTime: Float
    ) {
        val silhouetteColor = if (player.hurtFlashTimer > 0f) UnblockableRed else Color(0xFF10131C)
        val rimColor = when {
            player.healFlashTimer > 0.05f -> Color(0xFF5CF2A0)
            player.action == PlayerAction.PARRY_STANCE || player.action == PlayerAction.PARRY_SUCCESS -> ParryFlashGold
            player.action == PlayerAction.SLOWMO_COUNTER -> SunsetPaleGold
            player.iFramesTimer > 0f -> Color(0xFF7EE0FF)
            else -> Color(0xFFFFF2C6).copy(alpha = 0.88f)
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
                    bodyColor = Color(0xFF6DD4FF).copy(alpha = 0.24f / ghost),
                    rimColor = Color.Transparent,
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
                    colors = listOf(Color(0xFF5CF2A0).copy(alpha = 0.32f * hAlpha), Color.Transparent),
                    center = center,
                    radius = expandR
                ),
                radius = expandR,
                center = center
            )
            drawCircle(
                color = Color(0xFF8CFFC0).copy(alpha = 0.65f * hAlpha),
                radius = expandR * 0.82f,
                center = center,
                style = Stroke(width = 2.4f)
            )
        }

        // Flowing twin-tail crimson headband behind silhouette
        drawFlowingRibbon(
            nodes = player.scarf,
            tr = tr,
            baseWidth = tr.len(8.2f),
            fillColor = SunsetCrimson,
            highlightColor = Color(0xFFFF8F6B).copy(alpha = 0.82f)
        )
        // Secondary shorter lower headband tail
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
            baseWidth = tr.len(7.6f),
            fillColor = Color(0xFFB51B30),
            highlightColor = SunsetGold.copy(alpha = 0.82f)
        )

        // Katana Scabbard (Saya) tucked diagonally at hip behind torso
        val pelvisScreen = tr.toScreen(joints.pelvis)
        val scabbardBack = Offset(pelvisScreen.x - player.facing * tr.len(42f), pelvisScreen.y - tr.len(16f))
        val scabbardFront = Offset(pelvisScreen.x + player.facing * tr.len(14f), pelvisScreen.y + tr.len(6f))
        drawLine(
            color = Color(0xFF181B26),
            start = scabbardBack,
            end = scabbardFront,
            strokeWidth = tr.len(4.8f),
            cap = StrokeCap.Round
        )
        drawLine(
            color = SunsetGold.copy(alpha = 0.85f),
            start = Offset(pelvisScreen.x - player.facing * tr.len(40f), pelvisScreen.y - tr.len(15f)),
            end = Offset(pelvisScreen.x - player.facing * tr.len(34f), pelvisScreen.y - tr.len(13f)),
            strokeWidth = tr.len(5.2f),
            cap = StrokeCap.Round
        )

        // Hero articulated sculpted athletic stickman body
        drawSilhouetteSkeleton(
            joints = joints,
            tr = tr,
            bodyColor = silhouetteColor,
            rimColor = rimColor,
            scale = 1.0f
        )

        // Waist Obi Belt band & crisp wrist/ankle shinobi wraps
        drawLine(
            color = SunsetCrimson,
            start = Offset(pelvisScreen.x - tr.len(8.5f), pelvisScreen.y - tr.len(1f)),
            end = Offset(pelvisScreen.x + tr.len(8.5f), pelvisScreen.y - tr.len(1f)),
            strokeWidth = tr.len(5.2f),
            cap = StrokeCap.Round
        )
        drawLine(
            color = SunsetGold.copy(alpha = 0.85f),
            start = Offset(pelvisScreen.x - tr.len(8f), pelvisScreen.y - tr.len(1f)),
            end = Offset(pelvisScreen.x + tr.len(8f), pelvisScreen.y - tr.len(1f)),
            strokeWidth = tr.len(1.6f),
            cap = StrokeCap.Round
        )
        // Subtle sunlit ankle & wrist bands
        val pHand = tr.toScreen(joints.frontHand)
        val pFoot = tr.toScreen(joints.frontFoot)
        drawCircle(color = SunsetCrimson.copy(alpha = 0.9f), radius = tr.len(3.8f), center = pHand)
        drawCircle(color = SunsetGold.copy(alpha = 0.7f), radius = tr.len(3.2f), center = pFoot)

        // Stylish swept anime hair silhouette tufts + headband knot on Head
        val headCenter = tr.toScreen(joints.head)
        val headR = tr.len(13.4f)
        val hairPath = Path().apply {
            moveTo(headCenter.x + player.facing * headR * 0.25f, headCenter.y - headR * 0.92f)
            quadraticTo(
                headCenter.x - player.facing * headR * 0.65f,
                headCenter.y - headR * 1.48f,
                headCenter.x - player.facing * headR * 1.55f,
                headCenter.y - headR * 0.72f
            )
            quadraticTo(
                headCenter.x - player.facing * headR * 1.05f,
                headCenter.y - headR * 0.62f,
                headCenter.x - player.facing * headR * 1.45f,
                headCenter.y - headR * 0.12f
            )
            quadraticTo(
                headCenter.x - player.facing * headR * 0.75f,
                headCenter.y + headR * 0.05f,
                headCenter.x - player.facing * headR * 0.4f,
                headCenter.y + headR * 0.5f
            )
            close()
        }
        drawPath(hairPath, color = silhouetteColor)
        drawPath(hairPath, color = rimColor.copy(alpha = 0.65f), style = Stroke(width = 1.6f))

        // Crimson headband strip wrapping cleanly across forehead
        drawLine(
            color = SunsetCrimson,
            start = Offset(headCenter.x - player.facing * headR * 0.92f, headCenter.y - headR * 0.28f),
            end = Offset(headCenter.x + player.facing * headR * 0.90f, headCenter.y - headR * 0.34f),
            strokeWidth = tr.len(4.0f),
            cap = StrokeCap.Round
        )

        // Glowing focused samurai eye slit
        val eyeStart = Offset(headCenter.x + player.facing * headR * 0.22f, headCenter.y - headR * 0.02f)
        val eyeEnd = Offset(headCenter.x + player.facing * headR * 0.76f, headCenter.y - headR * 0.14f)
        drawLine(
            color = if (player.action == PlayerAction.PARRY_WHIFF) SunsetMutedText else Color(0xFFFFF7D2),
            start = eyeStart,
            end = eyeEnd,
            strokeWidth = tr.len(3.0f),
            cap = StrokeCap.Round
        )

        // Sleek Katana blade with silver-gold metallic edge
        drawKatana(
            hilt = tr.toScreen(joints.swordHilt),
            tip = tr.toScreen(joints.swordTip),
            thickness = tr.len(4.8f),
            edgeColor = if (player.action == PlayerAction.PARRY_STANCE || player.action == PlayerAction.SLOWMO_COUNTER) {
                Color.White
            } else {
                Color(0xFFFFF4D2)
            },
            accentGlow = SunsetGold
        )

        // Active Parry Shield Arc Glow (brief, sharp steel gleam)
        if (player.action == PlayerAction.PARRY_STANCE || player.action == PlayerAction.PARRY_SUCCESS) {
            val mid = Offset(
                (tr.toScreen(joints.swordHilt).x + tr.toScreen(joints.swordTip).x) * 0.5f,
                (tr.toScreen(joints.swordHilt).y + tr.toScreen(joints.swordTip).y) * 0.5f
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(ParryFlashGold.copy(alpha = 0.62f), Color.Transparent),
                    center = mid,
                    radius = tr.len(54f)
                ),
                radius = tr.len(54f),
                center = mid
            )
        }
    }

    // ------------------------------------------------------------------------
    // BOSS 1 (KIZIL RONİN KARAN) RENDERING (Layered Horned Samurai Silhouette)
    // ------------------------------------------------------------------------

    private fun DrawScope.drawBossCharacter(
        boss: BossState,
        joints: SkeletonJoints,
        tr: WorldTransform,
        worldTime: Float
    ) {
        val isPhase2 = boss.phase >= 2
        val isFrenzy = boss.action == BossAction.FRENZY_99
        val bodyColor = if (boss.hurtFlashTimer > 0f) SunsetPaleGold.copy(alpha = 0.88f) else Color(0xFF100A10)
        val rimColor = when {
            isFrenzy -> UnblockableRed
            boss.action == BossAction.UNBLOCKABLE_THRUST -> UnblockableRed
            boss.action == BossAction.ARCANE_BEAM -> ArcaneViolet
            isPhase2 -> BossPhase2Flame
            else -> SunsetGold.copy(alpha = 0.90f)
        }

        // Phase 2 / Frenzy 99 blazing crimson-gold aura halo behind Boss
        if ((isPhase2 || isFrenzy) && boss.action != BossAction.DEFEATED) {
            val auraCenter = tr.toScreen(joints.torsoMid)
            val pulse = 1f + 0.14f * sin(worldTime * (if (isFrenzy) 26f else 11f))
            val radius = tr.len((if (isFrenzy) 142f else 112f) * pulse)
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

        // Multi-layered Tattered Ronin War Cloak (crimson inner lining + obsidian outer drape)
        val innerCloak = boss.cloak.mapIndexed { idx, n ->
            ScarfNode(n.x + boss.facing * 2f, n.y - 6f - idx * 1.1f)
        }
        drawFlowingRibbon(
            nodes = innerCloak,
            tr = tr,
            baseWidth = tr.len(18f),
            fillColor = Color(0xFF7D0F20),
            highlightColor = if (isPhase2 || isFrenzy) UnblockableRed else SunsetCrimson
        )
        drawFlowingRibbon(
            nodes = boss.cloak,
            tr = tr,
            baseWidth = tr.len(23f),
            fillColor = Color(0xFF13080E),
            highlightColor = rimColor.copy(alpha = 0.82f)
        )

        // Boss articulated silhouette (broader, heavier 1.24x martial build)
        drawSilhouetteSkeleton(
            joints = joints,
            tr = tr,
            bodyColor = bodyColor,
            rimColor = rimColor,
            scale = 1.24f
        )

        // Layered Samurai Waist Tassets (Kusazuri) hanging cleanly from pelvis
        val pelvisPos = tr.toScreen(joints.pelvis)
        val tassetPath = Path().apply {
            moveTo(pelvisPos.x - tr.len(18f), pelvisPos.y - tr.len(2f))
            lineTo(pelvisPos.x + tr.len(18f), pelvisPos.y - tr.len(2f))
            lineTo(pelvisPos.x + tr.len(26f), pelvisPos.y + tr.len(24f))
            lineTo(pelvisPos.x + tr.len(6f), pelvisPos.y + tr.len(20f))
            lineTo(pelvisPos.x, pelvisPos.y + tr.len(26f))
            lineTo(pelvisPos.x - tr.len(6f), pelvisPos.y + tr.len(20f))
            lineTo(pelvisPos.x - tr.len(26f), pelvisPos.y + tr.len(24f))
            close()
        }
        drawPath(tassetPath, color = bodyColor)
        drawPath(tassetPath, color = rimColor.copy(alpha = 0.78f), style = Stroke(width = 2.0f))
        // Crimson waist armor sash
        drawLine(
            color = SunsetCrimson,
            start = Offset(pelvisPos.x - tr.len(16f), pelvisPos.y),
            end = Offset(pelvisPos.x + tr.len(16f), pelvisPos.y),
            strokeWidth = tr.len(5.5f),
            cap = StrokeCap.Round
        )

        // Layered Lamellar Samurai Shoulder Pauldrons (Sode)
        val neckPos = tr.toScreen(joints.neck)
        for (tier in 0 until 2) {
            val yOff = tier * tr.len(7.5f)
            val wExp = tier * tr.len(3.5f)
            val pauldronPath = Path().apply {
                moveTo(neckPos.x - boss.facing * (tr.len(22f) + wExp), neckPos.y - tr.len(7f) + yOff)
                lineTo(neckPos.x + boss.facing * (tr.len(18f) + wExp), neckPos.y - tr.len(9f) + yOff)
                lineTo(neckPos.x + boss.facing * (tr.len(24f) + wExp), neckPos.y + tr.len(4f) + yOff)
                lineTo(neckPos.x - boss.facing * (tr.len(26f) + wExp), neckPos.y + tr.len(6f) + yOff)
                close()
            }
            drawPath(pauldronPath, color = bodyColor)
            drawPath(pauldronPath, color = rimColor.copy(alpha = 0.80f), style = Stroke(width = 2.0f))
        }

        // Iconic Horned Ronin Kabuto Helmet with wide swept brim + neck guard + double curved crescent horns
        val headPos = tr.toScreen(joints.head)
        val headR = tr.len(15.5f)
        // Shikoro (flared rear helmet neck guard)
        val neckGuard = Path().apply {
            moveTo(headPos.x - boss.facing * headR * 0.4f, headPos.y + headR * 0.1f)
            lineTo(headPos.x - boss.facing * tr.len(26f), headPos.y + headR * 1.15f)
            lineTo(headPos.x - boss.facing * tr.len(8f), headPos.y + headR * 0.95f)
            close()
        }
        drawPath(neckGuard, color = bodyColor)
        drawPath(neckGuard, color = rimColor.copy(alpha = 0.72f), style = Stroke(width = 1.8f))

        // Wide curved ronin kasa/kabuto crest
        val helmetPath = Path().apply {
            moveTo(headPos.x - tr.len(30f), headPos.y - headR * 0.18f)
            quadraticTo(headPos.x, headPos.y - headR * 1.60f, headPos.x + tr.len(30f), headPos.y - headR * 0.18f)
            quadraticTo(headPos.x, headPos.y - headR * 0.56f, headPos.x - tr.len(30f), headPos.y - headR * 0.18f)
            close()
        }
        drawPath(helmetPath, color = bodyColor)
        drawPath(helmetPath, color = rimColor, style = Stroke(width = 2.6f))

        // Sweeping curved Golden-Crimson Crescent Maedate Horns
        val crestCenter = Offset(headPos.x + boss.facing * tr.len(3f), headPos.y - headR * 1.05f)
        val leftHornPath = Path().apply {
            moveTo(crestCenter.x, crestCenter.y)
            quadraticTo(crestCenter.x - tr.len(14f), crestCenter.y - tr.len(6f), crestCenter.x - tr.len(20f), crestCenter.y - tr.len(24f))
        }
        val rightHornPath = Path().apply {
            moveTo(crestCenter.x, crestCenter.y)
            quadraticTo(crestCenter.x + tr.len(14f), crestCenter.y - tr.len(6f), crestCenter.x + tr.len(20f), crestCenter.y - tr.len(24f))
        }
        drawPath(leftHornPath, color = rimColor, style = Stroke(width = tr.len(3.8f), cap = StrokeCap.Round))
        drawPath(rightHornPath, color = rimColor, style = Stroke(width = tr.len(3.8f), cap = StrokeCap.Round))
        drawCircle(color = SunsetGold, radius = tr.len(3.8f), center = crestCenter)

        // Piercing Glowing Ronin Eye (+ blazing flame wisp in Phase 2 / Frenzy 99)
        val eyeColor = when {
            isFrenzy -> Color(0xFFFF2442)
            boss.action == BossAction.ARCANE_BEAM -> ArcaneViolet
            isPhase2 -> SunsetPaleGold
            else -> SunsetEmberOrange
        }
        val eyeStart = Offset(headPos.x + boss.facing * headR * 0.2f, headPos.y)
        val eyeEnd = Offset(headPos.x + boss.facing * headR * 0.84f, headPos.y - headR * 0.14f)
        drawLine(
            color = eyeColor,
            start = eyeStart,
            end = eyeEnd,
            strokeWidth = tr.len(3.8f),
            cap = StrokeCap.Round
        )
        if (isPhase2 || isFrenzy) {
            val wispLen = tr.len(if (isFrenzy) 36f else 22f)
            val flutter = sin(worldTime * 30f) * tr.len(6f)
            val wispPath = Path().apply {
                moveTo(eyeStart.x, eyeStart.y)
                quadraticTo(
                    eyeStart.x - boss.facing * wispLen * 0.5f,
                    eyeStart.y - tr.len(8f) + flutter,
                    eyeStart.x - boss.facing * wispLen,
                    eyeStart.y - tr.len(14f) - flutter
                )
            }
            drawPath(
                wispPath,
                color = eyeColor.copy(alpha = 0.82f),
                style = Stroke(width = tr.len(3.2f), cap = StrokeCap.Round)
            )
        }

        // Long Nodachi Blade with sleek tempered-steel edge & understated crimson sheen
        val bladeEdgeColor = when {
            boss.action == BossAction.UNBLOCKABLE_THRUST -> UnblockableRed
            isFrenzy -> Color(0xFFFF8F9E)
            isPhase2 -> Color(0xFFE6B4B8)
            else -> Color(0xFFD6CED4)
        }
        drawKatana(
            hilt = tr.toScreen(joints.swordHilt),
            tip = tr.toScreen(joints.swordTip),
            thickness = tr.len(6.0f),
            edgeColor = bladeEdgeColor,
            accentGlow = if (isFrenzy) Color(0xFFFFD8DE) else SunsetGold.copy(alpha = 0.85f)
        )

        // PARRYABLE SWORD TELEGRAPH GLINT STAR!
        if (boss.telegraphGlintAlpha > 0.05f) {
            val glintPos = tr.toScreen(joints.swordTip)
            drawGlintStar(
                center = glintPos,
                radius = tr.len(34f * boss.telegraphGlintAlpha + 12f),
                alpha = boss.telegraphGlintAlpha,
                color = if (isFrenzy) Color(0xFFFF3855) else ParryFlashGold
            )
        }

        // UNBLOCKABLE DANGER SIGIL (!) above Boss!
        if (boss.dangerWarningAlpha > 0.05f) {
            drawUnblockableSigil(
                center = Offset(headPos.x, headPos.y - tr.len(58f)),
                radius = tr.len(22f),
                alpha = boss.dangerWarningAlpha
            )
        }
    }

    // ------------------------------------------------------------------------
    // ARTICULATED SCULPTED ATHLETIC SILHOUETTE PRIMITIVES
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
        drawTaperedLimb(pPelvis, pBKnee, tr.len(8.6f * scale), tr.len(5.6f * scale), bodyColor, rimColor.copy(alpha = 0.32f), curveBulge = 1.12f)
        drawTaperedLimb(pBKnee, pBFoot, tr.len(6.0f * scale), tr.len(3.6f * scale), bodyColor, rimColor.copy(alpha = 0.32f), curveBulge = 1.18f)
        drawTaperedLimb(pNeck, pBElbow, tr.len(6.6f * scale), tr.len(4.6f * scale), bodyColor, rimColor.copy(alpha = 0.38f), curveBulge = 1.10f)
        drawTaperedLimb(pBElbow, pBHand, tr.len(4.8f * scale), tr.len(3.2f * scale), bodyColor, rimColor.copy(alpha = 0.38f), curveBulge = 1.08f)

        // Sculpted athletic V-taper torso
        drawTaperedLimb(pNeck, pPelvis, tr.len(12.2f * scale), tr.len(7.2f * scale), bodyColor, rimColor, curveBulge = 1.12f)

        // Front leg (athletic thigh & calf taper)
        drawTaperedLimb(pPelvis, pFKnee, tr.len(9.2f * scale), tr.len(6.0f * scale), bodyColor, rimColor, curveBulge = 1.14f)
        drawTaperedLimb(pFKnee, pFFoot, tr.len(6.4f * scale), tr.len(3.8f * scale), bodyColor, rimColor, curveBulge = 1.20f)

        // Head
        val headR = tr.len(13.2f * scale)
        drawCircle(color = bodyColor, radius = headR, center = pHead)
        if (rimColor != Color.Transparent) {
            drawCircle(color = rimColor, radius = headR, center = pHead, style = Stroke(width = 2.0f))
        }

        // Front sword arm
        drawTaperedLimb(pNeck, pFElbow, tr.len(7.0f * scale), tr.len(5.0f * scale), bodyColor, rimColor, curveBulge = 1.12f)
        drawTaperedLimb(pFElbow, pFHand, tr.len(5.4f * scale), tr.len(3.6f * scale), bodyColor, rimColor, curveBulge = 1.10f)
    }

    private fun DrawScope.drawTaperedLimb(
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
                style = Stroke(width = 2.0f, cap = StrokeCap.Round)
            )
        }
    }

    private fun DrawScope.drawKatana(
        hilt: Offset,
        tip: Offset,
        thickness: Float,
        edgeColor: Color,
        accentGlow: Color = SunsetGold
    ) {
        val dx = tip.x - hilt.x
        val dy = tip.y - hilt.y
        val dist = hypot(dx, dy).coerceAtLeast(0.001f)
        val ux = dx / dist
        val uy = dy / dist
        val nx = -uy
        val ny = ux

        // Tsuka (wrapped handle behind hilt)
        val pommel = Offset(hilt.x - ux * thickness * 4.0f, hilt.y - uy * thickness * 4.0f)
        drawLine(color = Color(0xFF13151E), start = pommel, end = hilt, strokeWidth = thickness * 1.18f, cap = StrokeCap.Round)
        // Subtle diamond hilt wrap dots
        for (i in 1..3) {
            val f = i * 0.25f
            val wx = hilt.x - ux * thickness * 4.0f * f
            val wy = hilt.y - uy * thickness * 4.0f * f
            drawCircle(color = SunsetCrimson.copy(alpha = 0.85f), radius = thickness * 0.28f, center = Offset(wx, wy))
        }

        // Tsuba (handguard)
        drawLine(
            color = accentGlow,
            start = Offset(hilt.x + nx * thickness * 2.0f, hilt.y + ny * thickness * 2.0f),
            end = Offset(hilt.x - nx * thickness * 2.0f, hilt.y - ny * thickness * 2.0f),
            strokeWidth = thickness * 0.78f,
            cap = StrokeCap.Round
        )

        // Curved tapered katana silhouette with tempered metallic gradient
        val mid = Offset((hilt.x + tip.x) * 0.5f + nx * dist * 0.04f, (hilt.y + tip.y) * 0.5f + ny * dist * 0.04f)
        val bladePath = Path().apply {
            moveTo(hilt.x + nx * thickness * 0.58f, hilt.y + ny * thickness * 0.58f)
            quadraticTo(mid.x + nx * thickness * 0.52f, mid.y + ny * thickness * 0.52f, tip.x, tip.y)
            quadraticTo(mid.x - nx * thickness * 0.36f, mid.y - ny * thickness * 0.36f, hilt.x - nx * thickness * 0.58f, hilt.y - ny * thickness * 0.58f)
            close()
        }
        drawPath(
            path = bladePath,
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFF1B1E2B), Color(0xFF3E4558), Color(0xFF181A24)),
                start = hilt,
                end = tip
            )
        )
        // Bright glowing blade edge
        val edgePath = Path().apply {
            moveTo(hilt.x + nx * thickness * 0.58f, hilt.y + ny * thickness * 0.58f)
            quadraticTo(mid.x + nx * thickness * 0.52f, mid.y + ny * thickness * 0.52f, tip.x, tip.y)
        }
        drawPath(edgePath, color = edgeColor, style = Stroke(width = max(2.2f, thickness * 0.48f), cap = StrokeCap.Round))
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

    private fun DrawScope.drawSlashRibbon(
        trail: List<SlashTrailPoint>,
        tr: WorldTransform,
        opacityScale: Float = 1f,
        edgeAlphaScale: Float = 1f
    ) {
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
            drawPath(quad, color = cur.color.copy(alpha = alpha * 0.62f * opacityScale))
            drawLine(
                color = SunsetPaleGold.copy(alpha = alpha * 0.88f * edgeAlphaScale),
                start = p1,
                end = p2,
                strokeWidth = (2.8f * alpha + 1.2f) * (0.65f + 0.35f * edgeAlphaScale),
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
