package dev.clomie.octavo.feature.file

import dev.clomie.octavo.core.code.SourceLine
import dev.clomie.octavo.core.diff.Syntax
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.github.get
import dev.clomie.octavo.core.github.graphql
import dev.clomie.octavo.core.github.toLines
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put

class UsageApi(
    private val gitHub: GitHubClient,
    private val computation: CoroutineDispatcher = Dispatchers.Default,
) {
    /**
     * [file] と同じ言語のほかのファイルから、[name] を書いてある行を探し、見つけた分から順に [onFound] へ渡す。
     *
     * GitHub に、名前から定義を引く API は無い。
     * コード検索で名前を含むファイルを絞り、見ているコミットの中身を読んで、行をこのアプリで決める。
     * 検索は既定のブランチだけを探すため、見ているブランチにしか無いファイルは見つからない。
     *
     * 多すぎて、読んでいないファイルがあれば true を返す。
     */
    suspend fun search(
        file: OpenedFile,
        name: String,
        onFound: (List<Usage>) -> Unit,
    ): Boolean =
        coroutineScope {
            val repository = file.place.repository
            val extensions = Syntax.of(file.place.path)?.extensions.orEmpty()
            val query =
                listOf("\"$name\"", "repo:${repository.owner}/${repository.name}") + extensions.map { "extension:$it" }
            val result =
                gitHub.get<SearchNode>(
                    "search",
                    "code",
                    query = mapOf("q" to query.joinToString(" "), "per_page" to "$MAX_FILES"),
                )
            result.items
                .map { it.path }
                .filter { it != file.place.path }
                .chunked(CHUNK_SIZE)
                .map { paths -> async { read(repository, file.commit, paths, name) } }
                .forEach { onFound(it.await()) }
            result.totalCount > result.items.size
        }

    private suspend fun read(
        repository: RepositoryRef,
        commit: String,
        paths: List<String>,
        name: String,
    ): List<Usage> {
        val arguments = paths.indices.joinToString("") { ", ${'$'}file$it: String!" }
        val objects =
            paths.indices.joinToString(" ") { "file$it: object(expression: ${'$'}file$it) { ... on Blob { text } }" }
        val query =
            "query(${'$'}owner: String!, ${'$'}repo: String!$arguments) { " +
                "repository(owner: ${'$'}owner, name: ${'$'}repo) { $objects } }"
        val found =
            gitHub
                .graphql<FilesData>(query) {
                    put("owner", repository.owner)
                    put("repo", repository.name)
                    paths.forEachIndexed { index, path -> put("file$index", "$commit:$path") }
                }.complete()
                .repository
        return withContext(computation) {
            paths.flatMapIndexed { index, path ->
                // 見ているコミットに無いファイルは、null になる
                val text = found["file$index"]?.text ?: return@flatMapIndexed emptyList()
                findUsages(path, SourceLine.readAll(path, text.toLines()), name)
            }
        }
    }

    private companion object {
        /** 検索の応答の、1 ページの上限 */
        const val MAX_FILES = 100
        const val CHUNK_SIZE = 25
    }
}

@Serializable
private class SearchNode(
    @SerialName("total_count") val totalCount: Int,
    val items: List<FoundFileNode>,
)

@Serializable
private class FoundFileNode(
    val path: String,
)

@Serializable
private class FilesData(
    val repository: Map<String, TextNode?>,
)

@Serializable
private class TextNode(
    /** バイナリなら null */
    val text: String? = null,
)
