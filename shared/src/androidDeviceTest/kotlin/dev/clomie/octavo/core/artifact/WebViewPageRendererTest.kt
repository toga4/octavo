package dev.clomie.octavo.core.artifact

import android.annotation.SuppressLint
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.viewinterop.AndroidView
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.clomie.octavo.awaitDrawing
import dev.clomie.octavo.findWebView
import dev.clomie.octavo.saveAs
import dev.clomie.octavo.takeScreen
import org.junit.runner.RunWith
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** WebView が制限を守るかは、本物の WebView でしか分からない */
@RunWith(AndroidJUnit4::class)
@OptIn(ExperimentalTestApi::class)
class WebViewPageRendererTest {
    private val opened = mutableListOf<String>()
    private var failures = 0

    /** エミュレータの WebView が古いと、ほかのテストが制限を確かめたことにならない */
    @Test
    fun runsOnSupportedWebView() {
        assertTrue(WebViewPageRenderer.isSupported, "${WebView.getCurrentWebViewPackage()?.versionName}")
    }

    /** スクリプトは動くが、保存する場所も、ほかのページと同じ出どころも持たない。見えた画面を `page.png` に残す */
    @Test
    fun runsScriptsInIsolation() =
        runComposeUiTest {
            setContent { IsolatedPage(REPORT) }

            waitForTitle(this, "null true true 3")

            awaitDrawing()
            takeScreen().saveAs("page.png")
            assertEquals(0, failures)
        }

    /**
     * どの経路でも、ページから接続できない。
     *
     * 接続を待つ側の誤りで「届かなかった」だけにならないように、同じページを制限の無い WebView でも動かし、届くことを確かめる。
     */
    @Test
    fun connectsToNothing() {
        val unproven = Routes.filterNot { (_, page) -> reaches(page) }.map { it.first }
        val leaking = Routes.filter { (_, page) -> leaks(page) }.map { it.first }

        assertEquals(emptyList<String>() to emptyList(), unproven to leaking, "(届かない経路, 漏れる経路)")
        assertEquals(0, failures, "ページが途中で止まり、接続しないことを確かめていない")
        assertEquals(emptyList(), opened)
    }

    /** 利用者が押したものだけを開き、スクリプトがひとりでに開こうとしたものは開かない */
    @Test
    fun opensPressedLink() {
        val style = """style="position:fixed;inset:0;font-size:40px""""
        val links =
            listOf(
                """<a href="https://example.com/a" $style>開く</a>""",
                """<a href="https://example.com/a" target="_blank" $style>開く</a>""",
                """<button onclick="location='https://example.com/a'" $style>開く</button>""",
            )
        for (link in links) {
            opened.clear()
            runComposeUiTest {
                val unasked = "<script>open('https://example.com/b'); location = 'https://example.com/c'</script>"
                setContent { IsolatedPage(DOCTYPE + READY + link + unasked) }
                waitForTitle(this, "ready")
                awaitDrawing()

                val _ = onNodeWithTag(PAGE).performTouchInput { click() }

                try {
                    waitUntil(timeoutMillis = TIMEOUT_MILLIS) { opened.isNotEmpty() }
                } catch (e: ComposeTimeoutException) {
                    throw AssertionError("押しても開かない: $link", e)
                }
            }
            assertEquals(listOf("https://example.com/a"), opened, link)
        }
    }

    /** 終わらないスクリプトで固まっても、アプリは動き続け、続けられないことが分かる */
    @Test
    fun stopsHangingPage() =
        runComposeUiTest {
            // 何も無い所を押しても、WebView の版によっては、固まったことに気づかない
            val button = """<button style="position:fixed;inset:0">押す</button>"""
            setContent {
                IsolatedPage("$DOCTYPE$READY$button<script>setTimeout(() => { while (true) {} }, 500)</script>")
            }
            waitForTitle(this, "ready")
            awaitDrawing()

            val _ = onNodeWithTag(PAGE).performTouchInput { click() }

            waitUntil(timeoutMillis = TIMEOUT_MILLIS) { failures > 0 }
        }

    /** 制限の無い WebView で [page] を動かすと、端末の中のサーバーに届く */
    private fun reaches(page: (LocalServer) -> String): Boolean =
        LocalServer().use { server ->
            runComposeUiTest {
                setContent { OpenPage(DOCTYPE + page(server)) }
                waitForServer(server, REACHING_MILLIS)
            }
            server.isReached
        }

    /** アプリの部品で [page] を動かしても、端末の中のサーバーに届いた */
    private fun leaks(page: (LocalServer) -> String): Boolean =
        LocalServer().use { server ->
            runComposeUiTest {
                setContent { IsolatedPage(DOCTYPE + READY + page(server)) }
                waitForTitle(this, "ready")
                waitForServer(server, LEAKING_MILLIS)
            }
            server.isReached
        }

    /** 届くか、[millis] が過ぎるまで待つ */
    private fun ComposeUiTest.waitForServer(
        server: LocalServer,
        millis: Long,
    ) {
        val end = System.currentTimeMillis() + millis
        waitUntil(timeoutMillis = millis * 2) { server.isReached || System.currentTimeMillis() > end }
    }

