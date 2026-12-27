package com.example.ui

import android.app.Application
import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.AndroidViewModel
import com.example.game.audio.CombatSoundEngine
import com.example.game.engine.CombatEngine
import com.example.game.i18n.GameLanguage
import com.example.game.model.AttackSpeedPreset
import com.example.game.model.BossAction
import com.example.game.model.BossType
import com.example.game.model.CombatSnapshot
import com.example.game.model.CombatStats
import com.example.game.model.ScreenMode
import com.example.game.model.TutorialStep
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.roundToInt

/**
 * Lightweight, diff-friendly HUD slice derived from [CombatSnapshot].
 * Only changes when actual UI-visible values change (HP, phase, counters, banners, menus),
 * preventing 60-120 FPS full-tree Compose recompositions during combat while the Canvas
 * reads [CombatViewModel.snapshotState] strictly in the Draw phase.
 */
@Immutable
data class CombatHudState(
    val screenMode: ScreenMode,
    val bossType: BossType,
    val bossTitle: String,
    val bossName: String,
    val bossTotalPhases: Int,
    val bossPhase2ThresholdRatio: Float,
    val bossPhase3ThresholdRatio: Float?,
    val bossPhase4ThresholdRatio: Float?,
    val bossPhase5ThresholdRatio: Float?,
    val playerHp: Int,
    val playerMaxHp: Int,
    val playerHealGlow: Boolean,
    val bossHp: Int,
    val bossMaxHp: Int,
    val bossPhase: Int,
    val bossAction: BossAction,
    val twinCloneActive: Boolean,
    val phaseBannerVisible: Boolean,
    val phaseBannerTitle: String,
    val phaseBannerSubtitle: String,
    val controlHintStep: Int, // 0..20 quantized to avoid 60Hz recomposition during 2s fade
    val soundEnabled: Boolean,
    val cloneStormIntroActive: Boolean,
    val cloneStormMaterializedCount: Int,
    val cloneStormCompletedCount: Int,
    val cloneStormTotal: Int,
    val frenzyIntroActive: Boolean,
    val frenzyHitIndex: Int,
    val frenzyTotalHits: Int,
    val frenzyUrgencyTier: Int,
    val frenzyBossOnRight: Boolean,
    val showComboBadge: Boolean,
    val showStaggerBadge: Boolean,
    val hasCallouts: Boolean,
    val mindControlActive: Boolean,
    val mindControlHitsCompleted: Int,
    val mindAttackLagPct: Int,
    val mindMovementLagPct: Int,
    val mindHitsTaken: Int,
    val mindHitsRequired: Int,
    val angelInvisible: Boolean,
    val angelCloudArenaActive: Boolean,
    val cosmicStarfallActive: Boolean,
    val cosmicRiftActive: Boolean,
    val cosmicRiftWaveIndex: Int,
    val cosmicRiftWaveTotal: Int,
    val cosmicQuadActive: Boolean,
    val cosmicQuadRemainingSec: Int,
    val unlockedBossCount: Int,
    val tutorialCompleted: Boolean,
    val tutorialStep: TutorialStep,
    val tutorialProgress: Int,
    val tutorialTarget: Int,
    val tutorialFeedbackText: String,
    val tutorialFeedbackIsError: Boolean,
    val hardMode: Boolean,
    val language: GameLanguage,
    val resultStats: CombatStats?
) {
    val controlHintAlpha: Float get() = controlHintStep / 20f

    companion object {
        fun from(s: CombatSnapshot): CombatHudState {
            val b = s.boss
            val p = s.player
            val m = s.mindReader
            val a = s.angel
            val c = s.cosmic
            val tut = s.tutorial
            val isPlaying = s.screenMode == ScreenMode.PLAYING
            val isResult = s.screenMode == ScreenMode.VICTORY || s.screenMode == ScreenMode.DEFEAT
            val urgency = when {
                b.frenzyIntroActive -> 0
                b.frenzyCurrentStrikeDur < 0.145f -> 3
                b.frenzyCurrentStrikeDur < 0.26f -> 2
                else -> 1
            }
            val atkPct = (((m.attackLagSec / CombatEngine.MIND_ATTACK_LAG_TARGET_SEC).coerceIn(0f, 1f) * 20f).roundToInt() * 5).coerceIn(0, 100)
            val movPct = (((m.movementLagSec / CombatEngine.MIND_MOVEMENT_LAG_TARGET_SEC).coerceIn(0f, 1f) * 20f).roundToInt() * 5).coerceIn(0, 100)
            return CombatHudState(
                screenMode = s.screenMode,
                bossType = s.bossType,
                bossTitle = s.bossTitle,
                bossName = s.bossName,
                bossTotalPhases = s.bossTotalPhases,
                bossPhase2ThresholdRatio = s.bossPhase2ThresholdRatio,
                bossPhase3ThresholdRatio = s.bossPhase3ThresholdRatio,
                bossPhase4ThresholdRatio = s.bossPhase4ThresholdRatio,
                bossPhase5ThresholdRatio = s.bossPhase5ThresholdRatio,
                playerHp = p.hp,
                playerMaxHp = p.maxHp,
                playerHealGlow = p.healFlashTimer > 0.05f,
                bossHp = b.hp,
                bossMaxHp = b.maxHp,
                bossPhase = b.phase,
                bossAction = b.action,
                twinCloneActive = isPlaying && s.twinClone?.active == true,
                phaseBannerVisible = isPlaying && s.phase2BannerTimer > 0f,
                phaseBannerTitle = s.phaseBannerTitle,
                phaseBannerSubtitle = s.phaseBannerSubtitle,
                controlHintStep = (s.controlHintAlpha.coerceIn(0f, 1f) * 20f).roundToInt(),
                soundEnabled = s.soundEnabled,
                cloneStormIntroActive = s.cloneStormIntroActive,
                cloneStormMaterializedCount = s.cloneStormMaterializedCount,
                cloneStormCompletedCount = s.cloneStormCompletedCount,
                cloneStormTotal = s.cloneStormTotal,
                frenzyIntroActive = b.frenzyIntroActive,
                frenzyHitIndex = b.frenzyHitIndex,
                frenzyTotalHits = b.frenzyTotalHits,
                frenzyUrgencyTier = urgency,
                frenzyBossOnRight = b.x >= p.x,
                showComboBadge = false,
                showStaggerBadge = false,
                hasCallouts = isPlaying && s.callouts.isNotEmpty(),
                mindControlActive = isPlaying && s.bossType == BossType.MIND_READER && m.mindControlActive,
                mindControlHitsCompleted = m.mindControlHitsCompleted,
                mindAttackLagPct = atkPct,
                mindMovementLagPct = movPct,
                mindHitsTaken = m.hitsTakenSinceReplay,
                mindHitsRequired = m.hitsRequiredForReplay,
                angelInvisible = isPlaying && s.bossType == BossType.CELESTIAL_ANGEL && a.invisible,
                angelCloudArenaActive = isPlaying && s.bossType == BossType.CELESTIAL_ANGEL && a.cloudArenaActive,
                cosmicStarfallActive = isPlaying && s.bossType == BossType.COSMIC_ENTITY && c.starfallActive,
                cosmicRiftActive = isPlaying && s.bossType == BossType.COSMIC_ENTITY && c.riftActive,
                cosmicRiftWaveIndex = c.riftWaveIndex,
                cosmicRiftWaveTotal = c.riftQueue.size,
                cosmicQuadActive = isPlaying && s.bossType == BossType.COSMIC_ENTITY && c.riftActive && c.quadStage == com.example.game.model.CosmicQuadStage.ASSAULT_15S,
                cosmicQuadRemainingSec = kotlin.math.ceil((c.quadAssaultDuration - c.quadAssaultTimer).coerceAtLeast(0f)).toInt(),
                unlockedBossCount = s.unlockedBossCount,
                tutorialCompleted = s.tutorialCompleted,
                tutorialStep = tut.step,
                tutorialProgress = tut.stepProgress,
                tutorialTarget = tut.stepTarget,
                tutorialFeedbackText = tut.feedbackText,
                tutorialFeedbackIsError = tut.feedbackIsError,
                hardMode = s.hardMode,
                language = s.language,
                resultStats = if (isResult) s.stats else null
            )
        }
    }
}

