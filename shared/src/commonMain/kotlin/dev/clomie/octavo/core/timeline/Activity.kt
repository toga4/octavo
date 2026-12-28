package dev.clomie.octavo.core.timeline

import dev.clomie.octavo.core.design.OctavoColors
import dev.clomie.octavo.core.design.StateLook
import dev.clomie.octavo.core.design.color
import dev.clomie.octavo.core.design.glyph
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.core.github.ItemRef
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.PullState
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.issue.IssueStatus
import dev.clomie.octavo.core.issue.look
import dev.clomie.octavo.core.label.Label
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

/** PR か Issue に起きた、コメント以外の出来事 */
data class Activity(
    val id: String,
    val at: Instant,
    /** 起こした人。GitHub が名前を返さなければ null */
    val actor: Actor?,
    /** 起きたこと。続けて行った同じ種類の操作は 1 つの出来事にまとめるため、複数になることがある */
    val changes: List<Change>,
    /** リンクがこの出来事を指すときの名前。まとめた出来事では、まとめる前のものをすべて持つ */
    val names: Set<String> = setOf(id),
) {
    /** 同じ人が続けて行った同じ種類の操作なら、[next] とまとめる。まとめられなければ null */
    internal fun joinedWith(next: Activity): Activity? {
        val group = changes.first().kind.group ?: return null
        val isSame =
            next.actor == actor && next.changes
                .first()
                .kind.group == group && next.at - at < JoinedWithin
        if (!isSame) return null
        val all = next.changes.fold(changes) { all, change -> all.add(change) }
        return copy(at = next.at, changes = all, names = names + next.names)
    }

    private companion object {
        /** これより間を空けた操作は、別の出来事として見せる */
        val JoinedWithin = 1.hours
    }
}

/** 1 つの出来事で起きたこと。[kind] の種類に合う項目だけが入る */
data class Change(
    val kind: ActivityKind,
    /** 変わる前の値 */
    val before: String? = null,
    /** 対象の名前。値が変わったときは、変わった後の値 */
    val value: String? = null,
    val labels: List<Label> = emptyList(),
    val people: List<Actor> = emptyList(),
    val items: List<RelatedItem> = emptyList(),
    val commit: RelatedCommit? = null,
    /** force push の前と後。GitHub がどちらかのコミットを返さなければ null */
    val push: RelatedPush? = null,
) {
    /** この出来事から開く、コードの変更 */
    internal val code: RelatedCode? get() = commit ?: push
}

/** 同じ種類の変更は、対象を 1 つに並べる */
private fun List<Change>.add(change: Change): List<Change> {
    if (none { it.kind == change.kind }) return this + change
    return map {
        if (it.kind != change.kind) return@map it
        it.copy(labels = it.labels + change.labels, people = it.people + change.people, items = it.items + change.items)
    }
}

/** 出来事が指す、コードの変更 */
sealed interface RelatedCode

/** 出来事が指すコミット */
data class RelatedCommit(
    val sha: String,
    /** この PR に入っているコミットなら null */
    val repository: RepositoryRef?,
) : RelatedCode

/** force push の前と後のコミット */
data class RelatedPush(
    val before: String,
    val after: String,
    /** PR の base への force push */
    val isBase: Boolean,
) : RelatedCode

/** 出来事が指す、別の PR か Issue */
sealed interface RelatedItem {
    val ref: ItemRef
    val title: String

    fun look(colors: OctavoColors): StateLook

    data class Pull(
        override val ref: PullRequestRef,
        override val title: String,
        val state: PullState,
    ) : RelatedItem {
        override fun look(colors: OctavoColors) = StateLook(state.name, state.glyph, state.color(colors))
    }

    data class Issue(
        override val ref: IssueRef,
        override val title: String,
        val status: IssueStatus,
    ) : RelatedItem {
        override fun look(colors: OctavoColors) = status.look(colors)
    }
}
