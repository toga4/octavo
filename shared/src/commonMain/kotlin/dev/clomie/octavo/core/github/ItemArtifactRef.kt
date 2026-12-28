package dev.clomie.octavo.core.github

import kotlinx.serialization.Serializable

/** Issue か PR に添えた artifact の場所。[number] は、[item] の中で重ならない */
@Serializable
data class ItemArtifactRef(
    val item: TrackedRef,
    val number: Int,
) {
    /** GitHub の Web で見る場所。GitHub は PR の artifact を指す URL を返さず、文書にも書いていないため、PR を指す */
    val url: String
        get() =
            when (item) {
                is IssueRef -> "${item.url}/artifacts/$number"
                is PullRequestRef -> item.url
            }
}
