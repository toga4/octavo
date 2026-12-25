package dev.clomie.octavo.feature.issues

import dev.clomie.octavo.core.github.RepositoryRef
import kotlinx.serialization.Serializable

/** Issue の雛形。リポジトリの `.github/ISSUE_TEMPLATE` にある */
data class IssueTemplate(
    /** GitHub に見せる名前。[Blank] では空 */
    val name: String,
    val title: String = "",
    val body: String = "",
) {
    companion object {
        /** 雛形を使わずに書く */
        val Blank = IssueTemplate(name = "")
    }
}

/** 端末に残す、書きかけの Issue */
@Serializable
data class IssueDraft(
    /** 作った後も、次に作るときに同じリポジトリから始めるために残す */
    val repository: RepositoryRef? = null,
    val title: String = "",
    /** 選んでいる雛形の名前 */
    val template: String = "",
    /**
     * 雛形から書き換えた本文。雛形の名前から引く。
     *
     * 雛形を選び直しても、前の雛形で書いた文が消えないように、雛形ごとに残す。
     */
    val bodies: Map<String, String> = emptyMap(),
) {
    /** 選んでいる雛形で書いた本文。雛形のままなら null */
    internal val written: String? get() = bodies[template]
}
