package dev.clomie.octavo.core.design

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.Reviewer
import dev.clomie.octavo.core.text.firstCharacter

/**
 * 利用者のアイコン。人は丸、bot とチームは角の丸い四角で示す。
 *
 * [badge] を渡すと、右下にその色の点を付ける。
 */
@Composable
fun Avatar(
    actor: Actor,
    modifier: Modifier = Modifier,
    size: Dp = 18.dp,
    badge: Color? = null,
) {
    val colors = OctavoTheme.colors
    val shape = if (actor.isPerson) CircleShape else RoundedCornerShape(size / 4.5f)
    Box(modifier.size(size).clearAndSetSemantics { contentDescription = actor.name }) {
        Box(Modifier.size(size).clip(shape).background(colors.line), contentAlignment = Alignment.Center) {
            // 画像を読み終えるまでは、頭文字で見分ける
            Text(
                actor.name.firstCharacter().uppercase(),
                style =
                    OctavoTheme.type.label.copy(
                        fontSize = (size.value * INITIAL_SCALE).sp,
                        lineHeight = size.value.sp,
                    ),
                color = colors.text,
            )
            AsyncImage(model = actor.avatarUrl, contentDescription = null, modifier = Modifier.size(size))
        }
        if (badge != null) {
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 3.dp, y = 2.dp)
                    .size(8.dp)
                    .border(1.5.dp, colors.background, CircleShape)
                    .background(badge, CircleShape),
            )
        }
    }
}

/** レビュアーのアイコン。右下の点の色で、承認したかどうかを示す */
@Composable
fun ReviewerAvatar(
    reviewer: Reviewer,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    val badge =
        when (reviewer.state) {
            Reviewer.State.Pending -> colors.subtle
            Reviewer.State.Approved -> colors.added
            Reviewer.State.ChangesRequested -> colors.removed
        }
    Avatar(reviewer.actor, modifier, size, badge)
}

private const val INITIAL_SCALE = 0.55f
