package com.example.game.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.example.game.model.CombatSoundEvent
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * High-fidelity 44.1 kHz multi-channel procedural PCM audio synthesizer:
 * - Fast metallic ringing katana & nodachi slashes
 * - Multi-layered resonant Sekiro-style steel-on-steel parry clangs
 * - Ultra-responsive 10-hits/sec 99-hit frenzy clash symphony
 * - Extended roaring arcane beam & ominous unblockable bell
 */
class CombatSoundEngine {

    private val sampleRate = 44100
    private val executor = Executors.newFixedThreadPool(8)
    private val activeTracks = AtomicInteger(0)
    private val rng = Random(42)

    private val swingBuf = synthesizeMetallicSwing(
        durationSec = 0.095f,
        whooshStart = 1800f,
        whooshEnd = 520f,
        ringFreqs = floatArrayOf(3180f, 4960f, 7240f),
        vol = 0.42f
    )
    private val bossSwingBuf = synthesizeMetallicSwing(
        durationSec = 0.135f,
        whooshStart = 1280f,
        whooshEnd = 340f,
        ringFreqs = floatArrayOf(2160f, 3520f, 5480f),
        vol = 0.48f
    )
    private val hitBuf = synthesizeSteelHit(0.135f, 0.62f)
    private val parry1Buf = synthesizeParryClang(1.000f, 0.34f, isRapid = false)
    private val parry2Buf = synthesizeParryClang(1.122f, 0.34f, isRapid = false)
    private val parry3Buf = synthesizeParryClang(1.260f, 0.36f, isRapid = false)
    private val parry4Buf = synthesizeParryClang(1.498f, 0.40f, isRapid = false)
    private val frenzyPings: List<ShortArray> = List(12) { idx ->
        synthesizeParryClang(1.02f + idx * 0.068f, 0.125f, isRapid = true)
    }
    private val frenzyStartBuf = synthesizeFrenzyStart()
    private val whiffBuf = synthesizeTone(0.085f, 175f, 108f, 0.24f)
    private val slowMoTriggerBuf = synthesizeSlowMoTrigger()
    private val slowMoFinisherBuf = synthesizeSlowMoFinisher()
    private val dangerBellBuf = synthesizeDangerBell()
    private val slamBuf = synthesizeShockwaveSlam()
    private val beamChargeBuf = synthesizeBeamCharge()
    private val beamFireBuf = synthesizeBeamFire(0.62f)
    private val beamFireLongBuf = synthesizeBeamFire(1.18f)
    private val hurtBuf = synthesizeHurt()
    private val dodgeBuf = synthesizeWhoosh(0.12f, 1450f, 440f, 0.28f)
    private val jumpBuf = synthesizeTone(0.11f, 290f, 620f, 0.22f)
    private val phase2Buf = synthesizePhase2Roar()

    fun play(event: CombatSoundEvent) {
        if (activeTracks.get() >= 6 && event is CombatSoundEvent.FrenzyClash) return

        val pcm = when (event) {
            CombatSoundEvent.PlayerSwing -> swingBuf
            CombatSoundEvent.BossSwing -> bossSwingBuf
            CombatSoundEvent.PlayerHit -> hitBuf
            is CombatSoundEvent.ParryClang -> when {
                event.chainIndex <= 1 -> parry1Buf
                event.chainIndex == 2 -> parry2Buf
                event.chainIndex == 3 -> parry3Buf
                else -> parry4Buf
            }
            is CombatSoundEvent.FrenzyClash -> {
                val bucket = ((event.hitNumber * 11) / 99).coerceIn(0, frenzyPings.lastIndex)
                frenzyPings[bucket]
            }
            CombatSoundEvent.FrenzyStart -> frenzyStartBuf
            CombatSoundEvent.ParryWhiff -> whiffBuf
            CombatSoundEvent.SlowMoTrigger -> slowMoTriggerBuf
            CombatSoundEvent.SlowMoFinisher -> slowMoFinisherBuf
            CombatSoundEvent.UnblockableWarning -> dangerBellBuf
            CombatSoundEvent.ShockwaveSlam -> slamBuf
            CombatSoundEvent.BeamCharge -> beamChargeBuf
            CombatSoundEvent.BeamFire -> beamFireBuf
            CombatSoundEvent.BeamFireLong -> beamFireLongBuf
            CombatSoundEvent.PlayerHurt -> hurtBuf
            CombatSoundEvent.DodgeWhoosh -> dodgeBuf
            CombatSoundEvent.JumpWhoosh -> jumpBuf
            CombatSoundEvent.Phase2Roar -> phase2Buf
        }

        executor.execute {
            playPcmBuffer(pcm)
        }
    }

