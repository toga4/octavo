package dev.clomie.octavo.core.github

import kotlinx.serialization.Serializable

/**
 * PR・Issue・Discussion の URL の `#` の後ろ。画面の中の、1 つの文か出来事を指す。
 *
 * コメント・レビュー・参照の [name] は、GraphQL の `url` の `#` の後ろと同じである。
 */
@Serializable
data class ItemAnchor(
    val name: String,
) {
    /** 出来事の番号。GraphQL が返さない番号のため、REST API で ID を引いてから探す。番号で指していなければ null */
    val event: Long? get() = name.substringAfter(EVENT, "").toLongOrNull()

    /** コミットの番号。先頭だけのことがある。コミットを指していなければ null */
    val commit: String? get() = Commit.matchEntire(name)?.groupValues?.get(1)

    /** [names] で指せる出来事を指しているか */
    fun isIn(names: Set<String>): Boolean = commit?.let { sha -> names.any { it.startsWith(sha) } } ?: (name in names)

    companion object {
        private const val EVENT = "event-"
        private val Commit = Regex("""(?:commits-pushed|ref-commit)-([0-9a-f]{7,40})""")
        private val Numbered =
            Regex(
                """(?:issuecomment-|pullrequestreview-|discussion_r|discussioncomment-|""" +
                    """event-|ref-issue-|ref-pullrequest-)\d+""",
            )

        /** 差分の画面の URL は、行へのコメントを短い名前で指す */
        private val Short = Regex("""r\d+""")

        /** [url] の `#` の後ろ。無ければ null */
        fun nameIn(url: String): String? = url.substringAfter('#', "").ifEmpty { null }

        /** [url] が、文か出来事を指していなければ null */
        fun of(url: String): ItemAnchor? {
            val name = nameIn(url) ?: return null
            return when {
                Short.matches(name) -> ItemAnchor("discussion_$name")
                Numbered.matches(name) || Commit.matches(name) -> ItemAnchor(name)
                else -> null
            }
        }
    }
}
