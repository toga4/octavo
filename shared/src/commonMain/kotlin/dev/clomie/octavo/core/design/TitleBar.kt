package dev.clomie.octavo.core.design

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.clomie.octavo.core.github.ItemRef
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.platform.SharedLink

/**
 * PR か Issue の画面の上に置く、戻るボタン・場所・題名と本文を直すボタン・共有のボタン。
 *
 * 題名と本文を直せなければ [onEdit] は null。[extra] は、共有のボタンの前に置く。
 */
@Composable
fun TitleBar(
    ref: ItemRef,
    /** まだ読んでいなければ null */
    title: String?,
    onBack: () -> Unit,
    onEdit: (() -> Unit)?,
    onOpenRepository: () -> Unit,
    onShare: (SharedLink) -> Unit,
    modifier: Modifier = Modifier,
    /** 下の題名が隠れているため、場所の代わりに題名を見せる */
    showsTitle: Boolean = false,
    extra: @Composable () -> Unit = {},
) {
    Row(modifier.padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        GlyphButton(Glyph.Back, "Back", onBack, glyphSize = 19.dp)
        if (showsTitle && title != null) {
            NumberedTitle(ref.number, title, Modifier.weight(1f))
        } else {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                RepositoryName(ref.repository, onOpenRepository, Modifier.weight(1f, fill = false))
                Text(" #${ref.number}", style = PlaceStyle, color = OctavoTheme.colors.subtle, maxLines = 1)
            }
        }
        extra()
        if (onEdit != null) GlyphButton(Glyph.Edit, "Edit title and description", onEdit, glyphSize = 16.dp)
        ShareButton(SharedLink(ref.url, "${title ?: ref.repository} #${ref.number}"), onShare)
    }
}

@Composable
private fun NumberedTitle(
    number: Int,
    title: String,
    modifier: Modifier = Modifier,
) = Text(
    buildAnnotatedString {
        withStyle(SpanStyle(color = OctavoTheme.colors.subtle, fontWeight = FontWeight.Normal)) { append("#$number ") }
        append(title)
    },
    style = OctavoTheme.type.item.copy(fontWeight = FontWeight.SemiBold),
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
    modifier = modifier,
)

/** 画面の上に出す、リポジトリの名前。持ち主を押すとそのページを、リポジトリを押すとその画面を開く */
@Composable
fun RepositoryName(
    ref: RepositoryRef,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) = Row(modifier, verticalAlignment = Alignment.CenterVertically) {
    NamePart(ref.owner, Modifier.opensPage(ref.owner))
    NamePart(
        "/${ref.name}",
        Modifier
            .weight(1f, fill = false)
            .clickable(onClickLabel = "Open repository", role = Role.Button, onClick = onOpen),
    )
}

@Composable
private fun NamePart(
    text: String,
    modifier: Modifier = Modifier,
) = Text(
    text,
    style = PlaceStyle,
    color = OctavoTheme.colors.subtle,
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
    modifier = modifier.heightIn(min = 40.dp).wrapContentHeight(),
)

private val PlaceStyle: TextStyle
    @Composable get() = OctavoTheme.type.body.copy(fontSize = 12.5.sp)
