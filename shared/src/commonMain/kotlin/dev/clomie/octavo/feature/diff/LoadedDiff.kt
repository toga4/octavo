package dev.clomie.octavo.feature.diff

import dev.clomie.octavo.core.diff.MovedLines
import dev.clomie.octavo.core.diff.findMovedLines

/**
 * GitHub から一度に読んだ差分と、その後に読んだ省いた行。
 *
 * 差分を読み直したら丸ごと入れ替え、前の版の行を新しい差分に混ぜない。
 */
internal class LoadedDiff(
    private val diff: Diff,
    /** 空白だけの変更を隠して見せる */
    val hidesWhitespace: Boolean,
) {
    val id = diff.id
    val headCommit = diff.headCommit

    /** GitHub で確認済みになっているファイル */
    var viewedPaths = diff.viewedPaths

    private val compact = diff.files.map { it.withoutSpaceChanges() }

    /** 隠せる、空白だけの変更がある */
    val hasSpaceChanges = compact.zip(diff.files).any { (compact, file) -> compact !== file }

    private val shown = if (hidesWhitespace) compact else diff.files
    private val files =
        shown
            .zip(findMovedLines(shown.map { it.hunks.orEmpty() }))
            .associate { (file, moved) -> file.path to LoadedFile(file, moved) }

    /** 読んだ直後の見せ方 */
    val initialFiles =
        shown.map { DiffFileState(it, file(it.path).rows()).view(isViewed = it.path in diff.viewedPaths) }

    fun file(path: String) = files.getValue(path)

    /** 同じ差分の、空白だけの変更の見せ方を変えたもの。開いた行は閉じる */
    fun with(hidesWhitespace: Boolean): LoadedDiff {
        val next = LoadedDiff(diff, hidesWhitespace)
        next.viewedPaths = viewedPaths
        next.files.forEach { (path, file) -> file.content = files.getValue(path).content }
        return next
    }
}

/** 1 つのファイルの行と、省いた行の開き方 */
internal class LoadedFile(
    file: DiffFile,
    moved: MovedLines,
) {
    private val builder = DiffRows(file, moved)
    private var revealed = emptyMap<Int, Revealed>()

    /** 変更後のファイルの全体。省いた行を初めて開くときに読む */
    var content: DiffContent? = null

    fun rows(): DiffRowList = builder.build(content, revealed)

    /** [gap] の番号の省いた所を、もう少し開く */
    fun reveal(gap: Int): DiffRowList {
        revealed = revealed + (gap to (revealed[gap] ?: Revealed()).more())
        return rows()
    }
}
