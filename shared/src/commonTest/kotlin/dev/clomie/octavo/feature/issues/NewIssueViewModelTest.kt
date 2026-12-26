package dev.clomie.octavo.feature.issues

import dev.clomie.octavo.ViewModelTest
import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.mention.PeopleApi
import dev.clomie.octavo.fakeGitHub
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlinx.serialization.serializer
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse

@OptIn(ExperimentalCoroutinesApi::class)
class NewIssueViewModelTest : ViewModelTest() {
    private val file = savedFile(serializer<IssueDraft>(), IssueDraft())
    private val drafts = savedFile(serializer<RepositoryDrafts>(), RepositoryDrafts())
    private val templates = mutableMapOf(OCTAVO to listOf(BUG, WISH))
    private val sent = mutableListOf<String>()
    private var isOffline = false

    /** 前に選んだリポジトリの、初めの雛形から始める */
    @Test
    fun startsWithFirstTemplate() =
        runTest {
            val viewModel = openedViewModel()

            assertEquals(listOf(BUG, WISH, IssueTemplate.Blank), viewModel.state.value.templates)
            assertEquals(BUG.title to BUG.body, viewModel.text)
            assertEquals(1, viewModel.state.value.replaceCount)
            // 雛形のままの文は、書きかけとして残さない
            assertEquals(emptyMap(), file.state.value.bodies)
        }

    /** 初めて作るときは、リポジトリを選ぶまで作れない */
    @Test
    fun asksForRepositoryAtFirst() =
        runTest {
            val viewModel = openedViewModel(repository = null)
            viewModel.perform(NewIssueAction.Create("題名", "本文"))
            viewModel.perform(NewIssueAction.FindRepositories)
            advanceUntilIdle()

            assertFalse(viewModel.state.value.canCreate)
            assertEquals(emptyList(), sent)
            assertEquals(
                listOf("toga4/octavo", "nagi/web"),
                viewModel.state.value.repositoryChoices.items
                    .map { it.key },
            )
        }

    @Test
    fun keepsBodyOfEachTemplate() =
        runTest {
            val viewModel = openedViewModel()

            viewModel.perform(NewIssueAction.Write("色が遅れる", "色が 1 行遅れる"))
            viewModel.perform(NewIssueAction.PickTemplate(WISH))
            assertEquals("色が遅れる" to WISH.body, viewModel.text)
            viewModel.perform(NewIssueAction.PickTemplate(BUG))

            assertEquals("色が遅れる" to "色が 1 行遅れる", viewModel.text)
        }

    /** 題名を書いていなければ、雛形の題名に合わせる */
    @Test
    fun followsTitleOfTemplate() =
        runTest {
            val viewModel = openedViewModel()

            viewModel.perform(NewIssueAction.PickTemplate(WISH))
            assertEquals("", viewModel.text.first)
            viewModel.perform(NewIssueAction.PickTemplate(BUG))
            assertEquals(BUG.title, viewModel.text.first)
        }

    /** 書いた文は、リポジトリを選び直しても残す。書いていなければ、新しいリポジトリの雛形に入れ替える */
    @Test
    fun carriesTextToAnotherRepository() =
        runTest {
            templates[WEB] = listOf(WISH)
            val viewModel = openedViewModel()

            viewModel.perform(NewIssueAction.PickRepository(WEB))
            assertEquals("" to "", viewModel.text)
            advanceUntilIdle()
            assertEquals("" to WISH.body, viewModel.text)

            viewModel.perform(NewIssueAction.PickRepository(OCTAVO))
            advanceUntilIdle()
            viewModel.perform(NewIssueAction.Write("色が遅れる", "色が 1 行遅れる"))
            viewModel.perform(NewIssueAction.PickRepository(WEB))
            advanceUntilIdle()
            assertEquals("色が遅れる" to "色が 1 行遅れる", viewModel.text)
            // 同じ名前の雛形が無いため、白紙に書いたことにする
            assertEquals(IssueTemplate.Blank, viewModel.state.value.template)
        }

    /** 続けて選び直しても、前のリポジトリの雛形を見せない */
    @Test
    fun ignoresTemplatesOfPreviousRepository() =
        runTest {
            val viewModel = openedViewModel(repository = WEB)

            viewModel.perform(NewIssueAction.PickRepository(OCTAVO))
            viewModel.perform(NewIssueAction.PickRepository(WEB))
            advanceUntilIdle()

            assertEquals(listOf(IssueTemplate.Blank), viewModel.state.value.templates)
        }

    @Test
    fun restoresDraft() =
        runTest {
            val first = openedViewModel()
            first.perform(NewIssueAction.PickTemplate(WISH))
            first.perform(NewIssueAction.Write("題名", "本文"))
            advanceUntilIdle()

            val second = viewModel()
            assertEquals("題名" to "本文", second.text)
            second.perform(NewIssueAction.Open)
            advanceUntilIdle()

            assertEquals("題名" to "本文", second.text)
            assertEquals(WISH, second.state.value.template)
        }

    /** すべて消した本文は、次に開いたときに雛形から始める */
    @Test
    fun startsAgainAfterClearingBody() =
        runTest {
            val viewModel = openedViewModel()

            viewModel.perform(NewIssueAction.Write("", "途中"))
            viewModel.perform(NewIssueAction.Write("", ""))

            assertEquals(BUG.body, viewModel.text.second)
        }

