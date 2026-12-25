package dev.clomie.octavo

import androidx.navigation3.runtime.NavKey
import dev.clomie.octavo.core.diff.DiffPosition
import dev.clomie.octavo.core.github.PullRequestRef
import kotlinx.serialization.PolymorphicSerializer
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals

class RouteTest {
    /** 登録が漏れた画面は、開いたままアプリを離れたときに保存に失敗し、アプリが落ちる */
    @Test
    fun savesAndRestoresEveryRoute() {
        val ref = PullRequestRef("toga4", "octavo", 42)
        val routes =
            listOf(
                Route.Pulls,
                Route.Pull(ref),
                Route.Diff(ref),
                Route.Diff(ref, DiffPosition("a.kt", line = 3)),
                Route.Checks(ref),
                Route.Talk(ref),
                Route.Review(ref, "head"),
                Route.Settings,
            )
        val json = Json { serializersModule = RouteConfiguration.serializersModule }
        val serializer = PolymorphicSerializer(NavKey::class)

        for (route in routes) {
            assertEquals(route, json.decodeFromString(serializer, json.encodeToString(serializer, route)))
        }
    }
}
