package dev.clomie.octavo

import coil3.ImageLoader
import dev.clomie.octavo.core.actions.ActionsApi
import dev.clomie.octavo.core.artifact.ItemArtifactApi
import dev.clomie.octavo.core.attribute.AttributeApis
import dev.clomie.octavo.core.checks.CauseApi
import dev.clomie.octavo.core.checks.ChecksApi
import dev.clomie.octavo.core.code.DocumentApi
import dev.clomie.octavo.core.code.RefApi
import dev.clomie.octavo.core.code.RepositoryImages
import dev.clomie.octavo.core.commit.CommitApi
import dev.clomie.octavo.core.commit.PullHistoryApi
import dev.clomie.octavo.core.download.FileDownloader
import dev.clomie.octavo.core.formula.FormulaRenderer
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.GitHubLink
import dev.clomie.octavo.core.github.OAuthClient
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.github.Session
import dev.clomie.octavo.core.item.ItemControlApi
import dev.clomie.octavo.core.listing.ItemFilterApi
import dev.clomie.octavo.core.listing.OwnerApi
import dev.clomie.octavo.core.listing.RepositoryFilter
import dev.clomie.octavo.core.markdown.MarkdownRenderers
import dev.clomie.octavo.core.markdown.ReferenceStore
import dev.clomie.octavo.core.mention.PeopleApi
import dev.clomie.octavo.core.mention.ViewerApi
import dev.clomie.octavo.core.notes.Notes
import dev.clomie.octavo.core.platform.Platform
import dev.clomie.octavo.core.post.SourceApi
import dev.clomie.octavo.core.project.ProjectItemApi
import dev.clomie.octavo.core.query.QueryApi
import dev.clomie.octavo.core.reference.ReferenceApi
import dev.clomie.octavo.core.relation.RelationApis
import dev.clomie.octavo.core.release.ReleaseApi
import dev.clomie.octavo.core.release.ReleaseChangesApi
import dev.clomie.octavo.core.repository.PinnedRepositories
import dev.clomie.octavo.core.settings.DisplaySettings
import dev.clomie.octavo.core.settings.InboxSwipes
import dev.clomie.octavo.core.storage.JsonFile
import dev.clomie.octavo.core.talk.TalkApi
import dev.clomie.octavo.core.timeline.LatestApi
import dev.clomie.octavo.core.timeline.TimelineApi
import dev.clomie.octavo.feature.branches.BranchesApi
import dev.clomie.octavo.feature.code.CodeApi
import dev.clomie.octavo.feature.diff.DiffApi
import dev.clomie.octavo.feature.discussion.DiscussionApis
import dev.clomie.octavo.feature.discussions.DiscussionDrafts
import dev.clomie.octavo.feature.discussions.DiscussionsApi
import dev.clomie.octavo.feature.discussions.NewDiscussionApi
import dev.clomie.octavo.feature.file.BlameApi
import dev.clomie.octavo.feature.file.EditDrafts
import dev.clomie.octavo.feature.file.FileApi
import dev.clomie.octavo.feature.file.UsageApi
import dev.clomie.octavo.feature.history.FoundCommits
import dev.clomie.octavo.feature.history.HistoryApi
import dev.clomie.octavo.feature.inbox.InboxApi
import dev.clomie.octavo.feature.issue.IssueApi
import dev.clomie.octavo.feature.issue.IssueChoiceApis
import dev.clomie.octavo.feature.issue.IssueMoveApi
import dev.clomie.octavo.feature.issues.IssueDraft
import dev.clomie.octavo.feature.issues.IssuesApi
import dev.clomie.octavo.feature.issues.NewIssueApi
import dev.clomie.octavo.feature.issues.RepositoryDrafts
import dev.clomie.octavo.feature.job.JobApi
import dev.clomie.octavo.feature.login.DeviceFlow
import dev.clomie.octavo.feature.newpull.NewPullApi
import dev.clomie.octavo.feature.newpull.PullDrafts
import dev.clomie.octavo.feature.overview.OverviewApi
import dev.clomie.octavo.feature.packages.PackagesApi
import dev.clomie.octavo.feature.people.CrowdApi
import dev.clomie.octavo.feature.profile.ActivityApi
import dev.clomie.octavo.feature.profile.ProfileApi
import dev.clomie.octavo.feature.project.ProjectApi
import dev.clomie.octavo.feature.project.ProjectDrafts
import dev.clomie.octavo.feature.projects.ProjectsApi
import dev.clomie.octavo.feature.pull.BranchApi
import dev.clomie.octavo.feature.pull.PullApi
import dev.clomie.octavo.feature.pull.PullChoiceApis
import dev.clomie.octavo.feature.pull.ReviewerApi
import dev.clomie.octavo.feature.pulls.PullsApi
import dev.clomie.octavo.feature.recheck.RecheckApi
import dev.clomie.octavo.feature.releaseeditor.ReleaseDrafts
import dev.clomie.octavo.feature.releaseeditor.ReleaseEditorApi
import dev.clomie.octavo.feature.releases.ReleasesApi
import dev.clomie.octavo.feature.repositories.RepositoriesApi
import dev.clomie.octavo.feature.repository.RepositoryApi
import dev.clomie.octavo.feature.review.ReviewApi
import dev.clomie.octavo.feature.review.ReviewDrafts
import dev.clomie.octavo.feature.run.RunApi
import dev.clomie.octavo.feature.runs.DispatchApi
import dev.clomie.octavo.feature.runs.RunsApi
import dev.clomie.octavo.feature.search.FoundCode
import dev.clomie.octavo.feature.search.RecentSearches
import dev.clomie.octavo.feature.summaries.FoundRepositories
import dev.clomie.octavo.feature.summaries.OwnedRepositories
import dev.clomie.octavo.feature.summaries.StarredRepositories
import dev.clomie.octavo.feature.summaries.SummarySource
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.serialization.serializer

