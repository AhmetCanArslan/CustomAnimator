package com.arslan.customanimator.utils

import android.nfc.Tag
import android.nfc.tech.IsoDep
import android.nfc.tech.MifareClassic
import android.nfc.tech.MifareUltralight
import android.nfc.tech.NdefFormatable
import android.nfc.tech.NfcA
import android.nfc.tech.NfcB
import android.nfc.tech.NfcF
import android.nfc.tech.NfcV
import android.nfc.tech.TagTechnology
import java.io.ByteArrayOutputStream
import java.security.MessageDigest

class NfcMemoryDump(val chip: String, val bytes: ByteArray, val blockSize: Int, val unreadableBlocks: Set<Int>)

private class UltralightLayout(val chip: String, val totalPages: Int, val userPages: IntRange, val configPage: Int?)

private class RawTransceiver(val technology: TagTechnology, val send: (ByteArray) -> ByteArray)

object NfcTagMemory {

    private const val PAGE_SIZE = 4
    private const val PAGES_PER_READ = 4
    private const val CLASSIC_BLOCK_SIZE = 16
    private const val GET_VERSION = 0x60.toByte()
    private const val PWD_AUTH = 0x1B.toByte()
    private const val VERSION_STORAGE_INDEX = 6
    private const val AUTH0_INDEX = 3
    private const val AUTH0_FIRST_USER_PAGE = 0x04.toByte()
    private const val AUTH0_DISABLED = 0xFF.toByte()
    private val EMPTY_NDEF_TLV = byteArrayOf(0x03, 0x00, 0xFE.toByte(), 0x00)
    private val CLASSIC_KEYS = listOf(
        MifareClassic.KEY_DEFAULT,
        MifareClassic.KEY_MIFARE_APPLICATION_DIRECTORY,
        MifareClassic.KEY_NFC_FORUM
    )

    fun readMemory(tag: Tag): NfcMemoryDump? {
        MifareUltralight.get(tag)?.let { ultralight -> return runCatching { readUltralight(ultralight) }.getOrNull() }
        MifareClassic.get(tag)?.let { classic -> return runCatching { readClassic(classic) }.getOrNull() }
        return null
    }

    fun writeDump(tag: Tag, dump: ByteArray): NfcResult {
        val ultralight = MifareUltralight.get(tag) ?: return NfcResult.UNSUPPORTED
        return runCatching {
            ultralight.use {
                it.connect()
                val pages = layout(it).userPages.filter { page -> (page + 1) * PAGE_SIZE <= dump.size }
                pages.forEach { page -> it.writePage(page, dump.copyOfRange(page * PAGE_SIZE, (page + 1) * PAGE_SIZE)) }
                if (pages.isEmpty()) NfcResult.INVALID_INPUT else NfcResult.SUCCESS
            }
        }.getOrDefault(NfcResult.FAILED)
    }

    fun format(tag: Tag): NfcResult {
        MifareUltralight.get(tag)?.let { return formatUltralight(it) }
        NdefFormatable.get(tag)?.let { return NfcToolsManager.writeTag(tag, NfcToolsManager.emptyMessage()) }
        return NfcResult.UNSUPPORTED
    }

    fun setPassword(tag: Tag, password: String): NfcResult = withConfig(tag) { ultralight, configPage ->
        ultralight.writePage(configPage + 2, passwordBytes(password))
        ultralight.writePage(configPage + 3, ByteArray(PAGE_SIZE))
        writeAuth0(ultralight, configPage, AUTH0_FIRST_USER_PAGE)
    }

    fun removePassword(tag: Tag, password: String): NfcResult = withConfig(tag) { ultralight, configPage ->
        val authenticated = runCatching { ultralight.transceive(byteArrayOf(PWD_AUTH) + passwordBytes(password)) }.isSuccess
        if (authenticated) writeAuth0(ultralight, configPage, AUTH0_DISABLED) else NfcResult.AUTH_FAILED
    }

    fun transceive(tag: Tag, hex: String): Pair<NfcResult, String?> {
        val command = parseHex(hex) ?: return NfcResult.INVALID_INPUT to null
        val transceiver = rawTransceiver(tag) ?: return NfcResult.UNSUPPORTED to null
        return runCatching {
            transceiver.technology.use {
                it.connect()
                NfcResult.SUCCESS to transceiver.send(command).toHex(" ")
            }
        }.getOrElse { NfcResult.FAILED to it.message }
    }

    fun parseHex(hex: String): ByteArray? {
        val clean = hex.filterNot { it.isWhitespace() || it == ':' }
        if (clean.isEmpty() || clean.length % 2 != 0) return null
        return runCatching { clean.chunked(2).map { it.toInt(16).toByte() }.toByteArray() }.getOrNull()
    }

