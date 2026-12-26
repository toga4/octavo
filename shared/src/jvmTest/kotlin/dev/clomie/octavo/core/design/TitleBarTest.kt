package dev.clomie.octavo.core.design

import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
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
    /** 持ち主とリポジトリは、名前の別々の部分から開く。長い名前のリポジトリでも、番号は省かない */
    @Test
    fun opensOwnerAndRepositoryByName() =
        runComposeUiTest {
            val opened = mutableListOf<String>()
            val uriHandler =
                object : UriHandler {
                    override fun openUri(uri: String) {
                        opened += uri
                    }
                }
            val name = "a-very-long-repository-name-that-does-not-fit-in-the-bar"
            setContent {
                CompositionLocalProvider(LocalUriHandler provides uriHandler) {
                    OctavoTheme {
                        TitleBar(
                            IssueRef("toga4", name, 42),
                            title = null,
                            onBack = {},
                            onEdit = {},
                            onOpenRepository = { opened += name },
                            onShare = {},
                            Modifier.width(360.dp),
                        )
                    }
                }
            }

            onNodeWithText("toga4").performClick()
            onNodeWithText("/$name").performClick()

            assertEquals(listOf("https://github.com/toga4", name), opened)
            onNodeWithText(" #42").assertIsDisplayed()
        }
}
