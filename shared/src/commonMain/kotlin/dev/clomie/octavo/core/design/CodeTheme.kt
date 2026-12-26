package dev.clomie.octavo.core.design

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.isUnspecified
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import kotlinx.serialization.Serializable

/**
 * コードの配色。色の値は、それぞれのテーマの配布元にある値である。
 *
 * 設定に名前を保存するため、名前を変えない。
 */
enum class CodeTheme(
    val label: String,
    private val dark: SyntaxColors,
    /** 明るい配色。無いテーマでは null */
    private val light: SyntaxColors? = null,
) {
    Octavo("Octavo", DarkSyntaxColors, LightSyntaxColors),
    GitHub(
        "GitHub",
        dark =
            SyntaxColors(
                keyword = Color(0xFFFF7B72),
                type = Color(0xFFFFA657),
                comment = Color(0xFF9198A1),
                function = Color(0xFFD2A8FF),
                string = Color(0xFFA5D6FF),
                number = Color(0xFF79C0FF),
            ),
        light =
            SyntaxColors(
                keyword = Color(0xFFCF222E),
                type = Color(0xFF953800),
                comment = Color(0xFF59636E),
                function = Color(0xFF6639BA),
                string = Color(0xFF0A3069),
                number = Color(0xFF0550AE),
            ),
    ),
    VisualStudioCode(
        "VS Code",
        dark =
            SyntaxColors(
                keyword = Color(0xFF569CD6),
                type = Color(0xFF4EC9B0),
                comment = Color(0xFF6A9955),
                function = Color(0xFFDCDCAA),
                string = Color(0xFFCE9178),
                number = Color(0xFFB5CEA8),
            ),
        light =
            SyntaxColors(
                keyword = Color(0xFF0000FF),
                type = Color(0xFF267F99),
                comment = Color(0xFF008000),
                function = Color(0xFF795E26),
                string = Color(0xFFA31515),
                number = Color(0xFF098658),
            ),
    ),
    Catppuccin(
        "Catppuccin",
        dark =
            SyntaxColors(
                keyword = Color(0xFFCBA6F7),
                type = Color(0xFFF9E2AF),
                comment = Color(0xFF9399B2),
                function = Color(0xFF89B4FA),
                string = Color(0xFFA6E3A1),
                number = Color(0xFFFAB387),
            ),
        light =
            SyntaxColors(
                keyword = Color(0xFF8839EF),
                type = Color(0xFFDF8E1D),
                comment = Color(0xFF7C7F93),
                function = Color(0xFF1E66F5),
                string = Color(0xFF40A02B),
                number = Color(0xFFFE640B),
            ),
    ),
    TokyoNight(
        "Tokyo Night",
        dark =
            SyntaxColors(
                keyword = Color(0xFFBB9AF7),
                type = Color(0xFF0DB9D7),
                comment = Color(0xFF51597D),
                function = Color(0xFF7AA2F7),
                string = Color(0xFF9ECE6A),
                number = Color(0xFFFF9E64),
            ),
        light =
            SyntaxColors(
                keyword = Color(0xFF65359D),
                type = Color(0xFF006C86),
                comment = Color(0xFF888B94),
                function = Color(0xFF2959AA),
                string = Color(0xFF385F0D),
                number = Color(0xFF965027),
            ),
    ),
    One(
        "One",
        dark =
            SyntaxColors(
                keyword = Color(0xFFC678DD),
                type = Color(0xFFE5C07B),
                comment = Color(0xFF5C6370),
                function = Color(0xFF61AFEF),
                string = Color(0xFF98C379),
                number = Color(0xFFD19A66),
            ),
        light =
            SyntaxColors(
                keyword = Color(0xFFA626A4),
                type = Color(0xFFCB7701),
                comment = Color(0xFFA0A1A7),
                function = Color(0xFF4078F2),
                string = Color(0xFF50A14F),
                number = Color(0xFFB76B01),
            ),
    ),
    Dracula(
        "Dracula",
        dark =
            SyntaxColors(
                keyword = Color(0xFFFF79C6),
                type = Color(0xFF8BE9FD),
                comment = Color(0xFF6272A4),
                function = Color(0xFF50FA7B),
                string = Color(0xFFF1FA8C),
                number = Color(0xFFBD93F9),
            ),
    ),
    Nord(
        "Nord",
        dark =
            SyntaxColors(
                keyword = Color(0xFF81A1C1),
                type = Color(0xFF8FBCBB),
                comment = Color(0xFF4C566A),
                function = Color(0xFF88C0D0),
                string = Color(0xFFA3BE8C),
                number = Color(0xFFB48EAD),
            ),
    ),
    ;

    /**
     * [colors] の画面で使う色。明るい配色の無いテーマを明るい画面で使うときは、[Octavo] の色を返す。
     *
     * どのテーマも、コードの背景をテーマの色で塗る前提で作ってある。
     * アプリは差分と選んだ行の背景に決まった色を使うため、そのままでは読めない色がある。その色は、読める濃さに直す。
     */
    fun on(colors: OctavoColors): SyntaxColors {
        val chosen = if (colors.isDark) dark else light ?: LightSyntaxColors
        return SyntaxColors(
            chosen.keyword.readableOn(colors),
            chosen.type.readableOn(colors, isName = true),
            chosen.comment.readableOn(colors),
            chosen.function.readableOn(colors, isName = true),
            chosen.string.readableOn(colors),
            chosen.number.readableOn(colors),
        )
    }

    companion object {
        /** 暗い画面か明るい画面で選べるテーマ */
        fun choices(isDark: Boolean): List<CodeTheme> = entries.filter { isDark || it.light != null }
    }
}

