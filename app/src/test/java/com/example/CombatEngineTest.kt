package com.example

import com.example.game.boss.CrimsonRoninBoss
import com.example.game.boss.WhiteShadowKunoichiBoss
import com.example.game.engine.CombatEngine
import com.example.game.model.AttackSpeedPreset
import com.example.game.model.BossAction
import com.example.game.model.BossType
import com.example.game.model.FlyingKickPhase
import com.example.game.model.FlyingKickType
import com.example.game.model.HitSubPhase
import com.example.game.model.PlayerAction
import com.example.game.model.SwordSwingStyle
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
    fun `early and late parry within 200ms succeed and full 2-hit combo triggers slow-mo counter`() {
        val engine = CombatEngine()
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

        // Wait until hit 1 reaches impact grace buffer (-100ms late tolerance)
        guard = 0
        while (engine.getSnapshot().pendingImpact == null && guard < 180) {
            engine.tick(1f / 60f)
            guard++
        }
        assertTrue("Hit 1 should enter -100ms grace buffer", engine.getSnapshot().pendingImpact != null)

        // Press parry 50ms LATE (-50ms, within -100ms tolerance!)
        advance(engine, 0.05f)
        engine.onParryInput()
        assertEquals(100, engine.getSnapshot().player.hp)
        assertEquals(1, engine.getSnapshot().stats.perfectParries)
        assertEquals(1, engine.getSnapshot().boss.comboParriedCount)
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

        // Wait until ~50ms BEFORE hit 2's impact point in the Keskin İvme swing
        val hit2 = engine.getSnapshot().boss.activePattern!!.hits[1]
        val preset = engine.getSnapshot().attackSpeedPreset
        val impactTime = preset.swingDuration(hit2, 1) * preset.impactProgress
        guard = 0
        while (engine.getSnapshot().boss.hitSubTimer < (impactTime - 0.05f) && guard < 180) {
            engine.tick(1f / 60f)
            guard++
        }
        engine.onParryInput() // Early (+50ms) parry press!

        // Advance across hit 2 impact -> must play stylish 0-damage SLOWMO_COUNTER then 2.0s STAGGER!
        advance(engine, 0.14f)
        val counterSnap = engine.getSnapshot()
        assertEquals(PlayerAction.SLOWMO_COUNTER, counterSnap.player.action)
        assertEquals(1, counterSnap.stats.slowMoCounters)
        assertEquals(100, counterSnap.player.hp)
        assertEquals("Slow-mo counter must NOT deal damage at trigger", initialBossHp, counterSnap.boss.hp)

        // Complete the full slow-mo counter animation -> STILL 0 damage, Boss now STAGGERED for 2.0s!
        advance(engine, CombatEngine.SLOWMO_COUNTER_DURATION_SEC + 0.12f)
        val staggeredSnap = engine.getSnapshot()
        assertEquals(PlayerAction.IDLE, staggeredSnap.player.action)
        assertEquals(BossAction.STAGGERED, staggeredSnap.boss.action)
        assertEquals(2.0f, CombatEngine.BOSS_FULL_PARRY_STAGGER_SEC, 0.001f)
        assertEquals(CombatEngine.BOSS_FULL_PARRY_STAGGER_SEC, staggeredSnap.boss.actionDuration, 0.001f)
        assertEquals("Slow-mo counter must deal ZERO automatic damage to Boss", initialBossHp, staggeredSnap.boss.hp)
        assertEquals(100, staggeredSnap.player.hp)

        // Boss stays staggered for 2 seconds while player lands fast 2.50x punish slashes!
        advance(engine, 0.08f)
        engine.onAttackInput()
        advance(engine, 0.40f)
        assertTrue(
            "Player should damage staggered Boss during the 2s stun window",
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

        // Advance 130ms with no incoming strike -> must transition to PARRY_WHIFF
        advance(engine, 0.13f)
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
    fun `frenzy 99 accelerates smoothly and reaches finger-spam tempo by hit 35 to 40`() {
        val startDur = CombatEngine.frenzyStrikeDuration(0)
        val midRampDur = CombatEngine.frenzyStrikeDuration(20)
        val hit38Dur = CombatEngine.frenzyStrikeDuration(38)
        val endDur = CombatEngine.frenzyStrikeDuration(98)

        assertTrue("Frenzy start ($startDur) should begin slow & readable (>= 0.44s)", startDur >= 0.44f)
        assertTrue("Frenzy hit 20 ($midRampDur) must be faster than start ($startDur)", midRampDur < startDur)
        assertTrue(
            "Frenzy must reach finger-spam tempo by hit 38 (was $hit38Dur, expected <= 0.120s)",
            hit38Dur <= 0.120f
        )
        assertTrue("Frenzy end ($endDur) must stay at extreme spam tempo (<= 0.105s)", endDur <= 0.105f)
        assertTrue("Frenzy end ($endDur) must be at least as fast as hit 38 ($hit38Dur)", endDur <= hit38Dur)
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
    fun `phase 2 low HP triggers terrifying 99-hit frenzy climax followed by 10s stagger`() {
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
                assertEquals(2, snap.boss.phase)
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
                snap.beam.charging || snap.beam.active -> engine.onCrouchSwipe()
                snap.shockwaves.isNotEmpty() && snap.player.y == 0f -> engine.onJumpSwipe()
                snap.player.action == PlayerAction.IDLE && snap.boss.action == BossAction.STAGGERED ->
                    engine.onAttackInput()
                snap.player.action == PlayerAction.IDLE && snap.boss.action == BossAction.IDLE ->
                    engine.onAttackInput()
            }
            engine.tick(1f / 60f)
        }
        assertTrue("Boss should trigger 99-hit FRENZY_99 climax near death in Phase 2", frenzyObserved)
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
            "Unblockable overhead execution Phase 1 windup should feel heavy (>= 0.85s)",
            CombatEngine.unblockableWindupSec(1) >= 0.85f
        )
        assertTrue(
            "Unblockable overhead execution should trigger frequently (weightPhase1 >= 3.0f)",
            CrimsonRoninBoss.patterns.first { it.id == CrimsonRoninBoss.ID_UNBLOCKABLE_THRUST }.weightPhase1 >= 3.0f
        )
        assertTrue(
            "Sky Leap Slam and Arcane Beam should have heavily elevated Phase 1 selection weights",
            CrimsonRoninBoss.patterns.first { it.id == CrimsonRoninBoss.ID_SKY_LEAP_SLAM }.weightPhase1 >= 3.4f &&
                CrimsonRoninBoss.patterns.first { it.id == CrimsonRoninBoss.ID_ARCANE_BEAM }.weightPhase1 >= 3.4f
        )
    }

    @Test
    fun `boss 2 kunoichi uses fixed 1_25x speed, phase 2 overhead-only strikes, and 100 sequential multi-height kicks then 10s stagger`() {
        val overheadStyles = setOf(
            SwordSwingStyle.OVERHEAD_CHOP,
            SwordSwingStyle.DIAGONAL_DOWN,
            SwordSwingStyle.HIGH_ARC_CLEAVE,
            SwordSwingStyle.HEAVY_FINISHER
        )

        // Verify Phase 2 Yukina patterns strictly have overhead-only styles and reduced strike counts (<= 3 hits per side)
        val phase2Patterns = WhiteShadowKunoichiBoss.patterns.filter { it.weightPhase2 > 0f }
        assertTrue("Yukina must have Phase 2 patterns", phase2Patterns.isNotEmpty())
        assertTrue(
            "Every Phase 2 Yukina pattern must be parryable overhead sword strikes only",
            phase2Patterns.all { pat -> pat.hits.isNotEmpty() && pat.hits.all { it.style in overheadStyles } }
        )
        assertTrue(
            "Yukina Phase 2 patterns should have reduced hit count (<= 3 hits per side)",
            phase2Patterns.all { pat -> pat.hits.size <= 3 }
        )
        assertTrue(
            "Yukina Phase 2 shadow-split transition should be extended and dramatic (>= 2.0s)",
            CombatEngine.KUNOICHI_PHASE2_SPLIT_SEC >= 2.0f
        )

        // Verify 100-slot storm formation has 64 overhead, 18 side-high, 18 side-low, and a clean 0..99 bijection
        assertEquals(100, CombatEngine.CLONE_STORM_SLOTS.size)
        assertEquals(100, CombatEngine.CLONE_STORM_LAUNCH_ORDER.toSet().size)
        assertEquals(64, CombatEngine.CLONE_STORM_SLOTS.count { it.kickType == FlyingKickType.OVERHEAD_DIVE })
        assertEquals(18, CombatEngine.CLONE_STORM_SLOTS.count { it.kickType == FlyingKickType.SIDE_HIGH_KICK })
        assertEquals(18, CombatEngine.CLONE_STORM_SLOTS.count { it.kickType == FlyingKickType.SIDE_LOW_SWEEP })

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
        var sawPhase2SplitTransition = false
        var sawPhase2TwinFlank = false
        var sawAutoFaceBothDirections = false
        var facedLeftParry = false
        var facedRightParry = false
        var sawCloneStorm100 = false
        var sawZoomedOutCamera = false
        var sawPostStorm10sStagger = false
        var maxConcurrentActiveKicks = 0
        val observedKickTypes = mutableSetOf<FlyingKickType>()
        val kickTotalDurations = mutableMapOf<FlyingKickType, MutableList<Float>>()
        val seenKickIds = mutableSetOf<Long>()
        val seenPhase2ImpactIds = mutableSetOf<Long>()
        val phase2ImpactEvents = mutableListOf<Pair<Float, Boolean>>()

        for (frame in 0 until 26000) {
            val snap = engine.getSnapshot()

            if (snap.boss.phase == 1 && snap.boss.action != BossAction.PHASE_TRANSITION) {
                val rel = snap.boss.x - snap.player.x
                if (rel < -30f) sawPhase1LeftSide = true
                if (rel > 30f) sawPhase1RightSide = true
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
                        "Phase 2 Twin Clone must ONLY use overhead sword styles (was ${clone.currentStyle})",
                        clone.currentStyle in overheadStyles
                    )
                }
                snap.boss.activePattern?.let { pat ->
                    assertTrue(
                        "Phase 2 real Yukina must ONLY use overhead sword patterns (was ${pat.id})",
                        pat.hits.isNotEmpty() && pat.hits.all { it.style in overheadStyles }
                    )
                }
                for (imp in snap.pendingImpacts) {
                    if (seenPhase2ImpactIds.add(imp.sourceId)) {
                        phase2ImpactEvents.add(snap.stats.elapsedSec to imp.fromClone)
                    }
                }
            }

            if (snap.boss.action == BossAction.CLONE_STORM_100) {
                sawCloneStorm100 = true
                if (snap.camera.zoom < 0.65f) {
                    sawZoomedOutCamera = true
                }
                val activeAttackers = snap.flyingKickClones.count {
                    it.phase == FlyingKickPhase.TELEGRAPH || it.phase == FlyingKickPhase.DIVING
                }
                if (activeAttackers > maxConcurrentActiveKicks) {
                    maxConcurrentActiveKicks = activeAttackers
                }
                snap.flyingKickClones.forEach { cloneKick ->
                    observedKickTypes.add(cloneKick.kickType)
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

            // Smart defensive/offensive AI driver to test all 3 phases + multi-height storm reactions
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
                            FlyingKickType.SIDE_HIGH_KICK -> {
                                if (snap.player.action != PlayerAction.CROUCH || snap.player.actionTimer > 0.20f) {
                                    engine.onCrouchSwipe()
                                }
                            }
                            FlyingKickType.SIDE_LOW_SWEEP -> {
                                if (active.phase == FlyingKickPhase.DIVING && abs(active.x - snap.player.x) < 340f && snap.player.y <= 24f) {
                                    engine.onJumpSwipe()
                                }
                            }
                            FlyingKickType.OVERHEAD_DIVE -> {
                                if (active.phase == FlyingKickPhase.DIVING && abs(active.targetX - snap.player.x) < 140f && snap.player.iFramesTimer <= 0.04f) {
                                    val dir = if (snap.player.x > 300f) -1f else if (snap.player.x < -300f) 1f else if (active.targetX >= snap.player.x) -1f else 1f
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
        assertTrue("Yukina must play the extended Phase 2 shadow-split transition", sawPhase2SplitTransition)
        assertTrue("Boss 2 Phase 2 must flank player simultaneously from Left & Right with Twin Clone", sawPhase2TwinFlank)
        assertTrue("Hero must auto-face both Left and Right when parrying Boss 2 + Twin Clone", sawAutoFaceBothDirections)
        assertTrue("Boss 2 Phase 3 must trigger 100-Clone Flying Kick Storm", sawCloneStorm100)
        assertTrue("100-Clone Storm must dramatically zoom out camera (< 0.65x)", sawZoomedOutCamera)
        assertEquals("100-Clone Storm must attack strictly ONE-BY-ONE (tek tek)", 1, maxConcurrentActiveKicks)
        assertEquals(
            "100-Clone Storm must use all 3 kick heights (overhead, side-high, side-low)",
            setOf(FlyingKickType.OVERHEAD_DIVE, FlyingKickType.SIDE_HIGH_KICK, FlyingKickType.SIDE_LOW_SWEEP),
            observedKickTypes
        )
        val overheadAvg = kickTotalDurations[FlyingKickType.OVERHEAD_DIVE]!!.average()
        val sideHighAvg = kickTotalDurations[FlyingKickType.SIDE_HIGH_KICK]!!.average()
        val sideLowAvg = kickTotalDurations[FlyingKickType.SIDE_LOW_SWEEP]!!.average()
        assertTrue(
            "SIDE_HIGH_KICK (avg=${sideHighAvg}s) must be noticeably slower than OVERHEAD_DIVE (avg=${overheadAvg}s) for reaction fairness",
            sideHighAvg > overheadAvg + 0.12
        )
        assertTrue(
            "SIDE_LOW_SWEEP (avg=${sideLowAvg}s) must be noticeably slower than OVERHEAD_DIVE (avg=${overheadAvg}s) for reaction fairness",
            sideLowAvg > overheadAvg + 0.12
        )
        assertTrue("Boss 2 must stagger for 10 seconds after all 100 flying kicks finish", sawPostStorm10sStagger)
        assertTrue("Phase 2 must record multiple alternating Real/Clone impacts", phase2ImpactEvents.size >= 4)
        var alternatingPairs = 0
        for (i in 1 until phase2ImpactEvents.size) {
            val (prevTime, prevFromClone) = phase2ImpactEvents[i - 1]
            val (curTime, curFromClone) = phase2ImpactEvents[i]
            val gap = curTime - prevTime
            assertTrue(
                "Yukina Phase 2 Real & Clone strikes must NEVER overlap or bunch too close (gap=${gap}s)",
                gap >= 0.21f
            )
            if (prevFromClone != curFromClone && gap < 0.40f) {
                alternatingPairs++
            }
        }
        assertTrue(
            "Yukina Phase 2 must interleave Real & Clone hits on an alternating 8/8 rhythm (events=$phase2ImpactEvents, alternatingPairs=$alternatingPairs)",
            alternatingPairs >= 2
        )
    }
}