    @Composable
    private fun IsolatedPage(html: String) {
        root = LocalView.current
        WebViewPageRenderer.Page(
            html,
            onOpenLink = { opened += it },
            onFail = { failures++ },
            Modifier.fillMaxSize().testTag(PAGE),
        )
    }

    /** 制限の無い WebView */
    @SuppressLint("SetJavaScriptEnabled")
    @Composable
    private fun OpenPage(html: String) {
        root = LocalView.current
        AndroidView(
            factory = { context ->
                WebView(context).apply {
                    layoutParams = ViewGroup.LayoutParams(MATCH_PARENT, MATCH_PARENT)
                    settings.javaScriptEnabled = true
                    // 無いと、ページが別の場所へ移るときに、WebView が読まずにほかのアプリに渡す
                    webViewClient = WebViewClient()
                    loadDataWithBaseURL("https://artifact.invalid/", html, "text/html", "UTF-8", null)
                }
            },
            modifier = Modifier.fillMaxSize(),
            onRelease = WebView::destroy,
        )
    }

    private lateinit var root: View

    private fun waitForTitle(
        test: ComposeUiTest,
        title: String,
    ) {
        var last: String? = null
        try {
            test.waitUntil(timeoutMillis = TIMEOUT_MILLIS) {
                test.runOnUiThread { last = root.rootView.findWebView()?.title }
                last == title
            }
        } catch (e: ComposeTimeoutException) {
            throw AssertionError("題名が $title にならず、$last のままだった", e)
        }
    }

    private companion object {
        const val PAGE = "Page"
        const val TIMEOUT_MILLIS = 30_000L

        /** 制限の無い WebView で、届くのを待つ時間 */
        const val REACHING_MILLIS = 15_000L

        /** ページを動かし終えてから、漏れが無いとみなすまでの時間。届くときは、1 秒も掛からない */
        const val LEAKING_MILLIS = 3_000L

        const val DOCTYPE = "<!doctype html>"

        /** ページが動き始めたことを題名で示す。後に続くものがページを移そうとすると題名が付かないため、初めに置く */
        const val READY = "<script>document.title = 'ready'</script>"

        /** 棒グラフを描き、出どころ・保存する場所と Cookie を断られたか・棒の数を、題名に書く */
        const val REPORT =
            """<!doctype html><meta name="viewport" content="width=device-width"><h1>計測の結果</h1>
            <canvas id="chart"></canvas><script>
            const bars = [40, 90, 60];
            const paint = document.getElementById('chart').getContext('2d');
            paint.fillStyle = 'teal';
            bars.forEach((height, i) => paint.fillRect(i * 60, 100 - height, 40, height));
            const isDenied = (read) => { try { return read() == null } catch { return true } };
            document.title =
              [origin, isDenied(() => localStorage), isDenied(() => document.cookie), bars.length].join(' ');
            </script>"""

        private fun script(code: String) = "<script>$code</script>"

        /** 枠の中で [html] を動かす */
        private fun frame(html: String) = """<iframe srcdoc="${html.replace("\"", "&quot;")}"></iframe>"""

        private fun rtc(host: String) =
            script(
                "const peer = new RTCPeerConnection({ iceServers: [{ urls: 'stun:$host' }] });" +
                    "peer.createDataChannel('a');" +
                    "peer.createOffer().then((offer) => peer.setLocalDescription(offer))",
            )

        private fun preconnect(host: String) = """<link rel="preconnect" href="https://$host/">"""

        /** ページから外へつなぐ経路。https にするのは、暗号化しない通信を Android が断るためである */
        val Routes: List<Pair<String, (LocalServer) -> String>> =
            listOf(
                "fetch" to { script("fetch('https://${it.tcpHost}/', { mode: 'no-cors' })") },
                "XMLHttpRequest" to {
                    script("const r = new XMLHttpRequest(); r.open('GET', 'https://${it.tcpHost}/'); r.send()")
                },
                "WebSocket" to { script("new WebSocket('wss://${it.tcpHost}/')") },
                "EventSource" to { script("new EventSource('https://${it.tcpHost}/')") },
                "sendBeacon" to { script("navigator.sendBeacon('https://${it.tcpHost}/')") },
                "worker" to {
                    val code = "fetch(`https://${it.tcpHost}/`, { mode: `no-cors` })"
                    script("new Worker(URL.createObjectURL(new Blob(['$code'])))")
                },
                "image" to { """<img src="https://${it.tcpHost}/">""" },
                "style" to { """<link rel="stylesheet" href="https://${it.tcpHost}/">""" },
                "script" to { """<script src="https://${it.tcpHost}/"></script>""" },
                "frame" to { """<iframe src="https://${it.tcpHost}/"></iframe>""" },
                "form" to {
                    """<form id="f" method="post" action="https://${it.tcpHost}/"></form>""" +
                        script("document.getElementById('f').submit()")
                },
                "location" to { script("location = 'https://${it.tcpHost}/'") },
                "refresh" to { """<meta http-equiv="refresh" content="0;url=https://${it.tcpHost}/">""" },
                "preconnect" to { preconnect(it.tcpHost) },
                "preconnect in frame" to { frame(preconnect(it.tcpHost)) },
                "WebRTC" to { rtc(it.udpHost) },
                "WebRTC in frame" to { frame(rtc(it.udpHost)) },
            )
    }
}
