package dev.clomie.octavo.core.find

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 操作を受けて、画面の中を探す。続けて打った文字ごとに、前の計算をやめる */
class Finder<P>(
    private val scope: CoroutineScope,
    private val computation: CoroutineDispatcher,
    /** 今の画面の中身から探す。[computation] で動く */
    private val find: suspend (word: String) -> List<Hit<P>>,
    /** 今の状態 */
    private val current: () -> Finding<P>,
    /** 状態を変える */
    private val update: ((Finding<P>) -> Finding<P>) -> Unit,
    /** 検索欄を閉じている間も、順に移れる所 */
    private val rest: () -> List<Hit<P>> = { emptyList() },
    /** 初めに見せる所の番号。見ている所より後ろの、最初の 1 つにする */
    private val firstOf: (List<Hit<P>>) -> Int = { 0 },
) {
    private var finding: Job? = null

    fun perform(action: FindAction) {
        when (action) {
            is FindAction.Search -> search(action.word)
            is FindAction.Move -> update { it.move(action.distance) }
            FindAction.Close -> close()
        }
    }

    /** 画面の中身が変わったため、探し直す。見せている所が残っていれば、そこを見せたままにする */
    fun refresh() {
        current().word?.let(::start)
    }

    private fun search(next: String) {
        // 別の画面から戻ると、検索欄が同じ言葉をもう一度伝える
        if (next == current().word) return
        update { it.copy(word = next, hits = emptyList(), isDone = false, current = -1) }
        start(next)
    }

    private fun start(word: String) {
        finding?.cancel()
        finding =
            scope.launch {
                val hits = withContext(computation) { find(word) }
                val first = firstOf(hits)
                update { if (it.word == word) it.found(hits, first) else it }
            }
    }

    private fun Finding<P>.found(
        hits: List<Hit<P>>,
        first: Int,
    ): Finding<P> =
        when {
            isDone -> copy(hits = hits, current = hits.indexOfSame(shown))

            // 画面に戻り、離れる前の番号だけが残っている
            current >= 0 -> copy(hits = hits, current = minOf(current, hits.lastIndex), isDone = true)

            else -> copy(hits = hits, current = first - 1, isDone = true).move(1)
        }

    /** 参照が題名に変わるなどして、同じ文の中で位置がずれていれば、その文の初めの 1 つにする */
    private fun List<Hit<P>>.indexOfSame(hit: Hit<P>?): Int {
        val index = indexOf(hit)
        return if (index >= 0) index else indexOfFirst { it.place == hit?.place }
    }

    private fun close() {
        finding?.cancel()
        update { Finding(hits = rest(), serial = it.serial) }
    }
}
