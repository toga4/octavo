package dev.clomie.octavo.feature.runs

import dev.clomie.octavo.core.actions.RunEvent
import dev.clomie.octavo.core.actions.RunQuery
import dev.clomie.octavo.core.actions.RunState
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.pick.ActorChoice
import dev.clomie.octavo.core.pick.Choice
import dev.clomie.octavo.core.pick.NameChoice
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
                state?.let { "status" to it.key },
                branch?.let { "branch" to it.name },
                event?.let { "event" to it.key },
                actor?.let { "actor" to it.actor.name },
            ).toMap()

    companion object {
        /** リンクが指す条件 */
        fun of(query: RunQuery) =
            RunFilter(
                query.workflow?.let { Workflow(id = null, name = it, file = it, isActive = true) },
                query.state,
                query.branch?.let(::NameChoice),
                query.event,
                query.actor?.let { ActorChoice(Actor(it, avatarUrl = null, isPerson = !it.endsWith("[bot]"))) },
            )
    }
}

/** ワークフローのファイル 1 つ */
data class Workflow(
    /** リンクから開き、まだ読んでいなければ null */
    val id: Long?,
    /** まだ読んでいなければ、ファイルの名前 */
    val name: String,
    /** `ci.yaml` のような、ファイルの名前 */
    val file: String,
    /** 人が止めたか、長く動きが無いため GitHub が止めたものは false */
    val isActive: Boolean,
) : Choice {
    override val key get() = file

    override fun matches(word: String) = name.contains(word, ignoreCase = true)
}
