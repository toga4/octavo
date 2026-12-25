package dev.clomie.octavo.core.task

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.seconds

/** 自分で変わり続ける内容を読み直す ViewModel */
interface Refreshable {
    /** [byUser] が false のときは、表示中の内容を残したまま、進行を見せずに読み直す */
    fun refresh(byUser: Boolean)

    /** 実行中のものがあり、時間を空けて読み直せば内容が変わる。失敗しているときは、利用者が読み直すまで GitHub に問い合わせ続けない */
    val isChangingItself: Boolean
}

/** 画面が見えたときに [onShow] を呼び、見えている間だけ [whileVisible] を動かす */
@Composable
fun RefreshEffects(
    onShow: () -> Unit,
    whileVisible: suspend () -> Unit,
) {
    val currentOnShow by rememberUpdatedState(onShow)
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { currentOnShow() }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val currentWhileVisible by rememberUpdatedState(whileVisible)
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { currentWhileVisible() }
    }
}

/** 内容が変わり続ける間、一定の間隔で読み直し続ける。止めるときは、呼び出した側がやめる */
suspend fun Refreshable.keepRefreshing() {
    while (true) {
        delay(REFRESH_INTERVAL)
        if (isChangingItself) refresh(byUser = false)
    }
}

/**
 * [isSettled] になるまで、数回 [reload] する。
 *
 * GitHub が再実行などを受け付けてから、読める内容に反映するまでには、少し間がある。
 */
suspend fun reloadUntil(
    isSettled: () -> Boolean,
    reload: suspend () -> Unit,
) {
    repeat(SETTLE_ATTEMPTS) {
        delay(SETTLE_INTERVAL)
        reload()
        if (isSettled()) return
    }
}

private val REFRESH_INTERVAL = 20.seconds
private val SETTLE_INTERVAL = 2.seconds
private const val SETTLE_ATTEMPTS = 3
