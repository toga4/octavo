package dev.clomie.octavo.core.design

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImagePainter
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.Reviewer
import dev.clomie.octavo.core.text.firstCharacter

/** 利用者のアイコン。人は丸、bot とチームは角の丸い四角で示す */
@Composable
fun Avatar(
    actor: Actor,
    modifier: Modifier = Modifier,
    size: Dp = 18.dp,
) {
    val colors = OctavoTheme.colors
    val shape = if (actor.isPerson) CircleShape else RoundedCornerShape(size / 4.5f)
    var isLoaded by remember(actor.avatarUrl) { mutableStateOf(false) }
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            modifier
                .size(size)
                .clip(shape)
                .background(if (isLoaded) colors.imageBackground else colors.line)
                .clearAndSetSemantics { contentDescription = actor.name },
    ) {
        // 画像を読み終えるまでは、頭文字で見分ける。透けた画像の後ろに見えないように、読み終えたら消す
        if (!isLoaded) Initial(actor.name, size)
        LoadedImage(
            model = actor.avatarUrl,
            contentDescription = null,
            modifier = Modifier.size(size),
            onState = { isLoaded = it is AsyncImagePainter.State.Success },
        )
    }
}

/** 行の高さは、ほかの文字と同じ比にする。アイコンの高さまで広げると、Android では余白の多くが文字の上に入り、下に寄る */
@Composable
private fun Initial(
    name: String,
    size: Dp,
) {
    val label = OctavoTheme.type.label
    val fontSize = size.value * INITIAL_SCALE
    Text(
        name.firstCharacter().uppercase(),
        style = label.copy(fontSize = fontSize.sp, lineHeight = label.lineHeight * (fontSize / label.fontSize.value)),
        color = OctavoTheme.colors.text,
    )
}

/**
 * レビュアーのアイコン。右下の印の形と色で、承認したか、変更を要求したかを示す。
 *
 * まだレビューしていないレビュアーには、印を付けない。
 */
@Composable
fun ReviewerAvatar(
    reviewer: Reviewer,
    size: Dp,
    modifier: Modifier = Modifier,
    /** 置く場所の背景の色。印の縁に使う */
    background: Color = OctavoTheme.colors.background,
) {
    val colors = OctavoTheme.colors
    val name = reviewer.actor.name
    when (reviewer.state) {
        Reviewer.State.Pending -> {
            Avatar(reviewer.actor, modifier, size)
        }

        Reviewer.State.Commented -> {
            BadgedAvatar(reviewer.actor, size, Glyph.Talk, colors.subtle, "Commented by $name", background, modifier)
        }

        Reviewer.State.Approved -> {
            BadgedAvatar(reviewer.actor, size, Glyph.Check, colors.added, "Approved by $name", background, modifier)
        }

        Reviewer.State.ChangesRequested -> {
            BadgedAvatar(
                reviewer.actor,
                size,
                Glyph.Changes,
                colors.removed,
                "Changes requested by $name",
                background,
                modifier,
            )
        }
    }
}

@Composable
private fun BadgedAvatar(
    actor: Actor,
    size: Dp,
    glyph: Glyph,
    color: Color,
    description: String,
    background: Color,
    modifier: Modifier = Modifier,
) {
    // 印がはみ出す分だけ、右に続く文字を離す
    Box(modifier.padding(end = 4.dp).clearAndSetSemantics { contentDescription = description }) {
        Avatar(actor, size = size)
        Box(
            contentAlignment = Alignment.Center,
            modifier =
                Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 5.dp, y = 4.dp)
                    // アイコンの色に紛れないように、背景の色で縁を取る
                    .background(background, CircleShape)
                    .padding(1.5.dp)
                    .size(11.dp)
                    .background(color, CircleShape),
        ) {
            GlyphIcon(glyph, null, size = 9.dp, tint = OctavoTheme.colors.background, strokeWidth = 4f)
        }
    }
}

private const val INITIAL_SCALE = 0.55f
