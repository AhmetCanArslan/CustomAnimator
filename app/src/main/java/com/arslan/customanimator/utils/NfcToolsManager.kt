package com.arslan.customanimator.utils

import android.content.Context
import android.nfc.NdefMessage
import android.nfc.NdefRecord
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.nfc.tech.Ndef
import android.nfc.tech.NdefFormatable
import android.util.Base64
import androidx.core.content.edit
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class NfcRecordKind { TEXT, URI, MIME, APP, EMPTY, OTHER }

enum class NfcPayloadType { TEXT, URL, PHONE, EMAIL }

enum class NfcResult { SUCCESS, COPIED, NOT_NDEF, READ_ONLY, TOO_LARGE, UNSUPPORTED, AUTH_FAILED, INVALID_INPUT, FAILED }

data class NfcRecordInfo(val kind: NfcRecordKind, val value: String)

data class NfcTagInfo(
    val uid: String,
    val technologies: List<String>,
    val ndefType: String?,
    val maxSize: Int?,
    val writable: Boolean?,
    val records: List<NfcRecordInfo>,
    val message: NdefMessage?
)

class SavedNfcCard(
    val id: String,
    val name: String,
    val uid: String,
    val technologies: List<String>,
    val message: NdefMessage?,
    val dump: ByteArray?
)

fun ByteArray.toHex(separator: String = ":"): String = joinToString(separator) { "%02X".format(it) }

object NfcToolsManager {

    private const val PREFS_NAME = "nfc_tools"
    private const val KEY_CARDS = "saved_cards"
    private const val ANDROID_APP_TYPE = "android.com:pkg"
    private const val TEXT_LANGUAGE_MASK = 0x3F
    private const val TEXT_UTF16_FLAG = 0x80

    fun isSupported(context: Context): Boolean = NfcAdapter.getDefaultAdapter(context) != null

    fun isEnabled(context: Context): Boolean = NfcAdapter.getDefaultAdapter(context)?.isEnabled == true

    fun setEnabled(enabled: Boolean): Boolean =
        ShizukuHelper.executeShellCommand(arrayOf("svc", "nfc", if (enabled) "enable" else "disable"))

    fun readTag(tag: Tag): NfcTagInfo {
        val ndef = Ndef.get(tag)
        val message = ndef?.cachedNdefMessage
        return NfcTagInfo(
            uid = tag.id.toHex(),
            technologies = tag.techList.map { it.substringAfterLast('.') },
            ndefType = ndef?.type?.substringAfterLast('.'),
            maxSize = ndef?.maxSize,
            writable = ndef?.isWritable,
            records = message?.let(::describe).orEmpty(),
            message = message
        )
    }

    fun describe(message: NdefMessage): List<NfcRecordInfo> = message.records.map(::describeRecord)

    fun writeTag(tag: Tag, message: NdefMessage): NfcResult {
        Ndef.get(tag)?.let { return writeNdef(it, message) }
        NdefFormatable.get(tag)?.let { return formatNdef(it, message) }
        return NfcResult.NOT_NDEF
    }

    fun lockTag(tag: Tag): NfcResult {
        val ndef = Ndef.get(tag) ?: return NfcResult.NOT_NDEF
        return runCatching {
            ndef.use {
                it.connect()
                if (it.canMakeReadOnly() && it.makeReadOnly()) NfcResult.SUCCESS else NfcResult.UNSUPPORTED
            }
        }.getOrDefault(NfcResult.FAILED)
    }

    fun emptyMessage(): NdefMessage = NdefMessage(NdefRecord(NdefRecord.TNF_EMPTY, null, null, null))

    fun buildMessage(type: NfcPayloadType, value: String): NdefMessage? {
        val input = value.trim()
        if (input.isEmpty()) return null
        val record = when (type) {
            NfcPayloadType.TEXT -> NdefRecord.createTextRecord(null, input)
            NfcPayloadType.URL -> NdefRecord.createUri(if (input.contains("://")) input else "https://$input")
            NfcPayloadType.PHONE -> NdefRecord.createUri("tel:$input")
            NfcPayloadType.EMAIL -> NdefRecord.createUri("mailto:$input")
        }
        return NdefMessage(record)
    }

    fun newCard(name: String, uid: String, technologies: List<String>, message: NdefMessage?, dump: ByteArray?): SavedNfcCard =
        SavedNfcCard(UUID.randomUUID().toString(), name, uid, technologies, message, dump)

    fun savedCards(context: Context): List<SavedNfcCard> {
        val array = prefs(context).getJsonArray(KEY_CARDS)
        return (0 until array.length()).mapNotNull { index -> array.optJSONObject(index)?.let(::cardFromJson) }
    }

