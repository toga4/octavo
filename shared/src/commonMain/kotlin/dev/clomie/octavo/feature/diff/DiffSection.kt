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

    class File(
        val state: DiffFileState,
        val notes: NotePlacement,
    ) : DiffSection {
        override val itemCount
            get() =
                when {
                    !state.isOpen -> 1
                    state.file.hunks == null -> 2 + detachedCount
                    else -> 1 + detachedCount + state.content.rows.size
                }

        /** 行を追えなくなったコメントは、見出しの下の 1 つの項目にまとめる */
        private val detachedCount get() = if (notes.detached.isEmpty()) 0 else 1

        /** まとまりの中での、[key] の行の位置 */
        fun offsetOfRow(key: String): Int? =
            state.content.rows
                .indexOfFirst { it.key == key }
                .takeIf { it >= 0 && state.isOpen }
                ?.let { 1 + detachedCount + it }
    }
}

internal fun DiffUiState.sections(): List<DiffSection> =
    buildList {
        val notesByPath = notes.groupBy { it.path }
        for (kind in FileKind.entries) {
            val found = files.filter { it.file.kind == kind }
            if (found.isEmpty()) continue
            // 種類が 1 つだけなら、分ける見出しは要らない
            if (found.size < files.size && kind != FileKind.Source) {
                add(DiffSection.Kind(kind, found, isOpen = kind in openKinds))
            }
            if (kind in
                openKinds
            ) {
                found.forEach { add(DiffSection.File(it, it.content.place(notesByPath[it.file.path].orEmpty()))) }
            }
        }
    }

/** [path] の見出しの、一覧での番号 */
internal fun List<DiffSection>.indexOfFile(path: String): Int? =
    indexOfItem { it is DiffSection.File && it.state.file.path == path }

/** [path] の [key] の行の、一覧での番号 */
internal fun List<DiffSection>.indexOfRow(
    path: String,
    key: String,
): Int? {
    val section = firstNotNullOfOrNull { (it as? DiffSection.File)?.takeIf { file -> file.state.file.path == path } }
    val offset = section?.offsetOfRow(key) ?: return null
    return indexOfFile(path)?.plus(offset)
}

internal fun List<DiffSection>.indexOfKind(kind: FileKind): Int? =
    indexOfItem { it is DiffSection.Kind && it.kind == kind }

private fun List<DiffSection>.indexOfItem(predicate: (DiffSection) -> Boolean): Int? {
    val position = indexOfFirst(predicate)
    return if (position < 0) null else take(position).sumOf { it.itemCount }
}
