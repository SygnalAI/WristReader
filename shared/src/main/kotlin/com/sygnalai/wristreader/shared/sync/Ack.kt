package com.sygnalai.wristreader.shared.sync

enum class AckState(val wire: String) {
    RECEIVED("received"),
    DELETED_ON_WATCH("deleted_on_watch");

    companion object {
        fun fromWire(s: String): AckState? = entries.firstOrNull { it.wire == s }
    }
}

/** Persistent acknowledgement the watch keeps at /ack/{docId} (spec §9). */
data class AckRecord(val docId: String, val revision: Long, val state: AckState)
