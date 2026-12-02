package com.sygnalai.wristreader.shared.sync

/** Spec §9: revision = max(now, knownRevision + 1), strictly increasing even if the clock goes back. */
fun nextRevision(nowMillis: Long, knownRevision: Long?): Long =
    if (knownRevision == null) nowMillis else maxOf(nowMillis, knownRevision + 1)

/** Spec §9: the watch accepts a document only if its revision is strictly above both the stored one and the tombstone. */
fun shouldAccept(incoming: Long, stored: Long?, tombstone: Long?): Boolean =
    incoming > maxOf(stored ?: Long.MIN_VALUE, tombstone ?: Long.MIN_VALUE)

/** Highest revision of [docId] known to the phone: its own record plus every watch acknowledgement. */
fun maxKnownRevision(localKnown: Long?, docId: String, acks: List<AckRecord>): Long? =
    (listOfNotNull(localKnown) + acks.filter { it.docId == docId }.map { it.revision }).maxOrNull()
