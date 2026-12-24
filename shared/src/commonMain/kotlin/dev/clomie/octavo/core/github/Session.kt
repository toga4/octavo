package dev.clomie.octavo.core.github

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** アクセストークンを、アプリを閉じても残る場所に保存する */
interface TokenStore {
    /** 保存したトークンが無いか、復号できないときは null を返す */
    suspend fun read(): String?

    suspend fun write(token: String)

    suspend fun clear()
}

/** GitHub にログインしているかどうか */
class Session(
    private val store: TokenStore,
) {
    private val mutableState = MutableStateFlow<State>(State.Restoring)
    val state: StateFlow<State> = mutableState.asStateFlow()

    suspend fun restore() {
        mutableState.value = store.read()?.let(State::SignedIn) ?: State.SignedOut
    }

    suspend fun signIn(token: String) {
        store.write(token)
        mutableState.value = State.SignedIn(token)
    }

    suspend fun signOut() {
        store.clear()
        mutableState.value = State.SignedOut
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
