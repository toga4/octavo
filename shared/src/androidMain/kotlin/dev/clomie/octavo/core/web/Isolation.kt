package dev.clomie.octavo.core.web

import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import java.io.ByteArrayInputStream

/** ページに、外のサーバーと端末のファイルを読ませない */
internal fun WebSettings.isolate() {
    blockNetworkLoads = true
    allowFileAccess = false
    allowContentAccess = false
}

/** ページに渡すもの以外の読み込みへの応答 */
internal fun refusal() =
    WebResourceResponse(
        "text/plain",
        Charsets.UTF_8.name(),
        FORBIDDEN,
        "Forbidden",
        emptyMap(),
        ByteArrayInputStream(ByteArray(0)),
    )

private const val FORBIDDEN = 403
