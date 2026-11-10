package com.arslan.customanimator.utils

import android.nfc.NdefMessage
import android.nfc.Tag

sealed interface NfcTagAction {
    data class Write(val message: NdefMessage, val repeat: Boolean = false) : NfcTagAction
    data class Copy(val repeat: Boolean) : NfcTagAction
    class WriteDump(val bytes: ByteArray) : NfcTagAction
    data class SetPassword(val password: String) : NfcTagAction
    data class RemovePassword(val password: String) : NfcTagAction
    data class Command(val hex: String) : NfcTagAction
    data object Erase : NfcTagAction
    data object Lock : NfcTagAction
    data object Format : NfcTagAction
    data object ReadMemory : NfcTagAction
}

data class NfcActionOutcome(
    val result: NfcResult,
    val next: NfcTagAction? = null,
    val dump: NfcMemoryDump? = null,
    val response: String? = null
)

object NfcTagActions {

    fun perform(tag: Tag, action: NfcTagAction): NfcActionOutcome = when (action) {
        is NfcTagAction.Write -> write(tag, action)
        is NfcTagAction.Copy -> copy(tag, action)
        is NfcTagAction.WriteDump -> NfcActionOutcome(NfcTagMemory.writeDump(tag, action.bytes))
        is NfcTagAction.SetPassword -> NfcActionOutcome(NfcTagMemory.setPassword(tag, action.password))
        is NfcTagAction.RemovePassword -> NfcActionOutcome(NfcTagMemory.removePassword(tag, action.password))
        is NfcTagAction.Command -> command(tag, action)
        NfcTagAction.Erase -> NfcActionOutcome(NfcToolsManager.writeTag(tag, NfcToolsManager.emptyMessage()))
        NfcTagAction.Lock -> NfcActionOutcome(NfcToolsManager.lockTag(tag))
        NfcTagAction.Format -> NfcActionOutcome(NfcTagMemory.format(tag))
        NfcTagAction.ReadMemory -> readMemory(tag)
    }

    private fun write(tag: Tag, action: NfcTagAction.Write): NfcActionOutcome {
        val result = NfcToolsManager.writeTag(tag, action.message)
        val next = action.takeIf { it.repeat || result != NfcResult.SUCCESS }
        return NfcActionOutcome(result, next)
    }

    private fun copy(tag: Tag, action: NfcTagAction.Copy): NfcActionOutcome {
        val message = NfcToolsManager.readTag(tag).message ?: return NfcActionOutcome(NfcResult.NOT_NDEF, action)
        return NfcActionOutcome(NfcResult.COPIED, NfcTagAction.Write(message, action.repeat))
    }

    private fun command(tag: Tag, action: NfcTagAction.Command): NfcActionOutcome {
        val (result, response) = NfcTagMemory.transceive(tag, action.hex)
        return NfcActionOutcome(result, response = response)
    }

    private fun readMemory(tag: Tag): NfcActionOutcome {
        val dump = NfcTagMemory.readMemory(tag) ?: return NfcActionOutcome(NfcResult.UNSUPPORTED)
        return NfcActionOutcome(NfcResult.SUCCESS, dump = dump)
    }
}
