package dev.clomie.octavo.feature.summaries

import dev.clomie.octavo.core.pick.NameChoice
import dev.clomie.octavo.core.repository.RepositorySummary

/** リポジトリの一覧を絞る条件と、並べる順 */
data class SummaryFilter(
    val order: SummaryOrder,
    /** 名前と説明にある言葉 */
    val words: String = "",
    val kind: SummaryKind = SummaryKind.All,
    val language: NameChoice? = null,
) {
    internal val isPlain: Boolean get() = words.isBlank() && kind == SummaryKind.All && language == null

    /** [owner] のリポジトリを探す、GitHub の検索の文 */
    internal fun toQuery(owner: String): String {
        // 1 人のリポジトリを並べるため、ほかの人のものを混ぜない
        val own = words.replace(OtherOwner, " ").trim().replace(Spaces, " ")
        val language = language?.let { "language:\"${it.name}\"" }
        return listOf("user:$owner", kind.qualifiers, language.orEmpty(), own, "sort:${order.key}")
            .filter { it.isNotEmpty() }
            .joinToString(" ")
    }

    /** GitHub に絞ってもらえない一覧で、[repository] を残すか */
    internal fun matches(repository: RepositorySummary): Boolean {
        val text = "${repository.ref} ${repository.description.orEmpty()}"
        return kind.contains(repository.traits) &&
            (language == null || language.name == repository.language?.name) &&
            words.split(Spaces).all { text.contains(it, ignoreCase = true) }
    }

    private companion object {
        val OtherOwner = Regex("""(?<!\S)-?(?:repo|org|user):\S+""")
        val Spaces = Regex("""\s+""")
    }
}
