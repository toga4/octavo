package dev.clomie.octavo.core.code

import androidx.compose.foundation.text.contextmenu.data.TextContextMenuSeparator
import androidx.compose.foundation.text.contextmenu.provider.LocalTextContextMenuDropdownProvider
import androidx.compose.foundation.text.contextmenu.provider.LocalTextContextMenuToolbarProvider
import androidx.compose.foundation.text.contextmenu.provider.TextContextMenuDataProvider
import androidx.compose.foundation.text.contextmenu.provider.TextContextMenuProvider
import androidx.compose.foundation.text.selection.SelectionState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.rightClick
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.waitForCondition
import kotlinx.coroutines.awaitCancellation
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/** 文字を選んだときのメニューに、共有する項目と、リポジトリの中を探す項目が並ぶことを、JVM と Android の両方で確かめる */
@OptIn(ExperimentalTestApi::class)
abstract class SelectionMenuTest {
    protected val menu = FakeMenu()

    @Test
    fun offersShareAndSearch() =
        runComposeUiTest {
            showCode(onSearch = {})

            openMenu()

            waitForCondition { SearchInRepository in menu.keys }
            assertEquals(listOf(ShareText, SearchInRepository), menu.keys.takeLast(2))
        }

    /** リポジトリの外の画面には、探す場所が無い */
    @Test
    fun offersNoSearchOutsideOfRepository() =
        runComposeUiTest {
            showCode(onSearch = null)

            openMenu()

            waitForCondition { ShareText in menu.keys }
            assertFalse(SearchInRepository in menu.keys)
        }

    /** 指の長押しで出る拡大鏡は、Robolectric では画面を閉じるときに落ちる。項目の集め方が同じ、マウスのメニューで確かめる */
    private fun ComposeUiTest.openMenu() {
        onNodeWithText("main").performMouseInput {
            doubleClick()
            rightClick()
        }
    }

    private fun ComposeUiTest.showCode(onSearch: ((String) -> Unit)?) =
        setMenuContent(onSearch) {
            TextSelectionArea(remember { SelectionState() }, onCopy = {}) { Text("main") }
        }

    protected fun ComposeUiTest.setMenuContent(
        onSearch: ((String) -> Unit)?,
        content: @Composable () -> Unit,
    ) = setContent {
        CompositionLocalProvider(
            LocalCodeSearch provides onSearch,
            LocalTextShare provides {},
            LocalTextContextMenuDropdownProvider provides menu,
            LocalTextContextMenuToolbarProvider provides menu,
        ) {
            OctavoTheme(content = content)
        }
    }

    /** 見せる代わりに、並べる項目を覚えておくメニュー */
    protected class FakeMenu : TextContextMenuProvider {
        private var shown by mutableStateOf<TextContextMenuDataProvider?>(null)
        val keys: List<Any>
            get() =
                shown
                    ?.data()
                    ?.components
                    .orEmpty()
                    .filter { it != TextContextMenuSeparator }
                    .map { it.key }

        override suspend fun showTextContextMenu(dataProvider: TextContextMenuDataProvider) {
            shown = dataProvider
            awaitCancellation()
        }
    }
}
