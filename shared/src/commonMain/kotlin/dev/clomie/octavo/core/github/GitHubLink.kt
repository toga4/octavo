package dev.clomie.octavo.core.github

/** アプリに渡された URL の開き先 */
sealed interface GitHubLink {
    data class Pull(
        val ref: PullRequestRef,
    ) : GitHubLink

    /** アプリに対応する画面が無い URL */
    data class Unsupported(
        val url: String,
    ) : GitHubLink

    companion object {
        /**
         * [text] が含む URL の開き先を返す。URL が無ければ null を返す。
         *
         * 共有メニューから渡される文は、URL の前後に題名などを含むことがある。
         */
        fun find(text: String): GitHubLink? {
            val urls = Url.findAll(text).map { it.value.trimEnd { char -> char in PUNCTUATION } }.toList()
            return urls.firstNotNullOfOrNull(::parse) ?: urls.firstOrNull()?.let(::Unsupported)
        }

        private fun parse(url: String): GitHubLink? {
            val (owner, repo, number) = PullUrl.matchEntire(url)?.destructured ?: return null
            // Int に収まらない番号の PR は無い
            return number.toIntOrNull()?.let { Pull(PullRequestRef(owner, repo, it)) }
        }

        /** URL のすぐ後ろに書いた、文の区切り */
        private const val PUNCTUATION = ".,;:!?"

        private val Url = Regex("""https?://[^\s<>"'`)\]、。」]+""")
        private val PullUrl =
            Regex(
                """https?://(?:www\.)?github\.com/([\w-]+)/([\w.-]+)/pull/(\d+)/?(?:[?#].*)?""",
                RegexOption.IGNORE_CASE,
            )
    }
}
