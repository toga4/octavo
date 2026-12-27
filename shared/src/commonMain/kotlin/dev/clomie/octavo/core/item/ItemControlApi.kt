package dev.clomie.octavo.core.item

import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.mutate
import kotlinx.serialization.json.put

/** Issue か PR の [ItemControls] を変える。どの操作も、ID で相手を指す */
class ItemControlApi(
    private val gitHub: GitHubClient,
) {
    /** 購読をやめても、名前を挙げられたときの通知は届く */
    suspend fun setSubscribed(
        itemId: String,
        isOn: Boolean,
    ) = gitHub.mutate("updateSubscription") {
        put("subscribableId", itemId)
        put("state", if (isOn) SUBSCRIBED else "UNSUBSCRIBED")
    }

    suspend fun lock(
        itemId: String,
        reason: LockReason?,
    ) = gitHub.mutate("lockLockable") {
        put("lockableId", itemId)
        if (reason != null) put("lockReason", reason.code)
    }

    suspend fun unlock(itemId: String) = gitHub.mutate("unlockLockable") { put("lockableId", itemId) }

    /** GitHub は、1 つのリポジトリで 3 件を超える固定を断る */
    suspend fun setPinned(
        issueId: String,
        isOn: Boolean,
    ) = gitHub.mutate(if (isOn) "pinIssue" else "unpinIssue") { put("issueId", issueId) }

    companion object {
        /** `viewerSubscription` が、購読していることを表す値 */
        const val SUBSCRIBED = "SUBSCRIBED"
    }
}
