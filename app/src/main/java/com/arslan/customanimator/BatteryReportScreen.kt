package com.arslan.customanimator

import android.content.res.Resources
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.arslan.customanimator.ui.components.AppCard
import com.arslan.customanimator.ui.components.HeroCard
import com.arslan.customanimator.ui.components.ScreenTopBar
import com.arslan.customanimator.ui.components.StatusPill
import com.arslan.customanimator.ui.components.StatusTone
import com.arslan.customanimator.ui.components.screenContentPadding
import com.arslan.customanimator.utils.BatteryDay
import com.arslan.customanimator.utils.BatteryReport
import com.arslan.customanimator.utils.BatteryReportManager
import com.arslan.customanimator.utils.LocalShizukuPermission
import com.arslan.customanimator.utils.formatHoursMinutes
import com.arslan.customanimator.utils.formatPercentPerHour
import com.arslan.customanimator.utils.reportRows
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

private class BatteryReportData(val sinceCharge: BatteryReport?, val week: List<BatteryDay>)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BatteryReportScreen(
    onBack: () -> Unit,
    hasShizukuPermission: Boolean = LocalShizukuPermission.current,
    listState: LazyListState = rememberLazyListState()
) {
    val resources = LocalResources.current
    val openSetup = LocalOpenSetupGuide.current
    val isPremium by rememberIsPremium()
    var data by remember { mutableStateOf<BatteryReportData?>(null) }

    LaunchedEffect(hasShizukuPermission, isPremium) {
        if (!hasShizukuPermission || !isPremium) return@LaunchedEffect
        data = withContext(Dispatchers.IO) { BatteryReportData(BatteryReportManager.readReport(), BatteryReportManager.readWeek()) }
    }

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            ScreenTopBar(
                title = stringResource(R.string.bh_section_report),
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
            when {
                !isPremium -> item { LockedReportCard() }
                !hasShizukuPermission -> item { SetupNudgeCard(message = stringResource(R.string.bh_needs_shizuku), onOpenSetup = openSetup) }
                else -> data?.let { reportItems(resources, it) } ?: item { BatteryLoadingIndicator() }
            }
        }
    }
}

private fun LazyListScope.reportItems(resources: Resources, data: BatteryReportData) {
    data.sinceCharge?.let { report ->
        item { ReportHero(resources, report) }
        item { ScreenSplitCard(resources, report) }
        metricsItem(R.string.bt_report_since_charge) { reportRows(resources, report) }
    }
    if (data.week.isEmpty()) {
        item { Text(stringResource(R.string.bt_report_no_history), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        return
    }
    metricsItem(R.string.bt_report_week) { weekRows(resources, data.week) }
    val maxDrain = data.week.maxOf { it.dischargedPercent }.coerceAtLeast(1)
    sectionTitle(R.string.bt_report_days)
    cardRows(*data.week.map<BatteryDay, @Composable () -> Unit> { day -> @Composable { DayRow(resources, day, day.dischargedPercent.toFloat() / maxDrain) } }.toTypedArray())
}

private fun weekRows(resources: Resources, week: List<BatteryDay>): List<Pair<String, String>> {
    val discharged = week.sumOf { it.dischargedPercent }
    val screenOnMs = week.sumOf { it.screenOnMs }
    val rate = BatteryReportManager.perHour(discharged.toDouble(), week.sumOf { it.dischargeMs })
    return listOfNotNull(
        resources.getString(R.string.bt_report_discharged) to "$discharged%",
        resources.getString(R.string.bt_report_charged) to "${week.sumOf { it.chargedPercent }}%",
        resources.getString(R.string.bt_report_daily_average) to "${discharged / week.size}%",
        resources.getString(R.string.bt_report_screen_on_daily) to formatHoursMinutes(resources, screenOnMs / week.size),
        rate?.let { resources.getString(R.string.bh_report_average) to formatPercentPerHour(it) }
    )
}

@Composable
private fun DayRow(resources: Resources, day: BatteryDay, fraction: Float) {
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = day.startMs?.let { DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(it)) } ?: "—",
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f)
            )
            Text("-${day.dischargedPercent}% · +${day.chargedPercent}%", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
        Text(
            text = stringResource(R.string.bt_report_day_screen_on, formatHoursMinutes(resources, day.screenOnMs), day.screenOnPercent),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(8.dp))
        LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun ReportHero(resources: Resources, report: BatteryReport) {
    HeroCard(
        title = stringResource(R.string.bt_report_since_charge),
        subtitle = stringResource(R.string.bh_time_on_battery) + ": " + formatHoursMinutes(resources, report.total.durationMs)
    ) {
        Text(
            text = "${report.total.percent}%",
            style = MaterialTheme.typography.displayLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onPrimaryContainer
        )
        report.total.percentPerHour?.let { rate ->
            Spacer(Modifier.height(8.dp))
            StatusPill(text = stringResource(R.string.bh_report_average) + " " + formatPercentPerHour(rate), tone = StatusTone.INFO)
        }
    }
}

@Composable
private fun ScreenSplitCard(resources: Resources, report: BatteryReport) {
    val onColor = MaterialTheme.colorScheme.primary
    val offColor = MaterialTheme.colorScheme.tertiary
    val total = (report.screenOn.percent + report.screenOff.percent).coerceAtLeast(1)
    AppCard(contentPadding = 20.dp) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(14.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
        ) {
            if (report.screenOn.percent > 0) {
                Box(Modifier.weight(report.screenOn.percent.toFloat() / total).fillMaxHeight().background(onColor))
            }
            if (report.screenOff.percent > 0) {
                Box(Modifier.weight(report.screenOff.percent.toFloat() / total).fillMaxHeight().background(offColor))
            }
        }
        Spacer(Modifier.height(16.dp))
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SplitLegend(onColor, stringResource(R.string.bh_report_screen_on), "${report.screenOn.percent}%", formatHoursMinutes(resources, report.screenOn.durationMs))
            SplitLegend(offColor, stringResource(R.string.bh_report_screen_off), "${report.screenOff.percent}%", formatHoursMinutes(resources, report.screenOff.durationMs))
        }
    }
}

@Composable
private fun SplitLegend(color: Color, label: String, percent: String, duration: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        Column {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("$percent · $duration", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun LockedReportCard() {
    val context = LocalContext.current
    val message = premiumFeatureRequired(context, R.string.bh_section_report)
    AppCard(contentPadding = 0.dp) {
        NavigationRow(
            icon = Icons.Filled.Lock,
            title = stringResource(R.string.bh_section_report),
            description = message,
            onClick = { PremiumPaywall.show(message) }
        )
    }
}
