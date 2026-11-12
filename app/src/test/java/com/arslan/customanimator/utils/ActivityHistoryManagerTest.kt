package com.arslan.customanimator.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.text.SimpleDateFormat
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
class ActivityHistoryManagerTest {

    private val format = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
    private val now = format.parse("2026-11-12 15:08:34.544")!!.time

    private fun time(text: String): Long = format.parse(text)!!.time

    @Test
    fun privacyKeepsLongestDurationPerAccessAndGroupsByPackage() {
        val output = """
            Discrete accesses:
              Largest chain id: 0
              Uid: 10220
                Package: com.nothing.camera
                  CAMERA
                        Access [top-s] at 2026-11-11 20:54:57.558
                        Access [top-s] at 2026-11-11 20:54:57.558 for 11268 milliseconds
              Uid: 10314
                Package: com.snapchat.android
                  CAMERA
                        Access [top-s] at 2026-11-12 13:58:57.735 for 3314 milliseconds
                  FINE_LOCATION
                        Access [fg-s] at 2026-11-12 13:59:01.150

            no Opcode modify records
        """.trimIndent()

        val activity = ActivityHistoryManager.parsePrivacy(output)

        assertEquals(listOf("com.snapchat.android", "com.nothing.camera"), activity.map { it.packageName })
        val camera = activity.last().records.single()
        assertEquals(ActivityRecord("CAMERA", time("2026-11-11 20:54:57.558"), 11_268L), camera)
        val snapchat = activity.first()
        assertEquals(listOf("FINE_LOCATION", "CAMERA"), snapchat.keys)
        assertEquals(2, snapchat.total)
    }

    @Test
    fun vibrationsSkipIgnoredAndMapSystemOwners() {
        val output = """
              11-12 15:02:48.004 | external |  ignored_unsupported | duration:    -1ms | start:              | end:              | scale:     NONE (adaptive=1.00) | flags:    0 | usage: UNKNOWN | com.akshaykadam.pixelboard (uid=10336, deviceId=0) | reason: x | played: null | original: null
              11-12 15:03:07.775 |   effect |             finished | duration:   138ms | start: 15:03:07.781 | end: 15:03:07.913 | scale:     NONE (adaptive=1.00) | flags:    0 | usage: TOUCH | com.akshaykadam.pixelboard (uid=10336, deviceId=0) | reason: null | played: Step=4ms(amplitude=1.00) | original: Step=4ms(amplitude=-1.00)
              11-12 15:08:23.560 |   effect |              running | duration:     1ms | start:              | end: 15:08:23.561 | scale:     NONE (adaptive=1.00) | flags:    0 | usage: UNKNOWN | null (uid=1000, deviceId=0) | reason: DynamicEffect | played:  | original: null
        """.trimIndent()

        val activity = ActivityHistoryManager.parseVibrations(output, now)

        assertEquals(listOf("android", "com.akshaykadam.pixelboard"), activity.map { it.packageName })
        assertEquals(
            ActivityRecord("TOUCH", time("2026-11-12 15:03:07.775"), 138L),
            activity.last().records.single()
        )
    }

    @Test
    fun vibrationFromLastYearIsNotPlacedInTheFuture() {
        val output = "12-31 23:00:00.000 | effect | finished | duration: 5ms | usage: ALARM | com.example.clock (uid=10100, deviceId=0) | reason: null"
        val record = ActivityHistoryManager.parseVibrations(output, now).single().records.single()
        assertEquals(time("2025-12-31 23:00:00.000"), record.timeMs)
    }

    @Test
    fun alarmsCountWakeupsPerTagAndSkipTagsWithoutWakeups() {
        val output = """
              Alarm Stats:
              1000:android +1m27s962ms running, 2375 wakeups:
                +37s209ms 0 wakes 4014 alarms, last -11s224ms:
                  *alarm*:TIME_TICK
                +24s872ms 1023 wakes 1023 alarms, last -2m10s647ms:
                  *walarm*:DeviceIdleController.deep
              u0a342:com.arslan.prayerbar +4m9s597ms running, 40 wakeups:
                +4m9s597ms 40 wakes 40 alarms, last -19m16s842ms:
                  *walarm*:com.arslan.prayerbar/.schedule.PrayerTickReceiver
        """.trimIndent()

        val activity = ActivityHistoryManager.parseAlarms(output, now)

        assertEquals(listOf("android", "com.arslan.prayerbar"), activity.map { it.packageName })
        val android = activity.first().records.single()
        assertEquals("DeviceIdleController.deep", android.key)
        assertEquals(1023, android.count)
        assertEquals(now - 130_647L, android.timeMs)
    }

