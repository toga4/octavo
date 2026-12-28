package dev.clomie.octavo.core.artifact

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** 信用できない HTML を、スクリプトも含めて動かす部品。ページには、通信も、端末とアプリの情報を読むこともさせない */
interface PageRenderer {
    /**
     * [html] のページを、[modifier] の大きさいっぱいに見せる。
     *
     * [onOpenLink] は、利用者が押したリンクの URL を受け取る。[onFail] は、ページが固まるか落ちて、続けられないときに呼ばれる。
     */
    @Composable
    fun Page(
        html: String,
        onOpenLink: (String) -> Unit,
        onFail: () -> Unit,
        modifier: Modifier,
    )
}
