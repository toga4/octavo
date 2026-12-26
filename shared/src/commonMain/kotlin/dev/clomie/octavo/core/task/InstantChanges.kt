package dev.clomie.octavo.core.task

import dev.clomie.octavo.core.github.GitHubException

/**
 * GitHub の応答を待たずに見せる変更。チェックボックスのように、続けて押す変更に使う。
 *
 * [load] で読んだ内容に、送り終えていない変更を押した順に重ね、[onShow] に渡す。
 * 送れなかった変更は、重ねるのをやめて画面から消す。変更ごとに元へ戻す処理を書くと、同じ所を続けて変えたときに、戻す順番を間違える。
 */
class InstantChanges<T : Any>(
    private val tasks: TaskRunner,
    private val load: suspend () -> T,
    private val onShow: (T) -> Unit,
) {
    /** 読んだ内容に、送り終えた変更を反映したもの。送り終えていない変更は含まない */
    var loaded: T? = null
        private set
    private val pending = mutableListOf<(T) -> T>()

    suspend fun reload() = receive(load())

    /** 一覧の続きのように、[load] のほかで読んだ内容に替える。送り終えていない変更は残す */
    fun receive(value: T?) {
        loaded = value
        show()
    }

    /**
     * [change] をすぐに見せ、前の変更が終わった後に [send] で送る。送れなければ、今の内容を読み直す。
     *
     * GitHub が、成功と答えても頼んだとおりには変えないことがある変更では、[reloadsAfter] を true にして、送った後にも読み直す。
     */
    fun perform(
        change: (T) -> T,
        reloadsAfter: Boolean = false,
        send: suspend () -> Unit,
    ) {
        pending += change
        show()
        tasks.changeInOrder {
            try {
                send()
            } catch (e: GitHubException) {
                // 読み直せなくても、変えられなかったことを見せる
                pending -= change
                show()
                reload()
                throw e
            }
            pending -= change
            loaded = loaded?.let(change)
            if (reloadsAfter) reload()
        }
    }

    private fun show() {
        loaded?.let { onShow(pending.fold(it) { shown, change -> change(shown) }) }
    }
}
