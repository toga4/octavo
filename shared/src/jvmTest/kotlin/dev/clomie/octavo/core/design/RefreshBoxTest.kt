package dev.clomie.octavo.core.design

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class RefreshBoxTest {
    /** 中身が無いと縮む枠では、読み込みの印が画面の左端に寄る */
    @Test
    fun fillsWidthWithoutContent() =
        runComposeUiTest {
            setContent {
                OctavoTheme {
                    Column(Modifier.size(300.dp)) {
                        RefreshBox(isRefreshing = true, onRefresh = {}, Modifier.weight(1f).testTag("box")) {}
                    }
                }
            }

            onNodeWithTag("box").assertWidthIsEqualTo(300.dp)
        }
}
