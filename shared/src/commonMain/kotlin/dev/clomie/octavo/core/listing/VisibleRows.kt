package dev.clomie.octavo.core.listing

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import dev.clomie.octavo.core.task.TaskRunner
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlin.time.Duration.Companion.milliseconds

/**
 * 一覧の行の、GitHub が計算に時間をかける項目を、画面に見えた分だけ [read] で読む。
 *
 * 読めなくても、一覧は使える。もう一度見えたときに読み直す。
 */
class VisibleReader<T>(
    private val tasks: TaskRunner,
    /** 1 回に読む数。多いと、GitHub が時間切れで失敗することがある */
    private val chunkSize: Int,
    private val read: suspend (ids: List<String>) -> Map<String, T>,
    private val onRead: (Map<String, T>) -> Unit,
) {
    /** 画面に見えている行 */
    private var visible = emptyList<String>()

    /** 最後に一覧を読んでから、読み始めた行 */
    private val requested = mutableSetOf<String>()

    /** [ids] の行が画面に見えた */
    fun show(ids: List<String>) {
        visible = ids
        readMissing()
    }

    /** 一覧を読み直したため、見えている行をもう一度読む */
    fun reload() {
        requested.clear()
        readMissing()
    }

    private fun readMissing() {
        val missing = visible.filter { it !in requested }
        requested += missing
        missing.chunked(chunkSize).forEach { ids ->
            tasks.readAlongside(onFailure = { requested -= ids.toSet() }) { onRead(read(ids)) }
        }
    }
}

/** 画面に見えている行の key を [onShow] に渡す。送っている途中の行は渡さない */
@Composable
fun ShownEffect(
    list: LazyListState,
    onShow: (List<String>) -> Unit,
) {
    val currentOnShow by rememberUpdatedState(onShow)
    LaunchedEffect(list) {
        snapshotFlow { list.layoutInfo.visibleItemsInfo.map { "${it.key}" } }.collectLatest { ids ->
            delay(SCROLL_PAUSE)
            currentOnShow(ids)
        }
    }
}

private val SCROLL_PAUSE = 150.milliseconds
