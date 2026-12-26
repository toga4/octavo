package dev.clomie.octavo.core.reaction

import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.mutate
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put

/** GitHub で付けられるリアクション。GitHub の画面と同じ順に並べる */
enum class ReactionKind(
    internal val content: String,
    val emoji: String,
) {
    ThumbsUp("THUMBS_UP", "👍"),
    ThumbsDown("THUMBS_DOWN", "👎"),
    Laugh("LAUGH", "😄"),
    Hooray("HOORAY", "🎉"),
    Confused("CONFUSED", "😕"),
    Heart("HEART", "❤️"),
    Rocket("ROCKET", "🚀"),
    Eyes("EYES", "👀"),
}

data class Reaction(
    val kind: ReactionKind,
    val count: Int,
    /** 自分も付けている */
    val isMine: Boolean,
)

/** PR の本文かコメント [subjectId] に付いているリアクション。付いていない種類は含めない */
data class Reactions(
    val subjectId: String,
    val items: List<Reaction>,
    val canReact: Boolean,
    /** 付けられる種類。GitHub は、Release に 👎 と 😕 を付けさせない */
    val choices: List<ReactionKind> = ReactionKind.entries,
) {
    fun isMine(kind: ReactionKind): Boolean = items.any { it.kind == kind && it.isMine }

    /** 自分の [kind] を付けるか、外す */
    fun set(
        kind: ReactionKind,
        isOn: Boolean,
    ): Reactions {
        if (isMine(kind) == isOn) return this
        val count = items.find { it.kind == kind }?.count ?: 0
        val changed = Reaction(kind, if (isOn) count + 1 else count - 1, isOn)
        return copy(
            items = (items.filter { it.kind != kind } + changed).filter { it.count > 0 }.sortedBy { it.kind },
        )
    }
}

suspend fun GitHubClient.setReaction(
    subjectId: String,
    kind: ReactionKind,
    isOn: Boolean,
) = mutate(if (isOn) "addReaction" else "removeReaction") {
    put("subjectId", subjectId)
    put("content", kind.content)
}

/** GraphQL の Reactable が返すリアクションの 1 種類。問い合わせには [FIELDS] を使う */
@Serializable
class ReactionGroupNode(
    private val content: String,
    private val viewerHasReacted: Boolean,
    private val reactors: Count,
) {
    /** アプリの知らない種類なら null */
    private val kind: ReactionKind? get() = ReactionKind.entries.find { it.content == content }

    private fun toReaction(): Reaction? = kind?.let { Reaction(it, reactors.totalCount, viewerHasReacted) }

    @Serializable
    class Count(
        val totalCount: Int,
    )

    companion object {
        const val FIELDS = "viewerCanReact reactionGroups { content viewerHasReacted reactors { totalCount } }"

        fun toReactions(
            subjectId: String,
            canReact: Boolean,
            groups: List<ReactionGroupNode>?,
        ) = Reactions(
            subjectId,
            groups
                .orEmpty()
                .mapNotNull { it.toReaction() }
                .filter { it.count > 0 }
                .sortedBy { it.kind },
            canReact,
            // GitHub は、だれも付けていない種類も返す
            choices = groups?.mapNotNull { it.kind }?.sorted() ?: ReactionKind.entries,
        )
    }
}
