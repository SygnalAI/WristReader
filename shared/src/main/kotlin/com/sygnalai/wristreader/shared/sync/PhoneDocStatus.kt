package com.sygnalai.wristreader.shared.sync

enum class PhoneDocStatus { NOT_SENT, MODIFIED_SINCE_SEND, WAITING_FOR_WATCH, ON_WATCH, DELETED_ON_WATCH }

/**
 * Status shown next to a document on the phone (spec §9).
 * An ack newer than the phone's own sent revision means the phone was restored from an older copy:
 * the watch holds content the phone does not, so the user is prompted to send again.
 */
fun phoneStatus(sentRevision: Long?, modifiedSinceSend: Boolean, ack: AckRecord?): PhoneDocStatus = when {
    sentRevision == null -> PhoneDocStatus.NOT_SENT
    modifiedSinceSend -> PhoneDocStatus.MODIFIED_SINCE_SEND
    ack == null || ack.revision < sentRevision -> PhoneDocStatus.WAITING_FOR_WATCH
    ack.revision > sentRevision -> PhoneDocStatus.MODIFIED_SINCE_SEND
    ack.state == AckState.RECEIVED -> PhoneDocStatus.ON_WATCH
    else -> PhoneDocStatus.DELETED_ON_WATCH
}
