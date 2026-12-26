package dev.clomie.octavo.core.github

import dev.clomie.octavo.FakeTokenStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

@OptIn(ExperimentalCoroutinesApi::class)
class SessionTest {
    @Test
    fun finishesSigningOutWhenCancelled() =
        runTest {
            val store = SlowTokenStore("token-1")
            val session = Session(store)
            session.restore()

            val job = launch(start = CoroutineStart.UNDISPATCHED) { session.signOut() }
            job.cancel()
            store.isReady.complete(Unit)
            job.join()

            assertNull(store.token)
            assertIs<Session.State.SignedOut>(session.state.value)
        }

    @Test
    fun readsAgainWhenStoreIsTemporarilyUnavailable() =
        runTest {
            val store = FakeTokenStore("token-1").apply { readFailures = 2 }
            val session = Session(store)

            session.restore()

            assertEquals("token-1", assertIs<Session.State.SignedIn>(session.state.value).token)
        }

    /** 読めないトークンを消さず、後からもう一度読めるようにする */
    @Test
    fun keepsTokenThatCannotBeRead() =
        runTest {
            val store = FakeTokenStore("token-1").apply { readFailures = 3 }
            val session = Session(store)

            session.restore()
            assertEquals(Session.State.SignedOut(SignOutCause.Unreadable), session.state.value)
            assertEquals("token-1", store.token)
            session.restore()

            assertIs<Session.State.SignedIn>(session.state.value)
        }

    @Test
    fun hasNoCauseWhenUserSignsOut() =
        runTest {
            val session = Session(FakeTokenStore())
            session.restore()
            assertEquals(Session.State.SignedOut(cause = null), session.state.value)

            session.signIn("token-1")
            session.signOut()

            assertEquals(Session.State.SignedOut(cause = null), session.state.value)
        }

    @Test
    fun waitsForNewScopes() =
        runTest {
            val session = Session(FakeTokenStore("token-1")).apply { restore() }

            val isAdded = async { session.addScopes() }
            runCurrent()
            assertEquals(true, assertIs<Session.State.SignedIn>(session.state.value).needsScopes)
            session.signIn("token-2")

            assertEquals(true, isAdded.await())
            assertEquals(false, assertIs<Session.State.SignedIn>(session.state.value).needsScopes)
        }

    @Test
    fun keepsTokenWithoutNewScopes() =
        runTest {
            val store = FakeTokenStore("token-1")
            val session = Session(store).apply { restore() }

            val isAdded = async { session.addScopes() }
            runCurrent()
            session.keepScopes()

            assertEquals(false, isAdded.await())
            assertEquals("token-1", store.token)
            assertEquals(false, assertIs<Session.State.SignedIn>(session.state.value).needsScopes)
        }

    /** [isReady] まで、消去が終わらない保存先 */
    private class SlowTokenStore(
        var token: String?,
    ) : TokenStore {
        val isReady = CompletableDeferred<Unit>()

        override suspend fun read(): String? = token

        override suspend fun write(token: String) {
            this.token = token
        }

        override suspend fun clear() {
            isReady.await()
            token = null
        }
    }
}
