package dev.clomie.octavo.core.design

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import dev.clomie.octavo.resources.Res
import dev.clomie.octavo.resources.hackgen_regular
import org.jetbrains.compose.resources.Font
import kotlin.math.roundToInt

/** 文字の大きさと書体。文章は端末の標準の書体、コードと数は HackGen で書く */
@Immutable
class OctavoType(
    text: TextFont,
    private val code: FontFamily,
) {
    private val base =
        TextStyle(
            fontFamily = text.family,
            // 日本語と中国語で字形の違う漢字を、端末の言語によらず日本語の字形で書く
            localeList = LocaleList("ja"),
            lineHeightStyle = LineHeightStyle(text.alignment, LineHeightStyle.Trim.None),
        )

    /** PR のタイトル */
    val title = base.copy(fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold)

    /** 画面の見出し */
    val heading = base.copy(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold)

    /** 一覧の項目 */
    val item = base.copy(fontSize = 13.5.sp, lineHeight = 19.sp, fontWeight = FontWeight.Medium)

    val body = base.copy(fontSize = 13.sp, lineHeight = 19.sp)

    /** ボタンと、行の中の強調 */
    val label = base.copy(fontSize = 12.5.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold)

    /** 補足 */
    val meta = base.copy(fontSize = 11.5.sp, lineHeight = 16.sp)

    val metaCode = code(11.5.sp)

    fun code(
        size: TextUnit,
        weight: FontWeight = FontWeight.Normal,
    ): TextStyle =
        TextStyle(
            fontFamily = code,
            fontSize = size,
            lineHeight = (size.value * CODE_LINE_HEIGHT).roundToInt().sp,
            fontWeight = weight,
            lineHeightStyle = CenteredLineHeight,
        )

    private companion object {
        const val CODE_LINE_HEIGHT = 1.45f
        val CenteredLineHeight =
            LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)
    }
}

@Composable
internal fun rememberOctavoType(): OctavoType {
    val text = textFont()
    val code =
        // 太字は数とログインのコードにしか使わないため、大きい太字の書体は入れず、標準の書体を太らせる
        FontFamily(Font(Res.font.hackgen_regular, FontWeight.Normal))
    return remember(text, code) { OctavoType(text, code) }
}

internal val LocalOctavoType =
    staticCompositionLocalOf { OctavoType(TextFont(FontFamily.Default), code = FontFamily.Monospace) }
