package com.arslan.customanimator.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PermissionReportManagerTest {

    @Test
    fun groupsGrantedPermissionsByTypeAndDropsEmptyGroups() {
        val report = PermissionReportManager.groupByPermission(
            mapOf(
                "com.maps" to listOf(
                    "android.permission.ACCESS_FINE_LOCATION",
                    "android.permission.ACCESS_BACKGROUND_LOCATION",
                    "android.permission.POST_NOTIFICATIONS"
                ),
                "com.camera" to listOf("android.permission.CAMERA", "android.permission.ACCESS_COARSE_LOCATION"),
                "com.custom" to listOf("com.vendor.permission.SECRET"),
                "com.none" to emptyList()
            )
        )

        assertEquals(setOf(PermissionGroup.LOCATION, PermissionGroup.CAMERA, PermissionGroup.NOTIFICATIONS), report.keys)
        assertEquals(
            listOf(
                PermissionHolder(
                    "com.maps",
                    listOf("android.permission.ACCESS_FINE_LOCATION", "android.permission.ACCESS_BACKGROUND_LOCATION")
                ),
                PermissionHolder("com.camera", listOf("android.permission.ACCESS_COARSE_LOCATION"))
            ),
            report.getValue(PermissionGroup.LOCATION)
        )
        assertEquals(listOf(PermissionHolder("com.camera", listOf("android.permission.CAMERA"))), report.getValue(PermissionGroup.CAMERA))
    }

    @Test
    fun everyPermissionBelongsToOneGroup() {
        val all = PermissionGroup.entries.flatMap { it.permissions }
        assertEquals(all.size, all.toSet().size)
        assertTrue(all.all { it.startsWith("android.permission.") })
    }

    @Test
    fun emptyInputGivesEmptyReport() {
        assertFalse(PermissionReportManager.groupByPermission(emptyMap()).isNotEmpty())
    }
}
