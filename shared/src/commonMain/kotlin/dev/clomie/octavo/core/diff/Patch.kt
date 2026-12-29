package dev.clomie.octavo.core.diff

import dev.clomie.octavo.core.github.ParsedTextSerializer
import kotlinx.serialization.Serializable

/** 差分の 1 行。[oldNumber] は変更前、[newNumber] は変更後の行番号で、その側に無い行では null */
data class DiffLine(
    val kind: Kind,
    val oldNumber: Int?,
    val newNumber: Int?,
    val text: String,
    /** ファイルの最後の行で、行末に改行が無いときに false */
    val hasNewline: Boolean = true,
    /** 変更前の文。空白だけの変更を隠して 1 行にまとめると、変更後の文の [text] と違う */
    val oldText: String = text,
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

/** GitHub の応答の中の `patch`。応答を読むときに、[parsePatch] で組み立てる */
typealias Patch =
    @Serializable(PatchSerializer::class)
    List<Hunk>

object PatchSerializer : ParsedTextSerializer<List<Hunk>>("Patch", ::parsePatch)

/** GitHub の API が返す `patch` (ファイル名の行を含まない unified diff) を解析する */
fun parsePatch(patch: String): List<Hunk> {
    val hunks = mutableListOf<HunkBuilder>()
    for (raw in patch.split('\n')) {
        val header = HunkHeader.find(raw)
        if (header != null) {
            hunks += HunkBuilder(header.start("old"), header.start("new"))
        } else {
            hunks.lastOrNull()?.add(raw)
        }
    }
    return hunks.map { it.build() }
}

private class HunkBuilder(
    private val oldStart: Int,
    private val newStart: Int,
) {
    private val lines = mutableListOf<DiffLine>()
    private var old = oldStart
    private var new = newStart

    fun add(raw: String) {
        when (raw.firstOrNull()) {
            '+' -> lines += DiffLine(DiffLine.Kind.Added, null, new++, raw.content())

            '-' -> lines += DiffLine(DiffLine.Kind.Removed, old++, null, raw.content())

            ' ' -> lines += DiffLine(DiffLine.Kind.Context, old++, new++, raw.content())

            // 「\ No newline at end of file」は、すぐ前の行に付く
            '\\' -> lines.removeLastOrNull()?.let { lines += it.copy(hasNewline = false) }
            // 残りは、patch の末尾の空行
        }
    }

    fun build() = Hunk(oldStart, newStart, lines)

    private fun String.content() = substring(1).removeSuffix("\r")
}

/** [side] の開始位置。行の無い側では、patch は直前の行の番号を書く */
private fun MatchResult.start(side: String): Int {
    val start = checkNotNull(groups[side]).value.toInt()
    return if (groups["${side}Count"]?.value == "0") start + 1 else start
}

private val HunkHeader =
    Regex("""^@@ -(?<old>\d+)(?:,(?<oldCount>\d+))? \+(?<new>\d+)(?:,(?<newCount>\d+))? @@""")
