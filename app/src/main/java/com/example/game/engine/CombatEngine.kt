package com.example.game.engine

import androidx.compose.ui.graphics.Color
import com.example.game.boss.BossCatalog
import com.example.game.boss.BossDefinition
import com.example.game.boss.CelestialAngelBoss
import com.example.game.boss.CosmicEntityBoss
import com.example.game.boss.CrimsonRoninBoss
import com.example.game.boss.MindReaderBoss
import com.example.game.boss.WhiteShadowKunoichiBoss
import com.example.game.i18n.GameLanguage
import com.example.game.i18n.GameStrings
import com.example.game.model.*
import com.example.ui.theme.*
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sin
import kotlin.random.Random

class CombatEngine(
    initialBossDef: BossDefinition = CrimsonRoninBoss,
    private val onSoundEvent: (CombatSoundEvent) -> Unit = {},
    private val enforceProgressionLock: Boolean = false,
    initialLanguage: GameLanguage = GameLanguage.TR
) {
    companion object {
        const val ARENA_HALF_WIDTH = 460f
        const val ZOOM_ARENA_HALF_WIDTH = 660f
        const val MIN_CHAR_SEPARATION = 118f
        const val IDEAL_DUEL_DISTANCE = 178f
        const val MELEE_ENGAGE_DISTANCE = 192f
        const val PLAYER_ATTACK_REACH = 224f
        const val BOSS_SWORD_REACH = 232f

        // Exact -150ms (early) / +120ms (late grace) = 270ms total parry timing window
        // Invisible Angel form widens parry window to -165ms / +165ms (330ms total)
        const val PARRY_EARLY_WINDOW_SEC = 0.155f
        const val PARRY_LATE_GRACE_SEC = 0.120f
        const val ANGEL_INVISIBLE_PARRY_EARLY_SEC = 0.165f
        const val ANGEL_INVISIBLE_PARRY_LATE_SEC = 0.165f
        const val PARRY_WHIFF_DURATION_SEC = 0.24f
        const val PARRY_HEAL_HP = 5

        // Fast, athletic jump arc (~0.72s airtime, ~225u peak) that cleanly vaults shockwaves
        const val JUMP_INITIAL_VY = 1240f
        const val GRAVITY = 3420f

        const val CROUCH_DURATION_SEC = 0.46f
        const val STORM_CROUCH_DURATION_SEC = 0.50f
        const val DODGE_DURATION_SEC = 0.29f
        const val DODGE_IFRAMES_SEC = 0.23f
        const val DODGE_SPEED = 780f
        const val STORM_DODGE_DURATION_SEC = 0.24f
        const val STORM_DODGE_IFRAMES_SEC = 0.22f
        const val STORM_DODGE_SPEED = 940f

        const val SLOWMO_COUNTER_DURATION_SEC = 1.18f
        const val BOSS_FULL_PARRY_STAGGER_SEC = 1.25f
        const val BOSS_ULTIMATE_STAGGER_SEC = 10.0f
        const val KNOCKDOWN_STUN_DURATION_SEC = 0.84f
        const val KNOCKDOWN_STUN_IFRAMES_SEC = 0.68f
        const val YUKINA_PHASE3_KNOCKDOWN_STUN_SEC = KNOCKDOWN_STUN_DURATION_SEC * 0.5f // 0.42s exclusively for Yukina Phase 3
        const val YUKINA_PHASE3_KNOCKDOWN_IFRAMES_SEC = KNOCKDOWN_STUN_IFRAMES_SEC * 0.5f

        const val PARRY_SPAM_COOLDOWN_SEC = 0.34f
        const val YUKINA_ATTACK_SPEED = 1.00f

        // Hero attacks run at brisk 2.50x Keskin Ivme speed (0.264s / 0.248s / 0.296s) — half the duration of 1.25x!
        const val HERO_ATTACK_SPEED = 2.50f
        const val HERO_WINDUP_FRAC = 0.28f
        const val HERO_SWING_END_FRAC = 0.92f
        const val HERO_IMPACT_NORM = 0.80f

        fun heroAttackBaseDuration(action: PlayerAction): Float = when (action) {
            PlayerAction.ATTACK_1 -> 0.66f
            PlayerAction.ATTACK_2 -> 0.62f
            PlayerAction.ATTACK_3 -> 0.74f
            PlayerAction.AIR_SLASH -> 0.42f
            else -> 0.66f
        }

        fun heroSwingNorm(progress: Float): Float {
            return ((progress - HERO_WINDUP_FRAC) / (HERO_SWING_END_FRAC - HERO_WINDUP_FRAC)).coerceIn(0f, 1f)
        }

        // Heavy, brisk overhead unblockable execution smash shared with StickmanRig
        fun unblockableWindupSec(phase: Int): Float = if (phase >= 2) 0.66f else 0.76f
        const val UNBLOCKABLE_LUNGE_DUR_SEC = 0.25f

        // Arcane beam charge duration shared with StickmanRig
        fun beamChargeDurSec(phase: Int): Float = if (phase >= 2) 0.52f else 0.60f

        // Phase 3 truly low-HP 99-hit desperation frenzy constants (visual & impact 100% locked)
        const val FRENZY_99_HP_THRESHOLD_RATIO = 0.18f
        const val FRENZY_99_INTRO_SEC = 1.35f
        const val FRENZY_99_TOTAL_HITS = 99
        const val FRENZY_BACKSWING_FRAC = 0.18f
        const val FRENZY_IMPACT_NORM = FRENZY_BACKSWING_FRAC + (1f - FRENZY_BACKSWING_FRAC) * 0.82f

        // Boss 2 Phase 2 Twin Shadow Split & Phase 3 100-clone zoomed-out storm
        const val KUNOICHI_PHASE2_SPLIT_SEC = 2.35f
        const val CLONE_STORM_INTRO_SEC = 2.25f
        const val CLONE_STORM_TOTAL_KICKS = 100
        const val SIDE_HIGH_KICK_Y = 122f
        const val SIDE_LOW_SWEEP_Y = 0f
        const val YUKINA_SIDE_SPRINT_GAP_SEC = 0.12f

        // Boss 3: Zihin Okuyan (Mind Reader) input-reading, dual sword+movement ms lag, 2x damage knockdown + mirror replay & mind control constants
        const val MIND_INTRO_THINK_SEC = 2.0f
        const val MIND_BOSS_BLOCK_DUR_SEC = 0.20f
        const val MIND_KNOCKDOWN_STUN_SEC = 0.84f
        const val MIND_BREAKTHROUGH_DAMAGE_MULT = 4.40f
        const val MIND_REPLAY_INTRO_SEC = 0.78f
        const val MIND_CONTROL_INTRO_SEC = 3.45f
        const val MIND_CONTROL_STAGE2_SEC = 1.45f
        const val MIND_ATTACK_LAG_TARGET_SEC = 0.130f
        const val MIND_MOVEMENT_LAG_TARGET_SEC = 0.130f
        const val MIND_LAG_PER_ATTACK_SEC = 0.032f
        const val MIND_LAG_PER_MIXUP_SEC = 0.038f
        const val MIND_LAG_MAX_SEC = 0.260f
        const val MIND_LAG_DECAY_PER_SEC = 0.10f
        const val MIND_NORMAL_LAG_HOLD_SEC = 0.75f
        /** worldTime advances at 2*dt per frame (tick + updateAmbientWorld), so 5.20f == 2.60 full real seconds of hold! */
        const val MIND_CONTROL_LAG_HOLD_SEC = 5.20f
        const val MIND_CONTROL_LAG_DECAY_MUL = 0.28f
        const val MIND_REPLAY_DODGE_SUCCESS_CHANCE = 0.40f
        const val MIND_REPLAY_SWORD_DAMAGE = 10 // +12% increased from 9!
        const val MIND_BLOCK_PREP_SEC = 0.055f

        // Boss 4: Gök Meleği — Seraf (Winged Invisible Angel + Phase 3 Cloud Sky Arena)
        const val ANGEL_VANISH_SLOWMO_SEC = 2.85f
        const val ANGEL_COMBO_START_SHIMMER_SEC = 0.36f
        const val ANGEL_CLOUD_ASCENT_SEC = 2.15f
        const val ANGEL_CLOUD_FALL_SEC = 0.92f
        const val ANGEL_CLOUD_FALL_HP = 160
        const val ANGEL_FLIGHT_TELEGRAPH_GROUND_SEC = 0.78f
        const val ANGEL_FLIGHT_TELEGRAPH_CLOUD_SEC = 0.74f
        const val ANGEL_DISTANT_FLICKER_MIN_DIST = 210f
        const val ANGEL_CLOUD_MAGNET_CHANCE = 0.48f
        const val CLOUD_ARENA_ZOOM = 0.48f
        const val CLOUD_ARENA_HALF_WIDTH = 680f
        const val CLOUD_ARENA_MIN_Y = 55f
        const val CLOUD_ARENA_MAX_Y = 490f
        const val CLOUD_ARENA_CENTER_Y = 260f
        const val CLOUD_DASH_SPEED = 1080f
        const val CLOUD_DASH_DURATION_SEC = 0.23f
        const val CLOUD_DASH_IFRAMES_SEC = 0.20f

        // Boss 5: Kozmik Varlık — Astralis (5-Phase Final Boss: Slow-Mo Phase Transitions, 10-Hit Galaxy Sword, 0.75 Fast, Colossal Giant Stomp + Hand-Slam Shockwaves, Ultra-Zoom Dense Starfall Bullet Hell, Extended Ceiling Rift Gauntlet)
        const val COSMIC_PHASE2_TIME_MUL = 0.75f
        const val COSMIC_PHASE_SLOWMO_SEC = 1.75f
        const val COSMIC_GIANT_SCALE = 4.40f
        const val COSMIC_GIANT_ZOOM = 0.25f
        const val COSMIC_GIANT_ARENA_HALF_WIDTH = 1080f
        const val COSMIC_GIANT_GROW_SEC = 3.40f
        const val COSMIC_GIANT_BREATHER_SEC = 1.65f
        const val COSMIC_GIANT_STOMP_HALF_WIDTH = 178f
        const val COSMIC_GIANT_DODGE_SPEED = 1040f
        const val COSMIC_PHASE3_KNOCKDOWN_STUN_SEC = 0.58f // Shorter knockdown stun exclusively for Cosmic Phase 3 rapid jumping
        const val COSMIC_PHASE3_KNOCKDOWN_IFRAMES_SEC = 0.50f
        const val COSMIC_GIANT_SWORD_DRAW_SEC = 0.65f
        const val COSMIC_GIANT_SWORD_MIN_WINDUP_SEC = 1.00f
        const val COSMIC_GIANT_SWORD_MAX_WINDUP_SEC = 2.55f
        const val COSMIC_GIANT_SWORD_STRIKE_SEC = 0.22f
        const val COSMIC_GIANT_SWORD_IMPACT_NORM = 0.82f
        const val COSMIC_GIANT_SWORD_RECOVERY_SEC = 0.34f
        const val COSMIC_GIANT_SWORD_TIRED_SEC = 1.85f
        const val COSMIC_GIANT_SWORD_SHRINK_FLY_SEC = 1.55f
        const val COSMIC_GIANT_SWORD_DAMAGE = 25
        const val COSMIC_STARFALL_ZOOM = 0.18f
        const val COSMIC_STARFALL_DURATION_SEC = 24.0f
        const val COSMIC_STARFALL_HALF_WIDTH = 1520f
        const val COSMIC_STARFALL_MIN_Y = 12f
        const val COSMIC_STARFALL_MAX_Y = 1040f
        const val COSMIC_STARFALL_SPAWN_Y = 1660f
        const val COSMIC_STARFALL_HORIZ_DASH_SPEED = 520f
        const val COSMIC_STARFALL_VERT_DASH_SPEED = 860f
        const val COSMIC_STARFALL_MAX_STARS = 460
        const val COSMIC_STARFALL_STAR_DAMAGE = 7
        const val COSMIC_STARFALL_HITBOX_STAR_MULT = 0.52f
        const val COSMIC_STARFALL_HERO_CORE_RADIUS = 6.8f
        const val COSMIC_RIFT_ZOOM = 0.50f
        const val COSMIC_RIFT_MIN_WAVES = 12
        const val COSMIC_RIFT_MAX_WAVES = 15
        const val COSMIC_RIFT_CEILING_Y = 475f
        const val COSMIC_RIFT_ENTER_DROP_SEC = 0.42f
        const val COSMIC_RIFT_FIRST_WAVE_WAIT_SEC = 1.50f
        const val COSMIC_RIFT_EXIT_PULL_SEC = 0.30f
        const val COSMIC_RIFT_TRANSITION_SEC = 0.24f
        const val COSMIC_RIFT_MINI_FRENZY_HITS = 12
        const val COSMIC_RIFT_MINI_STORM_CLONES = 10
        const val COSMIC_QUAD_PORTAL_WAIT_SEC = 1.40f
        const val COSMIC_QUAD_DROP_SEC = 0.44f
        const val COSMIC_QUAD_ASSAULT_SEC = 15.0f
        const val COSMIC_QUAD_ALL_TIRED_SEC = 2.20f
        const val COSMIC_QUAD_MAIN_DROP_SEC = 0.55f
        const val COSMIC_QUAD_STRIKE_WINDUP_SEC = 0.24f
        const val COSMIC_QUAD_STRIKE_ACTIVE_SEC = 0.22f
        const val COSMIC_QUAD_STRIKE_DAMAGE = 10

        // Hard Mode ("Zor Mod"): MORE Boss HP (+40%), MORE aggressive, LONGER & MORE FREQUENT attacks, SHORTER waits — ZERO boss damage increase!
        const val HARD_MODE_BOSS_HP_MULT = 1.40f
        const val HARD_MODE_COOLDOWN_MULT = 0.52f
        const val HARD_MODE_FRENZY_TOTAL_HITS = 125
        const val HARD_MODE_CLONE_STORM_TOTAL = 125
        const val HARD_MODE_GIANT_BREATHER_SEC = 1.25f
        const val HARD_MODE_STARFALL_DURATION_SEC = 32.0f
        const val HARD_MODE_STARFALL_MAX_STARS = 540
        const val HARD_MODE_RIFT_MIN_WAVES = 16
        const val HARD_MODE_RIFT_MAX_WAVES = 20

        data class CloneStormSlot(
            val x: Float,
            val y: Float,
            val facing: Float,
            val kickType: FlyingKickType
        )

        // 60 overhead dive-kick indices strictly grouped in dense waves of 5 and 6; remaining 40 are ground side sprints
        private val OVERHEAD_ATTACK_INDICES = setOf(
            1, 2, 3, 4, 5,
            10, 11, 12, 13, 14, 15,
            19, 20, 21, 22, 23,
            28, 29, 30, 31, 32, 33,
            37, 38, 39, 40, 41,
            46, 47, 48, 49, 50, 51,
            55, 56, 57, 58, 59,
            64, 65, 66, 67, 68, 69,
            73, 74, 75, 76, 77,
            82, 83, 84, 85, 86, 87,
            91, 92, 93, 94, 95
        )

        /**
         * Wide zoomed-out panoramic 100-body amphitheater (zoom = 0.56f):
         * - 60 overhead dive-kick bodies arranged along 3 sweeping Japanese crescent sky arcs (drop vertically in waves of 5-6!)
         * - 40 side-sprinting bodies lining the left & right flanks (20 left, 20 right — with knockdown stun!)
         */
        val CLONE_STORM_SLOTS: List<CloneStormSlot> = List(CLONE_STORM_TOTAL_KICKS) { slot ->
            when {
                slot < 20 -> {
                    val f = (slot / 19f) * 2f - 1f // -1..+1
                    val wx = f * 545f
                    val arcLift = f * f * 42f
                    val wy = 248f + arcLift + (slot % 2) * 10f
                    CloneStormSlot(wx, wy, if (wx < 0f) 1f else -1f, FlyingKickType.OVERHEAD_DIVE)
                }
                slot < 40 -> {
                    val idx = slot - 20
                    val f = (idx / 19f) * 2f - 1f
                    val wx = f * 585f
                    val arcLift = f * f * 38f
                    val wy = 314f + arcLift + (idx % 2) * 10f
                    CloneStormSlot(wx, wy, if (wx < 0f) 1f else -1f, FlyingKickType.OVERHEAD_DIVE)
                }
                slot < 60 -> {
                    val idx = slot - 40
                    val f = (idx / 19f) * 2f - 1f
                    val wx = f * 515f
                    val arcLift = f * f * 30f
                    val wy = 376f + arcLift + (idx % 2) * 10f
                    CloneStormSlot(wx, wy, if (wx < 0f) 1f else -1f, FlyingKickType.OVERHEAD_DIVE)
                }
                slot < 80 -> {
                    // 20 left-flank ground sprinters framing the zoomed-out left ridge
                    val k = slot - 60
                    val col = k % 4
                    val row = k / 4
                    val wx = -622f + col * 38f + (row % 2) * 14f
                    val wy = 18f + row * 30f
                    CloneStormSlot(wx, wy, 1f, FlyingKickType.SIDE_LOW_SWEEP)
                }
                else -> {
                    // 20 right-flank ground sprinters framing the zoomed-out right ridge
                    val k = slot - 80
                    val col = k % 4
                    val row = k / 4
                    val wx = 622f - col * 38f - (row % 2) * 14f
                    val wy = 18f + row * 30f
                    CloneStormSlot(wx, wy, -1f, FlyingKickType.SIDE_LOW_SWEEP)
                }
            }
        }

        /** Center-outward deterministic appearance order so clones visibly multiply 1 -> 100 one by one! */
        val CLONE_STORM_APPEAR_ORDER: IntArray = (0 until CLONE_STORM_TOTAL_KICKS)
            .sortedBy { slot ->
                val s = CLONE_STORM_SLOTS[slot]
                // Spread outward smoothly from center-top & inner flanks so multiplication feels organic
                abs(s.x) * 0.85f + abs(s.y - 260f) * 0.55f + ((slot * 17) % 29) * 3.5f
            }
            .toIntArray()

        /** Inverse map: slotIndex -> appearance order index (0..99). */
        val CLONE_STORM_APPEAR_RANK: IntArray = IntArray(CLONE_STORM_TOTAL_KICKS).also { rank ->
            for (appearIdx in 0 until CLONE_STORM_TOTAL_KICKS) {
                rank[CLONE_STORM_APPEAR_ORDER[appearIdx]] = appearIdx
            }
        }

        /** Bijection mapping sequential attack index 0..99 -> unique slot index 0..99. */
        val CLONE_STORM_LAUNCH_ORDER: IntArray = IntArray(CLONE_STORM_TOTAL_KICKS).also { order ->
            val overheadPool = (0 until 60).toMutableList().apply { shuffle(Random(2025100)) }
            // Strictly alternate left & right ground sprinters across all 40 flank rushes
            val sprintPool = List(40) { i -> if (i % 2 == 0) 60 + i / 2 else 80 + i / 2 }
            var oIdx = 0
            var sIdx = 0
            for (attackIdx in 0 until CLONE_STORM_TOTAL_KICKS) {
                order[attackIdx] = when (attackIdx) {
                    in OVERHEAD_ATTACK_INDICES -> overheadPool[oIdx++]
                    else -> sprintPool[sIdx++]
                }
            }
        }

        /** Inverse map: slotIndex -> attackIndex (O(1) check whether clone is still perched). */
        val CLONE_STORM_LAUNCH_RANK: IntArray = IntArray(CLONE_STORM_TOTAL_KICKS).also { rank ->
            for (attackIdx in 0 until CLONE_STORM_TOTAL_KICKS) {
                rank[CLONE_STORM_LAUNCH_ORDER[attackIdx]] = attackIdx
            }
        }

        fun frenzySwingNorm(norm: Float): Float {
            return ((norm - FRENZY_BACKSWING_FRAC) / (1f - FRENZY_BACKSWING_FRAC)).coerceIn(0f, 1f)
        }

        fun frenzyStrikeDuration(hitIndex: Int): Float {
            // Smoothly accelerates in rhythmic timed-block territory through hits 35-40 (~0.18s at 38-40),
            // reaches full finger-spam tempo (~0.115s) right around hits 50-52, then tightens to 0.098s by hit 99!
            val rampToSpam = 51f
            return if (hitIndex <= rampToSpam) {
                val p = (hitIndex.toFloat() / rampToSpam).coerceIn(0f, 1f)
                // Gentle convex curve: 0 -> 0.46s, 20 -> 0.30s, 35 -> 0.20s, 40 -> 0.172s, 51 -> 0.115s
                val eased = 0.65f * p + 0.35f * (1f - (1f - p) * (1f - p))
                (0.46f - eased * 0.345f).coerceAtLeast(0.115f)
            } else {
                val tailP = ((hitIndex - rampToSpam) / (FRENZY_99_TOTAL_HITS - 1 - rampToSpam)).coerceIn(0f, 1f)
                (0.115f - tailP * 0.017f).coerceAtLeast(0.098f)
            }
        }

        // Anti-streak guard: after at most 2 consecutive normal sword combos, any boss with
        // heavy attacks (jump shockwave, crouch beam/swoop, side-dodge unblockable) automatically
        // forces a heavy attack with variety across categories.
        const val MAX_CONSECUTIVE_SWORD_PATTERNS = 2

        // Pre-boss warm-cream intro curtain & fast interactive tutorial constants
        const val BOSS_INTRO_DURATION_SEC = 1.85f
        const val BOSS_INTRO_SKIP_MIN_ELAPSED_SEC = 0.45f
        const val TUTORIAL_COMPLETE_HOLD_SEC = 0.95f

        val TUTORIAL_SINGLE_SWING_PATTERN = BossPattern(
            id = "tutorial_single_swing",
            displayName = "Eğitim Kesiği",
            category = AttackCategory.PARRYABLE_SWORD,
            hits = listOf(
                SwordHitSpec(
                    windupSec = 0.50f,
                    activeSec = 0.14f,
                    damage = 10,
                    style = SwordSwingStyle.DIAGONAL_DOWN,
                    lungeDistance = 26f,
                    glintLeadSec = 0.24f
                )
            ),
            recoverySec = 0.36f
        )

        val TUTORIAL_DOUBLE_COMBO_PATTERN = BossPattern(
            id = "tutorial_double_combo",
            displayName = "Eğitim İkili Kombo",
            category = AttackCategory.PARRYABLE_SWORD,
            hits = listOf(
                SwordHitSpec(
                    windupSec = 0.48f,
                    activeSec = 0.14f,
                    damage = 10,
                    style = SwordSwingStyle.DIAGONAL_DOWN,
                    lungeDistance = 26f,
                    glintLeadSec = 0.23f
                ),
                SwordHitSpec(
                    windupSec = 0.44f,
                    activeSec = 0.14f,
                    damage = 10,
                    style = SwordSwingStyle.OVERHEAD_CHOP,
                    lungeDistance = 28f,
                    glintLeadSec = 0.22f
                )
            ),
            recoverySec = 0.40f
        )
    }

    private var bossDef: BossDefinition = initialBossDef
    private val rng = Random(System.nanoTime() xor (System.identityHashCode(this).toLong() shl 20))
    private var language: GameLanguage = initialLanguage
    private var unlockedBossCount: Int = 1
    private var tutorialCompleted: Boolean = false
    private var hardModeEnabled: Boolean = false
    private var hitstopTimer = 0f
    private var nextId = 1L
    private var patternIndexHint = 0
    private var consecutiveSwordPatterns = 0
    private val recentHeavyCategories = ArrayDeque<AttackCategory>()
    private var phase2ExchangeCount = 0
    private var cloneSpawnTimer = 0f
    private var lastDodgeCalloutTime = -10f
    private var state = createInitialSnapshot(ScreenMode.TITLE, AttackSpeedPreset.FLUID)

    fun getSnapshot(): CombatSnapshot = state

    fun setLanguage(lang: GameLanguage) {
        if (language == lang && state.language == lang) return
        language = lang
        state = state.copy(
            language = lang,
            bossTitle = GameStrings.bossTitle(state.bossType, lang),
            bossName = GameStrings.bossName(state.bossType, lang)
        )
    }

    private fun isActiveCombatMode(): Boolean =
        state.screenMode == ScreenMode.PLAYING || state.screenMode == ScreenMode.TUTORIAL

    fun isBossUnlocked(bossType: BossType): Boolean =
        !enforceProgressionLock || bossType.orderNumber <= unlockedBossCount

    fun configureProgression(unlockedCount: Int, tutorialDone: Boolean) {
        unlockedBossCount = unlockedCount.coerceIn(1, BossType.entries.size)
        tutorialCompleted = tutorialDone
        if (enforceProgressionLock && bossDef.bossType.orderNumber > unlockedBossCount) {
            bossDef = CrimsonRoninBoss
        }
        state = state.copy(
            unlockedBossCount = unlockedBossCount,
            tutorialCompleted = tutorialCompleted,
            bossType = bossDef.bossType,
            bossTitle = GameStrings.bossTitle(bossDef.bossType, language),
            bossName = GameStrings.bossName(bossDef.bossType, language)
        )
    }

    private fun createInitialSnapshot(
        mode: ScreenMode,
        preset: AttackSpeedPreset = state.attackSpeedPreset,
        tutorialState: TutorialState = TutorialState(),
        bossIntroTimer: Float = 0f
    ): CombatSnapshot {
        val embers = List(26) { spawnAmbientEmber(randomX = true, isPhase2 = false) }
        val isMindReaderStart = bossDef.bossType == BossType.MIND_READER &&
            (mode == ScreenMode.PLAYING || mode == ScreenMode.BOSS_INTRO)
        val startOffset = if (mode == ScreenMode.TUTORIAL) 142f else 165f
        val effectiveBossMaxHp = if (hardModeEnabled && mode != ScreenMode.TUTORIAL) {
            (bossDef.maxHp * HARD_MODE_BOSS_HP_MULT).toInt()
        } else {
            bossDef.maxHp
        }
        return CombatSnapshot(
            screenMode = mode,
            bossType = bossDef.bossType,
            bossTitle = GameStrings.bossTitle(bossDef.bossType, language),
            bossName = GameStrings.bossName(bossDef.bossType, language),
            bossTotalPhases = bossDef.totalPhases,
            bossPhase2ThresholdRatio = bossDef.phase2HpThresholdRatio,
            bossPhase3ThresholdRatio = bossDef.phase3HpThresholdRatio,
            bossPhase4ThresholdRatio = bossDef.phase4HpThresholdRatio,
            bossPhase5ThresholdRatio = bossDef.phase5HpThresholdRatio,
            player = PlayerState(
                x = -startOffset,
                y = 0f,
                facing = 1f,
                hp = 100,
                maxHp = 100,
                scarf = List(8) { ScarfNode(-startOffset - it * 11f, 134f) },
                sash = List(6) { ScarfNode(-startOffset - it * 9f, 84f) }
            ),
            boss = BossState(
                x = startOffset,
                y = 0f,
                facing = -1f,
                hp = effectiveBossMaxHp,
                maxHp = effectiveBossMaxHp,
                phase = 1,
                action = if (isMindReaderStart) BossAction.MIND_INTRO_THINK else BossAction.IDLE,
                actionTimer = 0f,
                actionDuration = if (isMindReaderStart) (if (hardModeEnabled) MIND_INTRO_THINK_SEC * 0.72f else MIND_INTRO_THINK_SEC) else 0.6f,
                attackCooldown = if (mode == ScreenMode.TUTORIAL) 0.55f else if (hardModeEnabled) 0.24f else 0.48f,
                cloak = List(9) { ScarfNode(startOffset + it * 13f, 152f) }
            ),
            mindReader = MindReaderState(),
            cosmic = CosmicEntityState(),
            ambientEmbers = embers,
            controlHintAlpha = if (mode == ScreenMode.TUTORIAL) 0f else 1f,
            attackSpeedPreset = preset,
            unlockedBossCount = unlockedBossCount,
            tutorialCompleted = tutorialCompleted,
            tutorial = tutorialState,
            bossIntroTimer = bossIntroTimer,
            bossIntroDuration = BOSS_INTRO_DURATION_SEC,
            hardMode = hardModeEnabled,
            language = language
        )
    }

    fun selectBoss(bossType: BossType) {
        if (!isBossUnlocked(bossType)) return
        bossDef = BossCatalog.byType(bossType)
        hitstopTimer = 0f
        patternIndexHint = 0
        consecutiveSwordPatterns = 0
        recentHeavyCategories.clear()
        cloneSpawnTimer = 0f
        state = createInitialSnapshot(state.screenMode, state.attackSpeedPreset)
    }

    fun startBattleForBoss(bossType: BossType, showBossIntro: Boolean = false) {
        if (!isBossUnlocked(bossType)) return
        bossDef = BossCatalog.byType(bossType)
        startNewBattle(showBossIntro = showBossIntro)
    }

    fun selectAttackSpeedPreset(preset: AttackSpeedPreset) {
        state = state.copy(attackSpeedPreset = preset)
    }

    fun startNewBattle(showBossIntro: Boolean = false) {
        if (!isBossUnlocked(bossDef.bossType)) {
            bossDef = CrimsonRoninBoss
        }
        hitstopTimer = 0f
        patternIndexHint = 0
        consecutiveSwordPatterns = 0
        recentHeavyCategories.clear()
        phase2ExchangeCount = 0
        cloneSpawnTimer = 0f
        lastDodgeCalloutTime = -10f
        val mode = if (showBossIntro) ScreenMode.BOSS_INTRO else ScreenMode.PLAYING
        val introSec = if (showBossIntro) BOSS_INTRO_DURATION_SEC else 0f
        state = createInitialSnapshot(mode, state.attackSpeedPreset, bossIntroTimer = introSec)
    }

    fun skipBossIntro() {
        if (state.screenMode != ScreenMode.BOSS_INTRO) return
        val elapsed = state.bossIntroDuration - state.bossIntroTimer
        if (elapsed >= BOSS_INTRO_SKIP_MIN_ELAPSED_SEC) {
            state = state.copy(screenMode = ScreenMode.PLAYING, bossIntroTimer = 0f)
        }
    }

    fun startTutorial() {
        bossDef = CrimsonRoninBoss
        hitstopTimer = 0f
        patternIndexHint = 0
        consecutiveSwordPatterns = 0
        recentHeavyCategories.clear()
        phase2ExchangeCount = 0
        cloneSpawnTimer = 0f
        lastDodgeCalloutTime = -10f
        val initialTutorial = TutorialState(
            active = true,
            step = TutorialStep.PARRY_TIMING,
            stepProgress = 0,
            stepTarget = 2,
            stepTimer = 0f
        )
        state = createInitialSnapshot(
            mode = ScreenMode.TUTORIAL,
            preset = state.attackSpeedPreset,
            tutorialState = initialTutorial
        )
    }

    fun skipTutorial() {
        tutorialCompleted = true
        returnToTitle()
    }

    fun returnToTitle() {
        hitstopTimer = 0f
        cloneSpawnTimer = 0f
        if (enforceProgressionLock && bossDef.bossType.orderNumber > unlockedBossCount) {
            bossDef = CrimsonRoninBoss
        }
        state = createInitialSnapshot(ScreenMode.TITLE, state.attackSpeedPreset)
    }

    fun togglePause() {
        state = when (state.screenMode) {
            ScreenMode.PLAYING -> state.copy(screenMode = ScreenMode.PAUSED)
            ScreenMode.PAUSED -> state.copy(screenMode = ScreenMode.PLAYING)
            else -> state
        }
    }

    fun toggleSound(): Boolean {
        val next = !state.soundEnabled
        state = state.copy(soundEnabled = next)
        return next
    }

    fun setHardMode(enabled: Boolean) {
        hardModeEnabled = enabled
        state = if (state.screenMode == ScreenMode.TITLE) {
            createInitialSnapshot(ScreenMode.TITLE, state.attackSpeedPreset)
        } else {
            state.copy(hardMode = enabled)
        }
    }

    fun toggleHardMode(): Boolean {
        setHardMode(!hardModeEnabled)
        return hardModeEnabled
    }

    private fun emitSound(event: CombatSoundEvent) {
        if (state.soundEnabled) onSoundEvent(event)
    }

    // ------------------------------------------------------------------------
    // PLAYER INPUT HANDLERS (with Mind Reader Phase 2 Random Control Scrambling)
    // ------------------------------------------------------------------------

    private fun dispatchControlInput(
        rawInput: ControlInput,
        tapLatencyCompensationSec: Float = 0f,
        hold: Boolean = false
    ) {
        if (!isActiveCombatMode()) return
        if (state.player.action == PlayerAction.MIND_CONTROLLED ||
            state.player.action == PlayerAction.CLOUD_ASCENT
        ) return

        // Boss 5 Phase 4 Starfall Bullet Hell: grounded left/right survival dodging (stay on the ground, ignore up/down/taps)
        if (state.bossType == BossType.COSMIC_ENTITY && state.cosmic.starfallActive) {
            when (rawInput) {
                ControlInput.SWIPE_LEFT -> executeDodgeSwipe(-1f)
                ControlInput.SWIPE_RIGHT -> executeDodgeSwipe(1f)
                else -> Unit
            }
            return
        }

        val action = if (state.bossType == BossType.MIND_READER && state.mindReader.mindControlActive) {
            state.mindReader.controlMapping[rawInput] ?: defaultControlMapping()[rawInput]!!
        } else {
            defaultControlMapping()[rawInput]!!
        }

        when (action) {
            ControlAction.PARRY -> executeParryInput(tapLatencyCompensationSec)
            ControlAction.ATTACK -> executeAttackInput()
            ControlAction.JUMP -> executeJumpSwipe()
            ControlAction.CROUCH -> executeCrouchSwipe(hold = hold)
            ControlAction.DODGE_LEFT -> executeDodgeSwipe(-1f)
            ControlAction.DODGE_RIGHT -> executeDodgeSwipe(1f)
        }
    }

    fun onParryInput(tapLatencyCompensationSec: Float = 0f) {
        dispatchControlInput(ControlInput.TAP_LEFT, tapLatencyCompensationSec)
    }

    fun onAttackInput() {
        dispatchControlInput(ControlInput.TAP_RIGHT)
    }

    fun onJumpSwipe(hold: Boolean = false) {
        dispatchControlInput(ControlInput.SWIPE_UP, hold = hold)
    }

    fun onCrouchSwipe(hold: Boolean = false) {
        dispatchControlInput(ControlInput.SWIPE_DOWN, hold = hold)
    }

    fun onDodgeSwipe(direction: Float, hold: Boolean = false) {
        dispatchControlInput(if (direction < 0f) ControlInput.SWIPE_LEFT else ControlInput.SWIPE_RIGHT, hold = hold)
    }

    fun onSwipeRelease(rawInput: ControlInput) {
        val mapped = if (state.bossType == BossType.MIND_READER && state.mindReader.mindControlActive) {
            state.mindReader.controlMapping[rawInput] ?: defaultControlMapping()[rawInput]!!
        } else {
            defaultControlMapping()[rawInput]!!
        }
        if (mapped == ControlAction.CROUCH && state.player.crouchHeld) {
            state = state.copy(player = state.player.copy(crouchHeld = false))
        }
    }

    fun onCrouchRelease() {
        if (state.player.crouchHeld) {
            state = state.copy(player = state.player.copy(crouchHeld = false))
        }
    }

    private fun executeParryInput(tapLatencyCompensationSec: Float = 0f) {
        if (!isActiveCombatMode()) return
        val p = state.player
        val b = state.boss
        if (p.action == PlayerAction.DEAD ||
            p.action == PlayerAction.SLOWMO_COUNTER ||
            p.action == PlayerAction.KNOCKDOWN_STUN ||
            p.action == PlayerAction.MIND_CONTROLLED ||
            p.action == PlayerAction.CLOUD_ASCENT
        ) return

        state = state.copy(leftZonePulse = 1f)

        val isRapidFrenzy = b.action == BossAction.FRENZY_99 && !b.frenzyIntroActive

        // 1. Check LATE (-120ms) grace buffer first! Timely parries against an arriving impact ALWAYS bypass spam cooldown.
        val pending = state.pendingImpacts
            .filter { (it.remainingSec + tapLatencyCompensationSec) >= 0f }
            .minByOrNull { it.remainingSec }
        if (pending != null && (p.action != PlayerAction.PARRY_WHIFF || isRapidFrenzy)) {
            resolveSuccessfulParry(pending)
            return
        }

        // Cannot start fresh parry if currently whiffed (except rapid frenzy), hurt, mid-air jump, or mid-dodge
        if ((!isRapidFrenzy && p.action == PlayerAction.PARRY_WHIFF) ||
            (!isRapidFrenzy && p.action == PlayerAction.HURT) ||
            p.action == PlayerAction.JUMP ||
            p.action == PlayerAction.AIR_SLASH ||
            p.action == PlayerAction.DODGE_LEFT ||
            p.action == PlayerAction.DODGE_RIGHT ||
            p.action == PlayerAction.DODGE_UP ||
            p.action == PlayerAction.DODGE_DOWN
        ) {
            return
        }

        // Anti-spam block cooldown: ignore repeated block presses during cooldown (or while already guarding)
        // UNLESS an enemy strike is actively arriving within the valid timely early parry window!
        val timelyEnemyIncoming = isTimelyIncomingEnemyAttack(tapLatencyCompensationSec)
        if ((p.parryCooldownTimer > 0f || p.action == PlayerAction.PARRY_STANCE) && !timelyEnemyIncoming) {
            return
        }

        // Auto-face nearest imminent threat (Twin Clone or Boss, including invisible Angel left/right!) when raising guard!
        val autoFace = computeAutoParryFacing(p)

        // 2. Enter EARLY active parry window (-155ms normal, -165ms while Angel is invisible; immediately cancels ongoing attack!)
        val baseWindow = currentParryEarlyWindowSec()
        val effectiveWindow = max(0.095f, baseWindow - tapLatencyCompensationSec * 0.5f)
        state = state.copy(
            player = p.copy(
                facing = autoFace,
                action = PlayerAction.PARRY_STANCE,
                actionTimer = 0f,
                actionDuration = effectiveWindow,
                crouchHeld = false,
                parryWindowTimer = effectiveWindow,
                parryCooldownTimer = PARRY_SPAM_COOLDOWN_SEC,
                attackHitDealt = false,
                queuedAttack = false,
                vx = 0f,
                vy = if (state.angel.cloudArenaActive) 0f else p.vy
            )
        )
    }

    /**
     * Returns true ONLY if an enemy melee attack (Boss combo, Frenzy 99, Twin Clone, Mind Reader replay, or Angel air/invisible combo)
     * is actively arriving within the valid timely parry window right now — allowing anti-spam block
     * cooldown to be bypassed seamlessly for genuine fast consecutive enemy attacks!
     */
    private fun isAngelInvisibleFormActive(): Boolean =
        effectiveAttackBossType() == BossType.CELESTIAL_ANGEL && state.angel.invisible

    private fun isCosmicGiantSwordFinaleActive(): Boolean =
        state.bossType == BossType.COSMIC_ENTITY &&
            state.boss.action == BossAction.COSMIC_GIANT_SWORD_FINALE &&
            (state.cosmic.giantSwordStage == CosmicGiantSwordStage.WINDUP ||
                state.cosmic.giantSwordStage == CosmicGiantSwordStage.STRIKE ||
                state.cosmic.giantSwordStage == CosmicGiantSwordStage.RECOVERY)

    private fun currentParryEarlyWindowSec(): Float =
        if (isAngelInvisibleFormActive() || isCosmicGiantSwordFinaleActive()) {
            ANGEL_INVISIBLE_PARRY_EARLY_SEC
        } else {
            PARRY_EARLY_WINDOW_SEC
        }

    private fun currentParryLateGraceSec(): Float =
        if (isAngelInvisibleFormActive() || isCosmicGiantSwordFinaleActive()) {
            ANGEL_INVISIBLE_PARRY_LATE_SEC
        } else {
            PARRY_LATE_GRACE_SEC
        }

    private fun isTimelyIncomingEnemyAttack(tapLatencyCompensationSec: Float): Boolean {
        val p = state.player
        val b = state.boss
        val earlyThreshold = currentParryEarlyWindowSec() + 0.03f

        // 0. Pending late-grace impact waiting right now
        if (state.pendingImpacts.any { (it.remainingSec + tapLatencyCompensationSec) >= 0f }) {
            return true
        }

        // 1. Boss 1 / Boss 2 / Boss 4 normal SWORD_COMBO arriving within early parry window
        val inCloud = state.angel.cloudArenaActive
        val inSwordRange = if (inCloud) {
            hypot(b.x - p.x, b.y - p.y) <= BOSS_SWORD_REACH + 170f
        } else {
            abs(b.x - p.x) <= BOSS_SWORD_REACH + 130f
        }
        if (b.action == BossAction.SWORD_COMBO && inSwordRange) {
            val pattern = b.activePattern
            val hit = pattern?.hits?.getOrNull(b.currentHitIndex)
            if (hit != null && !b.hitEvaluated) {
                val effBoss = effectiveAttackBossType()
                val isYukina = effBoss == BossType.WHITE_KUNOICHI
                val isAngel = effBoss == BossType.CELESTIAL_ANGEL
                val isCosmicOwn = state.bossType == BossType.COSMIC_ENTITY && !state.cosmic.riftActive
                val isRiftYomi = state.bossType == BossType.COSMIC_ENTITY &&
                    state.cosmic.riftActive &&
                    state.cosmic.riftCurrentKind == CosmicRiftAttackKind.YOMI_MIRROR_BLITZ
                val preset = if (isYukina) AttackSpeedPreset.FLUID else state.attackSpeedPreset
                val speedOv = if (isYukina) YUKINA_ATTACK_SPEED else null
                val effPhase = if (isYukina || isAngel || isCosmicOwn || isRiftYomi) 1 else b.phase
                val cosmicTimeMul = when {
                    isCosmicOwn && b.phase >= 2 -> COSMIC_PHASE2_TIME_MUL
                    isRiftYomi -> 0.62f
                    else -> 1.0f
                }
                val windupDur = preset.windupDuration(hit, effPhase, speedOv) * cosmicTimeMul
                val activeDur = preset.swingDuration(hit, effPhase, speedOv) * cosmicTimeMul
                val impactTimeInActive = activeDur * preset.impactProgress
                val timeToImpact = when (b.hitSubPhase) {
                    HitSubPhase.WINDUP -> (windupDur - b.hitSubTimer).coerceAtLeast(0f) + impactTimeInActive
                    HitSubPhase.ACTIVE -> impactTimeInActive - b.hitSubTimer
                    HitSubPhase.RECOVERY -> Float.MAX_VALUE
                }
                if (timeToImpact in -0.02f..earlyThreshold) return true
            }
        }

        // 2. Boss 1 Phase 3 FRENZY_99 arriving within early parry window
        if (b.action == BossAction.FRENZY_99 && !b.frenzyIntroActive) {
            val strikeDur = b.frenzyCurrentStrikeDur
            val impactTime = strikeDur * FRENZY_IMPACT_NORM
            val timeToImpact = if (!b.hitEvaluated) {
                impactTime - b.frenzyHitTimer
            } else {
                // Already evaluated current strike -> check when the NEXT rapid strike arrives!
                (strikeDur - b.frenzyHitTimer).coerceAtLeast(0f) + frenzyStrikeDuration(b.frenzyHitIndex + 1) * FRENZY_IMPACT_NORM
            }
            if (timeToImpact in -0.02f..earlyThreshold) return true
        }

        // 3. Boss 2 Phase 2 Twin Shadow Clone arriving within early parry window
        val clone = state.twinClone
        if (clone != null && clone.active && clone.attacking && !clone.hitEvaluated) {
            val hit = clone.currentHit
            if (hit != null) {
                val preset = AttackSpeedPreset.FLUID
                val windupDur = preset.windupDuration(hit, phase = 1, speedOverride = YUKINA_ATTACK_SPEED)
                val activeDur = preset.swingDuration(hit, phase = 1, speedOverride = YUKINA_ATTACK_SPEED)
                val impactTimeInActive = activeDur * preset.impactProgress
                val timeToImpact = if (clone.pendingStartDelay > 0f) {
                    clone.pendingStartDelay + windupDur + impactTimeInActive
                } else {
                    when (clone.hitSubPhase) {
                        HitSubPhase.WINDUP -> (windupDur - clone.hitSubTimer).coerceAtLeast(0f) + impactTimeInActive
                        HitSubPhase.ACTIVE -> impactTimeInActive - clone.hitSubTimer
                        HitSubPhase.RECOVERY -> Float.MAX_VALUE
                    }
                }
                if (timeToImpact in -0.02f..earlyThreshold) return true
            }
        }

        // 4. Boss 3 Mind Reader Mirror Replay attack arriving within early parry window (runs at Hero 2.50x speed!)
        if (state.bossType == BossType.MIND_READER && b.action == BossAction.MIND_REPLAY_EXECUTE) {
            val m = state.mindReader
            val curMove = m.replayCurrentMove
            if (curMove != null && curMove.isAttack && !m.replayHitEvaluated) {
                val impactNorm = mindReplayImpactNorm(curMove)
                val timeToImpact = m.replayStepDuration * impactNorm - m.replayStepTimer
                if (timeToImpact in -0.02f..earlyThreshold) return true
            } else {
                val nextMove = m.replayQueue.getOrNull(m.replayIndex + 1)?.kind
                if (nextMove != null && nextMove.isAttack) {
                    val remCurrent = (m.replayStepDuration - m.replayStepTimer).coerceAtLeast(0f)
                    val timeToNextImpact = remCurrent + mindReplayStepDuration(nextMove) * mindReplayImpactNorm(nextMove)
                    if (timeToNextImpact in -0.02f..earlyThreshold) return true
                }
            }
        }

        // 5. Boss 5 Phase 3 Giant Sword Reflex Finale arriving within early parry window
        if (state.bossType == BossType.COSMIC_ENTITY && b.action == BossAction.COSMIC_GIANT_SWORD_FINALE) {
            val c = state.cosmic
            if (!c.giantSwordHitEvaluated) {
                val impactTimeInStrike = COSMIC_GIANT_SWORD_STRIKE_SEC * COSMIC_GIANT_SWORD_IMPACT_NORM
                val timeToImpact = when (c.giantSwordStage) {
                    CosmicGiantSwordStage.WINDUP -> (c.giantSwordWindupDuration - c.giantSwordStageTimer).coerceAtLeast(0f) + impactTimeInStrike
                    CosmicGiantSwordStage.STRIKE -> impactTimeInStrike - c.giantSwordStageTimer
                    else -> Float.MAX_VALUE
                }
                if (timeToImpact in -0.02f..earlyThreshold) return true
            }
        }

        // 6. Boss 5 Phase 5 Quad-Portal 4-Boss Non-Stop Relay active attacker arriving within early parry window
        if (state.bossType == BossType.COSMIC_ENTITY &&
            state.cosmic.riftActive &&
            state.cosmic.quadStage == CosmicQuadStage.ASSAULT_15S
        ) {
            val activeFighter = state.cosmic.quadFighters.firstOrNull { it.isActiveAttacker && !it.hitEvaluated }
            if (activeFighter != null) {
                val impactTimeInActive = COSMIC_QUAD_STRIKE_ACTIVE_SEC * AttackSpeedPreset.FLUID.impactProgress
                val timeToImpact = when (activeFighter.hitSubPhase) {
                    HitSubPhase.WINDUP -> (COSMIC_QUAD_STRIKE_WINDUP_SEC - activeFighter.hitSubTimer).coerceAtLeast(0f) + impactTimeInActive
                    HitSubPhase.ACTIVE -> impactTimeInActive - activeFighter.hitSubTimer
                    HitSubPhase.RECOVERY -> Float.MAX_VALUE
                }
                if (timeToImpact in -0.02f..earlyThreshold) return true
            }
        }

        return false
    }

    private fun computeAutoParryFacing(p: PlayerState): Float {
        if (state.bossType == BossType.COSMIC_ENTITY &&
            state.cosmic.riftActive &&
            state.cosmic.quadStage == CosmicQuadStage.ASSAULT_15S
        ) {
            val activeFighter = state.cosmic.quadFighters.firstOrNull { it.isActiveAttacker }
            if (activeFighter != null) {
                return if (activeFighter.x >= p.x) 1f else -1f
            }
        }
        val b = state.boss
        val clone = state.twinClone
        if (clone != null && clone.active) {
            val cloneThreat = clone.attacking && (clone.hitSubPhase == HitSubPhase.ACTIVE || clone.telegraphGlintAlpha > 0.2f)
            val bossThreat = b.action == BossAction.SWORD_COMBO && (b.hitSubPhase == HitSubPhase.ACTIVE || b.telegraphGlintAlpha > 0.2f)
            if (cloneThreat && !bossThreat) {
                return if (clone.x >= p.x) 1f else -1f
            }
            if (bossThreat && !cloneThreat) {
                return if (b.x >= p.x) 1f else -1f
            }
            if (cloneThreat && bossThreat) {
                return if (clone.hitSubTimer >= b.hitSubTimer) {
                    if (clone.x >= p.x) 1f else -1f
                } else {
                    if (b.x >= p.x) 1f else -1f
                }
            }
        }
        return if (b.x >= p.x) 1f else -1f
    }

    private fun executeAttackInput() {
        if (!isActiveCombatMode()) return
        val p = state.player
        // Block ALWAYS overrides attack, while attack can NEVER cancel or interrupt a block!
        if (p.action == PlayerAction.DEAD ||
            p.action == PlayerAction.HURT ||
            p.action == PlayerAction.KNOCKDOWN_STUN ||
            p.action == PlayerAction.MIND_CONTROLLED ||
            p.action == PlayerAction.CLOUD_ASCENT ||
            p.action == PlayerAction.SLOWMO_COUNTER ||
            p.action == PlayerAction.PARRY_STANCE ||
            p.action == PlayerAction.PARRY_SUCCESS ||
            p.action == PlayerAction.PARRY_WHIFF ||
            p.parryWindowTimer > 0f
        ) return

        state = state.copy(rightZonePulse = 1f)

        // Mid-air stylish air slash (ground jump only; in Cloud Arena full 3-hit combo is active!)
        if (!state.angel.cloudArenaActive && p.action == PlayerAction.JUMP && p.y > 40f) {
            state = state.copy(
                player = p.copy(
                    action = PlayerAction.AIR_SLASH,
                    actionTimer = 0f,
                    actionDuration = (heroAttackBaseDuration(PlayerAction.AIR_SLASH) / HERO_ATTACK_SPEED).coerceAtLeast(0.14f),
                    attackHitDealt = false
                )
            )
            notifyMindReaderOfPlayerMove(MindMoveKind.AIR_SLASH)
            return
        }

        // Queue combo chain if already swinging
        if (p.action == PlayerAction.ATTACK_1 || p.action == PlayerAction.ATTACK_2) {
            if (p.actionTimer >= p.actionDuration * 0.35f) {
                state = state.copy(player = p.copy(queuedAttack = true))
            }
            return
        }

        if (p.action == PlayerAction.ATTACK_3 ||
            p.action == PlayerAction.DODGE_LEFT ||
            p.action == PlayerAction.DODGE_RIGHT ||
            p.action == PlayerAction.DODGE_UP ||
            p.action == PlayerAction.DODGE_DOWN
        ) return

        startPlayerAttack(PlayerAction.ATTACK_1)
    }

    private fun startPlayerAttack(attackAction: PlayerAction) {
        val p = state.player
        val b = state.boss
        val inCloud = state.angel.cloudArenaActive
        val inGiantPhase = state.bossType == BossType.COSMIC_ENTITY && state.cosmic.giantScale > 1.5f
        val halfW = when {
            inCloud -> CLOUD_ARENA_HALF_WIDTH
            inGiantPhase -> COSMIC_GIANT_ARENA_HALF_WIDTH
            else -> ARENA_HALF_WIDTH
        }
        val dirToBoss = if (b.x >= p.x) 1f else -1f

        // Magnetic ideal sword-duel positioning! In Phase 3 clouds, occasionally triggers a strong 2D magnetic homing zip straight to Seraf!
        val cloudMagnetAutoStrike = inCloud &&
            b.action != BossAction.ANGEL_CLOUD_ASCENT &&
            b.action != BossAction.ANGEL_CLOUD_FALL &&
            (b.action != BossAction.ANGEL_FLIGHT_SWOOP || state.angel.flightPhase == AngelFlightPhase.RECOVERY) &&
            rng.nextFloat() < ANGEL_CLOUD_MAGNET_CHANCE

        val rawIdealX = (b.x - dirToBoss * IDEAL_DUEL_DISTANCE).coerceIn(-halfW, halfW)
        val maxPullX = when {
            cloudMagnetAutoStrike -> 640f
            inGiantPhase && b.action == BossAction.COSMIC_GIANT_BREATHER -> 360f
            inCloud -> 175f
            else -> 128f
        }
        val delta = (rawIdealX - p.x).coerceIn(-maxPullX, maxPullX)
        val magnetTargetX = (p.x + delta).coerceIn(-halfW, halfW)

        val magnetTargetY = if (inCloud) {
            val maxPullY = if (cloudMagnetAutoStrike) 420f else 120f
            val deltaY = (b.y - p.y).coerceIn(-maxPullY, maxPullY)
            (p.y + deltaY).coerceIn(CLOUD_ARENA_MIN_Y, CLOUD_ARENA_MAX_Y)
        } else {
            p.y
        }

        // Hero attacks run at crisp 2.50x Keskin Ivme speed (0.264s / 0.248s / 0.296s)
        val baseDuration = heroAttackBaseDuration(attackAction)
        val duration = (baseDuration / HERO_ATTACK_SPEED).coerceAtLeast(0.14f)
        state = state.copy(
            player = p.copy(
                facing = dirToBoss,
                action = attackAction,
                actionTimer = 0f,
                actionDuration = duration,
                crouchHeld = false,
                attackHitDealt = false,
                queuedAttack = false,
                attackStartX = p.x,
                attackTargetX = magnetTargetX,
                attackStartY = p.y,
                attackTargetY = magnetTargetY,
                vx = 0f,
                vy = if (inCloud) 0f else p.vy
            )
        )
        val moveKind = when (attackAction) {
            PlayerAction.ATTACK_1 -> MindMoveKind.ATTACK_1
            PlayerAction.ATTACK_2 -> MindMoveKind.ATTACK_2
            PlayerAction.ATTACK_3 -> MindMoveKind.ATTACK_3
            else -> MindMoveKind.AIR_SLASH
        }
        notifyMindReaderOfPlayerMove(moveKind)
    }

    private fun executeJumpSwipe() {
        if (!isActiveCombatMode()) return
        val p = state.player
        if (p.action == PlayerAction.DEAD ||
            p.action == PlayerAction.SLOWMO_COUNTER ||
            p.action == PlayerAction.HURT ||
            p.action == PlayerAction.KNOCKDOWN_STUN ||
            p.action == PlayerAction.MIND_CONTROLLED ||
            p.action == PlayerAction.CLOUD_ASCENT
        ) return

        // Phase 3 Cloud Arena: strictly 4-way cardinal UP dash! (Starfall stays grounded with left/right movement)
        if (state.bossType == BossType.COSMIC_ENTITY && state.cosmic.starfallActive) return
        if (state.angel.cloudArenaActive) {
            val isMidCloudDash = p.action == PlayerAction.DODGE_LEFT ||
                p.action == PlayerAction.DODGE_RIGHT ||
                p.action == PlayerAction.DODGE_UP ||
                p.action == PlayerAction.DODGE_DOWN
            if (isMidCloudDash && p.actionTimer < 0.07f * state.timeScale) return
            state = state.copy(
                player = p.copy(
                    action = PlayerAction.DODGE_UP,
                    actionTimer = 0f,
                    actionDuration = CLOUD_DASH_DURATION_SEC,
                    iFramesTimer = CLOUD_DASH_IFRAMES_SEC,
                    crouchHeld = false,
                    vx = 0f,
                    vy = CLOUD_DASH_SPEED,
                    parryWindowTimer = 0f,
                    queuedAttack = false
                )
            )
            emitSound(CombatSoundEvent.DodgeWhoosh)
            spawnDustBurst(p.x, p.y, 7)
            return
        }

        val inCloneStorm = state.boss.action == BossAction.CLONE_STORM_100
        if (p.y > (if (inCloneStorm) 24f else 4f)) return

        state = state.copy(
            player = p.copy(
                action = PlayerAction.JUMP,
                actionTimer = 0f,
                actionDuration = 0.75f,
                crouchHeld = false,
                vy = JUMP_INITIAL_VY,
                vx = p.vx * 0.35f,
                parryWindowTimer = 0f,
                queuedAttack = false
            )
        )
        emitSound(CombatSoundEvent.JumpWhoosh)
        spawnDustBurst(p.x, 4f, 9)
        notifyMindReaderOfPlayerMove(MindMoveKind.JUMP)
    }

    private fun executeCrouchSwipe(hold: Boolean = false) {
        if (!isActiveCombatMode()) return
        val p = state.player
        if (p.action == PlayerAction.DEAD ||
            p.action == PlayerAction.SLOWMO_COUNTER ||
            p.action == PlayerAction.HURT ||
            p.action == PlayerAction.KNOCKDOWN_STUN ||
            p.action == PlayerAction.MIND_CONTROLLED ||
            p.action == PlayerAction.CLOUD_ASCENT
        ) return

        // Phase 3 Cloud Arena: strictly 4-way cardinal DOWN dash! (Starfall stays grounded with left/right movement)
        if (state.bossType == BossType.COSMIC_ENTITY && state.cosmic.starfallActive) return
        if (state.angel.cloudArenaActive) {
            val isMidCloudDash = p.action == PlayerAction.DODGE_LEFT ||
                p.action == PlayerAction.DODGE_RIGHT ||
                p.action == PlayerAction.DODGE_UP ||
                p.action == PlayerAction.DODGE_DOWN
            if (isMidCloudDash && p.actionTimer < 0.07f * state.timeScale) return
            state = state.copy(
                player = p.copy(
                    action = PlayerAction.DODGE_DOWN,
                    actionTimer = 0f,
                    actionDuration = CLOUD_DASH_DURATION_SEC,
                    iFramesTimer = CLOUD_DASH_IFRAMES_SEC,
                    crouchHeld = false,
                    vx = 0f,
                    vy = -CLOUD_DASH_SPEED,
                    parryWindowTimer = 0f,
                    queuedAttack = false
                )
            )
            emitSound(CombatSoundEvent.DodgeWhoosh)
            spawnDustBurst(p.x, p.y, 7)
            return
        }

        val inCloneStorm = state.boss.action == BossAction.CLONE_STORM_100
        val newVy = when {
            p.y > 0f && inCloneStorm -> min(p.vy, -1750f)
            p.y > 0f -> min(p.vy, -720f)
            else -> 0f
        }
        state = state.copy(
            player = p.copy(
                action = PlayerAction.CROUCH,
                actionTimer = 0f,
                actionDuration = if (inCloneStorm) STORM_CROUCH_DURATION_SEC else CROUCH_DURATION_SEC,
                crouchHeld = hold,
                vy = newVy,
                vx = 0f,
                parryWindowTimer = 0f,
                queuedAttack = false
            )
        )
        spawnDustBurst(p.x, 2f, 5)
        notifyMindReaderOfPlayerMove(MindMoveKind.CROUCH)
    }

    private fun executeDodgeSwipe(direction: Float) {
        if (!isActiveCombatMode()) return
        val p = state.player
        if (p.action == PlayerAction.DEAD ||
            p.action == PlayerAction.SLOWMO_COUNTER ||
            p.action == PlayerAction.HURT ||
            p.action == PlayerAction.KNOCKDOWN_STUN ||
            p.action == PlayerAction.MIND_CONTROLLED ||
            p.action == PlayerAction.CLOUD_ASCENT
        ) return

        val inCloud = state.angel.cloudArenaActive
        val inStarfall = state.bossType == BossType.COSMIC_ENTITY && state.cosmic.starfallActive
        val inCosmicGiant = state.bossType == BossType.COSMIC_ENTITY && state.cosmic.giantScale > 1.5f
        val inSkyDash = inCloud || inStarfall
        val inCloneStorm = state.boss.action == BossAction.CLONE_STORM_100
        val isYukinaPhase2 = state.bossType == BossType.WHITE_KUNOICHI && state.boss.phase == 2
        val isMidDash = p.action == PlayerAction.DODGE_LEFT ||
            p.action == PlayerAction.DODGE_RIGHT ||
            p.action == PlayerAction.DODGE_UP ||
            p.action == PlayerAction.DODGE_DOWN
        // During 100-clone storm, Cloud Arena, or Starfall Bullet Hell, allow rapid 4-way dodge chaining!
        if (!inCloneStorm && !inSkyDash && isMidDash && p.actionTimer < (if (inCosmicGiant) 0.10f else 0.14f) * state.timeScale) return
        if ((inCloneStorm || inSkyDash) && isMidDash && p.actionTimer < 0.07f * state.timeScale) return

        val action = if (direction < 0f) PlayerAction.DODGE_LEFT else PlayerAction.DODGE_RIGHT
        val dur = when {
            inSkyDash -> CLOUD_DASH_DURATION_SEC
            inCloneStorm -> STORM_DODGE_DURATION_SEC
            else -> DODGE_DURATION_SEC
        }
        val iframes = when {
            // Bullet Hell (Starfall): horizontal swipes never grant fresh i-frames (prevents left-right spam invincibility).
            inStarfall -> p.iFramesTimer
            inCloud -> CLOUD_DASH_IFRAMES_SEC
            inCloneStorm -> STORM_DODGE_IFRAMES_SEC
            else -> DODGE_IFRAMES_SEC
        }
        val speed = when {
            inStarfall -> COSMIC_STARFALL_HORIZ_DASH_SPEED
            inCosmicGiant -> COSMIC_GIANT_DODGE_SPEED
            inCloud -> CLOUD_DASH_SPEED
            inCloneStorm -> STORM_DODGE_SPEED
            else -> DODGE_SPEED
        }

        state = state.copy(
            player = p.copy(
                facing = if (inCloneStorm || isYukinaPhase2 || inStarfall) sign(direction) else p.facing,
                action = action,
                actionTimer = 0f,
                actionDuration = dur,
                crouchHeld = false,
                iFramesTimer = iframes,
                vx = sign(direction) * speed,
                vy = if (inSkyDash) 0f else p.vy, // Strictly cardinal Left/Right!
                parryWindowTimer = 0f,
                queuedAttack = false
            )
        )
        emitSound(CombatSoundEvent.DodgeWhoosh)
        spawnDustBurst(p.x, if (inCloud) p.y else 4f, 8)
        notifyMindReaderOfPlayerMove(if (direction < 0f) MindMoveKind.DODGE_LEFT else MindMoveKind.DODGE_RIGHT)
        if (state.screenMode == ScreenMode.TUTORIAL && state.tutorial.step == TutorialStep.DODGE_SWIPE) {
            val b = state.boss
            val tut = state.tutorial
            if (b.action == BossAction.UNBLOCKABLE_THRUST || b.dangerWarningAlpha > 0.10f) {
                if (!tut.currentRepCounted) {
                    val nextCount = tut.stepProgress + 1
                    if (nextCount >= tut.stepTarget) {
                        advanceTutorialStep(
                            nextStep = TutorialStep.COMPLETE,
                            nextTarget = 1,
                            feedback = GameStrings.tutDodgeComplete(language)
                        )
                    } else {
                        emitSound(CombatSoundEvent.ParryClang(1))
                        state = state.copy(
                            tutorial = tut.copy(
                                stepProgress = nextCount,
                                currentRepCounted = true,
                                feedbackText = GameStrings.tutDodgeProgress(nextCount, tut.stepTarget, language),
                                feedbackTimer = 1.35f,
                                feedbackIsError = false
                            )
                        )
                    }
                }
            } else {
                setTutorialFeedback(
                    message = GameStrings.tutRedWarningHint(language),
                    isError = false,
                    durationSec = 1.25f
                )
            }
        }
    }

    // ------------------------------------------------------------------------
    // MAIN SIMULATION TICK
    // ------------------------------------------------------------------------

    fun tick(rawDt: Float) {
        val realDt = rawDt.coerceIn(0f, 0.05f)
        if (realDt <= 0f) return

        if (state.screenMode == ScreenMode.PAUSED) return

        if (state.screenMode == ScreenMode.TITLE) {
            updateAmbientWorld(realDt)
            updateCloths(realDt)
            return
        }

        if (state.screenMode == ScreenMode.BOSS_INTRO) {
            val rem = state.bossIntroTimer - realDt
            if (rem <= 0f) {
                state = state.copy(screenMode = ScreenMode.PLAYING, bossIntroTimer = 0f)
            } else {
                state = state.copy(bossIntroTimer = rem)
                updateAmbientWorld(realDt)
                updateCloths(realDt)
            }
            return
        }

        updateCamera(realDt)
        updateScreenFlashes(realDt)

        if (hitstopTimer > 0f) {
            hitstopTimer = max(0f, hitstopTimer - realDt)
            updateParticles(realDt * 0.25f)
            updateParryFlashes(realDt * 0.45f)
            return
        }

        if (state.player.action == PlayerAction.SLOWMO_COUNTER) {
            updateSlowMoCounter(realDt)
            val scaledDt = realDt * state.timeScale
            updateAmbientWorld(scaledDt)
            updateParticles(scaledDt)
            updateParryFlashes(realDt)
            updateBloodStains(scaledDt)
            updateTrails(scaledDt)
            updateCallouts(realDt)
            updateCloths(scaledDt)
            return
        }

        val dt = realDt * state.timeScale
        val elapsed = if (state.screenMode == ScreenMode.PLAYING) state.stats.elapsedSec + realDt else state.stats.elapsedSec
        val nextHintAlpha = if (elapsed > 5.0f) max(0f, state.controlHintAlpha - realDt * 0.5f) else state.controlHintAlpha

        val isHighTensionClimax = state.boss.action == BossAction.FRENZY_99 || state.boss.action == BossAction.CLONE_STORM_100
        val targetTerror = if (isHighTensionClimax) 1f else 0f
        val nextTerror = state.frenzyTerrorFactor + (targetTerror - state.frenzyTerrorFactor) * (realDt * 3.8f).coerceIn(0f, 1f)
        val nextAngelShimmer = max(0f, state.angel.shimmerTimer - realDt)
        val nextAngel = if (state.bossType == BossType.CELESTIAL_ANGEL && state.angel.invisible) {
            val b = state.boss
            val p = state.player
            val isNonAttacking = b.action == BossAction.IDLE || b.action == BossAction.APPROACH
            val dist2D = hypot(b.x - p.x, b.y - p.y)
            if (!isNonAttacking || dist2D < ANGEL_DISTANT_FLICKER_MIN_DIST) {
                // Strictly 100% invisible when attacking or close!
                state.angel.copy(
                    shimmerTimer = nextAngelShimmer,
                    distantFlickerTimer = 0f
                )
            } else if (state.angel.distantFlickerTimer > 0f) {
                state.angel.copy(
                    shimmerTimer = nextAngelShimmer,
                    distantFlickerTimer = max(0f, state.angel.distantFlickerTimer - realDt)
                )
            } else {
                val nextCd = state.angel.distantFlickerCooldown - realDt
                if (nextCd <= 0f) {
                    val dur = 0.44f
                    state.angel.copy(
                        shimmerTimer = nextAngelShimmer,
                        distantFlickerTimer = dur,
                        distantFlickerDuration = dur,
                        distantFlickerCooldown = 5.2f + rng.nextFloat() * 3.8f
                    )
                } else {
                    state.angel.copy(
                        shimmerTimer = nextAngelShimmer,
                        distantFlickerCooldown = nextCd
                    )
                }
            }
        } else {
            state.angel.copy(shimmerTimer = nextAngelShimmer, distantFlickerTimer = 0f)
        }

        state = state.copy(
            worldTime = state.worldTime + dt,
            stats = state.stats.copy(elapsedSec = elapsed),
            controlHintAlpha = nextHintAlpha,
            phase2BannerTimer = max(0f, state.phase2BannerTimer - realDt),
            eclipseFactor = if (state.boss.phase >= 2 && state.bossType != BossType.CELESTIAL_ANGEL) min(1f, state.eclipseFactor + realDt * 1.4f) else state.eclipseFactor,
            frenzyTerrorFactor = nextTerror,
            angel = nextAngel
        )

        updatePendingImpact(realDt)
        updateCosmicPhaseSlowMo(realDt)
        val prevPlayerX = state.player.x
        updatePlayer(dt)
        when (state.screenMode) {
            ScreenMode.PLAYING -> {
                val bossRunsOnRealDt = state.boss.action == BossAction.ANGEL_VANISH_SLOWMO ||
                    (state.bossType == BossType.COSMIC_ENTITY &&
                        (state.boss.action == BossAction.PHASE_TRANSITION || state.boss.action == BossAction.COSMIC_GIANT_GROW))
                updateBoss(if (bossRunsOnRealDt) realDt else dt)
                updateTwinClone(dt)
                updateShockwaves(dt, prevPlayerX)
                updateArcaneBeam(dt)
                enforceArenaBoundsAndSeparation()
            }
            ScreenMode.TUTORIAL -> {
                updateTutorialDirector(dt)
                updateShockwaves(dt, prevPlayerX)
                updateArcaneBeam(dt)
                enforceArenaBoundsAndSeparation()
            }
            else -> {
                updatePostDuel(dt)
            }
        }

        updateAmbientWorld(dt)
        updateParticles(dt)
        updateParryFlashes(realDt)
        updateBloodStains(dt)
        updateTrails(dt)
        updateCallouts(realDt)
        updateCloths(dt)
    }

    private fun setTutorialFeedback(message: String, isError: Boolean, durationSec: Float = 1.45f) {
        if (state.screenMode != ScreenMode.TUTORIAL) return
        state = state.copy(
            tutorial = state.tutorial.copy(
                feedbackText = message,
                feedbackTimer = durationSec,
                feedbackIsError = isError
            )
        )
    }

    private fun advanceTutorialStep(nextStep: TutorialStep, nextTarget: Int, feedback: String) {
        val isComplete = nextStep == TutorialStep.COMPLETE
        val preserveSlowMo = state.player.action == PlayerAction.SLOWMO_COUNTER
        state = state.copy(
            pendingImpacts = emptyList(),
            shockwaves = emptyList(),
            beam = ArcaneBeamState(),
            boss = state.boss.copy(
                action = if (preserveSlowMo) state.boss.action else BossAction.IDLE,
                y = 0f,
                actionTimer = if (preserveSlowMo) state.boss.actionTimer else 0f,
                activePattern = null,
                skyLeapStage = SkyLeapStage.CROUCH,
                skyLeapRemainingChain = 0,
                attackCooldown = when (nextStep) {
                    TutorialStep.JUMP_SHOCKWAVE, TutorialStep.CROUCH_BEAM, TutorialStep.DODGE_SWIPE -> 0.50f
                    else -> 0.65f
                },
                telegraphGlintAlpha = 0f,
                dangerWarningAlpha = 0f
            ),
            tutorial = state.tutorial.copy(
                step = nextStep,
                stepProgress = 0,
                stepTarget = nextTarget,
                stepTimer = 0f,
                beamCrouchHoldSec = 0f,
                lastCountedWaveId = -1L,
                currentRepCounted = false,
                feedbackText = feedback,
                feedbackTimer = 1.40f,
                feedbackIsError = false,
                transitionTimer = if (isComplete) TUTORIAL_COMPLETE_HOLD_SEC else 0f
            )
        )
    }

    private fun updateTutorialDirector(dt: Float) {
        val tut = state.tutorial
        val nextFbTimer = max(0f, tut.feedbackTimer - dt)
        val nextFbText = if (nextFbTimer <= 0f) "" else tut.feedbackText
        val p = state.player
        val b = state.boss
        val bossFace = if (p.x >= b.x) 1f else -1f

        state = state.copy(
            tutorial = tut.copy(
                stepTimer = tut.stepTimer + dt,
                feedbackTimer = nextFbTimer,
                feedbackText = nextFbText
            ),
            boss = b.copy(
                facing = if (b.action == BossAction.IDLE) bossFace else b.facing,
                parryRecoilTimer = max(0f, b.parryRecoilTimer - dt),
                hurtFlashTimer = max(0f, b.hurtFlashTimer - dt)
            )
        )

        when (state.tutorial.step) {
            TutorialStep.PARRY_TIMING -> {
                val curBoss = state.boss
                when (curBoss.action) {
                    BossAction.SWORD_COMBO -> updateBossSwordCombo(dt, max(0f, curBoss.hurtFlashTimer - dt))
                    else -> {
                        val cd = curBoss.attackCooldown - dt
                        val desiredX = (state.player.x + 148f).coerceIn(-ARENA_HALF_WIDTH + 60f, ARENA_HALF_WIDTH - 60f)
                        val smoothedX = curBoss.x + (desiredX - curBoss.x) * (dt * 6f).coerceIn(0f, 1f)
                        if (cd <= 0f) {
                            state = state.copy(
                                boss = curBoss.copy(x = desiredX, facing = if (state.player.x >= desiredX) 1f else -1f)
                            )
                            startBossPattern(TUTORIAL_SINGLE_SWING_PATTERN)
                        } else {
                            state = state.copy(boss = curBoss.copy(x = smoothedX, attackCooldown = cd))
                        }
                    }
                }
            }

            TutorialStep.PARRY_COMBO -> {
                val curBoss = state.boss
                when (curBoss.action) {
                    BossAction.SWORD_COMBO -> updateBossSwordCombo(dt, max(0f, curBoss.hurtFlashTimer - dt))
                    BossAction.STAGGERED -> {
                        val t = curBoss.actionTimer + dt
                        if (t >= 0.45f) {
                            state = state.copy(
                                boss = curBoss.copy(
                                    action = BossAction.IDLE,
                                    actionTimer = 0f,
                                    attackCooldown = 0.40f
                                )
                            )
                        } else {
                            state = state.copy(boss = curBoss.copy(actionTimer = t))
                        }
                    }
                    else -> {
                        val cd = curBoss.attackCooldown - dt
                        val desiredX = (state.player.x + 148f).coerceIn(-ARENA_HALF_WIDTH + 60f, ARENA_HALF_WIDTH - 60f)
                        val smoothedX = curBoss.x + (desiredX - curBoss.x) * (dt * 6f).coerceIn(0f, 1f)
                        if (cd <= 0f) {
                            state = state.copy(
                                boss = curBoss.copy(x = desiredX, facing = if (state.player.x >= desiredX) 1f else -1f)
                            )
                            startBossPattern(TUTORIAL_DOUBLE_COMBO_PATTERN)
                        } else {
                            state = state.copy(boss = curBoss.copy(x = smoothedX, attackCooldown = cd))
                        }
                    }
                }
            }

            TutorialStep.ATTACK -> {
                val curBoss = state.boss
                val desiredX = (state.player.x + 132f).coerceIn(-ARENA_HALF_WIDTH + 60f, ARENA_HALF_WIDTH - 60f)
                val smoothedX = curBoss.x + (desiredX - curBoss.x) * (dt * 5f).coerceIn(0f, 1f)
                state = state.copy(
                    boss = curBoss.copy(
                        x = smoothedX,
                        y = 0f,
                        action = if (curBoss.action == BossAction.STAGGERED) BossAction.STAGGERED else BossAction.IDLE,
                        facing = if (state.player.x >= smoothedX) 1f else -1f
                    )
                )
            }

            TutorialStep.JUMP_SHOCKWAVE -> {
                // Real Boss 1 Sky Leap Slam: Karan visibly leaps high into the air, slams the ground,
                // and releases the shockwave so the player learns the real telegraph + jump timing!
                val curBoss = state.boss
                when (curBoss.action) {
                    BossAction.SKY_LEAP_SLAM -> {
                        updateBossSkyLeap(dt, max(0f, curBoss.hurtFlashTimer - dt))
                    }
                    else -> {
                        val desiredX = (state.player.x + 255f).coerceIn(-ARENA_HALF_WIDTH + 65f, ARENA_HALF_WIDTH - 65f)
                        val smoothedX = curBoss.x + (desiredX - curBoss.x) * (dt * 4.5f).coerceIn(0f, 1f)
                        if (state.shockwaves.isEmpty()) {
                            val cd = curBoss.attackCooldown - dt
                            if (cd <= 0f) {
                                val dir = if (state.player.x >= smoothedX) 1f else -1f
                                emitSound(CombatSoundEvent.JumpWhoosh)
                                state = state.copy(
                                    boss = curBoss.copy(
                                        x = smoothedX,
                                        y = 0f,
                                        vx = 0f,
                                        facing = dir,
                                        action = BossAction.SKY_LEAP_SLAM,
                                        skyLeapStage = SkyLeapStage.CROUCH,
                                        skyLeapTotalChain = 1,
                                        skyLeapRemainingChain = 0,
                                        actionTimer = 0f,
                                        actionDuration = 0.16f,
                                        hitEvaluated = false
                                    ),
                                    tutorial = state.tutorial.copy(currentRepCounted = false)
                                )
                            } else {
                                state = state.copy(boss = curBoss.copy(x = smoothedX, y = 0f, attackCooldown = cd))
                            }
                        } else {
                            state = state.copy(boss = curBoss.copy(x = smoothedX, y = 0f))
                        }
                    }
                }

                // Count each cleanly jumped shockwave once (2 live reps)
                val curTut = state.tutorial
                val clearedWave = state.shockwaves.firstOrNull { wave ->
                    !wave.hasHitPlayer &&
                        wave.id != curTut.lastCountedWaveId &&
                        state.player.y > 42f &&
                        abs(wave.x - state.player.x) < 120f
                }
                if (clearedWave != null) {
                    emitSound(CombatSoundEvent.ParryClang(1))
                    val nextCount = curTut.stepProgress + 1
                    if (nextCount >= curTut.stepTarget) {
                        advanceTutorialStep(
                            nextStep = TutorialStep.CROUCH_BEAM,
                            nextTarget = 2,
                            feedback = GameStrings.tutJumpComplete(language)
                        )
                    } else {
                        state = state.copy(
                            tutorial = curTut.copy(
                                stepProgress = nextCount,
                                lastCountedWaveId = clearedWave.id,
                                feedbackText = GameStrings.tutJumpProgress(nextCount, curTut.stepTarget, language),
                                feedbackTimer = 1.35f,
                                feedbackIsError = false
                            )
                        )
                    }
                }
            }

            TutorialStep.CROUCH_BEAM -> {
                // Real Boss 1 Long Arcane Beam: player must swipe down AND hold crouch under the beam (2 reps)!
                val curBoss = state.boss
                when (curBoss.action) {
                    BossAction.ARCANE_BEAM -> {
                        updateBossArcaneBeam(dt, max(0f, curBoss.hurtFlashTimer - dt))
                        val curBeam = state.beam
                        val curPlayer = state.player
                        val curTut = state.tutorial
                        if (curBeam.active && !curBeam.hasHitPlayer && !curTut.currentRepCounted) {
                            if (curPlayer.action == PlayerAction.CROUCH && curPlayer.y <= 10f) {
                                val held = curTut.beamCrouchHoldSec + dt
                                if (held >= 0.48f) {
                                    emitSound(CombatSoundEvent.ParryClang(2))
                                    val nextCount = curTut.stepProgress + 1
                                    if (nextCount >= curTut.stepTarget) {
                                        advanceTutorialStep(
                                            nextStep = TutorialStep.DODGE_SWIPE,
                                            nextTarget = 2,
                                            feedback = GameStrings.tutCrouchComplete(language)
                                        )
                                    } else {
                                        state = state.copy(
                                            beam = ArcaneBeamState(),
                                            boss = state.boss.copy(
                                                action = BossAction.IDLE,
                                                actionTimer = 0f,
                                                attackCooldown = 0.65f
                                            ),
                                            tutorial = curTut.copy(
                                                stepProgress = nextCount,
                                                beamCrouchHoldSec = 0f,
                                                currentRepCounted = true,
                                                feedbackText = GameStrings.tutCrouchProgress(nextCount, curTut.stepTarget, language),
                                                feedbackTimer = 1.35f,
                                                feedbackIsError = false
                                            )
                                        )
                                    }
                                } else {
                                    state = state.copy(tutorial = curTut.copy(beamCrouchHoldSec = held))
                                }
                            } else if (curTut.beamCrouchHoldSec > 0.08f) {
                                state = state.copy(
                                    tutorial = curTut.copy(
                                        beamCrouchHoldSec = 0f,
                                        feedbackText = GameStrings.tutCrouchEarlyRelease(language),
                                        feedbackTimer = 1.45f,
                                        feedbackIsError = true
                                    )
                                )
                            }
                        }
                    }
                    else -> {
                        val desiredX = (state.player.x + 255f).coerceIn(-ARENA_HALF_WIDTH + 55f, ARENA_HALF_WIDTH - 55f)
                        val smoothedX = curBoss.x + (desiredX - curBoss.x) * (dt * 4.5f).coerceIn(0f, 1f)
                        val cd = curBoss.attackCooldown - dt
                        if (cd <= 0f) {
                            val dir = if (state.player.x >= smoothedX) 1f else -1f
                            val chargeDur = beamChargeDurSec(1)
                            val fireDur = 1.32f
                            emitSound(CombatSoundEvent.BeamCharge)
                            state = state.copy(
                                boss = curBoss.copy(
                                    x = smoothedX,
                                    y = 0f,
                                    facing = dir,
                                    action = BossAction.ARCANE_BEAM,
                                    beamFireDuration = fireDur,
                                    beamExtended = true,
                                    actionTimer = 0f,
                                    actionDuration = chargeDur + fireDur + 0.16f,
                                    attackCooldown = 0.65f
                                ),
                                tutorial = state.tutorial.copy(
                                    beamCrouchHoldSec = 0f,
                                    currentRepCounted = false
                                )
                            )
                        } else {
                            state = state.copy(boss = curBoss.copy(x = smoothedX, y = 0f, attackCooldown = cd))
                        }
                    }
                }
            }

            TutorialStep.DODGE_SWIPE -> {
                // Real Boss 1 Unblockable Red Overhead Smash: player must dodge Left/Right when red strike comes (2 reps)!
                val curBoss = state.boss
                when (curBoss.action) {
                    BossAction.UNBLOCKABLE_THRUST -> {
                        updateBossUnblockable(dt, max(0f, curBoss.hurtFlashTimer - dt))
                    }
                    else -> {
                        val desiredX = (state.player.x + 158f).coerceIn(-ARENA_HALF_WIDTH + 60f, ARENA_HALF_WIDTH - 60f)
                        val smoothedX = curBoss.x + (desiredX - curBoss.x) * (dt * 5.0f).coerceIn(0f, 1f)
                        val cd = curBoss.attackCooldown - dt
                        if (cd <= 0f) {
                            val dir = if (state.player.x >= smoothedX) 1f else -1f
                            val windup = unblockableWindupSec(1)
                            emitSound(CombatSoundEvent.UnblockableWarning)
                            state = state.copy(
                                boss = curBoss.copy(
                                    x = smoothedX,
                                    y = 0f,
                                    vx = 0f,
                                    facing = dir,
                                    action = BossAction.UNBLOCKABLE_THRUST,
                                    actionTimer = 0f,
                                    actionDuration = windup + UNBLOCKABLE_LUNGE_DUR_SEC + 0.44f,
                                    hitEvaluated = false,
                                    dangerWarningAlpha = 1f
                                ),
                                tutorial = state.tutorial.copy(currentRepCounted = false)
                            )
                        } else {
                            state = state.copy(
                                boss = curBoss.copy(
                                    x = smoothedX,
                                    y = 0f,
                                    facing = if (state.player.x >= smoothedX) 1f else -1f,
                                    attackCooldown = cd,
                                    dangerWarningAlpha = 0f
                                )
                            )
                        }
                    }
                }
            }

            TutorialStep.COMPLETE -> {
                val rem = state.tutorial.transitionTimer - dt
                if (rem <= 0f) {
                    tutorialCompleted = true
                    returnToTitle()
                } else {
                    state = state.copy(tutorial = state.tutorial.copy(transitionTimer = rem))
                }
            }
        }
    }

    private fun updatePendingImpact(realDt: Float) {
        if (state.pendingImpacts.isEmpty()) return
        val surviving = mutableListOf<PendingImpact>()
        val expired = mutableListOf<PendingImpact>()
        for (pending in state.pendingImpacts) {
            val remaining = pending.remainingSec - realDt
            if (remaining > 0f) {
                surviving.add(pending.copy(remainingSec = remaining))
            } else {
                expired.add(pending)
            }
        }
        state = state.copy(pendingImpacts = surviving)
        for (missed in expired) {
            if (!isActiveCombatMode()) break
            if (missed.isGiantSwordFinale) {
                applyDamageToPlayer(
                    damage = missed.damage,
                    knockbackDir = missed.knockbackDir,
                    knockdownStun = true,
                    knockdownDurationSec = COSMIC_PHASE3_KNOCKDOWN_STUN_SEC,
                    knockdownIFramesSec = COSMIC_PHASE3_KNOCKDOWN_IFRAMES_SEC
                )
            } else {
                applyDamageToPlayer(
                    damage = missed.damage,
                    knockbackDir = missed.knockbackDir,
                    lightChip = missed.isFrenzyHit
                )
            }
        }
    }

    private fun resolveSuccessfulParry(pending: PendingImpact) {
        val p = state.player
        val b = state.boss
        val remainingImpacts = state.pendingImpacts.filterNot { it.sourceId == pending.sourceId }
        val newStreak = state.stats.currentParryStreak + 1
        val healedHp = min(p.maxHp, p.hp + PARRY_HEAL_HP)
        val didHeal = healedHp > p.hp
        val autoFace = if (pending.attackerX >= p.x) 1f else -1f

        val nextStats = state.stats.copy(
            perfectParries = state.stats.perfectParries + 1,
            currentParryStreak = newStreak,
            maxParryStreak = max(state.stats.maxParryStreak, newStreak)
        )

        // Boss 5 Phase 3 Giant Sword Reflex Finale parry — snappy colossal blade recoil without canceling the reflex trial!
        if (pending.isGiantSwordFinale) {
            val giantRecoilDur = 0.18f
            state = state.copy(
                pendingImpacts = remainingImpacts,
                player = p.copy(
                    hp = healedHp,
                    healFlashTimer = if (didHeal) 0.36f else p.healFlashTimer,
                    action = PlayerAction.PARRY_SUCCESS,
                    actionTimer = 0f,
                    actionDuration = 0.14f,
                    parryWindowTimer = 0f,
                    parryCooldownTimer = PARRY_SPAM_COOLDOWN_SEC,
                    attackHitDealt = false,
                    queuedAttack = false,
                    vx = 0f,
                    facing = autoFace
                ),
                boss = b.copy(
                    parryRecoilTimer = giantRecoilDur,
                    parryRecoilDuration = giantRecoilDur
                ),
                stats = nextStats,
                parryFlashAlpha = 0.48f,
                camera = state.camera.copy(shakeIntensity = max(state.camera.shakeIntensity, 16f))
            )
            spawnParrySparks(pending.contactX, pending.contactY, 28)
            spawnParryMetallicFlash(pending.contactX, pending.contactY, 1.50f)
            emitSound(CombatSoundEvent.ParryClang((newStreak % 4) + 1))
            hitstopTimer = 0.050f
            return
        }

        // Boss 5 Phase 5 Quad-Portal 4-Boss Non-Stop Relay parry — crisp recoil on that fighter without pausing the relay!
        if (pending.fromQuadFighterIndex >= 0) {
            val fIdx = pending.fromQuadFighterIndex
            val recoilDur = 0.14f
            val updatedFighters = state.cosmic.quadFighters.mapIndexed { i, fighter ->
                if (i == fIdx) {
                    fighter.copy(parryRecoilTimer = recoilDur, parryRecoilDuration = recoilDur)
                } else {
                    fighter
                }
            }
            state = state.copy(
                pendingImpacts = remainingImpacts,
                player = p.copy(
                    hp = healedHp,
                    healFlashTimer = if (didHeal) 0.30f else p.healFlashTimer,
                    action = PlayerAction.PARRY_SUCCESS,
                    actionTimer = 0f,
                    actionDuration = 0.09f,
                    parryWindowTimer = 0f,
                    parryCooldownTimer = PARRY_SPAM_COOLDOWN_SEC,
                    attackHitDealt = false,
                    queuedAttack = false,
                    vx = 0f,
                    facing = autoFace
                ),
                cosmic = state.cosmic.copy(quadFighters = updatedFighters),
                stats = nextStats,
                parryFlashAlpha = 0.34f,
                camera = state.camera.copy(shakeIntensity = max(state.camera.shakeIntensity, 10f))
            )
            spawnParrySparks(pending.contactX, pending.contactY, 20)
            spawnParryMetallicFlash(pending.contactX, pending.contactY, 1.28f)
            emitSound(CombatSoundEvent.ParryClang((newStreak % 4) + 1))
            hitstopTimer = if (remainingImpacts.isNotEmpty()) 0f else 0.015f
            return
        }

        // Special Frenzy Parry Handling (99-hit for Boss 1; shortened 12-hit for Boss 5 Phase 5 Dimensional Rift!)
        if (pending.isFrenzyHit) {
            val nextFrenzyParried = b.frenzyParriedCount + 1
            val totalFrenzyHits = b.frenzyTotalHits.coerceAtLeast(1)
            val isCosmicRift = state.bossType == BossType.COSMIC_ENTITY && state.cosmic.riftActive
            val isFinalFrenzy = pending.hitIndex >= totalFrenzyHits - 1
            val shakeAmt = if (isFinalFrenzy) 24f else (6f + (pending.hitIndex / totalFrenzyHits.toFloat()) * 8f)
            val recoilDur = (b.frenzyCurrentStrikeDur * 0.28f).coerceIn(0.035f, 0.085f)

            state = state.copy(
                pendingImpacts = remainingImpacts,
                player = p.copy(
                    hp = healedHp,
                    healFlashTimer = if (didHeal) 0.25f else p.healFlashTimer,
                    action = PlayerAction.PARRY_SUCCESS,
                    actionTimer = 0f,
                    actionDuration = 0.09f,
                    parryWindowTimer = 0f,
                    parryCooldownTimer = PARRY_SPAM_COOLDOWN_SEC,
                    attackHitDealt = false,
                    queuedAttack = false,
                    vx = 0f,
                    facing = autoFace
                ),
                boss = b.copy(
                    frenzyParriedCount = nextFrenzyParried,
                    parryRecoilTimer = recoilDur,
                    parryRecoilDuration = recoilDur
                ),
                stats = nextStats,
                parryFlashAlpha = if (isFinalFrenzy) 0.80f else 0.22f,
                camera = state.camera.copy(shakeIntensity = max(state.camera.shakeIntensity, shakeAmt))
            )

            spawnParrySparks(pending.contactX, pending.contactY, if (isFinalFrenzy) 40 else 10)
            spawnParryMetallicFlash(pending.contactX, pending.contactY, if (isFinalFrenzy) 1.55f else 0.92f)
            emitSound(CombatSoundEvent.FrenzyClash(pending.hitIndex + 1))

            if (isFinalFrenzy) {
                if (isCosmicRift) {
                    spawnCallout(GameStrings.calloutRiftFrenzyRepelled(language), p.x, 198f, SunsetGold, 1.16f)
                    beginCosmicRiftExitPull()
                } else {
                    triggerBossStagger(
                        comboHitCount = FRENZY_99_TOTAL_HITS,
                        durationSec = BOSS_ULTIMATE_STAGGER_SEC,
                        customCallout = GameStrings.callout99FullStagger(language)
                    )
                }
            }
            return
        }

        // Twin Shadow Clone Parry (Boss 2 Phase 2 & Boss 5 Rift): auto-faces clone, timely follow-up bypasses spam cooldown!
        if (pending.fromClone) {
            val clone = state.twinClone
            val cloneRecoilDur = 0.12f
            state = state.copy(
                pendingImpacts = remainingImpacts,
                player = p.copy(
                    hp = healedHp,
                    healFlashTimer = if (didHeal) 0.30f else p.healFlashTimer,
                    action = PlayerAction.PARRY_SUCCESS,
                    actionTimer = 0f,
                    actionDuration = 0.09f,
                    parryWindowTimer = 0f,
                    parryCooldownTimer = PARRY_SPAM_COOLDOWN_SEC,
                    attackHitDealt = false,
                    queuedAttack = false,
                    vx = 0f,
                    facing = autoFace
                ),
                twinClone = clone?.copy(
                    parryRecoilTimer = cloneRecoilDur,
                    parryRecoilDuration = cloneRecoilDur
                ),
                stats = nextStats,
                parryFlashAlpha = 0.32f,
                camera = state.camera.copy(shakeIntensity = max(state.camera.shakeIntensity, 9f))
            )
            spawnParrySparks(pending.contactX, pending.contactY, 18)
            spawnParryMetallicFlash(pending.contactX, pending.contactY, 1.25f)
            emitSound(CombatSoundEvent.ParryClang((newStreak % 4) + 1))
            // Keep hitstop ultra-snappy when overlapping twin strikes may arrive 10ms apart!
            hitstopTimer = if (remainingImpacts.isNotEmpty()) 0f else 0.015f
            return
        }

        // Standard Sword Combo Parry — immediate sharp blade recoil back without delaying next strike!
        val nextComboParried = b.comboParriedCount + 1
        val isCosmicRift = state.bossType == BossType.COSMIC_ENTITY && state.cosmic.riftActive
        val isFullComboParry = state.bossType != BossType.MIND_READER &&
            pending.totalHits >= 2 && nextComboParried >= pending.totalHits
        val standardRecoilDur = 0.13f

        state = state.copy(
            pendingImpacts = remainingImpacts,
            player = p.copy(
                hp = healedHp,
                healFlashTimer = if (didHeal) 0.36f else p.healFlashTimer,
                action = PlayerAction.PARRY_SUCCESS,
                actionTimer = 0f,
                actionDuration = if (isFullComboParry) 0.09f else 0.14f,
                parryWindowTimer = 0f,
                parryCooldownTimer = PARRY_SPAM_COOLDOWN_SEC,
                attackHitDealt = false,
                queuedAttack = false,
                vx = 0f,
                vy = if (state.angel.cloudArenaActive) 0f else p.vy,
                facing = autoFace
            ),
            boss = b.copy(
                comboParriedCount = nextComboParried,
                parryRecoilTimer = standardRecoilDur,
                parryRecoilDuration = standardRecoilDur
            ),
            stats = nextStats,
            parryFlashAlpha = if (isFullComboParry) 0.62f else 0.34f,
            camera = state.camera.copy(
                shakeIntensity = max(state.camera.shakeIntensity, if (isFullComboParry) 18f else 9f)
            )
        )

        spawnParrySparks(pending.contactX, pending.contactY, if (isFullComboParry) 34 else 18)
        spawnParryMetallicFlash(pending.contactX, pending.contactY, if (isFullComboParry) 1.65f else 1.22f)
        emitSound(CombatSoundEvent.ParryClang(nextComboParried))

        if (isFullComboParry) {
            if (isCosmicRift) {
                spawnCallout(GameStrings.calloutRiftClosed(language), p.x, 196f, SunsetGold, 1.12f)
                beginCosmicRiftExitPull()
            } else {
                triggerSlowMoCounter(pending.totalHits)
            }
        } else {
            // Keep hitstop super snappy during Boss 2 twin-clone pincer or when another impact is pending!
            hitstopTimer = when {
                remainingImpacts.isNotEmpty() -> 0f
                state.twinClone?.active == true -> 0.015f
                else -> 0.045f
            }
        }

        if (state.screenMode == ScreenMode.TUTORIAL) {
            when (state.tutorial.step) {
                TutorialStep.PARRY_TIMING -> {
                    val nextCount = state.tutorial.stepProgress + 1
                    if (nextCount >= state.tutorial.stepTarget) {
                        advanceTutorialStep(
                            nextStep = TutorialStep.PARRY_COMBO,
                            nextTarget = 2,
                            feedback = GameStrings.tutParryComplete(language)
                        )
                    } else {
                        state = state.copy(
                            tutorial = state.tutorial.copy(
                                stepProgress = nextCount,
                                feedbackText = GameStrings.tutParryProgress(nextCount, state.tutorial.stepTarget, language),
                                feedbackTimer = 1.35f,
                                feedbackIsError = false
                            )
                        )
                    }
                }
                TutorialStep.PARRY_COMBO -> {
                    if (isFullComboParry) {
                        val nextCount = state.tutorial.stepProgress + 1
                        if (nextCount >= state.tutorial.stepTarget) {
                            advanceTutorialStep(
                                nextStep = TutorialStep.ATTACK,
                                nextTarget = 3,
                                feedback = GameStrings.tutComboComplete(language)
                            )
                        } else {
                            state = state.copy(
                                tutorial = state.tutorial.copy(
                                    stepProgress = nextCount,
                                    feedbackText = GameStrings.tutComboProgress(nextCount, state.tutorial.stepTarget, language),
                                    feedbackTimer = 1.35f,
                                    feedbackIsError = false
                                )
                            )
                        }
                    } else {
                        setTutorialFeedback(
                            message = GameStrings.tutComboSecondHit(language),
                            isError = false,
                            durationSec = 0.90f
                        )
                    }
                }
                else -> Unit
            }
        }
    }

    /**
     * Parrying EVERY hit in a Boss combo triggers the dramatic cinematic Slow-Mo Counter dash
     * (with golden-crimson slash arcs, speedlines, and zoom) that deals ZERO damage and
     * shatters the Boss's posture into a 1.25s STAGGER punish window!
     */
    private fun triggerSlowMoCounter(comboHitCount: Int) {
        val p = state.player
        val b = state.boss
        val halfW = if (state.angel.cloudArenaActive) CLOUD_ARENA_HALF_WIDTH else ARENA_HALF_WIDTH
        val dirToBoss = if (b.x >= p.x) 1f else -1f
        val rawThroughX = b.x + dirToBoss * 145f
        val targetX = if (abs(rawThroughX) <= halfW - 24f) {
            rawThroughX
        } else {
            (b.x - dirToBoss * IDEAL_DUEL_DISTANCE).coerceIn(-halfW + 24f, halfW - 24f)
        }

        hitstopTimer = 0.055f
        emitSound(CombatSoundEvent.SlowMoTrigger)

        state = state.copy(
            pendingImpacts = emptyList(),
            timeScale = 0.16f,
            slowMoOverlayAlpha = 1f,
            twinClone = state.twinClone?.copy(
                attacking = false,
                pendingStartDelay = 0f,
                telegraphGlintAlpha = 0f,
                attackCooldown = 0.9f
            ),
            player = p.copy(
                facing = dirToBoss,
                action = PlayerAction.SLOWMO_COUNTER,
                actionTimer = 0f,
                actionDuration = SLOWMO_COUNTER_DURATION_SEC,
                counterStartX = p.x,
                counterTargetX = targetX,
                counterSlashStage = 0,
                counterComboHits = comboHitCount,
                parryWindowTimer = 0f,
                attackHitDealt = false,
                queuedAttack = false,
                vx = 0f,
                vy = if (state.angel.cloudArenaActive) 0f else p.vy
            ),
            boss = b.copy(
                action = BossAction.STAGGERED,
                actionTimer = 0f,
                actionDuration = BOSS_FULL_PARRY_STAGGER_SEC,
                activePattern = null,
                telegraphGlintAlpha = 0f,
                dangerWarningAlpha = 0f,
                comboParriedCount = 0
            ),
            angel = if (state.bossType == BossType.CELESTIAL_ANGEL) {
                state.angel.copy(opacity = 0.72f, shimmerTimer = BOSS_FULL_PARRY_STAGGER_SEC)
            } else {
                state.angel
            },
            stats = state.stats.copy(
                slowMoCounters = state.stats.slowMoCounters + 1
            ),
            camera = state.camera.copy(shakeIntensity = max(state.camera.shakeIntensity, 18f))
        )

        spawnCallout(GameStrings.calloutCrimsonCounter(language), (p.x + b.x) * 0.5f, b.y + 214f, SunsetGold, 1.30f)
    }

    /**
     * Direct Boss stagger (used for the 10.0s post-ultimate punish windows after Boss 1's 99-hit Frenzy,
     * Boss 2's 100-kick Clone Storm, Boss 3's Mind Control, and Boss 4's Phase 3 Cloud Fall!).
     */
    private fun triggerBossStagger(
        comboHitCount: Int,
        durationSec: Float = BOSS_FULL_PARRY_STAGGER_SEC,
        customCallout: String? = null
    ) {
        val p = state.player
        val b = state.boss

        hitstopTimer = 0.08f
        emitSound(CombatSoundEvent.SlowMoTrigger)

        state = state.copy(
            pendingImpacts = emptyList(),
            timeScale = 1f,
            slowMoOverlayAlpha = 0f,
            twinClone = state.twinClone?.copy(
                attacking = false,
                pendingStartDelay = 0f,
                telegraphGlintAlpha = 0f,
                attackCooldown = 0.9f
            ),
            boss = b.copy(
                action = BossAction.STAGGERED,
                actionTimer = 0f,
                actionDuration = durationSec,
                activePattern = null,
                telegraphGlintAlpha = 0f,
                dangerWarningAlpha = 0f,
                comboParriedCount = 0,
                frenzyIntroActive = false
            ),
            stats = state.stats.copy(
                slowMoCounters = state.stats.slowMoCounters + 1
            ),
            camera = state.camera.copy(shakeIntensity = max(state.camera.shakeIntensity, 20f))
        )

        val durLabel = if (durationSec % 1f == 0f) "${durationSec.toInt()}s" else "${durationSec}s"
        val calloutText = customCallout ?: GameStrings.calloutStaggered(durLabel, language)
        spawnCallout(calloutText, (p.x + b.x) * 0.5f, b.y + 212f, SunsetGold, 1.38f)
    }

    private fun updateSlowMoCounter(realDt: Float) {
        val p = state.player
        val b = state.boss
        val newTimer = p.actionTimer + realDt
        val t = (newTimer / p.actionDuration).coerceIn(0f, 1f)

        var slashStage = p.counterSlashStage
        var playerX = p.x
        var newTimeScale = 0.18f
        var overlay = 1f

        when {
            t < 0.28f -> {
                newTimeScale = 0.16f
                overlay = (t / 0.15f).coerceIn(0.45f, 1f)
            }
            t < 0.72f -> {
                val dashT = ((t - 0.28f) / 0.44f).coerceIn(0f, 1f)
                val eased = 1f - (1f - dashT) * (1f - dashT) * (1f - dashT)
                playerX = p.counterStartX + (p.counterTargetX - p.counterStartX) * eased
                newTimeScale = 0.24f
                overlay = 0.95f

                // Stylish 3-stage slow-mo counter arcs: ZERO damage, pure dramatic posture shatter!
                if (slashStage == 0 && dashT >= 0.15f) {
                    slashStage = 1
                    spawnCounterSlashArc(b.x, b.y + 128f, -32f, SunsetGold)
                    emitSound(CombatSoundEvent.ParryClang(2))
                    spawnParrySparks(b.x, b.y + 122f, 18)
                    spawnParryMetallicFlash(b.x, b.y + 124f, 1.25f)
                }
                if (slashStage == 1 && dashT >= 0.48f) {
                    slashStage = 2
                    spawnCounterSlashArc(b.x, b.y + 110f, 28f, SunsetEmberOrange)
                    emitSound(CombatSoundEvent.ParryClang(3))
                    spawnParrySparks(b.x, b.y + 108f, 20)
                    spawnParryMetallicFlash(b.x, b.y + 110f, 1.35f)
                }
                if (slashStage == 2 && dashT >= 0.80f) {
                    slashStage = 3
                    spawnCounterSlashArc(b.x, b.y + 134f, -10f, SunsetPaleGold)
                    emitSound(CombatSoundEvent.SlowMoFinisher)
                    spawnParrySparks(b.x, b.y + 120f, 38)
                    spawnParryMetallicFlash(b.x, b.y + 122f, 1.65f)
                    state = state.copy(
                        parryFlashAlpha = 0.82f,
                        camera = state.camera.copy(shakeIntensity = 24f)
                    )
                    spawnCallout(GameStrings.calloutStaggered("1.25s", language), b.x, b.y + 215f, SunsetGold, 1.38f)
                }
            }
            else -> {
                val outT = ((t - 0.72f) / 0.28f).coerceIn(0f, 1f)
                playerX = p.counterTargetX
                newTimeScale = 0.24f + 0.76f * outT
                overlay = 1f - outT
            }
        }

        if (t >= 1f) {
            val faceBoss = if (state.boss.x >= playerX) 1f else -1f
            state = state.copy(
                timeScale = 1f,
                slowMoOverlayAlpha = 0f,
                player = state.player.copy(
                    x = playerX,
                    facing = faceBoss,
                    action = PlayerAction.IDLE,
                    actionTimer = 0f,
                    counterSlashStage = 0
                ),
                boss = state.boss.copy(
                    facing = -faceBoss,
                    action = BossAction.STAGGERED,
                    actionTimer = 0f,
                    actionDuration = BOSS_FULL_PARRY_STAGGER_SEC,
                    activePattern = null,
                    telegraphGlintAlpha = 0f,
                    dangerWarningAlpha = 0f
                )
            )
        } else {
            state = state.copy(
                timeScale = newTimeScale,
                slowMoOverlayAlpha = overlay,
                player = state.player.copy(
                    x = playerX,
                    actionTimer = newTimer,
                    counterSlashStage = slashStage
                )
            )
        }
    }

    private fun spawnCounterSlashArc(cx: Float, cy: Float, angleDeg: Float, color: Color) {
        val rad = Math.toRadians(angleDeg.toDouble())
        val dx = cos(rad).toFloat()
        val dy = sin(rad).toFloat()
        val points = List(10) { i ->
            val f = (i / 9f) * 2f - 1f
            val px = cx + dx * f * 145f
            val py = cy + dy * f * 145f + sin(f * Math.PI).toFloat() * 18f
            SlashTrailPoint(
                x = px,
                y = py,
                baseX = px - dy * 28f,
                baseY = py + dx * 28f,
                life = 0.42f,
                maxLife = 0.42f,
                color = color
            )
        }
        state = state.copy(playerTrail = state.playerTrail + points)
    }

    // ------------------------------------------------------------------------
    // PLAYER SIMULATION
    // ------------------------------------------------------------------------

    private fun updatePlayer(dt: Float) {
        var p = state.player
        if (p.action == PlayerAction.DEAD) return

        val inCloud = state.angel.cloudArenaActive
        val inCloudTransition = p.action == PlayerAction.CLOUD_ASCENT ||
            state.boss.action == BossAction.ANGEL_CLOUD_ASCENT ||
            state.boss.action == BossAction.ANGEL_CLOUD_FALL

        val nextIFrames = max(0f, p.iFramesTimer - dt)
        val nextHurtFlash = max(0f, p.hurtFlashTimer - dt)
        val nextHealFlash = max(0f, p.healFlashTimer - dt)
        var nextAction = p.action
        var nextTimer = p.actionTimer + dt
        var nextX = p.x + p.vx * dt
        var nextY = p.y + p.vy * dt
        var nextVx = p.vx
        var nextVy = p.vy
        var nextCrouchHeld = p.crouchHeld
        var nextParryWindow = max(0f, p.parryWindowTimer - dt)
        val nextParryCooldown = max(0f, p.parryCooldownTimer - dt)
        var attackHitDealt = p.attackHitDealt
        var queuedAttack = p.queuedAttack

        val isCardinalDash = nextAction == PlayerAction.DODGE_LEFT ||
            nextAction == PlayerAction.DODGE_RIGHT ||
            nextAction == PlayerAction.DODGE_UP ||
            nextAction == PlayerAction.DODGE_DOWN

        if (inCloud) {
            // Zero-gravity sky suspension with strictly 4-way cardinal dashes!
            nextY = nextY.coerceIn(CLOUD_ARENA_MIN_Y, CLOUD_ARENA_MAX_Y)
            if (!isCardinalDash) {
                nextVx *= max(0f, 1f - 9f * dt)
                nextVy *= max(0f, 1f - 9f * dt)
            }
        } else if (!inCloudTransition) {
            // Standard ground gravity & solid ground landing clamp
            if (p.y > 0f || nextY > 0f || nextVy != 0f) {
                nextVy -= GRAVITY * dt
                if (nextY <= 0f && nextVy <= 0f) {
                    nextY = 0f
                    nextVy = 0f
                    if (nextAction == PlayerAction.JUMP || nextAction == PlayerAction.AIR_SLASH) {
                        nextAction = PlayerAction.IDLE
                        nextTimer = 0f
                        spawnDustBurst(nextX, 3f, 7)
                    } else if (nextAction == PlayerAction.KNOCKDOWN_STUN && p.y > 0f) {
                        spawnDustBurst(nextX, 4f, 12)
                    }
                }
            }
            if (nextY < 0f) {
                nextY = 0f
                nextVy = 0f
            }
            if (!isCardinalDash) {
                nextVx *= max(0f, 1f - 9f * dt)
            }
        }

        val isRapidFrenzy = state.boss.action == BossAction.FRENZY_99 &&
            !state.boss.frenzyIntroActive &&
            state.boss.frenzyCurrentStrikeDur < 0.145f

        when (nextAction) {
            PlayerAction.IDLE -> {
                val isYukinaPhase2 = state.bossType == BossType.WHITE_KUNOICHI && state.boss.phase == 2
                val isAngelInvisible = state.bossType == BossType.CELESTIAL_ANGEL && state.angel.invisible
                if (!isYukinaPhase2 && !isAngelInvisible) {
                    val dirToBoss = if (state.boss.x >= nextX) 1f else -1f
                    p = p.copy(facing = dirToBoss)
                }
            }

            PlayerAction.PARRY_STANCE -> {
                if (nextParryWindow <= 0f) {
                    if (isRapidFrenzy) {
                        // During rapid finger-spam frenzy, avoid punitive lockout
                        nextAction = PlayerAction.IDLE
                        nextTimer = 0f
                    } else {
                        nextAction = PlayerAction.PARRY_WHIFF
                        nextTimer = 0f
                        emitSound(CombatSoundEvent.ParryWhiff)
                        if (state.screenMode == ScreenMode.TUTORIAL &&
                            (state.tutorial.step == TutorialStep.PARRY_TIMING || state.tutorial.step == TutorialStep.PARRY_COMBO)
                        ) {
                            setTutorialFeedback(
                                message = GameStrings.tutEarlyParry(language),
                                isError = true,
                                durationSec = 1.65f
                            )
                        }
                    }
                }
            }

            PlayerAction.PARRY_WHIFF -> {
                if (nextTimer >= PARRY_WHIFF_DURATION_SEC) {
                    nextAction = PlayerAction.IDLE
                    nextTimer = 0f
                }
            }

            PlayerAction.PARRY_SUCCESS -> {
                if (nextTimer >= p.actionDuration) {
                    nextAction = PlayerAction.IDLE
                    nextTimer = 0f
                }
            }

            PlayerAction.ATTACK_1, PlayerAction.ATTACK_2, PlayerAction.ATTACK_3, PlayerAction.AIR_SLASH -> {
                val progress = (nextTimer / p.actionDuration).coerceIn(0f, 1f)
                val impactNorm = when (nextAction) {
                    PlayerAction.ATTACK_3 -> 0.82f
                    PlayerAction.AIR_SLASH -> 0.76f
                    else -> HERO_IMPACT_NORM
                }

                // Magnetic smooth glide to ideal sword-duel spacing during windup & early whip
                if (nextAction != PlayerAction.AIR_SLASH && progress <= 0.65f) {
                    val m = (progress / 0.65f).coerceIn(0f, 1f)
                    val eased = 1f - (1f - m) * (1f - m)
                    nextX = p.attackStartX + (p.attackTargetX - p.attackStartX) * eased
                    if (inCloud) {
                        nextY = (p.attackStartY + (p.attackTargetY - p.attackStartY) * eased)
                            .coerceIn(CLOUD_ARENA_MIN_Y, CLOUD_ARENA_MAX_Y)
                    }
                }

                if (progress in 0.44f..HERO_SWING_END_FRAC) {
                    addPlayerSwordTrail(nextX, nextY, p.facing, nextAction, progress)
                }

                if (!attackHitDealt && progress >= impactNorm) {
                    attackHitDealt = true
                    val b = state.boss
                    val clone = state.twinClone
                    val distBoss = abs(b.x - nextX)
                    val distBossY = abs(b.y - nextY)
                    val distClone = if (clone != null && clone.active) abs(clone.x - nextX) else Float.MAX_VALUE
                    val isCosmicBreather = state.bossType == BossType.COSMIC_ENTITY && b.action == BossAction.COSMIC_GIANT_BREATHER
                    val canHitAny = b.action != BossAction.DEFEATED &&
                        b.action != BossAction.PHASE_TRANSITION &&
                        b.action != BossAction.FRENZY_99 &&
                        b.action != BossAction.CLONE_STORM_100 &&
                        b.action != BossAction.MIND_INTRO_THINK &&
                        b.action != BossAction.MIND_KNOCKDOWN_STUN &&
                        b.action != BossAction.MIND_REPLAY_INTRO &&
                        b.action != BossAction.MIND_REPLAY_EXECUTE &&
                        b.action != BossAction.MIND_CONTROL_INTRO &&
                        b.action != BossAction.ANGEL_VANISH_SLOWMO &&
                        b.action != BossAction.ANGEL_CLOUD_ASCENT &&
                        b.action != BossAction.ANGEL_CLOUD_FALL &&
                        b.action != BossAction.COSMIC_GIANT_GROW &&
                        b.action != BossAction.COSMIC_GIANT_SWORD_FINALE &&
                        b.action != BossAction.COSMIC_STARFALL_HELL &&
                        b.action != BossAction.COSMIC_RIFT_GAUNTLET &&
                        !(state.bossType == BossType.COSMIC_ENTITY && state.cosmic.riftActive)
                    val reachX = when {
                        isCosmicBreather -> PLAYER_ATTACK_REACH + 185f
                        inCloud -> PLAYER_ATTACK_REACH + 45f
                        else -> PLAYER_ATTACK_REACH
                    }
                    val bossReachable = canHitAny && distBoss <= reachX &&
                        (if (inCloud) distBossY < 165f else (b.y < 140f || distBossY < 155f))
                    val cloneReachable = canHitAny && !bossReachable && distClone <= PLAYER_ATTACK_REACH && clone != null && clone.active
                    if (bossReachable && state.bossType == BossType.MIND_READER && b.action == BossAction.MIND_BOSS_BLOCK) {
                        // Mind Reader successfully read & blocked our slash just like our own parry!
                        val clashX = (nextX + b.x) * 0.5f
                        val clashY = nextY + 116f
                        emitSound(CombatSoundEvent.ParryClang(1))
                        spawnParrySparks(clashX, clashY, 16)
                        spawnParryMetallicFlash(clashX, clashY, 1.15f)
                        spawnCallout(GameStrings.calloutRead(language), b.x, 206f, ArcaneViolet, 1.02f)
                        hitstopTimer = 0.020f
                        state = state.copy(
                            boss = b.copy(
                                actionTimer = max(b.actionTimer, b.actionDuration - 0.05f),
                                parryRecoilTimer = 0.08f,
                                parryRecoilDuration = 0.08f
                            ),
                            camera = state.camera.copy(shakeIntensity = max(state.camera.shakeIntensity, 6f))
                        )
                    } else if (bossReachable || cloneReachable) {
                        val targetX = if (bossReachable) b.x else clone!!.x
                        val targetY = if (bossReachable) b.y else clone!!.y
                        val baseDmg = when (nextAction) {
                            PlayerAction.ATTACK_1 -> 26
                            PlayerAction.ATTACK_2 -> 30
                            PlayerAction.ATTACK_3 -> 42
                            PlayerAction.AIR_SLASH -> 30
                        }
                        val isStaggerPunish = b.action == BossAction.STAGGERED
                        val isMindReaderHit = bossReachable && state.bossType == BossType.MIND_READER
                        val isMindBreakthrough = isMindReaderHit && !isStaggerPunish
                        val dmg = when {
                            isMindReaderHit -> (baseDmg * MIND_BREAKTHROUGH_DAMAGE_MULT).toInt()
                            isCosmicBreather -> (baseDmg * 2.55f).toInt()
                            isStaggerPunish -> (baseDmg * 1.35f).toInt()
                            else -> baseDmg
                        }
                        if (cloneReachable) {
                            state = state.copy(twinClone = clone.copy(hurtFlashTimer = 0.16f))
                        }
                        val isHeavyImpact = nextAction == PlayerAction.ATTACK_3 || isStaggerPunish || isMindReaderHit
                        applyDamageToBoss(dmg, heavy = isHeavyImpact)
                        emitSound(CombatSoundEvent.PlayerHit)
                        val hitX = (nextX + targetX) * 0.5f + p.facing * 18f
                        val hitY = nextY + 114f
                        spawnHitSparks(hitX, hitY, SunsetGold, if (isHeavyImpact) 18 else 9)
                        spawnBloodBurst(
                            x = targetX - p.facing * 8f,
                            y = targetY + 116f,
                            dirX = p.facing,
                            count = if (isHeavyImpact) 24 else 12,
                            heavy = isHeavyImpact
                        )
                        if (isStaggerPunish || isMindBreakthrough) {
                            spawnCallout(
                                if (isMindBreakthrough) GameStrings.calloutKnockedDownDmg(dmg, language) else "-$dmg",
                                targetX,
                                targetY + 198f,
                                SunsetGold,
                                if (isMindBreakthrough) 1.24f else 1.12f
                            )
                        }
                        hitstopTimer = if (isMindBreakthrough) 0.052f else if (isHeavyImpact) 0.032f else 0.018f

                        // If this strike triggered Mind Control or Angel Cloud Ascent/Fall directly, preserve that transition!
                        if (state.player.action == PlayerAction.MIND_CONTROLLED ||
                            state.player.action == PlayerAction.CLOUD_ASCENT ||
                            state.boss.action == BossAction.ANGEL_VANISH_SLOWMO ||
                            state.boss.action == BossAction.ANGEL_CLOUD_ASCENT ||
                            state.boss.action == BossAction.ANGEL_CLOUD_FALL
                        ) {
                            return
                        }

                        // Mind Reader: triggers knockdown stun on every landed breakthrough hit (outside 10s finale stagger),
                        // then launches Mirror Replay (or Mind Control when <= 22% HP) upon rising!
                        if (isMindBreakthrough &&
                            state.screenMode == ScreenMode.PLAYING &&
                            state.boss.action != BossAction.DEFEATED
                        ) {
                            startMindKnockdownStun(knockbackDir = p.facing)
                        }
                    }
                }
                if (nextTimer >= p.actionDuration) {
                    if (queuedAttack && nextAction == PlayerAction.ATTACK_1) {
                        state = state.copy(
                            player = p.copy(
                                x = nextX, y = nextY, vx = nextVx, vy = nextVy,
                                iFramesTimer = nextIFrames, hurtFlashTimer = nextHurtFlash, healFlashTimer = nextHealFlash
                            )
                        )
                        startPlayerAttack(PlayerAction.ATTACK_2)
                        return
                    } else if (queuedAttack && nextAction == PlayerAction.ATTACK_2) {
                        state = state.copy(
                            player = p.copy(
                                x = nextX, y = nextY, vx = nextVx, vy = nextVy,
                                iFramesTimer = nextIFrames, hurtFlashTimer = nextHurtFlash, healFlashTimer = nextHealFlash
                            )
                        )
                        startPlayerAttack(PlayerAction.ATTACK_3)
                        return
                    } else {
                        nextAction = if (!inCloud && nextY > 0f) PlayerAction.JUMP else PlayerAction.IDLE
                        nextTimer = 0f
                        queuedAttack = false
                    }
                }
            }

            PlayerAction.CROUCH -> {
                // Hold-to-crouch: stay crouched as long as player keeps holding down; releasing stands up promptly!
                if (nextCrouchHeld) {
                    nextTimer = min(nextTimer, p.actionDuration - 0.08f)
                }
                if (nextTimer >= p.actionDuration) {
                    nextAction = PlayerAction.IDLE
                    nextTimer = 0f
                    nextCrouchHeld = false
                }
            }

            PlayerAction.DODGE_LEFT, PlayerAction.DODGE_RIGHT, PlayerAction.DODGE_UP, PlayerAction.DODGE_DOWN -> {
                if (nextTimer >= p.actionDuration) {
                    nextAction = PlayerAction.IDLE
                    nextTimer = 0f
                    nextVx = 0f
                    if (inCloud) nextVy = 0f
                }
            }

            PlayerAction.HURT, PlayerAction.KNOCKDOWN_STUN -> {
                if (nextTimer >= p.actionDuration) {
                    nextAction = PlayerAction.IDLE
                    nextTimer = 0f
                    nextCrouchHeld = false
                }
            }

            else -> Unit
        }

        state = state.copy(
            player = p.copy(
                x = nextX,
                y = nextY,
                vx = nextVx,
                vy = nextVy,
                action = nextAction,
                actionTimer = nextTimer,
                crouchHeld = nextCrouchHeld,
                parryWindowTimer = nextParryWindow,
                parryCooldownTimer = nextParryCooldown,
                iFramesTimer = nextIFrames,
                hurtFlashTimer = nextHurtFlash,
                healFlashTimer = nextHealFlash,
                attackHitDealt = attackHitDealt,
                queuedAttack = queuedAttack
            )
        )
    }

    private fun addPlayerSwordTrail(px: Float, py: Float, facing: Float, action: PlayerAction, progress: Float) {
        val swingNorm = heroSwingNorm(progress)
        val curved = state.attackSpeedPreset.applyCurve(swingNorm)
        val (tipX, tipY, baseX, baseY, color) = when (action) {
            // ATTACK_1: Sleek low-hip Iaijutsu diagonal flash draw sweeping forward-upward
            PlayerAction.ATTACK_1 -> {
                val pivotX = px + facing * 14f
                val pivotY = py + 102f
                val angle = 2.05f - curved * 2.55f
                val tx = pivotX + facing * (cos(angle) * 124f + 18f)
                val ty = pivotY - sin(angle) * 94f + 14f
                val bx = pivotX + facing * (cos(angle) * 48f + 10f)
                val by = pivotY - sin(angle) * 40f + 10f
                TrailSample(tx, ty, bx, by, Color(0xFFFFF4D6))
            }
            // ATTACK_2: Rising spinning reverse crescent slashing from low knee to high sky
            PlayerAction.ATTACK_2 -> {
                val pivotX = px + facing * 26f
                val pivotY = py + 114f
                val angle = 1.65f - curved * 3.10f
                val tx = pivotX + facing * cos(angle) * 122f
                val ty = pivotY - sin(angle) * 122f
                val bx = pivotX + facing * cos(angle) * 46f
                val by = pivotY - sin(angle) * 46f
                TrailSample(tx, ty, bx, by, SunsetGold)
            }
            // ATTACK_3: Leaping two-handed finisher with clean sweeping steel-gold arc (no fire effect)
            PlayerAction.ATTACK_3 -> {
                val hopBoost = sin(swingNorm * PI).toFloat() * 24f
                val pivotX = px + facing * 30f
                val pivotY = py + 124f + hopBoost
                val angle = -2.15f + curved * 3.55f
                val tx = pivotX + facing * cos(angle) * 136f
                val ty = pivotY - sin(angle) * 132f
                val bx = pivotX + facing * cos(angle) * 50f
                val by = pivotY - sin(angle) * 48f
                TrailSample(tx, ty, bx, by, Color(0xFFFFF4D6))
            }
            // AIR_SLASH: Tight aerial spinning crescent wheel
            else -> {
                val pivotX = px + facing * 22f
                val pivotY = py + 116f
                val angle = -1.75f + curved * 3.25f
                val tx = pivotX + facing * cos(angle) * 136f
                val ty = pivotY - sin(angle) * 136f
                val bx = pivotX + facing * cos(angle) * 48f
                val by = pivotY - sin(angle) * 48f
                TrailSample(tx, ty, bx, by, SunsetPaleGold)
            }
        }
        val point = SlashTrailPoint(tipX, tipY, baseX, baseY, 0.19f, 0.19f, color)
        state = state.copy(playerTrail = (state.playerTrail + point).takeLast(22))
    }

    private data class TrailSample(
        val tipX: Float,
        val tipY: Float,
        val baseX: Float,
        val baseY: Float,
        val color: Color
    )

    // ------------------------------------------------------------------------
    // BOSS 1 AI & ATTACK EXECUTION (Higher Frequency + Magnetic Spacing + 99-Hit Frenzy)
    // ------------------------------------------------------------------------

    private fun magnetBossToIdealDistance(bossX: Float, playerX: Float, dt: Float, rate: Float = 7.5f): Float {
        val dirToPlayer = if (playerX >= bossX) 1f else -1f
        val idealBossX = (playerX - dirToPlayer * IDEAL_DUEL_DISTANCE).coerceIn(-ARENA_HALF_WIDTH, ARENA_HALF_WIDTH)
        val step = (idealBossX - bossX) * (dt * rate).coerceIn(0f, 1f)
        return (bossX + step).coerceIn(-ARENA_HALF_WIDTH, ARENA_HALF_WIDTH)
    }

    private fun updateBoss(dt: Float) {
        if (state.boss.parryRecoilTimer > 0f) {
            state = state.copy(
                boss = state.boss.copy(
                    parryRecoilTimer = max(0f, state.boss.parryRecoilTimer - dt)
                )
            )
        }
        val b = state.boss
        val p = state.player
        if (b.action == BossAction.DEFEATED) return

        val nextHurtFlash = max(0f, b.hurtFlashTimer - dt)
        if (state.bossType == BossType.MIND_READER) {
            updateMindReaderBoss(dt, nextHurtFlash)
            return
        }
        val dirToPlayer = if (p.x >= b.x) 1f else -1f
        val dist = abs(p.x - b.x)

        // Boss 2 Phase 1 rapid shinobi cross-behind dash to the player's back (NEVER slides the player!)
        if (b.slideDashTimer > 0f && b.action != BossAction.PHASE_TRANSITION && b.action != BossAction.STAGGERED) {
            val nextSlide = max(0f, b.slideDashTimer - dt)
            val dur = b.slideDashDuration.coerceAtLeast(0.01f)
            val u = (1f - nextSlide / dur).coerceIn(0f, 1f)
            val eased = 1f - (1f - u) * (1f - u)
            val curX = if (nextSlide <= 0f) b.slideTargetX else b.slideStartX + (b.slideTargetX - b.slideStartX) * eased
            val curY = if (nextSlide <= 0f) 0f else sin(u * PI.toFloat()) * 26f
            val slideDir = if (b.slideTargetX >= b.slideStartX) 1f else -1f
            val finalFacing = if (nextSlide <= 0f) (if (p.x >= curX) 1f else -1f) else slideDir
            if (nextSlide <= 0f) {
                spawnDustBurst(curX, 6f, 6)
            }
            state = state.copy(
                boss = b.copy(
                    x = curX,
                    y = curY,
                    facing = finalFacing,
                    slideDashTimer = nextSlide,
                    hurtFlashTimer = nextHurtFlash
                )
            )
            return
        }

        when (b.action) {
            BossAction.PHASE_TRANSITION -> {
                val prevTimer = b.actionTimer
                val timer = prevTimer + dt
                val dur = b.actionDuration.coerceAtLeast(0.01f)
                val prevT = (prevTimer / dur).coerceIn(0f, 1f)
                val t = (timer / dur).coerceIn(0f, 1f)

                if (state.bossType == BossType.WHITE_KUNOICHI && b.phase == 2) {
                    val clone = state.twinClone
                    val splitOriginX = clone?.splitOriginX ?: b.x
                    val realSide = if (splitOriginX >= p.x) 1f else -1f
                    val realTargetX = (p.x + realSide * IDEAL_DUEL_DISTANCE).coerceIn(-ARENA_HALF_WIDTH, ARENA_HALF_WIDTH)
                    val cloneTargetX = (p.x - realSide * IDEAL_DUEL_DISTANCE).coerceIn(-ARENA_HALF_WIDTH, ARENA_HALF_WIDTH)

                    // Trigger explosive twin-shadow split burst right as hand-seal finishes (t = 0.34)
                    if (prevT < 0.34f && t >= 0.34f) {
                        emitSound(CombatSoundEvent.ClonePoof)
                        emitSound(CombatSoundEvent.SlowMoTrigger)
                        spawnHitSparks(splitOriginX, 118f, Color.White, 36)
                        spawnHitSparks(splitOriginX, 108f, SunsetCrimson, 28)
                        spawnDustBurst(splitOriginX, 8f, 24)
                        state = state.copy(camera = state.camera.copy(shakeIntensity = max(state.camera.shakeIntensity, 18f)))
                    }
                    // Synchronized mirrored blade lock-on glint burst as both land (t = 0.78)
                    if (prevT < 0.78f && t >= 0.78f) {
                        emitSound(CombatSoundEvent.ParryClang(2))
                        spawnHitSparks(realTargetX, 126f, Color.White, 16)
                        spawnHitSparks(cloneTargetX, 126f, SunsetCrimson, 16)
                        spawnDustBurst(realTargetX, 4f, 10)
                        spawnDustBurst(cloneTargetX, 4f, 10)
                    }

                    val nextBossX: Float
                    val nextBossY: Float
                    val nextCloneX: Float
                    val nextCloneY: Float
                    val glintAlpha: Float
                    when {
                        t < 0.34f -> {
                            // Stage 1: Mystic shinobi Kuji-in hand-seal gathering white-crimson shadow energy
                            nextBossX = splitOriginX
                            nextBossY = 0f
                            nextCloneX = splitOriginX
                            nextCloneY = 0f
                            glintAlpha = 0f
                            if (rng.nextFloat() < 0.45f) {
                                spawnHitSparks(
                                    splitOriginX + (rng.nextFloat() - 0.5f) * 90f,
                                    40f + rng.nextFloat() * 120f,
                                    if (rng.nextFloat() < 0.5f) Color.White else SunsetCrimson,
                                    1
                                )
                            }
                        }
                        t < 0.78f -> {
                            // Stage 2: Twin bodies tear apart in opposite curved shinobi dash arcs flanking Left & Right!
                            val splitP = ((t - 0.34f) / 0.44f).coerceIn(0f, 1f)
                            val ease = 1f - (1f - splitP) * (1f - splitP) * (1f - splitP)
                            nextBossX = splitOriginX + (realTargetX - splitOriginX) * ease
                            nextBossY = sin(splitP * PI.toFloat()) * 42f
                            nextCloneX = splitOriginX + (cloneTargetX - splitOriginX) * ease
                            nextCloneY = sin(splitP * PI.toFloat()) * 78f
                            glintAlpha = 0f
                            if (rng.nextFloat() < 0.55f) {
                                spawnHitSparks(nextCloneX, nextCloneY + 84f, SunsetCrimson, 1)
                                spawnHitSparks(nextBossX, nextBossY + 84f, Color.White, 1)
                            }
                        }
                        else -> {
                            // Stage 3: Mirrored flanking landing & synchronized crimson-white blade flourish!
                            val lockP = ((t - 0.78f) / 0.22f).coerceIn(0f, 1f)
                            nextBossX = realTargetX
                            nextBossY = 0f
                            nextCloneX = cloneTargetX
                            nextCloneY = 0f
                            glintAlpha = (1f - lockP * 0.65f).coerceIn(0f, 1f)
                        }
                    }

                    val nextBossFacing = if (p.x >= nextBossX) 1f else -1f
                    val nextCloneFacing = if (p.x >= nextCloneX) 1f else -1f

                    if (timer >= dur) {
                        state = state.copy(
                            boss = b.copy(
                                x = realTargetX,
                                y = 0f,
                                facing = if (p.x >= realTargetX) 1f else -1f,
                                action = BossAction.IDLE,
                                actionTimer = 0f,
                                attackCooldown = 0.28f,
                                telegraphGlintAlpha = 0f,
                                hurtFlashTimer = nextHurtFlash
                            ),
                            twinClone = clone?.copy(
                                x = cloneTargetX,
                                y = 0f,
                                facing = if (p.x >= cloneTargetX) 1f else -1f,
                                attacking = false,
                                pendingStartDelay = 0f,
                                telegraphGlintAlpha = 0f
                            )
                        )
                    } else {
                        state = state.copy(
                            boss = b.copy(
                                x = nextBossX,
                                y = nextBossY,
                                facing = nextBossFacing,
                                actionTimer = timer,
                                telegraphGlintAlpha = glintAlpha,
                                hurtFlashTimer = nextHurtFlash
                            ),
                            twinClone = clone?.copy(
                                x = nextCloneX,
                                y = nextCloneY,
                                facing = nextCloneFacing,
                                attacking = false,
                                pendingStartDelay = 0f,
                                telegraphGlintAlpha = glintAlpha
                            )
                        )
                    }
                } else if (state.bossType == BossType.COSMIC_ENTITY) {
                    // Dramatic slow-motion Cosmic phase transition (runs on realDt, smooth ramp back to 1.0x!)
                    val nextTimeScale = when {
                        t < 0.72f -> 0.24f
                        else -> 0.24f + 0.76f * ((t - 0.72f) / 0.28f).coerceIn(0f, 1f)
                    }
                    val nextSlowMoAlpha = when {
                        t < 0.72f -> 0.48f * (1f - t * 0.20f)
                        else -> 0.38f * (1f - ((t - 0.72f) / 0.28f).coerceIn(0f, 1f))
                    }
                    if (rng.nextFloat() < 0.45f) {
                        spawnHitSparks(
                            b.x + (rng.nextFloat() - 0.5f) * 120f,
                            40f + rng.nextFloat() * 150f,
                            if (rng.nextBoolean()) Color(0xFF8BEFFF) else ArcaneViolet,
                            1
                        )
                    }
                    if (timer >= dur) {
                        state = state.copy(
                            timeScale = 1f,
                            slowMoOverlayAlpha = 0f,
                            boss = b.copy(
                                action = BossAction.IDLE,
                                actionTimer = 0f,
                                attackCooldown = 0.20f,
                                hurtFlashTimer = nextHurtFlash
                            )
                        )
                    } else {
                        state = state.copy(
                            timeScale = nextTimeScale,
                            slowMoOverlayAlpha = nextSlowMoAlpha,
                            boss = b.copy(actionTimer = timer, hurtFlashTimer = nextHurtFlash)
                        )
                    }
                } else {
                    if (timer >= dur) {
                        state = state.copy(
                            boss = b.copy(
                                action = BossAction.IDLE,
                                actionTimer = 0f,
                                attackCooldown = 0.08f,
                                hurtFlashTimer = nextHurtFlash
                            )
                        )
                    } else {
                        state = state.copy(
                            boss = b.copy(actionTimer = timer, hurtFlashTimer = nextHurtFlash)
                        )
                    }
                }
            }

            BossAction.STAGGERED -> {
                val timer = b.actionTimer + dt
                if (timer >= b.actionDuration) {
                    val restoreAngel = if (state.bossType == BossType.CELESTIAL_ANGEL) {
                        when {
                            b.phase == 2 -> state.angel.copy(invisible = true, opacity = 0f, shimmerTimer = 0f)
                            state.angel.cloudArenaActive -> state.angel.copy(invisible = false, opacity = 1f, shimmerTimer = 0f)
                            else -> state.angel.copy(invisible = false, opacity = 1f, shimmerTimer = 0f)
                        }
                    } else {
                        state.angel
                    }
                    state = state.copy(
                        boss = b.copy(
                            action = BossAction.IDLE,
                            actionTimer = 0f,
                            attackCooldown = 0.14f,
                            hurtFlashTimer = nextHurtFlash
                        ),
                        angel = restoreAngel
                    )
                } else {
                    state = state.copy(
                        boss = b.copy(actionTimer = timer, hurtFlashTimer = nextHurtFlash)
                    )
                }
            }

            BossAction.IDLE, BossAction.APPROACH -> {
                // Boss 1 Phase 3 truly low-HP climax: 99-hit Frenzy!
                if (state.bossType == BossType.CRIMSON_RONIN) {
                    val phase3Ratio = bossDef.phase3HpThresholdRatio ?: FRENZY_99_HP_THRESHOLD_RATIO
                    val frenzyHpCap = (b.maxHp * phase3Ratio).toInt()
                    if (b.phase >= 2 && !b.frenzy99Triggered && b.hp <= frenzyHpCap && b.hp > 0) {
                        startFrenzy99()
                        return
                    }
                } else if (state.bossType == BossType.WHITE_KUNOICHI) {
                    val phase3Ratio = bossDef.phase3HpThresholdRatio ?: 0.18f
                    val phase3Cap = (b.maxHp * phase3Ratio).toInt()
                    if (b.phase >= 2 && !b.cloneStormTriggered && b.hp <= phase3Cap && b.hp > 0) {
                        startCloneStorm100()
                        return
                    }
                } else if (state.bossType == BossType.CELESTIAL_ANGEL) {
                    val phase3Ratio = bossDef.phase3HpThresholdRatio ?: (1f / 3f)
                    val phase3Cap = (b.maxHp * phase3Ratio).toInt()
                    if (b.phase >= 2 && !state.angel.phase3Triggered && b.hp <= phase3Cap && b.hp > 0) {
                        startAngelCloudAscent()
                        return
                    }
                } else if (state.bossType == BossType.COSMIC_ENTITY) {
                    val p3Cap = (b.maxHp * (bossDef.phase3HpThresholdRatio ?: 0.60f)).toInt()
                    val p4Cap = (b.maxHp * (bossDef.phase4HpThresholdRatio ?: 0.40f)).toInt()
                    val p5Cap = (b.maxHp * (bossDef.phase5HpThresholdRatio ?: 0.20f)).toInt()
                    if (b.phase >= 2 && !state.cosmic.phase3Triggered && b.hp <= p3Cap && b.hp > 0) {
                        startCosmicGiantGrow()
                        return
                    }
                    if (b.phase >= 3 && !state.cosmic.giantSwordFinaleTriggered && !state.cosmic.phase4Triggered && b.hp <= p4Cap && b.hp > 0) {
                        startCosmicGiantSwordFinale()
                        return
                    }
                    if (b.phase >= 3 && state.cosmic.giantSwordFinaleTriggered && !state.cosmic.phase4Triggered && b.hp <= p4Cap && b.hp > 0) {
                        startCosmicStarfallPhase()
                        return
                    }
                    if (b.phase >= 4 && !state.cosmic.phase5Triggered && b.hp <= p5Cap && b.hp > 0) {
                        startCosmicRiftPhase5()
                        return
                    }
                }

                val nextCooldown = max(0f, b.attackCooldown - dt)

                // Boss 4 Phase 3 Cloud Arena: airborne hover & alternating Aimed Flight Swoop <-> Invisible Air Sword Combo (NO slow-mo!)
                if (state.bossType == BossType.CELESTIAL_ANGEL && state.angel.cloudArenaActive) {
                    val hoverY = b.y + (p.y - b.y) * (dt * 3.8f).coerceIn(0f, 1f)
                    val hoverX = if (dist > 280f) {
                        b.x + dirToPlayer * 280f * dt
                    } else if (dist < IDEAL_DUEL_DISTANCE - 20f) {
                        b.x - dirToPlayer * 160f * dt
                    } else {
                        b.x
                    }
                    state = state.copy(
                        boss = b.copy(
                            x = hoverX.coerceIn(-CLOUD_ARENA_HALF_WIDTH + 40f, CLOUD_ARENA_HALF_WIDTH - 40f),
                            y = hoverY.coerceIn(CLOUD_ARENA_MIN_Y, CLOUD_ARENA_MAX_Y),
                            facing = dirToPlayer,
                            action = BossAction.IDLE,
                            actionTimer = b.actionTimer + dt,
                            attackCooldown = nextCooldown,
                            hurtFlashTimer = nextHurtFlash,
                            telegraphGlintAlpha = 0f,
                            dangerWarningAlpha = 0f
                        )
                    )
                    if (nextCooldown <= 0f) {
                        val toggle = state.angel.cloudAttackToggle
                        state = state.copy(angel = state.angel.copy(cloudAttackToggle = toggle + 1))
                        if (toggle % 4 != 3) {
                            // Frequent sky cardinal flight swoops (75% of cloud attacks: 3 flight swoops per 1 sword combo!)
                            startAngelFlightSwoop()
                        } else {
                            // Invisible aerial 6-7 hit sword combo WITHOUT slow-mo! Randomly Left or Right of Hero!
                            val swordPatterns = CelestialAngelBoss.patterns.filter { it.category == AttackCategory.PARRYABLE_SWORD }
                            val chosen = swordPatterns[rng.nextInt(swordPatterns.size)]
                            val side = if (rng.nextBoolean()) 1f else -1f
                            val spawnX = (p.x + side * IDEAL_DUEL_DISTANCE)
                                .coerceIn(-CLOUD_ARENA_HALF_WIDTH + 30f, CLOUD_ARENA_HALF_WIDTH - 30f)
                            val finalX = if (abs(spawnX - p.x) < 110f) {
                                (p.x - side * IDEAL_DUEL_DISTANCE).coerceIn(-CLOUD_ARENA_HALF_WIDTH + 30f, CLOUD_ARENA_HALF_WIDTH - 30f)
                            } else {
                                spawnX
                            }
                            state = state.copy(
                                boss = state.boss.copy(
                                    x = finalX,
                                    y = p.y.coerceIn(CLOUD_ARENA_MIN_Y, CLOUD_ARENA_MAX_Y),
                                    facing = if (p.x >= finalX) 1f else -1f
                                ),
                                angel = state.angel.copy(
                                    invisible = true,
                                    opacity = 0f,
                                    swordCuePlayedForHitIndex = -1
                                )
                            )
                            startBossPattern(chosen)
                        }
                    }
                    return
                }

                val baseWalkSpeed = when {
                    state.bossType == BossType.WHITE_KUNOICHI && b.phase >= 2 -> 445f
                    state.bossType == BossType.WHITE_KUNOICHI -> 390f
                    state.bossType == BossType.CELESTIAL_ANGEL -> 355f
                    b.phase >= 2 -> 390f
                    else -> 325f
                }
                val walkSpeed = if (state.hardMode) baseWalkSpeed * 1.22f else baseWalkSpeed
                var nextX = b.x
                var nextAction = BossAction.IDLE

                if (dist > MELEE_ENGAGE_DISTANCE) {
                    nextX += dirToPlayer * walkSpeed * dt
                    nextAction = BossAction.APPROACH
                } else if (dist < IDEAL_DUEL_DISTANCE - 26f) {
                    // Gently keep comfortable blade spacing so silhouettes never crowd inside each other
                    nextX -= dirToPlayer * 160f * dt
                }

                state = state.copy(
                    boss = b.copy(
                        x = nextX,
                        facing = dirToPlayer,
                        action = nextAction,
                        actionTimer = b.actionTimer + dt,
                        attackCooldown = nextCooldown,
                        hurtFlashTimer = nextHurtFlash,
                        telegraphGlintAlpha = 0f,
                        dangerWarningAlpha = 0f
                    )
                )

                if (nextCooldown <= 0f) {
                    // Boss 2 Phase 2 anti-overlap guard: wait until Twin Clone finishes its trailing 8th-note strike!
                    if (state.bossType == BossType.WHITE_KUNOICHI && state.twinClone?.attacking == true) {
                        state = state.copy(
                            boss = state.boss.copy(attackCooldown = 0.04f)
                        )
                    } else {
                        val chosen = selectNextBossPattern(dist, b.phase, b.lastSpecialId)
                        if (chosen.category == AttackCategory.PARRYABLE_SWORD && dist > MELEE_ENGAGE_DISTANCE + 70f) {
                            state = state.copy(
                                boss = state.boss.copy(attackCooldown = 0.05f)
                            )
                        } else {
                            startBossPattern(chosen)
                        }
                    }
                }
            }

            BossAction.SWORD_COMBO -> updateBossSwordCombo(dt, nextHurtFlash)
            BossAction.FRENZY_99 -> updateBossFrenzy99(dt, nextHurtFlash)
            BossAction.CLONE_STORM_100 -> updateBossCloneStorm100(dt, nextHurtFlash)
            BossAction.UNBLOCKABLE_THRUST -> updateBossUnblockable(dt, nextHurtFlash)
            BossAction.SKY_LEAP_SLAM -> updateBossSkyLeap(dt, nextHurtFlash)
            BossAction.ARCANE_BEAM -> updateBossArcaneBeam(dt, nextHurtFlash)
            BossAction.ANGEL_FLIGHT_SWOOP -> updateBossAngelFlightSwoop(dt, nextHurtFlash)
            BossAction.ANGEL_VANISH_SLOWMO -> updateBossAngelVanishSlowMo(dt, nextHurtFlash)
            BossAction.ANGEL_CLOUD_ASCENT -> updateBossAngelCloudAscent(dt, nextHurtFlash)
            BossAction.ANGEL_CLOUD_FALL -> updateBossAngelCloudFall(dt, nextHurtFlash)
            BossAction.COSMIC_GIANT_GROW -> updateBossCosmicGiantGrow(dt, nextHurtFlash)
            BossAction.COSMIC_GIANT_STOMP -> updateBossCosmicGiantStomp(dt, nextHurtFlash)
            BossAction.COSMIC_GIANT_HAND_SLAM -> updateBossCosmicGiantHandSlam(dt, nextHurtFlash)
            BossAction.COSMIC_GIANT_BREATHER -> updateBossCosmicGiantBreather(dt, nextHurtFlash)
            BossAction.COSMIC_GIANT_SWORD_FINALE -> updateBossCosmicGiantSwordFinale(dt, nextHurtFlash)
            BossAction.COSMIC_STARFALL_HELL -> updateBossCosmicStarfall(dt, nextHurtFlash)
            BossAction.COSMIC_RIFT_GAUNTLET -> updateBossCosmicRiftGauntlet(dt, nextHurtFlash)
            BossAction.RETREAT -> {
                val timer = b.actionTimer + dt
                state = state.copy(
                    boss = b.copy(
                        x = b.x - dirToPlayer * 260f * dt,
                        facing = dirToPlayer,
                        actionTimer = timer,
                        hurtFlashTimer = nextHurtFlash
                    )
                )
                if (timer >= b.actionDuration) {
                    state = state.copy(boss = state.boss.copy(action = BossAction.IDLE, actionTimer = 0f))
                }
            }

            BossAction.DEFEATED,
            BossAction.MIND_INTRO_THINK,
            BossAction.MIND_READ_STANCE,
            BossAction.MIND_BOSS_BLOCK,
            BossAction.MIND_MIRROR_JUMP,
            BossAction.MIND_MIRROR_CROUCH,
            BossAction.MIND_MIRROR_DODGE_LEFT,
            BossAction.MIND_MIRROR_DODGE_RIGHT,
            BossAction.MIND_KNOCKDOWN_STUN,
            BossAction.MIND_REPLAY_INTRO,
            BossAction.MIND_REPLAY_EXECUTE,
            BossAction.MIND_CONTROL_INTRO -> Unit
        }
    }

    // ------------------------------------------------------------------------
    // BOSS 3: ZİHİN OKUYAN (MIND READER) — INPUT READING, ACCUMULATING MS LAG,
    // EXACT MIRROR PLAYBACK & FINAL PHASE MIND CONTROL (RANDOMIZED CONTROLS)
    // ------------------------------------------------------------------------

    private fun isMindReaderReactiveState(action: BossAction): Boolean = when (action) {
        BossAction.MIND_READ_STANCE,
        BossAction.MIND_BOSS_BLOCK,
        BossAction.MIND_MIRROR_JUMP,
        BossAction.MIND_MIRROR_CROUCH,
        BossAction.MIND_MIRROR_DODGE_LEFT,
        BossAction.MIND_MIRROR_DODGE_RIGHT -> true
        else -> false
    }

    private fun mindAttackLagTarget(): Float =
        if (state.hardMode) MIND_ATTACK_LAG_TARGET_SEC * 1.24f else MIND_ATTACK_LAG_TARGET_SEC

    private fun mindMovementLagTarget(): Float =
        if (state.hardMode) MIND_MOVEMENT_LAG_TARGET_SEC * 1.24f else MIND_MOVEMENT_LAG_TARGET_SEC

    private fun computeMindEffectiveLag(attackLag: Float, movementLag: Float): Float {
        return if (attackLag >= mindAttackLagTarget() && movementLag >= mindMovementLagTarget()) {
            (attackLag + movementLag).coerceAtMost(MIND_LAG_MAX_SEC)
        } else {
            // Neither sword spam alone nor movement spam alone can crack Mind Reader's block — BOTH must fill!
            (min(attackLag, movementLag) * 0.40f).coerceAtMost(0.052f)
        }
    }

    private fun notifyMindReaderOfPlayerMove(move: MindMoveKind) {
        if (state.bossType != BossType.MIND_READER || state.screenMode != ScreenMode.PLAYING) return
        val b = state.boss
        if (!isMindReaderReactiveState(b.action)) return

        val m = state.mindReader
        val dtSinceLast = (state.worldTime - m.lastPlayerInputWorldTime).coerceAtLeast(0f)

        // Record EVERY player move (jumps, crouches, dodges, attacks in exact order!) for Mirror Playback!
        val recorded = (m.recordedMoves + MindRecordedMove(move, dtSinceLast.coerceIn(0.06f, 0.55f))).takeLast(12)

        // Separate MS accumulation for SWORD ATTACKS vs NON-ATTACK MOVEMENTS (jump/crouch/dodge left-right).
        // BOTH buckets must reach 100% before Mind Reader's input-read lag opens a breakthrough window!
        val rapidFactor = if (dtSinceLast < 0.95f) 1.0f else 0.75f
        val nextAttackLag = if (move.isAttack) {
            (m.attackLagSec + MIND_LAG_PER_ATTACK_SEC * rapidFactor).coerceAtMost(mindAttackLagTarget())
        } else {
            m.attackLagSec
        }
        val nextMovementLag = if (!move.isAttack) {
            (m.movementLagSec + MIND_LAG_PER_MIXUP_SEC * rapidFactor).coerceAtMost(mindMovementLagTarget())
        } else {
            m.movementLagSec
        }
        val nextLag = computeMindEffectiveLag(nextAttackLag, nextMovementLag)
        val nextHasMixup = nextMovementLag > 0f

        var nextPendingBlock = m.pendingBlockTimer
        var nextPendingMirror = m.pendingMirrorMove
        var nextPendingMirrorTimer = m.pendingMirrorTimer

        var nextBoss = b
        if (move.isAttack) {
            // Schedule Mind Reader's block reaction after effective ms lag + guard prep
            nextPendingBlock = nextLag + MIND_BLOCK_PREP_SEC
            if (nextPendingBlock > 0.085f && b.action == BossAction.MIND_BOSS_BLOCK && b.actionTimer > 0.05f) {
                nextBoss = b.copy(action = BossAction.MIND_READ_STANCE, actionTimer = 0f)
            }
        } else if (move == MindMoveKind.CROUCH && (b.y > 0f || b.action == BossAction.MIND_MIRROR_JUMP)) {
            // Simultaneous fast-fall: when Hero fast-falls from a jump, Mind Reader dives down at the exact same speed & frame!
            nextBoss = b.copy(
                action = BossAction.MIND_MIRROR_CROUCH,
                actionTimer = 0f,
                actionDuration = CROUCH_DURATION_SEC,
                vy = min(b.vy, -720f),
                vx = 0f
            )
            nextPendingMirror = null
            nextPendingMirrorTimer = -1f
        } else {
            // Mirror player's jump / crouch / forward-back dodge immediately (with subtle ms lag scaling)
            nextPendingMirror = move
            nextPendingMirrorTimer = (nextLag * 0.25f).coerceAtMost(0.055f)
        }

        state = state.copy(
            boss = nextBoss,
            mindReader = m.copy(
                readLagSec = nextLag,
                attackLagSec = nextAttackLag,
                movementLagSec = nextMovementLag,
                hasMixupBeforeLag = nextHasMixup,
                recordedMoves = recorded,
                pendingBlockTimer = nextPendingBlock,
                pendingMirrorMove = nextPendingMirror,
                pendingMirrorTimer = nextPendingMirrorTimer,
                lastPlayerInputWorldTime = state.worldTime
            )
        )
    }

    private fun startMindKnockdownStun(knockbackDir: Float) {
        val b = state.boss
        val m = state.mindReader
        spawnDustBurst(b.x, 6f, 16)
        state = state.copy(
            pendingImpacts = emptyList(),
            boss = b.copy(
                action = BossAction.MIND_KNOCKDOWN_STUN,
                actionTimer = 0f,
                actionDuration = MIND_KNOCKDOWN_STUN_SEC,
                vx = knockbackDir * 310f,
                vy = 240f,
                hurtFlashTimer = 0.28f,
                telegraphGlintAlpha = 0f,
                dangerWarningAlpha = 0f
            ),
            mindReader = m.copy(
                hitsTakenSinceReplay = 1,
                pendingBlockTimer = -1f,
                pendingMirrorMove = null,
                pendingMirrorTimer = -1f
            ),
            camera = state.camera.copy(shakeIntensity = max(state.camera.shakeIntensity, 18f))
        )
    }

    private fun startMindReplayIntro() {
        val b = state.boss
        val p = state.player
        val m = state.mindReader
        val dir = if (p.x >= b.x) 1f else -1f

        val recorded = m.recordedMoves
        val hasAttack = recorded.any { it.kind.isAttack }
        val baseQueue = if (recorded.isNotEmpty() && hasAttack) {
            recorded
        } else {
            recorded + listOf(
                MindRecordedMove(MindMoveKind.ATTACK_1, 0.16f),
                MindRecordedMove(MindMoveKind.ATTACK_2, 0.18f)
            )
        }
        // Hard Mode: Yomi chains 2 extra mirrored strikes onto his replay sequence (longer attack, SAME damage!)
        val queue = if (state.hardMode) {
            baseQueue + listOf(
                MindRecordedMove(MindMoveKind.ATTACK_2, 0.14f),
                MindRecordedMove(MindMoveKind.ATTACK_3, 0.16f)
            )
        } else {
            baseQueue
        }

        emitSound(CombatSoundEvent.Phase2Roar)
        spawnHitSparks(b.x, 148f, ArcaneViolet, 26)
        spawnCallout(GameStrings.calloutAttackCopied(language), b.x, 224f, ArcaneViolet, 1.38f)

        state = state.copy(
            pendingImpacts = emptyList(),
            phase2BannerTimer = 1.15f,
            phaseBannerTitle = GameStrings.calloutAttackCopied(language),
            phaseBannerSubtitle = GameStrings.bannerAttackCopiedSub(language),
            boss = b.copy(
                facing = dir,
                action = BossAction.MIND_REPLAY_INTRO,
                actionTimer = 0f,
                actionDuration = MIND_REPLAY_INTRO_SEC,
                vx = 0f,
                vy = 0f,
                y = 0f,
                telegraphGlintAlpha = 0f,
                dangerWarningAlpha = 0f
            ),
            mindReader = m.copy(
                replayQueue = queue,
                replayIndex = 0,
                replayStepTimer = 0f,
                replayStepDuration = 0.28f,
                replayCurrentMove = null,
                replayHitEvaluated = false,
                pendingBlockTimer = -1f,
                pendingMirrorMove = null,
                pendingMirrorTimer = -1f
            ),
            camera = state.camera.copy(shakeIntensity = max(state.camera.shakeIntensity, 14f))
        )
    }

    private fun startMindControlIntro() {
        val b = state.boss
        val p = state.player
        val m = state.mindReader
        val dir = if (p.x >= b.x) 1f else -1f

        emitSound(CombatSoundEvent.BeamCharge)
        emitSound(CombatSoundEvent.Phase2Roar)
        spawnHitSparks(p.x, 148f, ArcaneViolet, 32)

        state = state.copy(
            pendingImpacts = emptyList(),
            player = p.copy(
                action = PlayerAction.MIND_CONTROLLED,
                actionTimer = 0f,
                actionDuration = MIND_CONTROL_INTRO_SEC,
                vx = 0f,
                vy = 0f,
                y = 0f,
                parryWindowTimer = 0f,
                queuedAttack = false,
                facing = -dir
            ),
            boss = b.copy(
                phase = 2,
                facing = dir,
                action = BossAction.MIND_CONTROL_INTRO,
                actionTimer = 0f,
                actionDuration = MIND_CONTROL_INTRO_SEC,
                vx = 0f,
                vy = 0f,
                y = 0f,
                telegraphGlintAlpha = 0f,
                dangerWarningAlpha = 0f
            ),
            mindReader = m.copy(
                mindControlTriggered = true,
                mindControlActive = false,
                mindControlStage = 1,
                pendingBlockTimer = -1f,
                pendingMirrorMove = null,
                pendingMirrorTimer = -1f,
                hitsTakenSinceReplay = 0,
                hitsRequiredForReplay = 1,
                recordedMoves = emptyList()
            ),
            phase2BannerTimer = 2.6f,
            phaseBannerTitle = GameStrings.mindControlBadge(language),
            phaseBannerSubtitle = GameStrings.bannerMindControlSubIntro(language),
            camera = state.camera.copy(shakeIntensity = 20f)
        )
    }

    /** Generates a fresh random derangement so EVERY single one of the 6 controls moves to a different gesture! */
    internal fun generateRandomControlMapping(): Map<ControlInput, ControlAction> {
        val inputs = ControlInput.entries
        val defaultActions = inputs.map { defaultControlMapping()[it]!! }
        val shuffled = defaultActions.toMutableList()
        var attempts = 0
        do {
            shuffled.shuffle(rng)
            attempts++
        } while (attempts < 40 && inputs.indices.any { shuffled[it] == defaultActions[it] })
        // Fallback cyclic shift if RNG somehow collided 40 times
        if (inputs.indices.any { shuffled[it] == defaultActions[it] }) {
            for (i in inputs.indices) {
                shuffled[i] = defaultActions[(i + 1) % inputs.size]
            }
        }
        return inputs.indices.associate { idx -> inputs[idx] to shuffled[idx] }
    }

    /** Exact same attack & movement speeds as the Hero (2.50x Keskin Ivme)! */
    private fun mindReplayStepDuration(kind: MindMoveKind): Float = when (kind) {
        MindMoveKind.ATTACK_1 -> (heroAttackBaseDuration(PlayerAction.ATTACK_1) / HERO_ATTACK_SPEED).coerceAtLeast(0.14f)
        MindMoveKind.ATTACK_2 -> (heroAttackBaseDuration(PlayerAction.ATTACK_2) / HERO_ATTACK_SPEED).coerceAtLeast(0.14f)
        MindMoveKind.ATTACK_3 -> (heroAttackBaseDuration(PlayerAction.ATTACK_3) / HERO_ATTACK_SPEED).coerceAtLeast(0.14f)
        MindMoveKind.AIR_SLASH -> (heroAttackBaseDuration(PlayerAction.AIR_SLASH) / HERO_ATTACK_SPEED).coerceAtLeast(0.14f)
        MindMoveKind.JUMP -> 0.42f
        MindMoveKind.CROUCH -> 0.32f
        MindMoveKind.DODGE_LEFT, MindMoveKind.DODGE_RIGHT -> DODGE_DURATION_SEC
    }

    private fun mindReplayImpactNorm(kind: MindMoveKind): Float = when (kind) {
        MindMoveKind.ATTACK_3 -> 0.82f
        MindMoveKind.AIR_SLASH -> 0.76f
        else -> HERO_IMPACT_NORM
    }

    private fun computeMindReplaySnapX(bossX: Float, playerX: Float): Float {
        val side = if (bossX >= playerX) 1f else -1f
        val primary = (playerX + side * IDEAL_DUEL_DISTANCE).coerceIn(-ARENA_HALF_WIDTH, ARENA_HALF_WIDTH)
        return if (abs(primary - playerX) < 60f) {
            (playerX - side * IDEAL_DUEL_DISTANCE).coerceIn(-ARENA_HALF_WIDTH, ARENA_HALF_WIDTH)
        } else {
            primary
        }
    }

    private fun launchMindReplayMove(move: MindMoveKind, index: Int) {
        val b = state.boss
        val p = state.player
        val stepDur = mindReplayStepDuration(move)
        var nextX = b.x
        var nextVx = 0f
        var nextVy = b.vy
        when (move) {
            MindMoveKind.JUMP -> {
                nextVy = JUMP_INITIAL_VY
                emitSound(CombatSoundEvent.JumpWhoosh)
                spawnDustBurst(b.x, 4f, 8)
            }
            MindMoveKind.CROUCH -> {
                nextVy = if (b.y > 0f) min(b.vy, -900f) else 0f
                spawnDustBurst(b.x, 2f, 5)
            }
            MindMoveKind.DODGE_LEFT -> {
                nextVx = -DODGE_SPEED
                emitSound(CombatSoundEvent.DodgeWhoosh)
                spawnDustBurst(b.x, 4f, 6)
            }
            MindMoveKind.DODGE_RIGHT -> {
                nextVx = DODGE_SPEED
                emitSound(CombatSoundEvent.DodgeWhoosh)
                spawnDustBurst(b.x, 4f, 6)
            }
            MindMoveKind.ATTACK_1, MindMoveKind.ATTACK_2, MindMoveKind.ATTACK_3, MindMoveKind.AIR_SLASH -> {
                // Instant magnetic shadow-snap right beside the Hero so Left/Right dodging cannot run out of blade range!
                val snappedX = computeMindReplaySnapX(b.x, p.x)
                if (abs(snappedX - b.x) > 48f) {
                    spawnDustBurst(b.x, 6f, 6)
                    spawnHitSparks(snappedX, 112f, ArcaneViolet, 6)
                }
                nextX = snappedX
                nextVx = 0f
            }
        }
        val dir = if (p.x >= nextX) 1f else -1f
        state = state.copy(
            boss = b.copy(
                x = nextX,
                facing = dir,
                vx = nextVx,
                vy = nextVy,
                telegraphGlintAlpha = if (move.isAttack) 0.45f else 0f
            ),
            mindReader = state.mindReader.copy(
                replayIndex = index,
                replayStepTimer = 0f,
                replayStepDuration = stepDur,
                replayCurrentMove = move,
                replayHitEvaluated = false
            )
        )
    }

    private fun updateMindReaderBoss(dt: Float, nextHurtFlash: Float) {
        val b = state.boss
        val p = state.player
        val m = state.mindReader
        val dirToPlayer = if (p.x >= b.x) 1f else -1f

        // Vertical jump physics & horizontal damping for Mind Reader's mirrored & replayed moves
        var nextX = (b.x + b.vx * dt).coerceIn(-ARENA_HALF_WIDTH, ARENA_HALF_WIDTH)
        var nextY = b.y + b.vy * dt
        var nextVx = b.vx
        var nextVy = b.vy
        if (b.y > 0f || nextY > 0f || nextVy != 0f) {
            nextVy -= GRAVITY * dt
            if (nextY <= 0f && nextVy <= 0f) {
                nextY = 0f
                nextVy = 0f
                spawnDustBurst(nextX, 3f, 6)
            }
        }
        if (nextY < 0f) {
            nextY = 0f
            nextVy = 0f
        }
        if (b.action != BossAction.MIND_MIRROR_DODGE_LEFT &&
            b.action != BossAction.MIND_MIRROR_DODGE_RIGHT &&
            !(b.action == BossAction.MIND_REPLAY_EXECUTE &&
                (m.replayCurrentMove == MindMoveKind.DODGE_LEFT || m.replayCurrentMove == MindMoveKind.DODGE_RIGHT))
        ) {
            nextVx *= max(0f, 1f - 9f * dt)
        }

        when (b.action) {
            BossAction.MIND_INTRO_THINK -> {
                val timer = b.actionTimer + dt
                if (timer >= b.actionDuration) {
                    state = state.copy(
                        boss = b.copy(
                            facing = dirToPlayer,
                            action = BossAction.MIND_READ_STANCE,
                            actionTimer = 0f,
                            hurtFlashTimer = nextHurtFlash
                        )
                    )
                } else {
                    state = state.copy(
                        boss = b.copy(
                            facing = dirToPlayer,
                            actionTimer = timer,
                            hurtFlashTimer = nextHurtFlash
                        )
                    )
                }
            }

            BossAction.MIND_READ_STANCE,
            BossAction.MIND_BOSS_BLOCK,
            BossAction.MIND_MIRROR_JUMP,
            BossAction.MIND_MIRROR_CROUCH,
            BossAction.MIND_MIRROR_DODGE_LEFT,
            BossAction.MIND_MIRROR_DODGE_RIGHT -> {
                // Decay BOTH independent sword & movement ms lag buckets gently when player pauses!
                // Exclusive to Mind Reader's final Mind Control phase: charged buckets stay held much longer & decay far slower!
                val idleGap = state.worldTime - m.lastPlayerInputWorldTime
                val holdWindowSec = if (m.mindControlActive) MIND_CONTROL_LAG_HOLD_SEC else MIND_NORMAL_LAG_HOLD_SEC
                val decayRate = if (m.mindControlActive) {
                    MIND_LAG_DECAY_PER_SEC * MIND_CONTROL_LAG_DECAY_MUL
                } else {
                    MIND_LAG_DECAY_PER_SEC
                }
                val decayedAttackLag = if (idleGap > holdWindowSec) {
                    max(0f, m.attackLagSec - decayRate * dt)
                } else {
                    m.attackLagSec
                }
                val decayedMovementLag = if (idleGap > holdWindowSec) {
                    max(0f, m.movementLagSec - decayRate * dt)
                } else {
                    m.movementLagSec
                }
                val decayedLag = computeMindEffectiveLag(decayedAttackLag, decayedMovementLag)
                val stillHasMixup = decayedMovementLag > 0f

                var nextAction = b.action
                var nextTimer = b.actionTimer + dt
                var nextDur = b.actionDuration
                var pendingBlock = m.pendingBlockTimer
                var pendingMirror = m.pendingMirrorMove
                var pendingMirrorT = m.pendingMirrorTimer

                // Return timed mirror/block actions to silent watchful stance
                when (nextAction) {
                    BossAction.MIND_BOSS_BLOCK -> {
                        if (nextTimer >= nextDur) {
                            nextAction = BossAction.MIND_READ_STANCE
                            nextTimer = 0f
                        }
                    }
                    BossAction.MIND_MIRROR_JUMP -> {
                        if (nextY <= 0f && nextTimer > 0.08f) {
                            nextAction = BossAction.MIND_READ_STANCE
                            nextTimer = 0f
                        }
                    }
                    BossAction.MIND_MIRROR_CROUCH -> {
                        if (b.y > 0f && nextY <= 0f) {
                            spawnDustBurst(nextX, 3f, 7)
                        }
                        // Stay crouched alongside the player as long as hold-to-crouch is active!
                        if (p.action == PlayerAction.CROUCH && p.crouchHeld) {
                            nextTimer = min(nextTimer, nextDur - 0.08f)
                        }
                        if (nextTimer >= nextDur) {
                            nextAction = BossAction.MIND_READ_STANCE
                            nextTimer = 0f
                        }
                    }
                    BossAction.MIND_MIRROR_DODGE_LEFT, BossAction.MIND_MIRROR_DODGE_RIGHT -> {
                        if (nextTimer >= nextDur) {
                            nextAction = BossAction.MIND_READ_STANCE
                            nextTimer = 0f
                            nextVx = 0f
                        }
                    }
                    else -> Unit
                }

                // Trigger pending block reaction after accumulated ms delay
                if (pendingBlock >= 0f) {
                    pendingBlock -= dt
                    if (pendingBlock <= 0f) {
                        pendingBlock = -1f
                        nextAction = BossAction.MIND_BOSS_BLOCK
                        nextTimer = 0f
                        nextDur = MIND_BOSS_BLOCK_DUR_SEC
                        nextVx = 0f
                    }
                }

                // Trigger pending mirrored movement (jump / crouch / forward-back slide) — wait briefly if finishing block!
                if (pendingMirror != null && pendingMirrorT >= 0f) {
                    pendingMirrorT -= dt
                    if (pendingMirrorT <= 0f) {
                        if (nextAction == BossAction.MIND_BOSS_BLOCK) {
                            // Hold until block finishes instead of discarding the mirrored movement
                            pendingMirrorT = 0f
                        } else {
                            val moveToMirror = pendingMirror
                            pendingMirror = null
                            pendingMirrorT = -1f
                            when (moveToMirror) {
                                MindMoveKind.JUMP -> {
                                    if (nextY <= 4f) {
                                        nextAction = BossAction.MIND_MIRROR_JUMP
                                        nextTimer = 0f
                                        nextDur = 0.72f
                                        nextVy = JUMP_INITIAL_VY
                                        emitSound(CombatSoundEvent.JumpWhoosh)
                                        spawnDustBurst(nextX, 4f, 6)
                                    }
                                }
                                MindMoveKind.CROUCH -> {
                                    nextAction = BossAction.MIND_MIRROR_CROUCH
                                    nextTimer = 0f
                                    nextDur = CROUCH_DURATION_SEC
                                    nextVx = 0f
                                    if (nextY > 0f) {
                                        nextVy = min(nextVy, -720f)
                                    }
                                    spawnDustBurst(nextX, 2f, 4)
                                }
                                MindMoveKind.DODGE_LEFT -> {
                                    nextAction = BossAction.MIND_MIRROR_DODGE_LEFT
                                    nextTimer = 0f
                                    nextDur = DODGE_DURATION_SEC
                                    nextVx = -DODGE_SPEED
                                    emitSound(CombatSoundEvent.DodgeWhoosh)
                                    spawnDustBurst(nextX, 4f, 5)
                                }
                                MindMoveKind.DODGE_RIGHT -> {
                                    nextAction = BossAction.MIND_MIRROR_DODGE_RIGHT
                                    nextTimer = 0f
                                    nextDur = DODGE_DURATION_SEC
                                    nextVx = DODGE_SPEED
                                    emitSound(CombatSoundEvent.DodgeWhoosh)
                                    spawnDustBurst(nextX, 4f, 5)
                                }
                                else -> Unit
                            }
                        }
                    }
                }

                // In calm watching stance, Mind Reader NEVER initiates attacks — waits silently watching the Hero!
                state = state.copy(
                    boss = b.copy(
                        x = nextX,
                        y = nextY,
                        vx = nextVx,
                        vy = nextVy,
                        facing = dirToPlayer,
                        action = nextAction,
                        actionTimer = nextTimer,
                        actionDuration = nextDur,
                        hurtFlashTimer = nextHurtFlash,
                        telegraphGlintAlpha = 0f,
                        dangerWarningAlpha = 0f
                    ),
                    mindReader = m.copy(
                        readLagSec = decayedLag,
                        attackLagSec = decayedAttackLag,
                        movementLagSec = decayedMovementLag,
                        hasMixupBeforeLag = stillHasMixup,
                        pendingBlockTimer = pendingBlock,
                        pendingMirrorMove = pendingMirror,
                        pendingMirrorTimer = pendingMirrorT
                    )
                )
            }

            BossAction.MIND_KNOCKDOWN_STUN -> {
                val timer = b.actionTimer + dt
                if (b.y > 0f && nextY <= 0f) {
                    spawnDustBurst(nextX, 5f, 14)
                }
                if (timer >= b.actionDuration) {
                    state = state.copy(
                        boss = b.copy(
                            x = nextX,
                            y = 0f,
                            vx = 0f,
                            vy = 0f,
                            facing = dirToPlayer,
                            hurtFlashTimer = nextHurtFlash
                        )
                    )
                    if (state.mindReader.pendingMindControlAfterKnockdown && !state.mindReader.mindControlTriggered) {
                        state = state.copy(
                            mindReader = state.mindReader.copy(pendingMindControlAfterKnockdown = false)
                        )
                        startMindControlIntro()
                    } else {
                        startMindReplayIntro()
                    }
                } else {
                    state = state.copy(
                        boss = b.copy(
                            x = nextX,
                            y = nextY,
                            vx = nextVx,
                            vy = nextVy,
                            actionTimer = timer,
                            hurtFlashTimer = nextHurtFlash,
                            telegraphGlintAlpha = 0f,
                            dangerWarningAlpha = 0f
                        )
                    )
                }
            }

            BossAction.MIND_REPLAY_INTRO -> {
                val timer = b.actionTimer + dt
                if (timer >= b.actionDuration) {
                    state = state.copy(
                        boss = b.copy(
                            facing = dirToPlayer,
                            action = BossAction.MIND_REPLAY_EXECUTE,
                            actionTimer = 0f,
                            hurtFlashTimer = nextHurtFlash
                        )
                    )
                    val firstMove = state.mindReader.replayQueue.firstOrNull()
                    if (firstMove != null) {
                        launchMindReplayMove(firstMove.kind, 0)
                    } else {
                        state = state.copy(
                            boss = state.boss.copy(action = BossAction.MIND_READ_STANCE, actionTimer = 0f)
                        )
                    }
                } else {
                    state = state.copy(
                        boss = b.copy(
                            facing = dirToPlayer,
                            actionTimer = timer,
                            hurtFlashTimer = nextHurtFlash
                        )
                    )
                }
            }

            BossAction.MIND_REPLAY_EXECUTE -> {
                val move = m.replayCurrentMove
                if (move == null) {
                    state = state.copy(
                        boss = b.copy(action = BossAction.MIND_READ_STANCE, actionTimer = 0f, telegraphGlintAlpha = 0f, hurtFlashTimer = nextHurtFlash),
                        mindReader = m.copy(
                            hitsTakenSinceReplay = 0,
                            recordedMoves = emptyList(),
                            replayQueue = emptyList(),
                            readLagSec = 0f,
                            attackLagSec = 0f,
                            movementLagSec = 0f,
                            hasMixupBeforeLag = false
                        )
                    )
                    return
                }

                val stepTimer = m.replayStepTimer + dt
                val stepDur = m.replayStepDuration.coerceAtLeast(0.05f)
                val norm = (stepTimer / stepDur).coerceIn(0f, 1f)
                var evaluated = m.replayHitEvaluated
                var glintAlpha = 0f

                if (move.isAttack) {
                    // Instant magnetic lock right beside the Hero even while dodging Left/Right — blocking is essential (40% dodge chance)!
                    nextX = computeMindReplaySnapX(nextX, p.x)
                    val strikeFacing = if (p.x >= nextX) 1f else -1f
                    val impactNorm = mindReplayImpactNorm(move)
                    glintAlpha = if (norm <= impactNorm) {
                        (0.38f + 0.62f * (norm / impactNorm)).coerceIn(0f, 1f)
                    } else {
                        (1f - (norm - impactNorm) / (1f - impactNorm).coerceAtLeast(0.05f)).coerceIn(0f, 1f)
                    }
                    if (norm in 0.42f..0.92f) {
                        val swingStyle = when (move) {
                            MindMoveKind.ATTACK_1 -> SwordSwingStyle.HORIZONTAL_SWEEP
                            MindMoveKind.ATTACK_2 -> SwordSwingStyle.REVERSE_UP
                            MindMoveKind.ATTACK_3 -> SwordSwingStyle.HEAVY_FINISHER
                            else -> SwordSwingStyle.DIAGONAL_DOWN
                        }
                        val curved = state.attackSpeedPreset.applyCurve(((norm - 0.28f) / 0.64f).coerceIn(0f, 1f))
                        addBossSwordTrail(nextX, nextY, strikeFacing, swingStyle, curved, isPhase2 = true)
                    }
                    if (!evaluated && norm >= impactNorm) {
                        evaluated = true
                        val totalAttacks = m.replayQueue.count { it.kind.isAttack }.coerceAtLeast(1)
                        val attackIdx = m.replayQueue.take(m.replayIndex + 1).count { it.kind.isAttack } - 1
                        val hitSpec = SwordHitSpec(
                            windupSec = 0.34f,
                            activeSec = 0.12f,
                            damage = MIND_REPLAY_SWORD_DAMAGE,
                            style = SwordSwingStyle.DIAGONAL_DOWN,
                            lungeDistance = 30f
                        )
                        evaluateBossSwordImpact(
                            bossX = nextX,
                            bossFacing = strikeFacing,
                            hit = hitSpec,
                            hitIndex = attackIdx.coerceAtLeast(0),
                            totalHits = totalAttacks,
                            dodgeSuccessChance = MIND_REPLAY_DODGE_SUCCESS_CHANCE
                        )
                        if (state.screenMode != ScreenMode.PLAYING) return
                    }
                }

                if (stepTimer >= stepDur) {
                    val nextIdx = m.replayIndex + 1
                    if (nextIdx < m.replayQueue.size) {
                        state = state.copy(
                            boss = state.boss.copy(
                                x = nextX,
                                y = nextY,
                                vx = nextVx,
                                vy = nextVy,
                                facing = dirToPlayer,
                                hurtFlashTimer = nextHurtFlash
                            )
                        )
                        launchMindReplayMove(m.replayQueue[nextIdx].kind, nextIdx)
                    } else {
                        val curMind = state.mindReader
                        if (curMind.mindControlActive && curMind.mindControlHitsCompleted >= 2) {
                            // Final Phase Complete: Hit 1 -> Replay 1 -> Hit 2 -> Replay 2 => 10s Stagger Finale!
                            emitSound(CombatSoundEvent.SlowMoTrigger)
                            spawnHitSparks(nextX, 150f, SunsetGold, 28)
                            spawnCallout(GameStrings.calloutMindBroken(language), nextX, 224f, SunsetGold, 1.38f)
                            state = state.copy(
                                boss = state.boss.copy(
                                    x = nextX,
                                    y = 0f,
                                    vx = 0f,
                                    vy = 0f,
                                    facing = dirToPlayer,
                                    action = BossAction.STAGGERED,
                                    actionTimer = 0f,
                                    actionDuration = BOSS_ULTIMATE_STAGGER_SEC,
                                    telegraphGlintAlpha = 0f,
                                    dangerWarningAlpha = 0f,
                                    hurtFlashTimer = nextHurtFlash
                                ),
                                mindReader = curMind.copy(
                                    mindControlActive = false,
                                    mindControlFinaleStaggerUnlocked = true,
                                    controlMapping = defaultControlMapping(),
                                    hitsTakenSinceReplay = 0,
                                    recordedMoves = emptyList(),
                                    replayQueue = emptyList(),
                                    replayIndex = 0,
                                    replayCurrentMove = null,
                                    replayHitEvaluated = false,
                                    readLagSec = 0f,
                                    attackLagSec = 0f,
                                    movementLagSec = 0f,
                                    hasMixupBeforeLag = false,
                                    pendingBlockTimer = -1f,
                                    pendingMirrorMove = null,
                                    pendingMirrorTimer = -1f
                                ),
                                camera = state.camera.copy(shakeIntensity = max(state.camera.shakeIntensity, 16f))
                            )
                        } else {
                            // Finished replaying player's recorded sequence! Return to watchful reading stance.
                            state = state.copy(
                                boss = state.boss.copy(
                                    x = nextX,
                                    y = nextY,
                                    vx = 0f,
                                    vy = nextVy,
                                    facing = dirToPlayer,
                                    action = BossAction.MIND_READ_STANCE,
                                    actionTimer = 0f,
                                    telegraphGlintAlpha = 0f,
                                    hurtFlashTimer = nextHurtFlash
                                ),
                                mindReader = curMind.copy(
                                    hitsTakenSinceReplay = 0,
                                    recordedMoves = emptyList(),
                                    replayQueue = emptyList(),
                                    replayIndex = 0,
                                    replayCurrentMove = null,
                                    replayHitEvaluated = false,
                                    readLagSec = 0f,
                                    attackLagSec = 0f,
                                    movementLagSec = 0f,
                                    hasMixupBeforeLag = false,
                                    pendingBlockTimer = -1f,
                                    pendingMirrorMove = null,
                                    pendingMirrorTimer = -1f
                                )
                            )
                        }
                    }
                } else {
                    state = state.copy(
                        boss = state.boss.copy(
                            x = nextX,
                            y = nextY,
                            vx = nextVx,
                            vy = nextVy,
                            facing = dirToPlayer,
                            telegraphGlintAlpha = glintAlpha,
                            hurtFlashTimer = nextHurtFlash
                        ),
                        mindReader = state.mindReader.copy(
                            replayStepTimer = stepTimer,
                            replayHitEvaluated = evaluated
                        )
                    )
                }
            }

            BossAction.MIND_CONTROL_INTRO -> {
                val prevTimer = b.actionTimer
                val timer = prevTimer + dt

                // Stage 1 (0..1.45s): Violent trembling -> Stage 2 (1.45s..3.45s): Trembling stops, drops katana & clutches head in agony!
                if (prevTimer < MIND_CONTROL_STAGE2_SEC && timer >= MIND_CONTROL_STAGE2_SEC) {
                    emitSound(CombatSoundEvent.ParryWhiff)
                    emitSound(CombatSoundEvent.PlayerHurt)
                    spawnDustBurst(p.x + p.facing * 26f, 4f, 12)
                    spawnHitSparks(p.x, 142f, ArcaneViolet, 24)
                    state = state.copy(
                        mindReader = state.mindReader.copy(mindControlStage = 2),
                        phase2BannerTimer = 2.4f,
                        phaseBannerTitle = GameStrings.bannerPhase2MindControlTitle(language),
                        phaseBannerSubtitle = GameStrings.bannerPhase2MindControlSub(language),
                        camera = state.camera.copy(shakeIntensity = 18f)
                    )
                }

                if (timer >= b.actionDuration) {
                    // Scramble ALL 6 controls randomly (fresh derangement every time!) and resume final fight!
                    val scrambled = generateRandomControlMapping()
                    emitSound(CombatSoundEvent.SlowMoTrigger)
                    state = state.copy(
                        player = state.player.copy(
                            action = PlayerAction.IDLE,
                            actionTimer = 0f,
                            vx = 0f,
                            vy = 0f,
                            y = 0f
                        ),
                        boss = state.boss.copy(
                            facing = dirToPlayer,
                            action = BossAction.MIND_READ_STANCE,
                            actionTimer = 0f,
                            hurtFlashTimer = nextHurtFlash
                        ),
                        mindReader = state.mindReader.copy(
                            mindControlActive = true,
                            mindControlStage = 3,
                            mindControlHitsCompleted = 0,
                            mindControlFinaleStaggerUnlocked = false,
                            controlMapping = scrambled,
                            scrambleGeneration = state.mindReader.scrambleGeneration + 1,
                            hitsTakenSinceReplay = 0,
                            hitsRequiredForReplay = 1,
                            recordedMoves = emptyList(),
                            readLagSec = 0f,
                            attackLagSec = 0f,
                            movementLagSec = 0f,
                            hasMixupBeforeLag = false
                        )
                    )
                } else {
                    state = state.copy(
                        boss = state.boss.copy(
                            facing = dirToPlayer,
                            actionTimer = timer,
                            hurtFlashTimer = nextHurtFlash
                        ),
                        camera = if (timer < MIND_CONTROL_STAGE2_SEC) {
                            state.camera.copy(shakeIntensity = max(state.camera.shakeIntensity, 4.5f))
                        } else {
                            state.camera
                        }
                    )
                }
            }

            BossAction.STAGGERED -> {
                val timer = b.actionTimer + dt
                if (timer >= b.actionDuration) {
                    state = state.copy(
                        boss = b.copy(
                            x = nextX,
                            y = nextY,
                            vx = 0f,
                            vy = nextVy,
                            facing = dirToPlayer,
                            action = BossAction.MIND_READ_STANCE,
                            actionTimer = 0f,
                            telegraphGlintAlpha = 0f,
                            dangerWarningAlpha = 0f,
                            hurtFlashTimer = nextHurtFlash
                        )
                    )
                } else {
                    state = state.copy(
                        boss = b.copy(
                            x = nextX,
                            y = nextY,
                            vx = nextVx,
                            vy = nextVy,
                            facing = dirToPlayer,
                            actionTimer = timer,
                            telegraphGlintAlpha = 0f,
                            dangerWarningAlpha = 0f,
                            hurtFlashTimer = nextHurtFlash
                        )
                    )
                }
            }

            else -> {
                state = state.copy(
                    boss = b.copy(
                        x = nextX,
                        y = nextY,
                        vx = nextVx,
                        vy = nextVy,
                        facing = dirToPlayer,
                        action = BossAction.MIND_READ_STANCE,
                        actionTimer = 0f,
                        hurtFlashTimer = nextHurtFlash
                    )
                )
            }
        }
    }

    // ------------------------------------------------------------------------
    // BOSS 1 PHASE 2 DESPERATION CLIMAX: 99-HIT RAMPING FRENZY -> 10s STAGGER!
    // ------------------------------------------------------------------------

    private fun startFrenzy99() {
        val b = state.boss
        val p = state.player
        val dir = if (p.x >= b.x) 1f else -1f
        emitSound(CombatSoundEvent.FrenzyStart)
        spawnHitSparks(b.x, 128f, UnblockableRed, 42)
        spawnDustBurst(b.x, 6f, 22)

        state = state.copy(
            pendingImpacts = emptyList(),
            beam = ArcaneBeamState(),
            phase2BannerTimer = 2.4f,
            phaseBannerTitle = GameStrings.bannerPhase3FrenzyTitle(language),
            phaseBannerSubtitle = GameStrings.bannerPhase3FrenzySub(language),
            boss = b.copy(
                phase = 3,
                facing = dir,
                action = BossAction.FRENZY_99,
                activePattern = null,
                frenzy99Triggered = true,
                frenzyIntroActive = true,
                frenzyIntroTimer = 0f,
                frenzyHitIndex = 0,
                frenzyTotalHits = if (state.hardMode) HARD_MODE_FRENZY_TOTAL_HITS else FRENZY_99_TOTAL_HITS,
                frenzyHitTimer = 0f,
                frenzyCurrentStrikeDur = frenzyStrikeDuration(0),
                frenzyParriedCount = 0,
                hitEvaluated = false,
                telegraphGlintAlpha = 0f,
                dangerWarningAlpha = 1f
            ),
            camera = state.camera.copy(shakeIntensity = 22f)
        )
    }

    private fun updateBossFrenzy99(dt: Float, nextHurtFlash: Float) {
        val b = state.boss
        val p = state.player
        val dir = if (p.x >= b.x) 1f else -1f
        val nextX = magnetBossToIdealDistance(b.x, p.x, dt, rate = 15.0f)

        // Dramatic terrifying intro before hit 1 begins
        if (b.frenzyIntroActive) {
            val introT = b.frenzyIntroTimer + dt
            if (introT >= FRENZY_99_INTRO_SEC) {
                state = state.copy(
                    boss = b.copy(
                        x = nextX,
                        facing = dir,
                        frenzyIntroActive = false,
                        frenzyIntroTimer = introT,
                        frenzyHitIndex = 0,
                        frenzyHitTimer = 0f,
                        frenzyCurrentStrikeDur = frenzyStrikeDuration(0),
                        hitEvaluated = false,
                        dangerWarningAlpha = 0f,
                        hurtFlashTimer = nextHurtFlash
                    )
                )
            } else {
                state = state.copy(
                    boss = b.copy(
                        x = nextX,
                        facing = dir,
                        frenzyIntroTimer = introT,
                        dangerWarningAlpha = 0.65f + 0.35f * sin(introT * 28f),
                        hurtFlashTimer = nextHurtFlash
                    )
                )
            }
            return
        }

        // Active 99-hit accelerating frenzy loop — 100% visually & impact-synchronized with normal Keskin Ivme strikes!
        val strikeDur = b.frenzyCurrentStrikeDur
        val hitTimer = b.frenzyHitTimer + dt
        val norm = (hitTimer / strikeDur).coerceIn(0f, 1f)
        val hitIdx = b.frenzyHitIndex

        val style = when (hitIdx % 8) {
            0 -> SwordSwingStyle.OVERHEAD_CHOP
            1 -> SwordSwingStyle.DIAGONAL_DOWN
            2 -> SwordSwingStyle.HIGH_ARC_CLEAVE
            3 -> SwordSwingStyle.QUICK_THRUST
            4 -> SwordSwingStyle.OVERHEAD_CHOP
            5 -> SwordSwingStyle.DIAGONAL_DOWN
            6 -> SwordSwingStyle.REVERSE_UP
            else -> SwordSwingStyle.HEAVY_FINISHER
        }
        if (norm >= FRENZY_BACKSWING_FRAC) {
            val swingNorm = frenzySwingNorm(norm)
            val curved = state.attackSpeedPreset.applyCurve(swingNorm)
            addBossSwordTrail(nextX, b.y, dir, style, curved, isPhase2 = true)
        }

        val glintAlpha = if (norm <= FRENZY_IMPACT_NORM) {
            val approach = (norm / FRENZY_IMPACT_NORM).coerceIn(0f, 1f)
            0.35f + 0.65f * approach * approach
        } else {
            (1f - (norm - FRENZY_IMPACT_NORM) / (1f - FRENZY_IMPACT_NORM).coerceAtLeast(0.05f)).coerceIn(0f, 1f)
        }
        var evaluated = b.hitEvaluated

        if (!evaluated && norm >= FRENZY_IMPACT_NORM) {
            evaluated = true
            evaluateFrenzyImpact(nextX, dir, hitIdx)
            if (state.player.action == PlayerAction.SLOWMO_COUNTER ||
                state.boss.action == BossAction.STAGGERED ||
                state.screenMode != ScreenMode.PLAYING
            ) return
        }

        if (hitTimer >= strikeDur) {
            val nextHit = hitIdx + 1
            val totalHits = b.frenzyTotalHits.coerceAtLeast(1)
            if (nextHit >= totalHits) {
                if (state.bossType == BossType.COSMIC_ENTITY && state.cosmic.riftActive) {
                    beginCosmicRiftExitPull()
                } else {
                    // After completing the 99-hit storm, Boss 1 ALWAYS staggers for a full 10 seconds!
                    triggerBossStagger(
                        comboHitCount = FRENZY_99_TOTAL_HITS,
                        durationSec = BOSS_ULTIMATE_STAGGER_SEC,
                        customCallout = GameStrings.callout99EndedStagger(language)
                    )
                }
            } else {
                val nextDur = frenzyStrikeDuration(nextHit)
                state = state.copy(
                    boss = state.boss.copy(
                        x = nextX,
                        facing = dir,
                        frenzyHitIndex = nextHit,
                        frenzyHitTimer = 0f,
                        frenzyCurrentStrikeDur = nextDur,
                        hitEvaluated = false,
                        telegraphGlintAlpha = 0.35f,
                        hurtFlashTimer = nextHurtFlash
                    )
                )
            }
        } else {
            state = state.copy(
                boss = state.boss.copy(
                    x = nextX,
                    facing = dir,
                    frenzyHitTimer = hitTimer,
                    hitEvaluated = evaluated,
                    telegraphGlintAlpha = glintAlpha.coerceIn(0f, 1f),
                    hurtFlashTimer = nextHurtFlash
                )
            )
        }
    }

    private fun evaluateFrenzyImpact(bossX: Float, bossFacing: Float, hitIndex: Int) {
        val p = state.player
        if (p.action == PlayerAction.DEAD || p.action == PlayerAction.SLOWMO_COUNTER) return
        // Boss 1's 99-hit frenzy MUST be parried — spamming left/right dodges (or dodge i-frames) NEVER avoids damage!

        val contactX = (bossX + p.x) * 0.5f
        val contactY = 118f + ((hitIndex % 3) - 1) * 14f
        val pending = PendingImpact(
            damage = 20, // Boss 1 99-hit frenzy deals 20 HP damage per unblocked strike!
            knockbackDir = bossFacing,
            hitIndex = hitIndex,
            totalHits = FRENZY_99_TOTAL_HITS,
            remainingSec = PARRY_LATE_GRACE_SEC,
            contactX = contactX,
            contactY = contactY,
            isFrenzyHit = true,
            attackerX = bossX,
            fromClone = false,
            sourceId = nextId++
        )

        if (p.action == PlayerAction.PARRY_STANCE && p.parryWindowTimer > 0f) {
            resolveSuccessfulParry(pending)
            return
        }

        // Hold in 125ms late grace buffer (if a previous frenzy hit was still pending, resolve it first)
        state.pendingImpacts.firstOrNull { it.isFrenzyHit }?.let { prev ->
            state = state.copy(pendingImpacts = state.pendingImpacts.filterNot { it.sourceId == prev.sourceId })
            applyDamageToPlayer(prev.damage, prev.knockbackDir, lightChip = true)
            if (state.screenMode != ScreenMode.PLAYING) return
        }
        state = state.copy(pendingImpacts = state.pendingImpacts + pending)
    }

    // ------------------------------------------------------------------------
    // BOSS 2 PHASE 2: TWIN SHADOW CLONE FLANKING PINCER
    // ------------------------------------------------------------------------

    private fun pickPhase2OverheadStyle(): SwordSwingStyle =
        if (rng.nextBoolean()) SwordSwingStyle.OVERHEAD_CHOP else SwordSwingStyle.HIGH_ARC_CLEAVE

    private fun scheduleCoordinatedCloneStrike(bossPattern: BossPattern) {
        val clone = state.twinClone ?: return
        if (!clone.active || clone.attacking) return
        // Yukina Phase 2: strictly overhead sword styles locked to fixed 1.25x,
        // mostly crisp 8/8 alternating exchanges (80%) with RARE asynchronous syncopated surprises (20%)!
        val preset = AttackSpeedPreset.FLUID
        val firstBossHit = bossPattern.hits.firstOrNull()
        val baseWindup = firstBossHit?.windupSec ?: 0.50f
        val baseActive = firstBossHit?.activeSec ?: 0.135f
        val style = pickPhase2OverheadStyle()
        val exchangeIdx = phase2ExchangeCount++

        val baseBeatHit = SwordHitSpec(baseWindup, baseActive, 10, style, 36f)
        val beatCycleSec = preset.windupDuration(baseBeatHit, phase = 1, speedOverride = YUKINA_ATTACK_SPEED) +
            preset.swingDuration(baseBeatHit, phase = 1, speedOverride = YUKINA_ATTACK_SPEED)

        val isRareAsync = (exchangeIdx % 5) == 4
        val startDelay: Float
        val cloneWindup: Float
        val cloneHits: Int
        if (!isRareAsync) {
            // Standard 8/8 musical alternation (Real -> Clone -> Real -> Clone, half-beat ~0.258s)
            startDelay = beatCycleSec * 0.50f
            cloneWindup = baseWindup
            cloneHits = bossPattern.hits.size.coerceAtLeast(1)
        } else if ((exchangeIdx / 5) % 2 == 0) {
            // Rare Async A: fast off-beat syncopation (tight L/R double-tap + shifted cadence)
            startDelay = beatCycleSec * 0.24f
            cloneWindup = 0.45f
            cloneHits = bossPattern.hits.size.coerceAtLeast(2)
        } else {
            // Rare Async B: delayed echo & extra trailing strike from the opposite flank
            startDelay = beatCycleSec * 0.72f
            cloneWindup = 0.55f
            cloneHits = (bossPattern.hits.size + 1).coerceAtMost(4)
        }

        val cloneHit = SwordHitSpec(
            windupSec = cloneWindup,
            activeSec = baseActive,
            damage = 10,
            style = style,
            lungeDistance = 36f
        )

        state = state.copy(
            twinClone = clone.copy(
                attacking = true,
                pendingStartDelay = startDelay,
                hitSubPhase = HitSubPhase.WINDUP,
                hitSubTimer = 0f,
                currentStyle = style,
                currentHit = cloneHit,
                hitIndex = 0,
                totalComboHits = cloneHits,
                hitEvaluated = false,
                telegraphGlintAlpha = 0f
            )
        )
    }

    private fun updateTwinClone(dt: Float) {
        val clone0 = state.twinClone ?: return
        if (!clone0.active || state.bossType != BossType.WHITE_KUNOICHI) return
        val b = state.boss
        if (b.action == BossAction.DEFEATED || b.action == BossAction.CLONE_STORM_100) return

        val p = state.player
        val nextRecoil = max(0f, clone0.parryRecoilTimer - dt)
        val nextHurt = max(0f, clone0.hurtFlashTimer - dt)

        // Stay pinned on the exact OPPOSITE side of the player from the real Yukina!
        val realOnRight = b.x >= p.x
        val cloneSide = if (realOnRight) -1f else 1f
        val idealCloneX = (p.x + cloneSide * IDEAL_DUEL_DISTANCE).coerceIn(-ARENA_HALF_WIDTH, ARENA_HALF_WIDTH)
        val glideRate = if (clone0.attacking) 8.5f else 6.8f
        val nextX = (clone0.x + (idealCloneX - clone0.x) * (dt * glideRate).coerceIn(0f, 1f))
            .coerceIn(-ARENA_HALF_WIDTH, ARENA_HALF_WIDTH)
        val nextFacing = if (p.x >= nextX) 1f else -1f

        // During Phase 2 Split Transition, updateBoss choreographs the clone's exact curved split trajectory!
        if (b.action == BossAction.PHASE_TRANSITION) {
            state = state.copy(
                twinClone = clone0.copy(
                    attacking = false,
                    pendingStartDelay = 0f,
                    parryRecoilTimer = nextRecoil,
                    hurtFlashTimer = nextHurt
                )
            )
            return
        }

        // Freeze clone attacks while real Yukina is Staggered
        if (b.action == BossAction.STAGGERED) {
            state = state.copy(
                twinClone = clone0.copy(
                    x = nextX,
                    y = 0f,
                    facing = nextFacing,
                    attacking = false,
                    pendingStartDelay = 0f,
                    telegraphGlintAlpha = 0f,
                    parryRecoilTimer = nextRecoil,
                    hurtFlashTimer = nextHurt
                )
            )
            return
        }

        if (!clone0.attacking) {
            // Stay poised on the opposite flank and ONLY attack in strict 8/8 alternating sync
            // scheduled by real Yukina's combo so they NEVER strike simultaneously or overlap!
            state = state.copy(
                twinClone = clone0.copy(
                    x = nextX,
                    facing = nextFacing,
                    attackCooldown = 0f,
                    telegraphGlintAlpha = 0f,
                    parryRecoilTimer = nextRecoil,
                    hurtFlashTimer = nextHurt
                )
            )
            return
        }

        // Wait out coordinated stagger delay before launching flank slash
        if (clone0.pendingStartDelay > 0f) {
            val remDelay = max(0f, clone0.pendingStartDelay - dt)
            state = state.copy(
                twinClone = clone0.copy(
                    x = nextX,
                    facing = nextFacing,
                    pendingStartDelay = remDelay,
                    parryRecoilTimer = nextRecoil,
                    hurtFlashTimer = nextHurt
                )
            )
            return
        }

        val hit = clone0.currentHit ?: SwordHitSpec(0.46f, 0.13f, 10, clone0.currentStyle, 36f)
        // Yukina & Twin Clone stay strictly locked to fixed 1.00x across the entire match!
        val preset = AttackSpeedPreset.FLUID
        val windupDur = preset.windupDuration(hit, phase = 1, speedOverride = YUKINA_ATTACK_SPEED)
        val activeDur = preset.swingDuration(hit, phase = 1, speedOverride = YUKINA_ATTACK_SPEED)
        val subTimer = clone0.hitSubTimer + dt

        when (clone0.hitSubPhase) {
            HitSubPhase.WINDUP -> {
                val progress = (subTimer / windupDur).coerceIn(0f, 1f)
                val glint = if (progress >= 0.42f) ((progress - 0.42f) / 0.58f) * 0.62f else 0f
                if (subTimer >= windupDur) {
                    state = state.copy(
                        twinClone = clone0.copy(
                            x = nextX,
                            facing = nextFacing,
                            hitSubPhase = HitSubPhase.ACTIVE,
                            hitSubTimer = 0f,
                            hitEvaluated = false,
                            telegraphGlintAlpha = 0.68f,
                            parryRecoilTimer = nextRecoil,
                            hurtFlashTimer = nextHurt
                        )
                    )
                } else {
                    state = state.copy(
                        twinClone = clone0.copy(
                            x = nextX,
                            facing = nextFacing,
                            hitSubTimer = subTimer,
                            telegraphGlintAlpha = glint,
                            parryRecoilTimer = nextRecoil,
                            hurtFlashTimer = nextHurt
                        )
                    )
                }
            }

            HitSubPhase.ACTIVE -> {
                val norm = (subTimer / activeDur).coerceIn(0f, 1f)
                val curved = preset.applyCurve(norm)
                addTwinCloneSwordTrail(nextX, clone0.y, nextFacing, hit.style, curved)
                val impactNorm = preset.impactProgress
                val glintAlpha = if (norm <= impactNorm) {
                    (0.48f + 0.52f * (norm / impactNorm)).coerceIn(0f, 1f)
                } else {
                    (1f - (norm - impactNorm) / (1f - impactNorm).coerceAtLeast(0.05f)).coerceIn(0f, 1f)
                }
                var evaluated = clone0.hitEvaluated
                if (!evaluated && norm >= impactNorm) {
                    evaluated = true
                    evaluateTwinCloneImpact(nextX, nextFacing, hit, clone0.hitIndex, clone0.totalComboHits)
                    if (state.screenMode != ScreenMode.PLAYING) return
                }
                if (subTimer >= activeDur) {
                    val nextHitIdx = clone0.hitIndex + 1
                    if (nextHitIdx < clone0.totalComboHits) {
                        val nextStyle = pickPhase2OverheadStyle()
                        // Keep exact same 1.25x beat duration as real Yukina so 8/8 alternating rhythm never drifts!
                        val nextSpec = hit.copy(style = nextStyle)
                        state = state.copy(
                            twinClone = state.twinClone?.copy(
                                x = nextX,
                                facing = nextFacing,
                                hitIndex = nextHitIdx,
                                currentStyle = nextStyle,
                                currentHit = nextSpec,
                                hitSubPhase = HitSubPhase.WINDUP,
                                hitSubTimer = 0f,
                                hitEvaluated = false,
                                telegraphGlintAlpha = 0f,
                                parryRecoilTimer = nextRecoil,
                                hurtFlashTimer = nextHurt
                            )
                        )
                    } else {
                        state = state.copy(
                            twinClone = state.twinClone?.copy(
                                x = nextX,
                                facing = nextFacing,
                                hitSubPhase = HitSubPhase.RECOVERY,
                                hitSubTimer = 0f,
                                telegraphGlintAlpha = 0f,
                                parryRecoilTimer = nextRecoil,
                                hurtFlashTimer = nextHurt
                            )
                        )
                    }
                } else {
                    state = state.copy(
                        twinClone = state.twinClone?.copy(
                            x = nextX,
                            facing = nextFacing,
                            hitSubTimer = subTimer,
                            hitEvaluated = evaluated,
                            telegraphGlintAlpha = glintAlpha,
                            parryRecoilTimer = nextRecoil,
                            hurtFlashTimer = nextHurt
                        )
                    )
                }
            }

            HitSubPhase.RECOVERY -> {
                if (subTimer >= 0.20f) {
                    state = state.copy(
                        twinClone = clone0.copy(
                            x = nextX,
                            facing = nextFacing,
                            attacking = false,
                            hitSubPhase = HitSubPhase.WINDUP,
                            hitSubTimer = 0f,
                            attackCooldown = 0f,
                            telegraphGlintAlpha = 0f,
                            parryRecoilTimer = nextRecoil,
                            hurtFlashTimer = nextHurt
                        )
                    )
                } else {
                    state = state.copy(
                        twinClone = clone0.copy(
                            x = nextX,
                            facing = nextFacing,
                            hitSubTimer = subTimer,
                            parryRecoilTimer = nextRecoil,
                            hurtFlashTimer = nextHurt
                        )
                    )
                }
            }
        }
    }

    private fun evaluateTwinCloneImpact(
        cloneX: Float,
        cloneFacing: Float,
        hit: SwordHitSpec,
        hitIndex: Int,
        totalHits: Int
    ) {
        val p = state.player
        val dist = abs(p.x - cloneX)
        if (dist > BOSS_SWORD_REACH + 16f || p.y > 125f) return

        if (p.iFramesTimer > 0f) {
            spawnCallout(GameStrings.calloutDodge(language), p.x, 190f, SunsetPaleGold, 0.95f)
            state = state.copy(stats = state.stats.copy(dodges = state.stats.dodges + 1))
            return
        }

        val contactX = (cloneX + p.x) * 0.5f
        val contactY = 114f
        val pending = PendingImpact(
            damage = hit.damage,
            knockbackDir = cloneFacing,
            hitIndex = hitIndex,
            totalHits = totalHits,
            remainingSec = PARRY_LATE_GRACE_SEC,
            contactX = contactX,
            contactY = contactY,
            isFrenzyHit = false,
            attackerX = cloneX,
            fromClone = true,
            sourceId = nextId++
        )

        if (p.action == PlayerAction.PARRY_STANCE && p.parryWindowTimer > 0f) {
            resolveSuccessfulParry(pending)
            return
        }

        if (p.action == PlayerAction.PARRY_WHIFF) {
            applyDamageToPlayer(hit.damage, cloneFacing)
            return
        }

        state = state.copy(pendingImpacts = state.pendingImpacts + pending)
    }

    private fun addTwinCloneSwordTrail(
        cx: Float,
        cy: Float,
        facing: Float,
        style: SwordSwingStyle,
        norm: Float
    ) {
        val pivotX = cx + facing * 18f
        val pivotY = cy + 110f
        val angle = when (style) {
            SwordSwingStyle.OVERHEAD_CHOP, SwordSwingStyle.HEAVY_FINISHER -> -1.60f + norm * 2.85f
            SwordSwingStyle.DIAGONAL_DOWN -> -1.30f + norm * 2.45f
            SwordSwingStyle.HIGH_ARC_CLEAVE -> -1.85f + norm * 3.00f
            SwordSwingStyle.REVERSE_UP -> 1.10f - norm * 2.30f
            SwordSwingStyle.HORIZONTAL_SWEEP -> -0.65f + norm * 1.55f
            SwordSwingStyle.QUICK_THRUST -> 0f
        }
        val tipX = if (style == SwordSwingStyle.QUICK_THRUST) pivotX + facing * (34f + norm * 96f) else pivotX + facing * cos(angle) * 104f
        val tipY = if (style == SwordSwingStyle.QUICK_THRUST) pivotY - 8f else pivotY - sin(angle) * 104f
        val baseX = if (style == SwordSwingStyle.QUICK_THRUST) pivotX + facing * max(10f, 34f + norm * 96f - 54f) else pivotX + facing * cos(angle) * 44f
        val baseY = if (style == SwordSwingStyle.QUICK_THRUST) pivotY - 8f else pivotY - sin(angle) * 44f
        val point = SlashTrailPoint(tipX, tipY, baseX, baseY, 0.13f, 0.13f, Color(0xFFFFD6DC))
        state = state.copy(twinCloneTrail = (state.twinCloneTrail + point).takeLast(16))
    }

    // ------------------------------------------------------------------------
    // BOSS 2 PHASE 3: 100 SOLID CLONES — RAPID SEQUENTIAL MULTI-HEIGHT KICK STORM!
    // ------------------------------------------------------------------------

    private fun startCloneStorm100() {
        val b = state.boss
        emitSound(CombatSoundEvent.ClonePoof)
        emitSound(CombatSoundEvent.FrenzyStart)
        spawnHitSparks(b.x, 124f, Color.White, 38)
        spawnHitSparks(b.x, 124f, SunsetCrimson, 28)
        spawnDustBurst(b.x, 8f, 24)
        cloneSpawnTimer = 0.04f

        state = state.copy(
            pendingImpacts = emptyList(),
            beam = ArcaneBeamState(),
            shockwaves = emptyList(),
            twinClone = null,
            twinCloneTrail = emptyList(),
            flyingKickClones = emptyList(),
            cloneStormIntroActive = true,
            cloneStormIntroTimer = 0f,
            cloneStormMaterializedCount = 1,
            cloneStormSpawnedCount = 0,
            cloneStormCompletedCount = 0,
            cloneStormTotal = if (state.hardMode) HARD_MODE_CLONE_STORM_TOTAL else CLONE_STORM_TOTAL_KICKS,
            phase2BannerTimer = 2.6f,
            phaseBannerTitle = GameStrings.bannerPhase3CloneStormTitle(language),
            phaseBannerSubtitle = GameStrings.bannerPhase3CloneStormSub(language),
            boss = b.copy(
                phase = 3,
                action = BossAction.CLONE_STORM_100,
                activePattern = null,
                cloneStormTriggered = true,
                actionTimer = 0f,
                telegraphGlintAlpha = 0f,
                dangerWarningAlpha = 1f
            ),
            camera = state.camera.copy(shakeIntensity = 24f)
        )
    }

    private fun updateBossCloneStorm100(dt: Float, nextHurtFlash: Float) {
        val b = state.boss
        val p = state.player

        // Dramatic panoramic zoom-out intro while Yukina leaps skyward & multiplies 1-by-1 up to 100 bodies!
        if (state.cloneStormIntroActive) {
            val nextIntro = state.cloneStormIntroTimer + dt
            val introNorm = (nextIntro / CLONE_STORM_INTRO_SEC).coerceIn(0f, 1f)
            val liftT = (introNorm / 0.42f).coerceIn(0f, 1f)
            val bossY = liftT * liftT * 620f
            // Smooth accelerating 1-by-1 multiplication curve: clearly starts 1, 2, 3, 4... then surges to 100!
            val prevMat = state.cloneStormMaterializedCount
            val multCurve = introNorm * introNorm * (1.35f - 0.35f * introNorm)
            val nextMat = if (nextIntro >= CLONE_STORM_INTRO_SEC) {
                CLONE_STORM_TOTAL_KICKS
            } else {
                (1 + (multCurve * (CLONE_STORM_TOTAL_KICKS - 1)).toInt()).coerceIn(prevMat, CLONE_STORM_TOTAL_KICKS)
            }

            if (nextMat > prevMat) {
                var poppedSound = false
                for (appearIdx in prevMat until nextMat) {
                    val slot = CLONE_STORM_SLOTS[CLONE_STORM_APPEAR_ORDER[appearIdx]]
                    // Crisp small smoke puff on each newly materialized body (throttled when surging fast)
                    if (appearIdx < 16 || appearIdx % 2 == 0) {
                        spawnDustBurst(slot.x, slot.y, 2)
                    }
                    if (!poppedSound && (appearIdx < 5 || appearIdx % 5 == 0)) {
                        emitSound(CombatSoundEvent.ClonePop)
                        poppedSound = true
                    }
                }
            }

            if (nextIntro >= CLONE_STORM_INTRO_SEC) {
                emitSound(CombatSoundEvent.ClonePoof)
                state = state.copy(
                    cloneStormIntroActive = false,
                    cloneStormIntroTimer = nextIntro,
                    cloneStormMaterializedCount = CLONE_STORM_TOTAL_KICKS,
                    boss = b.copy(y = 640f, dangerWarningAlpha = 0f, hurtFlashTimer = nextHurtFlash)
                )
            } else {
                state = state.copy(
                    cloneStormIntroTimer = nextIntro,
                    cloneStormMaterializedCount = nextMat,
                    boss = b.copy(
                        y = bossY,
                        dangerWarningAlpha = 0.65f + 0.35f * sin(nextIntro * 26f),
                        hurtFlashTimer = nextHurtFlash
                    )
                )
            }
            return
        }

        // Launch 100 bodies in crisp concurrent waves:
        // - Overhead diving kicks (5-6 per wave) NEVER wait for active ground side-sprint sliders!
        // - Ground side sprints track only active ground runners so aerial and ground pressure overlap smoothly.
        var spawned = state.cloneStormSpawnedCount
        val activeClones = state.flyingKickClones.toMutableList()
        if (spawned < state.cloneStormTotal) {
            val upcomingSlot = CLONE_STORM_SLOTS[CLONE_STORM_LAUNCH_ORDER[spawned % CLONE_STORM_TOTAL_KICKS]]
            val hasBlockingSameLane = if (upcomingSlot.kickType == FlyingKickType.OVERHEAD_DIVE) {
                activeClones.any {
                    it.kickType == FlyingKickType.OVERHEAD_DIVE &&
                        (it.phase == FlyingKickPhase.TELEGRAPH || it.phase == FlyingKickPhase.DIVING)
                }
            } else {
                activeClones.any {
                    it.kickType == FlyingKickType.SIDE_LOW_SWEEP &&
                        (it.phase == FlyingKickPhase.TELEGRAPH || it.phase == FlyingKickPhase.DIVING)
                }
            }
            if (!hasBlockingSameLane) {
                cloneSpawnTimer -= dt
                if (cloneSpawnTimer <= 0f) {
                    val firstSlot = upcomingSlot

                // Rare synchronized dual side sprint (BOTH Left & Right at the exact same timing so 1 jump clears both!)
                val canSyncDualSide = firstSlot.kickType == FlyingKickType.SIDE_LOW_SWEEP &&
                    spawned + 1 < state.cloneStormTotal &&
                    CLONE_STORM_SLOTS[CLONE_STORM_LAUNCH_ORDER[(spawned + 1) % CLONE_STORM_TOTAL_KICKS]].kickType == FlyingKickType.SIDE_LOW_SWEEP &&
                    abs(p.x) < 230f &&
                    rng.nextFloat() < (if (state.hardMode) 0.42f else 0.26f)

                if (canSyncDualSide) {
                    val maxSymDist = min(
                        (ZOOM_ARENA_HALF_WIDTH - 24f) - p.x,
                        p.x - (-ZOOM_ARENA_HALF_WIDTH + 24f)
                    ).coerceAtMost(420f).coerceAtLeast(310f)
                    val progress = spawned.toFloat() / CLONE_STORM_TOTAL_KICKS.toFloat()
                    val syncTelegraph = (0.28f - progress * 0.06f).coerceAtLeast(0.22f)
                    val syncDive = (0.44f - progress * 0.08f).coerceAtLeast(0.35f)
                    val leftRunner = spawnFlyingKickClone(
                        attackIndex = spawned,
                        playerX = p.x,
                        overrideStartX = p.x - maxSymDist,
                        overrideTargetX = (p.x + maxSymDist).coerceAtMost(ZOOM_ARENA_HALF_WIDTH + 110f),
                        overrideTelegraphSec = syncTelegraph,
                        overrideDiveSec = syncDive
                    )
                    val rightRunner = spawnFlyingKickClone(
                        attackIndex = spawned + 1,
                        playerX = p.x,
                        overrideStartX = p.x + maxSymDist,
                        overrideTargetX = (p.x - maxSymDist).coerceAtLeast(-ZOOM_ARENA_HALF_WIDTH - 110f),
                        overrideTelegraphSec = syncTelegraph,
                        overrideDiveSec = syncDive
                    )
                    activeClones.add(leftRunner)
                    activeClones.add(rightRunner)
                    spawned += 2
                } else {
                    val firstClone = spawnFlyingKickClone(spawned, p.x)
                    activeClones.add(firstClone)
                    spawned++

                    // Overhead diving kicks drop STRAIGHT VERTICALLY in dense waves of 5 or 6 simultaneously,
                    // with a clear guaranteed safe gap & long telegraph wait so the player can reposition cleanly!
                    if (firstSlot.kickType == FlyingKickType.OVERHEAD_DIVE) {
                        var consecOverhead = 0
                        while (consecOverhead < 5 &&
                            spawned + consecOverhead < state.cloneStormTotal &&
                            CLONE_STORM_SLOTS[CLONE_STORM_LAUNCH_ORDER[(spawned + consecOverhead) % CLONE_STORM_TOTAL_KICKS]].kickType == FlyingKickType.OVERHEAD_DIVE
                        ) {
                            consecOverhead++
                        }
                        val extraCount = consecOverhead // launches full 5-body or 6-body vertical wave together!
                        if (extraCount >= 1) {
                            val safeDir = when {
                                firstClone.targetX > 220f -> -1f
                                firstClone.targetX < -220f -> 1f
                                else -> if (rng.nextBoolean()) 1f else -1f
                            }
                            val minX = -ZOOM_ARENA_HALF_WIDTH + 58f
                            val maxX = ZOOM_ARENA_HALF_WIDTH - 58f
                            // Carve a clear ~220u safe dodge gap directly adjacent on safeDir so the player can dash in!
                            val safeCenterX = (firstClone.targetX + safeDir * 175f)
                                .coerceIn(minX + 110f, maxX - 110f)
                            val candidateOffsets = listOf(
                                -safeDir * 155f,
                                safeDir * 345f,
                                -safeDir * 310f,
                                safeDir * 495f,
                                -safeDir * 465f,
                                safeDir * 645f,
                                -safeDir * 620f
                            )
                            val usedXs = mutableListOf(firstClone.targetX)
                            for (k in 0 until extraCount) {
                                var chosen: Float? = null
                                for (off in candidateOffsets) {
                                    val cand = (firstClone.targetX + off).coerceIn(minX, maxX)
                                    val clearsSafeGap = abs(cand - safeCenterX) >= 118f
                                    val clearsUsed = usedXs.none { abs(it - cand) < 96f }
                                    if (clearsSafeGap && clearsUsed) {
                                        chosen = cand
                                        break
                                    }
                                }
                                if (chosen == null) {
                                    // Scan full arena width outside the safe gap for an uncluttered landing column
                                    var scanX = minX
                                    while (scanX <= maxX) {
                                        if (abs(scanX - safeCenterX) >= 115f && usedXs.none { abs(it - scanX) < 88f }) {
                                            chosen = scanX
                                            break
                                        }
                                        scanX += 48f
                                    }
                                }
                                val tx = chosen ?: (minX + ((k + 1) * 180f) % (maxX - minX))
                                usedXs.add(tx)
                                val extraClone = spawnFlyingKickClone(
                                    attackIndex = spawned,
                                    playerX = p.x,
                                    overrideTargetX = tx,
                                    extraTelegraphSec = 0.008f * (k + 1)
                                )
                                activeClones.add(extraClone)
                                spawned++
                            }
                        }
                    }
                }
                val nextIsSide = spawned < state.cloneStormTotal &&
                    CLONE_STORM_SLOTS[CLONE_STORM_LAUNCH_ORDER[spawned % CLONE_STORM_TOTAL_KICKS]].kickType == FlyingKickType.SIDE_LOW_SWEEP
                cloneSpawnTimer = if (firstSlot.kickType == FlyingKickType.SIDE_LOW_SWEEP && nextIsSide) {
                    if (state.hardMode) YUKINA_SIDE_SPRINT_GAP_SEC * 0.55f else YUKINA_SIDE_SPRINT_GAP_SEC
                } else {
                    0f
                }
                }
            }
        }

        // Update active attacking Yukina body/bodies (+ brief landing/vanish dust puff)
        var completed = state.cloneStormCompletedCount
        val nextClones = mutableListOf<FlyingKickClone>()
        var hitBySideThisFrame = false
        var sideKnockDir = 1f
        var hitByOverheadThisFrame = false
        var overheadKnockDir = 1f
        var dodgedSparkPos: Pair<Float, Float>? = null
        var dodgedCalloutLabel = GameStrings.calloutDodge(language)

        for (c in activeClones) {
            val nextTimer = c.timer + dt
            when (c.phase) {
                FlyingKickPhase.TELEGRAPH -> {
                    if (nextTimer >= c.telegraphDur) {
                        emitSound(CombatSoundEvent.FlyingKickWhoosh)
                        if (c.kickType == FlyingKickType.SIDE_LOW_SWEEP) {
                            spawnDustBurst(c.x, 6f, 10)
                        }
                        nextClones.add(c.copy(phase = FlyingKickPhase.DIVING, timer = 0f))
                    } else {
                        nextClones.add(c.copy(timer = nextTimer))
                    }
                }

                FlyingKickPhase.DIVING -> {
                    val prevX = c.x
                    val prevY = c.y
                    val t = (nextTimer / c.diveDur).coerceIn(0f, 1f)
                    val curX: Float
                    val curY: Float
                    if (c.kickType == FlyingKickType.OVERHEAD_DIVE) {
                        // Straight vertical accelerating plunge straight down (startX == targetX)
                        val accel = 0.14f * t + 0.86f * t * t
                        curX = c.targetX
                        curY = max(0f, c.startY * (1f - accel))
                    } else {
                        // Explosive accelerating shinobi ground sprint from the coiled screen edge (y = 0)
                        val sprintAccel = 0.22f * t + 0.78f * t * t
                        curX = c.startX + (c.targetX - c.startX) * sprintAccel
                        curY = 0f
                        // Light ninja running smoke puffs trailing softly from Yukina's sprinting feet
                        if (rng.nextFloat() < 0.55f) {
                            spawnRunSmokePuff(curX - c.facing * 20f, 7f, -c.facing)
                        }
                    }
                    var hasHit = c.hasHitPlayer
                    var dodged = c.dodgedByPlayer

                    if (!hasHit && !dodged) {
                        val segMinX = min(prevX, curX)
                        val segMaxX = max(prevX, curX)
                        when (c.kickType) {
                            FlyingKickType.OVERHEAD_DIVE -> {
                                // Straight vertical top-down plunge -> requires Left/Right dodge; deals 5 damage ONLY (no stun!)
                                val hitHalfW = 48f
                                val crossedX = segMaxX >= (p.x - hitHalfW) && segMinX <= (p.x + hitHalfW)
                                val nearLanding = t >= 0.62f && (curY < p.y + 112f || prevY < p.y + 112f)
                                if (crossedX && nearLanding) {
                                    if (p.iFramesTimer > 0f) {
                                        dodged = true
                                        dodgedSparkPos = curX to curY
                                        dodgedCalloutLabel = GameStrings.calloutDodge(language)
                                    } else {
                                        hasHit = true
                                        hitByOverheadThisFrame = true
                                        overheadKnockDir = c.facing
                                    }
                                }
                            }

                            FlyingKickType.SIDE_LOW_SWEEP, FlyingKickType.SIDE_HIGH_KICK -> {
                                // Ground sprint from left/right screen edge (y = 0) -> swipe UP to JUMP over; deals 5 damage + KNOCKDOWN STUN!
                                val hitHalfW = 54f
                                val crossedX = segMaxX >= (p.x - hitHalfW) && segMinX <= (p.x + hitHalfW)
                                if (crossedX) {
                                    if (p.y >= 46f) {
                                        dodged = true
                                        dodgedSparkPos = p.x to 46f
                                        dodgedCalloutLabel = GameStrings.calloutDodge(language)
                                    } else if (p.iFramesTimer > 0f) {
                                        dodged = true
                                        dodgedSparkPos = curX to 48f
                                        dodgedCalloutLabel = GameStrings.calloutDodge(language)
                                    } else {
                                        hasHit = true
                                        hitBySideThisFrame = true
                                        sideKnockDir = c.facing
                                    }
                                }
                            }
                        }
                    }

                    if (t >= 1f) {
                        if (c.kickType == FlyingKickType.SIDE_LOW_SWEEP) {
                            spawnHitSparks(c.targetX, 14f, SunsetGold, 6)
                        }
                        spawnDustBurst(c.targetX, 6f, 6)
                        nextClones.add(
                            c.copy(
                                x = c.targetX,
                                y = c.targetY,
                                phase = FlyingKickPhase.RECOVERY,
                                timer = 0f,
                                hasHitPlayer = hasHit,
                                dodgedByPlayer = dodged
                            )
                        )
                    } else {
                        nextClones.add(
                            c.copy(
                                x = curX,
                                y = curY,
                                timer = nextTimer,
                                hasHitPlayer = hasHit,
                                dodgedByPlayer = dodged
                            )
                        )
                    }
                }

                FlyingKickPhase.RECOVERY -> {
                    if (nextTimer >= 0.03f) {
                        completed++
                    } else {
                        nextClones.add(c.copy(timer = nextTimer))
                    }
                }
            }
        }

        state = state.copy(
            cloneStormSpawnedCount = spawned,
            cloneStormCompletedCount = completed,
            flyingKickClones = nextClones,
            boss = b.copy(hurtFlashTimer = nextHurtFlash)
        )

        dodgedSparkPos?.let { (dx, dy) ->
            state = state.copy(stats = state.stats.copy(dodges = state.stats.dodges + 1))
            spawnHitSparks(dx, dy, SunsetPaleGold, 6)
            if (state.worldTime - lastDodgeCalloutTime > 0.36f) {
                lastDodgeCalloutTime = state.worldTime
                spawnCallout(dodgedCalloutLabel, p.x, 184f, SunsetPaleGold, 0.96f)
            }
        }

        if (hitBySideThisFrame) {
            // Side sprint hits deal exact 5 HP damage AND put the Hero into half-duration KNOCKDOWN_STUN (0.42s, exclusive to Yukina Phase 3)!
            applyDamageToPlayer(
                damage = 5,
                knockbackDir = sideKnockDir,
                lightChip = false,
                knockdownStun = true,
                knockdownDurationSec = YUKINA_PHASE3_KNOCKDOWN_STUN_SEC,
                knockdownIFramesSec = YUKINA_PHASE3_KNOCKDOWN_IFRAMES_SEC
            )
            if (state.screenMode != ScreenMode.PLAYING) return
        } else if (hitByOverheadThisFrame) {
            // Top-down vertical dives deal exact 5 HP damage ONLY (no knockdown stun!)
            applyDamageToPlayer(damage = 5, knockbackDir = overheadKnockDir, lightChip = true, grantGraceIFrames = 0.22f, knockdownStun = false)
            if (state.screenMode != ScreenMode.PLAYING) return
        }

        // All bodies finished! Real Yukina drops in exhausted -> 10 FULL SECONDS OF STAGGER (or advances Cosmic Rift wave!)
        if (spawned >= state.cloneStormTotal && nextClones.isEmpty()) {
            val clampedPlayerX = state.player.x.coerceIn(-ARENA_HALF_WIDTH + 80f, ARENA_HALF_WIDTH - 80f)
            val landSide = if (clampedPlayerX <= 0f) 1f else -1f
            val landX = (clampedPlayerX + landSide * IDEAL_DUEL_DISTANCE).coerceIn(-ARENA_HALF_WIDTH, ARENA_HALF_WIDTH)
            emitSound(CombatSoundEvent.ClonePoof)
            spawnDustBurst(landX, 8f, 26)
            spawnHitSparks(landX, 110f, Color.White, 30)
            state = state.copy(
                player = state.player.copy(x = clampedPlayerX),
                boss = state.boss.copy(
                    x = landX,
                    y = 0f,
                    facing = -landSide
                ),
                flyingKickClones = emptyList()
            )
            if (state.bossType == BossType.COSMIC_ENTITY && state.cosmic.riftActive) {
                beginCosmicRiftExitPull()
            } else {
                triggerBossStagger(
                    comboHitCount = CLONE_STORM_TOTAL_KICKS,
                    durationSec = BOSS_ULTIMATE_STAGGER_SEC,
                    customCallout = GameStrings.callout100ClonesEndedStagger(language)
                )
            }
        }
    }

    private fun spawnFlyingKickClone(
        attackIndex: Int,
        playerX: Float,
        overrideStartX: Float? = null,
        overrideTargetX: Float? = null,
        extraTelegraphSec: Float = 0f,
        overrideTelegraphSec: Float? = null,
        overrideDiveSec: Float? = null
    ): FlyingKickClone {
        val safeIdx = (attackIndex % CLONE_STORM_TOTAL_KICKS).coerceIn(0, CLONE_STORM_TOTAL_KICKS - 1)
        val slotIndex = CLONE_STORM_LAUNCH_ORDER[safeIdx]
        val slot = CLONE_STORM_SLOTS[slotIndex]
        val progress = (attackIndex.toFloat() / state.cloneStormTotal.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)

        val startX: Float
        val startY: Float
        val targetX: Float
        val targetY: Float
        val telegraphDur: Float
        val diveDur: Float

        when (slot.kickType) {
            FlyingKickType.OVERHEAD_DIVE -> {
                // Strictly STRAIGHT VERTICAL top-down plunge (startX == targetX, never diagonal!)
                targetX = (overrideTargetX ?: (playerX + (rng.nextFloat() * 2f - 1f) * 14f))
                    .coerceIn(-ZOOM_ARENA_HALF_WIDTH + 64f, ZOOM_ARENA_HALF_WIDTH - 64f)
                startX = overrideStartX ?: targetX
                startY = slot.y.coerceIn(320f, 405f)
                targetY = 0f
                // Tighter inter-wave wait (0.44s -> 0.34s) so waves drop more frequently while keeping exact same fall speed!
                telegraphDur = overrideTelegraphSec ?: (((0.44f - progress * 0.10f).coerceAtLeast(0.34f)) + extraTelegraphSec)
                diveDur = overrideDiveSec ?: (0.54f - progress * 0.09f).coerceAtLeast(0.44f)
            }

            FlyingKickType.SIDE_LOW_SWEEP, FlyingKickType.SIDE_HIGH_KICK -> {
                // Brisk edge stretch/coil wind-up (0.28s -> 0.22s) + same full-body sprint speed (0.44s -> 0.35s)!
                val rawFromLeft = slot.x < 0f
                val fromLeft = when {
                    playerX < -360f -> false
                    playerX > 360f -> true
                    else -> rawFromLeft
                }
                val camX = state.camera.x
                val visibleEdgeOffset = 440f
                val minBound = -ZOOM_ARENA_HALF_WIDTH + 24f
                val maxBound = ZOOM_ARENA_HALF_WIDTH - 24f
                startX = overrideStartX ?: if (fromLeft) {
                    min(camX - visibleEdgeOffset, playerX - 240f).coerceIn(minBound, maxBound)
                } else {
                    max(camX + visibleEdgeOffset, playerX + 240f).coerceIn(minBound, maxBound)
                }
                startY = 0f
                targetX = overrideTargetX ?: if (fromLeft) (playerX + 460f).coerceAtMost(ZOOM_ARENA_HALF_WIDTH + 110f)
                else (playerX - 460f).coerceAtLeast(-ZOOM_ARENA_HALF_WIDTH - 110f)
                targetY = 0f
                telegraphDur = overrideTelegraphSec ?: (0.28f - progress * 0.06f).coerceAtLeast(0.22f)
                diveDur = overrideDiveSec ?: (0.44f - progress * 0.09f).coerceAtLeast(0.35f)
            }
        }

        val dx = targetX - startX
        val dy = targetY - startY
        val facing = when {
            dx > 0.5f -> 1f
            dx < -0.5f -> -1f
            else -> if (playerX >= targetX) 1f else -1f
        }
        val angleDeg = (atan2(dy.toDouble(), (dx * facing).toDouble()) * 180.0 / PI).toFloat()

        return FlyingKickClone(
            id = nextId++,
            index = safeIdx,
            slotIndex = slotIndex,
            kickType = slot.kickType,
            startX = startX,
            startY = startY,
            targetX = targetX,
            targetY = targetY,
            x = startX,
            y = startY,
            facing = facing,
            angleDeg = angleDeg,
            phase = FlyingKickPhase.TELEGRAPH,
            timer = 0f,
            telegraphDur = telegraphDur,
            diveDur = diveDur
        )
    }

    private fun selectNextBossPattern(dist: Float, phase: Int, lastSpecialId: String): BossPattern {
        val eligible = bossDef.patterns.filter { it.minPhase <= phase }
        if (patternIndexHint == 0) {
            patternIndexHint++
            return eligible.firstOrNull { it.id == bossDef.openingPatternId } ?: eligible.first()
        }
        patternIndexHint++

        val weighted = eligible.map { pat ->
            var w = if (phase >= 2) pat.weightPhase2 else pat.weightPhase1
            if (pat.id == lastSpecialId && pat.category != AttackCategory.PARRYABLE_SWORD) {
                w *= if (pat.category == AttackCategory.UNBLOCKABLE) 0.55f else 0.58f
            }
            if (dist > 225f && pat.category == AttackCategory.CROUCH_BEAM) {
                w *= 1.30f
            }
            if (dist > 210f && pat.category == AttackCategory.JUMP_SHOCKWAVE) {
                w *= 1.30f
            }
            pat to w
        }.filter { it.second > 0f }
        if (weighted.isEmpty()) return eligible.first()

        // Anti-streak guarantee: after too many normal sword combos in a row, automatically
        // force a heavy attack (jump shockwave, crouch beam/swoop, or side-dodge unblockable),
        // prioritizing heavy categories not used recently so every dodge/jump/crouch type appears!
        val heavyWeighted = weighted.filter { it.first.category != AttackCategory.PARRYABLE_SWORD }
        val pool = if (heavyWeighted.isNotEmpty() && consecutiveSwordPatterns >= MAX_CONSECUTIVE_SWORD_PATTERNS) {
            val distinctHeavyCategories = heavyWeighted.map { it.first.category }.toSet()
            val unseenHeavy = heavyWeighted.filter { it.first.category !in recentHeavyCategories }
            val lastHeavyCat = recentHeavyCategories.lastOrNull()
            when {
                unseenHeavy.isNotEmpty() -> unseenHeavy
                distinctHeavyCategories.size > 1 && lastHeavyCat != null ->
                    heavyWeighted.filter { it.first.category != lastHeavyCat }.ifEmpty { heavyWeighted }
                else -> heavyWeighted
            }
        } else {
            weighted
        }

        val total = pool.sumOf { it.second.toDouble() }.toFloat()
        var pick = rng.nextFloat() * total
        for ((pat, w) in pool) {
            pick -= w
            if (pick <= 0f) return pat
        }
        return pool.first().first
    }

    /**
     * Boss 2 Phase 1 signature agility: Yukina swiftly crosses BEHIND the Hero's back
     * (never pushing or sliding the Hero!) before launching her strike!
     */
    private fun performKunoichiPhase1SideSwitch(emitPoofSound: Boolean = false) {
        if (state.bossType != BossType.WHITE_KUNOICHI || state.boss.phase != 1) return
        val b = state.boss
        val p = state.player
        val currentSide = if (b.x >= p.x) 1f else -1f
        // Always aim to cross directly BEHIND the Hero's back (opposite of hero's facing, or opposite of current side)
        val desiredSide = if (-p.facing != currentSide) -p.facing else -currentSide
        val rawBehindX = (p.x + desiredSide * IDEAL_DUEL_DISTANCE)
            .coerceIn(-ARENA_HALF_WIDTH + 22f, ARENA_HALF_WIDTH - 22f)
        // If player is literally pressed flat against the arena wall with < 92u behind them, cleanly dash to the open flank instead of pushing the player!
        val newBossX = if (abs(rawBehindX - p.x) >= 92f) {
            rawBehindX
        } else {
            (p.x - desiredSide * IDEAL_DUEL_DISTANCE)
                .coerceIn(-ARENA_HALF_WIDTH + 22f, ARENA_HALF_WIDTH - 22f)
        }
        val slideDir = if (newBossX >= b.x) 1f else -1f
        val slideDuration = 0.145f

        // Crisp takeoff floor dust as Yukina vaults cleanly behind the Hero's back!
        spawnDustBurst(b.x, 6f, 7)
        if (emitPoofSound) {
            emitSound(CombatSoundEvent.DodgeWhoosh)
        }

        // IMPORTANT: NEVER modify player.x — Hero stays planted in place while Yukina crosses behind them!
        state = state.copy(
            boss = state.boss.copy(
                facing = slideDir,
                slideDashTimer = slideDuration,
                slideDashDuration = slideDuration,
                slideStartX = b.x,
                slideTargetX = newBossX
            )
        )
    }

    // ------------------------------------------------------------------------
    // BOSS 4: GÖK MELEĞİ — SERAF (WINGED FLIGHT SWOOP, SLOW-MO INVISIBILITY,
    // PHASE 3 CLOUD UPDRAFT ARENA & FINALE FALL TO 10s GROUND STAGGER)
    // ------------------------------------------------------------------------

    private fun startAngelVanishSlowMo() {
        val b = state.boss
        emitSound(CombatSoundEvent.AngelVanish)
        emitSound(CombatSoundEvent.SlowMoTrigger)
        spawnHitSparks(b.x, b.y + 125f, Color(0xFFFFF8D6), 40)
        spawnHitSparks(b.x, b.y + 110f, Color(0xFFF5C842), 30)
        state = state.copy(
            pendingImpacts = emptyList(),
            beam = ArcaneBeamState(),
            timeScale = 0.22f,
            slowMoOverlayAlpha = 0.56f,
            phase2BannerTimer = 3.2f,
            phaseBannerTitle = GameStrings.bannerPhase2AngelTitle(language),
            phaseBannerSubtitle = GameStrings.bannerPhase2AngelSub(language),
            boss = b.copy(
                phase = 2,
                action = BossAction.ANGEL_VANISH_SLOWMO,
                actionTimer = 0f,
                actionDuration = ANGEL_VANISH_SLOWMO_SEC,
                activePattern = null,
                hurtFlashTimer = 0.25f,
                telegraphGlintAlpha = 0f,
                dangerWarningAlpha = 0f,
                y = 0f
            ),
            angel = state.angel.copy(
                invisible = false,
                opacity = 1f,
                shimmerTimer = 0f,
                flightPhase = AngelFlightPhase.NONE
            ),
            camera = state.camera.copy(shakeIntensity = max(state.camera.shakeIntensity, 18f))
        )
    }

    private fun updateBossAngelVanishSlowMo(realDt: Float, nextHurtFlash: Float) {
        val b = state.boss
        val prevTimer = b.actionTimer
        val timer = prevTimer + realDt
        val dur = b.actionDuration.coerceAtLeast(0.01f)
        val prevT = (prevTimer / dur).coerceIn(0f, 1f)
        val t = (timer / dur).coerceIn(0f, 1f)

        // Stage 1 (0..0.24): Levitate serenely upward into divine light beam
        // Stage 2 (0.24..0.78): Ethereal shimmering phase-out with rising golden light feathers
        // Stage 3 (0.78..1.00): Blinding starburst flash at vanishing point & silent return to floor
        val nextY = when {
            t < 0.24f -> {
                val u = (t / 0.24f).coerceIn(0f, 1f)
                val eased = 1f - (1f - u) * (1f - u)
                58f * eased
            }
            t < 0.78f -> 58f + sin((t - 0.24f) * 14f) * 4f
            else -> {
                val u = ((t - 0.78f) / 0.22f).coerceIn(0f, 1f)
                58f * (1f - u * u)
            }
        }

        val nextOpacity = when {
            t < 0.20f -> 1f
            t < 0.78f -> {
                val u = ((t - 0.20f) / 0.58f).coerceIn(0f, 1f)
                val smoothFade = 1f - (u * u * (3f - 2f * u))
                // Subtle ethereal phase-flicker pulse as her form dissolves into pure light
                val flicker = 0.88f + 0.12f * sin(u * PI.toFloat() * 7f)
                (smoothFade * flicker).coerceIn(0f, 1f)
            }
            else -> 0f
        }
        val nextTimeScale = when {
            t < 0.80f -> 0.22f
            else -> 0.22f + 0.78f * ((t - 0.80f) / 0.20f).coerceIn(0f, 1f)
        }
        val nextSlowMoAlpha = when {
            t < 0.76f -> 0.54f * (0.85f + 0.15f * sin(t * PI.toFloat()))
            else -> 0.46f * (1f - ((t - 0.76f) / 0.24f).coerceIn(0f, 1f))
        }

        // Trigger a crisp burst of ascending golden feathers/sparks right at the moment she fully disappears (t crosses 0.78)
        var extraShake = state.camera.shakeIntensity
        if (prevT < 0.78f && t >= 0.78f) {
            emitSound(CombatSoundEvent.AngelVanish)
            spawnHitSparks(b.x, nextY + 115f, Color(0xFFFFFCF0), 34)
            spawnHitSparks(b.x, nextY + 110f, Color(0xFFF5C842), 26)
            extraShake = max(extraShake, 14f)
        }

        // Helical ascending celestial feather-motes swirling around Seraf while dissolving
        if (t < 0.86f && rng.nextFloat() < 0.72f) {
            val spiralAngle = t * 18f + rng.nextFloat() * 1.4f
            val spiralR = 26f + (1f - nextOpacity) * 58f + rng.nextFloat() * 24f
            val mote = Particle(
                x = b.x + cos(spiralAngle) * spiralR,
                y = nextY + 25f + rng.nextFloat() * 155f,
                vx = -sin(spiralAngle) * 55f + (rng.nextFloat() - 0.5f) * 32f,
                vy = 140f + rng.nextFloat() * 190f,
                size = 3.5f + rng.nextFloat() * 4.5f,
                color = if (rng.nextBoolean()) Color(0xFFFFFCF0) else Color(0xFFF5C842),
                life = 0.65f,
                maxLife = 0.65f,
                gravity = -180f,
                isSpark = true
            )
            state = state.copy(particles = appendSingleCapped(state.particles, mote, 160))
        }

        if (timer >= dur) {
            state = state.copy(
                timeScale = 1f,
                slowMoOverlayAlpha = 0f,
                boss = b.copy(
                    y = 0f,
                    action = BossAction.IDLE,
                    actionTimer = 0f,
                    attackCooldown = 0.36f,
                    hurtFlashTimer = nextHurtFlash
                ),
                angel = state.angel.copy(
                    invisible = true,
                    opacity = 0f,
                    shimmerTimer = 0f
                )
            )
        } else {
            state = state.copy(
                timeScale = nextTimeScale,
                slowMoOverlayAlpha = nextSlowMoAlpha,
                boss = b.copy(
                    y = nextY,
                    actionTimer = timer,
                    hurtFlashTimer = nextHurtFlash
                ),
                angel = state.angel.copy(
                    invisible = nextOpacity <= 0.04f,
                    opacity = nextOpacity
                ),
                camera = state.camera.copy(shakeIntensity = extraShake)
            )
        }
    }

    private fun startAngelCloudAscent() {
        val b = state.boss
        val p = state.player
        emitSound(CombatSoundEvent.AngelUpdraft)
        spawnDustBurst(p.x, 8f, 24)
        spawnDustBurst(b.x, 8f, 24)
        spawnHitSparks((p.x + b.x) * 0.5f, 80f, Color(0xFFFFF8DC), 30)
        state = state.copy(
            pendingImpacts = emptyList(),
            beam = ArcaneBeamState(),
            shockwaves = emptyList(),
            timeScale = 1f,
            slowMoOverlayAlpha = 0f,
            phase2BannerTimer = 3.0f,
            phaseBannerTitle = GameStrings.bannerPhase3AngelTitle(language),
            phaseBannerSubtitle = GameStrings.bannerPhase3AngelSub(language),
            player = p.copy(
                action = PlayerAction.CLOUD_ASCENT,
                actionTimer = 0f,
                actionDuration = ANGEL_CLOUD_ASCENT_SEC,
                crouchHeld = false,
                vx = 0f,
                vy = 0f,
                parryWindowTimer = 0f,
                queuedAttack = false
            ),
            boss = b.copy(
                phase = 3,
                action = BossAction.ANGEL_CLOUD_ASCENT,
                actionTimer = 0f,
                actionDuration = ANGEL_CLOUD_ASCENT_SEC,
                activePattern = null,
                hurtFlashTimer = 0.24f,
                telegraphGlintAlpha = 0f,
                dangerWarningAlpha = 0f
            ),
            angel = state.angel.copy(
                phase3Triggered = true,
                invisible = false,
                opacity = 1f,
                shimmerTimer = 0f,
                cloudArenaActive = false,
                cloudBlend = 0f,
                updraftIntensity = 1f,
                flightPhase = AngelFlightPhase.NONE,
                cloudAttackToggle = 0
            ),
            camera = state.camera.copy(shakeIntensity = max(state.camera.shakeIntensity, 22f))
        )
    }

    private fun updateBossAngelCloudAscent(dt: Float, nextHurtFlash: Float) {
        val b = state.boss
        val p = state.player
        val timer = b.actionTimer + dt
        val dur = b.actionDuration.coerceAtLeast(0.01f)
        val t = (timer / dur).coerceIn(0f, 1f)

        val liftT = ((t - 0.16f) / 0.84f).coerceIn(0f, 1f)
        val eased = 1f - (1f - liftT) * (1f - liftT) * (1f - liftT)
        val nextPlayerY = eased * CLOUD_ARENA_CENTER_Y
        val nextBossY = eased * (CLOUD_ARENA_CENTER_Y + 26f)
        val nextPlayerX = p.x + (-185f - p.x) * (dt * 2.6f).coerceIn(0f, 1f)
        val nextBossX = b.x + (210f - b.x) * (dt * 2.6f).coerceIn(0f, 1f)
        val cloudBlend = ((t - 0.24f) / 0.68f).coerceIn(0f, 1f)

        if (rng.nextFloat() < 0.65f) {
            val windX = (p.x + b.x) * 0.5f + (rng.nextFloat() - 0.5f) * 620f
            val pt = Particle(
                x = windX,
                y = (nextPlayerY - 120f).coerceAtLeast(0f),
                vx = (rng.nextFloat() - 0.5f) * 40f,
                vy = 520f + rng.nextFloat() * 340f,
                size = 5f + rng.nextFloat() * 5f,
                color = if (rng.nextBoolean()) Color(0xFFFFFCF0) else Color(0xFFFFE58F),
                life = 0.45f,
                maxLife = 0.45f,
                gravity = -120f,
                isSpark = true
            )
            state = state.copy(particles = appendSingleCapped(state.particles, pt, 150))
        }

        if (timer >= dur) {
            state = state.copy(
                player = p.copy(
                    x = nextPlayerX,
                    y = CLOUD_ARENA_CENTER_Y,
                    vx = 0f,
                    vy = 0f,
                    facing = 1f,
                    action = PlayerAction.IDLE,
                    actionTimer = 0f
                ),
                boss = b.copy(
                    x = nextBossX,
                    y = CLOUD_ARENA_CENTER_Y,
                    facing = -1f,
                    action = BossAction.IDLE,
                    actionTimer = 0f,
                    attackCooldown = 0.42f,
                    hurtFlashTimer = nextHurtFlash
                ),
                angel = state.angel.copy(
                    cloudArenaActive = true,
                    cloudBlend = 1f,
                    updraftIntensity = 0.28f,
                    invisible = false,
                    opacity = 1f
                )
            )
        } else {
            state = state.copy(
                player = p.copy(
                    x = nextPlayerX,
                    y = nextPlayerY,
                    action = PlayerAction.CLOUD_ASCENT,
                    actionTimer = timer
                ),
                boss = b.copy(
                    x = nextBossX,
                    y = nextBossY,
                    facing = if (nextPlayerX >= nextBossX) 1f else -1f,
                    actionTimer = timer,
                    hurtFlashTimer = nextHurtFlash
                ),
                angel = state.angel.copy(
                    cloudBlend = cloudBlend,
                    updraftIntensity = (1f - t * 0.45f).coerceIn(0.35f, 1f)
                ),
                camera = state.camera.copy(shakeIntensity = max(state.camera.shakeIntensity, if (t < 0.5f) 11f else 4f))
            )
        }
    }

    private fun startAngelCloudFall() {
        val b = state.boss
        val p = state.player
        emitSound(CombatSoundEvent.AngelUpdraft)
        spawnHitSparks(b.x, b.y + 110f, Color(0xFFFFF4C2), 34)
        state = state.copy(
            pendingImpacts = emptyList(),
            timeScale = 1f,
            slowMoOverlayAlpha = 0f,
            player = p.copy(
                action = PlayerAction.CLOUD_ASCENT,
                actionTimer = 0f,
                actionDuration = ANGEL_CLOUD_FALL_SEC,
                crouchHeld = false,
                vx = 0f,
                vy = 0f,
                parryWindowTimer = 0f,
                queuedAttack = false
            ),
            boss = b.copy(
                action = BossAction.ANGEL_CLOUD_FALL,
                actionTimer = 0f,
                actionDuration = ANGEL_CLOUD_FALL_SEC,
                activePattern = null,
                hurtFlashTimer = 0.30f,
                telegraphGlintAlpha = 0f,
                dangerWarningAlpha = 0f
            ),
            angel = state.angel.copy(
                cloudFallTriggered = true,
                cloudArenaActive = false,
                invisible = false,
                opacity = 1f,
                updraftIntensity = 0f,
                flightPhase = AngelFlightPhase.NONE
            ),
            camera = state.camera.copy(shakeIntensity = max(state.camera.shakeIntensity, 18f))
        )
    }

    private fun updateBossAngelCloudFall(dt: Float, nextHurtFlash: Float) {
        val b = state.boss
        val p = state.player
        val timer = b.actionTimer + dt
        val dur = b.actionDuration.coerceAtLeast(0.01f)
        val t = (timer / dur).coerceIn(0f, 1f)

        val fallFactor = (1f - t * t).coerceIn(0f, 1f)
        val nextPlayerY = (p.y * (1f - dt * 3.4f)).coerceAtLeast(0f).let { min(it, CLOUD_ARENA_MAX_Y * fallFactor) }
        val nextBossY = (b.y * (1f - dt * 3.4f)).coerceAtLeast(0f).let { min(it, CLOUD_ARENA_MAX_Y * fallFactor) }
        val nextPlayerX = p.x + (-155f - p.x) * (dt * 3.8f).coerceIn(0f, 1f)
        val nextBossX = b.x + (155f - b.x) * (dt * 3.8f).coerceIn(0f, 1f)
        val nextCloudBlend = (1f - t * 1.15f).coerceIn(0f, 1f)

        if (timer >= dur) {
            emitSound(CombatSoundEvent.ShockwaveSlam)
            spawnDustBurst(nextPlayerX, 6f, 24)
            spawnDustBurst(nextBossX, 6f, 34)
            spawnHitSparks(nextBossX, 24f, Color(0xFFF5C842), 28)
            state = state.copy(
                player = p.copy(
                    x = nextPlayerX,
                    y = 0f,
                    vx = 0f,
                    vy = 0f,
                    facing = if (nextBossX >= nextPlayerX) 1f else -1f,
                    action = PlayerAction.IDLE,
                    actionTimer = 0f
                ),
                boss = b.copy(
                    x = nextBossX,
                    y = 0f,
                    vx = 0f,
                    vy = 0f,
                    facing = if (nextPlayerX >= nextBossX) 1f else -1f,
                    hurtFlashTimer = nextHurtFlash
                ),
                angel = state.angel.copy(
                    cloudArenaActive = false,
                    cloudBlend = 0f,
                    updraftIntensity = 0f,
                    invisible = false,
                    opacity = 1f
                )
            )
            triggerBossStagger(
                comboHitCount = 1,
                durationSec = BOSS_ULTIMATE_STAGGER_SEC,
                customCallout = GameStrings.calloutAngelCrashedStagger(language)
            )
        } else {
            state = state.copy(
                player = p.copy(
                    x = nextPlayerX,
                    y = nextPlayerY,
                    action = PlayerAction.CLOUD_ASCENT,
                    actionTimer = timer
                ),
                boss = b.copy(
                    x = nextBossX,
                    y = nextBossY,
                    actionTimer = timer,
                    hurtFlashTimer = nextHurtFlash
                ),
                angel = state.angel.copy(
                    cloudBlend = nextCloudBlend,
                    opacity = 1f,
                    invisible = false
                )
            )
        }
    }

    private fun startAngelFlightSwoop() = startAngelFlightSwoop(chainFollowup = false)

    private fun startAngelFlightSwoop(chainFollowup: Boolean) {
        val b = state.boss
        val p = state.player
        val inCloud = state.angel.cloudArenaActive
        val keepInvisible = !inCloud && b.phase == 2
        val nextChainRemaining = when {
            chainFollowup -> (state.angel.flightChainRemaining - 1).coerceAtLeast(0)
            state.hardMode && state.bossType == BossType.CELESTIAL_ANGEL -> 1 // Hard Mode: chains 2 consecutive flight swoops!
            else -> 0
        }

        if (state.bossType == BossType.CELESTIAL_ANGEL) {
            emitSound(CombatSoundEvent.AngelFlightCue)
        } else {
            emitSound(CombatSoundEvent.UnblockableWarning)
        }

        if (inCloud) {
            // Phase 3 Cloud Arena: Seraf is VISIBLE during flight swoops and attacks strictly along a cardinal axis:
            // - Horizontal flight (left/right) -> dodge UP or DOWN
            // - Vertical flight (top/bottom) -> dodge LEFT or RIGHT
            val isVertical = (((state.angel.cloudAttackToggle - 1).coerceAtLeast(0)) % 2 == 1)
            val startX: Float
            val startY: Float
            val targetX: Float
            val targetY: Float
            val faceDir: Float

            if (isVertical) {
                val fromTop = p.y < CLOUD_ARENA_CENTER_Y + 40f
                startX = p.x.coerceIn(-CLOUD_ARENA_HALF_WIDTH + 60f, CLOUD_ARENA_HALF_WIDTH - 60f)
                startY = if (fromTop) CLOUD_ARENA_MAX_Y + 35f else CLOUD_ARENA_MIN_Y - 25f
                targetX = startX
                targetY = if (fromTop) CLOUD_ARENA_MIN_Y - 35f else CLOUD_ARENA_MAX_Y + 45f
                faceDir = if (p.x >= b.x) 1f else -1f
            } else {
                val flankSign = if (p.x >= 0f) -1f else 1f
                startX = (p.x + flankSign * 540f).coerceIn(-CLOUD_ARENA_HALF_WIDTH + 30f, CLOUD_ARENA_HALF_WIDTH - 30f)
                startY = p.y.coerceIn(CLOUD_ARENA_MIN_Y + 12f, CLOUD_ARENA_MAX_Y - 12f)
                targetX = (p.x - flankSign * 540f).coerceIn(-CLOUD_ARENA_HALF_WIDTH + 20f, CLOUD_ARENA_HALF_WIDTH - 20f)
                targetY = startY
                faceDir = if (targetX >= startX) 1f else -1f
            }

            state = state.copy(
                boss = b.copy(
                    x = startX,
                    y = startY,
                    facing = faceDir,
                    vx = 0f,
                    action = BossAction.ANGEL_FLIGHT_SWOOP,
                    actionTimer = 0f,
                    actionDuration = ANGEL_FLIGHT_TELEGRAPH_CLOUD_SEC + 0.36f + 0.34f,
                    hitEvaluated = false,
                    lastSpecialId = CelestialAngelBoss.ID_CELESTIAL_FLIGHT_SWOOP
                ),
                angel = state.angel.copy(
                    invisible = false,
                    opacity = 1f,
                    distantFlickerTimer = 0f,
                    flightPhase = AngelFlightPhase.WINDUP,
                    flightAxisVertical = isVertical,
                    flightTimer = 0f,
                    flightTelegraphDur = ANGEL_FLIGHT_TELEGRAPH_CLOUD_SEC,
                    flightDashDur = 0.36f,
                    flightRecoveryDur = 0.34f,
                    flightStartX = startX,
                    flightStartY = startY,
                    flightTargetX = targetX,
                    flightTargetY = targetY,
                    flightAimX = p.x,
                    flightAimY = p.y,
                    flightHitPlayer = false,
                    flightDodgedByPlayer = false,
                    flightCuePlayed = true,
                    flightChainRemaining = nextChainRemaining
                )
            )
        } else {
            // Phase 1 (visible) & Phase 2 (strictly invisible, audio-only!): longer windup duck-requiring flight swoop with mid-air auto-aim!
            val side = if (b.x >= p.x) 1f else -1f
            val startX = (p.x + side * max(265f, abs(b.x - p.x))).coerceIn(-ARENA_HALF_WIDTH + 20f, ARENA_HALF_WIDTH - 20f)
            val targetX = (p.x - side * 255f).coerceIn(-ARENA_HALF_WIDTH + 24f, ARENA_HALF_WIDTH - 24f)
            val startY = 114f
            val faceDir = if (p.x >= startX) 1f else -1f

            state = state.copy(
                boss = b.copy(
                    x = startX,
                    y = b.y,
                    facing = faceDir,
                    vx = 0f,
                    action = BossAction.ANGEL_FLIGHT_SWOOP,
                    actionTimer = 0f,
                    actionDuration = ANGEL_FLIGHT_TELEGRAPH_GROUND_SEC + 0.36f + 0.24f,
                    hitEvaluated = false,
                    lastSpecialId = CelestialAngelBoss.ID_CELESTIAL_FLIGHT_SWOOP
                ),
                angel = state.angel.copy(
                    invisible = keepInvisible,
                    opacity = if (keepInvisible) 0f else 1f,
                    distantFlickerTimer = 0f,
                    flightPhase = AngelFlightPhase.WINDUP,
                    flightAxisVertical = false,
                    flightTimer = 0f,
                    flightTelegraphDur = ANGEL_FLIGHT_TELEGRAPH_GROUND_SEC,
                    flightDashDur = 0.36f,
                    flightRecoveryDur = 0.24f,
                    flightStartX = startX,
                    flightStartY = startY,
                    flightTargetX = targetX,
                    flightTargetY = startY,
                    flightAimX = p.x,
                    flightAimY = startY,
                    flightHitPlayer = false,
                    flightDodgedByPlayer = false,
                    flightCuePlayed = true,
                    flightChainRemaining = nextChainRemaining
                )
            )
        }
    }

    private fun pointToSegmentDistance(
        px: Float,
        py: Float,
        ax: Float,
        ay: Float,
        bx: Float,
        by: Float
    ): Float {
        val abx = bx - ax
        val aby = by - ay
        val abLenSq = abx * abx + aby * aby
        if (abLenSq <= 0.0001f) return hypot(px - ax, py - ay)
        val t = (((px - ax) * abx + (py - ay) * aby) / abLenSq).coerceIn(0f, 1f)
        val cx = ax + abx * t
        val cy = ay + aby * t
        return hypot(px - cx, py - cy)
    }

    private fun updateBossAngelFlightSwoop(dt: Float, nextHurtFlash: Float) {
        val b = state.boss
        val p = state.player
        val a = state.angel
        val inCloud = a.cloudArenaActive
        val timer = a.flightTimer + dt

        when (a.flightPhase) {
            AngelFlightPhase.WINDUP -> {
                val t = (timer / a.flightTelegraphDur.coerceAtLeast(0.01f)).coerceIn(0f, 1f)
                var startX = a.flightStartX
                var startY = a.flightStartY
                var aimX = a.flightAimX
                var aimY = a.flightAimY
                var targetX = a.flightTargetX
                var targetY = a.flightTargetY

                if (inCloud && t < 0.52f) {
                    // Track player along the perpendicular axis during early windup, then lock the cardinal corridor so 4-way dodge is fair!
                    aimX = p.x
                    aimY = p.y
                    if (a.flightAxisVertical) {
                        val alignedX = p.x.coerceIn(-CLOUD_ARENA_HALF_WIDTH + 60f, CLOUD_ARENA_HALF_WIDTH - 60f)
                        startX = alignedX
                        targetX = alignedX
                    } else {
                        val alignedY = p.y.coerceIn(CLOUD_ARENA_MIN_Y + 12f, CLOUD_ARENA_MAX_Y - 12f)
                        startY = alignedY
                        targetY = alignedY
                    }
                }
                val nextY = if (inCloud) startY else (startY * (1f - (1f - t) * (1f - t)))

                if (timer >= a.flightTelegraphDur) {
                    emitSound(CombatSoundEvent.FlyingKickWhoosh)
                    state = state.copy(
                        boss = b.copy(
                            x = startX,
                            y = startY,
                            facing = if (a.flightAxisVertical) b.facing else if (targetX >= startX) 1f else -1f,
                            actionTimer = b.actionTimer + dt,
                            hurtFlashTimer = nextHurtFlash
                        ),
                        angel = a.copy(
                            flightPhase = AngelFlightPhase.DASHING,
                            flightTimer = 0f,
                            flightStartX = startX,
                            flightStartY = startY,
                            flightAimX = aimX,
                            flightAimY = aimY,
                            flightTargetX = targetX,
                            flightTargetY = targetY
                        )
                    )
                } else {
                    state = state.copy(
                        boss = b.copy(
                            x = startX,
                            y = nextY,
                            facing = if (p.x >= startX) 1f else -1f,
                            actionTimer = b.actionTimer + dt,
                            hurtFlashTimer = nextHurtFlash
                        ),
                        angel = a.copy(
                            flightTimer = timer,
                            flightStartX = startX,
                            flightStartY = startY,
                            flightAimX = aimX,
                            flightAimY = aimY,
                            flightTargetX = targetX,
                            flightTargetY = targetY
                        )
                    )
                }
            }

            AngelFlightPhase.DASHING -> {
                val prevX = b.x
                val prevY = b.y
                val t = (timer / a.flightDashDur.coerceAtLeast(0.01f)).coerceIn(0f, 1f)
                val eased = t * (2f - t)
                val nextX = a.flightStartX + (a.flightTargetX - a.flightStartX) * eased
                // Ground Phase 1/2: AUTO-AIM upward in mid-air if player jumps so jumping NEVER avoids the swoop!
                val nextY = if (inCloud) {
                    a.flightStartY + (a.flightTargetY - a.flightStartY) * eased
                } else {
                    if (p.y > 12f && !a.flightHitPlayer) {
                        val desiredAirY = (p.y + 38f).coerceAtLeast(a.flightStartY)
                        b.y + (desiredAirY - b.y) * (dt * 18f).coerceIn(0f, 1f)
                    } else {
                        a.flightStartY
                    }
                }

                var hitPlayer = a.flightHitPlayer
                var dodged = a.flightDodgedByPlayer

                if (!hitPlayer) {
                    if (inCloud) {
                        // Phase 3 Cloud Arena: Horizontal flight -> Up/Down dodge; Vertical flight -> Left/Right dodge!
                        val segDist = pointToSegmentDistance(
                            px = p.x,
                            py = p.y + 52f,
                            ax = prevX,
                            ay = prevY + 52f,
                            bx = nextX,
                            by = nextY + 52f
                        )
                        if (segDist <= 62f) {
                            val perpendicularDodge = if (a.flightAxisVertical) {
                                p.action == PlayerAction.DODGE_LEFT || p.action == PlayerAction.DODGE_RIGHT
                            } else {
                                p.action == PlayerAction.DODGE_UP || p.action == PlayerAction.DODGE_DOWN
                            }
                            if (p.iFramesTimer > 0f && perpendicularDodge) {
                                if (!dodged) {
                                    dodged = true
                                    spawnCallout(GameStrings.calloutDodge(language), p.x, p.y + 188f, Color(0xFFFFF0A8), 1.05f)
                                    state = state.copy(stats = state.stats.copy(dodges = state.stats.dodges + 1))
                                }
                            } else {
                                hitPlayer = true
                                val dir = if (nextX >= prevX) 1f else -1f
                                applyDamageToPlayer(25, dir, knockdownStun = false)
                                spawnHitSparks(p.x, p.y + 92f, Color(0xFFF5C842), 20)
                            }
                        }
                    } else {
                        // Phase 1 & 2 Ground Arena: swept X-segment check; ONLY grounded CROUCH avoids it!
                        val segMinX = min(prevX, nextX) - 52f
                        val segMaxX = max(prevX, nextX) + 52f
                        if (p.x in segMinX..segMaxX) {
                            val isGroundedCrouch = p.action == PlayerAction.CROUCH && p.y <= 10f
                            if (isGroundedCrouch) {
                                if (!dodged) {
                                    dodged = true
                                    spawnHitSparks(p.x, 96f, Color(0xFFFFF4C2), 10)
                                    spawnCallout(GameStrings.calloutDodge(language), p.x, 165f, Color(0xFFFFF0A8), 1.05f)
                                    state = state.copy(stats = state.stats.copy(dodges = state.stats.dodges + 1))
                                }
                            } else {
                                // Standing, jumping (auto-aimed in mid-air!), or dodging -> direct hit!
                                hitPlayer = true
                                val dir = if (nextX >= prevX) 1f else -1f
                                applyDamageToPlayer(25, dir, knockdownStun = true)
                                spawnHitSparks(p.x, p.y + 104f, Color(0xFFF5C842), 22)
                            }
                        }
                    }
                }

                // Golden-white wing trail particles while visible
                if (!a.invisible && rng.nextFloat() < 0.72f) {
                    spawnHitSparks(nextX, nextY + 95f, if (rng.nextBoolean()) Color(0xFFFFFCF0) else Color(0xFFF5C842), 1)
                }

                if (timer >= a.flightDashDur) {
                    state = state.copy(
                        boss = state.boss.copy(
                            x = nextX,
                            y = nextY,
                            facing = if (p.x >= nextX) 1f else -1f,
                            actionTimer = b.actionTimer + dt,
                            hurtFlashTimer = nextHurtFlash
                        ),
                        angel = state.angel.copy(
                            flightPhase = AngelFlightPhase.RECOVERY,
                            flightTimer = 0f,
                            flightHitPlayer = hitPlayer,
                            flightDodgedByPlayer = dodged
                        )
                    )
                } else {
                    state = state.copy(
                        boss = state.boss.copy(
                            x = nextX,
                            y = nextY,
                            actionTimer = b.actionTimer + dt,
                            hurtFlashTimer = nextHurtFlash
                        ),
                        angel = state.angel.copy(
                            flightTimer = timer,
                            flightHitPlayer = hitPlayer,
                            flightDodgedByPlayer = dodged
                        )
                    )
                }
            }

            AngelFlightPhase.RECOVERY, AngelFlightPhase.NONE -> {
                val t = (timer / a.flightRecoveryDur.coerceAtLeast(0.01f)).coerceIn(0f, 1f)
                val nextY = if (inCloud) b.y else b.y * (1f - t)
                if (timer >= a.flightRecoveryDur) {
                    if (a.flightChainRemaining > 0) {
                        state = state.copy(
                            angel = state.angel.copy(
                                cloudAttackToggle = state.angel.cloudAttackToggle + 1
                            )
                        )
                        startAngelFlightSwoop(chainFollowup = true)
                    } else {
                        state = state.copy(
                            boss = state.boss.copy(y = if (inCloud) b.y else 0f),
                            angel = state.angel.copy(flightPhase = AngelFlightPhase.NONE, flightTimer = 0f, flightChainRemaining = 0)
                        )
                        finishBossPattern(if (inCloud) 0.24f else 0.14f)
                    }
                } else {
                    state = state.copy(
                        boss = state.boss.copy(
                            y = nextY,
                            facing = if (p.x >= b.x) 1f else -1f,
                            actionTimer = b.actionTimer + dt,
                            hurtFlashTimer = nextHurtFlash
                        ),
                        angel = state.angel.copy(flightTimer = timer)
                    )
                }
            }
        }
    }

    // ------------------------------------------------------------------------
    // BOSS 5: KOZMİK VARLIK (ASTRALİS) — PHASE 3 GIANT STOMP, PHASE 4 CRIMSON
    // LASER MAZE & PHASE 5 RANDOM DIMENSIONAL RIFT GAUNTLET -> 10s STAGGER
    // ------------------------------------------------------------------------

    private fun effectiveAttackBossType(): BossType =
        if (state.bossType == BossType.COSMIC_ENTITY && state.cosmic.riftActive) {
            state.cosmic.riftCurrentBoss ?: BossType.COSMIC_ENTITY
        } else {
            state.bossType
        }

    private fun updateCosmicPhaseSlowMo(realDt: Float) {
        if (state.bossType != BossType.COSMIC_ENTITY) return
        val c = state.cosmic
        if (c.phaseSlowMoDuration <= 0f) return
        val nextTimer = c.phaseSlowMoTimer + realDt
        val dur = c.phaseSlowMoDuration.coerceAtLeast(0.01f)
        val t = (nextTimer / dur).coerceIn(0f, 1f)

        val nextScale = if (c.starfallActive && c.giantScale > 1.16f) {
            val shrinkP = (t / 0.72f).coerceIn(0f, 1f)
            val eased = 1f - (1f - shrinkP) * (1f - shrinkP)
            c.giantScale + (1.15f - c.giantScale) * eased
        } else {
            c.giantScale
        }

        if (nextTimer >= dur) {
            state = state.copy(
                timeScale = 1f,
                slowMoOverlayAlpha = 0f,
                cosmic = c.copy(
                    giantScale = if (c.starfallActive) 1.15f else c.giantScale,
                    phaseSlowMoTimer = 0f,
                    phaseSlowMoDuration = 0f
                )
            )
        } else {
            val nextTimeScale = when {
                t < 0.70f -> 0.25f
                else -> 0.25f + 0.75f * ((t - 0.70f) / 0.30f).coerceIn(0f, 1f)
            }
            val nextSlowMoAlpha = when {
                t < 0.70f -> 0.46f * (1f - t * 0.20f)
                else -> 0.36f * (1f - ((t - 0.70f) / 0.30f).coerceIn(0f, 1f))
            }
            state = state.copy(
                timeScale = nextTimeScale,
                slowMoOverlayAlpha = nextSlowMoAlpha,
                cosmic = c.copy(
                    giantScale = nextScale,
                    phaseSlowMoTimer = nextTimer
                )
            )
        }
    }

    private fun startCosmicGiantGrow() {
        val b = state.boss
        val p = state.player
        val dir = if (p.x >= b.x) 1f else -1f
        emitSound(CombatSoundEvent.SlowMoTrigger)
        emitSound(CombatSoundEvent.CosmicGiantGrow)
        spawnHitSparks(b.x, 140f, Color(0xFF9DEFFF), 36)
        spawnDustBurst(b.x, 8f, 24)
        state = state.copy(
            pendingImpacts = emptyList(),
            shockwaves = emptyList(),
            beam = ArcaneBeamState(),
            timeScale = 0.25f,
            slowMoOverlayAlpha = 0.48f,
            phase2BannerTimer = 2.85f,
            phaseBannerTitle = GameStrings.bannerPhase3CosmicTitle(language),
            phaseBannerSubtitle = GameStrings.bannerPhase3CosmicSub(language),
            boss = b.copy(
                phase = 3,
                y = 0f,
                vx = 0f,
                vy = 0f,
                facing = dir,
                action = BossAction.COSMIC_GIANT_GROW,
                actionTimer = 0f,
                actionDuration = COSMIC_GIANT_GROW_SEC,
                activePattern = null,
                telegraphGlintAlpha = 0f,
                dangerWarningAlpha = 1f
            ),
            cosmic = state.cosmic.copy(
                phase3Triggered = true,
                giantScale = 1f,
                giantStompCount = 0,
                giantStompsBeforeBreather = rng.nextInt(4, 6),
                giantStompStage = SkyLeapStage.CROUCH,
                giantTargetX = p.x,
                giantStompHitPlayer = false,
                giantHandSlamStage = 0,
                giantHandSlamRemaining = 0,
                giantHandSlamDoneInCycle = false,
                giantHandSlamTargetX = p.x,
                phaseSlowMoTimer = 0f,
                phaseSlowMoDuration = 0f
            ),
            camera = state.camera.copy(shakeIntensity = 24f)
        )
    }

    private fun updateBossCosmicGiantGrow(realDt: Float, nextHurtFlash: Float) {
        val b = state.boss
        val timer = b.actionTimer + realDt
        val dur = b.actionDuration.coerceAtLeast(0.01f)
        val t = (timer / dur).coerceIn(0f, 1f)
        // Smooth gradual S-curve (smootherstep) in deep slow-motion so Astralis NEVER pops huge suddenly!
        val eased = t * t * t * (t * (t * 6f - 15f) + 10f)
        val scale = 1f + (COSMIC_GIANT_SCALE - 1f) * eased

        val nextTimeScale = when {
            t < 0.80f -> 0.22f
            else -> 0.22f + 0.78f * ((t - 0.80f) / 0.20f).coerceIn(0f, 1f)
        }
        val nextSlowMoAlpha = when {
            t < 0.80f -> 0.50f * (1f - t * 0.20f)
            else -> 0.40f * (1f - ((t - 0.80f) / 0.20f).coerceIn(0f, 1f))
        }

        if (rng.nextFloat() < 0.45f) {
            spawnHitSparks(
                b.x + (rng.nextFloat() - 0.5f) * 140f * scale * 0.45f,
                40f + rng.nextFloat() * 160f * scale * 0.45f,
                if (rng.nextBoolean()) Color(0xFF8BEFFF) else ArcaneViolet,
                1
            )
        }

        if (timer >= dur) {
            state = state.copy(
                timeScale = 1f,
                slowMoOverlayAlpha = 0f,
                boss = b.copy(
                    actionTimer = 0f,
                    hurtFlashTimer = nextHurtFlash,
                    dangerWarningAlpha = 0f
                ),
                cosmic = state.cosmic.copy(giantScale = COSMIC_GIANT_SCALE)
            )
            startCosmicGiantStomp()
        } else {
            state = state.copy(
                timeScale = nextTimeScale,
                slowMoOverlayAlpha = nextSlowMoAlpha,
                boss = b.copy(
                    actionTimer = timer,
                    hurtFlashTimer = nextHurtFlash,
                    dangerWarningAlpha = 0.65f + 0.35f * sin(timer * 20f)
                ),
                cosmic = state.cosmic.copy(giantScale = scale)
            )
        }
    }

    private fun startCosmicGiantStomp() {
        val b = state.boss
        val p = state.player
        val dir = if (p.x >= b.x) 1f else -1f
        state = state.copy(
            boss = b.copy(
                facing = dir,
                action = BossAction.COSMIC_GIANT_STOMP,
                actionTimer = 0f,
                actionDuration = 0.11f,
                telegraphGlintAlpha = 0f,
                dangerWarningAlpha = 0.75f
            ),
            cosmic = state.cosmic.copy(
                giantScale = COSMIC_GIANT_SCALE,
                giantStompStage = SkyLeapStage.CROUCH,
                giantTargetX = p.x.coerceIn(-COSMIC_GIANT_ARENA_HALF_WIDTH + 110f, COSMIC_GIANT_ARENA_HALF_WIDTH - 110f),
                giantStompHitPlayer = false
            )
        )
    }

    private fun updateBossCosmicGiantStomp(dt: Float, nextHurtFlash: Float) {
        val b = state.boss
        val p = state.player
        val c = state.cosmic
        val timer = b.actionTimer + dt
        val maxX = COSMIC_GIANT_ARENA_HALF_WIDTH - 110f
        val apexHeight = 660f

        when (c.giantStompStage) {
            SkyLeapStage.CROUCH -> {
                val dur = 0.11f
                if (timer >= dur) {
                    emitSound(CombatSoundEvent.JumpWhoosh)
                    spawnDustBurst(b.x, 8f, 22)
                    state = state.copy(
                        boss = b.copy(
                            actionTimer = 0f,
                            y = 18f,
                            hurtFlashTimer = nextHurtFlash
                        ),
                        cosmic = c.copy(
                            giantStompStage = SkyLeapStage.ASCEND,
                            giantTargetX = p.x.coerceIn(-maxX, maxX)
                        )
                    )
                } else {
                    state = state.copy(
                        boss = b.copy(
                            actionTimer = timer,
                            facing = if (p.x >= b.x) 1f else -1f,
                            hurtFlashTimer = nextHurtFlash
                        )
                    )
                }
            }

            SkyLeapStage.ASCEND -> {
                val dur = 0.23f
                val t = (timer / dur).coerceIn(0f, 1f)
                val targetX = p.x.coerceIn(-maxX, maxX)
                val nextX = b.x + (targetX - b.x) * (dt * 6.8f).coerceIn(0f, 1f)
                val nextY = apexHeight * (1f - (1f - t) * (1f - t))
                if (timer >= dur) {
                    state = state.copy(
                        boss = b.copy(
                            x = nextX,
                            y = apexHeight,
                            actionTimer = 0f,
                            hurtFlashTimer = nextHurtFlash
                        ),
                        cosmic = c.copy(
                            giantStompStage = SkyLeapStage.APEX,
                            giantTargetX = targetX
                        )
                    )
                } else {
                    state = state.copy(
                        boss = b.copy(
                            x = nextX,
                            y = nextY,
                            actionTimer = timer,
                            hurtFlashTimer = nextHurtFlash
                        ),
                        cosmic = c.copy(giantTargetX = targetX)
                    )
                }
            }

            SkyLeapStage.APEX -> {
                val dur = 0.21f
                // Faster tracking during early apex, then lock targetX so player must react fast Left/Right!
                val lockedTarget = if (timer < 0.09f) p.x.coerceIn(-maxX, maxX) else c.giantTargetX
                val nextX = b.x + (lockedTarget - b.x) * (dt * 9.5f).coerceIn(0f, 1f)
                if (timer >= dur) {
                    state = state.copy(
                        boss = b.copy(
                            x = lockedTarget,
                            y = apexHeight,
                            actionTimer = 0f,
                            dangerWarningAlpha = 1f,
                            hurtFlashTimer = nextHurtFlash
                        ),
                        cosmic = c.copy(
                            giantStompStage = SkyLeapStage.SLAM,
                            giantTargetX = lockedTarget,
                            giantStompHitPlayer = false
                        )
                    )
                } else {
                    state = state.copy(
                        boss = b.copy(
                            x = nextX,
                            y = apexHeight + sin(timer * 22f) * 10f,
                            actionTimer = timer,
                            dangerWarningAlpha = 0.85f,
                            hurtFlashTimer = nextHurtFlash
                        ),
                        cosmic = c.copy(giantTargetX = lockedTarget)
                    )
                }
            }

            SkyLeapStage.SLAM -> {
                val dur = 0.13f
                val t = (timer / dur).coerceIn(0f, 1f)
                val nextY = apexHeight * (1f - t * t * t)
                if (timer >= dur) {
                    // GIANT STOMP TOUCHDOWN — crushing direct stomp impact!
                    emitSound(CombatSoundEvent.CosmicGiantStomp)
                    spawnDustBurst(c.giantTargetX, 12f, 40)
                    spawnHitSparks(c.giantTargetX, 26f, Color(0xFF9DEFFF), 26)

                    val distX = abs(p.x - c.giantTargetX)
                    var hitPlayer = c.giantStompHitPlayer
                    if (!hitPlayer && distX <= COSMIC_GIANT_STOMP_HALF_WIDTH && p.y < 125f && p.iFramesTimer <= 0f) {
                        hitPlayer = true
                        applyDamageToPlayer(
                            damage = 20,
                            knockbackDir = if (p.x >= c.giantTargetX) 1f else -1f,
                            knockdownStun = true,
                            knockdownDurationSec = COSMIC_PHASE3_KNOCKDOWN_STUN_SEC,
                            knockdownIFramesSec = COSMIC_PHASE3_KNOCKDOWN_IFRAMES_SEC
                        )
                    } else if (!hitPlayer && distX <= COSMIC_GIANT_STOMP_HALF_WIDTH + 260f) {
                        state = state.copy(stats = state.stats.copy(dodges = state.stats.dodges + 1))
                        if (state.worldTime - lastDodgeCalloutTime > 0.45f) {
                            lastDodgeCalloutTime = state.worldTime
                            spawnCallout(GameStrings.calloutDodgedCrush(language), p.x, 195f, SunsetPaleGold, 1.05f)
                        }
                    }

                    state = state.copy(
                        boss = state.boss.copy(
                            x = c.giantTargetX,
                            y = 0f,
                            facing = if (state.player.x >= c.giantTargetX) 1f else -1f,
                            actionTimer = 0f,
                            dangerWarningAlpha = 0f,
                            hurtFlashTimer = nextHurtFlash
                        ),
                        cosmic = state.cosmic.copy(
                            giantStompStage = SkyLeapStage.LANDED,
                            giantStompHitPlayer = hitPlayer
                        ),
                        camera = state.camera.copy(shakeIntensity = max(state.camera.shakeIntensity, 28f))
                    )
                } else {
                    state = state.copy(
                        boss = b.copy(
                            x = c.giantTargetX,
                            y = nextY,
                            actionTimer = timer,
                            dangerWarningAlpha = 1f,
                            hurtFlashTimer = nextHurtFlash
                        )
                    )
                }
            }

            SkyLeapStage.LANDED -> {
                val dur = if (state.hardMode) 0.10f else 0.14f
                if (timer >= dur) {
                    val nextCount = c.giantStompCount + 1
                    val shouldHandSlam = if (state.hardMode) {
                        nextCount == 2 || nextCount == 4
                    } else {
                        !c.giantHandSlamDoneInCycle && ((nextCount == 2 && rng.nextFloat() < 0.55f) || nextCount == 3)
                    }
                    if (shouldHandSlam) {
                        state = state.copy(cosmic = c.copy(giantStompCount = nextCount))
                        startCosmicGiantHandSlam()
                    } else if (nextCount >= c.giantStompsBeforeBreather) {
                        // Shorter urgent panting breather window on the ground!
                        state = state.copy(
                            boss = b.copy(
                                action = BossAction.COSMIC_GIANT_BREATHER,
                                actionTimer = 0f,
                                actionDuration = if (state.hardMode) HARD_MODE_GIANT_BREATHER_SEC else COSMIC_GIANT_BREATHER_SEC,
                                facing = if (p.x >= b.x) 1f else -1f,
                                dangerWarningAlpha = 0f,
                                hurtFlashTimer = nextHurtFlash
                            ),
                            cosmic = c.copy(
                                giantStompCount = 0,
                                giantStompsBeforeBreather = if (state.hardMode) rng.nextInt(5, 8) else rng.nextInt(4, 6),
                                giantStompStage = SkyLeapStage.LANDED,
                                giantHandSlamDoneInCycle = false
                            )
                        )
                    } else {
                        state = state.copy(
                            cosmic = c.copy(giantStompCount = nextCount)
                        )
                        startCosmicGiantStomp()
                    }
                } else {
                    state = state.copy(
                        boss = b.copy(
                            actionTimer = timer,
                            hurtFlashTimer = nextHurtFlash
                        )
                    )
                }
            }
        }
    }

    private fun startCosmicGiantHandSlam() {
        val b = state.boss
        val p = state.player
        val dir = if (p.x >= b.x) 1f else -1f
        val maxX = COSMIC_GIANT_ARENA_HALF_WIDTH - 110f
        val slamX = (b.x + dir * 190f).coerceIn(-maxX, maxX)
        val slamCount = if (state.hardMode) rng.nextInt(2, 4) else if (rng.nextFloat() < 0.45f) 2 else 1

        emitSound(CombatSoundEvent.UnblockableWarning)
        state = state.copy(
            boss = b.copy(
                facing = dir,
                y = 0f,
                action = BossAction.COSMIC_GIANT_HAND_SLAM,
                actionTimer = 0f,
                actionDuration = 0.42f,
                telegraphGlintAlpha = 0f,
                dangerWarningAlpha = 1f
            ),
            cosmic = state.cosmic.copy(
                giantScale = COSMIC_GIANT_SCALE,
                giantHandSlamStage = 0,
                giantHandSlamRemaining = slamCount,
                giantHandSlamDoneInCycle = true,
                giantHandSlamTargetX = slamX
            )
        )
    }

    private fun updateBossCosmicGiantHandSlam(dt: Float, nextHurtFlash: Float) {
        val b = state.boss
        val p = state.player
        val c = state.cosmic
        val timer = b.actionTimer + dt
        val maxX = COSMIC_GIANT_ARENA_HALF_WIDTH - 110f

        when (c.giantHandSlamStage) {
            0 -> {
                // Stage 0: Pause on ground & raise colossal fist high overhead (0.42s readable telegraph)
                val dur = 0.42f
                val slamX = (b.x + b.facing * 190f).coerceIn(-maxX, maxX)
                if (timer >= dur) {
                    emitSound(CombatSoundEvent.CosmicSwordSwing)
                    state = state.copy(
                        boss = b.copy(
                            actionTimer = 0f,
                            dangerWarningAlpha = 1f,
                            hurtFlashTimer = nextHurtFlash
                        ),
                        cosmic = c.copy(
                            giantHandSlamStage = 1,
                            giantHandSlamTargetX = slamX
                        )
                    )
                } else {
                    state = state.copy(
                        boss = b.copy(
                            actionTimer = timer,
                            dangerWarningAlpha = 0.72f + 0.28f * sin(timer * 28f),
                            hurtFlashTimer = nextHurtFlash
                        ),
                        cosmic = c.copy(giantHandSlamTargetX = slamX)
                    )
                }
            }

            1 -> {
                // Stage 1: Rapid colossal fist slam onto the ground -> launches twin wide cosmic shockwaves!
                val dur = 0.13f
                if (timer >= dur) {
                    val slamX = c.giantHandSlamTargetX
                    emitSound(CombatSoundEvent.ShockwaveSlam)
                    emitSound(CombatSoundEvent.CosmicGiantStomp)
                    spawnDustBurst(slamX, 12f, 38)
                    spawnHitSparks(slamX, 26f, Color(0xFF8BEFFF), 28)
                    spawnHitSparks(slamX, 22f, SunsetGold, 18)

                    val waveSpeed = 760f
                    val leftWave = Shockwave(id = nextId++, x = slamX - 34f, vx = -waveSpeed, width = 76f, height = 88f, life = 2.6f, maxLife = 2.6f)
                    val rightWave = Shockwave(id = nextId++, x = slamX + 34f, vx = waveSpeed, width = 76f, height = 88f, life = 2.6f, maxLife = 2.6f)

                    if (abs(p.x - slamX) < 120f && p.y < 95f && p.iFramesTimer <= 0f) {
                        applyDamageToPlayer(
                            damage = 22,
                            knockbackDir = if (p.x >= slamX) 1f else -1f,
                            knockdownStun = true,
                            knockdownDurationSec = COSMIC_PHASE3_KNOCKDOWN_STUN_SEC,
                            knockdownIFramesSec = COSMIC_PHASE3_KNOCKDOWN_IFRAMES_SEC
                        )
                    }

                    state = state.copy(
                        boss = state.boss.copy(
                            actionTimer = 0f,
                            dangerWarningAlpha = 0f,
                            hurtFlashTimer = nextHurtFlash
                        ),
                        cosmic = state.cosmic.copy(giantHandSlamStage = 2),
                        shockwaves = state.shockwaves + leftWave + rightWave,
                        camera = state.camera.copy(shakeIntensity = max(state.camera.shakeIntensity, 28f))
                    )
                } else {
                    state = state.copy(
                        boss = b.copy(
                            actionTimer = timer,
                            dangerWarningAlpha = 1f,
                            hurtFlashTimer = nextHurtFlash
                        )
                    )
                }
            }

            else -> {
                // Stage 2: Brief recovery -> optional second hand slam or resume fast giant stomps!
                val hasMore = c.giantHandSlamRemaining > 1
                val dur = if (hasMore) 0.34f else 0.24f
                if (timer >= dur) {
                    if (hasMore) {
                        val dir = if (p.x >= b.x) 1f else -1f
                        val slamX = (b.x + dir * 190f).coerceIn(-maxX, maxX)
                        emitSound(CombatSoundEvent.UnblockableWarning)
                        state = state.copy(
                            boss = b.copy(
                                facing = dir,
                                actionTimer = 0f,
                                dangerWarningAlpha = 1f,
                                hurtFlashTimer = nextHurtFlash
                            ),
                            cosmic = c.copy(
                                giantHandSlamStage = 0,
                                giantHandSlamRemaining = c.giantHandSlamRemaining - 1,
                                giantHandSlamTargetX = slamX
                            )
                        )
                    } else {
                        startCosmicGiantStomp()
                    }
                } else {
                    state = state.copy(
                        boss = b.copy(
                            actionTimer = timer,
                            hurtFlashTimer = nextHurtFlash
                        )
                    )
                }
            }
        }
    }

    private fun updateBossCosmicGiantBreather(dt: Float, nextHurtFlash: Float) {
        val b = state.boss
        val timer = b.actionTimer + dt
        if (rng.nextFloat() < 0.25f) {
            spawnDustBurst(b.x + (rng.nextFloat() - 0.5f) * 140f, 12f, 2)
        }
        if (timer >= b.actionDuration) {
            startCosmicGiantStomp()
        } else {
            state = state.copy(
                boss = b.copy(
                    actionTimer = timer,
                    facing = if (state.player.x >= b.x) 1f else -1f,
                    hurtFlashTimer = nextHurtFlash
                )
            )
        }
    }

    private fun pickCosmicGiantSwordWindupSec(prevSec: Float): Float {
        // Random unpredictable delay across ~1.0s, 1.5s, 2.0s, 2.5s every single playthrough & strike!
        val anchors = listOf(1.02f, 1.48f, 1.98f, 2.46f)
        val candidates = anchors.filter { abs(it - prevSec) >= 0.32f }.ifEmpty { anchors }
        val base = candidates[rng.nextInt(candidates.size)]
        val jitter = (rng.nextFloat() * 2f - 1f) * 0.14f
        return (base + jitter).coerceIn(COSMIC_GIANT_SWORD_MIN_WINDUP_SEC, COSMIC_GIANT_SWORD_MAX_WINDUP_SEC)
    }

    private fun startCosmicGiantSwordFinale() {
        val b = state.boss
        val p = state.player
        val dir = if (p.x >= b.x) 1f else -1f
        val totalStrikes = if (state.hardMode) rng.nextInt(5, 7) else rng.nextInt(4, 6)
        val idealSide = if (b.x >= p.x) 1f else -1f
        val maxX = COSMIC_GIANT_ARENA_HALF_WIDTH - 140f
        val drawX = (p.x + idealSide * 340f).coerceIn(-maxX, maxX)

        emitSound(CombatSoundEvent.CosmicGiantGrow)
        emitSound(CombatSoundEvent.CosmicSwordSwing)
        spawnHitSparks(drawX, 260f, Color(0xFF8BEFFF), 36)
        spawnHitSparks(drawX, 240f, SunsetGold, 24)
        spawnCallout(GameStrings.calloutGiantSwordDraw(language), p.x, 224f, SunsetGold, 1.24f)

        state = state.copy(
            pendingImpacts = emptyList(),
            shockwaves = emptyList(),
            beam = ArcaneBeamState(),
            boss = b.copy(
                x = drawX,
                y = 0f,
                vx = 0f,
                vy = 0f,
                facing = if (p.x >= drawX) 1f else -1f,
                action = BossAction.COSMIC_GIANT_SWORD_FINALE,
                actionTimer = 0f,
                actionDuration = COSMIC_GIANT_SWORD_DRAW_SEC,
                activePattern = null,
                telegraphGlintAlpha = 0.85f,
                dangerWarningAlpha = 0f,
                comboParriedCount = 0
            ),
            cosmic = state.cosmic.copy(
                giantScale = COSMIC_GIANT_SCALE,
                giantSwordFinaleTriggered = true,
                giantSwordStage = CosmicGiantSwordStage.DRAW,
                giantSwordStageTimer = 0f,
                giantSwordWindupDuration = 1.5f,
                giantSwordStrikesDone = 0,
                giantSwordTotalStrikes = totalStrikes,
                giantSwordHitEvaluated = false,
                giantSwordLastWindupSec = 0f,
                giantSwordObservedWindups = emptyList()
            ),
            camera = state.camera.copy(shakeIntensity = max(state.camera.shakeIntensity, 20f))
        )
    }

    private fun updateBossCosmicGiantSwordFinale(dt: Float, nextHurtFlash: Float) {
        val b = state.boss
        val p = state.player
        val c = state.cosmic
        val timer = c.giantSwordStageTimer + dt
        val maxX = COSMIC_GIANT_ARENA_HALF_WIDTH - 140f

        when (c.giantSwordStage) {
            CosmicGiantSwordStage.DRAW -> {
                val dur = COSMIC_GIANT_SWORD_DRAW_SEC
                val dirToPlayer = if (p.x >= b.x) 1f else -1f
                if (rng.nextFloat() < 0.45f) {
                    spawnHitSparks(b.x + dirToPlayer * 120f, 220f + rng.nextFloat() * 180f, Color(0xFF8BEFFF), 2)
                }
                if (timer >= dur) {
                    val firstWindup = pickCosmicGiantSwordWindupSec(0f)
                    state = state.copy(
                        boss = b.copy(
                            facing = dirToPlayer,
                            actionTimer = 0f,
                            actionDuration = firstWindup,
                            telegraphGlintAlpha = 0f,
                            dangerWarningAlpha = 0f,
                            hurtFlashTimer = nextHurtFlash
                        ),
                        cosmic = c.copy(
                            giantSwordStage = CosmicGiantSwordStage.WINDUP,
                            giantSwordStageTimer = 0f,
                            giantSwordWindupDuration = firstWindup,
                            giantSwordHitEvaluated = false,
                            giantSwordLastWindupSec = firstWindup,
                            giantSwordObservedWindups = c.giantSwordObservedWindups + firstWindup
                        )
                    )
                } else {
                    state = state.copy(
                        boss = b.copy(
                            facing = dirToPlayer,
                            actionTimer = timer,
                            telegraphGlintAlpha = (1f - timer / dur).coerceIn(0f, 1f) * 0.85f,
                            hurtFlashTimer = nextHurtFlash
                        ),
                        cosmic = c.copy(giantSwordStageTimer = timer)
                    )
                }
            }

            CosmicGiantSwordStage.WINDUP -> {
                // Long, tense random windup (1.0–2.55s): draws colossal greatsword deeper and deeper back!
                val dur = c.giantSwordWindupDuration.coerceAtLeast(COSMIC_GIANT_SWORD_MIN_WINDUP_SEC)
                val side = if (b.x >= p.x) 1f else -1f
                val targetX = (p.x + side * 340f).coerceIn(-maxX, maxX)
                val nextX = b.x + (targetX - b.x) * (dt * 4.5f).coerceIn(0f, 1f)
                val dirToPlayer = if (p.x >= nextX) 1f else -1f

                if (rng.nextFloat() < 0.30f) {
                    spawnHitSparks(
                        nextX - dirToPlayer * 150f + (rng.nextFloat() - 0.5f) * 140f,
                        320f + rng.nextFloat() * 260f,
                        if (rng.nextBoolean()) Color(0xFF8BEFFF) else SunsetGold,
                        1
                    )
                }

                if (timer >= dur) {
                    // SUDDEN ULTRA-FAST REFLEX SNAP STRIKE!
                    emitSound(CombatSoundEvent.CosmicSwordSwing)
                    emitSound(CombatSoundEvent.BossSwing)
                    spawnHitSparks(nextX + dirToPlayer * 60f, 380f, SunsetGold, 16)
                    state = state.copy(
                        boss = b.copy(
                            x = nextX,
                            facing = dirToPlayer,
                            actionTimer = 0f,
                            actionDuration = COSMIC_GIANT_SWORD_STRIKE_SEC,
                            telegraphGlintAlpha = 1f,
                            dangerWarningAlpha = 0f,
                            hurtFlashTimer = nextHurtFlash
                        ),
                        cosmic = c.copy(
                            giantSwordStage = CosmicGiantSwordStage.STRIKE,
                            giantSwordStageTimer = 0f,
                            giantSwordHitEvaluated = false
                        )
                    )
                } else {
                    state = state.copy(
                        boss = b.copy(
                            x = nextX,
                            facing = dirToPlayer,
                            actionTimer = timer,
                            telegraphGlintAlpha = 0f,
                            hurtFlashTimer = nextHurtFlash
                        ),
                        cosmic = c.copy(giantSwordStageTimer = timer)
                    )
                }
            }

            CosmicGiantSwordStage.STRIKE -> {
                val dur = COSMIC_GIANT_SWORD_STRIKE_SEC
                val progress = (timer / dur).coerceIn(0f, 1f)
                val curved = progress * progress * progress

                // Dramatic colossal galactic blade slash arc trail
                val pivotX = b.x + b.facing * 90f
                val pivotY = 460f
                val angle = -1.75f + curved * 3.15f
                val tipRad = 680f
                val baseRad = 220f
                val trailPoint = SlashTrailPoint(
                    x = pivotX + b.facing * cos(angle) * tipRad,
                    y = (pivotY - sin(angle) * tipRad).coerceAtLeast(8f),
                    baseX = pivotX + b.facing * cos(angle) * baseRad,
                    baseY = (pivotY - sin(angle) * baseRad).coerceAtLeast(4f),
                    life = 0.16f,
                    maxLife = 0.16f,
                    color = Color(0xFF7BE8FF)
                )
                state = state.copy(bossTrail = (state.bossTrail + trailPoint).takeLast(22))

                var evaluated = c.giantSwordHitEvaluated
                if (!evaluated && progress >= COSMIC_GIANT_SWORD_IMPACT_NORM) {
                    evaluated = true
                    evaluateCosmicGiantSwordImpact(b.x, b.facing)
                }

                if (timer >= dur) {
                    val impactX = (b.x + b.facing * 260f).coerceIn(-maxX, maxX)
                    emitSound(CombatSoundEvent.CosmicGiantStomp)
                    spawnDustBurst(impactX, 10f, 30)
                    spawnHitSparks(impactX, 24f, Color(0xFF8BEFFF), 22)
                    state = state.copy(
                        boss = state.boss.copy(
                            actionTimer = 0f,
                            actionDuration = COSMIC_GIANT_SWORD_RECOVERY_SEC,
                            telegraphGlintAlpha = 0f,
                            hurtFlashTimer = nextHurtFlash
                        ),
                        cosmic = state.cosmic.copy(
                            giantSwordStage = CosmicGiantSwordStage.RECOVERY,
                            giantSwordStageTimer = 0f,
                            giantSwordStrikesDone = c.giantSwordStrikesDone + 1,
                            giantSwordHitEvaluated = true
                        ),
                        camera = state.camera.copy(shakeIntensity = max(state.camera.shakeIntensity, 22f))
                    )
                } else {
                    state = state.copy(
                        boss = state.boss.copy(
                            actionTimer = timer,
                            telegraphGlintAlpha = (1f - progress).coerceIn(0f, 1f),
                            hurtFlashTimer = nextHurtFlash
                        ),
                        cosmic = state.cosmic.copy(
                            giantSwordStageTimer = timer,
                            giantSwordHitEvaluated = evaluated
                        )
                    )
                }
            }

            CosmicGiantSwordStage.RECOVERY -> {
                val dur = COSMIC_GIANT_SWORD_RECOVERY_SEC
                if (timer >= dur) {
                    if (c.giantSwordStrikesDone >= c.giantSwordTotalStrikes) {
                        // Exhausted after reflex barrage -> kneel panting just like COSMIC_GIANT_BREATHER!
                        spawnDustBurst(b.x, 12f, 22)
                        spawnCallout(GameStrings.calloutGiantExhausted(language), b.x, 260f, SunsetGold, 1.24f)
                        state = state.copy(
                            boss = b.copy(
                                actionTimer = 0f,
                                actionDuration = COSMIC_GIANT_SWORD_TIRED_SEC,
                                facing = if (p.x >= b.x) 1f else -1f,
                                telegraphGlintAlpha = 0f,
                                dangerWarningAlpha = 0f,
                                hurtFlashTimer = nextHurtFlash
                            ),
                            cosmic = c.copy(
                                giantSwordStage = CosmicGiantSwordStage.TIRED,
                                giantSwordStageTimer = 0f
                            )
                        )
                    } else {
                        val nextWindup = pickCosmicGiantSwordWindupSec(c.giantSwordLastWindupSec)
                        state = state.copy(
                            boss = b.copy(
                                actionTimer = 0f,
                                actionDuration = nextWindup,
                                facing = if (p.x >= b.x) 1f else -1f,
                                telegraphGlintAlpha = 0f,
                                hurtFlashTimer = nextHurtFlash
                            ),
                            cosmic = c.copy(
                                giantSwordStage = CosmicGiantSwordStage.WINDUP,
                                giantSwordStageTimer = 0f,
                                giantSwordWindupDuration = nextWindup,
                                giantSwordHitEvaluated = false,
                                giantSwordLastWindupSec = nextWindup,
                                giantSwordObservedWindups = c.giantSwordObservedWindups + nextWindup
                            )
                        )
                    }
                } else {
                    state = state.copy(
                        boss = b.copy(
                            actionTimer = timer,
                            hurtFlashTimer = nextHurtFlash
                        ),
                        cosmic = c.copy(giantSwordStageTimer = timer)
                    )
                }
            }

            CosmicGiantSwordStage.TIRED -> {
                // Exhausted kneeling panting animation (identical feel to jumping breather) before shrinking & flying to Phase 4!
                if (rng.nextFloat() < 0.25f) {
                    spawnDustBurst(b.x + (rng.nextFloat() - 0.5f) * 140f, 12f, 2)
                }
                if (timer >= COSMIC_GIANT_SWORD_TIRED_SEC) {
                    emitSound(CombatSoundEvent.CosmicGiantGrow)
                    emitSound(CombatSoundEvent.CosmicRiftOpen)
                    spawnHitSparks(b.x, 180f, Color(0xFF9DEFFF), 30)
                    state = state.copy(
                        boss = b.copy(
                            actionTimer = 0f,
                            actionDuration = COSMIC_GIANT_SWORD_SHRINK_FLY_SEC,
                            hurtFlashTimer = nextHurtFlash
                        ),
                        cosmic = c.copy(
                            giantSwordStage = CosmicGiantSwordStage.SHRINK_FLY,
                            giantSwordStageTimer = 0f
                        )
                    )
                } else {
                    state = state.copy(
                        boss = b.copy(
                            actionTimer = timer,
                            facing = if (p.x >= b.x) 1f else -1f,
                            hurtFlashTimer = nextHurtFlash
                        ),
                        cosmic = c.copy(giantSwordStageTimer = timer)
                    )
                }
            }

            CosmicGiantSwordStage.SHRINK_FLY -> {
                // Smoothly shrink down from colossal 4.4x -> 1.15x while lifting off into the cosmos -> enters Phase 4!
                val dur = COSMIC_GIANT_SWORD_SHRINK_FLY_SEC
                val t = (timer / dur).coerceIn(0f, 1f)
                val eased = t * t * t * (t * (t * 6f - 15f) + 10f)
                val nextScale = COSMIC_GIANT_SCALE + (1.15f - COSMIC_GIANT_SCALE) * eased
                val nextY = 1280f * (t * t)
                val nextX = b.x * (1f - (dt * 3.0f).coerceIn(0f, 1f))
                if (rng.nextFloat() < 0.50f) {
                    spawnHitSparks(
                        nextX + (rng.nextFloat() - 0.5f) * 120f * nextScale * 0.4f,
                        nextY + 80f,
                        if (rng.nextBoolean()) Color(0xFF8BEFFF) else SunsetGold,
                        2
                    )
                }
                if (timer >= dur) {
                    state = state.copy(
                        boss = b.copy(x = 0f, y = 1280f, hurtFlashTimer = nextHurtFlash),
                        cosmic = c.copy(
                            giantScale = 1.15f,
                            giantSwordStage = CosmicGiantSwordStage.NONE,
                            giantSwordStageTimer = 0f
                        )
                    )
                    startCosmicStarfallPhase()
                } else {
                    state = state.copy(
                        boss = b.copy(
                            x = nextX,
                            y = nextY,
                            actionTimer = timer,
                            hurtFlashTimer = nextHurtFlash
                        ),
                        cosmic = c.copy(
                            giantScale = nextScale,
                            giantSwordStageTimer = timer
                        )
                    )
                }
            }

            CosmicGiantSwordStage.NONE -> {
                startCosmicStarfallPhase()
            }
        }
    }

    /**
     * Evaluates a colossal Phase 3 Giant Sword reflex strike:
     * - CANNOT be dodged left/right (ignores dodge i-frames and spans the giant blade cleave!).
     * - MUST be parried with reflex timing (-155ms early / +120ms late grace)!
     */
    private fun evaluateCosmicGiantSwordImpact(bossX: Float, bossFacing: Float) {
        val p = state.player
        if (p.action == PlayerAction.DEAD ||
            p.action == PlayerAction.SLOWMO_COUNTER ||
            p.action == PlayerAction.KNOCKDOWN_STUN ||
            p.action == PlayerAction.HURT
        ) return

        val contactX = p.x + bossFacing * -26f
        val contactY = p.y + 116f
        val pending = PendingImpact(
            damage = COSMIC_GIANT_SWORD_DAMAGE,
            knockbackDir = bossFacing,
            hitIndex = state.cosmic.giantSwordStrikesDone,
            totalHits = state.cosmic.giantSwordTotalStrikes,
            remainingSec = currentParryLateGraceSec(),
            contactX = contactX,
            contactY = contactY,
            isFrenzyHit = false,
            attackerX = bossX,
            fromClone = false,
            sourceId = nextId++,
            isGiantSwordFinale = true
        )

        if (p.action == PlayerAction.PARRY_STANCE && p.parryWindowTimer > 0f) {
            resolveSuccessfulParry(pending)
            return
        }

        // Swiping Left/Right CANNOT evade the colossal sword — hits directly even during dodge i-frames!
        if (p.action == PlayerAction.PARRY_WHIFF ||
            p.action == PlayerAction.DODGE_LEFT ||
            p.action == PlayerAction.DODGE_RIGHT
        ) {
            applyDamageToPlayer(
                damage = COSMIC_GIANT_SWORD_DAMAGE,
                knockbackDir = bossFacing,
                knockdownStun = true,
                knockdownDurationSec = COSMIC_PHASE3_KNOCKDOWN_STUN_SEC,
                knockdownIFramesSec = COSMIC_PHASE3_KNOCKDOWN_IFRAMES_SEC
            )
            return
        }

        state = state.copy(pendingImpacts = state.pendingImpacts + pending)
    }

    private fun startCosmicStarfallPhase() {
        val b = state.boss
        emitSound(CombatSoundEvent.SlowMoTrigger)
        emitSound(CombatSoundEvent.CosmicRiftOpen)
        emitSound(CombatSoundEvent.CosmicGiantGrow)
        spawnHitSparks(0f, 240f, Color(0xFF9DEFFF), 42)
        spawnHitSparks(0f, 240f, SunsetGold, 28)

        val starfallDur = if (state.hardMode) HARD_MODE_STARFALL_DURATION_SEC else COSMIC_STARFALL_DURATION_SEC
        state = state.copy(
            pendingImpacts = emptyList(),
            shockwaves = emptyList(),
            beam = ArcaneBeamState(),
            twinClone = null,
            flyingKickClones = emptyList(),
            timeScale = 0.25f,
            slowMoOverlayAlpha = 0.46f,
            phase2BannerTimer = 2.8f,
            phaseBannerTitle = GameStrings.bannerPhase4CosmicTitle(language),
            phaseBannerSubtitle = "",
            player = state.player.copy(
                x = 0f,
                y = 0f,
                vx = 0f,
                vy = 0f,
                facing = 1f,
                action = PlayerAction.IDLE,
                actionTimer = 0f,
                crouchHeld = false,
                iFramesTimer = 0f,
                parryWindowTimer = 0f,
                queuedAttack = false
            ),
            boss = b.copy(
                phase = 4,
                x = 0f,
                y = 1280f,
                vx = 0f,
                vy = 0f,
                facing = -1f,
                action = BossAction.COSMIC_STARFALL_HELL,
                actionTimer = 0f,
                actionDuration = starfallDur,
                activePattern = null,
                telegraphGlintAlpha = 0f,
                dangerWarningAlpha = 0f
            ),
            cosmic = state.cosmic.copy(
                giantScale = state.cosmic.giantScale.coerceAtLeast(1.15f),
                phaseSlowMoTimer = 0f,
                phaseSlowMoDuration = COSMIC_PHASE_SLOWMO_SEC,
                phase4Triggered = true,
                starfallActive = true,
                starfallTimer = 0f,
                starfallDuration = starfallDur,
                starfallSpawnAccum = 0f,
                starfallWaveIndex = 0,
                starfallStars = emptyList()
            ),
            camera = state.camera.copy(shakeIntensity = 22f)
        )
    }

    private fun updateBossCosmicStarfall(dt: Float, nextHurtFlash: Float) {
        val c = state.cosmic
        if (!c.starfallActive) return
        val p = state.player
        val nextTimer = c.starfallTimer + dt
        val progress = (nextTimer / c.starfallDuration.coerceAtLeast(1f)).coerceIn(0f, 1f)

        // Ultra-dense, slower, smaller galaxy bullet hell: NEVER drop older stars mid-air; every star travels ALL THE WAY to the ground!
        val maxActiveStars = if (state.hardMode) HARD_MODE_STARFALL_MAX_STARS else COSMIC_STARFALL_MAX_STARS
        val baseSpawnInterval = (0.085f - progress * 0.030f).coerceAtLeast(0.055f)
        val spawnInterval = if (state.hardMode) baseSpawnInterval * 0.80f else baseSpawnInterval
        var accum = c.starfallSpawnAccum + dt
        var waveIdx = c.starfallWaveIndex
        val stars = c.starfallStars.toMutableList()

        while (accum >= spawnInterval) {
            accum -= spawnInterval
            waveIdx++
            if (stars.size >= maxActiveStars) continue

            // Wave 1 (0-6s): wide dense slow starry rain curtain reaching all the way to the ground
            // Wave 2 (6-12s): sweeping sinusoidal star rivers + golden aimed stars
            // Wave 3 (12-18s): criss-crossing dual diagonals + huge radial nova fans
            // Wave 4 (18-24s): astronomical galaxy starstorm finale!
            val rainCount = when {
                progress < 0.25f -> 5
                progress < 0.55f -> 6
                progress < 0.80f -> 8
                else -> 9
            }
            for (k in 0 until rainCount) {
                if (stars.size >= maxActiveStars) break
                val sx = (rng.nextFloat() * 2f - 1f) * (COSMIC_STARFALL_HALF_WIDTH + 240f)
                val sy = COSMIC_STARFALL_SPAWN_Y + rng.nextFloat() * 160f
                val driftVx = when {
                    progress < 0.25f -> (rng.nextFloat() * 2f - 1f) * 65f
                    progress < 0.55f -> sin(nextTimer * 1.6f) * 145f + (rng.nextFloat() - 0.5f) * 55f
                    progress < 0.80f -> (if ((waveIdx + k) % 2 == 0) 1f else -1f) * (125f + rng.nextFloat() * 75f)
                    else -> (rng.nextFloat() * 2f - 1f) * 185f
                }
                val fallVy = -(235f + progress * 105f + rng.nextFloat() * 95f)
                val kind = if (k % 4 == 0 && waveIdx % 2 == 0) 2 else 0
                stars.add(
                    CosmicFallingStar(
                        id = nextId++,
                        x = sx,
                        y = sy,
                        vx = driftVx,
                        vy = fallVy,
                        radius = 9.0f + rng.nextFloat() * 3.5f,
                        colorKind = kind
                    )
                )
            }

            // Slow side-sweeping diagonal star stream from upper cosmos edges for rich bullet-hell density
            if (waveIdx % 3 == 0 && stars.size < maxActiveStars) {
                val fromLeft = (waveIdx / 3) % 2 == 0
                val sideX = if (fromLeft) -COSMIC_STARFALL_HALF_WIDTH - 140f else COSMIC_STARFALL_HALF_WIDTH + 140f
                val sideY = 480f + rng.nextFloat() * 980f
                val vx = (if (fromLeft) 1f else -1f) * (170f + progress * 75f)
                val vy = -(175f + rng.nextFloat() * 80f)
                stars.add(
                    CosmicFallingStar(
                        id = nextId++,
                        x = sideX,
                        y = sideY,
                        vx = vx,
                        vy = vy,
                        radius = 10.5f,
                        colorKind = 2
                    )
                )
            }

            // Periodic slow aimed golden supernova star tracking Hero's position so standing still is impossible!
            if (waveIdx % (if (progress > 0.65f) 4 else 6) == 0 && stars.size < maxActiveStars) {
                val spawnX = (p.x + (rng.nextFloat() - 0.5f) * 520f).coerceIn(-COSMIC_STARFALL_HALF_WIDTH, COSMIC_STARFALL_HALF_WIDTH)
                val spawnY = COSMIC_STARFALL_SPAWN_Y + 40f
                val dx = p.x - spawnX
                val dy = (p.y + 72f) - spawnY
                val dist = hypot(dx, dy).coerceAtLeast(1f)
                val speed = 330f + progress * 115f
                stars.add(
                    CosmicFallingStar(
                        id = nextId++,
                        x = spawnX,
                        y = spawnY,
                        vx = (dx / dist) * speed,
                        vy = (dy / dist) * speed,
                        radius = 12.5f,
                        colorKind = 1 // Golden aimed supernova!
                    )
                )
            }

            // Majestic radial star nova bursts from Astralis hovering high above!
            if (progress >= 0.18f && waveIdx % 10 == 0 && stars.size < maxActiveStars - 20) {
                val bx = state.boss.x
                val by = state.boss.y
                val fanCount = when {
                    progress >= 0.78f -> 20
                    progress >= 0.48f -> 16
                    else -> 12
                }
                for (i in 0 until fanCount) {
                    val angle = -PI.toFloat() * (0.08f + 0.84f * (i / (fanCount - 1f)))
                    val spd = 275f + progress * 85f
                    stars.add(
                        CosmicFallingStar(
                            id = nextId++,
                            x = bx,
                            y = by,
                            vx = cos(angle) * spd,
                            vy = sin(angle) * spd,
                            radius = 11.0f,
                            colorKind = if (i % 2 == 0) 1 else 2
                        )
                    )
                }
            }
        }

        // Advance ALL falling stars all the way down to/past the ground (y <= 0f) — NEVER delete mid-air!
        val heroCenterX = p.x
        val heroCenterY = p.y + 72f
        val nextStars = ArrayList<CosmicFallingStar>(stars.size)
        var hitPlayerThisFrame = false
        var hitDirX = -1f

        for (st in stars) {
            val nx = st.x + st.vx * dt
            val ny = st.y + st.vy * dt
            // Despawn ONLY after passing completely into/past the ground line (y <= -120f) or far off horizontal sides!
            if (ny < -120f || abs(nx) > COSMIC_STARFALL_HALF_WIDTH + 560f) continue

            if (st.y > 0f && ny <= 0f && rng.nextFloat() < 0.20f) {
                spawnHitSparks(nx, 4f, if (st.colorKind == 1) SunsetGold else Color(0xFF9DEFFF), 2)
            }

            var hit = st.hasHitPlayer
            if (!hit && !hitPlayerThisFrame && p.iFramesTimer <= 0f) {
                val dist = pointToSegmentDistance(heroCenterX, heroCenterY, st.x, st.y, nx, ny)
                val forgivingHitRadius = st.radius * COSMIC_STARFALL_HITBOX_STAR_MULT + COSMIC_STARFALL_HERO_CORE_RADIUS
                if (dist <= forgivingHitRadius) {
                    hit = true
                    hitPlayerThisFrame = true
                    hitDirX = if (st.vx >= 0f) 1f else -1f
                }
            }
            if (!hit) {
                nextStars.add(st.copy(x = nx, y = ny))
            } else {
                spawnHitSparks(nx, ny, if (st.colorKind == 1) SunsetGold else Color(0xFF9DEFFF), 10)
            }
        }

        if (hitPlayerThisFrame) {
            applyDamageToPlayer(
                damage = COSMIC_STARFALL_STAR_DAMAGE,
                knockbackDir = hitDirX,
                lightChip = true,
                grantGraceIFrames = 0.42f,
                knockdownStun = false
            )
            if (state.screenMode != ScreenMode.PLAYING) return
        }

        if (nextTimer >= c.starfallDuration) {
            startCosmicRiftPhase5()
            return
        }

        state = state.copy(
            boss = state.boss.copy(
                x = sin(nextTimer * 1.05f) * 520f,
                y = 1280f + sin(nextTimer * 2.4f) * 26f,
                actionTimer = nextTimer,
                hurtFlashTimer = nextHurtFlash
            ),
            cosmic = state.cosmic.copy(
                starfallTimer = nextTimer,
                starfallSpawnAccum = accum,
                starfallWaveIndex = waveIdx,
                starfallStars = nextStars
            )
        )
    }

    private fun startCosmicRiftPhase5() {
        val b = state.boss
        // Generate an extended random sequence of Dimensional Rift waves (12..15 Normal, 16..20 Hard Mode!)
        val firstPass = CosmicRiftAttackKind.entries.toMutableList().apply { shuffle(rng) }
        val extraPass = CosmicRiftAttackKind.entries.toMutableList().apply { shuffle(rng) }
        val minW = if (state.hardMode) HARD_MODE_RIFT_MIN_WAVES else COSMIC_RIFT_MIN_WAVES
        val maxW = if (state.hardMode) HARD_MODE_RIFT_MAX_WAVES else COSMIC_RIFT_MAX_WAVES
        val waveCount = rng.nextInt(minW, maxW + 1)
        val riftQueue = (firstPass + extraPass).take(waveCount)
        val phase5Hp = min(b.hp, (b.maxHp * (bossDef.phase5HpThresholdRatio ?: 0.20f)).toInt()).coerceAtLeast(180)

        emitSound(CombatSoundEvent.SlowMoTrigger)
        emitSound(CombatSoundEvent.CosmicRiftOpen)
        spawnHitSparks(0f, 220f, SunsetGold, 36)
        spawnHitSparks(0f, 220f, ArcaneViolet, 28)

        state = state.copy(
            pendingImpacts = emptyList(),
            shockwaves = emptyList(),
            beam = ArcaneBeamState(),
            twinClone = null,
            flyingKickClones = emptyList(),
            angel = AngelBossState(),
            timeScale = 0.26f,
            slowMoOverlayAlpha = 0.46f,
            phase2BannerTimer = 2.8f,
            phaseBannerTitle = GameStrings.bannerPhase5CosmicTitle(language),
            phaseBannerSubtitle = "",
            player = state.player.copy(
                x = -165f,
                y = 0f,
                vx = 0f,
                vy = 0f,
                facing = 1f,
                action = PlayerAction.IDLE,
                actionTimer = 0f,
                crouchHeld = false,
                parryWindowTimer = 0f,
                queuedAttack = false
            ),
            boss = b.copy(
                hp = phase5Hp,
                phase = 5,
                x = 185f,
                y = COSMIC_RIFT_CEILING_Y,
                vx = 0f,
                vy = 0f,
                facing = -1f,
                action = BossAction.COSMIC_RIFT_GAUNTLET,
                actionTimer = 0f,
                actionDuration = COSMIC_RIFT_TRANSITION_SEC,
                activePattern = null,
                telegraphGlintAlpha = 0f,
                dangerWarningAlpha = 0f
            ),
            cosmic = state.cosmic.copy(
                giantScale = 1.0f,
                phaseSlowMoTimer = 0f,
                phaseSlowMoDuration = 1.55f,
                starfallActive = false,
                starfallStars = emptyList(),
                phase5Triggered = true,
                phase5CompletedStagger = false,
                riftActive = true,
                riftQueue = riftQueue,
                riftWaveIndex = 0,
                riftStage = CosmicRiftStage.IDLE,
                riftStageTimer = 0f,
                riftPortalOpen = 0f,
                riftPortalX = 185f,
                riftPortalY = COSMIC_RIFT_CEILING_Y,
                riftTransitionTimer = COSMIC_RIFT_TRANSITION_SEC,
                riftCurrentBoss = null,
                riftCurrentKind = null,
                quadStage = CosmicQuadStage.NONE,
                quadStageTimer = 0f,
                quadAssaultTimer = 0f,
                quadAssaultDuration = COSMIC_QUAD_ASSAULT_SEC,
                quadPortalOpen = 0f,
                quadFighters = emptyList(),
                quadActiveAttackerIndex = 0,
                quadRelayStrikesCount = 0
            ),
            camera = state.camera.copy(shakeIntensity = 22f)
        )
    }

    private fun updateBossCosmicRiftGauntlet(dt: Float, nextHurtFlash: Float) {
        val c = state.cosmic
        if (!c.riftActive) return
        if (c.quadStage != CosmicQuadStage.NONE) {
            updateBossCosmicQuadClimax(dt, nextHurtFlash)
            return
        }
        val p = state.player

        when (c.riftStage) {
            CosmicRiftStage.IDLE -> {
                val nextTrans = max(0f, c.riftTransitionTimer - dt)
                val nextKind = c.riftQueue.getOrNull(c.riftWaveIndex)
                if (nextKind == null) {
                    advanceCosmicRiftWave()
                    return
                }
                if (nextTrans <= 0f) {
                    // Open a NEW OVERHEAD CEILING portal at a distinct spot from the previous wave & drop the boss down!
                    val prevPortalX = c.riftPortalX
                    val hasPrevWave = c.riftWaveIndex > 0
                    val candidateRight = (p.x + IDEAL_DUEL_DISTANCE).coerceIn(-ARENA_HALF_WIDTH + 50f, ARENA_HALF_WIDTH - 50f)
                    val candidateLeft = (p.x - IDEAL_DUEL_DISTANCE).coerceIn(-ARENA_HALF_WIDTH + 50f, ARENA_HALF_WIDTH - 50f)
                    val candidates = listOf(candidateLeft, candidateRight).filter { abs(it - p.x) >= 115f }
                    val portalX = if (hasPrevWave) {
                        val farFromPrev = candidates.filter { abs(it - prevPortalX) >= 150f }
                        when {
                            farFromPrev.isNotEmpty() -> farFromPrev[rng.nextInt(farFromPrev.size)]
                            candidates.isNotEmpty() -> candidates.maxBy { abs(it - prevPortalX) }
                            else -> if (prevPortalX >= 0f) -220f else 220f
                        }
                    } else {
                        val side = if (rng.nextBoolean()) 1f else -1f
                        val idealX = (p.x + side * IDEAL_DUEL_DISTANCE).coerceIn(-ARENA_HALF_WIDTH + 50f, ARENA_HALF_WIDTH - 50f)
                        if (abs(idealX - p.x) < 120f) {
                            (p.x - side * IDEAL_DUEL_DISTANCE).coerceIn(-ARENA_HALF_WIDTH + 50f, ARENA_HALF_WIDTH - 50f)
                        } else {
                            idealX
                        }
                    }
                    emitSound(CombatSoundEvent.CosmicRiftOpen)
                    spawnHitSparks(portalX, COSMIC_RIFT_CEILING_Y, Color(0xFF9DEFFF), 22)
                    state = state.copy(
                        boss = state.boss.copy(
                            x = portalX,
                            y = COSMIC_RIFT_CEILING_Y,
                            facing = if (p.x >= portalX) 1f else -1f,
                            actionTimer = 0f,
                            hurtFlashTimer = nextHurtFlash
                        ),
                        cosmic = c.copy(
                            riftStage = CosmicRiftStage.ENTER_DROP,
                            riftStageTimer = 0f,
                            riftPortalOpen = 0.45f,
                            riftPortalX = portalX,
                            riftPortalY = COSMIC_RIFT_CEILING_Y,
                            riftCurrentBoss = nextKind.sourceBoss,
                            riftCurrentKind = nextKind
                        )
                    )
                } else {
                    state = state.copy(
                        boss = state.boss.copy(
                            actionTimer = state.boss.actionTimer + dt,
                            hurtFlashTimer = nextHurtFlash
                        ),
                        cosmic = c.copy(
                            riftTransitionTimer = nextTrans,
                            riftPortalOpen = 0f
                        )
                    )
                }
            }

            CosmicRiftStage.ENTER_DROP -> {
                // Summoned random boss drops smoothly (a notch slower for readability) DOWN from the open ceiling portal!
                val timer = c.riftStageTimer + dt
                val t = (timer / COSMIC_RIFT_ENTER_DROP_SEC).coerceIn(0f, 1f)
                val eased = t * t
                val dropY = COSMIC_RIFT_CEILING_Y * (1f - eased)
                // Portal opens wide and STAYS OPEN overhead throughout the attack!
                val portalOpen = (0.45f + (t / 0.25f).coerceIn(0f, 1f) * 0.55f).coerceIn(0f, 1f)

                if (t >= 1f) {
                    val kind = c.riftCurrentKind ?: c.riftQueue.getOrNull(c.riftWaveIndex)
                    if (kind != null && c.riftWaveIndex == 0) {
                        // First summoned enemy upon entering Phase 5 pauses 1.5s on landing before attacking!
                        spawnDustBurst(c.riftPortalX, 6f, 16)
                        state = state.copy(
                            boss = state.boss.copy(
                                x = c.riftPortalX,
                                y = 0f,
                                vx = 0f,
                                vy = 0f,
                                facing = if (p.x >= c.riftPortalX) 1f else -1f,
                                actionTimer = 0f,
                                hurtFlashTimer = nextHurtFlash
                            ),
                            cosmic = c.copy(
                                riftStage = CosmicRiftStage.FIRST_WAVE_WAIT,
                                riftStageTimer = 0f,
                                riftPortalOpen = 1f
                            )
                        )
                    } else if (kind != null) {
                        spawnDustBurst(c.riftPortalX, 6f, 16)
                        launchCosmicRiftWave(kind, c.riftPortalX)
                    } else {
                        advanceCosmicRiftWave()
                    }
                } else {
                    state = state.copy(
                        boss = state.boss.copy(
                            x = c.riftPortalX,
                            y = dropY,
                            facing = if (p.x >= c.riftPortalX) 1f else -1f,
                            actionTimer = timer,
                            hurtFlashTimer = nextHurtFlash
                        ),
                        cosmic = c.copy(
                            riftStageTimer = timer,
                            riftPortalOpen = portalOpen
                        )
                    )
                }
            }

            CosmicRiftStage.EXIT_PULL -> {
                // Attack finished -> yank summoned boss back UP into the EXACT SAME open overhead portal, then close it!
                val timer = c.riftStageTimer + dt
                val t = (timer / COSMIC_RIFT_EXIT_PULL_SEC).coerceIn(0f, 1f)
                val eased = t * t
                val pullX = c.riftExitStartX + (c.riftPortalX - c.riftExitStartX) * eased
                val pullY = c.riftExitStartY + (COSMIC_RIFT_CEILING_Y - c.riftExitStartY) * eased
                val portalOpen = if (t < 0.72f) 1f else (1f - (t - 0.72f) / 0.28f).coerceIn(0f, 1f)

                if (t >= 1f) {
                    spawnHitSparks(c.riftPortalX, COSMIC_RIFT_CEILING_Y, ArcaneViolet, 18)
                    advanceCosmicRiftWave()
                } else {
                    state = state.copy(
                        boss = state.boss.copy(
                            x = pullX,
                            y = pullY,
                            actionTimer = timer,
                            hurtFlashTimer = nextHurtFlash
                        ),
                        cosmic = c.copy(
                            riftStageTimer = timer,
                            riftPortalOpen = portalOpen
                        )
                    )
                }
            }

            CosmicRiftStage.FIRST_WAVE_WAIT -> {
                val timer = c.riftStageTimer + dt
                if (timer >= COSMIC_RIFT_FIRST_WAVE_WAIT_SEC) {
                    val kind = c.riftCurrentKind ?: c.riftQueue.getOrNull(c.riftWaveIndex)
                    if (kind != null) {
                        launchCosmicRiftWave(kind, c.riftPortalX)
                    } else {
                        advanceCosmicRiftWave()
                    }
                } else {
                    state = state.copy(
                        boss = state.boss.copy(
                            x = c.riftPortalX,
                            y = 0f,
                            vx = 0f,
                            vy = 0f,
                            facing = if (p.x >= c.riftPortalX) 1f else -1f,
                            actionTimer = timer,
                            hurtFlashTimer = nextHurtFlash
                        ),
                        cosmic = c.copy(
                            riftStageTimer = timer,
                            riftPortalOpen = 1f
                        )
                    )
                }
            }

            CosmicRiftStage.ACTIVE_ATTACK -> Unit
        }
    }

    private fun launchCosmicRiftWave(kind: CosmicRiftAttackKind, landX: Float) {
        val p = state.player
        val c = state.cosmic
        val dir = if (p.x >= landX) 1f else -1f

        spawnCallout("${c.riftWaveIndex + 1}/${c.riftQueue.size} • ${GameStrings.cosmicRiftKindLabel(kind, language)}", landX, 232f, Color(0xFFA6F2FF), 1.06f)

        // Portal STAYS OPEN high up in the ceiling (never on the ground!) until the boss is pulled back into it!
        state = state.copy(
            pendingImpacts = emptyList(),
            shockwaves = emptyList(),
            beam = ArcaneBeamState(),
            twinClone = null,
            twinCloneTrail = emptyList(),
            flyingKickClones = emptyList(),
            angel = AngelBossState(),
            boss = state.boss.copy(
                x = landX,
                y = 0f,
                vx = 0f,
                vy = 0f,
                facing = dir,
                comboParriedCount = 0
            ),
            cosmic = c.copy(
                riftStage = CosmicRiftStage.ACTIVE_ATTACK,
                riftStageTimer = 0f,
                riftPortalOpen = 1f,
                riftPortalX = landX,
                riftPortalY = COSMIC_RIFT_CEILING_Y,
                riftCurrentBoss = kind.sourceBoss,
                riftCurrentKind = kind
            )
        )

        when (kind) {
            CosmicRiftAttackKind.KARAN_P1_SWORD -> {
                val pat = CrimsonRoninBoss.patterns.first { it.id == CrimsonRoninBoss.ID_TRIPLE_FLURRY }
                startBossPattern(pat)
            }

            CosmicRiftAttackKind.KARAN_P2_UNBLOCKABLE -> {
                val pat = CrimsonRoninBoss.patterns.first { it.id == CrimsonRoninBoss.ID_UNBLOCKABLE_THRUST }
                startBossPattern(pat)
            }

            CosmicRiftAttackKind.KARAN_P2_SKY_LEAP -> {
                val pat = CrimsonRoninBoss.patterns.first { it.id == CrimsonRoninBoss.ID_SKY_LEAP_SLAM }
                startBossPattern(pat)
            }

            CosmicRiftAttackKind.KARAN_P2_LONG_BEAM -> {
                val pat = CrimsonRoninBoss.patterns.first { it.id == CrimsonRoninBoss.ID_ARCANE_BEAM }
                startBossPattern(pat)
            }

            CosmicRiftAttackKind.KARAN_P3_MINI_FRENZY -> {
                emitSound(CombatSoundEvent.FrenzyStart)
                state = state.copy(
                    boss = state.boss.copy(
                        action = BossAction.FRENZY_99,
                        actionTimer = 0f,
                        frenzyIntroActive = true,
                        frenzyIntroTimer = 0.72f,
                        frenzyHitIndex = 0,
                        frenzyTotalHits = COSMIC_RIFT_MINI_FRENZY_HITS,
                        frenzyHitTimer = 0f,
                        frenzyCurrentStrikeDur = frenzyStrikeDuration(0),
                        frenzyParriedCount = 0,
                        hitEvaluated = false,
                        dangerWarningAlpha = 1f
                    )
                )
            }

            CosmicRiftAttackKind.YUKINA_P1_SWORD -> {
                val pat = WhiteShadowKunoichiBoss.patterns.first { it.id == WhiteShadowKunoichiBoss.ID_CRIMSON_SASH_TRIPLE }
                startBossPattern(pat)
            }

            CosmicRiftAttackKind.YUKINA_P2_TWIN_PINCER -> {
                val oppX = (p.x - dir * IDEAL_DUEL_DISTANCE).coerceIn(-ARENA_HALF_WIDTH + 40f, ARENA_HALF_WIDTH - 40f)
                val oppFacing = if (p.x >= oppX) 1f else -1f
                emitSound(CombatSoundEvent.ClonePoof)
                state = state.copy(
                    twinClone = TwinCloneState(
                        active = true,
                        x = oppX,
                        y = 0f,
                        facing = oppFacing,
                        attackCooldown = 0f,
                        splitOriginX = landX,
                        sash = List(7) { ScarfNode(oppX - oppFacing * it * 10f, 88f) }
                    )
                )
                val pat = WhiteShadowKunoichiBoss.patterns.first { it.id == WhiteShadowKunoichiBoss.ID_PHASE2_THRUST_DOUBLE }
                startBossPattern(pat)
            }

            CosmicRiftAttackKind.YUKINA_P3_MINI_CLONE_STORM -> {
                emitSound(CombatSoundEvent.ClonePoof)
                cloneSpawnTimer = 0.08f
                state = state.copy(
                    cloneStormIntroActive = false,
                    cloneStormIntroTimer = CLONE_STORM_INTRO_SEC,
                    cloneStormMaterializedCount = COSMIC_RIFT_MINI_STORM_CLONES,
                    cloneStormSpawnedCount = 0,
                    cloneStormCompletedCount = 0,
                    cloneStormTotal = COSMIC_RIFT_MINI_STORM_CLONES,
                    flyingKickClones = emptyList(),
                    boss = state.boss.copy(
                        y = 640f,
                        action = BossAction.CLONE_STORM_100,
                        actionTimer = 0f,
                        dangerWarningAlpha = 0f
                    )
                )
            }

            CosmicRiftAttackKind.YOMI_MIRROR_BLITZ -> {
                val blitzPattern = BossPattern(
                    id = "cosmic_rift_yomi_blitz",
                    displayName = "Zihin Yankısı",
                    category = AttackCategory.PARRYABLE_SWORD,
                    hits = listOf(
                        SwordHitSpec(0.42f, 0.12f, MIND_REPLAY_SWORD_DAMAGE, SwordSwingStyle.DIAGONAL_DOWN, 36f),
                        SwordHitSpec(0.38f, 0.12f, MIND_REPLAY_SWORD_DAMAGE, SwordSwingStyle.HIGH_ARC_CLEAVE, 36f),
                        SwordHitSpec(0.38f, 0.12f, MIND_REPLAY_SWORD_DAMAGE, SwordSwingStyle.QUICK_THRUST, 40f),
                        SwordHitSpec(0.44f, 0.13f, MIND_REPLAY_SWORD_DAMAGE, SwordSwingStyle.HEAVY_FINISHER, 42f)
                    ),
                    recoverySec = 0.30f
                )
                startBossPattern(blitzPattern)
            }

            CosmicRiftAttackKind.SERAF_P1_FLIGHT_SWOOP -> {
                startAngelFlightSwoop()
            }

            CosmicRiftAttackKind.SERAF_MINI_INVISIBLE_SWORD -> {
                val full = CelestialAngelBoss.patterns.first { it.id == CelestialAngelBoss.ID_SERAPH_SIX_HYMN }
                val miniAngelPattern = full.copy(
                    id = "cosmic_rift_seraf_mini_invis",
                    hits = full.hits.take(4),
                    recoverySec = 0.30f
                )
                emitSound(CombatSoundEvent.CosmicRiftOpen)
                state = state.copy(
                    angel = state.angel.copy(
                        invisible = true,
                        opacity = 0f,
                        swordCuePlayedForHitIndex = -1
                    )
                )
                startBossPattern(miniAngelPattern)
            }
        }
    }

    /** Begins pulling the summoned boss back UP into the EXACT SAME open overhead ceiling portal! */
    private fun beginCosmicRiftExitPull() {
        val c = state.cosmic
        if (!c.riftActive) return
        val startX = state.boss.x.coerceIn(-ARENA_HALF_WIDTH + 40f, ARENA_HALF_WIDTH - 40f)
        val startY = state.boss.y.coerceIn(0f, COSMIC_RIFT_CEILING_Y)
        emitSound(CombatSoundEvent.CosmicRiftOpen)
        state = state.copy(
            pendingImpacts = emptyList(),
            shockwaves = emptyList(),
            beam = ArcaneBeamState(),
            twinClone = null,
            twinCloneTrail = emptyList(),
            flyingKickClones = emptyList(),
            angel = AngelBossState(),
            boss = state.boss.copy(
                x = startX,
                y = startY,
                action = BossAction.COSMIC_RIFT_GAUNTLET,
                actionTimer = 0f,
                actionDuration = COSMIC_RIFT_EXIT_PULL_SEC,
                activePattern = null,
                telegraphGlintAlpha = 0f,
                dangerWarningAlpha = 0f
            ),
            cosmic = c.copy(
                riftStage = CosmicRiftStage.EXIT_PULL,
                riftStageTimer = 0f,
                riftPortalX = c.riftPortalX,
                riftPortalY = COSMIC_RIFT_CEILING_Y,
                riftExitStartX = startX,
                riftExitStartY = startY,
                riftPortalOpen = 1f
            )
        )
    }

    private fun advanceCosmicRiftWave() {
        val c = state.cosmic
        if (!c.riftActive) return
        val nextIndex = c.riftWaveIndex + 1

        if (nextIndex >= c.riftQueue.size) {
            // All random single-portal waves survived -> open 4 simultaneous overhead portals for the 4-boss relay climax!
            startCosmicQuadRiftClimax()
        } else {
            state = state.copy(
                pendingImpacts = emptyList(),
                shockwaves = emptyList(),
                beam = ArcaneBeamState(),
                twinClone = null,
                twinCloneTrail = emptyList(),
                flyingKickClones = emptyList(),
                angel = AngelBossState(),
                boss = state.boss.copy(
                    y = COSMIC_RIFT_CEILING_Y,
                    action = BossAction.COSMIC_RIFT_GAUNTLET,
                    actionTimer = 0f,
                    actionDuration = COSMIC_RIFT_TRANSITION_SEC,
                    activePattern = null,
                    telegraphGlintAlpha = 0f,
                    dangerWarningAlpha = 0f
                ),
                cosmic = c.copy(
                    riftWaveIndex = nextIndex,
                    riftStage = CosmicRiftStage.IDLE,
                    riftStageTimer = 0f,
                    riftTransitionTimer = COSMIC_RIFT_TRANSITION_SEC,
                    riftPortalOpen = 0f,
                    riftCurrentBoss = null,
                    riftCurrentKind = null
                )
            )
        }
    }

    private fun quadStrikeStyleFor(bossType: BossType, strikeCount: Int): SwordSwingStyle = when (bossType) {
        BossType.CRIMSON_RONIN -> if (strikeCount % 2 == 0) SwordSwingStyle.OVERHEAD_CHOP else SwordSwingStyle.HEAVY_FINISHER
        BossType.WHITE_KUNOICHI -> if (strikeCount % 2 == 0) SwordSwingStyle.HIGH_ARC_CLEAVE else SwordSwingStyle.DIAGONAL_DOWN
        BossType.MIND_READER -> if (strikeCount % 2 == 0) SwordSwingStyle.QUICK_THRUST else SwordSwingStyle.DIAGONAL_DOWN
        BossType.CELESTIAL_ANGEL -> if (strikeCount % 2 == 0) SwordSwingStyle.OVERHEAD_CHOP else SwordSwingStyle.HIGH_ARC_CLEAVE
        else -> SwordSwingStyle.OVERHEAD_CHOP
    }

    private fun computeQuadStrikeTargetX(fighter: QuadRiftFighter, playerX: Float): Float {
        val side = if (fighter.homeX >= 0f) 1f else -1f
        val ideal = (playerX + side * IDEAL_DUEL_DISTANCE).coerceIn(-ARENA_HALF_WIDTH + 36f, ARENA_HALF_WIDTH - 36f)
        return if (abs(ideal - playerX) < 105f) {
            (playerX - side * IDEAL_DUEL_DISTANCE).coerceIn(-ARENA_HALF_WIDTH + 36f, ARENA_HALF_WIDTH - 36f)
        } else {
            ideal
        }
    }

    private fun activateQuadAttacker(
        fighters: List<QuadRiftFighter>,
        activeIndex: Int,
        playerX: Float,
        strikeCount: Int
    ): List<QuadRiftFighter> {
        val safeIdx = activeIndex.coerceIn(0, fighters.lastIndex)
        val chosenBoss = fighters[safeIdx].bossType
        if (chosenBoss == BossType.CELESTIAL_ANGEL) {
            emitSound(CombatSoundEvent.AngelSwordCue)
        }
        return fighters.mapIndexed { idx, f ->
            if (idx == safeIdx) {
                val style = quadStrikeStyleFor(f.bossType, strikeCount)
                val targetX = computeQuadStrikeTargetX(f, playerX)
                val hitSpec = SwordHitSpec(
                    windupSec = COSMIC_QUAD_STRIKE_WINDUP_SEC,
                    activeSec = COSMIC_QUAD_STRIKE_ACTIVE_SEC,
                    damage = COSMIC_QUAD_STRIKE_DAMAGE,
                    style = style,
                    lungeDistance = 38f
                )
                f.copy(
                    isActiveAttacker = true,
                    hitSubPhase = HitSubPhase.WINDUP,
                    hitSubTimer = 0f,
                    currentStyle = style,
                    currentHit = hitSpec,
                    hitEvaluated = false,
                    telegraphGlintAlpha = 0f,
                    dashStartX = f.x,
                    dashTargetX = targetX,
                    facing = if (playerX >= targetX) 1f else -1f,
                    isTired = false
                )
            } else {
                f.copy(
                    isActiveAttacker = false,
                    hitSubPhase = HitSubPhase.RECOVERY,
                    telegraphGlintAlpha = 0f
                )
            }
        }
    }

    private fun startCosmicQuadRiftClimax() {
        val p = state.player
        // Order alternates Left <-> Right flanks (Karan Left-Outer, Yukina Right-Outer, Yomi Left-Inner, Seraf Right-Inner)
        val fighters = listOf(
            QuadRiftFighter(
                bossType = BossType.CRIMSON_RONIN,
                portalX = -325f,
                homeX = -305f,
                x = -325f,
                y = COSMIC_RIFT_CEILING_Y,
                facing = 1f
            ),
            QuadRiftFighter(
                bossType = BossType.WHITE_KUNOICHI,
                portalX = 325f,
                homeX = 305f,
                x = 325f,
                y = COSMIC_RIFT_CEILING_Y,
                facing = -1f
            ),
            QuadRiftFighter(
                bossType = BossType.MIND_READER,
                portalX = -145f,
                homeX = -205f,
                x = -145f,
                y = COSMIC_RIFT_CEILING_Y,
                facing = 1f
            ),
            QuadRiftFighter(
                bossType = BossType.CELESTIAL_ANGEL,
                portalX = 145f,
                homeX = 205f,
                x = 145f,
                y = COSMIC_RIFT_CEILING_Y,
                facing = -1f
            )
        )

        emitSound(CombatSoundEvent.CosmicRiftOpen)
        for (f in fighters) {
            spawnHitSparks(f.portalX, COSMIC_RIFT_CEILING_Y, Color(0xFF9DEFFF), 14)
        }
        spawnCallout(GameStrings.calloutQuadPortalsOpen(language), p.x, 232f, SunsetGold, 1.24f)

        state = state.copy(
            pendingImpacts = emptyList(),
            shockwaves = emptyList(),
            beam = ArcaneBeamState(),
            twinClone = null,
            twinCloneTrail = emptyList(),
            flyingKickClones = emptyList(),
            angel = AngelBossState(),
            boss = state.boss.copy(
                x = 0f,
                y = COSMIC_RIFT_CEILING_Y,
                action = BossAction.COSMIC_RIFT_GAUNTLET,
                actionTimer = 0f,
                actionDuration = COSMIC_QUAD_PORTAL_WAIT_SEC,
                activePattern = null,
                telegraphGlintAlpha = 0f,
                dangerWarningAlpha = 0f
            ),
            cosmic = state.cosmic.copy(
                riftStage = CosmicRiftStage.IDLE,
                riftPortalOpen = 0f,
                riftCurrentBoss = null,
                riftCurrentKind = null,
                quadStage = CosmicQuadStage.OPENING_PORTALS,
                quadStageTimer = 0f,
                quadAssaultTimer = 0f,
                quadAssaultDuration = COSMIC_QUAD_ASSAULT_SEC,
                quadPortalOpen = 0.25f,
                quadFighters = fighters,
                quadActiveAttackerIndex = 0,
                quadRelayStrikesCount = 0
            ),
            camera = state.camera.copy(shakeIntensity = max(state.camera.shakeIntensity, 18f))
        )
    }

    private fun updateBossCosmicQuadClimax(dt: Float, nextHurtFlash: Float) {
        val c = state.cosmic
        val p = state.player
        val stageTimer = c.quadStageTimer + dt

        when (c.quadStage) {
            CosmicQuadStage.OPENING_PORTALS -> {
                // 4 portals open wide in the sky and wait briefly before all 4 bosses drop simultaneously!
                val t = (stageTimer / COSMIC_QUAD_PORTAL_WAIT_SEC).coerceIn(0f, 1f)
                val open = (0.25f + t * 0.75f).coerceIn(0f, 1f)
                if (rng.nextFloat() < 0.45f && c.quadFighters.isNotEmpty()) {
                    val f = c.quadFighters[rng.nextInt(c.quadFighters.size)]
                    spawnHitSparks(f.portalX, COSMIC_RIFT_CEILING_Y, if (rng.nextBoolean()) Color(0xFF9DEFFF) else SunsetGold, 2)
                }
                if (stageTimer >= COSMIC_QUAD_PORTAL_WAIT_SEC) {
                    emitSound(CombatSoundEvent.CosmicRiftOpen)
                    emitSound(CombatSoundEvent.JumpWhoosh)
                    state = state.copy(
                        boss = state.boss.copy(actionTimer = 0f, hurtFlashTimer = nextHurtFlash),
                        cosmic = c.copy(
                            quadStage = CosmicQuadStage.DROPPING,
                            quadStageTimer = 0f,
                            quadPortalOpen = 1f
                        )
                    )
                } else {
                    state = state.copy(
                        boss = state.boss.copy(actionTimer = stageTimer, hurtFlashTimer = nextHurtFlash),
                        cosmic = c.copy(
                            quadStageTimer = stageTimer,
                            quadPortalOpen = open
                        )
                    )
                }
            }

            CosmicQuadStage.DROPPING -> {
                // All 4 bosses plummet simultaneously from their 4 overhead ceiling portals!
                val t = (stageTimer / COSMIC_QUAD_DROP_SEC).coerceIn(0f, 1f)
                val eased = t * t
                val dropY = COSMIC_RIFT_CEILING_Y * (1f - eased)
                val droppedFighters = c.quadFighters.map { f ->
                    val curX = f.portalX + (f.homeX - f.portalX) * eased
                    f.copy(
                        x = curX,
                        y = dropY,
                        facing = if (p.x >= curX) 1f else -1f
                    )
                }
                if (t >= 1f) {
                    for (f in droppedFighters) {
                        spawnDustBurst(f.homeX, 6f, 12)
                    }
                    val landed = droppedFighters.map { it.copy(x = it.homeX, y = 0f, facing = if (p.x >= it.homeX) 1f else -1f) }
                    val activated = activateQuadAttacker(landed, activeIndex = 0, playerX = p.x, strikeCount = 0)
                    state = state.copy(
                        boss = state.boss.copy(actionTimer = 0f, hurtFlashTimer = nextHurtFlash),
                        cosmic = c.copy(
                            quadStage = CosmicQuadStage.ASSAULT_15S,
                            quadStageTimer = 0f,
                            quadAssaultTimer = 0f,
                            quadPortalOpen = 1f,
                            quadFighters = activated,
                            quadActiveAttackerIndex = 0,
                            quadRelayStrikesCount = 0
                        ),
                        camera = state.camera.copy(shakeIntensity = max(state.camera.shakeIntensity, 18f))
                    )
                } else {
                    state = state.copy(
                        boss = state.boss.copy(actionTimer = stageTimer, hurtFlashTimer = nextHurtFlash),
                        cosmic = c.copy(
                            quadStageTimer = stageTimer,
                            quadFighters = droppedFighters
                        )
                    )
                }
            }

            CosmicQuadStage.ASSAULT_15S -> {
                // 15 full seconds of relentless sequential relay attacks with ZERO wait between bosses!
                val nextAssaultTimer = c.quadAssaultTimer + dt
                val nextPortalOpen = max(0f, c.quadPortalOpen - dt * 1.4f)

                if (nextAssaultTimer >= c.quadAssaultDuration) {
                    // 15 seconds complete -> ALL 4 BOSSES drop into exhausted/tired animation simultaneously!
                    val tiredFighters = c.quadFighters.map { f ->
                        spawnDustBurst(f.x, 8f, 10)
                        f.copy(
                            y = 0f,
                            isActiveAttacker = false,
                            hitSubPhase = HitSubPhase.RECOVERY,
                            hitSubTimer = 0f,
                            telegraphGlintAlpha = 0f,
                            parryRecoilTimer = 0f,
                            isTired = true
                        )
                    }
                    spawnCallout(GameStrings.calloutQuadAllTired(language), p.x, 224f, SunsetGold, 1.24f)
                    state = state.copy(
                        pendingImpacts = emptyList(),
                        boss = state.boss.copy(actionTimer = 0f, hurtFlashTimer = nextHurtFlash),
                        cosmic = c.copy(
                            quadStage = CosmicQuadStage.ALL_TIRED,
                            quadStageTimer = 0f,
                            quadAssaultTimer = c.quadAssaultDuration,
                            quadPortalOpen = 0f,
                            quadFighters = tiredFighters
                        ),
                        camera = state.camera.copy(shakeIntensity = max(state.camera.shakeIntensity, 14f))
                    )
                    return
                }

                val activeIdx = c.quadActiveAttackerIndex.coerceIn(0, (c.quadFighters.size - 1).coerceAtLeast(0))
                var handoffToNext = false
                var pendingStrikeEval: Pair<QuadRiftFighter, Int>? = null
                var trailToAdd: SlashTrailPoint? = null

                val updatedFighters = c.quadFighters.mapIndexed { idx, f ->
                    val nextRecoil = max(0f, f.parryRecoilTimer - dt)
                    if (idx != activeIdx || !f.isActiveAttacker) {
                        // Non-attacking bosses smoothly glide back to their flank homeX ready for their turn
                        val nextX = f.x + (f.homeX - f.x) * (dt * 7.5f).coerceIn(0f, 1f)
                        f.copy(
                            x = nextX,
                            y = 0f,
                            facing = if (p.x >= nextX) 1f else -1f,
                            parryRecoilTimer = nextRecoil,
                            telegraphGlintAlpha = 0f
                        )
                    } else {
                        val subTimer = f.hitSubTimer + dt
                        when (f.hitSubPhase) {
                            HitSubPhase.WINDUP -> {
                                val t = (subTimer / COSMIC_QUAD_STRIKE_WINDUP_SEC).coerceIn(0f, 1f)
                                val eased = 1f - (1f - t) * (1f - t)
                                val liveTargetX = computeQuadStrikeTargetX(f, p.x)
                                val nextX = f.dashStartX + (liveTargetX - f.dashStartX) * eased
                                val nextFacing = if (p.x >= nextX) 1f else -1f
                                val glint = if (t >= 0.45f) ((t - 0.45f) / 0.55f).coerceIn(0f, 1f) else 0f
                                if (subTimer >= COSMIC_QUAD_STRIKE_WINDUP_SEC) {
                                    emitSound(CombatSoundEvent.BossSwing)
                                    f.copy(
                                        x = liveTargetX,
                                        y = 0f,
                                        facing = nextFacing,
                                        hitSubPhase = HitSubPhase.ACTIVE,
                                        hitSubTimer = 0f,
                                        hitEvaluated = false,
                                        telegraphGlintAlpha = 1f,
                                        dashTargetX = liveTargetX,
                                        parryRecoilTimer = nextRecoil
                                    )
                                } else {
                                    f.copy(
                                        x = nextX,
                                        y = 0f,
                                        facing = nextFacing,
                                        hitSubTimer = subTimer,
                                        telegraphGlintAlpha = glint,
                                        dashTargetX = liveTargetX,
                                        parryRecoilTimer = nextRecoil
                                    )
                                }
                            }

                            HitSubPhase.ACTIVE -> {
                                val progress = (subTimer / COSMIC_QUAD_STRIKE_ACTIVE_SEC).coerceIn(0f, 1f)
                                val curved = AttackSpeedPreset.FLUID.applyCurve(progress)
                                val trailColor = when (f.bossType) {
                                    BossType.CRIMSON_RONIN -> Color(0xFFD63C4E)
                                    BossType.WHITE_KUNOICHI -> Color(0xFFF5D8DE)
                                    BossType.MIND_READER -> ArcaneViolet
                                    BossType.CELESTIAL_ANGEL -> Color(0xFFF5C842)
                                    else -> Color(0xFF7BE8FF)
                                }
                                val pivotX = f.x + f.facing * 24f
                                val pivotY = 126f
                                val angle = -1.65f + curved * 2.95f
                                trailToAdd = SlashTrailPoint(
                                    x = pivotX + f.facing * cos(angle) * 142f,
                                    y = pivotY - sin(angle) * 142f,
                                    baseX = pivotX + f.facing * cos(angle) * 58f,
                                    baseY = pivotY - sin(angle) * 58f,
                                    life = 0.12f,
                                    maxLife = 0.12f,
                                    color = trailColor
                                )

                                var eval = f.hitEvaluated
                                if (!eval && progress >= AttackSpeedPreset.FLUID.impactProgress) {
                                    eval = true
                                    pendingStrikeEval = f to idx
                                }

                                if (subTimer >= COSMIC_QUAD_STRIKE_ACTIVE_SEC) {
                                    // ZERO-WAIT HANDOFF: immediately hand off to the next boss on this very frame!
                                    handoffToNext = true
                                    f.copy(
                                        isActiveAttacker = false,
                                        hitSubPhase = HitSubPhase.RECOVERY,
                                        hitSubTimer = 0f,
                                        hitEvaluated = true,
                                        telegraphGlintAlpha = 0f,
                                        parryRecoilTimer = nextRecoil
                                    )
                                } else {
                                    f.copy(
                                        hitSubTimer = subTimer,
                                        hitEvaluated = eval,
                                        telegraphGlintAlpha = (1f - progress).coerceIn(0f, 1f),
                                        parryRecoilTimer = nextRecoil
                                    )
                                }
                            }

                            HitSubPhase.RECOVERY -> {
                                handoffToNext = true
                                f.copy(isActiveAttacker = false, parryRecoilTimer = nextRecoil)
                            }
                        }
                    }
                }

                val nextTrail = trailToAdd?.let { (state.bossTrail + it).takeLast(18) } ?: state.bossTrail
                val nextActiveIdx: Int
                val nextRelayCount: Int
                val finalFighters: List<QuadRiftFighter>
                if (handoffToNext && updatedFighters.isNotEmpty()) {
                    nextActiveIdx = (activeIdx + 1) % updatedFighters.size
                    nextRelayCount = c.quadRelayStrikesCount + 1
                    finalFighters = activateQuadAttacker(updatedFighters, nextActiveIdx, p.x, nextRelayCount)
                } else {
                    nextActiveIdx = activeIdx
                    nextRelayCount = c.quadRelayStrikesCount
                    finalFighters = updatedFighters
                }

                state = state.copy(
                    boss = state.boss.copy(actionTimer = nextAssaultTimer, hurtFlashTimer = nextHurtFlash),
                    bossTrail = nextTrail,
                    cosmic = c.copy(
                        quadStageTimer = stageTimer,
                        quadAssaultTimer = nextAssaultTimer,
                        quadPortalOpen = nextPortalOpen,
                        quadFighters = finalFighters,
                        quadActiveAttackerIndex = nextActiveIdx,
                        quadRelayStrikesCount = nextRelayCount
                    )
                )

                pendingStrikeEval?.let { (attacker, idx) ->
                    evaluateQuadFighterImpact(attacker, idx)
                }
            }

            CosmicQuadStage.ALL_TIRED -> {
                // All 4 summoned bosses remain visibly exhausted/panting for ~2.2s, then Astralis itself falls from the sky!
                if (rng.nextFloat() < 0.30f && c.quadFighters.isNotEmpty()) {
                    val f = c.quadFighters[rng.nextInt(c.quadFighters.size)]
                    spawnDustBurst(f.x, 8f, 2)
                }
                if (rng.nextFloat() < 0.45f) {
                    val watcherX = sin(state.worldTime * 1.1f) * 110f
                    spawnHitSparks(watcherX + (rng.nextFloat() - 0.5f) * 80f, 310f + (rng.nextFloat() - 0.5f) * 50f, SunsetGold, 2)
                }
                if (stageTimer >= COSMIC_QUAD_ALL_TIRED_SEC) {
                    val landSide = if (p.x <= 0f) 1f else -1f
                    val landX = (p.x + landSide * IDEAL_DUEL_DISTANCE).coerceIn(-ARENA_HALF_WIDTH + 40f, ARENA_HALF_WIDTH - 40f)
                    val dropStartX = sin(state.worldTime * 1.1f) * 110f
                    val dropStartY = 340f
                    emitSound(CombatSoundEvent.CosmicRiftOpen)
                    emitSound(CombatSoundEvent.JumpWhoosh)
                    for (f in c.quadFighters) {
                        spawnHitSparks(f.x, 90f, ArcaneViolet, 10)
                    }
                    state = state.copy(
                        boss = state.boss.copy(
                            x = dropStartX,
                            y = dropStartY,
                            facing = if (p.x >= landX) 1f else -1f,
                            actionTimer = 0f,
                            actionDuration = COSMIC_QUAD_MAIN_DROP_SEC,
                            hurtFlashTimer = nextHurtFlash
                        ),
                        cosmic = c.copy(
                            quadStage = CosmicQuadStage.MAIN_BOSS_DROP,
                            quadStageTimer = 0f,
                            quadMainDropStartX = dropStartX,
                            quadMainDropStartY = dropStartY,
                            quadMainDropTargetX = landX
                        )
                    )
                } else {
                    state = state.copy(
                        boss = state.boss.copy(actionTimer = stageTimer, hurtFlashTimer = nextHurtFlash),
                        cosmic = c.copy(quadStageTimer = stageTimer)
                    )
                }
            }

            CosmicQuadStage.MAIN_BOSS_DROP -> {
                // Main boss Astralis plummets from the sky right next to the hero -> classic 10.0s STAGGER!
                val t = (stageTimer / COSMIC_QUAD_MAIN_DROP_SEC).coerceIn(0f, 1f)
                val eased = t * t
                val curX = c.quadMainDropStartX + (c.quadMainDropTargetX - c.quadMainDropStartX) * eased
                val curY = c.quadMainDropStartY * (1f - eased)

                if (t >= 1f) {
                    val landX = c.quadMainDropTargetX
                    emitSound(CombatSoundEvent.CosmicGiantStomp)
                    spawnHitSparks(landX, 130f, SunsetGold, 40)
                    spawnDustBurst(landX, 8f, 28)
                    state = state.copy(
                        pendingImpacts = emptyList(),
                        shockwaves = emptyList(),
                        beam = ArcaneBeamState(),
                        twinClone = null,
                        twinCloneTrail = emptyList(),
                        flyingKickClones = emptyList(),
                        angel = AngelBossState(),
                        boss = state.boss.copy(
                            x = landX,
                            y = 0f,
                            facing = if (p.x >= landX) 1f else -1f
                        ),
                        cosmic = c.copy(
                            riftActive = false,
                            phase5CompletedStagger = true,
                            riftStage = CosmicRiftStage.IDLE,
                            riftPortalOpen = 0f,
                            riftCurrentBoss = null,
                            riftCurrentKind = null,
                            quadStage = CosmicQuadStage.NONE,
                            quadStageTimer = 0f,
                            quadPortalOpen = 0f,
                            quadFighters = emptyList()
                        )
                    )
                    triggerBossStagger(
                        comboHitCount = c.riftQueue.size + c.quadRelayStrikesCount,
                        durationSec = BOSS_ULTIMATE_STAGGER_SEC,
                        customCallout = GameStrings.calloutRiftCollapsedStagger(language)
                    )
                } else {
                    state = state.copy(
                        boss = state.boss.copy(
                            x = curX,
                            y = curY,
                            facing = if (p.x >= curX) 1f else -1f,
                            actionTimer = stageTimer,
                            hurtFlashTimer = nextHurtFlash
                        ),
                        cosmic = c.copy(quadStageTimer = stageTimer)
                    )
                }
            }

            CosmicQuadStage.NONE -> Unit
        }
    }

    private fun evaluateQuadFighterImpact(fighter: QuadRiftFighter, fighterIndex: Int) {
        val p = state.player
        if (p.action == PlayerAction.DEAD || p.action == PlayerAction.SLOWMO_COUNTER) return
        val dist = abs(p.x - fighter.x)
        if (dist > BOSS_SWORD_REACH + 24f || p.y > 125f) return

        if (p.iFramesTimer > 0f) {
            spawnCallout(GameStrings.calloutDodge(language), p.x, p.y + 190f, SunsetPaleGold, 0.92f)
            state = state.copy(stats = state.stats.copy(dodges = state.stats.dodges + 1))
            return
        }

        val contactX = (fighter.x + p.x) * 0.5f
        val contactY = p.y + 116f
        val pending = PendingImpact(
            damage = COSMIC_QUAD_STRIKE_DAMAGE,
            knockbackDir = fighter.facing,
            hitIndex = state.cosmic.quadRelayStrikesCount,
            totalHits = 1,
            remainingSec = currentParryLateGraceSec(),
            contactX = contactX,
            contactY = contactY,
            isFrenzyHit = false,
            attackerX = fighter.x,
            fromClone = false,
            sourceId = nextId++,
            fromQuadFighterIndex = fighterIndex
        )

        if (p.action == PlayerAction.PARRY_STANCE && p.parryWindowTimer > 0f) {
            resolveSuccessfulParry(pending)
            return
        }

        if (p.action == PlayerAction.PARRY_WHIFF) {
            applyDamageToPlayer(COSMIC_QUAD_STRIKE_DAMAGE, fighter.facing)
            return
        }

        state = state.copy(pendingImpacts = state.pendingImpacts + pending)
    }

    private fun applyHardModePattern(pattern: BossPattern): BossPattern {
        if (!state.hardMode || state.screenMode != ScreenMode.PLAYING) return pattern
        if (pattern.category != AttackCategory.PARRYABLE_SWORD || pattern.hits.isEmpty()) return pattern
        // Hard Mode: extend EVERY boss sword combo by +2 chained strikes (longer, more aggressive combo — SAME damage!)
        val baseHits = pattern.hits
        val midA = baseHits[(baseHits.size / 2).coerceIn(0, baseHits.lastIndex)]
        val midB = baseHits[(baseHits.size - 2).coerceIn(0, baseHits.lastIndex)]
        val extendedHits = if (baseHits.size >= 2) {
            baseHits.dropLast(1) + listOf(midA, midB, baseHits.last())
        } else {
            baseHits + listOf(midA, midB)
        }
        return pattern.copy(hits = extendedHits)
    }

    private fun startBossPattern(rawPattern: BossPattern) {
        val pattern = applyHardModePattern(rawPattern)
        if (state.screenMode == ScreenMode.PLAYING) {
            if (pattern.category == AttackCategory.PARRYABLE_SWORD) {
                consecutiveSwordPatterns++
            } else {
                consecutiveSwordPatterns = 0
                recentHeavyCategories.remove(pattern.category)
                recentHeavyCategories.addLast(pattern.category)
                while (recentHeavyCategories.size > 4) {
                    recentHeavyCategories.removeFirst()
                }
            }
        }
        // Boss 2 Phase 1: constantly shadow-step across Left <-> Right when initiating attacks!
        if (state.bossType == BossType.WHITE_KUNOICHI && state.boss.phase == 1) {
            performKunoichiPhase1SideSwitch(emitPoofSound = true)
        }

        val b = state.boss
        val p = state.player
        val dir = if (p.x >= b.x) 1f else -1f

        when (pattern.category) {
            AttackCategory.ANGEL_FLIGHT_SWOOP -> {
                startAngelFlightSwoop()
            }

            AttackCategory.PARRYABLE_SWORD -> {
                state = state.copy(
                    boss = b.copy(
                        facing = dir,
                        action = BossAction.SWORD_COMBO,
                        activePattern = pattern,
                        currentHitIndex = 0,
                        hitSubPhase = HitSubPhase.WINDUP,
                        hitSubTimer = 0f,
                        hitEvaluated = false,
                        comboParriedCount = 0,
                        actionTimer = 0f,
                        telegraphGlintAlpha = 0f
                    ),
                    angel = if (effectiveAttackBossType() == BossType.CELESTIAL_ANGEL) {
                        state.angel.copy(
                            swordCuePlayedForHitIndex = -1,
                            shimmerTimer = if (state.angel.invisible) ANGEL_COMBO_START_SHIMMER_SEC else 0f
                        )
                    } else {
                        state.angel
                    }
                )
                // Boss 2 Phase 2 Twin Pincer (and Boss 5 Rift Twin Pincer): coordinate exact 8/8 alternating opposite-side clone slash!
                if (effectiveAttackBossType() == BossType.WHITE_KUNOICHI && state.twinClone?.active == true) {
                    scheduleCoordinatedCloneStrike(pattern)
                }
            }

            AttackCategory.UNBLOCKABLE -> {
                val windup = unblockableWindupSec(b.phase)
                val rec = if (b.phase >= 2) 0.36f else 0.44f
                emitSound(CombatSoundEvent.UnblockableWarning)
                state = state.copy(
                    boss = b.copy(
                        facing = dir,
                        vx = 0f,
                        action = BossAction.UNBLOCKABLE_THRUST,
                        activePattern = pattern,
                        actionTimer = 0f,
                        actionDuration = windup + UNBLOCKABLE_LUNGE_DUR_SEC + rec,
                        hitEvaluated = false,
                        dangerWarningAlpha = 1f,
                        lastSpecialId = pattern.id
                    ),
                    camera = state.camera.copy(shakeIntensity = max(state.camera.shakeIntensity, 7f))
                )
            }

            AttackCategory.JUMP_SHOCKWAVE -> {
                val roll = rng.nextFloat()
                val chainCount = if (state.hardMode) {
                    when {
                        b.phase >= 2 && roll < 0.42f -> 4
                        b.phase >= 2 -> 3
                        roll < 0.55f -> 3
                        else -> 2
                    }
                } else {
                    when {
                        b.phase >= 2 && roll < 0.28f -> 3
                        b.phase >= 2 && roll < 0.72f -> 2
                        b.phase == 1 && roll < 0.56f -> 2
                        else -> 1
                    }
                }
                emitSound(CombatSoundEvent.JumpWhoosh)
                state = state.copy(
                    boss = b.copy(
                        facing = dir,
                        vx = 0f,
                        action = BossAction.SKY_LEAP_SLAM,
                        activePattern = pattern,
                        skyLeapStage = SkyLeapStage.CROUCH,
                        skyLeapTotalChain = chainCount,
                        skyLeapRemainingChain = chainCount - 1,
                        actionTimer = 0f,
                        actionDuration = 0.16f,
                        hitEvaluated = false,
                        lastSpecialId = pattern.id
                    )
                )
            }

            AttackCategory.CROUCH_BEAM -> {
                // Boss 1 Arcane Beam is ALWAYS extended/long (requires holding crouch!) and auto-aims airborne jumps!
                val extended = true
                val chargeDur = beamChargeDurSec(b.phase)
                val baseFireDur = if (b.phase >= 2) 1.44f else 1.32f
                val fireDur = if (state.hardMode) baseFireDur * 1.35f else baseFireDur
                emitSound(CombatSoundEvent.BeamCharge)
                val airborne = p.y > 10f
                state = state.copy(
                    boss = b.copy(
                        facing = dir,
                        vx = 0f,
                        action = BossAction.ARCANE_BEAM,
                        activePattern = pattern,
                        beamFireDuration = fireDur,
                        beamExtended = extended,
                        actionTimer = 0f,
                        actionDuration = chargeDur + fireDur + 0.16f,
                        hitEvaluated = false,
                        lastSpecialId = pattern.id
                    ),
                    beam = ArcaneBeamState(
                        active = false,
                        charging = true,
                        originX = b.x + dir * 48f,
                        direction = dir,
                        yCenter = 124f,
                        aimTargetX = p.x,
                        aimTargetY = if (airborne) p.y + 92f else 124f,
                        aimingAirborne = airborne,
                        chargeProgress = 0f,
                        fireProgress = 0f,
                        hasHitPlayer = false
                    )
                )
            }
        }
    }

    private fun updateBossSwordCombo(dt: Float, nextHurtFlash: Float) {
        val b = state.boss
        val p = state.player
        val pattern = b.activePattern ?: run {
            finishBossPattern(0.32f)
            return
        }
        // Yukina stays locked at 1.00x; Angel & Cosmic Phase 1 match exact Boss 1 Phase 1 speed;
        // Cosmic Phase 2 runs at exact 0.75 duration multiplier (very fast 10-hit galaxy combos)!
        val effBoss = effectiveAttackBossType()
        val isYukina = effBoss == BossType.WHITE_KUNOICHI
        val isAngel = effBoss == BossType.CELESTIAL_ANGEL
        val isCosmicOwn = state.bossType == BossType.COSMIC_ENTITY && !state.cosmic.riftActive
        val isRiftYomi = state.bossType == BossType.COSMIC_ENTITY &&
            state.cosmic.riftActive &&
            state.cosmic.riftCurrentKind == CosmicRiftAttackKind.YOMI_MIRROR_BLITZ
        val isAngelInvisible = isAngel && state.angel.invisible
        val inCloud = state.bossType == BossType.CELESTIAL_ANGEL && state.angel.cloudArenaActive
        val preset = if (isYukina) AttackSpeedPreset.FLUID else state.attackSpeedPreset
        val effectiveSpeed = if (isYukina) YUKINA_ATTACK_SPEED else null
        val effectivePhase = if (isYukina || isAngel || isCosmicOwn || isRiftYomi) 1 else b.phase
        val cosmicTimeMul = when {
            isCosmicOwn && b.phase >= 2 -> COSMIC_PHASE2_TIME_MUL
            isRiftYomi -> 0.62f
            else -> 1.0f
        }
        val speedMul = if (effectivePhase >= 2) 0.90f else 1.0f
        val hit = pattern.hits.getOrNull(b.currentHitIndex) ?: run {
            finishBossPattern(pattern.recoverySec * speedMul * 0.65f)
            return
        }

        val windupDur = preset.windupDuration(hit, effectivePhase, effectiveSpeed) * cosmicTimeMul
        val activeDur = preset.swingDuration(hit, effectivePhase, effectiveSpeed) * cosmicTimeMul
        val subTimer = b.hitSubTimer + dt
        val dir = if (p.x >= b.x) 1f else -1f
        val halfW = if (inCloud) CLOUD_ARENA_HALF_WIDTH else ARENA_HALF_WIDTH

        when (b.hitSubPhase) {
            HitSubPhase.WINDUP -> {
                val progress = (subTimer / windupDur).coerceIn(0f, 1f)
                val glint = if (isAngelInvisible) 0f else if (progress >= 0.45f) ((progress - 0.45f) / 0.55f) * 0.55f else 0f

                // Magnetic auto-spacing: smoothly positions Boss at crisp sword-clashing distance!
                val idealBossX = (p.x - dir * IDEAL_DUEL_DISTANCE).coerceIn(-halfW, halfW)
                val nextX = (b.x + (idealBossX - b.x) * (dt * (if (isRiftYomi) 22f else 8.5f)).coerceIn(0f, 1f)).coerceIn(-halfW, halfW)
                val nextY = if (inCloud) {
                    (b.y + (p.y - b.y) * (dt * 9.5f).coerceIn(0f, 1f)).coerceIn(CLOUD_ARENA_MIN_Y, CLOUD_ARENA_MAX_Y)
                } else {
                    b.y
                }

                // Boss 4 Celestial Angel (and Boss 5 Phase 5 invisible Seraf attacks!) emit Boss 4's angelic sword cue EARLY during WINDUP!
                var nextAngel = state.angel
                if (isAngel &&
                    nextAngel.swordCuePlayedForHitIndex != b.currentHitIndex &&
                    progress >= 0.25f
                ) {
                    emitSound(
                        if (state.bossType == BossType.CELESTIAL_ANGEL || isAngelInvisible) CombatSoundEvent.AngelSwordCue
                        else CombatSoundEvent.CosmicSwordSwing
                    )
                    nextAngel = nextAngel.copy(
                        swordCuePlayedForHitIndex = b.currentHitIndex,
                        distantFlickerTimer = 0f
                    )
                }

                if (subTimer >= windupDur) {
                    if (isAngel && nextAngel.swordCuePlayedForHitIndex != b.currentHitIndex) {
                        emitSound(
                            if (state.bossType == BossType.CELESTIAL_ANGEL || isAngelInvisible) CombatSoundEvent.AngelSwordCue
                            else CombatSoundEvent.CosmicSwordSwing
                        )
                        nextAngel = nextAngel.copy(
                            swordCuePlayedForHitIndex = b.currentHitIndex,
                            distantFlickerTimer = 0f
                        )
                    } else if (isCosmicOwn) {
                        emitSound(CombatSoundEvent.CosmicSwordSwing)
                    }
                    state = state.copy(
                        boss = b.copy(
                            x = nextX,
                            y = nextY,
                            facing = dir,
                            hitSubPhase = HitSubPhase.ACTIVE,
                            hitSubTimer = 0f,
                            hitEvaluated = false,
                            telegraphGlintAlpha = if (isAngelInvisible) 0f else 0.6f,
                            hurtFlashTimer = nextHurtFlash
                        ),
                        angel = nextAngel
                    )
                } else {
                    state = state.copy(
                        boss = b.copy(
                            x = nextX,
                            y = nextY,
                            facing = dir,
                            hitSubTimer = subTimer,
                            telegraphGlintAlpha = glint,
                            hurtFlashTimer = nextHurtFlash
                        ),
                        angel = nextAngel
                    )
                }
            }

            HitSubPhase.ACTIVE -> {
                val norm = (subTimer / activeDur).coerceIn(0f, 1f)
                val curved = preset.applyCurve(norm)
                // Suppress sword slash ribbon when Angel is invisible so player reacts purely to spiritual audio cues!
                if (!isAngelInvisible) {
                    addBossSwordTrail(b.x, b.y, b.facing, hit.style, curved, b.phase >= 2)
                }

                // Maintain ideal magnetic spacing without clipping into the player!
                val idealBossX = (p.x - dir * IDEAL_DUEL_DISTANCE).coerceIn(-halfW, halfW)
                val nextX = (b.x + (idealBossX - b.x) * (dt * 5.5f).coerceIn(0f, 1f)).coerceIn(-halfW, halfW)
                val nextY = if (inCloud) {
                    (b.y + (p.y - b.y) * (dt * 7.5f).coerceIn(0f, 1f)).coerceIn(CLOUD_ARENA_MIN_Y, CLOUD_ARENA_MAX_Y)
                } else {
                    b.y
                }
                var evaluated = b.hitEvaluated

                val impactNorm = preset.impactProgress
                val glintAlpha = if (isAngelInvisible) {
                    0f
                } else if (norm <= impactNorm) {
                    (0.45f + 0.55f * (norm / impactNorm)).coerceIn(0f, 1f)
                } else {
                    (1f - (norm - impactNorm) / (1f - impactNorm).coerceAtLeast(0.05f)).coerceIn(0f, 1f)
                }

                if (!evaluated && norm >= impactNorm) {
                    evaluated = true
                    evaluateBossSwordImpact(nextX, b.facing, hit, b.currentHitIndex, pattern.hits.size)
                    if (state.player.action == PlayerAction.SLOWMO_COUNTER) return
                }

                if (subTimer >= activeDur) {
                    val nextHitIndex = b.currentHitIndex + 1
                    if (nextHitIndex < pattern.hits.size) {
                        state = state.copy(
                            boss = state.boss.copy(
                                x = nextX,
                                y = nextY,
                                currentHitIndex = nextHitIndex,
                                hitSubPhase = HitSubPhase.WINDUP,
                                hitSubTimer = 0f,
                                hitEvaluated = false,
                                telegraphGlintAlpha = 0f,
                                hurtFlashTimer = nextHurtFlash
                            )
                        )
                        // Boss 2 Phase 1: dance back & forth Left <-> Right between combo strikes as well!
                        if (isYukina && b.phase == 1) {
                            performKunoichiPhase1SideSwitch(emitPoofSound = true)
                        }
                    } else {
                        state = state.copy(
                            boss = state.boss.copy(
                                x = nextX,
                                y = nextY,
                                hitSubPhase = HitSubPhase.RECOVERY,
                                hitSubTimer = 0f,
                                telegraphGlintAlpha = 0f,
                                hurtFlashTimer = nextHurtFlash
                            )
                        )
                    }
                } else {
                    state = state.copy(
                        boss = state.boss.copy(
                            x = nextX,
                            y = nextY,
                            hitSubTimer = subTimer,
                            hitEvaluated = evaluated,
                            telegraphGlintAlpha = glintAlpha,
                            hurtFlashTimer = nextHurtFlash
                        )
                    )
                }
            }

            HitSubPhase.RECOVERY -> {
                val recDur = pattern.recoverySec * speedMul * 0.45f
                if (subTimer >= recDur) {
                    // Yukina Phase 2: steady 1.00x 8/8 cadence; Angel Cloud Arena: return visible after invisible combo!
                    if (inCloud) {
                        state = state.copy(angel = state.angel.copy(invisible = false, opacity = 1f))
                    }
                    val nextCooldown = when {
                        isYukina && b.phase == 2 -> 0.56f
                        inCloud -> 0.28f
                        isAngel -> 0.14f
                        b.phase >= 2 -> 0.05f
                        else -> 0.10f
                    }
                    finishBossPattern(nextCooldown)
                } else {
                    state = state.copy(
                        boss = b.copy(hitSubTimer = subTimer, hurtFlashTimer = nextHurtFlash)
                    )
                }
            }
        }
    }

    private fun evaluateBossSwordImpact(
        bossX: Float,
        bossFacing: Float,
        hit: SwordHitSpec,
        hitIndex: Int,
        totalHits: Int,
        dodgeSuccessChance: Float = 1.0f
    ) {
        val p = state.player
        val b = state.boss
        val inCloud = state.angel.cloudArenaActive
        val dist = abs(p.x - bossX)
        val verticalMiss = if (inCloud) abs(p.y - b.y) > 140f else p.y > 125f
        if (dist > BOSS_SWORD_REACH || verticalMiss) return

        if (p.iFramesTimer > 0f && (dodgeSuccessChance >= 1.0f || rng.nextFloat() < dodgeSuccessChance)) {
            spawnCallout(GameStrings.calloutDodge(language), p.x, p.y + 190f, SunsetPaleGold, 0.95f)
            state = state.copy(stats = state.stats.copy(dodges = state.stats.dodges + 1))
            return
        }

        val contactX = (bossX + p.x) * 0.5f
        val contactY = p.y + 116f
        val pending = PendingImpact(
            damage = hit.damage,
            knockbackDir = bossFacing,
            hitIndex = hitIndex,
            totalHits = totalHits,
            remainingSec = currentParryLateGraceSec(),
            contactX = contactX,
            contactY = contactY,
            isFrenzyHit = false,
            attackerX = bossX,
            fromClone = false,
            sourceId = nextId++
        )

        if (p.action == PlayerAction.PARRY_STANCE && p.parryWindowTimer > 0f) {
            resolveSuccessfulParry(pending)
            return
        }

        if (p.action == PlayerAction.PARRY_WHIFF) {
            applyDamageToPlayer(hit.damage, bossFacing)
            return
        }

        state = state.copy(pendingImpacts = state.pendingImpacts + pending)
    }

    private fun updateBossUnblockable(dt: Float, nextHurtFlash: Float) {
        val b = state.boss
        val p = state.player
        val prevTimer = b.actionTimer
        val timer = prevTimer + dt
        val windup = unblockableWindupSec(b.phase)
        val smashEnd = windup + UNBLOCKABLE_LUNGE_DUR_SEC
        val endTime = smashEnd + (if (b.phase >= 2) 0.36f else 0.44f)

        var nextX = b.x
        var nextFacing = b.facing
        var evaluated = b.hitEvaluated
        var warningAlpha = 0f

        when {
            timer < windup -> {
                // Ominous high-overhead guillotine windup — Boss stays firmly PLANTED in place (NO magnet tracking on dodge!)
                warningAlpha = (0.70f + 0.30f * sin(timer * 24f)).coerceIn(0f, 1f)
            }
            timer < smashEnd -> {
                val smashNorm = ((timer - windup) / UNBLOCKABLE_LUNGE_DUR_SEC).coerceIn(0f, 1f)
                val curved = state.attackSpeedPreset.applyCurve(smashNorm)
                warningAlpha = (1f - smashNorm).coerceIn(0f, 1f) * 0.65f

                // Boss stays rooted where the heavy attack was committed (never magnetically snaps onto a dodging player!)
                nextX = b.x

                // Straight vertical overhead guillotine arc trail (high above head -> stone terrace floor)
                val arcAngle = -1.62f + curved * 2.88f
                val pivotX = nextX + b.facing * 28f
                val pivotY = 148f
                val tipX = pivotX + b.facing * cos(arcAngle) * 182f
                val tipY = (pivotY - sin(arcAngle) * 182f).coerceAtLeast(4f)
                val baseX = pivotX + b.facing * cos(arcAngle) * 58f
                val baseY = (pivotY - sin(arcAngle) * 58f).coerceAtLeast(12f)
                val point = SlashTrailPoint(tipX, tipY, baseX, baseY, 0.24f, 0.24f, UnblockableRed)
                state = state.copy(bossTrail = (state.bossTrail + point).takeLast(22))

                // Impact crashes vertically through standing, crouching, AND jumping heights — MUST swipe Left/Right!
                if (!evaluated && smashNorm >= 0.72f) {
                    evaluated = true
                    val impactX = (nextX + b.facing * 135f).coerceIn(-ARENA_HALF_WIDTH, ARENA_HALF_WIDTH)
                    emitSound(CombatSoundEvent.ShockwaveSlam)
                    spawnDustBurst(impactX, 8f, 22)
                    spawnHitSparks(impactX, 18f, UnblockableRed, 28)
                    state = state.copy(
                        camera = state.camera.copy(shakeIntensity = max(state.camera.shakeIntensity, 21f))
                    )

                    val relX = (p.x - nextX) * b.facing
                    val inHorizontalStrikeZone = relX in -24f..226f
                    val inVerticalGuillotine = p.y < 250f
                    if (inHorizontalStrikeZone && inVerticalGuillotine) {
                        val isSideDodging = p.iFramesTimer > 0f ||
                            p.action == PlayerAction.DODGE_LEFT ||
                            p.action == PlayerAction.DODGE_RIGHT
                        if (isSideDodging) {
                            spawnCallout(GameStrings.calloutPerfectDodge(language), p.x, 198f, SunsetGold, 1.15f)
                            state = state.copy(stats = state.stats.copy(dodges = state.stats.dodges + 1))
                            emitSound(CombatSoundEvent.DodgeWhoosh)
                        } else {
                            applyDamageToPlayer(25, b.facing, knockdownStun = true)
                        }
                    } else if (p.action == PlayerAction.DODGE_LEFT || p.action == PlayerAction.DODGE_RIGHT || p.iFramesTimer > 0f) {
                        spawnCallout(GameStrings.calloutPerfectDodge(language), p.x, 198f, SunsetGold, 1.12f)
                        state = state.copy(stats = state.stats.copy(dodges = state.stats.dodges + 1))
                    }
                }
            }
        }

        if (timer >= endTime) {
            finishBossPattern(if (b.phase >= 2) 0.08f else 0.14f)
        } else {
            state = state.copy(
                boss = state.boss.copy(
                    x = nextX,
                    facing = nextFacing,
                    actionTimer = timer,
                    hitEvaluated = evaluated,
                    dangerWarningAlpha = warningAlpha,
                    hurtFlashTimer = nextHurtFlash
                )
            )
        }
    }

    private fun updateBossSkyLeap(dt: Float, nextHurtFlash: Float) {
        val b = state.boss
        val p = state.player
        val timer = b.actionTimer + dt

        when (b.skyLeapStage) {
            SkyLeapStage.CROUCH -> {
                if (timer >= 0.15f) {
                    state = state.copy(
                        boss = b.copy(
                            skyLeapStage = SkyLeapStage.ASCEND,
                            actionTimer = 0f,
                            actionDuration = 0.32f,
                            hurtFlashTimer = nextHurtFlash
                        )
                    )
                    spawnDustBurst(b.x, 5f, 14)
                } else {
                    state = state.copy(boss = b.copy(actionTimer = timer, hurtFlashTimer = nextHurtFlash))
                }
            }

            SkyLeapStage.ASCEND -> {
                val t = (timer / 0.32f).coerceIn(0f, 1f)
                val eased = 1f - (1f - t) * (1f - t)
                val nextY = eased * 335f
                // Heavy attack stays strictly at launch X (no magnetic chasing when player swipes left/right!)
                val targetX = b.x.coerceIn(-ARENA_HALF_WIDTH + 90f, ARENA_HALF_WIDTH - 90f)
                if (t >= 1f) {
                    state = state.copy(
                        boss = b.copy(
                            x = targetX,
                            y = 335f,
                            skyLeapStage = SkyLeapStage.APEX,
                            actionTimer = 0f,
                            actionDuration = 0.17f,
                            hurtFlashTimer = nextHurtFlash
                        )
                    )
                } else {
                    state = state.copy(
                        boss = b.copy(x = targetX, y = nextY, actionTimer = timer, hurtFlashTimer = nextHurtFlash)
                    )
                }
            }

            SkyLeapStage.APEX -> {
                if (timer >= 0.17f) {
                    state = state.copy(
                        boss = b.copy(
                            skyLeapStage = SkyLeapStage.SLAM,
                            actionTimer = 0f,
                            actionDuration = 0.13f,
                            hurtFlashTimer = nextHurtFlash
                        )
                    )
                } else {
                    state = state.copy(boss = b.copy(actionTimer = timer, hurtFlashTimer = nextHurtFlash))
                }
            }

            SkyLeapStage.SLAM -> {
                val t = (timer / 0.13f).coerceIn(0f, 1f)
                val nextY = 335f * (1f - t * t)
                if (t >= 1f) {
                    emitSound(CombatSoundEvent.ShockwaveSlam)
                    val speed = if (b.phase >= 2) 700f else 620f
                    val leftWave = Shockwave(id = nextId++, x = b.x - 24f, vx = -speed)
                    val rightWave = Shockwave(id = nextId++, x = b.x + 24f, vx = speed)

                    if (abs(p.x - b.x) < 74f && p.y < 60f && p.iFramesTimer <= 0f) {
                        applyDamageToPlayer(25, if (p.x >= b.x) 1f else -1f, knockdownStun = true)
                    }

                    spawnDustBurst(b.x, 8f, 26)
                    spawnHitSparks(b.x, 12f, SunsetEmberOrange, 24)
                    val landDur = if (b.skyLeapRemainingChain > 0) {
                        if (b.phase >= 2) 0.26f else 0.32f
                    } else {
                        if (b.phase >= 2) 0.40f else 0.52f
                    }
                    state = state.copy(
                        boss = state.boss.copy(
                            y = 0f,
                            skyLeapStage = SkyLeapStage.LANDED,
                            actionTimer = 0f,
                            actionDuration = landDur,
                            hurtFlashTimer = nextHurtFlash
                        ),
                        shockwaves = state.shockwaves + leftWave + rightWave,
                        camera = state.camera.copy(shakeIntensity = max(state.camera.shakeIntensity, 20f))
                    )
                } else {
                    state = state.copy(boss = b.copy(y = nextY, actionTimer = timer, hurtFlashTimer = nextHurtFlash))
                }
            }

            SkyLeapStage.LANDED -> {
                if (timer >= b.actionDuration) {
                    if (b.skyLeapRemainingChain > 0) {
                        // Immediately launch consecutive Sky Leap Slam!
                        val dir = if (p.x >= b.x) 1f else -1f
                        emitSound(CombatSoundEvent.JumpWhoosh)
                        state = state.copy(
                            boss = b.copy(
                                facing = dir,
                                skyLeapStage = SkyLeapStage.CROUCH,
                                skyLeapRemainingChain = b.skyLeapRemainingChain - 1,
                                actionTimer = 0f,
                                actionDuration = 0.16f,
                                hurtFlashTimer = nextHurtFlash
                            )
                        )
                    } else {
                        finishBossPattern(if (b.phase >= 2) 0.06f else 0.11f)
                    }
                } else {
                    state = state.copy(boss = b.copy(actionTimer = timer, hurtFlashTimer = nextHurtFlash))
                }
            }
        }
    }

    private fun updateBossArcaneBeam(dt: Float, nextHurtFlash: Float) {
        val b = state.boss
        val p = state.player
        val timer = b.actionTimer + dt
        val chargeDur = beamChargeDurSec(b.phase)
        val fireDur = b.beamFireDuration
        val totalDur = chargeDur + fireDur + 0.16f
        val originX = b.x + b.facing * 52f
        val airborne = p.y > 10f
        val aimTargetX = p.x
        val aimTargetY = if (airborne) p.y + 92f else 124f

        when {
            timer < chargeDur -> {
                val chargeProg = (timer / chargeDur).coerceIn(0f, 1f)
                // Heavy attack stays planted in place; automatically tracks upward if player jumps!
                state = state.copy(
                    boss = b.copy(actionTimer = timer, hurtFlashTimer = nextHurtFlash),
                    beam = state.beam.copy(
                        charging = true,
                        active = false,
                        originX = originX,
                        direction = b.facing,
                        aimTargetX = aimTargetX,
                        aimTargetY = aimTargetY,
                        aimingAirborne = airborne,
                        chargeProgress = chargeProg
                    )
                )
            }

            timer < chargeDur + fireDur -> {
                val fireProg = ((timer - chargeDur) / fireDur).coerceIn(0f, 1f)
                if (!state.beam.active) {
                    emitSound(CombatSoundEvent.BeamFireLong)
                    state = state.copy(
                        camera = state.camera.copy(shakeIntensity = max(state.camera.shakeIntensity, 17f))
                    )
                }
                state = state.copy(
                    boss = b.copy(actionTimer = timer, hurtFlashTimer = nextHurtFlash),
                    beam = state.beam.copy(
                        charging = false,
                        active = true,
                        originX = originX,
                        direction = b.facing,
                        aimTargetX = aimTargetX,
                        aimTargetY = aimTargetY,
                        aimingAirborne = airborne,
                        fireProgress = fireProg
                    )
                )
            }

            timer < totalDur -> {
                state = state.copy(
                    boss = b.copy(actionTimer = timer, hurtFlashTimer = nextHurtFlash),
                    beam = ArcaneBeamState()
                )
            }

            else -> {
                state = state.copy(beam = ArcaneBeamState())
                finishBossPattern(if (b.phase >= 2) 0.06f else 0.11f)
            }
        }
    }

    private fun updateShockwaves(dt: Float, prevPlayerX: Float = state.player.x) {
        if (state.shockwaves.isEmpty()) return
        val p = state.player
        val maxWaveX = if (state.bossType == BossType.COSMIC_ENTITY && state.cosmic.giantScale > 1.5f) {
            COSMIC_GIANT_ARENA_HALF_WIDTH + 180f
        } else {
            ARENA_HALF_WIDTH + 120f
        }
        val isCosmicPhase3 = state.bossType == BossType.COSMIC_ENTITY && state.boss.phase == 3
        val updated = mutableListOf<Shockwave>()

        for (wave in state.shockwaves) {
            val nextX = wave.x + wave.vx * dt
            val nextLife = wave.life - dt
            if (nextLife <= 0f || abs(nextX) > maxWaveX) continue

            var hit = wave.hasHitPlayer
            if (!hit) {
                // Continuous swept relative-X check prevents dashing through shockwaves at any speed/FPS!
                val halfHitW = wave.width * 0.55f + 18f
                val relStart = wave.x - prevPlayerX
                val relEnd = nextX - p.x
                val overlapX = min(relStart, relEnd) <= halfHitW && max(relStart, relEnd) >= -halfHitW
                val playerFeetBelowWave = p.y < wave.height - 10f
                if (overlapX && playerFeetBelowWave) {
                    // Shockwaves MUST be jumped over — horizontal left/right dodge i-frames NEVER pass through them!
                    // Only existing knockdown/hurt/slowmo/dead recovery protection avoids double-hitting a downed hero.
                    val hasRecoveryProtection = p.action == PlayerAction.KNOCKDOWN_STUN ||
                        p.action == PlayerAction.HURT ||
                        p.action == PlayerAction.SLOWMO_COUNTER ||
                        p.action == PlayerAction.DEAD
                    if (hasRecoveryProtection) {
                        hit = true
                    } else {
                        hit = true
                        applyDamageToPlayer(
                            damage = 25,
                            knockbackDir = sign(wave.vx),
                            knockdownStun = true,
                            knockdownDurationSec = if (isCosmicPhase3) COSMIC_PHASE3_KNOCKDOWN_STUN_SEC else KNOCKDOWN_STUN_DURATION_SEC,
                            knockdownIFramesSec = if (isCosmicPhase3) COSMIC_PHASE3_KNOCKDOWN_IFRAMES_SEC else KNOCKDOWN_STUN_IFRAMES_SEC
                        )
                    }
                }
            }
            updated.add(wave.copy(x = nextX, life = nextLife, hasHitPlayer = hit))
        }
        state = state.copy(shockwaves = updated)
    }

    private fun updateArcaneBeam(dt: Float) {
        val beam = state.beam
        if (!beam.active || beam.hasHitPlayer) return

        val p = state.player
        val inFront = (p.x - beam.originX) * beam.direction > -18f
        if (!inFront) return

        // Boss 1 Arcane Beam auto-aims mid-air jumps AND lasts long — ONLY holding CROUCH on the ground avoids it!
        val isGroundedCrouch = p.action == PlayerAction.CROUCH && p.y <= 10f
        if (isGroundedCrouch) {
            if (rng.nextFloat() < 0.35f) {
                spawnHitSparks(p.x, (beam.yCenter - beam.halfThickness) - 2f, ArcaneViolet, 2)
            }
            return
        }

        // Standing, jumping (auto-aimed in mid-air!), or dodging -> direct beam hit!
        state = state.copy(beam = beam.copy(hasHitPlayer = true))
        applyDamageToPlayer(25, beam.direction, knockdownStun = true)
    }

    private fun finishBossPattern(cooldownBase: Float) {
        if (state.bossType == BossType.COSMIC_ENTITY && state.cosmic.riftActive) {
            beginCosmicRiftExitPull()
            return
        }
        val jitter = rng.nextFloat() * (if (state.hardMode) 0.03f else 0.06f)
        val scaledBase = if (state.hardMode) cooldownBase * HARD_MODE_COOLDOWN_MULT else cooldownBase
        val nextCooldown = if (state.screenMode == ScreenMode.TUTORIAL) 0.72f else scaledBase + jitter
        state = state.copy(
            boss = state.boss.copy(
                action = BossAction.IDLE,
                actionTimer = 0f,
                activePattern = null,
                comboParriedCount = 0,
                attackCooldown = nextCooldown,
                telegraphGlintAlpha = 0f,
                dangerWarningAlpha = 0f
            )
        )
    }

    private fun addBossSwordTrail(
        bx: Float,
        by: Float,
        facing: Float,
        style: SwordSwingStyle,
        norm: Float,
        isPhase2: Boolean
    ) {
        val effBoss = effectiveAttackBossType()
        val isYukina = effBoss == BossType.WHITE_KUNOICHI
        val isAngel = effBoss == BossType.CELESTIAL_ANGEL
        val isCosmic = effBoss == BossType.COSMIC_ENTITY
        val pivotX = bx + facing * (if (isYukina) 18f else if (isCosmic) 34f else 28f)
        val pivotY = by + (if (isYukina) 112f else if (isCosmic) 142f else 136f)
        val tipX: Float
        val tipY: Float
        val baseX: Float
        val baseY: Float

        if (style == SwordSwingStyle.QUICK_THRUST) {
            val reach = if (isYukina) (34f + norm * 98f) else if (isCosmic) (68f + norm * 176f) else (52f + norm * 145f)
            val bladeSpan = if (isYukina) 54f else if (isCosmic) 112f else 88f
            tipX = pivotX + facing * reach
            tipY = pivotY - (if (isYukina) 8f else 12f)
            baseX = pivotX + facing * max(12f, reach - bladeSpan)
            baseY = pivotY - (if (isYukina) 8f else 12f)
        } else {
            val angle = when (style) {
                SwordSwingStyle.OVERHEAD_CHOP, SwordSwingStyle.HEAVY_FINISHER -> -1.65f + norm * 2.95f
                SwordSwingStyle.DIAGONAL_DOWN -> -1.32f + norm * 2.50f
                SwordSwingStyle.HIGH_ARC_CLEAVE -> -1.90f + norm * 3.10f
                SwordSwingStyle.REVERSE_UP -> 1.15f - norm * 2.35f
                SwordSwingStyle.HORIZONTAL_SWEEP -> -0.7f + norm * 1.6f
                SwordSwingStyle.QUICK_THRUST -> 0f
            }
            val tipRad = if (isYukina) 106f else if (isCosmic) 204f else 168f
            val baseRad = if (isYukina) 44f else if (isCosmic) 78f else 68f
            tipX = pivotX + facing * cos(angle) * tipRad
            tipY = pivotY - sin(angle) * tipRad
            baseX = pivotX + facing * cos(angle) * baseRad
            baseY = pivotY - sin(angle) * baseRad
        }
        // Subtle, refined steel-crimson blade arc (radiant gold for Celestial Angel, cyan-indigo nebula for Cosmic Entity!)
        val color = when {
            isCosmic -> Color(0xFF7BE8FF)
            isAngel -> Color(0xFFF5C842)
            state.boss.action == BossAction.FRENZY_99 -> Color(0xFFD63C4E)
            isPhase2 -> Color(0xFFB84C54)
            else -> Color(0xFF9E444C)
        }
        val point = SlashTrailPoint(tipX, tipY, baseX, baseY, 0.13f, 0.13f, color)
        state = state.copy(bossTrail = (state.bossTrail + point).takeLast(18))
    }

    // ------------------------------------------------------------------------
    // DAMAGE & PHASE TRANSITIONS
    // ------------------------------------------------------------------------

    private fun applyDamageToPlayer(
        damage: Int,
        knockbackDir: Float,
        lightChip: Boolean = false,
        grantGraceIFrames: Float = 0f,
        knockdownStun: Boolean = false,
        knockdownDurationSec: Float = KNOCKDOWN_STUN_DURATION_SEC,
        knockdownIFramesSec: Float = KNOCKDOWN_STUN_IFRAMES_SEC
    ) {
        val p = state.player
        if (p.action == PlayerAction.DEAD || p.action == PlayerAction.SLOWMO_COUNTER) return

        // Tutorial mode: non-lethal practice with immediate aesthetic coaching feedback!
        if (state.screenMode == ScreenMode.TUTORIAL) {
            emitSound(CombatSoundEvent.PlayerHurt)
            spawnHitSparks(p.x, p.y + 108f, UnblockableRed, 8)
            val feedback = when (state.tutorial.step) {
                else -> GameStrings.tutDamageHint(state.tutorial.step, language)
            }
            state = state.copy(
                player = p.copy(
                    hp = p.maxHp,
                    action = PlayerAction.HURT,
                    actionTimer = 0f,
                    actionDuration = 0.18f,
                    vx = knockbackDir * 150f,
                    hurtFlashTimer = 0.20f,
                    iFramesTimer = 0.28f,
                    parryWindowTimer = 0f,
                    queuedAttack = false
                ),
                tutorial = state.tutorial.copy(
                    beamCrouchHoldSec = 0f,
                    feedbackText = feedback,
                    feedbackTimer = 1.65f,
                    feedbackIsError = true
                ),
                playerDamageVignette = 0.42f,
                camera = state.camera.copy(shakeIntensity = max(state.camera.shakeIntensity, 9f))
            )
            return
        }

        val nextHp = max(0, p.hp - damage)
        emitSound(CombatSoundEvent.PlayerHurt)
        spawnHitSparks(p.x, p.y + 108f, UnblockableRed, if (lightChip) 5 else if (knockdownStun) 16 else 10)
        spawnBloodBurst(
            x = p.x,
            y = p.y + 108f,
            dirX = knockbackDir,
            count = if (lightChip) 7 else if (knockdownStun) 26 else 22,
            heavy = !lightChip && (damage >= 22 || knockdownStun)
        )
        if (!lightChip) hitstopTimer = if (knockdownStun) 0.070f else 0.055f

        if (nextHp <= 0) {
            spawnBloodBurst(p.x, p.y + 98f, knockbackDir, count = 34, heavy = true)
            state = state.copy(
                screenMode = ScreenMode.DEFEAT,
                pendingImpacts = emptyList(),
                player = p.copy(
                    hp = 0,
                    action = PlayerAction.DEAD,
                    actionTimer = 0f,
                    vx = knockbackDir * 160f,
                    hurtFlashTimer = 0.35f
                ),
                stats = state.stats.copy(currentParryStreak = 0),
                playerDamageVignette = 1f,
                camera = state.camera.copy(shakeIntensity = 20f)
            )
        } else if (lightChip) {
            // During 99-hit frenzy or 100-clone kick storm, missed hits deal damage without hard-stunning controls
            state = state.copy(
                player = p.copy(
                    hp = nextHp,
                    hurtFlashTimer = 0.14f,
                    iFramesTimer = max(p.iFramesTimer, grantGraceIFrames)
                ),
                stats = state.stats.copy(currentParryStreak = 0),
                playerDamageVignette = 0.48f,
                camera = state.camera.copy(shakeIntensity = max(state.camera.shakeIntensity, 8f))
            )
        } else if (knockdownStun) {
            // Heavy boss attacks knock the Hero down to the floor into a brief knockdown stun (falls & quickly recovers)!
            spawnDustBurst(p.x, 6f, 14)
            state = state.copy(
                pendingImpacts = emptyList(),
                player = p.copy(
                    hp = nextHp,
                    action = PlayerAction.KNOCKDOWN_STUN,
                    actionTimer = 0f,
                    actionDuration = knockdownDurationSec,
                    vx = knockbackDir * 330f,
                    vy = 250f,
                    iFramesTimer = max(p.iFramesTimer, knockdownIFramesSec),
                    hurtFlashTimer = 0.30f,
                    parryWindowTimer = 0f,
                    queuedAttack = false
                ),
                stats = state.stats.copy(currentParryStreak = 0),
                playerDamageVignette = 0.94f,
                camera = state.camera.copy(shakeIntensity = max(state.camera.shakeIntensity, 19f))
            )
            spawnCallout(GameStrings.calloutPlayerKnockedDown(language), p.x, 196f, UnblockableRed, 1.15f)
        } else {
            state = state.copy(
                player = p.copy(
                    hp = nextHp,
                    action = PlayerAction.HURT,
                    actionTimer = 0f,
                    actionDuration = 0.25f,
                    vx = knockbackDir * 220f,
                    hurtFlashTimer = 0.24f,
                    parryWindowTimer = 0f,
                    queuedAttack = false
                ),
                stats = state.stats.copy(currentParryStreak = 0),
                playerDamageVignette = 0.85f,
                camera = state.camera.copy(shakeIntensity = max(state.camera.shakeIntensity, 14f))
            )
        }
    }

    private fun applyDamageToBoss(damage: Int, heavy: Boolean) {
        val b = state.boss
        if (b.action == BossAction.DEFEATED) return

        // Tutorial sparring dummy never dies or shifts phases; tracks ATTACK step progress cleanly!
        if (state.screenMode == ScreenMode.TUTORIAL) {
            state = state.copy(
                boss = b.copy(
                    hp = max(500, b.hp - damage),
                    hurtFlashTimer = 0.20f
                )
            )
            if (state.tutorial.step == TutorialStep.ATTACK) {
                val nextCount = state.tutorial.stepProgress + 1
                if (nextCount >= state.tutorial.stepTarget) {
                    advanceTutorialStep(
                        nextStep = TutorialStep.JUMP_SHOCKWAVE,
                        nextTarget = 2,
                        feedback = GameStrings.tutAttackComplete(language)
                    )
                } else {
                    state = state.copy(
                        tutorial = state.tutorial.copy(
                            stepProgress = nextCount,
                            feedbackText = GameStrings.tutAttackProgress(nextCount, state.tutorial.stepTarget, language),
                            feedbackTimer = 1.25f,
                            feedbackIsError = false
                        )
                    )
                }
            }
            return
        }

        val phase2Threshold = (b.maxHp * bossDef.phase2HpThresholdRatio).toInt()
        val phase3Threshold = bossDef.phase3HpThresholdRatio?.let { (b.maxHp * it).toInt() }
        val frenzyThreshold = phase3Threshold ?: (b.maxHp * FRENZY_99_HP_THRESHOLD_RATIO).toInt()
        var nextHp = max(0, b.hp - damage)
        var triggerPhase2 = false

        if (b.phase == 1 && nextHp <= phase2Threshold) {
            nextHp = phase2Threshold
            triggerPhase2 = true
        }

        // Boss 1: Phase 3 — Guarantee the 99-hit desperation climax triggers when HP is truly low (<= 18%)!
        if (state.bossType == BossType.CRIMSON_RONIN && b.phase >= 2 && !b.frenzy99Triggered && nextHp <= frenzyThreshold) {
            nextHp = max(140, nextHp)
            state = state.copy(
                boss = b.copy(
                    hp = nextHp,
                    hurtFlashTimer = 0.22f
                )
            )
            if (state.player.action != PlayerAction.SLOWMO_COUNTER) {
                startFrenzy99()
            }
            return
        }

        // Boss 2: Phase 3 — Trigger 100-body storm only when HP is truly low (<= 18%, not equal 1/3)!
        if (state.bossType == BossType.WHITE_KUNOICHI && phase3Threshold != null &&
            b.phase >= 2 && !b.cloneStormTriggered && nextHp <= phase3Threshold
        ) {
            nextHp = max(180, nextHp)
            state = state.copy(
                boss = b.copy(
                    hp = nextHp,
                    hurtFlashTimer = 0.22f
                )
            )
            startCloneStorm100()
            return
        }

        // Boss 3: Mind Reader — Queue Mind Control final phase right after this hit's knockdown stun finishes!
        if (state.bossType == BossType.MIND_READER && !state.mindReader.mindControlTriggered && nextHp <= phase2Threshold) {
            nextHp = max(130, nextHp)
            state = state.copy(
                boss = b.copy(
                    hp = nextHp,
                    hurtFlashTimer = 0.28f
                ),
                mindReader = state.mindReader.copy(
                    pendingMindControlAfterKnockdown = true
                )
            )
            return
        }

        // Boss 3 Final Phase (Mind Control): Require 2 separate breakthrough hits + 2 blocked replays -> 10s Stagger!
        if (state.bossType == BossType.MIND_READER &&
            state.mindReader.mindControlActive &&
            !state.mindReader.mindControlFinaleStaggerUnlocked
        ) {
            val hitsDone = state.mindReader.mindControlHitsCompleted
            if (hitsDone == 0) {
                nextHp = max(68, min(b.hp - 1, nextHp))
                state = state.copy(
                    boss = b.copy(hp = nextHp, hurtFlashTimer = 0.28f),
                    mindReader = state.mindReader.copy(mindControlHitsCompleted = 1)
                )
                return
            } else if (hitsDone == 1) {
                nextHp = max(25, min(b.hp - 1, nextHp))
                state = state.copy(
                    boss = b.copy(hp = nextHp, hurtFlashTimer = 0.28f),
                    mindReader = state.mindReader.copy(mindControlHitsCompleted = 2)
                )
                return
            }
        }

        // Boss 4 (Celestial Angel): Equal Phase 3 threshold (<= 33.3% HP) triggers Cloud Updraft Ascent!
        if (state.bossType == BossType.CELESTIAL_ANGEL && phase3Threshold != null &&
            b.phase >= 2 && !state.angel.phase3Triggered && nextHp <= phase3Threshold
        ) {
            nextHp = phase3Threshold
            state = state.copy(
                boss = b.copy(
                    hp = nextHp,
                    hurtFlashTimer = 0.24f
                )
            )
            startAngelCloudAscent()
            return
        }

        // Boss 4 Phase 3 Cloud Finale: when HP drops sufficiently low (scales with Hard Mode maxHp!),
        // BOTH fighters fall back to the ground and Seraf is staggered for 10 seconds!
        val cloudFallHp = if (state.hardMode) (ANGEL_CLOUD_FALL_HP * HARD_MODE_BOSS_HP_MULT).toInt() else ANGEL_CLOUD_FALL_HP
        if (state.bossType == BossType.CELESTIAL_ANGEL &&
            state.angel.cloudArenaActive &&
            !state.angel.cloudFallTriggered &&
            nextHp <= cloudFallHp
        ) {
            nextHp = max(cloudFallHp, nextHp)
            state = state.copy(
                boss = b.copy(
                    hp = nextHp,
                    hurtFlashTimer = 0.26f
                )
            )
            startAngelCloudFall()
            return
        }

        // Boss 5 (Cosmic Entity — Astralis): 5-Phase threshold state transitions!
        if (state.bossType == BossType.COSMIC_ENTITY) {
            val p3Threshold = phase3Threshold ?: (b.maxHp * 0.60f).toInt()
            val p4Threshold = bossDef.phase4HpThresholdRatio?.let { (b.maxHp * it).toInt() } ?: (b.maxHp * 0.40f).toInt()
            val p5Threshold = bossDef.phase5HpThresholdRatio?.let { (b.maxHp * it).toInt() } ?: (b.maxHp * 0.20f).toInt()
            if (b.phase >= 2 && !state.cosmic.phase3Triggered && nextHp <= p3Threshold) {
                state = state.copy(boss = b.copy(hp = p3Threshold, hurtFlashTimer = 0.24f))
                startCosmicGiantGrow()
                return
            }
            if (b.phase >= 3 && !state.cosmic.giantSwordFinaleTriggered && !state.cosmic.phase4Triggered && nextHp <= p4Threshold) {
                state = state.copy(boss = b.copy(hp = p4Threshold, hurtFlashTimer = 0.24f))
                startCosmicGiantSwordFinale()
                return
            }
            if (b.phase >= 3 && state.cosmic.giantSwordFinaleTriggered && !state.cosmic.phase4Triggered && nextHp <= p4Threshold) {
                state = state.copy(boss = b.copy(hp = p4Threshold, hurtFlashTimer = 0.24f))
                return
            }
            if (b.phase >= 4 && !state.cosmic.phase5Triggered && nextHp <= p5Threshold) {
                state = state.copy(boss = b.copy(hp = p5Threshold, hurtFlashTimer = 0.24f))
                startCosmicRiftPhase5()
                return
            }
        }

        if (nextHp <= 0) {
            val nextUnlock = (bossDef.bossType.orderNumber + 1).coerceAtMost(BossType.entries.size)
            if (nextUnlock > unlockedBossCount) {
                unlockedBossCount = nextUnlock
            }
            emitSound(CombatSoundEvent.SlowMoFinisher)
            spawnParrySparks(b.x, b.y + 120f, 38)
            spawnBloodBurst(b.x, b.y + 120f, state.player.facing, count = 42, heavy = true)
            state = state.copy(
                screenMode = ScreenMode.VICTORY,
                unlockedBossCount = unlockedBossCount,
                pendingImpacts = emptyList(),
                beam = ArcaneBeamState(),
                shockwaves = emptyList(),
                twinClone = null,
                twinCloneTrail = emptyList(),
                flyingKickClones = emptyList(),
                angel = state.angel.copy(invisible = false, opacity = 1f),
                cosmic = state.cosmic.copy(
                    starfallActive = false,
                    starfallStars = emptyList(),
                    riftActive = false,
                    quadStage = CosmicQuadStage.NONE,
                    quadFighters = emptyList(),
                    giantScale = 1f
                ),
                boss = b.copy(
                    hp = 0,
                    action = BossAction.DEFEATED,
                    actionTimer = 0f,
                    hurtFlashTimer = 0.45f,
                    telegraphGlintAlpha = 0f,
                    dangerWarningAlpha = 0f
                ),
                camera = state.camera.copy(shakeIntensity = 26f)
            )
            return
        }

        if (triggerPhase2) {
            if (state.bossType == BossType.CELESTIAL_ANGEL) {
                state = state.copy(boss = b.copy(hp = nextHp, hurtFlashTimer = 0.26f))
                startAngelVanishSlowMo()
                return
            }
            if (state.bossType == BossType.COSMIC_ENTITY) {
                emitSound(CombatSoundEvent.SlowMoTrigger)
                emitSound(CombatSoundEvent.CosmicRiftOpen)
                spawnHitSparks(b.x, 128f, Color(0xFF7BE8FF), 40)
                spawnDustBurst(b.x, 6f, 22)
                state = state.copy(
                    pendingImpacts = emptyList(),
                    beam = ArcaneBeamState(),
                    timeScale = 0.24f,
                    slowMoOverlayAlpha = 0.48f,
                    phase2BannerTimer = 2.85f,
                    phaseBannerTitle = GameStrings.bannerPhase2CosmicTitle(language),
                    phaseBannerSubtitle = GameStrings.bannerPhase2CosmicSub(language),
                    boss = b.copy(
                        hp = nextHp,
                        phase = 2,
                        action = BossAction.PHASE_TRANSITION,
                        actionTimer = 0f,
                        actionDuration = 1.80f,
                        activePattern = null,
                        hurtFlashTimer = 0.28f,
                        telegraphGlintAlpha = 0f,
                        dangerWarningAlpha = 0f
                    ),
                    camera = state.camera.copy(shakeIntensity = 22f)
                )
                return
            }

            val isKunoichi = state.bossType == BossType.WHITE_KUNOICHI
            emitSound(if (isKunoichi) CombatSoundEvent.ClonePoof else CombatSoundEvent.Phase2Roar)
            spawnHitSparks(b.x, 120f, if (isKunoichi) Color.White else BossPhase2Flame, 38)
            spawnDustBurst(b.x, 6f, 22)

            val spawnedClone = if (isKunoichi) {
                val p = state.player
                val facingHero = if (p.x >= b.x) 1f else -1f
                // Start the Twin Clone INSIDE Yukina's exact position (splitOriginX = b.x) so the player watches
                // her visibly split from ONE silhouette into TWO flanking bodies over 2.35s!
                TwinCloneState(
                    active = true,
                    x = b.x,
                    y = 0f,
                    facing = facingHero,
                    attackCooldown = 0f,
                    splitOriginX = b.x,
                    sash = List(7) { ScarfNode(b.x - facingHero * it * 10f, 88f) }
                )
            } else {
                null
            }

            state = state.copy(
                pendingImpacts = emptyList(),
                beam = ArcaneBeamState(),
                twinClone = spawnedClone,
                phase2BannerTimer = if (isKunoichi) 2.85f else 2.5f,
                phaseBannerTitle = if (isKunoichi) GameStrings.bannerPhase2KunoichiTitle(language) else GameStrings.defaultPhase2Banner(language),
                phaseBannerSubtitle = if (isKunoichi) {
                    GameStrings.bannerPhase2KunoichiSub(language)
                } else {
                    GameStrings.bannerPhase2RoninSub(language)
                },
                boss = b.copy(
                    hp = nextHp,
                    phase = 2,
                    action = BossAction.PHASE_TRANSITION,
                    actionTimer = 0f,
                    actionDuration = if (isKunoichi) KUNOICHI_PHASE2_SPLIT_SEC else 1.15f,
                    activePattern = null,
                    hurtFlashTimer = 0.3f,
                    telegraphGlintAlpha = 0f,
                    dangerWarningAlpha = 0f
                ),
                camera = state.camera.copy(shakeIntensity = 24f)
            )
            return
        }

        state = state.copy(
            boss = b.copy(
                hp = nextHp,
                hurtFlashTimer = if (heavy) 0.20f else 0.12f
            ),
            camera = state.camera.copy(
                shakeIntensity = max(state.camera.shakeIntensity, if (heavy) 10f else 4f)
            )
        )
    }

    private fun enforceArenaBoundsAndSeparation() {
        val inCosmicStarfall = state.bossType == BossType.COSMIC_ENTITY && state.cosmic.starfallActive
        val inCloneStorm = state.boss.action == BossAction.CLONE_STORM_100
        val inCloud = state.angel.cloudArenaActive
        val inCosmicGiant = state.bossType == BossType.COSMIC_ENTITY && state.cosmic.giantScale > 1.5f
        val halfW = when {
            inCosmicStarfall -> COSMIC_STARFALL_HALF_WIDTH
            inCosmicGiant -> COSMIC_GIANT_ARENA_HALF_WIDTH
            inCloneStorm -> ZOOM_ARENA_HALF_WIDTH
            inCloud -> CLOUD_ARENA_HALF_WIDTH
            else -> ARENA_HALF_WIDTH
        }
        var px = state.player.x.coerceIn(-halfW, halfW)
        var bx = state.boss.x.coerceIn(-halfW, halfW)

        val skipSeparation = inCloneStorm ||
            inCloud ||
            inCosmicStarfall ||
            inCosmicGiant ||
            state.boss.slideDashTimer > 0f ||
            state.boss.action == BossAction.ANGEL_FLIGHT_SWOOP ||
            state.boss.action == BossAction.ANGEL_CLOUD_ASCENT ||
            state.boss.action == BossAction.ANGEL_CLOUD_FALL ||
            state.boss.action == BossAction.COSMIC_GIANT_STOMP ||
            state.boss.action == BossAction.COSMIC_GIANT_HAND_SLAM ||
            state.boss.action == BossAction.COSMIC_GIANT_SWORD_FINALE ||
            state.boss.action == BossAction.COSMIC_RIFT_GAUNTLET ||
            state.player.action == PlayerAction.DODGE_LEFT ||
            state.player.action == PlayerAction.DODGE_RIGHT ||
            state.player.action == PlayerAction.DODGE_UP ||
            state.player.action == PlayerAction.DODGE_DOWN ||
            state.player.action == PlayerAction.SLOWMO_COUNTER ||
            state.boss.y > 60f ||
            state.player.y > 60f

        val bossHeavyRooted = state.boss.action == BossAction.UNBLOCKABLE_THRUST ||
            state.boss.action == BossAction.SKY_LEAP_SLAM ||
            state.boss.action == BossAction.ARCANE_BEAM

        if (!skipSeparation) {
            val diff = bx - px
            val absDiff = abs(diff)
            if (absDiff < MIN_CHAR_SEPARATION) {
                val pushDir = if (diff >= 0f) 1f else -1f
                if (bossHeavyRooted) {
                    // Keep the boss completely planted in place during heavy attacks; yield only player X
                    val overlap = MIN_CHAR_SEPARATION - absDiff
                    px = (px - pushDir * overlap).coerceIn(-halfW, halfW)
                } else {
                    val overlap = (MIN_CHAR_SEPARATION - absDiff) * 0.5f
                    px = (px - pushDir * overlap).coerceIn(-halfW, halfW)
                    bx = (bx + pushDir * overlap).coerceIn(-halfW, halfW)
                }
            }
        }

        state = state.copy(
            player = state.player.copy(x = px),
            boss = state.boss.copy(x = bx)
        )
    }

    private fun updatePostDuel(dt: Float) {
        state = state.copy(
            player = state.player.copy(actionTimer = state.player.actionTimer + dt),
            boss = state.boss.copy(actionTimer = state.boss.actionTimer + dt)
        )
    }

    // ------------------------------------------------------------------------
    // CAMERA, PARTICLES, CLOTHS & VFX
    // ------------------------------------------------------------------------

    private fun updateCamera(realDt: Float) {
        val p = state.player
        val b = state.boss
        val cam = state.camera
        val inCloneStorm = b.action == BossAction.CLONE_STORM_100
        val inCloud = state.angel.cloudArenaActive
        val inCloudAscent = b.action == BossAction.ANGEL_CLOUD_ASCENT
        val inCloudFall = b.action == BossAction.ANGEL_CLOUD_FALL
        val inCosmicStarfall = state.bossType == BossType.COSMIC_ENTITY && state.cosmic.starfallActive
        val inCosmicRift = state.bossType == BossType.COSMIC_ENTITY && state.cosmic.riftActive
        val inCosmicGiantGrow = state.bossType == BossType.COSMIC_ENTITY && b.action == BossAction.COSMIC_GIANT_GROW
        val inCosmicShrinkFly = state.bossType == BossType.COSMIC_ENTITY &&
            b.action == BossAction.COSMIC_GIANT_SWORD_FINALE &&
            state.cosmic.giantSwordStage == CosmicGiantSwordStage.SHRINK_FLY
        val inCosmicGiant = state.bossType == BossType.COSMIC_ENTITY && !inCosmicStarfall && !inCosmicGiantGrow && !inCosmicShrinkFly &&
            (state.cosmic.giantScale > 1.25f ||
                b.action == BossAction.COSMIC_GIANT_STOMP ||
                b.action == BossAction.COSMIC_GIANT_HAND_SLAM ||
                b.action == BossAction.COSMIC_GIANT_BREATHER ||
                b.action == BossAction.COSMIC_GIANT_SWORD_FINALE)
        val hasTwinClone = state.twinClone?.active == true

        val isKunoichiSplit = state.bossType == BossType.WHITE_KUNOICHI && b.action == BossAction.PHASE_TRANSITION
        val splitT = if (isKunoichiSplit) (b.actionTimer / b.actionDuration.coerceAtLeast(0.01f)).coerceIn(0f, 1f) else 0f

        val midX = when {
            inCosmicStarfall -> (p.x * 0.25f).coerceIn(-360f, 360f)
            inCosmicGiant || inCosmicGiantGrow || inCosmicShrinkFly -> ((p.x * 0.55f + b.x * 0.45f)).coerceIn(-420f, 420f)
            inCosmicRift -> ((p.x * 0.55f + b.x * 0.45f)).coerceIn(-210f, 210f)
            inCloneStorm -> (p.x * 0.42f).coerceIn(-180f, 180f)
            inCloud -> ((p.x * 0.60f + b.x * 0.40f)).coerceIn(-210f, 210f)
            b.action == BossAction.ANGEL_VANISH_SLOWMO -> ((p.x * 0.35f + b.x * 0.65f)).coerceIn(-210f, 210f)
            isKunoichiSplit && splitT < 0.36f -> ((p.x * 0.35f + b.x * 0.65f)).coerceIn(-210f, 210f)
            hasTwinClone -> p.x.coerceIn(-190f, 190f)
            else -> ((p.x + b.x) * 0.5f).coerceIn(-210f, 210f)
        }
        val dist = abs(p.x - b.x)

        val giantGrowFrac = if (inCosmicGiantGrow) {
            ((state.cosmic.giantScale - 1f) / (COSMIC_GIANT_SCALE - 1f)).coerceIn(0f, 1f)
        } else {
            0f
        }
        val shrinkFlyFrac = if (inCosmicShrinkFly) {
            (state.cosmic.giantSwordStageTimer / COSMIC_GIANT_SWORD_SHRINK_FLY_SEC).coerceIn(0f, 1f)
        } else {
            0f
        }

        val targetZoom = when {
            inCosmicStarfall -> COSMIC_STARFALL_ZOOM // Ultra-far zoom-out (0.18x) framing hundreds of slow small falling stars!
            inCosmicShrinkFly -> COSMIC_GIANT_ZOOM + (COSMIC_STARFALL_ZOOM - COSMIC_GIANT_ZOOM) * shrinkFlyFrac
            inCosmicGiantGrow -> 0.94f + (COSMIC_GIANT_ZOOM - 0.94f) * giantGrowFrac // Smoothly zooms out in sync with gradual slow-mo growth!
            inCosmicGiant -> COSMIC_GIANT_ZOOM // Ultra-deep Phase 3 zoom-out (0.25x) framing gigantic Astralis!
            inCosmicRift -> COSMIC_RIFT_ZOOM // Zoomed-out Phase 5 (0.50x) so overhead ceiling portals at y=475 are always clearly visible!
            inCloneStorm -> 0.56f // Panoramic zoom-out framing the multiplying 100-body amphitheater!
            inCloud -> CLOUD_ARENA_ZOOM // Deep panoramic sky zoom-out (0.48x) framing wide 4-way aerial dodging & flights!
            inCloudAscent -> 0.56f
            inCloudFall -> 0.88f
            b.action == BossAction.ANGEL_VANISH_SLOWMO -> 1.15f
            p.action == PlayerAction.SLOWMO_COUNTER -> 1.30f
            b.action == BossAction.FRENZY_99 -> 1.12f
            b.action == BossAction.MIND_CONTROL_INTRO -> 1.08f
            b.action == BossAction.MIND_REPLAY_INTRO -> 1.06f
            b.action == BossAction.MIND_INTRO_THINK -> 1.02f
            b.action == BossAction.SKY_LEAP_SLAM && b.y > 60f -> 0.84f
            isKunoichiSplit && splitT < 0.36f -> 1.12f // Dramatic zoom-in on Yukina's Kuji-in hand-seal!
            isKunoichiSplit -> 0.84f // Smooth pull-back to frame both flanking bodies!
            b.action == BossAction.PHASE_TRANSITION -> 1.08f
            hasTwinClone -> 0.82f // Slightly wider frame so both Left & Right flanking clones are super readable!
            dist > 360f -> 0.86f
            dist < 200f -> 0.98f
            else -> 0.93f
        }
        val targetY = when {
            inCosmicStarfall -> 560f
            inCosmicShrinkFly -> 340f + (560f - 340f) * shrinkFlyFrac
            inCosmicGiantGrow -> 102f + (340f - 102f) * giantGrowFrac
            inCosmicGiant -> 340f
            inCosmicRift -> 155f
            inCloud -> (CLOUD_ARENA_CENTER_Y + (p.y - CLOUD_ARENA_CENTER_Y) * 0.45f).coerceIn(150f, 340f)
            inCloudAscent || inCloudFall -> (102f + p.y * 0.72f).coerceIn(102f, 290f)
            inCloneStorm -> 152f
            b.action == BossAction.ANGEL_VANISH_SLOWMO -> 126f
            b.action == BossAction.SKY_LEAP_SLAM && b.y > 80f -> 150f
            p.action == PlayerAction.SLOWMO_COUNTER -> 112f
            else -> 102f
        }

        val lerpRate = if (inCloneStorm || inCloud || inCosmicGiant || inCosmicGiantGrow || inCosmicStarfall || inCosmicRift) 4.2f else 6.5f
        val lerpFactor = (realDt * lerpRate).coerceIn(0f, 1f)
        val nextX = cam.x + (midX - cam.x) * lerpFactor
        val nextY = cam.y + (targetY - cam.y) * lerpFactor
        val nextZoom = cam.zoom + (targetZoom - cam.zoom) * lerpFactor

        val nextShake = max(0f, cam.shakeIntensity - realDt * 42f)
        val shakeX = if (nextShake > 0.2f) (rng.nextFloat() * 2f - 1f) * nextShake else 0f
        val shakeY = if (nextShake > 0.2f) (rng.nextFloat() * 2f - 1f) * nextShake * 0.7f else 0f

        state = state.copy(
            camera = CameraState(
                x = nextX,
                y = nextY,
                zoom = nextZoom,
                shakeIntensity = nextShake,
                shakeOffsetX = shakeX,
                shakeOffsetY = shakeY
            )
        )
    }

    private fun updateScreenFlashes(realDt: Float) {
        if (state.parryFlashAlpha <= 0f &&
            state.playerDamageVignette <= 0f &&
            state.leftZonePulse <= 0f &&
            state.rightZonePulse <= 0f
        ) return
        state = state.copy(
            parryFlashAlpha = max(0f, state.parryFlashAlpha - realDt * 3.4f),
            playerDamageVignette = max(0f, state.playerDamageVignette - realDt * 2.4f),
            leftZonePulse = max(0f, state.leftZonePulse - realDt * 4.5f),
            rightZonePulse = max(0f, state.rightZonePulse - realDt * 4.5f)
        )
    }

    /** Appends [added] to [existing] while capping to [maxSize] in a single exact-sized ArrayList allocation. */
    private fun <T> appendCapped(existing: List<T>, added: List<T>, maxSize: Int): List<T> {
        val total = existing.size + added.size
        if (total <= maxSize) {
            val out = ArrayList<T>(total)
            out.addAll(existing)
            out.addAll(added)
            return out
        }
        val drop = total - maxSize
        val out = ArrayList<T>(maxSize)
        if (drop < existing.size) {
            for (i in drop until existing.size) out.add(existing[i])
            out.addAll(added)
        } else {
            val startAdded = drop - existing.size
            for (i in startAdded until added.size) out.add(added[i])
        }
        return out
    }

    /** Appends one [item] to [existing] while capping to [maxSize] in a single exact-sized ArrayList allocation. */
    private fun <T> appendSingleCapped(existing: List<T>, item: T, maxSize: Int): List<T> {
        val start = if (existing.size >= maxSize) existing.size - maxSize + 1 else 0
        val out = ArrayList<T>((existing.size - start) + 1)
        for (i in start until existing.size) out.add(existing[i])
        out.add(item)
        return out
    }

    private fun spawnParrySparks(x: Float, y: Float, count: Int) {
        val list = ArrayList<Particle>(count)
        for (i in 0 until count) {
            val angle = rng.nextFloat() * (Math.PI * 2.0)
            val speed = 180f + rng.nextFloat() * 520f
            list.add(
                Particle(
                    x = x,
                    y = y,
                    vx = (cos(angle) * speed).toFloat(),
                    vy = (sin(angle) * speed).toFloat() + 90f,
                    size = 2.5f + rng.nextFloat() * 4.5f,
                    color = if (rng.nextFloat() < 0.55f) SunsetPaleGold else SunsetEmberOrange,
                    life = 0.26f + rng.nextFloat() * 0.30f,
                    maxLife = 0.56f,
                    gravity = 640f,
                    isSpark = true
                )
            )
        }
        state = state.copy(particles = appendCapped(state.particles, list, 160))
    }

    private fun spawnHitSparks(x: Float, y: Float, color: Color, count: Int) {
        val list = ArrayList<Particle>(count)
        for (i in 0 until count) {
            val angle = rng.nextFloat() * (Math.PI * 2.0)
            val speed = 130f + rng.nextFloat() * 360f
            list.add(
                Particle(
                    x = x,
                    y = y,
                    vx = (cos(angle) * speed).toFloat(),
                    vy = (sin(angle) * speed).toFloat() + 60f,
                    size = 2.5f + rng.nextFloat() * 4f,
                    color = color,
                    life = 0.22f + rng.nextFloat() * 0.28f,
                    maxLife = 0.5f,
                    gravity = 520f,
                    isSpark = true
                )
            )
        }
        state = state.copy(particles = appendCapped(state.particles, list, 160))
    }

    private fun spawnDustBurst(x: Float, y: Float, count: Int) {
        val list = ArrayList<Particle>(count)
        for (i in 0 until count) {
            list.add(
                Particle(
                    x = x + (rng.nextFloat() - 0.5f) * 32f,
                    y = y + rng.nextFloat() * 10f,
                    vx = (rng.nextFloat() - 0.5f) * 210f,
                    vy = 45f + rng.nextFloat() * 120f,
                    size = 5f + rng.nextFloat() * 9f,
                    color = SunsetPaleGold.copy(alpha = 0.55f),
                    life = 0.30f + rng.nextFloat() * 0.25f,
                    maxLife = 0.55f,
                    gravity = 160f,
                    isSpark = false
                )
            )
        }
        state = state.copy(particles = appendCapped(state.particles, list, 160))
    }

    /** Subtle light anime smoke puffs trailing softly from Yukina's feet while sprinting along the ground. */
    private fun spawnRunSmokePuff(x: Float, y: Float, trailDirX: Float) {
        val puff = Particle(
            x = x + (rng.nextFloat() - 0.5f) * 14f,
            y = y + rng.nextFloat() * 8f,
            vx = trailDirX * (55f + rng.nextFloat() * 75f),
            vy = 28f + rng.nextFloat() * 44f,
            size = 7f + rng.nextFloat() * 6f,
            color = Color(0xFFF0F3F8).copy(alpha = 0.42f),
            life = 0.28f + rng.nextFloat() * 0.16f,
            maxLife = 0.44f,
            gravity = -25f,
            isSpark = false,
            kind = ParticleKind.DUST
        )
        state = state.copy(particles = appendSingleCapped(state.particles, puff, 170))
    }

    private fun spawnCallout(text: String, x: Float, y: Float, color: Color, scale: Float = 1f) {
        val c = FloatingCallout(
            id = nextId++,
            text = text,
            x = x,
            y = y,
            color = color,
            life = 0.72f,
            maxLife = 0.72f,
            scale = scale
        )
        state = state.copy(callouts = appendSingleCapped(state.callouts, c, 6))
    }

    private fun spawnAmbientEmber(randomX: Boolean, isPhase2: Boolean): Particle {
        return Particle(
            x = if (randomX) (rng.nextFloat() * 2f - 1f) * 520f else -520f + rng.nextFloat() * 1040f,
            y = if (randomX) rng.nextFloat() * 340f else -10f,
            vx = (if (isPhase2) -90f else -36f) + (rng.nextFloat() - 0.5f) * 32f,
            vy = (if (isPhase2) 68f else 22f) + rng.nextFloat() * 38f,
            size = 1.8f + rng.nextFloat() * 3.0f,
            color = if (isPhase2) BossPhase2Flame else Color(0xFFFFFCE6),
            life = 2.6f + rng.nextFloat() * 3.4f,
            maxLife = 6f,
            gravity = 0f,
            isSpark = true
        )
    }

    private fun updateAmbientWorld(dt: Float) {
        val isPhase2 = state.boss.phase >= 2
        val src = state.ambientEmbers
        val worldT = state.worldTime
        val embers = ArrayList<Particle>(src.size)
        for (i in 0 until src.size) {
            val e = src[i]
            val nx = e.x + e.vx * dt
            val ny = e.y + e.vy * dt + sin(worldT * 2f + e.x * 0.02f) * 14f * dt
            val nLife = e.life - dt
            if (nLife <= 0f || ny > 380f || nx < -580f) {
                embers.add(spawnAmbientEmber(randomX = false, isPhase2 = isPhase2))
            } else {
                embers.add(e.copy(x = nx, y = ny, life = nLife))
            }
        }
        state = state.copy(
            worldTime = worldT + dt,
            ambientEmbers = embers
        )
    }

    private fun spawnParryMetallicFlash(x: Float, y: Float, scale: Float = 1f) {
        val flash = ParryMetallicFlash(
            x = x,
            y = y,
            life = 0.20f,
            maxLife = 0.20f,
            scale = scale,
            angleDeg = -28f + rng.nextFloat() * 56f
        )
        state = state.copy(parryFlashes = appendSingleCapped(state.parryFlashes, flash, 8))
    }

    private fun spawnBloodBurst(x: Float, y: Float, dirX: Float, count: Int, heavy: Boolean) {
        val sprayDir = if (dirX == 0f) 1f else sign(dirX)
        val droplets = List(count) { idx ->
            val isMist = idx % 5 == 0
            if (isMist) {
                val angle = (rng.nextFloat() - 0.5f) * 1.4f
                val speed = 60f + rng.nextFloat() * 140f
                Particle(
                    x = x + (rng.nextFloat() - 0.5f) * 16f,
                    y = y + (rng.nextFloat() - 0.5f) * 20f,
                    vx = sprayDir * cos(angle) * speed,
                    vy = sin(angle) * speed + 45f,
                    size = (if (heavy) 11f else 8f) + rng.nextFloat() * 8f,
                    color = Color(0xFF7A0715),
                    life = 0.26f + rng.nextFloat() * 0.20f,
                    maxLife = 0.46f,
                    gravity = 160f,
                    isSpark = false,
                    kind = ParticleKind.BLOOD_MIST
                )
            } else {
                // Directional arterial spray arc flying outward from the cut
                val spreadAngle = (rng.nextFloat() - 0.35f) * 1.55f
                val speed = (if (heavy) 210f else 150f) + rng.nextFloat() * (if (heavy) 380f else 280f)
                val tone = when (idx % 3) {
                    0 -> Color(0xFFCC0D22)
                    1 -> Color(0xFF960616)
                    else -> Color(0xFF66030E)
                }
                Particle(
                    x = x + (rng.nextFloat() - 0.5f) * 12f,
                    y = y + (rng.nextFloat() - 0.5f) * 22f,
                    vx = sprayDir * cos(spreadAngle) * speed + (rng.nextFloat() - 0.5f) * 90f,
                    vy = sin(spreadAngle) * speed + 135f + rng.nextFloat() * 110f,
                    size = (if (heavy) 3.4f else 2.6f) + rng.nextFloat() * 3.8f,
                    color = tone,
                    life = 0.38f + rng.nextFloat() * 0.42f,
                    maxLife = 0.80f,
                    gravity = 820f,
                    isSpark = false,
                    kind = ParticleKind.BLOOD_DROP
                )
            }
        }
        val stainCount = if (heavy) 2 else 1
        val newStains = List(stainCount) {
            BloodStain(
                x = (x + sprayDir * (14f + rng.nextFloat() * 56f)).coerceIn(-ARENA_HALF_WIDTH, ARENA_HALF_WIDTH),
                radiusX = (if (heavy) 16f else 10f) + rng.nextFloat() * 16f,
                life = 11f,
                maxLife = 11f
            )
        }
        state = state.copy(
            particles = appendCapped(state.particles, droplets, 200),
            bloodStains = appendCapped(state.bloodStains, newStains, 28)
        )
    }

    private fun updateParryFlashes(realDt: Float) {
        val src = state.parryFlashes
        if (src.isEmpty()) return
        val next = ArrayList<ParryMetallicFlash>(src.size)
        for (i in 0 until src.size) {
            val f = src[i]
            val l = f.life - realDt
            if (l > 0f) next.add(f.copy(life = l))
        }
        state = state.copy(parryFlashes = next)
    }

    private fun updateBloodStains(dt: Float) {
        val src = state.bloodStains
        if (src.isEmpty()) return
        val next = ArrayList<BloodStain>(src.size)
        for (i in 0 until src.size) {
            val s = src[i]
            val l = s.life - dt
            if (l > 0f) next.add(s.copy(life = l))
        }
        state = state.copy(bloodStains = next)
    }

    private fun updateParticles(dt: Float) {
        val src = state.particles
        if (src.isEmpty()) return
        var landedStains: ArrayList<BloodStain>? = null
        val next = ArrayList<Particle>(src.size)
        for (i in 0 until src.size) {
            val pt = src[i]
            val life = pt.life - dt
            if (life <= 0f) continue
            val nextX = pt.x + pt.vx * dt
            val rawY = pt.y + pt.vy * dt
            if (pt.kind == ParticleKind.BLOOD_DROP && rawY <= 0f && pt.y > 0f) {
                if (rng.nextFloat() < 0.35f) {
                    val stains = landedStains ?: ArrayList<BloodStain>(4).also { landedStains = it }
                    stains.add(
                        BloodStain(
                            x = nextX.coerceIn(-ARENA_HALF_WIDTH, ARENA_HALF_WIDTH),
                            radiusX = 6f + pt.size * 2.2f,
                            life = 10f,
                            maxLife = 10f
                        )
                    )
                }
            } else {
                next.add(
                    pt.copy(
                        x = nextX,
                        y = max(0f, rawY),
                        vy = pt.vy - pt.gravity * dt,
                        life = life
                    )
                )
            }
        }
        val stains = landedStains
        state = state.copy(
            particles = next,
            bloodStains = if (stains != null) appendCapped(state.bloodStains, stains, 28) else state.bloodStains
        )
    }

    private fun tickTrailList(src: List<SlashTrailPoint>, dt: Float): List<SlashTrailPoint> {
        if (src.isEmpty()) return src
        val next = ArrayList<SlashTrailPoint>(src.size)
        for (i in 0 until src.size) {
            val pt = src[i]
            val l = pt.life - dt
            if (l > 0f) next.add(pt.copy(life = l))
        }
        return next
    }

    private fun updateTrails(dt: Float) {
        if (state.playerTrail.isEmpty() && state.bossTrail.isEmpty() && state.twinCloneTrail.isEmpty()) return
        state = state.copy(
            playerTrail = tickTrailList(state.playerTrail, dt),
            bossTrail = tickTrailList(state.bossTrail, dt),
            twinCloneTrail = tickTrailList(state.twinCloneTrail, dt)
        )
    }

    private fun updateCallouts(realDt: Float) {
        val src = state.callouts
        if (src.isEmpty()) return
        val next = ArrayList<FloatingCallout>(src.size)
        for (i in 0 until src.size) {
            val c = src[i]
            val l = c.life - realDt
            if (l > 0f) next.add(c.copy(y = c.y + 42f * realDt, life = l))
        }
        state = state.copy(callouts = next)
    }

    private fun updateCloths(dt: Float) {
        val p = state.player
        val b = state.boss
        val windX = when {
            b.action == BossAction.FRENZY_99 || b.action == BossAction.CLONE_STORM_100 -> -135f
            b.phase >= 2 -> -92f
            else -> -48f
        }

        val heroAnchorY = p.y + if (p.action == PlayerAction.CROUCH) 72f else 136f
        val nextScarf = simulateRibbon(
            nodes = p.scarf,
            anchorX = p.x - p.facing * 7f,
            anchorY = heroAnchorY,
            segLen = 11.5f,
            windX = windX - p.vx * 0.25f,
            dt = dt,
            wavePhase = state.worldTime * 9.5f
        )

        val sashAnchorY = p.y + if (p.action == PlayerAction.CROUCH) 44f else 84f
        val nextSash = simulateRibbon(
            nodes = p.sash,
            anchorX = p.x - p.facing * 5f,
            anchorY = sashAnchorY,
            segLen = 9.5f,
            windX = windX * 0.85f - p.vx * 0.2f,
            dt = dt,
            wavePhase = state.worldTime * 8.2f + 1.1f
        )

        // Boss 2's flowing ribbon anchors at her narrow waist (crimson obi sash); Boss 1's anchors at shoulders (cloak)
        val isKunoichi = state.bossType == BossType.WHITE_KUNOICHI
        val bossAnchorY = b.y + if (isKunoichi) 92f else 158f
        val nextCloak = simulateRibbon(
            nodes = b.cloak,
            anchorX = b.x - b.facing * (if (isKunoichi) 9f else 12f),
            anchorY = bossAnchorY,
            segLen = if (isKunoichi) 13.0f else 14.5f,
            windX = windX * 1.15f,
            dt = dt,
            wavePhase = state.worldTime * 7.8f + 1.4f
        )

        val nextClone = state.twinClone?.let { c ->
            if (!c.active) c
            else {
                val cSash = simulateRibbon(
                    nodes = c.sash,
                    anchorX = c.x - c.facing * 9f,
                    anchorY = c.y + 92f,
                    segLen = 12.0f,
                    windX = windX * 1.1f,
                    dt = dt,
                    wavePhase = state.worldTime * 8.4f + 2.3f
                )
                c.copy(sash = cSash)
            }
        }

        state = state.copy(
            player = p.copy(scarf = nextScarf, sash = nextSash),
            boss = b.copy(cloak = nextCloak),
            twinClone = nextClone
        )
    }

    private fun simulateRibbon(
        nodes: List<ScarfNode>,
        anchorX: Float,
        anchorY: Float,
        segLen: Float,
        windX: Float,
        dt: Float,
        wavePhase: Float
    ): List<ScarfNode> {
        if (nodes.isEmpty()) return nodes
        val result = ArrayList<ScarfNode>(nodes.size)
        result.add(ScarfNode(anchorX, anchorY))
        for (i in 1 until nodes.size) {
            val prev = result[i - 1]
            val cur = nodes[i]
            val flutterY = sin(wavePhase - i * 0.7f) * 32f * dt
            val tx = cur.x + windX * dt
            val ty = cur.y + flutterY - 18f * dt
            val dx = tx - prev.x
            val dy = ty - prev.y
            val dist = kotlin.math.sqrt(dx * dx + dy * dy).coerceAtLeast(0.001f)
            val nx = prev.x + (dx / dist) * segLen
            val ny = max(4f, prev.y + (dy / dist) * segLen)
            result.add(ScarfNode(nx, ny))
        }
        return result
    }
}
