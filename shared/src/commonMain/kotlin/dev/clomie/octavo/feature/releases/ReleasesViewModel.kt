package dev.clomie.octavo.feature.releases

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.download.FileDownloader
import dev.clomie.octavo.core.download.RemoteFile
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.listing.CursorPages
import dev.clomie.octavo.core.listing.PagedList
import dev.clomie.octavo.core.listing.PagedReader
import dev.clomie.octavo.core.platform.DownloadState
import dev.clomie.octavo.core.release.Release
import dev.clomie.octavo.core.release.ReleaseApi
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.task.TaskRunner
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class ReleasesViewModel(
    private val repository: RepositoryRef,
    api: ReleasesApi,
    private val releaseApi: ReleaseApi,
    private val downloader: FileDownloader,
) : ViewModel() {
    val state: StateFlow<ReleasesUiState>
        field = MutableStateFlow(ReleasesUiState())

    private val tasks = TaskRunner(viewModelScope) { progress -> state.update { it.copy(progress = progress) } }
    private val pages =
        CursorPages { after ->
            val page = api.page(repository, after)
            state.update { it.copy(canWrite = page.canWrite) }
            page.releases
        }
    private val reader =
        PagedReader(
            tasks,
            key = ReleaseItem::url,
            load = { page -> pages.page(page).map { it.toItem(repository) } },
            shown = { state.value.releases },
            onShow = { releases -> state.update { it.copy(releases = releases) } },
        )

    init {
        viewModelScope.launch {
            downloader.states.collect { downloads -> state.update { it.copy(downloads = downloads) } }
        }
    }

    fun refresh(byUser: Boolean) =
        tasks.load(isShown = byUser) {
            coroutineScope {
                val latest = async { releaseApi.latest(repository) }
                reader.reload()
                val read = latest.await()
                state.update { it.copy(latest = read) }
            }
        }

    fun perform(action: ReleasesAction) {
        when (action) {
            is ReleasesAction.Download -> tasks.runAlongside { downloader.download(action.file) }
            is ReleasesAction.CancelDownload -> downloader.cancel(action.file.key)
            ReleasesAction.ReadMore -> reader.readMore()
        }
    }
}

/** 利用者の操作 */
sealed interface ReleasesAction {
    data class Download(
        val file: RemoteFile,
    ) : ReleasesAction

    data class CancelDownload(
        val file: RemoteFile,
    ) : ReleasesAction

    /** 一覧の最後が画面に入った */
    data object ReadMore : ReleasesAction
}

data class ReleasesUiState(
    /** 読むまでは null */
    val releases: PagedList<ReleaseItem>? = null,
    /** 変更点とファイルを見せる、最新版 */
    val latest: Release? = null,
    /** 利用者が Release を作れる */
    val canWrite: Boolean = false,
    /** 端末に保存しているファイルの状態。[RemoteFile.key] ごとに持つ */
    val downloads: Map<String, DownloadState> = emptyMap(),
    val progress: Progress = Progress(),
) {
    val isLoading: Boolean get() = progress.isLoading || (releases == null && progress.error == null)

    /** 最新版の下に並べるもの */
    val others: List<ReleaseItem> get() = releases?.items.orEmpty().filter { it.ref != latest?.ref }
}
