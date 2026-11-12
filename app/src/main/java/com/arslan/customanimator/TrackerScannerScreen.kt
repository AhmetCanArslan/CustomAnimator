package com.arslan.customanimator

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.arslan.customanimator.data.InstalledAppInfo
import com.arslan.customanimator.ui.components.ScreenTopBar
import com.arslan.customanimator.ui.components.screenContentPadding
import com.arslan.customanimator.utils.InstalledAppsProvider
import com.arslan.customanimator.utils.Tracker
import com.arslan.customanimator.utils.TrackerScanner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackerScannerScreen(
    onBack: () -> Unit,
    listState: LazyListState = rememberLazyListState()
) {
    val context = LocalContext.current
    val results = remember { mutableStateOf<Map<String, List<Tracker>?>>(emptyMap()) }
    var total by remember { mutableStateOf<Int?>(null) }
    val onlyFound = rememberSaveable { mutableStateOf(true) }
    val appList = rememberAppListState(
        include = { app -> !onlyFound.value || !results.value[app.packageName].isNullOrEmpty() }
    )
    var opened by remember { mutableStateOf<InstalledAppInfo?>(null) }

    LaunchedEffect(Unit) {
        val packages = withContext(Dispatchers.IO) { InstalledAppsProvider.getLaunchableApps(context) }.map { it.packageName }
        total = packages.size
        packages.forEach { packageName ->
            val found = withContext(Dispatchers.IO) { TrackerScanner.scan(context, packageName) }
            results.value += packageName to found
        }
    }

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            ScreenTopBar(
                title = stringResource(R.string.tracker_scanner),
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
                InfoCard(dismissKey = "tracker_scanner_info", texts = listOf(stringResource(R.string.tracker_scanner_info)))
            }
            item(key = "summary") {
                TrackerScanSummary(results = results.value, total = total)
            }
            item(key = "filter") {
                FilterChip(
                    selected = onlyFound.value,
                    onClick = { onlyFound.value = !onlyFound.value },
                    label = { Text(stringResource(R.string.tracker_scanner_only_found)) }
                )
            }
            appList(appList) { app ->
                PickerRow(
                    title = app.label,
                    subtitle = trackerSubtitle(app.packageName in results.value, results.value[app.packageName]),
                    onClick = { opened = app }
                ) {
                    AppIcon(packageName = app.packageName, modifier = Modifier.size(40.dp))
                }
            }
            item {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    opened?.let { app ->
        TrackerSheet(
            app = app,
            scanned = app.packageName in results.value,
            trackers = results.value[app.packageName],
            onDismiss = { opened = null }
        )
    }
}

@Composable
private fun TrackerScanSummary(results: Map<String, List<Tracker>?>, total: Int?) {
    val withTrackers = results.values.count { !it.isNullOrEmpty() }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = pluralStringResource(R.plurals.tracker_scanner_summary, results.size, withTrackers, results.size),
            style = MaterialTheme.typography.bodyMedium
        )
        if (total == null || results.size < total) {
            val progress = if (total == null || total == 0) 0f else results.size.toFloat() / total
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun trackerSubtitle(scanned: Boolean, trackers: List<Tracker>?): String = when {
    !scanned -> stringResource(R.string.tracker_scanner_pending)
    trackers == null -> stringResource(R.string.tracker_scanner_failed)
    trackers.isEmpty() -> stringResource(R.string.tracker_scanner_none)
    else -> pluralStringResource(R.plurals.tracker_scanner_count, trackers.size, trackers.size)
}

@Composable
private fun TrackerSheet(app: InstalledAppInfo, scanned: Boolean, trackers: List<Tracker>?, onDismiss: () -> Unit) {
    val context = LocalContext.current
    PickerSheet(title = app.label, subtitle = trackerSubtitle(scanned, trackers), onDismiss = onDismiss) {
        trackers.orEmpty().groupBy { it.category }.toSortedMap().forEach { (category, inCategory) ->
            item(key = "category_${category.name}") {
                Text(
                    text = stringResource(category.labelRes),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)
                )
            }
            items(inCategory, key = { it.name }) { tracker ->
                Text(text = tracker.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(vertical = 4.dp))
            }
        }
        item(key = "app_info") {
            OutlinedButton(
                onClick = { openAppInfo(context, app.packageName) },
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
            ) {
                Text(stringResource(R.string.app_info))
            }
        }
    }
}
