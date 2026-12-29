package dev.clomie.octavo.core.github

import kotlinx.serialization.Serializable

/** Issue か PR に添えた artifact の場所。[number] は、[item] の中で重ならない */
@Serializable
data class ItemArtifactRef(
    val item: TrackedRef,
    val number: Int,
) {
    /** GitHub の Web で見る場所。API は PR の artifact の URL を返さないため、GitHub の拡張機能 gh-pr-artifact と同じ形に組み立てる */
    val url: String get() = "${item.url}/artifacts/$number"
}
