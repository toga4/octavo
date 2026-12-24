package dev.clomie.octavo.core.github

/** GitHub の API を使えなかった理由 */
sealed class GitHubException(
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause) {
    class Offline(
        cause: Throwable,
    ) : GitHubException("GitHub に接続できない", cause)

    /** トークンが取り消されたか、期限が切れた */
    class SignedOut : GitHubException("ログインが切れた")

    /** GitHub がエラーを返した。[message] は GitHub が返した文をそのまま持つ */
    class Failed(
        val status: Int,
        override val message: String,
    ) : GitHubException(message)
}
