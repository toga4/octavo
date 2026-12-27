package dev.clomie.octavo.core.query

import dev.clomie.octavo.core.attribute.MilestoneApi
import dev.clomie.octavo.core.discussion.CategoryApi
import dev.clomie.octavo.core.github.ActorNode
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.RepositoryNameNode
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.github.SearchTarget
import dev.clomie.octavo.core.github.graphql
import dev.clomie.octavo.core.github.searchPage
import dev.clomie.octavo.core.label.LabelApi
import dev.clomie.octavo.core.mention.PeopleApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put

/** 検索の条件の値を GitHub から読む */
class QueryApi(
    private val gitHub: GitHubClient,
    private val labels: LabelApi,
    private val milestones: MilestoneApi,
    private val people: PeopleApi,
    private val categories: CategoryApi,
) {
    /** 名前が [word] に合う人。[repository] があれば、そこで PR か Issue を書ける人から探す */
    internal suspend fun people(
        repository: RepositoryRef?,
        word: String,
    ): List<Suggestion> =
        when {
            repository != null -> people.search(repository, word).map { Suggestion(it.login, actor = it.actor) }
            word.isEmpty() -> emptyList()
            else -> owners("$word in:login type:user")
        }

    internal suspend fun organizations(word: String): List<Suggestion> =
        if (word.isEmpty()) emptyList() else owners("$word in:login type:org")

    private suspend fun owners(query: String) =
        gitHub
            .searchPage<ActorNode>(
                query,
                "... on User { $OWNER } ... on Organization { $OWNER }",
                null,
                SearchTarget.People,
            ).nodes
            .firstPage()
            .map { it.toActor() }
            .map { Suggestion(it.name, actor = it) }

    /** 名前が [word] に合うリポジトリ。何も書いていなければ、自分のもの。`cli/c` のように持ち主も書いていれば、その中から探す */
    internal suspend fun repositories(word: String): List<Suggestion> {
        val name = word.substringAfter('/')
        val query =
            when {
                word.isEmpty() -> "user:@me sort:updated-desc"
                '/' in word -> "user:${word.substringBefore('/')} $name ${if (name.isEmpty()) "" else "in:name"}"
                else -> "$word in:name sort:stars-desc"
            }
        return gitHub
            .searchPage<RepositoryNameNode>(
                query.trim(),
                "... on Repository { ${RepositoryNameNode.FIELDS_OF_REPOSITORY} }",
                after = null,
                SearchTarget.Repositories,
            ).nodes
            .firstPage()
            .map { Suggestion("${it.toRef()}") }
    }

    internal suspend fun labels(repository: RepositoryRef): List<Suggestion> =
        labels.all(repository).map { Suggestion(it.name, tag = it) }

    internal suspend fun milestones(repository: RepositoryRef): List<Suggestion> =
        milestones.open(repository).map { Suggestion(it.title) }

    internal suspend fun categories(repository: RepositoryRef): List<Suggestion> =
        categories.all(repository).map { Suggestion(it.name, "${it.emoji} ${it.name}") }

    /** [repository] で使っている言語を、多い順に読む */
    internal suspend fun languages(repository: RepositoryRef): List<Suggestion> =
        gitHub
            .graphql<LanguagesData>(LANGUAGES_QUERY) {
                put("owner", repository.owner)
                put("repo", repository.name)
            }.complete()
            .repository.languages
            ?.nodes
            .orEmpty()
            .map { Suggestion(it.name) }

    private companion object {
        const val OWNER = ActorNode.FIELDS
        const val LANGUAGES_QUERY = """
            query(${'$'}owner: String!, ${'$'}repo: String!) {
              repository(owner: ${'$'}owner, name: ${'$'}repo) {
                languages(first: 50, orderBy: {field: SIZE, direction: DESC}) { nodes { name } }
              }
            }
        """
    }
}

@Serializable
private class LanguagesData(
    val repository: LanguagesRepository,
)

@Serializable
private class LanguagesRepository(
    val languages: Languages? = null,
)

@Serializable
private class Languages(
    val nodes: List<LanguageNode>,
)

@Serializable
private class LanguageNode(
    val name: String,
)