    @Test
    fun sensorsResolveUidsAndKeepOnlyRegistrations() {
        val output = """
            package:com.google.android.gms uid:10167
            package:com.tm.s uid:10358,1010358
            15:08:33 - 0x00000052 pid= 2095 uid=10358 samplingPeriod=   N/A  us batchingPeriod=   N/A  us result=OK (sensor, package): (stk_stk3bcx Proximity Sensor Wakeup, com.tm.s.c)
            15:08:27 + 0x0000000b pid=30865 uid=10167 samplingPeriod=   20000us batchingPeriod=       0us result=OK (sensor, package): (icm4x6xx Accelerometer Non-wakeup, com.google.android.location.collectionlib.SensorScanner${'$'}SensorEventListenerAdapter)
            15:08:24 + 0x0000010f pid= 2565 uid= 1000 samplingPeriod=   66667us batchingPeriod=       0us result=OK (sensor, package): (Device Orientation  Non-wakeup, com.android.server.wm.WindowOrientationListener)
            16:00:00 + 0x00000033 pid= 2095 uid=10358 samplingPeriod=  200000us batchingPeriod=       0us result=OK (sensor, package): (stk_stk3bcx Ambient Light Sensor Non-wakeup, com.tm.s.c)
        """.trimIndent()

        val activity = ActivityHistoryManager.parseSensors(output, now).associateBy { it.packageName }

        assertEquals(setOf("com.google.android.gms", "android", "com.tm.s"), activity.keys)
        assertEquals(listOf("icm4x6xx Accelerometer Non-wakeup"), activity.getValue("com.google.android.gms").keys)
        assertEquals(listOf("Device Orientation Non-wakeup"), activity.getValue("android").keys)
        assertTrue(activity.getValue("com.tm.s").lastTimeMs < now)
    }

    @Test
    fun dataUsageSumsDaysPerNetworkAndSkipsUnknownUids() {
        val output = """
            package:com.example.video uid:10318
            package:com.example.chat uid:10280,1010280
            usage 10318 WIFI F 20769 1000
            usage 10318 WIFI B 20769 500
            usage 10318 MOBILE B 20768 200
            usage 1010280 WIFI F 20769 50
            usage 1000 MOBILE B 20769 70
            usage 10999 WIFI F 20769 999
            usage -5 MOBILE B 20769 6000
            usage -4 WIFI B 20769 3000
            usage -9 WIFI B 20769 1
        """.trimIndent()

        val activity = ActivityHistoryManager.parseDataUsage(output, offsetSeconds = 10_800L)

        assertEquals(
            listOf(
                ActivityHistoryManager.TETHERING_ENTRY,
                ActivityHistoryManager.REMOVED_APPS_ENTRY,
                "com.example.video",
                "android",
                "com.example.chat"
            ),
            activity.map { it.packageName }
        )
        val video = activity[2]
        assertEquals(1_700L, video.bytes)
        val wifiDay = video.records.first()
        assertEquals(ActivityHistoryManager.NETWORK_WIFI, wifiDay.key)
        assertEquals(1_500L, wifiDay.bytes)
        assertEquals(500L, wifiDay.backgroundBytes)
        assertEquals((20_769L * 86_400L - 10_800L) * 1_000L, wifiDay.timeMs)
        assertEquals(50L, activity.last().bytes)
    }

    @Test
    fun dataUsageScriptPassesTheTimezoneOffsetToAwk() {
        val script = ActivityHistoryManager.dataUsageScript(10_800L)
        assertTrue(script.contains("awk -v off=10800 '"))
        assertTrue(script.contains("/^UID stats:/"))
    }
}
