package com.arslan.customanimator.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AppTargetReportTest {

    @Test
    fun appsTwoVersionsBehindAreOutdated() {
        assertTrue(AppTargetReport.isOutdated(34, deviceSdk = 36))
        assertFalse(AppTargetReport.isOutdated(35, deviceSdk = 36))
        assertFalse(AppTargetReport.isOutdated(36, deviceSdk = 36))
    }

    @Test
    fun olderTargetsSkipMoreProtections() {
        assertEquals(TargetRisk.entries, AppTargetReport.risks(22))
        assertEquals(listOf(TargetRisk.BACKGROUND_LOCATION, TargetRisk.LEGACY_STORAGE), AppTargetReport.risks(28))
        assertEquals(listOf(TargetRisk.LEGACY_STORAGE), AppTargetReport.risks(29))
        assertTrue(AppTargetReport.risks(30).isEmpty())
    }

    @Test
    fun namesAndroidVersions() {
        assertEquals("12L", AppTargetReport.androidVersion(32))
        assertEquals("16", AppTargetReport.androidVersion(36))
        assertEquals("40", AppTargetReport.androidVersion(40))
    }
}
