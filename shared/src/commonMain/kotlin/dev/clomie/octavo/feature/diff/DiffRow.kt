package dev.clomie.octavo.feature.diff

import dev.clomie.octavo.core.diff.DiffLine
import dev.clomie.octavo.core.diff.Hunk
import dev.clomie.octavo.core.diff.Syntax
import dev.clomie.octavo.core.diff.SyntaxSpan
import dev.clomie.octavo.core.diff.emphasize
import dev.clomie.octavo.core.diff.expandTabs
import dev.clomie.octavo.core.notes.Note
import dev.clomie.octavo.core.talk.Talk
import dev.clomie.octavo.core.text.takeWhole

/** ファイルの差分の中で、画面に並べる 1 行 */
sealed interface DiffRow {
    /** 同じファイルの中で重ならない名前 */
    val key: String

    /**
     * コードの行。
     *
     * [text] は [line] の文字のタブを空白に直したもので、[syntax] と [emphasis] は [text] の位置を指す。
     */
    data class Line(
        val line: DiffLine,
        val text: String,
        val syntax: List<SyntaxSpan>,
        val emphasis: List<IntRange>,
    ) : DiffRow {
        override val key get() = "${line.oldNumber}-${line.newNumber}"

        /**
         * 画面に見せる文字。
         *
         * 1 行に全部を書いた生成物などで描画が止まらないように、長い行は [MAX_SHOWN] 文字で切って「…」を付ける。
         */
        fun shownText(): String = if (isTruncated) text.takeWhole(MAX_SHOWN) + "…" else text

        /** [shownText] が、長い行を切って「…」を付けている */
        val isTruncated get() = text.length > MAX_SHOWN
    }

    /** 差分に含まれない行を省いた所。[hidden] は省いた行数で、ファイルの長さが分からない間は null */
    data class Gap(
        val index: Int,
        val hidden: Int?,
    ) : DiffRow {
        override val key get() = "gap-$index"
    }
}

/** 1 つのファイルに並べる行と、行番号と横送りの幅を決める値 */
class DiffRowList(
    val rows: List<DiffRow>,
) {
    val maxNumber: Int
    val maxColumns: Int

    init {
        val lines = rows.filterIsInstance<DiffRow.Line>()
        maxNumber = lines.maxOfOrNull { maxOf(it.line.newNumber ?: 0, it.line.oldNumber ?: 0) } ?: 0
        maxColumns = lines.maxOfOrNull { it.shownText().columns() } ?: 0
    }

    private val notes = LastPlacement<Note> { placeNotes(rows, it) }
    private val talks = LastPlacement<Talk> { placeTalks(rows, it) }

    /** [notes] を付けた行を探す */
    internal fun placeNotes(notes: List<Note>): Placement<Note> = this.notes.of(notes)

    /** [talks] の付いた行を探す */
    internal fun placeTalks(talks: List<Talk>): Placement<Talk> = this.talks.of(talks)
}

/** 行の並びも、置くものも変わらない間は、ほかの状態が変わるたびに探し直さないように、前の結果を返す */
private class LastPlacement<T>(
    private val place: (List<T>) -> Placement<T>,
) {
    private var last: Pair<List<T>, Placement<T>>? = null

    fun of(items: List<T>): Placement<T> =
        last?.takeIf { it.first == items }?.second ?: place(items).also { last = items to it }
}

private const val MAX_SHOWN = 3000

/** 省いた所の、上端と下端から開いた行数 */
data class Revealed(
    val top: Int = 0,
    val bottom: Int = 0,
) {
    fun more() = Revealed(top + STEP, bottom + STEP)

    private companion object {
        const val STEP = 20
    }
}

