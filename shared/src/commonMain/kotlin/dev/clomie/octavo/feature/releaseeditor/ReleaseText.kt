package dev.clomie.octavo.feature.releaseeditor

import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.pick.Choice
import kotlinx.serialization.Serializable

/** Release に書く内容 */
@Serializable
data class ReleaseText(
    /** 選ぶまでは空 */
    val tag: String = "",
    /** 新しいタグを付けるブランチ。既定のブランチなら null */
    val target: String? = null,
    /** 付けた名前。タグと同じなら null */
    val name: String? = null,
    val body: String = "",
    val label: ReleaseLabel = ReleaseLabel.Latest,
) {
    /** 名前を付けなければ、GitHub はタグを題名にする */
    val title: String get() = name ?: tag
}

/** Release に付ける印。GitHub は、試しの版を最新版にしない */
enum class ReleaseLabel {
    None,

    /** GitHub が最新版として示す */
    Latest,
    Prerelease,
}

/** タグの候補 */
data class TagChoice(
    val name: String,
    /** まだ無いタグ。Release を公開するときに、GitHub が作る */
    val isNew: Boolean = false,
) : Choice {
    override val key get() = name

    override fun matches(word: String) = name.contains(word, ignoreCase = true)
}

/** 端末に残す、GitHub に送っていない内容 */
@Serializable
data class ReleaseDraft(
    val repository: RepositoryRef,
    /** GitHub にある Release の番号。まだ無ければ null */
    val id: Long?,
    /** 書き始めたときに GitHub にあった内容 */
    val original: ReleaseText,
    val text: ReleaseText,
)

@Serializable
data class ReleaseDrafts(
    private val drafts: List<ReleaseDraft> = emptyList(),
) {
    /** 書きかけの内容。書き始めた後に GitHub の内容が変わっていたら、それを古い内容に戻さないように null にする */
    fun of(
        repository: RepositoryRef,
        id: Long?,
        original: ReleaseText,
    ): ReleaseText? = drafts.find { it.repository == repository && it.id == id && it.original == original }?.text

    /** 書きかけを残す。[ReleaseDraft.original] から変えていなければ、残さない */
    fun keep(draft: ReleaseDraft): ReleaseDrafts {
        val others = drafts.filterNot { it.repository == draft.repository && it.id == draft.id }
        return ReleaseDrafts(others + listOfNotNull(draft.takeIf { it.text != it.original }))
    }
}
