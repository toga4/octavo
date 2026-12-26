package dev.clomie.octavo.core.pick

import dev.clomie.octavo.core.github.Actor

/** 一覧を絞る候補の、人か bot */
data class ActorChoice(
    val actor: Actor,
    /** GitHub に登録した名前。登録していなければ null */
    val name: String? = null,
) : Choice {
    override val key get() = actor.name

    override fun matches(word: String) = actor.matches(name, word)
}
