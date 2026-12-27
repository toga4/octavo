package dev.clomie.octavo.core.query

import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.label.Label
import kotlinx.datetime.LocalDate

/** 検索欄の入力を助けるために並べる、条件の名前か値 */
data class Suggestion(
    /** 欄に入れる文字 */
    val text: String,
    /** 見せる文字 */
    val label: String = text,
    /** 人か organization の値に付けるアイコン */
    val actor: Actor? = null,
    /** ラベルの値。見た目もラベルと同じにする */
    val tag: Label? = null,
) {
    internal fun matches(word: String) =
        label.contains(word, ignoreCase = true) || text.contains(word, ignoreCase = true)
}

/** 条件の値の候補のうち、GitHub から読むもの */
enum class RemoteValues { People, Organizations, Repositories, Labels, Milestones, Languages, Categories }

/** [scope] の検索欄に [draft] を書いているときの候補。[found] は、GitHub から読んだ値である */
internal fun suggestionsFor(
    draft: QueryDraft,
    scope: QueryScope,
    found: Map<RemoteValues, List<Suggestion>>,
    today: LocalDate,
): List<Suggestion> {
    val qualifier = draft.qualifier ?: return scope.names(draft.word)
    if (!scope.accepts(qualifier)) return emptyList()
    val values = qualifier.fixedValues(scope, today) + found[qualifier.remoteValues(scope)].orEmpty()
    return values.filter { it.matches(draft.word) }.distinctBy { it.text }
}

/** 名前が [word] で始まる条件の後に、`review-requested` の `requested` のように、途中の語が合うものを並べる */
private fun QueryScope.names(word: String): List<Suggestion> =
    Qualifier.entries
        .filter {
            accepts(it) && (it.key.startsWith(word, ignoreCase = true) || it.key.contains("-$word", ignoreCase = true))
        }.sortedBy { !it.key.startsWith(word, ignoreCase = true) }
        .map { Suggestion("${it.key}:") }
