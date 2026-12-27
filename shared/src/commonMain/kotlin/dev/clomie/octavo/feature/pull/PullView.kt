package dev.clomie.octavo.feature.pull

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSerializable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import dev.clomie.octavo.core.design.CollapsingHeaderState
import dev.clomie.octavo.core.design.HeaderShape
import dev.clomie.octavo.core.design.TabPagerState
import dev.clomie.octavo.core.design.rememberTabPagerState
import dev.clomie.octavo.core.diff.DiffPlace
import dev.clomie.octavo.core.find.FindAction
import dev.clomie.octavo.core.find.FindControl
import dev.clomie.octavo.core.find.HeaderFrame
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.post.Writing
import kotlinx.coroutines.flow.drop
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.nullable

/** PR の画面のタブ。この順に並べる */
enum class PullTab(
    internal val label: String,
) {
    Overview("Overview"),
    Diff("Files changed"),
    Activity("Activity"),
}

/** PR の画面のうち、見せるタブと場所 */
@Serializable
data class PullView(
    val tab: PullTab = PullTab.Overview,
    /** 差分のタブで見せる場所 */
    val place: DiffPlace? = null,
)

/** 会話やリンクから、[from] のタブを離れて [to] へ移ったこと */
@Serializable
internal data class PullMove(
    val from: PullTab,
    val to: PullTab,
)

/** 見ているタブと、その移り変わり */
@Stable
internal class PullViewState(
    val tabs: TabPagerState<PullTab>,
    place: MutableState<DiffPlace?>,
    move: MutableState<PullMove?>,
) {
    /** 差分のタブで見せる場所。見せ終えたら null に戻す */
    var place by place
        private set
    private var move by move

    /** 行へのコメントを書いている間の見出しの形。差分のタブが決める */
    private var diffShape by mutableStateOf(HeaderShape.Whole)

    /** タブの中身を探す操作。中身を見せている間だけある */
    private val finds = mutableStateMapOf<PullTab, FindControl>()

    /** 今のタブの中を探す操作。探せなければ null */
    val find: FindControl? get() = finds[tabs.target]

    /** 「戻る」で、画面を閉じずに、移る前のタブに戻る */
    val canGoBack: Boolean get() = move?.to == tabs.target

    fun moveTo(next: PullView) {
        if (next.tab != tabs.target) move = PullMove(tabs.target, next.tab)
        place = next.place
        tabs.select(next.tab)
    }

    fun goBack() {
        move?.let { tabs.select(it.from) }
        forgetMove()
    }

    /** 利用者がタブを押すかスライドして移ったら、その後で同じタブに来ても、「戻る」で前のタブに戻らない */
    suspend fun followUser() = snapshotFlow { tabs.settled }.drop(1).collect { if (it != move?.to) forgetMove() }

    /** タブを替えたら、検索を閉じる */
    suspend fun closeFinds() =
        snapshotFlow { tabs.target }.drop(1).collect {
            finds.values.filter { find -> find.finding.isOpen }.forEach { find -> find.onFind(FindAction.Close) }
        }

    /** 今の見出しの形。会話への入力欄は、どのタブでも開いている */
    fun shapeWith(writing: Writing): HeaderShape =
        when {
            writing.to != null -> HeaderShape.Tabs
            tabs.target == PullTab.Diff && diffShape != HeaderShape.Whole -> diffShape
            find?.finding?.isOpen == true -> HeaderShape.Bar
            else -> HeaderShape.Whole
        }

    fun diffTab(
        header: CollapsingHeaderState,
        writing: Writing,
        actions: MarkdownActions,
    ): DiffTab {
        val place = place
        return DiffTab(
            frame = { shape, find, content ->
                DisposableEffect(shape) {
                    diffShape = shape
                    onDispose { diffShape = HeaderShape.Whole }
                }
                HoldFind(PullTab.Diff, find)
                content()
            },
            place,
            onShowPlace = {
                // 指で送ったときと同じ形にして、見せる場所を広く取る
                if (place?.position != null) header.foldHeading()
                placeShown()
            },
            writing,
            actions,
        )
    }

    /** [tab] の中身を見せている間、上のバーで [find] を使えるようにする */
    @Composable
    private fun HoldFind(
        tab: PullTab,
        find: FindControl?,
    ) = DisposableEffect(tab, find) {
        if (find != null) finds[tab] = find
        onDispose { finds.remove(tab) }
    }

    private fun placeShown() {
        place = null
    }

    private fun forgetMove() {
        move = null
        place = null
    }
}

/** [initial] から始め、後から頼まれた [requested] へも移る。移ったら [onShow] を呼ぶ */
@Composable
internal fun rememberPullViewState(
    initial: PullView,
    requested: PullView?,
    onShow: () -> Unit,
): PullViewState {
    val tabs = rememberTabPagerState(PullTab.entries, initial.tab)
    val place =
        rememberSerializable(stateSerializer = DiffPlace.serializer().nullable) { mutableStateOf(initial.place) }
    val move =
        rememberSerializable(stateSerializer = PullMove.serializer().nullable) { mutableStateOf<PullMove?>(null) }
    val state = remember(tabs, place, move) { PullViewState(tabs, place, move) }
    LaunchedEffect(state) { state.followUser() }
    LaunchedEffect(state) { state.closeFinds() }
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
    /** 中身を囲み、行へのコメントを書いている間の、見出しの形を伝える */
    val frame: HeaderFrame,
    val place: DiffPlace?,
    /** [place] を見せ終えたら呼ぶ */
    val onShowPlace: () -> Unit,
    /** 会話への入力欄と、会話の文でできる操作。ほかのタブと共有する */
    val writing: Writing,
    val talkActions: MarkdownActions,
)
