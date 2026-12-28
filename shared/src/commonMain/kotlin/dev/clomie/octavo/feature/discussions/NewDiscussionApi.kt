package dev.clomie.octavo.feature.discussions

import dev.clomie.octavo.core.discussion.CategoryApi
import dev.clomie.octavo.core.discussion.DiscussionCategory
import dev.clomie.octavo.core.github.DiscussionRef
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.github.graphql
import dev.clomie.octavo.core.github.mutate
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put

class NewDiscussionApi(
    private val gitHub: GitHubClient,
    private val categoryApi: CategoryApi,
) {
    /** 自分が Discussion を作れるカテゴリ。お知らせのカテゴリは、管理する人にだけ返る */
    suspend fun categories(repository: RepositoryRef): List<DiscussionCategory> = categoryApi.assignable(repository)

    /**
     * Discussion を作り、その場所を返す。
     *
     * GitHub の API は、投票の選択肢を受け取らない。投票のカテゴリに作ると、選択肢の無い Discussion になる。
     * カテゴリごとの、質問に答える形の雛形も返さない。
     */
    suspend fun create(
        repository: RepositoryRef,
        category: DiscussionCategory,
        title: String,
        body: String,
    ): DiscussionRef {
        val target =
            gitHub
                .graphql<TargetData>(TARGET_QUERY) {
                    put("owner", repository.owner)
                    put("repo", repository.name)
                }.complete()
                .repository
        val created =
            gitHub.mutate<CreatedNode>("createDiscussion", "discussion { number }") {
                put("repositoryId", target.id)
                put("categoryId", category.id)
                put("title", title)
                put("body", body)
            }
        return DiscussionRef(repository.owner, repository.name, created.discussion.number)
    }

    private companion object {
        const val TARGET_QUERY = """
            query(${'$'}owner: String!, ${'$'}repo: String!) {
              repository(owner: ${'$'}owner, name: ${'$'}repo) { id }
            }
        """
    }
}

@Serializable
private class TargetData(
    val repository: TargetNode,
)

@Serializable
private class TargetNode(
    val id: String,
)

@Serializable
private class CreatedNode(
    val discussion: NumberNode,
)

@Serializable
private class NumberNode(
    val number: Int,
)
