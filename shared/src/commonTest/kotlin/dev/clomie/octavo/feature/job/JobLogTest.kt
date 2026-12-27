package dev.clomie.octavo.feature.job

import dev.clomie.octavo.core.actions.RunState
import dev.clomie.octavo.core.actions.Step
import dev.clomie.octavo.core.github.FileTail
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant

class JobLogTest {
    /** 1 秒の中で続けて動いたステップも、初めに書く行で分ける */
    @Test
    fun splitsStepsStartedInSameSecond() {
        val log =
            read(
                """
                00:01.9 Current runner version: '2.338.2'
                00:02.1 Complete job name: build
                00:02.6 ##[group]Run actions/checkout@v7
                00:02.7 ##[endgroup]
                00:03.1 Syncing repository
                00:03.8 ##[group]Run actions/setup-java@v6
                00:03.8 ##[endgroup]
                00:03.8 Installed distributions
                00:03.9 ##[group]Run gradle/actions/setup-gradle@v6
                00:04.0 Restored Gradle User Home
                00:41.1 Post job cleanup.
                00:41.1 Stopped daemon
                00:41.4 Post job cleanup.
                00:41.6 Cleaning up orphan processes
                """,
                step(1, "Set up job", 1, 2),
                step(2, "Run actions/checkout@v7", 2, 3),
                step(3, "Set up Java", 3, 3),
                step(4, "Set up Gradle", 3, 4),
                step(5, "Run actions/cache@v5", 4, 4, RunState.Skipped),
                step(9, "Post Set up Gradle", 41, 41),
                step(10, "Post Run actions/checkout@v7", 41, 41),
                step(11, "Complete job", 41, 41),
            )

        assertEquals(
            mapOf(
                1 to listOf("Current runner version: '2.338.2'", "Complete job name: build"),
                2 to listOf("Run actions/checkout@v7", "Syncing repository"),
                3 to listOf("Run actions/setup-java@v6", "Installed distributions"),
                4 to listOf("Run gradle/actions/setup-gradle@v6", "Restored Gradle User Home"),
                5 to emptyList(),
                9 to listOf("Post job cleanup.", "Stopped daemon"),
                10 to listOf("Post job cleanup."),
                11 to listOf("Cleaning up orphan processes"),
            ),
            listOf(1, 2, 3, 4, 5, 9, 10, 11).associateWith { step -> log.of(step).map { it.text } },
        )
        assertFalse(log.isWhole)
    }

    /** GitHub のログは改行で終わる。時刻の無い行は、前の行の続きとして扱う */
    @Test
    fun splitsLogEndingWithoutTime() {
        val steps = listOf(step(1, "Set up job", 1, 2), step(2, "Run make", 3, 9))
        val text =
            "\uFEFF2026-01-01T00:00:01.0Z Prepare\n" +
                "2026-01-01T00:00:03.0Z ##[group]Run make\n" +
                "2026-01-01T00:00:04.0Z 1 行目\n2 行目\n\n"

        val log = readJobLog(FileTail(text, isCut = false), steps)

        assertFalse(log.isWhole)
        assertEquals(listOf("Run make", "1 行目", "2 行目"), log.of(2).map { it.text })
    }

    /** ほかの action を呼ぶ action は、1 つのステップの中に `##[group]Run` を何度も書く */
    @Test
    fun keepsNestedRunsInStep() {
        val log =
            read(
                """
                00:01.0 ##[group]Run ./.github/actions/build
                00:01.1 ##[endgroup]
                00:02.0 ##[group]Run make
                00:05.0 ##[group]Run make install
                00:05.5 ##[group]Run make test
                """,
                step(1, "Build", 1, 5),
                step(2, "Run make test", 5, 9),
            )

        assertEquals(3, log.of(1).size)
        assertEquals(listOf("Run make test"), log.of(2).map { it.text })
    }

    /** 始まりの時刻を記録した後、初めの行を書くまでに、秒が変わることがある */
    @Test
    fun findsStepWrittenInNextSecond() {
        val log =
            read(
                """
                00:01.0 ##[group]Run a
                00:02.99 last line of a
                00:03.01 ##[group]Run b
                00:03.5 output of b
                """,
                step(1, "a", 1, 2),
                step(2, "b", 2, 4),
            )

        assertEquals(listOf("Run a", "last line of a"), log.of(1).map { it.text })
        assertEquals(listOf("Run b", "output of b"), log.of(2).map { it.text })
    }