class CombatViewModel(application: Application) : AndroidViewModel(application) {

    companion object {
        private const val PREFS_NAME = "kizil_kilic_progress"
        private const val KEY_UNLOCKED_BOSS_COUNT = "unlocked_boss_count"
        private const val KEY_TUTORIAL_COMPLETED = "tutorial_completed"
        private const val KEY_HARD_MODE = "hard_mode_enabled"
        private const val KEY_LANGUAGE = "app_language"
    }

    private val prefs = application.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private var persistedUnlockedCount: Int = prefs.getInt(KEY_UNLOCKED_BOSS_COUNT, 1).coerceIn(1, BossType.entries.size)
    private var persistedTutorialDone: Boolean = prefs.getBoolean(KEY_TUTORIAL_COMPLETED, false)
    private var persistedHardMode: Boolean = prefs.getBoolean(KEY_HARD_MODE, false)
    private var persistedLanguage: GameLanguage =
        GameLanguage.fromCode(prefs.getString(KEY_LANGUAGE, null)) ?: GameLanguage.fromSystemLocale()

    private val soundEngine = CombatSoundEngine(application.applicationContext)
    private val engine = CombatEngine(
        onSoundEvent = { event -> soundEngine.play(event) },
        enforceProgressionLock = true,
        initialLanguage = persistedLanguage
    ).apply {
        configureProgression(
            unlockedCount = persistedUnlockedCount,
            tutorialDone = persistedTutorialDone
        )
        setHardMode(persistedHardMode)
        // First-time players immediately start with the fast aesthetic practice tutorial on the cream menu backdrop!
        if (!persistedTutorialDone) {
            startTutorial()
        }
    }

