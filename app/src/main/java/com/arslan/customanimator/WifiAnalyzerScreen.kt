package com.arslan.customanimator

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NetworkWifi
import androidx.compose.material.icons.filled.NetworkWifi1Bar
import androidx.compose.material.icons.filled.NetworkWifi2Bar
import androidx.compose.material.icons.filled.NetworkWifi3Bar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.arslan.customanimator.ui.components.ScreenTopBar
import com.arslan.customanimator.ui.components.screenContentPadding
import com.arslan.customanimator.utils.ChannelUsage
import com.arslan.customanimator.utils.LocalShizukuPermission
import com.arslan.customanimator.utils.ShizukuHelper
import com.arslan.customanimator.utils.WifiAnalyzerManager
import com.arslan.customanimator.utils.WifiBand
import com.arslan.customanimator.utils.WifiNetwork
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val SCAN_SETTLE_MS = 4_000L
private const val STRONG_RSSI = -55
private const val GOOD_RSSI = -67
private const val FAIR_RSSI = -78

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WifiAnalyzerScreen(
    onBack: () -> Unit,
    hasShizukuPermission: Boolean = LocalShizukuPermission.current,
    listState: LazyListState = rememberLazyListState()
) {
    val context = LocalContext.current
    val openSetup = LocalOpenSetupGuide.current
    val coroutineScope = rememberCoroutineScope()
    var networks by remember { mutableStateOf<List<WifiNetwork>?>(null) }
    var scanning by remember { mutableStateOf(false) }
    var band by rememberSaveable { mutableStateOf(WifiBand.GHZ_2_4) }

    val scan: suspend () -> Unit = {
        scanning = true
        val started = withContext(Dispatchers.IO) { WifiAnalyzerManager.startScan() }
        if (started) delay(SCAN_SETTLE_MS)
        val loaded = withContext(Dispatchers.IO) { WifiAnalyzerManager.results() }
        if (!started || loaded == null) {
            Toast.makeText(context, ShizukuHelper.failureMessage(context), Toast.LENGTH_SHORT).show()
        }
        networks = loaded ?: networks.orEmpty()
        scanning = false
    }

    LaunchedEffect(hasShizukuPermission) {
        if (!hasShizukuPermission) return@LaunchedEffect
        networks = withContext(Dispatchers.IO) { WifiAnalyzerManager.results() }
        scan()
    }

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            ScreenTopBar(
                title = stringResource(R.string.wifi_analyzer),
                onBack = onBack,
                scrollBehavior = scrollBehavior,
                actions = {
                    IconButton(
                        onClick = { coroutineScope.launch { scan() } },
                        enabled = hasShizukuPermission && !scanning,
                        shapes = IconButtonDefaults.shapes()
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = stringResource(R.string.refresh))
                    }
                }
            )
        }
    ) { paddingValues ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = screenContentPadding(paddingValues),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item(key = "info") {
                InfoCard(dismissKey = "wifi_analyzer_info", texts = listOf(stringResource(R.string.wifi_analyzer_info)))
            }
            if (!hasShizukuPermission) {
                item(key = "setup") {
                    SetupNudgeCard(message = stringResource(R.string.developer_needs_shizuku), onOpenSetup = openSetup)
                }
                return@LazyColumn
            }
            item(key = "bands") {
                WifiBandChips(selected = band, onSelect = { band = it })
            }
            val current = networks
            if (current == null || (scanning && current.isEmpty())) {
                item(key = "loading") {
                    Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        LoadingIndicator()
                    }
                }
                return@LazyColumn
            }
            wifiBandItems(current.filter { it.band == band }, band)
            item {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WifiBandChips(selected: WifiBand, onSelect: (WifiBand) -> Unit) {
    FlowRow(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        WifiBand.entries.forEach { band ->
            FilterChip(
                selected = band == selected,
                onClick = { onSelect(band) },
                label = { Text(stringResource(band.labelRes)) }
            )
        }
    }
}

private fun LazyListScope.wifiBandItems(networks: List<WifiNetwork>, band: WifiBand) {
    if (networks.isEmpty()) {
        item(key = "empty") { PickerMessage(stringResource(R.string.wifi_analyzer_empty)) }
        return
    }
    val usage = WifiAnalyzerManager.channelUsage(networks, band)
    val busiest = usage.maxOf { it.networks }
    sectionTitle(R.string.wifi_analyzer_channels)
    WifiAnalyzerManager.leastCrowdedChannel(networks, band)?.let { best ->
        item(key = "best") {
            Text(
                text = stringResource(R.string.wifi_analyzer_best_channel, best),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
    items(usage, key = { "channel_${it.channel}" }) { channel ->
        ChannelUsageRow(channel, busiest)
    }
    sectionTitle(R.string.wifi_analyzer_networks)
    items(networks, key = { it.bssid }) { network ->
        IconInfoRow(
            icon = signalIcon(network.rssi),
            title = network.ssid.ifEmpty { stringResource(R.string.wifi_analyzer_hidden) },
            subtitle = networkDetail(network)
        )
    }
}

@Composable
private fun ChannelUsageRow(usage: ChannelUsage, busiest: Int) {
    Row(
        modifier = Modifier.fillMaxWidth().height(28.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = usage.channel.toString(),
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.width(40.dp)
        )
        Box(modifier = Modifier.weight(1f).fillMaxHeight().padding(vertical = 6.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(usage.networks.toFloat() / busiest)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.primary)
            )
        }
        Text(
            text = pluralStringResource(R.plurals.wifi_analyzer_network_count, usage.networks, usage.networks),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun networkDetail(network: WifiNetwork): String {
    val security = stringResource(network.security.labelRes)
    val detail = stringResource(R.string.wifi_analyzer_network_detail, network.channel, network.rssi, security)
    if (!network.connected) return detail
    return stringResource(R.string.app_op_status, stringResource(R.string.wifi_analyzer_connected), detail)
}

private fun signalIcon(rssi: Int): ImageVector = when {
    rssi >= STRONG_RSSI -> Icons.Filled.NetworkWifi
    rssi >= GOOD_RSSI -> Icons.Filled.NetworkWifi3Bar
    rssi >= FAIR_RSSI -> Icons.Filled.NetworkWifi2Bar
    else -> Icons.Filled.NetworkWifi1Bar
}
