package dev.clomie.octavo.core.markdown

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.clomie.octavo.core.design.BottomSheet
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.ScreenEdge
import dev.clomie.octavo.core.markdown.MarkdownBlock.Item

/**
 * [blocks] を見せる [content] の中のリンクのうち、本文の中を指すものを、画面を開かずに見せる。
 *
 * 見出しへは移る。脚注は、読んだ後に元の場所へ戻らなくて済むように、今の場所に重ねて見せる。
 */
@Composable
internal fun BodyLinks(
    blocks: List<MarkdownBlock>,
    actions: MarkdownActions,
    content: @Composable () -> Unit,
) {
    val outer = LocalUriHandler.current
    val notes = remember(blocks) { blocks.filterIsInstance<MarkdownBlock.Footnotes>().flatMap { it.notes } }
    var shown by remember(notes) { mutableStateOf<Item?>(null) }
    val handler =
        remember(outer, notes, actions.jump) {
            object : UriHandler {
                override fun openUri(uri: String) {
                    when {
                        uri.startsWith("#") -> shown = notes.find { it.id == uri.drop(1) }
                        actions.jump?.follow(uri) != true -> outer.openUri(uri)
                    }
                }
            }
        }
    CompositionLocalProvider(LocalUriHandler provides handler) {
        content()
        // 脚注の中に、別の脚注の番号があることもある
        shown?.let { note -> FootnoteSheet(note, actions, onClose = { shown = null }) }
    }
}

@Composable
private fun FootnoteSheet(
    note: Item,
    actions: MarkdownActions,
    onClose: () -> Unit,
) = BottomSheet(onClose) {
    Blocks(
        listOf(MarkdownBlock.Items(listOf(note))),
        OctavoTheme.type.body.copy(lineHeight = 21.sp),
        actions,
        Modifier
            .weight(1f, fill = false)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = ScreenEdge, vertical = 16.dp),
    )
}
