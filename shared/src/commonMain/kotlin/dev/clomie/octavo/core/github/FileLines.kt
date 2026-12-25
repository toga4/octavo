package dev.clomie.octavo.core.github

/** [commit] の時点の [path] の行。[path] が無ければ、GitHub は 404 を返す */
suspend fun GitHubClient.fileLines(
    ref: PullRequestRef,
    commit: String,
    path: String,
): List<String> =
    fileContent(ref.owner, ref.repo, path, commit)
        .removeSuffix("\n")
        .split('\n')
        .map { it.removeSuffix("\r") }
