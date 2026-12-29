package dev.clomie.octavo.core.code

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import dev.clomie.octavo.core.design.OctavoTheme

/**
 * 画面に見せる行の文字から、元のコードの文字を取り戻すための印。
 *
 * 画面の文字は、折り返しのために改行と字下げを入れ、タブを空白に広げ、長すぎる行を省いて「…」を付けている。
 * 選んだ文字をコピーしたり入力欄に入れたりするときは、この印を使って、画面に見せるために足した部分を取り除く。
 * `AnnotatedString.subSequence` は、選んだ範囲を切り出すとき、印も範囲に合わせて切り出す。
 */
private const val SKIPPED = "octavo.skipped"

/** タブ 1 つ分に広げた空白の印。値は行の中でのタブの順番で、折り返しで 2 つに分かれた空白が、タブ 1 つに戻るように使う */
private const val TAB = "octavo.tab"

/** [range] は画面に見せるために足した文字で、元のコードには無い */
internal fun AnnotatedString.Builder.markSkipped(range: IntRange) =
    addStringAnnotation(SKIPPED, "", range.first, range.last + 1)

/** [range] は、[index] 番目のタブを広げた空白 */
internal fun AnnotatedString.Builder.markTab(
    range: IntRange,
    index: Int,
) = addStringAnnotation(TAB, index.toString(), range.first, range.last + 1)

/** 印を使って、元のコードの文字に戻す。印の範囲の一部だけを選んでいたタブは、タブ 1 つに戻す */
internal fun AnnotatedString.toSourceText(): String {
    val marks =
        getStringAnnotations(0, length)
            .filter { (it.tag == SKIPPED || it.tag == TAB) && it.start < it.end }
            .sortedBy { it.start }
    return buildString {
        var position = 0
        val tabs = mutableSetOf<String>()
        for (mark in marks) {
            append(text, position, mark.start)
            if (mark.tag == TAB && tabs.add(mark.item)) append('\t')
            position = mark.end
        }
        append(text, position, text.length)
    }
}

/** 選んだ行ごとの文字を、行の区切りの改行でつないだ、元のコードの文字 */
internal fun List<AnnotatedString>.toSourceText(): String = joinToString("\n") { it.toSourceText() }

/**
 * [content] に並べた文字のうち、選べる文字を、行をまたいで選べるようにする。
 *
 * 行番号・見出し・コメントの吹き出しなど、コードでない文字は、[androidx.compose.foundation.text.selection.DisableSelection] で選べなくする。
 * 選んだ文字のコピーは、画面に見せるために足した文字を除いた元のコードを、[onCopy] へ渡す。
 * 黄色は利用者が付けた印だけに使うため、選んだ文字は、黄色く選んだ行の上でも見える青にする。
 */
@Composable
internal fun CodeSelectionArea(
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
    ) {
        SelectionContainer(selection, modifier.searchesSelection(selection, onFindReferences), content)
    }
}

private const val SELECTION_ALPHA = 0.45f

/**
 * 行のタップ。
 *
 * 長押しで文字を選べるように、指を置いた時点では何も受け取らず、指を離したときにだけ [onTap] を呼ぶ。
 * 文字を選んでいる間のタップは、選択の解除だけにして、行を選ばない。
 */
@Composable
internal fun Modifier.tapLine(
    onClickLabel: String,
    isSelectingText: () -> Boolean,
    onTap: () -> Unit,
): Modifier {
    val currentIsSelecting by rememberUpdatedState(isSelectingText)
    val currentOnTap by rememberUpdatedState(onTap)
    return pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            // 選択の解除は、タップが終わるときにコンテナが行う。指を置いた時点の状態で決める
            val wasSelecting = currentIsSelecting()
            if (waitForUpOrCancellation() != null && !wasSelecting) currentOnTap()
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

/** 選んでいる文字を、元のコードの文字で返す */
internal val SelectionState.sourceText get() = selectedTexts.toSourceText()

/** 入力欄のカーソルの位置に [text] を入れ、カーソルを入れた文字の後ろへ置く。選んでいる範囲があれば置き換える */
internal fun TextFieldState.insertAtCursor(text: String) =
    edit {
        val range = selection
        replace(range.min, range.max, text)
        selection = TextRange(range.min + text.length)
    }
