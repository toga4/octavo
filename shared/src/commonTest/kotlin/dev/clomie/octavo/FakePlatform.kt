package dev.clomie.octavo

import dev.clomie.octavo.core.formula.ScriptException
import dev.clomie.octavo.core.github.TokenStore
import dev.clomie.octavo.core.platform.Platform
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandler
import kotlinx.io.IOException
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem

class FakePlatform(
    token: String? = null,
    handler: MockRequestHandler,
) : Platform {
    override val httpEngine = MockEngine(handler)
    override val tokenStore = FakeTokenStore(token)
    override val fileSystem = FakeFileSystem()
    override val diagramRenderer = null
    override val dataDirectory = "/data".toPath()
    val opened = mutableListOf<String>()
    val copied = mutableListOf<String>()

    /** 保存を頼んだファイルの、URL と名前 */
    val downloaded = mutableListOf<Pair<String, String>>()

    override suspend fun openScriptEngine() = throw ScriptException(UnsupportedOperationException())

    override fun openInBrowser(url: String) {
        opened += url
    }

    override fun copyText(text: String) {
        copied += text
    }

    override fun download(
        url: String,
        name: String,
    ) {
        downloaded += url to name
    }

    override fun opensGitHubLinks() = false

    override fun openLinkSettings() = Unit
}

class FakeTokenStore(
    var token: String? = null,
) : TokenStore {
    /** 保存を失敗させる */
    var isBroken = false

    /** この回数だけ、読み込みを失敗させる */
    var readFailures = 0

    override suspend fun read(): String? {
        if (readFailures > 0) {
            readFailures--
            throw IOException("unavailable")
        }
        return token
    }

    override suspend fun write(token: String) {
        if (isBroken) throw IOException("broken")
        this.token = token
    }

    override suspend fun clear() {
        token = null
    }
}
