package dev.clomie.octavo.core.design

import android.view.View
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.visible
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.v2.runComposeUiTest
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class HiddenContentTest {
    /** 場所だけを取る部品は、Compose のテストからは見つかる。端末の読み上げには渡らないことを、Android に聞いて確かめる */
    @Test
    fun hidesInvisibleContentFromAccessibility() =
        runComposeUiTest {
            var view: View? = null
            setContent {
                view = LocalView.current
                OctavoTheme {
                    Column {
                        Text("Shown")
                        Text("Hidden", Modifier.visible(false))
                    }
                }
            }
            waitForIdle()

            // 読み上げが動いていないとき、Compose は、読み上げに渡さない部品に null ではなく空の情報を返す
            val provider = assertNotNull(view?.accessibilityNodeProvider)
            assertEquals("Shown", provider.createAccessibilityNodeInfo(idOf("Shown"))?.text?.toString())
            assertNull(provider.createAccessibilityNodeInfo(idOf("Hidden"))?.text)
        }

    private fun ComposeUiTest.idOf(text: String) = onNodeWithText(text).fetchSemanticsNode().id
}
