package dev.clomie.octavo.feature.pull

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSerializable
import androidx.compose.runtime.setValue
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import dev.clomie.octavo.core.design.HeaderFrame
import dev.clomie.octavo.core.diff.DiffPlace
import dev.clomie.octavo.core.post.Writing
import kotlinx.serialization.Serializable

/** PR の画面のタブ */
enum class PullTab(
    internal val label: String,
) {
    Overview("概要"),
    Activity("アクティビティ"),
    Diff("差分"),
}

/** PR の画面のうち、見せるタブと場所 */
@Serializable
data class PullView(
    val tab: PullTab = PullTab.Overview,
    /** 差分のタブで見せる場所。見せ終えたら null に戻す */
    val place: DiffPlace? = null,
    /** 会話やリンクから移ったときの、移る前のタブ。「戻る」で、画面を閉じずに戻る */
    val origin: PullTab? = null,
) {
    /** ここから [next] へ移る */
    internal fun moveTo(next: PullView) = next.copy(origin = if (next.tab == tab) origin else tab)

    internal fun goBack() = PullView(origin ?: tab)
}

/** 見ているタブと、その移り変わり */
@Stable
internal class PullViewState(
    view: MutableState<PullView>,
) {
    var view by view
        private set

    val canGoBack: Boolean get() = view.origin != null

    fun moveTo(next: PullView) {
        view = view.moveTo(next)
    }

    /** タブを押して切り替える。「戻る」では、前のタブに戻らない */
    fun select(tab: PullTab) {
        view = PullView(tab)
    }

    fun goBack() {
        view = view.goBack()
    }

    fun placeShown() {
        view = view.copy(place = null)
    }
}

/** [initial] から始め、後から頼まれた [requested] へも移る。移ったら [onShow] を呼ぶ */
@Composable
internal fun rememberPullViewState(
    initial: PullView,
    requested: PullView?,
    onShow: () -> Unit,
): PullViewState {
    val view = rememberSerializable(stateSerializer = PullView.serializer()) { mutableStateOf(initial) }
    val state = remember(view) { PullViewState(view) }
    val currentOnShow by rememberUpdatedState(onShow)
    LaunchedEffect(state, requested) {
        if (requested == null) return@LaunchedEffect
        state.moveTo(requested)
        currentOnShow()
    }
    val onBack = state::goBack
    NavigationBackHandler(
        rememberNavigationEventState(NavigationEventInfo.None),
        state.canGoBack,
        onBackCompleted = onBack,
    )
    return state
}

/** 差分のタブの中身に渡すもの。中身は、別の機能が描く */
class DiffTab(
    /** 画面の見出しとタブ */
    val frame: HeaderFrame,
    val place: DiffPlace?,
    /** [place] を見せ終えたら呼ぶ */
    val onShowPlace: () -> Unit,
    /** 会話への入力欄。ほかのタブと共有する */
    val writing: Writing,
)
