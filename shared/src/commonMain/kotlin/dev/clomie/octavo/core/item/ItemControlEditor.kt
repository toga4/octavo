package dev.clomie.octavo.core.item

import dev.clomie.octavo.core.task.InstantChanges

/** 画面が見せている PR か Issue の [ItemControls] を変える */
class ItemControlEditor<T : Any>(
    private val api: ItemControlApi,
    private val changes: InstantChanges<T>,
    /** PR か Issue の [ItemControls] を変えたものを返す */
    private val edit: (T, (ItemControls) -> ItemControls) -> T,
    /** 送り終えたとき */
    private val onSent: () -> Unit = {},
) {
    /** [itemId] は、PR か Issue の ID である */
    fun perform(
        itemId: String,
        action: ItemControlAction,
    ) = when (action) {
        is ItemControlAction.SetSubscribed -> {
            change({ it.copy(isSubscribed = action.isOn) }) { api.setSubscribed(itemId, action.isOn) }
        }

        is ItemControlAction.Lock -> {
            change({ it.copy(isLocked = true, lockReason = action.reason) }) { api.lock(itemId, action.reason) }
        }

        ItemControlAction.Unlock -> {
            change({ it.copy(isLocked = false, lockReason = null) }) { api.unlock(itemId) }
        }

        is ItemControlAction.SetPinned -> {
            change({ it.copy(isPinned = action.isOn) }) { api.setPinned(itemId, action.isOn) }
        }
    }

    private fun change(
        change: (ItemControls) -> ItemControls,
        send: suspend () -> Unit,
    ) = changes.perform({ edit(it, change) }) {
        send()
        onSent()
    }
}
