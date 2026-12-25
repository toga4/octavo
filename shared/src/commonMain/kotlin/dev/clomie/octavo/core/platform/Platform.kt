package dev.clomie.octavo.core.platform

import dev.clomie.octavo.core.formula.ScriptEngine
import dev.clomie.octavo.core.github.TokenStore
import dev.clomie.octavo.core.markdown.DiagramRenderer
import io.ktor.client.engine.HttpClientEngine
import okio.FileSystem
import okio.Path

/** OS ごとに実装が違う処理 */
interface Platform {
    val httpEngine: HttpClientEngine
    val tokenStore: TokenStore
    val fileSystem: FileSystem

    /** 図を描く部品。無ければ、図の元の文を見せる */
    val diagramRenderer: DiagramRenderer?

    /** 数式を描く JavaScript の環境を開く。開けなければ、[dev.clomie.octavo.core.formula.ScriptException] を投げる */
    suspend fun openScriptEngine(): ScriptEngine

    /** 設定や書きかけのコメントを置くディレクトリ */
    val dataDirectory: Path

    /**
     * [url] をブラウザで開く。
     *
     * アプリは github.com のリンクを受け取るため、OS に開き先を選ばせると、このアプリに戻ることがある。
     * 実装は、必ずブラウザを指定して開く。
     */
    fun openInBrowser(url: String)

    fun copyText(text: String)

    /**
     * [url] のファイルを、OS のダウンロードの一覧に [name] の名前で保存する。
     *
     * 進み具合と終わりは OS が通知で見せるため、アプリを閉じても続く。
     */
    fun download(
        url: String,
        name: String,
    )

    /** ほかのアプリで押した GitHub の PR のリンクを、OS がこのアプリで開くかどうか */
    fun opensGitHubLinks(): Boolean

    /** [opensGitHubLinks] を利用者が切り替える、OS の設定を開く */
    fun openLinkSettings()
}
