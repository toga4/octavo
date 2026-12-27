package dev.clomie.octavo.core.label

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import kotlinx.serialization.Serializable
import kotlin.jvm.JvmInline
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** ラベルを描く 3 つの色 */
@Immutable
class LabelStyle(
    val background: Color,
    val content: Color,
    val border: Color,
)

/**
 * リポジトリで設定したラベルの色。
 *
 * [style] は、GitHub の Web と同じ計算で、背景・文字・枠の色を決める。
 */
@Immutable
@Serializable
@JvmInline
value class LabelColor private constructor(
    /** 0xRRGGBB */
    private val rgb: Int,
) {
    private val red get() = rgb shr RED_SHIFT and CHANNEL_MASK
    private val green get() = rgb shr GREEN_SHIFT and CHANNEL_MASK
    private val blue get() = rgb and CHANNEL_MASK

    /** 知覚する明るさ。0 から 1 */
    private val lightness get() = (0.2126 * red + 0.7152 * green + 0.0722 * blue) / MAX_CHANNEL

    /** 文字の無い印に塗る、元の色 */
    val solid: Color get() = base(alpha = 1f)

    fun style(isDark: Boolean): LabelStyle = if (isDark) darkStyle() else lightStyle()

    /** 元の色を薄く敷き、文字と枠は、暗い背景で読めるように明るくする */
    private fun darkStyle(): LabelStyle {
        val hsl = Hsl.of(red, green, blue)
        val brightening = max(0.0, DARK_THRESHOLD - lightness)
        val content = hsl.lighten(brightening).toColor()
        return LabelStyle(
            background = base(DARK_BACKGROUND_ALPHA),
            content = content,
            border = content.copy(alpha = DARK_BORDER_ALPHA),
        )
    }

    /** 元の色を背景にし、文字は白か黒にする。ごく明るい色だけ、暗い枠を付ける */
    private fun lightStyle(): LabelStyle {
        val border = Hsl.of(red, green, blue).lighten(-LIGHT_BORDER_DARKEN).toColor()
        val borderAlpha = (lightness - LIGHT_BORDER_THRESHOLD) * LIGHT_BORDER_GAIN
        return LabelStyle(
            background = base(alpha = 1f),
            content = if (lightness < LIGHT_THRESHOLD) Color.White else Color.Black,
            border = border.copy(alpha = borderAlpha.toFloat().coerceIn(0f, 1f)),
        )
    }

    private fun base(alpha: Float) =
        Color(red / MAX_CHANNEL.toFloat(), green / MAX_CHANNEL.toFloat(), blue / MAX_CHANNEL.toFloat(), alpha)

    companion object {
        /** GraphQL の `color`。`#` の無い 6 桁の 16 進数。ほかの形は null にする */
        fun parse(hex: String): LabelColor? {
            if (!Hex.matches(hex)) return null
            return LabelColor(hex.toInt(HEX_RADIX))
        }

        /** Issue の種類と項目の色。GitHub は名前で返すため、Web が明るい画面で使う色と合わせる。知らない名前は null にする */
        fun named(name: String): LabelColor? = Names[name]?.let(::LabelColor)

        private val Names =
            mapOf(
                "GRAY" to 0x59636e,
                "BLUE" to 0x0969da,
                "GREEN" to 0x1a7f37,
                "YELLOW" to 0x9a6700,
                "ORANGE" to 0xbc4c00,
                "RED" to 0xd1242f,
                "PINK" to 0xbf3989,
                "PURPLE" to 0x8250df,
            )

        private val Hex = Regex("[0-9a-fA-F]{6}")
        private const val HEX_RADIX = 16
        private const val RED_SHIFT = 16
        private const val GREEN_SHIFT = 8
        private const val CHANNEL_MASK = 0xff
        private const val MAX_CHANNEL = 255.0

        private const val DARK_THRESHOLD = 0.6
        private const val DARK_BACKGROUND_ALPHA = 0.18f
        private const val DARK_BORDER_ALPHA = 0.3f
        private const val LIGHT_THRESHOLD = 0.453
        private const val LIGHT_BORDER_THRESHOLD = 0.96
        private const val LIGHT_BORDER_GAIN = 100
        private const val LIGHT_BORDER_DARKEN = 0.25
    }
}

/** 色相 [hue] (0 から 360)・彩度 [saturation]・明度 [lightness] (どちらも 0 から 1) */
private class Hsl(
    val hue: Double,
    val saturation: Double,
    val lightness: Double,
) {
    /** 明度を [amount] だけ上げる。0 から 1 に収める */
    fun lighten(amount: Double) = Hsl(hue, saturation, (lightness + amount).coerceIn(0.0, 1.0))

    fun toColor(): Color {
        val chroma = (1 - abs(2 * lightness - 1)) * saturation
        val x = chroma * (1 - abs((hue / SECTOR) % 2 - 1))
        val (r, g, b) =
            when ((hue / SECTOR).toInt()) {
                0 -> Triple(chroma, x, 0.0)
                1 -> Triple(x, chroma, 0.0)
                2 -> Triple(0.0, chroma, x)
                3 -> Triple(0.0, x, chroma)
                4 -> Triple(x, 0.0, chroma)
                else -> Triple(chroma, 0.0, x)
            }
        val m = lightness - chroma / 2
        return Color((r + m).toFloat(), (g + m).toFloat(), (b + m).toFloat())
    }

    companion object {
        private const val SECTOR = 60.0

        fun of(
            red: Int,
            green: Int,
            blue: Int,
        ): Hsl {
            val r = red / 255.0
            val g = green / 255.0
            val b = blue / 255.0
            val high = max(r, max(g, b))
            val low = min(r, min(g, b))
            val delta = high - low
            val lightness = (high + low) / 2
            if (delta == 0.0) return Hsl(0.0, 0.0, lightness)
            val saturation = delta / (1 - abs(2 * lightness - 1))
            val sector =
                when (high) {
                    r -> ((g - b) / delta + 6) % 6
                    g -> (b - r) / delta + 2
                    else -> (r - g) / delta + 4
                }
            return Hsl(sector * SECTOR, saturation, lightness)
        }
    }
}
