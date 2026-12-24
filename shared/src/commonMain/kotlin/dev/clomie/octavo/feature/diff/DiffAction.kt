package dev.clomie.octavo.feature.diff

import dev.clomie.octavo.core.diff.FileKind

/** 差分の画面でできる操作 */
sealed interface DiffAction {
    data object Load : DiffAction

    data class ToggleKind(
        val kind: FileKind,
    ) : DiffAction

    data class ToggleFile(
        val path: String,
    ) : DiffAction

    /** 省いた行を開く */
    data class Reveal(
        val path: String,
        val gap: DiffRow.Gap,
    ) : DiffAction

    data class SetCodeSize(
        val size: Int,
    ) : DiffAction
}
