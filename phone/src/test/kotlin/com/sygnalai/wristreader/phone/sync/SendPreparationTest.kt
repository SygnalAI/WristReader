package com.sygnalai.wristreader.phone.sync

import com.sygnalai.wristreader.phone.data.PrototypeDoc
import com.sygnalai.wristreader.shared.model.WristDocCodec
import com.sygnalai.wristreader.shared.sync.AckRecord
import com.sygnalai.wristreader.shared.sync.AckState
import com.sygnalai.wristreader.shared.sync.PhoneDocStatus
import com.sygnalai.wristreader.shared.sync.phoneStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class SendPreparationTest {
    private val at = Instant.parse("2026-12-02T14:00:00Z")
    private val doc = PrototypeDoc(id = "d", title = "Název", text = "Ahoj\n\nПривет")

    @Test fun canSend_blankText_isFalse() = assertFalse(canSend(doc.copy(text = "   \n"), acksLoaded = true))
    @Test fun canSend_beforeAcksLoaded_isFalse() = assertFalse(canSend(doc, acksLoaded = false))
    @Test fun canSend_normal_isTrue() = assertTrue(canSend(doc, acksLoaded = true))

    @Test fun prepareSend_firstSend_revisionIsNow() {
        val p = prepareSend(doc, emptyList(), nowMillis = 1_000, metricsVersion = 0, sentAt = at)
        assertEquals(1_000L, p.wristDoc.revision)
        assertEquals(1_000L, p.updatedDoc.sentRevision)
        assertEquals(1_000L, p.updatedDoc.knownRevision)
    }

    @Test fun prepareSend_afterReinstall_exceedsWatchAck() {
        val acks = listOf(AckRecord("d", 5_000, AckState.DELETED_ON_WATCH))
        assertEquals(5_001L, prepareSend(doc, acks, 1_000, 0, at).wristDoc.revision)
    }

    @Test fun prepareSend_clockBehindLastSend_increases() {
        val sent = doc.copy(sentRevision = 9_000)
        assertEquals(9_001L, prepareSend(sent, emptyList(), 1_000, 0, at).wristDoc.revision)
    }

    @Test fun prepareSend_payloadDecodesToSameDoc() {
        val p = prepareSend(doc, emptyList(), 1_000, metricsVersion = 77, sentAt = at)
        assertEquals(p.wristDoc, WristDocCodec.decode(p.payload))
        assertEquals(77, p.wristDoc.metricsVersion)
        assertEquals("Název", p.wristDoc.title)
        assertEquals(2, p.wristDoc.blocks.size)
    }

    @Test fun prepareSend_clearsModifiedFlag() {
        val edited = doc.copy(sentRevision = 1, sentContentHash = 123)
        assertTrue(edited.modifiedSinceSend)
        assertFalse(prepareSend(edited, emptyList(), 1_000, 0, at).updatedDoc.modifiedSinceSend)
    }

    @Test fun status_ackReadAtStartup_showsOnWatch() {
        val p = prepareSend(doc, emptyList(), 1_000, 0, at)
        val ack = AckRecord("d", p.updatedDoc.sentRevision!!, AckState.RECEIVED)
        assertEquals(PhoneDocStatus.ON_WATCH, phoneStatus(p.updatedDoc.sentRevision, p.updatedDoc.modifiedSinceSend, ack))
    }
}
