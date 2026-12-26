package dev.clomie.octavo.core.actions

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.clomie.octavo.core.design.CheckMark
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.GlyphIcon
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
        GlyphButton(Glyph.Reload, "再実行", onClick = { isOpen = true }, enabled = enabled)
        DropdownMenu(
            expanded = isOpen,
            onDismissRequest = { isOpen = false },
            shape = RoundedCornerShape(12.dp),
            containerColor = colors.raised,
        ) {
            if (failed > 0) {
                RerunChoice(Glyph.Close, colors.removed, "失敗したジョブだけ", failed) { choose(onRerunFailures) }
            }
            RerunChoice(Glyph.Reload, colors.text, "すべてのジョブ", all) { choose(onRerunAll) }
            HorizontalDivider(color = colors.line)
            DropdownMenuItem(
                modifier =
                    Modifier.height(40.dp).semantics {
                        role = Role.Checkbox
                        toggleableState = ToggleableState(withDebugLog)
                    },
                text = { Text("デバッグのログを付ける", style = OctavoTheme.type.body) },
                leadingIcon = { GlyphIcon(Glyph.Log, null, tint = colors.subtle) },
                trailingIcon = { CheckMark(withDebugLog, tickColor = colors.raised) },
                onClick = { withDebugLog = !withDebugLog },
            )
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
) = DropdownMenuItem(
    modifier = Modifier.height(40.dp),
    text = { Text(label, style = OctavoTheme.type.label.copy(fontSize = 13.sp)) },
    leadingIcon = { GlyphIcon(glyph, null, tint = tint, strokeWidth = 2.6f) },
    trailingIcon = { Text("$count", style = OctavoTheme.type.body, color = OctavoTheme.colors.subtle) },
    onClick = onClick,
)
