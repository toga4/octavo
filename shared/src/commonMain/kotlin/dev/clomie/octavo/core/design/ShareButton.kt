package dev.clomie.octavo.core.design

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.platform.SharedLink

/** 画面の右上に置く、見ている場所の URL をほかのアプリに送るボタン */
@Composable
fun ShareButton(
    link: SharedLink,
    onShare: (SharedLink) -> Unit,
    modifier: Modifier = Modifier,
) = GlyphButton(Glyph.Share, "Share", { onShare(link) }, modifier, glyphSize = 17.dp)
