package com.arslan.customanimator.utils

import android.content.Context
import android.nfc.NdefRecord
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class NfcToolsManagerTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("nfc_tools", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun buildsAndDescribesRecords() {
        val text = NfcToolsManager.buildMessage(NfcPayloadType.TEXT, "hello")!!
        assertEquals(listOf(NfcRecordInfo(NfcRecordKind.TEXT, "hello")), NfcToolsManager.describe(text))
        val url = NfcToolsManager.buildMessage(NfcPayloadType.URL, "example.com")!!
        assertEquals(listOf(NfcRecordInfo(NfcRecordKind.URI, "https://example.com")), NfcToolsManager.describe(url))
        val phone = NfcToolsManager.buildMessage(NfcPayloadType.PHONE, "123")!!
        assertEquals("tel:123", NfcToolsManager.describe(phone).single().value)
        assertNull(NfcToolsManager.buildMessage(NfcPayloadType.EMAIL, "  "))
        assertEquals(NfcRecordKind.EMPTY, NfcToolsManager.describe(NfcToolsManager.emptyMessage()).single().kind)
    }

    @Test
    fun savedCardsRoundTripAndDelete() {
        val message = NfcToolsManager.buildMessage(NfcPayloadType.TEXT, "card")!!
        val card = NfcToolsManager.newCard("Door", "04:A1", listOf("NfcA", "Ndef"), message, byteArrayOf(1, 2, 3, 4))
        NfcToolsManager.saveCard(context, card)

        val loaded = NfcToolsManager.savedCards(context).single()
        assertEquals("Door", loaded.name)
        assertEquals("04:A1", loaded.uid)
        assertEquals(listOf("NfcA", "Ndef"), loaded.technologies)
        assertEquals(message, loaded.message)
        assertArrayEquals(byteArrayOf(1, 2, 3, 4), loaded.dump)

        NfcToolsManager.deleteCard(context, card.id)
        assertEquals(emptyList<SavedNfcCard>(), NfcToolsManager.savedCards(context))
    }

    @Test
    fun corruptCardStorageReadsAsEmpty() {
        context.getSharedPreferences("nfc_tools", Context.MODE_PRIVATE).edit().putString("saved_cards", "{oops").commit()
        assertEquals(emptyList<SavedNfcCard>(), NfcToolsManager.savedCards(context))
    }

    @Test
    fun parsesHexCommands() {
        assertArrayEquals(byteArrayOf(0x30, 0x04), NfcTagMemory.parseHex("30 04"))
        assertArrayEquals(byteArrayOf(0x1B, 0xFF.toByte()), NfcTagMemory.parseHex("1b:ff"))
        assertNull(NfcTagMemory.parseHex("123"))
        assertNull(NfcTagMemory.parseHex("zz"))
        assertNull(NfcTagMemory.parseHex(""))
    }
}
