package dev.clomie.octavo.core.anchor

import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.OctavoTheme

/**
 * リンクが指していた文か出来事 [id] なら、左の余白に印を付ける。
 *
 * 長い会話の途中にある文は、一覧の項目を見せただけでは画面に入らないことがあるため、そこまで送る。
 */
@Composable
fun Modifier.markAnchor(
    anchor: AnchorState,
    id: String,
): Modifier {
    if (anchor.marked != id) return this
    val requester = remember { BringIntoViewRequester() }
    LaunchedEffect(anchor, id) {
        if (anchor.isRevealing(id)) {
            requester.bringIntoView()
            anchor.revealed()
        }
    }
    val color = OctavoTheme.colors.accent
    return bringIntoViewRequester(requester).drawBehind {
        val width = MarkWidth.toPx()
        drawRoundRect(color, Offset(-MarkGap.toPx() - width, 0f), Size(width, size.height), CornerRadius(width / 2))
    }
}

/** リンクが指していたコードの行に、左の端に印を付ける。行の背景に隠れないように、行の上に描く */
@Composable
fun Modifier.markLinkedLine(isLinked: Boolean): Modifier {
    if (!isLinked) return this
    val color = OctavoTheme.colors.accent
    return drawWithContent {
        drawContent()
        drawRect(color, size = Size(MarkWidth.toPx(), size.height))
    }
}

private val MarkWidth = 3.dp

/** 印と、文や出来事との間 */
private val MarkGap = 5.dp
