package dev.clomie.octavo.feature.diff

/** ファイルの一覧に縦に並べる行 */
internal sealed interface FileTreeRow {
    /** 入れ子の深さ */
    val depth: Int

    data class Directory(
        /** 末尾に `/` を付けたパス */
        val path: String,
        /** [path] のうち、親の行に出ていない部分 */
        val label: String,
        /** 中にあるすべてのファイル。入れ子のディレクトリの中も含む */
        val files: List<DiffFileState>,
        val isOpen: Boolean,
        override val depth: Int,
    ) : FileTreeRow

    data class File(
        val state: DiffFileState,
        override val depth: Int,
        /** 名前の後に見せる、ファイルのあるディレクトリ。ツリーでは親の行に出ているため、空にする */
        val directory: String = "",
    ) : FileTreeRow
}

/** ファイルを、差分と同じ順に並べる */
internal fun List<DiffFileState>.toListRows(): List<FileTreeRow> =
    sortedBy { it.file.kind }.map { FileTreeRow.File(it, depth = 0, it.file.directory) }

/**
 * ファイルを、ディレクトリの入れ子に並べる。
 *
 * 中身がディレクトリ 1 つだけなら、そのディレクトリと 1 行にまとめる。
 * パスが [closed] にあるディレクトリは、中の行を並べない。
 */
internal fun List<DiffFileState>.toTreeRows(closed: Set<String>): List<FileTreeRow> =
    buildList { addDirectory(this@toTreeRows, parent = "", depth = 0, closed) }

private fun MutableList<FileTreeRow>.addDirectory(
    files: List<DiffFileState>,
    parent: String,
    depth: Int,
    closed: Set<String>,
) {
    val (direct, nested) = files.partition { '/' !in it.file.path.removePrefix(parent) }
    val directories =
        nested.groupBy {
            it.file.path
                .removePrefix(parent)
                .substringBefore('/')
        }
    directories.entries.sortedBy { it.key }.forEach { (_, inside) ->
        val path = inside.commonDirectory()
        val isOpen = path !in closed
        add(FileTreeRow.Directory(path, path.removePrefix(parent).removeSuffix("/"), inside, isOpen, depth))
        if (isOpen) addDirectory(inside, path, depth + 1, closed)
    }
    direct.sortedBy { it.file.name }.mapTo(this) { FileTreeRow.File(it, depth) }
}

/** すべてのファイルを含む、いちばん深いディレクトリ */
private fun List<DiffFileState>.commonDirectory(): String =
    map { it.file.path }.fold("${first().file.directory}/", ::commonDirectory)

/** 2 つのパスを両方とも含む、いちばん深いディレクトリ。末尾に `/` を付け、リポジトリの根では空にする */
internal fun commonDirectory(
    first: String,
    second: String,
): String {
    val common = first.commonPrefixWith(second)
    return common.substring(0, common.lastIndexOf('/') + 1)
}

/** ディレクトリのパスを、[fits] に合う長さになるまで、初めのディレクトリから省く。最後の 1 つは残す */
internal fun String.pathTail(fits: (String) -> Boolean): String {
    if (fits(this)) return this
    val tails = generateSequence(this) { it.substringAfter('/', "").ifEmpty { null } }.drop(1).map { "…/$it" }
    return tails.firstOrNull(fits) ?: tails.lastOrNull() ?: this
}
