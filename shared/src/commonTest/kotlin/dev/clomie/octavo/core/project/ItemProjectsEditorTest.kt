package dev.clomie.octavo.core.project

import dev.clomie.octavo.FakeTokenStore
import dev.clomie.octavo.ViewModelTest
import dev.clomie.octavo.core.field.Field
import dev.clomie.octavo.core.field.FieldValue
import dev.clomie.octavo.core.github.Credentials
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.core.github.ProjectRef
import dev.clomie.octavo.core.github.Session
import dev.clomie.octavo.core.pick.Choices
import dev.clomie.octavo.core.task.InstantChanges
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.task.TaskRunner
import dev.clomie.octavo.fakeSession
import dev.clomie.octavo.nodes
import dev.clomie.octavo.testEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.time.Duration.Companion.seconds

/** PR と Issue の画面が使う部品を、画面を作らずに確かめる */
@OptIn(ExperimentalCoroutinesApi::class)
class ItemProjectsEditorTest : ViewModelTest() {
    private val sent = mutableListOf<String>()
    private val mutations get() = sent.filter { "mutation" in it }
    private val session = fakeSession(FakeTokenStore("token-1"))
    private var isAllowed = true
    private val status =
        """{"optionId": "todo", "optionName": "Todo", "color": "GREEN",
            "field": {"id": "status", "dataType": "SINGLE_SELECT"}}"""
    private var isAdded = true
    private var hasStatus = true
    private var progress = Progress()
    private var shown = ItemProjects()
    private var found = Choices<ProjectTarget>()
    private val entry get() = shown.entries.single()

    @Test
    fun readsValues() =
        runTest {
            val _ = opened()

            assertEquals(ProjectRef("nagi", isOrganization = true, 4), entry.project.ref)
            // 題名は、Project の項目として変えない
            assertEquals(listOf("Status", "Points", "Due", "Memo", "Sprint"), entry.fields.map { it.name })
            assertEquals(
                "Todo",
                entry.status
                    ?.options
                    ?.single()
                    ?.name,
            )
        }

