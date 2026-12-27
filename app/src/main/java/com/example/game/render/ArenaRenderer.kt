package com.example.game.render

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.example.game.engine.CombatEngine
import com.example.game.model.*
import com.example.ui.theme.*
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

object ArenaRenderer {

    // Reusable native Skia Paths & static Strokes/Color lists to eliminate 60-120 FPS GC churn
    private val reusableRayPath = Path()
    private val reusableBoltPath = Path()
    private val reusableSlashPath = Path()
    private val reusableShockwavePath = Path()

    private val stroke2_6Round = Stroke(width = 2.6f, cap = StrokeCap.Round)
    private val stroke3 = Stroke(width = 3f)
    private val stroke3_2 = Stroke(width = 3.2f)
    private val stroke3_5 = Stroke(width = 3.5f)
    private val stroke4 = Stroke(width = 4f)
    private val stroke4_2 = Stroke(width = 4.2f)
    private val stroke4_5 = Stroke(width = 4.5f)
    private val stroke6 = Stroke(width = 6.0f)
    private val stroke8Round = Stroke(width = 8f, cap = StrokeCap.Round)

    private val sunColors = listOf(
        Color(0xFFFFFFFF).copy(alpha = 0.90f),
        Color(0xFFFFFCE2).copy(alpha = 0.62f),
        Color(0xFFFFE79A).copy(alpha = 0.28f),
        Color.Transparent
    )
    private val godRayColors = listOf(
        Color(0xFFFFFCE8).copy(alpha = 0.15f),
        Color(0xFFFFF5C8).copy(alpha = 0.08f),
        Color.Transparent
    )
    private val groundFloorColors = listOf(
        Color(0xFF252832).copy(alpha = 0.94f),
        Color(0xFF13151D)
    )
    private val groundRimNormalColors = listOf(
        Color(0xFF9AC9E8).copy(alpha = 0.45f),
        Color(0xFFFFF4CC).copy(alpha = 0.92f),
        SunsetGold.copy(alpha = 0.80f),
        Color(0xFF9AC9E8).copy(alpha = 0.45f)
    )
    private val groundRimTerrorColors = listOf(
        Color(0xFF9AC9E8).copy(alpha = 0.45f),
        UnblockableRed.copy(alpha = 0.92f),
        SunsetGold.copy(alpha = 0.80f),
        Color(0xFF9AC9E8).copy(alpha = 0.45f)
    )
    private val fallbackSkyColors = listOf(Color(0xFF39A8F6), Color(0xFF8CD7FF), Color(0xFFFFF5D4))
    private val beamOrbColors = listOf(ArcaneCoreWhite, ArcaneViolet, Color.Transparent)
    private val skyLeapBeamColors = listOf(Color.Transparent, SunsetEmberOrange.copy(alpha = 0.55f), SunsetGold.copy(alpha = 0.85f))

    // Geometry-keyed cached Brushes (rebuilt only when groundY/dimensions actually shift)
    private var cachedGodRayGroundY = Float.NaN
    private var cachedGodRayBrush: Brush? = null
    private var cachedFloorGroundY = Float.NaN
    private var cachedFloorHeight = Float.NaN
    private var cachedFloorBrush: Brush? = null
    private val cachedRimNormalBrush = Brush.horizontalGradient(colors = groundRimNormalColors)
    private val cachedRimTerrorBrush = Brush.horizontalGradient(colors = groundRimTerrorColors)
    private val mindControlMatrixValues = FloatArray(20)

    private fun buildMindControlBackdropFilter(worldTime: Float, isIntro: Boolean): ColorFilter {
        // Oscillating hue rotation + subtle contrast breathing so arena colors visibly come and go
        val wave = 0.5f + 0.5f * sin(worldTime * 2.5f)
        val mix = (if (isIntro) 0.45f else 0.24f) + (if (isIntro) 0.55f else 0.76f) * wave
        val theta = worldTime * 1.95f
        val cosA = cos(theta)
        val sinA = sin(theta)

        // Luminance-preserving RGB hue rotation matrix
        val r00 = 0.213f + cosA * 0.787f - sinA * 0.213f
        val r01 = 0.715f - cosA * 0.715f - sinA * 0.715f
        val r02 = 0.072f - cosA * 0.072f + sinA * 0.928f

        val r10 = 0.213f - cosA * 0.213f + sinA * 0.143f
        val r11 = 0.715f + cosA * 0.285f + sinA * 0.140f
        val r12 = 0.072f - cosA * 0.072f - sinA * 0.283f

        val r20 = 0.213f - cosA * 0.213f - sinA * 0.787f
        val r21 = 0.715f - cosA * 0.715f + sinA * 0.715f
        val r22 = 0.072f + cosA * 0.928f + sinA * 0.072f

        val inv = 1f - mix
        val tintWave = sin(worldTime * 4.3f)
        val m = mindControlMatrixValues
        m[0] = inv + mix * r00
        m[1] = mix * r01
        m[2] = mix * r02
        m[3] = 0f
        m[4] = (14f * tintWave) * mix

        m[5] = mix * r10
        m[6] = inv + mix * r11
        m[7] = mix * r12
        m[8] = 0f
        m[9] = (-18f * wave) * mix

        m[10] = mix * r20
        m[11] = mix * r21
        m[12] = inv + mix * r22
        m[13] = 0f
        m[14] = (20f * cos(worldTime * 3.1f)) * mix

        m[15] = 0f
        m[16] = 0f
        m[17] = 0f
        m[18] = 1f
        m[19] = 0f
        return ColorFilter.colorMatrix(ColorMatrix(m))
    }

