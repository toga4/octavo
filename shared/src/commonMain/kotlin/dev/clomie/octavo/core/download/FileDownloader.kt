package dev.clomie.octavo.core.download

import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.platform.DownloadService
import dev.clomie.octavo.core.platform.DownloadState
import io.ktor.http.Url
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

/** GitHub にある、端末に保存できるファイル */
data class RemoteFile(
    /** 同じファイルかを見分ける値 */
    val key: String,
    /** REST API のパス */
    val path: List<String>,
    /** 転送先がファイルの名前を示さないときに使う名前 */
    val name: String,
    /** REST API に頼む形式 */
    val accept: String = GitHubClient.JSON,
)

/** GitHub にあるファイルを端末に保存し、進み具合を持つ。画面を閉じても、もう一度開けば進み具合が見える */
class FileDownloader(
    private val gitHub: GitHubClient,
    private val service: DownloadService,
    private val scope: CoroutineScope,
) {
    private val mutableStates = MutableStateFlow<Map<String, DownloadState>>(emptyMap())

    /** 保存を頼んだファイルの状態。[RemoteFile.key] ごとに持つ */
    val states: StateFlow<Map<String, DownloadState>> = mutableStates.asStateFlow()

    /** [DownloadService] の番号 */
    private val ids = mutableMapOf<String, Long>()

    /**
     * [file] を保存し始める。保存している途中なら、重ねない。
     *
     * GitHub は、別のホストの署名付きの URL へ転送する。URL は短い時間で使えなくなるため、保存する直前に調べる。
     */
    suspend fun download(file: RemoteFile) {
        if (states.value[file.key] is DownloadState.Running) return
        show(file.key, DownloadState.Running(bytes = 0, total = null))
        val url =
            try {
                gitHub.locate(file.path, file.accept)
            } catch (e: GitHubException) {
                show(file.key, null)
                throw e
            }
        // URL を調べている間に、利用者がやめた
        if (file.key !in states.value) return
        val id = service.start(url, fileNameIn(url) ?: file.name)
        ids[file.key] = id
        scope.launch { follow(file.key, id) }
    }

    fun cancel(key: String) {
        ids[key]?.let(service::cancel)
        show(key, null)
    }

    /** 保存が終わるか、利用者がやめるまで、進み具合を読む */
    private suspend fun follow(
        key: String,
        id: Long,
    ) {
        while (states.value[key] is DownloadState.Running) {
            delay(INTERVAL)
            val state = service.stateOf(id)
            mutableStates.update { if (it[key] is DownloadState.Running) it.with(key, state) else it }
        }
    }

    private fun show(
        key: String,
        state: DownloadState?,
    ) = mutableStates.update { it.with(key, state) }

    private fun Map<String, DownloadState>.with(
        key: String,
        state: DownloadState?,
    ) = if (state == null) this - key else this + (key to state)

    private companion object {
        val INTERVAL = 300.milliseconds
    }
}

/**
 * 署名付きの [url] が示す、ファイルの名前。無ければ null を返す。
 *
 * 1 つのファイルをそのまま置いた成果物と、zip にまとめた成果物は、この名前でしか見分けられない。
 * 名前はワークフローを書いた人が決めるため、別のディレクトリを指す部分を落とす。
 */
private fun fileNameIn(url: String): String? =
    Url(url)
        .parameters["rscd"]
        ?.let { FILE_NAME.find(it) }
        ?.groupValues
        ?.get(1)
        ?.substringAfterLast('/')
        ?.substringAfterLast('\\')
        ?.trim()
        ?.takeUnless { it.isEmpty() || it == "." || it == ".." }

private val FILE_NAME = Regex("""filename="?([^";]+)""")
