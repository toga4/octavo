package dev.clomie.octavo.core.markdown

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.installImageServer
import dev.clomie.octavo.markdownActions
import dev.clomie.octavo.waitForCondition
import dev.clomie.octavo.waitForNone
import dev.clomie.octavo.waitForOne
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CompletableDeferred
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicInteger
import javax.imageio.ImageIO
import kotlin.test.Test

/** 絵文字などの、文字と同じ行に置く画像 */
@OptIn(ExperimentalTestApi::class)
class InlineImageTest {
    private val actions = markdownActions()
    private val list = LazyListState()

    /** 読み終える前に行が画面の外へ出ても、戻ったときに読み直す */
    @Test
    fun loadsAfterScrollingBack() =
        runComposeUiTest {
            val isReady = CompletableDeferred<Unit>()
            installImageServer {
                isReady.await()
                respond(png(), headers = headersOf(HttpHeaders.ContentType, "image/png"))
            }
            show()

            runOnIdle { list.requestScrollToItem(1) }
            waitForIdle()
            runOnIdle { list.requestScrollToItem(0) }
            waitForIdle()
            val _ = isReady.complete(Unit)

            waitForCondition { isDrawn() }
        }

    /**
     * 読めなければ説明の文を見せ、利用者が読み直すと、もう一度読む。
     *
     * 画像を見せている間も、文は説明を含む。そのため、読めなかったことは、画像が消えたことで確かめる。
     */
    @Test
    fun showsDescriptionWhenFailed() =
        runComposeUiTest {
            val isRefused = CompletableDeferred<Unit>()
            val requests = AtomicInteger()
            installImageServer {
                if (requests.incrementAndGet() == 1) {
                    isRefused.await()
                    respond("", HttpStatusCode.ServiceUnavailable)
                } else {
                    respond(png(), headers = headersOf(HttpHeaders.ContentType, "image/png"))
                }
            }
            show()
            waitForOne(Picture)
            val _ = isRefused.complete(Unit)
            waitForNone(Picture)
            onNodeWithText("絵文字 :octocat: を見る").assertExists()

            actions.retry()

            waitForOne(Picture)
            waitForCondition { isDrawn() }
        }

    private fun ComposeUiTest.show() =
        setContent {
            OctavoTheme {
                LazyColumn(state = list) {
                    item { MarkdownView(Blocks, actions) }
                    item { Spacer(Modifier.height(4000.dp)) }
                }
            }
        }

    private fun ComposeUiTest.isDrawn(): Boolean {
        val pixels = onNode(Picture).captureToImage().toPixelMap()
        return pixels.buffer.any { it == IMAGE_COLOR }
    }

    private companion object {
        val Picture = hasContentDescription(":octocat:")
        const val IMAGE_COLOR = 0xFF00FF00.toInt()
        val Blocks =
            readMarkdown(
                """<p>絵文字 <img class="emoji" alt=":octocat:" src="https://example.com/a.png" height="20" width="20"> を見る</p>""",
            )

        fun png(): ByteArray {
            val image = BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB)
            image.setRGB(0, 0, 64, 64, IntArray(64 * 64) { IMAGE_COLOR }, 0, 64)
            return ByteArrayOutputStream().also { val _ = ImageIO.write(image, "png", it) }.toByteArray()
        }
    }
}