    fun DrawScope.renderArena(
        snapshot: CombatSnapshot,
        backdropBitmap: ImageBitmap?,
        spriteBank: AnimeSpriteBank? = null
    ) {
        val tr = WorldTransform(size.width, size.height, snapshot.camera)

        // 1. Hand-Painted Multi-Layer Parallax Anime Backdrop (or safe fallback to daylight bitmap)
        drawDaylightBackdrop(snapshot, backdropBitmap, spriteBank, tr)

        // 2. Ambient Rising Sunlit Motes / Embers (behind fighters; omitted on serene warm-cream tutorial paper)
        if (snapshot.screenMode != ScreenMode.TUTORIAL) {
            drawParticles(snapshot.ambientEmbers, tr, alphaScale = 0.72f)
        }

        // 3. Stone Terrace Ground Glow, Blood Stains & Contact Shadows
        drawGroundFloor(snapshot, tr)

        // 4. Slow-Mo Speedlines & Dramatic Contrast Dimming behind duelists
        if (snapshot.slowMoOverlayAlpha > 0.01f) {
            drawSlowMoBackdrop(snapshot.slowMoOverlayAlpha, snapshot.worldTime)
        }

        // 5. Boss Telegraph Auras (Unblockable crimson ground surge / Sky-leap drop target / Angel flight path & updraft / Cosmic giant stomp, maze & rift portal)
        drawBossTelegraphAuras(snapshot, tr)
        val effBossForFx = if (snapshot.bossType == BossType.COSMIC_ENTITY && snapshot.cosmic.riftActive) {
            snapshot.cosmic.riftCurrentBoss ?: BossType.COSMIC_ENTITY
        } else {
            snapshot.bossType
        }
        if (effBossForFx == BossType.CELESTIAL_ANGEL) {
            with(AngelRenderer) {
                drawUpdraftVortex(snapshot, tr)
                drawAngelFlightTelegraph(snapshot, tr)
            }
        }
        if (snapshot.bossType == BossType.COSMIC_ENTITY) {
            with(CosmicRenderer) {
                drawCosmicGiantStompTelegraph(snapshot, tr)
                drawCosmicStarfallBulletHell(snapshot, tr)
                drawCosmicDimensionalRiftPortal(snapshot, tr)
            }
        }

        // 5b. Boss 2 Phase 3 (and Boss 5 Rift Mini Clone Storm) — Zoomed-Out Flying Kick Storm
        if ((snapshot.bossType == BossType.WHITE_KUNOICHI ||
                (snapshot.bossType == BossType.COSMIC_ENTITY && snapshot.cosmic.riftActive)) &&
            (snapshot.boss.action == BossAction.CLONE_STORM_100 || snapshot.flyingKickClones.isNotEmpty())
        ) {
            with(KunoichiRenderer) {
                drawCloneStorm100(snapshot, tr, spriteBank)
            }
        }

        // 5c. Boss 2 Phase 2 — Dramatic 2.35s Twin Shadow Split Ritual VFX
        val isKunoichiPhase2Split = snapshot.bossType == BossType.WHITE_KUNOICHI &&
            snapshot.boss.action == BossAction.PHASE_TRANSITION &&
            snapshot.boss.phase == 2
        val phase2SplitT = if (isKunoichiPhase2Split) {
            (snapshot.boss.actionTimer / snapshot.boss.actionDuration.coerceAtLeast(0.01f)).coerceIn(0f, 1f)
        } else {
            1f
        }
        if (isKunoichiPhase2Split) {
            with(KunoichiRenderer) {
                drawKunoichiPhase2SplitEffect(snapshot, tr)
            }
        }

        // 6. Slash Ribbon Trails (Boss + Twin Clone + Player)
        drawSlashRibbon(snapshot.bossTrail, tr, opacityScale = 0.36f, edgeAlphaScale = 0.45f)
        if (snapshot.twinCloneTrail.isNotEmpty()) {
            drawSlashRibbon(snapshot.twinCloneTrail, tr, opacityScale = 0.42f, edgeAlphaScale = 0.56f)
        }
        drawSlashRibbon(snapshot.playerTrail, tr, opacityScale = 0.85f, edgeAlphaScale = 0.90f)

        // 7a. Boss 2 Phase 2 (and Boss 5 Rift) Flanking Twin Shadow Clone
        snapshot.twinClone?.let { clone ->
            val showClone = clone.active && (!isKunoichiPhase2Split || phase2SplitT >= 0.34f)
            if (showClone) {
                val clonePose = StickmanRig.computeTwinClonePose(
                    clone = clone,
                    worldTime = snapshot.worldTime,
                    preset = snapshot.attackSpeedPreset,
                    isPhase2Split = isKunoichiPhase2Split,
                    splitProgress = phase2SplitT
                )
                val cloneJoints = StickmanRig.buildSkeleton(
                    rootX = clone.x,
                    rootY = clone.y,
                    facing = clone.facing,
                    scale = KunoichiRenderer.YUKINA_SCALE,
                    pose = clonePose,
                    swordLength = KunoichiRenderer.YUKINA_SWORD_LEN
                )
                with(KunoichiRenderer) {
                    drawTwinClone(clone, cloneJoints, tr, snapshot.worldTime, spriteBank)
                }
            }
        }

        // 7b. Active Boss Rig (Boss 1–5; in Boss 5 Phase 5 Dimensional Rifts, renders the summoned boss or all 4 quad bosses while Astralis floats above!)
        val isCosmicQuadClimax = snapshot.bossType == BossType.COSMIC_ENTITY &&
            snapshot.cosmic.riftActive &&
            snapshot.cosmic.quadStage != CosmicQuadStage.NONE
        val isCosmicMainBossDrop = isCosmicQuadClimax && snapshot.cosmic.quadStage == CosmicQuadStage.MAIN_BOSS_DROP
        val isCosmicRiftSummon = snapshot.bossType == BossType.COSMIC_ENTITY &&
            snapshot.cosmic.riftActive &&
            !isCosmicQuadClimax &&
            snapshot.cosmic.riftStage != CosmicRiftStage.IDLE &&
            snapshot.cosmic.riftCurrentBoss != null
        val hideBossDuringRiftIdle = snapshot.bossType == BossType.COSMIC_ENTITY &&
            snapshot.cosmic.riftActive &&
            ((!isCosmicQuadClimax && snapshot.cosmic.riftStage == CosmicRiftStage.IDLE) ||
                (isCosmicQuadClimax && !isCosmicMainBossDrop))
        if (snapshot.bossType == BossType.COSMIC_ENTITY && snapshot.cosmic.riftActive && !isCosmicMainBossDrop) {
            // Astralis hovering majestically above the arena orchestrating the ceiling dimensional rifts!
            val watcherBoss = snapshot.boss.copy(
                x = sin(snapshot.worldTime * 1.1f) * 110f,
                y = 295f + sin(snapshot.worldTime * 2.4f) * 12f,
                facing = if (snapshot.player.x >= 0f) 1f else -1f,
                action = BossAction.COSMIC_RIFT_GAUNTLET
            )
            val watcherPose = StickmanRig.computeBossPose(
                boss = watcherBoss,
                worldTime = snapshot.worldTime,
                preset = snapshot.attackSpeedPreset,
                bossType = BossType.COSMIC_ENTITY,
                cosmic = snapshot.cosmic
            )
            val watcherJoints = StickmanRig.buildSkeleton(
                rootX = watcherBoss.x,
                rootY = watcherBoss.y,
                facing = watcherBoss.facing,
                scale = CosmicRenderer.COSMIC_BASE_SCALE * 0.68f,
                pose = watcherPose,
                swordLength = CosmicRenderer.COSMIC_SWORD_LEN * 0.68f
            )
            with(CosmicRenderer) {
                drawCosmicBoss(
                    boss = watcherBoss,
                    cosmic = snapshot.cosmic.copy(giantScale = 0.68f),
                    joints = watcherJoints,
                    tr = tr,
                    worldTime = snapshot.worldTime,
                    spriteBank = spriteBank,
                    alpha = 0.82f
                )
            }
        }

        // 7b-quad. Boss 5 Phase 5 Climax: render all 4 summoned bosses simultaneously (non-active first, active attacker on top!)
        if (isCosmicQuadClimax && snapshot.cosmic.quadStage != CosmicQuadStage.OPENING_PORTALS) {
            val orderedFighters = snapshot.cosmic.quadFighters.sortedBy { if (it.isActiveAttacker) 1 else 0 }
            val fadeAlpha = if (isCosmicMainBossDrop) {
                (1f - (snapshot.cosmic.quadStageTimer / CombatEngine.COSMIC_QUAD_MAIN_DROP_SEC).coerceIn(0f, 1f)).coerceIn(0f, 1f)
            } else {
                1f
            }
            if (fadeAlpha > 0.04f) {
                for (fighter in orderedFighters) {
                    val fighterPose = StickmanRig.computeQuadFighterPose(
                        fighter = fighter,
                        worldTime = snapshot.worldTime,
                        preset = snapshot.attackSpeedPreset
                    )
                    val syntheticBoss = snapshot.boss.copy(
                        x = fighter.x,
                        y = fighter.y,
                        facing = fighter.facing,
                        action = when {
                            fighter.isTired -> BossAction.STAGGERED
                            fighter.isActiveAttacker -> BossAction.SWORD_COMBO
                            else -> BossAction.IDLE
                        },
                        actionTimer = if (fighter.isTired) snapshot.cosmic.quadStageTimer else fighter.hitSubTimer,
                        actionDuration = if (fighter.isTired) CombatEngine.COSMIC_QUAD_ALL_TIRED_SEC else 0.5f,
                        telegraphGlintAlpha = fighter.telegraphGlintAlpha,
                        dangerWarningAlpha = 0f,
                        hurtFlashTimer = 0f,
                        parryRecoilTimer = fighter.parryRecoilTimer,
                        parryRecoilDuration = fighter.parryRecoilDuration
                    )
                    when (fighter.bossType) {
                        BossType.WHITE_KUNOICHI -> {
                            val joints = StickmanRig.buildSkeleton(
                                rootX = fighter.x,
                                rootY = fighter.y,
                                facing = fighter.facing,
                                scale = KunoichiRenderer.YUKINA_SCALE,
                                pose = fighterPose,
                                swordLength = KunoichiRenderer.YUKINA_SWORD_LEN
                            )
                            with(KunoichiRenderer) {
                                drawKunoichiBoss(syntheticBoss, joints, tr, snapshot.worldTime, spriteBank, phase2SplitT = 1f)
                            }
                        }
                        BossType.MIND_READER -> {
                            val joints = StickmanRig.buildSkeleton(
                                rootX = fighter.x,
                                rootY = fighter.y,
                                facing = fighter.facing,
                                scale = MindReaderRenderer.MIND_READER_SCALE,
                                pose = fighterPose,
                                swordLength = MindReaderRenderer.MIND_SWORD_LEN
                            )
                            with(MindReaderRenderer) {
                                drawMindReaderBoss(syntheticBoss, snapshot.mindReader, snapshot.player, joints, tr, snapshot.worldTime, spriteBank)
                            }
                        }
                        BossType.CELESTIAL_ANGEL -> {
                            val joints = StickmanRig.buildSkeleton(
                                rootX = fighter.x,
                                rootY = fighter.y,
                                facing = fighter.facing,
                                scale = AngelRenderer.ANGEL_SCALE,
                                pose = fighterPose,
                                swordLength = AngelRenderer.ANGEL_SWORD_LEN
                            )
                            with(AngelRenderer) {
                                drawAngelBoss(
                                    boss = syntheticBoss,
                                    angel = AngelBossState(invisible = false, opacity = fadeAlpha),
                                    joints = joints,
                                    tr = tr,
                                    worldTime = snapshot.worldTime,
                                    spriteBank = spriteBank
                                )
                            }
                        }
                        else -> {
                            val joints = StickmanRig.buildSkeleton(
                                rootX = fighter.x,
                                rootY = fighter.y,
                                facing = fighter.facing,
                                scale = 1.18f,
                                pose = fighterPose,
                                swordLength = 152f
                            )
                            with(CharacterRenderer) {
                                drawBossCharacter(syntheticBoss, joints, tr, snapshot.worldTime, spriteBank)
                            }
                        }
                    }
                }
            }
        }

        val renderBossType: BossType = if (isCosmicRiftSummon) requireNotNull(snapshot.cosmic.riftCurrentBoss) else snapshot.bossType
        val bossPose = StickmanRig.computeBossPose(
            boss = snapshot.boss,
            worldTime = snapshot.worldTime,
            preset = snapshot.attackSpeedPreset,
            bossType = snapshot.bossType,
            mind = snapshot.mindReader,
            cosmic = snapshot.cosmic
        )
        if (!hideBossDuringRiftIdle) when (renderBossType) {
            BossType.WHITE_KUNOICHI -> {
                val kunoichiJoints = StickmanRig.buildSkeleton(
                    rootX = snapshot.boss.x,
                    rootY = snapshot.boss.y,
                    facing = snapshot.boss.facing,
                    scale = KunoichiRenderer.YUKINA_SCALE,
                    pose = bossPose,
                    swordLength = KunoichiRenderer.YUKINA_SWORD_LEN
                )
                with(KunoichiRenderer) {
                    drawKunoichiBoss(
                        boss = snapshot.boss,
                        joints = kunoichiJoints,
                        tr = tr,
                        worldTime = snapshot.worldTime,
                        spriteBank = spriteBank,
                        phase2SplitT = phase2SplitT
                    )
                }
            }
            BossType.MIND_READER -> {
                val mindJoints = StickmanRig.buildSkeleton(
                    rootX = snapshot.boss.x,
                    rootY = snapshot.boss.y,
                    facing = snapshot.boss.facing,
                    scale = MindReaderRenderer.MIND_READER_SCALE,
                    pose = bossPose,
                    swordLength = MindReaderRenderer.MIND_SWORD_LEN
                )
                with(MindReaderRenderer) {
                    drawMindReaderBoss(
                        boss = snapshot.boss,
                        mind = snapshot.mindReader,
                        player = snapshot.player,
                        joints = mindJoints,
                        tr = tr,
                        worldTime = snapshot.worldTime,
                        spriteBank = spriteBank
                    )
                }
            }
            BossType.CELESTIAL_ANGEL -> {
                val angelJoints = StickmanRig.buildSkeleton(
                    rootX = snapshot.boss.x,
                    rootY = snapshot.boss.y,
                    facing = snapshot.boss.facing,
                    scale = AngelRenderer.ANGEL_SCALE,
                    pose = bossPose,
                    swordLength = AngelRenderer.ANGEL_SWORD_LEN
                )
                with(AngelRenderer) {
                    drawAngelBoss(
                        boss = snapshot.boss,
                        angel = snapshot.angel,
                        joints = angelJoints,
                        tr = tr,
                        worldTime = snapshot.worldTime,
                        spriteBank = spriteBank
                    )
                }
            }
            BossType.COSMIC_ENTITY -> {
                val cosmicScale = CosmicRenderer.COSMIC_BASE_SCALE * snapshot.cosmic.giantScale
                val cosmicJoints = StickmanRig.buildSkeleton(
                    rootX = snapshot.boss.x,
                    rootY = snapshot.boss.y,
                    facing = snapshot.boss.facing,
                    scale = cosmicScale,
                    pose = bossPose,
                    swordLength = CosmicRenderer.COSMIC_SWORD_LEN * snapshot.cosmic.giantScale
                )
                with(CosmicRenderer) {
                    drawCosmicBoss(
                        boss = snapshot.boss,
                        cosmic = snapshot.cosmic,
                        joints = cosmicJoints,
                        tr = tr,
                        worldTime = snapshot.worldTime,
                        spriteBank = spriteBank
                    )
                }
            }
            BossType.CRIMSON_RONIN -> {
                val bossJoints = StickmanRig.buildSkeleton(
                    rootX = snapshot.boss.x,
                    rootY = snapshot.boss.y,
                    facing = snapshot.boss.facing,
                    scale = 1.18f,
                    pose = bossPose,
                    swordLength = 152f
                )
                with(CharacterRenderer) {
                    drawBossCharacter(snapshot.boss, bossJoints, tr, snapshot.worldTime, spriteBank)
                }
            }
        }

        // 8. Hero Detailed Ronin Samurai Rig (+ Cloud Arena & Starfall Bullet Hell hovering flying legs!)
        val heroInCloud = (snapshot.bossType == BossType.CELESTIAL_ANGEL && snapshot.angel.cloudArenaActive) ||
            (snapshot.bossType == BossType.COSMIC_ENTITY && snapshot.cosmic.starfallActive)
        val heroPose = StickmanRig.computePlayerPose(
            player = snapshot.player,
            worldTime = snapshot.worldTime,
            mindControlStage = snapshot.mindReader.mindControlStage,
            inCloudArena = heroInCloud
        )
        val heroJoints = StickmanRig.buildSkeleton(
            rootX = snapshot.player.x,
            rootY = snapshot.player.y,
            facing = snapshot.player.facing,
            scale = 1.0f,
            pose = heroPose,
            swordLength = CharacterRenderer.HERO_SWORD_LEN
        )
        with(CharacterRenderer) {
            drawHeroCharacter(
                player = snapshot.player,
                joints = heroJoints,
                tr = tr,
                worldTime = snapshot.worldTime,
                spriteBank = spriteBank,
                mindReader = snapshot.mindReader,
                inCloudArena = heroInCloud
            )
        }

        // 9. Ground Shockwaves (Sky-Leap Slam)
        drawShockwaves(snapshot.shockwaves, tr, snapshot.worldTime)

        // 10. Arcane Beam (Charging Orb + Targeting Line + Roaring Laser)
        drawArcaneBeam(snapshot.beam, tr, snapshot.worldTime)

        // 11. Pending -125ms Parry Grace Tension Rings (suppressed when Angel/Rift Seraf is invisible so player relies purely on audio!)
        val suppressInvisibleRing = effBossForFx == BossType.CELESTIAL_ANGEL && snapshot.angel.invisible
        if (!suppressInvisibleRing) {
            for (pending in snapshot.pendingImpacts) {
                drawPendingImpactRing(pending, tr)
            }
        }

        // 12. Localized Metallic Gleam Flashes on Successful Parries
        if (snapshot.parryFlashes.isNotEmpty()) {
            drawParryMetallicFlashes(snapshot.parryFlashes, tr)
        }

        // 13. Combat Sparks, Blood Spray & Dust Particles (foreground)
        drawParticles(snapshot.particles, tr, alphaScale = 1f)

        // 14. Full-Screen Cinematic Flashes, 2-Frame B&W Anime Impact Frame, Damage Vignette & Zone Feedback
        drawScreenOverlays(snapshot, tr)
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
        spriteBank: AnimeSpriteBank?,
        tr: WorldTransform
    ) {
        // Minimalist warm-cream menu paper backdrop for the interactive pre-battle tutorial!
        if (snapshot.screenMode == ScreenMode.TUTORIAL) {
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFFFAF8F2), Color(0xFFF7F4EC), Color(0xFFF1ECE0))
                )
            )
            return
        }

        val bossThemedBackdrop = when (snapshot.bossType) {
            BossType.CRIMSON_RONIN -> spriteBank?.bgRonin
            BossType.MIND_READER -> spriteBank?.bgMindReader
            BossType.CELESTIAL_ANGEL -> spriteBank?.bgAngelGround
            BossType.COSMIC_ENTITY -> spriteBank?.bgCosmic
            BossType.WHITE_KUNOICHI -> null // Yukina exclusively keeps the current sunlit cherry-blossom Torii parallax backdrop!
        }

        if (bossThemedBackdrop != null) {
            val camX = snapshot.camera.x
            val padX = (size.width * 0.14f).roundToInt()
            val padY = (size.height * 0.06f).roundToInt()
            val shiftX = (-camX * 0.12f).roundToInt().coerceIn(-padX, padX)
            val mindColorShiftActive = snapshot.bossType == BossType.MIND_READER &&
                (snapshot.mindReader.mindControlActive || snapshot.boss.action == BossAction.MIND_CONTROL_INTRO)
            val backdropFilter = if (mindColorShiftActive) {
                buildMindControlBackdropFilter(
                    worldTime = snapshot.worldTime,
                    isIntro = snapshot.boss.action == BossAction.MIND_CONTROL_INTRO
                )
            } else {
                null
            }
            drawImage(
                image = bossThemedBackdrop,
                dstOffset = IntOffset(-padX + shiftX, -padY),
                dstSize = IntSize(size.width.roundToInt() + padX * 2, size.height.roundToInt() + padY * 2),
                colorFilter = backdropFilter,
                filterQuality = FilterQuality.Low
            )
        } else if (spriteBank != null && spriteBank.hasParallaxBackdrop) {
            val camX = snapshot.camera.x
            val padX = (size.width * 0.14f).roundToInt()
            val padY = (size.height * 0.06f).roundToInt()
            val dstW = size.width.roundToInt() + padX * 2
            val dstH = size.height.roundToInt() + padY * 2

            // Layer 1: Hand-painted Makoto Shinkai / Ufotable sunlit sky & anime clouds
            val skyShift = (-camX * 0.03f).roundToInt().coerceIn(-padX, padX)
            spriteBank.bgSky?.let { sky ->
                drawImage(
                    image = sky,
                    dstOffset = IntOffset(-padX + skyShift, -padY),
                    dstSize = IntSize(dstW, dstH),
                    filterQuality = FilterQuality.Low
                )
            }

            // Layer 2: Transparent distant Japanese mountains & misty pines (slow parallax cam.x * 0.12f)
            val mtnShift = (-camX * 0.12f).roundToInt().coerceIn(-padX, padX)
            spriteBank.bgMountains?.let { mountains ->
                drawImage(
                    image = mountains,
                    dstOffset = IntOffset(-padX + mtnShift, -padY),
                    dstSize = IntSize(dstW, dstH),
                    filterQuality = FilterQuality.Low
                )
            }

            // Layer 3: Transparent vermilion Torii gate, stone lanterns & cherry blossom branches (cam.x * 0.30f)
            val toriiPadX = (size.width * 0.22f).roundToInt()
            val toriiShift = (-camX * 0.30f).roundToInt().coerceIn(-toriiPadX, toriiPadX)
            spriteBank.bgToriiMid?.let { torii ->
                drawImage(
                    image = torii,
                    dstOffset = IntOffset(-toriiPadX + toriiShift, -padY),
                    dstSize = IntSize(size.width.roundToInt() + toriiPadX * 2, dstH),
                    filterQuality = FilterQuality.Low
                )
            }
        } else if (backdropBitmap != null) {
            val parallaxX = (-snapshot.camera.x * 0.14f).toInt()
            val padX = (size.width * 0.08f).toInt()
            val padY = (size.height * 0.06f).toInt()
            drawImage(
                image = backdropBitmap,
                dstOffset = IntOffset(-padX + parallaxX, -padY),
                dstSize = IntSize(size.width.toInt() + padX * 2, size.height.toInt() + padY * 2),
                colorFilter = sunnyDaylightFilter,
                filterQuality = FilterQuality.Low
            )
            // Crisp sunny azure sky wash so fallback also reads as a bright sunny day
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
        } else {
            drawRect(
                brush = Brush.verticalGradient(colors = fallbackSkyColors)
            )
        }

        // Bright high daytime sun + radiant white-gold glow
        val sunCenter = Offset(size.width * 0.50f - snapshot.camera.x * 0.08f, size.height * 0.21f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = sunColors,
                center = sunCenter,
                radius = size.height * 0.52f
            ),
            radius = size.height * 0.52f,
            center = sunCenter
        )

        // Diagonal sunlit god-rays slanting across the mountain arena (reusing Path + cached Brush!)
        val godRayBrush = if (cachedGodRayGroundY == tr.groundScreenY && cachedGodRayBrush != null) {
            cachedGodRayBrush!!
        } else {
            Brush.verticalGradient(colors = godRayColors, startY = 0f, endY = tr.groundScreenY).also {
                cachedGodRayGroundY = tr.groundScreenY
                cachedGodRayBrush = it
            }
        }
        val rayDrift = sin(snapshot.worldTime * 0.45f) * size.width * 0.018f
        for (i in 0 until 4) {
            val baseX = sunCenter.x - size.width * 0.16f + i * size.width * 0.13f + rayDrift
            val rayWidth = size.width * (0.055f + (i % 2) * 0.025f)
            reusableRayPath.rewind()
            reusableRayPath.moveTo(baseX, 0f)
            reusableRayPath.lineTo(baseX + rayWidth, 0f)
            reusableRayPath.lineTo(baseX + rayWidth * 2.5f + size.width * 0.12f, tr.groundScreenY)
            reusableRayPath.lineTo(baseX + size.width * 0.10f, tr.groundScreenY)
            reusableRayPath.close()
            drawPath(path = reusableRayPath, brush = godRayBrush)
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
                style = stroke4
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
                reusableBoltPath.rewind()
                reusableBoltPath.moveTo(boltX, 0f)
                reusableBoltPath.lineTo(boltX - 24f, size.height * 0.22f)
                reusableBoltPath.lineTo(boltX + 18f, size.height * 0.44f)
                reusableBoltPath.lineTo(boltX - 30f, size.height * 0.68f)
                reusableBoltPath.lineTo(boltX + 8f, tr.groundScreenY)
                drawPath(reusableBoltPath, color = UnblockableRed.copy(alpha = 0.55f * boltAlpha), style = stroke8Round)
                drawPath(reusableBoltPath, color = Color(0xFFFFE5EA).copy(alpha = 0.85f * boltAlpha), style = stroke2_6Round)
            }
        }

        // Boss 4 Phase 3 — High-Altitude Celestial Cloud Sea Sky Backdrop!
        val cloudBlend = snapshot.angel.cloudBlend.coerceIn(0f, 1f)
        if (cloudBlend > 0.01f) {
            val cloudBmp = spriteBank?.bgClouds
            if (cloudBmp != null) {
                val padX = (size.width * 0.14f).roundToInt()
                val padY = (size.height * 0.08f).roundToInt()
                val shiftX = (-snapshot.camera.x * 0.09f).roundToInt().coerceIn(-padX, padX)
                val shiftY = ((snapshot.camera.y - 235f) * 0.14f).roundToInt().coerceIn(-padY, padY)
                drawImage(
                    image = cloudBmp,
                    dstOffset = IntOffset(-padX + shiftX, -padY + shiftY),
                    dstSize = IntSize(size.width.roundToInt() + padX * 2, size.height.roundToInt() + padY * 2),
                    alpha = cloudBlend,
                    filterQuality = FilterQuality.Low
                )
            } else {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF287CD4).copy(alpha = cloudBlend),
                            Color(0xFF88D4FF).copy(alpha = cloudBlend),
                            Color(0xFFFFF7E2).copy(alpha = cloudBlend)
                        )
                    )
                )
            }
            // Gently drifting sunlit white-gold cloud wisps & sky wind lines in the clouds
            val drift = (snapshot.worldTime * 34f) % (size.width + 240f)
            for (c in 0..5) {
                val cx = ((c * size.width * 0.24f - drift) % (size.width + 240f) + (size.width + 240f)) % (size.width + 240f) - 120f
                val cy = size.height * (0.76f + (c % 3) * 0.09f)
                val rw = size.width * (0.16f + (c % 2) * 0.08f)
                val rh = size.height * (0.09f + (c % 2) * 0.04f)
                drawOval(
                    color = Color(0xFFFFFDF6).copy(alpha = 0.42f * cloudBlend),
                    topLeft = Offset(cx - rw * 0.5f, cy - rh * 0.5f),
                    size = Size(rw, rh)
                )
            }
        }
    }

    private fun DrawScope.drawGroundFloor(snapshot: CombatSnapshot, tr: WorldTransform) {
        if (snapshot.screenMode == ScreenMode.TUTORIAL) {
            val groundY = tr.groundScreenY
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFFEEE8DA), Color(0xFFE5DEC9)),
                    startY = groundY,
                    endY = size.height
                ),
                topLeft = Offset(0f, groundY),
                size = Size(size.width, max(0f, size.height - groundY))
            )
            drawLine(
                color = Color(0xFF161514).copy(alpha = 0.28f),
                start = Offset(0f, groundY),
                end = Offset(size.width, groundY),
                strokeWidth = 2.0f
            )
            drawContactShadow(tr.toScreen(snapshot.player.x, 0f), tr.len(42f), snapshot.player.y)
            drawContactShadow(tr.toScreen(snapshot.boss.x, 0f), tr.len(48f), snapshot.boss.y)
            return
        }

        // Hide ground terrace once ascended high into the Phase 3 Cloud Arena!
        val cloudBlend = snapshot.angel.cloudBlend.coerceIn(0f, 1f)
        if (cloudBlend >= 0.85f) return

        val groundAlpha = (1f - cloudBlend * 1.18f).coerceIn(0f, 1f)
        val groundY = tr.groundScreenY
        val floorBrush = if (cachedFloorGroundY == groundY && cachedFloorHeight == size.height && cachedFloorBrush != null) {
            cachedFloorBrush!!
        } else {
            Brush.verticalGradient(colors = groundFloorColors, startY = groundY, endY = size.height).also {
                cachedFloorGroundY = groundY
                cachedFloorHeight = size.height
                cachedFloorBrush = it
            }
        }
        // Crisp sunlit dark-slate stone terrace floor so character footing pops sharply
        drawRect(
            brush = floorBrush,
            topLeft = Offset(0f, groundY),
            size = Size(size.width, max(0f, size.height - groundY)),
            alpha = groundAlpha
        )

        // Bright sunlit warm-gold stone edge rim along the terrace
        drawLine(
            brush = if (snapshot.frenzyTerrorFactor > 0.25f) cachedRimTerrorBrush else cachedRimNormalBrush,
            start = Offset(0f, groundY),
            end = Offset(size.width, groundY),
            strokeWidth = 3.2f,
            alpha = groundAlpha
        )

        // Persistent blood splatters resting on the stone terrace
        if (snapshot.bloodStains.isNotEmpty() && cloudBlend < 0.2f) {
            drawBloodStains(snapshot.bloodStains, tr)
        }

        // Contact shadows beneath Player, Boss & Phase 2 Twin Clone (hidden when Angel is invisible or during Starfall Bullet Hell!)
        if (cloudBlend < 0.2f && !snapshot.cosmic.starfallActive) {
            drawContactShadow(tr.toScreen(snapshot.player.x, 0f), tr.len(42f), snapshot.player.y)
            val bossShadowAlpha = if (snapshot.bossType == BossType.CELESTIAL_ANGEL ||
                (snapshot.bossType == BossType.COSMIC_ENTITY && snapshot.cosmic.riftCurrentBoss == BossType.CELESTIAL_ANGEL)
            ) {
                AngelRenderer.effectiveOpacity(snapshot.boss, snapshot.angel)
            } else {
                1f
            }
            if (snapshot.boss.y < 460f && bossShadowAlpha > 0.05f) {
                val bossShadowRadius = when (snapshot.bossType) {
                    BossType.WHITE_KUNOICHI -> 42f
                    BossType.COSMIC_ENTITY -> 56f * snapshot.cosmic.giantScale
                    else -> 54f
                }
                drawContactShadow(tr.toScreen(snapshot.boss.x, 0f), tr.len(bossShadowRadius), snapshot.boss.y, bossShadowAlpha)
            }
            snapshot.twinClone?.let { clone ->
                if (clone.active) {
                    drawContactShadow(tr.toScreen(clone.x, 0f), tr.len(36f), clone.y)
                }
            }
        }
    }

    private fun DrawScope.drawBloodStains(stains: List<BloodStain>, tr: WorldTransform) {
        val groundY = tr.groundScreenY
        for (stain in stains) {
            val fade = (stain.life / 1.4f).coerceIn(0f, 1f)
            val center = tr.toScreen(stain.x, 0f)
            val rx = tr.len(stain.radiusX)
            val ry = (rx * 0.22f).coerceIn(2.2f, 8.5f)
            // Outer soaked crimson stain on terrace stone
            drawOval(
                color = Color(0xFF6B0412).copy(alpha = 0.72f * fade),
                topLeft = Offset(center.x - rx, groundY - ry * 0.35f + 1.8f),
                size = Size(rx * 2f, ry * 1.4f)
            )
            // Darker wet center pool
            drawOval(
                color = Color(0xFF3E0109).copy(alpha = 0.85f * fade),
                topLeft = Offset(center.x - rx * 0.58f, groundY - ry * 0.15f + 2.2f),
                size = Size(rx * 1.16f, ry * 0.9f)
            )
            // Subtle sunlit wet sheen along rim
            drawOval(
                color = Color(0xFFD4243B).copy(alpha = 0.38f * fade),
                topLeft = Offset(center.x - rx * 0.42f, groundY + 1.6f),
                size = Size(rx * 0.48f, ry * 0.36f)
            )
        }
    }

    private fun DrawScope.drawContactShadow(
        center: Offset,
        radiusX: Float,
        heightAboveGround: Float,
        opacityScale: Float = 1f
    ) {
        val scale = (1f - heightAboveGround / 360f).coerceIn(0.25f, 1f)
        drawOval(
            color = Color.Black.copy(alpha = 0.56f * scale * opacityScale.coerceIn(0f, 1f)),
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
    // COMBAT VFX: SLASH TRAILS, METALLIC PARRY GLEAMS, SHOCKWAVES, ARCANE BEAM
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

            reusableSlashPath.rewind()
            reusableSlashPath.moveTo(p1.x, p1.y)
            reusableSlashPath.lineTo(p2.x, p2.y)
            reusableSlashPath.lineTo(b2.x, b2.y)
            reusableSlashPath.lineTo(b1.x, b1.y)
            reusableSlashPath.close()
            drawPath(reusableSlashPath, color = cur.color.copy(alpha = alpha * 0.62f * opacityScale))
            drawLine(
                color = SunsetPaleGold.copy(alpha = alpha * 0.88f * edgeAlphaScale),
                start = p1,
                end = p2,
                strokeWidth = (2.8f * alpha + 1.2f) * (0.65f + 0.35f * edgeAlphaScale),
                cap = StrokeCap.Round
            )
        }
    }

    private fun DrawScope.drawBossTelegraphAuras(snapshot: CombatSnapshot, tr: WorldTransform) {
        val b = snapshot.boss
        // Sky-leap slam vertical drop beam guide while airborne
        if (b.action == BossAction.SKY_LEAP_SLAM && b.y > 40f) {
            val top = tr.toScreen(b.x, b.y)
            val floor = tr.toScreen(b.x, 0f)
            drawLine(
                brush = Brush.verticalGradient(
                    colors = skyLeapBeamColors,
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
                style = stroke3
            )
        }

        // Unblockable straight overhead execution vertical crimson pillar & floor cleave zone
        if (b.action == BossAction.UNBLOCKABLE_THRUST && b.dangerWarningAlpha > 0.05f) {
            val a = b.dangerWarningAlpha
            val zoneCenterX = b.x + b.facing * 128f
            val zoneFloor = tr.toScreen(zoneCenterX, 0f)
            val zoneTop = tr.toScreen(zoneCenterX, 270f)
            val halfW = tr.len(64f)

            // Vertical crimson guillotine column showing overhead strike cannot be jumped or ducked
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color(0xFF9E061E).copy(alpha = 0.18f * a),
                        UnblockableRed.copy(alpha = 0.34f * a)
                    ),
                    startY = zoneTop.y,
                    endY = zoneFloor.y
                ),
                topLeft = Offset(zoneFloor.x - halfW, zoneTop.y),
                size = Size(halfW * 2f, max(0f, zoneFloor.y - zoneTop.y))
            )
            // Razor vertical cleave centerline
            drawLine(
                brush = Brush.verticalGradient(
                    colors = listOf(Color.Transparent, UnblockableRed.copy(alpha = 0.78f * a), Color(0xFFFFD8DE).copy(alpha = 0.88f * a)),
                    startY = zoneTop.y,
                    endY = zoneFloor.y
                ),
                start = zoneTop,
                end = zoneFloor,
                strokeWidth = tr.len(4.5f)
            )
            // Glowing crimson impact zone oval on the stone floor
            drawOval(
                color = UnblockableRed.copy(alpha = 0.55f * a),
                topLeft = Offset(zoneFloor.x - halfW, zoneFloor.y - tr.len(8f)),
                size = Size(halfW * 2f, tr.len(16f)),
                style = stroke3_2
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

            // Jagged fiery crescent shockwave surging along the floor (reusing Path!)
            reusableShockwavePath.rewind()
            reusableShockwavePath.moveTo(base.x - dir * w * 0.8f, base.y)
            reusableShockwavePath.quadraticTo(base.x + dir * w * 0.2f, base.y - h * 0.35f, base.x + dir * w * 0.65f, base.y - h)
            reusableShockwavePath.quadraticTo(base.x + dir * w * 0.95f, base.y - h * 0.45f, base.x + dir * w * 0.5f, base.y)
            reusableShockwavePath.close()
            drawPath(
                path = reusableShockwavePath,
                brush = Brush.verticalGradient(
                    colors = listOf(SunsetPaleGold.copy(alpha = alpha), SunsetEmberOrange.copy(alpha = alpha), SunsetCrimson.copy(alpha = alpha)),
                    startY = base.y - h,
                    endY = base.y
                )
            )
            // Outer energy crest
            drawPath(reusableShockwavePath, color = SunsetGold.copy(alpha = alpha), style = stroke3_5)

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
        // Auto-aim beam ray straight through airborne player when they jump, else horizontal chest-level ray!
        val beamEnd: Offset = if (beam.aimingAirborne) {
            val aimScreen = tr.toScreen(beam.aimTargetX, beam.aimTargetY)
            val dx = aimScreen.x - origin.x
            val dy = aimScreen.y - origin.y
            val len = hypot(dx, dy).coerceAtLeast(1f)
            val span = hypot(size.width, size.height) * 1.15f
            Offset(origin.x + (dx / len) * span, origin.y + (dy / len) * span)
        } else {
            Offset(if (beam.direction < 0f) 0f else size.width, origin.y)
        }

        if (beam.charging) {
            val p = beam.chargeProgress
            val orbR = tr.len(16f + p * 26f)

            // Thin targeting laser sightline showing exact beam trajectory (hold duck below!)
            val sightAlpha = (0.35f + 0.65f * p) * (0.65f + 0.35f * sin(worldTime * 42f))
            drawLine(
                color = ArcaneViolet.copy(alpha = sightAlpha * 0.55f),
                start = origin,
                end = beamEnd,
                strokeWidth = tr.len(4f + p * 5f)
            )
            drawLine(
                color = ArcaneCoreWhite.copy(alpha = sightAlpha),
                start = origin,
                end = beamEnd,
                strokeWidth = 2.5f
            )

            // Swirling Arcane Magic Circle + Charging Orb at Boss's outstretched palm
            drawCircle(
                brush = Brush.radialGradient(
                    colors = beamOrbColors,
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
                style = stroke3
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

            // Outer violet-crimson plasma aura (works seamlessly both horizontal and auto-aimed upward!)
            drawLine(
                color = ArcaneViolet.copy(alpha = 0.68f * fade),
                start = origin,
                end = beamEnd,
                strokeWidth = halfH * 2.75f,
                cap = StrokeCap.Round
            )
            drawLine(
                color = SunsetGold.copy(alpha = 0.88f * fade),
                start = origin,
                end = beamEnd,
                strokeWidth = halfH * 1.55f,
                cap = StrokeCap.Round
            )
            // Blinding hot white core
            drawLine(
                color = ArcaneCoreWhite.copy(alpha = 0.96f * fade),
                start = origin,
                end = beamEnd,
                strokeWidth = halfH * 0.82f,
                cap = StrokeCap.Round
            )

            // Origin blast flare
            drawCircle(
                brush = Brush.radialGradient(
                    colors = beamOrbColors,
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
        val norm = (pending.remainingSec / 0.120f).coerceIn(0f, 1f)
        val radius = tr.len(16f + (1f - norm) * 28f)
        drawCircle(
            color = ParryFlashGold.copy(alpha = norm * 0.9f),
            radius = radius,
            center = pos,
            style = stroke4_5
        )
    }

    private fun DrawScope.drawParryMetallicFlashes(flashes: List<ParryMetallicFlash>, tr: WorldTransform) {
        for (flash in flashes) {
            val norm = (flash.life / flash.maxLife).coerceIn(0f, 1f)
            val expand = 1f - norm
            val alpha = (norm * norm * 0.72f + norm * 0.28f).coerceIn(0f, 1f)
            val center = tr.toScreen(flash.x, flash.y)
            val baseR = tr.len(34f * flash.scale)

            // 1. Subtle cool silver-platinum specular bloom
            val bloomR = baseR * (0.85f + expand * 0.95f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.88f * alpha),
                        Color(0xFFDCEBFF).copy(alpha = 0.46f * alpha),
                        Color(0xFFFFF0B8).copy(alpha = 0.20f * alpha),
                        Color.Transparent
                    ),
                    center = center,
                    radius = bloomR
                ),
                radius = bloomR,
                center = center
            )

            // 2. Thin expanding steel refraction shock ring
            val ringR = baseR * (0.42f + expand * 1.45f)
            drawCircle(
                color = Color(0xFFEAF4FF).copy(alpha = 0.58f * norm),
                radius = ringR,
                center = center,
                style = Stroke(width = (3.0f * norm + 0.8f))
            )

            // 3. Sharp anamorphic metallic streak + perpendicular steel needle glint
            val rad = flash.angleDeg * (PI / 180.0)
            val cosA = cos(rad).toFloat()
            val sinA = sin(rad).toFloat()
            val longLen = baseR * (1.85f + expand * 1.05f)
            val shortLen = baseR * (0.82f + expand * 0.36f)

            val streakStart = Offset(center.x - cosA * longLen, center.y - sinA * longLen)
            val streakEnd = Offset(center.x + cosA * longLen, center.y + sinA * longLen)
            drawLine(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color(0xFFDCEBFF).copy(alpha = 0.78f * alpha),
                        Color.White.copy(alpha = 0.96f * alpha),
                        Color(0xFFDCEBFF).copy(alpha = 0.78f * alpha),
                        Color.Transparent
                    ),
                    start = streakStart,
                    end = streakEnd
                ),
                start = streakStart,
                end = streakEnd,
                strokeWidth = (4.2f * norm + 1.1f),
                cap = StrokeCap.Round
            )

            // Cross metallic glint needle
            val crossStart = Offset(center.x + sinA * shortLen, center.y - cosA * shortLen)
            val crossEnd = Offset(center.x - sinA * shortLen, center.y + cosA * shortLen)
            drawLine(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color(0xFFFFF4CC).copy(alpha = 0.72f * alpha),
                        Color.White.copy(alpha = 0.94f * alpha),
                        Color(0xFFFFF4CC).copy(alpha = 0.72f * alpha),
                        Color.Transparent
                    ),
                    start = crossStart,
                    end = crossEnd
                ),
                start = crossStart,
                end = crossEnd,
                strokeWidth = (2.8f * norm + 0.9f),
                cap = StrokeCap.Round
            )

            // Crisp bright specular pinpoint core
            drawCircle(
                color = Color.White.copy(alpha = 0.95f * alpha),
                radius = tr.len(4.6f * flash.scale) * norm.coerceAtLeast(0.25f),
                center = center
            )

            // 4. EXTRA ultra-fast (~85ms) razor-bright katana light gleam snapping across the clash point!
            val ultraFastBurst = ((norm - 0.56f) / 0.44f).coerceIn(0f, 1f)
            if (ultraFastBurst > 0.01f) {
                val burstQuad = ultraFastBurst * ultraFastBurst
                val slashRad = (flash.angleDeg - 42f) * (PI / 180.0)
                val sCos = cos(slashRad).toFloat()
                val sSin = sin(slashRad).toFloat()
                val gleamHalfLen = baseR * (2.9f + (1f - ultraFastBurst) * 1.4f)
                val gleamHalfW = tr.len(7.5f * flash.scale) * ultraFastBurst
                val nx = -sSin
                val ny = sCos

                reusableSlashPath.rewind()
                reusableSlashPath.moveTo(center.x - sCos * gleamHalfLen, center.y - sSin * gleamHalfLen)
                reusableSlashPath.lineTo(center.x + nx * gleamHalfW, center.y + ny * gleamHalfW)
                reusableSlashPath.lineTo(center.x + sCos * gleamHalfLen, center.y + sSin * gleamHalfLen)
                reusableSlashPath.lineTo(center.x - nx * gleamHalfW, center.y - ny * gleamHalfW)
                reusableSlashPath.close()

                // Luminous gold-platinum outer katana gleam
                drawPath(
                    path = reusableSlashPath,
                    color = ParryFlashGold.copy(alpha = 0.72f * ultraFastBurst)
                )
                // Blinding incandescent white core razor streak
                drawLine(
                    color = Color.White.copy(alpha = 0.98f * ultraFastBurst),
                    start = Offset(center.x - sCos * gleamHalfLen * 1.15f, center.y - sSin * gleamHalfLen * 1.15f),
                    end = Offset(center.x + sCos * gleamHalfLen * 1.15f, center.y + sSin * gleamHalfLen * 1.15f),
                    strokeWidth = (5.5f * burstQuad + 1.5f),
                    cap = StrokeCap.Round
                )
                // Tight flash starburst right at blade contact
                drawCircle(
                    color = Color.White.copy(alpha = 0.92f * burstQuad),
                    radius = baseR * 0.52f * ultraFastBurst,
                    center = center
                )
            }
        }
    }

    private fun DrawScope.drawParticles(particles: List<Particle>, tr: WorldTransform, alphaScale: Float) {
        for (pt in particles) {
            val pos = tr.toScreen(pt.x, pt.y)
            val a = (pt.life / pt.maxLife).coerceIn(0f, 1f) * alphaScale
            when (pt.kind) {
                ParticleKind.SPARK -> {
                    val tail = Offset(pos.x - pt.vx * 0.018f, pos.y + pt.vy * 0.018f)
                    drawLine(
                        color = pt.color.copy(alpha = a),
                        start = pos,
                        end = tail,
                        strokeWidth = tr.len(pt.size * 0.45f).coerceAtLeast(1.8f),
                        cap = StrokeCap.Round
                    )
                }
                ParticleKind.BLOOD_DROP -> {
                    val tail = Offset(pos.x - pt.vx * 0.022f, pos.y + pt.vy * 0.022f)
                    val dropW = tr.len(pt.size * 0.56f).coerceIn(2.0f, 7.2f)
                    // Deep arterial droplet trail
                    drawLine(
                        color = pt.color.copy(alpha = (a * 0.96f).coerceIn(0f, 1f)),
                        start = pos,
                        end = tail,
                        strokeWidth = dropW,
                        cap = StrokeCap.Round
                    )
                    // Leading glossy blood bead
                    drawCircle(
                        color = Color(0xFFCC1028).copy(alpha = (a * 0.92f).coerceIn(0f, 1f)),
                        radius = dropW * 0.62f,
                        center = pos
                    )
                    drawCircle(
                        color = Color(0xFFFF8896).copy(alpha = (a * 0.45f).coerceIn(0f, 1f)),
                        radius = dropW * 0.24f,
                        center = Offset(pos.x - dropW * 0.14f, pos.y - dropW * 0.14f)
                    )
                }
                ParticleKind.BLOOD_MIST -> {
                    val radius = tr.len(pt.size * (1.75f - a * 0.72f))
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                pt.color.copy(alpha = (a * 0.48f).coerceIn(0f, 1f)),
                                Color(0xFF56040F).copy(alpha = (a * 0.24f).coerceIn(0f, 1f)),
                                Color.Transparent
                            ),
                            center = pos,
                            radius = radius.coerceAtLeast(1f)
                        ),
                        radius = radius.coerceAtLeast(1f),
                        center = pos
                    )
                }
                ParticleKind.DUST -> {
                    drawCircle(
                        color = pt.color.copy(alpha = a * 0.55f),
                        radius = tr.len(pt.size * (1.2f - a * 0.4f)),
                        center = pos
                    )
                }
            }
        }
    }

    private fun DrawScope.drawScreenOverlays(snapshot: CombatSnapshot, tr: WorldTransform) {
        // 2-Frame (~0.032s) High-Contrast Black-and-White Anime Impact Frame (strictly for heavy damage / finishers, NEVER on block!)
        val impactFrameElapsed: Float? = when {
            snapshot.playerDamageVignette in 0.77f..0.85f -> (0.85f - snapshot.playerDamageVignette) / 2.4f
            snapshot.playerDamageVignette >= 0.92f -> (1.0f - snapshot.playerDamageVignette) / 2.4f
            snapshot.boss.hurtFlashTimer >= 0.185f &&
                (snapshot.player.action == PlayerAction.ATTACK_3 || snapshot.player.action == PlayerAction.SLOWMO_COUNTER) -> 0.008f
            else -> null
        }
        if (impactFrameElapsed != null && impactFrameElapsed in 0f..0.032f) {
            drawAnimeImpactFrame(
                elapsedSec = impactFrameElapsed,
                worldTime = snapshot.worldTime,
                impactCenter = Offset(size.width * 0.5f, size.height * 0.48f)
            )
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

        // Boss 3 Mind Reader — oscillating psychedelic screen color shifts & pulsing psychic vignette during Mind Control
        if (snapshot.bossType == BossType.MIND_READER) {
            val mind = snapshot.mindReader
            val isMindControlIntro = snapshot.boss.action == BossAction.MIND_CONTROL_INTRO
            val isMindColorPulse = mind.mindControlActive || isMindControlIntro
            if (isMindColorPulse) {
                val t = snapshot.worldTime
                val breath = 0.5f + 0.5f * sin(t * 3.0f)
                val crossWave = 0.5f + 0.5f * sin(t * 1.75f + 1.1f)
                val glitchSpike = if (sin(t * 13.7f) * cos(t * 5.9f) > 0.76f) 0.12f else 0f

                // Smoothly cycling surreal color washes (crimson-magenta <-> hallucination violet <-> eerie cyan)
                val primaryHue = lerp(
                    lerp(Color(0xFFE01458), Color(0xFF7B1AFF), crossWave),
                    Color(0xFF12D6DE),
                    (0.5f + 0.5f * sin(t * 1.15f + 2.4f)) * 0.65f
                )
                val secondaryHue = lerp(
                    Color(0xFF420868),
                    Color(0xFFC40D36),
                    0.5f + 0.5f * cos(t * 2.1f)
                )

                // Full-screen pulsing color wash that visibly comes and goes
                val washAlpha = ((if (isMindControlIntro) 0.14f else 0.07f) +
                    breath * (if (isMindControlIntro) 0.22f else 0.21f) +
                    glitchSpike).coerceIn(0f, 0.38f)
                val shiftOffset = sin(t * 2.2f) * size.width * 0.28f
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            primaryHue.copy(alpha = washAlpha),
                            secondaryHue.copy(alpha = washAlpha * 0.62f),
                            primaryHue.copy(alpha = washAlpha * 0.88f)
                        ),
                        start = Offset(shiftOffset, 0f),
                        end = Offset(size.width + shiftOffset, size.height)
                    )
                )

                // Opposing chromatic edge curtains pulsing side-to-side
                val sidePulse = 0.5f + 0.5f * sin(t * 4.4f)
                val leftEdgeColor = lerp(Color(0xFFFF1868), Color(0xFF14E0E8), sidePulse)
                val rightEdgeColor = lerp(Color(0xFF14E0E8), Color(0xFF9E2BFF), sidePulse)
                val edgeAlpha = (0.14f + 0.16f * breath + glitchSpike * 0.7f).coerceIn(0f, 0.34f)
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(leftEdgeColor.copy(alpha = edgeAlpha), Color.Transparent),
                        startX = 0f,
                        endX = size.width * 0.36f
                    ),
                    size = Size(size.width * 0.36f, size.height)
                )
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(Color.Transparent, rightEdgeColor.copy(alpha = edgeAlpha)),
                        startX = size.width * 0.64f,
                        endX = size.width
                    ),
                    topLeft = Offset(size.width * 0.64f, 0f),
                    size = Size(size.width * 0.36f, size.height)
                )

                // Breathing abyssal violet-crimson radial vignette framing the hall
                val vigAlpha = (if (isMindControlIntro) 0.44f else 0.26f) + 0.16f * breath
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.Transparent,
                            secondaryHue.copy(alpha = vigAlpha * 0.65f),
                            Color(0xFF14021E).copy(alpha = vigAlpha)
                        ),
                        center = Offset(size.width * 0.5f, size.height * 0.5f),
                        radius = hypot(size.width, size.height) * 0.54f
                    )
                )
            } else if (snapshot.boss.action == BossAction.MIND_REPLAY_INTRO) {
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color(0xFF420A5C).copy(alpha = 0.22f),
                            Color(0xFF1A0326).copy(alpha = 0.30f)
                        ),
                        center = Offset(size.width * 0.5f, size.height * 0.5f),
                        radius = hypot(size.width, size.height) * 0.54f
                    )
                )
            }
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

    /**
     * Authentic 2-frame (~0.032s) hand-drawn Japanese anime B&W Impact Frame:
     * Frame 1 (0..16ms): Stark white wash + razor-sharp black sumi-e radial speedlines.
     * Frame 2 (16..32ms): Inverted high-contrast ink-black flash + blinding white radial streaks.
     */
    private fun DrawScope.drawAnimeImpactFrame(
        elapsedSec: Float,
        worldTime: Float,
        impactCenter: Offset
    ) {
        val isFrame1 = elapsedSec < 0.016f
        val washColor = if (isFrame1) Color.White.copy(alpha = 0.56f) else Color(0xFF09090D).copy(alpha = 0.48f)
        val lineColor = if (isFrame1) Color(0xFF0A0A0F).copy(alpha = 0.90f) else Color.White.copy(alpha = 0.92f)
        val accentRingColor = if (isFrame1) Color(0xFF0A0A0F).copy(alpha = 0.85f) else Color.White.copy(alpha = 0.88f)

        drawRect(color = washColor)

        val outerR = hypot(size.width, size.height) * 0.85f
        val innerR = min(size.width, size.height) * (if (isFrame1) 0.16f else 0.22f)
        val rayCount = 32
        for (i in 0 until rayCount) {
            val ang = (i.toFloat() / rayCount) * (PI * 2.0) + worldTime * 1.3 + (if (isFrame1) 0.0 else 0.09)
            val jitter = 0.78f + 0.44f * sin(i * 4.3f + worldTime * 19f)
            val start = Offset(
                impactCenter.x + (cos(ang) * innerR * jitter).toFloat(),
                impactCenter.y + (sin(ang) * innerR * jitter).toFloat()
            )
            val end = Offset(
                impactCenter.x + (cos(ang) * outerR).toFloat(),
                impactCenter.y + (sin(ang) * outerR).toFloat()
            )
            drawLine(
                color = lineColor,
                start = start,
                end = end,
                strokeWidth = if (i % 3 == 0) 6.5f else if (i % 2 == 0) 3.6f else 2.0f,
                cap = StrokeCap.Butt
            )
        }

        // Sharp concentric ink shock ring framing the clash point
        drawCircle(
            color = accentRingColor,
            radius = innerR * 0.85f,
            center = impactCenter,
            style = if (isFrame1) stroke6 else stroke4_2
        )
    }
}
