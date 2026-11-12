package com.arslan.customanimator

import android.content.Context
import android.text.format.DateUtils
import android.text.format.Formatter
import android.widget.Toast
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.DataUsage
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiTethering
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.arslan.customanimator.data.InstalledAppInfo
import com.arslan.customanimator.ui.components.ScreenTopBar
import com.arslan.customanimator.ui.components.screenContentPadding
import com.arslan.customanimator.utils.ActivityHistoryManager
import com.arslan.customanimator.utils.ActivityRecord
import com.arslan.customanimator.utils.AppActivity
import com.arslan.customanimator.utils.AppOp
import com.arslan.customanimator.utils.LocalShizukuPermission
import com.arslan.customanimator.utils.ShizukuHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val SUMMARY_KEYS = 3
private const val MS_PER_SECOND = 1_000L

enum class ActivityHistoryTab(
    @StringRes val labelRes: Int,
    @PluralsRes val countRes: Int,
    val icon: ImageVector,
    val load: () -> List<AppActivity>?
) {
    PRIVACY(R.string.activity_history_privacy, R.plurals.activity_history_times, Icons.Filled.PrivacyTip, ActivityHistoryManager::privacy),
    DATA(R.string.activity_history_data, R.plurals.activity_history_times, Icons.Filled.DataUsage, ActivityHistoryManager::dataUsage),
    VIBRATION(R.string.activity_history_vibration, R.plurals.activity_history_times, Icons.Filled.Vibration, ActivityHistoryManager::vibrations),
    WAKEUPS(R.string.activity_history_wakeups, R.plurals.activity_history_wakeup_count, Icons.Filled.Alarm, ActivityHistoryManager::alarms),
    SENSORS(R.string.activity_history_sensors, R.plurals.activity_history_times, Icons.Filled.Sensors, ActivityHistoryManager::sensors)
}

private val PRIVACY_ALIASES = mapOf(
    "PHONE_CALL_MICROPHONE" to AppOp.RECORD_AUDIO,
    "PHONE_CALL_CAMERA" to AppOp.CAMERA
)

private val NETWORK_LABELS = mapOf(
    ActivityHistoryManager.NETWORK_MOBILE to R.string.data_usage_mobile,
    ActivityHistoryManager.NETWORK_WIFI to R.string.data_usage_wifi
)

private val NETWORK_ICONS = mapOf(
    ActivityHistoryManager.NETWORK_MOBILE to Icons.Filled.SignalCellularAlt,
    ActivityHistoryManager.NETWORK_WIFI to Icons.Filled.Wifi
)

private val SPECIAL_ENTRY_LABELS = mapOf(
    ActivityHistoryManager.TETHERING_ENTRY to R.string.data_usage_tethering,
    ActivityHistoryManager.REMOVED_APPS_ENTRY to R.string.data_usage_removed_apps
)

private val SPECIAL_ENTRY_ICONS = mapOf(
    ActivityHistoryManager.TETHERING_ENTRY to Icons.Filled.WifiTethering,
    ActivityHistoryManager.REMOVED_APPS_ENTRY to Icons.Filled.DeleteSweep
)

