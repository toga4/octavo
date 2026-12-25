package dev.clomie.octavo.core.design

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.clomie.octavo.core.github.ItemRef

/** PR か Issue の画面の上に置く、戻るボタン・場所・題名と本文を直すボタン・ブラウザで開くボタン。直せなければ [onEdit] は null */
@Composable
fun TitleBar(
    ref: ItemRef,
    onBack: () -> Unit,
    onEdit: (() -> Unit)?,
    onOpenInBrowser: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier.padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        GlyphButton(Glyph.Back, "戻る", onBack, glyphSize = 19.dp)
        Text(
            "${ref.owner}/${ref.repo} #${ref.number}",
            style = OctavoTheme.type.body.copy(fontSize = 12.5.sp),
            color = OctavoTheme.colors.subtle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (onEdit != null) GlyphButton(Glyph.Edit, "題名と本文を編集", onEdit, glyphSize = 16.dp)
        GlyphButton(Glyph.External, "ブラウザで開く", { onOpenInBrowser(ref.url) }, glyphSize = 17.dp)
    }
}
