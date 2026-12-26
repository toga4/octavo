package dev.clomie.octavo.core.design

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState

/**
 * 画面の下の端に並べたボタンから出す吹き出し。親の下に置く。
 *
 * [tail] は、吹き出しの左端から、ボタンを指す先の中心までの長さである。null なら、吹き出しを左右の中央に置き、真下を指す。
 * 親の中の吹き出しの外を押すか、「戻る」の操作をすると [onClose] を呼ぶ。親の外にあるボタンは、そのまま押せる。
 */
@Composable
fun BoxScope.Balloon(
    description: String,
    tail: Dp?,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    NavigationBackHandler(rememberNavigationEventState(NavigationEventInfo.None), onBackCompleted = onClose)
    Box(Modifier.matchParentSize().pointerInput(onClose) { detectTapGestures { onClose() } })
    val color = OctavoTheme.colors.raised
    Column(
        content = content,
        modifier =
            modifier
                .align(if (tail == null) Alignment.BottomCenter else Alignment.BottomStart)
                .padding(start = 12.dp, top = 12.dp, end = 12.dp, bottom = TailHeight + 3.dp)
                .drawWithContent {
                    drawContent()
                    // 四角の影が三角を暗くしないように、影の後に描く
                    drawPath(tailPath(tail), color)
                }.shadow(12.dp, RoundedCornerShape(12.dp))
                .background(color)
                .semantics {
                    contentDescription = description
                    dismiss {
                        onClose()
                        true
                    }
                }.widthIn(min = 208.dp, max = 330.dp)
                .width(IntrinsicSize.Max)
                .verticalScroll(rememberScrollState())
                .padding(vertical = 4.dp),
    )
}

/** 四角の下の辺から出る、下向きの三角 */
private fun DrawScope.tailPath(center: Dp?): Path {
    val x = center?.toPx() ?: (size.width / 2)
    val height = TailHeight.toPx()
    return Path().apply {
        moveTo(x - height, size.height)
        lineTo(x, size.height + height)
        lineTo(x + height, size.height)
        close()
    }
}

private val TailHeight = 6.dp
