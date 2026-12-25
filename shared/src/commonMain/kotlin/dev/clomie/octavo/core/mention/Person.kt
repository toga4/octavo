package dev.clomie.octavo.core.mention

import dev.clomie.octavo.core.github.Actor

/** メンションできる人 */
data class Person(
    val login: String,
    /** GitHub に登録した名前。登録していなければ null */
    val name: String?,
    val avatarUrl: String?,
    /** PR とのかかわり。かかわりが無ければ null */
    val role: Role? = null,
) {
    val actor: Actor get() = Actor(login, avatarUrl, isPerson = true)

    /** 強いかかわりから順に並べる */
    enum class Role { Author, Reviewer, Participant }

    /** 書きかけの名前 [word] の候補になるか */
    fun matches(word: String): Boolean =
        login.startsWith(word, ignoreCase = true) || name?.contains(word, ignoreCase = true) == true
}

/** [word] の候補を、PR にかかわる人から順に返す */
fun List<Person>.candidatesFor(word: String): List<Person> =
    filter { it.matches(word) }.sortedBy { it.role?.ordinal ?: Person.Role.entries.size }
