package dev.clomie.octavo.core.github

import dev.clomie.octavo.core.actions.RunEvent
import dev.clomie.octavo.core.actions.RunQuery
import dev.clomie.octavo.core.actions.RunState

/** 実行の一覧の URL。アプリの絞り込みで表せない条件が付いていたら、違うものを見せないように null を返す */
internal fun parseRuns(url: String): GitHubLink? {
    val (owner, repo, file, search) = RunsUrl.matchEntire(url)?.destructured ?: return null
    val words = Word.findAll(search.decodeUrl(plusIsSpace = true) ?: return null).map { it.value }.toList()
    val conditions = words.associate { it.substringBefore(':') to it.substringAfter(':', "").removeSurrounding("\"") }
    // 同じ条件を 2 つ付けた URL の意味は、GitHub の文書に無い
    if (conditions.size < words.size) return null
    val workflow = file.decodeUrl() ?: return null
    return conditions.entries
        .fold<_, RunQuery?>(RunQuery(workflow.ifEmpty { null })) { query, (name, value) -> query?.with(name, value) }
        ?.let { GitHubLink.Runs(RepositoryRef(owner, repo), it) }
}

private fun RunQuery.with(
    name: String,
    value: String,
): RunQuery? =
    when (name) {
        "is" -> RunState.entries.firstOrNull { it.key == value }?.let { copy(state = it) }
        "event" -> RunEvent.entries.firstOrNull { it.key == value }?.let { copy(event = it) }
        "branch" -> value.takeIf(BranchName::matches)?.let { copy(branch = it) }
        "actor" -> value.takeIf(Login::matches)?.let { copy(actor = it) }
        else -> null
    }

/** ファイルの名前で指すワークフローだけを受け取る。GitHub が用意したワークフローは、名前では実行を読めない */
private val RunsUrl =
    Regex(
        """https?://(?:www\.)?github\.com/([\w-]+)/([\w.-]+)/actions(?:/workflows/([^/?#]+\.ya?ml))?/?""" +
            """(?:\?query=([^&#]*))?(?:#.*)?""",
        RegexOption.IGNORE_CASE,
    )

/** 空白で区切った 1 つの条件。引用符の中には、空白を含むことがある */
private val Word = Regex("""(?:[^\s"]|"[^"]*")+""")

/** ブランチの名前に使えない文字を含む条件は、1 つのブランチを指していない */
private val BranchName = Regex("""[^\s~^:?*\[\\"]+""")
private val Login = Regex("""[\w-]+(?:\[bot])?""")
