package dev.clomie.octavo.core.pick

/** 名前だけで選ぶもの。ブランチや、プログラミング言語に使う */
data class NameChoice(
    val name: String,
) : Choice {
    override val key get() = name

    override fun matches(word: String) = name.contains(word, ignoreCase = true)
}
