package dev.clomie.octavo.core.design

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * アプリの配色。
 *
 * [mark] は利用者が付けた印 (選んだ行・書いたコメント・それをコピーするボタン) だけに使う。
 * [added] と [removed] は差分の色と、成功・失敗の色を兼ねる。
 * [added]・[removed]・[accent]・[done] は、OKLCH の明度を近づけ、並べても 1 つだけが浮かないようにする。
 * 彩度はそろえない。明るい配色で文字を読める明度では、緑の彩度の上限がほかの色より低く、そろえるとほかの色がくすむ。
 * [faint] は、終わったものの題名のように、読めればよい文字に使う。[subtle] では [text] と見分けにくい所で使い、背景とのコントラスト比は 4.5 を保つ。
 * [warning] は本文の警告の囲みに使う。黄色は [mark] だけに使うため、橙にする。
 * [accent] はリンクと、知らせたいものの印に使う。
 * [done] はマージした PR や閉じた Issue のように、終わったものに使う。
 * [syntax] はコードの構文の色で、利用者が選んだ [CodeTheme] で変わる。
 */
@Immutable
data class OctavoColors(
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val raised: Color,
    val line: Color,
    val text: Color,
    val subtle: Color,
    val faint: Color,
    val mark: Color,
    val onMark: Color,
    val markBackground: Color,
    val added: Color,
    val addedBackground: Color,
    val addedEmphasis: Color,
    val removed: Color,
    val removedBackground: Color,
    val removedEmphasis: Color,
    val warning: Color,
    val accent: Color,
    val done: Color,
    val syntax: SyntaxColors,
) {
    /** 押したコードの名前と同じ名前の、背景の色。黄色は [mark] だけに使うため、リンクの色を薄く塗る */
    val nameBackground: Color get() = accent.copy(alpha = NAME_ALPHA)

    /** 透けた画像の後ろの色。GitHub と同じにする。黒で描いたロゴは、画面の背景の上では読めないことがある */
    val imageBackground: Color get() = if (isDark) Color.White.copy(alpha = IMAGE_ALPHA) else Color.White

    private companion object {
        const val IMAGE_ALPHA = 0.1f
        const val NAME_ALPHA = 0.23f
    }
}

internal val DarkOctavoColors =
    OctavoColors(
        isDark = true,
        background = Color(0xFF10151B),
        surface = Color(0xFF18202A),
        raised = Color(0xFF222D39),
        line = Color(0xFF2E3B49),
        text = Color(0xFFE7ECF1),
        subtle = Color(0xFFA3B1BF),
        faint = Color(0xFF75808C),
        mark = Color(0xFFF5C84B),
        onMark = Color(0xFF1B1605),
        markBackground = Color(0xFF453A16),
        added = Color(0xFF7FDDB3),
        addedBackground = Color(0xFF12352B),
        addedEmphasis = Color(0xFF1F6650),
        removed = Color(0xFFFFA3AB),
        removedBackground = Color(0xFF43202A),
        removedEmphasis = Color(0xFF7D3344),
        warning = Color(0xFFE5A25A),
        accent = Color(0xFF9DBBFF),
        done = Color(0xFFCDB8F7),
        syntax = DarkSyntaxColors,
    )

internal val LightOctavoColors =
    OctavoColors(
        isDark = false,
        background = Color(0xFFFBFCFD),
        surface = Color(0xFFEFF3F6),
        raised = Color(0xFFE1E8EE),
        line = Color(0xFFCBD5DE),
        text = Color(0xFF141B22),
        subtle = Color(0xFF4F5E6C),
        faint = Color(0xFF687580),
        mark = Color(0xFFF5C84B),
        onMark = Color(0xFF1B1605),
        markBackground = Color(0xFFFFEFB0),
        added = Color(0xFF007D40),
        addedBackground = Color(0xFFDDF5E9),
        addedEmphasis = Color(0xFFA6E3C6),
        removed = Color(0xFFA3202F),
        removedBackground = Color(0xFFFCE3E5),
        removedEmphasis = Color(0xFFF4B4BB),
        warning = Color(0xFF8F5200),
        accent = Color(0xFF2347B5),
        done = Color(0xFF6637AD),
        syntax = LightSyntaxColors,
    )

internal val LocalOctavoColors = staticCompositionLocalOf { DarkOctavoColors }