    @Test
    fun sendsEveryKindOfValue() =
        runTest {
            val editor = opened()

            suspend fun set(
                name: String,
                value: FieldValue?,
            ): String {
                val field = entry.fields.first { it.name == name }
                editor.perform("issue", ItemProjectsAction.Change(EntryAction.SetField(entry, field, value)))
                assertEquals(value, entry.fields.first { it.name == name }.value)
                advanceUntilIdle()
                assertEquals(null, progress.error)
                return mutations.last()
            }

            assertContains(set("Status", option("Status", 1)), """"value":{"singleSelectOptionId":"done"}""")
            assertContains(set("Points", FieldValue.Number(2.5)), """"value":{"number":2.5}""")
            assertContains(set("Due", FieldValue.Date(LocalDate(2026, 1, 20))), """"value":{"date":"2026-01-20"}""")
            assertContains(set("Memo", FieldValue.Text("後で")), """"value":{"text":"後で"}""")
            assertContains(set("Sprint", option("Sprint", 0)), """"value":{"iterationId":"s1"}""")
            assertContains(set("Sprint", null), "clearProjectV2ItemFieldValue")
            assertContains(mutations.last(), """"projectId":"project","itemId":"item","fieldId":"sprint"""")
        }

    /** しまったものは、値を変えられない */
    @Test
    fun archivesAndRemoves() =
        runTest {
            val editor = opened()

            editor.perform("issue", ItemProjectsAction.Change(EntryAction.SetArchived(entry, isOn = true)))
            assertEquals(false, entry.canSetFields)
            advanceUntilIdle()
            assertContains(mutations.last(), "archiveProjectV2Item")

            editor.perform("issue", ItemProjectsAction.Change(EntryAction.Remove(entry)))
            assertEquals(emptyList(), shown.entries)
            advanceUntilIdle()
            assertContains(mutations.last(), "deleteProjectV2Item")
        }

    /** 足した後に Project の自動の設定が付ける Status を、読み直して見せる */
    @Test
    fun addsAndReadsAgain() =
        runTest {
            isAdded = false
            hasStatus = false
            val editor = opened()
            assertEquals(emptyList(), shown.entries)
            editor.perform("issue", ItemProjectsAction.Find("差分"))
            advanceUntilIdle()
            assertContains(sent.last(), """"query":"is:open 差分"""")
            // 同じ Project が、リポジトリと持ち主の両方で見つかる。変えられないものは並べない
            assertEquals(listOf("project"), found.items.map { it.id })

            editor.perform("issue", ItemProjectsAction.Add(found.items.single()))
            assertEquals(null, entry.id)
            assertEquals(false, entry.canSetFields)
            isAdded = true
            advanceTimeBy(1.seconds)
            assertEquals("item", entry.id)
            assertEquals(true, entry.canSetFields)
            assertEquals(null, entry.status)

            hasStatus = true
            advanceUntilIdle()
            assertContains(mutations.single(), """"projectId":"project","contentId":"issue"""")
            assertEquals("item", entry.id)
            assertEquals(
                "Todo",
                entry.status
                    ?.options
                    ?.single()
                    ?.name,
            )
        }

    /** 許可が無くても、画面を開いただけでは頼まない。入れる Project を探すときに頼み、入っているものも読み直す */
    @Test
    fun asksAccessWhenFinding() =
        runTest {
            isAllowed = false
            val editor = opened()
            assertEquals(ItemProjects(needsAccess = true), shown)
            assertEquals(false, needsScopes())

            editor.perform("issue", ItemProjectsAction.Find(""))
            advanceUntilIdle()
            assertEquals(true, needsScopes())

            isAllowed = true
            session.signIn(CREDENTIALS)
            advanceUntilIdle()
            assertEquals(1, found.items.size)
            assertEquals(
                "Todo",
                entry.status
                    ?.options
                    ?.single()
                    ?.name,
            )
        }

    private fun needsScopes() = assertIs<Session.State.SignedIn>(session.state.value).needsScopes

    private fun option(
        name: String,
        index: Int,
    ): FieldValue {
        val field = entry.fields.first { it.name == name }
        return FieldValue.Selected(listOf(assertIs<Field.Kind.Select>(field.kind).options[index]))
    }

    private suspend fun TestScope.opened(): ItemProjectsEditor<ItemProjects> {
        session.restore()
        val gitHub =
            GitHubClient(
                testEngine {
                    val body = it.body.toByteArray().decodeToString()
                    sent += body
                    respond(answer(body))
                },
                session,
            )
        val api = ProjectItemApi(gitHub)
        val tasks = TaskRunner(this) { progress = it }
        val changes = InstantChanges(tasks, load = { api.load(REF) }) { shown = it }
        val refresh = { tasks.load(isShown = false) { changes.reload() } }
        refresh()
        advanceUntilIdle()
        return ItemProjectsEditor(
            REF,
            api,
            this,
            changes,
            onFind = { found = it },
            edit = { projects, change -> change(projects) },
            refresh = refresh,
        )
    }

    private fun answer(body: String): String {
        val items = if (isAdded) nodes(item()) else nodes()
        return when {
            !isAllowed -> """{"errors": [{"type": "INSUFFICIENT_SCOPES", "message": "read:project is required"}]}"""
            "mutation" in body -> """{"data": {"result": {"clientMutationId": null}}}"""
            "viewer {" in body -> CANDIDATES
            else -> """{"data": {"repository": {"issueOrPullRequest": {"projectItems": $items}}}}"""
        }
    }

    private fun item() =
        """{"id": "item", "isArchived": false, "project": ${project("project", canUpdate = true, FIELDS)},
            "fieldValues": ${if (hasStatus) nodes(status) else nodes()}}"""

    private companion object {
        val REF = IssueRef("toga4", "octavo", 7)
        val CREDENTIALS = Credentials("token-2")

        val FIELDS =
            nodes(
                """{"id": "title", "name": "Title", "dataType": "TITLE"}""",
                """{"id": "status", "name": "Status", "dataType": "SINGLE_SELECT", "options": [
                    {"id": "todo", "name": "Todo", "color": "GREEN", "description": ""},
                    {"id": "done", "name": "Done", "color": "PURPLE", "description": ""}]}""",
                """{"id": "points", "name": "Points", "dataType": "NUMBER"}""",
                """{"id": "due", "name": "Due", "dataType": "DATE"}""",
                """{"id": "memo", "name": "Memo", "dataType": "TEXT"}""",
                """{"id": "sprint", "name": "Sprint", "dataType": "ITERATION", "configuration": {"iterations": [
                    {"id": "s1", "title": "Sprint 1", "startDate": "2026-01-05", "duration": 14}]}}""",
            )

        fun project(
            id: String,
            canUpdate: Boolean,
            fields: String? = null,
        ) = """{"id": "$id", "number": 4, "title": "差分の見せ方", "viewerCanUpdate": $canUpdate,
            "owner": {"__typename": "Organization", "login": "nagi"}${fields?.let { """, "fields": $it""" }.orEmpty()}}"""

        val CANDIDATES =
            project("project", canUpdate = true).let { mine ->
                """{"data": {"repository": {"projectsV2": ${nodes(mine)},
                    "owner": {"projectsV2": ${nodes(mine, project("other", canUpdate = false))}}},
                    "viewer": {"projectsV2": ${nodes()}}}}"""
            }
    }
}
