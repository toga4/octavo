package dev.clomie.octavo.core.markdown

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
class DiagramClientTest {
    private val view = WebView(RuntimeEnvironment.getApplication())
    private val client = DiagramClient(onLoad = {}, onCrash = {})

    @Test
    fun givesFileOfPage() {
        val response = client.shouldInterceptRequest(view, Request(DiagramPage.URL))

        assertEquals("text/html", response.mimeType)
        assertTrue("Content-Security-Policy" in response.data.readBytes().decodeToString())
    }

    @Test
    fun refusesOthers() {
        val others = listOf("https://github.com/", "${DiagramPage.ORIGIN}/token", "file:///data/token", "content://a/b")
        for (url in others) {
            assertEquals(403, client.shouldInterceptRequest(view, Request(url)).statusCode, url)
            assertTrue(client.shouldOverrideUrlLoading(view, Request(url)), url)
        }
    }

    private class Request(
        private val address: String,
    ) : WebResourceRequest {
        override fun getUrl(): Uri = address.toUri()

        override fun isForMainFrame() = true

        override fun isRedirect() = false

        override fun hasGesture() = false

        override fun getMethod() = "GET"

        override fun getRequestHeaders(): Map<String, String> = emptyMap()
    }
}
