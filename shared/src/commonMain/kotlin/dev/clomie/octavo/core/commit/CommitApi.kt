package dev.clomie.octavo.core.commit

import dev.clomie.octavo.core.github.CodePlace
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.github.graphql
import dev.clomie.octavo.core.github.mutate
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import kotlin.io.encoding.Base64

/** 手元に clone せずに、GitHub の上でコミットする */
class CommitApi(
    private val gitHub: GitHubClient,
) {
    /**
     * [edit] を [branch] にコミットし、作ったコミットを返す。
     *
     * 行の番号が合わない所を書き換えないように、[branch] のファイルが [LineEdit.commit] の時点と違えば断る。
     */
    suspend fun commit(
        edit: LineEdit,
        branch: String,
        /** コミットの文の 1 行目 */
        headline: String,
        /** コミットの文の、2 行目より後ろ */
        body: String = "",
    ): String {
        val place = edit.place
        val repository =
            gitHub
                .graphql<TipData>(TIP_QUERY) {
                    put("owner", place.repository.owner)
                    put("repo", place.repository.name)
                    put("branch", BRANCH_PREFIX + branch)
                    put("read", "${edit.commit}:${place.path}")
                    put("latest", "$BRANCH_PREFIX$branch:${place.path}")
                }.complete()
                .repository
        val tip = repository.ref?.target?.oid ?: throw GitHubException.Refused("The branch $branch was not found")
        val blob = repository.read?.oid
        val current = blob?.takeIf { it == repository.latest?.oid }?.let { textOf(place.repository, it) }
        if (current == null || edit.shown?.let { current.hasLines(edit.lines, it) } == false) {
            throw GitHubException.Refused("This file has changed on $branch since you opened it")
        }
        val text = current.replaceLines(edit.lines, edit.replacement)
        val committed =
            gitHub.mutate<CommittedNode>(
                "createCommitOnBranch",
                "commit { oid }",
                scope = WORKFLOW_SCOPE.takeIf { place.isWorkflow },
            ) {
                putJsonObject("branch") {
                    put("repositoryNameWithOwner", "${place.repository}")
                    put("branchName", branch)
                }
                put("expectedHeadOid", tip)
                putJsonObject("message") {
                    put("headline", headline)
                    put("body", body)
                }
                putJsonObject("fileChanges") {
                    putJsonArray("additions") {
                        addJsonObject {
                            put("path", place.path)
                            put("contents", Base64.encode(text.encodeToByteArray()))
                        }
                    }
                }
            }
        return committed.commit.oid
    }

    /** [commit] を先端にした新しいブランチを作り、その名前を返す。名前は、GitHub の Web と同じ決め方にする */
    suspend fun createBranch(
        repository: RepositoryRef,
        commit: String,
    ): String {
        val prefix = "${gitHub.graphql<ViewerData>(VIEWER_QUERY).complete().viewer.login}-patch-"
        val node =
            gitHub
                .graphql<BranchesData>(BRANCHES_QUERY) {
                    put("owner", repository.owner)
                    put("repo", repository.name)
                    put("word", prefix)
                }.complete()
                .repository
        val used = node.refs.nodes.map { it.name }
        val name = generateSequence(1) { it + 1 }.map { "$prefix$it" }.first { it !in used }
        gitHub.mutate("createRef") {
            put("repositoryId", node.id)
            put("name", BRANCH_PREFIX + name)
            put("oid", commit)
        }
        return name
    }

    /**
     * [blob] の中身。
     *
     * GraphQL は長い文を途中で切り、ファイルの場所で読む REST API は、シンボリックリンクの代わりに指す先のファイルを返す。
     * どちらも書き戻すと元のファイルを壊すため、blob の ID で読む。
     */
    private suspend fun textOf(
        repository: RepositoryRef,
        blob: String,
    ): String {
        val path = listOf("repos", repository.owner, repository.name, "git", "blobs", blob)
        val bytes = gitHub.read(path, query = emptyMap(), GitHubClient.RAW)
        return try {
            bytes.decodeToString(throwOnInvalidSequence = true)
        } catch (_: CharacterCodingException) {
            throw GitHubException.Refused("Only UTF-8 text can be edited")
        }
    }

    private companion object {
        const val BRANCH_PREFIX = "refs/heads/"

        /** ワークフローのファイルを変えるコミットだけに要る許可 */
        const val WORKFLOW_SCOPE = "workflow"

        const val VIEWER_QUERY = "query { viewer { login } }"
        const val TIP_QUERY = $$"""
            query($owner: String!, $repo: String!, $branch: String!, $read: String!, $latest: String!) {
              repository(owner: $owner, name: $repo) {
                ref(qualifiedName: $branch) { target { oid } }
                read: object(expression: $read) { oid }
                latest: object(expression: $latest) { oid }
              }
            }
        """
        const val BRANCHES_QUERY = $$"""
            query($owner: String!, $repo: String!, $word: String!) {
              repository(owner: $owner, name: $repo) {
                id
                refs(refPrefix: "refs/heads/", first: 100, query: $word) { nodes { name } }
              }
            }
        """
    }
}

private val CodePlace.isWorkflow: Boolean get() = path.startsWith(".github/workflows/")

@Serializable
private class TipData(
    val repository: TipRepository,
)

@Serializable
private class TipRepository(
    val ref: TipNode? = null,
    /** 利用者が読んだ時点のファイル */
    val read: ObjectNode? = null,
    /** ブランチの先端のファイル */
    val latest: ObjectNode? = null,
)

@Serializable
private class TipNode(
    val target: ObjectNode,
)

@Serializable
private class ObjectNode(
    val oid: String,
)

@Serializable
private class CommittedNode(
    val commit: ObjectNode,
)

@Serializable
private class ViewerData(
    val viewer: ViewerNode,
)

@Serializable
private class ViewerNode(
    val login: String,
)

@Serializable
private class BranchesData(
    val repository: BranchesNode,
)

@Serializable
private class BranchesNode(
    val id: String,
    val refs: BranchList,
)

@Serializable
private class BranchList(
    val nodes: List<BranchNode>,
)

@Serializable
private class BranchNode(
    val name: String,
)
