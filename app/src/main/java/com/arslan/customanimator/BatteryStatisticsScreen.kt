package com.arslan.customanimator

import android.content.Intent
import android.content.res.Resources
import android.os.BatteryManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.arslan.customanimator.ui.components.BroadcastEffect
import com.arslan.customanimator.ui.components.ScreenTopBar
import com.arslan.customanimator.ui.components.screenContentPadding
import com.arslan.customanimator.utils.BatteryUsageManager
import com.arslan.customanimator.utils.BatteryUsageSnapshot
import com.arslan.customanimator.utils.LocalShizukuPermission
import com.arslan.customanimator.utils.formatMah
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val USAGE_LABELS = linkedMapOf(
    "Battery time remaining" to R.string.bh_time_remaining,
    "Charge time remaining" to R.string.bh_charge_time_remaining,
    "Time on battery" to R.string.bh_time_on_battery,
    "Time on battery screen off" to R.string.bh_time_screen_off,
    "Time on battery screen doze" to R.string.bh_time_screen_doze,
    "Total run time" to R.string.bh_total_run_time,
    "Discharge" to R.string.bh_discharge,
    "Screen on discharge" to R.string.bh_discharge_screen_on,
    "Screen off discharge" to R.string.bh_discharge_screen_off,
    "Screen doze discharge" to R.string.bh_discharge_screen_doze,
    "Device light doze discharge" to R.string.bh_discharge_light_doze,
    "Device deep doze discharge" to R.string.bh_discharge_deep_doze,
    BatteryUsageManager.KEY_COMPUTED_DRAIN to R.string.bh_computed_drain,
    BatteryUsageManager.KEY_ACTUAL_DRAIN to R.string.bh_actual_drain,
    "Estimated battery capacity" to R.string.bh_estimated_capacity,
    "Min learned battery capacity" to R.string.bh_min_learned_capacity,
    "Max learned battery capacity" to R.string.bh_max_learned_capacity
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BatteryStatisticsScreen(
    onBack: () -> Unit,
    hasShizukuPermission: Boolean = LocalShizukuPermission.current,
    listState: LazyListState = rememberLazyListState()
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val openSetup = LocalOpenSetupGuide.current
    var usage by remember { mutableStateOf<BatteryUsageSnapshot?>(null) }
    var usageLevel by remember(hasShizukuPermission) { mutableIntStateOf(-1) }
    val scope = rememberCoroutineScope()

    BroadcastEffect(Intent.ACTION_BATTERY_CHANGED, key = hasShizukuPermission) { intent ->
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        if (!hasShizukuPermission || level == usageLevel) return@BroadcastEffect
        usageLevel = level
        scope.launch { usage = withContext(Dispatchers.IO) { BatteryUsageManager.readUsage(context) } }
    }

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            ScreenTopBar(
                title = stringResource(R.string.bt_statistics_title),
                onBack = onBack,
                scrollBehavior = scrollBehavior
            )
        }
    ) { paddingValues ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = screenContentPadding(paddingValues),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!hasShizukuPermission) {
                item { SetupNudgeCard(message = stringResource(R.string.bh_needs_shizuku), onOpenSetup = openSetup) }
            }
            val current = usage
            if (hasShizukuPermission && current == null) item { BatteryLoadingIndicator() }
            if (current != null) statisticsItems(resources, current)
        }
    }
}

private fun LazyListScope.statisticsItems(resources: Resources, usage: BatteryUsageSnapshot) {
    appUsageItems(usage.apps)
    metricsItem(R.string.bh_section_components) { usage.components.map { (name, value) -> prettifyKey(name) to formatMah(value) } }
    metricsItem(R.string.bh_section_usage) { labeledRows(resources, USAGE_LABELS, usage.summary) }
    metricsItem(R.string.bh_section_app_wakelocks) { usage.appWakelocks }
    metricsItem(R.string.bh_section_kernel_wakelocks) { usage.kernelWakelocks }
}

private fun LazyListScope.appUsageItems(apps: List<Pair<String, Double>>) {
    if (apps.isEmpty()) return
    val max = apps.maxOf { it.second }.coerceAtLeast(0.001)
    sectionTitle(R.string.bh_section_apps)
    cardRows(*apps.map<Pair<String, Double>, @Composable () -> Unit> { (name, mah) -> @Composable { AppUsageRow(name, mah, (mah / max).toFloat()) } }.toTypedArray())
}

@Composable
private fun AppUsageRow(name: String, mah: Double, fraction: Float) {
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = name,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(formatMah(mah), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
        Spacer(Modifier.height(8.dp))
        LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
    }
}
