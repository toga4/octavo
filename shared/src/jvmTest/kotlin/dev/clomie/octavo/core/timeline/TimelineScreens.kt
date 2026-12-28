package dev.clomie.octavo.core.timeline

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.ui.Modifier
import dev.clomie.octavo.core.anchor.rememberAnchorState
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.talk.TalkSamples
import dev.clomie.octavo.renderScreen
import kotlin.test.Test

/** すべての種類の出来事の、文とアイコン */
class TimelineScreens {
    @Test
    fun kinds() =
        TimelineSamples.everyKind.chunked(IN_SCREEN).forEachIndexed { index, activities ->
            render("timeline-kinds-${index + 1}", TimelineUiState(activities))
        }

    /** 続けて足したものは、初めの数件だけを見せる。読めない出来事があれば、その説明も見せる */
    @Test
    fun details() =
        render("timeline-details", TimelineUiState(TimelineSamples.details, partialError = "Resource not accessible"))

    private fun render(
        name: String,
        timeline: TimelineUiState,
    ) = renderScreen(name) {
        val anchor = rememberAnchorState()
        val actions =
            TimelineActions(onRetry = {}, onArrange = {}, onOpenItem = {}, onOpenLabel = {}, onOpenCode = {})
        val rows = timeline.rowsWith(emptyList<Unit>(), idOf = { "" }, startOf = { TalkSamples.now })
        LazyColumn(Modifier.fillMaxSize().background(OctavoTheme.colors.background)) {
            timelineItems(
                rows,
                onRetry = {},
                activity = {
                    ActivityRow(it, PullRequestRef("toga4", "octavo", 42), TalkSamples.now, actions, anchor)
                },
                post = {},
            )
        }
    }

    private companion object {
        const val IN_SCREEN = 28
    }
}
