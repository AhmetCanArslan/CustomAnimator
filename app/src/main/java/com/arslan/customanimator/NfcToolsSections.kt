package com.arslan.customanimator

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AllInclusive
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.KeyOff
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.arslan.customanimator.ui.components.AppCard
import com.arslan.customanimator.ui.components.ConnectedChoiceGroup
import com.arslan.customanimator.ui.components.clearFocusOnTapOutside
import com.arslan.customanimator.ui.theme.AppMotionScheme
import com.arslan.customanimator.utils.NfcMemoryDump
import com.arslan.customanimator.utils.NfcPayloadType
import com.arslan.customanimator.utils.NfcRecordInfo
import com.arslan.customanimator.utils.NfcRecordKind
import com.arslan.customanimator.utils.NfcResult
import com.arslan.customanimator.utils.NfcTagAction
import com.arslan.customanimator.utils.NfcTagInfo
import com.arslan.customanimator.utils.NfcToolsManager
import com.arslan.customanimator.utils.SavedNfcCard
import com.arslan.customanimator.utils.toHex

enum class NfcToolMode(@StringRes val labelRes: Int) {
    READ(R.string.nfc_tools_mode_read),
    WRITE(R.string.nfc_tools_mode_write),
    OTHER(R.string.nfc_tools_mode_other),
    SAVED(R.string.nfc_tools_mode_saved)
}

enum class NfcOtherTool(val icon: ImageVector, @StringRes val titleRes: Int, @StringRes val descriptionRes: Int) {
    COPY(Icons.Filled.ContentCopy, R.string.nfc_tools_copy, R.string.nfc_tools_copy_desc),
    COPY_INFINITE(Icons.Filled.AllInclusive, R.string.nfc_tools_copy_infinite, R.string.nfc_tools_copy_infinite_desc),
    ERASE(Icons.Filled.DeleteSweep, R.string.nfc_tools_erase, R.string.nfc_tools_erase_desc),
    LOCK(Icons.Filled.Lock, R.string.nfc_tools_lock, R.string.nfc_tools_lock_desc),
    READ_MEMORY(Icons.Filled.Layers, R.string.nfc_tools_read_memory, R.string.nfc_tools_read_memory_desc),
    FORMAT(Icons.Filled.Storage, R.string.nfc_tools_format, R.string.nfc_tools_format_desc),
    SET_PASSWORD(Icons.Filled.Key, R.string.nfc_tools_set_password, R.string.nfc_tools_set_password_desc),
    REMOVE_PASSWORD(Icons.Filled.KeyOff, R.string.nfc_tools_remove_password, R.string.nfc_tools_remove_password_desc),
    COMMAND(Icons.Filled.Code, R.string.nfc_tools_command, R.string.nfc_tools_command_desc),
    WRITE_DUMP(Icons.Filled.FileOpen, R.string.nfc_tools_write_dump, R.string.nfc_tools_write_dump_desc)
}

enum class NfcInput(@StringRes val titleRes: Int, @StringRes val labelRes: Int) {
    SET_PASSWORD(R.string.nfc_tools_set_password, R.string.nfc_tools_password),
    REMOVE_PASSWORD(R.string.nfc_tools_remove_password, R.string.nfc_tools_password),
    COMMAND(R.string.nfc_tools_command, R.string.nfc_tools_command_hex),
    CARD_NAME(R.string.nfc_tools_save_card, R.string.nfc_tools_card_name)
}

internal fun LazyListScope.nfcItem(key: String, content: @Composable () -> Unit) {
    item(key = key, contentType = key) {
        Box(modifier = Modifier.nfcItem(this)) { content() }
    }
}

private fun Modifier.nfcItem(scope: LazyItemScope): Modifier = with(scope) { animateItem() }.padding(bottom = NFC_ITEM_GAP)

internal fun LazyListScope.nfcReadItems(tag: NfcTagInfo?, onSave: () -> Unit) {
    if (tag == null) {
        nfcItem("nfc_waiting") { NfcWaitingCard() }
        return
    }
    nfcItem("nfc_tag_${tag.uid}") { NfcTagCard(tag) }
    nfcItem("nfc_records_${tag.uid}") { NfcRecordsCard(tag.records) }
    nfcItem("nfc_save_tag") {
        Button(onClick = onSave, shapes = ButtonDefaults.shapes()) {
            Text(stringResource(R.string.nfc_tools_save_card), style = MaterialTheme.typography.bodySmall, maxLines = 1)
        }
    }
}

