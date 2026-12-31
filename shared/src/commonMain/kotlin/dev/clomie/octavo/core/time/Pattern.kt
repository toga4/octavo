package dev.clomie.octavo.core.time

import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

/**
 * 日付か時刻の書式。記号と、そのまま書く文字を並べる。
 *
 * kotlinx-datetime の `byUnicodePattern` は、月と曜日の名前や午前と午後を書けず、一部を省いて書くこともできない。
 */
sealed interface Pattern {
    val text: String
}

/** 同じ英字の並びか、括弧か、そのほかの文字の並びに分ける */
internal fun tokensOf(pattern: String): List<String> = Token.findAll(pattern).map { it.value }.toList()

/** [symbols] に無い英字を使っていれば、その理由 */
internal fun unknownSymbolIn(
    tokens: List<String>,
    symbols: List<String>,
): String? = tokens.find { Letters.matches(it) && it !in symbols }?.let { "Unknown symbol: $it" }

/** 書式を、入力したままの文で保存する。[read] は、読めない文にも書式を返し、ほかの設定が残るようにする */
internal open class PatternSerializer<P : Pattern>(
    name: String,
    private val read: (String) -> P,
) : KSerializer<P> {
    override val descriptor = PrimitiveSerialDescriptor(name, PrimitiveKind.STRING)

    override fun deserialize(decoder: Decoder): P = read(decoder.decodeString())

    override fun serialize(
        encoder: Encoder,
        value: P,
    ) = encoder.encodeString(value.text)
}

private val Token = Regex("""([A-Za-z])\1*|[\[\]]|[^A-Za-z\[\]]+""")
private val Letters = Regex("[A-Za-z]+")
