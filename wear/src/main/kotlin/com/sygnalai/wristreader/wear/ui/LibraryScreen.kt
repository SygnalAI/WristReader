package com.sygnalai.wristreader.wear.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.Text
import com.sygnalai.wristreader.wear.R
import com.sygnalai.wristreader.wear.library.LibraryEntry

@Composable
fun LibraryScreen(entries: List<LibraryEntry>, onOpen: (String) -> Unit, onLongPress: (String) -> Unit) {
    if (entries.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.empty_library), textAlign = TextAlign.Center)
        }
        return
    }
    ScalingLazyColumn(Modifier.fillMaxSize()) {
        items(entries, key = { it.id }) { entry ->
            Button(
                onClick = { onOpen(entry.id) },
                onLongClick = { onLongPress(entry.id) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(entry.title.ifBlank { "—" }, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            )
        }
    }
}
