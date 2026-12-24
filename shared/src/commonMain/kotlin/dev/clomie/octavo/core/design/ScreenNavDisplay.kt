package dev.clomie.octavo.core.design

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavEntryDecorator
import androidx.navigation3.ui.NavDisplay

/**
 * 画面を重ねて見せる。遷移の動きは [ScreenMotion] で、どの画面にも不透明な背景を敷く。
 * 遷移の途中は 2 つの画面が重なるため、画面ごとに背景を書かせると、書き忘れた画面で下の画面が透ける。
 */
@Composable
fun <T : Any> ScreenNavDisplay(
    backStack: List<T>,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    entryDecorators: List<NavEntryDecorator<T>> = emptyList(),
    content: @Composable (T) -> Unit,
) {
    // NavDisplay は、最初に作った NavEntry を使い続ける。引数が変わっても画面を更新するために、最新の content を読む
    val currentContent by rememberUpdatedState(content)
    NavDisplay(
        backStack = backStack,
        modifier = modifier,
        onBack = onBack,
        entryDecorators = entryDecorators + rememberOpaqueDecorator(),
        transitionSpec = ScreenMotion.push(),
        popTransitionSpec = ScreenMotion.pop(),
        predictivePopTransitionSpec = ScreenMotion.predictivePop(),
        entryProvider = { key -> NavEntry(key) { currentContent(key) } },
    )
}

@Composable
private fun <T : Any> rememberOpaqueDecorator(): NavEntryDecorator<T> =
    remember {
        NavEntryDecorator { entry ->
            Box(Modifier.fillMaxSize().background(OctavoTheme.colors.background)) { entry.Content() }
        }
    }
