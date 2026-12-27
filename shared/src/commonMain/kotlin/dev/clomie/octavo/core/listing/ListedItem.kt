package dev.clomie.octavo.core.listing

import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.ItemRef

/** 一覧に並べる PR・Issue・Discussion */
interface ListedItem {
    val id: String
    val ref: ItemRef

    /** リポジトリを持つ organization か利用者 */
    val owner: Actor
}
