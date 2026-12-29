package dev.clomie.octavo.feature.release

import dev.clomie.octavo.Stage
import dev.clomie.octavo.core.platform.DownloadState
import dev.clomie.octavo.core.release.ReleaseChanges
import dev.clomie.octavo.core.release.ReleaseKind
import dev.clomie.octavo.core.release.TestRelease
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.markdownActions
import dev.clomie.octavo.renderScreen
import kotlin.test.Test
import kotlin.time.Duration.Companion.hours

class ReleaseScreens {
    private val state =
        ReleaseUiState(TestRelease.ref, TestRelease, ReleaseChanges("v0.1.200", commits = 14))

    @Test
    fun loaded() =
        render(
            "release",
            state.copy(downloads = mapOf("release:22" to DownloadState.Running(7_100_000, 11_600_000))),
        )

    @Test
    fun light() =
        render("release-light", state.copy(downloads = mapOf("zip" to DownloadState.Saved)), darkTheme = false)

    /** 変更点の中を探している */
    @Test
    fun finding() =
        render("release-find", state) {
            tap("Find in release notes")
            type("を")
        }

    /** 初めの版には、比べる前の版が無い */
    @Test
    fun plain() {
        val plain =
            TestRelease.copy(
                title = "とても長い名前を付けた、いちばん初めの版",
                kind = ReleaseKind.Published,
                body = emptyList(),
                files = emptyList(),
            )
        render("release-plain", state.copy(release = plain, changes = null))
    }

    @Test
    fun missing() =
        render(
            "release-missing",
            ReleaseUiState(TestRelease.ref, progress = Progress(error = "v0.1.202 の Release が無い")),
        )

    /** 一覧などから開いて、まだ読み終えていない */
    @Test
    fun opening() =
        render(
            "release-opening",
            ReleaseUiState(
                TestRelease.ref,
                progress = Progress(isLoading = true),
                knownTitle = "差分の行を折り返す",
            ),
        )

    private fun render(
        name: String,
        state: ReleaseUiState,
        darkTheme: Boolean = true,
        interact: Stage.() -> Unit = {},
    ) = renderScreen(name, darkTheme, interact) {
        ReleaseScreen(
            state,
            onPerform = {},
            onRefresh = {},
            onBack = {},
            onOpenRepository = {},
            onOpenCommit = {},
            onOpenChanges = {},
            onEdit = {},
            onOpenInBrowser = {},
            onShare = {},
            markdownActions(),
            now = TestRelease.publishedAt + 2.hours,
        )
    }
}
