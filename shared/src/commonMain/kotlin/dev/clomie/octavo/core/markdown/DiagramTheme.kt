package dev.clomie.octavo.core.markdown

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import dev.clomie.octavo.core.design.OctavoColors

/** Mermaid の `base` の配色に渡す値。名前は、Mermaid の `themeVariables` に合わせる */
internal fun OctavoColors.toDiagramTheme(): Map<String, String> =
    buildMap {
        put("darkMode", isDark.toString())
        put("fontSize", "14px")
        // 箱と文字
        put("background", background)
        put("mainBkg", raised)
        put("primaryColor", raised)
        put("primaryTextColor", text)
        put("primaryBorderColor", subtle)
        put("secondaryColor", surface)
        put("tertiaryColor", surface)
        put("textColor", text)
        put("lineColor", subtle)
        put("edgeLabelBackground", surface)
        put("clusterBkg", surface)
        put("clusterBorder", line)
        // Mermaid の既定は黄色で、利用者が付けた印と紛らわしい
        put("noteBkgColor", surface)
        put("noteTextColor", text)
        put("noteBorderColor", line)
        // 円グラフ・ブランチ・マインドマップのように、並ぶものを色で見分ける図
        val series = listOf(keyword, added, type, removed, warning, subtle)
        repeat(PIE_COLORS) { put("pie${it + 1}", series[it % series.size]) }
        put("pieSectionTextColor", background)
        put("pieStrokeColor", background)
        put("pieOuterStrokeColor", line)
        put("pieOpacity", "1")
        repeat(BRANCH_COLORS) {
            put("git$it", series[it % series.size])
            put("gitBranchLabel$it", background)
        }
        repeat(SCALE_COLORS) {
            put("cScale$it", series[it % series.size])
            put("cScaleLabel$it", background)
        }
    }

private fun MutableMap<String, String>.put(
    name: String,
    color: Color,
) = set(name, "#" + (color.toArgb() and RGB_MASK).toString(radix = 16).padStart(6, '0'))

private const val PIE_COLORS = 12
private const val BRANCH_COLORS = 8
private const val SCALE_COLORS = 12
private const val RGB_MASK = 0xFFFFFF
