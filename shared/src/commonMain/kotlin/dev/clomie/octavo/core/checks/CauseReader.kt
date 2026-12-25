package dev.clomie.octavo.core.checks

import dev.clomie.octavo.core.task.TaskRunner

/** 失敗したチェックの原因の読み込み状況 */
sealed interface CauseState {
    data object Loading : CauseState

    data class Found(
        val cause: Cause,
    ) : CauseState

    /** 原因が見つからない・読めない */
    data object Missing : CauseState

    /** 通信に失敗した。読み直せる */
    data object Retry : CauseState
}

/** 失敗したチェックの原因を 1 回だけ [read] で読み、[Check.id] ごとの読み込み状況を [onShow] に渡す */
class CauseReader(
    private val tasks: TaskRunner,
    private val read: suspend (Check) -> Cause?,
    private val onShow: (Map<String, CauseState>) -> Unit,
) {
    private var causes = emptyMap<String, CauseState>()

    fun show(check: Check) {
        if (check.id in causes) return
        set(check, CauseState.Loading)
        tasks.readAlongside(
            onFailure = { set(check, if (it.isTemporary) CauseState.Retry else CauseState.Missing) },
        ) {
            set(check, read(check)?.let(CauseState::Found) ?: CauseState.Missing)
        }
    }

    /** 読めなかった原因を、もう一度読む */
    fun retry(check: Check) {
        causes -= check.id
        show(check)
    }

    private fun set(
        check: Check,
        cause: CauseState,
    ) {
        causes += check.id to cause
        onShow(causes)
    }
}
