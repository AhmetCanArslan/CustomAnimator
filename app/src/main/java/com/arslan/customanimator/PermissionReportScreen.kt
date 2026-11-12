package com.arslan.customanimator

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.arslan.customanimator.data.InstalledAppInfo
import com.arslan.customanimator.ui.components.ScreenTopBar
import com.arslan.customanimator.ui.components.screenContentPadding
import com.arslan.customanimator.utils.LocalShizukuPermission
import com.arslan.customanimator.utils.PermissionGroup
import com.arslan.customanimator.utils.PermissionHolder
import com.arslan.customanimator.utils.PermissionReportManager
import com.arslan.customanimator.utils.ShizukuHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val GROUP_ICONS: Map<PermissionGroup, ImageVector> = mapOf(
    PermissionGroup.LOCATION to Icons.Filled.LocationOn,
    PermissionGroup.CAMERA to Icons.Filled.PhotoCamera,
    PermissionGroup.MICROPHONE to Icons.Filled.Mic,
    PermissionGroup.CONTACTS to Icons.Filled.Contacts,
    PermissionGroup.PHONE to Icons.Filled.Phone,
    PermissionGroup.CALL_LOG to Icons.Filled.Call,
    PermissionGroup.SMS to Icons.Filled.Sms,
    PermissionGroup.CALENDAR to Icons.Filled.CalendarMonth,
    PermissionGroup.STORAGE to Icons.Filled.Folder,
    PermissionGroup.NEARBY_DEVICES to Icons.Filled.Bluetooth,
    PermissionGroup.BODY_SENSORS to Icons.Filled.MonitorHeart,
    PermissionGroup.PHYSICAL_ACTIVITY to Icons.AutoMirrored.Filled.DirectionsRun,
    PermissionGroup.NOTIFICATIONS to Icons.Filled.Notifications
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PermissionReportScreen(
    onBack: () -> Unit,
    hasShizukuPermission: Boolean = LocalShizukuPermission.current,
    listState: LazyListState = rememberLazyListState()
) {
    val context = LocalContext.current
    val openSetup = LocalOpenSetupGuide.current
    val coroutineScope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val appList = rememberAppListState()
    var report by remember { mutableStateOf<Map<PermissionGroup, List<PermissionHolder>>?>(null) }
    var opened by remember { mutableStateOf<PermissionGroup?>(null) }
    val appsByPackage = remember(appList.apps) { appList.apps.associateBy { it.packageName } }

    val reload: suspend () -> Unit = {
        val packages = appList.apps.map { it.packageName }
        report = withContext(Dispatchers.IO) { PermissionReportManager.report(context, packages) }
    }
    val revoke: (List<PermissionHolder>) -> Unit = { holders ->
        coroutineScope.launch {
            val success = withContext(Dispatchers.IO) { holders.map(PermissionReportManager::revoke).all { it } }
            if (!success) Toast.makeText(context, ShizukuHelper.failureMessage(context), Toast.LENGTH_SHORT).show()
            reload()
            if (opened?.let { report?.get(it) }.isNullOrEmpty()) opened = null
        }
    }

    LaunchedEffect(appList.isLoading) {
        if (appList.isLoading) return@LaunchedEffect
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) { reload() }
    }

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            ScreenTopBar(
                title = stringResource(R.string.permission_report),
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
                InfoCard(dismissKey = "permission_report_info", texts = listOf(stringResource(R.string.permission_report_info)))
            }
            if (!hasShizukuPermission) {
                item(key = "setup") {
                    SetupNudgeCard(message = stringResource(R.string.developer_needs_shizuku), onOpenSetup = openSetup)
                }
            }
            val current = report
            if (current == null) {
                item(key = "loading") {
                    Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        LoadingIndicator()
                    }
                }
            } else if (current.isEmpty()) {
                item(key = "empty") { PickerMessage(stringResource(R.string.permission_report_empty)) }
            } else {
                val rows = current.map { (group, holders) ->
                    @Composable {
                        NavigationRow(
                            icon = GROUP_ICONS.getValue(group),
                            title = stringResource(group.labelRes),
                            description = pluralStringResource(R.plurals.permission_report_app_count, holders.size, holders.size),
                            onClick = { opened = group }
                        )
                    }
                }
                cardRows(*rows.toTypedArray(), key = "group_")
            }
            item {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    opened?.let { group ->
        val holders = report?.get(group).orEmpty()
        if (holders.isNotEmpty()) {
            PermissionGroupSheet(
                group = group,
                holders = holders,
                appsByPackage = appsByPackage,
                canRevoke = hasShizukuPermission,
                onRevoke = revoke,
                onDismiss = { opened = null }
            )
        }
    }
}

@Composable
private fun PermissionGroupSheet(
    group: PermissionGroup,
    holders: List<PermissionHolder>,
    appsByPackage: Map<String, InstalledAppInfo>,
    canRevoke: Boolean,
    onRevoke: (List<PermissionHolder>) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var confirmAll by remember { mutableStateOf(false) }
    val groupLabel = stringResource(group.labelRes)

    PickerSheet(
        title = groupLabel,
        subtitle = pluralStringResource(R.plurals.permission_report_app_count, holders.size, holders.size),
        onDismiss = onDismiss
    ) {
        items(holders, key = { it.packageName }) { holder ->
            val labels = remember(holder) { holder.permissions.map { PermissionReportManager.label(context, it) } }
            PickerRow(
                title = appsByPackage[holder.packageName]?.label ?: holder.packageName,
                subtitle = labels.joinToString(", "),
                onClick = { openAppInfo(context, holder.packageName) },
                trailing = {
                    TextButton(
                        onClick = { onRevoke(listOf(holder)) },
                        enabled = canRevoke,
                        shapes = ButtonDefaults.shapes()
                    ) {
                        Text(stringResource(R.string.permission_report_revoke))
                    }
                }
            ) {
                AppIcon(packageName = holder.packageName, modifier = Modifier.size(40.dp))
            }
        }
        item(key = "revoke_all") {
            OutlinedButton(
                onClick = { confirmAll = true },
                enabled = canRevoke,
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
            ) {
                Text(stringResource(R.string.permission_report_revoke_all))
            }
        }
    }

    if (confirmAll) {
        AlertDialog(
            onDismissRequest = { confirmAll = false },
            title = { Text(stringResource(R.string.permission_report_revoke_all)) },
            text = {
                Text(pluralStringResource(R.plurals.permission_report_revoke_all_confirm, holders.size, groupLabel, holders.size))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmAll = false
                        onRevoke(holders)
                    },
                    shapes = ButtonDefaults.shapes()
                ) {
                    Text(stringResource(R.string.permission_report_revoke))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmAll = false }, shapes = ButtonDefaults.shapes()) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}
