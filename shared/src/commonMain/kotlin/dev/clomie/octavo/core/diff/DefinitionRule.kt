package dev.clomie.octavo.core.diff

/**
 * 名前を定義する書き方。
 *
 * 言語の構文を解析せず、名前の直前の文字を [before] に、直後の文字を [after] に合わせる。
 * [before] の 1 つ目のグループが [notTypes] にあれば、定義とみなさない。型の名前の位置に、`return` などがあるときに使う。
 */
internal class DefinitionRule(
    before: String,
    after: String = "",
    private val notTypes: Set<String> = emptySet(),
    option: Set<RegexOption> = emptySet(),
) {
    private val before = Regex("(?:$before)$", option)
    private val after = Regex("^(?:$after)")

    fun matches(
        before: String,
        after: String,
    ): Boolean {
        val found = this.before.find(before) ?: return false
        return found.groupValues.getOrNull(1) !in notTypes && this.after.containsMatchIn(after)
    }
}
