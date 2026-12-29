package dev.clomie.octavo

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.rightClick
import androidx.compose.ui.test.v2.runComposeUiTest
import org.junit.Rule
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class JvmReviewAppTest : ReviewAppTest() {
    @get:Rule
    val contextMenu = NewContextMenu()

    /** 差分で選んだ名前から、そのファイルを開き、定義と参照元を見せる。戻ると、差分に戻る */
    @Test
    fun findsReferencesFromDiff() =
        runComposeUiTest {
            val container = AppContainer(platform)
            showApp(container)
            container.openLink("https://github.com/toga4/octavo/pull/42/files")
            waitForOne(hasContentDescription("Viewed"))

            // マウスのクリックで選ぶと、コメントを書く行も選んでしまう
            val line = onNodeWithText("    val hanging = 2")
            line.performTouchInput { longClick(Offset(ON_HANGING, centerY)) }
            line.performMouseInput { rightClick(Offset(ON_HANGING, top + 2)) }
            waitForOne(hasText("Find references"))
            onNodeWithText("Find references").performClick()
            waitForOne(hasText("Definitions"))

            onNodeWithContentDescription("Back").performClick()
            waitForOne(hasContentDescription("Viewed"))
        }

    private companion object {
        const val ON_HANGING = 105f
    }
}
