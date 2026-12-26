package dev.clomie.octavo.core.design

import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.github.IssueRef
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class TitleBarTest {
    /** 長い名前のリポジトリでも、番号は省かない */
    @Test
    fun opensRepositoryByItsName() =
        runComposeUiTest {
            var opened = 0
            val name = "a-very-long-repository-name-that-does-not-fit-in-the-bar"
            setContent {
                OctavoTheme {
                    TitleBar(
                        IssueRef("toga4", name, 42),
                        onBack = {},
                        onEdit = {},
                        onOpenRepository = { opened++ },
                        onOpenInBrowser = {},
                        Modifier.width(360.dp),
                    )
                }
            }

            onNodeWithText("toga4/$name").performClick()

            assertEquals(1, opened)
            onNodeWithText(" #42").assertIsDisplayed()
        }
}
