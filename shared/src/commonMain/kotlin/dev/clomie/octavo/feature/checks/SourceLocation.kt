package dev.clomie.octavo.feature.checks

/** ログに書かれたファイルと行 */
internal data class SourceLocation(
    val path: String,
    val line: Int,
)

/**
 * [text] が含む、ファイルと行の書き方。`path:12`・`path:12:3`・`path(12,3)`・`File "path", line 12` を読む。
 *
 * パスは、ジョブを動かしたマシンの絶対パスや、サブディレクトリからの相対パスであることがある。
 */
internal fun locationsIn(text: String): List<SourceLocation> =
    Location
        .findAll(text)
        .mapNotNull { match ->
            val line = match.groupValues.drop(2).firstNotNullOfOrNull { it.toIntOrNull() }
            line?.let { SourceLocation(match.groupValues[1], it) }
        }.toList()

/**
 * ログから見つけた [candidate] が指す、PR の変更したファイル。
 *
 * [changed] のうち、パスの末尾が一致するものが 1 つに決まるときだけ返す。ただし、[candidate] と同じパスがあれば、それを返す。
 * パスの区切りは `/` に揃え、`file://` と先頭の `./` は取り除く。
 */
internal fun resolveChangedPath(
    candidate: String,
    changed: Collection<String>,
): String? {
    val path = candidate.replace('\\', '/').removePrefix("file://").removePrefix("./")
    if (path.isEmpty()) return null
    if (path in changed) return path
    return changed.singleOrNull { path.endsWith("/$it") || it.endsWith("/$path") }
}

private val Location =
    Regex(
        """(?:^|[^\w/.\-])((?:file://)?[\w@+~./\\:\-]*[\w@+~\-]\.[A-Za-z]\w{0,9})""" +
            """(?::(\d+)(?::\d+)?|\((\d+)(?:,\d+)?\)|", line (\d+))""",
    )
