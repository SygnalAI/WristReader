package com.sygnalai.wristreader.phone.ui

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.sygnalai.wristreader.phone.data.PhoneDocStore
import com.sygnalai.wristreader.phone.data.PrototypeDoc
import com.sygnalai.wristreader.phone.sync.PhoneDataLayer
import com.sygnalai.wristreader.phone.sync.WatchConnection
import com.sygnalai.wristreader.phone.sync.describeDataLayerError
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
    val watchError: String? = null,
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
        val acksResult = runCatching { dataLayer.loadAcks() }
            .onFailure { Log.w(TAG, "Cannot read acks", it) }
        val acks = acksResult.getOrNull()
        if (acks != null) {
            _state.update { s ->
                val doc = s.doc?.let { d -> d.copy(knownRevision = maxKnownRevision(d.knownRevision, d.id, acks)) }
                s.copy(doc = doc, acks = acks.associateBy { it.docId }, acksLoaded = true)
            }
            _state.value.doc?.let { d -> withContext(Dispatchers.IO) { store.save(d) } }
        }
        val metricsResult = runCatching { dataLayer.loadDeviceMetrics() }
        val connectionResult = runCatching { dataLayer.watchConnection() }
        val failure = acksResult.exceptionOrNull() ?: metricsResult.exceptionOrNull() ?: connectionResult.exceptionOrNull()
        _state.update {
            it.copy(
                metrics = metricsResult.getOrNull() ?: it.metrics,
                connection = connectionResult.getOrDefault(WatchConnection.NOT_CONNECTED),
                watchError = failure?.let(::describeDataLayerError),
            )
        }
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
            val prepared = withContext(Dispatchers.Default) {
                prepareSend(doc, s.acks.values.toList(), System.currentTimeMillis(), s.metrics?.metricsVersion ?: 0, Instant.now())
            }
            // Persist the bookkeeping before the put, merged with whatever was typed meanwhile, so neither
            // the new revision nor newer text can be lost if the process dies right after sending.
            applyBookkeeping(prepared.updatedDoc)
            try {
                dataLayer.send(prepared)
                _state.update { it.copy(sending = false) }
            } catch (e: Exception) {
                Log.w(TAG, "Send failed", e)
                applyBookkeeping(doc)
                _state.update { it.copy(sending = false, error = describeDataLayerError(e)) }
            }
        }
    }

    private suspend fun applyBookkeeping(from: PrototypeDoc) {
        _state.update { cur -> cur.copy(doc = cur.doc?.withSendBookkeeping(from)) }
        saveNow()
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
