package com.arslan.customanimator

import android.text.format.Formatter
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.arslan.customanimator.data.InstalledAppInfo
import com.arslan.customanimator.service.ForegroundAppWatcherService
import com.arslan.customanimator.ui.components.AppSwitch
import com.arslan.customanimator.ui.components.ScreenTopBar
import com.arslan.customanimator.ui.components.screenContentPadding
import com.arslan.customanimator.ui.components.clearFocusOnTapOutside
import com.arslan.customanimator.utils.DataLimit
import com.arslan.customanimator.utils.DataLimitManager
import com.arslan.customanimator.utils.LocalShizukuPermission
import com.arslan.customanimator.utils.ShizukuHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val MAX_LIMIT_DIGITS = 6

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DataLimitScreen(
    onBack: () -> Unit,
    hasShizukuPermission: Boolean = LocalShizukuPermission.current,
    listState: LazyListState = rememberLazyListState()
) {
    val context = LocalContext.current
    val openSetup = LocalOpenSetupGuide.current
    val coroutineScope = rememberCoroutineScope()
    val manager = remember { DataLimitManager(context) }
    var limits by remember { mutableStateOf(manager.getLimits()) }
    var usedToday by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }
    var editing by remember { mutableStateOf<InstalledAppInfo?>(null) }
    val appList = rememberAppListState(selectedPackages = limits.keys)
    val requestNotificationPermission = rememberNotificationPermissionRequest()
    val permissionRefresh = rememberPermissionRefresh()
    val requestPermission = rememberPermissionRequester(onChanged = {
        permissionRefresh.intValue++
        ForegroundAppWatcherService.sync(context)
    })
    val permissions = key(permissionRefresh.intValue) { permissionEntries(DATA_LIMIT_PERMISSIONS) }

    LaunchedEffect(hasShizukuPermission) {
        if (!hasShizukuPermission) return@LaunchedEffect
        usedToday = withContext(Dispatchers.IO) { DataLimitManager.todayMobileUsage() }.orEmpty()
    }

    val save: (String, DataLimit?) -> Unit = { packageName, limit ->
        manager.setLimit(packageName, limit)
        limits = manager.getLimits()
        if (limits.isNotEmpty()) requestNotificationPermission()
        ForegroundAppWatcherService.sync(context)
        if (limit?.block != true) {
            coroutineScope.launch {
                val released = withContext(Dispatchers.IO) { manager.unblock(packageName) }
                if (!released) Toast.makeText(context, ShizukuHelper.failureMessage(context), Toast.LENGTH_SHORT).show()
            }
        }
    }

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            ScreenTopBar(
                title = stringResource(R.string.data_limits),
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
                InfoCard(dismissKey = "data_limits_info", texts = listOf(stringResource(R.string.data_limits_info)))
            }
            if (!hasShizukuPermission) {
                item(key = "setup") {
                    SetupNudgeCard(message = stringResource(R.string.developer_needs_shizuku), onOpenSetup = openSetup)
                }
            }
            if (permissions.any { !it.granted }) {
                item(key = "permissions") {
                    PermissionSection(
                        title = stringResource(R.string.permissions_title),
                        entries = permissions,
                        onGrant = requestPermission
                    )
                }
            }
            appList(appList) { app ->
                PickerRow(
                    title = app.label,
                    subtitle = limitSubtitle(limits[app.packageName], usedToday[app.packageName]),
                    enabled = hasShizukuPermission,
                    selected = app.packageName in limits,
                    onClick = { editing = app }
                ) {
                    AppIcon(packageName = app.packageName, modifier = Modifier.size(40.dp))
                }
            }
            item {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    editing?.let { app ->
        DataLimitDialog(
            app = app,
            current = limits[app.packageName],
            onDismiss = { editing = null },
            onSave = { limit ->
                editing = null
                runWithAppLimit(context, limits.keys, app.packageName) { save(app.packageName, limit) }
            },
            onRemove = {
                editing = null
                save(app.packageName, null)
            }
        )
    }
}

@Composable
private fun limitSubtitle(limit: DataLimit?, usedBytes: Long?): String {
    val context = LocalContext.current
    val used = stringResource(R.string.data_limit_used_today, Formatter.formatShortFileSize(context, usedBytes ?: 0L))
    if (limit == null) return used
    val allowed = stringResource(R.string.data_limit_per_day, Formatter.formatShortFileSize(context, limit.bytes))
    return stringResource(R.string.app_op_status, used, allowed)
}

@Composable
private fun DataLimitDialog(
    app: InstalledAppInfo,
    current: DataLimit?,
    onDismiss: () -> Unit,
    onSave: (DataLimit) -> Unit,
    onRemove: () -> Unit
) {
    var megabytes by remember { mutableStateOf(current?.megabytes?.toString().orEmpty()) }
    var block by remember { mutableStateOf(current?.block == true) }
    val parsed = megabytes.toLongOrNull()?.takeIf { it > 0 }
    AlertDialog(
        modifier = Modifier.clearFocusOnTapOutside(),
        onDismissRequest = onDismiss,
        title = { Text(app.label) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = megabytes,
                    onValueChange = { value -> megabytes = value.filter { it.isDigit() }.take(MAX_LIMIT_DIGITS) },
                    label = { Text(stringResource(R.string.data_limit_megabytes)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                if (DataLimitManager.isBlockSupported) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.data_limit_block), style = MaterialTheme.typography.bodyMedium)
                            Text(
                                stringResource(R.string.data_limit_block_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        AppSwitch(checked = block, onCheckedChange = { block = it })
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { parsed?.let { onSave(DataLimit(it, block && DataLimitManager.isBlockSupported)) } },
                enabled = parsed != null,
                shapes = ButtonDefaults.shapes()
            ) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = if (current != null) onRemove else onDismiss, shapes = ButtonDefaults.shapes()) {
                Text(stringResource(if (current != null) R.string.data_limit_remove else R.string.cancel))
            }
        }
    )
}