internal fun LazyListScope.nfcOtherItems(
    dump: NfcMemoryDump?,
    response: String?,
    onTool: (NfcOtherTool) -> Unit,
    onExportDump: () -> Unit,
    onSaveDump: () -> Unit
) {
    if (dump != null) nfcItem("nfc_dump") { NfcDumpCard(dump, onExportDump, onSaveDump) }
    if (response != null) nfcItem("nfc_response") { NfcResponseCard(response) }
    cardRows(
        *NfcOtherTool.entries.map { tool ->
            @Composable {
                NavigationRow(
                    icon = tool.icon,
                    title = stringResource(tool.titleRes),
                    description = stringResource(tool.descriptionRes),
                    onClick = { onTool(tool) }
                )
            }
        }.toTypedArray(),
        key = "nfc_tool_"
    )
}

internal fun LazyListScope.nfcSavedItems(
    cards: List<SavedNfcCard>?,
    onWrite: (SavedNfcCard) -> Unit,
    onDelete: (SavedNfcCard) -> Unit
) {
    cards ?: return
    if (cards.isEmpty()) {
        nfcItem("nfc_no_cards") { NfcNote(R.string.nfc_tools_no_cards) }
        return
    }
    items(cards, key = { it.id }, contentType = { NFC_CARD_CONTENT_TYPE }) { card ->
        NfcSavedCard(
            card = card,
            onWrite = { onWrite(card) },
            onDelete = { onDelete(card) },
            modifier = Modifier.nfcItem(this)
        )
    }
    nfcItem("nfc_clone_note") { NfcNote(R.string.nfc_tools_clone_note) }
}

@Composable
internal fun NfcWriteCard(
    type: NfcPayloadType,
    value: String,
    onTypeChange: (NfcPayloadType) -> Unit,
    onValueChange: (String) -> Unit,
    canWrite: Boolean,
    onWrite: () -> Unit,
    onSave: () -> Unit
) {
    AppCard(contentPadding = 16.dp) {
        ConnectedChoiceGroup(
            options = NfcPayloadType.entries.map { it to stringResource(it.labelRes()) },
            selected = type,
            onSelect = onTypeChange
        )
        Spacer(modifier = Modifier.height(12.dp))
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(stringResource(R.string.nfc_tools_content)) },
            singleLine = type != NfcPayloadType.TEXT,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(16.dp))
        NfcButtonRow {
            Button(onClick = onWrite, enabled = canWrite, shapes = ButtonDefaults.shapes()) {
                Text(stringResource(R.string.nfc_tools_mode_write), style = MaterialTheme.typography.bodySmall, maxLines = 1)
            }
            OutlinedButton(onClick = onSave, enabled = canWrite, shapes = ButtonDefaults.shapes()) {
                Text(stringResource(R.string.nfc_tools_save_card), style = MaterialTheme.typography.bodySmall, maxLines = 1)
            }
        }
    }
}

@Composable
internal fun NfcPendingCard(action: NfcTagAction, onCancel: () -> Unit) {
    AppCard(contentPadding = 16.dp, highlighted = true) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LoadingIndicator(modifier = Modifier.size(36.dp))
            AnimatedContent(
                targetState = action.pendingTextRes(),
                transitionSpec = {
                    fadeIn(AppMotionScheme.defaultEffectsSpec()) togetherWith fadeOut(AppMotionScheme.fastEffectsSpec())
                },
                modifier = Modifier.weight(1f),
                label = "nfcPendingText"
            ) { textRes ->
                Text(stringResource(textRes), style = MaterialTheme.typography.bodyMedium)
            }
            OutlinedButton(onClick = onCancel, shapes = ButtonDefaults.shapes()) {
                Text(stringResource(R.string.cancel), style = MaterialTheme.typography.bodySmall, maxLines = 1)
            }
        }
    }
}

