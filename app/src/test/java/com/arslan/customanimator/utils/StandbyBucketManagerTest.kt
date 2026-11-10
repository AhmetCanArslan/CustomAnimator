package com.arslan.customanimator.utils

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class StandbyBucketManagerTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("standby_buckets", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun parsesEveryPackageLineAndSkipsNoise() {
        val output = """
            com.example.one: 10
            com.example.two: 45
            Warning: not a bucket line
            com.example.three: 50
        """.trimIndent()
        assertEquals(
            mapOf("com.example.one" to 10, "com.example.two" to 45, "com.example.three" to 50),
            StandbyBucketManager.parseBuckets(output)
        )
    }

    @Test
    fun overridesRoundTripAndClear() {
        val manager = StandbyBucketManager(context)
        manager.setOverride("com.example.one", StandbyBucket.RARE)
        manager.setOverride("com.example.two", StandbyBucket.RESTRICTED)
        assertEquals(
            mapOf("com.example.one" to StandbyBucket.RARE, "com.example.two" to StandbyBucket.RESTRICTED),
            manager.getOverrides()
        )
        manager.setOverride("com.example.one", null)
        assertEquals(mapOf("com.example.two" to StandbyBucket.RESTRICTED), manager.getOverrides())
    }

    @Test
    fun corruptOrUnknownStorageReadsAsEmpty() {
        val prefs = context.getSharedPreferences("standby_buckets", Context.MODE_PRIVATE)
        prefs.edit().putString("overrides", "not json").commit()
        assertTrue(StandbyBucketManager(context).getOverrides().isEmpty())
        prefs.edit().putString("overrides", """{"com.example.app":"bogus"}""").commit()
        assertTrue(StandbyBucketManager(context).getOverrides().isEmpty())
    }

    @Test
    fun bucketValuesMapBack() {
        StandbyBucket.entries.forEach { bucket ->
            assertEquals(bucket, StandbyBucket.fromValue(bucket.value))
            assertEquals(bucket, StandbyBucket.fromShellName(bucket.shellName))
        }
    }
}
