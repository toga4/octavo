package dev.clomie.octavo.core.actions

import dev.clomie.octavo.core.github.Actor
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

    /** 実行したワークフローのファイルを指す、`コミット:パス` の形の Git の式。ファイルから始めたものでなければ null */
    val definition: String?
        get() =
            path?.takeIf { it.startsWith(".github/workflows/") && '@' !in it }?.let {
                // このイベントだけは、PR のコミットではなく、既定のブランチのファイルを使う
                "${if (event == "pull_request_target") "HEAD" else sha}:$it"
            }

    fun toActor(): Actor = actor?.toActor() ?: Actor.Ghost
}

/** REST API の利用者と bot */
@Serializable
class UserNode(
    private val login: String,
    @SerialName("avatar_url") private val avatarUrl: String? = null,
    private val type: String? = null,
) {
    fun toActor() = Actor(login, avatarUrl?.let(::smallAvatar), isPerson = type != "Bot")
}

/** GraphQL の `avatarUrl(size: 64)` と同じ大きさにする。REST API は、元の大きさの画像の URL を返す */
private fun smallAvatar(url: String) = url + (if ('?' in url) "&" else "?") + "s=64"
