package dev.clomie.octavo.core.find

/** 見つけた 1 か所 */
data class Hit<out P>(
    /** 行の番号などの、文の場所 */
    val place: P,
    /** 文の中の範囲 */
    val range: IntRange,
)

/** 画面の中で探している言葉と、見つけた所。前と次へ順に移る */
data class Finding<out P>(
    /** 探している言葉。検索欄を閉じていれば null */
    val word: String? = null,
    /** 見つけた所。画面に並ぶ順にする */
    val hits: List<Hit<P>> = emptyList(),
    /** 今の [word] を探し終えた */
    val isDone: Boolean = false,
    /** [hits] のうち、今見せている所の番号。まだ見せていなければ -1 */
    val current: Int = -1,
    /** 移った回数。同じ所へ続けて移ったことを、[FindScroll] が見分ける */
    val serial: Int = 0,
) {
    val isOpen: Boolean get() = word != null

    /** 今見せている所 */
    val shown: Hit<P>? get() = hits.getOrNull(current)

    /** [distance] だけ先の所へ移る。最後の次は、最初に戻る */
    fun move(distance: Int): Finding<P> {
        if (hits.isEmpty()) return this
        val next = if (current < 0 && distance < 0) hits.lastIndex else (current + distance).mod(hits.size)
        return copy(current = next, serial = serial + 1)
    }

    /** 文 [place] の中で、色を付ける所。無ければ null */
    fun marksAt(place: @UnsafeVariance P): FindMarks? = marksWhere { it == place }

    /** [isHere] に合う場所の文の中で、色を付ける所。無ければ null */
    fun marksWhere(isHere: (P) -> Boolean): FindMarks? {
        val here = shown?.takeIf { isHere(it.place) }
        if (word.isNullOrEmpty() && here == null) return null
        return FindMarks(word.orEmpty(), here?.range, if (here == null) 0 else serial)
    }
}

/** 画面の中を探す操作 */
sealed interface FindAction {
    /** 言葉を探す。空なら、検索欄を開くだけにする */
    data class Search(
        val word: String,
    ) : FindAction

    /** 前か後ろの所へ移る。1 なら次、-1 なら前 */
    data class Move(
        val distance: Int,
    ) : FindAction

    data object Close : FindAction
}

/** [word] と書いてある範囲。大文字と小文字を区別しない */
fun String.occurrencesOf(word: String): List<IntRange> {
    if (word.isEmpty()) return emptyList()
    return generateSequence(indexOf(word, ignoreCase = true)) { indexOf(word, it + word.length, ignoreCase = true) }
        .takeWhile { it >= 0 }
        .map { it until it + word.length }
        .toList()
}
