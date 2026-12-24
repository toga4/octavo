package dev.clomie.octavo.core.platform

import dev.clomie.octavo.core.github.TokenStore
import io.ktor.client.engine.HttpClientEngine

/** OS ごとに実装が違う処理 */
interface Platform {
    val httpEngine: HttpClientEngine
    val tokenStore: TokenStore

    /**
     * [url] をブラウザで開く。
     *
     * アプリは github.com のリンクを受け取るため、OS に開き先を選ばせると、このアプリに戻ることがある。
     * 実装は、必ずブラウザを指定して開く。
     */
    fun openInBrowser(url: String)

    fun copyText(text: String)

    /** ほかのアプリで押した GitHub の PR のリンクを、OS がこのアプリで開くかどうか */
    fun opensGitHubLinks(): Boolean

    /** [opensGitHubLinks] を利用者が切り替える、OS の設定を開く */
    fun openLinkSettings()
}
