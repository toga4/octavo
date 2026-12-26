package dev.clomie.octavo.core.github

/** [commit] の時点の [path] の行。[path] が無ければ、GitHub は 404 を返す */
suspend fun GitHubClient.fileLines(
    repository: RepositoryRef,
    commit: String,
    path: String,
): List<String> = file(CodePlace(repository, commit, path)).toLines()

/** ファイルの中身を行に分ける。最後の改行の後ろを、空の行として数えない */
fun String.toLines(): List<String> = removeSuffix("\n").split('\n').map { it.removeSuffix("\r") }

/** [place] のファイルを、[accept] の形式で返す */
suspend fun GitHubClient.file(
    place: CodePlace,
    accept: String = GitHubClient.RAW,
): String = fileBytes(place, accept).decodeToString()

/** [place] のファイルを、[accept] の形式のまま、文字に直さずに返す */
suspend fun GitHubClient.fileBytes(
    place: CodePlace,
    accept: String = GitHubClient.RAW,
): ByteArray {
    val path = listOf("repos", place.repository.owner, place.repository.name, "contents") + place.path.split('/')
    // 版を指定しなければ、既定のブランチになる
    val query = place.revision?.let { mapOf("ref" to it) }.orEmpty()
    return read(path, query, accept)
}
