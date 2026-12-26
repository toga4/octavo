package dev.clomie.octavo.core.github

/** GitHub の API を使えなかった理由 */
sealed class GitHubException(
    override val message: String,
    cause: Throwable? = null,
) : Exception(message, cause) {
    class Offline(
        cause: Throwable,
    ) : GitHubException("GitHub に接続できない", cause)

    /** トークンが取り消されたか、期限が切れた */
    class SignedOut : GitHubException("ログインが切れた")

    /** GitHub が HTTP のエラーを返した */
    class BadStatus(
        val status: Int,
        message: String,
    ) : GitHubException(message)

    /** GitHub が、成功した応答の中でエラーを返した。[message] は GitHub が返した文をそのまま持つ */
    open class Refused(
        message: String,
    ) : GitHubException(message)

    /** 頼んだことをする権限が、トークンに無い。アプリが頼む権限を増やす前に、ログインしていた */
    class MissingScope : Refused("GitHub での許可が足りない")

    /** GitHub が、頼んだことを受け付けたが、待っている間に終えなかった。後から終わることがある */
    class Unfinished : GitHubException("GitHub の処理がまだ終わらない")

    /** GitHub の応答が、このアプリの知らない形だった */
    class Unreadable(
        cause: Throwable,
    ) : GitHubException("GitHub の応答を読めない", cause)

    /** 時間を空ければ成功し得る失敗かどうか */
    val isTemporary: Boolean
        get() = this is Offline || (this is BadStatus && (status == TOO_MANY_REQUESTS || status >= SERVER_ERROR))

    private companion object {
        const val TOO_MANY_REQUESTS = 429
        const val SERVER_ERROR = 500
    }
}
