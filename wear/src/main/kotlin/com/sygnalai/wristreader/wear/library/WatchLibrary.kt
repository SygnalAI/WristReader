package com.sygnalai.wristreader.wear.library

import com.sygnalai.wristreader.shared.model.WristDoc
import com.sygnalai.wristreader.shared.model.WristDocCodec
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class LibraryEntry(val id: String, val title: String, val revision: Long, val lastOpenedAt: Long)

/**
 * Documents stored on the watch (spec §10.6): rootDir/docs/{id}.json holds the decoded WristDoc,
 * rootDir/index.json lists entries. Every write goes to a temp file in the same folder and is then renamed.
 * If the index is missing or unreadable it is rebuilt from the document files, so no document is lost.
 */
class WatchLibrary(
    private val rootDir: File,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val docsDir = File(rootDir, "docs")
    private val indexFile = File(rootDir, "index.json")
    private val indexSerializer = ListSerializer(LibraryEntry.serializer())
    private val json = Json { ignoreUnknownKeys = true }
    private var entries: MutableMap<String, LibraryEntry> = loadIndex()

    @Synchronized
    fun save(doc: WristDoc) {
        docsDir.mkdirs()
        writeAtomically(docFile(doc.id), WristDocCodec.encodeJson(doc))
        entries[doc.id] = LibraryEntry(doc.id, doc.title, doc.revision, lastOpenedAt = clock())
        writeIndex()
    }

    @Synchronized
    fun load(id: String): WristDoc? {
        val file = docFile(id)
        if (!file.isFile) return null
        return try {
            WristDocCodec.decodeJson(file.readText())
        } catch (e: Exception) {
            null
        }
    }

    @Synchronized
    fun list(): List<LibraryEntry> = entries.values.sortedByDescending { it.lastOpenedAt }

    @Synchronized
    fun storedRevision(id: String): Long? = entries[id]?.revision

    /** False when the document file is missing or empty (for example after power loss mid-write). */
    @Synchronized
    fun hasDocFile(id: String): Boolean = docFile(id).let { it.isFile && it.length() > 0 }

    @Synchronized
    fun markOpened(id: String, atMillis: Long) {
        val entry = entries[id] ?: return
        entries[id] = entry.copy(lastOpenedAt = atMillis)
        writeIndex()
    }

    private fun docFile(id: String) = File(docsDir, "$id.json")

    private fun writeIndex() {
        rootDir.mkdirs()
        writeAtomically(indexFile, json.encodeToString(indexSerializer, entries.values.toList()))
    }

    private fun loadIndex(): MutableMap<String, LibraryEntry> {
        val fromIndex = try {
            if (indexFile.isFile) json.decodeFromString(indexSerializer, indexFile.readText()) else null
        } catch (e: Exception) {
            null
        }
        val list = fromIndex ?: rebuildFromDocs()
        return list.associateBy { it.id }.toMutableMap()
    }

    private fun rebuildFromDocs(): List<LibraryEntry> =
        docsDir.listFiles { f -> f.isFile && f.name.endsWith(".json") }.orEmpty().mapNotNull { f ->
            try {
                val doc = WristDocCodec.decodeJson(f.readText())
                LibraryEntry(doc.id, doc.title, doc.revision, lastOpenedAt = f.lastModified())
            } catch (e: Exception) {
                null
            }
        }

    private fun writeAtomically(target: File, content: String) {
        val tmp = File(target.parentFile, target.name + ".tmp")
        tmp.writeText(content)
        if (!tmp.renameTo(target)) {
            target.delete()
            check(tmp.renameTo(target)) { "Cannot replace $target" }
        }
    }
}
