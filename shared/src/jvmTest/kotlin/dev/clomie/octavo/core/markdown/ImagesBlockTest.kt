package dev.clomie.octavo.core.markdown

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.waitUntilExactlyOneExists
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.installImageServer
import dev.clomie.octavo.installImages
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.headersOf
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO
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

    /** 一覧の項目が画面の外へ出て戻っても、読み直しを繰り返さず、大きさも変わらない */
    @Test
    fun remembersOutsideOfList() =
        runComposeUiTest {
            installImages(width = 90, height = 20) { "missing" !in it }
            show(onReload = { reloads++ })
            onNodeWithContentDescription("画面").assertWidthIsEqualTo(90.dp)
            url = "$ATTACHMENT-missing?jwt=old"
            waitForIdle()

            isShown = false
            waitForIdle()
            isShown = true
            waitForIdle()

            assertEquals(1, reloads)
            assertEquals(Size(90f, 20f), actions?.images?.sizeOf("$ATTACHMENT?jwt=new"))
        }

    @Test
    fun retriesWhenUserReloads() =
        runComposeUiTest {
            var isOnline = false
            installImages { isOnline }
            show(onReload = {})
            onNodeWithContentDescription("読めない画像", useUnmergedTree = true).assertExists()

            isOnline = true
            actions?.retry()

            onNodeWithContentDescription("画面").assertExists()
        }

    /** 大きさの指定が無ければ、SVG も PNG も、画像の元の大きさで見せる。広い画面でも、小さいバッジを広げない */
    @Test
    fun keepsSizeOfSmallImage() =
        runComposeUiTest {
            val svg = """<svg xmlns="http://www.w3.org/2000/svg" width="90" height="20"><path d="M0 0h9v9z"/></svg>"""
            val png = ByteArrayOutputStream()
            val _ = ImageIO.write(BufferedImage(90, 20, BufferedImage.TYPE_INT_RGB), "png", png)

            val images = mapOf("image/svg+xml" to svg.encodeToByteArray(), "image/png" to png.toByteArray())
            for ((type, body) in images) {
                installImageServer { respond(body, headers = headersOf(HttpHeaders.ContentType, type)) }
                url = "https://example.com/$type"
                if (actions == null) show(onReload = {})

                waitUntilExactlyOneExists(hasContentDescription("画面") and hasWidth(90.dp))
            }
        }

    private fun ComposeUiTest.hasWidth(width: Dp) =
        SemanticsMatcher("幅が $width") { with(density) { it.size.width.toDp() } == width }

    private var actions: MarkdownActions? = null
    private var isShown by mutableStateOf(true)

    private fun ComposeUiTest.show(onReload: () -> Unit) {
        val actions = MarkdownActions(onCopy = {}, onReload = onReload, diagramRenderer = null)
        this@ImagesBlockTest.actions = actions
        setContent {
            OctavoTheme { if (isShown) MarkdownView(readMarkdown("""<img alt="画面" src="$url">"""), actions) }
        }
    }

    private companion object {
        const val ATTACHMENT = "https://private-user-images.githubusercontent.com/1/2.png"
    }
}
