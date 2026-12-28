package dev.clomie.octavo.core.timeline

import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.markdown.MarkdownReference
import dev.clomie.octavo.core.reference.readItems
import dev.clomie.octavo.core.text.takeWhole
import kotlinx.serialization.Serializable
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/** PR か Issue に起きた、通知が届くこと */
data class LatestEvent(
    val actor: Actor?,
    /** 起きたこと。文を書いただけなら null */
    val change: Change?,
    /** 書いた文を 1 行にしたもの */
    val text: String?,
) {
    /** 起きたことと書いた文を、1 行で表す。起こした人は含まない */
    fun describe(): String {
        val value = change?.value.takeIf { change?.kind?.isCommit == false }
        val people = change?.people.orEmpty().map { it.name }
        return (listOfNotNull(change?.kind?.text, value) + people + listOfNotNull(text)).joinToString(" ")
    }
}

/** 通知が届くまでに、PR と Issue に最後に起きたことを読む */
class LatestApi(
    private val gitHub: GitHubClient,
) {
    /**
     * [notified] の PR と Issue ごとに、通知が届いた日時までに起きた、最後のことを読む。見つからなければ、結果に含めない。
     *
     * GitHub は、何が起きて通知が届いたかを返さない。そのため、日時から推し量る。
     */
    suspend fun read(notified: Map<MarkdownReference, Instant>): Map<MarkdownReference, LatestEvent> =
        buildMap {
            for ((reference, item) in gitHub.readItems<ItemNode>(notified.keys, FIELDS)) {
                item.latestUntil(notified.getValue(reference) + Delay)?.let { put(reference, it) }
            }
        }

    @Serializable
    private class ItemNode(
        private val timelineItems: Nodes<ActivityNode>,
    ) {
        /** 文の無いレビューのように、見せるものの無い出来事は飛ばす */
        fun latestUntil(limit: Instant): LatestEvent? =
            timelineItems
                .firstPage()
                .withoutClosingByMerge()
                .filter { node -> node.at?.let { it <= limit } == true }
                .asReversed()
                .firstNotNullOfOrNull { it.toLatest() }

        private fun ActivityNode.toLatest(): LatestEvent? {
            val written = text?.ifBlank { null } ?: remarks?.firstPage()?.firstOrNull()?.text
            val change = Types[type]?.read(this)
            if (written == null && change == null) return null
            return LatestEvent(author, change, written?.toLine())
        }

        private fun String.toLine() = trim().replace(Blanks, " ").takeWhole(MAX_LENGTH)
    }

    private companion object {
        /** 通知の日時は、起きた日時より少し前のことがある */
        val Delay = 1.minutes

        /** 1 行に収まらない長さ。長いコメントを、画面の状態に残さない */
        const val MAX_LENGTH = 200
        val Blanks = Regex("\\s+")

        private val InPull = ActivityType.Written + (ActivityType.Shared + ActivityType.PullOnly).notifying()
        private val InIssue = ActivityType.Written.take(1) + (ActivityType.Shared + ActivityType.IssueOnly).notifying()
        val Types = (InIssue + InPull).associateBy { it.name }
        val FIELDS = "... on Issue { ${InIssue.query()} } ... on PullRequest { ${InPull.query()} }"

        private fun List<ActivityType>.notifying() = filter { it.name in ActivityType.Notifying }

        /** 通知の後に起きたことや、見せるものの無い出来事を飛ばせるように、最後の 1 件より多く読む */
        private fun List<ActivityType>.query() =
            "timelineItems(last: 5, itemTypes: [${joinToString { it.filter }}]) { " +
                "${Nodes.PAGE_INFO_FROM_LAST} nodes { __typename ${joinToString(" ") { it.selection }} } }"
    }
}
