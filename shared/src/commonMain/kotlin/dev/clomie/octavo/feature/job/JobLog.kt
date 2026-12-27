package dev.clomie.octavo.feature.job

import dev.clomie.octavo.core.actions.RunState
import dev.clomie.octavo.core.actions.Step
import dev.clomie.octavo.core.checks.causeInLog
import dev.clomie.octavo.core.checks.colorfulLogLine
import dev.clomie.octavo.core.checks.withoutColors
import dev.clomie.octavo.core.find.Hit
import dev.clomie.octavo.core.find.occurrencesOf
import dev.clomie.octavo.core.github.FileTail

/** ジョブのログ。GitHub はジョブ全体を 1 つの文で返すため、ステップごとに分けて持つ */
class JobLog(
    /** [Step.number] ごとの行。ステップに分けられなければ、すべての行を [WHOLE] に入れる */
    private val sections: Map<Int, List<LogLine>>,
    /** 大きすぎて、前を省いた */
    val isCut: Boolean,
) {
    /** ステップに分けられなかった */
    val isWhole: Boolean get() = WHOLE in sections

    fun of(step: Int): List<LogLine> = sections[step].orEmpty()

    /** 失敗の原因か、`##[error]` の行。ログの順に並ぶ */
    val errors: List<Hit<LogPosition>> =
        find { line -> if (line.isCause || line.kind == LogLine.Kind.Error) listOf(0..0) else emptyList() }

    /** [word] と書いてある所 */
    fun search(word: String): List<Hit<LogPosition>> = find { it.plain.occurrencesOf(word) }

    private fun find(rangesIn: (LogLine) -> List<IntRange>): List<Hit<LogPosition>> =
        sections.entries.sortedBy { it.key }.flatMap { (step, lines) ->
            lines.flatMapIndexed { index, line -> rangesIn(line).map { Hit(LogPosition(step, index), it) } }
        }

    companion object {
        /** 実際のステップは 1 から始まる */
        const val WHOLE = 0
    }
}

/** ログの中の行の場所。[index] は、ステップの中で何番目の行か */
data class LogPosition(
    val step: Int,
    val index: Int,
)

/** ログの 1 行 */
class LogLine(
    /** 色の記号を含む文。`##[error]` などの印は含まない */
    val text: String,
    val kind: Kind,
    /** 折りたたむまとまりの中の行なら、その見出しの [LogPosition.index] */
    val group: Int?,
    /** 失敗の原因として、CI の画面にも見せる行 */
    val isCause: Boolean,
) {
    /** 色の記号を除いた文 */
    val plain: String get() = withoutColors(text)

    /** GitHub Actions が、行の先頭の印で表す種類 */
    enum class Kind(
        /** ログの中の印 */
        internal val mark: String?,
        /** 画面で文の前に付ける言葉 */
        val label: String = "",
    ) {
        Plain(null),
        Group("##[group]"),
        Error("##[error]", "Error: "),
        Warning("##[warning]", "Warning: "),
        Notice("##[notice]", "Notice: "),
        Debug("##[debug]"),
        Command("##[command]"),
        ToolCommand("[command]"),
    }
}

/** [tail] を読み、[steps] ごとに分ける */
internal fun readJobLog(
    tail: FileTail,
    steps: List<Step>,
): JobLog {
    val raw = tail.text.trimEnd('\n').lines()
    val lines = raw.map(::colorfulLogLine)
    // 時刻の無い行は、前の行の続きである
    val seconds = raw.runningFold("") { last, line -> SecondOfLine.find(line)?.value ?: last }.drop(1)
    val ranges = splitIntoSteps(seconds, lines, steps, tail.isCut) ?: mapOf(JobLog.WHOLE to lines.indices)
    val failed = steps.filter { it.state == RunState.Failed }.map { it.number }
    val sections =
        ranges.mapValues { (step, range) ->
            val hasCause = step in failed || (step == JobLog.WHOLE && failed.isNotEmpty())
            readLines(lines, range, if (hasCause) causesIn(lines, range) else emptySet())
        }
    return JobLog(sections, tail.isCut)
}

/** [all] の [range] にある、失敗の原因を示す行の番号。後ろのステップも失敗していると見落とすため、ステップごとに探す */
private fun causesIn(
    all: List<String>,
    range: IntRange,
): Set<Int> =
    causeInLog(range.map { withoutColors(all[it]) }).mapTo(mutableSetOf()) { (index, _) -> range.first + index }

/** [all] の [range] を、種類とまとまりを付けて読む。まとまりの終わりの印は捨てる */
private fun readLines(
    all: List<String>,
    range: IntRange,
    causes: Set<Int>,
): List<LogLine> {
    val lines = mutableListOf<LogLine>()
    var group: Int? = null
    for (index in range) {
        val line = all[index]
        if (line.startsWith(END_GROUP)) {
            group = null
            continue
        }
        val kind = LogLine.Kind.entries.firstOrNull { it.mark?.let(line::startsWith) == true } ?: LogLine.Kind.Plain
        val isHeading = kind == LogLine.Kind.Group
        val text = kind.mark?.let(line::removePrefix) ?: line
        lines += LogLine(text, kind, group.takeUnless { isHeading }, isCause = index in causes)
        if (isHeading) group = lines.lastIndex
    }
    return lines
}

private const val END_GROUP = "##[endgroup]"

/** 行の先頭にある、秒までの時刻。`2026-01-01T00:00:00` の形で、文字の順に並べると時刻の順になる */
private val SecondOfLine = Regex("""^\d{4}-\d\d-\d\dT\d\d:\d\d:\d\d""")
