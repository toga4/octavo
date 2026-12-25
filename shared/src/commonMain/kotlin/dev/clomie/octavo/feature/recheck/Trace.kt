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

/**
 * [then] は、コメントを書いた時点のファイルの行で、読めなければ null。
 * [now] は、今のファイルの行で、ファイルが無ければ null。
 */
internal fun Note.traceIn(
    then: List<String>?,
    now: List<String>?,
): Trace =
    when {
        side == DiffSide.Before -> traceRemoved(then, now)
        now == null -> Trace.Lost
        else -> then?.let { traceKept(it, now) } ?: placeIn(now)?.let(Trace::Kept) ?: Trace.Lost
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
private fun Note.traceKept(
    then: List<String>,
    now: List<String>,
): Trace? {
    val first = start - 1
    val last = end - 1
    if (last > then.lastIndex || then.slice(first..last) != code) return null
    val moved = commonIndices(then, now)?.toMap() ?: return null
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
