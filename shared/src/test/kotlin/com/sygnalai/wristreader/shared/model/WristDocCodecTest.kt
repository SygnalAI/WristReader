package com.sygnalai.wristreader.shared.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream

class WristDocCodecTest {

    private fun doc(blocks: List<Block> = listOf(Block.Paragraph(listOf(Inline.Text("Ahoj, světe! Привет!"))))) = WristDoc(
        id = "6f1c0000-0000-0000-0000-000000000001",
        revision = 1_764_684_000_000,
        metricsVersion = 42,
        title = "Интегралы",
        sentAt = "2026-12-02T14:00:00Z",
        blocks = blocks,
    )

    private fun gzip(s: String): ByteArray {
        val out = ByteArrayOutputStream()
        GZIPOutputStream(out).use { it.write(s.toByteArray(Charsets.UTF_8)) }
        return out.toByteArray()
    }

    @Test fun roundTrip_preservesEverything() {
        val d = doc()
        assertEquals(d, WristDocCodec.decode(WristDocCodec.encode(d)))
    }

    @Test fun roundTrip_largeMixedScriptText() {
        val sentence = "Příliš žluťoučký kůň úpěl ďábelské ódy. Съешь же ещё этих мягких французских булок. "
        val paragraphs = (1..1200).map { Block.Paragraph(listOf(Inline.Text(sentence.repeat(10)))) }
        val d = doc(paragraphs)
        val bytes = WristDocCodec.encode(d)
        assertEquals(d, WristDocCodec.decode(bytes))
        assertTrue(WristDocCodec.encodeJson(d).length > 1_000_000)
    }

    @Test fun encode_usesTypeDiscriminatorT() {
        val json = WristDocCodec.encodeJson(doc())
        assertTrue(json, json.contains("\"t\":\"p\""))
        assertTrue(json, json.contains("\"t\":\"txt\""))
    }

    @Test fun decode_notGzip_throwsFormatException() {
        assertThrows(WristDocFormatException::class.java) { WristDocCodec.decode("hello".toByteArray()) }
    }

    @Test fun decode_wrongFormatName_throwsFormatException() {
        val json = WristDocCodec.encodeJson(doc()).replace("\"format\":\"wristdoc\"", "\"format\":\"other\"")
        assertThrows(WristDocFormatException::class.java) { WristDocCodec.decode(gzip(json)) }
    }

    @Test fun decode_newerFormatVersion_throwsUnsupported() {
        val json = WristDocCodec.encodeJson(doc()).replace("\"formatVersion\":1", "\"formatVersion\":2")
        val e = assertThrows(UnsupportedFormatVersionException::class.java) { WristDocCodec.decode(gzip(json)) }
        assertEquals(2, e.version)
    }
}
