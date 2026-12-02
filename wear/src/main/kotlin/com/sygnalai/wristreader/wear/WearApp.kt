package com.sygnalai.wristreader.wear

import android.app.Application
import com.sygnalai.wristreader.wear.library.WatchLibrary
import com.sygnalai.wristreader.wear.sync.DocReceiver
import com.sygnalai.wristreader.wear.sync.WatchDataLayer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class WearApp : Application() {
    lateinit var library: WatchLibrary
        private set
    lateinit var dataLayer: WatchDataLayer
        private set
    lateinit var receiver: DocReceiver
        private set

    private val _libraryVersion = MutableStateFlow(0)
    /** Bumped whenever the library may have changed, so the UI reloads the list. */
    val libraryVersion: StateFlow<Int> = _libraryVersion

    override fun onCreate() {
        super.onCreate()
        library = WatchLibrary(filesDir)
        dataLayer = WatchDataLayer(this)
        receiver = DocReceiver(library, dataLayer)
    }

    fun notifyLibraryChanged() {
        _libraryVersion.value += 1
    }
}
