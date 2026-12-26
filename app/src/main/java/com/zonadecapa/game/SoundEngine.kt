package com.zonadecapa.game

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Low-latency procedural sound effects synthesizer using Android AudioTrack.
 * Generates crisp weapon shots, headshot ("capa") metallic chime, gloo wall deploy,
 * reload clicks, heal hum, and BOOYAH fanfare with zero external audio files.
 */
class SoundEngine {
    private val sampleRate = 22050
    private val executor = Executors.newSingleThreadExecutor()
    @Volatile var volume: Float = 0.85f
    @Volatile private var released = false

    private val mp40Clip = synthShot(durationSec = 0.08f, baseFreq = 260f, noiseMix = 0.65f, decay = 28f)
    private val scarClip = synthShot(durationSec = 0.13f, baseFreq = 190f, noiseMix = 0.72f, decay = 18f)
    private val desertClip = synthShot(durationSec = 0.18f, baseFreq = 145f, noiseMix = 0.78f, decay = 14f)
    private val m1887Clip = synthShot(durationSec = 0.24f, baseFreq = 92f, noiseMix = 0.88f, decay = 10f)
    private val bodyHitClip = synthTone(durationSec = 0.045f, freqStart = 680f, freqEnd = 420f, decay = 42f, amp = 0.45f)
    private val capaClip = synthCapaChime()
    private val glooClip = synthTone(durationSec = 0.20f, freqStart = 920f, freqEnd = 240f, decay = 12f, amp = 0.6f)
    private val reloadClip = synthReload()
    private val lootClip = synthTone(durationSec = 0.09f, freqStart = 580f, freqEnd = 920f, decay = 20f, amp = 0.42f)
    private val killClip = synthKillSting()
    private val booyahClip = synthBooyahChord()
    private val zoneTickClip = synthTone(durationSec = 0.10f, freqStart = 210f, freqEnd = 160f, decay = 18f, amp = 0.35f)

    fun playWeaponShot(weapon: WeaponType, gainScale: Float = 1f) {
        val clip = when (weapon) {
            WeaponType.MP40 -> mp40Clip
            WeaponType.M1887 -> m1887Clip
            WeaponType.DESERT -> desertClip
            WeaponType.SCAR -> scarClip
        }
        playClip(clip, gainScale)
    }

    fun playHit(isHeadshot: Boolean) {
        playClip(if (isHeadshot) capaClip else bodyHitClip, 1f)
    }

    fun playGlooDeploy() = playClip(glooClip, 0.9f)
    fun playReload() = playClip(reloadClip, 0.7f)
    fun playLoot() = playClip(lootClip, 0.65f)
    fun playKill() = playClip(killClip, 0.95f)
    fun playBooyah() = playClip(booyahClip, 1f)
    fun playZoneTick() = playClip(zoneTickClip, 0.55f)

    private fun playClip(data: ShortArray, gainScale: Float) {
        val v = (volume * gainScale).coerceIn(0f, 1f)
        if (released || v <= 0.01f) return
        executor.execute {
            if (released) return@execute
            try {
                val track = AudioTrack.Builder()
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
                    .setBufferSizeInBytes(data.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                track.write(data, 0, data.size)
                track.setVolume(v)
                track.play()
                Thread.sleep(((data.size.toFloat() / sampleRate) * 1000f).toLong() + 30L)
                track.release()
            } catch (_: Throwable) {
                // Ignore transient AudioTrack errors on restricted emulators
            }
        }
    }

    fun release() {
        released = true
        executor.shutdownNow()
    }

    private fun synthShot(durationSec: Float, baseFreq: Float, noiseMix: Float, decay: Float): ShortArray {
        val n = (sampleRate * durationSec).toInt()
        val out = ShortArray(n)
        val rng = Random(42)
        var phase = 0.0
        for (i in 0 until n) {
            val t = i.toFloat() / sampleRate
            val env = exp(-decay * t)
            val freq = baseFreq * (1f + 1.6f * exp(-35f * t))
            phase += 2.0 * PI * freq / sampleRate
            val body = sin(phase).toFloat()
            val noise = rng.nextFloat() * 2f - 1f
            val s = (body * (1f - noiseMix) + noise * noiseMix) * env * 0.85f
            out[i] = (s.coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    private fun synthTone(durationSec: Float, freqStart: Float, freqEnd: Float, decay: Float, amp: Float): ShortArray {
        val n = (sampleRate * durationSec).toInt()
        val out = ShortArray(n)
        var phase = 0.0
        for (i in 0 until n) {
            val frac = i.toFloat() / n
            val t = i.toFloat() / sampleRate
            val freq = freqStart + (freqEnd - freqStart) * frac
            phase += 2.0 * PI * freq / sampleRate
            val s = sin(phase).toFloat() * exp(-decay * t) * amp
            out[i] = (s.coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    private fun synthCapaChime(): ShortArray {
        val n = (sampleRate * 0.24f).toInt()
        val out = ShortArray(n)
        var p1 = 0.0
        var p2 = 0.0
        var pSub = 0.0
        for (i in 0 until n) {
            val t = i.toFloat() / sampleRate
            p1 += 2.0 * PI * 1560.0 / sampleRate
            p2 += 2.0 * PI * 2349.0 / sampleRate
            pSub += 2.0 * PI * (185.0 - 95.0 * (t / 0.24f).coerceIn(0f, 1f)) / sampleRate
            val env = exp(-12.5f * t)
            val subEnv = exp(-20f * t)
            val crack = if (i < 650) (Random.nextFloat() * 2f - 1f) * (1f - i / 650f) * 0.85f else 0f
            val s = ((sin(p1).toFloat() * 0.45f + sin(p2).toFloat() * 0.35f) * env +
                sin(pSub).toFloat() * subEnv * 0.55f + crack) * 0.92f
            out[i] = (s.coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    private fun synthReload(): ShortArray {
        val n = (sampleRate * 0.22f).toInt()
        val out = ShortArray(n)
        for (i in 0 until n) {
            val t = i.toFloat() / sampleRate
            val c1 = if (i in 0 until 900) exp(-45f * t) * sin(2.0 * PI * 520.0 * t).toFloat() else 0f
            val c2 = if (i in 2400 until 3400) exp(-45f * (t - 2400f / sampleRate)) * sin(2.0 * PI * 860.0 * t).toFloat() else 0f
            out[i] = (((c1 + c2) * 0.55f).coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    private fun synthKillSting(): ShortArray {
        val n = (sampleRate * 0.26f).toInt()
        val out = ShortArray(n)
        for (i in 0 until n) {
            val t = i.toFloat() / sampleRate
            val f = if (t < 0.09f) 523.25 else 783.99
            val env = exp(-11f * t)
            val s = sin(2.0 * PI * f * t).toFloat() * env * 0.58f
            out[i] = (s.coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    private fun synthBooyahChord(): ShortArray {
        val n = (sampleRate * 0.75f).toInt()
        val out = ShortArray(n)
        val freqs = doubleArrayOf(523.25, 659.25, 783.99, 1046.5)
        for (i in 0 until n) {
            val t = i.toFloat() / sampleRate
            var sum = 0f
            freqs.forEachIndexed { idx, f ->
                val start = idx * 0.06f
                if (t >= start) {
                    val lt = t - start
                    sum += sin(2.0 * PI * f * lt).toFloat() * exp(-4.2f * lt) * 0.24f
                }
            }
            out[i] = (sum.coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }
}
