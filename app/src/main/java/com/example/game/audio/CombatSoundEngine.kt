package com.example.game.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import com.example.R
import com.example.game.model.CombatSoundEvent
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import kotlin.random.Random

/**
 * Ultra-low-latency SoundPool audio engine backed by 24 space-efficient (165 KB total)
 * pre-rendered M4A realistic/visceral combat sound effects in res/raw/sfx_*.m4a.
 * Loads asynchronously off the UI thread to prevent cold-start stalls, applies subtle
 * organic pitch variation so repeated swings/clashes/kicks never sound mechanical,
 * and safely no-ops when constructed without Context in JVM unit tests.
 */
class CombatSoundEngine(context: Context? = null) {

    private val loaderExecutor = Executors.newSingleThreadExecutor()
    private val rng = Random(System.currentTimeMillis())
    private val soundIds = ConcurrentHashMap<Int, Int>()
    private val loadedIds = ConcurrentHashMap.newKeySet<Int>()

    @Volatile
    private var soundPool: SoundPool? = null

    @Volatile
    private var released = false

    init {
        val appCtx = context?.applicationContext
        if (appCtx != null) {
            loaderExecutor.execute {
                if (released) return@execute
                try {
                    val attrs = AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()

                    val pool = SoundPool.Builder()
                        .setMaxStreams(14)
                        .setAudioAttributes(attrs)
                        .build()

                    pool.setOnLoadCompleteListener { _, sampleId, status ->
                        if (status == 0) {
                            loadedIds.add(sampleId)
                        }
                    }

                    val rawResources = intArrayOf(
                        R.raw.sfx_player_swing,
                        R.raw.sfx_boss_swing,
                        R.raw.sfx_player_hit,
                        R.raw.sfx_parry_1,
                        R.raw.sfx_parry_2,
                        R.raw.sfx_parry_3,
                        R.raw.sfx_parry_4,
                        R.raw.sfx_frenzy_clash,
                        R.raw.sfx_frenzy_start,
                        R.raw.sfx_parry_whiff,
                        R.raw.sfx_slowmo_trigger,
                        R.raw.sfx_slowmo_finisher,
                        R.raw.sfx_unblockable_warn,
                        R.raw.sfx_shockwave_slam,
                        R.raw.sfx_beam_charge,
                        R.raw.sfx_beam_fire,
                        R.raw.sfx_beam_fire_long,
                        R.raw.sfx_player_hurt,
                        R.raw.sfx_dodge,
                        R.raw.sfx_jump,
                        R.raw.sfx_phase2_roar,
                        R.raw.sfx_clone_poof,
                        R.raw.sfx_clone_pop,
                        R.raw.sfx_flying_kick,
                        R.raw.sfx_angel_sword_cue,
                        R.raw.sfx_angel_flight_cue,
                        R.raw.sfx_angel_vanish,
                        R.raw.sfx_angel_updraft,
                        R.raw.sfx_cosmic_sword_swing,
                        R.raw.sfx_cosmic_grow,
                        R.raw.sfx_cosmic_rift
                    )

                    for (resId in rawResources) {
                        if (released) break
                        val sid = pool.load(appCtx, resId, 1)
                        if (sid > 0) {
                            soundIds[resId] = sid
                        }
                    }

                    if (released) {
                        pool.release()
                    } else {
                        soundPool = pool
                    }
                } catch (_: Throwable) {
                    // Gracefully ignore on headless/test environments without audio hardware
                }
            }
        }
    }

