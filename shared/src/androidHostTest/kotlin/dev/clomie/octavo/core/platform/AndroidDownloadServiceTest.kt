package dev.clomie.octavo.core.platform

import android.app.DownloadManager
import androidx.core.net.toUri
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@RunWith(RobolectricTestRunner::class)
class AndroidDownloadServiceTest {
    private val context = RuntimeEnvironment.getApplication()
    private val service = AndroidDownloadService(context)

    @Test
    fun savesWithNameAndType() {
        val request = requestOf(service.start(URL, "octavo-0.1.0.apk"))

        assertEquals(URL.toUri(), request.uri)
        assertEquals("octavo-0.1.0.apk", request.destination.lastPathSegment)
        assertEquals("application/vnd.android.package-archive", request.mimeType)
        assertEquals(
            DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED,
            request.notificationVisibility,
        )
        // GitHub のトークンを、ファイルを置く別のホストに送らない
        assertEquals(0, request.requestHeaders.size)
    }

    @Test
    fun readsStateUntilItIsRemoved() {
        val id = service.start(URL, "a.zip")
        val request = requestOf(id)
        request.status = DownloadManager.STATUS_RUNNING
        request.bytesSoFar = 30
        request.totalSize = -1
        assertEquals(DownloadState.Running(30, total = null), service.stateOf(id))
        request.totalSize = 100
        assertEquals(DownloadState.Running(30, total = 100), service.stateOf(id))

        request.status = DownloadManager.STATUS_SUCCESSFUL
        assertEquals(DownloadState.Saved, service.stateOf(id))
        request.status = DownloadManager.STATUS_FAILED
        assertEquals(DownloadState.Failed, service.stateOf(id))

        service.cancel(id)
        assertNull(service.stateOf(id))
    }

    private fun requestOf(id: Long) =
        shadowOf(shadowOf(context.getSystemService(DownloadManager::class.java)).getRequest(id))

    private companion object {
        const val URL = "https://blob.example.com/file?sig=a%2Fb%3D"
    }
}
