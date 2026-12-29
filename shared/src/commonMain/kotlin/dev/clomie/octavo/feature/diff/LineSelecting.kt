package dev.clomie.octavo.feature.diff

import dev.clomie.octavo.core.diff.DiffSide

/**
 * [side] の行の番号が、PR 全体の差分と同じか。
 *
 * PR の途中からの変更では、変更前の行は、比べた元のコミットにある。
 * 同じ番号の別の行に付かないように、変更前の行に付いた会話は見せず、コメントも書かせない。
 */
internal fun DiffUiState.canCommentOn(side: DiffSide): Boolean = canMark || (canComment && side == DiffSide.After)

/** 行を選ぶ。選んだ行と、省いた所をまたがない行なら、間の行も含めて範囲を広げ、またぐ行なら選び直す */
internal fun DiffUiState.select(
    path: String,
    row: DiffRow.Line,
): DiffUiState = withSelection(find(path)?.select(row, selection))

/** 選んだ範囲の [edge] を、行 [to] まで動かす。動かせなければ、そのままにする */
internal fun DiffUiState.moveSelection(
    edge: SelectionEdge,
    to: String,
): DiffUiState = withSelection(selection?.let { find(it.path)?.move(it, edge, to) })

/** [next] がコメントを書けない範囲なら、そのままにする */
private fun DiffUiState.withSelection(next: LineSelection?): DiffUiState {
    val side = next?.let { find(it.path)?.content?.anchorOf(it)?.side } ?: return this
    return if (canCommentOn(side)) copy(selection = next) else this
}
