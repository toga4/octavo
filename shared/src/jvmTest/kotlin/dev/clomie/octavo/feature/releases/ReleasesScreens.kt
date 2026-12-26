package dev.clomie.octavo.feature.releases

import dev.clomie.octavo.core.github.ReleaseRef
import dev.clomie.octavo.core.listing.PagedList
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.markdown.MarkdownRenderers
import dev.clomie.octavo.core.platform.DownloadState
import dev.clomie.octavo.core.release.ReleaseKind
import dev.clomie.octavo.core.release.TestRelease
import dev.clomie.octavo.renderScreen
import kotlin.test.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

class ReleasesScreens {
    private val state =
        ReleasesUiState(
            releases =
                PagedList(
                    listOf(
                        item("v0.1.202", 4.minutes, ReleaseKind.Latest, ""),
                        item("v0.1.200", 20.hours, summary = "文中の画像の後ろで、コードの背景がずれるのを直す"),
                        item("v0.1.198", 22.hours, summary = "差分の中に、会話を出す"),
                        item("v0.2.0-beta.1", 2.days, ReleaseKind.Prerelease, "Issue の画面を試す"),
                        item("v0.3.0", 2.days, ReleaseKind.Draft, "まだ公開していない版の、長い説明を書いた行"),
                        item("some-package-name@12.34.56-alpha.7", 3.days, summary = "とても長いタグの版"),
                        item("v0.1.195", 40.days),
                    ),
                    nextPage = null,
                ),
            latest = TestRelease,
        )

    @Test
    fun loaded() = render("releases", state)

    @Test
    fun saving() =
        render(
            "releases-saving",
            state.copy(
                downloads =
                    mapOf(
                        "release:22" to DownloadState.Running(7_100_000, 11_600_000),
                        "release:21" to DownloadState.Failed,
                    ),
            ),
            darkTheme = false,
        )

    /** 変更点が長く、ファイルも多い版でも、前の版が最初の画面に見える */
    @Test
    fun long() {
        val body = List(8) { TestRelease.body }.flatten()
        val files = List(4) { TestRelease.files }.flatten()
        render("releases-long", state.copy(latest = TestRelease.copy(body = body, files = files)))
    }

    @Test
    fun empty() = render("releases-empty", ReleasesUiState(PagedList(emptyList(), nextPage = null)))

    private fun item(
        tag: String,
        age: Duration,
        kind: ReleaseKind = ReleaseKind.Published,
        summary: String = "",
    ) = ReleaseItem(ReleaseRef(TestRelease.ref.repository, tag), kind, summary, TestRelease.publishedAt - age, tag)

    private fun render(
        name: String,
        state: ReleasesUiState,
        darkTheme: Boolean = true,
    ) = renderScreen(name, darkTheme) {
        ReleasesScreen(
            state,
            onPerform = {},
            onRefresh = {},
            onOpen = {},
            onOpenInBrowser = {},
            MarkdownActions(onCopy = {}, onReload = {}, MarkdownRenderers()),
            now = TestRelease.publishedAt + 4.minutes,
        )
    }
}
