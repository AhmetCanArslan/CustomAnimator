package com.arslan.customanimator.service

import android.os.SystemClock

class PowerKeyStateUserService : IPowerKeyStateUserService.Stub() {

    override fun destroy() {
        System.exit(0)
    }

    override fun awaitPowerReleased(timeoutMs: Long): Boolean {
        val devices = EvdevDevice.openButtonDevices().filter { it.hasPower }
        try {
            val deadline = SystemClock.uptimeMillis() + timeoutMs
            while (devices.any { it.isKeyDown(EvdevDevice.KEY_POWER) }) {
                if (SystemClock.uptimeMillis() >= deadline) return false
                SystemClock.sleep(POLL_INTERVAL_MS)
            }
            return true
        } finally {
            devices.forEach { it.close() }
        }
    }

    private companion object {
        const val POLL_INTERVAL_MS = 20L
    }
}
