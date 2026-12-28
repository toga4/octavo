package dev.clomie.octavo

import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.core.view.children

/** この部品か、その中にある WebView */
internal fun View.findWebView(): WebView? =
    this as? WebView ?: (this as? ViewGroup)?.children?.firstNotNullOfOrNull { it.findWebView() }

/** WebView が描き終えるまで待つ */
@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.awaitDrawing() {
    val end = System.currentTimeMillis() + DRAWING_MILLIS
    waitUntil(timeoutMillis = DRAWING_MILLIS * 2) { System.currentTimeMillis() > end }
}

private const val DRAWING_MILLIS = 1_000L
