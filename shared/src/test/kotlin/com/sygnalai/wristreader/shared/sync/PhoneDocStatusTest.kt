package com.sygnalai.wristreader.shared.sync

import com.sygnalai.wristreader.shared.sync.PhoneDocStatus.DELETED_ON_WATCH
import com.sygnalai.wristreader.shared.sync.PhoneDocStatus.MODIFIED_SINCE_SEND
import com.sygnalai.wristreader.shared.sync.PhoneDocStatus.NOT_SENT
import com.sygnalai.wristreader.shared.sync.PhoneDocStatus.ON_WATCH
import com.sygnalai.wristreader.shared.sync.PhoneDocStatus.WAITING_FOR_WATCH
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PhoneDocStatusTest {
    private fun ack(rev: Long, state: AckState = AckState.RECEIVED) = AckRecord("d", rev, state)

    @Test fun status_neverSent_notSent() = assertEquals(NOT_SENT, phoneStatus(null, false, null))
    @Test fun status_modified_winsOverAck() = assertEquals(MODIFIED_SINCE_SEND, phoneStatus(5, true, ack(5)))
    @Test fun status_noAck_waiting() = assertEquals(WAITING_FOR_WATCH, phoneStatus(5, false, null))
    @Test fun status_olderAck_waiting() = assertEquals(WAITING_FOR_WATCH, phoneStatus(5, false, ack(4)))
    @Test fun status_matchingReceived_onWatch() = assertEquals(ON_WATCH, phoneStatus(5, false, ack(5)))
    @Test fun status_matchingDeleted_deletedOnWatch() =
        assertEquals(DELETED_ON_WATCH, phoneStatus(5, false, ack(5, AckState.DELETED_ON_WATCH)))
    @Test fun status_newerAckThanSent_modifiedSinceSend() = assertEquals(MODIFIED_SINCE_SEND, phoneStatus(5, false, ack(7)))

    @Test fun ackState_fromWire_roundTrip() {
        AckState.entries.forEach { assertEquals(it, AckState.fromWire(it.wire)) }
    }

    @Test fun ackState_fromWire_unknown_isNull() = assertNull(AckState.fromWire("zzz"))
}
