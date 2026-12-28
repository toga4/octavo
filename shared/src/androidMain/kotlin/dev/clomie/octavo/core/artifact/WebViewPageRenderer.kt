package dev.clomie.octavo.core.artifact

import android.annotation.SuppressLint
import android.content.Context
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.WebViewRenderProcess
import android.webkit.WebViewRenderProcessClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import dev.clomie.octavo.core.web.isolate
import dev.clomie.octavo.core.web.refusal
import java.io.ByteArrayInputStream

/** WebView で、信用できない HTML を動かす */
object WebViewPageRenderer : PageRenderer {
    /** [PageClient] が返す制限を、端末の WebView がすべて守る */
    val isSupported: Boolean
        get() = (WebView.getCurrentWebViewPackage()?.versionName?.majorVersion() ?: 0) >= CONNECTION_ALLOWLIST_VERSION

    private fun String.majorVersion() = substringBefore('.').toIntOrNull()

    @Composable
    override fun Page(
        html: String,
        onOpenLink: (String) -> Unit,
        onFail: () -> Unit,
        modifier: Modifier,
    ) {
        val currentOnOpenLink by rememberUpdatedState(onOpenLink)
        val currentOnFail by rememberUpdatedState(onFail)
        key(html) {
            AndroidView(
                factory = { context ->
                    PageWebView(context, PageClient(html, { currentOnOpenLink(it) }, { currentOnFail() }))
                },
                modifier = modifier,
                onRelease = PageWebView::destroy,
            )
        }
    }

    /** `Connection-Allowlist` が使えるようになった Chromium の版 */
    private const val CONNECTION_ALLOWLIST_VERSION = 152
}

/** Compose からだけ作るため、XML のためのコンストラクタは無い */
@SuppressLint("ViewConstructor")
private class PageWebView(
    context: Context,
    client: PageClient,
) : WebView(context) {
    init {
        // 指定が無いと、Compose は WRAP_CONTENT で置く。WebView はそのとき、ページの高さを 0 とみなす
        layoutParams = ViewGroup.LayoutParams(MATCH_PARENT, MATCH_PARENT)
        // 保存したパスワードや住所を、ページの入力欄に勧めない
        importantForAutofill = IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        settings.run {
            runScripts()
            isolate()
            // 幅を決めていないページを、ブラウザと同じく、全体が収まる大きさで見せる
            useWideViewPort = true
            loadWithOverviewMode = true
            setSupportZoom(true)
            builtInZoomControls = true
            displayZoomControls = false
        }
        webViewClient = client
        webViewRenderProcessClient = HangingPageClient
        loadUrl(PageClient.URL)
    }

    // PageClient が返す制限の中で動く
    @SuppressLint("SetJavaScriptEnabled")
    private fun WebSettings.runScripts() {
        javaScriptEnabled = true
    }
}

/** 終わらないスクリプトで固まったページを止める。止めると、[PageClient.onRenderProcessGone] に続く */
private object HangingPageClient : WebViewRenderProcessClient() {
    override fun onRenderProcessUnresponsive(
        view: WebView,
        renderer: WebViewRenderProcess?,
    ) {
        val _ = renderer?.terminate()
    }

    override fun onRenderProcessResponsive(
        view: WebView,
        renderer: WebViewRenderProcess?,
    ) = Unit
}

/** [html] だけを制限と一緒に渡し、ほかの読み込みをすべて断る。利用者が押したリンクは [onOpenLink] に渡す */
internal class PageClient(
    private val html: String,
    private val onOpenLink: (String) -> Unit,
    private val onFail: () -> Unit,
) : WebViewClient() {
    override fun shouldInterceptRequest(
        view: WebView,
        request: WebResourceRequest,
    ): WebResourceResponse {
        if (!request.isForMainFrame || request.url.toString() != URL) return refusal()
        val body = ByteArrayInputStream(html.encodeToByteArray())
        return WebResourceResponse("text/html", Charsets.UTF_8.name(), SUCCESS, "OK", Restrictions, body)
    }

    /** ページは、別の場所へ移れない。スクリプトがひとりでにブラウザを開かないように、利用者が押したものだけを開く */
    override fun shouldOverrideUrlLoading(
        view: WebView,
        request: WebResourceRequest,
    ): Boolean {
        val url = request.url
        if (request.hasGesture() && url.scheme in WebSchemes && url.host != HOST) onOpenLink(url.toString())
        return true
    }

    /** ページは別のプロセスで動く。そのプロセスが落ちても、true を返して、アプリを続ける */
    override fun onRenderProcessGone(
        view: WebView,
        detail: RenderProcessGoneDetail,
    ): Boolean {
        onFail()
        return true
    }

    companion object {
        /** 実在しないホスト。ページを渡し損ねても、外のサーバーにつながらない */
        private const val HOST = "artifact.invalid"
        const val URL = "https://$HOST/"
        private const val SUCCESS = 200
        private val WebSchemes = setOf("http", "https")

        /**
         * ページに付ける制限。ページの中に書くと、ページが先に動かしたスクリプトには効かないため、応答のヘッダーで返す。
         *
         * `sandbox` で、ページを開くたびに別の出どころとして扱い、ほかのページと保存する場所を分ける。
         * CSP と `blockNetworkLoads` は、WebRTC と、先に接続だけを張る `preconnect` を止めない。
         * それも含めて、`Connection-Allowlist` ですべての接続を断る。この制限は、ページの中の枠にも引き継がれる。
         */
        val Restrictions =
            mapOf(
                "Content-Security-Policy" to
                    listOf(
                        "sandbox allow-scripts allow-forms allow-popups",
                        "default-src 'none'",
                        "script-src 'unsafe-inline' 'unsafe-eval' data: blob:",
                        "style-src 'unsafe-inline' data: blob:",
                        "img-src data: blob:",
                        "font-src data: blob:",
                        "media-src data: blob:",
                        "form-action 'none'",
                        "base-uri 'none'",
                    ).joinToString("; "),
                "Connection-Allowlist" to "()",
            )
    }
}
