package dev.clomie.octavo.core.editor

import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.text.TextRange
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow

/** 一覧・引用・表の途中で改行を入力したら、次の行にも同じ印を付ける */
@Composable
internal fun rememberLineContinuation(draft: TextFieldState): InputTransformation {
    val lineBreaks = remember(draft) { LineBreaks() }
    LaunchedEffect(lineBreaks) {
        // 改行とは別の変更にする。同じ変更にすると、「元に戻す」で、改行の前に書いた文まで消える
        lineBreaks.collect { draft.content.continueLine()?.let { after -> draft.change { after } } }
    }
    return lineBreaks
}

/** 利用者が改行を入力したことを伝える。日本語の変換を確定する Enter は、改行を入力しないため、ここには届かない */
private class LineBreaks : InputTransformation {
    private val entered = Channel<Unit>(Channel.CONFLATED)

    override fun TextFieldBuffer.transformInput() {
        // 変わった範囲では見分けない。キーボードは、書いている途中の単語を、同じ文のまま改行と一緒に送り直すことがある
        val broken = originalText.replaceRange(originalSelection.min, originalSelection.max, "\n")
        // 貼り付けた文の改行は、書いてあるまま残す
        if (broken.contentEquals(asCharSequence())) entered.trySend(Unit)
    }

    suspend fun collect(onEnter: () -> Unit) = entered.receiveAsFlow().collect { onEnter() }
}

/** カーソルの直前が改行なら、前の行の続きの印を付ける。続ける印が無ければ null を返す */
internal fun EditorText.continueLine(): EditorText? {
    val lineBreak = selection.min - 1
    if (!selection.collapsed || text.getOrNull(lineBreak) != '\n') return null
    val start = text.lastIndexOf('\n', lineBreak - 1) + 1
    val line = text.substring(start, lineBreak)
    val rest = text.substring(selection.min).substringBefore('\n')
    val before = text.substring(0, start).lines().dropLast(1)
    if (before.count { it.trimStart().startsWith(FENCE) } % 2 == 1) return null
    nextRow(before, line + rest)?.let {
        return replace(TextRange(start, selection.min + rest.length), it.text, it.selection)
    }
    val next = nextMark(line) ?: return null
    // 中身を書いていない行で改行したら、一覧を終える
    return if (next.isEmptyLine && rest.isBlank()) {
        replace(TextRange(start, selection.min), next.closed)
    } else {
        replace(TextRange(selection.min), next.mark)
    }
}

/** 次の行の頭に付ける印 */
private class NextLine(
    val mark: String,
    /** 印だけがあり、中身を書いていない */
    val isEmptyLine: Boolean,
    /** 中身の無い行で改行したときに、その行に残す文 */
    val closed: String,
)

private fun nextMark(line: String): NextLine? {
    val quote = QuoteMarks.matchAt(line, 0)?.value.orEmpty()
    val body = line.removePrefix(quote)
    val indent = body.substring(0, body.indent())
    val mark = ItemMark.matchAt(body, indent.length)?.value.orEmpty()
    if (quote.isEmpty() && mark.isEmpty()) return null
    val next =
        when {
            TaskMark.matches(mark) -> "${mark.first()} [ ] "
            NumberMark.matches(mark) -> mark.replace(Digits) { "${it.value.toInt() + 1}" }
            else -> mark
        }
    // 引用の中の一覧は、一覧だけを終えて、引用は続ける
    return NextLine(
        quote + indent + next,
        isEmptyLine = body.length == indent.length + mark.length || body.isBlank(),
        closed = if (mark.isEmpty()) "" else quote,
    )
}

/**
 * 表の [row] の次に、同じ数の列を持つ空の行を足し、初めの列を選ぶ。[row] に何も書いていなければ、消して表を終える。
 *
 * 列を書いている途中で改行しても、[row] は割らない。見出しの行では、区切りの行と離れるため足さない。
 */
private fun nextRow(
    before: List<String>,
    row: String,
): EditorText? {
    val table = before.takeLastWhile { it.isRow() } + row
    if (!row.isRow() || table.none { TableRule.matches(it) }) return null
    val cells = row.trim().removeSurrounding("|").split(Column)
    if (cells.all { it.isBlank() }) return EditorText("", TextRange.Zero)
    return EditorText("$row\n|" + "  |".repeat(cells.size), TextRange(row.length + "\n| ".length))
}

private fun String.isRow() = trim().let { it.length > 1 && it.startsWith('|') && it.endsWith('|') }

private const val FENCE = "```"
private val QuoteMarks = Regex("""(?:\s*> ?)+""")
private val Digits = Regex("""[0-9]+""")
private val TableRule = Regex("""\s*\|(?:\s*:?-+:?\s*\|)+\s*""")

/** エスケープした `\|` は、列の区切りではない */
private val Column = Regex("""(?<!\\)\|""")
