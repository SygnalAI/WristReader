package com.sygnalai.wristreader.shared.model

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

open class WristDocFormatException(message: String, cause: Throwable? = null) : Exception(message, cause)

class UnsupportedFormatVersionException(val version: Int) :
    WristDocFormatException("Unsupported WristDoc formatVersion $version")

/** Encodes WristDoc as gzip(JSON UTF-8); decodes with format and version checks. */
object WristDocCodec {
    const val FORMAT_NAME = "wristdoc"
    const val SUPPORTED_FORMAT_VERSION = 1

    private val json = Json {
        classDiscriminator = "t"
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encode(doc: WristDoc): ByteArray {
        val out = ByteArrayOutputStream()
        GZIPOutputStream(out).use { it.write(encodeJson(doc).toByteArray(Charsets.UTF_8)) }
        return out.toByteArray()
    }

    fun decode(bytes: ByteArray): WristDoc {
        val text = try {
            GZIPInputStream(bytes.inputStream()).use { it.readBytes() }.toString(Charsets.UTF_8)
        } catch (e: Exception) {
            throw WristDocFormatException("Payload is not gzip", e)
        }
        return decodeJson(text)
    }

    fun encodeJson(doc: WristDoc): String = json.encodeToString(WristDoc.serializer(), doc)

    fun decodeJson(text: String): WristDoc {
        val obj = try {
            json.parseToJsonElement(text).jsonObject
        } catch (e: Exception) {
            throw WristDocFormatException("Payload is not a JSON object", e)
        }
        val format = obj["format"]?.jsonPrimitive?.content
        if (format != FORMAT_NAME) throw WristDocFormatException("Unexpected format '$format'")
        val version = obj["formatVersion"]?.jsonPrimitive?.intOrNull
            ?: throw WristDocFormatException("Missing formatVersion")
        if (version > SUPPORTED_FORMAT_VERSION) throw UnsupportedFormatVersionException(version)
        return try {
            json.decodeFromJsonElement(WristDoc.serializer(), obj)
        } catch (e: Exception) {
            throw WristDocFormatException("Malformed WristDoc", e)
        }
    }
}
