package com.arslan.customanimator.notify

import android.content.Context
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import com.arslan.customanimator.notify.service.AodManager
import com.arslan.customanimator.utils.AlwaysOnDisplayManager
import kotlinx.coroutines.Job
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowBuild

@RunWith(RobolectricTestRunner::class)
class AodManagerTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val resolver = context.contentResolver
    private val state = context.getSharedPreferences("notify_aod_state", Context.MODE_PRIVATE)
    private val manager = AodManager(context)

    @Test
    fun aodTurnedOnByRuleIsTurnedOffOnDismiss() {
        setAod(0)
        manager.start()
        manager.triggerAod(-1)
        waitUntil { readAod() == 1 }
        manager.stopAodForReason(-1)
        waitUntil { readAod() == 0 }
    }

    @Test
    fun aodEnabledBeforeNotificationStaysOn() {
        setAod(1)
        manager.start()
        manager.triggerAod(-1)
        Thread.sleep(SETTLE_MS)
        manager.stopAodForReason(-1)
        Thread.sleep(SETTLE_MS)
        manager.stop()
        assertEquals(1, readAod())
    }

    @Test
    fun aodReenabledByUserWhileRuleIsActiveStaysOn() {
        setAod(0)
        manager.start()
        manager.triggerAod(-1)
        waitUntil { readAod() == 1 }
        setAod(0)
        waitUntil { !state.getBoolean("owns_aod", false) }
        setAod(1)
        manager.stopAodForReason(-1)
        Thread.sleep(SETTLE_MS)
        assertEquals(1, readAod())
    }

    @Test
    fun aodWaitsForScreenWake() {
        setAod(0)
        val wake = Job()
        manager.triggerAod(-1, wake)
        Thread.sleep(SETTLE_MS)
        assertEquals(0, readAod())
        wake.complete()
        waitUntil { readAod() == 1 }
    }

    @Test
    fun dismissDuringScreenWakeCancelsPendingAod() {
        setAod(0)
        val wake = Job()
        manager.triggerAod(-1, wake)
        Thread.sleep(SETTLE_MS)
        manager.stopAodForReason(-1)
        Thread.sleep(SETTLE_MS)
        wake.complete()
        Thread.sleep(SETTLE_MS)
        assertEquals(0, readAod())
    }

    @Test
    fun aodEnabledBeforeScreenWakeIsLeftToUser() {
        setAod(1)
        val wake = Job()
        manager.triggerAod(-1, wake)
        Thread.sleep(SETTLE_MS)
        setAod(0)
        wake.complete()
        Thread.sleep(SETTLE_MS)
        assertEquals(0, readAod())
    }

    @Test
    fun oneUiAodEnabledBeforeNotificationIsNotTouched() {
        ShadowBuild.setManufacturer("samsung")
        setAod(0)
        Settings.System.putInt(resolver, AlwaysOnDisplayManager.ONEUI_AOD_MODE, 1)
        manager.triggerAod(-1)
        Thread.sleep(SETTLE_MS)
        assertEquals(0, readAod())
        assertEquals(false, state.getBoolean("owns_aod", false))
    }

    private fun setAod(value: Int) {
        Settings.Secure.putInt(resolver, AlwaysOnDisplayManager.DOZE_ALWAYS_ON, value)
    }

    private fun readAod(): Int = Settings.Secure.getInt(resolver, AlwaysOnDisplayManager.DOZE_ALWAYS_ON, -1)

    private fun waitUntil(condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + TIMEOUT_MS
        while (!condition() && System.currentTimeMillis() < deadline) Thread.sleep(10)
        assertTrue(condition())
    }

    @Test
    fun unsetSettingFollowsSystemDefault() {
        val resources = android.content.res.Resources.getSystem()
        val id = resources.getIdentifier("config_dozeAlwaysOnEnabled", "bool", "android")
        assertEquals(id != 0 && resources.getBoolean(id), AlwaysOnDisplayManager.isActive(resolver))
    }

    private companion object {
        const val SETTLE_MS = 300L
        const val TIMEOUT_MS = 5_000L
    }
}
