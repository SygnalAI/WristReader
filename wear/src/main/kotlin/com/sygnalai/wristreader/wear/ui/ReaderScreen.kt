package com.sygnalai.wristreader.wear.ui

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.rotary.RotaryScrollableDefaults
import androidx.wear.compose.foundation.rotary.rotaryScrollable
import androidx.wear.compose.material3.Text
import com.sygnalai.wristreader.shared.geometry.Geometry
import com.sygnalai.wristreader.shared.model.Block
import com.sygnalai.wristreader.shared.model.Inline
import com.sygnalai.wristreader.shared.model.WristDoc

/**
 * Continuous reading (spec §10.3): plain vertical list without edge scaling, column = 380/480 of the screen,
 * text size in dp, crown scrolls via rotary input. Stage 1: paragraphs of plain text only.
 */
@Composable
fun ReaderScreen(doc: WristDoc) {
    val density = LocalDensity.current
    val screen = LocalWindowInfo.current.containerSize
    val columnPx = Geometry.columnWidthPx(screen.width)
    val sidePadding = with(density) { ((screen.width - columnPx) / 2).toDp() }
    val fontDp = Geometry.TEXT_SIZE_STEPS_DP[Geometry.DEFAULT_STEP].dp
    val fontSize = with(density) { fontDp.toSp() }
    val lineHeight = with(density) { (fontDp * 1.35f).toSp() }
    // Lets the first and last line be scrolled to the centre of the round screen.
    val endPadding = with(density) { (screen.height / 2).toDp() } - fontDp * 1.35f

    val listState = rememberLazyListState()
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    // Long paragraphs are split into several items so the list stays virtualized; spacing only after the last piece.
    val pieces = remember(doc) {
        doc.blocks.flatMap { block ->
            val text = when (block) {
                is Block.Paragraph -> block.inl.joinToString("") { (it as Inline.Text).s }
            }
            val chunks = readerChunks(text)
            chunks.mapIndexed { i, chunk -> chunk to (i == chunks.lastIndex) }
        }
    }

    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(start = sidePadding, end = sidePadding, top = endPadding, bottom = endPadding),
        modifier = Modifier
            .fillMaxSize()
            .rotaryScrollable(RotaryScrollableDefaults.behavior(listState), focusRequester)
            .focusRequester(focusRequester)
            .focusable(),
    ) {
        itemsIndexed(pieces) { _, (text, endsParagraph) ->
            Text(
                text = text,
                fontSize = fontSize,
                lineHeight = lineHeight,
                modifier = Modifier.padding(bottom = if (endsParagraph) fontDp * 0.75f else 0.dp),
            )
        }
    }
}
