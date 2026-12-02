package com.sygnalai.wristreader.shared.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Compiled document as sent from the phone to the watch (spec §8, format v1). */
@Serializable
data class WristDoc(
    val format: String = WristDocCodec.FORMAT_NAME,
    val formatVersion: Int = WristDocCodec.SUPPORTED_FORMAT_VERSION,
    val id: String,
    val revision: Long,
    val metricsVersion: Int,
    val title: String,
    /** ISO-8601 UTC timestamp. */
    val sentAt: String,
    val blocks: List<Block>,
    val svgs: Map<String, String> = emptyMap(),
)

@Serializable
sealed interface Block {
    @Serializable
    @SerialName("p")
    data class Paragraph(val inl: List<Inline>) : Block
}

@Serializable
sealed interface Inline {
    @Serializable
    @SerialName("txt")
    data class Text(val s: String, val b: Boolean = false, val i: Boolean = false) : Inline
}
