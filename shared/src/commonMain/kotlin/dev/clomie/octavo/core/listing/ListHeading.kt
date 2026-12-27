package dev.clomie.octavo.core.listing

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.ScreenEdge
import dev.clomie.octavo.core.design.Text

/** 一覧の区切りの見出し */
@Composable
fun ListHeading(
    label: String,
    /** まだ数えていないときは null */
    count: Int?,
    modifier: Modifier = Modifier,
    /** 右の端に置くボタン */
    actions: @Composable RowScope.() -> Unit = {},
) {
    val colors = OctavoTheme.colors
    Column(modifier) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .background(colors.surface)
                    .heightIn(min = 32.dp)
                    .padding(start = ScreenEdge, end = 4.dp),
        ) {
            Text(label, style = OctavoTheme.type.label)
            Text(count?.toString().orEmpty(), Modifier.weight(1f), style = OctavoTheme.type.body, color = colors.subtle)
            actions()
        }
        HorizontalDivider(color = colors.line)
    }
}