    @Test
    fun createsIssueAndClearsDraft() =
        runTest {
            val viewModel = openedViewModel()
            viewModel.perform(NewIssueAction.Write("  題名 ", "本文"))

            repeat(2) { viewModel.perform(NewIssueAction.Create("  題名 ", "本文")) }
            advanceUntilIdle()

            assertContains(sent.single(), """"title":"題名","body":"本文","issueTemplate":"不具合"""")
            assertEquals(IssueRef("toga4", "octavo", 12), viewModel.state.value.created)
            // 作った後も、画面を開くまでは、もう一度作らせない
            viewModel.perform(NewIssueAction.Create("題名", "本文"))
            advanceUntilIdle()
            assertEquals(1, sent.size)
            viewModel.perform(NewIssueAction.Opened)
            advanceUntilIdle()
            assertEquals(null, viewModel.state.value.created)
            assertEquals(BUG.title to BUG.body, viewModel.text)
            // 続けて作れるように、リポジトリと雛形だけを残す
            assertEquals(IssueDraft(OCTAVO, BUG.title, BUG.name), file.state.value)
        }

    @Test
    fun keepsDraftWhenCreationFails() =
        runTest {
            val viewModel = openedViewModel()
            viewModel.perform(NewIssueAction.Write("題名", "本文"))
            isOffline = true

            viewModel.perform(NewIssueAction.Create("題名", "本文"))
            advanceUntilIdle()

            assertEquals(null, viewModel.state.value.created)
            assertEquals("題名" to "本文", viewModel.text)
            assertEquals(true, viewModel.state.value.progress.error != null && viewModel.state.value.canCreate)
        }

    /** 雛形を読めなければ、開き直したときに読み直す */
    @Test
    fun loadsTemplatesAgainAfterFailure() =
        runTest {
            isOffline = true
            val viewModel = openedViewModel()
            assertEquals(null, viewModel.state.value.templates)

            isOffline = false
            viewModel.perform(NewIssueAction.Open)
            advanceUntilIdle()

            assertEquals(
                3,
                viewModel.state.value.templates
                    ?.size,
            )
        }

    @Test
    fun findsPeopleInRepository() =
        runTest {
            val viewModel = openedViewModel()

            viewModel.perform(NewIssueAction.FindPeople("ri"))
            advanceUntilIdle()

            assertEquals(
                listOf("ritsu"),
                viewModel.state.value.people
                    .map { it.login },
            )
        }

    /** リポジトリの画面で書いた文は、ほかのリポジトリと、最初の画面の書きかけに混ざらない */
    @Test
    fun keepsDraftOfEachRepository() =
        runTest {
            templates[WEB] = listOf(WISH)
            val home = openedViewModel()
            home.perform(NewIssueAction.Write("最初の画面の題名", "最初の画面の本文"))
            val octavo = openedViewModelIn(OCTAVO)
            octavo.perform(NewIssueAction.Write("色が遅れる", "1 行遅れる"))
            advanceUntilIdle()

            val web = openedViewModelIn(WEB)

            assertFalse(web.state.value.canChangeRepository)
            assertEquals("" to WISH.body, web.text)
            assertEquals("最初の画面の題名" to "最初の画面の本文", home.text)
            assertEquals("色が遅れる" to "1 行遅れる", openedViewModelIn(OCTAVO).text)
        }

    /** 同じリポジトリの画面が重なっているとき、上の画面で作り終えた Issue を、下の画面に残さない */
    @Test
    fun followsDraftChangedByAnotherScreen() =
        runTest {
            val below = openedViewModelIn(OCTAVO)
            below.perform(NewIssueAction.Write("色が遅れる", "1 行遅れる"))
            advanceUntilIdle()
            val above = openedViewModelIn(OCTAVO)
            assertEquals("色が遅れる" to "1 行遅れる", above.text)
            above.perform(NewIssueAction.Create("色が遅れる", "1 行遅れる"))
            advanceUntilIdle()
            val replaced = below.state.value.replaceCount

            below.perform(NewIssueAction.Open)

            assertEquals(BUG.title to BUG.body, below.text)
            assertEquals(replaced + 1, below.state.value.replaceCount)
        }

    /** 端末に保存できなかった文は、開き直しても残す */
    @Test
    fun keepsTextThatWasNotSaved() =
        runTest {
            val slot =
                object : DraftSlot {
                    override val draft = IssueDraft(OCTAVO)
                    override val canChangeRepository = false

                    override suspend fun save(draft: IssueDraft) = throw IOException("書けない")
                }
            val viewModel = open(viewModel(slot))
            viewModel.perform(NewIssueAction.Write("題名", "本文"))
            advanceUntilIdle()

            viewModel.perform(NewIssueAction.Open)
            advanceUntilIdle()

            assertEquals("題名" to "本文", viewModel.text)
        }

    /** 題名と本文 */
    private val NewIssueViewModel.text get() = state.value.let { it.draft.title to it.body }

    private suspend fun TestScope.openedViewModel(repository: RepositoryRef? = OCTAVO): NewIssueViewModel {
        file.update { it.copy(repository = repository) }
        return open(viewModel())
    }

    private fun TestScope.open(viewModel: NewIssueViewModel): NewIssueViewModel {
        viewModel.perform(NewIssueAction.Open)
        advanceUntilIdle()
        return viewModel
    }

    private suspend fun TestScope.openedViewModelIn(repository: RepositoryRef) =
        open(viewModel(RepositoryDraft(repository, drafts)))

    private suspend fun viewModel(slot: DraftSlot = HomeDraft(file)): NewIssueViewModel {
        val gitHub =
            fakeGitHub { body ->
                if (isOffline) throw IOException("接続できない")
                if ("mutation" in body) sent += body
                if ("mentionableUsers" in body) MENTIONABLE else newIssueResponse(body, templates)
            }
        return NewIssueViewModel(NewIssueApi(gitHub), PeopleApi(gitHub), slot)
    }

    private companion object {
        const val MENTIONABLE =
            """{"data": {"viewer": {"login": "me"},
                "repository": {"mentionableUsers": {"nodes": [{"login": "ritsu"}]}}}}"""
    }
}
