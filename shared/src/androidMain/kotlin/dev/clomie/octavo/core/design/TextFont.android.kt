package dev.clomie.octavo.core.design

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.LineHeightStyle

/**
 * Android の標準の書体は、英数字を Roboto、日本語を Noto Sans CJK で書く。Noto Sans CJK のほうが、文字の上に多く空ける。
 *
 * 行の中央に置くと、英数字だけの文は、日本語の文より 1 dp ほど上にずれる。
 * 余白の多くを文字の上に入れると、どちらもほぼ同じ高さに並ぶ。`TextFontTest` が、エミュレータで確かめる。
 */
@Composable
internal actual fun textFont(): TextFont = SystemFont

private val SystemFont = TextFont(FontFamily.Default, LineHeightStyle.Alignment(topRatio = 0.9f))
