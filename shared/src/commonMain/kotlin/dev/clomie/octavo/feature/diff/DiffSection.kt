package dev.clomie.octavo.feature.diff

import dev.clomie.octavo.core.diff.FileKind

/** 差分の画面に縦に並べるまとまり。一覧の項目の番号を求めるために、並べる前に組み立てる */
internal sealed interface DiffSection {
    /** 一覧の項目の数。見出しも 1 つと数える */
    val itemCount: Int
    val isOpen: Boolean

    /** テストや生成ファイルを分ける見出し */
    data class Kind(
        val kind: FileKind,
        val files: List<DiffFileState>,
        override val isOpen: Boolean,
    ) : DiffSection {
        override val itemCount get() = 1
    }

    data class File(
        val state: DiffFileState,
    ) : DiffSection {
        override val isOpen get() = state.isOpen
        override val itemCount
            get() =
                when {
                    !isOpen -> 1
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

internal fun List<DiffSection>.findFile(path: String): DiffSection? =
    find { it is DiffSection.File && it.state.file.path == path }

/** [section] の見出しの、一覧での番号 */
internal fun List<DiffSection>.indexOfHeader(section: DiffSection): Int =
    takeWhile { it !== section }.sumOf { it.itemCount }
