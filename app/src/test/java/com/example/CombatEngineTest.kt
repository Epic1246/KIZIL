package com.example

import com.example.game.boss.CrimsonRoninBoss
import com.example.game.engine.CombatEngine
import com.example.game.model.AttackSpeedPreset
import com.example.game.model.BossAction
import com.example.game.model.HitSubPhase
import com.example.game.model.PlayerAction
import org.junit.Assert.assertEquals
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
        engine.selectAttackSpeedPreset(AttackSpeedPreset.FAST)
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

        // Advance across hit 2 impact -> must trigger SLOWMO_COUNTER!
        advance(engine, 0.14f)
        assertEquals(PlayerAction.SLOWMO_COUNTER, engine.getSnapshot().player.action)
        assertTrue("Time scale should be slow motion", engine.getSnapshot().timeScale < 0.35f)
        assertEquals(1, engine.getSnapshot().stats.slowMoCounters)

        // Let Slow-Mo counter finish and confirm massive damage dealt to boss
        advance(engine, 1.6f)
        assertTrue(
            "Slow-mo counter should deal massive damage to boss",
            engine.getSnapshot().boss.hp <= initialBossHp - 130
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
        assertTrue("Player should have taken damage from unblocked strike", hpAfterHit < 100)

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
    fun `frenzy 99 accelerates smoothly from readable start to finger-spam tempo`() {
        val startDur = CombatEngine.frenzyStrikeDuration(0)
        val midDur = CombatEngine.frenzyStrikeDuration(50)
        val endDur = CombatEngine.frenzyStrikeDuration(98)

        assertTrue("Frenzy start ($startDur) should begin slow & readable (>= 0.44s)", startDur >= 0.44f)
        assertTrue("Frenzy mid ($midDur) must be faster than start ($startDur)", midDur < startDur)
        assertTrue("Frenzy end ($endDur) must reach finger-spam tempo (<= 0.115s)", endDur <= 0.115f)
        assertTrue("Frenzy end ($endDur) must be faster than mid ($midDur)", endDur < midDur)
    }

    @Test
    fun `phase 2 low HP triggers terrifying 99-hit frenzy climax`() {
        val engine = CombatEngine()
        engine.selectAttackSpeedPreset(AttackSpeedPreset.VERY_FAST)
        engine.startNewBattle()

        var frenzyObserved = false
        for (frame in 0 until 6000) {
            val snap = engine.getSnapshot()
            if (snap.boss.action == BossAction.FRENZY_99) {
                frenzyObserved = true
                assertEquals(99, snap.boss.frenzyTotalHits)
                assertEquals(2, snap.boss.phase)
                break
            }
            // Play defensively + counter aggressively to push Boss down into <= 22% HP
            when {
                snap.pendingImpact != null -> engine.onParryInput()
                snap.boss.action == BossAction.UNBLOCKABLE_THRUST && snap.boss.dangerWarningAlpha > 0.2f ->
                    engine.onDodgeSwipe(-1f)
                snap.beam.charging || snap.beam.active -> engine.onCrouchSwipe()
                snap.shockwaves.isNotEmpty() && snap.player.y == 0f -> engine.onJumpSwipe()
                snap.player.action == PlayerAction.IDLE -> engine.onAttackInput()
            }
            engine.tick(1f / 60f)
        }
        assertTrue("Boss should trigger 99-hit FRENZY_99 climax near death in Phase 2", frenzyObserved)
    }
}
