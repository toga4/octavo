package dev.clomie.octavo.core.artifact

import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.ItemArtifactRef
import kotlin.time.Instant

/** Issue か PR に添えた、文書かリンク。Actions の成果物とは別のものである */
data class ItemArtifact(
    val ref: ItemArtifactRef,
    val name: String,
    val kind: Kind,
    /** 最後に書き換えた人 */
    val editor: Actor,
    val updatedAt: Instant,
    /** 結び付いているコミット。結び付けずに添えたものと、Issue に添えたものでは null */
    val commit: String? = null,
) {
    sealed interface Kind {
        /** Markdown の文書か計画 */
        data object Document : Kind

        data class Link(
            val url: String,
        ) : Kind

        /** HTML のページ */
        data object Page : Kind

        /** アプリが知らない種類か、開けないリンク */
        data object Other : Kind
    }
}
