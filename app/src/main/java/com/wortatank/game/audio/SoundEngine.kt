package com.wortatank.game.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/**
 * Pure Native Android PCM Synthesizer (AudioTrack — ZERO audio files needed!).
 * Synthesizes PCM off the game loop on daemon worker threads and supports clean shutdown.
 */
class SoundEngine {
    @Volatile
    var muted: Boolean = false

    private val sampleRate = 22050
    private val executor = Executors.newCachedThreadPool { r ->
        Thread(r, "WortaSoundThread").apply { isDaemon = true }
    }
    @Volatile
    private var lastAimTickMs = 0L

    private fun playAsync(synth: () -> ShortArray) {
        if (muted || executor.isShutdown) return
        try {
            executor.execute {
                if (muted) return@execute
                val samples = try { synth() } catch (_: Throwable) { return@execute }
                if (samples.isEmpty()) return@execute
                try {
                    val minBuf = AudioTrack.getMinBufferSize(
                        sampleRate,
                        AudioFormat.CHANNEL_OUT_MONO,
                        AudioFormat.ENCODING_PCM_16BIT
                    )
                    val byteLen = samples.size * 2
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
                        .setBufferSizeInBytes(maxOf(minBuf, byteLen))
                        .setTransferMode(AudioTrack.MODE_STATIC)
                        .build()
                    track.write(samples, 0, samples.size)
                    track.play()
                    Thread.sleep((samples.size * 1000L / sampleRate) + 40L)
                    track.stop()
                    track.release()
                } catch (_: Throwable) {
                }
            }
        } catch (_: Throwable) {
        }
    }

    fun playCannon() {
        playAsync {
            val len = (sampleRate * 0.28).toInt()
            val out = ShortArray(len)
            for (i in 0 until len) {
                val t = i.toDouble() / sampleRate
                val env = exp(-t * 11.0)
                val freq = 155.0 * exp(-t * 6.5) + 32.0
                val tone = sin(2.0 * PI * freq * t) * 0.65
                val noise = (Random.nextDouble() * 2.0 - 1.0) * exp(-t * 16.0) * 0.45
                out[i] = ((tone + noise) * env * 26000.0).toInt().coerceIn(-32767, 32767).toShort()
            }
            out
        }
    }

    fun playRocket() {
        playAsync {
            val len = (sampleRate * 0.42).toInt()
            val out = ShortArray(len)
            var lp = 0.0
            for (i in 0 until len) {
                val p = i.toDouble() / len
                val env = sin(p * PI)
                val raw = Random.nextDouble() * 2.0 - 1.0
                lp = lp * 0.72 + raw * 0.28
                out[i] = (lp * env * 18000.0).toInt().coerceIn(-32767, 32767).toShort()
            }
            out
        }
    }

    fun playExplosion(scale: Float = 1f) {
        playAsync {
            val dur = (0.55 + scale.coerceIn(0.6f, 1.8f) * 0.35).coerceAtMost(1.3)
            val len = (sampleRate * dur).toInt()
            val out = ShortArray(len)
            var lp = 0.0
            for (i in 0 until len) {
                val t = i.toDouble() / sampleRate
                val env = (1.0 - i.toDouble() / len).pow(1.45)
                val sub = sin(2.0 * PI * (92.0 * exp(-t * 3.5) + 22.0) * t) * 0.58
                val noise = Random.nextDouble() * 2.0 - 1.0
                lp = lp * 0.84 + noise * 0.16
                out[i] = ((sub + lp * 0.85) * env * 28000.0).toInt().coerceIn(-32767, 32767).toShort()
            }
            out
        }
    }

    fun playHitMarker(isCrit: Boolean) {
        playAsync {
            val len = (sampleRate * 0.12).toInt()
            val out = ShortArray(len)
            val f = if (isCrit) 1320.0 else 920.0
            for (i in 0 until len) {
                val t = i.toDouble() / sampleRate
                val env = exp(-t * 28.0)
                val s = sin(2.0 * PI * f * t) + (if (isCrit) 0.5 * sin(2.0 * PI * f * 1.5 * t) else 0.0)
                out[i] = (s * env * 16000.0).toInt().coerceIn(-32767, 32767).toShort()
            }
            out
        }
    }

    fun playWhoopsie() {
        playAsync {
            val len = (sampleRate * 0.36).toInt()
            val out = ShortArray(len)
            for (i in 0 until len) {
                val t = i.toDouble() / sampleRate
                val freq = when {
                    t < 0.11 -> 520.0 + t * 900.0
                    t < 0.22 -> 780.0 + (t - 0.11) * 1100.0
                    else -> 1040.0 + (t - 0.22) * 800.0
                }
                val env = sin((i.toDouble() / len) * PI)
                out[i] = (sin(2.0 * PI * freq * t) * env * 18000.0).toInt().coerceIn(-32767, 32767).toShort()
            }
            out
        }
    }

    fun playFunnyMiss() {
        playAsync {
            val len = (sampleRate * 0.34).toInt()
            val out = ShortArray(len)
            for (i in 0 until len) {
                val t = i.toDouble() / sampleRate
                val freq = 420.0 * exp(-t * 2.6)
                val env = (1.0 - i.toDouble() / len)
                out[i] = (sin(2.0 * PI * freq * t) * env * 15000.0).toInt().coerceIn(-32767, 32767).toShort()
            }
            out
        }
    }

    fun playMultiHit(count: Int) {
        playAsync {
            val notes = if (count >= 3) doubleArrayOf(440.0, 554.0, 659.0, 880.0) else doubleArrayOf(440.0, 587.0, 740.0)
            val step = (sampleRate * 0.09).toInt()
            val out = ShortArray(notes.size * step + (sampleRate * 0.12).toInt())
            notes.forEachIndexed { idx, freq ->
                val start = idx * step
                for (j in 0 until step) {
                    val t = j.toDouble() / sampleRate
                    val env = exp(-t * 10.0)
                    val v = (sin(2.0 * PI * freq * t) * env * 17000.0).toInt()
                    out[start + j] = (out[start + j] + v).coerceIn(-32767, 32767).toShort()
                }
            }
            out
        }
    }

    fun playAimTick() {
        val now = System.currentTimeMillis()
        if (now - lastAimTickMs < 80L) return
        lastAimTickMs = now
        playAsync {
            val len = (sampleRate * 0.025).toInt()
            val out = ShortArray(len)
            for (i in 0 until len) {
                val t = i.toDouble() / sampleRate
                val env = exp(-t * 90.0)
                out[i] = (sin(2.0 * PI * 1450.0 * t) * env * 7500.0).toInt().toShort()
            }
            out
        }
    }

    fun playVictory() {
        playMultiHit(3)
    }

    fun shutdown() {
        try {
            executor.shutdownNow()
        } catch (_: Throwable) {
        }
    }
}
