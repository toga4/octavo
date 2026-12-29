package dev.clomie.octavo.core.platform

import android.content.Intent
import androidx.core.net.toUri
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowToast
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@RunWith(RobolectricTestRunner::class)
class AndroidPlatformTest {
    private val context = RuntimeEnvironment.getApplication()

    /** 本文のメールアドレスのリンクを、ブラウザを指定して開くと、受け取るアプリが無くて落ちる */
    @Test
    fun opensMailWithoutBrowser() {
        AndroidPlatform(context).openInBrowser("mailto:hana@example.com")

        val intent = shadowOf(context).nextStartedActivity
        assertEquals(Intent.ACTION_SENDTO, intent.action)
        assertEquals("mailto:hana@example.com".toUri(), intent.data)
        assertNull(intent.`package`)
    }

    /** ブラウザで開けないリンクは、ほかのアプリに渡さずに、開けないことを伝える */
    @Test
    fun refusesLinksOutsideWeb() {
        for (url in listOf("file:///sdcard/a.html", "content://com.example/a", "javascript:alert(1)", "a")) {
            ShadowToast.reset()

            AndroidPlatform(context).openInBrowser(url)

            assertNull(shadowOf(context).nextStartedActivity, url)
            assertEquals("Can't open this link", ShadowToast.getTextOfLatestToast(), url)
        }
    }

    /** 送るのは URL だけにし、題名は共有シートにだけ見せる */
    @Test
    fun sharesUrl() {
        AndroidPlatform(context).share(SharedLink("https://github.com/toga4/octavo/pull/42", "行を直す #42"))

        val chooser = shadowOf(context).nextStartedActivity
        val sent = chooser.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        assertEquals(Intent.ACTION_SEND, sent?.action)
        assertEquals("https://github.com/toga4/octavo/pull/42", sent?.getStringExtra(Intent.EXTRA_TEXT))
        assertEquals("行を直す #42", sent?.getStringExtra(Intent.EXTRA_TITLE))
    }
}
