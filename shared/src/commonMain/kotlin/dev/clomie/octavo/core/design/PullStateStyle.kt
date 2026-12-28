package dev.clomie.octavo.core.design

import androidx.compose.ui.graphics.Color
import dev.clomie.octavo.core.github.PullState

/** PR の状態を示すアイコン。GitHub と同じ形で、概要のバッジと一覧の行が同じものを使う */
val PullState.glyph: Glyph
    get() =
        when (this) {
            PullState.Draft -> Glyph.Draft
            PullState.Open -> Glyph.Open
            PullState.Merged -> Glyph.Merge
            PullState.Closed -> Glyph.PullClosed
        }

/** 画面の背景の上に、アイコンを描く色 */
fun PullState.color(colors: OctavoColors): Color =
    when (this) {
        PullState.Draft -> colors.subtle
        PullState.Open -> colors.added
        PullState.Merged -> colors.done
        PullState.Closed -> colors.removed
    }

/** バッジの背景の色。Draft だけは、文字の色との差を保つために、背景の上の色より暗い */
fun PullState.badgeColor(colors: OctavoColors): Color =
    when (this) {
        PullState.Draft -> colors.line
        else -> color(colors)
    }
