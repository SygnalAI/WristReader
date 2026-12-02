package com.sygnalai.wristreader.wear.sync

import com.sygnalai.wristreader.shared.model.WristDocCodec
import com.sygnalai.wristreader.shared.model.WristDocFormatException
import com.sygnalai.wristreader.shared.sync.AckRecord
import com.sygnalai.wristreader.shared.sync.AckState
import com.sygnalai.wristreader.shared.sync.shouldAccept
import com.sygnalai.wristreader.wear.library.WatchLibrary
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

fun interface AckWriter {
    suspend fun write(ack: AckRecord)
}

sealed interface ReceiveResult {
    data class Accepted(val id: String, val revision: Long) : ReceiveResult
    data class Ignored(val id: String, val revision: Long) : ReceiveResult
    data class Rejected(val reason: String) : ReceiveResult
}

/**
 * Applies an incoming /doc payload to the library (spec §9). Calls are serialized: the listener service
 * and the start-up reconciliation may deliver the same item at the same time.
 */
class DocReceiver(private val library: WatchLibrary, private val ackWriter: AckWriter) {
    private val mutex = Mutex()

    suspend fun receive(payload: ByteArray): ReceiveResult = mutex.withLock {
        val doc = try {
            WristDocCodec.decode(payload)
        } catch (e: WristDocFormatException) {
            return@withLock ReceiveResult.Rejected(e.message ?: "Malformed payload")
        }
        val stored = library.storedRevision(doc.id)
        // Stage 1 has no deletion on the watch, so there are no tombstones yet.
        if (!shouldAccept(doc.revision, stored, tombstone = null)) {
            if (stored == doc.revision) ackWriter.write(AckRecord(doc.id, doc.revision, AckState.RECEIVED))
            return@withLock ReceiveResult.Ignored(doc.id, doc.revision)
        }
        library.save(doc)
        ackWriter.write(AckRecord(doc.id, doc.revision, AckState.RECEIVED))
        ReceiveResult.Accepted(doc.id, doc.revision)
    }
}
