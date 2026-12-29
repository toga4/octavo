package dev.clomie.octavo.feature.diff

import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.github.graphql
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put
import kotlin.time.Duration.Companion.seconds

/** 変えたファイル。[isRemoved] なら、変更前の版にだけある */
internal class ChangedPath(
    val path: String,
    val isRemoved: Boolean,
)

/** GitHub が生成ファイルと判定したものを調べる */
internal class GeneratedFiles(
    private val gitHub: GitHubClient,
) {
    /** [patches] を、種類を調べて [DiffFile] にする。[head] は変更後の、[base] は変更前のコミット */
    suspend fun toFiles(
        repository: RepositoryRef,
        head: String,
        base: String,
        patches: List<PatchNode>,
    ): List<DiffFile> {
        val changed = patches.map { ChangedPath(it.filename, isRemoved = it.isRemoved) }
        val generated = find(repository, head, base, changed)
        return patches.map { it.toFile(isGenerated = it.filename in generated) }
    }

    /**
     * GitHub が、`.gitattributes` の `linguist-generated` や内容から、生成ファイルと判定したもの。
     *
     * 判定は補助の情報で、読めなくても差分は読めるため、GitHub が返せなければ空にして、ファイル名だけで種類を決める。
     * GitHub が判定に 10 秒以上かけることもあるため、[PATIENCE] を過ぎた分も、同じように扱う。
     * 10 MB を超えるファイルは、GitHub が判定を断る。人が書く大きさではないため、生成ファイルとみなす。
     */
    suspend fun find(
        repository: RepositoryRef,
        head: String,
        base: String,
        changed: List<ChangedPath>,
    ): Set<String> =
        try {
            coroutineScope {
                changed
                    .groupBy { if (it.isRemoved) base else head }
                    .flatMap { (commit, files) -> files.map { it.path }.chunked(GENERATED_CHUNK).map { commit to it } }
                    .map { (commit, paths) ->
                        async { withTimeoutOrNull(PATIENCE) { find(repository, commit, paths) }.orEmpty() }
                    }.awaitAll()
                    .flatten()
                    .toSet()
            }
        } catch (e: GitHubException.SignedOut) {
            // ログインが切れたときは、差分の読み込みも同じ理由で失敗するため、ここで隠さない
            throw e
        } catch (_: GitHubException) {
            emptySet()
        }

    private suspend fun find(
        repository: RepositoryRef,
        commit: String,
        paths: List<String>,
    ): List<String> {
        val parameters = paths.indices.joinToString("") { ", \$p$it: String!" }
        val fields = paths.indices.joinToString(" ") { "f$it: file(path: \$p$it) { isGenerated }" }
        val response =
            gitHub
                .graphql<GeneratedData>(
                    "query(\$owner: String!, \$repo: String!, \$commit: GitObjectID!$parameters) { " +
                        "repository(owner: \$owner, name: \$repo) { " +
                        "object(oid: \$commit) { ... on Commit { $fields } } } }",
                ) {
                    put("owner", repository.owner)
                    put("repo", repository.name)
                    put("commit", commit)
                    paths.forEachIndexed { index, path -> put("p$index", path) }
                }
        val files =
            response.readable.repository.files
                .orEmpty()
        val tooLarge = response.errors.filter { it.type == TOO_LARGE }.mapNotNullTo(mutableSetOf()) { it.field }
        return paths.filterIndexed { index, _ -> files["f$index"]?.isGenerated == true || "f$index" in tooLarge }
    }

    private companion object {
        /** 1 回に多く問い合わせると遅いため、分けて並行に問い合わせる */
        const val GENERATED_CHUNK = 40

        /** 判定を待つ時間。待つ間は、差分を見せられない。ログインが切れたかを確かめるのにかかる 4 秒より長くする */
        val PATIENCE = 5.seconds

        /** GitHub が、10 MB を超えるファイルの判定を断るときのエラーの種類 */
        const val TOO_LARGE = "UNPROCESSABLE"
    }
}

@Serializable
private class GeneratedData(
    val repository: GeneratedRepositoryNode,
)

@Serializable
private class GeneratedRepositoryNode(
    @SerialName("object") val files: Map<String, FileNode?>? = null,
)

@Serializable
private class FileNode(
    val isGenerated: Boolean,
)
