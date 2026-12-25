package dev.clomie.octavo.core.platform

import android.app.DownloadManager
import android.content.Context
import android.webkit.MimeTypeMap
import androidx.core.net.toUri
import androidx.test.core.app.ApplicationProvider
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import kotlin.test.Test
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
class DownloadsTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun savesWithNameAndType() {
        shadowOf(MimeTypeMap.getSingleton()).addExtensionMimeTypeMapping("apk", APK)

        context.saveToDownloads(URL, "octavo-0.1.0.apk")

        val downloads = shadowOf(context.getSystemService(DownloadManager::class.java))
        assertEquals(1, downloads.requestCount)
        val request = shadowOf(downloads.getRequest(0))
        assertEquals(URL.toUri(), request.uri)
        assertEquals("octavo-0.1.0.apk", request.destination.lastPathSegment)
        assertEquals(APK, request.mimeType)
        assertEquals(
            DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED,
            request.notificationVisibility,
        )
        // GitHub のトークンを、ファイルを置く別のホストに送らない
        assertEquals(emptyList(), request.requestHeaders)
    }

    private companion object {
        const val APK = "application/vnd.android.package-archive"
        const val URL = "https://blob.example.com/file?sig=a%2Fb%3D"
    }
}
