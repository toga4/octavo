package dev.clomie.octavo

import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import androidx.core.view.children
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** この部品か、その中にある WebView */
internal fun View.findWebView(): WebView? =
    this as? WebView ?: (this as? ViewGroup)?.children?.firstNotNullOfOrNull { it.findWebView() }

/** WebView が描き終えるまで待つ。テストの中でそのまま `delay` を呼ぶと、時間が過ぎるのを待たずに進む */
internal suspend fun awaitDrawing() = withContext(Dispatchers.Default) { delay(DRAWING_MILLIS) }

private const val DRAWING_MILLIS = 1_000L