@Composable
internal fun NfcInputDialog(input: NfcInput, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var value by remember { mutableStateOf("") }
    AlertDialog(
        modifier = Modifier.clearFocusOnTapOutside(),
        onDismissRequest = onDismiss,
        title = { Text(stringResource(input.titleRes)) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                label = { Text(stringResource(input.labelRes)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(value.trim()) }, enabled = value.isNotBlank(), shapes = ButtonDefaults.shapes()) {
                Text(stringResource(R.string.ok))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.cancel)) }
        }
    )
}

@Composable
internal fun NfcActionConfirmDialog(action: NfcTagAction, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    val title = stringResource(action.confirmTitleRes())
    NfcDestructiveDialog(
        title = title,
        message = stringResource(action.confirmMessageRes()),
        confirmLabel = title,
        onDismiss = onDismiss,
        onConfirm = onConfirm
    )
}

@Composable
internal fun NfcDeleteCardDialog(card: SavedNfcCard, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    NfcDestructiveDialog(
        title = stringResource(R.string.nfc_tools_delete_card),
        message = stringResource(R.string.nfc_tools_delete_card_message, card.name),
        confirmLabel = stringResource(R.string.delete),
        onDismiss = onDismiss,
        onConfirm = onConfirm
    )
}

@Composable
private fun NfcDestructiveDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                shapes = ButtonDefaults.shapes()
            ) {
                Text(confirmLabel, maxLines = 1)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.cancel)) }
        }
    )
}

