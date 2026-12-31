package dev.clomie.octavo.feature.history

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.clomie.octavo.core.commit.Commit
import dev.clomie.octavo.core.commit.CommitItemNode
import dev.clomie.octavo.core.commit.CommitRow
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.github.CheckSummary
import dev.clomie.octavo.core.github.FoundPage
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.github.RepositoryNameNode
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.github.RestSearchTarget
import dev.clomie.octavo.core.github.Titled
import dev.clomie.octavo.core.github.commitUrl
import dev.clomie.octavo.core.github.graphql
import dev.clomie.octavo.core.github.searchRest
import dev.clomie.octavo.core.listing.FoundRoute
import dev.clomie.octavo.core.listing.FoundSource
import dev.clomie.octavo.core.listing.FoundViewModel
import dev.clomie.octavo.core.time.LocalDatePattern
import dev.clomie.octavo.core.time.toShortText
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put
import kotlin.time.Clock
import kotlin.time.Instant

/** 検索で見つけたコミット */
data class FoundCommit(
    val id: String,
    val repository: RepositoryRef,
    val commit: Commit,
) : Titled {
    override val url get() = repository.commitUrl(commit.sha)
    override val title get() = commit.title
}

/**
 * コミットの文から探す。
 *
 * コミットは REST でしか探せない。REST の応答は変えた行数を含まないため、履歴と同じ項目を GraphQL で読み直す。
 */
class FoundCommits(
    private val gitHub: GitHubClient,
    private val history: HistoryApi,
) : FoundSource<FoundCommit, CheckSummary> {
    override suspend fun find(
        query: String,
        after: String?,
    ): FoundPage<FoundCommit> {
        val found = gitHub.searchRest<CommitUrlNode>(RestSearchTarget.Commits, query, after)
        val urls = found.nodes.firstPage().map { it.url }
        if (urls.isEmpty()) return FoundPage(Nodes.none(), found.total, found.error)
        val response =
            gitHub.graphql<Map<String, CommitItemNode?>>(queryOf(urls.size)) {
                urls.forEachIndexed { index, url -> put("url$index", url) }
            }
        val commits = urls.withIndex().associate { (index, url) -> url to response.readable["commit$index"] }
        return FoundPage(
            // 読む権限の無いコミットは、null になる
            found.nodes.mapNotNull { node ->
                commits[node.url]?.let { FoundCommit(it.id, node.repository.toRef(), it.toCommit()) }
            },
            found.total,
            found.error ?: response.error,
        ).also { gitHub.titles.remember(it.nodes.firstPage()) }
    }

    override fun idOf(item: FoundCommit) = item.id

    override suspend fun details(
        ids: List<String>,
        known: Set<String>,
        onRead: (Map<String, CheckSummary>) -> Unit,
    ) = onRead(history.checks(ids))

    private fun queryOf(count: Int): String {
        val arguments = (0..<count).joinToString { $$"$url$$it: URI!" }
        val commits =
            (0..<count).joinToString(" ") {
                $$"commit$$it: resource(url: $url$$it) { ... on Commit { $${CommitItemNode.FIELDS} } }"
            }
        return "query($arguments) { $commits }"
    }
}

@Composable
fun FoundCommitsRoute(
    viewModel: FoundViewModel<FoundCommit, CheckSummary>,
    query: String,
    /** 1 つのリポジトリの中を探していれば、その名前を省く */
    hidesRepository: Boolean,
    onOpen: (FoundCommit) -> Unit,
    modifier: Modifier = Modifier,
    now: Instant = Clock.System.now(),
) = FoundRoute(viewModel, query, noun = "commits", Glyph.Commit, modifier) { found, checks ->
    FoundCommitRow(found, checks, hidesRepository, now, onClick = { onOpen(found) })
}

@Composable
internal fun FoundCommitRow(
    found: FoundCommit,
    checks: CheckSummary?,
    hidesRepository: Boolean,
    now: Instant,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) = CommitRow(
    found.commit,
    found.commit.committedAt.toShortText(now, LocalDatePattern.current),
    onClick,
    modifier,
    checks,
    place = "${found.repository}".takeUnless { hidesRepository },
)

@Serializable
private class CommitUrlNode(
    @SerialName("html_url") val url: String,
    val repository: RepositoryNameNode,
)
