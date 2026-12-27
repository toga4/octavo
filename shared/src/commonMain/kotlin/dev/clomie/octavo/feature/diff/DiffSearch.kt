package dev.clomie.octavo.feature.diff

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import dev.clomie.octavo.core.code.isImagePath
import dev.clomie.octavo.core.diff.FileKind
import dev.clomie.octavo.core.find.Finding
import dev.clomie.octavo.core.find.Hit
import dev.clomie.octavo.core.find.ListItem
import dev.clomie.octavo.core.find.occurrencesOf

/** 差分の中の 1 行。[row] は [DiffRow.key] で、ファイルの見出しなら空にする */
data class RowPlace(
    val path: String,
    val row: String = "",
)

/** 画面に並べる順のファイル */
private val DiffUiState.orderedFiles get() = FileKind.entries.flatMap { kind -> files.filter { it.file.kind == kind } }

/** [word] と書いてある所。閉じているファイルの中も探す。省いた行と、読んでいない差分の中は探せない */
internal fun DiffUiState.search(word: String): List<Hit<RowPlace>> =
    orderedFiles.flatMap { file ->
        file.content.rows.filterIsInstance<DiffRow.Line>().flatMap { row ->
            row.code.findableText
                .occurrencesOf(word)
                .map { Hit(RowPlace(file.file.path, row.key), it) }
        }
    }

/** まだ読んでいない差分があり、[search] で見つけたほかにも、同じ言葉があるかもしれない。文でない画像は数えない */
internal val DiffUiState.hasUnread: Boolean
    get() = isCut || omittedFiles > 0 || files.any { it.file.hunks == null && !isImagePath(it.file.path) }

/** [hits] のうち、[top] から後ろの、最初の 1 つの番号。無ければ、初めの 1 つにする */
internal fun DiffUiState.firstFrom(
    top: RowPlace?,
    hits: List<Hit<RowPlace>>,
): Int {
    val files = orderedFiles
    val index = files.indexOfFirst { it.file.path == top?.path }
    if (index < 0) return 0
    val passedFiles = files.take(index).map { it.file.path }.toSet()
    val passedRows =
        files[index]
            .content.rows
            .map { RowPlace(files[index].file.path, it.key) }
            .takeWhile { top?.row?.isNotEmpty() == true && it != top }
            .toSet()
    return hits.indexOfFirst { it.place.path !in passedFiles && it.place !in passedRows }.coerceAtLeast(0)
}

/** 探した結果を見せる。別の所へ移るなら、そのファイルを開く */
internal fun DiffUiState.show(found: Finding<RowPlace>): DiffUiState {
    val place = found.shown?.place?.takeIf { found.serial != this.found.serial }
    return (if (place == null) this else open(place.path)).copy(found = found)
}

/** 縦に並べた項目のうち、[index] 番目の場所 */
internal fun List<DiffSection>.placeAt(index: Int): RowPlace? {
    var rest = index
    for (section in this) {
        if (rest < section.itemCount) return section.placeAt(rest)
        rest -= section.itemCount
    }
    return null
}

private fun DiffSection.placeAt(offset: Int): RowPlace? =
    when (this) {
        is DiffSection.Heading -> null
        is DiffSection.Kind -> files.firstOrNull()?.let { RowPlace(it.file.path) }
        is DiffSection.File -> RowPlace(state.file.path, rowAt(offset)?.key.orEmpty())
    }

/** 縦に並べた項目のうち、[place] の行。閉じていれば null */
internal fun List<DiffSection>.itemOf(place: RowPlace): ListItem? {
    val section = findFile(place.path) ?: return null
    val offset = section.offsetOfRow(place.row) ?: return null
    return ListItem(indexOfHeader(section) + offset, rowItemKey(place.path, place.row))
}

/** 行の項目の key */
internal fun rowItemKey(
    path: String,
    row: String,
): String = "$path:$row"

/** 画面の一番上に見えている場所を [onShow] に渡す */
@Composable
internal fun ReportTop(
    sections: List<DiffSection>,
    lazy: LazyListState,
    onShow: (RowPlace?) -> Unit,
) {
    val currentOnShow by rememberUpdatedState(onShow)
    LaunchedEffect(sections, lazy) {
        snapshotFlow { lazy.firstVisibleItemIndex }.collect { currentOnShow(sections.placeAt(it)) }
    }
}
