package dev.clomie.octavo.feature.discussion

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.ChoiceLine
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.PillButton
import dev.clomie.octavo.core.design.Text
import kotlin.math.roundToInt

/** 投票の、選択肢ごとの割合。投票できるときは、選んでからボタンを押す。取り消す API が無いため、選んだだけでは送らない */
@Composable
internal fun PollView(
    poll: Poll,
    isChanging: Boolean,
    onVote: (optionId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    Column(
        modifier
            .fillMaxWidth()
            .background(OctavoTheme.colors.surface, RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Text(poll.question, style = OctavoTheme.type.item, modifier = Modifier.padding(bottom = 4.dp))
        Column(Modifier.selectableGroup()) {
            poll.options.forEach { option ->
                val line = Modifier.padding(vertical = 5.dp)
                if (poll.canVote) {
                    ChoiceLine(option.id == selected, onSelect = { selected = option.id }) {
                        PollShare(option, poll.total, line)
                    }
                } else {
                    PollShare(option, poll.total, line)
                }
            }
        }
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        ) {
            Text(
                if (poll.total == 1) "1 vote" else "${poll.total} votes",
                style = OctavoTheme.type.meta,
                color = OctavoTheme.colors.subtle,
            )
            if (poll.canVote) {
                PillButton(
                    onClick = { selected?.let(onVote) },
                    enabled = selected != null && !isChanging,
                    minHeight = 32.dp,
                ) { Text("Vote") }
            }
        }
    }
}

/** 選択肢の文と、全体の [total] のうちの割合 */
@Composable
private fun PollShare(
    option: PollOption,
    total: Int,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    val share = if (total == 0) 0f else option.count.toFloat() / total
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (option.isMine) {
                GlyphIcon(Glyph.Check, "Your vote", size = 14.dp, tint = colors.accent, strokeWidth = 2.6f)
            }
            Text(option.text, style = OctavoTheme.type.body, modifier = Modifier.weight(1f))
            Text("${(share * PERCENT).roundToInt()}%", style = OctavoTheme.type.meta, color = colors.subtle)
        }
        val bar = Modifier.height(6.dp)
        Box(bar.fillMaxWidth().clip(CircleShape).background(colors.line)) {
            Box(bar.fillMaxWidth(share).background(colors.accent))
        }
    }
}

private const val PERCENT = 100
