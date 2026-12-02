package com.sygnalai.wristreader.shared.datalayer

import com.google.android.gms.wearable.DataMap
import com.sygnalai.wristreader.shared.geometry.DeviceMetrics
import com.sygnalai.wristreader.shared.sync.AckRecord
import com.sygnalai.wristreader.shared.sync.AckState

fun AckRecord.writeTo(map: DataMap) {
    map.putString(Keys.ID, docId)
    map.putLong(Keys.REVISION, revision)
    map.putString(Keys.STATE, state.wire)
}

/** Null when the map is not a well-formed acknowledgement. */
fun DataMap.readAck(docId: String): AckRecord? {
    if (!containsKey(Keys.REVISION)) return null
    val state = getString(Keys.STATE)?.let(AckState::fromWire) ?: return null
    return AckRecord(docId, getLong(Keys.REVISION), state)
}

fun DeviceMetrics.writeTo(map: DataMap) {
    map.putInt(Keys.SCREEN_WIDTH_PX, screenWidthPx)
    map.putInt(Keys.SCREEN_HEIGHT_PX, screenHeightPx)
    map.putFloat(Keys.DENSITY, density)
    map.putBoolean(Keys.IS_ROUND, isRound)
    map.putFloatArray(Keys.EM_PX, emPx.toFloatArray())
    map.putInt(Keys.COLUMN_WIDTH_PX, columnWidthPx)
    map.putInt(Keys.METRICS_VERSION, metricsVersion)
}

/** Null when any field is missing. */
fun DataMap.readDeviceMetrics(): DeviceMetrics? {
    val keys = listOf(Keys.SCREEN_WIDTH_PX, Keys.SCREEN_HEIGHT_PX, Keys.DENSITY, Keys.IS_ROUND, Keys.EM_PX, Keys.COLUMN_WIDTH_PX)
    if (!keys.all(::containsKey)) return null
    return DeviceMetrics(
        screenWidthPx = getInt(Keys.SCREEN_WIDTH_PX),
        screenHeightPx = getInt(Keys.SCREEN_HEIGHT_PX),
        density = getFloat(Keys.DENSITY),
        isRound = getBoolean(Keys.IS_ROUND),
        emPx = getFloatArray(Keys.EM_PX)?.toList() ?: return null,
        columnWidthPx = getInt(Keys.COLUMN_WIDTH_PX),
    )
}
