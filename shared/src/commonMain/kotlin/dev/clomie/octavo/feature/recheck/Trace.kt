package dev.clomie.octavo.feature.recheck

import dev.clomie.octavo.core.diff.DiffLine
import dev.clomie.octavo.core.diff.DiffSide
import dev.clomie.octavo.core.diff.commonIndices
import dev.clomie.octavo.core.notes.Note
import dev.clomie.octavo.core.notes.NoteAnchor
import dev.clomie.octavo.core.notes.findIn

/** コメントを付けた行が、今のファイルでどうなったか */
sealed interface Trace {
    /** コメントを付けた行の、今の場所。無くなったか、追えなければ null */
    val place: NoteAnchor?

    /** 行は変わっていない */
    data class Kept(
        override val place: NoteAnchor,
    ) : Trace

    /** 行が変わった */
    data class Changed(
        override val place: NoteAnchor?,
        /** [place] の行のうち、コメントを書いた後に足した行の番号 */
        val added: List<Int>,
        /** 行を変えたコミット。1 つに決められなければ null */
        val commit: String? = null,
    ) : Trace

    /** 行を、今のファイルに見つけられない */
    data object Lost : Trace {
        override val place = null
    }
}

/** 1 つのファイルの、コメントを書いた時点と今の行。同じ時点に書いたコメントは、これを共有して 1 度だけ比べる */
internal class FileVersions(
    /** 書いた時点の行。読めなければ null */
    val then: List<String>?,
    /** 今の行。ファイルが無ければ null */
    val now: List<String>?,
) {
    /** [then] の行の位置から、[now] に残っている同じ行の位置を引く。比べられなければ null */
    val moved: Map<Int, Int>? by lazy { if (then == null || now == null) null else commonIndices(then, now)?.toMap() }
}

internal fun Note.traceIn(file: FileVersions): Trace =
    when {
        side == DiffSide.Before -> traceRemoved(file.then, file.now)
        file.now == null -> Trace.Lost
        else -> traceKept(file) ?: placeIn(file.now)?.let(Trace::Kept) ?: Trace.Lost
    }

/** 書いた時点にもう消えていた行は、戻っていなければ、変わっていないとみなす */
private fun Note.traceRemoved(
    then: List<String>?,
    now: List<String>?,
): Trace {
    val place = now?.let(::placeIn) ?: return Trace.Kept(anchor)
    // 書いた時点にも同じ行がほかの場所にあれば、見つけた行が、戻した行なのか元からある行なのかを決められない
    val isRestored = then != null && placeIn(then) == null
    return if (isRestored) Trace.Changed(place, added = (place.start..place.end).toList()) else Trace.Lost
}

/** 書いた時点と今のファイルを比べて、行を追う。比べられなければ null */
private fun Note.traceKept(file: FileVersions): Trace? {
    val then = file.then ?: return null
    val now = file.now ?: return null
    val first = start - 1
    val last = end - 1
    if (last > then.lastIndex || then.slice(first..last) != code) return null
    val moved = file.moved ?: return null
    val places = (first..last).map(moved::get)
    // 変わった行は、残っている前後の行に挟まれた所にある
    val from = places.first() ?: ((0 until first).reversed().firstNotNullOfOrNull(moved::get) ?: -1) + 1
    val to = places.last() ?: ((last + 1..then.lastIndex).firstNotNullOfOrNull(moved::get) ?: now.size) - 1
    val place = if (from <= to) now.anchorAt(from..to) else null
    val isKept = null !in places && to - from == last - first
    if (place != null && isKept) return Trace.Kept(place)
    val kept = moved.values.toSet()
    return Trace.Changed(place, added = (from..to).filter { it !in kept }.map { it + 1 })
}

/** 同じコードの行のうち、書いた行番号にいちばん近いもの */
private fun Note.placeIn(lines: List<String>): NoteAnchor? =
    findIn(lines.mapIndexed { index, text -> DiffLine(DiffLine.Kind.Context, index + 1, index + 1, text) })
        ?.let(lines::anchorAt)

private fun List<String>.anchorAt(range: IntRange) =
    NoteAnchor(DiffSide.After, range.first + 1, range.last + 1, slice(range))
