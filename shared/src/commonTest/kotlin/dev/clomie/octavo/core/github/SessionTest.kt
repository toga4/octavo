package dev.clomie.octavo.core.github

import dev.clomie.octavo.FakeTokenStore
import dev.clomie.octavo.fakeSession
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull

@OptIn(ExperimentalCoroutinesApi::class)
class SessionTest {
    @Test
    fun finishesSigningOutWhenCancelled() =
        runTest {
            val store = SlowTokenStore("token-1")
            val session = fakeSession(store)
            session.restore()

            val job = launch(start = CoroutineStart.UNDISPATCHED) { session.signOut() }
            job.cancel()
            store.isReady.complete(Unit)
            job.join()

            assertNull(store.token)
            assertIs<Session.State.SignedOut>(session.state.value)
        }

    /** 前の利用者だけが見られる題名を、次の利用者に見せない */
    @Test
    fun forgetsTitlesWhenSignedOut() =
        runTest {
            val session = fakeSession(FakeTokenStore("token-1")).apply { restore() }
            session.titles.remember("https://github.com/toga4/octavo/pull/42", "題名")

            session.signOut()

            assertNull(session.titles["https://github.com/toga4/octavo/pull/42"])
        }

    @Test
    fun readsAgainWhenStoreIsTemporarilyUnavailable() =
        runTest {
            val store = FakeTokenStore("token-1").apply { readFailures = 2 }
            val session = fakeSession(store)

            session.restore()

            assertEquals("token-1", assertIs<Session.State.SignedIn>(session.state.value).token)
        }

    /** 読めないトークンを消さず、後からもう一度読めるようにする */
    @Test
    fun keepsTokenThatCannotBeRead() =
        runTest {
            val store = FakeTokenStore("token-1").apply { readFailures = 3 }
            val session = fakeSession(store)

            session.restore()
            assertEquals(Session.State.SignedOut(SignOutCause.Unreadable), session.state.value)
            assertEquals("token-1", store.token)
            session.restore()

            assertIs<Session.State.SignedIn>(session.state.value)
        }

    @Test
    fun hasNoCauseWhenUserSignsOut() =
        runTest {
            val session = fakeSession(FakeTokenStore())
            session.restore()
            assertEquals(Session.State.SignedOut(cause = null), session.state.value)

            session.signIn(Credentials("token-1"))
            session.signOut()

            assertEquals(Session.State.SignedOut(cause = null), session.state.value)
        }

    /** アプリを開き直した後も、更新したトークンの組を使う */
    @Test
    fun savesRenewedCredentials() =
        runTest {
            val store = FakeTokenStore()
            val session = Session(store) { Credentials("token-2", "refresh-2") }.apply { restore() }
            session.signIn(Credentials("token-1", "refresh-1"))

            assertEquals("token-2", session.renew("token-1"))

            assertEquals("token-2", store.credentials?.token)
            assertEquals("refresh-2", store.credentials?.refreshToken)
        }

    /** 前の組は更新に使ったため、保存できなくても、新しい組に替える */
    @Test
    fun usesRenewedCredentialsThatCannotBeSaved() =
        runTest {
            val store = FakeTokenStore()
            val session = Session(store) { Credentials("token-2", "refresh-2") }.apply { restore() }
            session.signIn(Credentials("token-1", "refresh-1"))
            store.isBroken = true

            assertEquals("token-2", session.renew("token-1"))

            assertEquals("token-2", assertIs<Session.State.SignedIn>(session.state.value).token)
        }

    /** 通信に失敗しただけなら、更新用のトークンを捨てない */
    @Test
    fun keepsCredentialsWhenOffline() =
        runTest {
            val store = FakeTokenStore()
            val session = Session(store) { throw GitHubException.Offline(IOException("unreachable")) }
            session.signIn(Credentials("token-1", "refresh-1"))

            assertFailsWith<GitHubException.Offline> { session.renew("token-1") }

            assertEquals("refresh-1", store.credentials?.refreshToken)
            assertEquals("token-1", assertIs<Session.State.SignedIn>(session.state.value).token)
        }

    @Test
    fun waitsForNewScopes() =
        runTest {
            val session = fakeSession(FakeTokenStore("token-1")).apply { restore() }

            val isAdded = async { session.addScopes() }
            runCurrent()
            assertEquals(true, assertIs<Session.State.SignedIn>(session.state.value).needsScopes)
            session.signIn(Credentials("token-2"))

            assertEquals(true, isAdded.await())
            assertEquals(false, assertIs<Session.State.SignedIn>(session.state.value).needsScopes)
        }

    @Test
    fun keepsTokenWithoutNewScopes() =
        runTest {
            val store = FakeTokenStore("token-1")
            val session = fakeSession(store).apply { restore() }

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
