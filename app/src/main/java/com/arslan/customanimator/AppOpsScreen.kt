package com.arslan.customanimator

import android.text.format.DateUtils
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoMode
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.History
import androidx.annotation.StringRes
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.filled.Update
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.arslan.customanimator.data.InstalledAppInfo
import com.arslan.customanimator.ui.components.ScreenTopBar
import com.arslan.customanimator.ui.components.screenContentPadding
import com.arslan.customanimator.utils.AppOp
import com.arslan.customanimator.utils.AppOpMode
import com.arslan.customanimator.utils.AppOpState
import com.arslan.customanimator.utils.AppOpsAuditManager
import com.arslan.customanimator.utils.LocalShizukuPermission
import com.arslan.customanimator.utils.ShizukuHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private class AppOpsReport(
    val screen: HomeScreen,
    val icon: ImageVector,
    @StringRes val titleRes: Int,
    @StringRes val descriptionRes: Int
)

private val APP_OPS_REPORTS = listOf(
    AppOpsReport(HomeScreen.APP_OPS_RECENT, Icons.Filled.History, R.string.app_ops_recent, R.string.app_ops_recent_desc),
    AppOpsReport(HomeScreen.PERMISSION_REPORT, Icons.Filled.Shield, R.string.permission_report, R.string.permission_report_desc),
    AppOpsReport(HomeScreen.TRACKER_SCANNER, Icons.Filled.TrackChanges, R.string.tracker_scanner, R.string.tracker_scanner_desc),
    AppOpsReport(HomeScreen.APP_TARGETS, Icons.Filled.Update, R.string.app_targets, R.string.app_targets_desc)
)

