package dev.clomie.octavo.core.find

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.unit.Dp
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

/** 画面の右下に置く、前と次へ順に移るボタンと、何番目かの数。探していなければ、移る先があるときだけ見せる */
@Composable
fun BoxScope.FindMover(
    find: FindControl,
    modifier: Modifier = Modifier,
    kind: FindKind = FindKind.Match,
) {
    val insets = WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.End)
    val finding = find.finding
    if (finding.hits.isEmpty() && (finding.word.isNullOrEmpty() || !finding.isDone)) return
    val colors = OctavoTheme.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            modifier
                .align(Alignment.BottomEnd)
                .windowInsetsPadding(insets)
                .padding(end = 12.dp, bottom = 18.dp)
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

/** 一覧の終わりに空ける高さ。[FindMover] に、最後の行が隠れないようにする */
val FindMoverSpace = 72.dp

/** 画面の下の端まで続く一覧の、終わりに空ける高さ。端末のナビゲーションバーとキーボードの高さも含む */
@Composable
fun findMoverSpaceAtEdge(): Dp {
    val bottom = WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom).asPaddingValues()
    return bottom.calculateBottomPadding() + FindMoverSpace
}
