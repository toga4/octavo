package dev.clomie.octavo.core.markdown

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.StateFlow

/** 自分へのメンションを見分けるための、ログイン中の利用者の名前 */
interface ViewerName {
    /** まだ読んでいなければ null */
    val login: StateFlow<String?>

    /** まだ読んでいなければ読む */
    suspend fun load()
}

/** [spans] にメンションがあれば、[viewer] の名前を読んで返す */
@Composable
internal fun viewerLoginFor(
    spans: List<MarkdownSpan>,
    viewer: ViewerName?,
): String? {
    if (viewer == null || spans.none { it.style.mention != null }) return null
    val login by viewer.login.collectAsStateWithLifecycle()
    if (login == null) LaunchedEffect(viewer) { viewer.load() }
    return login
}

/** 自分へのメンションを [content] で書く。背景は [mentionBoxes] の所に描く */
internal fun AnnotatedString.Builder.ownMention(content: AnnotatedString.Builder.() -> Unit) {
    val _ = pushStringAnnotation(OWN_MENTION, "")
    content()
    pop()
}

/** 名前を読み終えて背景が付いても文が動かないように、余白の文字を足さず、文字の外へ広げて描く */
internal fun TextLayoutResult.mentionBoxes(): List<Rect> {
    val padding = with(layoutInput.density) { PADDING.toPx() }
    return rangesOf(OWN_MENTION).flatMap(::splitByLine).map { boxOf(it, left = padding, right = padding) }
}

/** 自分へのメンションに付ける印 */
internal const val OWN_MENTION = "own-mention"

private val PADDING = 2.dp
