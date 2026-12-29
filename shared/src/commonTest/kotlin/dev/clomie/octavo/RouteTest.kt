package dev.clomie.octavo

import androidx.navigation3.runtime.NavKey
import dev.clomie.octavo.core.actions.RunEvent
import dev.clomie.octavo.core.actions.RunQuery
import dev.clomie.octavo.core.actions.RunState
import dev.clomie.octavo.core.code.CodeHit
import dev.clomie.octavo.core.diff.DiffAnchor
import dev.clomie.octavo.core.diff.DiffPlace
import dev.clomie.octavo.core.diff.DiffPosition
import dev.clomie.octavo.core.diff.DiffSide
import dev.clomie.octavo.core.github.BranchView
import dev.clomie.octavo.core.github.CodePlace
import dev.clomie.octavo.core.github.DiscussionRef
import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.core.github.ItemAnchor
import dev.clomie.octavo.core.github.ItemArtifactRef
import dev.clomie.octavo.core.github.JobRef
import dev.clomie.octavo.core.github.LineRange
import dev.clomie.octavo.core.github.PackageRef
import dev.clomie.octavo.core.github.PackageType
import dev.clomie.octavo.core.github.PeopleGroup
import dev.clomie.octavo.core.github.ProjectRef
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.ReleaseRef
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.github.RunRef
import dev.clomie.octavo.core.label.Label
import dev.clomie.octavo.core.label.LabelColor
import dev.clomie.octavo.feature.profile.ProfileTab
import dev.clomie.octavo.feature.pull.PullTab
import dev.clomie.octavo.feature.pull.PullView
import dev.clomie.octavo.feature.repository.RepositoryTab
import dev.clomie.octavo.feature.search.SearchKind
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.PolymorphicSerializer
import kotlinx.serialization.descriptors.elementNames
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalSerializationApi::class)
class RouteTest {
    private val json = Json { serializersModule = RouteConfiguration.serializersModule }
    private val serializer = PolymorphicSerializer(NavKey::class)
    private val pull = PullRequestRef("toga4", "octavo", 42)
    private val run = RunRef(RepositoryRef("toga4", "octavo"), 5000)
    private val routes =
        listOf(
            Route.Home,
            Route.Pull(pull),
            Route.Pull(pull, PullView(PullTab.Activity)),
            Route.Pull(pull, DiffPlace(DiffPosition("a.kt", line = 3), "abc1234", showsCommits = true)),
            Route.Diff(pull),
            Route.Diff(pull, DiffPosition("a.kt", line = 3)),
            Route.Diff(pull, commit = "abc1234", showsCommits = true),
            Route.Checks(pull),
            Route.Talk(pull),
            Route.Review(pull, "head"),
            Route.Recheck(pull),
            Route.Commits(pull),
            Route.Commit(pull, "abc1234"),
            Route.Commit(pull, "abc1234", DiffPosition("a.kt", line = 3)),
            Route.Branches(run.repository, BranchView.Stale),
            Route.History(CodePlace(run.repository, "main", "src")),
            Route.RepositoryCommit(run.repository, "abc1234"),
            Route.RepositoryCommit(run.repository, "abc1234", DiffPosition("a.kt", line = 3)),
            Route.CommitChecks(run.repository, "abc1234"),
            Route.Comparison(run.repository, "v1", "v2"),
            Route.NewPull(run.repository),
            Route.NewPull(run.repository, "main", "topic", "題名", "本文"),
            Route.Comparison(run.repository, "v1", "v2", anchor = DiffAnchor("0123abc")),
            Route.RepositoryCommit(
                run.repository,
                "abc1234",
                anchor = DiffAnchor("0123abc", DiffAnchor.Line(DiffSide.Before, 3)),
            ),
            Route.Pull(pull, DiffPlace(anchor = DiffAnchor("0123abc"))),
            Route.Comparison(run.repository, "0123abc", "abc1234", isDirect = true, pull),
            Route.Issue(IssueRef("toga4", "octavo", 7)),
            Route.ItemArtifact(ItemArtifactRef(IssueRef("toga4", "octavo", 7), 1)),
            Route.ItemArtifact(ItemArtifactRef(PullRequestRef("toga4", "octavo", 42), 1)),
            Route.Issue(IssueRef("toga4", "octavo", 7), ItemAnchor("event-1")),
            Route.Pull(pull, PullView(PullTab.Activity, anchor = ItemAnchor("issuecomment-1"))),
            Route.Discussion(DiscussionRef("toga4", "octavo", 7), ItemAnchor("discussioncomment-1")),
            Route.Project(ProjectRef("toga4", isOrganization = false, 1), view = 2),
            Route.Package(PackageRef("toga4", isOrganization = null, PackageType.Container, "octavo/ci")),
            Route.Settings,
            Route.Licenses,
            Route.Repository(run.repository),
            Route.Repository(run.repository, tab = RepositoryTab.Releases),
            Route.Repository(run.repository, tab = RepositoryTab.Issues),
            Route.Repository(
                run.repository,
                tab = RepositoryTab.Pulls,
                pressed = Route.PressedLabel(Label("l1", "不具合", LabelColor.parse("d73a4a"), "直すもの"), number = 42),
            ),
            Route.Repository(run.repository, tab = RepositoryTab.Code),
            Route.Repository(run.repository, target = CodePlace(run.repository, "main", "src")),
            Route.Repository(
                run.repository,
                tab = RepositoryTab.Actions,
                runs = RunQuery("ci.yaml", RunState.Failed, "main", RunEvent.Push, "hana-k"),
            ),
            Route.Release(ReleaseRef(run.repository, "v0.1.202")),
            Route.ReleaseEditor(run.repository, id = 7),
            Route.ReleaseEditor(run.repository, null, "v0.2.0", "topic", "題名", "本文"),
            Route.Run(run),
            Route.Run(run, attempt = 1),
            Route.Job(JobRef(run, 7)),
            Route.File(CodePlace(run.repository, "main", "src/a.kt")),
            Route.File(CodePlace(run.repository, "main", "src/a.kt"), "c0ffee", LineRange(1, 3)),
            Route.File(CodePlace(run.repository, "main", "src/a.kt"), isBlame = true, line = 3, name = "load"),
            Route.File(CodePlace(run.repository, null, "a.kt"), "c0ffee", hit = CodeHit("a\nb", start = 2, end = 3)),
            Route.File(CodePlace(run.repository, "main", "a.md"), heading = "使い方"),
            Route.File(CodePlace(run.repository, "main", "a.kt"), line = 3, name = "load", showsUsages = true),
            Route.Repository(run.repository, heading = "使い方"),
            Route.Profile("hana-k"),
            Route.Profile("hana-k", ProfileTab.Stars),
            Route.People("hana-k", PeopleGroup.Followers),
            Route.Search(),
            Route.Search(run.repository, SearchKind.Issues, "一覧"),
        )

