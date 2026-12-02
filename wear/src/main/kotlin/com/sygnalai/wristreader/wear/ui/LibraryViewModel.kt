package com.sygnalai.wristreader.wear.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.sygnalai.wristreader.shared.model.WristDoc
import com.sygnalai.wristreader.wear.WearApp
import com.sygnalai.wristreader.wear.library.LibraryEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext

class LibraryViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as WearApp

    val entries: StateFlow<List<LibraryEntry>> = app.libraryVersion
        .map { app.library.list() }
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun refresh() = app.notifyLibraryChanged()

    /** Deletes on the watch only; the persistent ack tells the phone (spec §9). */
    suspend fun delete(id: String) {
        withContext(Dispatchers.IO) { app.receiver.delete(id) }
        app.notifyLibraryChanged()
    }

    suspend fun open(id: String): WristDoc? = withContext(Dispatchers.IO) {
        app.library.markOpened(id, System.currentTimeMillis())
        app.library.load(id)
    }
}
