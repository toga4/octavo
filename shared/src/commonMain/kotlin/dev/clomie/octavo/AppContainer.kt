package dev.clomie.octavo

import dev.clomie.octavo.core.checks.ChecksApi
import dev.clomie.octavo.core.formula.FormulaRenderer
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.GitHubLink
import dev.clomie.octavo.core.github.Session
import dev.clomie.octavo.core.label.LabelApi
import dev.clomie.octavo.core.listing.RepositoryFilter
import dev.clomie.octavo.core.markdown.MarkdownRenderers
import dev.clomie.octavo.core.mention.PeopleApi
import dev.clomie.octavo.core.notes.Notes
import dev.clomie.octavo.core.platform.Platform
import dev.clomie.octavo.core.settings.DisplaySettings
import dev.clomie.octavo.core.storage.JsonFile
import dev.clomie.octavo.core.talk.TalkApi
import dev.clomie.octavo.feature.diff.DiffApi
import dev.clomie.octavo.feature.issue.AssigneeApi
import dev.clomie.octavo.feature.issue.IssueApi
import dev.clomie.octavo.feature.issues.IssueDraft
import dev.clomie.octavo.feature.issues.IssuesApi
import dev.clomie.octavo.feature.issues.NewIssueApi
import dev.clomie.octavo.feature.login.DeviceFlow
import dev.clomie.octavo.feature.pull.PullApi
import dev.clomie.octavo.feature.pull.ReviewerApi
import dev.clomie.octavo.feature.pulls.PullsApi
import dev.clomie.octavo.feature.recheck.RecheckApi
import dev.clomie.octavo.feature.review.ReviewApi
import dev.clomie.octavo.feature.review.ReviewDrafts
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.serialization.serializer

/** アプリが動いている間、1 つだけ作って使い回すもの */
class AppContainer(
    val platform: Platform,
) {
    val session = Session(platform.tokenStore)
    private val gitHub = GitHubClient(platform.httpEngine, session)
    val pullsApi = PullsApi(gitHub)
    val pullApi = PullApi(gitHub)
    val reviewerApi = ReviewerApi(gitHub)
    val diffApi = DiffApi(gitHub)
    val recheckApi = RecheckApi(gitHub)
    val reviewApi = ReviewApi(gitHub)
    val talkApi = TalkApi(gitHub)
    val issuesApi = IssuesApi(gitHub)
    val newIssueApi = NewIssueApi(gitHub)
    val issueApi = IssueApi(gitHub)
    val assigneeApi = AssigneeApi(gitHub)
    val labelApi = LabelApi(gitHub)
    val checksApi = ChecksApi(gitHub)
    val peopleApi = PeopleApi(gitHub)
    val markdownRenderers =
        MarkdownRenderers(
            platform.diagramRenderer,
            FormulaRenderer(CoroutineScope(SupervisorJob()), platform::openScriptEngine),
        )
    val deviceFlow = DeviceFlow(platform.httpEngine, OAUTH_CLIENT_ID)

    val displaySettings =
        JsonFile(
            platform.fileSystem,
            platform.dataDirectory,
            "display.json",
            serializer<DisplaySettings>(),
            default = DisplaySettings(),
        )

    val notes =
        JsonFile(platform.fileSystem, platform.dataDirectory, "notes.json", serializer<Notes>(), default = Notes())

    val reviewDrafts =
        JsonFile(
            platform.fileSystem,
            platform.dataDirectory,
            "review-drafts.json",
            serializer<ReviewDrafts>(),
            default = ReviewDrafts(),
        )

    val issueDraft =
        JsonFile(
            platform.fileSystem,
            platform.dataDirectory,
            "issue-draft.json",
            serializer<IssueDraft>(),
            default = IssueDraft(),
        )

    /** PR の一覧で選んだ、organization とリポジトリ */
    val pullFilter = repositoryFilter("pull-filter.json")

    /** Issue の一覧で選んだ、organization とリポジトリ */
    val issueFilter = repositoryFilter("issue-filter.json")

    private fun repositoryFilter(name: String) =
        JsonFile(
            platform.fileSystem,
            platform.dataDirectory,
            name,
            serializer<RepositoryFilter>(),
            default = RepositoryFilter(),
        )

    private val mutableLinks = Channel<GitHubLink>(Channel.CONFLATED)

    /** ほかのアプリや本文から開くように頼まれた URL。ログインが終わるまで待たせる */
    val links: Flow<GitHubLink> = mutableLinks.receiveAsFlow()

    /** 端末に保存したものを読む。ログインの状態が分かると画面が出るため、最後に読む */
    suspend fun restore() {
        displaySettings.load()
        notes.load()
        reviewDrafts.load()
        issueDraft.load()
        pullFilter.load()
        issueFilter.load()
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

    companion object {
        /** 公開してよい値で、Secret ではない */
        private const val OAUTH_CLIENT_ID = "Ov23li92V3bhhscU7IxR"

        /** 組織ごとに、このアプリのアクセスを承認・依頼する画面 */
        const val ORGANIZATION_ACCESS_URL = "https://github.com/settings/connections/applications/$OAUTH_CLIENT_ID"
    }
}
