package dev.clomie.octavo.core.artifact

import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.ItemArtifactRef
import dev.clomie.octavo.core.github.TrackedRef
import kotlin.time.Instant

/** 画面を描くときの見本。[item] に添えた、種類ごとの artifact */
fun sampleArtifacts(item: TrackedRef): List<ItemArtifact> =
    listOf(
        "検索の結果をまとめる設計" to ItemArtifact.Kind.Document,
        "参考にした画面" to ItemArtifact.Kind.Link("https://example.com/search"),
        "測った結果の報告" to ItemArtifact.Kind.Page,
    ).mapIndexed { index, (name, kind) ->
        ItemArtifact(ItemArtifactRef(item, index + 1), name, kind, Actor.Ghost, Instant.DISTANT_PAST)
    }
