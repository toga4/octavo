package dev.clomie.octavo.core.diff

import kotlinx.serialization.Serializable
import okio.ByteString.Companion.encodeUtf8

/** 差分の URL の `#diff-` の後ろ。差分の中の、1 つのファイルか、続く行を指す */
@Serializable
data class DiffAnchor(
    /** パスの SHA-256。パスは URL に無いため、差分を読んでから、どのファイルかを決める */
    val pathHash: String,
    /** 指している初めの行。ファイルを指していれば null */
    val first: Line? = null,
    /** 指している最後の行。1 行だけなら [first] と同じ */
    val last: Line? = first,
) {
    @Serializable
    data class Line(
        val side: DiffSide,
        val number: Int,
    )

    fun isOf(path: String): Boolean = path.encodeUtf8().sha256().hex() == pathHash

    companion object {
        private val Name = Regex("""diff-([0-9a-f]{64})(?:([LR]\d+)(?:-([LR]\d+))?)?""")

        /** [url] が、差分の中の場所を指していなければ null */
        fun of(url: String): DiffAnchor? {
            val (hash, first, last) = Name.matchEntire(url.substringAfter('#', ""))?.destructured ?: return null
            val line = lineOf(first)
            return DiffAnchor(hash, line, lineOf(last) ?: line)
        }

        private fun lineOf(name: String): Line? {
            val side = if (name.startsWith('L')) DiffSide.Before else DiffSide.After
            return name.drop(1).toIntOrNull()?.let { Line(side, it) }
        }
    }
}