/** 暗い画面と明るい画面で使うテーマ */
@Serializable
data class CodeThemes(
    val dark: CodeTheme = CodeTheme.Octavo,
    val light: CodeTheme = CodeTheme.Octavo,
) {
    fun of(isDark: Boolean): CodeTheme = if (isDark) dark else light

    fun with(
        theme: CodeTheme,
        isDark: Boolean,
    ): CodeThemes = if (isDark) copy(dark = theme) else copy(light = theme)
}

/** 2 つの色の明るさの比。WCAG の決まりで計算する */
internal fun contrast(
    a: Color,
    b: Color,
): Float {
    val (dark, light) = listOf(a.luminance(), b.luminance()).sorted()
    return (light + LUMINANCE_OFFSET) / (dark + LUMINANCE_OFFSET)
}

/** コードを描くどの背景の上でも、文字として読める。[isName] なら、押した名前に付ける背景の上でも読める */
internal fun Color.isReadableOn(
    colors: OctavoColors,
    isName: Boolean = false,
): Boolean {
    val lines = with(colors) { listOf(background, surface, addedBackground, removedBackground, markBackground) }
    val names = if (isName) listOf(colors.nameBackground.compositeOver(colors.background)) else emptyList()
    // 行の中で変わった部分の背景は、変わっていない部分の背景より文字の色に近い
    val emphasis = listOf(colors.addedEmphasis, colors.removedEmphasis)
    return (lines + names).all { contrast(this, it) >= LINE_CONTRAST } &&
        emphasis.all { contrast(this, it) >= EMPHASIS_CONTRAST }
}

/** 読めるようになるまで、暗い画面では白へ、明るい画面では黒へ少しずつ近づける。色を決めていなければ、そのまま返す */
private fun Color.readableOn(
    colors: OctavoColors,
    isName: Boolean = false,
): Color {
    if (isUnspecified) return this
    val end = if (colors.isDark) Color.White else Color.Black
    return (0..STEPS).map { lerp(this, end, it.toFloat() / STEPS) }.first { it.isReadableOn(colors, isName) }
}

private const val LUMINANCE_OFFSET = 0.05f
private const val LINE_CONTRAST = 4.5f
private const val EMPHASIS_CONTRAST = 2.9f
private const val STEPS = 50
