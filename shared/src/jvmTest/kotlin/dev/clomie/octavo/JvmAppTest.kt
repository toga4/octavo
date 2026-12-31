package dev.clomie.octavo

import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.DarkOctavoColors
import dev.clomie.octavo.core.design.LightOctavoColors
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import kotlin.test.Test

class JvmAppTest : AppTest() {
    /** 設定で選んだ配色で、すぐに描き直す */
    @OptIn(ExperimentalTestApi::class)
    @Test
    fun drawsSelectedTheme() =
        runComposeUiTest {
            setContent { App(AppContainer(FakePlatform(token = "token-1") { respond("{}") })) }
            waitForOne(hasContentDescription("Settings"))
            onNodeWithContentDescription("Settings").performClick()

            for ((name, colors) in listOf("Dark" to DarkOctavoColors, "Light" to LightOctavoColors)) {
                onNodeWithText(name).performClick()
                waitForCondition { onRoot().captureToImage().toPixelMap()[0, 0] == colors.background }
            }
        }

    /** 設定で入力した書式で、ほかの画面の日付を書く */
    @OptIn(ExperimentalTestApi::class)
    @Test
    fun writesDatesInChosenPattern() =
        runComposeUiTest {
            setContent { App(AppContainer(FakePlatform(token = "token-1") { respond(PULLS) })) }
            waitForOne(hasContentDescription("Settings"))
            onNodeWithContentDescription("Settings").performClick()
            onNodeWithText("Date format").performClick()
            onNodeWithText("Custom").performClick()
            onNodeWithContentDescription("Custom date format").performTextReplacement("yyyy.MM.dd")
            onNodeWithContentDescription("Close").performClick()
            onNodeWithContentDescription("Back").performClick()

            showPulls()

            waitForOne(hasText("2026.01.02"))
        }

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
            showPulls()
            waitForOne(hasText("差分を読みやすくする"))
            mainClock.autoAdvance = false

            onNodeWithText("差分を読みやすくする").performClick()
            saveFrames("transition-push", 50, 100, 200)
            mainClock.advanceTimeBy(1000)
            onNodeWithContentDescription("Back").performClick()
            saveFrames("transition-pop", 50, 100, 200)
        }
}
