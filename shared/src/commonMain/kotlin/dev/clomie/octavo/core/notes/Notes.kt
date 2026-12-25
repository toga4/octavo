package dev.clomie.octavo.core.notes

import dev.clomie.octavo.core.diff.DiffSide
import dev.clomie.octavo.core.github.PullRequestRef
import kotlinx.serialization.Serializable

/** 差分の行に書いた、端末の中だけにあるコメント */
@Serializable
data class Note(
    val id: Int,
    val pull: PullRequestRef,
    val path: String,
    val side: DiffSide,
    /** [side] の版での行番号 */
    val start: Int,
    val end: Int,
    /** 書いた時点の行。後から行の位置を探すのと、位置を追えなくなったときに見せるのに使う */
    val code: List<String>,
    val text: String,
    /** コピーして渡したコメントも、読み返せるように残す */
    val isHanded: Boolean = false,
) {
    val range: String get() = rangeOf(start, end)
}

/** 端末にあるすべてのコメント */
@Serializable
data class Notes(
    val items: List<Note> = emptyList(),
) {
    fun of(pull: PullRequestRef): List<Note> = items.filter { it.pull.isSameAs(pull) }

    fun add(
        pull: PullRequestRef,
        path: String,
        anchor: NoteAnchor,
        text: String,
    ): Notes {
        val id = (items.maxOfOrNull { it.id } ?: 0) + 1
        return Notes(items + Note(id, pull, path, anchor.side, anchor.start, anchor.end, anchor.code, text))
    }

    /** [ids] のコメントに、渡した印を付ける */
    fun hand(ids: Set<Int>) = Notes(items.map { if (it.id in ids) it.copy(isHanded = true) else it })

    fun remove(id: Int) = Notes(items.filter { it.id != id })
}

/** まだ渡していないコメント。数えるときも、渡すものを選ぶときも、この関数を使う */
fun List<Note>.unhanded(): List<Note> = filterNot { it.isHanded }

/** 差分を読んでいない画面での並び。ファイルのパスと行の順に並べる */
fun List<Note>.sortedByPlace(): List<Note> = sortedWith(compareBy({ it.path }, { it.start }))

/** コメントを付ける行 */
data class NoteAnchor(
    val side: DiffSide,
    val start: Int,
    val end: Int,
    val code: List<String>,
) {
    val range: String get() = rangeOf(start, end)
}

private fun rangeOf(
    start: Int,
    end: Int,
) = if (start == end) "$start" else "$start–$end"
