package dev.clomie.octavo.core.artifact

import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebView
import androidx.core.net.toUri
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
class PageClientTest {
    private val opened = mutableListOf<String>()
    private val view = WebView(RuntimeEnvironment.getApplication())
    private val client = PageClient("<p>結果</p>", onOpenLink = { opened += it }, onFail = {})

    @Test
    fun givesPageWithRestrictions() {
        val response = client.shouldInterceptRequest(view, Request(PageClient.URL))

        assertEquals("<p>結果</p>", response.data.readBytes().decodeToString())
        assertEquals("()", response.responseHeaders["Connection-Allowlist"])
        assertTrue(response.responseHeaders.getValue("Content-Security-Policy").startsWith("sandbox allow-scripts "))
    }

    @Test
    fun refusesOthers() {
        val others =
            listOf("https://github.com/", "${PageClient.URL}data.json", "file:///data/token", "content://a/b")
                .map(::Request) + Request(PageClient.URL, isMain = false)

        others.forEach { assertEquals(403, client.shouldInterceptRequest(view, it).statusCode, "${it.url}") }
    }

    @Test
    fun opensOnlyPressedWebLinks() {
        val requests =
            listOf(
                Request("https://example.com/a", isPressed = true),
                Request("https://example.com/b"),
                Request("${PageClient.URL}c", isPressed = true),
                Request("intent://d#Intent;end", isPressed = true),
            )

        requests.forEach { assertTrue(client.shouldOverrideUrlLoading(view, it), "${it.url}") }

        assertEquals(listOf("https://example.com/a"), opened)
    }

    private class Request(
        private val address: String,
        private val isMain: Boolean = true,
        private val isPressed: Boolean = false,
    ) : WebResourceRequest {
        override fun getUrl(): Uri = address.toUri()

        override fun isForMainFrame() = isMain

        override fun isRedirect() = false

        override fun hasGesture() = isPressed

        override fun getMethod() = "GET"

        override fun getRequestHeaders(): Map<String, String> = emptyMap()
    }
}
