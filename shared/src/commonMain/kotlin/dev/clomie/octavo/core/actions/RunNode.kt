package dev.clomie.octavo.core.actions

import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.CodePlace
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.github.UserNode
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.time.Instant

/** REST API の、ワークフローの 1 回の実行 */
@Serializable
class RunNode(
    val id: Long,
    /** ワークフローの名前。付けていなければ、ファイルのパス */
    val name: String? = null,
    @SerialName("run_number") val number: Int,
    @SerialName("run_attempt") val attempt: Int = 1,
    @SerialName("display_title") val title: String,
    private val status: String? = null,
    private val conclusion: String? = null,
    val event: String,
    /** 実行したブランチのあるリポジトリ。fork からの PR では、fork である。消していれば null */
    @SerialName("head_repository") private val headRepository: RepositoryNode? = null,
    /** `.github/workflows/ci.yaml` のような、ワークフローのファイルの場所。Dependabot などの実行では、ファイルではない */
    private val path: String? = null,
    @SerialName("head_branch") val branch: String? = null,
    @SerialName("head_sha") val sha: String,
    @SerialName("run_started_at") val startedAt: Instant,
    @SerialName("updated_at") val updatedAt: Instant,
    /** この回を始めた人 */
    @SerialName("triggering_actor") private val actor: UserNode? = null,
) {
    val state: RunState get() = RunState.of(status, conclusion)

    /** 人の承認を待っていて、ジョブをまだ作っていない */
    val isHeld: Boolean get() = conclusion == "action_required"

    /** 実行したブランチのあるリポジトリの、`owner/name` の形の名前 */
    val headRepositoryName: String? get() = headRepository?.fullName

    /** [repository] にある、実行したワークフローのファイル。ファイルから始めたものでなければ null */
    fun file(repository: RepositoryRef): CodePlace? =
        path?.takeIf { it.startsWith(".github/workflows/") && '@' !in it }?.let {
            // このイベントだけは、PR のコミットではなく、既定のブランチのファイルを使う
            CodePlace(repository, sha.takeUnless { event == "pull_request_target" }, it)
        }

    fun toActor(): Actor = actor?.toActor() ?: Actor.Ghost

    @Serializable
    class RepositoryNode(
        @SerialName("full_name") val fullName: String,
    )
}
