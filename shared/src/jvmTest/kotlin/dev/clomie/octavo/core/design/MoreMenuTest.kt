package dev.clomie.octavo.core.design

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class MoreMenuTest {
    private val performed = mutableListOf<String>()

    /** 元に戻せない操作は、何が起きるかを見せ、もう一度押すまで実行しない */
    @Test
    fun confirmsBeforePerforming() =
        runComposeUiTest {
            show()

            choose("Delete")
            onNodeWithText("It will be gone.").assertExists()
            assertEquals(emptyList(), performed)
            onNodeWithText("Delete for good").performClick()

            assertEquals(listOf("delete"), performed)
            onNodeWithText("It will be gone.").assertDoesNotExist()
        }

    @Test
    fun performsAtOnce() =
        runComposeUiTest {
            show()

            choose("Share")

            assertEquals(listOf("share"), performed)
            onNodeWithText("It will be gone.").assertDoesNotExist()
        }

    private fun ComposeUiTest.show() =
        setContent {
            OctavoTheme {
                MoreMenu(
                    listOf(
                        MoreItem("Share", Glyph.Share) { performed += "share" },
                        MoreItem("Delete", Glyph.Trash, isDangerous = true) { isOpen, onClose ->
                            ConfirmMenu(
                                isOpen,
                                "It will be gone.",
                                "Delete for good",
                                Glyph.Trash,
                                onClose,
                                onConfirm = { performed += "delete" },
                                isDangerous = true,
                            )
                        },
                    ),
                )
            }
        }

    private fun ComposeUiTest.choose(label: String) {
        onNodeWithContentDescription("More").performClick()
        onNodeWithText(label).performClick()
    }
}
