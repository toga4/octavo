package dev.clomie.octavo.core.query

import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.query.QueryTarget.Code
import dev.clomie.octavo.core.query.QueryTarget.Commits
import dev.clomie.octavo.core.query.QueryTarget.Discussions
import dev.clomie.octavo.core.query.QueryTarget.Issues
import dev.clomie.octavo.core.query.QueryTarget.People
import dev.clomie.octavo.core.query.QueryTarget.Pulls
import dev.clomie.octavo.core.query.QueryTarget.Repositories

/** GitHub の検索で探すもの。使える条件が、種類ごとに違う */
enum class QueryTarget(
    internal val noun: String,
) {
    Pulls("pull requests"),
    Issues("issues"),
    Code("code"),
    Commits("commits"),
    Repositories("repositories"),
    People("people"),
    Discussions("discussions"),
}

/**
 * `label:bug` のように、[key] と値を「:」でつないで書く、GitHub の検索の条件。
 *
 * [targets] は、条件を付けると GitHub が実際に絞った種類である。[Team] と [Project] だけは試せておらず、ドキュメントに従う。
 */
enum class Qualifier(
    val key: String,
    val targets: Set<QueryTarget>,
) {
    Is("is", Pulls, Issues, Commits, Repositories, People, Discussions),
    Author("author", Pulls, Issues, Commits, Discussions),
    Label("label", Pulls, Issues, Discussions),
    Category("category", Discussions),
    Assignee("assignee", Pulls, Issues),
    Review("review", Pulls),
    ReviewRequested("review-requested", Pulls),
    ReviewedBy("reviewed-by", Pulls),
    ReviewInvolves("review-involves", Pulls),
    Status("status", Pulls),
    Milestone("milestone", Pulls, Issues),
    Type("type", Pulls, Issues, People),
    Language("language", Code, Repositories, People, Pulls, Issues),
    Path("path", Code),
    Filename("filename", Code),
    Extension("extension", Code),
    Stars("stars", Repositories),
    Topic("topic", Repositories),
    Location("location", People),
    In("in", Pulls, Issues, Code, Repositories, People, Discussions),
    No("no", Pulls, Issues, Discussions),
    Has("has", Issues, Repositories),
    Linked("linked", Pulls, Issues),
    Reason("reason", Issues, Discussions),
    Mentions("mentions", Pulls, Issues),
    Commenter("commenter", Pulls, Issues, Discussions),
    AnsweredBy("answered-by", Discussions),
    Involves("involves", Pulls, Issues, Discussions),
    Team("team", Pulls, Issues),
    Project("project", Pulls, Issues),
    Head("head", Pulls),
    Base("base", Pulls),
    Draft("draft", Pulls),
    State("state", Pulls, Issues),
    Created("created", Pulls, Issues, Repositories, People, Discussions),
    Updated("updated", Pulls, Issues, Discussions),
    Closed("closed", Pulls, Issues, Discussions),
    Merged("merged", Pulls),
    Comments("comments", Pulls, Issues, Discussions),
    Reactions("reactions", Pulls, Issues),
    Interactions("interactions", Pulls, Issues),
    AuthorDate("author-date", Commits),
    CommitterDate("committer-date", Commits),
    Committer("committer", Commits),
    AuthorName("author-name", Commits),
    AuthorEmail("author-email", Commits),
    CommitterName("committer-name", Commits),
    CommitterEmail("committer-email", Commits),
    Merge("merge", Commits),
    Hash("hash", Commits),
    Parent("parent", Commits),
    Tree("tree", Commits),
    Pushed("pushed", Repositories),
    Forks("forks", Repositories),
    Fork("fork", Code, Repositories),
    License("license", Repositories),
    Topics("topics", Repositories),
    Size("size", Code, Repositories),
    Followers("followers", Repositories, People),
    Repos("repos", People),
    GoodFirstIssues("good-first-issues", Repositories),
    HelpWantedIssues("help-wanted-issues", Repositories),
    Template("template", Repositories),
    Mirror("mirror", Repositories),
    Archived("archived", Pulls, Issues, Repositories),
    Sort("sort", Pulls, Issues, Commits, Repositories, People, Discussions),
    Repo("repo", QueryTarget.entries.toSet() - People),
    Org("org", QueryTarget.entries.toSet()),
    User("user", QueryTarget.entries.toSet()),
    ;

    constructor(key: String, vararg targets: QueryTarget) : this(key, targets.toSet())

    companion object {
        /** 探す場所を決める条件 */
        internal val Places = setOf(Repo, Org, User)
        private val byKey = entries.associateBy { it.key }

        fun of(key: String): Qualifier? = byKey[key.lowercase()]
    }
}

/** 検索で探すものと、探す場所 */
data class QueryScope(
    val target: QueryTarget,
    /** null なら GitHub の全体 */
    val repository: RepositoryRef? = null,
) {
    /** [qualifier] で絞れる。1 つのリポジトリの中を探すときは、ほかの場所の条件を捨てる */
    internal fun accepts(qualifier: Qualifier) =
        target in qualifier.targets && (repository == null || qualifier !in Qualifier.Places)

    /** [words] に書いた条件のうち、絞れないもの */
    internal fun rejected(words: String): List<Qualifier> =
        words
            .toSearchTerms()
            .mapNotNull { it.qualifier }
            .filterNot(::accepts)
            .distinct()
}
