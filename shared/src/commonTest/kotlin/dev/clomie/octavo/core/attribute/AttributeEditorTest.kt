package dev.clomie.octavo.core.attribute

import dev.clomie.octavo.ViewModelTest
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.TrackedRef
import dev.clomie.octavo.core.label.Label
import dev.clomie.octavo.core.label.LabelColor
import dev.clomie.octavo.core.task.InstantChanges
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.task.TaskRunner
import dev.clomie.octavo.fakeGitHub
import dev.clomie.octavo.nodes
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AttributeEditorTest : ViewModelTest() {
    private val ren = Assignee("ren-id", Actor("ren-m", avatarUrl = null, isPerson = true))
    private val bug = Label("label-1", "bug", LabelColor.parse("d73a4a"))
    private val release = Milestone("milestone-1", "v1.0", LocalDate(2026, 2, 1))
    private val feature = IssueType("type-1", "Feature", LabelColor.parse("0969da"), "新しい機能")

    private val choices = MutableStateFlow(AttributeChoices())
    private val shown = MutableStateFlow(Attributes())
    private val progress = MutableStateFlow(Progress())
    private val sent = mutableListOf<String>()
    private var sentCount = 0

    @Test
    fun findsChoices() =
        runTest {
            val editor = editor(IssueRef("toga4", "octavo", 12))

            listOf(
                AttributeAction.FindAssignees("r"),
                AttributeAction.FindLabels,
                AttributeAction.FindMilestones,
                AttributeAction.FindTypes,
            ).forEach { editor.perform("item", it) }

            val found =
                choices.first {
                    listOf(it.assignees, it.labels, it.milestones, it.types).none { choice -> choice.isSearching }
                }
            assertEquals(listOf(ren), found.assignees.items)
            assertEquals(listOf(bug), found.labels.items)
            assertEquals(listOf(release), found.milestones.items)
            assertEquals(listOf(feature), found.types.items)
        }

    /** 送り終えるのを待たずに見せる */
    @Test
    fun setsAndClears() =
        runTest {
            val editor = editor(IssueRef("toga4", "octavo", 12))

            editor.perform("item", AttributeAction.SetLabel(bug, isOn = true))
            editor.perform("item", AttributeAction.SetMilestone(release))
            editor.perform("item", AttributeAction.SetType(feature))
            assertEquals(Attributes(labels = listOf(bug), milestone = release, type = feature), shown.value)

            editor.perform("item", AttributeAction.SetLabel(bug, isOn = false))
            editor.perform("item", AttributeAction.SetMilestone(null))
            editor.perform("item", AttributeAction.SetType(null))
            assertEquals(Attributes(), shown.value)

            val _ = progress.first { sent.size == 6 && it == Progress() }
            assertContains(sent[0], """"input":{"labelableId":"item","labelIds":["label-1"]}""")
            assertContains(sent[1], "updateIssue(input")
            assertContains(sent[1], """"input":{"id":"item","milestoneId":"milestone-1"}""")
            assertContains(sent[2], """"input":{"issueId":"item","issueTypeId":"type-1"}""")
            assertContains(sent[3], "removeLabelsFromLabelable(input")
            assertContains(sent[4], """"input":{"id":"item","milestoneId":null}""")
            assertContains(sent[5], """"input":{"issueId":"item","issueTypeId":null}""")
            assertEquals(6, sentCount)
        }

    /** PR の Milestone は、Issue と別の mutation で変える */
    @Test
    fun setsMilestoneOfPull() =
        runTest {
            editor(PullRequestRef("toga4", "octavo", 42)).perform("pull-1", AttributeAction.SetMilestone(release))

            val _ = progress.first { sent.size == 1 && it == Progress() }
            assertContains(sent.single(), "updatePullRequest(input")
            assertContains(sent.single(), """"input":{"pullRequestId":"pull-1","milestoneId":"milestone-1"}""")
        }

    /** GitHub が、失敗にせずに無視した担当者は、送った後に消す */
    @Test
    fun dropsIgnoredAssignee() =
        runTest {
            val editor = editor(IssueRef("toga4", "octavo", 12))

            editor.perform("item", AttributeAction.SetAssignee(ren, isOn = true))
            assertEquals(listOf(ren), shown.value.assignees)

            assertEquals(emptyList(), shown.first { it.assignees.isEmpty() }.assignees)
            assertContains(sent.single(), """"input":{"assignableId":"item","assigneeIds":["ren-id"]}""")
        }

    /** 期限は UTC の日付で決まる。色の名前を知らない種類は、色を付けずに見せる */
    @Test
    fun readsValues() {
        assertNull(MilestoneNode("1", "いつか").toMilestone().dueOn)
        assertNull(IssueTypeNode("1", "Task", color = "TEAL", description = "").toIssueType().color)
        assertNull(IssueTypeNode("1", "Task", color = "TEAL", description = "").toIssueType().description)
    }

    private suspend fun TestScope.editor(ref: TrackedRef): AttributeEditor<Attributes> {
        val gitHub =
            fakeGitHub { request ->
                when {
                    "mutation" in request -> {
                        sent += request
                        """{"data": {}}"""
                    }

                    "suggestedActors" in request -> {
                        val actors = nodes("""{"__typename": "User", "id": "ren-id", "login": "ren-m"}""")
                        """{"data": {"repository": {"issueOrPullRequest": {"suggestedActors": $actors}}}}"""
                    }

                    "milestones(" in request -> {
                        found(
                            "milestones",
                            """{"id": "milestone-1", "title": "v1.0", "dueOn": "2026-02-01T00:00:00Z"}""",
                        )
                    }

                    "issueTypes(" in request -> {
                        found(
                            "issueTypes",
                            """{"id": "type-1", "name": "Feature", "color": "BLUE", "description": "新しい機能"}""",
                        )
                    }

                    else -> {
                        found("labels", """{"id": "label-1", "name": "bug", "color": "d73a4a"}""")
                    }
                }
            }
        val tasks = TaskRunner(this) { progress.value = it }
        val changes = InstantChanges(tasks, load = { Attributes() }) { shown.value = it }
        changes.reload()
        return AttributeEditor(
            ref,
            AttributeApis(gitHub),
            this,
            changes,
            onFind = { find -> choices.update(find) },
            edit = { attributes, change -> change(attributes) },
            onSent = { sentCount++ },
        )
    }

    private fun found(
        field: String,
        node: String,
    ) = """{"data": {"repository": {"$field": ${nodes(node)}}}}"""
}
