package dev.clomie.octavo

import androidx.compose.foundation.ComposeFoundationFlags
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.rightClick
import org.junit.rules.ExternalResource

/** 文字を選んだときの、項目を足せるメニューを使う。Android では初めから有効で、JVM では無効になっている */
@OptIn(ExperimentalFoundationApi::class)
class NewContextMenu : ExternalResource() {
    override fun before() {
        ComposeFoundationFlags.isNewContextMenuEnabled = true
    }

    override fun after() {
        ComposeFoundationFlags.isNewContextMenuEnabled = false
    }
}

/** [code] の、左から [x] の所にある名前を選び、メニューからリポジトリの中を探す */
@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.searchWordAt(
    code: SemanticsNodeInteraction,
    x: Float,
) {
    openMenuAt(code, x)
    waitForOne(hasText("Search in repository"))
    onNodeWithText("Search in repository").performClick()
}

/** [code] の、左から [x] の所にある名前を選び、メニューを開く */
@OptIn(ExperimentalTestApi::class)
fun openMenuAt(
    code: SemanticsNodeInteraction,
    x: Float,
) {
    // 指で選ぶと、範囲を変えるつまみが出て、右クリックを受け取ってしまう
    code.performMouseInput {
        doubleClick(Offset(x, centerY))
        rightClick(Offset(x, centerY))
    }
}
