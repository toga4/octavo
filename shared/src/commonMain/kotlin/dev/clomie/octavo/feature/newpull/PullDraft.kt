package dev.clomie.octavo.feature.newpull

import dev.clomie.octavo.core.github.RepositoryRef
import kotlinx.serialization.Serializable

/** 端末に残す、書きかけの PR */
@Serializable
data class PullDraft(
    val repository: RepositoryRef,
    /** 取り込んでもらうブランチ。選ぶまでは null */
    val head: String? = null,
    /** 選び直した、取り込む先のブランチ。既定のブランチのままなら null */
    val base: String? = null,
    /** 書いた題名。コミットから作った題名のままなら null */
    val title: String? = null,
    /** 書いた本文。コミットの文と雛形のままなら null */
    val body: String? = null,
) {
    val isWritten: Boolean get() = title != null || body != null
}

/** 別のブランチに書いた文が混ざらないように、ブランチごとに残す */
@Serializable
data class PullDrafts(
    private val drafts: List<PullDraft> = emptyList(),
    /** 最後に選んだ、Draft で作るか。次に作るときも、同じにする */
    val createsDraft: Boolean = false,
) {
    fun of(
        repository: RepositoryRef,
        head: String?,
    ): PullDraft? = drafts.find { it.repository == repository && it.head == head }

    /** [before] を [after] に変える。文を書いていなければ残さない */
    fun replace(
        before: PullDraft,
        after: PullDraft,
    ): PullDrafts {
        val others = drafts.filterNot { it.isSameAs(before) || it.isSameAs(after) }
        return copy(drafts = others + listOfNotNull(after.takeIf { it.isWritten }))
    }

    private fun PullDraft.isSameAs(other: PullDraft) = repository == other.repository && head == other.head
}
