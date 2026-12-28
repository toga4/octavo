package dev.clomie.octavo.core.mention

import dev.clomie.octavo.FakeTokenStore
import dev.clomie.octavo.core.github.Credentials
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.fakeRestGitHub
import dev.clomie.octavo.fakeSession
import dev.clomie.octavo.status
import dev.clomie.octavo.testEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ViewerApiTest {
    /** 会話の数だけ同時に頼まれても、1 回だけ読む */
    @Test
    fun readsLoginOnce() =
        runTest {
            val (gitHub, engine) = fakeRestGitHub { _, _ -> respond(ANSWER) }
            val api = ViewerApi(gitHub)
            assertNull(api.login.value)

            List(3) { launch { api.load() } }.forEach { it.join() }

            assertEquals("toga4", api.login.value)
            assertEquals(1, engine.requestHistory.size)
        }

    /** 読めなければ、次に頼まれたときに読み直す */
    @Test
    fun readsAgainAfterFailure() =
        runTest {
            var isDown = true
            val (gitHub, _) =
                fakeRestGitHub { _, _ -> if (isDown) status(HttpStatusCode.BadGateway, "Down") else respond(ANSWER) }
            val api = ViewerApi(gitHub)

            api.load()
            assertNull(api.login.value)

            isDown = false
            api.load()
            assertEquals("toga4", api.login.value)
        }

    /** 前の利用者へのメンションを、次の利用者へのものとして見せない */
    @Test
    fun forgetsLoginOfPreviousUser() =
        runTest {
            val session = fakeSession(FakeTokenStore("token-1")).apply { restore() }
            val api = ViewerApi(GitHubClient(testEngine { respond(ANSWER) }, session))

            api.load()
            session.signIn(Credentials("token-2"))
            assertNull(api.login.value)

            api.load()
            session.signOut()
            assertNull(api.login.value)
        }

    private companion object {
        const val ANSWER = """{"data": {"viewer": {"login": "toga4"}}}"""
    }
}
