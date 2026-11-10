package com.arslan.customanimator.utils

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.sin

enum class SpeakerChannel(val left: Boolean, val right: Boolean) {
    LEFT(true, false), BOTH(true, true), RIGHT(false, true)
}

object DeviceHealthManager {

    private const val SAMPLE_RATE = 48_000
    private const val TONE_HZ = 1_000
    private const val AMPLITUDE = 0.6 * Short.MAX_VALUE

    fun startTone(channel: SpeakerChannel): AudioTrack? = runCatching {
        val samples = toneSamples(channel)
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
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                    .build()
            )
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(samples.size * Short.SIZE_BYTES)
            .build()
            .apply {
                write(samples, 0, samples.size)
                setLoopPoints(0, SAMPLE_RATE, -1)
                play()
            }
    }.getOrNull()

    private fun toneSamples(channel: SpeakerChannel): ShortArray {
        val samples = ShortArray(SAMPLE_RATE * 2)
        for (frame in 0 until SAMPLE_RATE) {
            val value = (sin(2 * PI * TONE_HZ * frame / SAMPLE_RATE) * AMPLITUDE).toInt().toShort()
            samples[frame * 2] = if (channel.left) value else 0
            samples[frame * 2 + 1] = if (channel.right) value else 0
        }
        return samples
    }

    fun stopTone(track: AudioTrack?) {
        track?.runCatching {
            stop()
            release()
        }
    }
}
