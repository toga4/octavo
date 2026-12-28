package dev.clomie.octavo.core.pick

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.github.Actor

/** 選ぶ一覧の行に置く、ログイン名と、GitHub に登録した [name] */
@Composable
fun PersonLabel(
    actor: Actor,
    name: String?,
    modifier: Modifier = Modifier,
) {
    // 長いログイン名の隣に収まらない名前は、次の行に送る
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
        modifier = modifier,
    ) {
        Text(actor.name, style = OctavoTheme.type.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (name != null) {
            Text(
                name,
                style = OctavoTheme.type.meta,
                color = OctavoTheme.colors.subtle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** ログイン名か、登録した [name] の一部が [word] に合うか */
fun Actor.matches(
    name: String?,
    word: String,
): Boolean = this.name.contains(word, ignoreCase = true) || name?.contains(word, ignoreCase = true) == true
