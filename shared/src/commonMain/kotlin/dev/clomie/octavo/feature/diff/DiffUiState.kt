package dev.clomie.octavo.feature.diff

import dev.clomie.octavo.core.diff.DiffAnchor
import dev.clomie.octavo.core.diff.DiffPosition
import dev.clomie.octavo.core.diff.DiffSide
import dev.clomie.octavo.core.diff.FileKind
import dev.clomie.octavo.core.find.Finding
import dev.clomie.octavo.core.mention.Person
import dev.clomie.octavo.core.notes.FailedCheck
import dev.clomie.octavo.core.notes.Note
import dev.clomie.octavo.core.notes.NoteAnchor
import dev.clomie.octavo.core.settings.DisplaySettings
import dev.clomie.octavo.core.task.Progress

data class DiffUiState(
    val subject: DiffSubject,
    /** 1 つのコミットの差分で、見出しに見せること。GitHub が返せなかったときは null */
    val commit: CommitDetail? = null,
    /** 2 つの版の比較で、見出しに見せること。ほかの差分では null */
    val comparison: ComparisonDetail? = null,
    val display: DisplaySettings = DisplaySettings(),
    /** 差分を読む前は、一覧などで読んだ題名。読んでいなければ空 */
    val title: String = "",
    /** 自分が作った PR か。差分を読むまでと、PR の外の差分では null */
    val isMine: Boolean? = null,
    /** PR の先端のコミットまでの変更で、変更後の行番号が、PR 全体の差分と同じになる */
    val isAtHead: Boolean = false,
    /** 見せている差分の、先端のコミット */
    val headCommit: String = "",
    /** 見せている差分を比べた、元のコミット */
    val baseCommit: String? = null,
    /** PR の差分を比べた、マージする先のブランチ。読むまでは null */
    val base: String? = null,
    val files: List<DiffFileState> = emptyList(),
    /** 隠せる、空白だけの変更がある */
    val hasSpaceChanges: Boolean = false,
    val openKinds: Set<FileKind> = emptySet(),
    val omittedFiles: Int = 0,
    /** GitHub が返せる数の上限に達し、[files] に含まれないファイルがあることがある */
    val isCut: Boolean = false,
    val progress: Progress = Progress(),
    /** 表示する位置を移す先。移し終えたら null に戻す */
    val target: DiffPosition? = null,
    /** リンクが指していた行 */
    val linked: LineSelection? = null,
    val selection: LineSelection? = null,
    /** 差分の中で探している言葉と、見つけた行 */
    val found: Finding<RowPlace> = Finding(),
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
    /** まだ読んでいないため、一覧などで読んだ題名だけを見せる */
    internal val showsOnlyTitle: Boolean get() = headCommit.isEmpty() && title.isNotEmpty()

    /** まだ読んでいないため、見出しにコミットの題名だけを見せる。PR 全体の差分では、題名を PR の見出しに見せる */
    internal val showsOnlyCommit: Boolean get() = showsOnlyTitle && subject !is DiffSubject.Pull

    /** 確認済みの印を付けられるか。GitHub の印は、PR 全体の差分にしか無い */
    val canMark: Boolean get() = subject is DiffSubject.Pull

    /**
     * 会話を見せ、コメントを書けるか。
     *
     * コメントは PR 全体の差分での行に付けるため、行番号の違う、途中のコミットまでの差分では書かせない。
     */
    val canComment: Boolean get() = canMark || (isAtHead && subject.commentedPull != null)

    /** 確認済みのファイルの数と、全体の数。印を付けられなければ、全体の数だけ */
    val viewedCount: String get() = if (canMark) "${files.count { it.isViewed }}/${files.size}" else "${files.size}"

    /** ファイルの並びと行の順に並べたコメント */
    val orderedNotes: List<Note>
        get() {
            val positions = files.withIndex().associate { (index, it) -> it.file.path to index }
            return notes.sortedWith(compareBy({ positions[it.path] ?: Int.MAX_VALUE }, { it.path }, { it.start }))
        }

    /** 差分を読んだ後に push があり、PR の最新のコミットが [latestCommit] に変わった。どちらかを読んでいなければ false */
    fun isOlderThan(latestCommit: String): Boolean =
        headCommit.isNotEmpty() && latestCommit.isNotEmpty() && headCommit != latestCommit

    /** 差分を読んだ後に、マージする先が [latestBase] に変わった。どちらかを読んでいなければ false */
    fun isAgainstOtherThan(latestBase: String?): Boolean = base != null && latestBase != null && base != latestBase

    /** 選んだ行を、コメントの場所に直したもの */
    val selectionAnchor: NoteAnchor?
        get() = selection?.let { find(it.path)?.content?.anchorOf(it) }

    fun find(path: String): DiffFileState? = files.find { it.file.path == path }

    /** ファイルごとの行を、[rows] に入れ替える。折りたたみと印は保つ */
    internal fun replaceRows(rows: List<DiffFileState>): DiffUiState {
        val byPath = rows.associateBy { it.file.path }
        val replaced =
            files.map { old ->
                val new = byPath[old.file.path] ?: return@map old
                old.copy(file = new.file, content = new.content, loadingGap = null)
            }
        return copy(files = replaced, selection = null)
    }

    /** [path] のファイルの状態を [transform] で変える */
    fun update(
        path: String,
        transform: (DiffFileState) -> DiffFileState,
    ) = copy(files = files.map { if (it.file.path == path) transform(it) else it })

    /** 差分の画面が [target] の場所へ移れるように、折りたたみを開く。ファイルが無ければ、そのままにする */
    fun show(target: DiffPosition): DiffUiState =
        if (find(target.path) == null) this else open(target.path).copy(target = target)

    /** [anchor] の場所へ移り、行に印を付ける */
    fun show(anchor: DiffAnchor): DiffUiState {
        val file = files.find { anchor.isOf(it.file.path) } ?: return this
        val side = anchor.first?.side ?: DiffSide.After
        return show(DiffPosition(file.file.path, side, anchor.first?.number)).copy(linked = file.linesOf(anchor))
    }

    /** [path] のファイルと、それを分けて置いたまとまりを開く */
    fun open(path: String): DiffUiState {
        val kind = find(path)?.file?.kind ?: return this
        return update(path) { it.copy(isOpen = true) }.copy(openKinds = openKinds + kind)
    }

    fun toggle(kind: FileKind) = copy(openKinds = if (kind in openKinds) openKinds - kind else openKinds + kind)

    /** コメントを保存できたため、選んだ行を外し、書きかけの文を空にするよう伝える */
    fun noteSaved() = copy(selection = null, isNoteSaved = true)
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
