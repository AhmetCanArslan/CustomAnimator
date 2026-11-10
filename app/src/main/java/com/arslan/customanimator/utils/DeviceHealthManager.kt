package com.arslan.customanimator.utils

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import kotlin.math.PI
import kotlin.math.sin

enum class SpeakerChannel(val left: Boolean, val right: Boolean) {
    LEFT(true, false), BOTH(true, true), RIGHT(false, true)
}

enum class VibrationKind(val pattern: LongArray) {
    SHORT(longArrayOf(0, 60)),
    LONG(longArrayOf(0, 800)),
    PATTERN(longArrayOf(0, 100, 120, 100, 120, 400))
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

    fun hasVibrator(context: Context): Boolean = vibrator(context)?.hasVibrator() == true

    fun vibrate(context: Context, kind: VibrationKind): Boolean {
        val vibrator = vibrator(context)?.takeIf { it.hasVibrator() } ?: return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createWaveform(kind.pattern, -1))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(kind.pattern, -1)
        }
        return true
    }

    private fun vibrator(context: Context): Vibrator? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            context.getSystemService(Vibrator::class.java)
        }
}
