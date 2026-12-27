package dev.clomie.octavo.core.github

/** 利用者かリポジトリに登録したサイト */
data class Site(
    /** 画面に見せる、短くした URL */
    val text: String,
    val url: String,
) {
    companion object {
        /** GitHub には、`https://` を省いて登録できる。何も登録していなければ null を返す */
        fun of(registered: String?): Site? {
            if (registered.isNullOrBlank()) return null
            val url = if ("://" in registered) registered else "https://$registered"
            return Site(url.substringAfter("://").removeSuffix("/"), url)
        }
    }
}
