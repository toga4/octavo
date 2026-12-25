package dev.clomie.octavo.core.markdown

/**
 * 元の Markdown の [index] 番目のチェックボックスを切り替える。
 *
 * [tasks] は、GitHub がこの Markdown から作った本文のチェックボックスである。
 * 数か状態が合わなければ、位置を読み違えているとみなして null を返す。
 */
internal fun toggleTaskIn(
    markdown: String,
    tasks: List<MarkdownTask>,
    index: Int,
): String? {
    val marks = findTaskMarks(markdown)
    if (marks.map { markdown[it] != ' ' } != tasks.map { it.isDone }) return null
    val position = marks.getOrNull(index) ?: return null
    return markdown.replaceRange(position, position + 1, if (tasks[index].isDone) " " else "x")
}

/** チェックボックスの `[ ]` の、括弧の中の位置。コードとコメントの中のものは含まない */
private fun findTaskMarks(markdown: String): List<Int> {
    val marks = mutableListOf<Int>()
    var fence: String? = null
    var isComment = false
    var start = 0
    for (line in markdown.split('\n')) {
        val opened = fence
        when {
            opened != null -> {
                if (line.closes(opened)) fence = null
            }

            isComment -> {
                isComment = !line.endsComment(from = 0)
            }

            else -> {
                fence = Fence.find(line)?.groupValues?.get(1)
                if (fence == null) {
                    Task.find(line)?.let { marks += start + it.range.last }
                    val comment = line.lastIndexOf(COMMENT_START)
                    isComment = comment >= 0 && !line.endsComment(from = comment)
                }
            }
        }
        start += line.length + 1
    }
    return marks
}

private fun String.closes(fence: String): Boolean {
    val mark = trimStart(' ', '\t', '>').trimEnd()
    return mark.length >= fence.length && mark.all { it == fence.first() }
}

private fun String.endsComment(from: Int) = indexOf(COMMENT_END, startIndex = from) >= 0

private const val COMMENT_START = "<!--"
private const val COMMENT_END = "-->"

/** 引用の `>` と、一覧の行頭の印 */
private const val PREFIX = """^[\s>]*(?:(?:[-*+]|\d{1,9}[.)])\s+)"""
private val Task = Regex("""$PREFIX+\[[ xX](?=]\s+\S)""")

/** コードの囲みの始まり。`` ` `` の囲みの後ろには、`` ` `` を書けない */
private val Fence = Regex("""$PREFIX*(`{3,}(?=[^`]*$)|~{3,})""")
