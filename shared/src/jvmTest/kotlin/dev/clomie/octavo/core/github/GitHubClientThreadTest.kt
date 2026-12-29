package dev.clomie.octavo.core.github

import dev.clomie.octavo.FakeTokenStore
import dev.clomie.octavo.fakeSession
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.respond
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.newSingleThreadContext
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlin.test.Test
import kotlin.test.assertTrue

/** 呼び出し元のスレッドで応答を読むと、大きい応答が届いたときに、画面を描くスレッドが止まる */
@OptIn(ExperimentalCoroutinesApi::class, DelicateCoroutinesApi::class)
class GitHubClientThreadTest {
    @Test
    fun readsGraphQlOnThreadOfEngine() = checkReader { it.graphql<Response>("query { viewer { login } }").readable }

    @Test
    fun readsRestOnThreadOfEngine() = checkReader { it.get<Response>("user") }

    private fun checkReader(read: suspend (GitHubClient) -> Response) =
        newSingleThreadContext("engine").use { engineThread ->
            runBlocking {
                val config =
                    MockEngineConfig().apply {
                        dispatcher = engineThread
                        addHandler { respond("""{"reader": "", "data": {"reader": ""}}""") }
                    }
                val session = fakeSession(FakeTokenStore("token-1")).apply { restore() }

                val reader = read(GitHubClient(MockEngine(config), session)).reader

                assertTrue(reader.startsWith("engine"), "$reader で読んだ")
            }
        }

    @Serializable
    private class Response(
        @Serializable(ThreadName::class) val reader: String,
    )

    /** 値の代わりに、読んだスレッドの名前を返す */
    private object ThreadName : KSerializer<String> {
        override val descriptor = PrimitiveSerialDescriptor("ThreadName", PrimitiveKind.STRING)

        override fun deserialize(decoder: Decoder): String {
            val _ = decoder.decodeString()
            return Thread.currentThread().name
        }

        override fun serialize(
            encoder: Encoder,
            value: String,
        ) = throw UnsupportedOperationException()
    }
}
