package dev.clomie.octavo.core.checks

import dev.clomie.octavo.core.text.takeWhole

/**
 * GitHub Actions のジョブのログから、失敗の原因を示す行を数行だけ選ぶ。
 *
 * [log] は、ログの後ろの一部でよい。行は、時刻と色の記号を取り除いて返す。
 * 選べなかったときは空のリストを返す。
 */
internal fun excerptOfLog(log: String): List<String> =
    causeInLog(log.lineSequence().map(::cleanLogLine).toList()).map { (_, text) -> text.takeWhole(MAX_LINE_LENGTH) }

/** [excerptOfLog] が選ぶ行の番号と、前後の空白や `##[error]` を除いた文。[lines] は [cleanLogLine] で整えたログの行である */
internal fun causeInLog(lines: List<String>): List<Pair<Int, String>> {
    val errorIndexes = lines.indices.filter { lines[it].startsWith(ERROR_PREFIX) }
    // 失敗したステップは、最後の `##[error]` を含む。ステップの先頭から後ろだけを調べる
    val start = errorIndexes.lastOrNull()?.let { stepStart(lines, it) } ?: 0
    val errors = errorIndexes.filter { it >= start }
    val written =
        errors.map { it to lines[it].removePrefix(ERROR_PREFIX).trim() }.filter { (_, text) -> isMeaningful(text) }
    if (written.isNotEmpty()) return pick(written.flatMap { (index, text) -> withLead(lines, index, text) })

    val end = errors.firstOrNull() ?: lines.size
    val matched =
        (outputStart(lines, start) until end)
            .filter { isFailureLine(lines[it]) }
            .flatMap { index -> listOfNotNull(index to lines[index].trim(), continuation(lines, index, end)) }
    // `##[error]` が無いときは、どのステップの失敗かが分からない。ログの終わりに近い行を選ぶ
    if (matched.isNotEmpty()) return pick(matched, fromEnd = errors.isEmpty())
    return lastLinesOf(lines, start, end)
}

/** [index] の行を含むステップの、先頭の行。ログの前半が切れていて見つからなければ、先頭 */
private fun stepStart(
    lines: List<String>,
    index: Int,
): Int = (index downTo 0).firstOrNull { lines[it].startsWith(STEP_PREFIX) } ?: 0

/** ステップの先頭にある、実行するコマンドと環境変数の一覧の後ろ。ステップの出力は、この行から始まる */
private fun outputStart(
    lines: List<String>,
    start: Int,
): Int =
    if (lines.getOrNull(start)?.startsWith(STEP_PREFIX) == true) {
        (start until lines.size).firstOrNull { lines[it].startsWith(END_GROUP) }?.plus(1) ?: start
    } else {
        start
    }

/** [lines] の [index] の行の前にある、同じ失敗の説明の行。場所だけを書いた行 (`--> a.rs:1:2`) は、説明の行と対になる */
private fun withLead(
    lines: List<String>,
    index: Int,
    text: String,
): List<Pair<Int, String>> {
    val before = lines.getOrNull(index - 1)?.trim()?.takeIf { it.isNotEmpty() && !it.startsWith("##[") }
    val lead = before?.takeIf { LocationOnly.containsMatchIn(text) }?.let { listOf(index - 1 to it) }.orEmpty()
    return lead + (index to text)
}

/** [index] の行の次にある、場所だけを書いた行 (`at Foo.kt:41`) */
private fun continuation(
    lines: List<String>,
    index: Int,
    end: Int,
): Pair<Int, String>? =
    lines
        .getOrNull(index + 1)
        ?.takeIf {
            index + 1 < end && LocationOnly.containsMatchIn(it)
        }?.let { index + 1 to it.trim() }

/**
 * 重要な行から [MAX_LINES] 行まで選び、ログの順に並べる。
 * 重要さは、場所のある行・特定のエラーの行・集計の行・ビルドツールが最後に出す定型の行の順である。
 * 定型の行は、ほかに行が無いときだけ選ぶ。
 */
private fun pick(
    candidates: List<Pair<Int, String>>,
    fromEnd: Boolean = false,
): List<Pair<Int, String>> {
    val unique = candidates.distinctBy { it.second }
    val ranked = (if (fromEnd) unique.asReversed() else unique).sortedBy { (_, text) -> rankOf(text) }
    val useful = ranked.filter { (_, text) -> rankOf(text) != Rank.Boilerplate }
    return useful
        .ifEmpty { ranked }
        .take(MAX_LINES)
        .sortedBy { it.first }
}

private enum class Rank { Location, Specific, Summary, Boilerplate }

private fun rankOf(text: String): Rank =
    when {
        FinalLine.containsMatchIn(text) -> Rank.Boilerplate
        SummaryLine.containsMatchIn(text) -> Rank.Summary
        locationsIn(text).isNotEmpty() -> Rank.Location
        else -> Rank.Specific
    }

/** `##[error]` の直前の、ステップが出力した最後の行。原因を示す行が見つからないときの代わり */
private fun lastLinesOf(
    lines: List<String>,
    start: Int,
    end: Int,
): List<Pair<Int, String>> =
    (outputStart(lines, start) until end)
        .map { it to lines[it].trim() }
        .filter { (_, text) ->
            text.isNotEmpty() && !text.startsWith("##[") && !isNoise(text) && text.any(Char::isLetterOrDigit)
        }.takeLast(LAST_LINES)

private fun isMeaningful(text: String) = text.isNotEmpty() && !isGenericFailure(text)

private const val ERROR_PREFIX = "##[error]"
private const val STEP_PREFIX = "##[group]Run "
private const val END_GROUP = "##[endgroup]"
private const val MAX_LINES = 6
private const val MAX_LINE_LENGTH = 240
private const val LAST_LINES = 3

private val FinalLine = Regex("""^(BUILD FAILED|FAILURE: )""")

private val SummaryLine = Regex("""\b[1-9]\d* (failed|failures?|errors?)\b|^\s*(Summary|Tests?:|Test Files)""")

private val LocationOnly = Regex("""^\s*(-->|at )\s*\S+.*\d""")
