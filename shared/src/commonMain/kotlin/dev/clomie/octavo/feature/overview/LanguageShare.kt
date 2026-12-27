package dev.clomie.octavo.feature.overview

import dev.clomie.octavo.core.repository.Language
import kotlin.math.roundToInt

/** コードの中で、1 つの言語が占める割合 */
data class LanguageShare(
    val language: Language,
    /** 千分率。1 より小さい割合は並べない */
    val permille: Int,
) {
    /** 小数第 1 位までの百分率 */
    val text: String get() = "${permille / 10}.${permille % 10}%"

    companion object {
        private const val MAX_LANGUAGES = 6
        private const val PERMILLE = 1000

        /** 言語ごとの大きさを、すべての言語を足した大きさの [total] に対する割合に直す。少ない言語は 1 つにまとめる */
        fun of(
            sizes: List<Pair<Language, Long>>,
            total: Long,
        ): List<LanguageShare> {
            if (total <= 0) return emptyList()
            val shares =
                sizes
                    .map { (language, size) ->
                        LanguageShare(language, (size.toDouble() / total * PERMILLE).roundToInt())
                    }.filter { it.permille > 0 }
                    .take(MAX_LANGUAGES)
            val isCut = shares.size < sizes.size || sizes.sumOf { it.second } < total
            val rest = PERMILLE - shares.sumOf { it.permille }
            return if (isCut && rest > 0) shares + LanguageShare(Language("Other", color = null), rest) else shares
        }
    }
}
