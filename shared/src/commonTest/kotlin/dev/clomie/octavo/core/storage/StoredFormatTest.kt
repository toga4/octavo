package dev.clomie.octavo.core.storage

import dev.clomie.octavo.core.design.CodeTheme
import dev.clomie.octavo.core.design.CodeThemes
import dev.clomie.octavo.core.diff.DiffSide
import dev.clomie.octavo.core.github.Credentials
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.listing.RepositoryFilter
import dev.clomie.octavo.core.listing.RepositoryScope
import dev.clomie.octavo.core.notes.Note
import dev.clomie.octavo.core.notes.Notes
import dev.clomie.octavo.core.repository.PinnedRepositories
import dev.clomie.octavo.core.settings.ActivityOrder
import dev.clomie.octavo.core.settings.DisplaySettings
import dev.clomie.octavo.core.settings.InboxSwipes
import dev.clomie.octavo.core.settings.LineDisplay
import dev.clomie.octavo.core.settings.Triage
import dev.clomie.octavo.feature.issues.IssueDraft
import dev.clomie.octavo.feature.issues.RepositoryDrafts
import dev.clomie.octavo.feature.review.ReviewDraft
import dev.clomie.octavo.feature.review.ReviewDrafts
import dev.clomie.octavo.feature.review.Verdict
import dev.clomie.octavo.feature.search.RecentSearches
import dev.clomie.octavo.testDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.KSerializer
import kotlinx.serialization.serializer
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * 端末に保存する形を、実際に書いてあるファイルの文字列で固定する。
 *
 * 保存する形を変えて、前の版が書いたファイルを読めなくなると、利用者が書いたコメントと設定が消える。
 * このテストが落ちたときは、前の版のファイルも読めるように直す。
 */
class StoredFormatTest {
    @Test
    fun readsNotesWrittenByPreviousVersion() =
        runTest {
            val notes =
                read(
                    "notes.json",
                    serializer<Notes>(),
                    """
                    {"items":[
                      {"id":1,"pull":{"owner":"toga4","repo":"octavo","number":42},"path":"src/Line.kt","side":"After",
                       "start":3,"end":4,"code":["val a = 1","val b = 2"],"text":"名前を直す","isHanded":true},
                      {"id":2,"pull":{"owner":"toga4","repo":"octavo","number":42},"path":"src/Old.kt","side":"Before",
                       "start":7,"end":7,"code":["}"],"text":"消してよいか"},
                      {"id":3,"pull":{"owner":"toga4","repo":"octavo","number":42},"path":"src/New.kt","side":"After",
                       "start":1,"end":1,"code":["a"],"text":"直して","isHanded":true,"commit":"abc1234"}
                    ]}
                    """.trimIndent(),
                    default = Notes(),
                )

            val pull = PullRequestRef("toga4", "octavo", 42)
            assertEquals(
                Notes(
                    listOf(
                        Note(
                            1,
                            pull,
                            "src/Line.kt",
                            DiffSide.After,
                            3,
                            4,
                            listOf("val a = 1", "val b = 2"),
                            "名前を直す",
                            true,
                        ),
                        Note(2, pull, "src/Old.kt", DiffSide.Before, 7, 7, listOf("}"), "消してよいか"),
                        Note(3, pull, "src/New.kt", DiffSide.After, 1, 1, listOf("a"), "直して", true, "abc1234"),
                    ),
                ),
                notes,
            )
        }

    /** トークンは、暗号化して保存する前の文字列を固定する。初めの版は、トークンだけを書いていた */
    @Test
    fun readsCredentialsWrittenByPreviousVersion() {
        val expiring = Credentials.decode("""{"token":"gho_1","refreshToken":"ghr_1"}""")
        assertEquals("gho_1" to "ghr_1", expiring.token to expiring.refreshToken)
        val first = Credentials.decode("gho_1")
        assertEquals("gho_1" to null, first.token to first.refreshToken)
    }

    @Test
    fun readsDisplaySettingsWrittenByPreviousVersion() =
        runTest {
            val settings =
                read(
                    "display.json",
                    serializer<DisplaySettings>(),
                    """{"lineDisplay":"Scroll","codeSize":13}""",
                    default = DisplaySettings(),
                )
            val wrapped =
                read(
                    "display.json",
                    serializer<DisplaySettings>(),
                    """{"lineDisplay":"Wrap","codeSize":9}""",
                    default = DisplaySettings(LineDisplay.Scroll, 14),
                )

            val withoutTalks =
                read(
                    "display.json",
                    serializer<DisplaySettings>(),
                    """{"lineDisplay":"Wrap","codeSize":11,"showsTalks":false}""",
                    default = DisplaySettings(),
                )
            val withLog =
                read(
                    "display.json",
                    serializer<DisplaySettings>(),
                    """{"lineDisplay":"Wrap","codeSize":11,"showsTalks":true,"logDisplay":"Scroll",""" +
                        """"fileDisplay":"Scroll","showsJobGraph":true,"showsFileTree":false,"activityOrder":"OldestFirst"}""",
                    default = DisplaySettings(),
                )

            assertEquals(DisplaySettings(LineDisplay.Scroll, 13, showsTalks = true), settings)
            assertEquals(DisplaySettings(LineDisplay.Wrap, 9), wrapped)
            assertEquals(DisplaySettings(showsTalks = false), withoutTalks)
            val scrolled = LineDisplay.Scroll
            assertEquals(
                DisplaySettings(
                    showsFileTree = false,
                    logDisplay = scrolled,
                    fileDisplay = scrolled,
                    showsJobGraph = true,
                    activityOrder = ActivityOrder.OldestFirst,
                ),
                withLog,
            )
        }

