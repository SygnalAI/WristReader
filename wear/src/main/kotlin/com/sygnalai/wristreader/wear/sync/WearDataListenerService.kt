package com.sygnalai.wristreader.wear.sync

import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.WearableListenerService
import com.sygnalai.wristreader.shared.datalayer.Paths
import com.sygnalai.wristreader.wear.WearApp
import kotlinx.coroutines.runBlocking

/** Receives /doc changes while the app is not in the foreground. Runs on a background thread. */
class WearDataListenerService : WearableListenerService() {
    override fun onDataChanged(dataEvents: DataEventBuffer) {
        val app = application as WearApp
        val items = dataEvents
            .filter { it.type == DataEvent.TYPE_CHANGED }
            .map { it.dataItem.freeze() }
            .filter { Paths.idFrom(it.uri.path.orEmpty(), Paths.DOC_PREFIX) != null }
        runBlocking {
            for (item in items) {
                val payload = app.dataLayer.readPayload(item) ?: continue
                app.receiver.receive(payload)
            }
            app.notifyLibraryChanged()
        }
    }
}
