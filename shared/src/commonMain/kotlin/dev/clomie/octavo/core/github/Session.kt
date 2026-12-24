package dev.clomie.octavo.core.github

import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** アクセストークンを、アプリを閉じても残る場所に保存する */
interface TokenStore {
    /** 保存したトークンが無いか、読めないときは null を返す */
    suspend fun read(): String?

    /** 保存できなければ [kotlinx.io.IOException] を投げる */
    suspend fun write(token: String)

    suspend fun clear()
}

/** GitHub にログインしているかどうか */
class Session(
    private val store: TokenStore,
) {
    private val mutex = Mutex()
    private val mutableState = MutableStateFlow<State>(State.Restoring)
    val state: StateFlow<State> = mutableState.asStateFlow()

    suspend fun restore() = change { store.read()?.let(State::SignedIn) ?: State.SignedOut }

    suspend fun signIn(token: String) =
        change {
            store.write(token)
            State.SignedIn(token)
        }

    suspend fun signOut() =
        change {
            store.clear()
            State.SignedOut
        }

    /** GitHub が [token] を拒んだときにログアウトする。その間に別のトークンでログインしていれば、何もしない */
    suspend fun expire(token: String) =
        change { current ->
            if (current is State.SignedIn && current.token == token) {
                store.clear()
                State.SignedOut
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

        data object SignedOut : State

        // data class にすると toString がトークンを含み、ログに出るおそれがある
        class SignedIn(
            internal val token: String,
        ) : State
    }
}
