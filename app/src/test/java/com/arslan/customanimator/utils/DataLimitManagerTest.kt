package com.arslan.customanimator.utils

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DataLimitManagerTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("data_limits", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("data_limit_state", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun limitsRoundTripAndClear() {
        val manager = DataLimitManager(context)
        manager.setLimit("com.example.video", DataLimit(300, block = true))
        manager.setLimit("com.example.chat", DataLimit(50, block = false))

        assertEquals(
            mapOf("com.example.video" to DataLimit(300, true), "com.example.chat" to DataLimit(50, false)),
            DataLimitManager(context).getLimits()
        )
        assertEquals(300_000_000L, manager.getLimits().getValue("com.example.video").bytes)

        manager.setLimit("com.example.video", null)
        assertEquals(setOf("com.example.chat"), manager.getLimits().keys)
    }

    @Test
    fun corruptLimitsReadAsEmpty() {
        context.getSharedPreferences("data_limits", Context.MODE_PRIVATE).edit().putString("limits", "{broken").commit()
        assertTrue(DataLimitManager(context).getLimits().isEmpty())
    }

    @Test
    fun notificationIsRememberedPerDayOnly() {
        val manager = DataLimitManager(context)
        manager.markNotified("com.example.video", 100)
        assertTrue(manager.wasNotified("com.example.video", 100))
        assertFalse(manager.wasNotified("com.example.chat", 100))

        manager.markNotified("com.example.chat", 101)
        assertFalse(manager.wasNotified("com.example.video", 100))
        assertTrue(manager.wasNotified("com.example.chat", 101))
    }

    @Test
    fun mobileUsageCountsOnlyTheRequestedDayOnMobile() {
        val today = DataLimitManager.today()
        val midnight = today * 86_400_000L - java.util.TimeZone.getDefault().getOffset(today * 86_400_000L)
        val usage = listOf(
            AppActivity(
                "com.example.video",
                listOf(
                    ActivityRecord(ActivityHistoryManager.NETWORK_MOBILE, midnight, bytes = 400),
                    ActivityRecord(ActivityHistoryManager.NETWORK_WIFI, midnight, bytes = 9_000),
                    ActivityRecord(ActivityHistoryManager.NETWORK_MOBILE, midnight - 86_400_000L, bytes = 700)
                ),
                3
            ),
            AppActivity("com.example.idle", listOf(ActivityRecord(ActivityHistoryManager.NETWORK_WIFI, midnight, bytes = 5)), 1)
        )

        assertEquals(mapOf("com.example.video" to 400L), DataLimitManager.mobileUsageOn(usage, today))
    }
}
