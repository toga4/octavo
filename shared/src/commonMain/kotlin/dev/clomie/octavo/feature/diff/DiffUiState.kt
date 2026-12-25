package dev.clomie.octavo.feature.diff

import dev.clomie.octavo.core.diff.DiffPosition
import dev.clomie.octavo.core.diff.FileKind
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.mention.Person
import dev.clomie.octavo.core.notes.FailedCheck
import dev.clomie.octavo.core.notes.Note
import dev.clomie.octavo.core.notes.NoteAnchor
import dev.clomie.octavo.core.settings.DisplaySettings
import dev.clomie.octavo.core.task.Progress

data class DiffUiState(
    val ref: PullRequestRef,
    val display: DisplaySettings = DisplaySettings(),
    val title: String = "",
    /** 自分が作った PR か。差分を読むまでは null */
    val isMine: Boolean? = null,
    /** 見せている差分の、先端のコミット */
    val headCommit: String = "",
    val files: List<DiffFileState> = emptyList(),
    val openKinds: Set<FileKind> = emptySet(),
    val omittedFiles: Int = 0,
    val progress: Progress = Progress(),
    /** 表示する位置を移す先。移し終えたら null に戻す */
    val target: DiffPosition? = null,
    val selection: LineSelection? = null,
    /** 選んだ行へのコメントを、端末に保存している */
    val isSavingNote: Boolean = false,
    /** コメントを保存できたため、書きかけの文を空にしてよい。空にし終えたら false に戻す */
    val isNoteSaved: Boolean = false,
    /** この PR に書いた、自分のコメント */
    val notes: List<Note> = emptyList(),
    /** コメントと一緒に渡せる、最新のコミットで失敗したチェック */
    val failures: List<FailedCheck> = emptyList(),
    /** 見つけたメンションの候補 */
    val people: List<Person> = emptyList(),
) {
    /** 確認済みのファイルの数と、全体の数 */
    val viewedCount: String get() = "${files.count { it.isViewed }}/${files.size}"

    /** ファイルの並びと行の順に並べたコメント */
    val orderedNotes: List<Note>
        get() {
            val positions = files.withIndex().associate { (index, it) -> it.file.path to index }
            return notes.sortedWith(compareBy({ positions[it.path] ?: Int.MAX_VALUE }, { it.path }, { it.start }))
        }

    /** 選んだ行を、コメントの場所に直したもの */
    val selectionAnchor: NoteAnchor?
        get() = selection?.let { find(it.path)?.content?.anchorOf(it) }

    fun find(path: String): DiffFileState? = files.find { it.file.path == path }

    /** [path] のファイルの状態を [transform] で変える */
    fun update(
        path: String,
        transform: (DiffFileState) -> DiffFileState,
    ) = copy(files = files.map { if (it.file.path == path) transform(it) else it })

    fun toggle(kind: FileKind) = copy(openKinds = if (kind in openKinds) openKinds - kind else openKinds + kind)

    /** 行を選ぶ。選んだ行と、省いた所をまたがない行なら、間の行も含めて範囲を広げ、またぐ行なら選び直す */
    fun select(
        path: String,
        row: DiffRow.Line,
    ) = copy(selection = find(path)?.select(row, selection) ?: selection)

    /** コメントを保存できたため、選んだ行を外し、書きかけの文を空にするよう伝える */
    fun noteSaved() = copy(selection = null, isNoteSaved = true)

    /** 選んだ範囲の [edge] を、行 [to] まで動かす。動かせなければ、そのままにする */
    fun moveSelection(
        edge: SelectionEdge,
        to: String,
    ) = copy(selection = selection?.let { find(it.path)?.move(it, edge, to) } ?: selection)
}

data class DiffFileState(
    val file: DiffFile,
    val content: DiffRowList,
    val isOpen: Boolean = true,
    val isViewed: Boolean = false,
    /** 読んでいる途中の [DiffRow.Gap] の番号 */
    val loadingGap: Int? = null,
) {
    fun toggleOpen() = copy(isOpen = !isOpen)

    /** 確認済みにしたファイルは折りたたみ、外したファイルは開く */
    fun view(isViewed: Boolean) = copy(isViewed = isViewed, isOpen = !isViewed)

    fun toggleView() = view(!isViewed)
}
