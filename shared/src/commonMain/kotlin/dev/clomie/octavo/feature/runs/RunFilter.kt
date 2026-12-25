package dev.clomie.octavo.feature.runs

import dev.clomie.octavo.core.actions.RunState
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.pick.Choice
import dev.clomie.octavo.core.pick.matches

/** Actions の一覧を絞る条件。選んでいない項目は null にし、どれも選ばなければ、すべてを見せる */
data class RunFilter(
    val workflow: Workflow? = null,
    val state: RunState? = null,
    val branch: NameChoice? = null,
    val event: RunEvent? = null,
    val actor: ActorChoice? = null,
) {
    /** REST API に渡す条件。ワークフローは、読む場所を変えて絞る */
    internal val query: Map<String, String>
        get() =
            listOfNotNull(
                state?.let { "status" to it.status },
                branch?.let { "branch" to it.name },
                event?.let { "event" to it.key },
                actor?.let { "actor" to it.actor.name },
            ).toMap()
}

/** ワークフローのファイル 1 つ */
data class Workflow(
    val id: Long,
    val name: String,
    /** `ci.yaml` のような、ファイルの名前 */
    val file: String,
    /** 人が止めたか、長く動きが無いため GitHub が止めたものは false */
    val isActive: Boolean,
) : Choice {
    override val key get() = "$id"

    override fun matches(word: String) = name.contains(word, ignoreCase = true)
}

/** 名前だけで選ぶもの。ブランチと、手動実行の入力欄の値に使う */
data class NameChoice(
    val name: String,
) : Choice {
    override val key get() = name

    override fun matches(word: String) = name.contains(word, ignoreCase = true)
}

/** 絞り込みの候補の、実行した人か bot */
data class ActorChoice(
    val actor: Actor,
    /** GitHub に登録した名前。登録していなければ null */
    val name: String? = null,
) : Choice {
    override val key get() = actor.name

    override fun matches(word: String) = actor.matches(name, word)
}

/** ワークフローを始めたできごとのうち、絞り込みで選べるもの */
enum class RunEvent(
    /** GitHub での名前 */
    internal val key: String,
    internal val label: String = key,
) {
    Push("push"),
    PullRequest("pull_request"),
    Schedule("schedule", "定期"),
    Manual("workflow_dispatch", "手動"),
    Release("release"),
    MergeGroup("merge_group"),
    PullRequestTarget("pull_request_target"),
    WorkflowRun("workflow_run"),
    RepositoryDispatch("repository_dispatch"),
    Issues("issues"),
    IssueComment("issue_comment"),
    ;

    companion object {
        /** 一覧の行に出す言葉。push と PR は、ブランチの名前から分かるため出さない */
        fun wordOf(key: String): String? =
            when (key) {
                Push.key, PullRequest.key -> null
                else -> entries.firstOrNull { it.key == key }?.label ?: key
            }
    }
}

/** REST API の `status` の値 */
private val RunState.status: String
    get() =
        when (this) {
            RunState.Queued -> "queued"
            RunState.Running -> "in_progress"
            RunState.Waiting -> "waiting"
            RunState.Passed -> "success"
            RunState.Failed -> "failure"
            RunState.Cancelled -> "cancelled"
            RunState.Skipped -> "skipped"
        }
