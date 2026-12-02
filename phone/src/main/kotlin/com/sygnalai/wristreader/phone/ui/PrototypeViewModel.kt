package com.sygnalai.wristreader.phone.ui

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.sygnalai.wristreader.phone.data.PhoneDocStore
import com.sygnalai.wristreader.phone.data.PrototypeDoc
import com.sygnalai.wristreader.phone.sync.PhoneDataLayer
import com.sygnalai.wristreader.phone.sync.WatchConnection
import com.sygnalai.wristreader.phone.sync.canSend
import com.sygnalai.wristreader.phone.sync.prepareSend
import com.sygnalai.wristreader.shared.geometry.DeviceMetrics
import com.sygnalai.wristreader.shared.sync.AckRecord
import com.sygnalai.wristreader.shared.sync.PhoneDocStatus
import com.sygnalai.wristreader.shared.sync.maxKnownRevision
import com.sygnalai.wristreader.shared.sync.phoneStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant

data class PrototypeUiState(
    val doc: PrototypeDoc? = null,
    val acks: Map<String, AckRecord> = emptyMap(),
    val acksLoaded: Boolean = false,
    val connection: WatchConnection? = null,
    val metrics: DeviceMetrics? = null,
    val sending: Boolean = false,
    val error: String? = null,
) {
    val status: PhoneDocStatus?
        get() = doc?.let { phoneStatus(it.sentRevision, it.modifiedSinceSend, acks[it.id]) }
    val canSend: Boolean
        get() = doc != null && !sending && canSend(doc, acksLoaded)
}

class PrototypeViewModel(application: Application) : AndroidViewModel(application) {
    private val store = PhoneDocStore(File(application.filesDir, "prototype-doc.json"))
    private val dataLayer = PhoneDataLayer(application)
    private val _state = MutableStateFlow(PrototypeUiState())
    val state: StateFlow<PrototypeUiState> = _state
    private var saveJob: Job? = null
    private var observer: AutoCloseable? = null

    init {
        viewModelScope.launch {
            val doc = withContext(Dispatchers.IO) { store.load() }
            _state.update { it.copy(doc = doc) }
            refreshFromWatch()
        }
    }

    /** Reads persistent acks first (spec §9: sending waits for this), then metrics and connection. */
    fun refreshFromWatch() = viewModelScope.launch {
        val acks = runCatching { dataLayer.loadAcks() }
            .onFailure { Log.w(TAG, "Cannot read acks", it) }.getOrNull()
        if (acks != null) {
            _state.update { s ->
                val doc = s.doc?.let { d -> d.copy(knownRevision = maxKnownRevision(d.knownRevision, d.id, acks)) }
                s.copy(doc = doc, acks = acks.associateBy { it.docId }, acksLoaded = true)
            }
            _state.value.doc?.let { d -> withContext(Dispatchers.IO) { store.save(d) } }
        }
        val metrics = runCatching { dataLayer.loadDeviceMetrics() }.getOrNull()
        val connection = runCatching { dataLayer.watchConnection() }.getOrDefault(WatchConnection.NOT_CONNECTED)
        _state.update { it.copy(metrics = metrics ?: it.metrics, connection = connection) }
    }

    fun onTitleChange(title: String) = edit { it.copy(title = title) }
    fun onTextChange(text: String) = edit { it.copy(text = text) }

    private fun edit(change: (PrototypeDoc) -> PrototypeDoc) {
        _state.update { s -> s.copy(doc = s.doc?.let(change)) }
        saveJob?.cancel()
        saveJob = viewModelScope.launch {
            delay(500)
            saveNow()
        }
    }

    suspend fun saveNow() {
        val doc = _state.value.doc ?: return
        withContext(Dispatchers.IO) { store.save(doc) }
    }

    fun send() {
        val s = _state.value
        val doc = s.doc ?: return
        if (!s.canSend) return
        _state.update { it.copy(sending = true, error = null) }
        viewModelScope.launch {
            try {
                val prepared = withContext(Dispatchers.Default) {
                    prepareSend(doc, s.acks.values.toList(), System.currentTimeMillis(), s.metrics?.metricsVersion ?: 0, Instant.now())
                }
                dataLayer.send(prepared)
                withContext(Dispatchers.IO) { store.save(prepared.updatedDoc) }
                _state.update { cur ->
                    // Keep edits typed while sending; only the send bookkeeping comes from the prepared doc.
                    val merged = cur.doc?.copy(
                        sentRevision = prepared.updatedDoc.sentRevision,
                        knownRevision = prepared.updatedDoc.knownRevision,
                        sentContentHash = prepared.updatedDoc.sentContentHash,
                    )
                    cur.copy(doc = merged, sending = false)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Send failed", e)
                _state.update { it.copy(sending = false, error = e.message ?: e.javaClass.simpleName) }
            }
        }
    }

    fun onStart() {
        observer = dataLayer.observe(
            onAck = { ack -> _state.update { it.copy(acks = it.acks + (ack.docId to ack)) } },
            onDevice = { m -> _state.update { it.copy(metrics = m) } },
        )
        refreshFromWatch()
    }

    fun onStop() {
        observer?.close()
        observer = null
        viewModelScope.launch { saveNow() }
    }

    private companion object {
        const val TAG = "WristReader"
    }
}
