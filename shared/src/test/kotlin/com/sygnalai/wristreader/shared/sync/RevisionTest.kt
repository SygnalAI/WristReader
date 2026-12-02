package com.sygnalai.wristreader.shared.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RevisionTest {
    @Test fun nextRevision_noHistory_isNow() = assertEquals(1000L, nextRevision(1000, null))
    @Test fun nextRevision_clockWentBack_stillIncreases() = assertEquals(1001L, nextRevision(500, 1000))
    @Test fun nextRevision_sameMillisecond_increases() = assertEquals(1001L, nextRevision(1000, 1000))

    @Test fun shouldAccept_newerThanStored_true() = assertTrue(shouldAccept(5, 4, null))
    @Test fun shouldAccept_equalToStored_false() = assertFalse(shouldAccept(5, 5, null))
    @Test fun shouldAccept_firstEver_true() = assertTrue(shouldAccept(5, null, null))

    @Test fun shouldAccept_notAboveTombstone_false() {
        assertFalse(shouldAccept(5, null, 5))
        assertTrue(shouldAccept(6, null, 5))
    }

    @Test fun maxKnownRevision_takesMaxOfLocalAndAcks() {
        val acks = listOf(AckRecord("a", 12, AckState.RECEIVED), AckRecord("b", 99, AckState.RECEIVED))
        assertEquals(12L, maxKnownRevision(10, "a", acks))
        assertEquals(15L, maxKnownRevision(15, "a", acks))
    }

    @Test fun maxKnownRevision_afterReinstall_usesAcks() {
        assertEquals(12L, maxKnownRevision(null, "a", listOf(AckRecord("a", 12, AckState.DELETED_ON_WATCH))))
        assertEquals(null, maxKnownRevision(null, "a", emptyList()))
    }
}
