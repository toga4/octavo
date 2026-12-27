package dev.clomie.octavo.feature.job

import dev.clomie.octavo.core.actions.Job
import dev.clomie.octavo.core.actions.RunState
import dev.clomie.octavo.core.actions.Step
import dev.clomie.octavo.core.github.FileTail
import dev.clomie.octavo.core.github.JobRef
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.github.RunRef
import dev.clomie.octavo.core.settings.LineDisplay
import dev.clomie.octavo.renderScreen
import kotlin.test.Test
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

class JobScreens {
    @Test
    fun failed() = render("job-failed", failedState)

    @Test
    fun failedLight() = render("job-failed-light", failedState, darkTheme = false)

    @Test
    fun scrolled() = render("job-scroll", failedState.copy(lineDisplay = LineDisplay.Scroll))

    /** 開いたステップの見出しは、ログを送っても上に残る */
    @Test
    fun failedAtEnd() = render("job-failed-end", failedState.move(-1).move(-1))

    @Test
    fun searching() {
        render("job-search", failedState.finding("test"))
    }

    @Test
    fun running() =
        render(
            "job-running",
            JobUiState(REF).show(
                page(
                    RunState.Running,
                    listOf(
                        step(1, "Set up job", 0, 2),
                        step(2, "Run actions/checkout@v7", 2, 5),
                        step(3, "Start emulator", 5, 46),
                        step(4, "Run ./gradlew connectedCheck", 46, null),
                        step(5, "Upload reports", null, null),
                        step(9, "Post Run actions/checkout@v7", null, null),
                    ),
                ),
            ),
        )

    /** ステップに分けられないログは、最後にまとめて見せる */
    @Test
    fun whole() =
        render(
            "job-whole",
            JobUiState(REF)
                .show(page(RunState.Passed, listOf(step(1, "Set up job", 0, 2))))
                .show(readJobLog(FileTail("時刻の無いログ\n2 行目", isCut = false), emptyList())),
        )

    @Test
    fun missing() =
        render(
            "job-missing",
            JobUiState(REF, openSteps = setOf(1))
                .show(page(RunState.Failed, listOf(step(1, "Set up job", 0, 2, RunState.Failed))))
                .copy(openSteps = setOf(1))
                .show(log = null),
        )

    private fun render(
        name: String,
        state: JobUiState,
        darkTheme: Boolean = true,
    ) = renderScreen(name, darkTheme) {
        JobScreen(
            state,
            onPerform = {},
            onRefresh = {},
            onBack = {},
            onOpenRun = {},
            onOpenInBrowser = {},
            onShare = {},
            clock =
                object : Clock {
                    override fun now() = START + 171.seconds
                },
        )
    }

    private val failedState: JobUiState
        get() {
            val steps =
                listOf(
                    step(1, "Set up job", 0, 2),
                    step(2, "Run actions/checkout@v7", 2, 5),
                    step(3, "Cache Gradle", 5, 16),
                    step(4, "Start emulator", 16, 54),
                    step(5, "Run ./gradlew connectedCheck", 54, 160, RunState.Failed),
                    step(6, "Upload reports", 160, 166),
                    step(7, "Notify", 166, 166, RunState.Skipped),
                    step(12, "Post Cache Gradle", 166, 167),
                    step(13, "Complete job", 167, 168),
                )
            return JobUiState(REF)
                .show(page(RunState.Failed, steps))
                .show(readJobLog(FileTail(LOG, isCut = false), steps))
        }

    private fun page(
        state: RunState,
        steps: List<Step>,
    ) = JobPage(
        Job(
            ref = REF,
            nodeId = "job",
            name = "test (android)",
            workflow = "CI",
            attempt = 1,
            state = state,
            startedAt = START,
            completedAt = if (state.isActive) null else START + 168.seconds,
            steps = steps,
        ),
        runNumber = 207,
        lastAttempt = 1,
        isRunActive = state.isActive,
    )

    private fun step(
        number: Int,
        name: String,
        start: Int?,
        end: Int?,
        state: RunState =
            when {
                start == null -> RunState.Queued
                end == null -> RunState.Running
                else -> RunState.Passed
            },
    ) = Step(number, name, state, start?.let { START + it.seconds }, end?.let { START + it.seconds })

    private companion object {
        val REF = JobRef(RunRef(RepositoryRef("toga4", "octavo"), 5000), 7)
        val START = Instant.parse("2026-01-10T00:00:00Z")
        const val ESC = "\u001B"

        fun log(
            second: Int,
            text: String,
        ) = text.trimIndent().lines().joinToString("\n") {
            "${(START + second.seconds).toString().removeSuffix("Z")}.1234567Z $it"
        }

        val LOG =
            listOf(
                log(0, "Current runner version: '2.338.2'"),
                log(2, "##[group]Run actions/checkout@v7\n##[endgroup]\nSyncing repository: toga4/octavo"),
                log(5, "##[group]Run actions/cache@v5\n##[endgroup]\nCache restored"),
                log(16, "##[group]Run ./emulator.sh\n##[endgroup]\nEmulator booted"),
                log(
                    54,
                    """
                    ##[group]Run ./gradlew connectedCheck
                    $ESC[36;1m./gradlew connectedCheck$ESC[0m
                    shell: /usr/bin/bash -e {0}
                    ##[endgroup]
                    > Task :shared:compileKotlinAndroid $ESC[32mUP-TO-DATE$ESC[0m
                    > Task :shared:compileDebugAndroidTestKotlin
                    ##[warning]The option 'android.useAndroidX' is deprecated and should not be used anymore
                    > Task :shared:connectedDebugAndroidTest
                    Starting 87 tests on emulator-5554 - 17
                    """,
                ),
                log(
                    158,
                    """

                    DiffListTest > 閉じたグループを開くと、元の行がすべて戻る FAILED
                      org.junit.ComparisonFailure: expected: 24 but was: 21
                        at DiffListTest.kt:41
                        at java.lang.reflect.Method.invoke(Native Method)

                    Finished 87 tests on emulator-5554 - 17

                    87 tests completed, 1 failed
                    > Task :shared:connectedDebugAndroidTest $ESC[31;1mFAILED$ESC[0m

                    BUILD FAILED in 2m 21s
                    142 actionable tasks: 38 executed, 104 up-to-date
                    ##[error]Process completed with exit code 1.
                    """,
                ),
                log(160, "##[group]Run actions/upload-artifact@v7\n##[endgroup]\nArtifact reports has been uploaded"),
                log(166, "Post job cleanup."),
                log(167, "Cleaning up orphan processes"),
            ).joinToString("\n")
    }
}

internal fun JobUiState.move(distance: Int): JobUiState = show(marks.move(distance))

/** [word] を探し、最初に見つけた所を見せる */
internal fun JobUiState.finding(word: String): JobUiState =
    show(marks.copy(word = word, hits = foundLog?.search(word).orEmpty(), isDone = true, current = -1).move(1))
