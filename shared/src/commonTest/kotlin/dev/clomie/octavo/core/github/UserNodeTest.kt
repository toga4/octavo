package dev.clomie.octavo.core.github

import kotlin.test.Test
import kotlin.test.assertEquals

class UserNodeTest {
    /** organization のアイコンは角の丸い四角で見せ、ページも開ける。bot には、開けるページが無い */
    @Test
    fun tellsKindsApart() {
        val kinds = listOf("User", "Organization", "Bot").associateWith { UserNode("nagi", type = it).toActor() }

        assertEquals(listOf(true, false, false), kinds.values.map { it.isPerson })
        assertEquals(listOf(true, true, false), kinds.values.map { it.hasPage })
    }
}
