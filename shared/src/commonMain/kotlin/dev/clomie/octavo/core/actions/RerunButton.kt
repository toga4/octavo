package dev.clomie.octavo.core.actions

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import dev.clomie.octavo.core.design.CheckMark
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.MenuPanel
import dev.clomie.octavo.core.design.MenuRow
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Text

/**
 * 押すとメニューを開き、失敗したジョブだけか、すべてのジョブを動かし直す。
 *
 * [failed] と [all] は、それぞれで動かし直すジョブの数である。操作には、細かいログを付けるかを渡す。
 */
@Composable
fun RerunButton(
    failed: Int,
    all: Int,
    onRerunFailures: (withDebugLog: Boolean) -> Unit,
    onRerunAll: (withDebugLog: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = OctavoTheme.colors
    var isOpen by remember { mutableStateOf(false) }
    var withDebugLog by remember { mutableStateOf(false) }

    fun choose(onRerun: (Boolean) -> Unit) {
        isOpen = false
        onRerun(withDebugLog)
    }
    Box(modifier) {
        GlyphButton(Glyph.Reload, "Re-run jobs", onClick = { isOpen = true }, enabled = enabled)
        MenuPanel(isOpen, onClose = { isOpen = false }) {
            if (failed > 0) {
                RerunChoice(Glyph.Close, colors.removed, "Re-run failed jobs", failed) { choose(onRerunFailures) }
            }
            RerunChoice(Glyph.Reload, colors.text, "Re-run all jobs", all) { choose(onRerunAll) }
            HorizontalDivider(color = colors.line)
            MenuRow(Modifier.toggleable(withDebugLog, role = Role.Checkbox) { withDebugLog = it }) {
                GlyphIcon(Glyph.Log, null, tint = colors.subtle)
                Text("Enable debug logging", style = OctavoTheme.type.body, modifier = Modifier.weight(1f))
                CheckMark(withDebugLog, tickColor = colors.raised)
            }
        }
    }
}

@Composable
private fun RerunChoice(
    glyph: Glyph,
    tint: Color,
    label: String,
    count: Int,
    onClick: () -> Unit,
) = MenuRow(Modifier.clickable(role = Role.Button, onClick = onClick)) {
    GlyphIcon(glyph, null, tint = tint, strokeWidth = 2.6f)
    Text(label, style = OctavoTheme.type.label, modifier = Modifier.weight(1f))
    Text("$count", style = OctavoTheme.type.body, color = OctavoTheme.colors.subtle)
}