internal val OP_ICONS = mapOf(
    AppOp.CAMERA to Icons.Filled.CameraAlt,
    AppOp.RECORD_AUDIO to Icons.Filled.Mic,
    AppOp.FINE_LOCATION to Icons.Filled.MyLocation,
    AppOp.COARSE_LOCATION to Icons.Filled.LocationOn,
    AppOp.READ_CLIPBOARD to Icons.Filled.ContentPaste,
    AppOp.RUN_IN_BACKGROUND to Icons.Filled.Sync,
    AppOp.RUN_ANY_IN_BACKGROUND to Icons.Filled.AutoMode,
    AppOp.WAKE_LOCK to Icons.Filled.Bedtime,
    AppOp.SYSTEM_ALERT_WINDOW to Icons.Filled.Layers
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppOpsScreen(
    onBack: () -> Unit,
    onOpen: (HomeScreen) -> Unit,
    hasShizukuPermission: Boolean = LocalShizukuPermission.current,
    listState: LazyListState = rememberLazyListState()
) {
    val openSetup = LocalOpenSetupGuide.current
    val appList = rememberAppListState()
    var editing by remember { mutableStateOf<InstalledAppInfo?>(null) }

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            ScreenTopBar(
                title = stringResource(R.string.app_ops),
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
                InfoCard(dismissKey = "app_ops_info", texts = listOf(stringResource(R.string.app_ops_info)))
            }
            cardRows(*APP_OPS_REPORTS.map { report ->
                @Composable {
                    NavigationRow(
                        icon = report.icon,
                        title = stringResource(report.titleRes),
                        description = stringResource(report.descriptionRes),
                        onClick = { onOpen(report.screen) }
                    )
                }
            }.toTypedArray(), key = "report_")
            item(key = "apps_gap") { Spacer(modifier = Modifier.height(16.dp)) }
            if (!hasShizukuPermission) {
                item(key = "setup") {
                    SetupNudgeCard(message = stringResource(R.string.developer_needs_shizuku), onOpenSetup = openSetup)
                }
            }
            sectionTitle(R.string.app_ops_apps)
            appList(appList) { app ->
                PickerRow(
                    title = app.label,
                    subtitle = app.packageName,
                    enabled = hasShizukuPermission,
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
        AppOpsSheet(app = app, onDismiss = { editing = null })
    }
}

@Composable
internal fun accessTimeText(agoMs: Long, running: Boolean): String {
    if (running) return stringResource(R.string.app_ops_running)
    val now = System.currentTimeMillis()
    return DateUtils.getRelativeTimeSpanString(now - agoMs, now, DateUtils.SECOND_IN_MILLIS).toString()
}

@Composable
internal fun AppOpsSheet(app: InstalledAppInfo, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var ops by remember(app.packageName) { mutableStateOf<List<AppOpState>?>(null) }
    var choosing by remember { mutableStateOf<AppOpState?>(null) }
    val showFailure = { Toast.makeText(context, ShizukuHelper.failureMessage(context), Toast.LENGTH_SHORT).show() }

    LaunchedEffect(app.packageName) {
        val loaded = withContext(Dispatchers.IO) { AppOpsAuditManager.packageOps(app.packageName) }
        if (loaded == null) {
            showFailure()
            onDismiss()
        } else {
            ops = loaded
        }
    }

    val choose: (AppOpState, AppOpMode) -> Unit = { state, mode ->
        val previous = ops
        ops = previous.orEmpty().filterNot { it.op == state.op } + state.copy(mode = mode.shellName)
        coroutineScope.launch {
            val success = withContext(Dispatchers.IO) {
                AppOpsAuditManager.setMode(app.packageName, state.op, mode, state.uidScoped)
            }
            if (!success) {
                ops = previous
                showFailure()
            }
        }
    }
    val reset: () -> Unit = {
        coroutineScope.launch {
            val reloaded = withContext(Dispatchers.IO) {
                if (AppOpsAuditManager.reset(app.packageName)) AppOpsAuditManager.packageOps(app.packageName) else null
            }
            if (reloaded == null) showFailure() else ops = reloaded
        }
    }

    PickerSheet(title = app.label, subtitle = app.packageName, onDismiss = onDismiss) {
        val current = ops
        if (current == null) {
            item(key = "ops_loading") {
                Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    LoadingIndicator()
                }
            }
            return@PickerSheet
        }
        items(displayedOps(current), key = { it.op }) { state ->
            AppOpRow(state = state, onClick = { choosing = state })
        }
        item(key = "ops_reset") {
            OutlinedButton(
                onClick = reset,
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
            ) {
                Text(stringResource(R.string.app_ops_reset))
            }
        }
    }

    choosing?.let { state ->
        AppOpModeDialog(
            state = state,
            onDismiss = { choosing = null },
            onChoose = { mode ->
                choosing = null
                choose(state, mode)
            }
        )
    }
}

private fun displayedOps(ops: List<AppOpState>): List<AppOpState> {
    val byOp = ops.associateBy { it.op }
    val known = AppOp.available.map { op ->
        byOp[op.shellName] ?: AppOpState(op.shellName, AppOpMode.DEFAULT.shellName, null, running = false, uidScoped = false)
    }
    val knownNames = AppOp.entries.map { it.shellName }.toSet()
    return known + ops.filterNot { it.op in knownNames }.sortedBy { it.op }
}

@Composable
private fun AppOpRow(state: AppOpState, onClick: () -> Unit) {
    val op = AppOp.fromShellName(state.op)
    val mode = modeLabel(state.mode)
    PickerRow(
        title = op?.let { stringResource(it.labelRes) } ?: state.op,
        subtitle = state.lastAccessAgoMs?.let {
            stringResource(R.string.app_op_status, mode, accessTimeText(it, state.running))
        } ?: mode,
        onClick = onClick
    ) {
        Icon(
            imageVector = OP_ICONS[op] ?: Icons.Filled.Tune,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(24.dp)
        )
    }
}

@Composable
private fun modeLabel(mode: String): String =
    AppOpMode.fromShellName(mode)?.let { stringResource(it.labelRes) } ?: mode

@Composable
private fun AppOpModeDialog(
    state: AppOpState,
    onDismiss: () -> Unit,
    onChoose: (AppOpMode) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(AppOp.fromShellName(state.op)?.let { stringResource(it.labelRes) } ?: state.op) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                AppOpMode.available.forEach { mode ->
                    CompileFilterOption(
                        selected = state.mode == mode.shellName,
                        label = stringResource(mode.labelRes),
                        description = stringResource(mode.descriptionRes),
                        onClick = { onChoose(mode) }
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
