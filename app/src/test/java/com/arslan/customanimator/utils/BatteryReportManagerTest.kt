package com.arslan.customanimator.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.text.SimpleDateFormat
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
class BatteryReportManagerTest {

    private val charged = """
        Statistics since last charge:
          System starts: 0, currently on battery: true
          Estimated battery capacity: 4500 mAh
          Time on battery: 5h 0m 0s 0ms (99.9%) realtime, 2h 0m 0s 0ms (40.0%) uptime
          Time on battery screen off: 3h 0m 0s 0ms (60.0%) realtime, 1h 0m 0s 0ms (20.0%) uptime
          Time on battery screen doze: 10m 0s 0ms (3.3%)
          Total run time: 5h 0m 1s 0ms realtime, 2h 0m 0s 0ms uptime
          Discharge: 1000 mAh
          Screen off discharge: 250 mAh
          Screen doze discharge: 50.5 mAh
          Screen on discharge: 699 mAh
          Start clock time: 2026-11-12-08-30-00
          Screen on: 2h 0m 0s 0ms (40.0%) 12x, Interactive: 2h 0m 0s 0ms (40.0%)

          Device battery use since last full charge
            Amount discharged (lower bound): 29
            Amount discharged (upper bound): 30
            Amount discharged while screen on: 20
            Amount discharged while screen off: 8
            Amount discharged while screen doze: 2
    """.trimIndent()

    private val history = """
                            0 (10) RESET:TIME: 2026-11-12-08-30-00
                            0 (2) 100 c0900020 status=discharging health=good plug=none temp=290 volt=4365
                       +1s002ms (2) 100 c0900021 +wake_lock
    """.trimIndent()

    @Test
    fun parsesScreenOnAndOffDrain() {
        val report = parsed(history)
        assertEquals(2 * 3_600_000L, report.screenOn.durationMs)
        assertEquals(20, report.screenOn.percent)
        assertEquals(699.0, report.screenOn.mah!!, 0.001)
        assertEquals(10.0, report.screenOn.percentPerHour!!, 0.001)
        assertEquals(3 * 3_600_000L, report.screenOff.durationMs)
        assertEquals(10, report.screenOff.percent)
        assertEquals(300.5, report.screenOff.mah!!, 0.001)
    }

    @Test
    fun parsesTotalsAndUnplugPoint() {
        val report = parsed(history)
        assertEquals(30, report.total.percent)
        assertEquals(200.0, report.total.mahPerHour!!, 0.001)
        assertEquals(100, report.unpluggedLevel)
        val expected = SimpleDateFormat("yyyy-MM-dd-HH-mm-ss", Locale.US).parse("2026-11-12-08-30-00")!!.time
        assertEquals(expected, report.unpluggedAtMs)
    }

    @Test
    fun missingHistoryLeavesUnplugLevelEmpty() {
        assertNull(parsed("").unpluggedLevel)
    }

    @Test
    fun noRateForVeryShortDurations() {
        assertNull(BatteryDrain(30_000L, 1, 5.0).percentPerHour)
    }

    @Test
    fun emptyOutputHasNoReport() {
        assertNull(BatteryReportManager.parse("", ""))
    }

    private fun parsed(resetHistory: String): BatteryReport = BatteryReportManager.parse(charged, resetHistory)!!

    @Test
    fun parseDailyCountsStepsPerDayNewestFirst() {
        val daily = """
            Daily stats:
              Current start time: 2026-12-08-03-00-00
              Next min deadline: 2026-12-09-01-00-00
              Current daily discharge step durations:
                #0: +10m0s0ms to 80 (screen-on, power-save-off, device-idle-off)
                #1: +30m0s0ms to 81 (screen-off, power-save-off, device-idle-on)
              Current daily charge step durations:
                #0: +1m0s0ms to 60 (screen-off, power-save-off, device-idle-off)
              Daily from 2026-12-07-03-00-00 to 2026-12-08-03-00-00:
                Discharge step durations:
                  #0: +5m0s0ms to 50 (screen-on, power-save-off, device-idle-off)
        """.trimIndent()

        val days = BatteryReportManager.parseDaily(daily)

        assertEquals(2, days.size)
        assertEquals(2, days[0].dischargedPercent)
        assertEquals(40 * 60_000L, days[0].dischargeMs)
        assertEquals(1, days[0].screenOnPercent)
        assertEquals(10 * 60_000L, days[0].screenOnMs)
        assertEquals(1, days[0].chargedPercent)
        assertEquals(1, days[1].dischargedPercent)
        assertEquals(0, days[1].chargedPercent)
    }
}
