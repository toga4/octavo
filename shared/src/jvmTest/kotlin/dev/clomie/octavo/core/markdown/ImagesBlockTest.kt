package dev.clomie.octavo.core.markdown

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.installImages
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class ImagesBlockTest {
    private var url by mutableStateOf("$ATTACHMENT?jwt=old")
    private var reloads = 0

    /** 期限の切れた画像は、本文を 1 回だけ読み直して、新しい URL で読む */
    @Test
    fun reloadsExpiredImageOnce() =
        runComposeUiTest {
            installImages { "jwt=new" in it }
            show(
                onReload = {
                    reloads++
                    url = "$ATTACHMENT?jwt=new"
                },
            )

            waitForIdle()
            assertEquals(1, reloads)
            onNodeWithContentDescription("画面").assertExists()
            onNodeWithContentDescription("読めない画像", useUnmergedTree = true).assertDoesNotExist()
        }

    @Test
    fun givesUpAfterSecondFailure() =
        runComposeUiTest {
            installImages { false }
            show(onReload = { url = "$ATTACHMENT?jwt=${++reloads}" })

            waitForIdle()
            assertEquals(1, reloads)
            onNodeWithContentDescription("読めない画像", useUnmergedTree = true).assertExists()
        }

    @Test
    fun opensViewer() =
        runComposeUiTest {
            installImages { true }
            show(onReload = {})

            onNodeWithContentDescription("画面").performClick()
            onNodeWithContentDescription("閉じる").performClick()
            onNodeWithContentDescription("閉じる").assertDoesNotExist()
        }

    private fun ComposeUiTest.show(onReload: () -> Unit) =
        setContent {
            OctavoTheme {
                MarkdownView(
                    readMarkdown("""<img alt="画面" src="$url">"""),
                    MarkdownActions(onCopy = {}, onReload = onReload),
                )
            }
        }

    private companion object {
        const val ATTACHMENT = "https://private-user-images.githubusercontent.com/1/2.png"
    }
}
