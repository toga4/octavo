package dev.clomie.octavo.core.diff

/** 1 つのファイルの中で、別の所へ移したか、別の所から移しただけの行 */
data class MovedLines(
    /** 消した行の、変更前の行番号 */
    val removed: Set<Int> = emptySet(),
    /** 足した行の、変更後の行番号 */
    val added: Set<Int> = emptySet(),
) {
    operator fun contains(line: DiffLine): Boolean =
        when (line.kind) {
            DiffLine.Kind.Context -> false
            DiffLine.Kind.Removed -> line.oldNumber in removed
            DiffLine.Kind.Added -> line.newNumber in added
        }
}

/**
 * [files] の差分の全体から、移しただけの行を探し、ファイルごとに返す。
 *
 * 消した行のまとまりと、字下げのほかは同じまとまりが、足した行の中にあれば、移しただけとみなす。
 * 1 つの足した行は、1 つの消した行とだけ組にする。写して増やした行は、足した行のまま残る。
 */
fun findMovedLines(files: List<List<Hunk>>): List<MovedLines> {
    val removed = files.runsOf(DiffLine.Kind.Removed)
    val added = files.runsOf(DiffLine.Kind.Added)
    val places = mutableMapOf<String, MutableList<Place>>()
    for (run in added) {
        run.keys.forEachIndexed { index, key -> places.getOrPut(key) { mutableListOf() } += Place(run, index) }
    }
    for (run in removed) {
        var index = 0
        while (index < run.keys.size) {
            val start = Place(run, index)
            // どこにでもある行から探し始めると、比べる所が増えすぎる。そのような行は、隣の行の組から広げて見つける
            val candidates = places[run.keys[index]].orEmpty().takeIf { it.size <= MAX_CANDIDATES }.orEmpty()
            val block = candidates.map { start.blockWith(it) }.maxByOrNull { it.size }
            if (block != null && block.isLongEnough) {
                block.mark()
                index = block.end
            } else {
                index++
            }
        }
    }
    (removed + added).forEach { it.markBlanks() }
    return files.indices.map { file ->
        MovedLines(removed.movedNumbers(file), added.movedNumbers(file))
    }
}

/** 1 つのファイルの中で、番号の続く、消した行か足した行 */
private class Run(
    val file: Int,
    val firstNumber: Int,
    /** 字下げを除いた行 */
    val keys: List<String>,
) {
    val isMoved = BooleanArray(keys.size)

    /** 移した行の隣の空行も、一緒に移したとみなす。1 行だけ色が残ると、変えた行に見えるためである */
    fun markBlanks() {
        for (index in keys.indices) if (isBlankNextTo(index, index - 1)) isMoved[index] = true
        for (index in keys.indices.reversed()) if (isBlankNextTo(index, index + 1)) isMoved[index] = true
    }

    private fun isBlankNextTo(
        index: Int,
        neighbor: Int,
    ) = keys[index].isEmpty() && isMoved.getOrElse(neighbor) { false }
}

private class Place(
    val run: Run,
    val index: Int,
) {
    /** まだ組にしていない行なら、その文 */
    private fun keyAt(offset: Int): String? =
        run.keys.getOrNull(index + offset)?.takeIf { !run.isMoved[index + offset] }

    /** この行と [other] から、同じ行が続く限り上と下に広げたまとまり */
    fun blockWith(other: Place): Block {
        fun isSame(offset: Int) = keyAt(offset).let { it != null && it == other.keyAt(offset) }
        var from = 0
        while (isSame(from - 1)) from--
        var to = 0
        while (isSame(to)) to++
        return if (to == 0) Block(this, other, 0, 0) else Block(this, other, from, to)
    }
}

/** 消した行 [old] と足した行 [new] の、[from] から [to] の前までの行の組 */
private class Block(
    private val old: Place,
    private val new: Place,
    private val from: Int,
    private val to: Int,
) {
    val size get() = to - from

    /** 消した行の中で、まとまりの次の行の位置 */
    val end get() = old.index + to

    /** 閉じ括弧だけの行のように、どこにでもある行を、移したとみなさない */
    val isLongEnough: Boolean
        get() =
            old.run.keys
                .subList(old.index + from, old.index + to)
                .sumOf { key -> key.count { it.isLetterOrDigit() } } >= MIN_LETTERS

    fun mark() {
        for (offset in from until to) {
            old.run.isMoved[old.index + offset] = true
            new.run.isMoved[new.index + offset] = true
        }
    }
}

private fun List<List<Hunk>>.runsOf(kind: DiffLine.Kind): List<Run> =
    flatMapIndexed { file, hunks -> hunks.flatMap { it.runsOf(file, kind) } }

private fun Hunk.runsOf(
    file: Int,
    kind: DiffLine.Kind,
): List<Run> {
    val changed = lines.filter { it.kind == kind }
    val numbers = changed.mapNotNull { it.oldNumber ?: it.newNumber }
    val starts = numbers.indices.filter { it == 0 || numbers[it] != numbers[it - 1] + 1 }
    return starts.zip(starts.drop(1) + numbers.size) { start, end ->
        Run(file, numbers[start], changed.subList(start, end).map { it.text.trim() })
    }
}

private fun List<Run>.movedNumbers(file: Int): Set<Int> =
    filter { it.file == file }.flatMapTo(mutableSetOf()) { run ->
        run.keys.indices
            .filter { run.isMoved[it] }
            .map { run.firstNumber + it }
    }

/** 移したとみなすまとまりの、文字と数字の数の下限。`git diff --color-moved` と同じ */
private const val MIN_LETTERS = 20

/** 同じ行がこれより多くあれば、その行からは探し始めない */
private const val MAX_CANDIDATES = 50
