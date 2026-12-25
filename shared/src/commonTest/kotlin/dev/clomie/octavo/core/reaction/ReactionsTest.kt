package dev.clomie.octavo.core.reaction

import kotlin.test.Test
import kotlin.test.assertEquals

class ReactionsTest {
    private val reactions =
        Reactions(
            "a",
            listOf(
                Reaction(ReactionKind.ThumbsUp, 2, isMine = false),
                Reaction(ReactionKind.Rocket, 1, isMine = true),
            ),
            canReact = true,
        )

    @Test
    fun addsMine() {
        assertEquals(
            listOf(
                Reaction(ReactionKind.ThumbsUp, 3, isMine = true),
                Reaction(ReactionKind.Rocket, 1, isMine = true),
            ),
            reactions.set(ReactionKind.ThumbsUp, isOn = true).items,
        )
    }

    /** GitHub の画面と同じ順に並べる */
    @Test
    fun insertsNewKindInOrder() {
        assertEquals(
            listOf(ReactionKind.ThumbsUp, ReactionKind.Heart, ReactionKind.Rocket),
            reactions.set(ReactionKind.Heart, isOn = true).items.map { it.kind },
        )
    }

    @Test
    fun hidesKindNobodyUses() {
        assertEquals(
            listOf(Reaction(ReactionKind.ThumbsUp, 2, isMine = false)),
            reactions.set(ReactionKind.Rocket, isOn = false).items,
        )
    }

    /** 既にその状態なら、数を二重に変えない */
    @Test
    fun ignoresSameState() {
        assertEquals(reactions, reactions.set(ReactionKind.Rocket, isOn = true))
        assertEquals(reactions, reactions.set(ReactionKind.Heart, isOn = false))
    }
}
