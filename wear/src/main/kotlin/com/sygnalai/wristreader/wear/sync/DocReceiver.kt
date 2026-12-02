package com.sygnalai.wristreader.wear.sync

import com.sygnalai.wristreader.shared.model.WristDocCodec
import com.sygnalai.wristreader.shared.model.WristDocFormatException
import com.sygnalai.wristreader.shared.sync.AckRecord
import com.sygnalai.wristreader.shared.sync.AckState
import com.sygnalai.wristreader.shared.sync.shouldAccept
import com.sygnalai.wristreader.wear.library.WatchLibrary
import kotlinx.coroutines.CancellationException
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

    suspend fun receive(payload: ByteArray): ReceiveResult = mutex.withLock { receiveLocked(payload) }

    /**
     * Applies a /doc DataItem whose revision is known from its DataMap: the asset is downloaded and decoded
     * only when the document would be accepted, so start-up reconciliation stays cheap.
     */
    suspend fun receiveItem(docId: String, revisionHint: Long?, loadPayload: suspend () -> ByteArray?): ReceiveResult =
        mutex.withLock {
            if (revisionHint != null && rejectAndReAck(docId, revisionHint)) {
                return@withLock ReceiveResult.Ignored(docId, revisionHint)
            }
            val payload = loadPayload() ?: return@withLock ReceiveResult.Rejected("No payload asset")
            receiveLocked(payload)
        }

    private suspend fun receiveLocked(payload: ByteArray): ReceiveResult {
        val doc = try {
            WristDocCodec.decode(payload)
        } catch (e: WristDocFormatException) {
            return ReceiveResult.Rejected(e.message ?: "Malformed payload")
        }
        if (rejectAndReAck(doc.id, doc.revision)) return ReceiveResult.Ignored(doc.id, doc.revision)
        library.save(doc)
        ackWriter.write(AckRecord(doc.id, doc.revision, AckState.RECEIVED))
        return ReceiveResult.Accepted(doc.id, doc.revision)
    }

    /**
     * Deletes the document from the watch only (spec §9, §10.2): the library keeps a tombstone and the phone
     * learns about it from the persistent /ack. Returns false if the document is not in the library.
     */
    suspend fun delete(id: String): Boolean = mutex.withLock {
        val revision = library.delete(id) ?: return@withLock false
        ackWriter.write(AckRecord(id, revision, AckState.DELETED_ON_WATCH))
        true
    }

    /**
     * Applies the acceptance rule (spec §9). A rejected repeat is re-acknowledged so the phone's status heals:
     * "received" for the version we hold, "deleted_on_watch" for a version the user deleted here.
     */
    private suspend fun rejectAndReAck(id: String, incoming: Long): Boolean {
        val stored = effectiveStoredRevision(id)
        val tombstone = library.tombstoneRevision(id)
        if (shouldAccept(incoming, stored, tombstone)) return false
        when {
            stored == incoming -> ackWriter.write(AckRecord(id, incoming, AckState.RECEIVED))
            stored == null && tombstone != null && tombstone >= incoming ->
                ackWriter.write(AckRecord(id, tombstone, AckState.DELETED_ON_WATCH))
        }
        return true
    }

    /** A document whose file is missing or empty counts as absent, so the next delivery repairs it. */
    private fun effectiveStoredRevision(id: String): Long? =
        library.storedRevision(id)?.takeIf { library.hasDocFile(id) }
}

/** Processes every item; a failure in one item (I/O, Data Layer) is reported as Rejected and never stops the rest. */
suspend fun <T> receiveAll(items: List<T>, receive: suspend (T) -> ReceiveResult): List<ReceiveResult> =
    items.map { item ->
        try {
            receive(item)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ReceiveResult.Rejected("${e.javaClass.simpleName}: ${e.message}")
        }
    }
