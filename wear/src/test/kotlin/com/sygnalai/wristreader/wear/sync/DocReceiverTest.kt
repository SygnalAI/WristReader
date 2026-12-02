package com.sygnalai.wristreader.wear.sync

import com.sygnalai.wristreader.shared.model.Block
import com.sygnalai.wristreader.shared.model.Inline
import com.sygnalai.wristreader.shared.model.WristDoc
import com.sygnalai.wristreader.shared.model.WristDocCodec
import com.sygnalai.wristreader.shared.sync.AckRecord
import com.sygnalai.wristreader.shared.sync.AckState
import com.sygnalai.wristreader.wear.library.WatchLibrary
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.util.Collections
import java.util.zip.GZIPOutputStream

class DocReceiverTest {
    @get:Rule val tmp = TemporaryFolder()

    private val acks: MutableList<AckRecord> = Collections.synchronizedList(mutableListOf())
    private val library by lazy { WatchLibrary(tmp.root) }
    private val receiver by lazy { DocReceiver(library) { acks += it } }

    private fun doc(revision: Long, text: String = "Příliš žluťoučký kůň") = WristDoc(
        id = "d1", revision = revision, metricsVersion = 0, title = "T", sentAt = "2026-12-02T14:00:00Z",
        blocks = listOf(Block.Paragraph(listOf(Inline.Text(text)))),
    )

    private fun payload(revision: Long, text: String = "Příliš žluťoučký kůň") = WristDocCodec.encode(doc(revision, text))

    @Test fun receive_newDoc_savesAndAcksReceived() = runTest {
        val result = receiver.receive(payload(5))
        assertEquals(ReceiveResult.Accepted("d1", 5), result)
        assertEquals(doc(5), library.load("d1"))
        assertEquals(listOf(AckRecord("d1", 5, AckState.RECEIVED)), acks)
    }

    @Test fun receive_sameRevisionTwice_isIgnoredAndReAcked() = runTest {
        receiver.receive(payload(5))
        val second = receiver.receive(payload(5))
        assertEquals(ReceiveResult.Ignored("d1", 5), second)
        assertEquals(1, library.list().size)
        assertEquals(List(2) { AckRecord("d1", 5, AckState.RECEIVED) }, acks)
    }

    @Test fun receive_olderRevision_isIgnored_keepsNewer() = runTest {
        receiver.receive(payload(6, "new"))
        val result = receiver.receive(payload(5, "old"))
        assertEquals(ReceiveResult.Ignored("d1", 5), result)
        assertEquals(doc(6, "new"), library.load("d1"))
        assertEquals(listOf(AckRecord("d1", 6, AckState.RECEIVED)), acks)
    }

    @Test fun receive_corruptPayload_keepsPreviousVersion() = runTest {
        receiver.receive(payload(5))
        val result = receiver.receive(byteArrayOf(1, 2, 3))
        assertTrue(result is ReceiveResult.Rejected)
        assertEquals(5L, library.load("d1")!!.revision)
        assertEquals(1, acks.size)
    }

    @Test fun receive_newerFormatVersion_isRejected() = runTest {
        val json = WristDocCodec.encodeJson(doc(5)).replace("\"formatVersion\":1", "\"formatVersion\":2")
        val out = ByteArrayOutputStream()
        GZIPOutputStream(out).use { it.write(json.toByteArray()) }
        assertTrue(receiver.receive(out.toByteArray()) is ReceiveResult.Rejected)
        assertTrue(library.list().isEmpty())
        assertTrue(acks.isEmpty())
    }

    @Test fun receive_concurrentCalls_singleEntry() = runTest {
        val bytes = payload(5)
        val results = (1..10).map { async { receiver.receive(bytes) } }.awaitAll()
        assertEquals(1, library.list().size)
        assertEquals(1, results.count { it is ReceiveResult.Accepted })
        assertEquals(List(10) { AckRecord("d1", 5, AckState.RECEIVED) }, acks.toList())
    }
}

class DocReceiverItemTest {
    @get:Rule val tmp = TemporaryFolder()

    private val acks: MutableList<AckRecord> = Collections.synchronizedList(mutableListOf())
    private val library by lazy { WatchLibrary(tmp.root) }
    private val receiver by lazy { DocReceiver(library) { acks += it } }

