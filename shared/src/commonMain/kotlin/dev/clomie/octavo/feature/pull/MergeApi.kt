package dev.clomie.octavo.feature.pull

import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.get
import dev.clomie.octavo.core.github.put
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put
import kotlin.time.Duration.Companion.seconds

/**
 * 見ている人が、[holds] をすべて bypass できるか。1 つでもできないか、できるか分からなければ false を返す。
 *
 * [canMergeAsAdmin] は、GraphQL の `viewerCanMergeAsAdmin` である。
 * bypass できないルールが 1 つでもあれば、そのルールを満たしていても false になるため、false のときはルールセットごとに確かめる。
 */
internal suspend fun GitHubClient.canBypass(
    ref: PullRequestRef,
    holds: List<Hold>,
    canMergeAsAdmin: Boolean,
): Boolean {
    val guards = holds.map { it.guards ?: return false }
    if (guards.isEmpty()) return false
    if (canMergeAsAdmin) return true
    if (guards.any { it.isEmpty() }) return false
    return coroutineScope {
        guards
            .flatten()
            .map { it.source }
            .distinct()
            .map { async { canBypass(ref, it) } }
            .awaitAll()
            .all { it }
    }
}

private suspend fun GitHubClient.canBypass(
    ref: PullRequestRef,
    source: BranchGuard.Source,
): Boolean =
    when (source) {
        is BranchGuard.Source.Protection -> {
            source.canBypass
        }

        is BranchGuard.Source.Ruleset -> {
            source.id != null && readBypass(ref, source.id) in BypassModes
        }
    }

/** 見ている人が、[id] のルールセットを bypass できる条件。読めなくても概要は使えるため、失敗にせずに null を返す */
private suspend fun GitHubClient.readBypass(
    ref: PullRequestRef,
    id: Int,
): String? =
    try {
        get<Ruleset>("repos", ref.owner, ref.repo, "rulesets", "$id").bypass
    } catch (e: GitHubException.SignedOut) {
        throw e
    } catch (_: GitHubException) {
        null
    }

/**
 * PR をマージする。merge queue を使うブランチでは、queue に入れる。
 *
 * GitHub は依頼を受け付けた後にマージするため、結果が出るまで問い合わせる。
 * [commit] には、画面に見せていた先端のコミットを渡す。その後に push があれば、GitHub がマージをやめる。
 * [method] は、merge queue が決めるときは null にする。
 * [bypassesRules] が false なら、見ている人が bypass できるルールでも、GitHub がマージを止める。
 */
internal suspend fun GitHubClient.merge(
    ref: PullRequestRef,
    commit: String,
    method: MergeMethod?,
    bypassesRules: Boolean,
) {
    // 前の依頼が残っていると、GitHub は新しい依頼を受け付けず、前の依頼の番号を返す。その結果を待つ
    var result =
        put<MergeResult>(
            "repos",
            ref.owner,
            ref.repo,
            "pulls",
            "${ref.number}",
            "merge-async",
            alsoReads = setOf(ALREADY_REQUESTED),
        ) {
            put("sha", commit)
            if (method != null) put("merge_method", method.name.lowercase())
            put("bypass_rules", bypassesRules)
        }
    val request = result.details.uuid
    repeat(MAX_POLLS) {
        if (request == null || !result.isPending) return@repeat
        delay(POLL_INTERVAL)
        result = get<MergeResult>("repos", ref.owner, ref.repo, "pulls", "${ref.number}", "merge-async", request)
    }
    if (result.isPending) throw GitHubException.Unfinished()
    if (!result.isDone) throw GitHubException.Refused(result.details.message.trim())
}

@Serializable
private class Ruleset(
    @SerialName("current_user_can_bypass") val bypass: String? = null,
)

@Serializable
private class MergeResult(
    private val status: String,
    val details: Details,
) {
    val isPending: Boolean get() = status == "pending"

    /** マージしたか、merge queue に入れた */
    val isDone: Boolean get() = status == "merged" || status == "enqueued"

    @Serializable
    class Details(
        val message: String,
        val uuid: String? = null,
    )
}

/** `exempt` の人には、ルールがはじめから掛からない */
private val BypassModes = setOf("always", "pull_requests_only", "exempt")
private const val ALREADY_REQUESTED = 409
private const val MAX_POLLS = 60
private val POLL_INTERVAL = 1.seconds
