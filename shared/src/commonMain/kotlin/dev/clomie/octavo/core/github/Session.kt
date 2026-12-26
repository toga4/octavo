package dev.clomie.octavo.core.github

import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.io.IOException
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/** アクセストークンを、アプリを閉じても残る場所に保存する */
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
) {
    private val mutex = Mutex()
    private val mutableState = MutableStateFlow<State>(State.Restoring)
    val state: StateFlow<State> = mutableState.asStateFlow()

    suspend fun restore() =
        change {
            try {
                readToken()?.let(State::SignedIn) ?: State.SignedOut()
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

    suspend fun signIn(token: String) =
        change {
            store.write(token)
            State.SignedIn(token)
        }

    suspend fun signOut() =
        change {
            store.clear()
            State.SignedOut()
        }

    /** 権限を足すためにログインし直すように、利用者に頼む。終わるまで待ち、ログインし直さなければ false を返す */
    suspend fun addScopes(): Boolean {
        val before = state.value as? State.SignedIn ?: return false
        change { if (it === before) State.SignedIn(before.token, needsScopes = true) else it }
        val after = state.first { it !is State.SignedIn || !it.needsScopes }
        return after is State.SignedIn && after.token != before.token
    }

    /** 権限を足さずに、今のログインを続ける */
    suspend fun keepScopes() = change { if (it is State.SignedIn) State.SignedIn(it.token) else it }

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
            mutex.withLock { mutableState.value = block(mutableState.value) }
        }

    sealed interface State {
        data object Restoring : State

        data class SignedOut(
            /** 利用者がログアウトしたか、まだログインしていなければ null */
            val cause: SignOutCause? = null,
        ) : State

        // data class にすると toString がトークンを含み、ログに出るおそれがある
        class SignedIn(
            internal val token: String,
            /** 権限を足すために、ログインし直すのを待っている */
            val needsScopes: Boolean = false,
        ) : State
    }

    private companion object {
        val READ_INTERVALS = listOf(500.milliseconds, 1.seconds)
    }
}
