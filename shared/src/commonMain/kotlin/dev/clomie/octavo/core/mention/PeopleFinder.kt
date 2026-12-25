package dev.clomie.octavo.core.mention

import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.github.ItemRef
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

/**
 * メンションの候補を探し、見つけた人をすべて [onFound] に渡す。
 *
 * PR か Issue にかかわる人を [related] で 1 回だけ読む。ほかの人は、入力が止まるのを待ってから、書きかけの名前を [search] に渡して探す。
 * 候補が出なくても文は書けるため、GitHub の失敗は見せず、次に名前を書いたときに読み直す。
 */
class PeopleFinder(
    private val related: suspend () -> List<Person>,
    private val search: suspend (word: String) -> List<Person>,
    private val scope: CoroutineScope,
    private val onFound: (List<Person>) -> Unit,
) {
    constructor(
        ref: ItemRef,
        api: PeopleApi,
        scope: CoroutineScope,
        onFound: (List<Person>) -> Unit,
    ) : this({ api.related(ref) }, { api.search(ref.repository, it) }, scope, onFound)

    private var knownRelated: List<Person>? = null
    private val others = mutableMapOf<String, Person>()
    private val searched = mutableSetOf<String>()
    private var finding: Job? = null

    /** 名前が [word] に合う人を探す。前に始めた、まだ終わっていない検索はやめる */
    fun find(word: String) {
        finding?.cancel()
        finding =
            scope.launch {
                try {
                    if (knownRelated == null) show { knownRelated = related() }
                    if (word in searched) return@launch
                    delay(TYPING_PAUSE)
                    val found = search(word)
                    show { others += found.associateBy { it.login } }
                    searched += word
                } catch (_: GitHubException) {
                    return@launch
                }
            }
    }

    private suspend fun show(add: suspend () -> Unit) {
        add()
        val known = knownRelated.orEmpty()
        onFound(known + (others - known.map { it.login }.toSet()).values)
    }

    private companion object {
        val TYPING_PAUSE = 250.milliseconds
    }
}