    private fun playPcmBuffer(samples: ShortArray) {
        activeTracks.incrementAndGet()
        var track: AudioTrack? = null
        try {
            val byteSize = samples.size * 2
            track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(byteSize)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()

            track.write(samples, 0, samples.size)
            track.play()
            val durationMs = (samples.size * 1000L) / sampleRate + 25L
            Thread.sleep(durationMs.coerceAtMost(1350L))
        } catch (_: Throwable) {
            // Gracefully ignore audio errors on headless/non-audio environments
        } finally {
            try {
                track?.stop()
                track?.release()
            } catch (_: Throwable) {
            }
            activeTracks.decrementAndGet()
        }
    }

    fun release() {
        executor.shutdownNow()
    }

    /**
     * Fast, sharp metallic katana swing combining a snappy air-cut with bright ringing steel harmonics.
     */
    private fun synthesizeMetallicSwing(
        durationSec: Float,
        whooshStart: Float,
        whooshEnd: Float,
        ringFreqs: FloatArray,
        vol: Float
    ): ShortArray {
        val count = (sampleRate * durationSec).toInt()
        val out = ShortArray(count)
        var lp = 0f
        var prevNoise = 0f
        for (i in 0 until count) {
            val t = i.toFloat() / sampleRate
            val p = i.toFloat() / count
            val airEnv = sin(p * PI).toFloat()
            val ringEnv = exp(-t * 28.0) * (1.0 - exp(-t * 520.0))

            // High-passed crisp blade air whistle
            val rawNoise = rng.nextFloat() * 2f - 1f
            val hp = rawNoise - prevNoise * 0.68f
            prevNoise = rawNoise
            val freq = whooshStart + (whooshEnd - whooshStart) * p
            val alpha = (freq / sampleRate).coerceIn(0.03f, 0.75f)
            lp += alpha * (hp - lp)

            // Fast metallic sheen & sword-edge zing
            var steel = 0.0
            for (k in ringFreqs.indices) {
                val f = ringFreqs[k] * (1.0 - 0.09 * p)
                steel += sin(2.0 * PI * f * t) * (1.0 / (k * 0.85 + 1.0))
            }
            val s = (lp * airEnv * 0.55 + steel * ringEnv * 0.34) * vol
            out[i] = (s.coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    /**
     * Deeply satisfying multi-layered steel-on-steel parry clang:
     * 1. Weighty low-end impact punch (0..22ms)
     * 2. Sharp metallic edge-clack spark transient (0..10ms)
     * 3. Singing inharmonic tempered-katana bell partials with natural beating resonance
     */
    private fun synthesizeParryClang(
        pitchMul: Float,
        durationSec: Float,
        isRapid: Boolean
    ): ShortArray {
        val count = (sampleRate * durationSec).toInt()
        val out = ShortArray(count)
        val modalFreqs = floatArrayOf(1120f, 2145f, 3190f, 4460f, 6120f, 8040f, 10200f)
        val modalAmps = floatArrayOf(0.46f, 0.42f, 0.34f, 0.28f, 0.22f, 0.16f, 0.11f)
        val baseDecay = if (isRapid) 22.0 else 9.8
        var punchPhase = 0.0
        var prevNoise = 0f

        for (i in 0 until count) {
            val t = i.toFloat() / sampleRate
            // Weighty chest-thump punch so every block feels solid & decisive
            val punchFreq = 178.0 * exp(-t * 55.0) + 68.0
            punchPhase += 2.0 * PI * punchFreq / sampleRate
            val punch = sin(punchPhase) * exp(-t * 62.0) * (if (isRapid) 0.34 else 0.54)

            // Razor-sharp metallic edge clack transient
            val rawNoise = rng.nextFloat() * 2f - 1f
            val hpNoise = rawNoise - prevNoise * 0.85f
            prevNoise = rawNoise
            val clack = if (t < 0.014f) {
                hpNoise * exp(-t * 210.0) * 0.85
            } else {
                0.0
            }

            // Resonant tempered-steel katana shimmer with beating pairs
            var ring = 0.0
            for (k in modalFreqs.indices) {
                val f = modalFreqs[k] * pitchMul
                val modeDecay = baseDecay * (1.0 + k * 0.36)
                val env = exp(-t * modeDecay)
                val detune = if (k % 2 == 0) 6.5 else -5.5
                val osc = sin(2.0 * PI * f * t) * 0.68 + sin(2.0 * PI * (f + detune) * t) * 0.32
                ring += osc * modalAmps[k] * env
            }

            // Slight harmonic saturation for crisp cinema-grade steel bite
            val raw = (punch + clack + ring * 0.56) * 0.95
            val shaped = (raw / (1.0 + kotlin.math.abs(raw) * 0.28)).coerceIn(-1.0, 1.0)
            out[i] = (shaped * Short.MAX_VALUE * 0.92).toInt().toShort()
        }
        return out
    }

    private fun synthesizeFrenzyStart(): ShortArray {
        val count = (sampleRate * 0.78f).toInt()
        val out = ShortArray(count)
        var phase = 0.0
        for (i in 0 until count) {
            val t = i.toFloat() / sampleRate
            val freq = 72.0 + 38.0 * exp(-t * 2.2)
            phase += 2.0 * PI * freq / sampleRate
            val env = exp(-t * 2.0)
            val dissonance = sin(2.0 * PI * 440.0 * t) * 0.24 +
                sin(2.0 * PI * 466.0 * t) * 0.24 +
                sin(2.0 * PI * 1760.0 * t) * exp(-t * 5.5) * 0.16
            val rumble = (rng.nextFloat() * 2f - 1f) * 0.26
            val s = ((sin(phase) * 0.72 + dissonance + rumble) * env * 0.90).coerceIn(-1.0, 1.0)
            out[i] = (s * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    private fun synthesizeWhoosh(durationSec: Float, startFreq: Float, endFreq: Float, vol: Float): ShortArray {
        val count = (sampleRate * durationSec).toInt()
        val out = ShortArray(count)
        var lp = 0f
        for (i in 0 until count) {
            val t = i.toFloat() / count
            val env = sin(t * PI).toFloat()
            val freq = startFreq + (endFreq - startFreq) * t
            val alpha = (freq / sampleRate).coerceIn(0.02f, 0.8f)
            val noise = rng.nextFloat() * 2f - 1f
            lp += alpha * (noise - lp)
            out[i] = (lp * env * vol * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return out
    }

    private fun synthesizeSteelHit(durationSec: Float, vol: Float): ShortArray {
        val count = (sampleRate * durationSec).toInt()
        val out = ShortArray(count)
        var prevNoise = 0f
        for (i in 0 until count) {
            val t = i.toFloat() / sampleRate
            val cutEnv = exp(-t * 26.0)
            val ringEnv = exp(-t * 20.0)
            val body = sin(2.0 * PI * (260.0 - t * 820.0).coerceAtLeast(65.0) * t) * 0.45 * cutEnv
            val steelRing = (
                sin(2.0 * PI * 2640.0 * t) * 0.34 +
                    sin(2.0 * PI * 4380.0 * t) * 0.26 +
                    sin(2.0 * PI * 6820.0 * t) * 0.18
                ) * ringEnv
            val rawNoise = rng.nextFloat() * 2f - 1f
            val slice = (rawNoise - prevNoise * 0.6f) * 0.48 * cutEnv
            prevNoise = rawNoise
            val s = (body + steelRing + slice) * vol
            out[i] = (s.coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    private fun synthesizeTone(durationSec: Float, f0: Float, f1: Float, vol: Float): ShortArray {
        val count = (sampleRate * durationSec).toInt()
        val out = ShortArray(count)
        var phase = 0.0
        for (i in 0 until count) {
            val p = i.toFloat() / count
            val freq = f0 + (f1 - f0) * p
            phase += 2.0 * PI * freq / sampleRate
            val env = sin(p * PI)
            out[i] = (sin(phase) * env * vol * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    private fun synthesizeSlowMoTrigger(): ShortArray {
        val count = (sampleRate * 0.55f).toInt()
        val out = ShortArray(count)
        var phase = 0.0
        for (i in 0 until count) {
            val t = i.toFloat() / sampleRate
            val freq = 140.0 * exp(-t * 3.2) + 42.0
            phase += 2.0 * PI * freq / sampleRate
            val chime = sin(2.0 * PI * 1480.0 * t) * exp(-t * 6.5) * 0.34 +
                sin(2.0 * PI * 2220.0 * t) * exp(-t * 7.5) * 0.25 +
                sin(2.0 * PI * 4440.0 * t) * exp(-t * 10.0) * 0.16
            val bass = sin(phase) * exp(-t * 3.0) * 0.65
            out[i] = ((bass + chime).coerceIn(-1.0, 1.0) * Short.MAX_VALUE * 0.90).toInt().toShort()
        }
        return out
    }

    private fun synthesizeSlowMoFinisher(): ShortArray {
        val count = (sampleRate * 0.50f).toInt()
        val out = ShortArray(count)
        var phase = 0.0
        for (i in 0 until count) {
            val t = i.toFloat() / sampleRate
            val freq = 180.0 * exp(-t * 5.5) + 48.0
            phase += 2.0 * PI * freq / sampleRate
            val noise = (rng.nextFloat() * 2f - 1f) * exp(-t * 9.5) * 0.50
            val ring = (
                sin(2.0 * PI * 1720.0 * t) * 0.28 +
                    sin(2.0 * PI * 3480.0 * t) * 0.22 +
                    sin(2.0 * PI * 5240.0 * t) * 0.16
                ) * exp(-t * 7.5)
            val boom = sin(phase) * exp(-t * 4.5) * 0.72
            out[i] = ((boom + noise + ring).coerceIn(-1.0, 1.0) * Short.MAX_VALUE * 0.92).toInt().toShort()
        }
        return out
    }

    /**
     * Eerie, weighty ominous bronze-steel dread chime for heavy Unblockable thrusts.
     */
    private fun synthesizeDangerBell(): ShortArray {
        val count = (sampleRate * 0.58f).toInt()
        val out = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toFloat() / sampleRate
            val env = exp(-t * 4.0)
            val sub = sin(2.0 * PI * 146.0 * t) * 0.42
            val dissonant = sin(2.0 * PI * 587.0 * t) * 0.36 +
                sin(2.0 * PI * 622.0 * t) * 0.34 + // eerie minor-second horror tension
                sin(2.0 * PI * 1760.0 * t) * exp(-t * 7.5) * 0.22
            val s = (sub + dissonant) * env * 0.74
            out[i] = (s.coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    private fun synthesizeShockwaveSlam(): ShortArray {
        val count = (sampleRate * 0.44f).toInt()
        val out = ShortArray(count)
        var phase = 0.0
        for (i in 0 until count) {
            val t = i.toFloat() / sampleRate
            val freq = 130.0 * exp(-t * 6.0) + 38.0
            phase += 2.0 * PI * freq / sampleRate
            val rumble = (rng.nextFloat() * 2f - 1f) * exp(-t * 7.0) * 0.5
            val boom = sin(phase) * exp(-t * 4.5) * 0.8
            out[i] = ((boom + rumble).coerceIn(-1.0, 1.0) * Short.MAX_VALUE * 0.88).toInt().toShort()
        }
        return out
    }

    private fun synthesizeBeamCharge(): ShortArray {
        val count = (sampleRate * 0.55f).toInt()
        val out = ShortArray(count)
        var phase = 0.0
        for (i in 0 until count) {
            val p = i.toFloat() / count
            val freq = 220.0 + p * 780.0
            phase += 2.0 * PI * freq / sampleRate
            val env = p * (1f - p * 0.12f)
            val s = (sin(phase) * 0.5 + sin(phase * 1.5) * 0.25) * env * 0.52
            out[i] = (s.coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    private fun synthesizeBeamFire(durationSec: Float): ShortArray {
        val count = (sampleRate * durationSec).toInt()
        val out = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toFloat() / sampleRate
            val p = i.toFloat() / count
            val attack = (p / 0.05f).coerceIn(0f, 1f)
            val release = if (p > 0.82f) (1f - p) / 0.18f else 1f
            val env = attack * release
            val hum = sin(2.0 * PI * 145.0 * t) * 0.42 +
                sin(2.0 * PI * 435.0 * t) * 0.24 +
                sin(2.0 * PI * 870.0 * t) * 0.12
            val crackle = (rng.nextFloat() * 2f - 1f) * 0.36
            out[i] = (((hum + crackle) * env * 0.70).coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    private fun synthesizeHurt(): ShortArray {
        val count = (sampleRate * 0.24f).toInt()
        val out = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toFloat() / sampleRate
            val env = exp(-t * 14.0)
            val crunch = (rng.nextFloat() * 2f - 1f) * 0.62
            val thud = sin(2.0 * PI * 92.0 * t) * 0.68
            val slash = sin(2.0 * PI * 1920.0 * t) * exp(-t * 28.0) * 0.22
            out[i] = (((thud + crunch + slash) * env * 0.78).coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    private fun synthesizePhase2Roar(): ShortArray {
        val count = (sampleRate * 0.62f).toInt()
        val out = ShortArray(count)
        var phase = 0.0
        for (i in 0 until count) {
            val t = i.toFloat() / sampleRate
            val freq = 95.0 + 45.0 * exp(-t * 3.0)
            phase += 2.0 * PI * freq / sampleRate
            val env = exp(-t * 2.5)
            val noise = (rng.nextFloat() * 2f - 1f) * 0.35
            val bell = sin(2.0 * PI * 520.0 * t) * 0.3
            out[i] = (((sin(phase) * 0.7 + noise + bell) * env * 0.85).coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }
}
