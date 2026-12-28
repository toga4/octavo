package dev.clomie.octavo

import androidx.navigation3.runtime.NavKey
import androidx.savedstate.serialization.decodeFromSavedState
import androidx.savedstate.serialization.encodeToSavedState
import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.core.github.ItemArtifactRef
import dev.clomie.octavo.core.github.PullRequestRef
import kotlinx.serialization.PolymorphicSerializer
import kotlin.test.Test
import kotlin.test.assertEquals

/** 端末と同じ方式で、画面の場所を保存する。JSON で読み書きできる型でも、この方式で保存できるとは限らない */
class SavedRouteTest {
    @Test
    fun restoresKindOfItem() {
        val serializer = PolymorphicSerializer(NavKey::class)
        for (item in listOf(IssueRef("toga4", "octavo", 7), PullRequestRef("toga4", "octavo", 42))) {
            val route = Route.ItemArtifact(ItemArtifactRef(item, 1))

            val saved = encodeToSavedState(serializer, route, RouteConfiguration)

            assertEquals<NavKey>(route, decodeFromSavedState(serializer, saved, RouteConfiguration))
        }
    }
}
