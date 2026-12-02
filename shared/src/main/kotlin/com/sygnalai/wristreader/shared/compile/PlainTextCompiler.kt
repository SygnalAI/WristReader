package com.sygnalai.wristreader.shared.compile

import com.sygnalai.wristreader.shared.model.Block
import com.sygnalai.wristreader.shared.model.Inline
import com.sygnalai.wristreader.shared.model.WristDoc
import java.time.Instant

private val BLANK_LINES = Regex("\n[ \t]*\n(?:[ \t]*\n)*")

/** Stage 1 compiler: plain text, paragraphs separated by blank lines. Replaced by the markup parser in stage 2. */
fun compilePlainText(
    id: String,
    title: String,
    text: String,
    revision: Long,
    metricsVersion: Int,
    sentAt: Instant,
): WristDoc {
    val blocks = text.replace("\r\n", "\n").replace('\r', '\n')
        .split(BLANK_LINES)
        .map { it.trim('\n').trimEnd() }
        .filter { it.isNotBlank() }
        .map { Block.Paragraph(listOf(Inline.Text(it))) }
    return WristDoc(
        id = id,
        revision = revision,
        metricsVersion = metricsVersion,
        title = title,
        sentAt = sentAt.toString(),
        blocks = blocks,
    )
}
