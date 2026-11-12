package com.arslan.customanimator.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class WifiAnalyzerManagerTest {

    private val output = """
        BSSID: 54:48:e6:a4:00:27
            BSSID              Frequency      RSSI           Age(sec)     SSID                                 Flags
          54:48:e6:a4:00:27       5180    -48(0:-51/1:-51)   >1000.0    Delta-A(1)                        [WPA-PSK-TKIP+CCMP-128][WPA2-PSK-TKIP+CCMP-128][RSN-PSK-TKIP+CCMP-128][ESS][WPS]
          5a:04:4f:b0:6d:56       5520    -80(0:-128/1:-128)   >1000.0                                      [WPA2-PSK-CCMP-128][RSN-PSK-CCMP-128][ESS]
          fa:ed:fc:13:1b:e8       2412    -75(0:-76/1:-83)   12.5    DIRECT-E8-HP Laser 137fnw         [WPA2-PSK-CCMP-128][RSN-PSK-CCMP-128][ESS]
          5c:63:bf:f6:2f:4d       2452    -78(0:-80/1:-82)   >1000.0    gamaoğlu                          [WPA2-PSK-CCMP-128][RSN-PSK-CCMP-128][WPA-PSK-CCMP-128][ESS][WPS]
          40:22:d8:eb:ec:49       2412    -60(0:-60/1:-83)   >1000.0    ESP_EBEC49                        [ESS]
          2c:ec:f7:34:bb:de       2484    -90(0:-90/1:-90)   >1000.0    Japan                             [SAE][ESS]
    """.trimIndent()

    @Test
    fun parsesNamesWithSpacesHiddenNetworksAndTheConnectedOne() {
        val networks = WifiAnalyzerManager.parseResults(output).associateBy { it.bssid }

        assertEquals(6, networks.size)
        val home = networks.getValue("54:48:e6:a4:00:27")
        assertEquals("Delta-A(1)", home.ssid)
        assertEquals(36, home.channel)
        assertEquals(WifiBand.GHZ_5, home.band)
        assertTrue(home.connected)
        assertEquals("", networks.getValue("5a:04:4f:b0:6d:56").ssid)
        assertEquals("DIRECT-E8-HP Laser 137fnw", networks.getValue("fa:ed:fc:13:1b:e8").ssid)
        assertEquals("gamaoğlu", networks.getValue("5c:63:bf:f6:2f:4d").ssid)
        assertEquals(WifiSecurity.OPEN, networks.getValue("40:22:d8:eb:ec:49").security)
        assertEquals(WifiSecurity.WPA3, networks.getValue("2c:ec:f7:34:bb:de").security)
        assertEquals(14, networks.getValue("2c:ec:f7:34:bb:de").channel)
        assertEquals(-48, WifiAnalyzerManager.parseResults(output).first().rssi)
    }

    @Test
    fun channelUsageAndLeastCrowdedChannelFollowOverlap() {
        val networks = WifiAnalyzerManager.parseResults(output)

        val usage = WifiAnalyzerManager.channelUsage(networks, WifiBand.GHZ_2_4)
        assertEquals(listOf(1, 9, 14), usage.map { it.channel })
        assertEquals(2, usage.first().networks)
        assertEquals(6, WifiAnalyzerManager.leastCrowdedChannel(networks, WifiBand.GHZ_2_4))
        assertEquals(40, WifiAnalyzerManager.leastCrowdedChannel(networks, WifiBand.GHZ_5))
    }
}
