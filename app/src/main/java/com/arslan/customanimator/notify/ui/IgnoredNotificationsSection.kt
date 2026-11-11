package com.arslan.customanimator.notify.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.arslan.customanimator.AppIcon
import com.arslan.customanimator.AppPickerSheet
import com.arslan.customanimator.R
import com.arslan.customanimator.notify.data.IgnoreRule
import com.arslan.customanimator.notify.data.IgnoreType
import com.arslan.customanimator.notify.data.bodyIsRegex
import com.arslan.customanimator.notify.data.bodyPattern
import com.arslan.customanimator.notify.data.titleIsRegex
import com.arslan.customanimator.notify.data.titlePattern
import com.arslan.customanimator.ui.components.AppCard
import com.arslan.customanimator.ui.components.ScreenTopBar
import com.arslan.customanimator.ui.components.StatusPill
import com.arslan.customanimator.ui.components.StatusTone

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IgnoredNotificationsSection(
    onNavigateBack: () -> Unit,
    viewModel: IgnoredNotificationsViewModel = viewModel()
) {
    val rules by viewModel.rules.collectAsState()
    var editing by remember { mutableStateOf<IgnoreRule?>(null) }
    var showAppPicker by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { viewModel.refresh() }

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showAppPicker = true },
                icon = { Icon(imageVector = Icons.Default.Add, contentDescription = null) },
                text = { Text(stringResource(R.string.pn_filter_add), maxLines = 1) }
            )
        },
        topBar = {
            ScreenTopBar(
                title = stringResource(R.string.pn_ignored_notifications_title),
                onBack = onNavigateBack,
                scrollBehavior = scrollBehavior
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 88.dp)
        ) {
            item(key = "intro") {
                Text(
                    text = stringResource(R.string.pn_filter_intro),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                )
            }
            if (rules.isEmpty()) {
                item(key = "empty") {
                    AppCard(contentPadding = 20.dp) {
                        Text(
                            text = stringResource(R.string.pn_filters_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            items(rules, key = { it.id }) { rule ->
                FilterRow(rule = rule, onClick = { editing = rule }, modifier = Modifier.animateItem())
            }
        }
    }

    if (showAppPicker) {
        AppPickerSheet(
            onDismiss = { showAppPicker = false },
            onPick = { app ->
                showAppPicker = false
                editing = IgnoreRule(type = IgnoreType.APP, packageName = app.packageName, appName = app.label)
            }
        )
    }

    editing?.let { rule ->
        val isNew = rules.none { it.id == rule.id }
        FilterEditorDialog(
            initial = rule,
            isNew = isNew,
            onDismiss = { editing = null },
            onSave = {
                viewModel.saveRule(it)
                editing = null
            },
            onDelete = if (isNew) null else {
                {
                    viewModel.removeRule(rule.id)
                    editing = null
                }
            }
        )
    }
}

@Composable
private fun FilterRow(rule: IgnoreRule, onClick: () -> Unit, modifier: Modifier = Modifier) {
    AppCard(onClick = onClick, contentPadding = 16.dp, modifier = modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AppIcon(packageName = rule.packageName, modifier = Modifier.size(40.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = rule.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                FilterSummary(rule)
            }
            StatusPill(
                text = stringResource(
                    if (rule.blocksNotification) R.string.pn_filter_pill_dismissed else R.string.pn_filter_pill_hidden
                ),
                tone = if (rule.blocksNotification) StatusTone.WARNING else StatusTone.NEUTRAL
            )
        }
    }
}

@Composable
private fun FilterSummary(rule: IgnoreRule) {
    if (rule.type == IgnoreType.APP) {
        SummaryLine(stringResource(R.string.pn_filter_all))
        return
    }
    if (rule.titlePattern.isNotEmpty()) {
        SummaryLine(stringResource(R.string.pn_filter_title_field) + ": " + quoted(rule.titlePattern, rule.titleIsRegex))
    }
    if (rule.bodyPattern.isNotEmpty()) {
        SummaryLine(stringResource(R.string.pn_filter_body_field) + ": " + quoted(rule.bodyPattern, rule.bodyIsRegex))
    }
}

@Composable
private fun SummaryLine(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis
    )
}

private fun quoted(value: String, isRegex: Boolean): String = if (isRegex) "/$value/" else "\"$value\""
