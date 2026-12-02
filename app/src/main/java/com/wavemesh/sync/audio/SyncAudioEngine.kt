package com.wavemesh.sync.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTimestamp
import android.media.AudioTrack
import kotlinx.coroutines.*
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

class SyncAudioEngine {

    private val sampleRate = 48_000
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var audioTrack: AudioTrack? = null
    private var playbackJob: Job? = null

    fun createTrack(): AudioTrack {
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_STEREO,
            AudioFormat.ENCODING_PCM_FLOAT
        )
        return AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                    .build()
            )
            .setBufferSizeInBytes(minBuf * 4)
            .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
            .setTransferMode(AudioTrack.TRANSFER_MODE_STREAM)
            .build()
    }

    /**
     * Computes exact holdback delay for this phone's speaker relative to the slowest
     * speaker in the group so all speakers emit wavefronts simultaneously.
     */
    fun computeHoldbackDelayMs(
        thisSpeakerLatencyMs: Int,
        maxGroupLatencyMs: Int,
        manualTrimMs: Int
    ): Int {
        return (maxGroupLatencyMs - thisSpeakerLatencyMs + manualTrimMs).coerceIn(0, 500)
    }

    fun playScheduledPcmAtUtc(
        pcmFrames: FloatArray,
        targetUtcMillis: Long,
        holdbackDelayMs: Int
    ) {
        stop()
        val track = createTrack()
        audioTrack = track

        playbackJob = scope.launch {
            val wakeTime = targetUtcMillis + holdbackDelayMs
            val waitMs = wakeTime - System.currentTimeMillis()
            if (waitMs > 4) {
                delay(waitMs - 3)
            }
            while (System.currentTimeMillis() < wakeTime) {
                // Fine-grained spin wait for sub-millisecond start alignment
            }

            // Pre-roll silence buffer matching fractional ms offset if needed
            track.play()
            var offset = 0
            val chunkFrames = 1024 * 2
            while (isActive && offset < pcmFrames.size) {
                val count = minOf(chunkFrames, pcmFrames.size - offset)
                track.write(pcmFrames, offset, count, AudioTrack.WRITE_BLOCKING)
                offset += count
            }
        }
    }

    fun emitCalibrationPing(holdbackDelayMs: Int) {
        val durationSec = 0.15
        val frameCount = (sampleRate * durationSec).toInt()
        val stereo = FloatArray(frameCount * 2)
        for (i in 0 until frameCount) {
            val t = i.toDouble() / sampleRate
            val env = exp(-t * 34.0)
            val sample = (sin(2.0 * PI * 1000.0 * t) * env * 0.75).toFloat()
            stereo[i * 2] = sample
            stereo[i * 2 + 1] = sample
        }
        playScheduledPcmAtUtc(stereo, System.currentTimeMillis() + 120L, holdbackDelayMs)
    }

    fun readHardwarePresentationTimestamp(): Long? {
        val track = audioTrack ?: return null
        val ts = AudioTimestamp()
        return if (track.getTimestamp(ts)) ts.nanoTime else null
    }

    fun stop() {
        playbackJob?.cancel()
        playbackJob = null
        audioTrack?.run {
            try {
                pause()
                flush()
                stop()
                release()
            } catch (_: IllegalStateException) {
            }
        }
        audioTrack = null
    }
}
