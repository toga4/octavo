package dev.clomie.octavo.core.diff

import kotlinx.serialization.Serializable

/** PR の差分のうち、見せる場所 */
@Serializable
data class DiffPlace(
    val position: DiffPosition? = null,
    /** 見る 1 つのコミット。null なら、すべての変更を見る */
    val commit: String? = null,
    /** 見るコミットを選ぶ一覧を開く */
    val showsCommits: Boolean = false,
    /** リンクが指す場所 */
    val anchor: DiffAnchor? = null,
)
