package com.example.engine

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

/**
 * Real procedural harmonic audio synthesizer (`AudioTrack`) synchronized to swarm resonance,
 * active hexagram frequencies, and Dragon3D duality snaps.
 */
class SwarmAudioEngine {
    private var audioTrack: AudioTrack? = null
    private var synthJob: Job? = null

    @Volatile
    private var enabled: Boolean = false

    @Volatile
    private var baseFrequencyHz: Float = 220f

    @Volatile
    private var resonanceFactor: Float = 0.6f

    @Volatile
    private var thermalIntensity: Float = 0.2f

    fun setAudioEnabled(
        isEnabled: Boolean,
        scope: CoroutineScope
    ) {
        enabled = isEnabled
        if (isEnabled && synthJob == null) {
            startSynth(scope)
        } else if (!isEnabled) {
            stopSynth()
        }
    }

    fun updateTelemetry(
        frequencyHz: Float,
        resonance: Float,
        thermal: Float
    ) {
        baseFrequencyHz = frequencyHz.coerceIn(110f, 660f)
        resonanceFactor = resonance.coerceIn(0f, 1f)
        thermalIntensity = thermal.coerceIn(0f, 1f)
    }

    fun playSnapChime(scope: CoroutineScope) {
        if (!enabled) return
        scope.launch(Dispatchers.Default) {
            val prevFreq = baseFrequencyHz
            baseFrequencyHz = (prevFreq * 1.5f).coerceAtMost(880f)
            delay(140)
            baseFrequencyHz = prevFreq
        }
    }

    private fun startSynth(scope: CoroutineScope) {
        val sampleRate = 22050
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(2048)

        val track = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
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
                .setBufferSizeInBytes(minBuf)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        }.getOrNull() ?: return

        audioTrack = track
        runCatching { track.play() }

        synthJob = scope.launch(Dispatchers.Default) {
            val chunk = ShortArray(1024)
            var phase1 = 0.0
            var phase2 = 0.0
            var phase3 = 0.0
            val twoPi = 2.0 * PI

            while (isActive && enabled) {
                val f1 = baseFrequencyHz.toDouble()
                val f2 = f1 * (1.25 + resonanceFactor * 0.25) // Fifth / Major third blend
                val f3 = f1 * 2.0
                val res = resonanceFactor.toDouble()
                val thm = thermalIntensity.toDouble()

                for (i in chunk.indices) {
                    val s1 = sin(phase1) * 0.45
                    val s2 = sin(phase2) * (0.25 * res)
                    val s3 = sin(phase3) * (0.14 * thm)
                    val sample = ((s1 + s2 + s3) * 2800.0).toInt().coerceIn(-32767, 32767)
                    chunk[i] = sample.toShort()

                    phase1 = (phase1 + twoPi * f1 / sampleRate) % twoPi
                    phase2 = (phase2 + twoPi * f2 / sampleRate) % twoPi
                    phase3 = (phase3 + twoPi * f3 / sampleRate) % twoPi
                }
                runCatching { track.write(chunk, 0, chunk.size) }
            }
        }
    }

    fun stopSynth() {
        enabled = false
        synthJob?.cancel()
        synthJob = null
        runCatching {
            audioTrack?.pause()
            audioTrack?.flush()
            audioTrack?.release()
        }
        audioTrack = null
    }
}
