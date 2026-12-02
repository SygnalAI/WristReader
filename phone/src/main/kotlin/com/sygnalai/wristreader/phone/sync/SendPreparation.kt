package com.sygnalai.wristreader.phone.sync

import com.sygnalai.wristreader.phone.data.PrototypeDoc
import com.sygnalai.wristreader.shared.compile.compilePlainText
import com.sygnalai.wristreader.shared.model.WristDoc
import com.sygnalai.wristreader.shared.model.WristDocCodec
import com.sygnalai.wristreader.shared.sync.AckRecord
import com.sygnalai.wristreader.shared.sync.maxKnownRevision
import com.sygnalai.wristreader.shared.sync.nextRevision
import java.time.Instant

/** Sending is allowed only after the watch acks were read (spec §9) and when there is text. */
fun canSend(doc: PrototypeDoc, acksLoaded: Boolean): Boolean = acksLoaded && doc.text.isNotBlank()

class PreparedSend(val updatedDoc: PrototypeDoc, val wristDoc: WristDoc, val payload: ByteArray)

fun prepareSend(
    doc: PrototypeDoc,
    acks: List<AckRecord>,
    nowMillis: Long,
    metricsVersion: Int,
    sentAt: Instant,
): PreparedSend {
    val local = listOfNotNull(doc.sentRevision, doc.knownRevision).maxOrNull()
    val revision = nextRevision(nowMillis, maxKnownRevision(local, doc.id, acks))
    val wristDoc = compilePlainText(doc.id, doc.title, doc.text, revision, metricsVersion, sentAt)
    val updated = doc.copy(sentRevision = revision, knownRevision = revision, sentContentHash = doc.contentHash())
    return PreparedSend(updated, wristDoc, WristDocCodec.encode(wristDoc))
}
