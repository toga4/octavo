package dev.clomie.octavo.core.attribute

import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.github.TrackedRef
import dev.clomie.octavo.core.github.graphql
import dev.clomie.octavo.core.github.mutate
import dev.clomie.octavo.core.pick.Choice
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put
import kotlin.time.Instant

/** リポジトリの Milestone */
data class Milestone(
    val id: String,
    val title: String,
    /** 期限。決めていなければ null */
    val dueOn: LocalDate? = null,
) : Choice {
    override val key get() = id

    override fun matches(word: String) = title.contains(word, ignoreCase = true)
}

@Serializable
class MilestoneNode(
    private val id: String,
    private val title: String,
    private val dueOn: Instant? = null,
) {
    /** GitHub は、選んだ日を UTC の時刻で返す。端末の時差で読むと、前の日になることがある */
    fun toMilestone() = Milestone(id, title, dueOn?.toLocalDateTime(TimeZone.UTC)?.date)

    companion object {
        const val FIELDS = "id title dueOn"
    }
}

class MilestoneApi(
    private val gitHub: GitHubClient,
) {
    /** [repository] の開いている Milestone を、最近使ったものから順にすべて読む */
    suspend fun open(repository: RepositoryRef): List<Milestone> {
        suspend fun page(after: String?) =
            gitHub
                .graphql<MilestonesData>(MILESTONES_QUERY) {
                    put("owner", repository.owner)
                    put("repo", repository.name)
                    put("after", after)
                }.complete()
                .repository.milestones ?: Nodes.none()
        return page(after = null).all(::page).map { it.toMilestone() }
    }

    /** PR か Issue [ref] の [itemId] に、[milestone] を付ける。null なら外す */
    suspend fun set(
        ref: TrackedRef,
        itemId: String,
        milestone: Milestone?,
    ) {
        val (mutation, idName) =
            when (ref) {
                is PullRequestRef -> "updatePullRequest" to "pullRequestId"
                is IssueRef -> "updateIssue" to "id"
            }
        gitHub.mutate(mutation) {
            put(idName, itemId)
            put("milestoneId", milestone?.id)
        }
    }

    private companion object {
        const val MILESTONES_QUERY = """
            query(${'$'}owner: String!, ${'$'}repo: String!, ${'$'}after: String) {
              repository(owner: ${'$'}owner, name: ${'$'}repo) {
                milestones(
                  first: 100, after: ${'$'}after, states: OPEN, orderBy: {field: UPDATED_AT, direction: DESC}
                ) { ${Nodes.PAGE_INFO} nodes { ${MilestoneNode.FIELDS} } }
              }
            }
        """
    }
}

@Serializable
private class MilestonesData(
    val repository: MilestonesRepository,
)

@Serializable
private class MilestonesRepository(
    val milestones: Nodes<MilestoneNode>? = null,
)
