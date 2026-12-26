package dev.clomie.octavo.core.platform

/** ほかのアプリに送る、GitHub の場所 */
data class SharedLink(
    val url: String,
    /** 送る前に、何を送るかを示す名前。送り先には渡さない */
    val title: String,
)
