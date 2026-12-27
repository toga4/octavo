package dev.clomie.octavo.feature.discussions

import dev.clomie.octavo.core.github.RepositoryRef
import kotlinx.serialization.Serializable

/** 端末に残す、書きかけの Discussion */
@Serializable
data class DiscussionDraft(
    val repository: RepositoryRef,
    val title: String = "",
    val body: String = "",
    /** 選んでいるカテゴリの ID。作った後も、次に書くときに同じカテゴリから始めるために残す */
    val category: String? = null,
)

/** ほかのリポジトリに書いた文が混ざらないように、リポジトリごとに残す */
@Serializable
data class DiscussionDrafts(
    private val drafts: List<DiscussionDraft> = emptyList(),
) {
    fun of(repository: RepositoryRef): DiscussionDraft =
        drafts.find { it.repository == repository } ?: DiscussionDraft(repository)

    fun put(draft: DiscussionDraft) = DiscussionDrafts(drafts.filterNot { it.repository == draft.repository } + draft)
}
