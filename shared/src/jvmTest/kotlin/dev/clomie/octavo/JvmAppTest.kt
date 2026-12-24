package dev.clomie.octavo

import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.waitUntilExactlyOneExists
import androidx.compose.ui.unit.dp
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import kotlin.test.Test

class JvmAppTest : AppTest() {
    /** 画面を重ねる・戻る遷移の途中を、`build/screens/transition-*.png` に描く。合否は判定しない */
    @OptIn(ExperimentalTestApi::class)
    @Test
    fun rendersTransitionFrames() =
        runComposeUiTest {
            val platform =
                FakePlatform(token = "token-1") { request ->
                    val body = request.body.toByteArray().decodeToString()
                    respond(if ("pullRequest(number" in body) PULL else PULLS)
                }
            // スマートフォンの画面の大きさで描く
            setContent { App(AppContainer(platform), Modifier.size(412.dp, 915.dp)) }
            waitUntilExactlyOneExists(hasText("差分を読みやすくする"))
            mainClock.autoAdvance = false

            onNodeWithText("差分を読みやすくする").performClick()
            saveFrames("transition-push", 50, 100, 200)
            mainClock.advanceTimeBy(1000)
            onNodeWithContentDescription("戻る").performClick()
            saveFrames("transition-pop", 50, 100, 200)
        }
}
