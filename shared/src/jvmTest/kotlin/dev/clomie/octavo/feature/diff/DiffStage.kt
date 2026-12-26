package dev.clomie.octavo.feature.diff

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.markdown.MarkdownRenderers
import dev.clomie.octavo.core.post.rememberSize
import dev.clomie.octavo.core.post.rememberWriting
import dev.clomie.octavo.core.talk.TalkAction
import dev.clomie.octavo.core.talk.TalkEditor
import dev.clomie.octavo.core.talk.TalkUiState
import kotlin.time.Clock
import kotlin.time.Instant

/** 差分の画面に、PR の画面と同じように、パネルと会話の入力欄を組み合わせる */
@Composable
internal fun DiffStage(
    state: DiffUiState,
    talks: TalkUiState,
    onPerform: (DiffAction) -> Unit,
    modifier: Modifier = Modifier,
    onPerformTalk: (TalkAction) -> Unit = {},
    onReloadTalks: () -> Unit = {},
    onCopy: (String) -> Unit = {},
    now: Instant = Clock.System.now(),
) {
    val panels = rememberDiffPanelState()
    val writing = rememberWriting(talks.opened, talks.sentTo) { onPerformTalk(TalkAction.DraftCleared) }
    val editorSize = writing.rememberSize()
    val actions = remember { MarkdownActions(onCopy = {}, onReload = {}, MarkdownRenderers()) }
    DiffLayers(panels, { PanelContent(it, panels, DiffSamples.ref, state, onPerform, onCopy) }, modifier) {
        Column {
            Box(Modifier.weight(1f)) {
                DiffScreen(
                    state,
                    talks,
                    writing,
                    CommitSamples.wholePull,
                    PlainFrame,
                    onPerform,
                    onPerformTalk,
                    onReloadTalks,
                    onOpenPanel = panels::open,
                    onOpenReview = {},
                    onOpenInBrowser = {},
                    onCopy,
                    actions,
                    now = now,
                )
            }
            if (editorSize != null) TalkEditor(talks, writing, editorSize, onSend = {}, onPerformTalk, actions)
        }
    }
}
