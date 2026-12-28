package dev.clomie.octavo.core.listing

import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.ItemRef
import dev.clomie.octavo.core.github.Titled

/** 一覧に並べる PR・Issue・Discussion */
interface ListedItem : Titled {
    val id: String
    val ref: ItemRef
    override val url get() = ref.url

    /** リポジトリを持つ organization か利用者 */
    val owner: Actor
    val place get() = OwnedRepository(ref.repository, owner)
}
