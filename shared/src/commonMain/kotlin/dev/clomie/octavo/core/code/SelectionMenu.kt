package dev.clomie.octavo.core.code

import androidx.compose.foundation.text.contextmenu.builder.TextContextMenuBuilderScope
import androidx.compose.foundation.text.contextmenu.modifier.appendTextContextMenuComponents
import androidx.compose.foundation.text.contextmenu.modifier.filterTextContextMenuComponents
import androidx.compose.foundation.text.selection.SelectionState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier

/**
 * 選んだコードを、今いるリポジトリの中から探す操作。リポジトリの外の画面では null にする。
 *
 * コードは、差分・ファイル・本文の Markdown のように、いろいろな画面の奥に並ぶ。どこで選んでも同じメニューを出すため、引数で渡さない。
 */
internal val LocalCodeSearch = staticCompositionLocalOf<((String) -> Unit)?> { null }

/** 選んだ文字を、ほかのアプリに送る操作。[LocalCodeSearch] と同じ理由で、引数では渡さない */
internal val LocalTextShare = staticCompositionLocalOf<((String) -> Unit)?> { null }

/**
 * 文字を選んだときのメニューに、「コピー」などと並べて、選んだ文字を共有する項目と、参照元やリポジトリの中を探す項目を足す。
 *
 * 選べる範囲が入れ子になると、Compose は、選んだ範囲の後に、外側の範囲の「すべて選択」なども並べる。
 * どの範囲を選んだのか分からなくなるため、[selection] の範囲の項目だけを残す。
 */
@Composable
internal fun Modifier.addsToSelectionMenu(
    selection: SelectionState,
    /** 選んだ名前の定義と参照元を見せる。見せる画面が無ければ null */
    onFindReferences: ((PlacedName) -> Unit)?,
): Modifier {
    val onSearch = LocalCodeSearch.current
    val onShare = LocalTextShare.current
    val end = remember(selection) { EndOfArea() }
    return appendTextContextMenuComponents {
        val name = selection.placedName
        if (onFindReferences != null && name != null) {
            addItem(FindReferences, "Find references") { onFindReferences(name) }
        }
        if (onShare != null && selection.hasSelectedText) {
            addItem(ShareText, "Share") {
                onShare(selection.sourceText)
                // コピーした後と同じく、選択を残さない
                selection.clear()
            }
        }
        if (onSearch != null && selection.hasSelectedText) {
            addItem(SearchInRepository, "Search in repository") { onSearch(selection.sourceText) }
        }
        end.isPassed = false
        addItem(end, label = "", onClick = {})
    }.filterTextContextMenuComponents {
        if (it.key == end) end.isPassed = true
        !end.isPassed
    }
}

/** メニューの項目を見分ける印 */
internal data object SearchInRepository

internal data object FindReferences

internal data object ShareText

/** 1 つの範囲の項目の終わりに置く、見せない項目の印。Compose は、項目を並べ終えてから、内側の範囲のものから順に、残すかを尋ねる */
private class EndOfArea {
    var isPassed = false
}

/** 選択のメニューに項目を足す。押すと、メニューを閉じて [onClick] を呼ぶ。Compose は、この関数をプラットフォームごとに分けている */
internal expect fun TextContextMenuBuilderScope.addItem(
    key: Any,
    label: String,
    onClick: () -> Unit,
)
