package dev.clomie.octavo.feature.pull

import dev.clomie.octavo.core.github.WRITERS
import kotlinx.serialization.Serializable

/** PR の先端のブランチと、できる操作 */
data class HeadBranch(
    /** GitHub の GraphQL の ID。消したブランチでは null */
    val id: String?,
    /** ブランチのあるリポジトリの ID。リポジトリごと消えていれば null */
    val repositoryId: String? = null,
    /** base の新しい変更を取り込める。取り込むものが無ければ false */
    val canUpdate: Boolean = false,
    val canDelete: Boolean = false,
    /** 消したブランチを、同じ名前と同じコミットで作り直せる */
    val canRestore: Boolean = false,
)

/** base の新しい変更を、先端のブランチに取り込む方法 */
enum class UpdateMethod(
    val label: String,
) {
    Merge("Update with a merge commit"),
    Rebase("Update by rebasing"),
}

/** PR の base と先端のブランチを変える操作 */
sealed interface BranchAction : PullAction {
    /** 名前が [word] に合う、base の候補を探す */
    data class FindBases(
        val word: String,
    ) : BranchAction

    data class SetBase(
        val name: String,
    ) : BranchAction

    data class Update(
        val method: UpdateMethod,
    ) : BranchAction

    data object Delete : BranchAction

    data object Restore : BranchAction
}

/** [HeadBranch] を読むための、PR の項目 */
@Serializable
internal class HeadRefNode(
    val id: String,
)

@Serializable
internal class HeadRepositoryNode(
    val id: String,
    private val viewerPermission: String? = null,
) {
    val canWrite: Boolean get() = viewerPermission in WRITERS
}
