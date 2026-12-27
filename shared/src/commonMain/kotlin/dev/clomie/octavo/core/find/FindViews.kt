package dev.clomie.octavo.core.find

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.SearchBar
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.github.PartialCount

/** 上のバーの虫眼鏡 */
@Composable
fun FindButton(
    find: FindControl,
    modifier: Modifier = Modifier,
) = GlyphButton(Glyph.Search, find.hint, { find.onFind(FindAction.Search("")) }, modifier, glyphSize = 17.dp)

/** 画面の一番上のバーに代わる、検索欄 */
@Composable
fun FindBar(
    find: FindControl,
    modifier: Modifier = Modifier,
) = SearchBar(
    find.finding.word.orEmpty(),
    find.hint,
    onChange = { find.onFind(FindAction.Search(it)) },
    onClose = { find.onFind(FindAction.Close) },
    modifier,
)

/** 移る先の種類 */
enum class FindKind(
    internal val glyph: Glyph,
    internal val label: String,
) {
    Match(Glyph.Search, "match"),
    Error(Glyph.Close, "error"),
}

/** 前と次へ順に移るボタンと、何番目かの数。探していなければ、移る先があるときだけ見せる */
@Composable
fun FindMover(
    find: FindControl,
    modifier: Modifier = Modifier,
    kind: FindKind = FindKind.Match,
) {
    val finding = find.finding
    if (finding.hits.isEmpty() && (finding.word.isNullOrEmpty() || !finding.isDone)) return
    val colors = OctavoTheme.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            modifier
                .shadow(6.dp, CircleShape)
                .clip(CircleShape)
                .background(colors.text)
                .heightIn(min = 42.dp),
    ) {
        MoveButton(Glyph.Up, "Previous ${kind.label}", finding, onClick = { find.onFind(FindAction.Move(-1)) })
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
            GlyphIcon(kind.glyph, kind.label, size = 12.dp, tint = colors.background, strokeWidth = 3.6f)
            Text(
                "${finding.current + 1}/${PartialCount(finding.hits.size, find.hasMore)}",
                style = OctavoTheme.type.label.copy(fontSize = 13.sp),
                color = colors.background,
            )
        }
        MoveButton(Glyph.Down, "Next ${kind.label}", finding, onClick = { find.onFind(FindAction.Move(1)) })
    }
}

@Composable
private fun MoveButton(
    glyph: Glyph,
    label: String,
    finding: Finding<*>,
    onClick: () -> Unit,
) = GlyphButton(
    glyph,
    label,
    onClick,
    glyphSize = 15.dp,
    tint = OctavoTheme.colors.background,
    strokeWidth = 3f,
    enabled = finding.hits.isNotEmpty(),
)