/** アプリが動いている間、1 つだけ作って使い回すもの */
class AppContainer(
    val platform: Platform,
    /** 画面を止めないように、ファイルの読み書きを動かすスレッド */
    private val background: CoroutineDispatcher = Dispatchers.Default,
) {
    private val oauth = OAuthClient(platform.httpEngine, OAUTH_CLIENT_ID)
    val session = Session(platform.tokenStore, oauth::refresh)
    private val gitHub = GitHubClient(platform.httpEngine, session)
    val pullsApi = PullsApi(gitHub)
    val pullApi = PullApi(gitHub)
    val diffApi = DiffApi(gitHub)
    val pullHistoryApi = PullHistoryApi(gitHub)
    val recheckApi = RecheckApi(gitHub)
    val reviewApi = ReviewApi(gitHub)
    val talkApi = TalkApi(gitHub)
    val timelineApi = TimelineApi(gitHub)
    val issuesApi = IssuesApi(gitHub)
    val ownerApi = OwnerApi(gitHub)
    val newIssueApi = NewIssueApi(gitHub)
    val newPullApi = NewPullApi(gitHub)
    val commitApi = CommitApi(gitHub)
    val issueApi = IssueApi(gitHub)
    val itemArtifactApi = ItemArtifactApi(gitHub)
    private val attributeApis = AttributeApis(gitHub)
    val peopleApi = PeopleApi(gitHub)
    val discussionApis = DiscussionApis(gitHub)
    val discussionsApi = DiscussionsApi(gitHub)
    val projectsApi = ProjectsApi(gitHub)
    val projectApi = ProjectApi(gitHub)
    val packagesApi = PackagesApi(gitHub)
    val newDiscussionApi = NewDiscussionApi(gitHub, discussionApis.categories)
    val queryApi =
        QueryApi(gitHub, attributeApis.labels, attributeApis.milestones, peopleApi, discussionApis.categories)
    val itemFilterApi = ItemFilterApi(gitHub, attributeApis.labels, discussionApis.categories, queryApi)
    val causeApi = CauseApi(gitHub)
    val checksApi = ChecksApi(gitHub, causeApi)
    val repositoriesApi = RepositoriesApi(gitHub)
    val repositoryApi = RepositoryApi(gitHub)
    val overviewApi = OverviewApi(gitHub)
    val codeApi = CodeApi(gitHub)
    val fileApi = FileApi(gitHub)
    val blameApi = BlameApi(gitHub)
    val usageApi = UsageApi(gitHub)
    val historyApi = HistoryApi(gitHub)
    val documentApi = DocumentApi(gitHub)
    val refApi = RefApi(gitHub)
    val branchesApi = BranchesApi(gitHub)
    val profileApi = ProfileApi(gitHub, documentApi)
    val activityApi = ActivityApi(gitHub)
    val crowdApi = CrowdApi(gitHub)
    val foundRepositories = FoundRepositories(gitHub)
    val foundCode = FoundCode(gitHub)
    val foundCommits = FoundCommits(gitHub, historyApi)
    val runsApi = RunsApi(gitHub)
    val dispatchApi = DispatchApi(gitHub)
    val actionsApi = ActionsApi(gitHub)
    val runApi = RunApi(gitHub)
    val releaseApi = ReleaseApi(gitHub)
    val releasesApi = ReleasesApi(gitHub)
    val releaseEditorApi = ReleaseEditorApi(gitHub)
    val releaseChangesApi = ReleaseChangesApi(gitHub)
    val downloader = FileDownloader(gitHub, platform.downloadService, CoroutineScope(SupervisorJob() + background))
    val jobApi = JobApi(gitHub)
    private val relationApis = RelationApis(gitHub)
    private val controlApi = ItemControlApi(gitHub)
    val sourceApi = SourceApi(gitHub)
    val projectItemApi = ProjectItemApi(gitHub)
    val pullChoiceApis =
        PullChoiceApis(
            ReviewerApi(gitHub),
            attributeApis,
            relationApis,
            controlApi,
            projectItemApi,
            BranchApi(gitHub),
        )
    val issueChoiceApis =
        IssueChoiceApis(
            attributeApis,
            relationApis,
            controlApi,
            projectItemApi,
            IssueMoveApi(gitHub),
            peopleApi,
        )
    private val referenceApi = ReferenceApi(gitHub)
    val inboxApi = InboxApi(gitHub, referenceApi, LatestApi(gitHub))
    val markdownRenderers =
        MarkdownRenderers(
            platform.diagramRenderer,
            FormulaRenderer(CoroutineScope(SupervisorJob()), platform::openScriptEngine),
            ReferenceStore(referenceApi),
            ViewerApi(gitHub),
        )
    val deviceFlow = DeviceFlow(oauth)

    /** [savedFile] で作ったもの。ほかのプロパティより先に用意する */
    private val savedFiles = mutableListOf<JsonFile<*>>()
    val displaySettings = savedFile("display.json", DisplaySettings())
    val inboxSwipes = savedFile("inbox-swipes.json", InboxSwipes())
    val notes = savedFile("notes.json", Notes())
    val reviewDrafts = savedFile("review-drafts.json", ReviewDrafts())
    val issueDraft = savedFile("issue-draft.json", IssueDraft())
    val repositoryDrafts = savedFile("repository-issue-drafts.json", RepositoryDrafts())
    val discussionDrafts = savedFile("discussion-drafts.json", DiscussionDrafts())

    val pullDrafts = savedFile("pull-drafts.json", PullDrafts())
    val releaseDrafts = savedFile("release-drafts.json", ReleaseDrafts())

    /** ファイルを直している、書きかけの行 */
    val editDrafts = savedFile("edit-drafts.json", EditDrafts())

    /** Project に足す下書きの書きかけ */
    val projectDrafts = savedFile("project-drafts.json", ProjectDrafts())

    /** PR の一覧で選んだ、organization とリポジトリ */
    val pullFilter = savedFile("pull-filter.json", RepositoryFilter())

    /** Issue の一覧で選んだ、organization とリポジトリ */
    val issueFilter = savedFile("issue-filter.json", RepositoryFilter())

    /** リポジトリの一覧の上に固定したもの */
    val pinnedRepositories = savedFile("pinned-repositories.json", PinnedRepositories())
    val recentSearches = savedFile("recent-searches.json", RecentSearches())

    init {
        platform.useImageLoader { context ->
            ImageLoader.Builder(context).components { add(RepositoryImages(gitHub)) }.build()
        }
    }

    private inline fun <reified T> savedFile(
        name: String,
        default: T,
    ) = JsonFile(platform.fileSystem, platform.dataDirectory, name, serializer<T>(), default, background)
        .also { savedFiles += it }

    private val mutableLinks = Channel<GitHubLink>(Channel.CONFLATED)

    /** ほかのアプリや本文から開くように頼まれた URL。ログインが終わるまで待たせる */
    val links: Flow<GitHubLink> = mutableLinks.receiveAsFlow()

    /** 端末に保存したものを読む。ログインの状態が分かると画面が出るため、最後に読む */
    suspend fun restore() {
        savedFiles.forEach { it.load() }
        session.restore()
    }

    /** 本文のリンクの [url] を開く */
    fun openUrl(url: String) {
        val _ = mutableLinks.trySend(GitHubLink.of(url))
    }

    /** ほかのアプリから渡された [text] が含む URL を開く */
    fun openLink(text: String) {
        GitHubLink.find(text)?.let(mutableLinks::trySend)
    }

    /** [login] が持つリポジトリ */
    fun ownedRepositories(login: String): SummarySource = OwnedRepositories(login, gitHub)

    /** [login] が star を付けたリポジトリ */
    fun starredRepositories(login: String): SummarySource = StarredRepositories(login, gitHub)

    companion object {
        /** このアプリのリポジトリ */
        val OwnRepository = RepositoryRef("toga4", "octavo")

        /** 公開してよい値で、Secret ではない */
        private const val OAUTH_CLIENT_ID = "Ov23li92V3bhhscU7IxR"

        /** 組織ごとに、このアプリのアクセスを承認・依頼する画面 */
        const val ORGANIZATION_ACCESS_URL = "https://github.com/settings/connections/applications/$OAUTH_CLIENT_ID"
    }
}
