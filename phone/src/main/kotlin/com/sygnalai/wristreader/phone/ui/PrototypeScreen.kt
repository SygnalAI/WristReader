package com.sygnalai.wristreader.phone.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.sygnalai.wristreader.phone.R
import com.sygnalai.wristreader.phone.sync.WatchConnection
import com.sygnalai.wristreader.shared.sync.PhoneDocStatus

@Composable
fun PrototypeScreen(state: PrototypeUiState, onTitle: (String) -> Unit, onText: (String) -> Unit, onSend: () -> Unit) {
    val doc = state.doc ?: return
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().imePadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedTextField(doc.title, onTitle, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.title)) }, singleLine = true)
        OutlinedTextField(doc.text, onText, Modifier.fillMaxWidth().weight(1f), label = { Text(stringResource(R.string.text)) })
        Button(onClick = onSend, enabled = state.canSend, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(if (state.acksLoaded) R.string.send_to_watch else R.string.reading_watch_state))
        }
        state.status?.let { Text(stringResource(R.string.status_label, stringResource(it.label()))) }
        state.connection?.let { Text(stringResource(it.label()), style = MaterialTheme.typography.bodySmall) }
        state.watchError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        state.error?.let { Text(stringResource(R.string.send_error, it), color = MaterialTheme.colorScheme.error) }
        val m = state.metrics
        Text(
            if (m == null) stringResource(R.string.metrics_none)
            else stringResource(
                R.string.metrics_value, m.screenWidthPx, m.screenHeightPx, m.density, m.isRound,
                m.columnWidthPx, m.emPx.joinToString(", ") { "%.1f".format(it) }, m.metricsVersion,
            ),
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

private fun PhoneDocStatus.label(): Int = when (this) {
    PhoneDocStatus.NOT_SENT -> R.string.status_not_sent
    PhoneDocStatus.MODIFIED_SINCE_SEND -> R.string.status_modified
    PhoneDocStatus.WAITING_FOR_WATCH -> R.string.status_waiting
    PhoneDocStatus.ON_WATCH -> R.string.status_on_watch
    PhoneDocStatus.DELETED_ON_WATCH -> R.string.status_deleted_on_watch
}

private fun WatchConnection.label(): Int = when (this) {
    WatchConnection.CONNECTED_WITH_APP -> R.string.watch_connected
    WatchConnection.CONNECTED_WITHOUT_APP -> R.string.watch_no_app
    WatchConnection.NOT_CONNECTED -> R.string.watch_not_connected
}
