package dev.clomie.octavo.feature.release

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.download.FileDownloader
import dev.clomie.octavo.core.download.RemoteFile
import dev.clomie.octavo.core.github.ReleaseRef
import dev.clomie.octavo.core.platform.DownloadState
import dev.clomie.octavo.core.reaction.ReactionKind
import dev.clomie.octavo.core.release.Release
import dev.clomie.octavo.core.release.ReleaseApi
import dev.clomie.octavo.core.task.InstantChanges
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.task.TaskRunner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class ReleaseViewModel(
    private val ref: ReleaseRef,
    private val api: ReleaseApi,
    private val changesApi: ReleaseChangesApi,
    private val downloader: FileDownloader,
) : ViewModel() {
    private val mutableState =
        MutableStateFlow(ReleaseUiState(ref, knownTitle = api.knownTitle(ref), awaitsRows = true))
    val state: StateFlow<ReleaseUiState> = mutableState.asStateFlow()

    private val tasks = TaskRunner(viewModelScope) { progress -> mutableState.update { it.copy(progress = progress) } }
    private val changes =
        InstantChanges(tasks, load = { api.load(ref) }) { release ->
            mutableState.update { it.copy(release = release) }
        }

    init {
        viewModelScope.launch {
            downloader.states.collect { downloads -> mutableState.update { it.copy(downloads = downloads) } }
        }
    }

    fun refresh(byUser: Boolean) {
        tasks.load(isShown = byUser || state.value.release == null) { changes.reload() }
        // 前の版との違いは変わらないため、読めるまで読む
        if (state.value.changes == null) {
            tasks.readAlongside(onFailure = { _ -> mutableState.update { it.copy(awaitsRows = false) } }) {
                val found = changesApi.load(ref)
                mutableState.update { it.copy(changes = found, awaitsRows = false) }
            }
        }
    }

    fun perform(action: ReleaseAction) {
        when (action) {
            is ReleaseAction.SetReaction -> setReaction(action.kind, action.isOn)
            is ReleaseAction.Download -> tasks.runAlongside { downloader.download(action.file) }
            is ReleaseAction.CancelDownload -> downloader.cancel(action.file.key)
        }
    }

    private fun setReaction(
        kind: ReactionKind,
        isOn: Boolean,
    ) {
        val reactions = state.value.release?.reactions ?: return
        changes.perform(
            change = { it.copy(reactions = it.reactions.set(kind, isOn)) },
        ) { api.setReaction(reactions.subjectId, kind, isOn) }
    }
}

/** 利用者の操作 */
sealed interface ReleaseAction {
    data class SetReaction(
        val kind: ReactionKind,
        val isOn: Boolean,
    ) : ReleaseAction

    data class Download(
        val file: RemoteFile,
    ) : ReleaseAction

    data class CancelDownload(
        val file: RemoteFile,
    ) : ReleaseAction
}

data class ReleaseUiState(
    val ref: ReleaseRef,
    val release: Release? = null,
    /** 前の版からの変更。読むまでと、前の版が無いときに null になる */
    val changes: ReleaseChanges? = null,
    /** [changes] を、まだ初めて読んでいる。上に入る行を後から足さないように、変更点を見せずに待つ */
    val awaitsRows: Boolean = false,
    /** 端末に保存しているファイルの状態。[RemoteFile.key] ごとに持つ */
    val downloads: Map<String, DownloadState> = emptyMap(),
    val progress: Progress = Progress(),
    /** 一覧などで読んだ題名。読んでいなければ null */
    private val knownTitle: String? = null,
) {
    /** まだ分からなければ null */
    val title: String? get() = release?.title ?: knownTitle

    /** まだ読んでいないため、一覧などで読んだ題名だけを見せる */
    internal val showsOnlyTitle: Boolean get() = release == null && knownTitle != null
}
