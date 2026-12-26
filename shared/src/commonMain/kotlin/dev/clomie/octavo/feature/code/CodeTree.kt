package dev.clomie.octavo.feature.code

/** コードの木に縦に並べる行 */
data class CodeRow(
    val entry: CodeEntry,
    /** 見せる名前。中身がフォルダー 1 つだけのフォルダーを開くと、その先のフォルダーと 1 行にまとめる */
    val label: String,
    /** 入れ子の深さ */
    val depth: Int,
    /** [label] の最後のフォルダーかファイルのパス */
    val path: String = entry.path,
    val isOpen: Boolean = false,
    /** 開いて、中身を読んでいる */
    val isReading: Boolean = false,
)

/** 読んだフォルダーの中身 [folders] を、[open] にあるフォルダーだけを開いて並べる */
internal fun codeRows(
    folders: Map<String, List<CodeEntry>>,
    open: Set<String>,
): List<CodeRow> = buildList { addFolder(folders, open, path = "", depth = 0) }

private fun MutableList<CodeRow>.addFolder(
    folders: Map<String, List<CodeEntry>>,
    open: Set<String>,
    path: String,
    depth: Int,
) {
    for (entry in folders[path].orEmpty()) {
        val isOpen = entry.kind == CodeEntry.Kind.Folder && entry.path in open
        val last = if (isOpen) folders.lastOfChain(entry.path) else entry.path
        val label = if (path.isEmpty()) last else last.removePrefix("$path/")
        add(CodeRow(entry, label, depth, last, isOpen, isReading = isOpen && last !in folders))
        if (isOpen) addFolder(folders, open, last, depth + 1)
    }
}

/** 中身がフォルダー 1 つだけのフォルダーを、続くだけたどった先 */
private fun Map<String, List<CodeEntry>>.lastOfChain(path: String): String {
    var last = path
    while (true) last = this[last]?.onlyFolder()?.path?.takeIf { it in this } ?: return last
}

/** [path] を含むすべてのフォルダー */
internal fun foldersAbove(path: String): Set<String> =
    path.indices
        .filter { path[it] == '/' }
        .map { path.substring(0, it) }
        .toSet()

/**
 * [words] を空白で区切った言葉を、どれも含むパス。
 *
 * ファイルの名前に最後の言葉を含むものを先に並べ、その中では短いものを先にする。
 */
internal fun List<String>.findPaths(words: String): List<String> {
    val parts = words.split(' ').filter { it.isNotEmpty() }
    val last = parts.lastOrNull() ?: return emptyList()
    return filter { path -> parts.all { path.contains(it, ignoreCase = true) } }
        .sortedWith(
            compareBy(
                { !it.substringAfterLast('/').contains(last, ignoreCase = true) },
                { it.length },
                { it },
            ),
        )
}
