package com.sygnalai.wristreader.wear.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderChunksTest {
    @Test fun shortText_singleChunk() = assertEquals(listOf("Ahoj\nсвет"), readerChunks("Ahoj\nсвет", 2000))

    @Test fun manyLines_splitAtNewlinesUnderLimit() {
        val text = (1..500).joinToString("\n") { "řádek $it " + "ж".repeat(90) }
        val chunks = readerChunks(text, 2000)
        assertTrue(chunks.size > 1)
        assertTrue(chunks.all { it.length <= 2000 })
        assertEquals(text, chunks.joinToString("\n"))
    }

    @Test fun longSingleLine_splitUnderLimitWithoutLoss() {
        val text = "slovo ".repeat(2000)
        val chunks = readerChunks(text, 2000)
        assertTrue(chunks.all { it.length <= 2000 })
        assertEquals(text, chunks.joinToString(""))
    }
}