    @Test
    fun readsInboxSwipesWrittenByPreviousVersion() =
        runTest {
            val swipes =
                read(
                    "inbox-swipes.json",
                    serializer<InboxSwipes>(),
                    """{"right":"Unsubscribe","left":"MarkRead"}""",
                    default = InboxSwipes(),
                )

            assertEquals(InboxSwipes(right = Triage.Unsubscribe, left = Triage.MarkRead), swipes)
        }

    /** 配色を減らした版と、前の版に戻したときは、知らない名前だけを初めの値にし、ほかの設定を残す */
    @Test
    fun readsCodeThemes() =
        runTest {
            val settings =
                read(
                    "display.json",
                    serializer<DisplaySettings>(),
                    """{"codeSize":13,"codeThemes":{"dark":"TokyoNight","light":"Unknown"}}""",
                    default = DisplaySettings(),
                )

            assertEquals(DisplaySettings(codeSize = 13, codeThemes = CodeThemes(CodeTheme.TokyoNight)), settings)
        }

    @Test
    fun readsPullFilterWrittenByPreviousVersion() =
        runTest {
            val filter =
                read(
                    "pull-filter.json",
                    serializer<RepositoryFilter>(),
                    """{"scopes":[{"owner":"nagi"},{"owner":"toga4","repo":"octavo"}]}""",
                    default = RepositoryFilter(),
                )

            assertEquals(RepositoryFilter(listOf(RepositoryScope("nagi"), RepositoryScope("toga4", "octavo"))), filter)
        }

    @Test
    fun readsPinnedRepositoriesWrittenByPreviousVersion() =
        runTest {
            val pinned =
                read(
                    "pinned-repositories.json",
                    serializer<PinnedRepositories>(),
                    """{"repositories":[{"owner":"toga4","name":"octavo"},{"owner":"nagi","name":"api"}]}""",
                    default = PinnedRepositories(),
                )

            assertEquals(
                PinnedRepositories(listOf(RepositoryRef("toga4", "octavo"), RepositoryRef("nagi", "api"))),
                pinned,
            )
        }

    @Test
    fun readsRecentSearchesWrittenByPreviousVersion() =
        runTest {
            val recent =
                read(
                    "recent-searches.json",
                    serializer<RecentSearches>(),
                    """{"words":["is:open 検索","octavo"]}""",
                    default = RecentSearches(),
                )

            assertEquals(RecentSearches(listOf("is:open 検索", "octavo")), recent)
        }

    @Test
    fun readsReviewDraftsWrittenByPreviousVersion() =
        runTest {
            val drafts =
                read(
                    "review-drafts.json",
                    serializer<ReviewDrafts>(),
                    """
                    {"items":[
                      {"pull":{"owner":"nagi","repo":"web","number":80},"verdict":"RequestChanges","text":"直して"},
                      {"pull":{"owner":"nagi","repo":"api","number":321},"verdict":"Approve"},
                      {"pull":{"owner":"toga4","repo":"octavo","number":42},"verdict":"Comment","text":"質問"}
                    ]}
                    """.trimIndent(),
                    default = ReviewDrafts(),
                )

            assertEquals(
                ReviewDrafts(
                    listOf(
                        ReviewDraft(PullRequestRef("nagi", "web", 80), Verdict.RequestChanges, "直して"),
                        ReviewDraft(PullRequestRef("nagi", "api", 321), Verdict.Approve),
                        ReviewDraft(PullRequestRef("toga4", "octavo", 42), text = "質問"),
                    ),
                ),
                drafts,
            )
        }

    @Test
    fun readsIssueDraftWrittenByPreviousVersion() =
        runTest {
            val draft =
                read(
                    "issue-draft.json",
                    serializer<IssueDraft>(),
                    """
                    {"repository":{"owner":"toga4","name":"octavo"},"title":"色が遅れる","template":"不具合",
                     "bodies":{"不具合":"1 行遅れる","":"メモ"}}
                    """.trimIndent(),
                    default = IssueDraft(),
                )

            assertEquals(
                IssueDraft(
                    RepositoryRef("toga4", "octavo"),
                    title = "色が遅れる",
                    template = "不具合",
                    bodies = mapOf("不具合" to "1 行遅れる", "" to "メモ"),
                ),
                draft,
            )
        }

    @Test
    fun readsRepositoryDraftsWrittenByPreviousVersion() =
        runTest {
            val drafts =
                read(
                    "repository-issue-drafts.json",
                    serializer<RepositoryDrafts>(),
                    """{"drafts":[{"repository":{"owner":"nagi","name":"web"},"title":"表が崩れる"}]}""",
                    default = RepositoryDrafts(),
                )

            assertEquals(IssueDraft(RepositoryRef("nagi", "web"), "表が崩れる"), drafts.of(RepositoryRef("nagi", "web")))
        }

    private suspend fun <T> read(
        name: String,
        serializer: KSerializer<T>,
        content: String,
        default: T,
    ): T {
        val fileSystem = FakeFileSystem()
        val directory = "/data".toPath()
        fileSystem.createDirectories(directory)
        fileSystem.write(directory / name) { writeUtf8(content) }
        val file = JsonFile(fileSystem, directory, name, serializer, default, testDispatcher())
        file.load()
        return file.state.value
    }
}
