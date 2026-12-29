package dev.clomie.octavo.core.github

import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.io.IOException
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/** ログインのトークンを、アプリを閉じても残る場所に保存する */
interface TokenStore {
    /** 保存したトークンが無ければ null を返す。あるのに読めなければ [IOException] を投げる */
    suspend fun read(): String?

    /** 保存できなければ [IOException] を投げる */
    suspend fun write(token: String)

    suspend fun clear()
}

/** 利用者が頼んでいないのに、ログアウトした理由 */
enum class SignOutCause {
    /** GitHub がトークンを無効にした */
    Rejected,

    /** 端末に保存したトークンを読めない。後から読めることがある */
    Unreadable,
}

/** GitHub にログインしているかどうか */
class Session(
    private val store: TokenStore,
    /** 更新用のトークンを、新しい組に替える。GitHub が受け付けなければ null を返す */
    private val refresh: suspend (refreshToken: String) -> Credentials?,
) {
    /** このログインで読んだものの題名。別の利用者に見せないように、ログアウトすると忘れる */
    val titles = KnownTitles()

    /** このログインの利用者の名前。まだ読んでいなければ null。別の利用者の名前を残さないように、ログインが変わると忘れる */
    val viewerLogin = MutableStateFlow<String?>(null)

    private val mutex = Mutex()
    val state: StateFlow<State>
        field = MutableStateFlow<State>(State.Restoring)

    suspend fun restore() =
        change {
            try {
                readToken()?.let { saved -> State.SignedIn(Credentials.decode(saved)) } ?: State.SignedOut()
            } catch (_: IOException) {
                State.SignedOut(SignOutCause.Unreadable)
            }
        }

    /** 端末の鍵の保管庫は、一時的に使えないことがある。少し待って読み直す */
    private suspend fun readToken(): String? {
        for (wait in READ_INTERVALS) {
            try {
                return store.read()
            } catch (_: IOException) {
                delay(wait)
            }
        }
        return store.read()
    }

    suspend fun signIn(credentials: Credentials) =
        change {
            store.write(credentials.encode())
            State.SignedIn(credentials)
        }

    /**
     * GitHub が [token] を拒んだときに、代わりに使うトークンを返す。無ければ null を返す。
     *
     * トークンは数時間で期限が切れる。更新用のトークンは 1 回だけ使えるため、同時に拒まれた要求があっても、更新は 1 回にする。
     */
    suspend fun renew(token: String): String? =
        withContext(NonCancellable) {
            mutex.withLock {
                val current = state.value as? State.SignedIn ?: return@withLock null
                if (current.token != token) return@withLock current.token
                val renewed = current.credentials.refreshToken?.let { refresh(it) } ?: return@withLock null
                state.value = State.SignedIn(renewed, current.needsScopes, current.extraScope)
                try {
                    store.write(renewed.encode())
                } catch (_: IOException) {
                    // 前の組はもう使えないため、アプリを開いている間だけでも、新しい組を使う
                }
                renewed.token
            }
        }

    suspend fun signOut() =
        change {
            store.clear()
            State.SignedOut()
        }

    /**
     * 権限を足すためにログインし直すように、利用者に頼む。終わるまで待ち、ログインし直さなければ false を返す。
     *
     * [extra] は、普段のログインで頼む許可のほかに要るものである。
     */
    suspend fun addScopes(extra: String? = null): Boolean {
        val before = state.value as? State.SignedIn ?: return false
        change { if (it === before) State.SignedIn(before.credentials, needsScopes = true, extra) else it }
        val after = state.first { it !is State.SignedIn || !it.needsScopes }
        return after is State.SignedIn && after.token != before.token
    }

    /** 権限を足さずに、今のログインを続ける */
    suspend fun keepScopes() = change { if (it is State.SignedIn) State.SignedIn(it.credentials) else it }

    /** GitHub が [token] を無効にしたときにログアウトする。その間に別のトークンでログインしていれば、何もしない */
    suspend fun expire(token: String) =
        change { current ->
            if (current is State.SignedIn && current.token == token) {
                store.clear()
                State.SignedOut(SignOutCause.Rejected)
            } else {
                current
            }
        }

    /** 途中で取り消されても最後まで進め、保存した値と [state] をそろえる */
    private suspend fun change(block: suspend (State) -> State) =
        withContext(NonCancellable) {
            mutex.withLock {
                val next = block(state.value)
                if (next is State.SignedOut) titles.clear()
                viewerLogin.value = null
                state.value = next
            }
        }

    sealed interface State {
        data object Restoring : State

        data class SignedOut(
            /** 利用者がログアウトしたか、まだログインしていなければ null */
            val cause: SignOutCause? = null,
        ) : State

        // data class にすると toString がトークンを含み、ログに出るおそれがある
        class SignedIn(
            internal val credentials: Credentials,
            /** 権限を足すために、ログインし直すのを待っている */
            val needsScopes: Boolean = false,
            /** 普段のログインで頼む許可のほかに、足すもの */
            val extraScope: String? = null,
        ) : State {
            internal val token get() = credentials.token
        }
    }

    private companion object {
        val READ_INTERVALS = listOf(500.milliseconds, 1.seconds)
    }
}
