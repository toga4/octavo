package dev.clomie.octavo.feature.job

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import dev.clomie.octavo.core.actions.elapsed
import dev.clomie.octavo.core.actions.look
import dev.clomie.octavo.core.design.ChoiceMenu
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.MenuChoice
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.time.toClockText
import kotlin.time.Instant

/** ジョブの名前と結果・実行の番号・かかった時間 */
@Composable
internal fun JobHeader(
    state: JobUiState,
    now: Instant,
    onPerform: (JobAction) -> Unit,
    onBack: () -> Unit,
    onOpenRun: () -> Unit,
    onOpenInBrowser: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    val page = state.page
    Row(modifier.padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        GlyphButton(Glyph.Back, "戻る", onBack, glyphSize = 19.dp)
        Row(
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f),
        ) {
            if (page != null) {
                val look = page.job.state.look(colors)
                GlyphIcon(look.glyph, look.label, size = 14.dp, tint = look.color, strokeWidth = 3f)
                Text(
                    page.job.name,
                    style = OctavoTheme.type.heading,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                val run = listOfNotNull(page.job.workflow, "#${page.runNumber}").joinToString(" ")
                Text(
                    listOfNotNull(run, page.job.elapsed(now)?.toClockText()).joinToString(" · "),
                    style = OctavoTheme.type.meta,
                    color = colors.subtle,
                    maxLines = 1,
                )
            }
        }
        if (state.log is LogState.Found) {
            GlyphButton(Glyph.Search, "ログの中を探す", onClick = { onPerform(JobAction.Search("")) })
        }
        if (page?.canRerun == true && !state.progress.isChanging) {
            GlyphButton(Glyph.Reload, "このジョブを再実行", onClick = { onPerform(JobAction.Rerun) })
        }
        MoreMenu(onOpenRun, onOpenInBrowser)
    }
}

private enum class MoreItem(
    val label: String,
    val glyph: Glyph,
) {
    Run("実行の全体を見る", Glyph.Tasks),
    Browser("ブラウザで開く", Glyph.External),
}

@Composable
private fun MoreMenu(
    onOpenRun: () -> Unit,
    onOpenInBrowser: () -> Unit,
) {
    var isOpen by remember { mutableStateOf(false) }
    Box {
        GlyphButton(Glyph.More, "そのほか", onClick = { isOpen = true }, strokeWidth = 3f)
        ChoiceMenu(
            isOpen,
            MoreItem.entries.map { MenuChoice(it, it.label) { GlyphIcon(it.glyph, null) } },
            onClose = { isOpen = false },
            onSelect = {
                when (it) {
                    MoreItem.Run -> onOpenRun()
                    MoreItem.Browser -> onOpenInBrowser()
                }
            },
        )
    }
}

/** ログの中を探す欄。「戻る」の操作でも閉じる */
@Composable
internal fun SearchHeader(
    word: String,
    onPerform: (JobAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    val field = rememberTextFieldState(word)
    val currentPerform by rememberUpdatedState(onPerform)
    val text = field.text.toString()
    LaunchedEffect(text) { currentPerform(JobAction.Search(text)) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    NavigationBackHandler(
        rememberNavigationEventState(NavigationEventInfo.None),
        onBackCompleted = { onPerform(JobAction.CloseSearch) },
    )
    Row(modifier.fillMaxWidth().padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.padding(horizontal = 12.dp)) { GlyphIcon(Glyph.Search, null, tint = colors.subtle) }
        BasicTextField(
            state = field,
            textStyle = OctavoTheme.type.body.copy(color = colors.text),
            cursorBrush = SolidColor(colors.mark),
            lineLimits = TextFieldLineLimits.SingleLine,
            modifier = Modifier.weight(1f).focusRequester(focus).semantics { contentDescription = "ログの中を探す" },
        )
        GlyphButton(Glyph.Close, "探すのをやめる", onClick = { onPerform(JobAction.CloseSearch) })
    }
}

/** エラーか、見つけた行へ順に移るボタンと、何番目かの数 */
@Composable
internal fun MarkMover(
    state: JobUiState,
    onPerform: (JobAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    val isSearching = state.search != null
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            modifier
                .shadow(6.dp, CircleShape)
                .clip(CircleShape)
                .background(colors.text)
                .heightIn(min = 42.dp),
    ) {
        val name = if (isSearching) "見つけた行" else "エラー"
        GlyphButton(
            Glyph.Up,
            "前の$name",
            onClick = { onPerform(JobAction.Move(-1)) },
            glyphSize = 15.dp,
            tint = colors.background,
            strokeWidth = 3f,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
            val glyph = if (isSearching) Glyph.Search else Glyph.Close
            GlyphIcon(glyph, name, size = 12.dp, tint = colors.background, strokeWidth = 3.6f)
            Text(
                "${state.marked + 1}/${state.marks.size}",
                style = OctavoTheme.type.label.copy(fontSize = 13.sp),
                color = colors.background,
            )
        }
        GlyphButton(
            Glyph.Down,
            "次の$name",
            onClick = { onPerform(JobAction.Move(1)) },
            glyphSize = 15.dp,
            tint = colors.background,
            strokeWidth = 3f,
        )
    }
}
