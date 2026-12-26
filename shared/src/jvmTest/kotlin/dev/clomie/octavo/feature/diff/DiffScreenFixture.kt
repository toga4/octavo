package dev.clomie.octavo.feature.diff

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.markdown.MarkdownRenderers
import dev.clomie.octavo.core.post.rememberWriting
import dev.clomie.octavo.core.talk.TalkAction

/** 差分の画面を、状態を持つ偽の ViewModel とつないで動かす。画面を操作するテストの土台 */
@OptIn(ExperimentalTestApi::class)
abstract class DiffScreenFixture {
    protected var state by mutableStateOf(DiffSamples.state(DiffSamples.large))
    protected var talks by mutableStateOf(DiffSamples.talks())
    protected val talkActions = mutableListOf<TalkAction>()

    /** 画面の下から空ける高さ。キーボードが出て、一覧が短くなる様子を真似る */
    protected var bottomInset by mutableStateOf(0.dp)
    protected val added = mutableListOf<String>()
    protected val moves = mutableListOf<NoteAction.MoveSelection>()
    protected val copied = mutableListOf<String>()

    /** 差分と会話を読み直した回数 */
    protected var loadCount = 0
    protected var talkLoadCount = 0

    /** 「戻る」の操作を送る入力 */
    protected val back = DirectNavigationEventInput()

    /** コメントの保存に失敗する */
    protected var failsToSave = false

    protected fun perform(action: DiffAction) {
        when (action) {
            is DiffAction.Load -> {
                loadCount++
            }

            is DiffAction.ToggleFile -> {
                update(action.path, DiffFileState::toggleOpen)
            }

            is DiffAction.ToggleViewed -> {
                update(action.path, DiffFileState::toggleView)
            }

            is DiffAction.Show -> {
                state = state.copy(target = action.target)
            }

            is DiffAction.TargetShown -> {
                state = state.copy(target = null)
            }

            is DiffAction.SetCodeSize -> {
                state = state.copy(display = state.display.withCodeSize(action.size))
            }

            is DiffAction.ShowTalks -> {
                state = state.copy(display = state.display.copy(showsTalks = action.isShown))
            }

            is NoteAction -> {
                performOnNotes(action)
            }

            else -> {}
        }
    }

    private fun performOnNotes(action: NoteAction) {
        when (action) {
            is NoteAction.SelectLine -> {
                state = state.select(action.path, action.row)
            }

            is NoteAction.MoveSelection -> {
                moves += action
                state = state.moveSelection(action.edge, action.to)
            }

            is NoteAction.ClearSelection -> {
                state = state.copy(selection = null)
            }

            is NoteAction.Add -> {
                added += action.text
                if (!failsToSave) state = state.noteSaved()
            }

            is NoteAction.DraftCleared -> {
                state = state.copy(isNoteSaved = false)
            }

            else -> {}
        }
    }

    protected fun update(
        path: String,
        transform: (DiffFileState) -> DiffFileState,
    ) {
        state = state.update(path, transform)
    }

    /**
     * スマートフォンの操作に合わせて、タッチで押す。
     *
     * 前のタップから間を空ける。同じ所を素早く 2 回押すと、ダブルタップとして単語を選ぶ。
     */
    protected fun ComposeUiTest.tap(node: SemanticsNodeInteraction) {
        val _ = node.performTouchInput { click() }
        mainClock.advanceTimeBy(TAP_INTERVAL)
    }

    /** 最初のファイルの、[item] 番目の項目の行。その文字は「val item<番号> = ...」で、ほかのファイルと見分けるために id を含む */
    protected fun ComposeUiTest.row(item: Int) =
        onAllNodes(isSelectable() and hasText("val item$item = repository.load(id = 1,", substring = true)).onFirst()

    protected fun ComposeUiTest.tallRow(number: Int) =
        onNode(isSelectable() and hasText("val row$number = $number", substring = true))

    /** 選んだ行の項目の番号 */
    protected fun selectedItems(): List<Int> {
        val selection = checkNotNull(state.selection)
        val file = checkNotNull(state.find(selection.path))
        return checkNotNull(file.content.indicesOf(selection)).map {
            Regex("""val item(\d+) """).find((file.content.rows[it] as DiffRow.Line).code.text)!!.groupValues[1].toInt()
        }
    }

    protected fun ComposeUiTest.showDiff() =
        setContent {
            val dispatcher = checkNotNull(LocalNavigationEventDispatcherOwner.current).navigationEventDispatcher
            remember { dispatcher.addInput(back) }
            OctavoTheme {
                DiffScreen(
                    state,
                    talks,
                    rememberWriting(talks.opened, talks.sentTo) { talkActions += TalkAction.DraftCleared },
                    CommitSamples.wholePull,
                    PlainFrame,
                    ::perform,
                    onPerformTalk = { talkActions += it },
                    onReloadTalks = { talkLoadCount++ },
                    onOpenReview = {},
                    onOpenInBrowser = {},
                    onCopy = { copied += it },
                    markdownActions = remember { MarkdownActions(onCopy = {}, onReload = {}, MarkdownRenderers()) },
                    modifier = Modifier.padding(bottom = bottomInset),
                )
            }
        }

    protected fun ComposeUiTest.list() = onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollToIndex))

    protected companion object {
        /** 題名の行と区切り線の下 */
        const val HEADER_TOP = 42f

        /** ダブルタップの間隔 (ms) より長い */
        const val TAP_INTERVAL = 1000L
    }
}

/** 欄の中で送るほど長いコメント */
internal val LONG_NOTE =
    """
    色の決定とタップの処理は、行ごとの Modifier に切り出して。

    今は折り返しの有無で 2 つの経路があり、横送りのときだけ選択の色が 1 行遅れる。

    - 色は rowColor に集める
    - 押した行の番号は、行の外で決める
    - 横送りと折り返しで、同じテストを通す

    直した後に、長い行のある PR でスクロールの重さも測って。
    """.trimIndent()
