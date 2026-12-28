package dev.clomie.octavo.feature.issue

import dev.clomie.octavo.core.artifact.ItemArtifact
import dev.clomie.octavo.core.attribute.Attributes
import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.core.github.Titled
import dev.clomie.octavo.core.issue.IssueStatus
import dev.clomie.octavo.core.item.ItemControls
import dev.clomie.octavo.core.post.Post
import dev.clomie.octavo.core.project.ItemProjects
import dev.clomie.octavo.core.relation.RelatedIssue
import dev.clomie.octavo.core.relation.RelatedPull

data class Issue(
    val id: String,
    val ref: IssueRef,
    val title: String,
    val body: Post,
    val status: IssueStatus,
    /** 変えられる先の状態。変えられないときは空 */
    val statusChoices: List<IssueStatus>,
    /** Duplicate にしたときの、元の Issue */
    val duplicateOf: RelatedIssue?,
    val attributes: Attributes,
    val fields: IssueFields = IssueFields(),
    val projects: ItemProjects = ItemProjects(),
    val artifacts: List<ItemArtifact> = emptyList(),
    val parent: RelatedIssue?,
    /** この Issue より先に閉じる Issue */
    val blockedBy: List<RelatedIssue> = emptyList(),
    /** この Issue が閉じるのを待っている Issue */
    val blocking: List<RelatedIssue> = emptyList(),
    /** マージすると、この Issue を閉じる PR */
    val pulls: List<RelatedPull>,
    val subIssues: List<RelatedIssue>,
    /** ほかの Issue との関係を変えられる */
    val canSetRelations: Boolean = false,
    val canSetPulls: Boolean = false,
    val controls: ItemControls = ItemControls(),
    /** 別のリポジトリへ移せる */
    val canTransfer: Boolean = false,
    val canDelete: Boolean = false,
    /** 読めない項目があったときの、GitHub の説明 */
    val error: String? = null,
) {
    /** つながる Issue と PR のすべて */
    internal val relatedItems: List<Titled>
        get() = listOfNotNull(duplicateOf, parent) + blockedBy + blocking + pulls + subIssues
}
