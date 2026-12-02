package com.arslan.customanimator.notify.service

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.PowerManager
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class ScreenWakeManager(private val context: Context) {

    private val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val scope = CoroutineScope(Dispatchers.Main.immediate)
    var wakeJob: Job? = null
        private set

    fun wakeScreen(durationSeconds: Int, pocketModeEnabled: Boolean) {
        wakeJob?.cancel()
        wakeJob = scope.launch {
            if (!pocketModeEnabled || !isInPocket()) holdScreenOn(durationSeconds)
        }
    }

    private suspend fun isInPocket(): Boolean {
        val proximitySensor = sensorManager.getDefaultSensor(Sensor.TYPE_PROXIMITY, true)
            ?: sensorManager.getDefaultSensor(Sensor.TYPE_PROXIMITY)
            ?: return false

        val covered = CompletableDeferred<Unit>()
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent?) {
                if (event != null && event.values[0] < proximitySensor.maximumRange) covered.complete(Unit)
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }

        val checkLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "CustomAnimator:NotifyPocketCheck")
        checkLock.acquire(PROXIMITY_WINDOW_MS + 500L)
        return try {
            sensorManager.registerListener(listener, proximitySensor, SensorManager.SENSOR_DELAY_FASTEST)
            withTimeoutOrNull(PROXIMITY_WINDOW_MS) { covered.await() } != null
        } finally {
            sensorManager.unregisterListener(listener)
            if (checkLock.isHeld) checkLock.release()
        }
    }

    private suspend fun holdScreenOn(durationSeconds: Int) {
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

    fun stop() {
        wakeJob?.cancel()
    }

    private companion object {
        const val PROXIMITY_WINDOW_MS = 800L
    }
}
