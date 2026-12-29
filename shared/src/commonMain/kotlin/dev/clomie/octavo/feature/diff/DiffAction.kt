package dev.clomie.octavo.feature.diff

import dev.clomie.octavo.core.diff.DiffAnchor
import dev.clomie.octavo.core.diff.DiffPosition
import dev.clomie.octavo.core.diff.FileKind
import dev.clomie.octavo.core.find.FindAction

/** 差分の画面でできる操作 */
sealed interface DiffAction {
    data object Load : DiffAction

    data class ToggleKind(
        val kind: FileKind,
    ) : DiffAction

    data class ToggleFile(
        val path: String,
    ) : DiffAction

    /** 確認済みの印を付け外しする */
    data class ToggleViewed(
        val path: String,
    ) : DiffAction

    /** ファイルか行の場所へ移る */
    data class Show(
        val target: DiffPosition,
    ) : DiffAction

    /** リンクが指すファイルか行へ移り、行には印を付ける */
    data class ShowLinked(
        val anchor: DiffAnchor,
    ) : DiffAction

    /** [Show] か [ShowLinked] で移り終えた */
    data object TargetShown : DiffAction

    /** 省いた行を開く */
    data class Reveal(
        val path: String,
        val gap: DiffRow.Gap,
    ) : DiffAction

    /** 差分の中を探す */
    data class Find(
        val action: FindAction,
    ) : DiffAction

    /** 探している間に、画面の一番上に見えている場所が変わった */
    data class ShowTop(
        val place: RowPlace?,
    ) : DiffAction

    /** 見せ方の設定を変える。次に開いた差分でも使う */
    sealed interface Display : DiffAction

    data class SetCodeSize(
        val size: Int,
    ) : Display

    /** 差分の中の会話を、見せるか隠す */
    data class ShowTalks(
        val isShown: Boolean,
    ) : Display

    /** 空白だけの変更を、隠すか見せる */
    data class HideWhitespace(
        val isHidden: Boolean,
    ) : Display

    /** ファイルの一覧を、ディレクトリのツリーで見せるか、1 段のリストで見せる */
    data class ShowFileTree(
        val isShown: Boolean,
    ) : Display
}

/** 自分のコメントの操作 */
sealed interface NoteAction : DiffAction {
    /** 行を選ぶ。選んだ行と、省いた所をまたがない行なら、間の行も含めて範囲を広げ、またぐ行なら選び直す */
    data class SelectLine(
        val path: String,
        val row: DiffRow.Line,
    ) : NoteAction

    /** 選んだ範囲の [edge] を、行 [to] (行の名前) まで動かす */
    data class MoveSelection(
        val edge: SelectionEdge,
        val to: String,
    ) : NoteAction

    data object ClearSelection : NoteAction

    /** 選んだ行にコメントを付けて、端末に保存する。保存できたときだけ、選んだ行と書きかけの文を消す */
    data class Add(
        val text: String,
    ) : NoteAction

    /** 名前が [word] に合う、メンションの候補を探す */
    data class FindPeople(
        val word: String,
    ) : NoteAction

    /** [DiffUiState.isNoteSaved] を受けて、書きかけの文を空にした */
    data object DraftCleared : NoteAction

    data class Remove(
        val id: Int,
    ) : NoteAction

    /** コメントと一緒に渡せる、CI の失敗を読む */
    data object FindFailures : NoteAction

    /** コピーしたコメントに印を付け、まだコピーしていないものと見分ける */
    data class Hand(
        val ids: Set<Int>,
    ) : NoteAction
}