    private val initialSnapshot = engine.getSnapshot()

    // Compose snapshot state read strictly in Canvas Draw phase (zero parent recomposition!)
    private val _snapshotState = mutableStateOf(initialSnapshot)
    val snapshotState: State<CombatSnapshot> = _snapshotState

    // Diff-filtered HUD state so Compose UI only recomposes when actual HUD data changes
    private val _hudState = MutableStateFlow(CombatHudState.from(initialSnapshot))
    val hudState: StateFlow<CombatHudState> = _hudState.asStateFlow()

    // Full StateFlow preserved for compatibility
    private val _snapshot = MutableStateFlow(initialSnapshot)
    val snapshot: StateFlow<CombatSnapshot> = _snapshot.asStateFlow()

    private fun persistProgressionIfNeeded(next: CombatSnapshot) {
        if (next.unlockedBossCount != persistedUnlockedCount ||
            next.tutorialCompleted != persistedTutorialDone ||
            next.hardMode != persistedHardMode
        ) {
            persistedUnlockedCount = next.unlockedBossCount
            persistedTutorialDone = next.tutorialCompleted
            persistedHardMode = next.hardMode
            prefs.edit()
                .putInt(KEY_UNLOCKED_BOSS_COUNT, persistedUnlockedCount)
                .putBoolean(KEY_TUTORIAL_COMPLETED, persistedTutorialDone)
                .putBoolean(KEY_HARD_MODE, persistedHardMode)
                .apply()
        }
    }

    private fun publish() {
        val next = engine.getSnapshot()
        persistProgressionIfNeeded(next)
        _snapshotState.value = next
        _snapshot.value = next
        val nextHud = CombatHudState.from(next)
        if (_hudState.value != nextHud) {
            _hudState.value = nextHud
        }
    }

    fun tick(dtSeconds: Float) {
        engine.tick(dtSeconds)
        publish()
    }

    fun selectAttackSpeedPreset(preset: AttackSpeedPreset) {
        engine.selectAttackSpeedPreset(preset)
        publish()
    }

    fun selectBoss(bossType: BossType) {
        engine.selectBoss(bossType)
        publish()
    }

    fun startBattle() {
        engine.startNewBattle(showBossIntro = true)
        publish()
    }

    fun startBattleForBoss(bossType: BossType) {
        engine.startBattleForBoss(bossType, showBossIntro = true)
        publish()
    }

    fun skipBossIntro() {
        engine.skipBossIntro()
        publish()
    }

    fun startTutorial() {
        engine.startTutorial()
        publish()
    }

    fun skipTutorial() {
        engine.skipTutorial()
        publish()
    }

    fun returnToTitle() {
        engine.returnToTitle()
        publish()
    }

    fun togglePause() {
        engine.togglePause()
        publish()
    }

    fun toggleSound() {
        engine.toggleSound()
        publish()
    }

    fun toggleHardMode() {
        engine.toggleHardMode()
        publish()
    }

    fun setLanguage(language: GameLanguage) {
        persistedLanguage = language
        prefs.edit().putString(KEY_LANGUAGE, language.code).apply()
        engine.setLanguage(language)
        publish()
    }

    fun onParryTap(latencyCompensationSec: Float) {
        engine.onParryInput(latencyCompensationSec)
        publish()
    }

    fun onAttackTap() {
        engine.onAttackInput()
        publish()
    }

    fun onJumpSwipe(hold: Boolean = false) {
        engine.onJumpSwipe(hold = hold)
        publish()
    }

    fun onCrouchSwipe(hold: Boolean = false) {
        engine.onCrouchSwipe(hold = hold)
        publish()
    }

    fun onDodgeLeft(hold: Boolean = false) {
        engine.onDodgeSwipe(-1f, hold = hold)
        publish()
    }

    fun onDodgeRight(hold: Boolean = false) {
        engine.onDodgeSwipe(1f, hold = hold)
        publish()
    }

    fun onSwipeRelease(input: com.example.game.model.ControlInput) {
        engine.onSwipeRelease(input)
        publish()
    }

    override fun onCleared() {
        super.onCleared()
        soundEngine.release()
    }
}
