package com.arslan.customanimator

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.widget.Toast
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.arslan.customanimator.ui.components.AppCard
import com.arslan.customanimator.ui.components.ConnectedChoiceGroup
import com.arslan.customanimator.ui.components.ScreenTopBar
import com.arslan.customanimator.utils.LocalShizukuPermission
import com.arslan.customanimator.utils.NfcActionOutcome
import com.arslan.customanimator.utils.NfcMemoryDump
import com.arslan.customanimator.utils.NfcPayloadType
import com.arslan.customanimator.utils.NfcTagAction
import com.arslan.customanimator.utils.NfcTagActions
import com.arslan.customanimator.utils.NfcTagInfo
import com.arslan.customanimator.utils.NfcToolsManager
import com.arslan.customanimator.utils.SavedNfcCard
import com.arslan.customanimator.utils.ShizukuHelper
import com.arslan.customanimator.utils.toHex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val NFC_READER_FLAGS = NfcAdapter.FLAG_READER_NFC_A or NfcAdapter.FLAG_READER_NFC_B or
    NfcAdapter.FLAG_READER_NFC_F or NfcAdapter.FLAG_READER_NFC_V
private const val DUMP_MIME = "application/octet-stream"

private class NfcDumpResult(val uid: String, val dump: NfcMemoryDump)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NfcToolsScreen(
    onBack: () -> Unit,
    hasShizukuPermission: Boolean = LocalShizukuPermission.current,
    listState: LazyListState = rememberLazyListState()
) {
    val context = LocalContext.current
    val openSetup = LocalOpenSetupGuide.current
    val coroutineScope = rememberCoroutineScope()
    val supported = remember { NfcToolsManager.isSupported(context) }
    var nfcEnabled by remember { mutableStateOf(NfcToolsManager.isEnabled(context)) }
    var mode by rememberSaveable { mutableStateOf(NfcToolMode.READ) }
    var payloadType by rememberSaveable { mutableStateOf(NfcPayloadType.TEXT) }
    var payloadValue by rememberSaveable { mutableStateOf("") }
    var lastTag by remember { mutableStateOf<NfcTagInfo?>(null) }
    var lastDump by remember { mutableStateOf<NfcDumpResult?>(null) }
    var response by remember { mutableStateOf<String?>(null) }
    var pending by remember { mutableStateOf<NfcTagAction?>(null) }
    var input by remember { mutableStateOf<NfcInput?>(null) }
    var confirm by remember { mutableStateOf<NfcTagAction?>(null) }
    var cardDraft by remember { mutableStateOf<SavedNfcCard?>(null) }
    var deleting by remember { mutableStateOf<SavedNfcCard?>(null) }
    var cards by remember { mutableStateOf<List<SavedNfcCard>?>(null) }

    NfcStateListener { nfcEnabled = NfcToolsManager.isEnabled(context) }

    val changeCards: (() -> Unit) -> Unit = { change ->
        coroutineScope.launch {
            cards = withContext(Dispatchers.IO) {
                change()
                NfcToolsManager.savedCards(context)
            }
        }
    }
    LaunchedEffect(Unit) { cards = withContext(Dispatchers.IO) { NfcToolsManager.savedCards(context) } }

    val composed = remember(payloadType, payloadValue) { NfcToolsManager.buildMessage(payloadType, payloadValue) }
    val toast: (Int) -> Unit = { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }

    val applyOutcome: (String, NfcActionOutcome) -> Unit = { uid, outcome ->
        pending = outcome.next
        outcome.dump?.let { lastDump = NfcDumpResult(uid, it) }
        outcome.response?.let { response = it }
        toast(outcome.result.textRes())
    }

    val handleTag: (Tag) -> Unit = { tag ->
        coroutineScope.launch {
            val action = pending
            if (action == null) {
                lastTag = withContext(Dispatchers.IO) { NfcToolsManager.readTag(tag) }
            } else {
                applyOutcome(tag.id.toHex(), withContext(Dispatchers.IO) { NfcTagActions.perform(tag, action) })
            }
        }
    }

    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val resumed = lifecycleState.isAtLeast(Lifecycle.State.RESUMED)
    val readerActive = supported && resumed && nfcEnabled && (mode != NfcToolMode.SAVED || pending != null)
    NfcReaderMode(active = readerActive, onTag = handleTag)

    val dumpPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        coroutineScope.launch {
            val bytes = withContext(Dispatchers.IO) { readBytes(context, uri) }
            if (bytes == null) toast(R.string.nfc_tools_result_invalid) else pending = NfcTagAction.WriteDump(bytes)
        }
    }
    val dumpExporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(DUMP_MIME)) { uri ->
        val bytes = lastDump?.dump?.bytes
        if (uri == null || bytes == null) return@rememberLauncherForActivityResult
        coroutineScope.launch {
            val written = withContext(Dispatchers.IO) { writeBytes(context, uri, bytes) }
            toast(if (written) R.string.action_succeeded else R.string.nfc_tools_result_failed)
        }
    }

    val onTool: (NfcOtherTool) -> Unit = { tool ->
        when (tool) {
            NfcOtherTool.COPY -> pending = NfcTagAction.Copy(repeat = false)
            NfcOtherTool.COPY_INFINITE -> pending = NfcTagAction.Copy(repeat = true)
            NfcOtherTool.ERASE -> confirm = NfcTagAction.Erase
            NfcOtherTool.LOCK -> confirm = NfcTagAction.Lock
            NfcOtherTool.READ_MEMORY -> pending = NfcTagAction.ReadMemory
            NfcOtherTool.FORMAT -> confirm = NfcTagAction.Format
            NfcOtherTool.SET_PASSWORD -> input = NfcInput.SET_PASSWORD
            NfcOtherTool.REMOVE_PASSWORD -> input = NfcInput.REMOVE_PASSWORD
            NfcOtherTool.COMMAND -> input = NfcInput.COMMAND
            NfcOtherTool.WRITE_DUMP -> dumpPicker.launch(arrayOf(DUMP_MIME, "*/*"))
        }
    }

    val onInput: (NfcInput, String) -> Unit = { kind, value ->
        input = null
        when (kind) {
            NfcInput.SET_PASSWORD -> pending = NfcTagAction.SetPassword(value)
            NfcInput.REMOVE_PASSWORD -> pending = NfcTagAction.RemovePassword(value)
            NfcInput.COMMAND -> pending = NfcTagAction.Command(value)
            NfcInput.CARD_NAME -> cardDraft?.let { draft ->
                val card = NfcToolsManager.newCard(value, draft.uid, draft.technologies, draft.message, draft.dump)
                changeCards { NfcToolsManager.saveCard(context, card) }
                cardDraft = null
                toast(R.string.nfc_tools_card_saved)
            }
        }
    }

    val startDraft: (SavedNfcCard) -> Unit = { draft ->
        cardDraft = draft
        input = NfcInput.CARD_NAME
    }

    val toggleNfc: (Boolean) -> Unit = { enabled ->
        nfcEnabled = enabled
        coroutineScope.launch {
            if (!withContext(Dispatchers.IO) { NfcToolsManager.setEnabled(enabled) }) {
                nfcEnabled = !enabled
                Toast.makeText(context, ShizukuHelper.failureMessage(context), Toast.LENGTH_SHORT).show()
            }
        }
    }

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            ScreenTopBar(
                title = stringResource(R.string.nfc_tools),
                onBack = onBack,
                scrollBehavior = scrollBehavior
            )
        }
    ) { paddingValues ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
            contentPadding = PaddingValues(16.dp)
        ) {
            if (!supported) {
                nfcItem("nfc_unsupported") { UnsupportedCard(stringResource(R.string.nfc_tools_unsupported)) }
                return@LazyColumn
            }

            if (!hasShizukuPermission) {
                nfcItem("nfc_setup") {
                    SetupNudgeCard(
                        message = stringResource(R.string.developer_needs_shizuku),
                        onOpenSetup = openSetup
                    )
                }
            }

            nfcItem("nfc_toggle") {
                AppCard(contentPadding = 0.dp) {
                    ToggleRow(
                        icon = Icons.Filled.Nfc,
                        title = stringResource(R.string.qs_toggle_nfc),
                        description = stringResource(R.string.qs_toggle_nfc_desc),
                        checked = nfcEnabled,
                        enabled = hasShizukuPermission,
                        onCheckedChange = toggleNfc
                    )
                }
            }

            if (!nfcEnabled) {
                nfcItem("nfc_off") { UnsupportedCard(stringResource(R.string.nfc_tools_off)) }
            }

            nfcItem("nfc_modes") {
                ConnectedChoiceGroup(
                    options = NfcToolMode.entries.map { it to stringResource(it.labelRes) },
                    selected = mode,
                    onSelect = { mode = it }
                )
            }

            pending?.let { action -> nfcItem("nfc_pending") { NfcPendingCard(action) { pending = null } } }

            when (mode) {
                NfcToolMode.READ -> nfcReadItems(lastTag) {
                    lastTag?.let { tag ->
                        val dump = lastDump?.takeIf { it.uid == tag.uid }?.dump?.bytes
                        startDraft(NfcToolsManager.newCard("", tag.uid, tag.technologies, tag.message, dump))
                    }
                }
                NfcToolMode.WRITE -> nfcItem("nfc_write") {
                    NfcWriteCard(
                        type = payloadType,
                        value = payloadValue,
                        onTypeChange = { payloadType = it },
                        onValueChange = { payloadValue = it },
                        canWrite = composed != null,
                        onWrite = { composed?.let { pending = NfcTagAction.Write(it) } },
                        onSave = { composed?.let { startDraft(NfcToolsManager.newCard("", "", emptyList(), it, null)) } }
                    )
                }
                NfcToolMode.OTHER -> nfcOtherItems(
                    dump = lastDump?.dump,
                    response = response,
                    onTool = onTool,
                    onExportDump = { lastDump?.let { dumpExporter.launch("nfc_${it.uid.replace(":", "")}.bin") } },
                    onSaveDump = {
                        lastDump?.let { result ->
                            val tag = lastTag?.takeIf { it.uid == result.uid }
                            startDraft(NfcToolsManager.newCard("", result.uid, tag?.technologies.orEmpty(), tag?.message, result.dump.bytes))
                        }
                    }
                )
                NfcToolMode.SAVED -> nfcSavedItems(
                    cards = cards,
                    onWrite = { card -> pending = card.writeAction() },
                    onDelete = { card -> deleting = card }
                )
            }
        }
    }

    input?.let { kind -> NfcInputDialog(kind, onDismiss = { input = null }, onConfirm = { onInput(kind, it) }) }
    confirm?.let { action ->
        NfcActionConfirmDialog(action, onDismiss = { confirm = null }, onConfirm = {
            confirm = null
            pending = action
        })
    }
    deleting?.let { card ->
        NfcDeleteCardDialog(card, onDismiss = { deleting = null }, onConfirm = {
            deleting = null
            changeCards { NfcToolsManager.deleteCard(context, card.id) }
        })
    }
}

