package com.arslan.customanimator.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AppOpsAuditManagerTest {

    @Test
    fun parsesDurationsWithEveryUnit() {
        assertEquals(93_784_005L, AppOpsAuditManager.parseDuration("1d2h3m4s5ms"))
        assertEquals(2_000L, AppOpsAuditManager.parseDuration("2s"))
        assertEquals(0L, AppOpsAuditManager.parseDuration("0"))
    }

    @Test
    fun uidModeWinsAndKeepsPackageAccessTime() {
        val output = """
            Uid mode: CAMERA: foreground
            CAMERA: allow; time=+3m2s ago; duration=+5s
            READ_CLIPBOARD: ignore; rejectTime=+1h ago
            WAKE_LOCK: allow; time=+10s ago (running)
        """.trimIndent()
        val ops = AppOpsAuditManager.parsePackageOps(output).associateBy { it.op }

        val camera = ops.getValue("CAMERA")
        assertEquals("foreground", camera.mode)
        assertTrue(camera.uidScoped)
        assertEquals(182_000L, camera.lastAccessAgoMs)

        val clipboard = ops.getValue("READ_CLIPBOARD")
        assertEquals("ignore", clipboard.mode)
        assertFalse(clipboard.uidScoped)
        assertEquals(null, clipboard.lastAccessAgoMs)

        assertTrue(ops.getValue("WAKE_LOCK").running)
    }

    @Test
    fun noOperationsYieldsEmptyList() {
        assertTrue(AppOpsAuditManager.parsePackageOps("No operations.").isEmpty())
    }

    @Test
    fun recentAccessKeepsSensitiveOpsSortedByRecency() {
        val output = """
            #com.example.one
            CAMERA: allow; time=+1h ago; duration=+5s
            #com.example.two
            RECORD_AUDIO: allow; time=+30s ago
            WAKE_LOCK: allow; time=+1s ago
            #com.example.three
        """.trimIndent()
        val recent = AppOpsAuditManager.parseRecent(output)

        assertEquals(listOf("com.example.two", "com.example.one"), recent.map { it.packageName })
        assertEquals(listOf(AppOp.RECORD_AUDIO, AppOp.CAMERA), recent.map { it.op })
    }

    @Test
    fun scanScriptSkipsUnsafePackageNames() {
        val script = AppOpsAuditManager.scanScript(listOf("com.example.one", "bad; rm -rf /"))
        assertTrue(script.contains("com.example.one"))
        assertFalse(script.contains("rm -rf"))
    }
}
