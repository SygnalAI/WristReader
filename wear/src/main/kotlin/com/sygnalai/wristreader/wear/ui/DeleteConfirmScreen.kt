package com.sygnalai.wristreader.wear.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.sygnalai.wristreader.wear.R

/** Spec §10.2: confirmation before a document is deleted from the watch; the phone keeps the original. */
@Composable
fun DeleteConfirmScreen(title: String, onDelete: () -> Unit, onCancel: () -> Unit) {
    ScalingLazyColumn(Modifier.fillMaxSize()) {
        item {
            Text(
                stringResource(R.string.delete_confirm, title.ifBlank { "—" }),
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
        item {
            Button(
                onClick = onDelete,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
                label = { Text(stringResource(R.string.delete_action)) },
            )
        }
        item {
            FilledTonalButton(
                onClick = onCancel,
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.cancel_action)) },
            )
        }
    }
}
