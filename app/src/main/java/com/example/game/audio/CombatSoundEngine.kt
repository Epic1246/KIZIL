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

    private class SoundBank(
        val swingBuf: ShortArray,
        val bossSwingBuf: ShortArray,
        val hitBuf: ShortArray,
        val parry1Buf: ShortArray,
        val parry2Buf: ShortArray,
        val parry3Buf: ShortArray,
        val parry4Buf: ShortArray,
        val frenzyPings: List<ShortArray>,
        val frenzyStartBuf: ShortArray,
        val whiffBuf: ShortArray,
        val slowMoTriggerBuf: ShortArray,
        val slowMoFinisherBuf: ShortArray,
        val dangerBellBuf: ShortArray,
        val slamBuf: ShortArray,
        val beamChargeBuf: ShortArray,
        val beamFireBuf: ShortArray,
        val beamFireLongBuf: ShortArray,
        val hurtBuf: ShortArray,
        val dodgeBuf: ShortArray,
        val jumpBuf: ShortArray,
        val phase2Buf: ShortArray,
        val clonePoofBuf: ShortArray,
        val flyingKickWhooshBuf: ShortArray
    )

    private val sampleRate = 44100
    private val executor = Executors.newFixedThreadPool(10)
    private val activeTracks = AtomicInteger(0)
    @Volatile
    private var released = false
    @Volatile
    private var bank: SoundBank? = null

    init {
        // Synthesize all 44.1 kHz PCM buffers off the UI thread so MainActivity renders its first frame immediately
        executor.execute {
            if (released) return@execute
            val rng = Random(42)
            val built = SoundBank(
                swingBuf = synthesizeRealisticSteelSwing(
                    rng = rng,
                    durationSec = 0.28f,
                    whooshStart = 2300f,
                    whooshEnd = 740f,
                    edgeBaseFreq = 3280f,
                    vol = 0.62f
                ),
                bossSwingBuf = synthesizeRealisticSteelSwing(
                    rng = rng,
                    durationSec = 0.34f,
                    whooshStart = 1650f,
                    whooshEnd = 460f,
                    edgeBaseFreq = 2520f,
                    vol = 0.68f
                ),
                hitBuf = synthesizeRealisticSteelHit(rng, 0.42f, 0.78f),
                parry1Buf = synthesizeHardSteelClang(rng, 1.000f, 0.84f, isRapid = false),
                parry2Buf = synthesizeHardSteelClang(rng, 1.095f, 0.86f, isRapid = false),
                parry3Buf = synthesizeHardSteelClang(rng, 1.210f, 0.90f, isRapid = false),
                parry4Buf = synthesizeHardSteelClang(rng, 1.365f, 0.98f, isRapid = false),
                frenzyPings = List(12) { idx ->
                    synthesizeHardSteelClang(rng, 1.00f + idx * 0.052f, 0.36f, isRapid = true)
                },
                frenzyStartBuf = synthesizeFrenzyStart(rng),
                whiffBuf = synthesizeTone(0.085f, 175f, 108f, 0.24f),
                slowMoTriggerBuf = synthesizeSlowMoTrigger(),
                slowMoFinisherBuf = synthesizeSlowMoFinisher(rng),
                dangerBellBuf = synthesizeDangerBell(rng),
                slamBuf = synthesizeShockwaveSlam(rng),
                beamChargeBuf = synthesizeBeamCharge(),
                beamFireBuf = synthesizeBeamFire(rng, 0.62f),
                beamFireLongBuf = synthesizeBeamFire(rng, 1.18f),
                hurtBuf = synthesizeHurt(rng),
                dodgeBuf = synthesizeWhoosh(rng, 0.12f, 1450f, 440f, 0.28f),
                jumpBuf = synthesizeTone(0.11f, 290f, 620f, 0.22f),
                phase2Buf = synthesizePhase2Roar(rng),
                clonePoofBuf = synthesizeClonePoof(rng),
                flyingKickWhooshBuf = synthesizeFlyingKickWhoosh(rng)
            )
            if (!released) {
                bank = built
            }
        }
    }

    fun play(event: CombatSoundEvent) {
        if (released) return
        val soundBank = bank ?: return
        if (activeTracks.get() >= 8 && event is CombatSoundEvent.FrenzyClash) return

        val pcm = when (event) {
            CombatSoundEvent.PlayerSwing -> soundBank.swingBuf
            CombatSoundEvent.BossSwing -> soundBank.bossSwingBuf
            CombatSoundEvent.PlayerHit -> soundBank.hitBuf
            is CombatSoundEvent.ParryClang -> when {
                event.chainIndex <= 1 -> soundBank.parry1Buf
                event.chainIndex == 2 -> soundBank.parry2Buf
                event.chainIndex == 3 -> soundBank.parry3Buf
                else -> soundBank.parry4Buf
            }
            is CombatSoundEvent.FrenzyClash -> {
                val bucket = ((event.hitNumber * 11) / 99).coerceIn(0, soundBank.frenzyPings.lastIndex)
                soundBank.frenzyPings[bucket]
            }
            CombatSoundEvent.FrenzyStart -> soundBank.frenzyStartBuf
            CombatSoundEvent.ParryWhiff -> soundBank.whiffBuf
            CombatSoundEvent.SlowMoTrigger -> soundBank.slowMoTriggerBuf
            CombatSoundEvent.SlowMoFinisher -> soundBank.slowMoFinisherBuf
            CombatSoundEvent.UnblockableWarning -> soundBank.dangerBellBuf
            CombatSoundEvent.ShockwaveSlam -> soundBank.slamBuf
            CombatSoundEvent.BeamCharge -> soundBank.beamChargeBuf
            CombatSoundEvent.BeamFire -> soundBank.beamFireBuf
            CombatSoundEvent.BeamFireLong -> soundBank.beamFireLongBuf
            CombatSoundEvent.PlayerHurt -> soundBank.hurtBuf
            CombatSoundEvent.DodgeWhoosh -> soundBank.dodgeBuf
            CombatSoundEvent.JumpWhoosh -> soundBank.jumpBuf
            CombatSoundEvent.Phase2Roar -> soundBank.phase2Buf
            CombatSoundEvent.ClonePoof -> soundBank.clonePoofBuf
            CombatSoundEvent.FlyingKickWhoosh -> soundBank.flyingKickWhooshBuf
        }

        try {
            executor.execute {
                playPcmBuffer(pcm)
            }
        } catch (_: Throwable) {
            // Ignore rejected execution during shutdown
        }
    }

    private fun playPcmBuffer(samples: ShortArray) {
        if (released) return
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
        released = true
        executor.shutdownNow()
    }

    /**
     * Sharp, sustained metallic katana air-cut ("shiiing" steel sing + tachikaze air shear):
     * Long shimmering forged-steel blade ring so swings sound unmistakably metallic rather than dull clicks.
     */
    private fun synthesizeRealisticSteelSwing(
        rng: Random,
        durationSec: Float,
        whooshStart: Float,
        whooshEnd: Float,
        edgeBaseFreq: Float,
        vol: Float
    ): ShortArray {
        val count = (sampleRate * durationSec).toInt()
        val out = ShortArray(count)
        val dt = 1.0 / sampleRate
        var bpLow = 0.0
        var bpBand = 0.0
        var prevNoise = 0.0
        var edgeEnv = 1.0
        val edgeDecay = exp(-dt * 8.2)
        val w1 = 2.0 * PI * edgeBaseFreq
        val w1b = 2.0 * PI * (edgeBaseFreq + 7.5)
        val w2 = 2.0 * PI * (edgeBaseFreq * 1.54)
        val w3 = 2.0 * PI * (edgeBaseFreq * 2.27)

        for (i in 0 until count) {
            val t = i * dt
            val p = i.toDouble() / count
            val attack = (t / 0.008).coerceIn(0.0, 1.0)
            val airEnv = (sin(p * PI) * (0.45 + 0.55 * p)).coerceIn(0.0, 1.0) * (1.0 - p * 0.45)

            // Aerodynamic blade shear
            val rawNoise = (rng.nextFloat() * 2f - 1f).toDouble()
            val hp = rawNoise - prevNoise * 0.82
            prevNoise = rawNoise
            val centerFreq = whooshStart + (whooshEnd - whooshStart) * (p * p)
            val fCoeff = (2.0 * sin(PI * centerFreq / sampleRate)).coerceIn(0.02, 0.92)
            val high = hp - bpLow - 0.36 * bpBand
            bpBand += fCoeff * high
            bpLow += fCoeff * bpBand

            // Long sharp singing steel-edge ring ("shiiing!") with subtle metallic beating
            val ringEnv = attack * edgeEnv
            edgeEnv *= edgeDecay
            val fmMod = sin(2.0 * PI * (edgeBaseFreq * 1.71) * t) * (1.2 * exp(-t * 32.0))
            val steelSing = (
                (sin(w1 * t + fmMod) * 0.58 + sin(w1b * t) * 0.42) * 0.48 +
                    sin(w2 * t) * 0.34 +
                    sin(w3 * t) * 0.22 * exp(-t * 4.5)
                ) * ringEnv

            val raw = (bpBand * airEnv * 0.72 + steelSing * 0.78) * vol
            val shaped = (raw / (1.0 + kotlin.math.abs(raw) * 0.28)).coerceIn(-1.0, 1.0)
            out[i] = (shaped * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    /**
     * Long, razor-sharp, singing forged-steel katana parry ring ("ÇINNNN!!" / Sekiro steel chime):
     * Minimizes dull clickiness and maximizes sustained, shimmering, sharp high-Q steel resonance.
     */
    private fun synthesizeHardSteelClang(
        rng: Random,
        pitchMul: Float,
        durationSec: Float,
        isRapid: Boolean
    ): ShortArray {
        val count = (sampleRate * durationSec).toInt()
        val out = ShortArray(count)
        // Bright singing katana steel eigenmodes (razor metallic chime band 2.1 kHz - 9.4 kHz)
        val modalFreqs = floatArrayOf(1640f, 2380f, 3360f, 4520f, 6080f, 7690f, 9420f)
        val modalAmps = floatArrayOf(0.32f, 0.56f, 0.54f, 0.44f, 0.34f, 0.24f, 0.16f)
        // Long singing sustain (~0.85s ring for normal parries, ~0.35s ring even during 99-hit frenzy!)
        val baseDecay = if (isRapid) 7.4 else 3.15
        val dt = 1.0 / sampleRate
        val modeCount = modalFreqs.size
        val modeEnvs = DoubleArray(modeCount) { 1.0 }
        val modeDecays = DoubleArray(modeCount) { k -> exp(-dt * baseDecay * (1.0 + k * 0.20)) }
        val modeOmegas = DoubleArray(modeCount) { k -> 2.0 * PI * modalFreqs[k] * pitchMul }
        val modeDetuneOmegas = DoubleArray(modeCount) { k ->
            val detune = if (k % 2 == 0) 6.5 else -5.2
            2.0 * PI * (modalFreqs[k] * pitchMul + detune)
        }

        var punchPhase = 0.0
        var prevNoise = 0.0
        var scrapeBand = 0.0
        var scrapeLow = 0.0
        var fmEnv = if (isRapid) 1.5 else 2.2
        val fmDecay = exp(-dt * 65.0)
        val fmOmega = 2.0 * PI * (3120.0 * pitchMul)

        for (i in 0 until count) {
            val t = i * dt
            val fadeTail = if (i > count - 900) ((count - i) / 900.0).coerceIn(0.0, 1.0) else 1.0

            // 1. Subtle crisp hilt shock (kept light so it NEVER sounds like a dull "tık")
            val punchFreq = 260.0 * exp(-t * 85.0) + 110.0
            punchPhase += 2.0 * PI * punchFreq * dt
            val punch = sin(punchPhase) * exp(-t * 90.0) * (if (isRapid) 0.16 else 0.24)

            // 2. Crisp steel-edge spark bite + brief sliding blade shimmer
            val rawNoise = (rng.nextFloat() * 2f - 1f).toDouble()
            val hpNoise = rawNoise - prevNoise * 0.90
            prevNoise = rawNoise

            val sparkBite = if (t < 0.008) {
                hpNoise * exp(-t * 360.0) * 0.36
            } else {
                0.0
            }

            // Shimmering blade-on-blade friction sheen (4.2 kHz -> 6.4 kHz)
            val scrapeFreq = (4200.0 + 2200.0 * (1.0 - exp(-t * 28.0))) * pitchMul.coerceAtMost(1.30f)
            val sf = (2.0 * sin(PI * (scrapeFreq / sampleRate).coerceAtMost(0.43))).coerceIn(0.05, 0.92)
            val sh = hpNoise - scrapeLow - 0.24 * scrapeBand
            scrapeBand += sf * sh
            scrapeLow += sf * scrapeBand
            val scrapeEnv = exp(-t * (if (isRapid) 22.0 else 13.5)) * (1.0 - exp(-t * 700.0))
            val scrape = scrapeBand * scrapeEnv * (if (isRapid) 0.22 else 0.28)

            // 3. Long, piercing, singing forged-steel resonance ("ÇINNNNN!!")
            val fmOsc = sin(fmOmega * t) * fmEnv
            fmEnv *= fmDecay
            var ring = 0.0
            for (k in 0 until modeCount) {
                val env = modeEnvs[k]
                modeEnvs[k] = env * modeDecays[k]
                val phase = modeOmegas[k] * t + (if (k in 1..3) fmOsc else 0.0)
                val osc = sin(phase) * 0.60 + sin(modeDetuneOmegas[k] * t) * 0.40
                ring += osc * modalAmps[k] * env
            }

            // Gentle acoustic shimmer modulation for authentic ringing blade tail
            val shimmer = 0.90 + 0.10 * sin(2.0 * PI * 11.5 * t)
            val raw = (punch + sparkBite + scrape + ring * 0.94 * shimmer) * fadeTail
            val shaped = (raw / (1.0 + kotlin.math.abs(raw) * 0.26)).coerceIn(-1.0, 1.0)
            out[i] = (shaped * Short.MAX_VALUE * 0.94).toInt().toShort()
        }
        return out
    }

    private fun synthesizeFrenzyStart(rng: Random): ShortArray {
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

    private fun synthesizeWhoosh(rng: Random, durationSec: Float, startFreq: Float, endFreq: Float, vol: Float): ShortArray {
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

    private fun synthesizeRealisticSteelHit(rng: Random, durationSec: Float, vol: Float): ShortArray {
        val count = (sampleRate * durationSec).toInt()
        val out = ShortArray(count)
        val dt = 1.0 / sampleRate
        var prevNoise = 0.0
        var bodyPhase = 0.0
        var ringEnv = 1.0
        val ringDecay = exp(-dt * 6.2)
        for (i in 0 until count) {
            val t = i * dt
            val cutEnv = exp(-t * 24.0)
            val fadeTail = if (i > count - 600) ((count - i) / 600.0).coerceIn(0.0, 1.0) else 1.0

            // Crisp impact punch into armor/flesh
            val bFreq = 205.0 * exp(-t * 45.0) + 64.0
            bodyPhase += 2.0 * PI * bFreq * dt
            val body = sin(bodyPhase) * 0.42 * cutEnv

            // Long sharp singing steel-cleave metallic ring ("SHING!")
            val rEnv = ringEnv
            ringEnv *= ringDecay
            val fm = sin(2.0 * PI * 3260.0 * t) * (1.8 * exp(-t * 75.0))
            val steelSlice = (
                (sin(2.0 * PI * 2560.0 * t + fm) * 0.60 + sin(2.0 * PI * 2567.0 * t) * 0.40) * 0.48 +
                    sin(2.0 * PI * 4280.0 * t) * 0.36 * exp(-t * 2.5) +
                    sin(2.0 * PI * 6640.0 * t) * 0.24 * exp(-t * 5.0)
                ) * rEnv

            // Crisp blade-slice shear
            val rawNoise = (rng.nextFloat() * 2f - 1f).toDouble()
            val sliceNoise = (rawNoise - prevNoise * 0.78) * 0.46 * exp(-t * 32.0)
            prevNoise = rawNoise

            val raw = (body + steelSlice * 0.92 + sliceNoise) * vol * fadeTail
            val shaped = (raw / (1.0 + kotlin.math.abs(raw) * 0.30)).coerceIn(-1.0, 1.0)
            out[i] = (shaped * Short.MAX_VALUE).toInt().toShort()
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

    private fun synthesizeSlowMoFinisher(rng: Random): ShortArray {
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
     * Sekiro-inspired chilling Peril Kanji「危」sound:
     * Deep ominous taiko/iron sub-boom + harsh metallic blade draw rasp + eerie tritone dread chime.
     */
    private fun synthesizeDangerBell(rng: Random): ShortArray {
        val count = (sampleRate * 0.64f).toInt()
        val out = ShortArray(count)
        var subPhase = 0.0
        var prevNoise = 0.0
        for (i in 0 until count) {
            val t = i.toFloat() / sampleRate
            val env = exp(-t * 3.8)
            val subFreq = 128.0 * exp(-t * 6.0) + 64.0
            subPhase += 2.0 * PI * subFreq / sampleRate
            val sub = sin(subPhase) * exp(-t * 5.2) * 0.52

            // Harsh dark metallic draw scrape
            val rawNoise = (rng.nextFloat() * 2f - 1f).toDouble()
            val rasp = (rawNoise - prevNoise * 0.85) * exp(-t * 14.0) * 0.32
            prevNoise = rawNoise

            // Chilling iron peril gong (dissonant tritone + minor second shimmer)
            val fm = sin(2.0 * PI * 1490.0 * t) * (1.8 * exp(-t * 45.0))
            val dissonant = (
                sin(2.0 * PI * 524.0 * t + fm) * 0.36 +
                    sin(2.0 * PI * 555.0 * t) * 0.32 +
                    sin(2.0 * PI * 742.0 * t) * 0.24 +
                    sin(2.0 * PI * 2210.0 * t) * exp(-t * 9.0) * 0.20
                ) * env

            val raw = (sub + rasp + dissonant) * 0.86
            val shaped = (raw / (1.0 + kotlin.math.abs(raw) * 0.30)).coerceIn(-1.0, 1.0)
            out[i] = (shaped * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    private fun synthesizeShockwaveSlam(rng: Random): ShortArray {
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

    private fun synthesizeBeamFire(rng: Random, durationSec: Float): ShortArray {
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

    private fun synthesizeHurt(rng: Random): ShortArray {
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

    private fun synthesizePhase2Roar(rng: Random): ShortArray {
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

    /** Crisp ninja smoke-bomb poof + silk flutter burst when Yukina splits into clones. */
    private fun synthesizeClonePoof(rng: Random): ShortArray {
        val count = (sampleRate * 0.28f).toInt()
        val out = ShortArray(count)
        var phase = 0.0
        var lp = 0.0
        for (i in 0 until count) {
            val t = i.toDouble() / sampleRate
            val freq = 190.0 * exp(-t * 16.0) + 55.0
            phase += 2.0 * PI * freq / sampleRate
            val pop = sin(phase) * exp(-t * 14.0) * 0.62
            val rawNoise = (rng.nextFloat() * 2f - 1f).toDouble()
            lp += 0.28 * (rawNoise - lp)
            val smoke = lp * exp(-t * 9.0) * 0.68
            val chime = sin(2.0 * PI * 1980.0 * t) * exp(-t * 18.0) * 0.16
            val s = ((pop + smoke + chime) * 0.82).coerceIn(-1.0, 1.0)
            out[i] = (s * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    /** High-velocity aerodynamic dive-kick air slash for Boss 2's 100-Clone Storm. */
    private fun synthesizeFlyingKickWhoosh(rng: Random): ShortArray {
        val count = (sampleRate * 0.20f).toInt()
        val out = ShortArray(count)
        var lp = 0.0
        var prevNoise = 0.0
        for (i in 0 until count) {
            val p = i.toDouble() / count
            val env = sin(p * PI)
            val freq = 2600.0 - 1850.0 * p
            val alpha = (freq / sampleRate).coerceIn(0.03, 0.85)
            val raw = (rng.nextFloat() * 2f - 1f).toDouble()
            val hp = raw - prevNoise * 0.72
            prevNoise = raw
            lp += alpha * (hp - lp)
            val whistle = sin(2.0 * PI * (1280.0 - 640.0 * p) * (i.toDouble() / sampleRate)) * 0.16
            val s = ((lp * 0.85 + whistle) * env * 0.44).coerceIn(-1.0, 1.0)
            out[i] = (s * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }
}
