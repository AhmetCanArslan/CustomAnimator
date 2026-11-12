package com.arslan.customanimator.utils

import androidx.annotation.StringRes
import com.arslan.customanimator.R
import kotlin.math.abs

enum class WifiBand(@StringRes val labelRes: Int, val frequencies: IntRange, val candidateChannels: List<Int>, val overlap: Int) {
    GHZ_2_4(R.string.wifi_band_2_4, 2400..2500, listOf(1, 6, 11), 4),
    GHZ_5(R.string.wifi_band_5, 4900..5899, listOf(36, 40, 44, 48, 149, 153, 157, 161), 0),
    GHZ_6(R.string.wifi_band_6, 5925..7125, emptyList(), 0);

    companion object {
        fun of(frequency: Int): WifiBand? = entries.firstOrNull { frequency in it.frequencies }
    }
}

enum class WifiSecurity(@StringRes val labelRes: Int) {
    WPA3(R.string.wifi_security_wpa3),
    WPA2(R.string.wifi_security_wpa2),
    WPA(R.string.wifi_security_wpa),
    WEP(R.string.wifi_security_wep),
    OPEN(R.string.wifi_analyzer_open)
}

data class WifiNetwork(
    val bssid: String,
    val ssid: String,
    val frequency: Int,
    val rssi: Int,
    val security: WifiSecurity,
    val connected: Boolean
) {
    val band: WifiBand? get() = WifiBand.of(frequency)
    val channel: Int get() = WifiAnalyzerManager.channelOf(frequency)
}

data class ChannelUsage(val channel: Int, val networks: Int, val strongestRssi: Int)

object WifiAnalyzerManager {
    private const val SCAN_SCRIPT =
        "cmd wifi status | grep -o 'BSSID: [0-9a-f:]*' | head -n 1; cmd wifi list-scan-results"
    private const val CONNECTED_PREFIX = "BSSID: "
    private const val CHANNEL_14_FREQUENCY = 2484
    private const val CHANNEL_14 = 14
    private const val BASE_2_4 = 2407
    private const val BASE_5 = 5000
    private const val BASE_6 = 5950
    private const val CHANNEL_SPACING = 5
    private const val NOISE_FLOOR_DBM = -100
    private val RESULT_LINE = Regex("""^\s*([0-9a-f]{2}(?::[0-9a-f]{2}){5})\s+(\d+)\s+(-?\d+)\S*\s+\S+\s+(.*?)\s*((?:\[[^\]]*])*)\s*$""")

    fun startScan(): Boolean = ShizukuHelper.executeShellCommand(arrayOf("cmd", "wifi", "start-scan"))

    fun results(): List<WifiNetwork>? {
        val result = ShizukuHelper.executeShellCommandWithOutput(arrayOf("sh", "-c", SCAN_SCRIPT))
        if (!result.isSuccess) return null
        return parseResults(result.output)
    }

    fun parseResults(output: String): List<WifiNetwork> {
        val lines = output.lines()
        val connected = lines.firstOrNull { it.startsWith(CONNECTED_PREFIX) }?.removePrefix(CONNECTED_PREFIX)?.trim()
        return lines.mapNotNull { RESULT_LINE.find(it) }
            .map { match ->
                val (bssid, frequency, rssi, ssid, flags) = match.destructured
                WifiNetwork(bssid, ssid, frequency.toInt(), rssi.toInt(), securityOf(flags), bssid == connected)
            }
            .sortedByDescending { it.rssi }
    }

    fun securityOf(flags: String): WifiSecurity = when {
        flags.contains("SAE") || flags.contains("WPA3") -> WifiSecurity.WPA3
        flags.contains("RSN") || flags.contains("WPA2") -> WifiSecurity.WPA2
        flags.contains("WPA") -> WifiSecurity.WPA
        flags.contains("WEP") -> WifiSecurity.WEP
        else -> WifiSecurity.OPEN
    }

    fun channelOf(frequency: Int): Int = when (WifiBand.of(frequency)) {
        WifiBand.GHZ_2_4 -> if (frequency == CHANNEL_14_FREQUENCY) CHANNEL_14 else (frequency - BASE_2_4) / CHANNEL_SPACING
        WifiBand.GHZ_5 -> (frequency - BASE_5) / CHANNEL_SPACING
        WifiBand.GHZ_6 -> (frequency - BASE_6) / CHANNEL_SPACING
        null -> 0
    }

    fun channelUsage(networks: List<WifiNetwork>, band: WifiBand): List<ChannelUsage> =
        networks.filter { it.band == band }
            .groupBy { it.channel }
            .map { (channel, list) -> ChannelUsage(channel, list.size, list.maxOf { it.rssi }) }
            .sortedBy { it.channel }

    fun leastCrowdedChannel(networks: List<WifiNetwork>, band: WifiBand): Int? {
        val inBand = networks.filter { it.band == band }
        return band.candidateChannels.minByOrNull { candidate ->
            inBand.filter { abs(it.channel - candidate) <= band.overlap }
                .sumOf { (it.rssi - NOISE_FLOOR_DBM).coerceAtLeast(0) }
        }
    }
}
