package com.example.game.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.example.game.model.SfxEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.tanh

/**
 * Zero-dependency procedural PCM sound synthesizer for KAGE — O Último Trovão.
 * Synthesizes crisp katana whooshes, resonant steel parries, thunder crackles,
 * heavy boss earth slams, arrow cuts, and sanctuary chimes at 22.05 kHz 16-bit PCM.
 */
class KageAudioEngine {

    private val sampleRate = 22050
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val bank: Map<SfxEvent, ShortArray> by lazy { buildSoundBank() }

    @Volatile
    var muted: Boolean = false

    fun warmUp() {
        scope.launch {
            bank.size // Pre-synthesizes all clips off the main thread
        }
    }

    fun play(event: SfxEvent) {
        if (muted) return
        val pcm = bank[event] ?: return
        scope.launch {
            playPcmStatic(pcm)
        }
    }

    fun release() {
        scope.cancel()
    }

    private fun playPcmStatic(pcm: ShortArray) {
        var track: AudioTrack? = null
        try {
            val byteLen = pcm.size * 2
            val minBuf = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            val bufferSize = maxOf(byteLen, if (minBuf > 0) minBuf else byteLen)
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
                .setBufferSizeInBytes(bufferSize)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()

            track.write(pcm, 0, pcm.size)
            track.play()
            val durMs = (pcm.size * 1000L / sampleRate) + 45L
            Thread.sleep(durMs)
        } catch (_: Throwable) {
            // Safe no-op on muted/headless audio hardware
        } finally {
            try {
                track?.stop()
                track?.release()
            } catch (_: Throwable) {
            }
        }
    }

    private fun buildSoundBank(): Map<SfxEvent, ShortArray> {
        return mapOf(
            SfxEvent.SLASH_LIGHT to synthWhoosh(0.11f, 920f, 320f, 0.50f, metallicFreq = 1650f),
            SfxEvent.SLASH_HEAVY to synthWhoosh(0.18f, 640f, 150f, 0.72f, metallicFreq = 980f),
            SfxEvent.SLASH_LAUNCHER to synthWhoosh(0.15f, 380f, 1280f, 0.62f, metallicFreq = 1920f),
            SfxEvent.HIT_LIGHT to synthImpact(0.10f, 220f, 70f, 0.65f, crack = 0.45f),
            SfxEvent.HIT_HEAVY to synthImpact(0.18f, 170f, 44f, 0.85f, crack = 0.65f),
            SfxEvent.PARRY_PERFECT to synthParryClang(),
            SfxEvent.GUARD_BLOCK to synthImpact(0.09f, 520f, 210f, 0.55f, crack = 0.35f),
            SfxEvent.DASH to synthWhoosh(0.13f, 1400f, 420f, 0.46f, metallicFreq = 0f),
            SfxEvent.PERFECT_DODGE to synthShimmer(0.24f, 880f, 1760f, 0.68f),
            SfxEvent.POWER_LIGHTNING to synthThunderSlash(),
            SfxEvent.BOSS_SLAM to synthImpact(0.32f, 95f, 28f, 0.92f, crack = 0.55f),
            SfxEvent.BOSS_PHASE2 to synthBossRoar(),
            SfxEvent.JUMP to synthPitchSweep(0.09f, 210f, 440f, 0.36f),
            SfxEvent.LAND to synthImpact(0.07f, 130f, 55f, 0.35f, crack = 0.25f),
            SfxEvent.HEAL to synthChime(0.34f, floatArrayOf(523.25f, 659.25f, 783.99f, 1046.5f), 0.52f),
            SfxEvent.PLAYER_HURT to synthImpact(0.17f, 190f, 60f, 0.75f, crack = 0.50f),
            SfxEvent.CHECKPOINT to synthChime(0.45f, floatArrayOf(440f, 659.25f, 880f, 1318.5f), 0.58f),
            SfxEvent.ENEMY_DEATH to synthWhoosh(0.26f, 480f, 90f, 0.65f, metallicFreq = 320f),
            SfxEvent.ARROW_SHOOT to synthWhoosh(0.09f, 1800f, 720f, 0.38f, metallicFreq = 0f),
            SfxEvent.ARROW_CUT to synthShimmer(0.14f, 1320f, 2480f, 0.58f),
            SfxEvent.R01_COLLECT to synthChime(0.38f, floatArrayOf(587.33f, 880f, 1174.66f), 0.55f)
        )
    }