    fun play(event: CombatSoundEvent) {
        if (released) return
        val pool = soundPool ?: return

        val (resId, volume, rate, priority) = when (event) {
            CombatSoundEvent.PlayerSwing ->
                SoundSpec(R.raw.sfx_player_swing, 0.78f, jitter(1.00f, 0.06f), 1)
            CombatSoundEvent.BossSwing ->
                SoundSpec(R.raw.sfx_boss_swing, 0.86f, jitter(0.98f, 0.05f), 2)
            CombatSoundEvent.PlayerHit ->
                SoundSpec(R.raw.sfx_player_hit, 0.94f, jitter(1.00f, 0.05f), 3)
            is CombatSoundEvent.ParryClang -> when {
                event.chainIndex <= 1 -> SoundSpec(R.raw.sfx_parry_1, 0.95f, jitter(1.00f, 0.025f), 4)
                event.chainIndex == 2 -> SoundSpec(R.raw.sfx_parry_2, 0.97f, jitter(1.00f, 0.025f), 4)
                event.chainIndex == 3 -> SoundSpec(R.raw.sfx_parry_3, 0.99f, jitter(1.00f, 0.025f), 4)
                else -> SoundSpec(R.raw.sfx_parry_4, 1.00f, jitter(1.00f, 0.02f), 5)
            }
            is CombatSoundEvent.FrenzyClash -> {
                val climb = 0.94f + (event.hitNumber.coerceIn(0, 99) / 99f) * 0.44f
                SoundSpec(R.raw.sfx_frenzy_clash, 0.88f, jitter(climb, 0.03f).coerceIn(0.85f, 1.55f), 3)
            }
            CombatSoundEvent.FrenzyStart ->
                SoundSpec(R.raw.sfx_frenzy_start, 1.00f, 1.00f, 5)
            CombatSoundEvent.ParryWhiff ->
                SoundSpec(R.raw.sfx_parry_whiff, 0.65f, jitter(1.00f, 0.05f), 1)
            CombatSoundEvent.SlowMoTrigger ->
                SoundSpec(R.raw.sfx_slowmo_trigger, 0.98f, 1.00f, 5)
            CombatSoundEvent.SlowMoFinisher ->
                SoundSpec(R.raw.sfx_slowmo_finisher, 1.00f, 1.00f, 5)
            CombatSoundEvent.UnblockableWarning ->
                SoundSpec(R.raw.sfx_unblockable_warn, 0.98f, 1.00f, 5)
            CombatSoundEvent.ShockwaveSlam ->
                SoundSpec(R.raw.sfx_shockwave_slam, 0.98f, jitter(1.00f, 0.04f), 4)
            CombatSoundEvent.BeamCharge ->
                SoundSpec(R.raw.sfx_beam_charge, 0.86f, 1.00f, 3)
            CombatSoundEvent.BeamFire ->
                SoundSpec(R.raw.sfx_beam_fire, 0.96f, 1.00f, 4)
            CombatSoundEvent.BeamFireLong ->
                SoundSpec(R.raw.sfx_beam_fire_long, 0.98f, 1.00f, 4)
            CombatSoundEvent.PlayerHurt ->
                SoundSpec(R.raw.sfx_player_hurt, 0.96f, jitter(1.00f, 0.05f), 4)
            CombatSoundEvent.DodgeWhoosh ->
                SoundSpec(R.raw.sfx_dodge, 0.72f, jitter(1.00f, 0.06f), 1)
            CombatSoundEvent.JumpWhoosh ->
                SoundSpec(R.raw.sfx_jump, 0.88f, jitter(1.00f, 0.06f), 2)
            CombatSoundEvent.Phase2Roar ->
                SoundSpec(R.raw.sfx_phase2_roar, 1.00f, 1.00f, 5)
            CombatSoundEvent.ClonePoof ->
                SoundSpec(R.raw.sfx_clone_poof, 0.86f, jitter(1.00f, 0.06f), 3)
            CombatSoundEvent.ClonePop ->
                SoundSpec(R.raw.sfx_clone_pop, 0.42f, jitter(1.06f, 0.14f), 1)
            CombatSoundEvent.FlyingKickWhoosh ->
                SoundSpec(R.raw.sfx_flying_kick, 0.80f, jitter(1.00f, 0.08f), 2)
            CombatSoundEvent.AngelSwordCue ->
                SoundSpec(R.raw.sfx_angel_sword_cue, 0.98f, jitter(1.00f, 0.03f), 5)
            CombatSoundEvent.AngelFlightCue ->
                SoundSpec(R.raw.sfx_angel_flight_cue, 0.98f, jitter(1.00f, 0.03f), 5)
            CombatSoundEvent.AngelVanish ->
                SoundSpec(R.raw.sfx_angel_vanish, 1.00f, 1.00f, 5)
            CombatSoundEvent.AngelUpdraft ->
                SoundSpec(R.raw.sfx_angel_updraft, 1.00f, 1.00f, 5)
            CombatSoundEvent.CosmicSwordSwing ->
                SoundSpec(R.raw.sfx_cosmic_sword_swing, 0.96f, jitter(1.00f, 0.04f), 4)
            CombatSoundEvent.CosmicGiantGrow ->
                SoundSpec(R.raw.sfx_cosmic_grow, 1.00f, 1.00f, 5)
            CombatSoundEvent.CosmicGiantStomp ->
                SoundSpec(R.raw.sfx_shockwave_slam, 1.00f, jitter(0.68f, 0.04f), 5)
            CombatSoundEvent.CosmicMazeZap ->
                SoundSpec(R.raw.sfx_beam_fire, 0.98f, 1.38f, 5)
            CombatSoundEvent.CosmicRiftOpen ->
                SoundSpec(R.raw.sfx_cosmic_rift, 1.00f, jitter(1.00f, 0.04f), 5)
        }

        val sid = soundIds[resId] ?: return
        if (!loadedIds.contains(sid)) return

        try {
            pool.play(sid, volume, volume, priority, 0, rate.coerceIn(0.5f, 2.0f))
        } catch (_: Throwable) {
            // Safely ignore transient audio playback issues
        }
    }

    private fun jitter(base: Float, spread: Float): Float {
        return base + (rng.nextFloat() * 2f - 1f) * spread
    }

    fun release() {
        released = true
        loaderExecutor.shutdownNow()
        try {
            soundPool?.release()
        } catch (_: Throwable) {
        }
        soundPool = null
        soundIds.clear()
        loadedIds.clear()
    }

    private data class SoundSpec(
        val resId: Int,
        val volume: Float,
        val rate: Float,
        val priority: Int
    )
}
