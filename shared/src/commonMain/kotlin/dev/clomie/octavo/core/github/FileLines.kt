package dev.clomie.octavo.core.github

/** [commit] の時点の [path] の行。[path] が無ければ、GitHub は 404 を返す */
suspend fun GitHubClient.fileLines(
    ref: PullRequestRef,
    commit: String,
    path: String,
): List<String> = file(CodePlace(ref.repository, commit, path)).toLines()

/** ファイルの中身を行に分ける。最後の改行の後ろを、空の行として数えない */
fun String.toLines(): List<String> = removeSuffix("\n").split('\n').map { it.removeSuffix("\r") }