    private fun payload(revision: Long) = WristDocCodec.encode(
        WristDoc(
            id = "d1", revision = revision, metricsVersion = 0, title = "T", sentAt = "2026-12-02T14:00:00Z",
            blocks = listOf(Block.Paragraph(listOf(Inline.Text("x")))),
        ),
    )

    @Test fun receiveItem_knownRevision_skipsPayloadDownloadAndReAcks() = runTest {
        receiver.receive(payload(5))
        var loads = 0
        val result = receiver.receiveItem("d1", revisionHint = 5) { loads++; payload(5) }
        assertEquals(ReceiveResult.Ignored("d1", 5), result)
        assertEquals(0, loads)
        assertEquals(2, acks.size)
    }

    @Test fun receiveItem_newerRevision_loadsPayload() = runTest {
        receiver.receive(payload(5))
        val result = receiver.receiveItem("d1", revisionHint = 6) { payload(6) }
        assertEquals(ReceiveResult.Accepted("d1", 6), result)
    }

    @Test fun receiveItem_missingDocFile_redownloads() = runTest {
        receiver.receive(payload(5))
        java.io.File(tmp.root, "docs/d1.json").writeText("")
        val result = receiver.receiveItem("d1", revisionHint = 5) { payload(5) }
        assertEquals(ReceiveResult.Accepted("d1", 5), result)
        assertEquals(5L, library.load("d1")!!.revision)
    }

    @Test fun receiveAll_failingItem_doesNotStopOthers() = runTest {
        val results = receiveAll(listOf(1, 2, 3)) { n ->
            if (n == 2) throw java.io.IOException("asset unavailable")
            receiver.receive(payload(n.toLong()))
        }
        assertEquals(3, results.size)
        assertTrue(results[1] is ReceiveResult.Rejected)
        assertEquals(ReceiveResult.Accepted("d1", 3), results[2])
    }
}

class DocReceiverDeleteTest {
    @get:Rule val tmp = TemporaryFolder()

    private val acks: MutableList<AckRecord> = Collections.synchronizedList(mutableListOf())
    private val library by lazy { WatchLibrary(tmp.root) }
    private val receiver by lazy { DocReceiver(library) { acks += it } }

    private fun payload(revision: Long) = WristDocCodec.encode(
        WristDoc(
            id = "d1", revision = revision, metricsVersion = 0, title = "T", sentAt = "2026-12-02T14:00:00Z",
            blocks = listOf(Block.Paragraph(listOf(Inline.Text("x")))),
        ),
    )

    @Test fun delete_existing_removesAndAcksDeleted() = runTest {
        receiver.receive(payload(5))
        assertTrue(receiver.delete("d1"))
        assertEquals(emptyList<Any>(), library.list())
        assertEquals(AckRecord("d1", 5, AckState.DELETED_ON_WATCH), acks.last())
    }

    @Test fun delete_unknownId_returnsFalse_noAck() = runTest {
        assertEquals(false, receiver.delete("nope"))
        assertEquals(emptyList<AckRecord>(), acks)
    }

    @Test fun receive_afterDelete_sameRevision_ignoredAndAcksDeleted() = runTest {
        receiver.receive(payload(5))
        receiver.delete("d1")
        acks.clear()
        assertEquals(ReceiveResult.Ignored("d1", 5), receiver.receive(payload(5)))
        assertEquals(emptyList<Any>(), library.list())
        assertEquals(listOf(AckRecord("d1", 5, AckState.DELETED_ON_WATCH)), acks)
    }

    @Test fun receive_afterDelete_newerRevision_acceptedAndTombstoneCleared() = runTest {
        receiver.receive(payload(5))
        receiver.delete("d1")
        assertEquals(ReceiveResult.Accepted("d1", 6), receiver.receive(payload(6)))
        assertEquals(null, library.tombstoneRevision("d1"))
        assertEquals(AckRecord("d1", 6, AckState.RECEIVED), acks.last())
    }

    @Test fun receiveItem_afterDelete_sameRevision_skipsDownload() = runTest {
        receiver.receive(payload(5))
        receiver.delete("d1")
        acks.clear()
        var loads = 0
        val result = receiver.receiveItem("d1", revisionHint = 5) { loads++; payload(5) }
        assertEquals(ReceiveResult.Ignored("d1", 5), result)
        assertEquals(0, loads)
        assertEquals(listOf(AckRecord("d1", 5, AckState.DELETED_ON_WATCH)), acks)
    }
}
