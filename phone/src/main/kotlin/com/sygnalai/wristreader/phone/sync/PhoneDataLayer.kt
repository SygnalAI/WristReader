package com.sygnalai.wristreader.phone.sync

import android.content.Context
import android.net.Uri
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.wearable.Asset
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.DataClient
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataItem
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.PutDataRequest
import com.google.android.gms.wearable.Wearable
import com.sygnalai.wristreader.shared.datalayer.Keys
import com.sygnalai.wristreader.shared.datalayer.Paths
import com.sygnalai.wristreader.shared.datalayer.readAck
import com.sygnalai.wristreader.shared.datalayer.readDeviceMetrics
import com.sygnalai.wristreader.shared.geometry.DeviceMetrics
import com.sygnalai.wristreader.shared.sync.AckRecord
import kotlinx.coroutines.tasks.await

/** Readable cause of a Data Layer failure, shown on the phone screen during the device test. */
fun describeDataLayerError(e: Throwable): String = when (e) {
    is ApiException -> "Data Layer error ${e.statusCode} (${CommonStatusCodes.getStatusCodeString(e.statusCode)}): ${e.message}"
    else -> "${e.javaClass.simpleName}: ${e.message}"
}

enum class WatchConnection { CONNECTED_WITH_APP, CONNECTED_WITHOUT_APP, NOT_CONNECTED }

/** Phone side of the Wearable Data Layer. Needs no background work: acks are persistent DataItems read on start. */
class PhoneDataLayer(context: Context) {
    private val appContext = context.applicationContext
    private val dataClient: DataClient = Wearable.getDataClient(appContext)

    suspend fun loadAcks(): List<AckRecord> = items(Paths.ACK_PREFIX, prefix = true).mapNotNull(::toAck)

    suspend fun loadDeviceMetrics(): DeviceMetrics? =
        items(Paths.DEVICE, prefix = false).firstNotNullOfOrNull { DataMapItem.fromDataItem(it).dataMap.readDeviceMetrics() }

    suspend fun send(prepared: PreparedSend) {
        val doc = prepared.wristDoc
        val request = PutDataMapRequest.create(Paths.doc(doc.id))
        request.dataMap.putString(Keys.ID, doc.id)
        request.dataMap.putLong(Keys.REVISION, doc.revision)
        request.dataMap.putString(Keys.TITLE, doc.title)
        request.dataMap.putAsset(Keys.PAYLOAD, Asset.createFromBytes(prepared.payload))
        dataClient.putDataItem(request.asPutDataRequest().setUrgent()).await()
    }

    suspend fun watchConnection(): WatchConnection {
        val connected = Wearable.getNodeClient(appContext).connectedNodes.await().map { it.id }.toSet()
        if (connected.isEmpty()) return WatchConnection.NOT_CONNECTED
        val withApp = Wearable.getCapabilityClient(appContext)
            .getCapability(Paths.CAPABILITY_WEAR, CapabilityClient.FILTER_REACHABLE).await()
            .nodes.map { it.id }
        return if (withApp.any { it in connected }) WatchConnection.CONNECTED_WITH_APP else WatchConnection.CONNECTED_WITHOUT_APP
    }

    /** Listens for ack and device changes while the UI is visible; close() removes the listener. */
    fun observe(onAck: (AckRecord) -> Unit, onDevice: (DeviceMetrics) -> Unit): AutoCloseable {
        val listener = DataClient.OnDataChangedListener { events ->
            for (event in events) {
                if (event.type != DataEvent.TYPE_CHANGED) continue
                val item = event.dataItem
                val path = item.uri.path.orEmpty()
                when {
                    path.startsWith(Paths.ACK_PREFIX) -> toAck(item)?.let(onAck)
                    path == Paths.DEVICE -> DataMapItem.fromDataItem(item).dataMap.readDeviceMetrics()?.let(onDevice)
                }
            }
        }
        dataClient.addListener(listener)
        return AutoCloseable { dataClient.removeListener(listener) }
    }

    private fun toAck(item: DataItem): AckRecord? {
        val id = Paths.idFrom(item.uri.path.orEmpty(), Paths.ACK_PREFIX) ?: return null
        return DataMapItem.fromDataItem(item).dataMap.readAck(id)
    }

    private suspend fun items(path: String, prefix: Boolean): List<DataItem> {
        val uri = Uri.Builder().scheme(PutDataRequest.WEAR_URI_SCHEME).authority("*").path(path).build()
        val filter = if (prefix) DataClient.FILTER_PREFIX else DataClient.FILTER_LITERAL
        val buffer = dataClient.getDataItems(uri, filter).await()
        return try {
            buffer.map { it.freeze() }
        } finally {
            buffer.release()
        }
    }
}
