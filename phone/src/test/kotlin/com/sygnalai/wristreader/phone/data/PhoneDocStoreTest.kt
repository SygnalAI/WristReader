package com.sygnalai.wristreader.phone.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.UUID

class PhoneDocStoreTest {
    @get:Rule val tmp = TemporaryFolder()
    private val file get() = File(tmp.root, "doc.json")

    @Test fun load_noFile_createsDocWithUuid() {
        val first = PhoneDocStore(file).load()
        UUID.fromString(first.id)
        assertEquals(first.id, PhoneDocStore(file).load().id)
    }

    @Test fun save_thenLoad_roundTrip() {
        val store = PhoneDocStore(file)
        val doc = store.load().copy(title = "Příliš žluťoučký", text = "ёжик\n\nkůň", sentRevision = 5, knownRevision = 6, sentContentHash = 1)
        store.save(doc)
        assertEquals(doc, PhoneDocStore(file).load())
    }

    @Test fun corruptFile_isKeptAsBackup_andNewDocCreated() {
        file.writeText("{broken")
        val doc = PhoneDocStore(file).load()
        UUID.fromString(doc.id)
        assertTrue(File(tmp.root, "doc.json.corrupt").readText() == "{broken")
    }

    @Test fun modifiedSinceSend_detectsTextAndTitleChange() {
        val base = PrototypeDoc(id = "x", title = "T", text = "a")
        val sent = base.copy(sentRevision = 1, sentContentHash = base.contentHash())
        assertFalse(sent.modifiedSinceSend)
        assertTrue(sent.copy(text = "b").modifiedSinceSend)
        assertTrue(sent.copy(title = "U").modifiedSinceSend)
        assertFalse(base.modifiedSinceSend)
    }
}

class SendBookkeepingTest {
    @Test fun withSendBookkeeping_keepsCurrentTextTakesBookkeeping() {
        val current = PrototypeDoc(id = "x", title = "T", text = "typed after send")
        val sent = PrototypeDoc(id = "x", title = "T", text = "old", sentRevision = 9, knownRevision = 9, sentContentHash = 42)
        val merged = current.withSendBookkeeping(sent)
        assertEquals("typed after send", merged.text)
        assertEquals(9L, merged.sentRevision)
        assertEquals(9L, merged.knownRevision)
        assertEquals(42, merged.sentContentHash)
        assertTrue(merged.modifiedSinceSend)
    }
}
