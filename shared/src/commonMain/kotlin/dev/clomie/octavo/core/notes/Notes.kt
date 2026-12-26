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
    /** コピーしたコメントも、読み返せるように残す */
    val isHanded: Boolean = false,
    /** [start] から [end] までの行がある、PR の先端のコミット。この項目の無い版が保存したコメントでは null */
    val commit: String? = null,
) {
    val range: String get() = anchor.range
    val anchor: NoteAnchor get() = NoteAnchor(side, start, end, code)

    /** 同じ文を、[commit] の版の [anchor] の行に付け直したもの */
    fun movedTo(
        anchor: NoteAnchor,
        commit: String,
    ) = copy(side = anchor.side, start = anchor.start, end = anchor.end, code = anchor.code, commit = commit)
}

/** 端末にあるすべてのコメント */
@Serializable
data class Notes(
    val items: List<Note> = emptyList(),
) {
    fun of(pull: PullRequestRef): List<Note> = items.filter { it.pull.isSameAs(pull) }

    /** [commit] は、[anchor] の行を見ていたときの、PR の先端のコミット */
    fun add(
        pull: PullRequestRef,
        commit: String,
        path: String,
        anchor: NoteAnchor,
        text: String,
    ): Notes {
        val id = (items.maxOfOrNull { it.id } ?: 0) + 1
        val note = Note(id, pull, path, anchor.side, anchor.start, anchor.end, anchor.code, text, commit = commit)
        return Notes(items + note)
    }

    /** [ids] のコメントに、コピーした印を付ける */
    fun hand(ids: Set<Int>) = Notes(items.map { if (it.id in ids) it.copy(isHanded = true) else it })

    /** 同じ番号のコメントを [note] に置き換える */
    fun replace(note: Note) = Notes(items.map { if (it.id == note.id) note else it })

    fun remove(id: Int) = Notes(items.filter { it.id != id })
}

/** まだコピーしていないコメント。数えるときも、コピーするものを選ぶときも、この関数を使う */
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
