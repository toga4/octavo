package dev.clomie.octavo.core.design

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import dev.clomie.octavo.resources.Res
import dev.clomie.octavo.resources.noto_sans_jp
import org.jetbrains.compose.resources.Font

/**
 * テストと画面の描画では、実行する機械によって結果が変わらないように、書体を決めておく。
 * Android が日本語に使う Noto Sans で描く。英数字は、Android の Roboto より少し広い。
 */
@Composable
internal actual fun textFont(): TextFont {
    val family =
        FontFamily(
            listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold).map { weight ->
                Font(
                    Res.font.noto_sans_jp,
                    weight,
                    variationSettings = FontVariation.Settings(weight, FontStyle.Normal),
                )
            },
        )
    return remember(family) { TextFont(family) }
}
