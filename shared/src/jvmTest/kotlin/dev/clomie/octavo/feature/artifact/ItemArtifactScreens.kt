package dev.clomie.octavo.feature.artifact

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import dev.clomie.octavo.Stage
import dev.clomie.octavo.core.artifact.ItemArtifact
import dev.clomie.octavo.core.artifact.LoadedArtifact
import dev.clomie.octavo.core.artifact.PageRenderer
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.core.github.ItemArtifactRef
import dev.clomie.octavo.core.markdown.readMarkdown
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.markdownActions
import dev.clomie.octavo.renderScreen
import kotlin.test.Test
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

class ItemArtifactScreens {
    private val ref = ItemArtifactRef(IssueRef("toga4", "octavo", 77), 1)
    private val updatedAt = Instant.parse("2026-12-25T00:00:00Z")
    private val document =
        ItemArtifact(
            ref,
            "検索の結果をまとめる設計",
            ItemArtifact.Kind.Document,
            Actor("ren-m", avatarUrl = null, isPerson = true),
            updatedAt,
        )
    private val page =
        LoadedArtifact(
            document.copy(name = "測った結果の報告", kind = ItemArtifact.Kind.Page),
            LoadedArtifact.Content.Page("<p>1</p>"),
        )
    private val state =
        ItemArtifactUiState(ref, LoadedArtifact(document, LoadedArtifact.Content.Document(readMarkdown(BODY))))

    @Test
    fun loaded() = render("artifact", state)

    @Test
    fun light() = render("artifact-light", state, darkTheme = false)

    @Test
    fun finding() =
        render("artifact-find", state) {
            tap("Find in artifact")
            type("結果")
        }

    @Test
    fun outline() = render("artifact-outline", state) { tap("Outline") }

    /** ページの代わりに、動かす部品の大きさだけを塗る */
    @Test
    fun page() = render("artifact-page", state.copy(loaded = page), pageRenderer = PaintedPage)

    /** ページを閉じ込められない端末と、ページが固まったとき */
    @Test
    fun withoutRenderer() = render("artifact-outside", state.copy(loaded = page))

    @Test
    fun opening() =
        render(
            "artifact-opening",
            ItemArtifactUiState(ref, progress = Progress(isLoading = true), knownName = document.name),
        )

    private fun render(
        name: String,
        state: ItemArtifactUiState,
        darkTheme: Boolean = true,
        pageRenderer: PageRenderer? = null,
        interact: Stage.() -> Unit = {},
    ) = renderScreen(name, darkTheme, interact) {
        ItemArtifactScreen(
            state,
            onRefresh = {},
            onBack = {},
            onOpenInBrowser = {},
            onShare = {},
            markdownActions(),
            pageRenderer,
            now = updatedAt + 2.hours,
        )
    }

    private object PaintedPage : PageRenderer {
        @Composable
        override fun Page(
            html: String,
            onOpenLink: (String) -> Unit,
            onFail: () -> Unit,
            modifier: Modifier,
        ) = Box(modifier.background(Color.White))
    }

    private companion object {
        const val BODY =
            "<h2>決めること</h2><ul><li>結果の並べ方</li><li>見出しに出す数</li></ul>" +
                "<h2>並べ方</h2><p>ファイルごとに結果をまとめ、差分のファイルと同じ順に並べる。</p>" +
                "<pre>val groups = results.groupBy { it.path }</pre>"
    }
}
