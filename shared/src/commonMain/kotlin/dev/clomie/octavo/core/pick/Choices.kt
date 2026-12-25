package dev.clomie.octavo.core.pick

import dev.clomie.octavo.core.github.GitHubException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

/** 選ぶ一覧の項目 */
interface Choice {
    /** 同じものかを見分ける値 */
    val key: String

    /** 検索欄の [word] に合うか */
    fun matches(word: String): Boolean
}

/** 選ぶ一覧の候補 */
data class Choices<T>(
    val items: List<T> = emptyList(),
    /** まだ探していないか、探している。その間の [items] は、前の言葉で見つけたものである */
    val isSearching: Boolean = true,
    val error: String? = null,
)

/**
 * 選ぶ一覧の候補を [search] で探し、[onShow] に渡す。
 *
 * 入力が止まるのを待ってから探し、前に始めた検索はやめる。一度探した言葉は、探し直さない。
 */
class ChoiceFinder<T>(
    private val scope: CoroutineScope,
    private val search: suspend (word: String) -> List<T>,
    private val onShow: (Choices<T>) -> Unit,
) {
    private val found = mutableMapOf<String, List<T>>()
    private var shown = Choices<T>()
    private var finding: Job? = null

    fun find(word: String) {
        finding?.cancel()
        val known = found[word]
        if (known != null) {
            show(Choices(known, isSearching = false))
            return
        }
        show(Choices(shown.items))
        finding =
            scope.launch {
                if (word.isNotEmpty()) delay(TYPING_PAUSE)
                try {
                    val items = search(word)
                    found[word] = items
                    show(Choices(items, isSearching = false))
                } catch (e: GitHubException) {
                    show(Choices(shown.items, isSearching = false, error = e.message))
                }
            }
    }

    private fun show(choices: Choices<T>) {
        shown = choices
        onShow(choices)
    }

    private companion object {
        val TYPING_PAUSE = 250.milliseconds
    }
}
