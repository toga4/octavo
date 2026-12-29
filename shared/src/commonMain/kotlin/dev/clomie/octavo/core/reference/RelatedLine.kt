package dev.clomie.octavo.core.reference

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.github.ItemRef

/** 別の Issue か PR の題名と番号。[current] と違うリポジトリなら、その名前も見せる。[relation] は、題名の前に置く、関係の名前である */
@Composable
fun RelatedLine(
    title: String,
    ref: ItemRef,
    current: ItemRef,
    /** null なら、押せない */
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    minHeight: Dp = 35.dp,
    gap: Dp = 11.dp,
    style: TextStyle = OctavoTheme.type.body,
    titleColor: Color = OctavoTheme.colors.text,
    relation: String? = null,
    icon: @Composable () -> Unit,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(gap),
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .fillMaxWidth()
                .then(if (onClick == null) Modifier else Modifier.clickable(role = Role.Button, onClick = onClick))
                .heightIn(min = minHeight)
                .then(modifier),
    ) {
        icon()
        if (relation != null) Text(relation, style = style, color = OctavoTheme.colors.subtle, maxLines = 1)
        Text(
            title,
            style = style,
            color = titleColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            ref.shortNameFrom(current),
            style = style.copy(fontSize = minOf(style.fontSize.value, NUMBER_SIZE).sp),
            color = OctavoTheme.colors.subtle,
            maxLines = 1,
        )
    }
}

/** 番号。[current] と違うリポジトリのものには、リポジトリの名前を付ける */
fun ItemRef.shortNameFrom(current: ItemRef): String =
    when {
        !owner.equals(current.owner, ignoreCase = true) -> "$owner/$repo#$number"
        !repo.equals(current.repo, ignoreCase = true) -> "$repo#$number"
        else -> "#$number"
    }

/** 番号の文字の大きさの上限 (sp) */
private const val NUMBER_SIZE = 12f
