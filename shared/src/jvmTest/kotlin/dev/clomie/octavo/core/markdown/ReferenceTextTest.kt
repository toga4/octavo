package dev.clomie.octavo.core.markdown

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performFirstLinkClick
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.StateLook
import dev.clomie.octavo.waitForOne
import kotlinx.coroutines.CompletableDeferred
import kotlin.test.Test
import kotlin.test.assertEquals

/** 一覧の項目の中の、Issue と PR への参照 */
@OptIn(ExperimentalTestApi::class)
class ReferenceTextTest {
    private val requests = mutableListOf<Set<Int>>()
    private var title = "検索を速くする"
    private var answer = CompletableDeferred(Unit)
    private val store =
        ReferenceStore { references ->
            requests += references.map { it.number }.toSet()
            answer.await()
            references.filter { it.number != MISSING }.associateWith {
                ReferencedItem(title) { colors -> StateLook("Open", Glyph.Issue, colors.added) }
            }
        }

    /** 読むまでと、読めなかったときは番号を見せる。1 つの本文の参照は、まとめて 1 度で読む */
    @Test
    fun replacesNumberWithTitle() =
        runComposeUiTest {
            answer = CompletableDeferred()
            setContent { OctavoTheme { Body(rememberActions()) } }
            waitForOne(hasText("#1"))

            val _ = answer.complete(Unit)

            waitForOne(hasText("検索を速くする", substring = true) and hasText("#1", substring = true))
            waitForOne(hasText("#$MISSING"))
            assertEquals(listOf(setOf(1, MISSING)), requests)
        }

    @Test
    fun opensReference() =
        runComposeUiTest {
            var opened: String? = null
            val uriHandler =
                object : UriHandler {
                    override fun openUri(uri: String) {
                        opened = uri
                    }
                }
            setContent {
                CompositionLocalProvider(LocalUriHandler provides uriHandler) {
                    OctavoTheme { Body(rememberActions()) }
                }
            }

            waitForOne(hasText("検索を速くする", substring = true))
            onNode(hasText("検索を速くする", substring = true)).performFirstLinkClick()

            assertEquals("https://github.com/toga4/octavo/issues/1", opened)
        }

    /** 次に開いた画面では、読み直す前から題名を見せる。利用者が読み直すと、題名も読み直す */
    @Test
    fun keepsTitleForNextScreen() =
        runComposeUiTest {
            var screen by mutableIntStateOf(0)
            lateinit var actions: MarkdownActions
            setContent {
                OctavoTheme { key(screen) { Body(rememberActions().also { actions = it }) } }
            }
            waitForOne(hasText("検索を速くする", substring = true))

            answer = CompletableDeferred()
            title = "検索を直す"
            screen = 1
            waitForIdle()
            waitForOne(hasText("検索を速くする", substring = true))
            val _ = answer.complete(Unit)
            waitForOne(hasText("検索を直す", substring = true))

            title = "検索を作り直す"
            actions.retry()
            waitForOne(hasText("検索を作り直す", substring = true))
            assertEquals(3, requests.size)
        }

    @Composable
    private fun rememberActions() =
        remember { MarkdownActions(onCopy = {}, onReload = {}, MarkdownRenderers(references = store)) }

    @Composable
    private fun Body(actions: MarkdownActions) = MarkdownView(Blocks, actions)

    private companion object {
        const val MISSING = 9
        val Blocks = readMarkdown("<ul><li>${link(1)}</li><li>${link(MISSING)}</li></ul>")

        fun link(number: Int): String {
            val url = "https://github.com/toga4/octavo/issues/$number"
            return """<a class="issue-link" data-url="$url" href="$url">#$number</a>"""
        }
    }
}
