package dev.clomie.octavo.feature.pull

import dev.clomie.octavo.core.artifact.ItemArtifact
import dev.clomie.octavo.core.artifact.ItemArtifactApi
import dev.clomie.octavo.core.attribute.Attributes
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.CheckSummary
import dev.clomie.octavo.core.github.EditableBody
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.PartialCount
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.PullState
import dev.clomie.octavo.core.github.Reviewer
import dev.clomie.octavo.core.github.mutate
import dev.clomie.octavo.core.github.toggleTask
import dev.clomie.octavo.core.item.ItemControls
import dev.clomie.octavo.core.markdown.MarkdownBlock
import dev.clomie.octavo.core.markdown.MarkdownTask
import dev.clomie.octavo.core.project.ItemProjects
import dev.clomie.octavo.core.project.ProjectItemApi
import dev.clomie.octavo.core.reaction.ReactionKind
import dev.clomie.octavo.core.reaction.Reactions
import dev.clomie.octavo.core.reaction.setReaction
import dev.clomie.octavo.core.relation.RelatedIssue
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put
import kotlin.time.Instant

data class Pull(
    val id: String,
    val ref: PullRequestRef,
    val title: String,
    val body: List<MarkdownBlock>,
    val reactions: Reactions,
    val state: PullState,
    val author: Actor,
    val createdAt: Instant,
    val head: String,
    val base: String,
    val canSetBase: Boolean = false,
    val headBranch: HeadBranch,
    val additions: Int,
    val deletions: Int,
    val changedFiles: Int,
    val checks: CheckSummary,
    val reviewers: List<Reviewer>,
    /** レビューの承認が要らないときは null */
    val isReviewSatisfied: Boolean?,
    val unresolvedThreads: PartialCount,
    val commits: Int,
    val attributes: Attributes,
    val projects: ItemProjects = ItemProjects(),
    /** マージすると閉じる Issue */
    val closingIssues: List<RelatedIssue> = emptyList(),
    val artifacts: List<ItemArtifact> = emptyList(),
    val canSetClosingIssues: Boolean = false,
    val controls: ItemControls = ItemControls(),
    /** 変更を取り消す PR を作れる */
    val canRevert: Boolean = false,
    val canUpdate: Boolean,
    val canSetReviewers: Boolean = false,
    /** 自分が作った PR */
    val isMine: Boolean,
    /** 自分が書き始めて、まだ送っていないレビューがある */
    val hasPendingReview: Boolean = false,
    /** 先端のコミット */
    val headCommit: String,
    /** マージのボタンを見せないときは null。Open でない PR と、書き込み権限の無いリポジトリの PR には見せない */
    val merge: MergeStatus? = null,
    /** base のブランチの更新を、ルールが禁止している */
    val isBaseFrozen: Boolean = false,
    /** ほかの PR に重ねていなければ null */
    val stack: PullStack? = null,
    /** 読めない項目があったときの、GitHub の説明 */
    val error: String? = null,
) {
    /** マージも閉じてもいない */
    val isOpen: Boolean get() = state == PullState.Draft || state == PullState.Open

    /** マージの結果が入るブランチ。stack の上にある PR では、[base] ではなく、一番下の PR のマージ先になる */
    val mergeBase: String get() = stack?.base ?: base

    /** 本文を変えられないときは null */
    val editableBody: EditableBody? get() = if (canUpdate) EditableBody(EditableBody.Kind.Pull, id) else null
}

/** PR の状態の変更 */
enum class PullChange(
    internal val mutation: String,
) {
    Ready("markPullRequestReadyForReview"),
    ConvertToDraft("convertPullRequestToDraft"),
    Close("closePullRequest"),
    Reopen("reopenPullRequest"),
}

val PullState.changes: List<PullChange>
    get() =
        when (this) {
            PullState.Draft -> listOf(PullChange.Ready, PullChange.Close)
            PullState.Open -> listOf(PullChange.ConvertToDraft, PullChange.Close)
            PullState.Closed -> listOf(PullChange.Reopen)
            PullState.Merged -> emptyList()
        }

class PullApi(
    private val gitHub: GitHubClient,
) {
    private val projects = ProjectItemApi(gitHub)
    private val artifacts = ItemArtifactApi(gitHub)
    private val reader = PullReader(gitHub)

    suspend fun load(ref: PullRequestRef): Pull =
        coroutineScope {
            val shownProjects = async { projects.load(ref) }
            val shownArtifacts = async { artifacts.list(ref) }
            reader
                .read(ref)
                .copy(projects = shownProjects.await(), artifacts = shownArtifacts.await())
                .also { gitHub.titles.remember(ref.url, it.title) }
        }

    /** 一覧などで読んだ、[ref] の題名 */
    fun knownTitle(ref: PullRequestRef): String? = gitHub.titles[ref.url]

    /** [pull] をマージする。[bypassesRules] が false なら、利用者が bypass できるルールでも、GitHub がマージを止める */
    suspend fun merge(
        pull: Pull,
        method: MergeMethod?,
        bypassesRules: Boolean,
    ) = gitHub.merge(pull.ref, pull.headCommit, method, bypassesRules)

    /**
     * 条件がそろったときに GitHub が [pull] を [method] でマージするように、予約するか、予約を取り消す。
     *
     * 画面に見せていたコミットの後に push があれば、GitHub は予約を断る。
     */
    suspend fun setAutoMerge(
        pull: Pull,
        isOn: Boolean,
        method: MergeMethod?,
    ) = gitHub.mutate(if (isOn) "enablePullRequestAutoMerge" else "disablePullRequestAutoMerge") {
        put("pullRequestId", pull.id)
        if (isOn) {
            put("expectedHeadOid", pull.headCommit)
            if (method != null) put("mergeMethod", method.name.uppercase())
        }
    }

    suspend fun changeState(
        change: PullChange,
        pull: Pull,
    ) = gitHub.mutate(change.mutation) { put("pullRequestId", pull.id) }

    /** マージした [pull] の変更を取り消す PR を作る */
    suspend fun revert(pull: Pull): PullRequestRef {
        val created =
            gitHub.mutate<RevertNode>("revertPullRequest", "revertPullRequest { number }") {
                put("pullRequestId", pull.id)
            }
        return pull.ref.copy(number = created.revertPullRequest.number)
    }

    suspend fun setReaction(
        pull: Pull,
        kind: ReactionKind,
        isOn: Boolean,
    ) = gitHub.setReaction(pull.id, kind, isOn)

    /** [body] の、画面に見せていた [shown] の [index] 番目のチェックボックスを切り替える */
    suspend fun toggleTask(
        body: EditableBody,
        shown: List<MarkdownTask>,
        index: Int,
    ) = gitHub.toggleTask(body, shown, index)
}

@Serializable
private class RevertNode(
    val revertPullRequest: NumberNode,
)

@Serializable
private class NumberNode(
    val number: Int,
)
