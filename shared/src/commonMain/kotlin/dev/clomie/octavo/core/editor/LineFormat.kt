package dev.clomie.octavo.core.editor

import androidx.compose.ui.text.TextRange

/**
 * 選んだ範囲を含む行の頭に、[markOf] の印を付ける。どの行にも [mark] があれば外す。
 *
 * [replaced] に合う印は、付ける前に外す。箇条書きを番号の一覧に変えるときに、印を重ねない。
 */
internal fun EditorText.toggleLines(
    mark: Regex,
    replaced: Regex = mark,
    markOf: (Int) -> String,
): EditorText =
    changeLines { lines ->
        val isMarked = lines.all { it.isBlank() || mark.matchesAt(it, it.indent()) } && lines.any { it.isNotBlank() }
        var index = 0
        lines.map { line ->
            // 選んだ範囲の中の空の行には付けない。1 行だけなら、これから書く行である
            if (line.isBlank() && lines.size > 1) return@map line
            val indent = line.indent()
            val old = (if (isMarked) mark else replaced).matchAt(line, indent)?.value.orEmpty()
            line.replaceRange(indent, indent + old.length, if (isMarked) "" else markOf(index++))
        }
    }

/** 選んだ行を、上の項目の中に入る深さまで字下げする。上に項目が無いか、もうその中にあれば変えない */
internal fun EditorText.indent(): EditorText =
    shiftLines { above, line ->
        val parent = above.lastOrNull { it.isItem() && it.indent() <= line.indent() }
        if (parent == null || !line.isItem()) return@shiftLines 0
        (parent.indent() + parent.trimStart().markWidth() - line.indent()).coerceAtLeast(0)
    }

/** 選んだ行を、親の項目と同じ深さまで戻す */
internal fun EditorText.outdent(): EditorText =
    shiftLines { above, line ->
        val parent = above.lastOrNull { it.isItem() && it.indent() < line.indent() }
        (parent?.indent() ?: 0) - line.indent()
    }

/** 選んだすべての行を、初めの行で [widthOf] が返す幅だけずらす。番号の一覧は、移った先に合わせて番号を付け直す */
private fun EditorText.shiftLines(widthOf: (above: List<String>, line: String) -> Int): EditorText {
    val above = text.substring(0, text.lastIndexOf('\n', selection.min - 1) + 1).lines()
    return changeLines { lines ->
        val first = lines.firstOrNull { it.isNotBlank() } ?: return@changeLines lines
        val width = widthOf(above, first)
        if (width == 0) return@changeLines lines
        val shifted = mutableListOf<String>()
        for (line in lines) {
            val moved =
                when {
                    line.isBlank() -> line
                    width > 0 -> " ".repeat(width) + line
                    else -> line.drop(minOf(-width, line.indent()))
                }
            shifted += moved.renumbered(above + shifted)
        }
        shifted
    }
}

/** 番号の項目なら、[above] にある同じ深さの項目の続きの番号にする。無ければ 1 から始める */
private fun String.renumbered(above: List<String>): String {
    val number = Number.matchAt(this, indent()) ?: return this
    val previous = above.lastOrNull { it.isNotBlank() && it.indent() <= indent() }?.takeIf { it.indent() == indent() }
    val next = previous?.let { Number.matchAt(it, it.indent()) }?.let { it.value.toInt() + 1 } ?: 1
    return replaceRange(number.range, "$next")
}

/** 選んだ範囲を含む行を、[change] で変える */
private fun EditorText.changeLines(change: (List<String>) -> List<String>): EditorText {
    val start = text.lastIndexOf('\n', selection.min - 1) + 1
    val end = text.indexOf('\n', selection.max).let { if (it < 0) text.length else it }
    val lines = text.substring(start, end).lines()
    val changed = change(lines)
    if (changed == lines) return this
    val result = changed.joinToString("\n")
    // カーソルだけなら、同じ文字の横に残す
    val cursor = (selection.max - start + changed.first().length - lines.first().length).coerceIn(0, result.length)
    return replace(
        TextRange(start, end),
        result,
        if (selection.collapsed) TextRange(cursor) else TextRange(0, result.length),
    )
}

internal fun String.indent() = length - trimStart().length

private fun String.isItem() = ItemMark.matchesAt(this, indent())

/** 項目の中身が始まる位置。チェックボックスは、中身に含む */
private fun String.markWidth() = BoxlessMark.matchAt(this, 0)?.value?.length ?: 0

private val Number = Regex("""[0-9]{1,9}(?=[.)] )""")
private val BoxlessMark = Regex("""(?:[-*+]|[0-9]{1,9}[.)]) """)
internal val HeadingMark = Regex("""#{1,6} """)
internal val QuoteMark = Regex("""> ?""")

/** GitHub は、10 桁以上の番号を一覧として読まない */
internal val NumberMark = Regex("""[0-9]{1,9}[.)] """)
internal val TaskMark = Regex("""[-*+] \[[ xX]] """)
internal val BulletMark = Regex("""[-*+] (?!\[[ xX]] )""")

/** どの種類でも、一覧の項目の印 */
internal val ItemMark = Regex("""(?:[-*+] (?:\[[ xX]] )?|[0-9]{1,9}[.)] )""")
