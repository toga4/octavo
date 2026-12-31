package dev.clomie.octavo.core.design

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import dev.clomie.octavo.core.time.toFullText
import kotlin.time.Instant

/**
 * 時刻。押すと、曜日から分までの日時を見せる。GitHub の Web で、時刻にカーソルを重ねたときに当たる。
 *
 * 押すと別の画面が開く行には、その画面で日時が分かるため、この部品ではなく、文字だけを置く。
 */
@Composable
fun TimeButton(
    time: Instant,
    /** [time] を短く書いた文 */
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = OctavoTheme.type.meta,
) = Box(modifier) {
    var isOpen by remember { mutableStateOf(false) }
    Text(
        text,
        Modifier.clickable(onClickLabel = "Show date and time", role = Role.Button) { isOpen = true },
        style = style,
        color = OctavoTheme.colors.subtle,
        maxLines = 1,
    )
    MenuPanel(isOpen, onClose = { isOpen = false }) {
        MenuRow { Text(time.toFullText(), style = OctavoTheme.type.body, maxLines = 1) }
    }
}
