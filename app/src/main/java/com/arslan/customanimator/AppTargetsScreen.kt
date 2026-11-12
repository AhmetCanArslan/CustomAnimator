package com.arslan.customanimator

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.arslan.customanimator.ui.components.ScreenTopBar
import com.arslan.customanimator.ui.components.screenContentPadding
import com.arslan.customanimator.utils.AppTargetReport
import com.arslan.customanimator.utils.InstalledAppsProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppTargetsScreen(
    onBack: () -> Unit,
    listState: LazyListState = rememberLazyListState()
) {
    val context = LocalContext.current
    val targets = remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    val onlyOutdated = rememberSaveable { mutableStateOf(true) }
    val appList = rememberAppListState(
        include = { app ->
            val target = targets.value[app.packageName]
            target != null && (!onlyOutdated.value || AppTargetReport.isOutdated(target))
        }
    )

    LaunchedEffect(Unit) {
        targets.value = withContext(Dispatchers.IO) {
            val packages = InstalledAppsProvider.getLaunchableApps(context).map { it.packageName }
            AppTargetReport.targets(context, packages)
        }
    }

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            ScreenTopBar(
                title = stringResource(R.string.app_targets),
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
                InfoCard(dismissKey = "app_targets_info", texts = listOf(stringResource(R.string.app_targets_info)))
            }
            item(key = "filter") {
                FilterChip(
                    selected = onlyOutdated.value,
                    onClick = { onlyOutdated.value = !onlyOutdated.value },
                    label = { Text(stringResource(R.string.app_targets_only_outdated)) }
                )
            }
            appList(appList) { app ->
                val target = targets.value.getValue(app.packageName)
                PickerRow(
                    title = app.label,
                    subtitle = targetSubtitle(target),
                    selected = AppTargetReport.isOutdated(target),
                    onClick = { openAppInfo(context, app.packageName) }
                ) {
                    AppIcon(packageName = app.packageName, modifier = Modifier.size(40.dp))
                }
            }
            item {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun targetSubtitle(target: Int): String {
    val version = stringResource(R.string.app_targets_version, AppTargetReport.androidVersion(target), target)
    val risks = AppTargetReport.risks(target).map { stringResource(it.labelRes) }
    return (listOf(version) + risks).joinToString(" · ")
}
