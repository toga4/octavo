package dev.clomie.octavo.core.design

import androidx.compose.runtime.Composable
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState

/**
 * 「戻る」の操作で、画面を閉じる代わりに [onBack] を呼ぶ。[isEnabled] が false の間は、いつもどおり画面を閉じる。
 *
 * Compose Multiplatform にも同じ名前の関数があるが、非推奨で、[NavigationBackHandler] に替えるように書かれている。
 */
@Composable
fun BackHandler(
    onBack: () -> Unit,
    isEnabled: Boolean = true,
) = NavigationBackHandler(
    rememberNavigationEventState(NavigationEventInfo.None),
    isEnabled,
    onBackCompleted = onBack,
)
