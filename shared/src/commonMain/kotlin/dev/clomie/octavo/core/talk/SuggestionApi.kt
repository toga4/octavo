package dev.clomie.octavo.core.talk

import dev.clomie.octavo.core.commit.CommitApi
import dev.clomie.octavo.core.commit.LineEdit
import dev.clomie.octavo.core.commit.isSameTextAs
import dev.clomie.octavo.core.github.CodePlace
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.github.LineRange
import dev.clomie.octavo.core.github.RepositoryNode
import dev.clomie.octavo.core.github.graphql
import dev.clomie.octavo.core.markdown.MarkdownBlock
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put

/** レビューのコメントで提案された変更を、PR のブランチにコミットする。GitHub には、専用の API が無い */
class SuggestionApi(
    private val gitHub: GitHubClient,
    private val commits: CommitApi,
) {
    /**
     * 会話 [threadId] のコメント [commentId] にある [shown] を取り込む。
     *
     * 見た後に push やコメントの書き換えがあっても、見ていない変更を取り込まないように、行と提案を読み直し、[shown] と比べる。
     * push の直後は、行の番号が前のコミットのまま残っていることがあるため、置き換える前の行も比べる。
     */
    suspend fun apply(
        threadId: String,
        commentId: String,
        shown: MarkdownBlock.Suggestion,
    ) {
        val (thread, comment) =
            gitHub
                .graphql<SuggestionData>(QUERY) {
                    put("thread", threadId)
                    put("comment", commentId)
                }.complete()
        val last = thread.line?.takeUnless { thread.isOutdated }
        val lines = last?.let { LineRange(minOf(thread.startLine ?: it, it), it) }
        val suggestion = suggestionsIn(comment.body).find { it.joinToString("").isSameTextAs(shown.after) }
        if (lines == null || suggestion == null) throw GitHubException.Refused("Outdated suggestions cannot be applied")
        val pull = thread.pullRequest
        val repository = pull.headRepository?.toRef() ?: throw GitHubException.Refused("The head branch was deleted")
        val _ =
            commits.commit(
                LineEdit(
                    CodePlace(repository, pull.headRefName, thread.path),
                    pull.headRefOid,
                    lines,
                    suggestion,
                    shown.before,
                ),
                pull.headRefName,
                headline = "Apply suggestion from @${comment.author?.login ?: "ghost"}",
                body =
                    comment.author
                        ?.takeUnless { comment.viewerDidAuthor }
                        ?.coAuthorLine
                        .orEmpty(),
            )
    }

    private companion object {
        const val QUERY = $$"""
            query($thread: ID!, $comment: ID!) {
              thread: node(id: $thread) {
                ... on PullRequestReviewThread {
                  path startLine line isOutdated
                  pullRequest { headRefOid headRefName headRepository { $${RepositoryNode.FIELDS_OF_REPOSITORY} } }
                }
              }
              comment: node(id: $comment) {
                ... on PullRequestReviewComment {
                  body viewerDidAuthor
                  author { __typename login ... on User { databaseId name } ... on Bot { databaseId } }
                }
              }
            }
        """
    }
}

/**
 * Markdown の [body] にある、`suggestion` のコードブロックの行。
 *
 * ほかのコードブロックの中に書いた `suggestion` は、提案として読まない。
 */
internal fun suggestionsIn(body: String): List<List<String>> {
    val suggestions = mutableListOf<List<String>>()
    var rest = body.replace("\r\n", "\n").split('\n')
    while (rest.isNotEmpty()) {
        val fence = Fence.startingAt(rest.first())
        rest = rest.drop(1)
        if (fence != null) {
            val content = rest.takeWhile { !fence.isClosedBy(it) }
            rest = rest.drop(content.size + 1)
            if (fence.info == "suggestion") suggestions += content.map(fence::unindent)
        }
    }
    return suggestions
}

/** コードブロックを囲む行 */
private class Fence(
    private val indent: Int,
    private val mark: String,
    val info: String,
) {
    /** 始まりと同じ記号が、始まりと同じかより長く続く行で閉じる */
    fun isClosedBy(line: String): Boolean {
        val text = line.trim()
        return line.indexOf(text) <= MAX_INDENT && text.length >= mark.length && text.all { it == mark[0] }
    }

    /** 始まりの行と同じ幅まで、中の行の字下げを除く */
    fun unindent(line: String): String = line.drop(line.takeWhile { it == ' ' }.length.coerceAtMost(indent))

    companion object {
        /** これより深い字下げは、囲む行ではなく、コードの行になる */
        private const val MAX_INDENT = 3
        private val Start = Regex("""( {0,$MAX_INDENT})(`{3,}(?!.*`)|~{3,})(.*)""")

        fun startingAt(line: String): Fence? =
            Start.matchEntire(line)?.destructured?.let { (indent, mark, info) ->
                Fence(indent.length, mark, info.trim())
            }
    }
}

@Serializable
private data class SuggestionData(
    val thread: SuggestedThread,
    val comment: SuggestedComment,
)

@Serializable
private class SuggestedThread(
    val path: String,
    val startLine: Int? = null,
    val line: Int? = null,
    val isOutdated: Boolean,
    val pullRequest: SuggestedPull,
)

@Serializable
private class SuggestedPull(
    val headRefOid: String,
    val headRefName: String,
    /** fork を消した後は null */
    val headRepository: RepositoryNode? = null,
)

@Serializable
private class SuggestedComment(
    val body: String,
    val viewerDidAuthor: Boolean,
    val author: Suggester? = null,
)

@Serializable
private class Suggester(
    @SerialName("__typename") private val type: String,
    val login: String,
    private val databaseId: Long? = null,
    private val name: String? = null,
) {
    /** GitHub の Web と同じく、提案した人を、コミットの共同の作者にする行 */
    val coAuthorLine: String?
        get() {
            val id = databaseId ?: return null
            val account = if (type == "Bot") "$login[bot]" else login
            return "Co-authored-by: ${name?.ifBlank { null } ?: account} <$id+$account@users.noreply.github.com>"
        }
}
