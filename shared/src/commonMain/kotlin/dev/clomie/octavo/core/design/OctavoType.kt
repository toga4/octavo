package dev.clomie.octavo.core.design

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import dev.clomie.octavo.resources.Res
import dev.clomie.octavo.resources.ibm_plex_sans_jp_medium
import dev.clomie.octavo.resources.ibm_plex_sans_jp_regular
import dev.clomie.octavo.resources.ibm_plex_sans_jp_semibold
import dev.clomie.octavo.resources.m_plus_1_code
import org.jetbrains.compose.resources.Font
import kotlin.math.roundToInt

/** 文字の大きさと書体。文章は IBM Plex Sans JP、コードと数は M PLUS 1 Code で書く */
@Immutable
class OctavoType(
    ui: FontFamily,
    private val code: FontFamily,
) {
    private val base = TextStyle(fontFamily = ui, lineHeightStyle = CenteredLineHeight)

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
            LineHeightStyle(alignment = LineHeightStyle.Alignment.Center, trim = LineHeightStyle.Trim.None)
    }
}

@Composable
internal fun rememberOctavoType(): OctavoType {
    val ui =
        FontFamily(
            Font(Res.font.ibm_plex_sans_jp_regular, FontWeight.Normal),
            Font(Res.font.ibm_plex_sans_jp_medium, FontWeight.Medium),
            Font(Res.font.ibm_plex_sans_jp_semibold, FontWeight.SemiBold),
        )
    val code =
        FontFamily(
            listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold).map { weight ->
                Font(
                    Res.font.m_plus_1_code,
                    weight,
                    variationSettings = FontVariation.Settings(weight, FontStyle.Normal),
                )
            },
        )
    return remember(ui, code) { OctavoType(ui, code) }
}

internal val LocalOctavoType =
    staticCompositionLocalOf { OctavoType(ui = FontFamily.Default, code = FontFamily.Monospace) }
