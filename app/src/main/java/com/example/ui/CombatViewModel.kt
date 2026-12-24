package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.example.game.audio.CombatSoundEngine
import com.example.game.engine.CombatEngine
import com.example.game.model.AttackSpeedPreset
import com.example.game.model.BossType
import com.example.game.model.CombatSnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class CombatViewModel(application: Application) : AndroidViewModel(application) {

    private val soundEngine = CombatSoundEngine(application.applicationContext)
    private val engine = CombatEngine(
        onSoundEvent = { event -> soundEngine.play(event) }
    )

    private val _snapshot = MutableStateFlow(engine.getSnapshot())
    val snapshot: StateFlow<CombatSnapshot> = _snapshot.asStateFlow()

    fun tick(dtSeconds: Float) {
        engine.tick(dtSeconds)
        _snapshot.value = engine.getSnapshot()
    }

    fun selectAttackSpeedPreset(preset: AttackSpeedPreset) {
        engine.selectAttackSpeedPreset(preset)
        _snapshot.value = engine.getSnapshot()
    }

    fun selectBoss(bossType: BossType) {
        engine.selectBoss(bossType)
        _snapshot.value = engine.getSnapshot()
    }

    fun startBattle() {
        engine.startNewBattle()
        _snapshot.value = engine.getSnapshot()
    }

    fun startBattleForBoss(bossType: BossType) {
        engine.startBattleForBoss(bossType)
        _snapshot.value = engine.getSnapshot()
    }

    fun returnToTitle() {
        engine.returnToTitle()
        _snapshot.value = engine.getSnapshot()
    }

    fun togglePause() {
        engine.togglePause()
        _snapshot.value = engine.getSnapshot()
    }

    fun toggleSound() {
        engine.toggleSound()
        _snapshot.value = engine.getSnapshot()
    }

    fun onParryTap(latencyCompensationSec: Float) {
        engine.onParryInput(latencyCompensationSec)
        _snapshot.value = engine.getSnapshot()
    }

    fun onAttackTap() {
        engine.onAttackInput()
        _snapshot.value = engine.getSnapshot()
    }

    fun onJumpSwipe() {
        engine.onJumpSwipe()
        _snapshot.value = engine.getSnapshot()
    }

    fun onCrouchSwipe() {
        engine.onCrouchSwipe()
        _snapshot.value = engine.getSnapshot()
    }

    fun onDodgeLeft() {
        engine.onDodgeSwipe(-1f)
        _snapshot.value = engine.getSnapshot()
    }

    fun onDodgeRight() {
        engine.onDodgeSwipe(1f)
        _snapshot.value = engine.getSnapshot()
    }

    override fun onCleared() {
        super.onCleared()
        soundEngine.release()
    }
}
