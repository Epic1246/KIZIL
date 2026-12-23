package com.example

import com.example.game.boss.CrimsonRoninBoss
import com.example.game.engine.CombatEngine
import com.example.game.model.BossAction
import com.example.game.model.HitSubPhase
import com.example.game.model.PlayerAction
import com.example.game.model.StrikeTimingPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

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
        engine.selectStrikeTimingPreset(StrikeTimingPreset.BALANCED_ARC)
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

        // Wait until ~50ms BEFORE hit 2's impact point in the readable forward swing
        val hit2 = engine.getSnapshot().boss.activePattern!!.hits[1]
        val preset = engine.getSnapshot().strikeTimingPreset
        val impactTime = preset.swingDuration(hit2, 1) * preset.impactProgress
        guard = 0
        while (engine.getSnapshot().boss.hitSubTimer < (impactTime - 0.05f) && guard < 180) {
            engine.tick(1f / 60f)
            guard++
        }
        engine.onParryInput() // Early (+50ms) parry press!

        // Advance across hit 2 impact -> must trigger SLOWMO_COUNTER!
        advance(engine, 0.12f)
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
    fun `all four strike presets spend less time winding up than swinging forward`() {
        val sampleHit = CrimsonRoninBoss.patterns.first().hits.first()
        for (preset in StrikeTimingPreset.entries) {
            val windup = preset.windupDuration(sampleHit, phase = 1)
            val swing = preset.swingDuration(sampleHit, phase = 1)
            assertTrue(
                "${preset.label}: windup ($windup) should be shorter than swing ($swing)",
                windup < swing
            )
        }
    }
}
