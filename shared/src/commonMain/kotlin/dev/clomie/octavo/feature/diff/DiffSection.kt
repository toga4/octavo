package dev.clomie.octavo.feature.diff

import dev.clomie.octavo.core.diff.DiffPosition
import dev.clomie.octavo.core.diff.FileKind
import dev.clomie.octavo.core.diff.numberIn
import dev.clomie.octavo.core.notes.Note
import dev.clomie.octavo.core.notes.unhanded
import dev.clomie.octavo.core.talk.Talk

/** 差分の画面に縦に並べるまとまり。一覧の項目の番号を求めるために、並べる前に組み立てる */
internal sealed interface DiffSection {
    /** 一覧の項目の数。見出しも 1 つと数える */
    val itemCount: Int
    val isOpen: Boolean

    /** 見ているコミットの範囲や、コミットの題名、比べている版などの見出し */
    data object Heading : DiffSection {
        override val itemCount get() = 1
        override val isOpen get() = true
    }

    /** テストや生成ファイルを分ける見出し */
    data class Kind(
        val kind: FileKind,
        val files: List<DiffFileState>,
        override val isOpen: Boolean,
    ) : DiffSection {
        override val itemCount get() = 1
    }

    class File(
        val state: DiffFileState,
        val notes: Placement<Note>,
        val talks: Placement<Talk>,
        /** 未解決の会話の数。会話を隠していても数える */
        val unresolvedCount: Int,
    ) : DiffSection {
        override val isOpen get() = state.isOpen
        override val itemCount
            get() =
                when {
                    !isOpen -> 1
                    state.file.hunks == null -> 2 + detachedCount
                    else -> 1 + detachedCount + state.content.rows.size
                }

        /** 今の差分に行が無いコメントと会話は、見出しの下の 1 つの項目にまとめる */
        val hasDetached get() = notes.detached.isNotEmpty() || talks.detached.isNotEmpty()
        private val detachedCount get() = if (hasDetached) 1 else 0

        /** まとまりの中での、[key] の行の位置 */
        fun offsetOfRow(key: String): Int? = offsetOf { it.key == key }

        /** まとまりの中で [offset] 番目の行。見出しなら null */
        fun rowAt(offset: Int): DiffRow? =
            state.content.rows
                .takeIf { isOpen }
                ?.getOrNull(offset - 1 - detachedCount)

        /** まとまりの中での、[position] の行の位置 */
        fun offsetOfLine(position: DiffPosition): Int? =
            offsetOf { it is DiffRow.Line && position.line == it.line.numberIn(position.side) }

        /** まとまりの中での、[predicate] に合う会話を見せる項目の位置 */
        fun offsetOfTalk(predicate: (Talk) -> Boolean): Int? {
            if (isOpen && talks.detached.any(predicate)) return 1
            val row = talks.byRow.entries.find { (_, talks) -> talks.any(predicate) } ?: return null
            return offsetOfRow(row.key)
        }

        private fun offsetOf(predicate: (DiffRow) -> Boolean): Int? =
            state.content.rows
                .indexOfFirst(predicate)
                .takeIf { it >= 0 && isOpen }
                ?.let { 1 + detachedCount + it }
    }
}

/** [talks] は、PR のすべての会話。まだ読んでいなければ null */
internal fun DiffUiState.sections(talks: List<Talk>?): List<DiffSection> =
    buildList {
        // ほかの人の PR に送ったコメントは、同じ文が GitHub の会話にもある
        val shownNotes = if (isMine == false && talks != null) notes.unhanded() else notes
        val notesByPath = shownNotes.filter { canCommentOn(it.side) }.groupBy { it.path }
        val talksByPath =
            talks
                .orEmpty()
                .filter { talk -> talk.place?.let { canCommentOn(it.position.side) } == true }
                .groupBy { it.place?.position?.path }
        if (headCommit.isNotEmpty() || showsOnlyTitle) add(DiffSection.Heading)
        for (kind in FileKind.entries) {
            val found = files.filter { it.file.kind == kind }
            if (found.isEmpty()) continue
            // 種類が 1 つだけなら、分ける見出しは要らない
            if (found.size < files.size && kind != FileKind.Source) {
                add(DiffSection.Kind(kind, found, isOpen = kind in openKinds))
            }
            if (kind in openKinds) {
                found.mapTo(this) { file ->
                    val fileTalks = talksByPath[file.file.path].orEmpty()
                    DiffSection.File(
                        file,
                        file.content.placeNotes(notesByPath[file.file.path].orEmpty()),
                        file.content.placeTalks(if (display.showsTalks) fileTalks else emptyList()),
                        unresolvedCount = fileTalks.count { it.isUnresolved },
                    )
                }
            }
        }
    }

internal fun List<DiffSection>.findFile(path: String): DiffSection.File? =
    firstNotNullOfOrNull { section -> (section as? DiffSection.File)?.takeIf { it.state.file.path == path } }

/** [section] の見出しの、一覧での番号 */
internal fun List<DiffSection>.indexOfHeader(section: DiffSection): Int =
    takeWhile { it !== section }.sumOf { it.itemCount }

/** [predicate] に合う会話を見せる項目の、一覧での番号。隠しているか、ファイルを閉じていれば null */
internal fun List<DiffSection>.indexOfTalk(predicate: (Talk) -> Boolean): Int? =
    firstNotNullOfOrNull { section ->
        (section as? DiffSection.File)?.offsetOfTalk(predicate)?.let { indexOfHeader(section) + it }
    }
