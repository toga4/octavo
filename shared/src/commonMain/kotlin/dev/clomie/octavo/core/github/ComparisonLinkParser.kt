package dev.clomie.octavo.core.github

import dev.clomie.octavo.core.diff.DiffAnchor

// 2 つの版の比較と、そこから PR を作る画面の URL

internal fun parseComparison(url: String): GitHubLink? {
    val (owner, repo, before, dots, after) = ComparisonUrl.matchEntire(url)?.destructured ?: return null
    if (NewPullQuery.containsMatchIn(url) || after.endsWith(".diff") || after.endsWith(".patch")) return null
    return GitHubLink.Comparison(
        RepositoryRef(owner, repo),
        before.decodeUrl() ?: return null,
        after.decodeUrl() ?: return null,
        isDirect = dots == "..",
        DiffAnchor.of(url),
    )
}

internal fun parseNewPull(url: String): GitHubLink? {
    val (owner, repo, before, after, query) = NewPullUrl.matchEntire(url)?.destructured ?: return null
    if (after.endsWith(".diff") || after.endsWith(".patch")) return null
    // fork のブランチからは、アプリで作れない。同じリポジトリのブランチにも、持ち主の名前を付けた URL がある
    val names = listOf(before, after).map { it.decodeUrl()?.removePrefix("$owner:") ?: return null }
    if (names.any { ':' in it || ".." in it }) return null
    val (base, head) = names.map { it.ifEmpty { null } }
    return GitHubLink.NewPull(
        RepositoryRef(owner, repo),
        base,
        head,
        title = query.queryValue("title"),
        body = query.queryValue("body"),
    )
}

/** URL の `?` の後ろにある [name] の値。無いか、空なら null */
internal fun String.queryValue(name: String): String? =
    split('&')
        .firstOrNull { it.startsWith("$name=") }
        ?.substringAfter('=')
        ?.decodeUrl(plusIsSpace = true)
        ?.takeIf { it.isNotBlank() }

/** ブランチとタグの名前は `/` を含むことがあるが、`..` は含まない。片方の名前だけの URL は、PR を作る画面を開く */
private val ComparisonUrl =
    Regex(
        """https?://(?:www\.)?github\.com/([\w-]+)/([\w.-]+)/compare/([^?#]+?)(\.{2,3})([^?#]+?)/?(?:[?#].*)?""",
        RegexOption.IGNORE_CASE,
    )

/** PR を作る画面。`pull/new` は、`git push` が表示する URL である。比較の URL と重なるため、後で試す */
private val NewPullUrl =
    Regex(
        """https?://(?:www\.)?github\.com/([\w-]+)/([\w.-]+)/(?:compare|pull/new)""" +
            """(?:/(?:([^?#]+?)\.{3})?([^?#]+?))?/?(?:\?([^#]*))?(?:#.*)?""",
        RegexOption.IGNORE_CASE,
    )

/** 比較の URL に付けると、PR を作る画面が開く */
private val NewPullQuery = Regex("""\?(?:[^#]*&)?(?:expand|quick_pull)=1""")