/** 1 つのファイルの差分から、画面に並べる行を作る */
class DiffRows(
    file: DiffFile,
) {
    private val hunks = file.hunks.orEmpty()
    private val syntax = Syntax.of(file.path)
    private val hunkRows = hunks.map(::rowsOf)
    private val hasTail = !file.isWhole && hunks.isNotEmpty() && !hunks.last().reachesEnd()

    /**
     * [content] は変更後のファイルの行で、まだ読んでいなければ null を渡す。
     * [revealed] は、省いた所の番号ごとの開いた行数。
     */
    fun build(
        content: DiffContent? = null,
        revealed: Map<Int, Revealed> = emptyMap(),
    ): DiffRowList = DiffRowList(rows(content, revealed))

    private fun rows(
        content: DiffContent?,
        revealed: Map<Int, Revealed>,
    ): List<DiffRow> =
        buildList {
            var next = 1
            hunks.forEachIndexed { index, hunk ->
                val offset = hunk.oldStart - hunk.newStart
                addGap(index, next until hunk.newStart, offset, content, revealed[index], hasTop = index > 0)
                addAll(hunkRows[index])
                next = hunk.newEnd
            }
            if (!hasTail) return@buildList
            if (content == null) {
                add(DiffRow.Gap(hunks.size, hidden = null))
            } else {
                val offset = hunks.last().let { it.oldEnd - it.newEnd }
                val index = hunks.size
                addGap(index, next..content.lines.size, offset, content, revealed[index], hasBottom = false)
            }
        }

    /** 変更後の行番号 [numbers] の行を、開いた分だけ並べ、残りを [DiffRow.Gap] にする */
    private fun MutableList<DiffRow>.addGap(
        index: Int,
        numbers: IntRange,
        offset: Int,
        content: DiffContent?,
        revealed: Revealed?,
        hasTop: Boolean = true,
        hasBottom: Boolean = true,
    ) {
        if (numbers.isEmpty()) return
        val size = numbers.last - numbers.first + 1
        if (content == null || revealed == null) {
            add(DiffRow.Gap(index, size))
            return
        }
        val top = if (hasTop) revealed.top.coerceAtMost(size) else 0
        val bottom = if (hasBottom) revealed.bottom.coerceAtMost(size - top) else 0

        fun lines(range: IntRange) = range.mapNotNull { number -> content.row(number, offset) }

        addAll(lines(numbers.first until numbers.first + top))
        if (top + bottom < size) add(DiffRow.Gap(index, size - top - bottom))
        addAll(lines(numbers.last - bottom + 1..numbers.last))
    }

    private fun rowsOf(hunk: Hunk): List<DiffRow.Line> {
        val lines = hunk.lines.map { it.copy(text = it.text.expandTabs()) }
        val emphasis = emphasize(lines)
        // 削除した行の書きかけの文字列などが、追加した行に続いて見えないように、変更前と変更後を別々に読む
        val before = lines.indices.filter { lines[it].oldNumber != null }
        val after = lines.indices.filter { lines[it].newNumber != null }
        val spans = mutableMapOf<Int, List<SyntaxSpan>>()
        for (side in listOf(before, after)) {
            syntax?.highlight(side.map { lines[it].text })?.forEachIndexed { index, found ->
                spans[side[index]] = found
            }
        }
        return lines.mapIndexed { index, line ->
            DiffRow.Line(hunk.lines[index], line.text, spans[index].orEmpty(), emphasis[index].orEmpty())
        }
    }

    /** 変わっていない行が差分の決まりの 3 行より少なければ、ファイルの終わりまで含んでいる */
    private fun Hunk.reachesEnd() = lines.takeLastWhile { it.kind == DiffLine.Kind.Context }.size < CONTEXT_LINES

    private companion object {
        const val CONTEXT_LINES = 3
    }
}

/** 変更後のファイルの全体 */
class DiffContent(
    path: String,
    val lines: List<String>,
) {
    private val texts = lines.map { it.expandTabs() }
    private val syntax = Syntax.of(path)?.highlight(texts)

    internal fun row(
        number: Int,
        offset: Int,
    ): DiffRow.Line? {
        val text = texts.getOrNull(number - 1) ?: return null
        val line = DiffLine(DiffLine.Kind.Context, number + offset, number, lines[number - 1])
        return DiffRow.Line(line, text, syntax?.get(number - 1).orEmpty(), emptyList())
    }
}
