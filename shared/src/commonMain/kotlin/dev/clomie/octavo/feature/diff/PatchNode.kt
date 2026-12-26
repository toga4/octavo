package dev.clomie.octavo.feature.diff

import dev.clomie.octavo.core.diff.FileKind
import dev.clomie.octavo.core.diff.Hunk
import dev.clomie.octavo.core.diff.parsePatch
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** REST が返す、変えたファイルの 1 つ */
@Serializable
internal class PatchNode(
    val filename: String,
    val status: String,
    val additions: Int,
    val deletions: Int,
    val patch: String? = null,
    /** ファイルの中身の blob の SHA。実行権限だけを変えたファイルには無い */
    val sha: String? = null,
    @SerialName("previous_filename") val previousFilename: String? = null,
) {
    /**
     * 変えた行が無く、GitHub が patch を返さない理由が、中身を変えていないことだけのファイル。
     *
     * バイナリも、変えた行の数は 0 で patch が無いが、sha が中身を指すため見分けられる。
     */
    private val hasSameContent: Boolean
        get() = additions + deletions == 0 && (status == "renamed" || sha == null || sha == EMPTY_BLOB)

    val isRemoved: Boolean get() = status == "removed"

    /** このファイルの場所。名前を変えたファイルでは、前の場所も含む */
    val paths: List<String> get() = listOfNotNull(filename, previousFilename)

    fun toFile(isGenerated: Boolean) =
        DiffFile(
            path = filename,
            previousPath = previousFilename,
            kind = FileKind.of(filename, isGenerated),
            additions = additions,
            deletions = deletions,
            change =
                when (status) {
                    "added" -> DiffFile.Change.Added
                    "removed" -> DiffFile.Change.Removed
                    "renamed", "copied" -> DiffFile.Change.Moved
                    else -> DiffFile.Change.Modified
                },
            hunks = patch?.let(::parsePatch) ?: emptyList<Hunk>().takeIf { hasSameContent },
        )
}

/** 空のファイルの blob の SHA。どのリポジトリでも同じになる */
internal const val EMPTY_BLOB = "e69de29bb2d1d6434b8b29ae775ad8c2e48c5391"
