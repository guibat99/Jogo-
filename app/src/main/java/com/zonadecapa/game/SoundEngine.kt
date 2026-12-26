package com.zonadecapa.game

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaPlayer
import android.media.SoundPool
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Low-latency hybrid audio engine:
 * - Loads all 17 real 48kHz stereo WAV SFX from `assets/models/songs/` into Android SoundPool
 * - Plays the 20s `sfx_plane_rumble` loop via MediaPlayer during airplane flight
 * - Safely skips the invalid 1-byte placeholder file (`1`) and keeps procedural AudioTrack fallbacks
 */
class SoundEngine(context: Context? = null) {
    private val sampleRate = 22050
    private val executor = Executors.newSingleThreadExecutor()

    @Volatile var volume: Float = 0.85f
    @Volatile private var released = false

    private var soundPool: SoundPool? = null
    private var planePlayer: MediaPlayer? = null
    private var planePlaying = false

    private var sfxMp40 = 0
    private var sfxScar = 0
    private var sfxM1887 = 0
    private var sfxDesert = 0
    private var sfxHitBody = 0
    private var sfxHeadshot = 0
    private var sfxKill = 0
    private var sfxBooyah = 0
    private var sfxCountdownBeep = 0
    private var sfxFootstep = 0
    private var sfxGloo = 0
    private var sfxJumpWhoosh = 0
    private var sfxLoot = 0
    private var sfxMedkit = 0
    private var sfxParachuteOpen = 0
    private var sfxReload = 0
    private var sfxZoneTick = 0

    // Procedural fallbacks in case any asset fails to load on restricted devices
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

    init {
        if (context != null) {
            initRealAssets(context.applicationContext)
        }
    }

    private fun initRealAssets(appContext: Context) {
        try {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val pool = SoundPool.Builder()
                .setMaxStreams(14)
                .setAudioAttributes(attrs)
                .build()
            soundPool = pool

            val assets = appContext.assets
            val base = "models/songs/"

            fun loadWav(fileName: String): Int {
                return try {
                    assets.openFd(base + fileName).use { afd ->
                        pool.load(afd, 1)
                    }
                } catch (_: Throwable) {
                    0
                }
            }

            // Verified mapping from `app/src/main/assets/models/songs/`
            sfxMp40 = loadWav("(~0,10s_a_0,15s)_—_T_#1-1798258585493.wav")
            sfxScar = loadWav("(~0,15s_a_0,25s)_—_T_#1-1798258495727.wav")
            sfxHeadshot = loadWav("Iconic_headshot_impa_#4-1798259110677.wav")
            sfxKill = loadWav("Sharp,_impactful_kil_#1-1798259202074.wav")
            sfxBooyah = loadWav("sfx_booyah.wav_(~1,2_#3-1798259517149.wav")
            sfxCountdownBeep = loadWav("sfx_countdown_beep.w_#4-1798259968472.wav")
            sfxDesert = loadWav("sfx_desert_eagle.wav_#3-1798258888725.wav")
            sfxFootstep = loadWav("sfx_footstep.wav_(~0_#4-1798259922335.wav")
            sfxGloo = loadWav("sfx_gloo_deploy.wav__#2-1798259320182.wav")
            sfxHitBody = loadWav("sfx_hit_body.wav_(~0_#3-1798258962903.wav")
            sfxJumpWhoosh = loadWav("sfx_jump_whoosh.wav__#4-1798259635473.wav")
            sfxLoot = loadWav("sfx_loot_pickup.wav__#4-1798259357185.wav")
            sfxM1887 = loadWav("sfx_m1887.wav_(~0,30_#3-1798258627700.wav")
            sfxMedkit = loadWav("sfx_medkit.wav_(~0,8_#3-1798259716438.wav")
            sfxParachuteOpen = loadWav("sfx_parachute_open.w_#1-1798259691404.wav")
            sfxReload = loadWav("sfx_reload.wav_(~0,3_#4-1798259241663.wav")
            sfxZoneTick = loadWav("sfx_zone_tick.wav_(~_#2-1798259425918.wav")

            // Plane 20s looping rumble
            try {
                assets.openFd(base + "sfx_plane_rumble.wav_#3-1798259586557.wav").use { afd ->
                    planePlayer = MediaPlayer().apply {
                        setAudioAttributes(attrs)
                        setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                        isLooping = true
                        prepare()
                    }
                }
            } catch (_: Throwable) {
                planePlayer = null
            }
        } catch (_: Throwable) {
            soundPool = null
        }
    }

