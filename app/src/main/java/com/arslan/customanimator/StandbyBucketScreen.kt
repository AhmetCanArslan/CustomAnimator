package com.arslan.customanimator

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.arslan.customanimator.data.InstalledAppInfo
import com.arslan.customanimator.service.ForegroundAppWatcherService
import com.arslan.customanimator.ui.components.AppCard
import com.arslan.customanimator.ui.components.ScreenTopBar
import com.arslan.customanimator.ui.components.ToggleRow
import com.arslan.customanimator.ui.components.screenContentPadding
import com.arslan.customanimator.utils.BatteryTweaksManager
import com.arslan.customanimator.utils.LocalShizukuPermission
import com.arslan.customanimator.utils.ShizukuHelper
import com.arslan.customanimator.utils.StandbyBucket
import com.arslan.customanimator.utils.StandbyBucketManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val EXEMPT_BUCKET_MAX = 5
private const val NEVER_BUCKET_MIN = 50

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StandbyBucketScreen(
    onBack: () -> Unit,
    hasShizukuPermission: Boolean = LocalShizukuPermission.current,
    listState: LazyListState = rememberLazyListState()
) {
    val context = LocalContext.current
    val openSetup = LocalOpenSetupGuide.current
    val coroutineScope = rememberCoroutineScope()
    val manager = remember { StandbyBucketManager(context) }

    var overrides by remember { mutableStateOf(manager.getOverrides()) }
    var current by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var editing by remember { mutableStateOf<InstalledAppInfo?>(null) }
    val appList = rememberAppListState(selectedPackages = overrides.keys)
    val requestNotificationPermission = rememberNotificationPermissionRequest()
    var allAppsEnabled by remember {
        mutableStateOf(BatteryTweaksManager.getGlobalInt(context.contentResolver, BatteryTweaksManager.KEY_APP_STANDBY, 1) == 1)
    }
    val setAllApps: (Boolean) -> Unit = { enabled ->
        allAppsEnabled = enabled
        coroutineScope.launch {
            val success = withContext(Dispatchers.IO) {
                BatteryTweaksManager.putGlobal(
                    context, context.contentResolver, BatteryTweaksManager.KEY_APP_STANDBY, if (enabled) "1" else "0"
                )
            }
            if (!success) {
                allAppsEnabled = !enabled
                Toast.makeText(context, ShizukuHelper.failureMessage(context), Toast.LENGTH_SHORT).show()
            }
        }
    }

    LaunchedEffect(hasShizukuPermission) {
        current = withContext(Dispatchers.IO) { StandbyBucketManager.currentBuckets() }
    }

    val saveOverride: (String, StandbyBucket?) -> Unit = { packageName, bucket ->
        manager.setOverride(packageName, bucket)
        overrides = manager.getOverrides()
        if (overrides.isNotEmpty()) requestNotificationPermission()
        ForegroundAppWatcherService.sync(context)
    }
    val choose: (String, StandbyBucket?) -> Unit = { packageName, bucket ->
        val previous = overrides[packageName]
        saveOverride(packageName, bucket)
        coroutineScope.launch {
            val target = bucket ?: StandbyBucket.ACTIVE
            val success = withContext(Dispatchers.IO) { StandbyBucketManager.apply(packageName, target) }
            if (success) {
                current = current + (packageName to target.value)
            } else {
                saveOverride(packageName, previous)
                Toast.makeText(context, ShizukuHelper.failureMessage(context), Toast.LENGTH_SHORT).show()
            }
        }
    }

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            ScreenTopBar(
                title = stringResource(R.string.standby_buckets),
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
            if (!StandbyBucketManager.isSupported) {
                item { UnsupportedCard(stringResource(R.string.standby_bucket_unsupported)) }
                return@LazyColumn
            }
            item(key = "info") {
                InfoCard(dismissKey = "standby_bucket_info", texts = listOf(stringResource(R.string.standby_bucket_info)))
            }
            if (!hasShizukuPermission) {
                item(key = "setup") {
                    SetupNudgeCard(message = stringResource(R.string.developer_needs_shizuku), onOpenSetup = openSetup)
                }
            }
            item(key = "all_apps") {
                AppCard(contentPadding = 0.dp) {
                    ToggleRow(
                        title = stringResource(R.string.standby_buckets_all_apps),
                        subtitle = stringResource(R.string.standby_buckets_all_apps_desc),
                        checked = allAppsEnabled,
                        enabled = hasShizukuPermission,
                        onCheckedChange = setAllApps
                    )
                }
            }
            appList(appList) { app ->
                StandbyBucketRow(
                    app = app,
                    pinned = overrides[app.packageName],
                    currentValue = current[app.packageName],
                    enabled = hasShizukuPermission,
                    onClick = { editing = app }
                )
            }
            item {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    editing?.let { app ->
        StandbyBucketDialog(
            app = app,
            pinned = overrides[app.packageName],
            onDismiss = { editing = null },
            onChoose = { bucket ->
                editing = null
                choose(app.packageName, bucket)
            }
        )
    }
}

@Composable
private fun StandbyBucketRow(
    app: InstalledAppInfo,
    pinned: StandbyBucket?,
    currentValue: Int?,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val subtitle = when {
        pinned != null -> stringResource(R.string.standby_bucket_pinned, stringResource(pinned.labelRes))
        currentValue != null -> bucketLabel(currentValue)
        else -> app.packageName
    }
    PickerRow(title = app.label, subtitle = subtitle, enabled = enabled, selected = pinned != null, onClick = onClick) {
        AppIcon(packageName = app.packageName, modifier = Modifier.size(40.dp))
    }
}

@Composable
private fun bucketLabel(value: Int): String {
    val bucket = StandbyBucket.fromValue(value)
    return when {
        bucket != null -> stringResource(bucket.labelRes)
        value <= EXEMPT_BUCKET_MAX -> stringResource(R.string.standby_bucket_exempt)
        value >= NEVER_BUCKET_MIN -> stringResource(R.string.standby_bucket_never)
        else -> value.toString()
    }
}

@Composable
private fun StandbyBucketDialog(
    app: InstalledAppInfo,
    pinned: StandbyBucket?,
    onDismiss: () -> Unit,
    onChoose: (StandbyBucket?) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(app.label) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                CompileFilterOption(
                    selected = pinned == null,
                    label = stringResource(R.string.standby_bucket_system),
                    description = stringResource(R.string.standby_bucket_system_desc),
                    onClick = { onChoose(null) }
                )
                StandbyBucket.available.forEach { bucket ->
                    CompileFilterOption(
                        selected = pinned == bucket,
                        label = stringResource(bucket.labelRes),
                        description = stringResource(bucket.descriptionRes),
                        onClick = { onChoose(bucket) }
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, shapes = ButtonDefaults.shapes()) {
                Text(stringResource(R.string.close))
            }
        }
    )
}
