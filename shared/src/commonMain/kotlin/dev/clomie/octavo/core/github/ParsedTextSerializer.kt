package dev.clomie.octavo.core.github

import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

/**
 * GitHub の応答の中の文を、応答を読むときに [parse] で組み立てる。
 *
 * 文字のまま受け取って後から組み立てると、画面を描くスレッドで動き、長い文で画面が引っかかる。
 */
open class ParsedTextSerializer<T>(
    name: String,
    private val parse: (String) -> T,
) : KSerializer<T> {
    override val descriptor = PrimitiveSerialDescriptor(name, PrimitiveKind.STRING)

    override fun deserialize(decoder: Decoder): T = parse(decoder.decodeString())

    override fun serialize(
        encoder: Encoder,
        value: T,
    ) = throw UnsupportedOperationException()
}
