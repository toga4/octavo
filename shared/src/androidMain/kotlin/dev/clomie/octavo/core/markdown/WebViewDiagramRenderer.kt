package dev.clomie.octavo.core.markdown

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebMessage
import android.webkit.WebMessagePort
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import dev.clomie.octavo.core.design.Zoomable
import dev.clomie.octavo.core.design.tapZoom
import kotlinx.coroutines.runBlocking
import java.io.ByteArrayInputStream
import kotlin.math.roundToInt

/** WebView で図を描く */
object WebViewDiagramRenderer : DiagramRenderer {
    @Composable
    override fun Diagram(
        request: DiagramRequest,
        isZoomable: Boolean,
        onResult: (DiagramResult) -> Unit,
        modifier: Modifier,
    ) {
        val currentOnResult by rememberUpdatedState(onResult)
        key(request, isZoomable) {
            val zoom = remember { WebViewZoom() }
            AndroidView(
                factory = { context ->
                    DiagramWebView(context, request, isZoomable) { currentOnResult(it) }.also { zoom.view = it }
                },
                modifier = if (isZoomable) modifier.tapZoom(zoom) else modifier,
                onRelease = DiagramWebView::destroy,
            )
        }
    }
}

/** WebView のページの拡大。2 本の指での拡大は、WebView が受け持つ */
private class WebViewZoom : Zoomable {
    var view: DiagramWebView? = null

    override val scale: Float get() = view?.pageScale ?: 1f

    override fun zoomTo(
        target: Float,
        position: Offset,
        size: IntSize,
    ) {
        view?.zoomTo(target.coerceIn(1f, DiagramWebView.MAX_SCALE), position)
    }
}

/**
 * 図を 1 つ描く WebView。
 *
 * 図の文は信用できないため、[DiagramPage] のファイルのほかは何も読ませず、アプリの機能も渡さない。
 * Compose からだけ作るため、XML のためのコンストラクタは無い。
 */
@SuppressLint("ViewConstructor")
private class DiagramWebView(
    context: Context,
    request: DiagramRequest,
    isZoomable: Boolean,
    private val onResult: (DiagramResult) -> Unit,
) : WebView(context) {
    private var isDone = false
    private val giveUp = Runnable { finish(DiagramResult.Failed) }

    init {
        // 指定が無いと、Compose は WRAP_CONTENT で置く。WebView はそのとき、ページの高さを 0 とみなし、図が見えない
        layoutParams = ViewGroup.LayoutParams(MATCH_PARENT, MATCH_PARENT)
        setBackgroundColor(Color.TRANSPARENT)
        isFocusable = isZoomable
        isVerticalScrollBarEnabled = isZoomable
        isHorizontalScrollBarEnabled = isZoomable
        settings.run {
            enableMermaid()
            blockNetworkLoads = true
            allowFileAccess = false
            allowContentAccess = false
            // 端末の文字の大きさの設定で、図の箱から文字があふれないようにする
            textZoom = NORMAL_ZOOM
            setSupportZoom(isZoomable)
            builtInZoomControls = isZoomable
            displayZoomControls = false
        }
        webViewClient =
            DiagramClient(
                onLoad = { send(request.toMessage()) },
                onCrash = { finish(DiagramResult.Failed) },
            )
        val _ = postDelayed(giveUp, TIMEOUT_MILLIS)
        loadUrl(DiagramPage.URL)
    }

    // Mermaid は JavaScript で動く。ページの CSP は、アプリに入れたスクリプトだけを許す
    @SuppressLint("SetJavaScriptEnabled")
    private fun WebSettings.enableMermaid() {
        javaScriptEnabled = true
    }

    /**
     * 全体が収まる大きさを 1 とした倍率。
     *
     * Android が代わりに勧める `onScaleChanged` は、倍率が変わった後で届くため、続けて変えている途中の倍率が分からない。
     */
    @Suppress("DEPRECATION")
    val pageScale: Float get() = scale / resources.displayMetrics.density

    /** 枠の中の [position] にある点を動かさずに、倍率を [target] にする */
    fun zoomTo(
        target: Float,
        position: Offset,
    ) {
        val factor = target / pageScale
        val x = ((scrollX + position.x) * factor - position.x).roundToInt()
        val y = ((scrollY + position.y) * factor - position.y).roundToInt()
        // WebView は、枠の中央にある点を動かさずに倍率を変える
        zoomBy(factor)
        scrollTo(
            x.coerceIn(0, (computeHorizontalScrollRange() - computeHorizontalScrollExtent()).coerceAtLeast(0)),
            y.coerceIn(0, (computeVerticalScrollRange() - computeVerticalScrollExtent()).coerceAtLeast(0)),
        )
    }

    private fun send(message: String) {
        val (port, pagePort) = createWebMessageChannel()
        port.setWebMessageCallback(
            object : WebMessagePort.WebMessageCallback() {
                override fun onMessage(
                    port: WebMessagePort,
                    message: WebMessage?,
                ) = finish(DiagramResult.of(message?.data))
            },
        )
        postWebMessage(WebMessage(message, arrayOf(pagePort)), DiagramPage.ORIGIN.toUri())
    }

    private fun finish(result: DiagramResult) {
        if (isDone) return
        isDone = true
        val _ = removeCallbacks(giveUp)
        onResult(result)
    }

    override fun destroy() {
        isDone = true
        val _ = removeCallbacks(giveUp)
        super.destroy()
    }

    companion object {
        /** `index.html` の `maximum-scale` と同じ値 */
        const val MAX_SCALE = 10f
        private const val NORMAL_ZOOM = 100

        /** 図が大きすぎて描き終わらないときに、元の文を見せるまでの時間 */
        private const val TIMEOUT_MILLIS = 15_000L
    }
}

/** [DiagramPage] のファイルだけを渡し、ほかの読み込みと画面の移動をすべて断る */
internal class DiagramClient(
    private val onLoad: () -> Unit,
    private val onCrash: () -> Unit,
) : WebViewClient() {
    private var isLoaded = false

    override fun shouldInterceptRequest(
        view: WebView,
        request: WebResourceRequest,
    ): WebResourceResponse {
        val file = DiagramPage.fileOf(request.url.toString()) ?: return refusal()
        // WebView は、この関数を通信用のスレッドで呼ぶ
        val body = runBlocking { file.read() }
        return WebResourceResponse(file.contentType, Charsets.UTF_8.name(), ByteArrayInputStream(body))
    }

    private fun refusal() =
        WebResourceResponse(
            "text/plain",
            Charsets.UTF_8.name(),
            FORBIDDEN,
            "Forbidden",
            emptyMap(),
            ByteArrayInputStream(ByteArray(0)),
        )

    override fun shouldOverrideUrlLoading(
        view: WebView,
        request: WebResourceRequest,
    ): Boolean = true

    override fun onPageFinished(
        view: WebView,
        url: String?,
    ) {
        if (isLoaded) return
        isLoaded = true
        onLoad()
    }

    /** 描く処理は別のプロセスで動く。巨大な図でそのプロセスが落ちても、true を返して、アプリを続ける */
    override fun onRenderProcessGone(
        view: WebView,
        detail: RenderProcessGoneDetail,
    ): Boolean {
        onCrash()
        return true
    }

    private companion object {
        const val FORBIDDEN = 403
    }
}