    /** サービスのコンテナの準備のように、決まった行を書かないステップは、時刻だけで分ける */
    @Test
    fun splitsStepWithoutMarkByTime() {
        val log =
            read(
                """
                00:01.0 Set up
                00:03.2 Checking docker version
                00:05.0 ##[group]Run make
                """,
                step(1, "Set up job", 1, 2),
                step(2, "Initialize containers", 3, 4),
                step(3, "Run make", 5, 6),
            )

        assertEquals(listOf("Checking docker version"), log.of(2).map { it.text })
        assertEquals(1, log.of(3).size)
    }

    @Test
    fun leavesStepsInCutPartWithoutLines() {
        val log =
            read(
                """
                00:07.0 後ろから読んだ行
                00:09.0 ##[group]Run c
                """,
                step(1, "a", 1, 2),
                step(2, "b", 3, 9),
                step(3, "c", 9, 10),
                isCut = true,
            )

        assertEquals(emptyList(), log.of(1))
        assertEquals(listOf("後ろから読んだ行"), log.of(2).map { it.text })
        assertEquals(1, log.of(3).size)
        assertTrue(log.isCut)
    }

    @Test
    fun keepsWholeLogWhenTimesNeverMeet() {
        val noTime = readJobLog(FileTail("時刻の無い行\n次の行\n", isCut = false), listOf(step(1, "a", 1, 2)))
        val other = read("30:00.0 ずれた時計で書いた行", step(1, "a", 1, 2))
        val noSteps = read("00:01.0 ステップの無いジョブ")

        assertEquals(listOf("時刻の無い行", "次の行"), noTime.of(JobLog.WHOLE).map { it.text })
        assertTrue(listOf(noTime, other, noSteps).all { it.isWhole })
        assertEquals(1, other.of(JobLog.WHOLE).size)
    }

    @Test
    fun readsKindsAndGroups() {
        val log =
            read(
                """
                00:01.0 ##[group]Run make
                00:01.0 with:
                00:01.0 ##[endgroup]
                00:01.0 ##[warning]古い設定
                00:01.0 ##[command]/usr/bin/git version
                00:01.0 [command]/usr/bin/git log
                00:01.0 $ESC[31mred$ESC[0m text
                """,
                step(1, "Run make", 1, 2),
            )

        assertEquals(
            listOf(
                LogLine.Kind.Group to "Run make",
                LogLine.Kind.Plain to "with:",
                LogLine.Kind.Warning to "古い設定",
                LogLine.Kind.Command to "/usr/bin/git version",
                LogLine.Kind.ToolCommand to "/usr/bin/git log",
                LogLine.Kind.Plain to "red text",
            ),
            log.of(1).map { it.kind to it.plain },
        )
        assertEquals(listOf(null, 0, null, null, null, null), log.of(1).map { it.group })
        assertEquals(emptyList(), log.errors)
    }

    /** 移る先は、CI の画面に見せる原因の行と、`##[error]` の行である */
    @Test
    fun findsErrorsAndWords() {
        val log =
            read(
                """
                00:01.0 ##[group]Run ./gradlew test
                00:01.1 ##[endgroup]
                00:02.0 LoginTest > keepsToken FAILED
                00:02.0 BUILD FAILED in 2m
                00:02.0 ##[error]Process completed with exit code 1.
                00:03.0 ##[group]Run upload
                00:03.0 ##[error]No files were found
                """,
                step(1, "Test", 1, 2, RunState.Failed),
                step(2, "Upload", 3, 4, RunState.Failed),
            )

        assertEquals(
            listOf(LogPosition(1, 3), LogPosition(2, 1)),
            log.errors.map { it.place }.filter { it != LogPosition(1, 1) },
        )
        assertEquals(listOf(LogPosition(1, 1), LogPosition(1, 2)), log.search("failed").map { it.place })
        assertEquals(emptyList(), log.search(""))
    }

    private fun read(
        text: String,
        vararg steps: Step,
        isCut: Boolean = false,
    ): JobLog {
        val lines = text.trimIndent().lines().joinToString("\n") { "2026-01-01T00:${it.replaceFirst(" ", "00000Z ")}" }
        return readJobLog(FileTail(lines + "\n", isCut), steps.asList())
    }

    private fun step(
        number: Int,
        name: String,
        start: Int,
        end: Int,
        state: RunState = RunState.Passed,
    ) = Step(number, name, state, second(start), second(end))

    private fun second(value: Int) =
        Instant.parse("2026-01-01T00:00:00Z").let { Instant.fromEpochSeconds(it.epochSeconds + value) }

    private companion object {
        const val ESC = "\u001B"
    }
}
