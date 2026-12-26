package dev.clomie.octavo.feature.release

import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.markdown.MarkdownRenderers
import dev.clomie.octavo.core.platform.DownloadState
import dev.clomie.octavo.core.release.ReleaseKind
import dev.clomie.octavo.core.release.TestRelease
import dev.clomie.octavo.core.task.Progress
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

    private fun render(
        name: String,
        state: ReleaseUiState,
        darkTheme: Boolean = true,
    ) = renderScreen(name, darkTheme) {
        ReleaseScreen(
            state,
            onPerform = {},
            onRefresh = {},
            onBack = {},
            onOpenRepository = {},
            onOpenCommit = {},
            onOpenChanges = {},
            onOpenInBrowser = {},
            onShare = {},
            MarkdownActions(onCopy = {}, onReload = {}, MarkdownRenderers()),
            now = TestRelease.publishedAt + 2.hours,
        )
    }
}
