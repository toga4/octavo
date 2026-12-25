package dev.clomie.octavo.core.design

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontFamily

/** 文章の書体。アプリでは端末の標準の書体を使い、ほかのアプリと見た目をそろえる */
@Composable
internal expect fun textFontFamily(): FontFamily
