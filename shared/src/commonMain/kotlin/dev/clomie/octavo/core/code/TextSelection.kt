package dev.clomie.octavo.core.code

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.text.selection.SelectionState
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import dev.clomie.octavo.core.design.OctavoTheme

/**
 * [content] に並べたコードや文章の文字を、行や段落をまたいで選べるようにする。
 *
 * 行番号・見出し・ボタンなど、選んでも使わない文字は、[androidx.compose.foundation.text.selection.DisableSelection] で選べなくする。
 * 選んだ文字のコピーは、画面に見せるために足した文字を除いた元の文字を、[onCopy] へ渡す。
 * 黄色は利用者が付けた印だけに使うため、選んだ文字は、黄色く選んだ行の上でも見える青にする。
 */
@Composable
internal fun TextSelectionArea(
    selection: SelectionState,
    onCopy: (String) -> Unit,
    modifier: Modifier = Modifier,
    /** [placedAt] の印を付けた行で選んだ名前の、定義と参照元を見せる */
    onFindReferences: ((PlacedName) -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val colors = OctavoTheme.colors
    val clipboard = LocalClipboard.current
    val currentOnCopy by rememberUpdatedState(onCopy)
    val sourceClipboard =
        remember(clipboard, selection) {
            object : Clipboard by clipboard {
                override suspend fun setClipEntry(clipEntry: ClipEntry?) {
                    // コピーの直後に選択が解除されるため、中断する前に読む
                    val selected = selection.selectedTexts
                    if (selected.isEmpty()) {
                        clipboard.setClipEntry(clipEntry)
                    } else {
                        currentOnCopy(selected.toSourceText())
                    }
                }
            }
        }
    CompositionLocalProvider(
        LocalClipboard provides sourceClipboard,
        LocalTextSelectionColors provides
            TextSelectionColors(colors.accent, colors.accent.copy(alpha = SELECTION_ALPHA)),
        LocalSelection provides selection,
    ) {
        SelectionContainer(selection, modifier.addsToSelectionMenu(selection, onFindReferences)) {
            Box(Modifier.consumeClearingTap(selection), propagateMinConstraints = true) { content() }
        }
    }
}

private const val SELECTION_ALPHA = 0.45f

/** 今いる [TextSelectionArea] で選んでいる文字。その外では null */
internal val LocalSelection = staticCompositionLocalOf<SelectionState?> { null }

/**
 * 選択を解除したタップを、中のものに渡さない。
 *
 * 選択は、範囲の中のどこを押しても解除する。その指で、行を選んだり、チェックボックスを切り替えたり、リンクを開いたりしない。
 */
private fun Modifier.consumeClearingTap(selection: SelectionState) =
    pointerInput(selection) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, PointerEventPass.Initial)
            if (!selection.hasSelectedText) return@awaitEachGesture
            val up = waitForUpOrCancellation(PointerEventPass.Initial)
            // 外側の SelectionContainer が、ここより先に指を離したことを受け取り、選択を解除している
            if (up != null && !selection.hasSelectedText) up.consume()
        }
    }

/**
 * 行のタップ。
 *
 * 長押しで文字を選べるように、指を置いた時点では何も受け取らず、指を離したときにだけ [onTap] を呼ぶ。
 */
@Composable
internal fun Modifier.tapLine(
    onClickLabel: String,
    onTap: () -> Unit,
): Modifier {
    val currentOnTap by rememberUpdatedState(onTap)
    return pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            if (waitForUpOrCancellation() != null) currentOnTap()
        }
    }.semantics(mergeDescendants = true) {
        onClick(onClickLabel) {
            currentOnTap()
            true
        }
    }
}

/** 1 文字以上を選んでいる。マウスのクリックは、文字を選ばない空の選択を作ることがある */
internal val SelectionState.hasSelectedText get() = selectedTexts.any { it.isNotEmpty() }

/** 選んでいる文字を、元の文字で返す */
internal val SelectionState.sourceText get() = selectedTexts.toSourceText()

/** 入力欄のカーソルの位置に [text] を入れ、カーソルを入れた文字の後ろへ置く。選んでいる範囲があれば置き換える */
internal fun TextFieldState.insertAtCursor(text: String) =
    edit {
        val range = selection
        replace(range.min, range.max, text)
        selection = TextRange(range.min + text.length)
    }
