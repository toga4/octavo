package dev.clomie.octavo

import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import androidx.core.view.children

/** この部品か、その中にある WebView */
internal fun View.findWebView(): WebView? =
    this as? WebView ?: (this as? ViewGroup)?.children?.firstNotNullOfOrNull { it.findWebView() }
