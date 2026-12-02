package com.sygnalai.wristreader.wear.library

import com.sygnalai.wristreader.shared.model.WristDoc
import com.sygnalai.wristreader.shared.model.WristDocCodec
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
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
    private val tombstonesFile = File(rootDir, "tombstones.json")
    private val indexSerializer = ListSerializer(LibraryEntry.serializer())
    private val tombstonesSerializer = MapSerializer(String.serializer(), Long.serializer())
    private val json = Json { ignoreUnknownKeys = true }
    private var entries: MutableMap<String, LibraryEntry> = loadIndex()

    /** Spec §9: revision of each document deleted on the watch, so the same version is never accepted again. */
    private val tombstones: MutableMap<String, Long> = loadTombstones()

    @Synchronized
    fun save(doc: WristDoc) {
        docsDir.mkdirs()
        writeAtomically(docFile(doc.id), WristDocCodec.encodeJson(doc))
        entries[doc.id] = LibraryEntry(doc.id, doc.title, doc.revision, lastOpenedAt = clock())
        writeIndex()
        if (tombstones.remove(doc.id) != null) writeTombstones()
    }

    /**
     * Deletes the document from the watch only and leaves a tombstone with its revision.
     * The tombstone is written first: a crash halfway leaves a visible document that can be deleted again,
     * never a deleted one that comes back. Returns the deleted revision, or null if the id is unknown.
     */
    @Synchronized
    fun delete(id: String): Long? {
        val entry = entries[id] ?: return null
        tombstones[id] = maxOf(entry.revision, tombstones[id] ?: Long.MIN_VALUE)
        writeTombstones()
        docFile(id).delete()
        entries.remove(id)
        writeIndex()
        return entry.revision
    }

    @Synchronized
    fun tombstoneRevision(id: String): Long? = tombstones[id]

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

    private fun writeTombstones() {
        rootDir.mkdirs()
        writeAtomically(tombstonesFile, json.encodeToString(tombstonesSerializer, tombstones))
    }

    /** An unreadable tombstone file counts as empty: at worst a deleted version reappears, no document is lost. */
    private fun loadTombstones(): MutableMap<String, Long> = try {
        if (tombstonesFile.isFile) json.decodeFromString(tombstonesSerializer, tombstonesFile.readText()).toMutableMap()
        else mutableMapOf()
    } catch (e: Exception) {
        mutableMapOf()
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
