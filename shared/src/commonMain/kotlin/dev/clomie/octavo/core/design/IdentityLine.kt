package dev.clomie.octavo.core.design

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.time.LocalDatePattern
import dev.clomie.octavo.core.time.toAgoText
import kotlin.time.Instant

/** 状態の [badge]・作成者・作成した時刻。作成者の名前が長ければ、ほかの項目に場所を空けて省く */
@Composable
fun IdentityLine(
    author: Actor,
    createdAt: Instant,
    now: Instant,
    modifier: Modifier = Modifier,
    /** 日時の右に置く印 */
    marks: @Composable () -> Unit = {},
    badge: @Composable () -> Unit,
) {
    val type = OctavoTheme.type
    DetailLine(modifier.padding(top = 5.dp, bottom = 4.dp), gap = 8.dp) {
        badge()
        Row(
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.shrinkable().opensPage(author),
        ) {
            Avatar(author)
            Text(author.name, style = type.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        TimeButton(
            createdAt,
            createdAt.toAgoText(now, LocalDatePattern.current),
            style = type.label.copy(fontWeight = FontWeight.Normal),
        )
        marks()
    }
}
