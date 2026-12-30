package dev.clomie.octavo

import coil3.ImageLoader
import coil3.PlatformContext
import dev.clomie.octavo.core.formula.ScriptException
import dev.clomie.octavo.core.github.Credentials
import dev.clomie.octavo.core.github.TokenStore
import dev.clomie.octavo.core.platform.DownloadService
import dev.clomie.octavo.core.platform.DownloadState
import dev.clomie.octavo.core.platform.Platform
import dev.clomie.octavo.core.platform.SharedLink
import dev.clomie.octavo.core.settings.AppTheme
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandler
import kotlinx.io.IOException
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem

class FakePlatform(
    token: String? = null,
    handler: MockRequestHandler,
) : Platform {
    override val version = "0.1.202"
    override val httpEngine = MockEngine(handler)
    override val tokenStore = FakeTokenStore(token)
    override val fileSystem = FakeFileSystem()
    override val downloadService = FakeDownloadService()
    override val diagramRenderer = null
    override val pageRenderer = null
    override val dataDirectory = "/data".toPath()
    val opened = mutableListOf<String>()
    val copied = mutableListOf<String>()
    val shared = mutableListOf<SharedLink>()
    val sharedTexts = mutableListOf<String>()
    val themes = mutableListOf<AppTheme>()

    override fun useImageLoader(create: (PlatformContext) -> ImageLoader) = Unit

    override suspend fun openScriptEngine() = throw ScriptException(UnsupportedOperationException())

    override fun openInBrowser(url: String) {
        opened += url
    }

    override fun useTheme(theme: AppTheme) {
        themes += theme
    }

    override fun share(link: SharedLink) {
        shared += link
    }

    override fun shareText(text: String) {
        sharedTexts += text
    }

    override fun copyText(text: String) {
        copied += text
    }

    override fun opensGitHubLinks() = false

    override fun openLinkSettings() = Unit
}

class FakeDownloadService : DownloadService {
    /** 保存し始めたファイルの、URL と名前。並んだ順が番号になる */
    val started = mutableListOf<Pair<String, String>>()

    /** 保存を始められない端末 */
    var isBroken = false

    /** 番号ごとの状態。決めていなければ、すぐに保存し終える */
    val states = mutableMapOf<Long, DownloadState?>()

    override fun start(
        url: String,
        name: String,
    ): Long {
        if (isBroken) throw IOException("Can't start the download")
        started += url to name
        return started.lastIndex.toLong()
    }

    override fun stateOf(id: Long) = if (id in states) states[id] else DownloadState.Saved

    override fun cancel(id: Long) {
        states[id] = null
    }
}

class FakeTokenStore(
    var token: String? = null,
) : TokenStore {
    /** 保存したトークンの組 */
    val credentials get() = token?.let(Credentials::decode)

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
