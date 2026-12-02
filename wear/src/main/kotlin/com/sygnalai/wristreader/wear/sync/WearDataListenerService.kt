package com.sygnalai.wristreader.wear.sync

import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.WearableListenerService
import com.sygnalai.wristreader.shared.datalayer.Paths
import com.sygnalai.wristreader.wear.WearApp
import android.util.Log
import kotlinx.coroutines.runBlocking

/** Receives /doc changes while the app is not in the foreground. Runs on a background thread. */
class WearDataListenerService : WearableListenerService() {
    override fun onDataChanged(dataEvents: DataEventBuffer) {
        val app = application as WearApp
        // Deletion is handled in stage 2; log it now to learn when the phone side really deletes items.
        dataEvents.filter { it.type == DataEvent.TYPE_DELETED }
            .forEach { Log.i("WristReader", "TYPE_DELETED ${it.dataItem.uri}") }
        val items = dataEvents
            .filter { it.type == DataEvent.TYPE_CHANGED }
            .map { it.dataItem.freeze() }
            .filter { Paths.idFrom(it.uri.path.orEmpty(), Paths.DOC_PREFIX) != null }
        try {
            runBlocking {
                receiveAll(items) { app.dataLayer.receiveItem(it, app.receiver) }.forEach(::logResult)
            }
        } finally {
            app.notifyLibraryChanged()
        }
    }
}
