package dev.clomie.octavo

import android.accessibilityservice.AccessibilityServiceInfo
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.platform.app.InstrumentationRegistry
import kotlin.test.assertTrue

/** 読み上げる名前。無ければ、見せている文字 */
internal val AccessibilityNodeInfo.label: String? get() = (contentDescription ?: text)?.toString()

/**
 * [labels] のどれかの名前のものが画面に出るまで待つ。2 つ以上出ていれば、先に書いた名前のものを返す。
 *
 * 文字を選んだときのメニューは、OS が別のウィンドウに出すため、Compose のテストの道具では見つからない。
 */
internal fun awaitOnScreen(vararg labels: String): AccessibilityNodeInfo {
    val end = System.currentTimeMillis() + SHOWING_MILLIS
    var nodes = visibleNodes()
    while (nodes.none { it.label in labels }) {
        assertTrue(
            System.currentTimeMillis() < end,
            "${labels.toList()} が出ない。出ているもの: ${nodes.mapNotNull { it.label }}",
        )
        Thread.sleep(POLLING_MILLIS)
        nodes = visibleNodes()
    }
    return labels.firstNotNullOf { label -> nodes.firstOrNull { it.label == label } }
}

internal fun AccessibilityNodeInfo.press() {
    // 名前は、押せるものの中の文字に付いていることがある
    val button = generateSequence(this) { it.parent }.first { it.isClickable }
    assertTrue(button.performAction(AccessibilityNodeInfo.ACTION_CLICK), "$label を押せない")
}

private fun visibleNodes(): List<AccessibilityNodeInfo> {
    val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
    // この印が無いと、OS はウィンドウの一覧を返さない
    automation.serviceInfo =
        automation.serviceInfo.apply { flags = flags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS }
    return automation.windows
        .mapNotNull { it.root }
        .flatMap { it.withDescendants() }
        .filter { it.isVisibleToUser }
}

private fun AccessibilityNodeInfo.withDescendants(): List<AccessibilityNodeInfo> =
    listOf(this) + (0..<childCount).mapNotNull { getChild(it) }.flatMap { it.withDescendants() }

private const val SHOWING_MILLIS = 10_000L
private const val POLLING_MILLIS = 100L
