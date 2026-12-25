package dev.clomie.octavo.feature.job

import dev.clomie.octavo.core.actions.RunState
import dev.clomie.octavo.core.actions.Step
import kotlin.time.Instant

/**
 * ログの行の番号を、[steps] の [Step.number] ごとに分ける。分けられなければ null を返す。
 *
 * ログには、ステップの区切りが書かれていない。
 * ステップの始まりの時刻 (秒まで分かる) と、ステップの初めに Actions が書く行から、境目を決める。
 * 1 秒の中で続けて動いたステップは、時刻だけでは分けられないためである。
 *
 * [seconds] は行ごとの秒までの時刻で、[isCut] なら、ログの前が省かれている。
 */
internal fun splitIntoSteps(
    seconds: List<String>,
    lines: List<String>,
    steps: List<Step>,
    isCut: Boolean,
): Map<Int, IntRange>? {
    val ran = steps.filter { it.state != RunState.Skipped && it.startedAt != null }.sortedBy { it.number }
    val first = seconds.firstOrNull { it.isNotEmpty() } ?: return null
    // 時刻がまったく重ならないログは、ステップの時刻と結び付けられない
    if (ran.none { it.overlaps(first, seconds.last()) }) return null
    val starts = mutableListOf<Int>()
    ran.forEachIndexed { index, step ->
        val from = starts.lastOrNull()?.plus(1) ?: 0
        // 省いた前の部分で始まったステップの行は、残った部分の先頭から続く
        val startsBefore = index == 0 || (isCut && step.start < first)
        starts += if (startsBefore) 0 else startOf(step, ran.getOrNull(index + 1), seconds, lines, from)
    }
    return ran.indices.associate { index ->
        val end = starts.getOrNull(index + 1) ?: lines.size
        ran[index].number to (starts[index] until maxOf(starts[index], end))
    }
}

/** [from] より後ろで、[step] が始まる行 */
private fun startOf(
    step: Step,
    next: Step?,
    seconds: List<String>,
    lines: List<String>,
    from: Int,
): Int {
    val after = (from until lines.size).firstOrNull { seconds[it] >= step.start } ?: return lines.size
    val sameSecond = (after until lines.size).takeWhile { seconds[it] == step.start }
    val following = (step.startedAt ?: return after).nextSecond()
    // 始まりの時刻を記録してから初めの行を書くまでに、秒が変わることがある
    val nextSecond =
        if (next != null && next.start <= following) {
            emptyList()
        } else {
            (after until lines.size).takeWhile { seconds[it] <= following }
        }
    return sameSecond.firstOrNull { lines[it] == "$GROUP${step.name}" }
        ?: (sameSecond + nextSecond).firstOrNull { beginsStep(lines[it]) }
        ?: after
}

/** Actions が、ステップの初めに書く行か */
private fun beginsStep(line: String) =
    line.startsWith("${GROUP}Run ") || line == "Post job cleanup." || line == "Cleaning up orphan processes"

/** ログの行の時刻と比べられる、秒までの時刻 */
private fun Instant.toSecondText() = Instant.fromEpochSeconds(epochSeconds).toString().removeSuffix("Z")

private fun Instant.nextSecond() = Instant.fromEpochSeconds(epochSeconds + 1).toSecondText()

private val Step.start: String get() = startedAt?.toSecondText().orEmpty()

private fun Step.overlaps(
    first: String,
    last: String,
): Boolean = start <= last && (completedAt?.toSecondText() ?: last) >= first

private const val GROUP = "##[group]"
