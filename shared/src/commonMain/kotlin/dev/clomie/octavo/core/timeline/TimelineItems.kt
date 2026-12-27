package dev.clomie.octavo.core.timeline

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.ErrorRow
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.github.ItemRef
import dev.clomie.octavo.core.label.Label
import dev.clomie.octavo.core.settings.ActivityOrder
import kotlin.time.Instant

/** 一覧に見せるタイムライン */
class TimelineRows<T>(
    val entries: List<TimelineEntry<T>>,
    /** 読めなかったときの説明。書いた文だけは見せる */
    val error: String?,
    internal val idOf: (T) -> String,
) {
    /** 並べる文 */
    val posts: List<T> get() = entries.mapNotNull { (it as? TimelineEntry.Said)?.post }

    /** 一覧の中での、[predicate] に合う文の番号。前に、読めなかったときの説明を置く。無ければ負 */
    fun indexOf(predicate: (T) -> Boolean): Int {
        val index = entries.indexOfFirst { it is TimelineEntry.Said && predicate(it.post) }
        return if (index < 0 || error == null) index else index + 1
    }
}

/** タイムラインの操作 */
class TimelineActions(
    internal val onRetry: () -> Unit,
    /** 並び順を変える */
    val onArrange: (ActivityOrder) -> Unit,
    internal val onOpenItem: (ItemRef) -> Unit,
    /** ラベルの付いた PR と Issue の一覧を開く */
    internal val onOpenLabel: (Label) -> Unit,
    internal val onOpenCode: (RelatedCode) -> Unit,
) {
    /** 開いている PR に入っているコミットは、[onOpen] で開く */
    fun openingCommits(onOpen: (sha: String) -> Unit) =
        TimelineActions(onRetry, onArrange, onOpenItem, onOpenLabel) { code ->
            if (code is RelatedCommit && code.repository == null) onOpen(code.sha) else onOpenCode(code)
        }
}

/** 出来事を読み終えるまでは、後から項目が挟まって位置がずれないように、書いた文も見せない */
fun <T> TimelineUiState.rowsWith(
    posts: List<T>,
    idOf: (T) -> String,
    startOf: (T) -> Instant,
): TimelineRows<T> {
    val entries =
        if (activities == null && error == null) {
            emptyList()
        } else {
            timelineOf(activities.orEmpty(), posts, idOf, startOf).joined().arranged(order)
        }
    return TimelineRows(entries, error, idOf)
}

/** タイムラインの項目を並べる。[current] は、開いている PR か Issue。書いた文は、境の線も含めて [post] が描く */
fun <T> LazyListScope.timelineItems(
    rows: TimelineRows<T>,
    current: ItemRef,
    now: Instant,
    actions: TimelineActions,
    post: @Composable (T) -> Unit,
) {
    if (rows.error != null) item(key = "timeline-error") { ErrorRow(rows.error, actions.onRetry) }
    val entries = rows.entries
    itemsIndexed(
        entries,
        key = { _, entry ->
            when (entry) {
                is TimelineEntry.Happened -> entry.activity.id
                is TimelineEntry.Said -> rows.idOf(entry.post)
            }
        },
        contentType = { _, entry -> entry::class },
    ) { index, entry ->
        when (entry) {
            is TimelineEntry.Happened -> {
                // 続く出来事は、線で区切らずに 1 つの帯にまとめる
                val isFirst = entries.getOrNull(index - 1) !is TimelineEntry.Happened
                val isLast = entries.getOrNull(index + 1) !is TimelineEntry.Happened
                Column(Modifier.background(OctavoTheme.colors.surface)) {
                    ActivityRow(
                        entry.activity,
                        current,
                        now,
                        actions,
                        Modifier.padding(top = if (isFirst) 3.dp else 0.dp, bottom = if (isLast) 3.dp else 0.dp),
                    )
                    if (isLast) HorizontalDivider(color = OctavoTheme.colors.line)
                }
            }

            is TimelineEntry.Said -> {
                post(entry.post)
            }
        }
    }
}
