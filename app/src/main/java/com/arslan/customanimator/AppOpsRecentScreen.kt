package com.arslan.customanimator

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.arslan.customanimator.data.InstalledAppInfo
import com.arslan.customanimator.ui.components.ScreenTopBar
import com.arslan.customanimator.ui.components.screenContentPadding
import com.arslan.customanimator.utils.AppOpAccess
import com.arslan.customanimator.utils.AppOpsAuditManager
import com.arslan.customanimator.utils.LocalShizukuPermission
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppOpsRecentScreen(
    onBack: () -> Unit,
    hasShizukuPermission: Boolean = LocalShizukuPermission.current,
    listState: LazyListState = rememberLazyListState()
) {
    val openSetup = LocalOpenSetupGuide.current
    val appList = rememberAppListState()
    var recent by remember { mutableStateOf<List<AppOpAccess>?>(null) }
    var editing by remember { mutableStateOf<InstalledAppInfo?>(null) }
    val appsByPackage = remember(appList.apps) { appList.apps.associateBy { it.packageName } }

    LaunchedEffect(hasShizukuPermission, appList.isLoading) {
        if (!hasShizukuPermission || appList.isLoading) return@LaunchedEffect
        val packages = appList.apps.map { it.packageName }
        recent = withContext(Dispatchers.IO) { AppOpsAuditManager.recentAccess(packages) }
    }

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            ScreenTopBar(
                title = stringResource(R.string.app_ops_recent),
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
            if (!hasShizukuPermission) {
                item(key = "setup") {
                    SetupNudgeCard(message = stringResource(R.string.developer_needs_shizuku), onOpenSetup = openSetup)
                }
                return@LazyColumn
            }
            recentAccessItems(recent, appsByPackage, onOpen = { editing = it })
            item {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    editing?.let { app ->
        AppOpsSheet(app = app, onDismiss = { editing = null })
    }
}

private fun LazyListScope.recentAccessItems(
    recent: List<AppOpAccess>?,
    appsByPackage: Map<String, InstalledAppInfo>,
    onOpen: (InstalledAppInfo) -> Unit
) {
    if (recent == null) {
        item(key = "recent_loading") {
            Box(modifier = Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                LoadingIndicator()
            }
        }
        return
    }
    if (recent.isEmpty()) {
        item(key = "recent_empty") { PickerMessage(stringResource(R.string.app_ops_recent_empty)) }
        return
    }
    items(recent, key = { "recent_${it.packageName}_${it.op.shellName}" }) { access ->
        val app = appsByPackage[access.packageName]
        PickerRow(
            title = app?.label ?: access.packageName,
            subtitle = stringResource(
                R.string.app_op_status,
                stringResource(access.op.labelRes),
                accessTimeText(access.agoMs, access.running)
            ),
            enabled = app != null,
            onClick = { app?.let(onOpen) }
        ) {
            AppIcon(packageName = access.packageName, modifier = Modifier.size(40.dp))
        }
    }
}