    fun saveCard(context: Context, card: SavedNfcCard) {
        writeCards(context, savedCards(context) + card)
    }

    fun deleteCard(context: Context, id: String) {
        writeCards(context, savedCards(context).filterNot { it.id == id })
    }

    private fun writeNdef(ndef: Ndef, message: NdefMessage): NfcResult = runCatching {
        ndef.use {
            it.connect()
            when {
                !it.isWritable -> NfcResult.READ_ONLY
                message.byteArrayLength > it.maxSize -> NfcResult.TOO_LARGE
                else -> {
                    it.writeNdefMessage(message)
                    NfcResult.SUCCESS
                }
            }
        }
    }.getOrDefault(NfcResult.FAILED)

    private fun formatNdef(formatable: NdefFormatable, message: NdefMessage): NfcResult = runCatching {
        formatable.use {
            it.connect()
            it.format(message)
            NfcResult.SUCCESS
        }
    }.getOrDefault(NfcResult.FAILED)

    private fun describeRecord(record: NdefRecord): NfcRecordInfo = when (record.tnf) {
        NdefRecord.TNF_EMPTY -> NfcRecordInfo(NfcRecordKind.EMPTY, "")
        NdefRecord.TNF_WELL_KNOWN -> describeWellKnown(record)
        NdefRecord.TNF_ABSOLUTE_URI -> NfcRecordInfo(NfcRecordKind.URI, record.toUri()?.toString().orEmpty())
        NdefRecord.TNF_MIME_MEDIA -> NfcRecordInfo(NfcRecordKind.MIME, "${record.toMimeType()} · ${record.payload.size} B")
        NdefRecord.TNF_EXTERNAL_TYPE -> describeExternal(record)
        else -> NfcRecordInfo(NfcRecordKind.OTHER, record.payload.toHex())
    }

    private fun describeWellKnown(record: NdefRecord): NfcRecordInfo = when {
        record.type.contentEquals(NdefRecord.RTD_TEXT) -> NfcRecordInfo(NfcRecordKind.TEXT, decodeText(record.payload))
        record.toUri() != null -> NfcRecordInfo(NfcRecordKind.URI, record.toUri().toString())
        else -> NfcRecordInfo(NfcRecordKind.OTHER, record.payload.toHex())
    }

    private fun describeExternal(record: NdefRecord): NfcRecordInfo {
        val type = String(record.type, Charsets.US_ASCII)
        return if (type == ANDROID_APP_TYPE) {
            NfcRecordInfo(NfcRecordKind.APP, String(record.payload, Charsets.US_ASCII))
        } else {
            NfcRecordInfo(NfcRecordKind.OTHER, "$type · ${record.payload.toHex()}")
        }
    }

    private fun decodeText(payload: ByteArray): String {
        if (payload.isEmpty()) return ""
        val status = payload[0].toInt()
        val charset = if (status and TEXT_UTF16_FLAG != 0) Charsets.UTF_16 else Charsets.UTF_8
        val start = 1 + (status and TEXT_LANGUAGE_MASK)
        return if (start <= payload.size) String(payload, start, payload.size - start, charset) else ""
    }

    private fun writeCards(context: Context, cards: List<SavedNfcCard>) {
        val array = JSONArray()
        cards.forEach { array.put(cardToJson(it)) }
        prefs(context).edit { putString(KEY_CARDS, array.toString()) }
    }

    private fun cardToJson(card: SavedNfcCard): JSONObject = JSONObject()
        .put("id", card.id)
        .put("name", card.name)
        .put("uid", card.uid)
        .put("technologies", JSONArray(card.technologies))
        .put("message", card.message?.let { encode(it.toByteArray()) })
        .put("dump", card.dump?.let(::encode))

    private fun cardFromJson(json: JSONObject): SavedNfcCard? {
        val id = json.optString("id").takeIf { it.isNotEmpty() } ?: return null
        val technologies = json.optJSONArray("technologies")
        return SavedNfcCard(
            id = id,
            name = json.optString("name"),
            uid = json.optString("uid"),
            technologies = technologies?.let { array -> (0 until array.length()).map(array::optString) }.orEmpty(),
            message = json.optString("message").takeIf { it.isNotEmpty() }?.let(::decodeMessage),
            dump = json.optString("dump").takeIf { it.isNotEmpty() }?.let(::decode)
        )
    }

    private fun decodeMessage(encoded: String): NdefMessage? =
        decode(encoded)?.let { runCatching { NdefMessage(it) }.getOrNull() }

    private fun decode(encoded: String): ByteArray? = runCatching { Base64.decode(encoded, Base64.NO_WRAP) }.getOrNull()

    private fun encode(bytes: ByteArray): String = Base64.encodeToString(bytes, Base64.NO_WRAP)

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
