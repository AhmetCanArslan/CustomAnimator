package com.arslan.customanimator.notify.service

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.PowerManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class ScreenWakeManager(private val context: Context) {

    private val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val scope = CoroutineScope(Dispatchers.Main)
    private var wakeJob: Job? = null
    private var proximityListener: SensorEventListener? = null

    fun wakeScreen(durationSeconds: Int, pocketModeEnabled: Boolean) {
        wakeJob?.cancel()
        unregisterProximityListener()

        if (pocketModeEnabled) {
            checkProximityAndWake(durationSeconds)
        } else {
            performWake(durationSeconds)
        }
    }

    private fun checkProximityAndWake(durationSeconds: Int) {
        val proximitySensor = sensorManager.getDefaultSensor(Sensor.TYPE_PROXIMITY, true)
            ?: sensorManager.getDefaultSensor(Sensor.TYPE_PROXIMITY)
        if (proximitySensor == null) {
            performWake(durationSeconds)
            return
        }

        val checkLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "CustomAnimator:NotifyPocketCheck")
        checkLock.acquire(PROXIMITY_WINDOW_MS + 500L)
        var handled = false

        fun finish(wake: Boolean) {
            if (handled) return
            handled = true
            unregisterProximityListener()
            if (wake) performWake(durationSeconds)
            if (checkLock.isHeld) checkLock.release()
        }

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent?) {
                if (event != null && event.values[0] < proximitySensor.maximumRange) finish(false)
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }

        proximityListener = listener
        sensorManager.registerListener(listener, proximitySensor, SensorManager.SENSOR_DELAY_FASTEST)

        scope.launch {
            delay(PROXIMITY_WINDOW_MS)
            finish(true)
        }
    }

    private fun unregisterProximityListener() {
        proximityListener?.let {
            try {
                sensorManager.unregisterListener(it)
            } catch (_: Exception) {}
            proximityListener = null
        }
    }

    private fun performWake(durationSeconds: Int) {
        wakeJob = scope.launch {
            @Suppress("DEPRECATION")
            val wakeLock = powerManager.newWakeLock(
                PowerManager.FULL_WAKE_LOCK
                        or PowerManager.ACQUIRE_CAUSES_WAKEUP
                        or PowerManager.ON_AFTER_RELEASE,
                "CustomAnimator:NotifyScreenWake"
            )
            try {
                if (durationSeconds > 0) {
                    wakeLock.acquire(durationSeconds * 1000L)
                    delay(durationSeconds * 1000L)
                } else {
                    wakeLock.acquire(100L)
                    delay(100L)
                }
            } finally {
                if (wakeLock.isHeld) wakeLock.release()
            }
        }
    }

    fun stop() {
        wakeJob?.cancel()
        unregisterProximityListener()
    }

    private companion object {
        const val PROXIMITY_WINDOW_MS = 800L
    }
}
