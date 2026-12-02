package com.sygnalai.wristreader.wear.library

import com.sygnalai.wristreader.shared.model.Block
import com.sygnalai.wristreader.shared.model.Inline
import com.sygnalai.wristreader.shared.model.WristDoc
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class WatchLibraryTest {
    @get:Rule val tmp = TemporaryFolder()

    private var clock = 1_000L
    private fun library(root: File = tmp.root) = WatchLibrary(root) { clock }

    private fun doc(id: String = "d1", revision: Long = 1, text: String = "Ahoj, ёжик") = WristDoc(
        id = id, revision = revision, metricsVersion = 0, title = "Title $id", sentAt = "2026-12-02T14:00:00Z",
        blocks = listOf(Block.Paragraph(listOf(Inline.Text(text)))),
    )

    @Test fun save_thenLoad_returnsDoc() {
        val lib = library()
        lib.save(doc())
        assertEquals(doc(), lib.load("d1"))
    }

    @Test fun save_newRevision_replacesOldAndKeepsSingleEntry() {
        val lib = library()
        lib.save(doc(revision = 1, text = "old"))
        lib.save(doc(revision = 2, text = "new"))
        assertEquals(1, lib.list().size)
        assertEquals(2L, lib.list().single().revision)
        assertEquals(doc(revision = 2, text = "new"), lib.load("d1"))
    }

    @Test fun list_sortedByLastOpenedDesc() {
        val lib = library()
        clock = 100; lib.save(doc("a"))
        clock = 200; lib.save(doc("b"))
        assertEquals(listOf("b", "a"), lib.list().map { it.id })
        lib.markOpened("a", 300)
        assertEquals(listOf("a", "b"), lib.list().map { it.id })
    }

    @Test fun storedRevision_unknown_isNull() = assertNull(library().storedRevision("nope"))

    @Test fun storedRevision_known() {
        val lib = library()
        lib.save(doc(revision = 9))
        assertEquals(9L, lib.storedRevision("d1"))
    }

    @Test fun survivesReopen() {
        library().save(doc())
        val reopened = library()
        assertEquals(listOf("d1"), reopened.list().map { it.id })
        assertEquals(doc(), reopened.load("d1"))
    }

    @Test fun leftoverTmpFile_isIgnored() {
        val lib = library()
        lib.save(doc())
        File(tmp.root, "docs/x.json.tmp").writeText("garbage")
        File(tmp.root, "index.json.tmp").writeText("garbage")
        val reopened = library()
        assertEquals(listOf("d1"), reopened.list().map { it.id })
        assertEquals(doc(), reopened.load("d1"))
    }

    @Test fun corruptDocFile_loadReturnsNull_listStillWorks() {
        val lib = library()
        lib.save(doc())
        File(tmp.root, "docs/d1.json").writeText("{broken")
        assertNull(lib.load("d1"))
        assertEquals(listOf("d1"), lib.list().map { it.id })
    }

    @Test fun corruptIndex_rebuildsFromDocFiles() {
        library().save(doc())
        File(tmp.root, "index.json").writeText("{broken")
        val reopened = library()
        assertEquals(listOf("d1"), reopened.list().map { it.id })
        assertEquals(1L, reopened.storedRevision("d1"))
    }

    @Test fun missingIndex_rebuildsFromDocFiles() {
        library().save(doc())
        File(tmp.root, "index.json").delete()
        assertEquals(listOf("d1"), library().list().map { it.id })
    }

    @Test fun delete_removesFileAndEntry_writesTombstone() {
        val lib = library()
        lib.save(doc(revision = 7))
        assertEquals(7L, lib.delete("d1"))
        assertEquals(emptyList<LibraryEntry>(), lib.list())
        assertNull(lib.load("d1"))
        assertNull(lib.storedRevision("d1"))
        assertFalse(File(tmp.root, "docs/d1.json").exists())
        assertEquals(7L, lib.tombstoneRevision("d1"))
    }

    @Test fun delete_unknownId_returnsNull() {
        val lib = library()
        assertNull(lib.delete("nope"))
        assertNull(lib.tombstoneRevision("nope"))
    }

    @Test fun tombstone_survivesReload() {
        val lib = library()
        lib.save(doc(revision = 7))
        lib.delete("d1")
        val reopened = library()
        assertEquals(7L, reopened.tombstoneRevision("d1"))
        assertEquals(emptyList<LibraryEntry>(), reopened.list())
    }

    @Test fun save_clearsTombstone() {
        val lib = library()
        lib.save(doc(revision = 7))
        lib.delete("d1")
        lib.save(doc(revision = 8))
        assertNull(lib.tombstoneRevision("d1"))
        assertNull(library().tombstoneRevision("d1"))
        assertEquals(listOf("d1"), lib.list().map { it.id })
    }

    @Test fun corruptTombstones_treatedAsEmpty() {
        library().save(doc())
        File(tmp.root, "tombstones.json").writeText("{broken")
        val reopened = library()
        assertNull(reopened.tombstoneRevision("d1"))
        assertEquals(listOf("d1"), reopened.list().map { it.id })
    }
}
