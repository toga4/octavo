package dev.clomie.octavo.core.item

/** Issue か PR の、通知を受け取るか・書き込みを止めているか・固定しているか */
data class ItemControls(
    val isSubscribed: Boolean = false,
    val canSubscribe: Boolean = false,
    /** 書き込み権限の無い利用者が、コメントできないようにしている */
    val isLocked: Boolean = false,
    /** 理由を選ばずにロックしたか、ロックしていなければ null */
    val lockReason: LockReason? = null,
    val canLock: Boolean = false,
    /** リポジトリの Issue の一覧の上に、固定している */
    val isPinned: Boolean = false,
    /** PR は固定できない */
    val canPin: Boolean = false,
) {
    companion object {
        const val FIELDS = "viewerCanSubscribe viewerSubscription locked activeLockReason"
    }
}

/** ロックした理由。会話の出来事として、だれにでも見える */
enum class LockReason(
    /** 「locked as」に続ける言葉 */
    val label: String,
    internal val code: String,
) {
    OffTopic("off-topic", "OFF_TOPIC"),
    TooHeated("too heated", "TOO_HEATED"),
    Resolved("resolved", "RESOLVED"),
    Spam("spam", "SPAM"),
    ;

    companion object {
        fun of(code: String?): LockReason? = entries.find { it.code == code }
    }
}

/** [ItemControls] を変える操作 */
sealed interface ItemControlAction {
    data class SetSubscribed(
        val isOn: Boolean,
    ) : ItemControlAction

    /** [reason] が null なら、理由を付けない */
    data class Lock(
        val reason: LockReason?,
    ) : ItemControlAction

    data object Unlock : ItemControlAction

    data class SetPinned(
        val isOn: Boolean,
    ) : ItemControlAction
}
