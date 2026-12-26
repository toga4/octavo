package dev.clomie.octavo

import dev.clomie.octavo.core.diff.DiffPlace
import dev.clomie.octavo.core.github.ItemRef
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.timeline.RelatedCode
import dev.clomie.octavo.core.timeline.RelatedCommit
import dev.clomie.octavo.core.timeline.RelatedPush

/** [item] の PR か Issue の出来事が指す、コードの変更を見せる画面 */
internal fun RelatedCode.routeFrom(item: ItemRef): Route =
    when (this) {
        is RelatedCommit -> {
            if (repository == null && item is PullRequestRef) {
                Route.Pull(item, DiffPlace(commit = sha))
            } else {
                Route.RepositoryCommit(repository ?: item.repository, sha)
            }
        }

        is RelatedPush -> {
            // base への force push では、PR が変えたファイルだけに絞らない
            val pull = (item as? PullRequestRef).takeUnless { isBase }
            Route.Comparison(item.repository, before, after, isDirect = true, pull)
        }
    }
