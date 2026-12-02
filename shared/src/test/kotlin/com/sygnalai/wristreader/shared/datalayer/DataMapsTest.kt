package com.sygnalai.wristreader.shared.datalayer

import com.google.android.gms.wearable.DataMap
import com.sygnalai.wristreader.shared.geometry.DeviceMetrics
import com.sygnalai.wristreader.shared.sync.AckRecord
import com.sygnalai.wristreader.shared.sync.AckState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DataMapsTest {
    @Test fun paths_roundTrip() {
        assertEquals("/doc/abc", Paths.doc("abc"))
        assertEquals("/ack/abc", Paths.ack("abc"))
        assertEquals("abc", Paths.idFrom(Paths.doc("abc"), Paths.DOC_PREFIX))
        assertNull(Paths.idFrom("/other/x", Paths.DOC_PREFIX))
        assertNull(Paths.idFrom("/doc/", Paths.DOC_PREFIX))
        assertNull(Paths.idFrom("/doc/a/b", Paths.DOC_PREFIX))
    }

    @Test fun ack_roundTrip() {
        val ack = AckRecord("a", 7, AckState.DELETED_ON_WATCH)
        val map = DataMap()
        ack.writeTo(map)
        assertEquals(ack, map.readAck("a"))
    }

    @Test fun ack_unknownState_isNull() {
        val map = DataMap()
        AckRecord("a", 7, AckState.RECEIVED).writeTo(map)
        map.putString(Keys.STATE, "zzz")
        assertNull(map.readAck("a"))
    }

    @Test fun ack_missingRevision_isNull() {
        val map = DataMap()
        map.putString(Keys.STATE, AckState.RECEIVED.wire)
        assertNull(map.readAck("a"))
    }

    @Test fun deviceMetrics_roundTrip() {
        val m = DeviceMetrics.forScreen(480, 480, 2f, true)
        val map = DataMap()
        m.writeTo(map)
        val back = map.readDeviceMetrics()
        assertEquals(m, back)
        assertEquals(m.metricsVersion, back!!.metricsVersion)
    }

    @Test fun deviceMetrics_missingField_isNull() = assertNull(DataMap().readDeviceMetrics())
}
