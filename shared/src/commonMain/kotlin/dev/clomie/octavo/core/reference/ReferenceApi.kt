package dev.clomie.octavo.core.reference

import dev.clomie.octavo.core.design.StateLook
import dev.clomie.octavo.core.design.color
import dev.clomie.octavo.core.design.glyph
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.github.PullState
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.github.graphql
import dev.clomie.octavo.core.issue.IssueStatus
import dev.clomie.octavo.core.issue.issueStatuses
import dev.clomie.octavo.core.issue.look
import dev.clomie.octavo.core.markdown.MarkdownReference
import dev.clomie.octavo.core.markdown.ReferenceReader
import dev.clomie.octavo.core.markdown.ReferencedItem
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put

/** 本文が参照する Issue と PR の、題名と状態を読む */
class ReferenceApi(
    private val gitHub: GitHubClient,
) : ReferenceReader {
    /** 題名は飾りなので、失敗しても画面には伝えず、参照を元の文のまま見せる */
    override suspend fun read(references: Set<MarkdownReference>): Map<MarkdownReference, ReferencedItem> =
        try {
            references.chunked(MAX_ITEMS).fold(emptyMap()) { items, chunk -> items + readAtOnce(chunk) }
        } catch (_: GitHubException) {
            emptyMap()
        }

    private suspend fun readAtOnce(references: List<MarkdownReference>): Map<MarkdownReference, ReferencedItem> {
        val repositories = references.map { it.repository }.distinct()
        val query = queryFor(repositories.map { at -> references.filter { it.repository == at }.map { it.number } })
        // 消えたものと、見る権限の無いものは null になる
        val data =
            gitHub
                .graphql<Map<String, Map<String, ItemNode?>?>>(query) {
                    repositories.forEachIndexed { index, (owner, name) ->
                        put("owner$index", owner)
                        put("name$index", name)
                    }
                }.readable
        return toItems(references.associateWith { data[aliasOf(repositories, it.repository)]?.get("item${it.number}") })
    }

    private suspend fun toItems(nodes: Map<MarkdownReference, ItemNode?>): Map<MarkdownReference, ReferencedItem> {
        val issues = nodes.values.mapNotNull { node -> node?.id?.takeIf { node.issueState != null } }
        val statuses = if (issues.isEmpty()) emptyMap() else gitHub.issueStatuses(issues)
        return buildMap {
            for ((reference, node) in nodes) if (node != null) put(reference, node.toItem(statuses[node.id]))
        }
    }

    private fun aliasOf(
        repositories: List<RepositoryRef>,
        repository: RepositoryRef,
    ) = "repository${repositories.indexOf(repository)}"

    /** [numbers] は、リポジトリごとの番号の一覧 */
    private fun queryFor(numbers: List<List<Int>>): String {
        val variables = numbers.indices.joinToString { "\$owner$it: String!, \$name$it: String!" }
        val repositories =
            numbers.withIndex().joinToString("\n") { (index, items) ->
                val fields = items.joinToString(" ") { "item$it: issueOrPullRequest(number: $it) { ...Item }" }
                "repository$index: repository(owner: \$owner$index, name: \$name$index) { $fields }"
            }
        return "query($variables) {\n$repositories\n}\n$ITEM"
    }

    @Serializable
    private class ItemNode(
        val id: String,
        private val title: String,
        val issueState: String? = null,
        private val stateReason: String? = null,
        private val pullState: String? = null,
        private val isDraft: Boolean = false,
    ) {
        /** [status] は、Issue の細かい状態。読めなければ、開いているか閉じているかだけで見せる */
        fun toItem(status: IssueStatus?): ReferencedItem {
            if (pullState != null) {
                val state = PullState.of(pullState, isDraft)
                return ReferencedItem(title) { StateLook(state.name, state.glyph, state.color(it)) }
            }
            return ReferencedItem(title, (status ?: IssueStatus.of(issueState.orEmpty(), stateReason))::look)
        }
    }

    private companion object {
        /** 1 度の問い合わせで読む数。長い一覧を持つ本文でも、GitHub が断らない大きさにする */
        const val MAX_ITEMS = 50

        /** Issue と PR の `state` は型が違い、同じ名前では問い合わせられない */
        const val ITEM = """
            fragment Item on IssueOrPullRequest {
              ... on Issue { id title issueState: state stateReason(enableDuplicate: true) }
              ... on PullRequest { id title pullState: state isDraft }
            }
        """
    }
}
