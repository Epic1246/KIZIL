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
 * Multi-channel procedural PCM audio synthesizer supporting both weighty clashes
 * and ultra-fast 10-hits/sec 99-hit frenzy parry chains without queue backlog.
 */
class CombatSoundEngine {

    private val sampleRate = 22050
    private val executor = Executors.newFixedThreadPool(6)
    private val activeTracks = AtomicInteger(0)
    private val rng = Random(42)

    private val swingBuf = synthesizeWhoosh(0.12f, 700f, 230f, 0.34f)
    private val bossSwingBuf = synthesizeWhoosh(0.17f, 460f, 140f, 0.45f)
    private val hitBuf = synthesizeSteelHit(0.15f, 0.54f)
    private val parry1Buf = synthesizeParryClang(1.0f, 0.28f)
    private val parry2Buf = synthesizeParryClang(1.16f, 0.28f)
    private val parry3Buf = synthesizeParryClang(1.34f, 0.28f)
    private val parry4Buf = synthesizeParryClang(1.52f, 0.28f)
    private val frenzyPings: List<ShortArray> = List(10) { idx ->
        synthesizeParryClang(1.0f + idx * 0.085f, 0.11f)
    }
    private val frenzyStartBuf = synthesizeFrenzyStart()
    private val whiffBuf = synthesizeTone(0.08f, 165f, 110f, 0.24f)
    private val slowMoTriggerBuf = synthesizeSlowMoTrigger()
    private val slowMoFinisherBuf = synthesizeSlowMoFinisher()
    private val dangerBellBuf = synthesizeDangerBell()
    private val slamBuf = synthesizeShockwaveSlam()
    private val beamChargeBuf = synthesizeBeamCharge()
    private val beamFireBuf = synthesizeBeamFire()
    private val hurtBuf = synthesizeHurt()
    private val dodgeBuf = synthesizeWhoosh(0.14f, 920f, 340f, 0.30f)
    private val jumpBuf = synthesizeTone(0.12f, 280f, 580f, 0.22f)
    private val phase2Buf = synthesizePhase2Roar()

    fun play(event: CombatSoundEvent) {
        if (activeTracks.get() >= 5 && event is CombatSoundEvent.FrenzyClash) return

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
                val bucket = ((event.hitNumber * 9) / 99).coerceIn(0, frenzyPings.lastIndex)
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
            val durationMs = (samples.size * 1000L) / sampleRate + 20L
            Thread.sleep(durationMs.coerceAtMost(850L))
        } catch (_: Throwable) {
            // Gracefully ignore audio errors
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

    private fun synthesizeParryClang(pitchMul: Float, durationSec: Float): ShortArray {
        val count = (sampleRate * durationSec).toInt()
        val out = ShortArray(count)
        val freqs = floatArrayOf(1180f, 2390f, 3680f, 5120f)
        val decay = if (durationSec < 0.16f) 22.0 else 12.0
        for (i in 0 until count) {
            val t = i.toFloat() / sampleRate
            val env = exp(-t * decay)
            val strikeNoise = if (t < 0.012f) (rng.nextFloat() * 2f - 1f) * (1f - t / 0.012f) * 0.65f else 0f
            var ring = 0.0
            for (k in freqs.indices) {
                ring += sin(2.0 * PI * freqs[k] * pitchMul * t) * (1.0 / (k + 1.1))
            }
            val v = ((ring * 0.42 * env) + strikeNoise).coerceIn(-1.0, 1.0)
            out[i] = (v * Short.MAX_VALUE * 0.84).toInt().toShort()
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
            val dissonance = sin(2.0 * PI * 440.0 * t) * 0.25 + sin(2.0 * PI * 466.0 * t) * 0.25
            val rumble = (rng.nextFloat() * 2f - 1f) * 0.28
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
        for (i in 0 until count) {
            val t = i.toFloat() / sampleRate
            val env = exp(-t * 22.0)
            val body = sin(2.0 * PI * (240.0 - t * 650.0).coerceAtLeast(60.0) * t)
            val metallic = sin(2.0 * PI * 1850.0 * t) * 0.35
            val noise = (rng.nextFloat() * 2f - 1f) * 0.45
            val s = (body * 0.6 + metallic + noise) * env * vol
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
            val chime = sin(2.0 * PI * 1480.0 * t) * exp(-t * 6.5) * 0.35 +
                sin(2.0 * PI * 2220.0 * t) * exp(-t * 7.5) * 0.25
            val bass = sin(phase) * exp(-t * 3.0) * 0.65
            out[i] = ((bass + chime).coerceIn(-1.0, 1.0) * Short.MAX_VALUE * 0.9).toInt().toShort()
        }
        return out
    }

    private fun synthesizeSlowMoFinisher(): ShortArray {
        val count = (sampleRate * 0.48f).toInt()
        val out = ShortArray(count)
        var phase = 0.0
        for (i in 0 until count) {
            val t = i.toFloat() / sampleRate
            val freq = 180.0 * exp(-t * 5.5) + 48.0
            phase += 2.0 * PI * freq / sampleRate
            val noise = (rng.nextFloat() * 2f - 1f) * exp(-t * 9.0) * 0.55
            val ring = sin(2.0 * PI * 1650.0 * t) * exp(-t * 8.0) * 0.35
            val boom = sin(phase) * exp(-t * 4.5) * 0.75
            out[i] = ((boom + noise + ring).coerceIn(-1.0, 1.0) * Short.MAX_VALUE * 0.92).toInt().toShort()
        }
        return out
    }

    private fun synthesizeDangerBell(): ShortArray {
        val count = (sampleRate * 0.42f).toInt()
        val out = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toFloat() / sampleRate
            val env = exp(-t * 5.5)
            val s = (sin(2.0 * PI * 640.0 * t) * 0.5 +
                sin(2.0 * PI * 910.0 * t) * 0.45 +
                sin(2.0 * PI * 1820.0 * t) * 0.25) * env * 0.7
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
        val count = (sampleRate * 0.50f).toInt()
        val out = ShortArray(count)
        var phase = 0.0
        for (i in 0 until count) {
            val p = i.toFloat() / count
            val freq = 220.0 + p * 740.0
            phase += 2.0 * PI * freq / sampleRate
            val env = p * (1f - p * 0.15f)
            val s = (sin(phase) * 0.5 + sin(phase * 1.5) * 0.25) * env * 0.52
            out[i] = (s.coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    private fun synthesizeBeamFire(): ShortArray {
        val count = (sampleRate * 0.45f).toInt()
        val out = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toFloat() / sampleRate
            val p = i.toFloat() / count
            val env = if (p > 0.75f) (1f - p) / 0.25f else 1f
            val hum = sin(2.0 * PI * 145.0 * t) * 0.45 + sin(2.0 * PI * 435.0 * t) * 0.25
            val crackle = (rng.nextFloat() * 2f - 1f) * 0.42
            out[i] = (((hum + crackle) * env * 0.72).coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    private fun synthesizeHurt(): ShortArray {
        val count = (sampleRate * 0.24f).toInt()
        val out = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toFloat() / sampleRate
            val env = exp(-t * 14.0)
            val crunch = (rng.nextFloat() * 2f - 1f) * 0.65
            val thud = sin(2.0 * PI * 95.0 * t) * 0.7
            out[i] = (((thud + crunch) * env * 0.78).coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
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
