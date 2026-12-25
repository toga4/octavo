package dev.clomie.octavo.feature.review

import dev.clomie.octavo.core.github.PullRequestRef
import kotlinx.serialization.Serializable

/** 書きかけのレビュー。差分の行へのコメントは、ほかの画面からも使うため、別に保存する */
@Serializable
data class ReviewDraft(
    val pull: PullRequestRef,
    val verdict: Verdict = Verdict.Comment,
    /** PR 全体へのコメント */
    val text: String = "",
) {
    internal val isUntouched: Boolean get() = this == ReviewDraft(pull)
}

/** 端末にある、書きかけのすべてのレビュー */
@Serializable
data class ReviewDrafts(
    val items: List<ReviewDraft> = emptyList(),
) {
    fun of(pull: PullRequestRef): ReviewDraft = items.find { it.pull.isSameAs(pull) } ?: ReviewDraft(pull)

    /** 同じ PR の前の内容を [draft] に置き換える。何も書いていない [draft] は残さない */
    fun put(draft: ReviewDraft): ReviewDrafts {
        val others = items.filterNot { it.pull.isSameAs(draft.pull) }
        return ReviewDrafts(if (draft.isUntouched) others else others + draft)
    }
}
