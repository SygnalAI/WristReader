package com.sygnalai.wristreader.wear.sync

import android.content.Context
import android.net.Uri
import com.google.android.gms.wearable.DataClient
import com.google.android.gms.wearable.DataItem
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.PutDataRequest
import com.google.android.gms.wearable.Wearable
import com.sygnalai.wristreader.shared.datalayer.Keys
import com.sygnalai.wristreader.shared.datalayer.Paths
import com.sygnalai.wristreader.shared.datalayer.writeTo
import com.sygnalai.wristreader.shared.geometry.DeviceMetrics
import com.sygnalai.wristreader.shared.sync.AckRecord
import android.util.Log
import kotlinx.coroutines.tasks.await

internal fun logResult(result: ReceiveResult) {
    if (result is ReceiveResult.Rejected) Log.w("WristReader", "Document rejected: ${result.reason}")
    else Log.i("WristReader", "Document: $result")
}

/** Watch side of the Wearable Data Layer: persistent acks, device metrics, start-up reconciliation. */
class WatchDataLayer(context: Context) : AckWriter {
    private val dataClient: DataClient = Wearable.getDataClient(context.applicationContext)

    override suspend fun write(ack: AckRecord) {
        val request = PutDataMapRequest.create(Paths.ack(ack.docId))
        ack.writeTo(request.dataMap)
        dataClient.putDataItem(request.asPutDataRequest().setUrgent()).await()
    }

    suspend fun publishDeviceMetrics(metrics: DeviceMetrics) {
        val request = PutDataMapRequest.create(Paths.DEVICE)
        metrics.writeTo(request.dataMap)
        dataClient.putDataItem(request.asPutDataRequest().setUrgent()).await()
    }

    /** Re-applies every /doc item the Data Layer holds; catches up on events missed while the app was not running. */
    suspend fun reconcile(receiver: DocReceiver) {
        val uri = Uri.Builder().scheme(PutDataRequest.WEAR_URI_SCHEME).authority("*").path(Paths.DOC_PREFIX).build()
        val buffer = dataClient.getDataItems(uri, DataClient.FILTER_PREFIX).await()
        val items = try {
            buffer.map { it.freeze() }
        } finally {
            buffer.release()
        }
        receiveAll(items) { receiveItem(it, receiver) }.forEach(::logResult)
    }

    /** Applies one /doc item; downloads the asset only if its revision would be accepted. */
    suspend fun receiveItem(item: DataItem, receiver: DocReceiver): ReceiveResult {
        val id = Paths.idFrom(item.uri.path.orEmpty(), Paths.DOC_PREFIX)
            ?: return ReceiveResult.Rejected("Not a document path: ${item.uri.path}")
        val map = DataMapItem.fromDataItem(item).dataMap
        val hint = if (map.containsKey(Keys.REVISION)) map.getLong(Keys.REVISION) else null
        return receiver.receiveItem(id, hint) { readPayload(item) }
    }

    suspend fun readPayload(item: DataItem): ByteArray? {
        val asset = DataMapItem.fromDataItem(item).dataMap.getAsset(Keys.PAYLOAD) ?: return null
        return dataClient.getFdForAsset(asset).await().inputStream.use { it.readBytes() }
    }
}
