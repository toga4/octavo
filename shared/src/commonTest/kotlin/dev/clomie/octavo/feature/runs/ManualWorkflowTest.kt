package dev.clomie.octavo.feature.runs

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class ManualWorkflowTest {
    @Test
    fun readsEveryKindOfInput() {
        val workflow =
            read(
                """
                # 手動で公開する
                name: 'Release: 公開'
                on:
                  push:
                    branches: [main]
                  workflow_dispatch:
                    inputs:
                      bump:
                        description: 上げる版
                        required: true
                        type: choice
                        options: [patch, minor, major]
                      note:
                        description: >
                          変更の
                          説明
                        default: 1.10
                      count: {type: number, default: 3}
                      dry-run:
                        type: boolean
                        default: True
                      place:
                        type: environment
                      plain:
                jobs: {}
                """,
            )

        assertEquals("Release: 公開", workflow?.name)
        val (bump, note, count, dryRun, place) = assertNotNull(workflow).inputs
        assertEquals(WorkflowInput.Kind.Options(listOf("patch", "minor", "major")), bump.kind)
        assertEquals(true to "patch", bump.isRequired to bump.initial)
        // YAML の数の 1.1 にせず、書いてあるとおりに見せる
        assertEquals("変更の 説明" to "1.10", note.description to note.initial)
        assertEquals(WorkflowInput.Kind.Number to "3", count.kind to count.initial)
        assertEquals(WorkflowInput.Kind.Toggle to "true", dryRun.kind to dryRun.initial)
        assertEquals(WorkflowInput.Kind.Environment to "", place.kind to place.initial)
        // 種類を書かない欄は、GitHub が文として扱う
        assertEquals(
            WorkflowInput("plain", null, isRequired = false, "", WorkflowInput.Kind.Text),
            workflow.inputs.last(),
        )
    }

    @Test
    fun readsEveryWayToWriteTrigger() {
        assertEquals(emptyList(), read("on: workflow_dispatch")?.inputs)
        assertEquals(emptyList(), read("on: [push, workflow_dispatch]")?.inputs)
        assertEquals(emptyList(), read("on:\n  workflow_dispatch:")?.inputs)
        assertEquals(
            listOf("a"),
            read("\"on\": {workflow_dispatch: {inputs: {a: {type: string}}}}")?.inputs?.map { it.name },
        )
        assertNull(read("on: push"))
        assertNull(read("on: [push, pull_request]"))
        assertNull(read("on:\n  push:"))
    }

    /** 名前を付けていないワークフローを、GitHub はパスで呼ぶ */
    @Test
    fun namesAfterPath() = assertEquals(".github/workflows/release.yaml", read("on: workflow_dispatch")?.name)

    @Test
    fun ignoresWhatIsNotWorkflow() {
        assertNull(read(""))
        assertNull(read("ただの文"))
        assertNull(read("on: [workflow_dispatch"))
        assertNull(read("a: *missing"))
    }

    private fun read(text: String) = readManualWorkflow("release.yaml", text.trimIndent())
}
