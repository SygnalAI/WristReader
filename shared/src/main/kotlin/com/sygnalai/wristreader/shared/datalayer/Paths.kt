package com.sygnalai.wristreader.shared.datalayer

/** Wearable Data Layer paths and capability (spec §9). */
object Paths {
    const val DOC_PREFIX = "/doc/"
    const val ACK_PREFIX = "/ack/"
    const val DEVICE = "/device"
    const val CAPABILITY_WEAR = "wristreader_wear"

    fun doc(id: String): String = DOC_PREFIX + id
    fun ack(id: String): String = ACK_PREFIX + id

    /** Document id from a path under [prefix], or null if the path is not exactly `<prefix><id>`. */
    fun idFrom(path: String, prefix: String): String? {
        if (!path.startsWith(prefix)) return null
        val id = path.substring(prefix.length)
        return id.takeIf { it.isNotEmpty() && '/' !in it }
    }
}

object Keys {
    const val ID = "id"
    const val REVISION = "revision"
    const val TITLE = "title"
    const val PAYLOAD = "payload"
    const val STATE = "state"
    const val SCREEN_WIDTH_PX = "screenWidthPx"
    const val SCREEN_HEIGHT_PX = "screenHeightPx"
    const val DENSITY = "density"
    const val IS_ROUND = "isRound"
    const val EM_PX = "emPx"
    const val COLUMN_WIDTH_PX = "columnWidthPx"
    const val METRICS_VERSION = "metricsVersion"
}