@Composable
internal fun NfcNote(@StringRes textRes: Int) {
    Text(
        text = stringResource(textRes),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@StringRes
internal fun NfcResult.textRes(): Int = when (this) {
    NfcResult.SUCCESS -> R.string.action_succeeded
    NfcResult.COPIED -> R.string.nfc_tools_copied
    NfcResult.NOT_NDEF -> R.string.nfc_tools_result_not_ndef
    NfcResult.READ_ONLY -> R.string.nfc_tools_result_read_only
    NfcResult.TOO_LARGE -> R.string.nfc_tools_result_too_large
    NfcResult.UNSUPPORTED -> R.string.nfc_tools_result_unsupported
    NfcResult.AUTH_FAILED -> R.string.nfc_tools_result_auth_failed
    NfcResult.INVALID_INPUT -> R.string.nfc_tools_result_invalid
    NfcResult.FAILED -> R.string.nfc_tools_result_failed
}

@StringRes
private fun NfcTagAction.pendingTextRes(): Int = when (this) {
    is NfcTagAction.Copy -> R.string.nfc_tools_hold_source
    is NfcTagAction.Write -> if (repeat) R.string.nfc_tools_hold_next else R.string.nfc_tools_hold_target
    else -> R.string.nfc_tools_hold_target
}

@StringRes
private fun NfcTagAction.confirmTitleRes(): Int = when (this) {
    NfcTagAction.Lock -> R.string.nfc_tools_lock
    NfcTagAction.Format -> R.string.nfc_tools_format
    else -> R.string.nfc_tools_erase
}

@StringRes
private fun NfcTagAction.confirmMessageRes(): Int = when (this) {
    NfcTagAction.Lock -> R.string.nfc_tools_lock_confirm
    NfcTagAction.Format -> R.string.nfc_tools_format_confirm
    else -> R.string.nfc_tools_erase_confirm
}

@Composable
private fun NfcWaitingCard() {
    AppCard(contentPadding = 16.dp) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LoadingIndicator(modifier = Modifier.size(36.dp))
            Text(stringResource(R.string.nfc_tools_hold_tag), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun NfcTagCard(tag: NfcTagInfo) {
    AppCard(contentPadding = 16.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            LabelSectionTitle(stringResource(R.string.nfc_tools_section_tag))
            LabeledValue(stringResource(R.string.nfc_tools_uid), tag.uid)
            LabeledValue(stringResource(R.string.nfc_tools_tech), tag.technologies.joinToString(", "))
            tag.ndefType?.let { LabeledValue(stringResource(R.string.nfc_tools_type), it) }
            tag.maxSize?.let { LabeledValue(stringResource(R.string.nfc_tools_size), stringResource(R.string.nfc_tools_bytes, it)) }
            tag.writable?.let {
                LabeledValue(stringResource(R.string.nfc_tools_writable), stringResource(if (it) R.string.yes else R.string.no))
            }
        }
    }
}

@Composable
private fun NfcRecordsCard(records: List<NfcRecordInfo>) {
    AppCard(contentPadding = 16.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            LabelSectionTitle(stringResource(R.string.nfc_tools_section_records))
            NfcRecordList(records)
        }
    }
}

@Composable
private fun NfcRecordList(records: List<NfcRecordInfo>) {
    if (records.isEmpty()) {
        Text(stringResource(R.string.nfc_tools_no_records), style = MaterialTheme.typography.bodySmall)
    }
    records.forEach { LabeledValue(stringResource(it.kind.labelRes()), it.value) }
}

@Composable
private fun NfcDumpCard(dump: NfcMemoryDump, onExport: () -> Unit, onSave: () -> Unit) {
    AppCard(contentPadding = 16.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            LabelSectionTitle(stringResource(R.string.nfc_tools_read_memory))
            LabeledValue(dump.chip, stringResource(R.string.nfc_tools_bytes, dump.bytes.size))
            if (dump.unreadableBlocks.isNotEmpty()) NfcNote(R.string.nfc_tools_unreadable_blocks)
            val hex = remember(dump) {
                dump.bytes.asList().chunked(dump.blockSize).mapIndexed { index, block ->
                    "%03d  %s".format(index, block.toByteArray().toHex(" "))
                }.joinToString("\n")
            }
            Text(
                text = hex,
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace
            )
            NfcButtonRow {
                Button(onClick = onExport, shapes = ButtonDefaults.shapes()) {
                    Text(stringResource(R.string.nfc_tools_export_dump), style = MaterialTheme.typography.bodySmall, maxLines = 1)
                }
                OutlinedButton(onClick = onSave, shapes = ButtonDefaults.shapes()) {
                    Text(stringResource(R.string.nfc_tools_save_card), style = MaterialTheme.typography.bodySmall, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun NfcResponseCard(response: String) {
    AppCard(contentPadding = 16.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            LabelSectionTitle(stringResource(R.string.nfc_tools_response))
            Text(response, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
        }
    }
}

@Composable
private fun NfcSavedCard(
    card: SavedNfcCard,
    onWrite: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val records = remember(card.id) { card.message?.let(NfcToolsManager::describe) }
    AppCard(modifier = modifier, contentPadding = 16.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(card.name, style = MaterialTheme.typography.titleMedium)
            if (card.uid.isNotEmpty()) LabeledValue(stringResource(R.string.nfc_tools_uid), card.uid)
            records?.let { NfcRecordList(it) }
            card.dump?.let { LabeledValue(stringResource(R.string.nfc_tools_read_memory), stringResource(R.string.nfc_tools_bytes, it.size)) }
            NfcButtonRow {
                Button(onClick = onWrite, shapes = ButtonDefaults.shapes()) {
                    Text(stringResource(R.string.nfc_tools_mode_write), style = MaterialTheme.typography.bodySmall, maxLines = 1)
                }
                OutlinedButton(
                    onClick = onDelete,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    shapes = ButtonDefaults.shapes()
                ) {
                    Text(stringResource(R.string.delete), style = MaterialTheme.typography.bodySmall, maxLines = 1)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NfcButtonRow(content: @Composable () -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) { content() }
}

private val NFC_ITEM_GAP = 12.dp
private const val NFC_CARD_CONTENT_TYPE = "nfcSavedCard"

@StringRes
private fun NfcRecordKind.labelRes(): Int = when (this) {
    NfcRecordKind.TEXT -> R.string.nfc_tools_record_text
    NfcRecordKind.URI -> R.string.nfc_tools_record_link
    NfcRecordKind.MIME -> R.string.nfc_tools_record_data
    NfcRecordKind.APP -> R.string.nfc_tools_record_app
    NfcRecordKind.EMPTY -> R.string.nfc_tools_record_empty
    NfcRecordKind.OTHER -> R.string.nfc_tools_record_other
}

@StringRes
private fun NfcPayloadType.labelRes(): Int = when (this) {
    NfcPayloadType.TEXT -> R.string.nfc_tools_record_text
    NfcPayloadType.URL -> R.string.nfc_tools_record_link
    NfcPayloadType.PHONE -> R.string.nfc_tools_payload_phone
    NfcPayloadType.EMAIL -> R.string.nfc_tools_payload_email
}