    /** 登録が漏れた画面は、開いたままアプリを離れたときに保存に失敗し、アプリが落ちる */
    @Test
    fun savesAndRestoresEveryRoute() {
        for (route in routes) {
            assertEquals(route, json.decodeFromString(serializer, json.encodeToString(serializer, route)))
        }
        val all =
            Route
                .serializer()
                .descriptor
                .getElementDescriptor(1)
                .elementNames
        assertEquals(all.toSet(), routes.map(::storedName).toSet())
    }

    /** リポジトリを決め忘れた画面では、選んだコードを探す項目が出ない */
    @Test
    fun knowsRepository() {
        val outside = routes.filter { it.repository == null }.map { storedName(it).substringAfterLast('.') }

        assertEquals(
            setOf("Pulls", "Settings", "Licenses", "Profile", "People", "Project", "Package", "Search"),
            outside.toSet(),
        )
        assertEquals(setOf(run.repository), routes.mapNotNull { it.repository }.toSet())
    }

    /** 前の版が保存した画面の場所を読めないと、アプリを更新した後に落ちる。画面の名前を変えても、保存する名前は変えない */
    @Test
    fun keepsStoredNames() {
        val names =
            listOf("Pulls", "Pull", "Diff", "Checks", "Talk", "Review", "Recheck", "Commits", "Commit") +
                listOf(
                    "Branches",
                    "History",
                    "RepositoryCommit",
                    "CommitChecks",
                    "Comparison",
                    "NewPull",
                    "Issue",
                    "ItemArtifact",
                    "Discussion",
                    "Project",
                    "Package",
                    "Settings",
                    "Licenses",
                    "Repository",
                    "Release",
                    "ReleaseEditor",
                    "Run",
                    "Job",
                    "File",
                    "Profile",
                    "People",
                    "Search",
                )

        assertEquals(names.map { "dev.clomie.octavo.Route.$it" }, routes.map(::storedName).distinct())
    }

    /**
     * 前の版が保存した PR の場所には、タブが無い。前の版だけにあった画面は、今の画面のタブで見せる。
     * リポジトリの場所には、実行の一覧を絞る条件が無い。コードのタブで開いたフォルダーには、タブを書いていない。
     */
    @Test
    fun readsPlacesOfFormerVersions() {
        val ref = """{"owner":"toga4","repo":"octavo","number":42}"""
        val repository = """{"owner":"toga4","name":"octavo"}"""
        val item = """"owner":"toga4","repo":"octavo""""
        val stored =
            mapOf(
                """"Pull","ref":$ref""" to Route.Pull(pull),
                """"Talk","ref":$ref""" to Route.Pull(pull, PullView(PullTab.Activity)),
                """"Diff","ref":$ref,"target":{"path":"a.kt","line":3}""" to
                    Route.Pull(pull, DiffPlace(DiffPosition("a.kt", line = 3))),
                """"Commits","ref":$ref""" to Route.Pull(pull, DiffPlace(showsCommits = true)),
                """"Commit","ref":$ref,"sha":"abc1234"""" to Route.Pull(pull, DiffPlace(commit = "abc1234")),
                """"ItemArtifact","ref":{"item":{"type":"issue",$item,"number":7},"number":1}""" to
                    Route.ItemArtifact(ItemArtifactRef(IssueRef("toga4", "octavo", 7), 1)),
                """"ItemArtifact","ref":{"item":{"type":"pull",$item,"number":42},"number":1}""" to
                    Route.ItemArtifact(ItemArtifactRef(pull, 1)),
                """"RepositoryCommit","repository":$repository,"sha":"abc1234","target":{"path":"a.kt","line":3}""" to
                    Route.RepositoryCommit(run.repository, "abc1234", DiffPosition("a.kt", line = 3)),
                """"Repository","ref":$repository,"tab":"Actions"""" to
                    Route.Repository(run.repository, tab = RepositoryTab.Actions),
                """"Repository","ref":$repository,"target":{"repository":$repository,"path":"src"}""" to
                    Route.Repository(
                        run.repository,
                        CodePlace(run.repository, path = "src"),
                        RepositoryTab.Code,
                    ),
            )

        for ((text, expected) in stored) {
            val route = json.decodeFromString(serializer, """{"type":"dev.clomie.octavo.Route.${text.drop(1)}}""")
            assertEquals(expected, (route as? Route.Former)?.current ?: route)
        }
    }

    private fun storedName(route: Route): String =
        json
            .encodeToJsonElement(serializer, route)
            .jsonObject
            .getValue("type")
            .jsonPrimitive.content
}
