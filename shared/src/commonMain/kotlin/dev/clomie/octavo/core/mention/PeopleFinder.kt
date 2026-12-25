package dev.clomie.octavo.core.mention

import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.github.PullRequestRef
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

/**
 * メンションの候補を探し、見つけた人をすべて [onFound] に渡す。
 *
 * PR にかかわる人は 1 回だけ読む。ほかの人は、入力が止まるのを待ってから、書きかけの名前で探す。
 * 候補が出なくても文は書けるため、GitHub の失敗は見せず、次に名前を書いたときに読み直す。
 */
class PeopleFinder(
    private val ref: PullRequestRef,
    private val api: PeopleApi,
    private val scope: CoroutineScope,
    private val onFound: (List<Person>) -> Unit,
) {
    private var related: List<Person>? = null
    private val others = mutableMapOf<String, Person>()
    private val searched = mutableSetOf<String>()
    private var finding: Job? = null

    /** 名前が [word] に合う人を探す。前に始めた、まだ終わっていない検索はやめる */
    fun find(word: String) {
        finding?.cancel()
        finding =
            scope.launch {
                try {
                    if (related == null) show { related = api.related(ref) }
                    if (word in searched) return@launch
                    delay(TYPING_PAUSE)
                    val found = api.search(ref, word)
                    show { others += found.associateBy { it.login } }
                    searched += word
                } catch (_: GitHubException) {
                    return@launch
                }
            }
    }

    private suspend fun show(add: suspend () -> Unit) {
        add()
        val known = related.orEmpty()
        onFound(known + (others - known.map { it.login }.toSet()).values)
    }

    private companion object {
        val TYPING_PAUSE = 250.milliseconds
    }
}
