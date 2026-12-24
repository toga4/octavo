package dev.clomie.octavo.core.diff

/** 差分の 1 行。[oldNumber] は変更前、[newNumber] は変更後の行番号で、その側に無い行では null */
data class DiffLine(
    val kind: Kind,
    val oldNumber: Int?,
    val newNumber: Int?,
    val text: String,
) {
    enum class Kind { Context, Added, Removed }
}

/** 連続した行のまとまり */
data class Hunk(
    val oldStart: Int,
    val newStart: Int,
    val lines: List<DiffLine>,
) {
    val oldEnd: Int = oldStart + lines.count { it.oldNumber != null }
    val newEnd: Int = newStart + lines.count { it.newNumber != null }
}

/** GitHub の API が返す `patch` (ファイル名の行を含まない unified diff) を解析する */
fun parsePatch(patch: String): List<Hunk> {
    val hunks = mutableListOf<Hunk>()
    var lines = mutableListOf<DiffLine>()
    var oldStart = 0
    var newStart = 0
    var old = 0
    var new = 0
    var isInHunk = false

    fun endHunk() {
        if (isInHunk) hunks += Hunk(oldStart, newStart, lines)
        lines = mutableListOf()
    }

    for (raw in patch.split('\n')) {
        val header = HunkHeader.find(raw)
        when {
            header != null -> {
                endHunk()
                isInHunk = true
                // 行の無い側の開始位置は、直前の行の番号になる
                oldStart = header.groupValues[1].toInt() + if (header.groupValues[2] == "0") 1 else 0
                newStart = header.groupValues[3].toInt() + if (header.groupValues[4] == "0") 1 else 0
                old = oldStart
                new = newStart
            }

            !isInHunk -> {}

            raw.startsWith('+') -> {
                lines += DiffLine(DiffLine.Kind.Added, null, new++, raw.content())
            }

            raw.startsWith('-') -> {
                lines += DiffLine(DiffLine.Kind.Removed, old++, null, raw.content())
            }

            raw.startsWith(' ') -> {
                lines += DiffLine(DiffLine.Kind.Context, old++, new++, raw.content())
            }

            // 残りは「\ No newline at end of file」と、patch の末尾の空行
        }
    }
    endHunk()
    return hunks
}

private fun String.content() = substring(1).removeSuffix("\r")

private val HunkHeader = Regex("""^@@ -(\d+)(?:,(\d+))? \+(\d+)(?:,(\d+))? @@""")
