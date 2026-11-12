package com.arslan.customanimator.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
class TrackerScannerTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val descriptors = listOf(
        "Lcom/appsflyer/AppsFlyerLib;",
        "Lcom/example/MainActivity;",
        "Lcom/google/android/gms/ads/identifier/AdvertisingIdClient;",
        "Lio/sentry/Sentry;"
    )

    @Test
    fun readsTypeDescriptorsFromDex() {
        assertEquals(descriptors, TrackerScanner.typeDescriptors(dex(descriptors)))
    }

    @Test
    fun matchesTrackersByPackagePrefixOnly() {
        val names = TrackerScanner.match(descriptors).map { it.name }

        assertEquals(listOf("AppsFlyer", "Sentry"), names)
    }

    @Test
    fun scansEveryDexInEveryApk() {
        val base = apk("base.apk", "classes.dex" to dex(listOf("Lcom/example/A;")), "classes2.dex" to dex(listOf("Lcom/adjust/sdk/Adjust;")))
        val split = apk("split.apk", "classes.dex" to dex(listOf("Lcom/unity3d/ads/UnityAds;")), "assets/x.dex" to dex(listOf("Lio/sentry/S;")))

        val names = TrackerScanner.scanApks(listOf(base, split)).map { it.name }

        assertEquals(listOf("Unity Ads", "Adjust"), names)
    }

    @Test
    fun everyTrackerHasPackages() {
        assertTrue(TrackerScanner.trackers.all { it.packages.isNotEmpty() })
        assertEquals(TrackerScanner.trackers.size, TrackerScanner.trackers.map { it.name }.toSet().size)
    }

    private fun apk(name: String, vararg entries: Pair<String, ByteArray>): File {
        val file = folder.newFile(name)
        ZipOutputStream(file.outputStream()).use { zip ->
            entries.forEach { (entryName, bytes) ->
                zip.putNextEntry(ZipEntry(entryName))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        return file
    }

    private fun dex(types: List<String>): ByteArray {
        val headerSize = 0x70
        val stringIds = headerSize
        val typeIds = stringIds + types.size * 4
        var dataOffset = typeIds + types.size * 4
        val data = types.map { it.toByteArray() }
        val size = dataOffset + data.sumOf { it.size + 2 }
        val buffer = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN)
        buffer.putInt(0x38, types.size)
        buffer.putInt(0x3C, stringIds)
        buffer.putInt(0x40, types.size)
        buffer.putInt(0x44, typeIds)
        data.forEachIndexed { index, bytes ->
            buffer.putInt(stringIds + index * 4, dataOffset)
            buffer.putInt(typeIds + index * 4, index)
            buffer.put(dataOffset, bytes.size.toByte())
            bytes.forEachIndexed { i, b -> buffer.put(dataOffset + 1 + i, b) }
            buffer.put(dataOffset + 1 + bytes.size, 0)
            dataOffset += bytes.size + 2
        }
        return buffer.array()
    }
}
