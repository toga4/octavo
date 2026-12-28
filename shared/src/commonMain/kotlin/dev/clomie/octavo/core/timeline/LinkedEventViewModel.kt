package dev.clomie.octavo.core.timeline

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.anchor.AnchorState
import dev.clomie.octavo.core.github.ItemRef
import dev.clomie.octavo.core.task.TaskRunner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** リンクが指す出来事の番号から、一覧の出来事と同じ ID を引く */
class LinkedEventViewModel(
    private val ref: ItemRef,
    private val api: TimelineApi,
) : ViewModel() {
    private val mutableIds = MutableStateFlow(emptyMap<Long, String?>())

    /** 番号ごとの ID。見つからなければ null */
    val ids: StateFlow<Map<Long, String?>> = mutableIds.asStateFlow()

    // 見つからなければ先頭から見せるため、失敗は知らせない
    private val tasks = TaskRunner(viewModelScope) {}

    fun find(event: Long) =
        tasks.readAlongside(onFailure = { show(event, null) }) { show(event, api.eventId(ref, event)) }

    private fun show(
        event: Long,
        id: String?,
    ) = mutableIds.update { it + (event to id) }
}

/** リンクが番号で指している出来事を、[viewModel] が引いた ID で探す */
@Composable
fun AnchorState.ResolveEvent(viewModel: LinkedEventViewModel) {
    val ids by viewModel.ids.collectAsStateWithLifecycle()
    val event = sought?.event ?: return
    LaunchedEffect(event, ids) { if (event in ids) resolve(ids[event]) else viewModel.find(event) }
}
