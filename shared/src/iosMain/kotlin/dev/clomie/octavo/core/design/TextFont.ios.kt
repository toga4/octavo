package dev.clomie.octavo.core.design

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontFamily

@Composable
internal actual fun textFont(): TextFont = SystemFont

private val SystemFont = TextFont(FontFamily.Default)
