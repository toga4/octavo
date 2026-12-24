package dev.clomie.octavo.core.github

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertIs
import kotlin.test.assertNull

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