    private fun readUltralight(ultralight: MifareUltralight): NfcMemoryDump = ultralight.use {
        it.connect()
        val layout = layout(it)
        val out = ByteArrayOutputStream()
        var page = 0
        while (page < layout.totalPages) {
            val chunk = runCatching { it.readPages(page) }.getOrNull() ?: break
            out.write(chunk, 0, minOf(PAGES_PER_READ, layout.totalPages - page) * PAGE_SIZE)
            page += PAGES_PER_READ
        }
        NfcMemoryDump(layout.chip, out.toByteArray(), PAGE_SIZE, emptySet())
    }

    private fun readClassic(classic: MifareClassic): NfcMemoryDump = classic.use {
        it.connect()
        val out = ByteArrayOutputStream()
        val unreadable = mutableSetOf<Int>()
        for (sector in 0 until it.sectorCount) {
            val authenticated = authenticateSector(it, sector)
            val first = it.sectorToBlock(sector)
            for (block in first until first + it.getBlockCountInSector(sector)) {
                val data = if (authenticated) runCatching { it.readBlock(block) }.getOrNull() else null
                if (data == null) unreadable += block
                out.write(data ?: ByteArray(CLASSIC_BLOCK_SIZE))
            }
        }
        NfcMemoryDump("MIFARE Classic ${it.size / 1024}K", out.toByteArray(), CLASSIC_BLOCK_SIZE, unreadable)
    }

    private fun authenticateSector(classic: MifareClassic, sector: Int): Boolean =
        CLASSIC_KEYS.any { classic.authenticateSectorWithKeyA(sector, it) } ||
            CLASSIC_KEYS.any { classic.authenticateSectorWithKeyB(sector, it) }

    private fun formatUltralight(ultralight: MifareUltralight): NfcResult = runCatching {
        ultralight.use {
            it.connect()
            val pages = layout(it).userPages
            pages.forEach { page -> it.writePage(page, ByteArray(PAGE_SIZE)) }
            it.writePage(pages.first, EMPTY_NDEF_TLV)
            NfcResult.SUCCESS
        }
    }.getOrDefault(NfcResult.FAILED)

    private fun withConfig(tag: Tag, block: (MifareUltralight, Int) -> NfcResult): NfcResult {
        val ultralight = MifareUltralight.get(tag) ?: return NfcResult.UNSUPPORTED
        return runCatching {
            ultralight.use {
                it.connect()
                val configPage = layout(it).configPage
                if (configPage == null) NfcResult.UNSUPPORTED else block(it, configPage)
            }
        }.getOrDefault(NfcResult.FAILED)
    }

    private fun writeAuth0(ultralight: MifareUltralight, configPage: Int, value: Byte): NfcResult {
        val config = ultralight.readPages(configPage).copyOfRange(0, PAGE_SIZE)
        config[AUTH0_INDEX] = value
        ultralight.writePage(configPage, config)
        return NfcResult.SUCCESS
    }

    private fun layout(ultralight: MifareUltralight): UltralightLayout {
        val version = runCatching { ultralight.transceive(byteArrayOf(GET_VERSION)) }.getOrNull()
        if (version == null) {
            ultralight.close()
            ultralight.connect()
        }
        return layoutFor(version?.getOrNull(VERSION_STORAGE_INDEX)?.toInt(), ultralight.type)
    }

    private fun layoutFor(storage: Int?, type: Int): UltralightLayout = when (storage) {
        0x0B -> UltralightLayout("MIFARE Ultralight EV1", 20, 4..15, 0x10)
        0x0E -> UltralightLayout("MIFARE Ultralight EV1", 41, 4..35, 0x25)
        0x0F -> UltralightLayout("NTAG213", 45, 4..39, 0x29)
        0x11 -> UltralightLayout("NTAG215", 135, 4..129, 0x83)
        0x13 -> UltralightLayout("NTAG216", 231, 4..225, 0xE3)
        else -> if (type == MifareUltralight.TYPE_ULTRALIGHT_C) {
            UltralightLayout("MIFARE Ultralight C", 48, 4..39, null)
        } else {
            UltralightLayout("MIFARE Ultralight", 16, 4..15, null)
        }
    }

    private fun passwordBytes(password: String): ByteArray =
        parseHex(password)?.takeIf { it.size == PAGE_SIZE }
            ?: MessageDigest.getInstance("SHA-256").digest(password.toByteArray()).copyOf(PAGE_SIZE)

    private fun rawTransceiver(tag: Tag): RawTransceiver? =
        IsoDep.get(tag)?.let { RawTransceiver(it, it::transceive) }
            ?: NfcA.get(tag)?.let { RawTransceiver(it, it::transceive) }
            ?: NfcB.get(tag)?.let { RawTransceiver(it, it::transceive) }
            ?: NfcF.get(tag)?.let { RawTransceiver(it, it::transceive) }
            ?: NfcV.get(tag)?.let { RawTransceiver(it, it::transceive) }
}
