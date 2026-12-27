package dev.clomie.octavo.feature.job

import dev.clomie.octavo.core.actions.Step
import dev.clomie.octavo.core.find.ListItem

/** ステップの見出しと、その下に続ける行 */
internal class StepSection(
    /** ステップに分けられなかったログでは null */
    val step: Step?,
    val isOpen: Boolean,
    /** 開いているときだけ、ログの行か、読めない理由を持つ */
    val rows: List<LogRow>,
)

/** 開いたステップの下に置く行 */
internal sealed interface LogRow {
    val key: String

    /** ログを見せられない理由 */
    class Notice(
        step: Int,
        val log: LogState,
    ) : LogRow {
        override val key = "notice:$step"
    }

    class Line(
        val position: LogPosition,
        val line: LogLine,
        /** 折りたたむまとまりの見出しなら、開いているか */
        val isOpen: Boolean,
    ) : LogRow {
        override val key get() = "line:${position.step}:${position.index}"
    }
}

/** 画面に縦に並べるステップと、開いているステップとまとまりの行 */
internal fun sectionsOf(state: JobUiState): List<StepSection> {
    val steps =
        state.page?.job?.steps.orEmpty().map { step ->
            val isOpen = step.number in state.openSteps
            StepSection(step, isOpen, if (isOpen) logRows(state, step.number) else emptyList())
        }
    if (JobLog.WHOLE !in state.openSteps) return steps
    return steps + StepSection(step = null, isOpen = true, logRows(state, JobLog.WHOLE))
}

private fun logRows(
    state: JobUiState,
    step: Int,
): List<LogRow> {
    val lines = (state.log as? LogState.Found)?.log?.of(step).orEmpty()
    if (lines.isEmpty()) return listOf(LogRow.Notice(step, state.log))
    return lines.mapIndexedNotNull { index, line ->
        val position = LogPosition(step, index)
        val isShown = line.group == null || LogPosition(step, line.group) in state.openGroups
        if (isShown) LogRow.Line(position, line, isOpen = position in state.openGroups) else null
    }
}

/** 縦に並べた項目のうち、[position] の行。見せていなければ null */
internal fun List<StepSection>.itemOf(position: LogPosition): ListItem? {
    var count = 0
    for (section in this) {
        if (section.step != null) count++
        val index = section.rows.indexOfFirst { it is LogRow.Line && it.position == position }
        if (index >= 0) return ListItem(count + index, section.rows[index].key)
        count += section.rows.size
    }
    return null
}
