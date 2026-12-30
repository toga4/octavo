package dev.clomie.octavo.core.platform

import coil3.ImageLoader
import coil3.PlatformContext
import dev.clomie.octavo.core.artifact.PageRenderer
import dev.clomie.octavo.core.formula.ScriptEngine
import dev.clomie.octavo.core.github.TokenStore
import dev.clomie.octavo.core.markdown.DiagramRenderer
import dev.clomie.octavo.core.settings.AppTheme
import io.ktor.client.engine.HttpClientEngine
import okio.FileSystem
import okio.Path

/** OS ごとに実装が違う処理 */
interface Platform {
    /** アプリの版。Releases のタグから、先頭の `v` を除いたもの */
    val version: String

    val httpEngine: HttpClientEngine
    val tokenStore: TokenStore
    val fileSystem: FileSystem

    val downloadService: DownloadService

    /** 画面の画像の読み込みに、[create] が作る [ImageLoader] を使う */
    fun useImageLoader(create: (PlatformContext) -> ImageLoader)

    /** 図を描く部品。無ければ、図の元の文を見せる */
    val diagramRenderer: DiagramRenderer?

    /** 信用できない HTML のページを動かす部品。ページを閉じ込められない端末では null になる */
    val pageRenderer: PageRenderer?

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

    /**
     * 端末がアプリの外側に描くもの (ステータスバーのアイコンや、起動したときの画面) を、[theme] に合わせる。
     *
     * 端末は、アプリを閉じた後も [theme] を覚えている。
     */
    fun useTheme(theme: AppTheme)

    /** [link] の送り先を選ぶ、端末の共有シートを開く。ブラウザで見るときも、ここから選べる */
    fun share(link: SharedLink)

    /** [text] の送り先を選ぶ、端末の共有シートを開く */
    fun shareText(text: String)

    fun copyText(text: String)

    /** ほかのアプリで押した GitHub のリンクを、OS がこのアプリで開くかどうか */
    fun opensGitHubLinks(): Boolean

    /** [opensGitHubLinks] を利用者が切り替える、OS の設定を開く */
    fun openLinkSettings()
}
