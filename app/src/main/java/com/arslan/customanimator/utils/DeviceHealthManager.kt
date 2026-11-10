package com.arslan.customanimator.utils

import android.app.ActivityManager
import android.content.Context
import android.hardware.display.DisplayManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.text.format.DateUtils
import android.text.format.Formatter
import android.view.Display
import com.arslan.customanimator.R
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

enum class SpeakerChannel(val left: Boolean, val right: Boolean) {
    LEFT(true, false), BOTH(true, true), RIGHT(false, true)
}

enum class VibrationKind(val pattern: LongArray) {
    SHORT(longArrayOf(0, 60)),
    LONG(longArrayOf(0, 800)),
    PATTERN(longArrayOf(0, 100, 120, 100, 120, 400))
}

data class SensorReading(val type: Int, val values: List<Float>)

object DeviceHealthManager {

    private const val SAMPLE_RATE = 48_000
    private const val TONE_HZ = 1_000
    private const val AMPLITUDE = 0.6 * Short.MAX_VALUE

    val sensorTypes = listOf(
        Sensor.TYPE_ACCELEROMETER,
        Sensor.TYPE_GYROSCOPE,
        Sensor.TYPE_MAGNETIC_FIELD,
        Sensor.TYPE_GRAVITY,
        Sensor.TYPE_LIGHT,
        Sensor.TYPE_PROXIMITY,
        Sensor.TYPE_PRESSURE
    )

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

    fun availableSensorTypes(context: Context): Set<Int> {
        val sensorManager = context.getSystemService(SensorManager::class.java) ?: return emptySet()
        return sensorTypes.filter { sensorManager.getDefaultSensor(it) != null }.toSet()
    }

    fun sensorReadings(context: Context): Flow<SensorReading> = callbackFlow {
        val sensorManager = context.getSystemService(SensorManager::class.java)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                trySend(SensorReading(event.sensor.type, event.values.toList()))
            }

            override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit
        }
        sensorTypes.mapNotNull { sensorManager?.getDefaultSensor(it) }.forEach { sensor ->
            sensorManager?.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        }
        awaitClose { sensorManager?.unregisterListener(listener) }
    }

    fun deviceInfo(context: Context): List<Pair<Int, String>> = listOf(
        R.string.dh_info_model to "${Build.MANUFACTURER} ${Build.MODEL}",
        R.string.dh_info_codename to Build.DEVICE,
        R.string.dh_info_android to context.getString(R.string.dh_info_android_value, Build.VERSION.RELEASE, Build.VERSION.SDK_INT),
        R.string.dh_info_security_patch to Build.VERSION.SECURITY_PATCH,
        R.string.dh_info_build to Build.DISPLAY,
        R.string.dh_info_kernel to System.getProperty("os.version").orEmpty(),
        R.string.dh_info_processor to processorName(),
        R.string.dh_info_abis to Build.SUPPORTED_ABIS.joinToString(", "),
        R.string.dh_info_cores to Runtime.getRuntime().availableProcessors().toString(),
        R.string.dh_info_memory to totalMemory(context),
        R.string.dh_info_storage to storage(context),
        R.string.dh_info_display to display(context),
        R.string.dh_info_uptime to DateUtils.formatElapsedTime(SystemClock.elapsedRealtime() / 1000)
    )

    private fun processorName(): String =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) "${Build.SOC_MANUFACTURER} ${Build.SOC_MODEL}" else Build.HARDWARE

    private fun totalMemory(context: Context): String {
        val memoryInfo = ActivityManager.MemoryInfo()
        context.getSystemService(ActivityManager::class.java)?.getMemoryInfo(memoryInfo)
        return Formatter.formatShortFileSize(context, memoryInfo.totalMem)
    }

    private fun storage(context: Context): String {
        val stat = StatFs(Environment.getDataDirectory().path)
        return context.getString(
            R.string.dh_info_storage_value,
            Formatter.formatShortFileSize(context, stat.availableBytes),
            Formatter.formatShortFileSize(context, stat.totalBytes)
        )
    }

    private fun display(context: Context): String {
        val display = context.getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY) ?: return ""
        val mode = display.mode
        val dpi = context.resources.displayMetrics.densityDpi
        return "${mode.physicalWidth} × ${mode.physicalHeight} · $dpi dpi · ${mode.refreshRate.roundToInt()} Hz"
    }
}
