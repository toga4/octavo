package dev.clomie.octavo.core.reference

import dev.clomie.octavo.core.design.StateLook
import dev.clomie.octavo.core.design.color
import dev.clomie.octavo.core.design.glyph
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.core.github.ItemRef
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.PullState
import dev.clomie.octavo.core.issue.IssueStatus
import dev.clomie.octavo.core.issue.issueStatuses
import dev.clomie.octavo.core.issue.look
import dev.clomie.octavo.core.markdown.MarkdownReference
import dev.clomie.octavo.core.markdown.ReferenceReader
import dev.clomie.octavo.core.markdown.ReferencedItem
import kotlinx.serialization.Serializable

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

    private suspend fun readAtOnce(references: List<MarkdownReference>): Map<MarkdownReference, ReferencedItem> =
        toItems(gitHub.readItems(references, FIELDS))

    private suspend fun toItems(nodes: Map<MarkdownReference, ItemNode>): Map<MarkdownReference, ReferencedItem> {
        val issues = nodes.values.filter { it.issueState != null }.map { it.id }
        val statuses = if (issues.isEmpty()) emptyMap() else gitHub.issueStatuses(issues)
        nodes.forEach { (reference, node) -> gitHub.titles.remember(node.refAt(reference).url, node.title) }
        return nodes.mapValues { (_, node) -> node.toItem(statuses[node.id]) }
    }

    @Serializable
    private class ItemNode(
        val id: String,
        val title: String,
        val issueState: String? = null,
        private val stateReason: String? = null,
        private val pullState: String? = null,
        private val isDraft: Boolean = false,
    ) {
        fun refAt(reference: MarkdownReference): ItemRef {
            val (owner, repo) = reference.repository
            return if (pullState != null) {
                PullRequestRef(owner, repo, reference.number)
            } else {
                IssueRef(owner, repo, reference.number)
            }
        }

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
        const val FIELDS =
            "... on Issue { id title issueState: state stateReason(enableDuplicate: true) } " +
                "... on PullRequest { id title pullState: state isDraft }"
    }
}
