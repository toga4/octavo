package dev.clomie.octavo.core.markdown

import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.github.decodeUrl

/** 開いている文書の中の、見出しへの移動 */
@Stable
class HeadingJump internal constructor(
    /** 開いている文書を指す URL。README は、リポジトリの URL でも指せる */
    private val urls: List<String>,
    /** 移れる見出し。文書に並ぶ順に持つ */
    internal val headings: List<MarkdownBlock.Heading>,
    sought: MutableState<String?>,
) {
    /** これから見せる見出し ([MarkdownBlock.Heading.id])。見せたら null に戻す */
    internal var sought by sought
        private set

    /** これから見せる見出しが、文書にある */
    val isSeeking: Boolean get() = headings.any { it.id == sought }

    internal fun to(heading: MarkdownBlock.Heading) {
        sought = heading.id
    }

    /** [link] が開いている文書の見出しを指していれば、そこへ移る。指していなければ false を返す */
    internal fun follow(link: String): Boolean {
        val page = link.substringBefore('#').substringBefore('?')
        val id = link.substringAfter('#', "").takeIf { page in urls }?.decodeUrl()
        val heading = headings.find { it.id == id } ?: return false
        to(heading)
        return true
    }

    internal fun finish() {
        sought = null
    }
}

/** [urls] が指す文書 [blocks] の見出しへの移動。まだ読んでいなければ、[blocks] を null にする。[initial] は、初めに見せる見出し */
@Composable
fun rememberHeadingJump(
    urls: List<String>,
    blocks: List<MarkdownBlock>?,
    initial: String? = null,
): HeadingJump {
    val sought = rememberSaveable { mutableStateOf(initial) }
    return remember(urls, blocks, sought) {
        HeadingJump(urls, blocks.orEmpty().headings().filter { it.id != null }, sought)
    }
}

/** 開いている文書の見出しへのリンクなら、画面を開かずに移る */
@Composable
internal fun rememberJumpingUriHandler(jump: HeadingJump?): UriHandler {
    val outer = LocalUriHandler.current
    if (jump == null) return outer
    return remember(outer, jump) {
        object : UriHandler {
            override fun openUri(uri: String) {
                if (!jump.follow(uri)) outer.openUri(uri)
            }
        }
    }
}

/** 折りたたみの中の見出しを見せるときに、[onOpen] で開く。利用者が後から閉じたら、閉じたままにする */
@Composable
internal fun OpenForHeading(
    jump: HeadingJump?,
    content: List<MarkdownBlock>,
    onOpen: () -> Unit,
) {
    val sought = jump?.sought ?: return
    val currentOnOpen by rememberUpdatedState(onOpen)
    LaunchedEffect(sought) { if (content.headings().any { it.id == sought }) currentOnOpen() }
}

/** これから見せる見出しなら、画面の上に送る */
@Composable
internal fun Modifier.showSought(
    jump: HeadingJump?,
    heading: MarkdownBlock.Heading,
): Modifier {
    if (jump == null || heading.id == null) return this
    val requester = remember { BringIntoViewRequester() }
    val top = with(LocalDensity.current) { TopSpace.toPx() }
    val isSought = jump.sought == heading.id
    LaunchedEffect(isSought) {
        if (!isSought) return@LaunchedEffect
        try {
            // 下にある見出しは、画面の下の端に出る。画面より高い範囲を見せるように続けて頼むと、上の端に出る
            requester.bringIntoView(Rect(0f, -top, 1f, 1f))
            requester.bringIntoView(Rect(0f, -top, 1f, TALLER_THAN_SCREEN))
        } finally {
            jump.finish()
        }
    }
    return bringIntoViewRequester(requester)
}

/** 上に残る README の見出しに隠れない高さ */
private val TopSpace = 48.dp

private const val TALLER_THAN_SCREEN = 100_000f
