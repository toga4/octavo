package dev.clomie.octavo.core.design

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.clomie.octavo.renderScreen
import kotlin.test.Test

class DesignScreens {
    @Test
    fun dark() = renderScreen("design-dark") { Catalog() }

    @Test
    fun light() = renderScreen("design-light", darkTheme = false) { Catalog() }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Catalog() {
    val type = OctavoTheme.type
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Logo(40.dp)
        Text("長い行の見せ方を選べるようにする", style = type.title)
        Text("ファイル 1/24", style = type.heading)
        Text("ログインの期限が切れたら、もう一度コードを出す", style = type.item)
        Text("折り返しと横送りを切り替えられるようにする。", style = type.body)
        Text("octavo #42", style = type.meta, color = OctavoTheme.colors.subtle)
        Text("val hanging = line.indent + 2 // 続きの行\n0123456789漢字かな", style = type.code(11.sp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Glyph.entries.forEach { GlyphIcon(it, it.name, size = 24.dp) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            SegmentedChoice(listOf(true to "Draft", false to "Ready"), selected = true, onSelect = {})
            CheckMark(checked = true)
            CheckMark(checked = false)
        }
        PillButton(onClick = {}) { Text("差分") }
        PillButton(onClick = {}, color = OctavoTheme.colors.mark, contentColor = OctavoTheme.colors.onMark) {
            Text("Claude 2")
        }
        PillButton(onClick = {}, enabled = false) { Text("マージ") }
    }
}