private fun SavedNfcCard.writeAction(): NfcTagAction? =
    message?.let { NfcTagAction.Write(it) } ?: dump?.let { NfcTagAction.WriteDump(it) }

private fun readBytes(context: Context, uri: Uri): ByteArray? =
    runCatching { context.contentResolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()?.takeIf { it.isNotEmpty() }

private fun writeBytes(context: Context, uri: Uri, bytes: ByteArray): Boolean =
    runCatching { context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) } != null }.getOrDefault(false)

@Composable
private fun NfcStateListener(onChange: () -> Unit) {
    val context = LocalContext.current
    val currentOnChange by rememberUpdatedState(onChange)
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(receiverContext: Context, intent: Intent) = currentOnChange()
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(NfcAdapter.ACTION_ADAPTER_STATE_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        onDispose { context.unregisterReceiver(receiver) }
    }
}

@Composable
private fun NfcReaderMode(active: Boolean, onTag: (Tag) -> Unit) {
    val activity = LocalActivity.current
    val currentOnTag by rememberUpdatedState(onTag)
    DisposableEffect(activity, active) {
        val adapter = activity?.takeIf { active }?.let { NfcAdapter.getDefaultAdapter(it) }
        adapter?.enableReaderMode(activity, { tag -> currentOnTag(tag) }, NFC_READER_FLAGS, null)
        onDispose { adapter?.disableReaderMode(activity) }
    }
}