    private fun synthWhoosh(
        durSec: Float,
        fStart: Float,
        fEnd: Float,
        gain: Float,
        metallicFreq: Float
    ): ShortArray {
        val n = (sampleRate * durSec).toInt()
        val out = ShortArray(n)
        var seed = 0x1234567
        var lp = 0f
        var phase = 0.0
        for (i in 0 until n) {
            val t = i.toFloat() / n
            val env = sin(t * PI).toFloat() * exp(-t * 2.1f)
            seed = seed * 1664525 + 1013904223
            val white = ((seed shr 16) and 0x7FFF) / 16384f - 1f
            val cutoff = (fStart + (fEnd - fStart) * t) / sampleRate
            lp += (white - lp) * (cutoff * 3.5f).coerceIn(0.02f, 0.85f)
            val hp = white - lp
            var s = (lp * 0.65f + hp * 0.35f) * env
            if (metallicFreq > 0f) {
                phase += 2.0 * PI * (metallicFreq * (1.0 - 0.25 * t)) / sampleRate
                s += sin(phase).toFloat() * env * 0.24f
            }
            out[i] = (tanh((s * gain * 1.4f).toDouble()) * 29000.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun synthImpact(
        durSec: Float,
        fStart: Float,
        fEnd: Float,
        gain: Float,
        crack: Float
    ): ShortArray {
        val n = (sampleRate * durSec).toInt()
        val out = ShortArray(n)
        var seed = 0x7654321
        var phase = 0.0
        for (i in 0 until n) {
            val t = i.toFloat() / n
            val freq = fStart + (fEnd - fStart) * (t * 0.8f)
            phase += 2.0 * PI * freq / sampleRate
            val bodyEnv = exp(-t * 6.5f)
            val crackEnv = exp(-t * 24f)
            seed = seed * 1664525 + 1013904223
            val noise = ((seed shr 16) and 0x7FFF) / 16384f - 1f
            val sample = sin(phase).toFloat() * bodyEnv + noise * crack * crackEnv
            out[i] = (tanh((sample * gain * 1.5f).toDouble()) * 30000.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun synthParryClang(): ShortArray {
        val durSec = 0.34f
        val n = (sampleRate * durSec).toInt()
        val out = ShortArray(n)
        val freqs = floatArrayOf(1180f, 1775f, 2640f, 3520f)
        val decays = floatArrayOf(7.5f, 9.0f, 12.0f, 16.0f)
        var seed = 0x9988776
        for (i in 0 until n) {
            val sec = i.toFloat() / sampleRate
            val t = i.toFloat() / n
            var s = 0f
            for (k in freqs.indices) {
                s += sin(2.0 * PI * freqs[k] * sec).toFloat() * exp(-t * decays[k]) * (0.42f / (k + 1))
            }
            seed = seed * 1664525 + 1013904223
            val spark = (((seed shr 16) and 0x7FFF) / 16384f - 1f) * exp(-t * 28f) * 0.55f
            out[i] = (tanh(((s + spark) * 1.35f).toDouble()) * 30500.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun synthThunderSlash(): ShortArray {
        val durSec = 0.28f
        val n = (sampleRate * durSec).toInt()
        val out = ShortArray(n)
        var seed = 0x55AA331
        var phase = 0.0
        for (i in 0 until n) {
            val t = i.toFloat() / n
            val freq = 860f * exp(-t * 3.0f) + 95f
            phase += 2.0 * PI * freq / sampleRate
            seed = seed * 1664525 + 1013904223
            val noise = ((seed shr 16) and 0x7FFF) / 16384f - 1f
            val crackle = if (i % 19 < 4) noise * 0.9f else noise * 0.35f
            val env = exp(-t * 4.2f)
            val s = (sin(phase).toFloat() * 0.55f + crackle * 0.70f) * env
            out[i] = (tanh((s * 1.5f).toDouble()) * 30500.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun synthBossRoar(): ShortArray {
        val durSec = 0.48f
        val n = (sampleRate * durSec).toInt()
        val out = ShortArray(n)
        var seed = 0x2468135
        var p1 = 0.0
        var p2 = 0.0
        for (i in 0 until n) {
            val t = i.toFloat() / n
            val env = (t * 8f).coerceAtMost(1f) * exp(-t * 3.0f)
            p1 += 2.0 * PI * (72f - 28f * t) / sampleRate
            p2 += 2.0 * PI * (146f - 45f * t) / sampleRate
            seed = seed * 1664525 + 1013904223
            val rumble = (((seed shr 16) and 0x7FFF) / 16384f - 1f) * 0.45f
            val s = (sin(p1).toFloat() * 0.65f + sin(p2).toFloat() * 0.35f + rumble) * env
            out[i] = (tanh((s * 1.6f).toDouble()) * 30500.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun synthPitchSweep(durSec: Float, fStart: Float, fEnd: Float, gain: Float): ShortArray {
        val n = (sampleRate * durSec).toInt()
        val out = ShortArray(n)
        var phase = 0.0
        for (i in 0 until n) {
            val t = i.toFloat() / n
            phase += 2.0 * PI * (fStart + (fEnd - fStart) * t) / sampleRate
            val env = sin(t * PI).toFloat() * exp(-t * 2.0f)
            out[i] = (sin(phase).toFloat() * env * gain * 28000f).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun synthShimmer(durSec: Float, f1: Float, f2: Float, gain: Float): ShortArray {
        val n = (sampleRate * durSec).toInt()
        val out = ShortArray(n)
        var p1 = 0.0
        var p2 = 0.0
        for (i in 0 until n) {
            val t = i.toFloat() / n
            p1 += 2.0 * PI * (f1 + 260f * t) / sampleRate
            p2 += 2.0 * PI * (f2 + 340f * t) / sampleRate
            val env = (t * 14f).coerceAtMost(1f) * exp(-t * 5.2f)
            val s = (sin(p1).toFloat() * 0.55f + sin(p2).toFloat() * 0.45f) * env
            out[i] = (s * gain * 29000f).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun synthChime(durSec: Float, notes: FloatArray, gain: Float): ShortArray {
        val n = (sampleRate * durSec).toInt()
        val out = ShortArray(n)
        for (i in 0 until n) {
            val sec = i.toFloat() / sampleRate
            var s = 0f
            for (k in notes.indices) {
                val onset = k * 0.055f
                if (sec >= onset) {
                    val lt = sec - onset
                    val env = (lt * 40f).coerceAtMost(1f) * exp(-lt * 8.5f)
                    s += sin(2.0 * PI * notes[k] * lt).toFloat() * env * 0.35f
                }
            }
            out[i] = (tanh((s * gain * 1.4f).toDouble()) * 29000.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }
}
