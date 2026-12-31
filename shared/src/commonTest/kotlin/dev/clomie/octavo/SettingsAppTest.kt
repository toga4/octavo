package dev.clomie.octavo

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.clomie.octavo.feature.history.historyNode
import dev.clomie.octavo.feature.history.historyResponse
import io.ktor.client.engine.mock.respond
import kotlin.test.Test

/** 設定で変えたことがほかの画面に届くかの、アプリ全体のテスト。JVM と、Robolectric の Android の両方で動かす */
@OptIn(ExperimentalTestApi::class)
abstract class SettingsAppTest {
    /** 入力した書式で、コミットの日付と時刻を書く */
    @Test
    fun writesInChosenFormats() =
        runComposeUiTest {
            val history = historyResponse(historyNode("abc1234", time = "2020-01-02T05:30:00Z"))
            val container = AppContainer(FakePlatform(token = "token-1") { respond(history) })
            showApp(container)
            waitForOne(hasContentDescription("Settings"))
            onNodeWithContentDescription("Settings").performClick()
            write("Date format", "yyyy.MM.dd")
            write("Time format", "HH時mm分")

            container.openLink("https://github.com/toga4/octavo/commits/main")

            waitForOne(hasText("Thu, 2020.01.02"))
            // 時は、テストを動かす端末の時刻帯で変わる
            waitForOne(hasText("30分", substring = true))
        }

    private fun ComposeUiTest.write(
        name: String,
        pattern: String,
    ) {
        onNodeWithText(name).performScrollTo().performClick()
        onNodeWithText("Custom").performScrollTo().performClick()
        onNodeWithContentDescription("Custom format").performScrollTo().performTextReplacement(pattern)
        onNodeWithContentDescription("Close").performClick()
        waitForNone(hasText("Custom"))
    }
}
