package dev.clomie.octavo.feature.run

import dev.clomie.octavo.core.actions.RunState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class JobPlanTest {
    /** 右の列のジョブは、左の列のジョブがすべて終わってから動く */
    @Test
    fun ordersJobsByNeeds() {
        val graph =
            graphOf(
                """
                jobs:
                  release:
                    needs: [apk, smoke, build]
                  build: {}
                  apk:
                    needs: build
                  smoke:
                    needs:
                      - build
                  lint: {}
                """,
                "build",
                "lint",
            )!!

        assertEquals(
            listOf(listOf("build", "lint"), listOf("apk", "smoke"), listOf("release")),
            graph.columns.map { it.map(JobBox::id) },
        )
        // build は、apk と smoke をたどれば分かるため、線を引かない
        assertEquals(listOf("apk", "smoke"), graph.box("release").needs)
    }

    /** GitHub は、前のジョブを待っているジョブを返さない */
    @Test
    fun showsJobsGitHubHasNotMade() {
        val file =
            """
            jobs:
              build: {}
              publish:
                name: Publish to ${'$'}{{ inputs.place }}
                needs: build
              notify:
                name: 知らせる
                needs: build
            """

        val waiting = graphOf(file, "build", run = RunState.Running)!!
        assertEquals(
            listOf("publish", "知らせる"),
            listOf("publish", "notify").map {
                waiting
                    .box(it)
                    .rows
                    .single()
                    .name
            },
        )
        assertEquals(JobRow("publish", RunState.Queued, job = null), waiting.box("publish").rows.single())

        val stopped = graphOf(file, "build", run = RunState.Cancelled)!!
        assertEquals(
            RunState.Skipped,
            stopped
                .box("publish")
                .rows
                .single()
                .state,
        )
    }

    /** 1 つのジョブの書き方から GitHub が作った、いくつものジョブを 1 つの箱にまとめ、違う部分だけを見せる */
    @Test
    fun groupsJobsMadeFromOne() {
        val graph =
            graphOf(
                """
                jobs:
                  test:
                    strategy: { matrix: { os: [ubuntu, macos] } }
                  check:
                    uses: ./.github/workflows/check.yaml
                  unit:
                    name: unit tests
                    strategy: { matrix: { node: [20, 22] } }
                    uses: ./.github/workflows/test.yaml
                  screens:
                    name: "Screens: ${'$'}{{ matrix.theme }} (${'$'}{{ matrix.group }})"
                    strategy: { matrix: { theme: [dark, light], group: [1/2, 2/2] } }
                  pack:
                    name: ${'$'}{{ matrix.os }}
                    strategy: { matrix: { os: [windows, linux] } }
                  skipped:
                    strategy: { matrix: { os: [ubuntu, macos] } }
                """,
                "test (ubuntu)",
                "test (macos)",
                "check / format",
                "check / lint / kotlin",
                "unit tests (20) / run",
                "unit tests (22) / run",
                "Screens: dark (1/2)",
                "Screens: light (1/2)",
                "windows",
                "linux",
                "skipped",
            )!!

        assertEquals(
            mapOf(
                "test" to ("test" to listOf("ubuntu", "macos")),
                "check" to ("check" to listOf("format", "lint / kotlin")),
                "unit" to ("unit tests" to listOf("20", "22")),
                "screens" to ("Screens" to listOf("dark (1/2)", "light (1/2)")),
                "pack" to ("pack" to listOf("windows", "linux")),
                "skipped" to (null to listOf("skipped")),
            ),
            graph.boxes.associate { box -> box.id to (box.title to box.rows.map { it.name }) },
        )
    }

    /** 名前がほかのジョブの名前で始まっていても、書いてある文字が多く合う方を選ぶ */
    @Test
    fun prefersMoreSpecificName() {
        val graph =
            graphOf(
                """
                jobs:
                  all:
                    name: check
                    uses: ./.github/workflows/check.yaml
                  lint:
                    name: check / lint
                  any:
                    name: ${'$'}{{ matrix.name }}
                    strategy: { matrix: { name: [a, b] } }
                """,
                "check / format",
                "check / lint",
                "a",
                "b",
            )!!

        assertEquals(
            mapOf("all" to listOf("check / format"), "lint" to listOf("check / lint"), "any" to listOf("a", "b")),
            graph.boxes.associate { box -> box.id to box.rows.map { it.job?.name } },
        )
    }

    /** どのジョブか決められなければ、間違った図を見せない */
    @Test
    fun givesUpOnUnclearNames() {
        val file =
            """
            jobs:
              one: { name: test }
              two: { name: test }
              three: {}
            """

        assertNull(graphOf(file, "test"))
        assertNull(graphOf(file, "four"))
        assertEquals(3, graphOf(file, "three")?.boxes?.size)
    }

    @Test
    fun readsOnlyFilesWithSeveralJobs() {
        assertNull(readJobPlan("jobs: { build: {} }"))
        assertNull(readJobPlan("jobs: ["))
        assertNull(readJobPlan("name: CI"))
        assertNull(readJobPlan("jobs: { a: { needs: b }, b: { needs: a } }"))
    }

    private fun graphOf(
        file: String,
        vararg names: String,
        run: RunState = RunState.Passed,
    ): JobGraph? = readJobPlan(file.trimIndent())!!.toGraph(testRun(*names, state = run))

    private fun JobGraph.box(id: String) = boxes.single { it.id == id }
}
