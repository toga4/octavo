package dev.clomie.octavo.core.mention

import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.github.graphql
import dev.clomie.octavo.core.markdown.ViewerName
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable

/** ログイン中の利用者の名前を読む */
class ViewerApi(
    private val gitHub: GitHubClient,
) : ViewerName {
    private val mutex = Mutex()

    override val login: StateFlow<String?> get() = gitHub.viewerLogin

    /** 強調は飾りなので、失敗しても画面には伝えない。次に本文を見せたときに、もう一度読む */
    override suspend fun load() = mutex.withLock { if (login.value == null) gitHub.viewerLogin.value = read() }

    private suspend fun read(): String? =
        try {
            gitHub
                .graphql<ViewerData>("query { viewer { login } }")
                .complete()
                .viewer.login
        } catch (_: GitHubException) {
            null
        }

    @Serializable
    private class ViewerData(
        val viewer: Viewer,
    )

    @Serializable
    private class Viewer(
        val login: String,
    )
}