private val VIBRATION_USAGE_LABELS = mapOf(
    "ALARM" to R.string.vibration_usage_alarm,
    "NOTIFICATION" to R.string.vibration_usage_notification,
    "RINGTONE" to R.string.vibration_usage_ringtone,
    "TOUCH" to R.string.vibration_usage_touch,
    "MEDIA" to R.string.vibration_usage_media
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActivityHistoryScreen(
    onBack: () -> Unit,
    hasShizukuPermission: Boolean = LocalShizukuPermission.current,
    listState: LazyListState = rememberLazyListState()
) {
    val context = LocalContext.current
    val openSetup = LocalOpenSetupGuide.current
    var tab by rememberSaveable { mutableStateOf(ActivityHistoryTab.PRIVACY) }
    var entries by remember { mutableStateOf<List<AppActivity>?>(null) }
    var opened by remember { mutableStateOf<AppActivity?>(null) }
    var managing by remember { mutableStateOf<InstalledAppInfo?>(null) }
    val appList = rememberAppListState()
    val appsByPackage = remember(appList.apps) { appList.apps.associateBy { it.packageName } }

    LaunchedEffect(tab, hasShizukuPermission) {
        entries = null
        if (!hasShizukuPermission) return@LaunchedEffect
        val loaded = withContext(Dispatchers.IO) { tab.load() }
        if (loaded == null) {
            Toast.makeText(context, ShizukuHelper.failureMessage(context), Toast.LENGTH_SHORT).show()
        }
        entries = loaded.orEmpty()
    }

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            ScreenTopBar(
                title = stringResource(R.string.activity_history),
                onBack = onBack,
                scrollBehavior = scrollBehavior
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
                InfoCard(dismissKey = "activity_history_info", texts = listOf(stringResource(R.string.activity_history_info)))
            }
            if (!hasShizukuPermission) {
                item(key = "setup") {
                    SetupNudgeCard(message = stringResource(R.string.developer_needs_shizuku), onOpenSetup = openSetup)
                }
                return@LazyColumn
            }
            item(key = "tabs") {
                ActivityHistoryTabs(selected = tab, onSelect = { tab = it })
            }
            activityItems(tab, entries, appsByPackage, onOpen = { opened = it })
            item {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    opened?.let { activity ->
        val app = appsByPackage[activity.packageName]
        ActivityDetailSheet(
            tab = tab,
            activity = activity,
            title = entryTitle(activity.packageName, appsByPackage),
            onManage = app?.takeIf { tab == ActivityHistoryTab.PRIVACY }?.let { target ->
                {
                    opened = null
                    managing = target
                }
            },
            onDismiss = { opened = null }
        )
    }
    managing?.let { app ->
        AppOpsSheet(app = app, onDismiss = { managing = null })
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActivityHistoryTabs(selected: ActivityHistoryTab, onSelect: (ActivityHistoryTab) -> Unit) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ActivityHistoryTab.entries.forEach { tab ->
            FilterChip(
                selected = tab == selected,
                onClick = { onSelect(tab) },
                label = { Text(stringResource(tab.labelRes)) },
                leadingIcon = { Icon(imageVector = tab.icon, contentDescription = null, modifier = Modifier.size(18.dp)) }
            )
        }
    }
}

private fun LazyListScope.activityItems(
    tab: ActivityHistoryTab,
    entries: List<AppActivity>?,
    appsByPackage: Map<String, InstalledAppInfo>,
    onOpen: (AppActivity) -> Unit
) {
    if (entries == null) {
        item(key = "loading") {
            Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                LoadingIndicator()
            }
        }
        return
    }
    if (entries.isEmpty()) {
        item(key = "empty") { PickerMessage(stringResource(R.string.activity_history_empty)) }
        return
    }
    items(entries, key = { "${tab.name}_${it.packageName}" }) { activity ->
        PickerRow(
            title = entryTitle(activity.packageName, appsByPackage),
            subtitle = summaryText(tab, activity),
            onClick = { onOpen(activity) }
        ) {
            EntryIcon(activity.packageName)
        }
    }
}

@Composable
private fun entryTitle(packageName: String, appsByPackage: Map<String, InstalledAppInfo>): String =
    SPECIAL_ENTRY_LABELS[packageName]?.let { stringResource(it) } ?: appsByPackage[packageName]?.label ?: packageName

@Composable
private fun EntryIcon(packageName: String) {
    val special = SPECIAL_ENTRY_ICONS[packageName]
    if (special == null) {
        AppIcon(packageName = packageName, modifier = Modifier.size(40.dp))
        return
    }
    Box(modifier = Modifier.size(40.dp), contentAlignment = Alignment.Center) {
        Icon(imageVector = special, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun summaryText(tab: ActivityHistoryTab, activity: AppActivity): String {
    if (tab == ActivityHistoryTab.DATA) return dataSummaryText(activity)
    val keys = activity.keys.take(SUMMARY_KEYS).map { keyLabel(tab, it) }.joinToString(", ")
    val count = pluralStringResource(tab.countRes, activity.total, activity.total)
    val last = accessTimeText(System.currentTimeMillis() - activity.lastTimeMs, running = false)
    return stringResource(R.string.app_op_status, keys, stringResource(R.string.app_op_status, count, last))
}

@Composable
private fun dataSummaryText(activity: AppActivity): String {
    val context = LocalContext.current
    return activity.records.groupBy { it.key }
        .map { (network, records) ->
            stringResource(
                R.string.data_usage_amount,
                keyLabel(ActivityHistoryTab.DATA, network),
                Formatter.formatShortFileSize(context, records.sumOf { it.bytes })
            )
        }
        .joinToString(" · ")
}

@Composable
private fun keyLabel(tab: ActivityHistoryTab, key: String): String = when (tab) {
    ActivityHistoryTab.PRIVACY -> privacyOp(key)?.let { stringResource(it.labelRes) } ?: key
    ActivityHistoryTab.DATA -> NETWORK_LABELS[key]?.let { stringResource(it) } ?: key
    ActivityHistoryTab.VIBRATION -> stringResource(VIBRATION_USAGE_LABELS[key] ?: R.string.vibration_usage_other)
    ActivityHistoryTab.WAKEUPS, ActivityHistoryTab.SENSORS -> key
}

private fun privacyOp(key: String): AppOp? = PRIVACY_ALIASES[key] ?: AppOp.fromShellName(key)

private fun recordIcon(tab: ActivityHistoryTab, key: String): ImageVector = when (tab) {
    ActivityHistoryTab.PRIVACY -> OP_ICONS[privacyOp(key)] ?: tab.icon
    ActivityHistoryTab.DATA -> NETWORK_ICONS[key] ?: tab.icon
    else -> tab.icon
}

@Composable
private fun ActivityDetailSheet(
    tab: ActivityHistoryTab,
    activity: AppActivity,
    title: String,
    onManage: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    PickerSheet(title = title, subtitle = activity.packageName.takeIf { it !in SPECIAL_ENTRY_LABELS }, onDismiss = onDismiss) {
        onManage?.let { manage ->
            item(key = "manage") {
                OutlinedButton(
                    onClick = manage,
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                ) {
                    Text(stringResource(R.string.activity_history_manage))
                }
            }
        }
        itemsIndexed(activity.records, key = { index, _ -> index }) { _, record ->
            IconInfoRow(
                icon = recordIcon(tab, record.key),
                title = keyLabel(tab, record.key),
                subtitle = recordDetail(context, tab, record)
            )
        }
    }
}

@Composable
private fun recordDetail(context: Context, tab: ActivityHistoryTab, record: ActivityRecord): String {
    if (tab == ActivityHistoryTab.DATA) return dataRecordDetail(context, record)
    if (tab == ActivityHistoryTab.WAKEUPS) {
        val count = pluralStringResource(tab.countRes, record.count, record.count)
        return stringResource(R.string.app_op_status, count, accessTimeText(System.currentTimeMillis() - record.timeMs, running = false))
    }
    val time = DateUtils.formatDateTime(
        context,
        record.timeMs,
        DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_MONTH
    )
    val seconds = (record.durationMs ?: 0L) / MS_PER_SECOND
    return if (seconds > 0) stringResource(R.string.app_op_status, time, DateUtils.formatElapsedTime(seconds)) else time
}

@Composable
private fun dataRecordDetail(context: Context, record: ActivityRecord): String {
    val day = DateUtils.formatDateTime(context, record.timeMs, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH)
    val total = stringResource(R.string.app_op_status, day, Formatter.formatShortFileSize(context, record.bytes))
    if (record.backgroundBytes <= 0L) return total
    val background = stringResource(R.string.data_usage_background, Formatter.formatShortFileSize(context, record.backgroundBytes))
    return stringResource(R.string.app_op_status, total, background)
}

@Composable
internal fun IconInfoRow(icon: ImageVector, title: String, subtitle: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(24.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
