package dev.clomie.octavo

import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.unit.dp

/**
 * アプリを、Robolectric の端末と同じ大きさで見せる。
 *
 * JVM のテストの画面は大きい。
 * そのまま使うと、送らないと見えない部品を押すテストが、手元では成功し、CI の Android で失敗する。
 */
@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.showApp(container: AppContainer) = setContent { App(container, Modifier.size(320.dp, 470.dp)) }
