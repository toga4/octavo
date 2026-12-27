package dev.clomie.octavo.core.task

import dev.clomie.octavo.core.github.GitHubException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okio.IOException

/** 画面に見せる、GitHub や端末のファイルとのやり取りの進み具合 */
data class Progress(
    /** 画面の内容を読んでいる */
    val isLoading: Boolean = false,
    /** 利用者が頼んだ変更を送っている */
    val isChanging: Boolean = false,
    val error: String? = null,
)

/**
 * 進み具合が [before] から [after] に変わったときの、送り終えた変更の数。
 *
 * 続けて変わる途中の状態は画面に届かないことがあるため、別の ViewModel が読み直すきっかけを、数で残す。
 */
fun Int.countChange(
    before: Progress,
    after: Progress,
): Int = if (before.isChanging && !after.isChanging) this + 1 else this

/**
 * GitHub や端末のファイルとのやり取りを実行し、進み具合を [onProgress] に渡す。
 *
 * 読み込みと変更は 1 つずつ実行する。変更より前に始めた読み込みの結果で、変更した後の状態を上書きしない。
 * 画面を閉じると、読み込みはやめるが、利用者が頼んだことは最後まで進める。
 */
class TaskRunner(
    private val scope: CoroutineScope,
    private val onProgress: (Progress) -> Unit,
) {
    private var progress = Progress()
    private var loading: Job? = null
    private var changing: Job? = null
    private var isLoadFailed = false

    /** 送り終わっていない変更の数 */
    private var changes = 0

    /** 画面の内容を読む。読んでいるか変えている途中なら、重ねない。[isShown] が false なら、進行を見せない */
    fun load(
        isShown: Boolean,
        block: suspend () -> Unit,
    ) {
        if (changing?.isActive == true) return
        if (isShown) show { it.copy(isLoading = true) }
        if (loading?.isActive == true) return
        loading =
            start(block) {
                isLoadFailed = it.error != null
                it.copy(isLoading = false)
            }
    }

    /**
     * 別の [TaskRunner] が GitHub の内容を変えたため、進行を見せずに読み直す。
     *
     * 途中の読み込みは、変わる前の内容を読んでいることがあるためやめる。変えている途中なら、終わるのを待つ。
     */
    fun reload(block: suspend () -> Unit) {
        val stale = loading
        val previous = changing
        loading =
            start({
                stale?.cancelAndJoin()
                previous?.join()
                block()
            }) {
                isLoadFailed = it.error != null
                it.copy(isLoading = false)
            }
    }

    /** 利用者が頼んだ変更を送る。変えている途中なら重ねない。読んでいる途中なら、読み込みをやめる */
    fun change(block: suspend () -> Unit) {
        if (changing?.isActive != true) changeInOrder(block)
    }

    /** 利用者が頼んだ変更を、前の変更が終わった後に送る。続けて押したチェックボックスのように、どれも捨てられない変更に使う */
    fun changeInOrder(block: suspend () -> Unit) {
        val previous = changing
        val stale = loading
        changes++
        show { it.copy(isChanging = true) }
        changing =
            start({
                finishing {
                    previous?.join()
                    stale?.cancelAndJoin()
                    block()
                }
            }) { it.copy(isChanging = --changes > 0) }
    }

    /** 利用者が頼んだことを、ほかのやり取りを待たせずに実行し、失敗だけを見せる。読み込みの失敗は、読み直せるように残す */
    fun runAlongside(block: suspend () -> Unit) {
        val _ = start({ finishing(block) }, clearsError = !isLoadFailed) { it }
    }

    /**
     * 画面の読み込みや変更とは別に、並べて読む。進行は見せず、画面を閉じると読み込みをやめる。
     *
     * 一覧の項目ごとの詳細のように、読めなくても画面全体は使える情報に使う。
     * GitHub の失敗は、画面の失敗にせず [onFailure] に渡す。
     */
    fun readAlongside(
        onFailure: (GitHubException) -> Unit,
        block: suspend () -> Unit,
    ) {
        val _ =
            scope.launch {
                try {
                    block()
                } catch (e: GitHubException) {
                    onFailure(e)
                }
            }
    }

    private suspend fun finishing(block: suspend () -> Unit) = withContext(NonCancellable) { block() }

    private fun start(
        block: suspend () -> Unit,
        clearsError: Boolean = true,
        onEnd: (Progress) -> Progress,
    ): Job =
        scope.launch {
            if (clearsError) show { it.copy(error = null) }
            try {
                block()
            } catch (e: GitHubException) {
                show { it.copy(error = e.message) }
            } catch (_: IOException) {
                // 通信の失敗は GitHubException になるため、残りは端末のファイルの失敗
                show { it.copy(error = "Can't save to this device") }
            } finally {
                show(onEnd)
            }
        }

    private fun show(transform: (Progress) -> Progress) {
        progress = transform(progress)
        onProgress(progress)
    }
}
