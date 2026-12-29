package dev.clomie.octavo.core.github

/** GitHub の API を使えなかった理由 */
sealed class GitHubException(
    override val message: String,
    cause: Throwable? = null,
) : Exception(message, cause) {
    class Offline(
        cause: Throwable,
    ) : GitHubException("Can't reach GitHub", cause)

    /** トークンが取り消されたか、期限が切れた */
    class SignedOut : GitHubException("Signed out")

    /** GitHub が HTTP のエラーを返した */
    class BadStatus(
        val status: Int,
        message: String,
    ) : GitHubException(message)

    /** 決まった時間に使える回数を使い切った。コード検索は、1 分に数回しか使えない */
    class TooManyRequests : GitHubException("GitHub rate limit exceeded. Try again later")

    /** GitHub が、成功した応答の中でエラーを返した。[message] は GitHub が返した文をそのまま持つ */
    open class Refused(
        message: String,
    ) : GitHubException(message)

    /** 頼んだことをする権限が、トークンに無い。アプリが頼む権限を増やす前に、ログインしていた */
    class MissingScope(
        /** 普段のログインでは頼まない許可が足りないときの、その名前 */
        val scope: String? = null,
    ) : Refused("More access is needed on GitHub")

    /** GitHub が、頼んだことを受け付けたが、待っている間に終えなかった。後から終わることがある */
    class Unfinished : GitHubException("GitHub is still processing this")

    /** GitHub の応答が、このアプリの知らない形だった */
    class Unreadable(
        cause: Throwable,
    ) : GitHubException("Can't read the response from GitHub", cause)

    /** 時間を空ければ成功し得る失敗かどうか */
    val isTemporary: Boolean
        get() =
            when (this) {
                is Offline, is TooManyRequests -> true
                is BadStatus -> status == TOO_MANY_REQUESTS || status >= SERVER_ERROR
                else -> false
            }

    private companion object {
        const val TOO_MANY_REQUESTS = 429
        const val SERVER_ERROR = 500
    }
}
