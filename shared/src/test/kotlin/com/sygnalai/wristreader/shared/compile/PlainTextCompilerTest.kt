package com.sygnalai.wristreader.shared.compile

import com.sygnalai.wristreader.shared.model.Block
import com.sygnalai.wristreader.shared.model.Inline
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class PlainTextCompilerTest {

    private val at = Instant.parse("2026-12-02T14:00:00Z")

    private fun texts(text: String): List<String> =
        compilePlainText("id", "T", text, 1, 0, at).blocks.map { b ->
            ((b as Block.Paragraph).inl.single() as Inline.Text).s
        }

    @Test fun splitsParagraphsOnBlankLines() {
        assertEquals(listOf("a", "b", "c"), texts("a\n\nb\n \n\nc"))
    }

    @Test fun keepsSingleNewlinesInsideParagraph() {
        assertEquals(listOf("a\nb"), texts("a\nb"))
    }

    @Test fun normalizesCrlf() {
        assertEquals(listOf("a", "b"), texts("a\r\n\r\nb"))
    }

    @Test fun dropsEmptyParagraphs() {
        assertTrue(texts("\n\n\n").isEmpty())
    }

    @Test fun fillsHeader() {
        val d = compilePlainText("abc", "Název", "x", 77, 5, at)
        assertEquals("abc", d.id)
        assertEquals("Název", d.title)
        assertEquals(77L, d.revision)
        assertEquals(5, d.metricsVersion)
        assertEquals("2026-12-02T14:00:00Z", d.sentAt)
        assertEquals("wristdoc", d.format)
        assertEquals(1, d.formatVersion)
    }
}
