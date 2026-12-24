package dev.clomie.octavo.feature.diff

import dev.clomie.octavo.core.diff.FileKind

/** 差分の画面に縦に並べるまとまり。一覧の項目の番号を求めるために、並べる前に組み立てる */
internal sealed interface DiffSection {
    /** 一覧の項目の数。見出しも 1 つと数える */
    val itemCount: Int

    /** テストや生成ファイルを分ける見出し */
    data class Kind(
        val kind: FileKind,
        val files: List<DiffFileState>,
        val isOpen: Boolean,
    ) : DiffSection {
        override val itemCount get() = 1
    }

    data class File(
        val state: DiffFileState,
    ) : DiffSection {
        override val itemCount
            get() =
                when {
                    !state.isOpen -> 1
                    state.file.hunks == null -> 2
                    else -> 1 + state.content.rows.size
                }
    }
}

internal fun DiffUiState.sections(): List<DiffSection> =
    buildList {
        for (kind in FileKind.entries) {
            val found = files.filter { it.file.kind == kind }
            if (found.isEmpty()) continue
            // 種類が 1 つだけなら、分ける見出しは要らない
            if (found.size < files.size && kind != FileKind.Source) {
                add(DiffSection.Kind(kind, found, isOpen = kind in openKinds))
            }
            if (kind in openKinds) found.forEach { add(DiffSection.File(it)) }
        }
    }

/** [path] の見出しの、一覧での番号 */
internal fun List<DiffSection>.indexOfFile(path: String): Int? =
    indexOfItem { it is DiffSection.File && it.state.file.path == path }

internal fun List<DiffSection>.indexOfKind(kind: FileKind): Int? =
    indexOfItem { it is DiffSection.Kind && it.kind == kind }

private fun List<DiffSection>.indexOfItem(predicate: (DiffSection) -> Boolean): Int? {
    val position = indexOfFirst(predicate)
    return if (position < 0) null else take(position).sumOf { it.itemCount }
}
