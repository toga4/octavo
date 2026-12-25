package dev.clomie.octavo.feature.pull

import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.task.InstantChanges
import dev.clomie.octavo.core.task.TaskRunner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** マージのボタンと、その吹き出しでの操作を実行する。[tasks] と [changes] は、[PullViewModel] と同じものを使う */
internal class MergePerformer(
    private val state: MutableStateFlow<PullUiState>,
    private val api: PullApi,
    private val tasks: TaskRunner,
    private val changes: InstantChanges<Pull>,
) {
    fun perform(
        pull: Pull,
        action: MergeAction,
    ) {
        val status = pull.merge ?: return
        when (action) {
            MergeAction.Press -> press(status)
            MergeAction.ToggleLock -> show { it.toggleLock() }
            MergeAction.Leave -> show { Merging() }
            is MergeAction.ChooseMethod -> show { it.copy(chosenMethod = action.method) }
            is MergeAction.SetAutoMerge -> setAutoMerge(pull, status, action.isOn)
            MergeAction.Merge -> merge(pull, status)
        }
    }

    private fun show(change: (Merging) -> Merging) = state.update { it.copy(merging = change(it.merging)) }

    /** ルールは途中で切り替わることがあるため、押したときに読み直す。結果が変われば [PullUiState.show] が表示を合わせる */
    private fun press(status: MergeStatus) {
        show { it.press(status) }
        tasks.load(isShown = false) { changes.reload() }
    }

    /** 予約すると、GitHub はすぐにマージすることがあるため、送った後に読み直す */
    private fun setAutoMerge(
        pull: Pull,
        status: MergeStatus,
        isOn: Boolean,
    ) {
        val method = state.value.merging.methodFor(status)
        val autoMerge = AutoMerge(isOn, method = method.takeIf { isOn })
        changes.perform({ it.copy(merge = it.merge?.copy(autoMerge = autoMerge)) }, reloadsAfter = true) {
            api.setAutoMerge(pull, isOn, method)
        }
    }

    private fun merge(
        pull: Pull,
        status: MergeStatus,
    ) {
        val merging = state.value.merging
        if (merging.step != Merging.Step.Confirming || !merging.canMerge(status)) return
        tasks.change {
            // 押した後にルールか先端のコミットが変わっていると、読み直したときに merging が変わる。見ていないものは送らない
            changes.reload()
            if (state.value.merging != merging) return@change
            try {
                api.merge(pull, merging.methodFor(status), bypassesRules = merging.bypasses(status))
            } catch (e: GitHubException) {
                // できなかった理由が変わっていることがあるため、読み直してから失敗を見せる
                show { Merging() }
                changes.reload()
                throw e
            }
            changes.reload()
        }
    }
}
