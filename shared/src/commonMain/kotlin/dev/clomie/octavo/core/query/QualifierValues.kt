package dev.clomie.octavo.core.query

import dev.clomie.octavo.core.label.Label
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus

/** 決まっている値と、よく使う値。自由に書くものでは空にする */
internal fun Qualifier.fixedValues(
    scope: QueryScope,
    today: LocalDate,
): List<Suggestion> =
    when (this) {
        in Dates -> datesUntil(today)
        in Numbers -> listOf(">=10", ">=100", ">=1000").map(::Suggestion)
        in PeopleValues -> listOf(Suggestion("@me"))
        Qualifier.Label -> if (scope.repository == null) CommonLabels else emptyList()
        Qualifier.Language -> if (scope.repository == null) CommonLanguages else emptyList()
        else -> words(scope.target).map(::Suggestion)
    }

/** 値の候補を GitHub から読む条件か */
internal fun Qualifier.remoteValues(scope: QueryScope): RemoteValues? {
    val isInRepository = scope.repository != null
    return when (this) {
        Qualifier.User, in PeopleValues -> RemoteValues.People

        Qualifier.Org -> RemoteValues.Organizations

        Qualifier.Repo -> RemoteValues.Repositories

        // GitHub の全体には、ラベル・Milestone・言語・カテゴリの一覧が無い
        Qualifier.Label -> RemoteValues.Labels.takeIf { isInRepository }

        Qualifier.Milestone -> RemoteValues.Milestones.takeIf { isInRepository }

        Qualifier.Language -> RemoteValues.Languages.takeIf { isInRepository }

        Qualifier.Category -> RemoteValues.Categories.takeIf { isInRepository }

        else -> null
    }
}

private val Dates =
    setOf(
        Qualifier.Created,
        Qualifier.Updated,
        Qualifier.Closed,
        Qualifier.Merged,
        Qualifier.Pushed,
        Qualifier.AuthorDate,
        Qualifier.CommitterDate,
    )

private val Numbers =
    setOf(
        Qualifier.Comments,
        Qualifier.Reactions,
        Qualifier.Interactions,
        Qualifier.Stars,
        Qualifier.Forks,
        Qualifier.Topics,
        Qualifier.Followers,
        Qualifier.Repos,
        Qualifier.GoodFirstIssues,
        Qualifier.HelpWantedIssues,
        Qualifier.Size,
    )

private val PeopleValues =
    setOf(
        Qualifier.Author,
        Qualifier.Assignee,
        Qualifier.ReviewRequested,
        Qualifier.ReviewedBy,
        Qualifier.ReviewInvolves,
        Qualifier.Mentions,
        Qualifier.Commenter,
        Qualifier.Involves,
        Qualifier.Committer,
        Qualifier.AnsweredBy,
    )

/** GitHub が新しいリポジトリに用意するラベル */
private val CommonLabels =
    listOf("bug", "enhancement", "documentation", "good first issue", "help wanted", "question").map {
        Suggestion(it, tag = Label(it, it, color = null))
    }

private val CommonLanguages =
    listOf(
        "JavaScript",
        "TypeScript",
        "Python",
        "Java",
        "Kotlin",
        "Swift",
        "Go",
        "Rust",
        "C",
        "C++",
        "C#",
        "Ruby",
        "PHP",
        "Dart",
        "Shell",
        "HTML",
        "CSS",
        "SQL",
        "HCL",
        "Markdown",
        "YAML",
        "JSON",
    ).map(::Suggestion)

private fun datesUntil(today: LocalDate): List<Suggestion> {
    val year = today.year
    return listOf(
        Suggestion(">=${today - DatePeriod(days = 7)}", "Last 7 days"),
        Suggestion(">=${today - DatePeriod(months = 1)}", "Last month"),
        Suggestion(">=$year-01-01", "This year"),
        Suggestion("${year - 1}-01-01..${year - 1}-12-31", "Last year"),
    )
}

