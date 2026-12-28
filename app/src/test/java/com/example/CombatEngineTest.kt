package com.example

import com.example.game.boss.CrimsonRoninBoss
import com.example.game.boss.WhiteShadowKunoichiBoss
import com.example.game.engine.CombatEngine
import com.example.game.model.AttackCategory
import com.example.game.model.AttackSpeedPreset
import com.example.game.model.BossAction
import com.example.game.model.BossType
import com.example.game.model.CombatSoundEvent
import com.example.game.model.FlyingKickPhase
import com.example.game.model.FlyingKickType
import com.example.game.model.HitSubPhase
import com.example.game.model.PlayerAction
import com.example.game.model.ScreenMode
import com.example.game.model.SwordSwingStyle
import com.example.game.render.KunoichiRenderer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class CombatEngineTest {

    private fun advance(engine: CombatEngine, seconds: Float, step: Float = 1f / 60f) {
        var remaining = seconds
        while (remaining > 0f) {
            val dt = remaining.coerceAtMost(step)
            engine.tick(dt)
            remaining -= dt
        }
    }

    @Test
    fun `early and late parry within -150 +120ms succeed and full 2-hit combo triggers slow-mo counter`() {
        assertEquals(0.120f, CombatEngine.PARRY_LATE_GRACE_SEC, 0.001f)
        assertTrue(CombatEngine.PARRY_EARLY_WINDOW_SEC >= 0.150f)

        val emittedSounds = mutableListOf<CombatSoundEvent>()
        val engine = CombatEngine(onSoundEvent = { emittedSounds.add(it) })
        assertEquals(AttackSpeedPreset.FLUID, engine.getSnapshot().attackSpeedPreset)
        engine.startNewBattle()

        // Step until Boss initiates opening 2-hit Twin Cross sword combo
        var guard = 0
        while (engine.getSnapshot().boss.action != BossAction.SWORD_COMBO && guard < 300) {
            engine.tick(1f / 60f)
            guard++
        }
        assertEquals(BossAction.SWORD_COMBO, engine.getSnapshot().boss.action)
        val initialBossHp = engine.getSnapshot().boss.hp

        // Wait until hit 1 reaches impact grace buffer (+120ms late tolerance)
        guard = 0
        while (engine.getSnapshot().pendingImpact == null && guard < 180) {
            engine.tick(1f / 60f)
            guard++
        }
        assertTrue("Hit 1 should enter +120ms late grace buffer", engine.getSnapshot().pendingImpact != null)

        // Press parry 105ms LATE (+105ms, well within +120ms tolerance!)
        advance(engine, 0.105f)
        engine.onParryInput()
        assertEquals(100, engine.getSnapshot().player.hp)
        assertEquals(1, engine.getSnapshot().stats.perfectParries)
        assertEquals(1, engine.getSnapshot().boss.comboParriedCount)
        assertTrue(
            "Successful parry must NOT spawn floating BLOK text callout",
            engine.getSnapshot().callouts.none { it.text.contains("BLOK", ignoreCase = true) }
        )
        assertTrue(
            "Successful parry must spawn ultra-fast metallic sword light flash",
            engine.getSnapshot().parryFlashes.isNotEmpty()
        )
        assertTrue(
            "Pre-attack swing sounds must be completely removed; only steel clangs should play",
            emittedSounds.none { it == CombatSoundEvent.BossSwing || it == CombatSoundEvent.PlayerSwing } &&
                emittedSounds.any { it is CombatSoundEvent.ParryClang }
        )
        assertTrue(
            "Successful parry must whip Boss blade backward immediately",
            engine.getSnapshot().boss.parryRecoilTimer > 0f
        )

        // Advance until hit 2 enters ACTIVE swing
        guard = 0
        while ((engine.getSnapshot().boss.currentHitIndex < 1 ||
                engine.getSnapshot().boss.hitSubPhase != HitSubPhase.ACTIVE) && guard < 180
        ) {
            engine.tick(1f / 60f)
            guard++
        }
        assertEquals(1, engine.getSnapshot().boss.currentHitIndex)
        assertEquals(HitSubPhase.ACTIVE, engine.getSnapshot().boss.hitSubPhase)

        // Wait until ~105ms BEFORE hit 2's impact point in the Keskin İvme swing
        val hit2 = engine.getSnapshot().boss.activePattern!!.hits[1]
        val preset = engine.getSnapshot().attackSpeedPreset
        val impactTime = preset.swingDuration(hit2, 1) * preset.impactProgress
        guard = 0
        while (engine.getSnapshot().boss.hitSubTimer < (impactTime - 0.105f).coerceAtLeast(0f) && guard < 180) {
            engine.tick(1f / 60f)
            guard++
        }
        engine.onParryInput() // Early (+105ms, within +125ms window!) parry press!

        // Advance across hit 2 impact -> must play stylish 0-damage SLOWMO_COUNTER then 2.0s STAGGER!
        advance(engine, 0.16f)
        val counterSnap = engine.getSnapshot()
        assertEquals(PlayerAction.SLOWMO_COUNTER, counterSnap.player.action)
        assertEquals(1, counterSnap.stats.slowMoCounters)
        assertEquals(100, counterSnap.player.hp)
        assertEquals("Slow-mo counter must NOT deal damage at trigger", initialBossHp, counterSnap.boss.hp)

        // Complete the full slow-mo counter animation -> STILL 0 damage, Boss now STAGGERED for 1.25s!
        advance(engine, CombatEngine.SLOWMO_COUNTER_DURATION_SEC + 0.12f)
        val staggeredSnap = engine.getSnapshot()
        assertEquals(PlayerAction.IDLE, staggeredSnap.player.action)
        assertEquals(BossAction.STAGGERED, staggeredSnap.boss.action)
        assertEquals(1.25f, CombatEngine.BOSS_FULL_PARRY_STAGGER_SEC, 0.001f)
        assertEquals(CombatEngine.BOSS_FULL_PARRY_STAGGER_SEC, staggeredSnap.boss.actionDuration, 0.001f)
        assertEquals("Slow-mo counter must deal ZERO automatic damage to Boss", initialBossHp, staggeredSnap.boss.hp)
        assertEquals(100, staggeredSnap.player.hp)

        // Boss stays staggered for 1.25 seconds while player lands fast 2.50x punish slashes!
        advance(engine, 0.08f)
        engine.onAttackInput()
        advance(engine, 0.40f)
        assertTrue(
            "Player should damage staggered Boss during the 1.25s stun window",
            engine.getSnapshot().boss.hp < initialBossHp
        )
        assertEquals(100, engine.getSnapshot().player.hp)
    }

    @Test
    fun `successful parry restores 5 HP when player is injured`() {
        val engine = CombatEngine()
        engine.startNewBattle()

        // Let hit 1 land unblocked so player takes damage
        var guard = 0
        while (engine.getSnapshot().player.hp == 100 && guard < 360) {
            engine.tick(1f / 60f)
            guard++
        }
        val hpAfterHit = engine.getSnapshot().player.hp
        assertEquals("Normal Boss 1 sword hit must deal exactly 10 damage", 90, hpAfterHit)

        // Wait for the next sword hit's pendingImpact buffer and parry it
        guard = 0
        while (engine.getSnapshot().pendingImpact == null && guard < 360) {
            engine.tick(1f / 60f)
            guard++
        }
        assertTrue("Next boss hit should produce a parryable pendingImpact", engine.getSnapshot().pendingImpact != null)

        val hpBeforeParry = engine.getSnapshot().player.hp
        engine.onParryInput()
        val expectedHp = (hpBeforeParry + CombatEngine.PARRY_HEAL_HP).coerceAtMost(100)
        assertEquals("Parry must restore +5 HP", expectedHp, engine.getSnapshot().player.hp)
        assertTrue("Heal flash should activate on parry heal", engine.getSnapshot().player.healFlashTimer > 0f)
    }

    @Test
    fun `pressing parry too early triggers whiff and punishes player`() {
        val engine = CombatEngine()
        engine.startNewBattle()

        engine.onParryInput()
        assertEquals(PlayerAction.PARRY_STANCE, engine.getSnapshot().player.action)

        // At 130ms the player must still be inside the +150ms early parry window
        advance(engine, 0.130f)
        assertEquals(PlayerAction.PARRY_STANCE, engine.getSnapshot().player.action)

        // Advancing past 155ms (total 180ms) with no incoming strike -> must transition to PARRY_WHIFF
        advance(engine, 0.050f)
        assertEquals(PlayerAction.PARRY_WHIFF, engine.getSnapshot().player.action)
    }

    @Test
    fun `fast jump clears shockwave and lands solidly on floor without falling through`() {
        val engine = CombatEngine()
        engine.startNewBattle()

        engine.onJumpSwipe()
        assertEquals(PlayerAction.JUMP, engine.getSnapshot().player.action)

        var maxY = 0f
        var minY = 0f
        var airTime = 0f
        repeat(120) {
            engine.tick(1f / 60f)
            val y = engine.getSnapshot().player.y
            if (y > maxY) maxY = y
            if (y < minY) minY = y
            if (y > 0f) airTime += 1f / 60f
        }
        assertTrue("Jump peak height ($maxY) should comfortably clear 76u shockwave", maxY > 205f)
        assertTrue("Jump should be snappy (~0.60-0.85s airtime), was $airTime", airTime in 0.55f..0.88f)
        assertEquals("Player must NEVER sink below floor (minY=$minY)", 0f, minY, 0.001f)
        assertEquals("Player must rest solidly on ground y=0", 0f, engine.getSnapshot().player.y, 0.001f)
        assertEquals(PlayerAction.IDLE, engine.getSnapshot().player.action)
    }

    @Test
    fun `magnetic attack spacing prevents overlap and positions duelists cleanly`() {
        val engine = CombatEngine()
        engine.startNewBattle()

        // Attack repeatedly while stepping; characters must maintain clear separation
        repeat(4) {
            engine.onAttackInput()
            advance(engine, 0.22f)
            val snap = engine.getSnapshot()
            val dist = abs(snap.boss.x - snap.player.x)
            assertTrue(
                "Duelists must never clip inside each other (dist=$dist < ${CombatEngine.MIN_CHAR_SEPARATION - 1f})",
                dist >= CombatEngine.MIN_CHAR_SEPARATION - 1f
            )
        }
    }

    @Test
    fun `all four attack speed presets use Keskin Ivme curve and strictly accelerate`() {
        val sampleHit = CrimsonRoninBoss.patterns.first().hits.first()
        var prevTotal = Float.MAX_VALUE
        for (preset in AttackSpeedPreset.entries) {
            val windup = preset.windupDuration(sampleHit, phase = 1)
            val swing = preset.swingDuration(sampleHit, phase = 1)
            assertTrue(
                "${preset.label}: windup ($windup) should be shorter than swing ($swing)",
                windup < swing
            )
            assertEquals("Keskin İvme cubic curve at 0.5 must be 0.125", 0.125f, preset.applyCurve(0.5f), 0.0001f)
            val total = windup + swing
            assertTrue(
                "${preset.label}: total strike time ($total) must be strictly faster than previous ($prevTotal)",
                total < prevTotal
            )
            prevTotal = total
        }
    }

    @Test
    fun `frenzy 99 accelerates through 35 to 40 in timed-block range and reaches finger-spam tempo around hit 50`() {
        val startDur = CombatEngine.frenzyStrikeDuration(0)
        val midRampDur = CombatEngine.frenzyStrikeDuration(20)
        val hit38Dur = CombatEngine.frenzyStrikeDuration(38)
        val hit51Dur = CombatEngine.frenzyStrikeDuration(51)
        val endDur = CombatEngine.frenzyStrikeDuration(98)

        assertTrue("Frenzy start ($startDur) should begin slow & readable (>= 0.44s)", startDur >= 0.44f)
        assertTrue("Frenzy hit 20 ($midRampDur) must be faster than start ($startDur)", midRampDur < startDur)
        assertTrue(
            "Frenzy at hit 38 ($hit38Dur) must still be accelerating in deliberate timed-block range (> 0.155s)",
            hit38Dur in 0.160f..0.220f
        )
        assertTrue(
            "Frenzy must reach finger-spam tempo around hit 50-51 (was $hit51Dur, expected <= 0.120s)",
            hit51Dur <= 0.120f
        )
        assertTrue("Frenzy end ($endDur) must stay at extreme spam tempo (<= 0.105s)", endDur <= 0.105f)
        assertTrue("Frenzy end ($endDur) must be at least as fast as hit 51 ($hit51Dur)", endDur <= hit51Dur)
    }

    @Test
    fun `boss sword combos favor varied overhead swings with occasional thrust and rare underhand`() {
        val allHits = CrimsonRoninBoss.patterns.flatMap { it.hits }
        val overheadStyles = setOf(
            SwordSwingStyle.OVERHEAD_CHOP,
            SwordSwingStyle.DIAGONAL_DOWN,
            SwordSwingStyle.HIGH_ARC_CLEAVE,
            SwordSwingStyle.HEAVY_FINISHER
        )
        val overheadCount = allHits.count { it.style in overheadStyles }
        val thrustCount = allHits.count { it.style == SwordSwingStyle.QUICK_THRUST }
        val underhandCount = allHits.count { it.style == SwordSwingStyle.REVERSE_UP }

        assertTrue(
            "Majority of sword strikes should come from overhead variations ($overheadCount / ${allHits.size})",
            overheadCount.toFloat() / allHits.size >= 0.68f
        )
        assertTrue("Boss should include occasional parryable thrusts ($thrustCount)", thrustCount >= 2)
        assertTrue("Underhand/low swings should be rare ($underhandCount)", underhandCount in 1..2)
    }

    @Test
    fun `boss 1 has 3 phases and low HP triggers terrifying 99-hit frenzy climax followed by 10s stagger`() {
        assertEquals(3, CrimsonRoninBoss.totalPhases)
        assertEquals(0.18f, CrimsonRoninBoss.phase3HpThresholdRatio!!, 0.001f)

        val engine = CombatEngine()
        engine.selectAttackSpeedPreset(AttackSpeedPreset.VERY_FAST)
        engine.startNewBattle()

        var frenzyObserved = false
        var postFrenzy10sStaggerObserved = false
        for (frame in 0 until 12000) {
            val snap = engine.getSnapshot()
            if (snap.boss.action == BossAction.FRENZY_99) {
                frenzyObserved = true
                assertEquals(99, snap.boss.frenzyTotalHits)
                assertEquals(3, snap.boss.phase)
            }
            if (frenzyObserved &&
                snap.boss.action == BossAction.STAGGERED &&
                snap.boss.actionDuration >= CombatEngine.BOSS_ULTIMATE_STAGGER_SEC - 0.05f
            ) {
                postFrenzy10sStaggerObserved = true
                assertEquals(CombatEngine.BOSS_ULTIMATE_STAGGER_SEC, snap.boss.actionDuration, 0.01f)
                break
            }
            // Play defensively + spam parries during frenzy + punish staggered Boss with fast 2.50x slashes
            when {
                snap.pendingImpacts.isNotEmpty() -> engine.onParryInput()
                snap.boss.action == BossAction.UNBLOCKABLE_THRUST && snap.boss.dangerWarningAlpha > 0.2f ->
                    engine.onDodgeSwipe(-1f)
                snap.beam.charging || snap.beam.active -> if (snap.player.action != PlayerAction.CROUCH) engine.onCrouchSwipe(hold = true)
                snap.player.crouchHeld -> engine.onCrouchRelease()
                snap.shockwaves.isNotEmpty() && snap.player.y == 0f -> engine.onJumpSwipe()
                snap.player.action == PlayerAction.IDLE && snap.boss.action == BossAction.STAGGERED ->
                    engine.onAttackInput()
                snap.player.action == PlayerAction.IDLE && snap.boss.action == BossAction.IDLE ->
                    engine.onAttackInput()
            }
            engine.tick(1f / 60f)
        }
        assertTrue("Boss 1 should trigger 99-hit FRENZY_99 Phase 3 climax at truly low HP", frenzyObserved)
        assertTrue("Boss 1 must stagger for 10 seconds after completing the 99-hit Frenzy", postFrenzy10sStaggerObserved)
    }

    @Test
    fun `hero attacks run at 2_50x speed and block immediately cancels pre-contact attack without dealing damage`() {
        val engine = CombatEngine()
        engine.startNewBattle()

        val initialBossHp = engine.getSnapshot().boss.hp
        assertEquals(2.50f, CombatEngine.HERO_ATTACK_SPEED, 0.001f)

        engine.onAttackInput()
        val attackSnap = engine.getSnapshot()
        assertEquals(PlayerAction.ATTACK_1, attackSnap.player.action)
        // Snappy 2.50x ATTACK_1 (0.66f / 2.50f = 0.264f)
        val expectedDuration = CombatEngine.heroAttackBaseDuration(PlayerAction.ATTACK_1) / CombatEngine.HERO_ATTACK_SPEED
        assertEquals(expectedDuration, attackSnap.player.actionDuration, 0.002f)
        assertTrue("2.50x attack must be half the duration of 1.25x (~0.264s)", attackSnap.player.actionDuration < 0.30f)

        // Advance mid-swing BEFORE contact (0.10s < 0.80 * 0.264s = 0.211s), then press Block
        advance(engine, 0.10f)
        engine.onParryInput()
        val afterBlock = engine.getSnapshot()
        assertEquals("Block must immediately cancel hero attack", PlayerAction.PARRY_STANCE, afterBlock.player.action)
        assertEquals("Cancelled pre-contact attack must not deal damage", initialBossHp, afterBlock.boss.hp)

        // Advance past when the attack would have connected — boss still must not take damage
        advance(engine, 0.35f)
        assertEquals("Boss must remain undamaged after cancelled attack", initialBossHp, engine.getSnapshot().boss.hp)
    }

    @Test
    fun `attack input cannot cancel active block stance`() {
        val engine = CombatEngine()
        engine.startNewBattle()

        engine.onParryInput()
        assertEquals(PlayerAction.PARRY_STANCE, engine.getSnapshot().player.action)

        // Repeatedly tap attack while parry stance is active
        engine.onAttackInput()
        advance(engine, 0.03f)
        engine.onAttackInput()
        assertEquals(
            "Attack input must never cancel an active PARRY_STANCE",
            PlayerAction.PARRY_STANCE,
            engine.getSnapshot().player.action
        )
    }

    @Test
    fun `frenzy 99 impact progress, boss damages, and special attack weights match spec`() {
        val preset = AttackSpeedPreset.FLUID
        val swingNormAtImpact = CombatEngine.frenzySwingNorm(CombatEngine.FRENZY_IMPACT_NORM)
        assertEquals(
            "Frenzy forward swing fraction at impact must match normal strike impactProgress (0.82)",
            preset.impactProgress,
            swingNormAtImpact,
            0.002f
        )
        assertEquals(
            "Backswing phase must stay at 0 forward progress",
            0f,
            CombatEngine.frenzySwingNorm(CombatEngine.FRENZY_BACKSWING_FRAC),
            0.0001f
        )
        assertTrue(
            "All Boss 1 normal sword attacks must deal exactly 10 damage",
            CrimsonRoninBoss.patterns.flatMap { it.hits }.all { it.damage == 10 }
        )
        assertTrue(
            "Unblockable overhead execution Phase 1 windup should be brisk yet readable (0.70s..0.82s)",
            CombatEngine.unblockableWindupSec(1) in 0.70f..0.82f
        )
        assertTrue(
            "Unblockable overhead execution should be active secondary to sword attacks across bosses",
            CrimsonRoninBoss.patterns.first { it.id == CrimsonRoninBoss.ID_UNBLOCKABLE_THRUST }.weightPhase1 in 1.8f..3.2f &&
                WhiteShadowKunoichiBoss.patterns.first { it.id == WhiteShadowKunoichiBoss.ID_KUNOICHI_UNBLOCKABLE }.weightPhase1 in 3.0f..4.6f
        )
        assertTrue(
            "Sky Leap Slam and Arcane Beam should remain active secondary to sword combos",
            CrimsonRoninBoss.patterns.first { it.id == CrimsonRoninBoss.ID_SKY_LEAP_SLAM }.weightPhase1 in 1.5f..2.8f &&
                CrimsonRoninBoss.patterns.first { it.id == CrimsonRoninBoss.ID_ARCANE_BEAM }.weightPhase1 in 1.5f..2.8f
        )
    }

    @Test
    fun `boss 2 kunoichi matches hero 1_0 scale, runs at 1_00x speed, uses overhead-only phase 2, dense 5-6 overhead waves with wait, and 10s stagger`() {
        // Verify Yukina's body scale matches Hero (1.0f) & ninjato length is cleanly proportioned!
        assertEquals(1.0f, KunoichiRenderer.YUKINA_SCALE, 0.001f)
        assertEquals(1.00f, CombatEngine.YUKINA_ATTACK_SPEED, 0.001f)
        assertTrue(
            "Yukina's ninjato sword length must be proportional to her 1.0x body (<= 94f, was ${KunoichiRenderer.YUKINA_SWORD_LEN})",
            KunoichiRenderer.YUKINA_SWORD_LEN in 76f..94f
        )

        // Verify ALL Yukina normal sword hits deal exactly 10 damage
        assertTrue(
            "All Boss 2 Yukina normal sword attacks must deal exactly 10 damage",
            WhiteShadowKunoichiBoss.patterns.flatMap { it.hits }.all { it.damage == 10 }
        )

        // Verify Phase 2 Yukina patterns strictly use overhead downward strikes only!
        val overheadStyles = setOf(SwordSwingStyle.OVERHEAD_CHOP, SwordSwingStyle.HIGH_ARC_CLEAVE)
        val phase2Patterns = WhiteShadowKunoichiBoss.patterns.filter { it.weightPhase2 > 0f }
        assertTrue("Yukina must have Phase 2 patterns", phase2Patterns.isNotEmpty())
        assertTrue(
            "Every Phase 2 Yukina pattern must be strictly overhead strikes",
            phase2Patterns.all { pat -> pat.hits.isNotEmpty() && pat.hits.all { it.style in overheadStyles } }
        )
        assertTrue(
            "Yukina Phase 2 should include lively 2, 3, and 4-hit overhead combos",
            phase2Patterns.any { it.hits.size >= 4 } && phase2Patterns.any { it.hits.size == 3 }
        )
        // Verify sword attacks remain primary (~58-60%) while specials remain clearly active (~40-42%)!
        val karanP1Sword = CrimsonRoninBoss.patterns.filter { it.category == AttackCategory.PARRYABLE_SWORD }.sumOf { it.weightPhase1.toDouble() }
        val karanP1Special = CrimsonRoninBoss.patterns.filter { it.category != AttackCategory.PARRYABLE_SWORD }.sumOf { it.weightPhase1.toDouble() }
        val karanP1Ratio = karanP1Sword / (karanP1Sword + karanP1Special)
        assertTrue("Boss 1 Phase 1 sword attacks must be primary yet balanced (55%-65%, was $karanP1Ratio)", karanP1Ratio in 0.55..0.65)
        val karanP2Sword = CrimsonRoninBoss.patterns.filter { it.category == AttackCategory.PARRYABLE_SWORD }.sumOf { it.weightPhase2.toDouble() }
        val karanP2Special = CrimsonRoninBoss.patterns.filter { it.category != AttackCategory.PARRYABLE_SWORD }.sumOf { it.weightPhase2.toDouble() }
        val karanP2Ratio = karanP2Sword / (karanP2Sword + karanP2Special)
        assertTrue("Boss 1 Phase 2 sword attacks must be primary yet balanced (55%-65%, was $karanP2Ratio)", karanP2Ratio in 0.55..0.65)
        val yukinaP1Sword = WhiteShadowKunoichiBoss.patterns.filter { it.category == AttackCategory.PARRYABLE_SWORD }.sumOf { it.weightPhase1.toDouble() }
        val yukinaP1Special = WhiteShadowKunoichiBoss.patterns.filter { it.category != AttackCategory.PARRYABLE_SWORD }.sumOf { it.weightPhase1.toDouble() }
        val yukinaP1Ratio = yukinaP1Sword / (yukinaP1Sword + yukinaP1Special)
        assertTrue("Boss 2 Phase 1 sword attacks must be primary yet balanced (55%-65%, was $yukinaP1Ratio)", yukinaP1Ratio in 0.55..0.65)
        assertTrue(
            "Yukina Phase 2 shadow-split transition should be extended and dramatic (>= 2.0s)",
            CombatEngine.KUNOICHI_PHASE2_SPLIT_SEC >= 2.0f
        )

        // Verify Yukina Phase 3 triggers only at truly low HP (<= 20%, NOT equal 33% third!)
        assertTrue(
            "Yukina Phase 3 must trigger at truly low HP (<= 0.20), was ${WhiteShadowKunoichiBoss.phase3HpThresholdRatio}",
            WhiteShadowKunoichiBoss.phase3HpThresholdRatio <= 0.20f
        )

        // Verify 100-slot storm formation has 60 overhead dive-kicks (5-6 per wave) + 40 side sprints + 0 crouch attacks!
        assertEquals(100, CombatEngine.CLONE_STORM_SLOTS.size)
        assertEquals(100, CombatEngine.CLONE_STORM_LAUNCH_ORDER.toSet().size)
        assertEquals(100, CombatEngine.CLONE_STORM_APPEAR_ORDER.toSet().size)
        assertEquals(60, CombatEngine.CLONE_STORM_SLOTS.count { it.kickType == FlyingKickType.OVERHEAD_DIVE })
        assertEquals(40, CombatEngine.CLONE_STORM_SLOTS.count { it.kickType == FlyingKickType.SIDE_LOW_SWEEP })
        assertEquals(0, CombatEngine.CLONE_STORM_SLOTS.count { it.kickType == FlyingKickType.SIDE_HIGH_KICK })

        val engine = CombatEngine()
        // Even if global preset is set to LIGHTNING, Yukina must stay strictly locked to fixed 1.25x!
        engine.selectAttackSpeedPreset(AttackSpeedPreset.LIGHTNING)
        engine.startBattleForBoss(BossType.WHITE_KUNOICHI)

        val startSnap = engine.getSnapshot()
        assertEquals(BossType.WHITE_KUNOICHI, startSnap.bossType)
        assertEquals(3, startSnap.bossTotalPhases)
        assertEquals(WhiteShadowKunoichiBoss.maxHp, startSnap.boss.maxHp)

        var sawPhase1LeftSide = false
        var sawPhase1RightSide = false
        var sawPhase1SlideDash = false
        var sawPhase2SplitTransition = false
        var sawPhase2TwinFlank = false
        var sawAutoFaceBothDirections = false
        var facedLeftParry = false
        var facedRightParry = false
        var sawCloneStorm100 = false
        var sawZoomOutStormCamera = false
        var sawGradualMultiplication = false
        var minIntroMaterialized = Int.MAX_VALUE
        var sawPostStorm10sStagger = false
        var maxConcurrentOverhead = 0
        var maxConcurrentSide = 0
        var minSideCoilTelegraph = Float.MAX_VALUE
        val observedKickTypes = mutableSetOf<FlyingKickType>()
        val kickTotalDurations = mutableMapOf<FlyingKickType, MutableList<Float>>()
        val seenKickIds = mutableSetOf<Long>()
        val seenPhase2ImpactIds = mutableSetOf<Long>()
        val phase2ImpactEvents = mutableListOf<Pair<Float, Boolean>>()

        for (frame in 0 until 28000) {
            val snap = engine.getSnapshot()

            if (snap.boss.phase == 1 && snap.boss.action != BossAction.PHASE_TRANSITION) {
                val rel = snap.boss.x - snap.player.x
                if (rel < -30f) sawPhase1LeftSide = true
                if (rel > 30f) sawPhase1RightSide = true
                if (snap.boss.slideDashTimer > 0f) sawPhase1SlideDash = true
            }
            if (snap.boss.phase == 2 && snap.boss.action == BossAction.PHASE_TRANSITION) {
                sawPhase2SplitTransition = true
                assertTrue(
                    "Phase 2 split transition duration must match KUNOICHI_PHASE2_SPLIT_SEC",
                    snap.boss.actionDuration >= CombatEngine.KUNOICHI_PHASE2_SPLIT_SEC - 0.01f
                )
            }

            val clone = snap.twinClone
            if (snap.boss.phase == 2 && clone != null && clone.active) {
                val bossSide = snap.boss.x - snap.player.x
                val cloneSide = clone.x - snap.player.x
                if ((bossSide > 20f && cloneSide < -20f) || (bossSide < -20f && cloneSide > 20f)) {
                    sawPhase2TwinFlank = true
                }
                if (clone.attacking) {
                    assertTrue(
                        "Phase 2 Twin Clone must ONLY use overhead strikes (was ${clone.currentStyle})",
                        clone.currentStyle in overheadStyles
                    )
                }
                snap.boss.activePattern?.let { pat ->
                    assertTrue(
                        "Phase 2 real Yukina must ONLY use overhead patterns (was ${pat.id})",
                        pat.hits.isNotEmpty() && pat.hits.all { it.style in overheadStyles }
                    )
                }
                for (imp in snap.pendingImpacts) {
                    if (seenPhase2ImpactIds.add(imp.sourceId)) {
                        assertEquals("Phase 2 normal sword impact must deal 10 damage", 10, imp.damage)
                        phase2ImpactEvents.add(snap.stats.elapsedSec to imp.fromClone)
                    }
                }
            }

            if (snap.boss.action == BossAction.CLONE_STORM_100) {
                sawCloneStorm100 = true
                if (snap.cloneStormIntroActive) {
                    if (snap.cloneStormMaterializedCount < minIntroMaterialized) {
                        minIntroMaterialized = snap.cloneStormMaterializedCount
                    }
                    if (snap.cloneStormMaterializedCount in 10..85) {
                        sawGradualMultiplication = true
                    }
                }
                if (!snap.cloneStormIntroActive && snap.camera.zoom <= 0.65f) {
                    sawZoomOutStormCamera = true
                }
                val activeList = snap.flyingKickClones.filter {
                    it.phase == FlyingKickPhase.TELEGRAPH || it.phase == FlyingKickPhase.DIVING
                }
                val overheadActive = activeList.count { it.kickType == FlyingKickType.OVERHEAD_DIVE }
                val sideActiveList = activeList.filter { it.kickType == FlyingKickType.SIDE_LOW_SWEEP }
                val sideActive = sideActiveList.size
                if (overheadActive > maxConcurrentOverhead) maxConcurrentOverhead = overheadActive
                if (sideActive > maxConcurrentSide) maxConcurrentSide = sideActive
                if (sideActive > 0) {
                    assertTrue("At most 2 synchronized ground side runners should be active at once", sideActive <= 2)
                    if (sideActive == 2) {
                        assertEquals("Dual side runners must face opposite directions", 0f, sideActiveList[0].facing + sideActiveList[1].facing, 0.01f)
                        assertEquals("Dual side runners must have identical coil telegraph duration", sideActiveList[0].telegraphDur, sideActiveList[1].telegraphDur, 0.001f)
                        assertEquals("Dual side runners must have identical sprint duration", sideActiveList[0].diveDur, sideActiveList[1].diveDur, 0.001f)
                    }
                }
                snap.flyingKickClones.forEach { cloneKick ->
                    observedKickTypes.add(cloneKick.kickType)
                    if (cloneKick.kickType == FlyingKickType.OVERHEAD_DIVE) {
                        assertEquals(
                            "Overhead dive kicks must descend STRAIGHT VERTICALLY (startX == targetX)",
                            cloneKick.targetX,
                            cloneKick.startX,
                            0.01f
                        )
                    }
                    if (cloneKick.kickType == FlyingKickType.SIDE_LOW_SWEEP) {
                        assertEquals("Ground side sprinter must run strictly on floor (y = 0)", 0f, cloneKick.startY, 0.01f)
                        assertEquals("Ground side sprinter must stay on floor (targetY = 0)", 0f, cloneKick.targetY, 0.01f)
                        if (cloneKick.telegraphDur < minSideCoilTelegraph) {
                            minSideCoilTelegraph = cloneKick.telegraphDur
                        }
                    }
                    if (seenKickIds.add(cloneKick.id)) {
                        kickTotalDurations.getOrPut(cloneKick.kickType) { mutableListOf() }
                            .add(cloneKick.telegraphDur + cloneKick.diveDur)
                    }
                }
            }

            if (sawCloneStorm100 &&
                snap.boss.action == BossAction.STAGGERED &&
                snap.boss.actionDuration >= CombatEngine.BOSS_ULTIMATE_STAGGER_SEC - 0.05f
            ) {
                sawPostStorm10sStagger = true
                assertEquals(100, snap.cloneStormCompletedCount)
                assertEquals(CombatEngine.BOSS_ULTIMATE_STAGGER_SEC, snap.boss.actionDuration, 0.01f)
                break
            }

            // Smart defensive/offensive AI driver
            when {
                snap.pendingImpacts.isNotEmpty() -> {
                    val beforeParries = snap.stats.perfectParries
                    engine.onParryInput()
                    val afterSnap = engine.getSnapshot()
                    if (afterSnap.stats.perfectParries > beforeParries && snap.boss.phase == 2) {
                        if (afterSnap.player.facing < 0f) facedLeftParry = true
                        if (afterSnap.player.facing > 0f) facedRightParry = true
                        if (facedLeftParry && facedRightParry) sawAutoFaceBothDirections = true
                    }
                }
                snap.boss.action == BossAction.CLONE_STORM_100 -> {
                    val active = snap.flyingKickClones.firstOrNull {
                        it.phase == FlyingKickPhase.TELEGRAPH || it.phase == FlyingKickPhase.DIVING
                    }
                    if (active != null) {
                        when (active.kickType) {
                            FlyingKickType.SIDE_LOW_SWEEP, FlyingKickType.SIDE_HIGH_KICK -> {
                                if (active.phase == FlyingKickPhase.DIVING && abs(active.x - snap.player.x) < 340f && snap.player.y <= 24f) {
                                    engine.onJumpSwipe()
                                }
                            }
                            FlyingKickType.OVERHEAD_DIVE -> {
                                val threat = snap.flyingKickClones.firstOrNull {
                                    it.kickType == FlyingKickType.OVERHEAD_DIVE &&
                                        it.phase == FlyingKickPhase.DIVING &&
                                        abs(it.targetX - snap.player.x) < 120f
                                }
                                if (threat != null && snap.player.iFramesTimer <= 0.04f) {
                                    val dir = if (snap.player.x > 220f) -1f else if (snap.player.x < -220f) 1f else if (threat.targetX >= snap.player.x) -1f else 1f
                                    engine.onDodgeSwipe(dir)
                                }
                            }
                        }
                    }
                }
                snap.boss.action == BossAction.UNBLOCKABLE_THRUST && snap.boss.dangerWarningAlpha > 0.2f ->
                    engine.onDodgeSwipe(-1f)
                snap.shockwaves.isNotEmpty() && snap.player.y == 0f -> engine.onJumpSwipe()
                snap.player.action == PlayerAction.IDLE && snap.boss.action == BossAction.STAGGERED ->
                    engine.onAttackInput()
                snap.player.action == PlayerAction.IDLE && (snap.boss.action == BossAction.IDLE || snap.boss.action == BossAction.APPROACH) ->
                    engine.onAttackInput()
            }

            val dt = if (snap.boss.phase == 2 && snap.pendingImpacts.isNotEmpty()) 0.010f else 1f / 60f
            engine.tick(dt)
        }

        assertTrue("Yukina Phase 1 must switch sides and attack from BOTH left and right flanks", sawPhase1LeftSide && sawPhase1RightSide)
        assertTrue("Yukina Phase 1 must slide-dash rapidly across flanks instead of instant teleporting", sawPhase1SlideDash)
        assertTrue("Yukina must play the extended Phase 2 shadow-split transition", sawPhase2SplitTransition)
        assertTrue("Boss 2 Phase 2 must flank player simultaneously from Left & Right with Twin Clone", sawPhase2TwinFlank)
        assertTrue("Hero must auto-face both Left and Right when parrying Boss 2 + Twin Clone", sawAutoFaceBothDirections)
        assertTrue("Boss 2 Phase 3 must trigger 100-Body Storm", sawCloneStorm100)
        assertTrue("100-Body Storm must zoom out panoramically (<= 0.65x)", sawZoomOutStormCamera)
        assertTrue("100-Body Storm must start with few materialized clones (< 10, was $minIntroMaterialized)", minIntroMaterialized < 10)
        assertTrue("100-Body Storm bodies must multiply gradually 1-by-1 up to 100", sawGradualMultiplication)
        assertTrue("100-Body Storm overhead drops must drop in dense waves of 5 or 6 (max=$maxConcurrentOverhead)", maxConcurrentOverhead in 5..6)
        assertTrue("100-Body Storm side sprints must attack 1 at a time or rarely 2 synchronized L+R (max=$maxConcurrentSide)", maxConcurrentSide in 1..2)
        assertTrue("100-Body Storm side sprints must stretch/coil briskly at the edge (>= 0.20s, was $minSideCoilTelegraph)", minSideCoilTelegraph >= 0.20f)
        assertEquals(
            "100-Body Storm must ONLY use overhead dive kicks & ground side sprints (NO crouch high-kick)",
            setOf(FlyingKickType.OVERHEAD_DIVE, FlyingKickType.SIDE_LOW_SWEEP),
            observedKickTypes
        )
        val overheadAvg = kickTotalDurations[FlyingKickType.OVERHEAD_DIVE]!!.average()
        val sideSprintAvg = kickTotalDurations[FlyingKickType.SIDE_LOW_SWEEP]!!.average()
        assertTrue(
            "100-Body Storm overhead dive kicks (avg=${overheadAvg}s) must keep gentle fall speed with tighter inter-wave wait (0.76s..1.05s)",
            overheadAvg in 0.76..1.05
        )
        assertTrue(
            "100-Body Storm ground sprints (avg=${sideSprintAvg}s) must run briskly at Yukina 1.00x sprint speed (0.55s..0.82s)",
            sideSprintAvg in 0.55..0.82
        )
        assertTrue("Boss 2 must stagger for 10 seconds after all 100 bodies finish", sawPostStorm10sStagger)
        assertTrue("Phase 2 must record multiple Real & Clone impacts", phase2ImpactEvents.size >= 4)
        val crossGaps = mutableListOf<Float>()
        for (i in 1 until phase2ImpactEvents.size) {
            val (prevTime, prevFromClone) = phase2ImpactEvents[i - 1]
            val (curTime, curFromClone) = phase2ImpactEvents[i]
            if (prevFromClone != curFromClone) {
                crossGaps.add(curTime - prevTime)
            }
        }
        assertTrue("Phase 2 must have multiple Real <-> Clone alternating/async exchanges", crossGaps.size >= 2)
    }

    @Test
    fun `boss 2 phase 3 side sprint deals 5 dmg with knockdown stun, overhead dive deals 5 dmg only, and boss 1 frenzy deals 20 dmg`() {
        // 1. Verify Boss 2 ground side sprints deal exact 5 damage + KNOCKDOWN_STUN, while overhead dives deal 5 damage WITHOUT knockdown stun!
        val engine2 = CombatEngine()
        engine2.startBattleForBoss(BossType.WHITE_KUNOICHI)
        var verifiedSideSprintDamageAndStun = false
        var verifiedOverheadDamageOnly = false

        for (frame in 0 until 24000) {
            val snap = engine2.getSnapshot()
            if (snap.screenMode == ScreenMode.DEFEAT) {
                engine2.startBattleForBoss(BossType.WHITE_KUNOICHI)
                continue
            }
            if (snap.boss.action == BossAction.CLONE_STORM_100) {
                val active = snap.flyingKickClones.firstOrNull {
                    it.phase == FlyingKickPhase.TELEGRAPH || it.phase == FlyingKickPhase.DIVING
                }
                if (active != null && active.kickType == FlyingKickType.SIDE_LOW_SWEEP && !verifiedSideSprintDamageAndStun) {
                    val hpBefore = snap.player.hp
                    for (sub in 0 until 60) {
                        engine2.tick(1f / 60f)
                        val after = engine2.getSnapshot()
                        if (after.player.hp < hpBefore) {
                            assertEquals("Boss 2 Phase 3 side sprint must deal exact 5 damage", 5, hpBefore - after.player.hp)
                            assertEquals("Boss 2 Phase 3 side sprint must inflict KNOCKDOWN_STUN", PlayerAction.KNOCKDOWN_STUN, after.player.action)
                            assertEquals(
                                "Yukina Phase 3 knockdown stun duration must be halved (0.42s)",
                                CombatEngine.YUKINA_PHASE3_KNOCKDOWN_STUN_SEC,
                                after.player.actionDuration,
                                0.001f
                            )
                            verifiedSideSprintDamageAndStun = true
                            break
                        }
                    }
                }
                val overheadTarget = snap.flyingKickClones.firstOrNull {
                    it.kickType == FlyingKickType.OVERHEAD_DIVE &&
                        it.phase == FlyingKickPhase.DIVING &&
                        abs(it.targetX - snap.player.x) < 48f
                }
                val incomingSideRunner = snap.flyingKickClones.firstOrNull {
                    it.kickType == FlyingKickType.SIDE_LOW_SWEEP &&
                        it.phase == FlyingKickPhase.DIVING &&
                        abs(it.x - snap.player.x) < 165f
                }
                if (verifiedSideSprintDamageAndStun &&
                    !verifiedOverheadDamageOnly &&
                    incomingSideRunner != null &&
                    snap.player.y == 0f
                ) {
                    engine2.onJumpSwipe()
                } else if (verifiedSideSprintDamageAndStun &&
                    !verifiedOverheadDamageOnly &&
                    incomingSideRunner == null &&
                    overheadTarget != null &&
                    snap.player.y > 40f
                ) {
                    engine2.onCrouchSwipe()
                } else if (overheadTarget != null &&
                    !verifiedOverheadDamageOnly &&
                    snap.player.action != PlayerAction.KNOCKDOWN_STUN &&
                    snap.player.iFramesTimer <= 0f
                ) {
                    // Stand still under vertical overhead dive -> must deal 5 dmg WITHOUT KNOCKDOWN_STUN!
                    val hpBefore = snap.player.hp
                    for (sub in 0 until 45) {
                        engine2.tick(1f / 60f)
                        val after = engine2.getSnapshot()
                        if (after.player.hp < hpBefore) {
                            // If a concurrent ground runner hit first, it triggers KNOCKDOWN_STUN; otherwise it's the overhead dive!
                            val hitBySide = after.player.action == PlayerAction.KNOCKDOWN_STUN &&
                                after.flyingKickClones.any {
                                    it.kickType == FlyingKickType.SIDE_LOW_SWEEP &&
                                        it.phase == FlyingKickPhase.DIVING &&
                                        abs(it.x - after.player.x) < 140f
                                }
                            if (!hitBySide) {
                                assertEquals("Boss 2 Phase 3 overhead dive must deal exact 5 damage", 5, hpBefore - after.player.hp)
                                assertTrue("Boss 2 Phase 3 overhead dive must NOT inflict KNOCKDOWN_STUN", after.player.action != PlayerAction.KNOCKDOWN_STUN)
                                verifiedOverheadDamageOnly = true
                            }
                            break
                        }
                    }
                } else if (active != null && active.kickType == FlyingKickType.OVERHEAD_DIVE && verifiedOverheadDamageOnly) {
                    if (active.phase == FlyingKickPhase.DIVING && abs(active.targetX - snap.player.x) < 140f && snap.player.iFramesTimer <= 0.04f) {
                        engine2.onDodgeSwipe(if (snap.player.x > 0f) -1f else 1f)
                    }
                }
                if (verifiedSideSprintDamageAndStun && verifiedOverheadDamageOnly) break
            } else {
                when {
                    snap.pendingImpacts.isNotEmpty() -> engine2.onParryInput()
                    snap.boss.action == BossAction.UNBLOCKABLE_THRUST && snap.boss.dangerWarningAlpha > 0.2f -> engine2.onDodgeSwipe(-1f)
                    snap.shockwaves.isNotEmpty() && snap.player.y == 0f -> engine2.onJumpSwipe()
                    snap.player.action == PlayerAction.IDLE && (snap.boss.action == BossAction.STAGGERED || snap.boss.action == BossAction.IDLE || snap.boss.action == BossAction.APPROACH) ->
                        engine2.onAttackInput()
                }
            }
            engine2.tick(1f / 60f)
        }
        assertTrue("Ground side sprint must deal 5 damage + KNOCKDOWN_STUN", verifiedSideSprintDamageAndStun)
        assertTrue("Vertical overhead dive must deal 5 damage without KNOCKDOWN_STUN", verifiedOverheadDamageOnly)

        // 2. Verify Boss 1 99-strike frenzy deals exact 20 damage per unblocked hit!
        val engine1 = CombatEngine()
        engine1.selectAttackSpeedPreset(AttackSpeedPreset.VERY_FAST)
        engine1.startBattleForBoss(BossType.CRIMSON_RONIN)
        var verifiedFrenzy20Damage = false
        for (frame in 0 until 24000) {
            val snap = engine1.getSnapshot()
            if (snap.screenMode == ScreenMode.DEFEAT) {
                engine1.startBattleForBoss(BossType.CRIMSON_RONIN)
                continue
            }
            if (snap.boss.action == BossAction.FRENZY_99 && !snap.boss.frenzyIntroActive) {
                val frenzyPending = snap.pendingImpacts.firstOrNull { it.isFrenzyHit }
                if (frenzyPending != null) {
                    assertEquals("Boss 1 99-strike frenzy must deal exact 20 damage per hit", 20, frenzyPending.damage)
                    verifiedFrenzy20Damage = true
                    break
                }
            } else {
                when {
                    snap.pendingImpacts.isNotEmpty() -> engine1.onParryInput()
                    snap.boss.action == BossAction.UNBLOCKABLE_THRUST && snap.boss.dangerWarningAlpha > 0.2f ->
                        engine1.onDodgeSwipe(if (snap.player.x < -220f) 1f else -1f)
                    snap.shockwaves.isNotEmpty() && snap.player.y == 0f -> engine1.onJumpSwipe()
                    (snap.beam.charging || snap.beam.active) && snap.player.action != PlayerAction.CROUCH -> engine1.onCrouchSwipe(hold = true)
                    !snap.beam.charging && !snap.beam.active && snap.player.crouchHeld -> engine1.onCrouchRelease()
                    snap.player.action == PlayerAction.IDLE && (snap.boss.action == BossAction.STAGGERED || snap.boss.action == BossAction.IDLE || snap.boss.action == BossAction.APPROACH) ->
                        engine1.onAttackInput()
                }
            }
            engine1.tick(1f / 60f)
        }
        assertTrue("Boss 1 99-strike frenzy must trigger and queue 20-damage strikes", verifiedFrenzy20Damage)
    }

    @Test
    fun `yukina phase 1 crosses behind hero without sliding hero, phase 2 turns hero on left right dodge only, and heavy hits trigger knockdown stun`() {
        // 1. Yukina Phase 1 cross-behind dash MUST NOT slide or push the player!
        val engine = CombatEngine()
        engine.startBattleForBoss(BossType.WHITE_KUNOICHI)
        var verifiedCrossBehindWithoutMovingHero = false
        for (frame in 0 until 600) {
            val before = engine.getSnapshot()
            if (before.boss.slideDashTimer > 0f && before.player.action == PlayerAction.IDLE) {
                val playerXBefore = before.player.x
                engine.tick(1f / 60f)
                val after = engine.getSnapshot()
                assertEquals(
                    "Yukina Phase 1 crossing behind Hero must NEVER slide or push player.x",
                    playerXBefore,
                    after.player.x,
                    0.01f
                )
                verifiedCrossBehindWithoutMovingHero = true
                break
            }
            engine.tick(1f / 60f)
        }
        assertTrue("Must observe Yukina Phase 1 cross-behind dash without moving Hero", verifiedCrossBehindWithoutMovingHero)

        // 2. General game rule (Boss 1): Left/Right dodge does NOT flip facing away from Boss!
        val boss1Engine = CombatEngine()
        boss1Engine.startBattleForBoss(BossType.CRIMSON_RONIN)
        val initialFacingBoss1 = boss1Engine.getSnapshot().player.facing
        boss1Engine.onDodgeSwipe(-initialFacingBoss1)
        assertEquals(
            "General game rule: dodging away from Boss 1 must NOT flip player facing",
            initialFacingBoss1,
            boss1Engine.getSnapshot().player.facing,
            0.001f
        )

        // 3. Heavy boss attack MUST inflict KNOCKDOWN_STUN (not regular HURT) and recover cleanly!
        var sawKnockdownStun = false
        var recoveredFromKnockdown = false
        for (frame in 0 until 2400) {
            val snap = boss1Engine.getSnapshot()
            if (snap.player.action == PlayerAction.KNOCKDOWN_STUN) {
                sawKnockdownStun = true
                assertEquals(CombatEngine.KNOCKDOWN_STUN_DURATION_SEC, snap.player.actionDuration, 0.001f)
                // Advance frame-by-frame past knockdown stun duration (+ hitstop) and confirm recovery out of KNOCKDOWN_STUN
                var elapsed = 0f
                while (elapsed < CombatEngine.KNOCKDOWN_STUN_DURATION_SEC + 0.45f) {
                    val cur = boss1Engine.getSnapshot()
                    if (cur.pendingImpacts.isNotEmpty()) {
                        boss1Engine.onParryInput()
                    }
                    boss1Engine.tick(1f / 60f)
                    elapsed += 1f / 60f
                    val act = boss1Engine.getSnapshot().player.action
                    if (act == PlayerAction.IDLE || act == PlayerAction.PARRY_STANCE || act == PlayerAction.PARRY_SUCCESS) {
                        recoveredFromKnockdown = true
                        break
                    }
                }
                break
            }
            // Parry normal sword hits so we stay alive until a heavy attack (Unblockable / SkyLeap / Beam) lands!
            if (snap.pendingImpacts.isNotEmpty()) {
                boss1Engine.onParryInput()
            }
            boss1Engine.tick(1f / 60f)
        }
        assertTrue("Heavy boss attacks must put Hero into KNOCKDOWN_STUN", sawKnockdownStun)
        assertTrue("Hero must recover swiftly from KNOCKDOWN_STUN back to IDLE", recoveredFromKnockdown)

        // 4. Yukina Phase 2 ONLY: Left/Right dodge turns Hero's facing direction and preserves it!
        val yukinaEngine = CombatEngine()
        yukinaEngine.startBattleForBoss(BossType.WHITE_KUNOICHI)
        var verifiedPhase2DodgeTurn = false
        for (frame in 0 until 12000) {
            val snap = yukinaEngine.getSnapshot()
            if (snap.boss.phase == 2 && snap.twinClone?.active == true && snap.boss.action != BossAction.PHASE_TRANSITION) {
                if (snap.player.action == PlayerAction.IDLE) {
                    yukinaEngine.onDodgeSwipe(-1f)
                    assertEquals("Yukina Phase 2 left dodge must face Left (-1)", -1f, yukinaEngine.getSnapshot().player.facing, 0.001f)
                    advance(yukinaEngine, CombatEngine.DODGE_DURATION_SEC + 0.05f)
                    if (yukinaEngine.getSnapshot().player.action == PlayerAction.IDLE) {
                        assertEquals("Yukina Phase 2 must preserve Left facing after dodge", -1f, yukinaEngine.getSnapshot().player.facing, 0.001f)
                    }
                    yukinaEngine.onDodgeSwipe(1f)
                    assertEquals("Yukina Phase 2 right dodge must face Right (+1)", 1f, yukinaEngine.getSnapshot().player.facing, 0.001f)
                    verifiedPhase2DodgeTurn = true
                    break
                }
            }
            when {
                snap.pendingImpacts.isNotEmpty() -> yukinaEngine.onParryInput()
                snap.boss.action == BossAction.UNBLOCKABLE_THRUST && snap.boss.dangerWarningAlpha > 0.2f -> yukinaEngine.onDodgeSwipe(-1f)
                snap.shockwaves.isNotEmpty() && snap.player.y == 0f -> yukinaEngine.onJumpSwipe()
                snap.player.action == PlayerAction.IDLE && (snap.boss.action == BossAction.STAGGERED || snap.boss.action == BossAction.IDLE || snap.boss.action == BossAction.APPROACH) ->
                    yukinaEngine.onAttackInput()
            }
            yukinaEngine.tick(1f / 60f)
        }
        assertTrue("Yukina Phase 2 must turn Hero's facing direction on Left/Right swipe", verifiedPhase2DodgeTurn)
    }

    @Test
    fun `heavy attacks stay stationary in place when player dodges left or right`() {
        val engine = CombatEngine()
        engine.startBattleForBoss(BossType.CRIMSON_RONIN)
        var verifiedHeavyStayedInPlace = false

        for (frame in 0 until 6000) {
            val snap = engine.getSnapshot()
            if (snap.screenMode == ScreenMode.DEFEAT) {
                engine.startBattleForBoss(BossType.CRIMSON_RONIN)
                continue
            }
            if (snap.boss.action == BossAction.UNBLOCKABLE_THRUST && snap.boss.actionTimer < 0.15f) {
                val bossXAtStart = snap.boss.x
                // Dodge away from the boss!
                engine.onDodgeSwipe(-snap.boss.facing)
                advance(engine, 0.35f)
                val after = engine.getSnapshot()
                assertEquals(
                    "Boss must stay in place during heavy attack instead of magnetically chasing a dodging player",
                    bossXAtStart,
                    after.boss.x,
                    2.0f
                )
                verifiedHeavyStayedInPlace = true
                break
            }
            when {
                snap.pendingImpacts.isNotEmpty() -> engine.onParryInput()
                snap.shockwaves.isNotEmpty() && snap.player.y == 0f -> engine.onJumpSwipe()
                (snap.beam.charging || snap.beam.active) && snap.player.action != PlayerAction.CROUCH -> engine.onCrouchSwipe(hold = true)
                !snap.beam.charging && !snap.beam.active && snap.player.crouchHeld -> engine.onCrouchRelease()
            }
            engine.tick(1f / 60f)
        }
        assertTrue("Must observe a heavy UNBLOCKABLE_THRUST staying stationary on player dodge", verifiedHeavyStayedInPlace)
    }

    @Test
    fun `boss 3 mind reader thinks at start, reads & mirrors inputs, builds ms lag, replays exact sequence on 3 hits, and scrambles controls on mind control`() {
        val engine = CombatEngine()
        engine.startBattleForBoss(BossType.MIND_READER)

        // 1. Starts in special thinking animation
        assertEquals(BossType.MIND_READER, engine.getSnapshot().bossType)
        assertEquals(BossAction.MIND_INTRO_THINK, engine.getSnapshot().boss.action)
        advance(engine, CombatEngine.MIND_INTRO_THINK_SEC + 0.10f)
        assertEquals(BossAction.MIND_READ_STANCE, engine.getSnapshot().boss.action)

        // 2. When player does nothing, Mind Reader waits silently and NEVER attacks!
        val hpIdleBefore = engine.getSnapshot().player.hp
        advance(engine, 1.5f)
        assertEquals(BossAction.MIND_READ_STANCE, engine.getSnapshot().boss.action)
        assertEquals(hpIdleBefore, engine.getSnapshot().player.hp)
        assertTrue("Mind Reader must not attack unprovoked", engine.getSnapshot().pendingImpacts.isEmpty())

        // 3. Mirrors Jump, Simultaneous Airborne Fast-Fall, Crouch, Dodge Right, and blocks an isolated Attack!
        engine.onJumpSwipe()
        advance(engine, 0.14f)
        assertEquals(BossAction.MIND_MIRROR_JUMP, engine.getSnapshot().boss.action)
        assertTrue("Mind Reader must be airborne after mirroring jump", engine.getSnapshot().boss.y > 10f)
        // Swipe down midair -> BOTH Hero & Mind Reader fast-fall simultaneously at vy <= -720f!
        engine.onCrouchSwipe()
        val afterFastFall = engine.getSnapshot()
        assertEquals(BossAction.MIND_MIRROR_CROUCH, afterFastFall.boss.action)
        assertTrue("Mind Reader must mirror airborne fast-fall immediately (vy <= -720f)", afterFastFall.boss.vy <= -720f)
        advance(engine, 0.25f)
        assertEquals("Mind Reader must touch down rapidly alongside Hero", 0f, engine.getSnapshot().boss.y, 0.5f)
        advance(engine, 0.65f)

        engine.onCrouchSwipe()
        advance(engine, 0.08f)
        assertEquals(BossAction.MIND_MIRROR_CROUCH, engine.getSnapshot().boss.action)
        advance(engine, 0.85f)

        engine.onDodgeSwipe(1f)
        advance(engine, 0.08f)
        assertEquals(BossAction.MIND_MIRROR_DODGE_RIGHT, engine.getSnapshot().boss.action)
        advance(engine, 0.85f)

        // Wait for lag to decay back to 0 -> PURE attack-only spam WITHOUT jump/crouch/dodge MUST keep movementLagSec == 0f and 0 damage!
        advance(engine, 2.2f)
        val bossHpBeforePlainAttackOnly = engine.getSnapshot().boss.hp
        for (i in 0 until 5) {
            engine.onAttackInput()
            advance(engine, 0.28f)
        }
        assertTrue("Sword attacks must accumulate attackLagSec", engine.getSnapshot().mindReader.attackLagSec > 0f)
        assertEquals("Pure sword attacks must NOT accumulate movementLagSec", 0f, engine.getSnapshot().mindReader.movementLagSec, 0.0001f)
        assertEquals(
            "Plain attack spam alone (without filling movement lag) must keep effective readLagSec at 0f",
            0f,
            engine.getSnapshot().mindReader.readLagSec,
            0.0001f
        )
        assertEquals(
            "Plain attacks alone without movement lag must all be blocked (0 damage)",
            bossHpBeforePlainAttackOnly,
            engine.getSnapshot().boss.hp
        )

        // Wait for decay, then do movement-only mix-ups -> fills movementLagSec but NOT attackLagSec, so 1 single slash is STILL blocked!
        advance(engine, 2.4f)
        engine.onCrouchSwipe()
        advance(engine, 0.12f)
        engine.onDodgeSwipe(-1f)
        advance(engine, 0.30f)
        engine.onDodgeSwipe(1f)
        advance(engine, 0.30f)
        engine.onCrouchSwipe()
        advance(engine, 0.12f)
        engine.onJumpSwipe()
        advance(engine, 0.08f)
        assertTrue("Non-attack movements must fill movementLagSec", engine.getSnapshot().mindReader.movementLagSec >= CombatEngine.MIND_MOVEMENT_LAG_TARGET_SEC - 0.001f)
        assertEquals("Pure movements must NOT fill attackLagSec", 0f, engine.getSnapshot().mindReader.attackLagSec, 0.0001f)
        // One isolated slash after movement-only is still blocked until sword lag also fills!
        advance(engine, 0.55f) // land from jump
        val hpBeforeSingleSlash = engine.getSnapshot().boss.hp
        engine.onAttackInput()
        advance(engine, 0.30f)
        assertEquals("1 slash after movement-only must still be blocked until sword lag also fills", hpBeforeSingleSlash, engine.getSnapshot().boss.hp)

        // 4. Relentless continuous mix-ups (jump/crouch/dodge) + sword attacks fill BOTH lag buckets ->
        //    1 single hit deals doubled 4.40x dmg (>= 110 HP), knocks Mind Reader flat into MIND_KNOCKDOWN_STUN,
        //    shows SALDIRI KOPYALANDI!, replays ALL moves, and in Mind Control requires 2 hits + 2 replays -> 10s STAGGER!
        var sawKnockdownStun = false
        var verifiedDoubleBreakthroughDamage = false
        var sawReplayIntro = false
        var sawCopiedAttackWarning = false
        var sawReplayExecute = false
        var sawReplayNonAttackMove = false
        var sawReplayAttackImpact = false
        var verifiedReplayHeroSpeed = false
        var sawMindControlCutscene = false
        var sawMindControlStage2Agony = false
        var sawMindControlActive = false
        var sawMindControlHit1 = false
        var sawMindControlHit2 = false
        var sawMindControl10sStagger = false
        var prevBossHp = engine.getSnapshot().boss.hp

        assertEquals("Mind Reader must ALWAYS trigger on 1 hit from the start", 1, engine.getSnapshot().mindReader.hitsRequiredForReplay)

        var stepCounter = 0
        for (frame in 0 until 24000) {
            val snap = engine.getSnapshot()
            if (snap.boss.hp < prevBossHp) {
                val dealt = prevBossHp - snap.boss.hp
                if (!verifiedDoubleBreakthroughDamage && !snap.mindReader.mindControlActive) {
                    assertTrue(
                        "Breakthrough hit on Mind Reader must deal 2x doubled damage (>= 110 HP, was $dealt)",
                        dealt >= 110
                    )
                    verifiedDoubleBreakthroughDamage = true
                }
                prevBossHp = snap.boss.hp
            }
            if (snap.mindReader.mindControlHitsCompleted >= 1) sawMindControlHit1 = true
            if (snap.mindReader.mindControlHitsCompleted >= 2) sawMindControlHit2 = true
            if (snap.screenMode == ScreenMode.VICTORY) break
            if (snap.screenMode == ScreenMode.DEFEAT) {
                break
            }

            when (snap.boss.action) {
                BossAction.MIND_KNOCKDOWN_STUN -> sawKnockdownStun = true
                BossAction.STAGGERED -> {
                    if (snap.mindReader.mindControlFinaleStaggerUnlocked) {
                        assertEquals(
                            "Mind Control finale must enter 10s stagger after 2nd replay",
                            CombatEngine.BOSS_ULTIMATE_STAGGER_SEC,
                            snap.boss.actionDuration,
                            0.01f
                        )
                        assertTrue("Controls must restore to normal once 10s stagger starts", !snap.mindReader.mindControlActive)
                        sawMindControl10sStagger = true
                        // Finish her off cleanly during the 10s stagger!
                        if (frame % 12 == 0) engine.onAttackInput()
                    }
                }
                BossAction.MIND_REPLAY_INTRO -> {
                    sawReplayIntro = true
                    if (snap.phaseBannerTitle == "SALDIRI KOPYALANDI!") {
                        sawCopiedAttackWarning = true
                    }
                }
                BossAction.MIND_REPLAY_EXECUTE -> {
                    sawReplayExecute = true
                    val curMove = snap.mindReader.replayCurrentMove
                    if (curMove != null && !curMove.isAttack) {
                        sawReplayNonAttackMove = true
                    }
                    if (curMove != null && curMove.isAttack) {
                        val expectedHeroDur = when (curMove) {
                            com.example.game.model.MindMoveKind.ATTACK_1 -> CombatEngine.heroAttackBaseDuration(PlayerAction.ATTACK_1) / CombatEngine.HERO_ATTACK_SPEED
                            com.example.game.model.MindMoveKind.ATTACK_2 -> CombatEngine.heroAttackBaseDuration(PlayerAction.ATTACK_2) / CombatEngine.HERO_ATTACK_SPEED
                            com.example.game.model.MindMoveKind.ATTACK_3 -> CombatEngine.heroAttackBaseDuration(PlayerAction.ATTACK_3) / CombatEngine.HERO_ATTACK_SPEED
                            else -> CombatEngine.heroAttackBaseDuration(PlayerAction.AIR_SLASH) / CombatEngine.HERO_ATTACK_SPEED
                        }
                        assertEquals(
                            "Mind Reader replay attacks must match Hero's exact 2.50x attack speed",
                            expectedHeroDur,
                            snap.mindReader.replayStepDuration,
                            0.005f
                        )
                        verifiedReplayHeroSpeed = true
                    }
                    if (snap.pendingImpacts.isNotEmpty()) {
                        sawReplayAttackImpact = true
                        // Parry using the CURRENT control mapping (even when scrambled!)
                        val parryInput = if (snap.mindReader.mindControlActive) {
                            snap.mindReader.controlMapping.entries.first { it.value == com.example.game.model.ControlAction.PARRY }.key
                        } else {
                            com.example.game.model.ControlInput.TAP_LEFT
                        }
                        when (parryInput) {
                            com.example.game.model.ControlInput.TAP_LEFT -> engine.onParryInput()
                            com.example.game.model.ControlInput.TAP_RIGHT -> engine.onAttackInput()
                            com.example.game.model.ControlInput.SWIPE_UP -> engine.onJumpSwipe()
                            com.example.game.model.ControlInput.SWIPE_DOWN -> engine.onCrouchSwipe()
                            com.example.game.model.ControlInput.SWIPE_LEFT -> engine.onDodgeSwipe(-1f)
                            com.example.game.model.ControlInput.SWIPE_RIGHT -> engine.onDodgeSwipe(1f)
                        }
                    }
                }
                BossAction.MIND_CONTROL_INTRO -> {
                    sawMindControlCutscene = true
                    assertEquals(PlayerAction.MIND_CONTROLLED, snap.player.action)
                    if (snap.mindReader.mindControlStage == 2) sawMindControlStage2Agony = true
                }
                else -> {
                    if (snap.mindReader.mindControlActive) {
                        sawMindControlActive = true
                        assertEquals("Mind Control must require 1 hit per replay", 1, snap.mindReader.hitsRequiredForReplay)
                        // Verify every control moved away from its default slot (true derangement!)
                        val defaults = com.example.game.model.defaultControlMapping()
                        for ((inp, defaultAct) in defaults) {
                            assertTrue(
                                "Control $inp must be scrambled away from default $defaultAct",
                                snap.mindReader.controlMapping[inp] != defaultAct
                            )
                        }
                    }
                    // Apply continuous rapid mix-up pressure filling BOTH movement lag AND sword lag!
                    val inMidSwing = snap.player.action == PlayerAction.ATTACK_1 ||
                        snap.player.action == PlayerAction.ATTACK_2 ||
                        snap.player.action == PlayerAction.ATTACK_3 ||
                        snap.player.action == PlayerAction.AIR_SLASH
                    if (!inMidSwing && frame % 6 == 0 && snap.player.action != PlayerAction.MIND_CONTROLLED) {
                        val needMove = snap.mindReader.movementLagSec < CombatEngine.MIND_MOVEMENT_LAG_TARGET_SEC
                        val needAtk = snap.mindReader.attackLagSec < CombatEngine.MIND_ATTACK_LAG_TARGET_SEC
                        val desiredAction = when {
                            needMove && (!needAtk || stepCounter % 2 == 0) -> when (stepCounter % 3) {
                                0 -> com.example.game.model.ControlAction.CROUCH
                                1 -> com.example.game.model.ControlAction.DODGE_LEFT
                                else -> com.example.game.model.ControlAction.DODGE_RIGHT
                            }
                            else -> com.example.game.model.ControlAction.ATTACK
                        }
                        stepCounter++
                        val mappedInput = if (snap.mindReader.mindControlActive) {
                            snap.mindReader.controlMapping.entries.first { it.value == desiredAction }.key
                        } else {
                            com.example.game.model.defaultControlMapping().entries.first { it.value == desiredAction }.key
                        }
                        when (mappedInput) {
                            com.example.game.model.ControlInput.TAP_LEFT -> engine.onParryInput()
                            com.example.game.model.ControlInput.TAP_RIGHT -> engine.onAttackInput()
                            com.example.game.model.ControlInput.SWIPE_UP -> engine.onJumpSwipe()
                            com.example.game.model.ControlInput.SWIPE_DOWN -> engine.onCrouchSwipe()
                            com.example.game.model.ControlInput.SWIPE_LEFT -> engine.onDodgeSwipe(-1f)
                            com.example.game.model.ControlInput.SWIPE_RIGHT -> engine.onDodgeSwipe(1f)
                        }
                    } else if (inMidSwing && frame % 10 == 0) {
                        val atkInput = if (snap.mindReader.mindControlActive) {
                            snap.mindReader.controlMapping.entries.first { it.value == com.example.game.model.ControlAction.ATTACK }.key
                        } else {
                            com.example.game.model.ControlInput.TAP_RIGHT
                        }
                        when (atkInput) {
                            com.example.game.model.ControlInput.TAP_LEFT -> engine.onParryInput()
                            com.example.game.model.ControlInput.TAP_RIGHT -> engine.onAttackInput()
                            com.example.game.model.ControlInput.SWIPE_UP -> engine.onJumpSwipe()
                            com.example.game.model.ControlInput.SWIPE_DOWN -> engine.onCrouchSwipe()
                            com.example.game.model.ControlInput.SWIPE_LEFT -> engine.onDodgeSwipe(-1f)
                            com.example.game.model.ControlInput.SWIPE_RIGHT -> engine.onDodgeSwipe(1f)
                        }
                    }
                }
            }
            engine.tick(1f / 60f)
        }

        assertTrue("Breakthrough hit on Mind Reader must deal 2x doubled damage (>= 110 HP)", verifiedDoubleBreakthroughDamage)
        assertTrue("Every landed hit on Mind Reader must inflict MIND_KNOCKDOWN_STUN", sawKnockdownStun)
        assertTrue("Mind Reader must trigger special Mirror Replay intro right after 1-hit knockdown", sawReplayIntro)
        assertTrue("Mind Reader must show 'SALDIRI KOPYALANDI!' warning before attacking", sawCopiedAttackWarning)
        assertTrue("Mind Reader must execute recorded player moves during Mirror Replay", sawReplayExecute)
        assertTrue("Mind Reader must also replay recorded non-attack movements (jump/crouch/dodge)", sawReplayNonAttackMove)
        assertTrue("Mind Reader Mirror Replay must match Hero's exact 2.50x attack speed", verifiedReplayHeroSpeed)
        assertTrue("Mind Reader Mirror Replay must produce parryable attacks", sawReplayAttackImpact)
        assertTrue("Mind Reader must trigger Mind Control cutscene at low HP", sawMindControlCutscene)
        assertTrue("Mind Control cutscene must transition into Stage 2 agony (dropped sword + head clutch)", sawMindControlStage2Agony)
        assertTrue("Mind Control must activate scrambled controls", sawMindControlActive)
        assertTrue("Mind Control final phase must record Hit #1 before 1st finale replay", sawMindControlHit1)
        assertTrue("Mind Control final phase must require Hit #2 + 2nd finale replay", sawMindControlHit2)
        assertTrue("Mind Control final phase must enter 10s STAGGER after 2nd copied replay finishes", sawMindControl10sStagger)
        assertEquals("Mind Reader should be cleanly defeatable during 10s stagger finale", ScreenMode.VICTORY, engine.getSnapshot().screenMode)
    }

    @Test
    fun `yukina phase 3 overhead drops launch concurrently without waiting for active ground sliders`() {
        val engine = CombatEngine()
        engine.startBattleForBoss(BossType.WHITE_KUNOICHI)
        // Drive Yukina directly into Phase 3 clone storm
        val snapField = CombatEngine::class.java.getDeclaredField("state").apply { isAccessible = true }
        val s0 = engine.getSnapshot()
        snapField.set(engine, s0.copy(boss = s0.boss.copy(phase = 2, hp = 330)))
        val dmgMethod = CombatEngine::class.java.getDeclaredMethod("applyDamageToBoss", Int::class.javaPrimitiveType, Boolean::class.javaPrimitiveType).apply { isAccessible = true }
        dmgMethod.invoke(engine, 40, true)
        assertEquals(BossAction.CLONE_STORM_100, engine.getSnapshot().boss.action)

        // Advance past clone storm intro and observe concurrent ground slider + overhead dive!
        advance(engine, CombatEngine.CLONE_STORM_INTRO_SEC + 0.08f)
        var sawConcurrentGroundAndOverhead = false
        for (frame in 0 until 600) {
            val clones = engine.getSnapshot().flyingKickClones
            val hasGround = clones.any {
                it.kickType == com.example.game.model.FlyingKickType.SIDE_LOW_SWEEP &&
                    (it.phase == com.example.game.model.FlyingKickPhase.TELEGRAPH || it.phase == com.example.game.model.FlyingKickPhase.DIVING)
            }
            val hasOverhead = clones.any {
                it.kickType == com.example.game.model.FlyingKickType.OVERHEAD_DIVE &&
                    (it.phase == com.example.game.model.FlyingKickPhase.TELEGRAPH || it.phase == com.example.game.model.FlyingKickPhase.DIVING)
            }
            if (hasGround && hasOverhead) {
                sawConcurrentGroundAndOverhead = true
                break
            }
            engine.tick(1f / 60f)
        }
        assertTrue("Yukina Phase 3 overhead drops must launch without waiting for ground sliders to finish", sawConcurrentGroundAndOverhead)
    }

    @Test
    fun `anti-spam block cooldown rejects empty spam taps but bypasses seamlessly when enemy attacks on time`() {
        // 1. Against idle Mind Reader (no incoming enemy attack), spamming block during cooldown MUST be ignored!
        val idleEngine = CombatEngine()
        idleEngine.startBattleForBoss(BossType.MIND_READER)
        idleEngine.onParryInput()
        assertEquals(PlayerAction.PARRY_STANCE, idleEngine.getSnapshot().player.action)
        assertTrue("First block tap must set parryCooldownTimer > 0", idleEngine.getSnapshot().player.parryCooldownTimer > 0.20f)
        val windowAfterFirst = idleEngine.getSnapshot().player.parryWindowTimer
        advance(idleEngine, 0.06f)
        // Spam tap while still in PARRY_STANCE and no attack arriving -> must NOT refresh parryWindowTimer!
        idleEngine.onParryInput()
        assertTrue(
            "Spamming block with no incoming attack must NOT refresh parryWindowTimer",
            idleEngine.getSnapshot().player.parryWindowTimer < windowAfterFirst - 0.03f
        )

        // 2. Against Boss 1 sword combo: timely incoming strike MUST bypass parryCooldownTimer seamlessly!
        val bossEngine = CombatEngine()
        bossEngine.startBattleForBoss(BossType.CRIMSON_RONIN)
        var verifiedBypassParry = false
        for (frame in 0 until 2000) {
            val snap = bossEngine.getSnapshot()
            if (snap.pendingImpacts.isNotEmpty()) {
                val beforeParries = snap.stats.perfectParries
                bossEngine.onParryInput()
                val after = bossEngine.getSnapshot()
                assertTrue("Timely parry must succeed even when chained", after.stats.perfectParries > beforeParries)
                if (after.player.parryCooldownTimer > 0f) {
                    verifiedBypassParry = true
                }
                if (after.stats.perfectParries >= 2) break
            }
            bossEngine.tick(1f / 60f)
        }
        assertTrue("Timely parries against rapid enemy attacks must set cooldown yet bypass it cleanly on next timely strike", verifiedBypassParry)
    }

    @Test
    fun `boss 1 frenzy 99 deals damage even when player spams left and right dodges`() {
        val engine = CombatEngine()
        engine.startBattleForBoss(BossType.CRIMSON_RONIN)
        // Put Boss 1 directly into Phase 3 FRENZY_99
        val snapField = CombatEngine::class.java.getDeclaredField("state").apply { isAccessible = true }
        val s0 = engine.getSnapshot()
        snapField.set(engine, s0.copy(boss = s0.boss.copy(phase = 2, hp = 300)))
        val dmgMethod = CombatEngine::class.java.getDeclaredMethod("applyDamageToBoss", Int::class.javaPrimitiveType, Boolean::class.javaPrimitiveType).apply { isAccessible = true }
        dmgMethod.invoke(engine, 50, true)
        assertEquals(BossAction.FRENZY_99, engine.getSnapshot().boss.action)

        // Advance past intro and spam left/right dodges nonstop without parrying
        advance(engine, CombatEngine.FRENZY_99_INTRO_SEC + 0.05f)
        val hpStart = engine.getSnapshot().player.hp
        var dir = 1f
        for (frame in 0 until 240) {
            if (frame % 10 == 0) {
                engine.onDodgeSwipe(dir)
                dir = -dir
            }
            engine.tick(1f / 60f)
            if (engine.getSnapshot().screenMode == ScreenMode.DEFEAT) break
        }
        val finalSnap = engine.getSnapshot()
        assertTrue(
            "Spamming left/right dodges during Boss 1 99-hit frenzy must still take full damage (start=$hpStart, end=${finalSnap.player.hp})",
            finalSnap.player.hp <= hpStart - 40 || finalSnap.screenMode == ScreenMode.DEFEAT
        )
    }

    @Test
    fun `boss 1 arcane beam is always long, auto-aims airborne jumps, and requires holding crouch`() {
        val beamPattern = CrimsonRoninBoss.patterns.first { it.id == CrimsonRoninBoss.ID_ARCANE_BEAM }
        val startPatternMethod = CombatEngine::class.java.getDeclaredMethod(
            "startBossPattern",
            com.example.game.model.BossPattern::class.java
        ).apply { isAccessible = true }

        // 1. Jumping into mid-air during Arcane Beam MUST get auto-aimed and HIT!
        val jumpEngine = CombatEngine()
        jumpEngine.startBattleForBoss(BossType.CRIMSON_RONIN)
        startPatternMethod.invoke(jumpEngine, beamPattern)
        val beamStartSnap = jumpEngine.getSnapshot()
        assertTrue("Boss 1 Arcane Beam must ALWAYS be extended/long", beamStartSnap.boss.beamExtended)
        assertTrue("Boss 1 Arcane Beam fire duration must be long (>= 1.25s)", beamStartSnap.boss.beamFireDuration >= 1.25f)

        advance(jumpEngine, CombatEngine.beamChargeDurSec(1) - 0.12f)
        jumpEngine.onJumpSwipe()
        assertEquals(PlayerAction.JUMP, jumpEngine.getSnapshot().player.action)
        advance(jumpEngine, 0.25f)
        val afterJumpSnap = jumpEngine.getSnapshot()
        assertTrue("Arcane Beam must auto-aim airborne player when jumping", afterJumpSnap.beam.hasHitPlayer)
        assertTrue("Jumping player must take 25 damage from auto-aimed Arcane Beam", afterJumpSnap.player.hp <= 75)

        // 2. Quick non-held crouch tap MUST stand up early and get HIT by the long beam!
        val tapEngine = CombatEngine()
        tapEngine.startBattleForBoss(BossType.CRIMSON_RONIN)
        startPatternMethod.invoke(tapEngine, beamPattern)
        advance(tapEngine, CombatEngine.beamChargeDurSec(1) - 0.05f)
        tapEngine.onCrouchSwipe(hold = false)
        advance(tapEngine, 1.30f)
        assertTrue(
            "Quick unheld crouch must NOT survive the always-long Arcane Beam",
            tapEngine.getSnapshot().player.hp <= 75
        )

        // 3. Holding crouch MUST safely survive the entire long beam with 0 damage and stand up on release!
        val holdEngine = CombatEngine()
        holdEngine.startBattleForBoss(BossType.CRIMSON_RONIN)
        startPatternMethod.invoke(holdEngine, beamPattern)
        advance(holdEngine, CombatEngine.beamChargeDurSec(1) - 0.05f)
        holdEngine.onCrouchSwipe(hold = true)
        advance(holdEngine, 1.50f)
        assertEquals("Holding crouch must avoid all damage from the long Arcane Beam", 100, holdEngine.getSnapshot().player.hp)
        assertEquals("Player must still be crouched while holding", PlayerAction.CROUCH, holdEngine.getSnapshot().player.action)
        holdEngine.onCrouchRelease()
        advance(holdEngine, 0.20f)
        assertEquals("Releasing crouch hold must stand player back up to IDLE", PlayerAction.IDLE, holdEngine.getSnapshot().player.action)
    }

    @Test
    fun `boss 4 celestial angel has equal 3-phase HP, 6-7 hit combos, spiritual cues, duck-only auto-aim flights, slow-mo P2 invisibility, and P3 cloud 4-way arena falling to 10s stagger`() {
        val angelDef = com.example.game.boss.CelestialAngelBoss
        assertEquals(3, angelDef.totalPhases)
        assertEquals(2f / 3f, angelDef.phase2HpThresholdRatio, 0.005f)
        assertEquals(1f / 3f, angelDef.phase3HpThresholdRatio, 0.005f)
        val swordPatterns = angelDef.patterns.filter { it.category == AttackCategory.PARRYABLE_SWORD }
        assertTrue("Angel must have sword combo patterns", swordPatterns.isNotEmpty())
        assertTrue(
            "Every Angel sword combo must have 6-7 hits with 10 damage each",
            swordPatterns.all { pat -> pat.hits.size in 6..7 && pat.hits.all { it.damage == 10 } }
        )

        val sounds = mutableListOf<CombatSoundEvent>()
        val engine = CombatEngine(onSoundEvent = { sounds.add(it) })
        engine.startBattleForBoss(BossType.CELESTIAL_ANGEL)
        assertEquals(BossType.CELESTIAL_ANGEL, engine.getSnapshot().bossType)
        assertEquals(1800, engine.getSnapshot().boss.maxHp)

        // 1. Verify Phase 1: AngelSwordCue plays before sword hits, and jumping during flight swoop gets auto-aimed & hit while crouching dodges!
        val startFlightMethod = CombatEngine::class.java.getDeclaredMethod("startAngelFlightSwoop").apply { isAccessible = true }
        startFlightMethod.invoke(engine)
        assertTrue("Flight swoop must emit AngelFlightCue", sounds.contains(CombatSoundEvent.AngelFlightCue))
        assertTrue(
            "Ground flight telegraph must be comfortably long (>= 0.72s)",
            engine.getSnapshot().angel.flightTelegraphDur >= 0.72f
        )
        // Jump during flight swoop -> auto-aimed in mid-air & hit!
        advance(engine, CombatEngine.ANGEL_FLIGHT_TELEGRAPH_GROUND_SEC - 0.08f)
        engine.onJumpSwipe()
        advance(engine, 0.52f)
        assertTrue("Jumping during Angel flight swoop must get auto-aimed and take 25 damage", engine.getSnapshot().player.hp <= 75)

        // Reset and duck during flight swoop -> 0 damage!
        engine.startBattleForBoss(BossType.CELESTIAL_ANGEL)
        sounds.clear()
        startFlightMethod.invoke(engine)
        advance(engine, CombatEngine.ANGEL_FLIGHT_TELEGRAPH_GROUND_SEC - 0.12f)
        engine.onCrouchSwipe(hold = true)
        advance(engine, 0.62f)
        assertEquals("Crouching during Angel flight swoop must avoid all damage", 100, engine.getSnapshot().player.hp)
        engine.onCrouchRelease()

        // Verify AngelSwordCue plays EARLIER during HitSubPhase.WINDUP (before entering ACTIVE!)
        val swordPat = swordPatterns.first()
        val startPatternMethod = CombatEngine::class.java.getDeclaredMethod(
            "startBossPattern",
            com.example.game.model.BossPattern::class.java
        ).apply { isAccessible = true }
        startPatternMethod.invoke(engine, swordPat)
        var cuePlayedDuringWindup = false
        for (i in 0 until 40) {
            engine.tick(1f / 60f)
            val s = engine.getSnapshot()
            if (s.boss.hitSubPhase == HitSubPhase.WINDUP && sounds.contains(CombatSoundEvent.AngelSwordCue)) {
                cuePlayedDuringWindup = true
                break
            }
        }
        assertTrue("Angel lightsaber sword cue must fire early during WINDUP before ACTIVE", cuePlayedDuringWindup)

        // 2. Drive into Phase 2 (<= 1200 HP = 2/3) -> slow-mo vanish + full invisibility!
        val snapField = CombatEngine::class.java.getDeclaredField("state").apply { isAccessible = true }
        val dmgMethod = CombatEngine::class.java.getDeclaredMethod(
            "applyDamageToBoss",
            Int::class.javaPrimitiveType,
            Boolean::class.javaPrimitiveType
        ).apply { isAccessible = true }
        val s1 = engine.getSnapshot()
        snapField.set(engine, s1.copy(boss = s1.boss.copy(hp = 1210, phase = 1)))
        dmgMethod.invoke(engine, 30, true)

        val vanishSnap = engine.getSnapshot()
        assertEquals(2, vanishSnap.boss.phase)
        assertEquals(BossAction.ANGEL_VANISH_SLOWMO, vanishSnap.boss.action)
        assertTrue("Phase 2 vanish must enter slow-motion (timeScale < 0.5)", vanishSnap.timeScale < 0.5f)
        assertTrue("Phase 2 vanish must play AngelVanish sound", sounds.contains(CombatSoundEvent.AngelVanish))

        advance(engine, CombatEngine.ANGEL_VANISH_SLOWMO_SEC + 0.12f)
        val p2Snap = engine.getSnapshot()
        assertTrue("Angel must be completely invisible after Phase 2 slow-mo vanish", p2Snap.angel.invisible && p2Snap.angel.opacity <= 0.01f)
        assertEquals("Time scale must restore to 1.0 after Phase 2 vanish", 1.0f, p2Snap.timeScale, 0.01f)

        // Phase 2 invisible duck flight swoop stays 100% invisible while attacking!
        startFlightMethod.invoke(engine)
        val p2FlightSnap = engine.getSnapshot()
        assertEquals(BossAction.ANGEL_FLIGHT_SWOOP, p2FlightSnap.boss.action)
        assertTrue("Phase 2 flight swoop must remain completely invisible", p2FlightSnap.angel.invisible)
        assertEquals(
            "Angel effective opacity must be strictly 0 while attacking invisibly",
            0f,
            com.example.game.render.AngelRenderer.effectiveOpacity(p2FlightSnap.boss, p2FlightSnap.angel),
            0.001f
        )

        // 3. Drive into Equal Phase 3 (<= 600 HP = 1/3) -> Ground Updraft Cloud Ascent!
        val s2 = engine.getSnapshot()
        snapField.set(engine, s2.copy(boss = s2.boss.copy(hp = 610, phase = 2)))
        dmgMethod.invoke(engine, 30, true)

        val ascentSnap = engine.getSnapshot()
        assertEquals(3, ascentSnap.boss.phase)
        assertEquals(BossAction.ANGEL_CLOUD_ASCENT, ascentSnap.boss.action)
        assertEquals("Hero must enter CLOUD_ASCENT (using existing hurt/agony face)", PlayerAction.CLOUD_ASCENT, ascentSnap.player.action)
        assertTrue("Phase 3 ascent must play AngelUpdraft sound", sounds.contains(CombatSoundEvent.AngelUpdraft))

        advance(engine, CombatEngine.ANGEL_CLOUD_ASCENT_SEC + 0.60f)
        val cloudSnap = engine.getSnapshot()
        assertTrue("Cloud arena must be active after ascent", cloudSnap.angel.cloudArenaActive)
        assertTrue("Camera must zoom out deeply in clouds (zoom <= 0.55, was ${cloudSnap.camera.zoom})", cloudSnap.camera.zoom <= 0.55f)

        // Verify Hero flying legs pose differs cleanly from grounded standing legs while preserving arm angles
        val groundPose = com.example.game.render.StickmanRig.computePlayerPose(cloudSnap.player, 0.5f, 0, inCloudArena = false)
        val flyingPose = com.example.game.render.StickmanRig.computePlayerPose(cloudSnap.player, 0.5f, 0, inCloudArena = true)
        assertEquals("Cloud flying pose must preserve Hero arm angle", groundPose.frontShoulderDeg, flyingPose.frontShoulderDeg, 0.01f)
        assertTrue("Cloud flying pose must tuck front knee higher than grounded stance", flyingPose.frontHipDeg > groundPose.frontHipDeg)

        // 4. Test strictly 4-way cardinal swipes in clouds (NO diagonals!)
        engine.onJumpSwipe()
        var dashSnap = engine.getSnapshot()
        assertEquals(PlayerAction.DODGE_UP, dashSnap.player.action)
        assertEquals("Up swipe in clouds must have vx = 0 (no diagonal)", 0f, dashSnap.player.vx, 0.001f)
        assertTrue("Up swipe in clouds must move strictly upward (vy > 0)", dashSnap.player.vy > 0f)
        advance(engine, CombatEngine.CLOUD_DASH_DURATION_SEC + 0.04f)

        engine.onCrouchSwipe()
        dashSnap = engine.getSnapshot()
        assertEquals(PlayerAction.DODGE_DOWN, dashSnap.player.action)
        assertEquals("Down swipe in clouds must have vx = 0 (no diagonal)", 0f, dashSnap.player.vx, 0.001f)
        assertTrue("Down swipe in clouds must move strictly downward (vy < 0)", dashSnap.player.vy < 0f)
        advance(engine, CombatEngine.CLOUD_DASH_DURATION_SEC + 0.04f)

        engine.onDodgeSwipe(-1f)
        dashSnap = engine.getSnapshot()
        assertEquals(PlayerAction.DODGE_LEFT, dashSnap.player.action)
        assertEquals("Left swipe in clouds must have vy = 0 (no diagonal)", 0f, dashSnap.player.vy, 0.001f)
        assertTrue("Left swipe in clouds must move strictly left (vx < 0)", dashSnap.player.vx < 0f)
        advance(engine, CombatEngine.CLOUD_DASH_DURATION_SEC + 0.04f)

        engine.onDodgeSwipe(1f)
        dashSnap = engine.getSnapshot()
        assertEquals(PlayerAction.DODGE_RIGHT, dashSnap.player.action)
        assertEquals("Right swipe in clouds must have vy = 0 (no diagonal)", 0f, dashSnap.player.vy, 0.001f)
        assertTrue("Right swipe in clouds must move strictly right (vx > 0)", dashSnap.player.vx > 0f)
        advance(engine, CombatEngine.CLOUD_DASH_DURATION_SEC + 0.04f)

        // 5. Verify Phase 3 visible cardinal flights (horizontal & vertical) + invisible aerial sword combo WITHOUT slow-mo!
        var sawCloudVisibleHorizontalFlight = false
        var sawCloudVisibleVerticalFlight = false
        var sawCloudInvisibleSwordNoSlowMo = false
        var sawCloudAutoFaceParry = false
        for (frame in 0 until 1200) {
            val snap = engine.getSnapshot()
            if (snap.boss.action == BossAction.ANGEL_FLIGHT_SWOOP) {
                assertTrue("Phase 3 cloud flight swoop must be VISIBLE", !snap.angel.invisible)
                if (snap.angel.flightAxisVertical) sawCloudVisibleVerticalFlight = true
                else sawCloudVisibleHorizontalFlight = true
            }
            if (snap.boss.action == BossAction.SWORD_COMBO && snap.angel.invisible) {
                assertEquals("Phase 3 invisible sword combo must NOT enter slow-motion", 1.0f, snap.timeScale, 0.01f)
                sawCloudInvisibleSwordNoSlowMo = true
            }
            if (snap.pendingImpacts.isNotEmpty()) {
                val expectedFacing = if (snap.boss.x >= snap.player.x) 1f else -1f
                engine.onParryInput()
                if (engine.getSnapshot().player.facing == expectedFacing) {
                    sawCloudAutoFaceParry = true
                }
            }
            if (sawCloudVisibleHorizontalFlight && sawCloudVisibleVerticalFlight && sawCloudInvisibleSwordNoSlowMo && sawCloudAutoFaceParry) {
                break
            }
            engine.tick(1f / 60f)
        }
        assertTrue("Phase 3 must launch visible horizontal cloud flight swoops", sawCloudVisibleHorizontalFlight)
        assertTrue("Phase 3 must launch visible vertical cloud flight swoops", sawCloudVisibleVerticalFlight)
        assertTrue("Phase 3 must launch invisible aerial sword combos without slow-motion", sawCloudInvisibleSwordNoSlowMo)
        assertTrue("Parrying invisible aerial sword in Phase 3 must auto-face Boss Left/Right", sawCloudAutoFaceParry)

        // 6. Drop HP to low threshold in Phase 3 -> BOTH fall to ground and Angel staggers for 10 seconds!
        val s3 = engine.getSnapshot()
        snapField.set(engine, s3.copy(boss = s3.boss.copy(hp = CombatEngine.ANGEL_CLOUD_FALL_HP + 10)))
        dmgMethod.invoke(engine, 40, true)
        assertEquals("Low HP in clouds must trigger ANGEL_CLOUD_FALL", BossAction.ANGEL_CLOUD_FALL, engine.getSnapshot().boss.action)

        advance(engine, CombatEngine.ANGEL_CLOUD_FALL_SEC + 0.12f)
        val landedSnap = engine.getSnapshot()
        assertEquals("Player must fall back to ground y = 0", 0f, landedSnap.player.y, 0.1f)
        assertEquals("Boss must fall back to ground y = 0", 0f, landedSnap.boss.y, 0.1f)
        assertEquals("Boss must enter STAGGERED after falling to the ground", BossAction.STAGGERED, landedSnap.boss.action)
        assertEquals(
            "Ground crash stagger must last 10.0 seconds",
            CombatEngine.BOSS_ULTIMATE_STAGGER_SEC,
            landedSnap.boss.actionDuration,
            0.01f
        )
    }

    @Test
    fun `mind reader final phase retains charged sword and movement lag much longer before decaying`() {
        val snapField = CombatEngine::class.java.getDeclaredField("state").apply { isAccessible = true }

        // 1. Phase 1 (normal): after 1.3s idle, charged attack/movement lag has decayed significantly
        val p1Engine = CombatEngine()
        p1Engine.startBattleForBoss(BossType.MIND_READER)
        advance(p1Engine, CombatEngine.MIND_INTRO_THINK_SEC + 0.1f)
        val s1 = p1Engine.getSnapshot()
        snapField.set(
            p1Engine,
            s1.copy(
                boss = s1.boss.copy(action = BossAction.MIND_READ_STANCE),
                mindReader = s1.mindReader.copy(
                    mindControlActive = false,
                    attackLagSec = 0.10f,
                    movementLagSec = 0.10f,
                    hasMixupBeforeLag = true,
                    lastPlayerInputWorldTime = s1.worldTime
                )
            )
        )
        advance(p1Engine, 1.35f)
        val p1After = p1Engine.getSnapshot().mindReader
        assertTrue(
            "Phase 1 lag must decay after normal 0.75s hold window (was ${p1After.attackLagSec})",
            p1After.attackLagSec < 0.08f && p1After.movementLagSec < 0.08f
        )

        // 2. Final Phase (mindControlActive = true): after 1.8s idle, BOTH sword & movement lag remain 100% charged!
        val p2Engine = CombatEngine()
        p2Engine.startBattleForBoss(BossType.MIND_READER)
        advance(p2Engine, CombatEngine.MIND_INTRO_THINK_SEC + 0.1f)
        val s2 = p2Engine.getSnapshot()
        snapField.set(
            p2Engine,
            s2.copy(
                boss = s2.boss.copy(action = BossAction.MIND_READ_STANCE),
                mindReader = s2.mindReader.copy(
                    mindControlActive = true,
                    attackLagSec = 0.10f,
                    movementLagSec = 0.10f,
                    hasMixupBeforeLag = true,
                    lastPlayerInputWorldTime = s2.worldTime
                )
            )
        )
        advance(p2Engine, 1.80f)
        val p2After = p2Engine.getSnapshot().mindReader
        assertEquals("Final phase sword lag must stay fully charged at 1.8s", 0.10f, p2After.attackLagSec, 0.001f)
        assertEquals("Final phase movement lag must stay fully charged at 1.8s", 0.10f, p2After.movementLagSec, 0.001f)
    }

    @Test
    fun `mind reader replay sword strikes magnetically snap beside dodging hero with 40 percent dodge chance`() {
        assertEquals(0.40f, CombatEngine.MIND_REPLAY_DODGE_SUCCESS_CHANCE, 0.001f)
        val snapField = CombatEngine::class.java.getDeclaredField("state").apply { isAccessible = true }
        val launchMethod = CombatEngine::class.java.getDeclaredMethod(
            "launchMindReplayMove",
            com.example.game.model.MindMoveKind::class.java,
            Int::class.javaPrimitiveType
        ).apply { isAccessible = true }

        val trials = 160
        var dodgedCount = 0
        var piercedCount = 0

        for (t in 0 until trials) {
            val engine = CombatEngine()
            engine.startBattleForBoss(BossType.MIND_READER)
            advance(engine, CombatEngine.MIND_INTRO_THINK_SEC + 0.05f)
            val s = engine.getSnapshot()
            // Put Hero far away on the left (-300) and Yomi far on the right (+280), actively dodging left with i-frames!
            snapField.set(
                engine,
                s.copy(
                    player = s.player.copy(
                        x = -260f,
                        y = 0f,
                        action = PlayerAction.DODGE_LEFT,
                        actionTimer = 0.05f,
                        actionDuration = CombatEngine.DODGE_DURATION_SEC,
                        iFramesTimer = 0.25f,
                        vx = -CombatEngine.DODGE_SPEED
                    ),
                    boss = s.boss.copy(
                        x = 280f,
                        y = 0f,
                        action = BossAction.MIND_REPLAY_EXECUTE
                    ),
                    mindReader = s.mindReader.copy(
                        replayQueue = listOf(com.example.game.model.MindRecordedMove(com.example.game.model.MindMoveKind.ATTACK_1, 0f))
                    )
                )
            )
            launchMethod.invoke(engine, com.example.game.model.MindMoveKind.ATTACK_1, 0)
            val snapped = engine.getSnapshot()
            assertTrue(
                "Mind Reader replay sword launch must magnetically snap right beside Hero (dist=${abs(snapped.boss.x - snapped.player.x)})",
                abs(snapped.boss.x - snapped.player.x) <= CombatEngine.BOSS_SWORD_REACH
            )

            // Step through sword impact while Hero keeps dodging with i-frames
            advance(engine, 0.30f)
            val after = engine.getSnapshot()
            if (after.stats.dodges > 0) {
                dodgedCount++
            } else if (after.pendingImpacts.isNotEmpty() || after.player.hp < 100) {
                piercedCount++
            }
        }

        assertEquals("Every replay strike must either dodge (40%) or require block/hit (60%)", trials, dodgedCount + piercedCount)
        val dodgeRate = dodgedCount.toFloat() / trials.toFloat()
        assertTrue(
            "Mind Reader replay dodge rate must be around 40% (got ${(dodgeRate * 100).toInt()}%, dodged=$dodgedCount, pierced=$piercedCount)",
            dodgeRate in 0.22f..0.58f
        )
        assertEquals("Mind Reader sword replay damage must be increased by 12% (9 -> 10)", 10, CombatEngine.MIND_REPLAY_SWORD_DAMAGE)
    }

    @Test
    fun `boss 5 cosmic entity phases 1 to 3 have 10-hit combos, 0_75 fast phase 2, and giant zero-shockwave stomp with rare breather`() {
        val engine = CombatEngine()
        engine.startBattleForBoss(BossType.COSMIC_ENTITY)
        val initial = engine.getSnapshot()
        assertEquals(BossType.COSMIC_ENTITY, initial.bossType)
        assertEquals(5, initial.bossTotalPhases)
        assertEquals(0.80f, initial.bossPhase2ThresholdRatio, 0.001f)
        assertEquals(0.60f, initial.bossPhase3ThresholdRatio ?: 0f, 0.001f)
        assertEquals(0.40f, initial.bossPhase4ThresholdRatio ?: 0f, 0.001f)
        assertEquals(0.20f, initial.bossPhase5ThresholdRatio ?: 0f, 0.001f)

        // Phase 1: starts 10-hit Colossal Galaxy Sword Combo at Angel speed (1.0x)
        // Measure clean hit 1 total duration (WINDUP + ACTIVE via hitSubTimer — zero hitstop skew!)
        var p1Hit1Windup = 0f
        var p1Hit1Active = 0f
        var sawP1Combo = false
        for (f in 0 until 420) {
            val s = engine.getSnapshot()
            if (s.boss.action == BossAction.SWORD_COMBO) {
                sawP1Combo = true
                assertEquals("Cosmic Phase 1 combo must have 10 hits", 10, s.boss.activePattern?.hits?.size)
                if (s.boss.currentHitIndex == 1) {
                    if (s.boss.hitSubPhase == com.example.game.model.HitSubPhase.WINDUP && s.boss.hitSubTimer > p1Hit1Windup) {
                        p1Hit1Windup = s.boss.hitSubTimer
                    } else if (s.boss.hitSubPhase == com.example.game.model.HitSubPhase.ACTIVE && s.boss.hitSubTimer > p1Hit1Active) {
                        p1Hit1Active = s.boss.hitSubTimer
                    }
                } else if (s.boss.currentHitIndex >= 2) {
                    break
                }
            }
            if (s.pendingImpacts.isNotEmpty()) engine.onParryInput()
            engine.tick(1f / 60f)
        }
        val p1Hit1Total = p1Hit1Windup + p1Hit1Active
        assertTrue("Cosmic Phase 1 must launch 10-hit sword combo", sawP1Combo)
        assertTrue("Phase 1 hit 1 total duration must be positive (got $p1Hit1Total)", p1Hit1Total > 0.30f)

        // Transition to Phase 2 (<= 80% HP): slow-mo phase transition -> very fast (0.75x duration) 10-hit combo!
        val dmgMethod = CombatEngine::class.java.getDeclaredMethod("applyDamageToBoss", Int::class.javaPrimitiveType, Boolean::class.javaPrimitiveType).apply { isAccessible = true }
        dmgMethod.invoke(engine, 520, true)
        assertEquals(2, engine.getSnapshot().boss.phase)
        assertTrue("Cosmic Phase 1->2 transition must enter slow motion", engine.getSnapshot().timeScale < 0.5f)

        var p2Hit1Windup = 0f
        var p2Hit1Active = 0f
        var sawP2Combo = false
        for (f in 0 until 600) {
            val s = engine.getSnapshot()
            if (s.boss.action == BossAction.SWORD_COMBO) {
                sawP2Combo = true
                assertEquals("Cosmic Phase 2 combo must have 10 hits", 10, s.boss.activePattern?.hits?.size)
                if (s.boss.currentHitIndex == 1) {
                    if (s.boss.hitSubPhase == com.example.game.model.HitSubPhase.WINDUP && s.boss.hitSubTimer > p2Hit1Windup) {
                        p2Hit1Windup = s.boss.hitSubTimer
                    } else if (s.boss.hitSubPhase == com.example.game.model.HitSubPhase.ACTIVE && s.boss.hitSubTimer > p2Hit1Active) {
                        p2Hit1Active = s.boss.hitSubTimer
                    }
                } else if (s.boss.currentHitIndex >= 2) {
                    break
                }
            }
            if (s.pendingImpacts.isNotEmpty()) engine.onParryInput()
            engine.tick(1f / 60f)
        }
        val p2Hit1Total = p2Hit1Windup + p2Hit1Active
        assertTrue("Cosmic Phase 2 must launch 10-hit fast sword combo", sawP2Combo)
        val ratio = p2Hit1Total / p1Hit1Total
        assertTrue("Phase 2 hit duration must be ~0.75x of Phase 1 (ratio=$ratio, p1=$p1Hit1Total, p2=$p2Hit1Total)", ratio in 0.65f..0.82f)

        // Transition to Phase 3 (<= 60% HP): Gradual Slow-Mo Giant Grow -> Fast Colossal Stomps + Occasional Hand-Slam Shockwaves -> Shorter Breather!
        dmgMethod.invoke(engine, 520, true)
        assertEquals(3, engine.getSnapshot().boss.phase)
        assertEquals(BossAction.COSMIC_GIANT_GROW, engine.getSnapshot().boss.action)
        assertTrue("Cosmic Phase 2->3 transition must enter slow motion", engine.getSnapshot().timeScale < 0.5f)
        // Verify gradual slow-mo growth (at 25% of grow duration, Astralis must NOT have snapped full-size!)
        advance(engine, CombatEngine.COSMIC_GIANT_GROW_SEC * 0.25f)
        val quarterGrow = engine.getSnapshot()
        assertTrue(
            "Phase 3 growth must be gradual in slow motion (got giantScale=${quarterGrow.cosmic.giantScale})",
            quarterGrow.cosmic.giantScale in 1.05f..2.20f
        )

        var sawGiantScale = false
        var sawDeepZoom = false
        var sawGiantStomp = false
        var sawHandSlamShockwave = false
        var sawRareBreather = false
        val stateField = CombatEngine::class.java.getDeclaredField("state").apply { isAccessible = true }
        for (f in 0 until 1200) {
            val s = engine.getSnapshot()
            if (s.player.hp < 50) {
                stateField.set(engine, s.copy(player = s.player.copy(hp = 100)))
            }
            if (s.cosmic.giantScale >= CombatEngine.COSMIC_GIANT_SCALE - 0.05f) sawGiantScale = true
            if (s.camera.zoom <= CombatEngine.COSMIC_GIANT_ZOOM + 0.06f) sawDeepZoom = true
            if (s.boss.action == BossAction.COSMIC_GIANT_STOMP) {
                sawGiantStomp = true
                // Dodge away from locked stomp target so Hero stays alive
                if (s.cosmic.giantStompStage == com.example.game.model.SkyLeapStage.APEX &&
                    abs(s.player.x - s.cosmic.giantTargetX) < CombatEngine.COSMIC_GIANT_STOMP_HALF_WIDTH + 30f
                ) {
                    engine.onDodgeSwipe(if (s.player.x >= 0f) -1f else 1f)
                }
            }
            if (s.boss.action == BossAction.COSMIC_GIANT_HAND_SLAM && s.shockwaves.isNotEmpty()) {
                sawHandSlamShockwave = true
            }
            if (s.boss.action == BossAction.COSMIC_GIANT_BREATHER) {
                assertEquals("Phase 3 breather must be shorter (1.65s)", CombatEngine.COSMIC_GIANT_BREATHER_SEC, s.boss.actionDuration, 0.01f)
                sawRareBreather = true
                break
            }
            engine.tick(1f / 60f)
        }
        assertTrue("Phase 3 must scale Astralis up to colossal 5.4x giant size", sawGiantScale)
        assertTrue("Phase 3 must zoom camera ultra-far out (<= 0.31)", sawDeepZoom)
        assertTrue("Phase 3 must execute fast giant stomp leaps", sawGiantStomp)
        assertTrue("Phase 3 must occasionally pause for hand-slam shockwaves", sawHandSlamShockwave)
        assertTrue("Phase 3 must pause in shorter COSMIC_GIANT_BREATHER after 4-5 stomps", sawRareBreather)
    }

    @Test
    fun `boss 5 phase 4 starfall bullet hell zooms ultra-far out, rains countless stars, supports 4-way sky dodging, and enters phase 5 on survival`() {
        val dmgMethod = CombatEngine::class.java.getDeclaredMethod("applyDamageToBoss", Int::class.javaPrimitiveType, Boolean::class.javaPrimitiveType).apply { isAccessible = true }

        val startStarfallMethod = CombatEngine::class.java.getDeclaredMethod("startCosmicStarfallPhase").apply { isAccessible = true }

        val engine = CombatEngine()
        engine.startBattleForBoss(BossType.COSMIC_ENTITY)
        dmgMethod.invoke(engine, 520, true) // Phase 2
        dmgMethod.invoke(engine, 520, true) // Phase 3
        startStarfallMethod.invoke(engine)  // Phase 4 -> Slow-Mo Ultra-Zoom Starfall Bullet Hell!

        val startSnap = engine.getSnapshot()
        assertEquals(4, startSnap.boss.phase)
        assertEquals(BossAction.COSMIC_STARFALL_HELL, startSnap.boss.action)
        assertTrue("Phase 4 must enter in slow motion", startSnap.timeScale < 0.5f)
        assertTrue("Phase 4 must activate Starfall Bullet Hell", startSnap.cosmic.starfallActive)
        assertEquals(CombatEngine.COSMIC_STARFALL_DURATION_SEC, startSnap.cosmic.starfallDuration, 0.01f)

        // 1. Verify Hero stays grounded (y == 0) with left/right movement only and -30% star damage (7)!
        assertEquals("Starfall star damage must be reduced by 30% (7)", 7, CombatEngine.COSMIC_STARFALL_STAR_DAMAGE)
        assertEquals("Hero must start grounded at y = 0 in Starfall", 0f, startSnap.player.y, 0.01f)
        engine.onJumpSwipe()
        advance(engine, 0.25f)
        val afterUp = engine.getSnapshot().player.y
        assertEquals("Swipe UP in Starfall must NOT fly Hero into the air", 0f, afterUp, 0.01f)

        val x0 = engine.getSnapshot().player.x
        engine.onDodgeSwipe(1f)
        advance(engine, 0.25f)
        val afterRightSnap = engine.getSnapshot()
        assertTrue("Swipe RIGHT in Starfall must dash Hero rightward (before=$x0, after=${afterRightSnap.player.x})", afterRightSnap.player.x > x0 + 18f)
        assertEquals("Hero must remain grounded while moving right in Starfall", 0f, afterRightSnap.player.y, 0.01f)
        assertTrue(
            "Horizontal Starfall dash must be much tighter than normal dodge (got ${CombatEngine.COSMIC_STARFALL_HORIZ_DASH_SPEED})",
            CombatEngine.COSMIC_STARFALL_HORIZ_DASH_SPEED < CombatEngine.CLOUD_DASH_SPEED * 0.6f
        )

        // 2. Verify ultra-far zoom-out (0.18x) and massive dense slow small star rain spawning
        advance(engine, 3.0f)
        val midSnap = engine.getSnapshot()
        assertEquals("Slow motion must smoothly recover to 1.0x after Phase 4 intro", 1.0f, midSnap.timeScale, 0.02f)
        assertTrue(
            "Phase 4 Starfall camera must zoom ultra-far out (<= 0.24, got ${midSnap.camera.zoom})",
            midSnap.camera.zoom <= CombatEngine.COSMIC_STARFALL_ZOOM + 0.06f
        )
        assertTrue(
            "Starfall Bullet Hell must spawn ultra-dense waves of smaller stars (got ${midSnap.cosmic.starfallStars.size})",
            midSnap.cosmic.starfallStars.size >= 40
        )
        assertTrue(
            "Starfall stars must be smaller (radius <= 14f)",
            midSnap.cosmic.starfallStars.all { it.radius <= 14f }
        )

        // 3. Survive the full 24s bullet hell (keep Hero healed during headless automated soak) & verify stars reach the ground!
        val stateField = CombatEngine::class.java.getDeclaredField("state").apply { isAccessible = true }
        var maxStarsObserved = midSnap.cosmic.starfallStars.size
        var sawStarReachGround = false
        for (f in 0 until 1800) {
            val s = engine.getSnapshot()
            if (s.cosmic.starfallStars.size > maxStarsObserved) maxStarsObserved = s.cosmic.starfallStars.size
            if (s.cosmic.starfallStars.any { it.y <= 15f }) sawStarReachGround = true
            if (s.boss.phase >= 5) break
            // Periodic 4-way evasion & test HP keep-alive so we verify full 24s duration transition
            if (s.player.hp < 50) {
                stateField.set(engine, s.copy(player = s.player.copy(hp = 100)))
            }
            if (f % 40 == 0) engine.onDodgeSwipe(if ((f / 40) % 2 == 0) -1f else 1f)
            engine.tick(1f / 60f)
        }
        assertTrue("Countless stars must fill the zoomed-out cosmos (peak=$maxStarsObserved)", maxStarsObserved >= 120)
        assertTrue("Starfall stars must descend ALL THE WAY to the ground (y <= 15) without vanishing mid-air", sawStarReachGround)
        val p5Snap = engine.getSnapshot()
        assertEquals("Surviving Phase 4 Starfall Bullet Hell must advance directly to Phase 5", 5, p5Snap.boss.phase)
        assertTrue("Phase 4->5 transition must enter in slow motion", p5Snap.timeScale < 0.5f)
        assertTrue("Phase 5 must activate Ceiling Dimensional Rift Gauntlet", p5Snap.cosmic.riftActive)
        assertTrue("Starfall must deactivate on Phase 5 start", !p5Snap.cosmic.starfallActive)
    }

    @Test
    fun `boss 5 phase 4 starfall rapid left right swiping grants no iframes and does not prevent star damage`() {
        val dmgMethod = CombatEngine::class.java.getDeclaredMethod("applyDamageToBoss", Int::class.javaPrimitiveType, Boolean::class.javaPrimitiveType).apply { isAccessible = true }
        val startStarfallMethod = CombatEngine::class.java.getDeclaredMethod("startCosmicStarfallPhase").apply { isAccessible = true }
        val stateField = CombatEngine::class.java.getDeclaredField("state").apply { isAccessible = true }

        val engine = CombatEngine()
        engine.startBattleForBoss(BossType.COSMIC_ENTITY)
        dmgMethod.invoke(engine, 520, true) // Phase 2
        dmgMethod.invoke(engine, 520, true) // Phase 3
        startStarfallMethod.invoke(engine)  // Phase 4 -> Starfall Bullet Hell
        advance(engine, 2.0f)

        // Rapidly alternate left/right/up/down swipes: iFramesTimer must remain 0f (no invincibility exploit)
        for (i in 0 until 12) {
            when (i % 4) {
                0 -> engine.onDodgeSwipe(-1f)
                1 -> engine.onDodgeSwipe(1f)
                2 -> engine.onJumpSwipe()
                else -> engine.onCrouchSwipe()
            }
            val afterSwipe = engine.getSnapshot()
            assertEquals("Swiping in Starfall Bullet Hell must NOT grant fresh i-frames", 0f, afterSwipe.player.iFramesTimer, 0.0001f)
            advance(engine, 0.08f)
        }

        // Place a star directly on the hero while actively swiping left/right and confirm damage is taken
        val beforeHit = engine.getSnapshot()
        val initialHp = beforeHit.player.hp
        val directStar = com.example.game.model.CosmicFallingStar(
            id = 999999L,
            x = beforeHit.player.x,
            y = beforeHit.player.y + 72f,
            vx = 0f,
            vy = -240f,
            radius = 10.5f,
            colorKind = 1
        )
        stateField.set(
            engine,
            beforeHit.copy(
                player = beforeHit.player.copy(iFramesTimer = 0f),
                cosmic = beforeHit.cosmic.copy(starfallStars = listOf(directStar))
            )
        )
        engine.onDodgeSwipe(1f)
        assertEquals("Dodge swipe before impact must not create i-frames", 0f, engine.getSnapshot().player.iFramesTimer, 0.0001f)
        engine.tick(1f / 60f)

        val afterHit = engine.getSnapshot()
        assertEquals(
            "Hero must take exact 7 (-30%) star damage even while dodging during Starfall",
            CombatEngine.COSMIC_STARFALL_STAR_DAMAGE,
            initialHp - afterHit.player.hp
        )
        assertTrue("Post-hit grace i-frames should still be granted after taking damage", afterHit.player.iFramesTimer > 0.25f)

        // Advance past the 0.07s rapid-dash gate so the reverse swipe actually executes, then verify post-hit grace i-frames are preserved without extending
        advance(engine, 0.08f)
        val graceBeforeSwipe = engine.getSnapshot().player.iFramesTimer
        assertTrue("Post-hit grace i-frames should still be active before reverse swipe", graceBeforeSwipe > 0.20f)
        engine.onDodgeSwipe(-1f)
        val afterReverseSwipe = engine.getSnapshot()
        assertEquals("Reverse swipe should execute after dash gate", PlayerAction.DODGE_LEFT, afterReverseSwipe.player.action)
        assertEquals(
            "Post-hit grace i-frames must be preserved without extending on swipe",
            graceBeforeSwipe,
            afterReverseSwipe.player.iFramesTimer,
            0.001f
        )
    }

    @Test
    fun `boss 5 phase 5 ceiling dimensional rifts drop from sky, never sit on ground, yank back up, randomize order, and end in 10s stagger`() {
        val dmgMethod = CombatEngine::class.java.getDeclaredMethod("applyDamageToBoss", Int::class.javaPrimitiveType, Boolean::class.javaPrimitiveType).apply { isAccessible = true }
        val startRiftMethod = CombatEngine::class.java.getDeclaredMethod("startCosmicRiftPhase5").apply { isAccessible = true }
        val exitPullMethod = CombatEngine::class.java.getDeclaredMethod("beginCosmicRiftExitPull").apply { isAccessible = true }
        val stateField = CombatEngine::class.java.getDeclaredField("state").apply { isAccessible = true }

        fun enterPhase5(eng: CombatEngine) {
            eng.startBattleForBoss(BossType.COSMIC_ENTITY)
            dmgMethod.invoke(eng, 520, true) // Phase 2
            dmgMethod.invoke(eng, 520, true) // Phase 3
            startRiftMethod.invoke(eng)      // Phase 5!
        }

        // 1. Multiple runs randomize the Dimensional Rift wave sequence!
        val queues = List(5) {
            val e = CombatEngine()
            enterPhase5(e)
            e.getSnapshot().cosmic.riftQueue
        }
        assertTrue(
            "Phase 5 rift waves must be in 12..15 range",
            queues.all { it.size in CombatEngine.COSMIC_RIFT_MIN_WAVES..CombatEngine.COSMIC_RIFT_MAX_WAVES }
        )
        assertTrue(
            "Phase 5 dimensional rift sequence must vary randomly across playthroughs",
            queues.distinct().size >= 2
        )

        // 2. Verify overhead ceiling drop-in (ENTER_DROP, slightly slower), portal STAYS OPEN overhead during attack,
        //    pulls boss back into the EXACT SAME portal (EXIT_PULL), then opens a DIFFERENT portal for next wave,
        //    invisible Seraf attack uses Boss 4's AngelSwordCue, and then enters 4-portal quad climax -> 10.0s STAGGER!
        assertTrue(
            "Phase 5 ceiling drop must be a notch slower than before (>= 0.38s, was ${CombatEngine.COSMIC_RIFT_ENTER_DROP_SEC})",
            CombatEngine.COSMIC_RIFT_ENTER_DROP_SEC >= 0.38f
        )
        val soundEvents = mutableListOf<com.example.game.model.CombatSoundEvent>()
        val engine = CombatEngine(onSoundEvent = { soundEvents.add(it) })
        enterPhase5(engine)
        assertTrue("Phase 5 entry must begin in slow motion", engine.getSnapshot().timeScale < 0.5f)
        // Finish the Phase 5 slow-mo intro cleanly & verify zoomed-out camera framing ceiling portals!
        advance(engine, 1.65f)
        assertTrue(
            "Phase 5 camera must zoom out (<= 0.56) so overhead ceiling portals are clearly visible (got ${engine.getSnapshot().camera.zoom})",
            engine.getSnapshot().camera.zoom <= CombatEngine.COSMIC_RIFT_ZOOM + 0.06f
        )
        val q = engine.getSnapshot().cosmic.riftQueue
        var sawEnterDropFromCeiling = false
        var sawOpenPortalOverheadDuringAttack = false
        var sawExitPullIntoSamePortal = false
        var sawDifferentPortalNextWave = false
        var sawShortenedUltimateChecked = false
        var sawInvisibleAngelCueInRift = false
        var prevWavePortalX: Float? = null

        for (idx in q.indices) {
            // Advance past IDLE transition into ENTER_DROP from overhead ceiling portal
            var dropSnap = engine.getSnapshot()
            for (step in 0 until 60) {
                if (dropSnap.cosmic.riftStage == com.example.game.model.CosmicRiftStage.ENTER_DROP) break
                engine.tick(1f / 60f)
                dropSnap = engine.getSnapshot()
            }
            if (dropSnap.cosmic.riftStage == com.example.game.model.CosmicRiftStage.ENTER_DROP) {
                assertEquals(
                    "Dimensional portal must ALWAYS open high in the ceiling, never on the ground",
                    CombatEngine.COSMIC_RIFT_CEILING_Y,
                    dropSnap.cosmic.riftPortalY,
                    0.01f
                )
                if (dropSnap.cosmic.riftStageTimer < CombatEngine.COSMIC_RIFT_ENTER_DROP_SEC * 0.80f) {
                    assertTrue("Summoned boss must plummet from overhead ceiling (y=${dropSnap.boss.y})", dropSnap.boss.y > 40f)
                    sawEnterDropFromCeiling = true
                }
                if (prevWavePortalX != null && abs(dropSnap.cosmic.riftPortalX - prevWavePortalX) >= 80f) {
                    sawDifferentPortalNextWave = true
                }
            }

            // Finish ENTER_DROP (-> FIRST_WAVE_WAIT on wave 0, or directly ACTIVE_ATTACK on wave 1+)
            advance(engine, CombatEngine.COSMIC_RIFT_ENTER_DROP_SEC + 0.04f)
            if (engine.getSnapshot().cosmic.riftStage == com.example.game.model.CosmicRiftStage.FIRST_WAVE_WAIT) {
                advance(engine, CombatEngine.COSMIC_RIFT_FIRST_WAVE_WAIT_SEC + 0.04f)
            }
            val activeSnap = engine.getSnapshot()
            val wavePortalX = activeSnap.cosmic.riftPortalX
            if (activeSnap.cosmic.riftStage == com.example.game.model.CosmicRiftStage.ACTIVE_ATTACK) {
                assertEquals(
                    "Overhead ceiling portal must STAY OPEN during active attack",
                    1f,
                    activeSnap.cosmic.riftPortalOpen,
                    0.01f
                )
                assertEquals(
                    "Open portal must stay high in the ceiling, never on the ground",
                    CombatEngine.COSMIC_RIFT_CEILING_Y,
                    activeSnap.cosmic.riftPortalY,
                    0.01f
                )
                sawOpenPortalOverheadDuringAttack = true
            }

            val kind = activeSnap.cosmic.riftCurrentKind
            if (kind == com.example.game.model.CosmicRiftAttackKind.KARAN_P3_MINI_FRENZY) {
                assertEquals(CombatEngine.COSMIC_RIFT_MINI_FRENZY_HITS, activeSnap.boss.frenzyTotalHits)
                sawShortenedUltimateChecked = true
            } else if (kind == com.example.game.model.CosmicRiftAttackKind.YUKINA_P3_MINI_CLONE_STORM) {
                assertEquals(CombatEngine.COSMIC_RIFT_MINI_STORM_CLONES, activeSnap.cloneStormTotal)
                sawShortenedUltimateChecked = true
            } else if (kind == com.example.game.model.CosmicRiftAttackKind.SERAF_MINI_INVISIBLE_SWORD) {
                assertEquals(4, activeSnap.boss.activePattern?.hits?.size)
                // Advance briefly into WINDUP so invisible Seraf emits Boss 4's pre-attack cue!
                soundEvents.clear()
                advance(engine, 0.14f)
                if (soundEvents.contains(com.example.game.model.CombatSoundEvent.AngelSwordCue)) {
                    sawInvisibleAngelCueInRift = true
                }
                sawShortenedUltimateChecked = true
            }

            // Trigger ceiling pull-up (EXIT_PULL) and verify boss gets pulled back into the EXACT SAME portal!
            exitPullMethod.invoke(engine)
            advance(engine, CombatEngine.COSMIC_RIFT_EXIT_PULL_SEC * 0.50f)
            val pullSnap = engine.getSnapshot()
            if (pullSnap.cosmic.riftStage == com.example.game.model.CosmicRiftStage.EXIT_PULL) {
                assertEquals(CombatEngine.COSMIC_RIFT_CEILING_Y, pullSnap.cosmic.riftPortalY, 0.01f)
                assertEquals(
                    "Summoned boss must be pulled back into the EXACT SAME ceiling portal",
                    wavePortalX,
                    pullSnap.cosmic.riftPortalX,
                    0.01f
                )
                assertTrue("Summoned boss must be pulled UP toward ceiling portal (y=${pullSnap.boss.y})", pullSnap.boss.y > 60f)
                sawExitPullIntoSamePortal = true
            }
            prevWavePortalX = wavePortalX
            // Finish EXIT_PULL -> closes old portal and advances cleanly to next wave (or 4-portal climax after last wave)
            advance(engine, CombatEngine.COSMIC_RIFT_EXIT_PULL_SEC * 0.65f)
        }
        assertTrue(
            "Boss 5 Phase 5 invisible Angel attack must use Boss 4's AngelSwordCue pre-attack sound",
            sawInvisibleAngelCueInRift
        )
        assertTrue(
            "Cosmic Entity Phase 5 must not play Angel vanish/updraft sounds",
            soundEvents.none {
                it == com.example.game.model.CombatSoundEvent.AngelVanish ||
                    it == com.example.game.model.CombatSoundEvent.AngelUpdraft
            }
        )
        assertEquals("Mind Reader replay sword damage must be +12% increased (10)", 10, CombatEngine.MIND_REPLAY_SWORD_DAMAGE)
        assertTrue("Phase 5 must drop summoned bosses from overhead ceiling portal", sawEnterDropFromCeiling)
        assertTrue("Phase 5 portal must STAY OPEN high in the ceiling during active attack", sawOpenPortalOverheadDuringAttack)
        assertTrue("Phase 5 must pull summoned bosses back into the EXACT SAME ceiling portal", sawExitPullIntoSamePortal)
        assertTrue("Phase 5 must open a DIFFERENT ceiling portal on the next wave", sawDifferentPortalNextWave)
        assertTrue("Shortened final-phase attacks must appear inside the 12..15 wave Phase 5 gauntlet", sawShortenedUltimateChecked)

        // After the random single-portal waves, Phase 5 MUST enter the 4-portal simultaneous quad climax!
        val quadStart = engine.getSnapshot()
        assertEquals(
            "Finishing random single-portal waves must open 4 simultaneous portals",
            com.example.game.model.CosmicQuadStage.OPENING_PORTALS,
            quadStart.cosmic.quadStage
        )
        assertEquals("Quad climax must summon all 4 previous bosses", 4, quadStart.cosmic.quadFighters.size)

        // Survive through OPENING_PORTALS + DROPPING + 15s ASSAULT_15S + ALL_TIRED + MAIN_BOSS_DROP -> 10s classic STAGGER!
        for (f in 0 until 1500) {
            val s = engine.getSnapshot()
            if (!s.cosmic.riftActive && s.boss.action == BossAction.STAGGERED) break
            if (s.player.hp < 60) {
                stateField.set(engine, s.copy(player = s.player.copy(hp = 100)))
            }
            if (s.pendingImpacts.isNotEmpty()) engine.onParryInput()
            engine.tick(1f / 60f)
        }
        val finale = engine.getSnapshot()
        assertTrue("Dimensional Rift gauntlet must end after quad climax", !finale.cosmic.riftActive)
        assertEquals("Surviving Phase 5 rift gauntlet + quad climax must stagger Astralis", BossAction.STAGGERED, finale.boss.action)
        assertEquals(
            "Astralis Phase 5 finale stagger must last a full 10 seconds",
            CombatEngine.BOSS_ULTIMATE_STAGGER_SEC,
            finale.boss.actionDuration,
            0.01f
        )
    }

    @Test
    fun `angel invisible combo shimmers faintly at start, vanish lasts longer with levitation, invisible parry is -165 +165ms, and star hitbox is slightly bigger`() {
        // 1. Verify 1-2 notches more forgiving Starfall star hitbox constants (without reducing star count!)
        assertEquals("Starfall star count must NOT be reduced", 460, CombatEngine.COSMIC_STARFALL_MAX_STARS)
        assertTrue(
            "Starfall star hitbox multiplier must be 1-2 notches more forgiving (0.46..0.56, was ${CombatEngine.COSMIC_STARFALL_HITBOX_STAR_MULT})",
            CombatEngine.COSMIC_STARFALL_HITBOX_STAR_MULT in 0.46f..0.56f
        )
        assertTrue(
            "Starfall hero core radius must be 1-2 notches more forgiving (6.2..7.4, was ${CombatEngine.COSMIC_STARFALL_HERO_CORE_RADIUS})",
            CombatEngine.COSMIC_STARFALL_HERO_CORE_RADIUS in 6.2f..7.4f
        )

        // 2. Verify longer Angel slow-mo vanish with dramatic levitation
        assertTrue(
            "Angel vanish slow-mo must be longer (>= 2.5s, was ${CombatEngine.ANGEL_VANISH_SLOWMO_SEC})",
            CombatEngine.ANGEL_VANISH_SLOWMO_SEC >= 2.5f
        )
        val engine = CombatEngine()
        engine.startBattleForBoss(BossType.CELESTIAL_ANGEL)
        val snapField = CombatEngine::class.java.getDeclaredField("state").apply { isAccessible = true }
        val dmgMethod = CombatEngine::class.java.getDeclaredMethod(
            "applyDamageToBoss",
            Int::class.javaPrimitiveType,
            Boolean::class.javaPrimitiveType
        ).apply { isAccessible = true }
        val startPatternMethod = CombatEngine::class.java.getDeclaredMethod(
            "startBossPattern",
            com.example.game.model.BossPattern::class.java
        ).apply { isAccessible = true }

        val s1 = engine.getSnapshot()
        snapField.set(engine, s1.copy(boss = s1.boss.copy(hp = 1210, phase = 1)))
        dmgMethod.invoke(engine, 30, true)
        assertEquals(BossAction.ANGEL_VANISH_SLOWMO, engine.getSnapshot().boss.action)

        // Mid-vanish: Seraf levitates above ground while dissolving
        advance(engine, CombatEngine.ANGEL_VANISH_SLOWMO_SEC * 0.40f)
        val midVanish = engine.getSnapshot()
        assertTrue("Seraf should levitate during dramatic vanish (y=${midVanish.boss.y})", midVanish.boss.y > 25f)

        advance(engine, CombatEngine.ANGEL_VANISH_SLOWMO_SEC * 0.70f)
        val postVanish = engine.getSnapshot()
        assertTrue("Seraf must be completely invisible after vanish", postVanish.angel.invisible)
        assertEquals("Seraf must return to floor y=0 after vanish", 0f, postVanish.boss.y, 0.1f)

        // 3. Verify invisible Angel combo-start ghostly shimmer (faintly visible at start, then invisible again!)
        val swordPat = com.example.game.boss.CelestialAngelBoss.patterns.first { it.category == AttackCategory.PARRYABLE_SWORD }
        startPatternMethod.invoke(engine, swordPat)
        assertTrue("Starting invisible combo must trigger shimmerTimer", engine.getSnapshot().angel.shimmerTimer > 0f)
        advance(engine, CombatEngine.ANGEL_COMBO_START_SHIMMER_SEC * 0.50f)
        val midShimmer = engine.getSnapshot()
        val shimmerOpacity = com.example.game.render.AngelRenderer.effectiveOpacity(midShimmer.boss, midShimmer.angel)
        assertTrue(
            "Angel should faintly shimmer at combo start (0.15..0.40, got $shimmerOpacity)",
            shimmerOpacity in 0.15f..0.40f
        )
        advance(engine, CombatEngine.ANGEL_COMBO_START_SHIMMER_SEC * 0.65f)
        val postShimmer = engine.getSnapshot()
        assertEquals(
            "Angel must turn 100% invisible again right after combo-start shimmer",
            0f,
            com.example.game.render.AngelRenderer.effectiveOpacity(postShimmer.boss, postShimmer.angel),
            0.001f
        )

        // 4. Verify invisible Angel parry window is -165ms early / +165ms late!
        assertEquals(0.165f, CombatEngine.ANGEL_INVISIBLE_PARRY_EARLY_SEC, 0.001f)
        assertEquals(0.165f, CombatEngine.ANGEL_INVISIBLE_PARRY_LATE_SEC, 0.001f)
        // Test early window: at 158ms (past normal 155ms!), still inside PARRY_STANCE while Angel is invisible!
        val idleInvisible = engine.getSnapshot()
        snapField.set(
            engine,
            idleInvisible.copy(
                boss = idleInvisible.boss.copy(action = BossAction.IDLE, attackCooldown = 5f),
                player = idleInvisible.player.copy(action = PlayerAction.IDLE, parryCooldownTimer = 0f, parryWindowTimer = 0f),
                pendingImpacts = emptyList()
            )
        )
        engine.onParryInput()
        advance(engine, 0.158f)
        assertEquals(
            "Invisible Angel early parry window must stay active past 155ms (up to 165ms)",
            PlayerAction.PARRY_STANCE,
            engine.getSnapshot().player.action
        )
        advance(engine, 0.025f)
        assertEquals(PlayerAction.PARRY_WHIFF, engine.getSnapshot().player.action)

        // Test late grace window: start invisible combo and parry 150ms LATE (past normal 120ms, within +165ms!)
        advance(engine, 0.30f)
        startPatternMethod.invoke(engine, swordPat)
        var guard = 0
        while (engine.getSnapshot().pendingImpact == null && guard < 180) {
            engine.tick(1f / 60f)
            guard++
        }
        val impact = engine.getSnapshot().pendingImpact
        assertNotNull("Invisible Angel sword strike must create pendingImpact", impact)
        assertTrue(
            "Invisible Angel late grace must be ~165ms (got ${impact!!.remainingSec})",
            impact.remainingSec >= 0.145f
        )
        advance(engine, 0.142f)
        val hpBefore = engine.getSnapshot().player.hp
        val parriesBefore = engine.getSnapshot().stats.perfectParries
        engine.onParryInput()
        assertEquals("Parrying 142ms late against invisible Angel must succeed within +165ms grace", parriesBefore + 1, engine.getSnapshot().stats.perfectParries)
        assertTrue("Successful late parry must prevent damage", engine.getSnapshot().player.hp >= hpBefore)
    }

    @Test
    fun `interactive tutorial warns on early parry, practices combo parry attack real jump slam crouch beam unblockable dodge, and finishes cleanly`() {
        val engine = CombatEngine()
        engine.startTutorial()
        assertEquals(ScreenMode.TUTORIAL, engine.getSnapshot().screenMode)
        assertEquals(com.example.game.model.TutorialStep.PARRY_TIMING, engine.getSnapshot().tutorial.step)

        // 1. Early parry tap BEFORE sword arrives -> explicit "ERKEN BASTIN" warning!
        engine.onParryInput()
        advance(engine, CombatEngine.PARRY_EARLY_WINDOW_SEC + 0.05f)
        val afterEarly = engine.getSnapshot()
        assertTrue("Early parry in tutorial must trigger error feedback", afterEarly.tutorial.feedbackIsError)
        assertTrue(
            "Early parry feedback must warn not to press early (got '${afterEarly.tutorial.feedbackText}')",
            afterEarly.tutorial.feedbackText.contains("ERKEN")
        )

        // 2. Complete 2 clean single parries -> advances to PARRY_COMBO
        for (f in 0 until 450) {
            val s = engine.getSnapshot()
            if (s.tutorial.step != com.example.game.model.TutorialStep.PARRY_TIMING) break
            if (s.pendingImpacts.isNotEmpty()) engine.onParryInput()
            engine.tick(1f / 60f)
        }
        assertEquals(com.example.game.model.TutorialStep.PARRY_COMBO, engine.getSnapshot().tutorial.step)

        // 3. Complete 2 back-to-back 2-hit parry combos -> advances to ATTACK
        for (f in 0 until 720) {
            val s = engine.getSnapshot()
            if (s.tutorial.step != com.example.game.model.TutorialStep.PARRY_COMBO) break
            if (s.pendingImpacts.isNotEmpty()) engine.onParryInput()
            engine.tick(1f / 60f)
        }
        assertEquals(com.example.game.model.TutorialStep.ATTACK, engine.getSnapshot().tutorial.step)

        // 4. Land 3 attacks -> advances to JUMP_SHOCKWAVE (let any slow-mo counter finish first)
        for (f in 0 until 320) {
            val s = engine.getSnapshot()
            if (s.tutorial.step != com.example.game.model.TutorialStep.ATTACK) break
            if (s.player.action == PlayerAction.IDLE) engine.onAttackInput()
            engine.tick(1f / 60f)
        }
        assertEquals(com.example.game.model.TutorialStep.JUMP_SHOCKWAVE, engine.getSnapshot().tutorial.step)

        // 5. Boss 1 actually performs SKY_LEAP_SLAM jump-and-slam; jump cleanly over 2 shockwaves -> advances to CROUCH_BEAM
        var sawRealSkyLeap = false
        for (f in 0 until 600) {
            val s = engine.getSnapshot()
            if (s.tutorial.step != com.example.game.model.TutorialStep.JUMP_SHOCKWAVE) break
            if (s.boss.action == BossAction.SKY_LEAP_SLAM && s.boss.y > 40f) {
                sawRealSkyLeap = true
            }
            val wave = s.shockwaves.firstOrNull { !it.hasHitPlayer && it.id != s.tutorial.lastCountedWaveId }
            if (wave != null && abs(wave.x - s.player.x) < 120f && s.player.y == 0f) {
                engine.onJumpSwipe()
            }
            engine.tick(1f / 60f)
        }
        assertTrue("Tutorial JUMP_SHOCKWAVE must show Boss 1 visibly leaping into the sky (SKY_LEAP_SLAM)", sawRealSkyLeap)
        assertEquals(com.example.game.model.TutorialStep.CROUCH_BEAM, engine.getSnapshot().tutorial.step)

        // 6. Hold crouch under 2 real long ARCANE_BEAM attacks -> advances to DODGE_SWIPE
        var holdingCrouch = false
        for (f in 0 until 720) {
            val s = engine.getSnapshot()
            if (s.tutorial.step != com.example.game.model.TutorialStep.CROUCH_BEAM) break
            if ((s.beam.charging || s.beam.active) && !holdingCrouch && s.player.y == 0f) {
                engine.onCrouchSwipe(hold = true)
                holdingCrouch = true
            } else if (!s.beam.charging && !s.beam.active && holdingCrouch) {
                engine.onSwipeRelease(com.example.game.model.ControlInput.SWIPE_DOWN)
                holdingCrouch = false
            }
            engine.tick(1f / 60f)
        }
        if (holdingCrouch) engine.onSwipeRelease(com.example.game.model.ControlInput.SWIPE_DOWN)
        assertEquals(com.example.game.model.TutorialStep.DODGE_SWIPE, engine.getSnapshot().tutorial.step)

        // 7. Boss 1 actually performs red UNBLOCKABLE_THRUST; side-dodge 2 real unblockable smashes -> COMPLETE -> TITLE!
        var sawRealUnblockable = false
        var dodgedCurrentRep = false
        for (f in 0 until 600) {
            val s = engine.getSnapshot()
            if (s.tutorial.step != com.example.game.model.TutorialStep.DODGE_SWIPE) break
            if (s.boss.action == BossAction.UNBLOCKABLE_THRUST) {
                sawRealUnblockable = true
                if (!dodgedCurrentRep && !s.tutorial.currentRepCounted && s.player.action == PlayerAction.IDLE) {
                    engine.onDodgeSwipe(-1f)
                    dodgedCurrentRep = true
                }
            } else {
                dodgedCurrentRep = false
            }
            engine.tick(1f / 60f)
        }
        assertTrue("Tutorial DODGE_SWIPE must show Boss 1 performing real UNBLOCKABLE_THRUST", sawRealUnblockable)
        assertEquals(com.example.game.model.TutorialStep.COMPLETE, engine.getSnapshot().tutorial.step)
        advance(engine, CombatEngine.TUTORIAL_COMPLETE_HOLD_SEC + 0.1f)
        val finished = engine.getSnapshot()
        assertEquals(ScreenMode.TITLE, finished.screenMode)
        assertTrue("Completing tutorial must mark tutorialCompleted = true", finished.tutorialCompleted)
    }

    @Test
    fun `boss anti-streak guarantees heavy jump crouch dodge attacks after consecutive sword combos`() {
        val engine = CombatEngine(initialBossDef = CrimsonRoninBoss)
        engine.startNewBattle()

        var consecutiveSwords = 0
        var maxConsecutiveSwords = 0
        val heavyActionsSeen = mutableSetOf<BossAction>()
        var lastRecordedAction: BossAction? = null
        var lastPatternRef: com.example.game.model.BossPattern? = null

        // Simulate extended Boss 1 duel keeping player alive & dodging/parrying neutrally so boss cycles many patterns
        for (f in 0 until 7200) {
            val s = engine.getSnapshot()
            if (s.screenMode != ScreenMode.PLAYING) break
            val b = s.boss
            val isAttackAction = b.action == BossAction.SWORD_COMBO ||
                b.action == BossAction.SKY_LEAP_SLAM ||
                b.action == BossAction.ARCANE_BEAM ||
                b.action == BossAction.UNBLOCKABLE_THRUST

            if (isAttackAction && (b.action != lastRecordedAction || b.activePattern !== lastPatternRef)) {
                lastRecordedAction = b.action
                lastPatternRef = b.activePattern
                if (b.action == BossAction.SWORD_COMBO) {
                    consecutiveSwords++
                    if (consecutiveSwords > maxConsecutiveSwords) maxConsecutiveSwords = consecutiveSwords
                } else {
                    consecutiveSwords = 0
                    heavyActionsSeen.add(b.action)
                }
            } else if (!isAttackAction) {
                lastRecordedAction = null
                lastPatternRef = null
            }

            // Auto-parry sword hits & dodge heavy attacks so the duel continues smoothly through many attacks
            if (s.pendingImpacts.isNotEmpty()) {
                engine.onParryInput()
            } else if (b.action == BossAction.UNBLOCKABLE_THRUST && s.player.action == PlayerAction.IDLE) {
                engine.onDodgeSwipe(-1f)
            } else if (s.beam.charging && s.player.action == PlayerAction.IDLE) {
                engine.onCrouchSwipe(hold = true)
            } else if (!s.beam.charging && !s.beam.active && s.player.crouchHeld) {
                engine.onSwipeRelease(com.example.game.model.ControlInput.SWIPE_DOWN)
            }
            engine.tick(1f / 60f)
        }

        assertTrue(
            "Boss 1 must NEVER exceed ${CombatEngine.MAX_CONSECUTIVE_SWORD_PATTERNS} consecutive sword combos (saw $maxConsecutiveSwords)",
            maxConsecutiveSwords <= CombatEngine.MAX_CONSECUTIVE_SWORD_PATTERNS
        )
        assertTrue(
            "Boss 1 must automatically mix all 3 heavy types (SKY_LEAP_SLAM, ARCANE_BEAM, UNBLOCKABLE_THRUST); saw $heavyActionsSeen",
            heavyActionsSeen.containsAll(
                setOf(BossAction.SKY_LEAP_SLAM, BossAction.ARCANE_BEAM, BossAction.UNBLOCKABLE_THRUST)
            )
        )
    }

    @Test
    fun `boss progression lock blocks locked bosses until previous boss is defeated sequentially`() {
        val engine = CombatEngine(enforceProgressionLock = true)
        assertEquals(1, engine.getSnapshot().unlockedBossCount)
        assertTrue(engine.isBossUnlocked(BossType.CRIMSON_RONIN))
        assertTrue(!engine.isBossUnlocked(BossType.WHITE_KUNOICHI))
        assertTrue(!engine.isBossUnlocked(BossType.MIND_READER))
        assertTrue(!engine.isBossUnlocked(BossType.CELESTIAL_ANGEL))
        assertTrue(!engine.isBossUnlocked(BossType.COSMIC_ENTITY))

        // Locked bosses cannot be selected or started
        engine.selectBoss(BossType.WHITE_KUNOICHI)
        assertEquals(BossType.CRIMSON_RONIN, engine.getSnapshot().bossType)
        engine.startBattleForBoss(BossType.COSMIC_ENTITY)
        assertEquals(ScreenMode.TITLE, engine.getSnapshot().screenMode)
        assertEquals(BossType.CRIMSON_RONIN, engine.getSnapshot().bossType)

        // Defeat Boss 1 (Karan) -> automatically unlocks Boss 2 (Yukina), Boss 3 stays locked!
        engine.startBattleForBoss(BossType.CRIMSON_RONIN)
        val dmgMethod = CombatEngine::class.java.getDeclaredMethod("applyDamageToBoss", Int::class.javaPrimitiveType, Boolean::class.javaPrimitiveType).apply { isAccessible = true }
        dmgMethod.invoke(engine, 2500, true) // triggers phase 2
        dmgMethod.invoke(engine, 2500, true) // triggers phase 3 frenzy
        dmgMethod.invoke(engine, 2500, true) // defeats Boss 1
        assertEquals(ScreenMode.VICTORY, engine.getSnapshot().screenMode)
        assertEquals(2, engine.getSnapshot().unlockedBossCount)
        assertTrue(engine.isBossUnlocked(BossType.WHITE_KUNOICHI))
        assertTrue(!engine.isBossUnlocked(BossType.MIND_READER))

        engine.returnToTitle()
        engine.selectBoss(BossType.WHITE_KUNOICHI)
        assertEquals(BossType.WHITE_KUNOICHI, engine.getSnapshot().bossType)
    }

    @Test
    fun `pre-boss warm cream intro counts down into live combat and supports tap skip`() {
        val engine = CombatEngine()
        engine.startBattleForBoss(BossType.CRIMSON_RONIN, showBossIntro = true)
        val intro = engine.getSnapshot()
        assertEquals(ScreenMode.BOSS_INTRO, intro.screenMode)
        assertEquals(1, intro.bossType.orderNumber)
        assertEquals(CombatEngine.BOSS_INTRO_DURATION_SEC, intro.bossIntroTimer, 0.01f)

        // Full countdown transitions smoothly into PLAYING
        advance(engine, CombatEngine.BOSS_INTRO_DURATION_SEC + 0.05f)
        assertEquals(ScreenMode.PLAYING, engine.getSnapshot().screenMode)

        // Tap skip works after minimum brief display hold
        engine.startBattleForBoss(BossType.WHITE_KUNOICHI, showBossIntro = true)
        assertEquals(ScreenMode.BOSS_INTRO, engine.getSnapshot().screenMode)
        assertEquals(2, engine.getSnapshot().bossType.orderNumber)
        advance(engine, CombatEngine.BOSS_INTRO_SKIP_MIN_ELAPSED_SEC + 0.05f)
        engine.skipBossIntro()
        assertEquals(ScreenMode.PLAYING, engine.getSnapshot().screenMode)
    }

    @Test
    fun `hard mode boosts boss HP, extends combos and attack durations, shortens waits, and keeps boss damage unchanged`() {
        val dmgMethod = CombatEngine::class.java.getDeclaredMethod("applyDamageToBoss", Int::class.javaPrimitiveType, Boolean::class.javaPrimitiveType).apply { isAccessible = true }

        // 1. Normal vs Hard Mode Boss HP (+40% more HP) and shorter initial attack cooldown
        val normalEngine = CombatEngine()
        normalEngine.startBattleForBoss(BossType.COSMIC_ENTITY)
        val normalCosmic = normalEngine.getSnapshot()

        val hardEngine = CombatEngine()
        hardEngine.setHardMode(true)
        hardEngine.startBattleForBoss(BossType.COSMIC_ENTITY)
        val hardCosmic = hardEngine.getSnapshot()

        assertTrue("Hard mode flag must be active in snapshot", hardCosmic.hardMode)
        assertEquals(
            "Hard mode must boost boss HP by +40%",
            (normalCosmic.boss.maxHp * CombatEngine.HARD_MODE_BOSS_HP_MULT).toInt(),
            hardCosmic.boss.maxHp
        )
        assertTrue(
            "Hard mode bosses must wait less before attacking",
            hardCosmic.boss.attackCooldown < normalCosmic.boss.attackCooldown
        )

        // 2. Extended sword combos (+2 hits: Cosmic 10 -> 12 hits) with IDENTICAL per-hit damage (no damage increase!)
        var hardComboHits: List<com.example.game.model.SwordHitSpec>? = null
        for (f in 0 until 240) {
            val s = hardEngine.getSnapshot()
            if (s.boss.action == BossAction.SWORD_COMBO) {
                hardComboHits = s.boss.activePattern?.hits
                break
            }
            hardEngine.tick(1f / 60f)
        }
        assertNotNull("Hard mode Cosmic Entity must start sword combo", hardComboHits)
        assertEquals("Hard mode Cosmic sword combo must extend from 10 to 12 hits", 12, hardComboHits!!.size)
        assertTrue("Hard mode must NOT increase sword hit damage (remains 10)", hardComboHits.all { it.damage == 10 })

        // 3. Hard mode Phase 4 Starfall lasts longer (32s) and Phase 5 Rift has more waves (16..20)
        val startStarfallMethod = CombatEngine::class.java.getDeclaredMethod("startCosmicStarfallPhase").apply { isAccessible = true }
        val startRiftMethod = CombatEngine::class.java.getDeclaredMethod("startCosmicRiftPhase5").apply { isAccessible = true }
        dmgMethod.invoke(hardEngine, 800, true) // Phase 2
        dmgMethod.invoke(hardEngine, 800, true) // Phase 3
        startStarfallMethod.invoke(hardEngine)  // Phase 4
        val hardP4 = hardEngine.getSnapshot()
        assertEquals(CombatEngine.HARD_MODE_STARFALL_DURATION_SEC, hardP4.cosmic.starfallDuration, 0.01f)

        startRiftMethod.invoke(hardEngine)      // Phase 5
        val hardP5 = hardEngine.getSnapshot()
        assertTrue(
            "Hard mode Phase 5 rift waves must be extended (16..20, got ${hardP5.cosmic.riftQueue.size})",
            hardP5.cosmic.riftQueue.size in CombatEngine.HARD_MODE_RIFT_MIN_WAVES..CombatEngine.HARD_MODE_RIFT_MAX_WAVES
        )

        // 4. Hard mode Boss 1 Frenzy extends to 125 hits
        val hardKaran = CombatEngine()
        hardKaran.setHardMode(true)
        hardKaran.startBattleForBoss(BossType.CRIMSON_RONIN)
        dmgMethod.invoke(hardKaran, 1100, true) // Phase 2
        dmgMethod.invoke(hardKaran, 950, true) // Phase 3 Frenzy
        assertEquals(CombatEngine.HARD_MODE_FRENZY_TOTAL_HITS, hardKaran.getSnapshot().boss.frenzyTotalHits)
    }

    @Test
    fun `localization auto-detects system locale and switches TR and EN cleanly without altering gameplay`() {
        assertEquals(
            com.example.game.i18n.GameLanguage.TR,
            com.example.game.i18n.GameLanguage.fromSystemLocale(java.util.Locale.forLanguageTag("tr-TR"))
        )
        assertEquals(
            com.example.game.i18n.GameLanguage.EN,
            com.example.game.i18n.GameLanguage.fromSystemLocale(java.util.Locale.US)
        )
        assertEquals(
            com.example.game.i18n.GameLanguage.EN,
            com.example.game.i18n.GameLanguage.fromSystemLocale(java.util.Locale.GERMANY)
        )

        val engine = CombatEngine(initialLanguage = com.example.game.i18n.GameLanguage.EN)
        assertEquals(com.example.game.i18n.GameLanguage.EN, engine.getSnapshot().language)
        assertEquals("CRIMSON RONIN", engine.getSnapshot().bossTitle)
        assertEquals("KARAN", engine.getSnapshot().bossName)

        engine.selectBoss(BossType.CELESTIAL_ANGEL)
        assertEquals("CELESTIAL ANGEL", engine.getSnapshot().bossTitle)
        assertEquals("SERAPH", engine.getSnapshot().bossName)

        engine.setLanguage(com.example.game.i18n.GameLanguage.TR)
        assertEquals(com.example.game.i18n.GameLanguage.TR, engine.getSnapshot().language)
        assertEquals("GÖK MELEĞİ", engine.getSnapshot().bossTitle)
        assertEquals("SERAF", engine.getSnapshot().bossName)

        engine.setLanguage(com.example.game.i18n.GameLanguage.EN)
        engine.startTutorial()
        engine.onParryInput()
        for (i in 0 until 20) {
            engine.tick(1f / 60f)
        }
        val tutSnap = engine.getSnapshot()
        assertTrue(
            "English tutorial early parry feedback must be in English (got '${tutSnap.tutorial.feedbackText}')",
            tutSnap.tutorial.feedbackText.contains("EARLY", ignoreCase = true)
        )
    }

    @Test
    fun `shockwaves cannot be dodged through left or right anywhere in the game and Cosmic Phase 3 uses shorter knockdown stun`() {
        val stateField = CombatEngine::class.java.getDeclaredField("state").apply { isAccessible = true }
        val dmgMethod = CombatEngine::class.java.getDeclaredMethod("applyDamageToBoss", Int::class.javaPrimitiveType, Boolean::class.javaPrimitiveType).apply { isAccessible = true }

        // 1. General game-wide check on Boss 1 (Crimson Ronin): swiping right directly into an approaching shockwave MUST hit!
        val boss1 = CombatEngine()
        boss1.startBattleForBoss(BossType.CRIMSON_RONIN)
        val b1Snap = boss1.getSnapshot()
        val waveBoss1 = com.example.game.model.Shockwave(
            id = 77701L,
            x = b1Snap.player.x + 55f,
            vx = -650f,
            width = 54f,
            height = 76f,
            life = 1.6f,
            maxLife = 1.6f
        )
        stateField.set(boss1, b1Snap.copy(shockwaves = listOf(waveBoss1)))
        val b1HpBefore = boss1.getSnapshot().player.hp
        boss1.onDodgeSwipe(1f) // Dodge RIGHT into approaching wave (has dodge iFrames!)
        assertTrue("Normal horizontal dodge grants iFramesTimer", boss1.getSnapshot().player.iFramesTimer > 0f)
        advance(boss1, 0.08f)
        val b1AfterDodge = boss1.getSnapshot()
        assertEquals("Shockwave must hit player even when dodging sideways", b1HpBefore - 25, b1AfterDodge.player.hp)
        assertEquals("Shockwave must still knock down player", PlayerAction.KNOCKDOWN_STUN, b1AfterDodge.player.action)
        assertEquals(
            "Boss 1 shockwave must keep standard knockdown stun duration",
            CombatEngine.KNOCKDOWN_STUN_DURATION_SEC,
            b1AfterDodge.player.actionDuration,
            0.01f
        )

        // 2. Jumping cleanly over a shockwave avoids all damage
        val jumpEng = CombatEngine()
        jumpEng.startBattleForBoss(BossType.CRIMSON_RONIN)
        jumpEng.onJumpSwipe()
        advance(jumpEng, 0.14f)
        val midAirSnap = jumpEng.getSnapshot()
        assertTrue("Hero must be high above wave height", midAirSnap.player.y > 90f)
        stateField.set(
            jumpEng,
            midAirSnap.copy(
                shockwaves = listOf(
                    com.example.game.model.Shockwave(
                        id = 77702L,
                        x = midAirSnap.player.x + 30f,
                        vx = -700f,
                        width = 54f,
                        height = 76f
                    )
                )
            )
        )
        advance(jumpEng, 0.12f)
        assertEquals("Jumping over shockwave must deal 0 damage", 100, jumpEng.getSnapshot().player.hp)

        // 3. Boss 5 Phase 3: shockwave ALSO cannot be dodged through sideways AND applies shorter Cosmic Phase 3 stun!
        assertTrue(
            "Cosmic Phase 3 knockdown stun must be shorter than default 0.84s",
            CombatEngine.COSMIC_PHASE3_KNOCKDOWN_STUN_SEC < CombatEngine.KNOCKDOWN_STUN_DURATION_SEC
        )
        val cosmic = CombatEngine()
        cosmic.startBattleForBoss(BossType.COSMIC_ENTITY)
        dmgMethod.invoke(cosmic, 520, true) // Phase 2
        dmgMethod.invoke(cosmic, 520, true) // Phase 3
        advance(cosmic, CombatEngine.COSMIC_GIANT_GROW_SEC + 0.15f)
        val cSnap = cosmic.getSnapshot()
        val waveCosmic = com.example.game.model.Shockwave(
            id = 77703L,
            x = cSnap.player.x + 65f,
            vx = -760f,
            width = 76f,
            height = 88f,
            life = 2.6f,
            maxLife = 2.6f
        )
        stateField.set(
            cosmic,
            cSnap.copy(
                player = cSnap.player.copy(hp = 100, y = 0f, action = PlayerAction.IDLE, iFramesTimer = 0f),
                shockwaves = listOf(waveCosmic)
            )
        )
        cosmic.onDodgeSwipe(1f) // Try to dash right through the Cosmic Phase 3 shockwave
        advance(cosmic, 0.08f)
        val cAfter = cosmic.getSnapshot()
        assertEquals("Cosmic Phase 3 shockwave must NOT be passable by sideways dodge", 75, cAfter.player.hp)
        assertEquals(PlayerAction.KNOCKDOWN_STUN, cAfter.player.action)
        assertEquals(
            "Cosmic Phase 3 must use shorter knockdown stun duration exclusively for Phase 3",
            CombatEngine.COSMIC_PHASE3_KNOCKDOWN_STUN_SEC,
            cAfter.player.actionDuration,
            0.01f
        )
    }

    @Test
    fun `boss 5 phase 3 giant sword finale before phase 4 has random 1 to 2_5s windups, cannot be dodged sideways, parries on reflex, tires out, and shrinks flying into phase 4`() {
        val dmgMethod = CombatEngine::class.java.getDeclaredMethod("applyDamageToBoss", Int::class.javaPrimitiveType, Boolean::class.javaPrimitiveType).apply { isAccessible = true }
        val stateField = CombatEngine::class.java.getDeclaredField("state").apply { isAccessible = true }

        fun triggerGiantSwordFinale(): CombatEngine {
            val e = CombatEngine()
            e.startBattleForBoss(BossType.COSMIC_ENTITY)
            dmgMethod.invoke(e, 520, true) // Phase 2
            dmgMethod.invoke(e, 520, true) // Phase 3
            advance(e, CombatEngine.COSMIC_GIANT_GROW_SEC + 0.10f)
            dmgMethod.invoke(e, 520, true) // Drops HP to Phase 4 threshold -> triggers Giant Sword Finale FIRST!
            return e
        }

        // 1. Triggering Phase 4 HP threshold starts COSMIC_GIANT_SWORD_FINALE instead of skipping straight to Phase 4!
        val engine = triggerGiantSwordFinale()
        val initSnap = engine.getSnapshot()
        assertEquals("Must still be Phase 3 during giant sword finale", 3, initSnap.boss.phase)
        assertEquals(BossAction.COSMIC_GIANT_SWORD_FINALE, initSnap.boss.action)
        assertEquals(com.example.game.model.CosmicGiantSwordStage.DRAW, initSnap.cosmic.giantSwordStage)

        // 2. Verify sideways dodge CANNOT avoid the giant sword strike (test on 1st strike)
        var testedSideDodgeHit = false
        var testedReflexParry = false
        var sawTiredStage = false
        var sawShrinkFlyStage = false
        var shrinkScaleMin = CombatEngine.COSMIC_GIANT_SCALE
        var shrinkMaxY = 0f
        var observedWindups: List<Float> = emptyList()

        for (f in 0 until 2400) {
            val s = engine.getSnapshot()
            if (s.boss.phase == 4 && s.boss.action == BossAction.COSMIC_STARFALL_HELL) break
            if (s.cosmic.giantSwordObservedWindups.size > observedWindups.size) {
                observedWindups = s.cosmic.giantSwordObservedWindups
            }
            if (s.player.hp < 60) {
                stateField.set(engine, s.copy(player = s.player.copy(hp = 100)))
            }
            when (s.cosmic.giantSwordStage) {
                com.example.game.model.CosmicGiantSwordStage.STRIKE -> {
                    if (!testedSideDodgeHit && s.cosmic.giantSwordStrikesDone == 0 && !s.cosmic.giantSwordHitEvaluated) {
                        val hpBefore = s.player.hp
                        engine.onDodgeSwipe(-1f) // Try to dodge sideways!
                        advance(engine, CombatEngine.COSMIC_GIANT_SWORD_STRIKE_SEC)
                        val after = engine.getSnapshot()
                        assertTrue(
                            "Swiping left/right MUST NOT evade the Phase 3 Giant Sword strike (before=$hpBefore, after=${after.player.hp})",
                            after.player.hp < hpBefore
                        )
                        testedSideDodgeHit = true
                        continue
                    } else if (!testedReflexParry && s.cosmic.giantSwordStrikesDone >= 1 && s.pendingImpacts.isNotEmpty()) {
                        val parriesBefore = s.stats.perfectParries
                        val hpBefore = s.player.hp
                        engine.onParryInput()
                        val after = engine.getSnapshot()
                        assertEquals("Reflex parry on Giant Sword must succeed", parriesBefore + 1, after.stats.perfectParries)
                        assertTrue("Reflex parry must prevent damage and heal +5 up to max", after.player.hp >= hpBefore)
                        assertTrue("Giant boss must recoil on parry", after.boss.parryRecoilTimer > 0f)
                        testedReflexParry = true
                    } else if (s.pendingImpacts.isNotEmpty()) {
                        engine.onParryInput()
                    }
                }
                com.example.game.model.CosmicGiantSwordStage.TIRED -> {
                    sawTiredStage = true
                }
                com.example.game.model.CosmicGiantSwordStage.SHRINK_FLY -> {
                    sawShrinkFlyStage = true
                    if (s.cosmic.giantScale < shrinkScaleMin) shrinkScaleMin = s.cosmic.giantScale
                    if (s.boss.y > shrinkMaxY) shrinkMaxY = s.boss.y
                }
                else -> {
                    if (s.pendingImpacts.isNotEmpty()) engine.onParryInput()
                }
            }
            engine.tick(1f / 60f)
        }

        assertTrue("Must test that sideways dodge gets hit by giant sword", testedSideDodgeHit)
        assertTrue("Must test that reflex parry cleanly blocks giant sword", testedReflexParry)
        assertTrue("Giant sword finale must enter TIRED exhaustion animation after strikes", sawTiredStage)
        assertTrue("Giant sword finale must shrink & fly upward before Phase 4", sawShrinkFlyStage)
        assertTrue("Boss must visibly shrink during SHRINK_FLY (minScale=$shrinkScaleMin)", shrinkScaleMin < 2.0f)
        assertTrue("Boss must fly upward during SHRINK_FLY (maxY=$shrinkMaxY)", shrinkMaxY > 400f)
        assertTrue("Must execute at least 4 giant sword strikes with random windups (got ${observedWindups.size})", observedWindups.size >= 4)
        assertTrue(
            "Every giant sword windup must be in 1.00..2.55s range (got $observedWindups)",
            observedWindups.all { it in CombatEngine.COSMIC_GIANT_SWORD_MIN_WINDUP_SEC..CombatEngine.COSMIC_GIANT_SWORD_MAX_WINDUP_SEC }
        )
        assertTrue(
            "Consecutive giant sword windups must vary randomly (got $observedWindups)",
            observedWindups.distinct().size >= 2
        )

        val p4 = engine.getSnapshot()
        assertEquals("After tired + shrink & fly, boss must enter Phase 4", 4, p4.boss.phase)
        assertEquals(BossAction.COSMIC_STARFALL_HELL, p4.boss.action)
        assertTrue("Phase 4 Starfall must be active", p4.cosmic.starfallActive)
        assertTrue("Boss must remain shrunk on entering Phase 4 (scale=${p4.cosmic.giantScale})", p4.cosmic.giantScale <= 1.25f)
    }

    @Test
    fun `boss 5 phase 5 quad portal climax opens 4 portals simultaneously, runs 15s zero-wait sequential relay, tires all 4, then drops main boss into 10s stagger`() {
        val startQuadMethod = CombatEngine::class.java.getDeclaredMethod("startCosmicQuadRiftClimax").apply { isAccessible = true }
        val startRiftMethod = CombatEngine::class.java.getDeclaredMethod("startCosmicRiftPhase5").apply { isAccessible = true }
        val stateField = CombatEngine::class.java.getDeclaredField("state").apply { isAccessible = true }

        val engine = CombatEngine()
        engine.startBattleForBoss(BossType.COSMIC_ENTITY)
        startRiftMethod.invoke(engine)
        advance(engine, 1.65f) // clear Phase 5 intro slow-mo
        startQuadMethod.invoke(engine)

        // 1. Verify 4 overhead ceiling portals open simultaneously & wait briefly
        val openSnap = engine.getSnapshot()
        assertEquals(com.example.game.model.CosmicQuadStage.OPENING_PORTALS, openSnap.cosmic.quadStage)
        assertEquals("Must open 4 portals for all 4 previous bosses", 4, openSnap.cosmic.quadFighters.size)
        assertEquals(
            "All 4 distinct previous bosses must be summoned",
            setOf(BossType.CRIMSON_RONIN, BossType.WHITE_KUNOICHI, BossType.MIND_READER, BossType.CELESTIAL_ANGEL),
            openSnap.cosmic.quadFighters.map { it.bossType }.toSet()
        )
        assertEquals(
            "All 4 portals must have distinct X coordinates in the air",
            4,
            openSnap.cosmic.quadFighters.map { it.portalX }.distinct().size
        )

        // Advance into DROPPING -> verify all 4 bosses drop together from ceiling
        advance(engine, CombatEngine.COSMIC_QUAD_PORTAL_WAIT_SEC + 0.15f)
        val dropSnap = engine.getSnapshot()
        assertEquals(com.example.game.model.CosmicQuadStage.DROPPING, dropSnap.cosmic.quadStage)
        assertTrue("All 4 bosses must drop simultaneously", dropSnap.cosmic.quadFighters.all { it.y > 0f && it.y < CombatEngine.COSMIC_RIFT_CEILING_Y })

        // Advance into ASSAULT_15S -> verify 15s of zero-wait sequential relay across ALL 4 bosses!
        advance(engine, CombatEngine.COSMIC_QUAD_DROP_SEC)
        val assaultStart = engine.getSnapshot()
        assertEquals(com.example.game.model.CosmicQuadStage.ASSAULT_15S, assaultStart.cosmic.quadStage)

        val attackersSeen = mutableSetOf<BossType>()
        var framesWithoutActiveAttacker = 0
        var quadParries = 0
        var sawAllTired = false
        var sawMainBossDropping = false
        var maxMainDropY = 0f

        for (f in 0 until 1500) {
            val s = engine.getSnapshot()
            if (!s.cosmic.riftActive && s.boss.action == BossAction.STAGGERED) break
            if (s.player.hp < 60) {
                stateField.set(engine, s.copy(player = s.player.copy(hp = 100)))
            }
            when (s.cosmic.quadStage) {
                com.example.game.model.CosmicQuadStage.ASSAULT_15S -> {
                    val active = s.cosmic.quadFighters.filter { it.isActiveAttacker }
                    if (active.size != 1) {
                        framesWithoutActiveAttacker++
                    } else {
                        attackersSeen.add(active.first().bossType)
                    }
                    if (s.pendingImpacts.isNotEmpty()) {
                        val beforeP = s.stats.perfectParries
                        engine.onParryInput()
                        if (engine.getSnapshot().stats.perfectParries > beforeP) quadParries++
                    }
                }
                com.example.game.model.CosmicQuadStage.ALL_TIRED -> {
                    sawAllTired = true
                    assertTrue(
                        "After 15s, ALL 4 bosses must be in tired state",
                        s.cosmic.quadFighters.size == 4 && s.cosmic.quadFighters.all { it.isTired && !it.isActiveAttacker }
                    )
                }
                com.example.game.model.CosmicQuadStage.MAIN_BOSS_DROP -> {
                    sawMainBossDropping = true
                    if (s.boss.y > maxMainDropY) maxMainDropY = s.boss.y
                }
                else -> Unit
            }
            engine.tick(1f / 60f)
        }

        assertEquals("Zero frames during 15s assault may have idle wait between bosses", 0, framesWithoutActiveAttacker)
        assertEquals(
            "All 4 bosses must take sequential turns attacking during the 15s relay",
            setOf(BossType.CRIMSON_RONIN, BossType.WHITE_KUNOICHI, BossType.MIND_READER, BossType.CELESTIAL_ANGEL),
            attackersSeen
        )
        assertTrue("Player must be able to parry sequential 4-boss relay attacks cleanly (parries=$quadParries)", quadParries >= 10)
        assertTrue("All 4 bosses must enter tired animation after 15 seconds", sawAllTired)
        assertTrue("Main boss Astralis must drop from the air after the 4 bosses tire out", sawMainBossDropping && maxMainDropY > 150f)

        val finale = engine.getSnapshot()
        assertTrue("Phase 5 rift must conclude after main boss drops", !finale.cosmic.riftActive)
        assertEquals("Main boss must land at ground y = 0", 0f, finale.boss.y, 0.01f)
        assertEquals("Main boss must enter classic STAGGERED state", BossAction.STAGGERED, finale.boss.action)
        assertEquals(
            "Main boss must stagger for the classic 10.0 seconds",
            CombatEngine.BOSS_ULTIMATE_STAGGER_SEC,
            finale.boss.actionDuration,
            0.01f
        )
    }

    @Test
    fun `boss 3 mind reader stays crouched alongside player while hold-to-crouch is held and stands up on release`() {
        val engine = CombatEngine()
        engine.startBattleForBoss(BossType.MIND_READER)
        advance(engine, CombatEngine.MIND_INTRO_THINK_SEC + 0.10f)
        assertEquals(BossAction.MIND_READ_STANCE, engine.getSnapshot().boss.action)

        engine.onCrouchSwipe(hold = true)
        advance(engine, 0.10f)
        assertEquals(PlayerAction.CROUCH, engine.getSnapshot().player.action)
        assertEquals(BossAction.MIND_MIRROR_CROUCH, engine.getSnapshot().boss.action)

        advance(engine, 1.10f)
        val stillHeld = engine.getSnapshot()
        assertEquals("Player must remain crouched while holding crouch", PlayerAction.CROUCH, stillHeld.player.action)
        assertTrue("Player crouchHeld flag must remain true", stillHeld.player.crouchHeld)
        assertEquals("Mind Reader must stay crouched alongside player", BossAction.MIND_MIRROR_CROUCH, stillHeld.boss.action)

        engine.onCrouchRelease()
        advance(engine, 0.20f)
        val afterRelease = engine.getSnapshot()
        assertEquals("Player must return to IDLE after releasing crouch", PlayerAction.IDLE, afterRelease.player.action)
        assertEquals("Mind Reader must return to MIND_READ_STANCE after release", BossAction.MIND_READ_STANCE, afterRelease.boss.action)
    }

    @Test
    fun `boss 5 phase 5 first portal enemy waits 1_5s before attacking while subsequent portal enemies attack immediately`() {
        val startRiftMethod = CombatEngine::class.java.getDeclaredMethod("startCosmicRiftPhase5").apply { isAccessible = true }
        val exitPullMethod = CombatEngine::class.java.getDeclaredMethod("beginCosmicRiftExitPull").apply { isAccessible = true }

        val engine = CombatEngine()
        engine.startBattleForBoss(BossType.COSMIC_ENTITY)
        startRiftMethod.invoke(engine)

        var reachedFirstWait = false
        for (f in 0 until 240) {
            val s = engine.getSnapshot()
            if (s.cosmic.riftWaveIndex == 0 && s.cosmic.riftStage == com.example.game.model.CosmicRiftStage.FIRST_WAVE_WAIT) {
                reachedFirstWait = true
                break
            }
            engine.tick(1f / 60f)
        }
        assertTrue("First Phase 5 portal enemy must enter FIRST_WAVE_WAIT upon landing", reachedFirstWait)

        val waitStart = engine.getSnapshot()
        assertEquals("First portal enemy must be grounded during 1.5s wait", 0f, waitStart.boss.y, 0.01f)
        assertEquals("Ceiling portal must remain open during 1.5s wait", 1f, waitStart.cosmic.riftPortalOpen, 0.01f)

        advance(engine, 1.10f)
        val midWait = engine.getSnapshot()
        assertEquals(com.example.game.model.CosmicRiftStage.FIRST_WAVE_WAIT, midWait.cosmic.riftStage)
        assertTrue("First portal enemy must not attack before 1.5s elapses", midWait.pendingImpacts.isEmpty())

        advance(engine, 0.65f)
        assertEquals(com.example.game.model.CosmicRiftStage.ACTIVE_ATTACK, engine.getSnapshot().cosmic.riftStage)

        exitPullMethod.invoke(engine)
        var sawWave1FirstWait = false
        var reachedWave1Active = false
        for (f in 0 until 180) {
            val s = engine.getSnapshot()
            if (s.cosmic.riftWaveIndex == 1 && s.cosmic.riftStage == com.example.game.model.CosmicRiftStage.FIRST_WAVE_WAIT) {
                sawWave1FirstWait = true
            }
            if (s.cosmic.riftWaveIndex == 1 && s.cosmic.riftStage == com.example.game.model.CosmicRiftStage.ACTIVE_ATTACK) {
                reachedWave1Active = true
                break
            }
            engine.tick(1f / 60f)
        }
        assertTrue("Subsequent portal enemies (wave 2+) must NOT wait 1.5s", !sawWave1FirstWait)
        assertTrue("Subsequent portal enemies (wave 2+) must launch ACTIVE_ATTACK immediately", reachedWave1Active)
    }
}
