package com.sygnalai.wristreader.phone.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

/** The single stage 1 document kept on the phone. */
@Serializable
data class PrototypeDoc(
    val id: String,
    val title: String,
    val text: String,
    val sentRevision: Long? = null,
    val knownRevision: Long? = null,
    val sentContentHash: Int? = null,
) {
    fun contentHash(): Int = (title + "\u0000" + text).hashCode()

    val modifiedSinceSend: Boolean
        get() = sentContentHash != null && sentContentHash != contentHash()

    /** Current title and text, with the send bookkeeping taken from [sent]. */
    fun withSendBookkeeping(sent: PrototypeDoc): PrototypeDoc =
        copy(sentRevision = sent.sentRevision, knownRevision = sent.knownRevision, sentContentHash = sent.sentContentHash)
}

/** File-backed store with atomic writes. An unreadable file is kept as `<name>.corrupt`, never silently discarded. */
class PhoneDocStore(private val file: File) {
    private val json = Json { ignoreUnknownKeys = true }

    @Synchronized
    fun load(): PrototypeDoc {
        if (file.isFile) {
            try {
                return json.decodeFromString(PrototypeDoc.serializer(), file.readText())
            } catch (e: Exception) {
                file.copyTo(File(file.parentFile, file.name + ".corrupt"), overwrite = true)
            }
        }
        return PrototypeDoc(id = UUID.randomUUID().toString(), title = "", text = "").also(::save)
    }

    @Synchronized
    fun save(doc: PrototypeDoc) {
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(json.encodeToString(PrototypeDoc.serializer(), doc))
        if (!tmp.renameTo(file)) {
            file.delete()
            check(tmp.renameTo(file)) { "Cannot replace $file" }
        }
    }
}