private fun Qualifier.words(target: QueryTarget): List<String> =
    when (this) {
        Qualifier.Is -> states(target)
        Qualifier.In -> places(target)
        Qualifier.Sort -> orders(target)
        Qualifier.Has -> if (target == QueryTarget.Issues) IssueParts else listOf("funding-file")
        Qualifier.Linked -> listOf(if (target == QueryTarget.Pulls) "issue" else "pr")
        Qualifier.Type -> types(target)
        Qualifier.No -> parts(target)
        Qualifier.Reason -> reasons(target)
        Qualifier.Fork -> if (target == QueryTarget.Code) listOf("true") else listOf("true", "only")
        else -> CommonWords[this].orEmpty()
    }

/** 探すものによらず同じ値 */
private val CommonWords =
    mapOf(
        Qualifier.Review to listOf("none", "required", "approved", "changes_requested"),
        Qualifier.Status to listOf("success", "failure", "pending"),
        Qualifier.State to listOf("open", "closed"),
        Qualifier.License to listOf("mit", "apache-2.0", "gpl-3.0", "bsd-3-clause", "mpl-2.0", "unlicense"),
    ) +
        listOf(Qualifier.Draft, Qualifier.Merge, Qualifier.Archived, Qualifier.Template, Qualifier.Mirror)
            .associateWith { listOf("true", "false") }

private val IssueParts = listOf("label", "type", "sub-issue", "parent-issue")

private fun states(target: QueryTarget): List<String> =
    when (target) {
        QueryTarget.Pulls -> {
            listOf(
                "open",
                "closed",
                "merged",
                "unmerged",
                "draft",
                "queued",
                "locked",
                "public",
                "private",
            )
        }

        QueryTarget.Issues -> {
            listOf("open", "closed", "blocked", "blocking", "locked", "public", "private")
        }

        QueryTarget.Discussions -> {
            listOf("open", "closed", "answered", "unanswered", "locked", "public", "private")
        }

        QueryTarget.Repositories -> {
            listOf("public", "private", "sponsorable")
        }

        QueryTarget.People -> {
            listOf("sponsorable")
        }

        QueryTarget.Commits, QueryTarget.Code -> {
            listOf("public", "private")
        }
    }

/** 付いていないものを探せる属性 */
private fun parts(target: QueryTarget): List<String> =
    if (target == QueryTarget.Discussions) listOf("label") else listOf("label", "milestone", "assignee", "project")

private fun reasons(target: QueryTarget): List<String> =
    if (target == QueryTarget.Discussions) {
        listOf("resolved", "outdated", "duplicate")
    } else {
        listOf("completed", "not planned", "duplicate")
    }

private fun types(target: QueryTarget): List<String> =
    when (target) {
        // GitHub が organization に初めから用意する、Issue の種類
        QueryTarget.Issues -> listOf("Bug", "Feature", "Task")

        QueryTarget.People -> listOf("user", "org")

        else -> listOf("pr")
    }

private fun places(target: QueryTarget): List<String> =
    when (target) {
        QueryTarget.Pulls, QueryTarget.Issues, QueryTarget.Discussions -> listOf("title", "body", "comments")
        QueryTarget.Repositories -> listOf("name", "description", "topics", "readme")
        QueryTarget.People -> listOf("login", "name", "email")
        QueryTarget.Commits, QueryTarget.Code -> listOf("file", "path")
    }

private fun orders(target: QueryTarget): List<String> =
    when (target) {
        QueryTarget.Pulls, QueryTarget.Issues -> {
            listOf("updated-desc", "created-desc", "created-asc", "comments-desc", "reactions-desc")
        }

        QueryTarget.Discussions -> {
            listOf("updated-desc", "date_created-desc", "date_created-asc", "comments-desc", "reactions-desc", "top")
        }

        QueryTarget.Repositories -> {
            listOf("stars-desc", "forks-desc", "updated-desc")
        }

        QueryTarget.People -> {
            listOf("followers-desc", "repositories-desc", "joined-desc")
        }

        QueryTarget.Commits, QueryTarget.Code -> {
            listOf("author-date-desc", "author-date-asc", "committer-date-desc")
        }
    }
