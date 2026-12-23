package com.example

import com.example.game.engine.CombatEngine
import com.example.game.model.BossAction
import com.example.game.model.HitSubPhase
import com.example.game.model.PlayerAction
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
    fun `early parry within 100ms succeeds and full 2-hit combo triggers slow-mo counter`() {
        val engine = CombatEngine()
        engine.startNewBattle()

        // Step until Boss initiates opening 2-hit Twin Cross sword combo
        var guard = 0
        while (engine.getSnapshot().boss.action != BossAction.SWORD_COMBO && guard < 300) {
            engine.tick(1f / 60f)
            guard++
        }
        assertEquals(BossAction.SWORD_COMBO, engine.getSnapshot().boss.action)
        val initialBossHp = engine.getSnapshot().boss.hp

        // Wait until hit 1 reaches impact grace buffer (or right before active)
        guard = 0
        while (engine.getSnapshot().pendingImpact == null && guard < 120) {
            engine.tick(1f / 60f)
            guard++
        }
        assertTrue("Hit 1 should enter -100ms grace buffer", engine.getSnapshot().pendingImpact != null)

        // Press parry 50ms LATE (-50ms, well within -100ms tolerance!)
        advance(engine, 0.05f)
        engine.onParryInput()
        assertEquals(100, engine.getSnapshot().player.hp)
        assertEquals(1, engine.getSnapshot().stats.perfectParries)
        assertEquals(1, engine.getSnapshot().boss.comboParriedCount)

        // Advance through hitstop and wait for hit 2 windup to finish, then press parry ~60ms EARLY (+60ms)
        guard = 0
        while (engine.getSnapshot().boss.currentHitIndex < 1 && guard < 120) {
            engine.tick(1f / 60f)
            guard++
        }
        assertEquals(1, engine.getSnapshot().boss.currentHitIndex)

        // Wait until hit 2 is ~60ms before active impact
        guard = 0
        while (engine.getSnapshot().boss.hitSubPhase == HitSubPhase.WINDUP &&
            engine.getSnapshot().boss.hitSubTimer < 0.37f && guard < 120
        ) {
            engine.tick(1f / 60f)
            guard++
        }
        engine.onParryInput() // Early (+100ms) parry press!

        // Advance slightly into hit 2 impact -> should trigger SLOWMO_COUNTER!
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
    fun `long jump achieves high arc and extended hangtime`() {
        val engine = CombatEngine()
        engine.startNewBattle()

        engine.onJumpSwipe()
        assertEquals(PlayerAction.JUMP, engine.getSnapshot().player.action)

        var maxY = 0f
        var airTime = 0f
        repeat(90) {
            engine.tick(1f / 60f)
            val y = engine.getSnapshot().player.y
            if (y > maxY) maxY = y
            if (y > 0f) airTime += 1f / 60f
        }
        assertTrue("Jump peak height ($maxY) should comfortably clear 76u shockwave", maxY > 210f)
        assertTrue("Jump hangtime ($airTime) should feel long and airy", airTime > 0.95f)
    }
}
