package dev.clomie.octavo.core.github

import io.ktor.http.decodeURLPart

/**
 * ファイルとフォルダーの URL は、ブランチの名前とパスの境目が分からない。
 * ここでは最初の `/` で分け、読むときに確かめる。
 */
internal fun parseCode(url: String): GitHubLink? {
    RepositoryUrl.matchEntire(url)?.let { match ->
        val (owner, repo) = match.destructured
        if (owner.lowercase() in ReservedNames) return null
        return GitHubLink.Folder(CodePlace(RepositoryRef(owner, repo.removeSuffix(".git"))))
    }
    val (owner, repo, kind, rest, fragment) = CodeUrl.matchEntire(url)?.destructured ?: return null
    val place = placeOf(RepositoryRef(owner, repo), rest)
    return when (kind.lowercase()) {
        "tree" -> GitHubLink.Folder(place)
        else -> GitHubLink.File(place, linesOf(fragment), isBlame = kind.lowercase() == "blame")
    }
}

internal fun parseHistory(url: String): GitHubLink? {
    val (owner, repo, rest) = HistoryUrl.matchEntire(url)?.destructured ?: return null
    return GitHubLink.History(placeOf(RepositoryRef(owner, repo), rest))
}

/** URL の後ろの、版の名前とパスを続けて書いた [rest] を読む。空なら、既定のブランチの根を指す */
private fun placeOf(
    repository: RepositoryRef,
    rest: String,
): CodePlace {
    val decoded = rest.decodeURLPart()
    return CodePlace(
        repository,
        revision = decoded.substringBefore('/').takeIf { it.isNotEmpty() && it != "HEAD" },
        path = decoded.substringAfter('/', ""),
    )
}

private fun linesOf(fragment: String): LineRange? {
    val (first, last) = Lines.matchEntire(fragment)?.destructured ?: return null
    val start = first.toIntOrNull()?.takeIf { it > 0 } ?: return null
    val end = last.toIntOrNull()?.takeIf { it > 0 } ?: start
    return LineRange(minOf(start, end), maxOf(start, end))
}

private val RepositoryUrl =
    Regex(
        """https?://(?:www\.)?github\.com/([\w-]+)/([\w.-]+)/?(?:[?#].*)?""",
        RegexOption.IGNORE_CASE,
    )

private val CodeUrl =
    Regex(
        """https?://(?:www\.)?github\.com/([\w-]+)/([\w.-]+)/(blob|tree|blame)/([^?#]+?)/?(?:\?[^#]*)?(?:#(.*))?""",
        RegexOption.IGNORE_CASE,
    )

/** 書いた人や日付で絞った一覧は、同じ条件で開けないため、含めない */
private val HistoryUrl =
    Regex(
        """https?://(?:www\.)?github\.com/([\w-]+)/([\w.-]+)/commits(?:/([^?#]+?))?/?(?:#.*)?""",
        RegexOption.IGNORE_CASE,
    )

/** 行の中の位置 (`C5`) は読み飛ばす */
private val Lines = Regex("""L(\d+)(?:C\d+)?(?:-L(\d+)(?:C\d+)?)?""")