    private fun playSample(sampleId: Int, fallback: ShortArray?, gainScale: Float = 1f, rate: Float = 1f) {
        val v = (volume * gainScale).coerceIn(0f, 1f)
        if (released || v <= 0.01f) return
        val pool = soundPool
        if (pool != null && sampleId != 0) {
            pool.play(sampleId, v, v, 1, 0, rate.coerceIn(0.6f, 1.6f))
        } else if (fallback != null) {
            playClip(fallback, gainScale)
        }
    }

    fun playWeaponShot(weapon: WeaponType, gainScale: Float = 1f) {
        val rateJitter = 0.96f + Random.nextFloat() * 0.08f
        when (weapon) {
            WeaponType.MP40 -> playSample(sfxMp40, mp40Clip, gainScale * 0.85f, rateJitter)
            WeaponType.M1887 -> playSample(sfxM1887, m1887Clip, gainScale * 1.0f, rateJitter)
            WeaponType.DESERT -> playSample(sfxDesert, desertClip, gainScale * 0.95f, rateJitter)
            WeaponType.SCAR -> playSample(sfxScar, scarClip, gainScale * 0.90f, rateJitter)
        }
    }

    fun playHit(isHeadshot: Boolean) {
        if (isHeadshot) {
            playSample(sfxHeadshot, capaClip, 1.0f, 1.0f)
        } else {
            playSample(sfxHitBody, bodyHitClip, 0.85f, 0.96f + Random.nextFloat() * 0.08f)
        }
    }

    fun playGlooDeploy() = playSample(sfxGloo, glooClip, 0.95f)
    fun playReload() = playSample(sfxReload, reloadClip, 0.78f)
    fun playLoot() = playSample(sfxLoot, lootClip, 0.72f)
    fun playKill() = playSample(sfxKill, killClip, 0.95f)
    fun playBooyah() = playSample(sfxBooyah, booyahClip, 1.0f)
    fun playZoneTick() = playSample(sfxZoneTick, zoneTickClip, 0.60f)
    fun playCountdownBeep(finalSecond: Boolean = false) {
        playSample(sfxCountdownBeep, zoneTickClip, if (finalSecond) 0.95f else 0.68f, if (finalSecond) 1.3f else 1.0f)
    }
    fun playFootstep(sprinting: Boolean = false) {
        playSample(sfxFootstep, null, if (sprinting) 0.36f else 0.22f, if (sprinting) 1.12f else 0.95f + Random.nextFloat() * 0.1f)
    }
    fun playJumpWhoosh() = playSample(sfxJumpWhoosh, null, 0.82f)
    fun playMedkit() = playSample(sfxMedkit, lootClip, 0.85f)
    fun playParachuteOpen() = playSample(sfxParachuteOpen, glooClip, 0.95f)

    fun setPlaneLoopActive(active: Boolean) {
        if (released) return
        val mp = planePlayer ?: return
        try {
            val v = (volume * 0.62f).coerceIn(0f, 1f)
            mp.setVolume(v, v)
            if (active && !planePlaying) {
                mp.seekTo(0)
                mp.start()
                planePlaying = true
            } else if (!active && planePlaying) {
                mp.pause()
                planePlaying = false
            }
        } catch (_: Throwable) {
            planePlaying = false
        }
    }

    fun updatePlaneVolume() {
        if (!planePlaying || released) return
        try {
            val v = (volume * 0.62f).coerceIn(0f, 1f)
            planePlayer?.setVolume(v, v)
        } catch (_: Throwable) {
        }
    }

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
            }
        }
    }

    fun release() {
        released = true
        try {
            planePlayer?.stop()
            planePlayer?.release()
        } catch (_: Throwable) {
        }
        planePlayer = null
        try {
            soundPool?.release()
        } catch (_: Throwable) {
        }
        soundPool = null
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
        var p1 = 0.0; var p2 = 0.0; var pSub = 0.0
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
