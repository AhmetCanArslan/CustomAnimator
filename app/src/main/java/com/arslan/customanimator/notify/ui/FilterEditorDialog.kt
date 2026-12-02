package com.arslan.customanimator.notify.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.arslan.customanimator.AppIcon
import com.arslan.customanimator.R
import com.arslan.customanimator.notify.data.IgnoreMatcher
import com.arslan.customanimator.notify.data.IgnoreRule
import com.arslan.customanimator.notify.data.LogEntry
import com.arslan.customanimator.notify.data.LoggingManager
import com.arslan.customanimator.notify.data.bodyIsRegex
import com.arslan.customanimator.notify.data.bodyPattern
import com.arslan.customanimator.notify.data.literalToNumberRegex
import com.arslan.customanimator.notify.data.titleIsRegex
import com.arslan.customanimator.notify.data.titlePattern
import com.arslan.customanimator.notify.data.withPatterns
import com.arslan.customanimator.ui.components.ConnectedChoiceGroup
import com.arslan.customanimator.ui.components.clearFocusOnTapOutside
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun FilterEditorDialog(
    initial: IgnoreRule,
    isNew: Boolean,
    onDismiss: () -> Unit,
    onSave: (IgnoreRule) -> Unit,
    onDelete: (() -> Unit)? = null
) {
    val context = LocalContext.current
    var title by rememberSaveable { mutableStateOf(initial.titlePattern) }
    var titleRegex by rememberSaveable { mutableStateOf(initial.titleIsRegex) }
    var body by rememberSaveable { mutableStateOf(initial.bodyPattern) }
    var bodyRegex by rememberSaveable { mutableStateOf(initial.bodyIsRegex) }
    var dismisses by rememberSaveable { mutableStateOf(initial.blocksNotification) }
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }

    val draft = initial.withPatterns(title, titleRegex, body, bodyRegex).copy(blocksNotification = dismisses)
    val titleInvalid = titleRegex && !isValidRegex(title)
    val bodyInvalid = bodyRegex && !isValidRegex(body)
    val history by produceState(emptyList<LogEntry>()) {
        value = withContext(Dispatchers.IO) { LoggingManager.getInstance(context).getLogs() }
    }
    val historyMatches = remember(draft, history) {
        history.count { IgnoreMatcher.matches(draft, it.packageName, it.title, it.body) }
    }

    val requestDismiss = { if (draft != initial) confirmDiscard = true else onDismiss() }

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text(stringResource(R.string.pn_filter_unsaved_title)) },
            text = { Text(stringResource(R.string.pn_filter_unsaved_body)) },
            confirmButton = {
                TextButton(onClick = onDismiss, shapes = ButtonDefaults.shapes()) {
                    Text(stringResource(R.string.pn_filter_unsaved_discard), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDiscard = false }, shapes = ButtonDefaults.shapes()) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    AlertDialog(
        modifier = Modifier.clearFocusOnTapOutside(),
        onDismissRequest = requestDismiss,
        title = {
            Text(
                text = stringResource(if (isNew) R.string.pn_filter_new_title else R.string.pn_filter_edit_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                FilterAppHeader(initial)
                Text(
                    text = stringResource(R.string.pn_filter_fields_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FilterPatternField(
                    label = stringResource(R.string.pn_filter_title_field),
                    value = title,
                    isRegex = titleRegex,
                    isInvalid = titleInvalid,
                    onValueChange = { title = it },
                    onRegexChange = { titleRegex = it }
                )
                FilterPatternField(
                    label = stringResource(R.string.pn_filter_body_field),
                    value = body,
                    isRegex = bodyRegex,
                    isInvalid = bodyInvalid,
                    onValueChange = { body = it },
                    onRegexChange = { bodyRegex = it }
                )
                Text(
                    text = stringResource(R.string.pn_filter_history_matches, historyMatches),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = stringResource(R.string.pn_filter_action_label),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                ConnectedChoiceGroup(
                    options = listOf(
                        false to stringResource(R.string.pn_filter_action_keep),
                        true to stringResource(R.string.pn_filter_action_dismiss)
                    ),
                    selected = dismisses,
                    onSelect = { dismisses = it }
                )
                Text(
                    text = stringResource(
                        if (dismisses) R.string.pn_filter_action_dismiss_desc else R.string.pn_filter_action_keep_desc
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(draft) },
                enabled = !titleInvalid && !bodyInvalid,
                shapes = ButtonDefaults.shapes()
            ) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = {
            Row {
                if (onDelete != null) {
                    TextButton(onClick = onDelete, shapes = ButtonDefaults.shapes()) {
                        Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = requestDismiss, shapes = ButtonDefaults.shapes()) {
                    Text(stringResource(R.string.cancel))
                }
            }
        }
    )
}

@Composable
private fun FilterAppHeader(rule: IgnoreRule) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        AppIcon(packageName = rule.packageName, modifier = Modifier.size(36.dp))
        Text(
            text = rule.displayName,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun FilterPatternField(
    label: String,
    value: String,
    isRegex: Boolean,
    isInvalid: Boolean,
    onValueChange: (String) -> Unit,
    onRegexChange: (Boolean) -> Unit
) {
    var literalBeforeRegex by rememberSaveable { mutableStateOf<String?>(null) }
    var convertedRegex by rememberSaveable { mutableStateOf<String?>(null) }
    val toggleRegex = {
        if (isRegex) {
            literalBeforeRegex?.takeIf { value == convertedRegex }?.let(onValueChange)
        } else {
            val converted = literalToNumberRegex(value)
            literalBeforeRegex = value
            convertedRegex = converted
            onValueChange(converted)
        }
        onRegexChange(!isRegex)
    }
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        placeholder = { Text(stringResource(R.string.pn_filter_any)) },
        isError = isInvalid,
        supportingText = if (isInvalid) {
            { Text(stringResource(R.string.pn_filter_invalid_regex)) }
        } else {
            null
        },
        trailingIcon = {
            FilterChip(
                selected = isRegex,
                onClick = toggleRegex,
                label = { Text(stringResource(R.string.pn_ignore_dialog_regex)) },
                modifier = Modifier.padding(end = 8.dp)
            )
        },
        maxLines = 3,
        textStyle = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.fillMaxWidth()
    )
}

internal val IgnoreRule.displayName: String
    get() = appName?.ifBlank { null } ?: packageName

private fun isValidRegex(pattern: String): Boolean =
    pattern.isBlank() || runCatching { Regex(pattern.trim()) }.isSuccess
